package com.aegis.vpn.ui

import android.app.Application
import android.content.Intent
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aegis.vpn.data.ProfileRepository
import com.aegis.vpn.model.DnsProvider
import com.aegis.vpn.model.VpnMode
import com.aegis.vpn.model.VpnStatus
import com.aegis.vpn.model.WireGuardProfile
import com.aegis.vpn.vpn.DnsVpnService
import com.aegis.vpn.vpn.VpnStateHolder
import com.aegis.vpn.vpn.WireGuardManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = ProfileRepository(application)
    private val wgManager = WireGuardManager(application)

    val status = VpnStateHolder.status
    val mode = VpnStateHolder.mode
    val dnsProvider = VpnStateHolder.dnsProvider
    val stats = VpnStateHolder.stats
    val dnsLogs = VpnStateHolder.dnsLogs
    val errorMessage = VpnStateHolder.errorMessage

    private val _profiles = MutableStateFlow<List<WireGuardProfile>>(emptyList())
    val profiles: StateFlow<List<WireGuardProfile>> = _profiles.asStateFlow()

    private val _selectedProfileId = MutableStateFlow<String?>(null)
    val selectedProfileId: StateFlow<String?> = _selectedProfileId.asStateFlow()

    private val _elapsedSeconds = MutableStateFlow(0L)
    val elapsedSeconds: StateFlow<Long> = _elapsedSeconds.asStateFlow()

    init {
        VpnStateHolder.setMode(repo.getVpnMode())
        VpnStateHolder.setDnsProvider(repo.getDnsProvider())
        val loaded = repo.loadProfiles()
        _profiles.value = loaded
        val savedId = repo.getSelectedProfileId()
        _selectedProfileId.value = loaded.firstOrNull { it.id == savedId }?.id ?: loaded.firstOrNull()?.id

        viewModelScope.launch {
            while (isActive) {
                val s = status.value
                val since = stats.value.connectedSinceMs
                _elapsedSeconds.value = if (s == VpnStatus.CONNECTED && since > 0L) {
                    maxOf(0L, (System.currentTimeMillis() - since) / 1000L)
                } else {
                    0L
                }
                delay(1000L)
            }
        }
    }

    fun selectMode(newMode: VpnMode) {
        if (status.value == VpnStatus.CONNECTED || status.value == VpnStatus.CONNECTING) {
            return
        }
        VpnStateHolder.setMode(newMode)
        repo.setVpnMode(newMode)
    }

    fun selectDnsProvider(provider: DnsProvider) {
        VpnStateHolder.setDnsProvider(provider)
        repo.setDnsProvider(provider)
    }

    fun selectProfile(id: String) {
        _selectedProfileId.value = id
        repo.setSelectedProfileId(id)
    }

    fun addOrUpdateProfile(name: String, configText: String, existingId: String? = null): Result<WireGuardProfile> {
        val validation = WireGuardManager.validateConfig(configText)
        if (validation.isFailure) {
            return Result.failure(validation.exceptionOrNull() ?: IllegalArgumentException("Invalid WireGuard config"))
        }
        val (address, endpoint) = WireGuardManager.extractSummary(configText)
        val profile = WireGuardProfile(
            id = existingId ?: UUID.randomUUID().toString(),
            name = name.ifBlank { "WireGuard Tunnel" },
            configText = configText.trim(),
            endpoint = endpoint,
            address = address
        )
        val updated = if (existingId != null) {
            _profiles.value.map { if (it.id == existingId) profile else it }
        } else {
            _profiles.value + profile
        }
        _profiles.value = updated
        repo.saveProfiles(updated)
        selectProfile(profile.id)
        return Result.success(profile)
    }

    fun deleteProfile(id: String) {
        val updated = _profiles.value.filterNot { it.id == id }
        _profiles.value = updated
        repo.saveProfiles(updated)
        if (_selectedProfileId.value == id) {
            val next = updated.firstOrNull()?.id
            _selectedProfileId.value = next
            repo.setSelectedProfileId(next)
        }
    }

    fun connect() {
        val ctx = getApplication<Application>()
        when (mode.value) {
            VpnMode.ENCRYPTED_DNS -> {
                val intent = Intent(ctx, DnsVpnService::class.java).apply {
                    action = DnsVpnService.ACTION_START
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ctx.startForegroundService(intent)
                } else {
                    ctx.startService(intent)
                }
            }
            VpnMode.WIREGUARD -> {
                val profile = _profiles.value.firstOrNull { it.id == _selectedProfileId.value }
                if (profile == null) {
                    VpnStateHolder.setStatus(
                        VpnStatus.ERROR,
                        "Import or create a WireGuard profile first."
                    )
                    return
                }
                viewModelScope.launch {
                    wgManager.connect(profile)
                }
            }
        }
    }

    fun disconnect() {
        val ctx = getApplication<Application>()
        when (mode.value) {
            VpnMode.ENCRYPTED_DNS -> {
                val intent = Intent(ctx, DnsVpnService::class.java).apply {
                    action = DnsVpnService.ACTION_STOP
                }
                ctx.startService(intent)
            }
            VpnMode.WIREGUARD -> {
                viewModelScope.launch {
                    wgManager.disconnect()
                }
            }
        }
    }

    fun clearLogs() = VpnStateHolder.clearLogs()
}
