package com.novaguard.child.domain.model

/**
 * The contract shared with the NOVA GUARD Control Panel (parent app). Both apps must use the
 * same collection names and field names; see FIREBASE_SETUP.md.
 */
object Protocol {
    const val PAIRINGS = "pairings"
    const val LINKS = "links"
    const val CONFIG = "config"
    const val STATE = "state"
    const val EVENTS = "events"
    const val APPS = "apps"

    const val DOC_LIMITS = "limits"
    const val DOC_DEVICE = "device"
    const val DOC_LIMITS_ACK = "limitsAck"

    const val STATUS_WAITING = "waiting"
    const val STATUS_PAIRED = "paired"
}

/** Event names; they match the parent app's NotificationType enum exactly. */
enum class EventType {
    CHILD_CONNECTED,
    CHILD_DISCONNECTED,
    BATTERY_ALERT,
    SCREEN_TIME_WARNING,
    TIME_LIMIT_REACHED,
    EXTENSION_REQUEST,
    SYNC_ERROR,
    PERMISSION_REVOKED
}

/** What the child scanned or typed to start pairing. */
data class PairingTarget(val sessionId: String?, val code: String) {
    companion object {
        private val CODE_REGEX = Regex("^[A-Z0-9]{8}$")

        /** Normalises "abcd-2345" to "ABCD2345". Returns null if it cannot be a pairing code. */
        fun normaliseCode(raw: String): String? {
            val cleaned = raw.trim().uppercase().replace("-", "").replace(" ", "")
            return if (CODE_REGEX.matches(cleaned)) cleaned else null
        }

        /**
         * Parses the QR payload `novaguard://pair?v=1&session=<32 hex>&code=<8 chars>`.
         * Returns null for anything else.
         */
        fun fromQrPayload(payload: String): PairingTarget? {
            val text = payload.trim()
            val prefix = "novaguard://pair?"
            if (!text.startsWith(prefix)) return null
            val params = text.removePrefix(prefix).split("&").mapNotNull {
                val i = it.indexOf('=')
                if (i <= 0) null else it.substring(0, i) to it.substring(i + 1)
            }.toMap()
            val session = params["session"]?.lowercase()
            val code = normaliseCode(params["code"] ?: return null) ?: return null
            if (session == null || !Regex("^[0-9a-f]{32}$").matches(session)) return null
            return PairingTarget(session, code)
        }
    }
}

data class DeviceReport(
    val deviceName: String,
    val batteryPercent: Int?,
    val charging: Boolean?,
    val wifiName: String?,
    val timestampMillis: Long
)
