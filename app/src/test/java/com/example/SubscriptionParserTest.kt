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

    @Test
    fun `parses xray json vnext and singbox hysteria2 tuic wireguard and html links`() {
        val xrayJson = """
            [
              {
                "remarks": "Worker-Xray",
                "outbounds": [
                  {
                    "tag": "proxy",
                    "protocol": "vless",
                    "settings": {
                      "vnext": [
                        {
                          "address": "104.21.10.10",
                          "port": 443,
                          "users": [{ "id": "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa" }]
                        }
                      ]
                    },
                    "streamSettings": {
                      "network": "ws",
                      "security": "tls",
                      "tlsSettings": { "serverName": "worker.example.dev" },
                      "wsSettings": { "path": "/vless", "headers": { "Host": "worker.example.dev" } }
                    }
                  }
                ]
              }
            ]
        """.trimIndent()

        val xrayNodes = SubscriptionParser.parseSubscriptionContent(xrayJson)
        assertEquals(1, xrayNodes.size)
        assertEquals(ProxyProtocol.VLESS, xrayNodes[0].protocol)
        assertEquals("104.21.10.10", xrayNodes[0].host)
        assertEquals("/vless", xrayNodes[0].wsPath)

        val htmlWithUris = """
            <html><body>
            <pre>hy2://pass@hy.example.com:443?sni=hy.example.com#Hy2Node</pre>
            <textarea>tuic://33333333-3333-3333-3333-333333333333:pw@tuic.example.com:8443#TuicNode</textarea>
            <div>anytls://key123@any.example.com:443#AnyTlsNode</div>
            </body></html>
        """.trimIndent()
        val htmlNodes = SubscriptionParser.parseSubscriptionContent(htmlWithUris)
        assertEquals(3, htmlNodes.size)
        assertTrue(htmlNodes.any { it.protocol == ProxyProtocol.HYSTERIA2 && it.name == "Hy2Node" })
        assertTrue(htmlNodes.any { it.protocol == ProxyProtocol.TUIC && it.name == "TuicNode" })
        assertTrue(htmlNodes.any { it.protocol == ProxyProtocol.ANYTLS && it.name == "AnyTlsNode" })
    }

    @Test
    fun `does not duplicate spaced remarks, gives unique ids for same host different path, and skips js templates`() {
        val raw = """
            vless://11111111-1111-1111-1111-111111111111@cdn.example.com:443?type=ws&security=tls&path=%2Fws1#Germany CDN 1
            vless://11111111-1111-1111-1111-111111111111@cdn.example.com:443?type=ws&security=tls&path=%2Fws2#Germany CDN 2
            vless://${'$'}{userID}@${'$'}{proxyIP}:${'$'}{port}?type=ws#Template
        """.trimIndent()

        val nodes = SubscriptionParser.parseSubscriptionContent(raw)
        assertEquals(2, nodes.size)
        assertEquals("Germany CDN 1", nodes[0].name)
        assertEquals("Germany CDN 2", nodes[1].name)
        assertEquals(2, nodes.map { it.id }.toSet().size)
    }

    @Test
    fun `uses xray profile remarks instead of generic proxy tags and filters non-existent divider hosts`() {
        val workerJson = """
            [
              {
                "remarks": "🇪🇺💥 Авто | Случайный сервер",
                "outbounds": [
                  {
                    "tag": "proxy",
                    "protocol": "vless",
                    "settings": { "vnext": [{ "address": "auto1.example.com", "port": 443, "users": [{ "id": "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa" }] }] },
                    "streamSettings": { "network": "tcp", "security": "reality" }
                  },
                  {
                    "tag": "proxy-2",
                    "protocol": "vless",
                    "settings": { "vnext": [{ "address": "de1.example.com", "port": 443, "users": [{ "id": "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa" }] }] },
                    "streamSettings": { "network": "tcp", "security": "reality" }
                  }
                ]
              },
              {
                "remarks": "🏴‍☠️ ОБЫЧНЫЕ СЕРВЕРА",
                "outbounds": [
                  {
                    "tag": "proxy",
                    "protocol": "vless",
                    "settings": { "vnext": [{ "address": "extradefaultlist", "port": 443, "users": [{ "id": "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa" }] }] },
                    "streamSettings": { "network": "tcp", "security": "reality" }
                  }
                ]
              },
              {
                "remarks": "🇩🇪 Германия",
                "outbounds": [
                  {
                    "tag": "proxy",
                    "protocol": "vless",
                    "settings": { "vnext": [{ "address": "de1.example.com", "port": 443, "users": [{ "id": "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa" }] }] },
                    "streamSettings": { "network": "tcp", "security": "reality" }
                  }
                ]
              },
              {
                "remarks": "⬇️ ТОЛЬКО ПРИ ГЛУШИЛКАХ",
                "outbounds": [
                  {
                    "tag": "proxy",
                    "protocol": "vless",
                    "settings": { "vnext": [{ "address": "extrapls", "port": 443, "users": [{ "id": "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa" }] }] },
                    "streamSettings": { "network": "tcp", "security": "reality" }
                  }
                ]
              },
              {
                "remarks": "🇸🇪 БЕЛЫЕ СПИСКИ | Швеция [*]",
                "outbounds": [
                  {
                    "tag": "proxy",
                    "protocol": "vless",
                    "settings": { "vnext": [{ "address": "ws1.example.cfd", "port": 443, "users": [{ "id": "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb" }] }] },
                    "streamSettings": {
                      "network": "ws",
                      "security": "tls",
                      "wsSettings": { "path": "/catalog/updates/feed", "headers": { "Host": "ws1.example.cfd" } },
                      "tlsSettings": { "serverName": "ws1.example.cfd", "alpn": ["http/1.1"] }
                    }
                  },
                  {
                    "tag": "proxy-2",
                    "protocol": "vless",
                    "settings": { "vnext": [{ "address": "ws2.example.live", "port": 443, "users": [{ "id": "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb" }] }] },
                    "streamSettings": {
                      "network": "ws",
                      "security": "tls",
                      "wsSettings": { "path": "/catalog/updates/feed", "headers": { "Host": "ws2.example.live" } },
                      "tlsSettings": { "serverName": "ws2.example.live", "alpn": ["http/1.1"] }
                    }
                  }
                ]
              }
            ]
        """.trimIndent()

        val nodes = SubscriptionParser.parseSubscriptionContent(workerJson)
        assertEquals(4, nodes.size)
        assertTrue(nodes.none { it.host == "extradefaultlist" || it.host == "extrapls" })
        assertTrue(nodes.none { it.name.equals("proxy", ignoreCase = true) || it.name.startsWith("proxy-") })
        assertTrue(nodes.any { it.host == "de1.example.com" && it.name == "🇩🇪 Германия" })
        val wsPrimary = nodes.first { it.host == "ws1.example.cfd" }
        assertEquals("🇸🇪 БЕЛЫЕ СПИСКИ | Швеция [*]", wsPrimary.name)
        assertEquals("http/1.1", wsPrimary.alpn)
        assertTrue(wsPrimary.isLocallyTunnelable)
        assertTrue(nodes.any { it.host == "ws2.example.live" && it.name.contains("Швеция") })
    }
}
