package com.aegis.vpn

import com.aegis.vpn.vpn.Ipv4UdpPacket
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class Ipv4UdpPacketTest {

    @Test
    fun parseAndBuildUdpResponse_roundTripPreservesEndpointsAndChecksums() {
        val dnsQuery = byteArrayOf(
            0x12, 0x34, 0x01, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
            0x07, 'e'.code.toByte(), 'x'.code.toByte(), 'a'.code.toByte(), 'm'.code.toByte(),
            'p'.code.toByte(), 'l'.code.toByte(), 'e'.code.toByte(),
            0x03, 'c'.code.toByte(), 'o'.code.toByte(), 'm'.code.toByte(), 0x00,
            0x00, 0x01, 0x00, 0x01
        )
        val req = Ipv4UdpPacket(
            srcIp = byteArrayOf(10, 88, 0, 2),
            dstIp = byteArrayOf(10, 88, 0, 1),
            srcPort = 54321,
            dstPort = 53,
            payload = dnsQuery
        )

        // Build response from req (which swaps src/dst) and parse it back
        val rawPacket = Ipv4UdpPacket.buildUdpResponse(req, dnsQuery)
        val parsed = Ipv4UdpPacket.parse(rawPacket, rawPacket.size)

        assertNotNull(parsed)
        assertArrayEquals(byteArrayOf(10, 88, 0, 1), parsed!!.srcIp)
        assertArrayEquals(byteArrayOf(10, 88, 0, 2), parsed.dstIp)
        assertEquals(53, parsed.srcPort)
        assertEquals(54321, parsed.dstPort)
        assertArrayEquals(dnsQuery, parsed.payload)

        // Verify IPv4 header checksum validates to 0
        val ipChecksumResult = Ipv4UdpPacket.computeChecksum(rawPacket, 0, 20)
        assertEquals(0, ipChecksumResult)
    }

    @Test
    fun extractDnsQueryInfo_parsesDomainAndQtype() {
        val dnsQuery = byteArrayOf(
            0x12, 0x34, 0x01, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
            0x03, 'w'.code.toByte(), 'w'.code.toByte(), 'w'.code.toByte(),
            0x06, 'g'.code.toByte(), 'o'.code.toByte(), 'o'.code.toByte(), 'g'.code.toByte(), 'l'.code.toByte(), 'e'.code.toByte(),
            0x03, 'c'.code.toByte(), 'o'.code.toByte(), 'm'.code.toByte(),
            0x00,
            0x00, 0x1C, // AAAA (28)
            0x00, 0x01
        )
        val (domain, qtype) = Ipv4UdpPacket.extractDnsQueryInfo(dnsQuery)
        assertEquals("www.google.com", domain)
        assertEquals("AAAA", qtype)
    }

    @Test
    fun parse_rejectsTruncatedOrNonIpv4Packets() {
        assertNull(Ipv4UdpPacket.parse(ByteArray(10), 10))
        val ipv6 = ByteArray(40).apply { this[0] = 0x60 }
        assertNull(Ipv4UdpPacket.parse(ipv6, ipv6.size))
    }
}
