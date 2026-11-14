package com.example.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import com.example.data.AvailableGiftUi
import com.example.data.ReceivedGiftUi
import com.example.data.StarBalanceUi
import com.example.data.TdLibMappers
import com.example.data.UserProfileUi
import com.example.localization.FluxStrings
import com.example.ui.components.FluxAvatar
import com.example.ui.components.FluxPastelBanner
import com.example.ui.components.GiftSparkleOverlay
import com.example.ui.theme.LocalFluxColors
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun GiftsSettingsScreen(
    strings: FluxStrings,
    onBack: () -> Unit,
    onFetchStarBalance: suspend () -> StarBalanceUi?,
    onFetchReceivedGifts: suspend () -> List<ReceivedGiftUi>,
    onFetchAvailableGifts: suspend () -> List<AvailableGiftUi>,
    onFetchContacts: suspend () -> List<UserProfileUi>,
    onSendGift: suspend (Long, Long, String, Boolean) -> Result<Unit>,
    onToggleGiftSaved: suspend (String, Boolean) -> Result<Unit>,
    onSellGift: suspend (String) -> Result<Unit>
) {
    val scope = rememberCoroutineScope()
    val fluxColors = LocalFluxColors.current

    var starBalance by remember { mutableStateOf<StarBalanceUi?>(null) }
    var receivedGifts by remember { mutableStateOf<List<ReceivedGiftUi>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var selectedGift by remember { mutableStateOf<ReceivedGiftUi?>(null) }
    var showSendGiftSheet by remember { mutableStateOf(false) }
    var actionFeedback by remember { mutableStateOf<String?>(null) }

    val reload = {
        scope.launch {
            loading = true
            starBalance = onFetchStarBalance()
            receivedGifts = onFetchReceivedGifts()
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        starBalance = onFetchStarBalance()
        receivedGifts = onFetchReceivedGifts()
        loading = false
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            FluxPastelBanner {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("gifts_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.giftsAndStars,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            fluxColors.stripeMint.copy(alpha = 0.55f),
                                            fluxColors.stripeLavender.copy(alpha = 0.55f)
                                        )
                                    )
                                )
                                .padding(18.dp)
                        ) {
                            GiftSparkleOverlay(
                                modifier = Modifier.matchParentSize(),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Star,
                                        contentDescription = null,
                                        tint = Color(0xFFFFB300),
                                        modifier = Modifier.size(30.dp)
                                    )
                                    Text(
                                        text = "${starBalance?.starCount ?: 0}",
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = strings.starBalance,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Button(
                                    onClick = { showSendGiftSheet = true },
                                    shape = RoundedCornerShape(24.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("open_send_gift_button")
                                ) {
                                    Icon(Icons.Rounded.CardGiftcard, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(strings.sendGift)
                                }
                            }
                        }
                    }
                }

                if (!actionFeedback.isNullOrBlank()) {
                    item {
                        Text(
                            text = actionFeedback!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                item {
                    Text(
                        text = strings.receivedGifts,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (loading) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                } else if (receivedGifts.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("🎁", fontSize = 40.sp)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = strings.noGiftsYet,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(receivedGifts, key = { it.receivedGiftId }) { gift ->
                        val bgBrush = if (gift.backdropCenterColor != null && gift.backdropEdgeColor != null) {
                            Brush.linearGradient(
                                listOf(
                                    Color(gift.backdropCenterColor or 0xFF000000.toInt()).copy(alpha = 0.25f),
                                    Color(gift.backdropEdgeColor or 0xFF000000.toInt()).copy(alpha = 0.25f)
                                )
                            )
                        } else {
                            Brush.linearGradient(
                                listOf(
                                    fluxColors.stripeMint.copy(alpha = 0.28f),
                                    fluxColors.stripeLavender.copy(alpha = 0.28f)
                                )
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
                                .clickable { selectedGift = gift }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(bgBrush)
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!gift.stickerPath.isNullOrBlank() && File(gift.stickerPath).exists()) {
                                        Image(
                                            painter = rememberAsyncImagePainter(File(gift.stickerPath)),
                                            contentDescription = gift.title,
                                            modifier = Modifier.size(48.dp)
                                        )
                                    } else {
                                        Text(gift.emoji, fontSize = 30.sp)
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = if (gift.isUpgraded && gift.giftNumber > 0) "${gift.title} #${gift.giftNumber}" else gift.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Icon(
                                            imageVector = if (gift.isSaved) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    if (gift.senderName.isNotBlank()) {
                                        Text(
                                            text = gift.senderName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    if (gift.messageText.isNotBlank()) {
                                        Text(
                                            text = gift.messageText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = TdLibMappers.formatTimestamp(gift.date),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    selectedGift?.let { gift ->
        AlertDialog(
            onDismissRequest = { selectedGift = null },
            title = {
                Text(
                    if (gift.isUpgraded && gift.giftNumber > 0) "${gift.title} #${gift.giftNumber}" else gift.title
                )
            },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (!gift.stickerPath.isNullOrBlank() && File(gift.stickerPath).exists()) {
                        Image(
                            painter = rememberAsyncImagePainter(File(gift.stickerPath)),
                            contentDescription = gift.title,
                            modifier = Modifier.size(96.dp)
                        )
                    } else {
                        Text(gift.emoji, fontSize = 52.sp)
                    }
                    if (gift.senderName.isNotBlank()) {
                        Text(gift.senderName, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    if (gift.messageText.isNotBlank()) {
                        Text(gift.messageText, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val res = onToggleGiftSaved(gift.receivedGiftId, !gift.isSaved)
                                selectedGift = null
                                res.onSuccess { reload() }
                                    .onFailure { actionFeedback = it.message }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (gift.isSaved) strings.hideFromProfile else strings.saveToProfile)
                    }
                    if (gift.sellStarCount > 0L) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val res = onSellGift(gift.receivedGiftId)
                                    selectedGift = null
                                    res.onSuccess { reload() }
                                        .onFailure { actionFeedback = it.message }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("${strings.convertToStars} (+${gift.sellStarCount} ⭐)")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedGift = null }) { Text(strings.close) }
            }
        )
    }

    if (showSendGiftSheet) {
        SendGiftBottomSheet(
            strings = strings,
            fixedRecipientUserId = null,
            fixedRecipientName = null,
            onDismiss = { showSendGiftSheet = false },
            onFetchAvailableGifts = onFetchAvailableGifts,
            onFetchContacts = onFetchContacts,
            onSendGift = { giftId, userId, msg, priv ->
                val res = onSendGift(giftId, userId, msg, priv)
                if (res.isSuccess) {
                    showSendGiftSheet = false
                    reload()
                } else {
                    actionFeedback = res.exceptionOrNull()?.message
                }
                res
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SendGiftBottomSheet(
    strings: FluxStrings,
    fixedRecipientUserId: Long?,
    fixedRecipientName: String?,
    onDismiss: () -> Unit,
    onFetchAvailableGifts: suspend () -> List<AvailableGiftUi>,
    onFetchContacts: suspend () -> List<UserProfileUi>,
    onSendGift: suspend (Long, Long, String, Boolean) -> Result<Unit>
) {
    val scope = rememberCoroutineScope()
    var gifts by remember { mutableStateOf<List<AvailableGiftUi>>(emptyList()) }
    var contacts by remember { mutableStateOf<List<UserProfileUi>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var selectedRecipientId by remember { mutableStateOf(fixedRecipientUserId) }
    var selectedGift by remember { mutableStateOf<AvailableGiftUi?>(null) }
    var messageText by remember { mutableStateOf("") }
    var isPrivate by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        gifts = onFetchAvailableGifts()
        if (fixedRecipientUserId == null) {
            contacts = onFetchContacts()
        }
        loading = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        contentWindowInsets = { WindowInsets(0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (!fixedRecipientName.isNullOrBlank()) "${strings.sendGift} → $fixedRecipientName"
                else strings.sendGift,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            if (loading) {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (selectedRecipientId == null) {
                Text(strings.contacts, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyColumn(modifier = Modifier.height(280.dp)) {
                    items(contacts, key = { it.id }) { contact ->
                        val fullName = listOf(contact.firstName, contact.lastName).filter { it.isNotBlank() }.joinToString(" ")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedRecipientId = contact.id }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FluxAvatar(title = fullName, localPath = contact.avatarLocalPath, size = 40.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(fullName, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            } else if (selectedGift == null) {
                if (gifts.isEmpty()) {
                    Text(strings.noGiftsYet, style = MaterialTheme.typography.bodyMedium)
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(300.dp)
                    ) {
                        items(gifts, key = { it.id }) { gift ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                                modifier = Modifier.clickable { selectedGift = gift }
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    if (!gift.stickerPath.isNullOrBlank() && File(gift.stickerPath).exists()) {
                                        Image(
                                            painter = rememberAsyncImagePainter(File(gift.stickerPath)),
                                            contentDescription = gift.title,
                                            modifier = Modifier.size(50.dp)
                                        )
                                    } else {
                                        Text(gift.emoji, fontSize = 32.sp)
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "${gift.starCount} ⭐",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (gift.isLimited) {
                                        Text(
                                            text = "${gift.remainingCount}/${gift.totalCount}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val chosen = selectedGift!!
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (!chosen.stickerPath.isNullOrBlank() && File(chosen.stickerPath).exists()) {
                            Image(
                                painter = rememberAsyncImagePainter(File(chosen.stickerPath)),
                                contentDescription = chosen.title,
                                modifier = Modifier.size(56.dp)
                            )
                        } else {
                            Text(chosen.emoji, fontSize = 36.sp)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(chosen.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text("${chosen.starCount} ⭐", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        TextButton(onClick = { selectedGift = null }) {
                            Text(strings.cancel)
                        }
                    }
                }

                OutlinedTextField(
                    value = messageText,
                    onValueChange = { messageText = it.take(128) },
                    label = { Text(strings.giftMessageHint) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.sendAnonymously, style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isPrivate, onCheckedChange = { isPrivate = it })
                }

                if (!errorMsg.isNullOrBlank()) {
                    Text(errorMsg!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }

                Button(
                    onClick = {
                        scope.launch {
                            sending = true
                            errorMsg = null
                            val res = onSendGift(chosen.id, selectedRecipientId!!, messageText, isPrivate)
                            sending = false
                            res.onFailure { errorMsg = it.message ?: "Ошибка отправки подарка" }
                        }
                    },
                    enabled = !sending,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    if (sending) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("${strings.sendGift} (${chosen.starCount} ⭐)")
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}
