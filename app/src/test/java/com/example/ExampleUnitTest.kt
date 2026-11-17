package com.example

import com.example.data.MaxUiHelpers
import com.example.data.UserStatusUi
import com.example.data.toUi
import com.example.localization.AppLanguage
import com.example.localization.stringsFor
import com.flux.shared.SharedFormatting
import com.flux.shared.max.MaxAuthStage
import com.flux.shared.max.MaxChat
import com.flux.shared.max.MaxChatKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun sharedFormatting_sanitizesRussianAndInternationalPhones() {
        assertEquals("+79991234567", SharedFormatting.sanitizePhoneDigits("8 (999) 123-45-67"))
        assertEquals("+79991234567", SharedFormatting.sanitizePhoneDigits("79991234567"))
        assertEquals("+14155550199", SharedFormatting.sanitizePhoneDigits("+1 415-555-0199"))
    }

    @Test
    fun sharedFormatting_formatsDurationsAndSizes() {
        assertEquals("00:00", SharedFormatting.formatDuration(-5))
        assertEquals("01:05", SharedFormatting.formatDuration(65))
        assertEquals("512 B", SharedFormatting.formatFileSize(512L))
        assertEquals("2.0 KB", SharedFormatting.formatFileSize(2048L))
    }

    @Test
    fun maxUiMappers_mapAuthStagesAndChatKinds() {
        val waitQr = MaxAuthStage.WaitQrCode(
            qrLink = "https://max.ru/qr/abc",
            trackId = "track-1"
        ).toUi()
        assertTrue(waitQr is com.example.data.AuthUiState.WaitQrConfirmation)

        val channel = MaxChat(
            id = 42L,
            title = "Новости MAX",
            kind = MaxChatKind.CHANNEL,
            unreadCount = 3
        ).toUi()
        assertEquals(com.example.data.ChatKind.CHANNEL, channel.kind)
        assertEquals(3, channel.unreadCount)

        val strings = stringsFor(AppLanguage.RU)
        assertEquals(strings.online, MaxUiHelpers.formatLastSeen(0, UserStatusUi.ONLINE, strings))
    }
}
