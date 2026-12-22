package com.novaguard.child.ui.screens

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.novaguard.child.ui.ChildViewModel
import com.novaguard.child.ui.GradientButton
import com.novaguard.child.ui.NovaCard
import com.novaguard.child.ui.PairUiState
import com.novaguard.child.ui.StatusPill
import com.novaguard.child.ui.theme.NovaColors
import com.novaguard.child.ui.theme.NovaGradients
import com.novaguard.child.util.Permissions

@Composable
fun ChildApp(vm: ChildViewModel) {
    val link by vm.link.collectAsStateWithLifecycle()
    val pair by vm.pair.collectAsStateWithLifecycle()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NovaGradients.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        when {
            link != null -> HomeScreen(vm)
            pair.pending != null -> ConsentScreen(vm, pair)
            else -> PairScreen(vm, pair)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Pairing
// ---------------------------------------------------------------------------------------------

@Composable
private fun PairScreen(vm: ChildViewModel, state: PairUiState) {
    val context = LocalContext.current
    var code by remember { mutableStateOf("") }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("NOVA GUARD", color = NovaColors.Cyan, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Text("Connect to your parent", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(
            "Ask your parent to open NOVA GUARD Control Panel, tap Connect Child, and show you the QR code.",
            color = NovaColors.TextSecondary
        )

        if (!vm.backendConfigured) {
            NovaCard {
                Text("Server not set up", color = NovaColors.Danger, fontWeight = FontWeight.Bold)
                Text(
                    "This build has no google-services.json, so it cannot connect yet. " +
                        "Follow FIREBASE_SETUP.md, then build again.",
                    color = NovaColors.TextSecondary
                )
            }
        }

        GradientButton("Scan QR code", onClick = { startScan(context, vm) })

        Text("Or type the code", color = NovaColors.TextSecondary)
        OutlinedTextField(
            value = code,
            onValueChange = { code = it.take(9) },
            label = { Text("Pairing code (XXXX-XXXX)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedButton(
            onClick = { vm.onCodeEntered(code) },
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) { Text("Continue") }

        state.error?.let { Text(it, color = NovaColors.Danger) }
    }
}

private fun startScan(context: Context, vm: ChildViewModel) {
    val options = GmsBarcodeScannerOptions.Builder()
        .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
        .build()
    GmsBarcodeScanning.getClient(context, options).startScan()
        .addOnSuccessListener { barcode -> vm.onQrScanned(barcode.rawValue) }
        .addOnCanceledListener { }
        .addOnFailureListener { vm.onScanFailed("Could not open the scanner. Type the code instead.") }
}

@Composable
private fun ConsentScreen(vm: ChildViewModel, state: PairUiState) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Before you connect", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(
            "Please read this. NOVA GUARD is open and visible: nothing runs in secret.",
            color = NovaColors.TextSecondary
        )

        NovaCard {
            Text("Your parent can see", fontWeight = FontWeight.Bold, color = NovaColors.Cyan)
            Bullets(
                "This phone's name",
                "Battery level and whether it is charging",
                "The Wi-Fi name, only if you allow location access",
                "The names and icons of apps installed on this phone, so limits can be set by name",
                "When you are close to, or reach, a time limit",
                "Requests you send for more time"
            )
        }
        NovaCard {
            Text("Your parent can set", fontWeight = FontWeight.Bold, color = NovaColors.Cyan)
            Bullets(
                "Daily time limits for single apps and for the whole phone",
                "Study mode, Sleep mode and other blocked hours",
                "When a limit is reached you will see a screen that explains why"
            )
        }
        NovaCard {
            Text("Never shared", fontWeight = FontWeight.Bold, color = NovaColors.Success)
            Bullets(
                "Messages, photos, passwords or what is on your screen",
                "Your camera or microphone"
            )
            Text(
                "You will always see a notification while NOVA GUARD is running, and you can disconnect from the home screen.",
                color = NovaColors.TextSecondary
            )
        }

        OutlinedTextField(
            value = state.deviceName,
            onValueChange = vm::setDeviceName,
            label = { Text("Name your parent will see for this phone") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        state.error?.let { Text(it, color = NovaColors.Danger) }

        GradientButton(
            text = if (state.busy) "Connecting..." else "I understand, connect",
            onClick = vm::confirmPairing,
            enabled = !state.busy
        )
        OutlinedButton(
            onClick = vm::cancelConsent,
            enabled = !state.busy,
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) { Text("Cancel") }
    }
}

@Composable
private fun Bullets(vararg lines: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        lines.forEach { line ->
            Row {
                Text("•  ", color = NovaColors.Cyan)
                Text(line)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Home (paired)
// ---------------------------------------------------------------------------------------------

@Composable
private fun HomeScreen(vm: ChildViewModel) {
    val context = LocalContext.current
    val link by vm.link.collectAsStateWithLifecycle()
    val settings by vm.limits.collectAsStateWithLifecycle()
    val usage by vm.usage.collectAsStateWithLifecycle()
    val permissions by vm.permissions.collectAsStateWithLifecycle()
    var confirmDisconnect by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.refreshPermissions()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { vm.refreshPermissions() }
    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { vm.refreshPermissions() }
    val deviceAdminLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { vm.refreshPermissions() }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("NOVA GUARD", color = NovaColors.Cyan, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Text(link?.deviceName.orEmpty(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)

        if (!vm.backendConfigured) {
            StatusPill("Server not set up", NovaColors.Danger)
        } else if (permissions.enforcementReady) {
            StatusPill("Connected and protecting", NovaColors.Success)
        } else {
            StatusPill("Connected, setup needed", NovaColors.Warning)
        }

        NovaCard {
            Text("Setup", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            SetupRow(
                title = "Usage access",
                description = "Lets NOVA GUARD count time spent in each app. Required.",
                done = permissions.usageAccess,
                actionLabel = "Allow",
                onAction = { Permissions.openUsageAccessSettings(context) }
            )
            SetupRow(
                title = "Time-limit screen",
                description = "Turn on \"NOVA GUARD time limits\" in Accessibility so the \"time is up\" screen can appear. It only sees which app is open, never your content. Required.",
                done = permissions.accessibility,
                actionLabel = "Turn on",
                onAction = { Permissions.openAccessibilitySettings(context) }
            )
            if (Build.VERSION.SDK_INT >= 33) {
                SetupRow(
                    title = "Notifications",
                    description = "Shows the \"NOVA GUARD is active\" notice and time warnings.",
                    done = permissions.notifications,
                    actionLabel = "Allow",
                    onAction = { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                )
            }
            SetupRow(
                title = "Keep running",
                description = "Stops the phone from putting NOVA GUARD to sleep. Optional but recommended.",
                done = permissions.batteryUnrestricted,
                actionLabel = "Open",
                onAction = { Permissions.openBatterySettings(context) }
            )
            SetupRow(
                title = "Wi-Fi name",
                description = "Lets your parent see which Wi-Fi you are on. Optional.",
                done = permissions.location,
                actionLabel = "Allow",
                onAction = { locationLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION) }
            )
            SetupRow(
                title = "Uninstall protection",
                description = "Removing this app will ask to turn this off first. Your parent is " +
                    "told if you turn it off. You can always turn it off. Optional.",
                done = permissions.deviceAdmin,
                actionLabel = "Turn on",
                onAction = {
                    deviceAdminLauncher.launch(Permissions.deviceAdminIntent(context))
                }
            )
        }

        NovaCard {
            Text("Today's limits", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            if (!settings.masterEnabled) {
                Text("No limits are active right now.", color = NovaColors.TextSecondary)
            } else {
                settings.deviceDailyLimitMinutes?.let { limit ->
                    UsageRow("Phone time", usage.deviceMillis, limit)
                }
                settings.appLimits.filter { it.enabled }.forEach { app ->
                    UsageRow(app.appLabel, usage.perAppMillis[app.packageName] ?: 0L, app.dailyLimitMinutes)
                }
                if (settings.studyMode.enabled) {
                    Text(
                        "Study mode: ${clock(settings.studyMode.window.startMinuteOfDay)} - ${clock(settings.studyMode.window.endMinuteOfDay)}",
                        color = NovaColors.TextSecondary
                    )
                }
                if (settings.sleepMode.enabled) {
                    Text(
                        "Sleep mode: ${clock(settings.sleepMode.window.startMinuteOfDay)} - ${clock(settings.sleepMode.window.endMinuteOfDay)}",
                        color = NovaColors.TextSecondary
                    )
                }
                settings.customSchedules.filter { it.enabled }.forEach { s ->
                    Text(
                        "${s.name}: ${clock(s.window.startMinuteOfDay)} - ${clock(s.window.endMinuteOfDay)}",
                        color = NovaColors.TextSecondary
                    )
                }
                if (!permissions.usageAccess) {
                    Text("Allow usage access above to see how much time is used.", color = NovaColors.Warning)
                }
            }
        }

        NovaCard {
            Text("What your parent sees", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Bullets(
                "Phone name, battery and charging",
                "Wi-Fi name (only if allowed above)",
                "When you reach or near a limit",
                "Your requests for more time"
            )
            Text("Never: messages, photos, passwords, screen, camera or microphone.", color = NovaColors.TextSecondary)
        }

        OutlinedButton(
            onClick = { confirmDisconnect = true },
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) { Text("Disconnect from parent", color = NovaColors.Danger) }
        Spacer(Modifier.height(8.dp))
    }

    if (confirmDisconnect) {
        AlertDialog(
            onDismissRequest = { confirmDisconnect = false },
            title = { Text("Disconnect?") },
            text = { Text("Your parent will be told, and time limits will stop on this phone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDisconnect = false
                    vm.unpair()
                }) { Text("Disconnect", color = NovaColors.Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmDisconnect = false }) { Text("Stay connected") } }
        )
    }
}

@Composable
private fun SetupRow(
    title: String,
    description: String,
    done: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(description, color = NovaColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
        if (done) {
            StatusPill("Done", NovaColors.Success)
        } else {
            OutlinedButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
private fun UsageRow(label: String, usedMillis: Long, limitMinutes: Int) {
    val usedMinutes = (usedMillis / 60_000L).toInt()
    val fraction = if (limitMinutes <= 0) 1f else (usedMillis.toFloat() / (limitMinutes * 60_000f)).coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontWeight = FontWeight.SemiBold)
            Text("$usedMinutes / $limitMinutes min", color = NovaColors.TextSecondary)
        }
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth(),
            color = if (fraction >= 1f) NovaColors.Danger else NovaColors.Cyan,
            trackColor = NovaColors.Outline
        )
    }
}

private fun clock(minuteOfDay: Int): String = "%02d:%02d".format(minuteOfDay / 60, minuteOfDay % 60)
