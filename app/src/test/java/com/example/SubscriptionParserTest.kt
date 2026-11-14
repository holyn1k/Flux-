package com.example

import com.example.vpn.ProxyProtocol
import com.example.vpn.SubscriptionParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SubscriptionParserTest {

    @Test
    fun `parses base64 subscription with vless trojan socks5 and mtproto`() {
        val rawLinks = listOf(
            "vless://11111111-1111-1111-1111-111111111111@vpn1.example.com:443?type=ws&security=tls&sni=cdn.example.com&path=%2Fws#Finland",
            "trojan://secretpass@vpn2.example.com:443?sni=trojan.example.com#Germany",
            "socks5://user:pass@192.0.2.10:1080#SocksNode",
            "tg://proxy?server=198.51.100.2&port=443&secret=dd00000000000000000000000000000000"
        ).joinToString("\n")
        val b64 = android.util.Base64.encodeToString(rawLinks.toByteArray(), android.util.Base64.NO_WRAP)

        val nodes = SubscriptionParser.parseSubscriptionContent(b64)
        assertEquals(4, nodes.size)
        assertEquals(ProxyProtocol.VLESS, nodes[0].protocol)
        assertEquals("Finland", nodes[0].name)
        assertEquals("ws", nodes[0].network)
        assertEquals("tls", nodes[0].security)
        assertEquals("/ws", nodes[0].wsPath)

        assertEquals(ProxyProtocol.TROJAN, nodes[1].protocol)
        assertEquals("Germany", nodes[1].name)

        assertEquals(ProxyProtocol.SOCKS5, nodes[2].protocol)
        assertEquals("user", nodes[2].username)
        assertEquals("pass", nodes[2].uuidOrPassword)

        assertEquals(ProxyProtocol.MTPROTO, nodes[3].protocol)
        assertEquals("198.51.100.2", nodes[3].host)
    }

    @Test
    fun `parses clash yaml proxies`() {
        val yaml = """
            proxies:
              - name: Warsaw
                type: vless
                server: pl.example.org
                port: 443
                uuid: 22222222-2222-2222-2222-222222222222
                tls: true
                network: ws
                ws-path: /tunnel
        """.trimIndent()

        val nodes = SubscriptionParser.parseSubscriptionContent(yaml)
        assertTrue(nodes.isNotEmpty())
        assertEquals("Warsaw", nodes[0].name)
        assertEquals(ProxyProtocol.VLESS, nodes[0].protocol)
        assertEquals("/tunnel", nodes[0].wsPath)
    }
}
