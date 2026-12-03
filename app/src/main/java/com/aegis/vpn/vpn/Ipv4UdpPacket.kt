package com.aegis.vpn.vpn

/**
 * Lightweight IPv4 + UDP packet parser and response builder for TUN-based DNS interception.
 */
data class Ipv4UdpPacket(
    val srcIp: ByteArray,
    val dstIp: ByteArray,
    val srcPort: Int,
    val dstPort: Int,
    val payload: ByteArray
) {
    companion object {
        private const val IP_PROTO_UDP = 17
        private const val MIN_IPV4_HEADER = 20
        private const val UDP_HEADER_SIZE = 8

        fun parse(raw: ByteArray, length: Int): Ipv4UdpPacket? {
            if (length < MIN_IPV4_HEADER + UDP_HEADER_SIZE) return null

            val versionAndIhl = raw[0].toInt() and 0xFF
            val version = versionAndIhl ushr 4
            if (version != 4) return null

            val ihlBytes = (versionAndIhl and 0x0F) * 4
            if (ihlBytes < MIN_IPV4_HEADER || length < ihlBytes + UDP_HEADER_SIZE) return null

            val protocol = raw[9].toInt() and 0xFF
            if (protocol != IP_PROTO_UDP) return null

            val totalLength = ((raw[2].toInt() and 0xFF) shl 8) or (raw[3].toInt() and 0xFF)
            val effectiveLen = minOf(length, totalLength)
            if (effectiveLen < ihlBytes + UDP_HEADER_SIZE) return null

            val srcIp = raw.copyOfRange(12, 16)
            val dstIp = raw.copyOfRange(16, 20)

            val udpOffset = ihlBytes
            val srcPort = ((raw[udpOffset].toInt() and 0xFF) shl 8) or (raw[udpOffset + 1].toInt() and 0xFF)
            val dstPort = ((raw[udpOffset + 2].toInt() and 0xFF) shl 8) or (raw[udpOffset + 3].toInt() and 0xFF)
            val udpLength = ((raw[udpOffset + 4].toInt() and 0xFF) shl 8) or (raw[udpOffset + 5].toInt() and 0xFF)

            val payloadOffset = udpOffset + UDP_HEADER_SIZE
            val payloadLength = minOf(udpLength - UDP_HEADER_SIZE, effectiveLen - payloadOffset)
            if (payloadLength <= 0) return null

            val payload = raw.copyOfRange(payloadOffset, payloadOffset + payloadLength)
            return Ipv4UdpPacket(
                srcIp = srcIp,
                dstIp = dstIp,
                srcPort = srcPort,
                dstPort = dstPort,
                payload = payload
            )
        }

        fun buildUdpResponse(request: Ipv4UdpPacket, responsePayload: ByteArray): ByteArray {
            val ipHeaderLen = MIN_IPV4_HEADER
            val udpLen = UDP_HEADER_SIZE + responsePayload.size
            val totalLen = ipHeaderLen + udpLen
            val out = ByteArray(totalLen)

            // IPv4 Header
            out[0] = 0x45.toByte() // Version 4, IHL 5 (20 bytes)
            out[1] = 0x00 // DSCP / ECN
            out[2] = ((totalLen ushr 8) and 0xFF).toByte()
            out[3] = (totalLen and 0xFF).toByte()
            out[4] = 0x00 // Identification
            out[5] = 0x01
            out[6] = 0x40 // Don't Fragment
            out[7] = 0x00
            out[8] = 64.toByte() // TTL
            out[9] = IP_PROTO_UDP.toByte()
            // Checksum [10..11] filled below
            System.arraycopy(request.dstIp, 0, out, 12, 4) // Src = original Dst
            System.arraycopy(request.srcIp, 0, out, 16, 4) // Dst = original Src

            val ipChecksum = computeChecksum(out, 0, ipHeaderLen)
            out[10] = ((ipChecksum ushr 8) and 0xFF).toByte()
            out[11] = (ipChecksum and 0xFF).toByte()

            // UDP Header
            val udpOffset = ipHeaderLen
            out[udpOffset] = ((request.dstPort ushr 8) and 0xFF).toByte()
            out[udpOffset + 1] = (request.dstPort and 0xFF).toByte()
            out[udpOffset + 2] = ((request.srcPort ushr 8) and 0xFF).toByte()
            out[udpOffset + 3] = (request.srcPort and 0xFF).toByte()
            out[udpOffset + 4] = ((udpLen ushr 8) and 0xFF).toByte()
            out[udpOffset + 5] = (udpLen and 0xFF).toByte()

            System.arraycopy(responsePayload, 0, out, udpOffset + UDP_HEADER_SIZE, responsePayload.size)

            val udpChecksum = computeUdpChecksum(
                srcIp = request.dstIp,
                dstIp = request.srcIp,
                udpPacket = out,
                udpOffset = udpOffset,
                udpLen = udpLen
            )
            out[udpOffset + 6] = ((udpChecksum ushr 8) and 0xFF).toByte()
            out[udpOffset + 7] = (udpChecksum and 0xFF).toByte()

            return out
        }

        fun computeChecksum(buf: ByteArray, offset: Int, length: Int): Int {
            var sum = 0L
            var i = offset
            val end = offset + length
            while (i + 1 < end) {
                val word = ((buf[i].toInt() and 0xFF) shl 8) or (buf[i + 1].toInt() and 0xFF)
                sum += word
                i += 2
            }
            if (i < end) {
                sum += (buf[i].toInt() and 0xFF) shl 8
            }
            while ((sum ushr 16) != 0L) {
                sum = (sum and 0xFFFFL) + (sum ushr 16)
            }
            return (sum.inv() and 0xFFFFL).toInt()
        }

        private fun computeUdpChecksum(
            srcIp: ByteArray,
            dstIp: ByteArray,
            udpPacket: ByteArray,
            udpOffset: Int,
            udpLen: Int
        ): Int {
            var sum = 0L
            // Pseudo-header: srcIp (4), dstIp (4), zero + proto (2), udpLen (2)
            for (i in 0 until 4 step 2) {
                sum += ((srcIp[i].toInt() and 0xFF) shl 8) or (srcIp[i + 1].toInt() and 0xFF)
                sum += ((dstIp[i].toInt() and 0xFF) shl 8) or (dstIp[i + 1].toInt() and 0xFF)
            }
            sum += IP_PROTO_UDP
            sum += udpLen

            var i = udpOffset
            val end = udpOffset + udpLen
            while (i + 1 < end) {
                if (i != udpOffset + 6) {
                    val word = ((udpPacket[i].toInt() and 0xFF) shl 8) or (udpPacket[i + 1].toInt() and 0xFF)
                    sum += word
                }
                i += 2
            }
            if (i < end) {
                sum += (udpPacket[i].toInt() and 0xFF) shl 8
            }
            while ((sum ushr 16) != 0L) {
                sum = (sum and 0xFFFFL) + (sum ushr 16)
            }
            val result = (sum.inv() and 0xFFFFL).toInt()
            return if (result == 0) 0xFFFF else result
        }

        fun extractDnsQueryInfo(dnsPayload: ByteArray): Pair<String, String> {
            if (dnsPayload.size < 13) return "unknown" to "?"
            var pos = 12
            val labels = mutableListOf<String>()
            while (pos < dnsPayload.size) {
                val len = dnsPayload[pos].toInt() and 0xFF
                if (len == 0) {
                    pos++
                    break
                }
                if ((len and 0xC0) == 0xC0) {
                    pos += 2
                    break
                }
                pos++
                if (pos + len > dnsPayload.size) break
                labels.add(String(dnsPayload, pos, len, Charsets.US_ASCII))
                pos += len
            }
            val domain = if (labels.isEmpty()) "root" else labels.joinToString(".")
            val qtypeCode = if (pos + 1 < dnsPayload.size) {
                ((dnsPayload[pos].toInt() and 0xFF) shl 8) or (dnsPayload[pos + 1].toInt() and 0xFF)
            } else {
                0
            }
            val qtype = when (qtypeCode) {
                1 -> "A"
                28 -> "AAAA"
                5 -> "CNAME"
                16 -> "TXT"
                65 -> "HTTPS"
                12 -> "PTR"
                15 -> "MX"
                33 -> "SRV"
                else -> "TYPE$qtypeCode"
            }
            return domain to qtype
        }
    }
}
