package com.aegis.vpn.vpn

import com.aegis.vpn.model.DnsProvider
import com.aegis.vpn.model.DnsQueryLog
import com.aegis.vpn.model.VpnMode
import com.aegis.vpn.model.VpnStats
import com.aegis.vpn.model.VpnStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

object VpnStateHolder {
    private val logIdCounter = AtomicLong(1L)

    private val _status = MutableStateFlow(VpnStatus.DISCONNECTED)
    val status: StateFlow<VpnStatus> = _status.asStateFlow()

    private val _mode = MutableStateFlow(VpnMode.ENCRYPTED_DNS)
    val mode: StateFlow<VpnMode> = _mode.asStateFlow()

    private val _dnsProvider = MutableStateFlow(DnsProvider.CLOUDFLARE)
    val dnsProvider: StateFlow<DnsProvider> = _dnsProvider.asStateFlow()

    private val _stats = MutableStateFlow(VpnStats())
    val stats: StateFlow<VpnStats> = _stats.asStateFlow()

    private val _dnsLogs = MutableStateFlow<List<DnsQueryLog>>(emptyList())
    val dnsLogs: StateFlow<List<DnsQueryLog>> = _dnsLogs.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    fun setStatus(status: VpnStatus, error: String? = null) {
        _status.value = status
        _errorMessage.value = error
        if (status == VpnStatus.DISCONNECTED) {
            _stats.value = VpnStats()
        } else if (status == VpnStatus.CONNECTED && _stats.value.connectedSinceMs == 0L) {
            _stats.update { it.copy(connectedSinceMs = System.currentTimeMillis()) }
        }
    }

    fun setMode(mode: VpnMode) {
        _mode.value = mode
    }

    fun setDnsProvider(provider: DnsProvider) {
        _dnsProvider.value = provider
    }

    fun updateTrafficStats(rxBytes: Long, txBytes: Long, lastHandshakeMs: Long = 0L) {
        _stats.update {
            it.copy(
                rxBytes = rxBytes,
                txBytes = txBytes,
                lastHandshakeMs = if (lastHandshakeMs > 0L) lastHandshakeMs else it.lastHandshakeMs
            )
        }
    }

    fun recordDnsQuery(
        domain: String,
        queryType: String,
        latencyMs: Long,
        txBytesDelta: Long,
        rxBytesDelta: Long,
        ok: Boolean
    ) {
        _stats.update {
            it.copy(
                queriesHandled = it.queriesHandled + 1L,
                txBytes = it.txBytes + txBytesDelta,
                rxBytes = it.rxBytes + rxBytesDelta
            )
        }
        val entry = DnsQueryLog(
            id = logIdCounter.getAndIncrement(),
            timestampMs = System.currentTimeMillis(),
            domain = domain,
            queryType = queryType,
            latencyMs = latencyMs,
            ok = ok
        )
        _dnsLogs.update { current ->
            (listOf(entry) + current).take(50)
        }
    }

    fun clearLogs() {
        _dnsLogs.value = emptyList()
    }
}
