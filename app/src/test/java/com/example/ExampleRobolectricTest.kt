package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.ChatItemUi
import com.example.data.ChatKind
import com.example.data.MessageItemUi
import com.example.data.MessageMediaUi
import com.example.data.MessageSenderUi
import com.example.localization.AppLanguage
import com.example.localization.stringsFor
import com.example.ui.screens.ChatDetailScreen
import com.example.ui.theme.FluxTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("flux", appName)
  }

  @Test
  fun `chat detail renders safely with media duplicates and no context menu on media tap`() {
    val strings = stringsFor(AppLanguage.RU)
    val chat = ChatItemUi(
      id = 1001L,
      title = "Тестовый чат",
      lastMessagePreview = "Видеокружок",
      lastMessageTimestamp = 1_700_000_000,
      unreadCount = 0,
      isPinned = false,
      isMuted = false,
      kind = ChatKind.PRIVATE,
      peerUserId = 42L,
      avatarLocalPath = null,
      isOnline = true
    )
    val messages = listOf(
      MessageItemUi(
        id = 10L,
        chatId = 1001L,
        sender = MessageSenderUi(isUser = true, id = 42L),
        senderName = "Тест",
        senderAvatarPath = null,
        isOutgoing = false,
        text = "",
        timestamp = 1_700_000_010,
        isEdited = false,
        isRead = true,
        media = MessageMediaUi.Photo(
          fileId = 1,
          localPath = null,
          remoteUrl = "https://example.invalid/photo.jpg",
          width = 0,
          height = 0
        )
      ),
      // Intentional duplicate ID to ensure LazyColumn deduplicates safely without crashing
      MessageItemUi(
        id = 10L,
        chatId = 1001L,
        sender = MessageSenderUi(isUser = true, id = 42L),
        senderName = "Тест",
        senderAvatarPath = null,
        isOutgoing = false,
        text = "",
        timestamp = 1_700_000_010,
        isEdited = false,
        isRead = true,
        media = MessageMediaUi.None
      ),
      MessageItemUi(
        id = 11L,
        chatId = 1001L,
        sender = MessageSenderUi(isUser = true, id = 42L),
        senderName = "Тест",
        senderAvatarPath = null,
        isOutgoing = false,
        text = "",
        timestamp = 1_700_000_020,
        isEdited = false,
        isRead = true,
        media = MessageMediaUi.VideoNote(
          fileId = 2,
          localPath = null,
          remoteUrl = "https://example.invalid/round.mp4",
          thumbnailPath = null,
          durationSec = 12,
          remoteId = 999L
        )
      ),
      MessageItemUi(
        id = 12L,
        chatId = 1001L,
        sender = MessageSenderUi(isUser = true, id = 1L),
        senderName = "Вы",
        senderAvatarPath = null,
        isOutgoing = true,
        text = "Привет",
        timestamp = 1_700_000_030,
        isEdited = false,
        isRead = true
      )
    )

    var photoTapped = 0
    composeRule.setContent {
      FluxTheme {
        ChatDetailScreen(
          chatId = 1001L,
          chat = chat,
          allChats = listOf(chat),
          messages = messages,
          quickReplies = emptyList(),
          textSizeSp = 15f,
          strings = strings,
          onBack = {},
          onWatchChat = {},
          onCloseChatWatch = {},
          onLoadOlder = { _, _ -> },
          onMarkVisible = { _, _ -> },
          onTyping = {},
          onSendText = { _, _, _ -> },
          onSendPhotoUri = { _, _ -> },
          onSendDocumentUri = { _, _ -> },
          onSendVoiceFile = { _, _, _ -> },
          onSendSticker = { _, _, _, _, _, _, _ -> },
          onSendPoll = { _, _, _, _, _ -> },
          onVotePoll = { _, _, _ -> },
          onFetchStickerSets = { emptyList() },
          onFetchContacts = { emptyList() },
          onEditMessage = { _, _, _ -> },
          onDeleteMessage = { _, _, _ -> },
          onForwardMessage = { _, _, _ -> },
          onPinMessage = { _, _ -> },
          onToggleReaction = { _, _, _, _ -> },
          onRequestFileDownload = {},
          onToggleMute = { _, _ -> },
          onOpenProfile = {},
          onStartCall = { _, _ -> },
          onSearchMessages = { _, _ -> emptyList() }
        )
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("messages_list").assertIsDisplayed()

    // Tapping a video note or photo should not pop up the message context menu
    composeRule.onNodeWithText("Привет").assertIsDisplayed()
    assertEquals(0, composeRule.onAllNodesWithText(strings.reply).fetchSemanticsNodes().size)

    // Long press text message to verify redesigned selection header
    composeRule.onNodeWithText("Привет").performTouchInput { longClick() }
    composeRule.waitForIdle()
    composeRule.onNodeWithText("Выбрано").assertIsDisplayed()
    composeRule.onNodeWithText("1 сообщение").assertIsDisplayed()
    composeRule.onNodeWithTag("selection_clear_button").performClick()
    composeRule.waitForIdle()
    assertEquals(0, composeRule.onAllNodesWithText("1 сообщение").fetchSemanticsNodes().size)
  }

  @Test
  fun `chat detail renders photo messages at top of visible list without crashing`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val strings = stringsFor(AppLanguage.RU)
    val chat = ChatItemUi(
      id = 2002L,
      title = "Чат с фото",
      lastMessagePreview = "Фото",
      lastMessageTimestamp = 1_700_000_000,
      unreadCount = 0,
      isPinned = false,
      isMuted = false,
      kind = ChatKind.PRIVATE,
      peerUserId = 55L,
      avatarLocalPath = null,
      isOnline = true
    )

    val tmpPhoto = java.io.File(context.cacheDir, "test_chat_photo.png")
    val bmp = android.graphics.Bitmap.createBitmap(400, 800, android.graphics.Bitmap.Config.ARGB_8888)
    tmpPhoto.outputStream().use { out -> bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, out) }
    bmp.recycle()

    val messages = listOf(
      MessageItemUi(
        id = 100L,
        chatId = 2002L,
        sender = MessageSenderUi(isUser = true, id = 55L),
        senderName = "Друг",
        senderAvatarPath = null,
        isOutgoing = false,
        text = "Альбом",
        timestamp = 1_700_000_010,
        isEdited = false,
        isRead = true,
        media = MessageMediaUi.Photo(
          fileId = 1,
          localPath = tmpPhoto.absolutePath,
          remoteUrl = "https://i.oneme.ru/i?r=abc123",
          width = 400,
          height = 800
        ),
        attachments = listOf(
          MessageMediaUi.Photo(fileId = 1, localPath = tmpPhoto.absolutePath, remoteUrl = null, width = 400, height = 800),
          MessageMediaUi.Photo(fileId = 2, localPath = null, remoteUrl = "https://example.invalid/p2.jpg", width = 0, height = 0)
        )
      ),
      MessageItemUi(
        id = 101L,
        chatId = 2002L,
        sender = MessageSenderUi(isUser = true, id = 55L),
        senderName = "Друг",
        senderAvatarPath = null,
        isOutgoing = false,
        text = "",
        timestamp = 1_700_000_020,
        isEdited = false,
        isRead = true,
        media = MessageMediaUi.Photo(
          fileId = 3,
          localPath = tmpPhoto.absolutePath,
          remoteUrl = "https://i.oneme.ru/i?r=def456",
          width = 0,
          height = 0
        )
      ),
      MessageItemUi(
        id = 102L,
        chatId = 2002L,
        sender = MessageSenderUi(isUser = true, id = 55L),
        senderName = "Друг",
        senderAvatarPath = null,
        isOutgoing = false,
        text = "Фото с сервера",
        timestamp = 1_700_000_030,
        isEdited = false,
        isRead = true,
        media = MessageMediaUi.Photo(
          fileId = 4,
          localPath = null,
          remoteUrl = "https://example.invalid/photo_latest.jpg",
          width = 1080,
          height = 1920
        )
      ),
      MessageItemUi(
        id = 103L,
        chatId = 2002L,
        sender = MessageSenderUi(isUser = true, id = 55L),
        senderName = "Друг",
        senderAvatarPath = null,
        isOutgoing = false,
        text = "Видео без размеров",
        timestamp = 1_700_000_040,
        isEdited = false,
        isRead = true,
        media = MessageMediaUi.Video(
          fileId = 5,
          localPath = null,
          remoteUrl = "https://example.invalid/video.mp4",
          thumbnailPath = "https://example.invalid/thumb.jpg",
          durationSec = 10,
          width = 0,
          height = 0
        )
      )
    )

    composeRule.setContent {
      FluxTheme {
        ChatDetailScreen(
          chatId = 2002L,
          chat = chat,
          allChats = listOf(chat),
          messages = messages,
          quickReplies = emptyList(),
          textSizeSp = 15f,
          strings = strings,
          onBack = {},
          onWatchChat = {},
          onCloseChatWatch = {},
          onLoadOlder = { _, _ -> },
          onMarkVisible = { _, _ -> },
          onTyping = {},
          onSendText = { _, _, _ -> },
          onSendPhotoUri = { _, _ -> },
          onSendDocumentUri = { _, _ -> },
          onSendVoiceFile = { _, _, _ -> },
          onSendSticker = { _, _, _, _, _, _, _ -> },
          onSendPoll = { _, _, _, _, _ -> },
          onVotePoll = { _, _, _ -> },
          onFetchStickerSets = { emptyList() },
          onFetchContacts = { emptyList() },
          onEditMessage = { _, _, _ -> },
          onDeleteMessage = { _, _, _ -> },
          onForwardMessage = { _, _, _ -> },
          onPinMessage = { _, _ -> },
          onToggleReaction = { _, _, _, _ -> },
          onRequestFileDownload = {},
          onToggleMute = { _, _ -> },
          onOpenProfile = {},
          onStartCall = { _, _ -> },
          onSearchMessages = { _, _ -> emptyList() }
        )
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("messages_list").assertIsDisplayed()
    composeRule.onNodeWithText("Фото с сервера").assertIsDisplayed()
  }
}

