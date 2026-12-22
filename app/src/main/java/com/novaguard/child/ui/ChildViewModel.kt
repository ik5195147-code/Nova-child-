package com.novaguard.child.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.novaguard.child.NovaChildApp
import com.novaguard.child.data.local.ChildLink
import com.novaguard.child.data.remote.ClaimResult
import com.novaguard.child.domain.enforcement.UsageSnapshot
import com.novaguard.child.domain.model.AppLimitSettings
import com.novaguard.child.domain.model.PairingTarget
import com.novaguard.child.sync.SyncForegroundService
import com.novaguard.child.util.DeviceInfo
import com.novaguard.child.util.PermissionState
import com.novaguard.child.util.Permissions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PairUiState(
    val pending: PairingTarget? = null,
    val deviceName: String = DeviceInfo.defaultDeviceName(),
    val busy: Boolean = false,
    val error: String? = null
)

class ChildViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as NovaChildApp).container

    val link: StateFlow<ChildLink?> = container.prefs.link
    val limits: StateFlow<AppLimitSettings> = container.prefs.limits
    val backendConfigured: Boolean get() = container.backend.isConfigured

    private val _pair = MutableStateFlow(PairUiState())
    val pair: StateFlow<PairUiState> = _pair.asStateFlow()

    private val _permissions = MutableStateFlow(PermissionState())
    val permissions: StateFlow<PermissionState> = _permissions.asStateFlow()

    private val _usage = MutableStateFlow(UsageSnapshot())
    val usage: StateFlow<UsageSnapshot> = _usage.asStateFlow()

    init {
        refreshPermissions()
        viewModelScope.launch {
            while (true) {
                refreshUsage()
                delay(15_000L)
            }
        }
    }

    fun refreshPermissions() {
        _permissions.value = Permissions.read(getApplication<Application>())
    }

    private suspend fun refreshUsage() {
        if (container.prefs.link.value == null || !container.usage.hasAccess()) {
            _usage.value = UsageSnapshot()
            return
        }
        _usage.value = withContext(Dispatchers.Default) { container.usage.snapshot() }
    }

    // ---- Pairing flow --------------------------------------------------------------------

    fun onQrScanned(raw: String?) {
        val target = raw?.let { PairingTarget.fromQrPayload(it) }
        if (target == null) {
            _pair.update { it.copy(error = "That is not a NOVA GUARD pairing code.") }
        } else {
            _pair.update { it.copy(pending = target, error = null) }
        }
    }

    fun onScanFailed(message: String?) {
        _pair.update { it.copy(error = message ?: "Could not open the scanner. Type the code instead.") }
    }

    fun onCodeEntered(raw: String) {
        val code = PairingTarget.normaliseCode(raw)
        if (code == null) {
            _pair.update { it.copy(error = "Enter the 8-character code shown on your parent's phone.") }
        } else {
            _pair.update { it.copy(pending = PairingTarget(null, code), error = null) }
        }
    }

    fun setDeviceName(name: String) = _pair.update { it.copy(deviceName = name.take(40)) }

    fun cancelConsent() = _pair.update { it.copy(pending = null, error = null, busy = false) }

    fun confirmPairing() {
        val state = _pair.value
        val target = state.pending ?: return
        val name = state.deviceName.trim().ifBlank { DeviceInfo.defaultDeviceName() }
        if (state.busy) return
        _pair.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            when (val result = container.backend.claimPairing(target, name)) {
                is ClaimResult.Success -> {
                    val newLink = ChildLink(result.sessionId, name, System.currentTimeMillis())
                    container.prefs.saveLink(newLink)
                    container.syncManager.start()
                    container.syncManager.reportConnected(newLink)
                    SyncForegroundService.start(getApplication<Application>())
                    _pair.update { PairUiState() }
                }
                is ClaimResult.Failure -> {
                    _pair.update { it.copy(busy = false, error = result.message, pending = null) }
                }
            }
        }
    }

    fun unpair() {
        viewModelScope.launch {
            container.syncManager.unpair()
            _usage.value = UsageSnapshot()
        }
    }
}
