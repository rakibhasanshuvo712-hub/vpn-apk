# Aegis VPN

Android VPN client built with Kotlin, Jetpack Compose (Material 3), `VpnService`, and WireGuard (`com.wireguard.android:tunnel`).

## Features
- **Encrypted DNS Mode (1-Tap):** Local `VpnService` TUN interface that intercepts IPv4 UDP DNS queries and forwards them over DNS-over-HTTPS (Cloudflare, AdGuard DNS, Google, Quad9) with a live query log.
- **WireGuard® Tunnel Mode:** Import `.conf` files, paste/edit configs, generate Curve25519 keypairs in-app, and view live Rx/Tx stats.
- **APK:** Prebuilt signed APK available at [`AegisVPN.apk`](AegisVPN.apk) (Android 7.0+ / API 24+).
