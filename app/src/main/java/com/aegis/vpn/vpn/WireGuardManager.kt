package com.aegis.vpn.vpn

import android.content.Context
import com.aegis.vpn.model.VpnStatus
import com.aegis.vpn.model.WireGuardProfile
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import com.wireguard.crypto.KeyPair
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.StringReader

class WireGuardManager(context: Context) {

    private val appContext = context.applicationContext
    private val backend: GoBackend by lazy { GoBackend(appContext) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var statsJob: Job? = null

    private val tunnel = object : Tunnel {
        override fun getName(): String = "aegis_wg"

        override fun onStateChange(newState: Tunnel.State) {
            when (newState) {
                Tunnel.State.UP -> VpnStateHolder.setStatus(VpnStatus.CONNECTED)
                Tunnel.State.DOWN -> VpnStateHolder.setStatus(VpnStatus.DISCONNECTED)
                Tunnel.State.TOGGLE -> Unit
            }
        }
    }

    suspend fun connect(profile: WireGuardProfile): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            VpnStateHolder.setStatus(VpnStatus.CONNECTING)
            val config = Config.parse(BufferedReader(StringReader(profile.configText)))
            backend.setState(tunnel, Tunnel.State.UP, config)
            VpnStateHolder.setStatus(VpnStatus.CONNECTED)
            startStatsPolling()
            Unit
        }.onFailure { err ->
            VpnStateHolder.setStatus(VpnStatus.ERROR, err.message ?: "WireGuard connection failed")
        }
    }

    suspend fun disconnect(): Result<Unit> = withContext(Dispatchers.IO) {
        statsJob?.cancel()
        statsJob = null
        runCatching {
            backend.setState(tunnel, Tunnel.State.DOWN, null)
            VpnStateHolder.setStatus(VpnStatus.DISCONNECTED)
            Unit
        }
    }

    private fun startStatsPolling() {
        statsJob?.cancel()
        statsJob = scope.launch {
            while (isActive) {
                runCatching {
                    val stats = backend.getStatistics(tunnel)
                    val latestHandshake = stats.peers().maxOfOrNull { peer ->
                        stats.peer(peer)?.latestHandshakeEpochMillis ?: 0L
                    } ?: 0L
                    VpnStateHolder.updateTrafficStats(
                        rxBytes = stats.totalRx(),
                        txBytes = stats.totalTx(),
                        lastHandshakeMs = latestHandshake
                    )
                }
                delay(1000L)
            }
        }
    }

    companion object {
        fun generateKeyPair(): Pair<String, String> {
            val kp = KeyPair()
            return kp.privateKey.toBase64() to kp.publicKey.toBase64()
        }

        fun validateConfig(configText: String): Result<Config> = runCatching {
            Config.parse(BufferedReader(StringReader(configText)))
        }

        fun extractSummary(configText: String): Pair<String, String> {
            var address = ""
            var endpoint = ""
            configText.lineSequence().forEach { rawLine ->
                val line = rawLine.trim()
                if (line.startsWith("Address", ignoreCase = true) && line.contains("=")) {
                    address = line.substringAfter("=").trim()
                } else if (line.startsWith("Endpoint", ignoreCase = true) && line.contains("=")) {
                    endpoint = line.substringAfter("=").trim()
                }
            }
            return address to endpoint
        }
    }
}
