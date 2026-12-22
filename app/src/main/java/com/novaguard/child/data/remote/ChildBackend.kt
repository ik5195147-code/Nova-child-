package com.novaguard.child.data.remote

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.novaguard.child.domain.model.DeviceReport
import com.novaguard.child.domain.model.EventType
import com.novaguard.child.domain.model.PairingTarget
import com.novaguard.child.data.usage.InstalledAppSnapshot
import com.novaguard.child.domain.model.Protocol
import java.util.UUID
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

sealed interface ClaimResult {
    data class Success(val sessionId: String) : ClaimResult
    data class Failure(val message: String) : ClaimResult
}

/** The latest limits document written by the parent. */
data class RemoteLimits(val json: String, val updatedAt: Long)

/**
 * Talks to Firebase. Every call is safe to make when Firebase is not configured: callers check
 * [isConfigured] first and show an honest "backend not configured" message instead of crashing.
 */
class ChildBackend(private val context: Context) {

    val isConfigured: Boolean
        get() = FirebaseApp.getApps(context).isNotEmpty()

    private val auth: FirebaseAuth get() = FirebaseAuth.getInstance()
    private val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()

    private suspend fun ensureSignedIn(): String {
        auth.currentUser?.uid?.let { return it }
        val result = auth.signInAnonymously().await()
        return result.user?.uid ?: throw IllegalStateException("Anonymous sign-in returned no user.")
    }

    private fun link(sessionId: String): DocumentReference =
        db.collection(Protocol.LINKS).document(sessionId)

    // ---- Pairing -------------------------------------------------------------------------

    suspend fun claimPairing(target: PairingTarget, deviceName: String): ClaimResult {
        if (!isConfigured) return ClaimResult.Failure(NOT_CONFIGURED_MESSAGE)
        return try {
            val uid = ensureSignedIn()
            val pairings = db.collection(Protocol.PAIRINGS)
            val ref: DocumentReference
            val data: Map<String, Any>?
            if (target.sessionId != null) {
                ref = pairings.document(target.sessionId)
                val snap = withTimeout(NETWORK_TIMEOUT_MS) { ref.get().await() }
                data = if (snap.exists()) snap.data else null
            } else {
                val query = withTimeout(NETWORK_TIMEOUT_MS) {
                    pairings.whereEqualTo("code", target.code)
                        .whereEqualTo("status", Protocol.STATUS_WAITING)
                        .limit(1)
                        .get()
                        .await()
                }
                val doc = query.documents.firstOrNull()
                if (doc == null) {
                    return ClaimResult.Failure("No pairing is waiting for this code. Check the code or generate a new one on your parent's phone.")
                }
                ref = doc.reference
                data = doc.data
            }

            if (data == null) {
                return ClaimResult.Failure("This pairing code was not found. Ask your parent to generate a new one.")
            }
            if (data["status"] != Protocol.STATUS_WAITING) {
                return ClaimResult.Failure("This pairing code was already used. Ask your parent for a new one.")
            }
            val expiresAt = (data["expiresAt"] as? Number)?.toLong() ?: 0L
            if (expiresAt <= System.currentTimeMillis()) {
                return ClaimResult.Failure("This pairing code has expired. Ask your parent to generate a new one.")
            }
            val storedCode = data["code"] as? String
            if (storedCode != null && storedCode != target.code) {
                return ClaimResult.Failure("The code does not match. Please try again.")
            }

            withTimeout(NETWORK_TIMEOUT_MS) {
                ref.update(
                    mapOf(
                        "status" to Protocol.STATUS_PAIRED,
                        "childUid" to uid,
                        "childName" to deviceName,
                        "pairedAt" to System.currentTimeMillis()
                    )
                ).await()
            }
            ClaimResult.Success(ref.id)
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            ClaimResult.Failure("Could not reach the server. Check the internet connection and try again.")
        } catch (e: Exception) {
            ClaimResult.Failure(describe(e))
        }
    }

    // ---- Device status -------------------------------------------------------------------

    fun writeDeviceReport(sessionId: String, report: DeviceReport) {
        val map = hashMapOf<String, Any>(
            "deviceName" to report.deviceName,
            "batteryPercent" to (report.batteryPercent ?: -1),
            "charging" to when (report.charging) {
                true -> "CHARGING"
                false -> "NOT_CHARGING"
                null -> "UNKNOWN"
            },
            "lastSyncMillis" to report.timestampMillis
        )
        report.wifiName?.let { map["wifiName"] = it }
        link(sessionId).collection(Protocol.STATE).document(Protocol.DOC_DEVICE).set(map)
    }

    // ---- Limits from the parent ----------------------------------------------------------

    fun observeLimits(sessionId: String): Flow<RemoteLimits?> = callbackFlow {
        val registration = link(sessionId).collection(Protocol.CONFIG).document(Protocol.DOC_LIMITS)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val json = snap?.getString("json")
                val updatedAt = snap?.getLong("updatedAt")
                trySend(if (json != null && updatedAt != null) RemoteLimits(json, updatedAt) else null)
            }
        awaitClose { registration.remove() }
    }

    fun ackLimits(sessionId: String, updatedAt: Long) {
        link(sessionId).collection(Protocol.STATE).document(Protocol.DOC_LIMITS_ACK).set(
            mapOf("updatedAt" to updatedAt, "appliedAt" to System.currentTimeMillis())
        )
    }

    // ---- Installed apps catalog, so the parent can pick apps by icon and name --------------

    /** Publishes the app list in chunks of 400 (Firestore's batch write limit is 500). */
    suspend fun publishAppsCatalog(sessionId: String, apps: List<InstalledAppSnapshot>): Boolean {
        if (!isConfigured) return false
        return try {
            ensureSignedIn()
            val collection = link(sessionId).collection(Protocol.APPS)
            apps.chunked(BATCH_CHUNK_SIZE).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { app ->
                    batch.set(
                        collection.document(app.packageName),
                        mapOf(
                            "label" to app.label,
                            "icon" to app.iconBase64,
                            "updatedAt" to System.currentTimeMillis()
                        )
                    )
                }
                withTimeout(NETWORK_TIMEOUT_MS) { batch.commit().await() }
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    // ---- Events for the parent's notification panel ---------------------------------------

    /** Queued by Firestore if offline and delivered when the connection returns. */
    fun postEvent(sessionId: String, type: EventType, title: String, message: String) {
        link(sessionId).collection(Protocol.EVENTS).document(UUID.randomUUID().toString()).set(
            mapOf(
                "type" to type.name,
                "title" to title,
                "message" to message,
                "timestampMillis" to System.currentTimeMillis()
            )
        )
    }

    suspend fun postEventAndWait(sessionId: String, type: EventType, title: String, message: String) {
        try {
            withTimeout(5_000L) {
                link(sessionId).collection(Protocol.EVENTS).document(UUID.randomUUID().toString()).set(
                    mapOf(
                        "type" to type.name,
                        "title" to title,
                        "message" to message,
                        "timestampMillis" to System.currentTimeMillis()
                    )
                ).await()
            }
        } catch (e: Exception) {
            // Best effort: disconnecting must work even without internet.
        }
    }

    /** Turns a Firebase error into a message that says what to fix, plus the technical code. */
    private fun describe(e: Exception): String {
        val raw = e.message.orEmpty()
        val code = (e as? FirebaseAuthException)?.errorCode
            ?: (e as? FirebaseFirestoreException)?.code?.name
        val detail = "(${e.javaClass.simpleName}${if (code != null) ": $code" else ""})"
        return when {
            raw.contains("CONFIGURATION_NOT_FOUND") ->
                "Firebase Authentication is not set up yet. In the Firebase console open Build > " +
                    "Authentication > Get started, then enable Anonymous sign-in. $detail"
            raw.contains("ADMIN_ONLY_OPERATION") || code == "ERROR_OPERATION_NOT_ALLOWED" ->
                "Anonymous sign-in is turned off. In the Firebase console open Build > Authentication > " +
                    "Sign-in method and enable Anonymous. $detail"
            raw.contains("API key not valid") || raw.contains("API_KEY") ->
                "google-services.json does not match this app. Download it again for the package " +
                    "com.novaguard.childapp. $detail"
            e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.NOT_FOUND ->
                "The Firestore database does not exist yet. Create it in the Firebase console under " +
                    "Build > Firestore Database. $detail"
            e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "The server refused the request. Publish the rules from firestore.rules in the " +
                    "Firebase console. $detail"
            e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.UNAVAILABLE ->
                "Could not reach the server. Check the internet connection and try again. $detail"
            e is FirebaseNetworkException ->
                "No internet connection. Check your connection and try again. $detail"
            else -> "${raw.ifBlank { "Something went wrong." }} $detail"
        }
    }

    companion object {
        const val NETWORK_TIMEOUT_MS = 15_000L
        const val BATCH_CHUNK_SIZE = 400
        const val NOT_CONFIGURED_MESSAGE =
            "The server is not set up yet: google-services.json is missing from this build. " +
                "See FIREBASE_SETUP.md."
    }
}
