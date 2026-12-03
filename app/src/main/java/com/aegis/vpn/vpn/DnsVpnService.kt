package com.aegis.vpn.vpn

import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import com.aegis.vpn.model.DnsProvider
import com.aegis.vpn.model.VpnStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.InetAddress
import java.net.Socket
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory

class DnsVpnService : VpnService() {

    companion object {
        const val ACTION_START = "com.aegis.vpn.action.START_DNS"
        const val ACTION_STOP = "com.aegis.vpn.action.STOP_DNS"
        private const val TUN_ADDRESS = "10.88.0.2"
        private const val TUN_DNS = "10.88.0.1"
        private const val MTU = 1500
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tunnelJob: Job? = null
    private var tunInterface: ParcelFileDescriptor? = null
    private val writeLock = Any()

    private val protectedSocketFactory = object : SocketFactory() {
        private val delegate = getDefault()

        private fun protectSocket(socket: Socket): Socket {
            protect(socket)
            return socket
        }

        override fun createSocket(): Socket = protectSocket(delegate.createSocket())
        override fun createSocket(host: String?, port: Int): Socket =
            protectSocket(delegate.createSocket(host, port))

        override fun createSocket(
            host: String?,
            port: Int,
            localHost: InetAddress?,
            localPort: Int
        ): Socket = protectSocket(delegate.createSocket(host, port, localHost, localPort))

        override fun createSocket(host: InetAddress?, port: Int): Socket =
            protectSocket(delegate.createSocket(host, port))

        override fun createSocket(
            address: InetAddress?,
            port: Int,
            localAddress: InetAddress?,
            localPort: Int
        ): Socket = protectSocket(delegate.createSocket(address, port, localAddress, localPort))
    }

    private val dohClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .socketFactory(protectedSocketFactory)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .writeTimeout(5, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopVpn()
                return START_NOT_STICKY
            }
            else -> {
                startVpn()
                return START_STICKY
            }
        }
    }

    private fun startVpn() {
        if (tunnelJob?.isActive == true) return

        VpnStateHolder.setStatus(VpnStatus.CONNECTING)

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, DnsVpnService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val provider = VpnStateHolder.dnsProvider.value
        startForeground(
            NotificationHelper.NOTIFICATION_ID,
            NotificationHelper.buildVpnNotification(
                context = this,
                title = "Aegis VPN • Encrypted DNS",
                subtitle = "Connected via ${provider.displayName} (DoH)",
                stopIntent = stopIntent
            )
        )

        try {
            val builder = Builder()
                .setSession("Aegis Encrypted DNS")
                .setMtu(MTU)
                .addAddress(TUN_ADDRESS, 32)
                .addDnsServer(TUN_DNS)
                .addRoute(TUN_DNS, 32)

            runCatching { builder.addDisallowedApplication(packageName) }

            val tun = builder.establish()
            if (tun == null) {
                VpnStateHolder.setStatus(VpnStatus.ERROR, "VPN permission was revoked or unavailable.")
                stopSelf()
                return
            }

            tunInterface = tun
            VpnStateHolder.setStatus(VpnStatus.CONNECTED)

            tunnelJob = serviceScope.launch {
                runTunnelLoop(tun)
            }
        } catch (e: Exception) {
            VpnStateHolder.setStatus(VpnStatus.ERROR, e.message ?: "Failed to start DNS VPN")
            stopVpn()
        }
    }

    private fun runTunnelLoop(tun: ParcelFileDescriptor) {
        val input = FileInputStream(tun.fileDescriptor)
        val output = FileOutputStream(tun.fileDescriptor)
        val buffer = ByteArray(MTU)

        while (serviceScope.isActive && tunInterface != null) {
            val length = try {
                input.read(buffer)
            } catch (_: Exception) {
                break
            }
            if (length <= 0) continue

            val packet = Ipv4UdpPacket.parse(buffer, length) ?: continue
            if (packet.dstPort != 53) continue

            serviceScope.launch {
                handleDnsPacket(packet, output)
            }
        }
    }

    private fun handleDnsPacket(packet: Ipv4UdpPacket, output: FileOutputStream) {
        val startNs = System.nanoTime()
        val (domain, qtype) = Ipv4UdpPacket.extractDnsQueryInfo(packet.payload)
        val provider = VpnStateHolder.dnsProvider.value

        val responseBytes = resolveOverDoh(provider, packet.payload)
        val latencyMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs)

        if (responseBytes != null) {
            val responsePacket = Ipv4UdpPacket.buildUdpResponse(packet, responseBytes)
            synchronized(writeLock) {
                runCatching { output.write(responsePacket) }
            }
            VpnStateHolder.recordDnsQuery(
                domain = domain,
                queryType = qtype,
                latencyMs = latencyMs,
                txBytesDelta = packet.payload.size.toLong(),
                rxBytesDelta = responseBytes.size.toLong(),
                ok = true
            )
        } else {
            VpnStateHolder.recordDnsQuery(
                domain = domain,
                queryType = qtype,
                latencyMs = latencyMs,
                txBytesDelta = packet.payload.size.toLong(),
                rxBytesDelta = 0L,
                ok = false
            )
        }
    }

    private fun resolveOverDoh(provider: DnsProvider, dnsQuery: ByteArray): ByteArray? {
        return try {
            val mediaType = "application/dns-message".toMediaType()
            val request = Request.Builder()
                .url(provider.dohUrl)
                .header("Accept", "application/dns-message")
                .post(dnsQuery.toRequestBody(mediaType))
                .build()

            dohClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    response.body?.bytes()
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun stopVpn() {
        tunnelJob?.cancel()
        tunnelJob = null
        runCatching { tunInterface?.close() }
        tunInterface = null
        VpnStateHolder.setStatus(VpnStatus.DISCONNECTED)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onRevoke() {
        stopVpn()
        super.onRevoke()
    }

    override fun onDestroy() {
        tunnelJob?.cancel()
        runCatching { tunInterface?.close() }
        serviceScope.cancel()
        super.onDestroy()
    }
}
