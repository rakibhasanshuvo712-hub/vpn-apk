package com.aegis.vpn.model

enum class VpnMode(val label: String) {
    ENCRYPTED_DNS("Encrypted DNS"),
    WIREGUARD("WireGuard Tunnel")
}

enum class VpnStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR
}

enum class DnsProvider(
    val displayName: String,
    val subtitle: String,
    val dohUrl: String
) {
    CLOUDFLARE("Cloudflare", "1.1.1.1 • Fast & Private", "https://1.1.1.1/dns-query"),
    ADGUARD("AdGuard DNS", "94.140.14.14 • Blocks Ads & Trackers", "https://94.140.14.14/dns-query"),
    GOOGLE("Google Public DNS", "8.8.8.8 • Global Anycast", "https://8.8.8.8/dns-query"),
    QUAD9("Quad9", "9.9.9.9 • Malware Blocking", "https://9.9.9.9/dns-query")
}

data class WireGuardProfile(
    val id: String,
    val name: String,
    val configText: String,
    val endpoint: String = "",
    val address: String = ""
)

data class DnsQueryLog(
    val id: Long,
    val timestampMs: Long,
    val domain: String,
    val queryType: String,
    val latencyMs: Long,
    val ok: Boolean
)

data class VpnStats(
    val rxBytes: Long = 0L,
    val txBytes: Long = 0L,
    val queriesHandled: Long = 0L,
    val connectedSinceMs: Long = 0L,
    val lastHandshakeMs: Long = 0L
)
