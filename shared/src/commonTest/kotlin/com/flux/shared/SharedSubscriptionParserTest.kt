package com.flux.shared

import com.example.localization.AppLanguage
import com.example.localization.stringsFor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SharedSubscriptionParserTest {

    @Test
    fun parsesVlessAndFiltersPlaceholderDividers() {
        val raw = """
            vless://11111111-1111-1111-1111-111111111111@de.example.com:443?type=ws&security=tls&sni=de.example.com&path=%2Fws#Germany%20WS
            vless://22222222-2222-2222-2222-222222222222@extradefaultlist:443#Divider
            trojan://secretpass@nl.example.org:443?security=tls#Netherlands
            tg://proxy?server=149.154.167.50&port=443&secret=dd00000000000000000000000000000000
        """.trimIndent()

        val nodes = SharedSubscriptionParser.parseSubscriptionContent(raw)
        assertEquals(3, nodes.size)
        assertEquals("Germany WS", nodes[0].name)
        assertEquals(SharedProxyProtocol.VLESS, nodes[0].protocol)
        assertTrue(nodes[0].isLocallyTunnelable)
        assertEquals("Netherlands", nodes[1].name)
        assertEquals(SharedProxyProtocol.MTPROTO, nodes[2].protocol)
        assertFalse(SharedSubscriptionParser.isValidServerHost("extradefaultlist"))
    }

    @Test
    fun sharedLocalizationAndThemeTokensAvailableAcrossPlatforms() {
        val ru = stringsFor(AppLanguage.RU)
        val en = stringsFor(AppLanguage.EN)
        assertEquals("flux", ru.appName)
        assertEquals("flux", en.appName)
        assertEquals(4, SharedThemeTokens.presets.size)
    }
}
