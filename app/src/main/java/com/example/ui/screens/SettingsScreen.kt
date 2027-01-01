package com.example.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import java.io.File
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AccountSlotUi
import com.example.data.UserProfileUi
import com.example.localization.FluxStrings
import com.example.ui.components.FluxAvatar
import com.example.ui.components.FluxBadge
import com.example.ui.components.FluxEdgeRail
import com.example.ui.components.FluxIcons
import com.example.ui.components.FluxQrCodeView
import com.example.ui.components.FluxVerifiedBadge
import com.example.ui.components.fluxSpoiler
import com.example.ui.theme.LocalFluxColors
import com.example.ui.theme.LocalFluxVisualConfig
import com.example.ui.theme.RubikFontFamily

enum class SettingsSection {
    PROFILE,
    ACCOUNTS,
    SECURITY,
    TWO_FACTOR,
    APPEARANCE,
    NOTIFICATIONS,
    PRIVACY,
    PERMISSIONS,
    BLOCKED,
    STORAGE,
    LANGUAGE,
    BUSINESS,
    HELP,
    ABOUT
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    strings: FluxStrings,
    currentUser: UserProfileUi?,
    accounts: List<AccountSlotUi> = emptyList(),
    activeAccountId: String = "default",
    onSwitchAccount: (String) -> Unit = {},
    onBackToChats: () -> Unit,
    onOpenSection: (SettingsSection) -> Unit,
    onOpenDigitalId: () -> Unit = {},
    showEdgeRail: Boolean = true
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val fluxColors = LocalFluxColors.current

    var isSearchActive by remember { mutableStateOf(false) }
    var filterQuery by remember { mutableStateOf("") }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showProfileQrDialog by remember { mutableStateOf(false) }
    var phoneRevealed by remember { mutableStateOf(false) }
    var showAvatarZoomDialog by remember { mutableStateOf(false) }

    val isNewDesign = com.example.ui.theme.LocalFluxVisualConfig.current.isNewDesign
    val cardSurface = if (isNewDesign) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.80f)
    }
    val cardContainer = if (isNewDesign) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
    }
    val cardBorderColor = if (isNewDesign) {
        Color.Transparent
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
    }

    val displayName = listOfNotNull(
        currentUser?.firstName?.takeIf { it.isNotBlank() },
        currentUser?.lastName?.takeIf { it.isNotBlank() }
    ).joinToString(" ").ifBlank { strings.profile }

    val rawPhone = currentUser?.phoneNumber?.takeIf { it.isNotBlank() }.orEmpty()
    val maskedPhone = remember(rawPhone) {
        if (rawPhone.length <= 4) rawPhone
        else {
            val digits = rawPhone.filter { it.isDigit() }
            val lastTwo = digits.takeLast(2)
            val prefix = if (rawPhone.startsWith("+7")) "+7" else rawPhone.take(2)
            "$prefix (•••) •••-••-$lastTwo"
        }
    }
    val rawUsername = currentUser?.username?.takeIf { it.isNotBlank() }?.let { "@${it.removePrefix("@")}" }.orEmpty()
    val profileSubtitle = buildString {
        if (rawPhone.isNotEmpty()) append(if (phoneRevealed) rawPhone else maskedPhone)
        if (rawUsername.isNotEmpty()) {
            if (isNotEmpty()) append(" • ")
            append(rawUsername)
        }
    }

    val profileLink = remember(currentUser) {
        val uname = currentUser?.username?.trim()?.removePrefix("@").orEmpty()
        when {
            uname.isNotBlank() -> "https://max.ru/$uname"
            !currentUser?.phoneNumber.isNullOrBlank() -> currentUser!!.phoneNumber
            else -> "https://max.ru"
        }
    }

    val q = filterQuery.trim().lowercase()
    fun matchesFilter(vararg keywords: String): Boolean {
        if (q.isEmpty()) return true
        return keywords.any { it.lowercase().contains(q) }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (showEdgeRail) {
            FluxEdgeRail(
                label = strings.chatsAndCommunities,
                isLeftEdge = true,
                onClick = onBackToChats,
                testTag = "edge_rail_chats"
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top action bar: frameless minimalist icons in New design, floating circles in Old design
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isNewDesign) {
                    IconButton(
                        onClick = { showProfileQrDialog = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("settings_qr_button")
                    ) {
                        Icon(
                            imageVector = FluxIcons.QrCode,
                            contentDescription = "QR-код профиля",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                } else {
                    Surface(
                        shape = CircleShape,
                        color = cardSurface,
                        border = BorderStroke(1.dp, cardBorderColor),
                        shadowElevation = 3.dp
                    ) {
                        IconButton(
                            onClick = { showProfileQrDialog = true },
                            modifier = Modifier.testTag("settings_qr_button")
                        ) {
                            Icon(
                                imageVector = FluxIcons.QrCode,
                                contentDescription = "QR-код профиля",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                Box {
                    if (isNewDesign) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    isSearchActive = !isSearchActive
                                    if (!isSearchActive) filterQuery = ""
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("settings_search_button")
                            ) {
                                Icon(
                                    imageVector = if (isSearchActive) FluxIcons.Close else FluxIcons.Search,
                                    contentDescription = "Поиск",
                                    tint = if (isSearchActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            IconButton(
                                onClick = { onOpenSection(SettingsSection.PROFILE) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("settings_edit_profile_button")
                            ) {
                                Icon(
                                    imageVector = FluxIcons.Edit,
                                    contentDescription = "Редактировать профиль",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            IconButton(
                                onClick = { showMoreMenu = true },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("settings_more_button")
                            ) {
                                Icon(
                                    imageVector = FluxIcons.MoreVert,
                                    contentDescription = strings.moreLabel,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = cardSurface,
                            border = BorderStroke(1.dp, cardBorderColor),
                            shadowElevation = 3.dp
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 2.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        isSearchActive = !isSearchActive
                                        if (!isSearchActive) filterQuery = ""
                                    },
                                    modifier = Modifier.testTag("settings_search_button")
                                ) {
                                    Icon(
                                        imageVector = if (isSearchActive) FluxIcons.Close else FluxIcons.Search,
                                        contentDescription = "Поиск",
                                        tint = if (isSearchActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { showMoreMenu = true },
                                    modifier = Modifier.testTag("settings_more_button")
                                ) {
                                    Icon(
                                        imageVector = FluxIcons.MoreVert,
                                        contentDescription = strings.moreLabel,
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                        }
                    }

                    DropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false },
                        shape = RoundedCornerShape(22.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f)
                    ) {
                        DropdownMenuItem(
                            text = { Text("Редактировать профиль", fontWeight = FontWeight.Medium) },
                            leadingIcon = {
                                Icon(FluxIcons.Edit, contentDescription = null, modifier = Modifier.size(20.dp))
                            },
                            onClick = {
                                showMoreMenu = false
                                onOpenSection(SettingsSection.PROFILE)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(strings.accountsLabel, fontWeight = FontWeight.Medium) },
                            leadingIcon = {
                                Icon(FluxIcons.ContactsGroup, contentDescription = null, modifier = Modifier.size(20.dp))
                            },
                            onClick = {
                                showMoreMenu = false
                                onOpenSection(SettingsSection.ACCOUNTS)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(strings.inviteFriend, fontWeight = FontWeight.Medium) },
                            leadingIcon = {
                                Icon(FluxIcons.Share, contentDescription = null, modifier = Modifier.size(20.dp))
                            },
                            onClick = {
                                showMoreMenu = false
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, strings.shareInviteText)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, strings.inviteFriend))
                            }
                        )
                    }
                }
            }

            // Expandable inline Settings Search Pill
            AnimatedVisibility(
                visible = isSearchActive,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                OutlinedTextField(
                    value = filterQuery,
                    onValueChange = { filterQuery = it },
                    singleLine = true,
                    placeholder = {
                        Text(
                            "Поиск по настройкам",
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = FluxIcons.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    },
                    trailingIcon = {
                        if (filterQuery.isNotEmpty()) {
                            IconButton(onClick = { filterQuery = "" }) {
                                Icon(
                                    imageVector = FluxIcons.Close,
                                    contentDescription = "Очистить",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(26.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = cardSurface,
                        unfocusedContainerColor = cardContainer,
                        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                        unfocusedBorderColor = cardBorderColor
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_search_input")
                )
            }

            // Centered Profile Hero (Screenshot 1: large avatar + blue camera badge + centered name & phone/username)
            if (q.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenSection(SettingsSection.PROFILE) }
                        .padding(top = 2.dp, bottom = 6.dp)
                        .testTag("settings_profile_row"),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        FluxAvatar(
                            title = displayName,
                            localPath = currentUser?.avatarLocalPath,
                            size = if (isNewDesign) 88.dp else 96.dp,
                            modifier = Modifier
                                .then(
                                    if (isNewDesign) {
                                        Modifier
                                            .border(2.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), CircleShape)
                                            .padding(3.dp)
                                    } else {
                                        Modifier
                                    }
                                )
                                .clip(CircleShape)
                                .clickable {
                                    if (!currentUser?.avatarLocalPath.isNullOrBlank()) {
                                        showAvatarZoomDialog = true
                                    } else {
                                        onOpenSection(SettingsSection.PROFILE)
                                    }
                                }
                                .testTag("settings_profile_avatar")
                        )
                        if (!isNewDesign) {
                            // Camera badge on bottom-right of avatar (Old design only)
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .offset(x = 2.dp, y = 2.dp)
                                    .size(34.dp)
                                    .background(MaterialTheme.colorScheme.primary, CircleShape)
                                    .border(3.dp, MaterialTheme.colorScheme.background, CircleShape)
                                    .clickable { onOpenSection(SettingsSection.PROFILE) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = FluxIcons.CameraFilled,
                                    contentDescription = "Изменить фото профиля",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        com.example.ui.components.AppleEmojiText(
                            text = displayName,
                            style = if (isNewDesign) MaterialTheme.typography.titleLarge.copy(
                                fontFamily = com.example.ui.theme.ManropeFontFamily,
                                fontSize = 20.sp
                            ) else MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                        if (currentUser?.isVerified == true) {
                            FluxVerifiedBadge(
                                size = 18.dp,
                                contentDescription = strings.verifiedBadgeLabel
                            )
                        }
                        FluxBadge(
                            userId = currentUser?.id,
                            displayName = displayName,
                            size = 18.dp
                        )
                    }

                    if (isNewDesign) {
                        Spacer(modifier = Modifier.height(5.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF4CAF50),
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "В сети",
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (rawPhone.isNotEmpty() || rawUsername.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(5.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .clickable(enabled = rawPhone.isNotEmpty()) { phoneRevealed = !phoneRevealed }
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                                    .testTag("settings_phone_privacy_pill")
                            ) {
                                if (rawPhone.isNotEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .fluxSpoiler(
                                                revealed = phoneRevealed,
                                                particleColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                onRevealClick = { phoneRevealed = !phoneRevealed }
                                            )
                                    ) {
                                        Text(
                                            text = rawPhone,
                                            fontSize = 14.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                    Icon(
                                        imageVector = if (phoneRevealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (phoneRevealed) "Скрыть номер" else "Показать номер",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                if (rawUsername.isNotEmpty()) {
                                    Text(
                                        text = if (rawPhone.isNotEmpty()) "• $rawUsername" else rawUsername,
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    } else if (profileSubtitle.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            shape = CircleShape,
                            color = if (rawPhone.isNotEmpty()) {
                                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)
                            } else {
                                Color.Transparent
                            },
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(enabled = rawPhone.isNotEmpty()) {
                                    phoneRevealed = !phoneRevealed
                                }
                                .testTag("settings_phone_privacy_pill")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = profileSubtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                                if (rawPhone.isNotEmpty()) {
                                    Icon(
                                        imageVector = if (phoneRevealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (phoneRevealed) "Скрыть номер" else "Показать номер",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (accounts.size > 1 && q.isEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                ) {
                    accounts.take(3).forEach { acc ->
                        FilterChip(
                            selected = acc.id == activeAccountId,
                            onClick = { onSwitchAccount(acc.id) },
                            label = {
                                Text(
                                    acc.displayName.ifBlank { acc.phone }.ifBlank { strings.accountsLabel },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }

            // Quick-access Цифровой ID card
            if (matchesFilter("Цифровой ID", "цифровой", "id", "госуслуги", "документ", "qr", "возраст")) {
                if (isNewDesign) {
                    com.example.ui.components.FluxSettingsCard {
                        com.example.ui.components.FluxSettingsNavTile(
                            icon = Icons.Rounded.Badge,
                            title = "Цифровой ID",
                            subtitle = "Документы, возраст 18+ и QR-код MAX",
                            onClick = onOpenDigitalId,
                            testTag = "settings_digital_id"
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = cardContainer,
                        border = BorderStroke(1.dp, Color(0xFF3B82F6).copy(alpha = 0.34f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .clickable(onClick = onOpenDigitalId)
                            .testTag("settings_digital_id")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        androidx.compose.ui.graphics.Brush.linearGradient(
                                            colors = listOf(Color(0xFF2563EB), Color(0xFF4F46E5))
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Badge,
                                    contentDescription = "Цифровой ID",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Цифровой ID",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Документы, возраст 18+ и QR-код MAX",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF2563EB).copy(alpha = 0.14f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.QrCode2,
                                    contentDescription = "Открыть QR Цифрового ID",
                                    tint = Color(0xFF3B82F6),
                                    modifier = Modifier
                                        .padding(7.dp)
                                        .size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Primary settings group
            val showAccounts = matchesFilter(strings.accountsLabel, "аккаунты", "accounts", "профиль")
            val showSecurity = matchesFilter(strings.security, "безопасность", "пароль", "сессии", "2fa")
            val showAppearance = matchesFilter(strings.appearance, "оформление", "тема", "обои", "дизайн", "шрифт")
            val showNotifications = matchesFilter(strings.notifications, "уведомления", "звук", "звонки")
            val showPrivacy = matchesFilter(strings.privacy, "приватность", "конфиденциальность", "блокировка")
            val showPermissions = matchesFilter("разрешения", "камера", "микрофон", "геолокация")
            val showStorage = matchesFilter("память и кеш", "хранилище", "кэш", "очистка")
            val showLanguage = matchesFilter(strings.appLanguageLabel, "язык", "language")

            val anyPrimaryVisible = showAccounts || showSecurity || showAppearance ||
                showNotifications || showPrivacy || showPermissions || showStorage || showLanguage

            if (anyPrimaryVisible) {
                Surface(
                    shape = RoundedCornerShape(if (isNewDesign) 20.dp else 22.dp),
                    color = cardContainer,
                    border = if (isNewDesign) null else BorderStroke(0.9.dp, cardBorderColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        var renderedAny = false
                        @Composable
                        fun maybeDivider() {
                            if (renderedAny) SettingsGroupDivider()
                            renderedAny = true
                        }
                        if (showAccounts) {
                            maybeDivider()
                            SettingsMenuRow(
                                icon = FluxIcons.ContactsGroup,
                                iconBg = Color(0xFF3B82F6),
                                title = strings.accountsLabel,
                                moreLabel = "${accounts.size.coerceAtLeast(1)}",
                                onClick = { onOpenSection(SettingsSection.ACCOUNTS) },
                                testTag = "settings_accounts"
                            )
                        }
                        if (showSecurity) {
                            maybeDivider()
                            SettingsMenuRow(
                                icon = FluxIcons.Lock,
                                iconBg = Color(0xFF22C55E),
                                title = strings.security,
                                moreLabel = strings.moreLabel,
                                onClick = { onOpenSection(SettingsSection.SECURITY) },
                                testTag = "settings_security"
                            )
                        }
                        if (showAppearance) {
                            maybeDivider()
                            if (isNewDesign) {
                                var customExpanded by remember { mutableStateOf(false) }
                                val chevronRot by androidx.compose.animation.core.animateFloatAsState(
                                    targetValue = if (customExpanded) 180f else 0f,
                                    label = "custom_chevron"
                                )
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { customExpanded = !customExpanded }
                                            .padding(horizontal = 16.dp, vertical = 14.dp)
                                            .testTag("settings_appearance"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Brush,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = strings.appearance,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Тема, дизайн, обои, шрифты",
                                                fontSize = 13.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Icon(
                                            imageVector = FluxIcons.ChevronDown,
                                            contentDescription = if (customExpanded) "Свернуть" else "Развернуть",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .size(20.dp)
                                                .graphicsLayer { rotationZ = chevronRot }
                                        )
                                    }
                                    AnimatedVisibility(
                                        visible = customExpanded,
                                        enter = fadeIn() + expandVertically(),
                                        exit = fadeOut() + shrinkVertically()
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 54.dp, end = 16.dp, bottom = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            listOf(
                                                "Тема и цвета" to "Светлая, тёмная, акцент",
                                                "Дизайн интерфейса" to "Новый / Старый, панель навигации",
                                                "Обои и пузыри чата" to "Фон чатов и скругление",
                                                "Текст и анимации" to "Размер шрифта и плавность"
                                            ).forEach { (subTitle, subHint) ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .clickable { onOpenSection(SettingsSection.APPEARANCE) }
                                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = subTitle,
                                                            fontSize = 15.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                        Text(
                                                            text = subHint,
                                                            fontSize = 12.sp,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    Icon(
                                                        imageVector = FluxIcons.ChevronRight,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                SettingsMenuRow(
                                    icon = Icons.Rounded.Brush,
                                    iconBg = Color(0xFF8B5CF6),
                                    title = strings.appearance,
                                    moreLabel = strings.moreLabel,
                                    onClick = { onOpenSection(SettingsSection.APPEARANCE) },
                                    testTag = "settings_appearance",
                                    extraSubtitleContent = {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.padding(top = 4.dp)
                                        ) {
                                            SwatchSquare(fluxColors.stripeMint)
                                            SwatchSquare(fluxColors.stripeLavender)
                                            SwatchSquare(MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                )
                            }
                        }
                        if (showNotifications) {
                            maybeDivider()
                            SettingsMenuRow(
                                icon = FluxIcons.Bell,
                                iconBg = Color(0xFFEF4444),
                                title = strings.notifications,
                                moreLabel = strings.moreLabel,
                                onClick = { onOpenSection(SettingsSection.NOTIFICATIONS) },
                                testTag = "settings_notifications"
                            )
                        }
                        if (showPrivacy) {
                            maybeDivider()
                            SettingsMenuRow(
                                icon = Icons.Rounded.Shield,
                                iconBg = Color(0xFF64748B),
                                title = strings.privacy,
                                moreLabel = strings.moreLabel,
                                onClick = { onOpenSection(SettingsSection.PRIVACY) },
                                testTag = "settings_privacy"
                            )
                        }
                        if (showPermissions) {
                            maybeDivider()
                            SettingsMenuRow(
                                icon = Icons.Rounded.VerifiedUser,
                                iconBg = Color(0xFF16A34A),
                                title = "Разрешения",
                                moreLabel = "Камера, микр., гео",
                                onClick = { onOpenSection(SettingsSection.PERMISSIONS) },
                                testTag = "settings_permissions"
                            )
                        }
                        if (showStorage) {
                            maybeDivider()
                            SettingsMenuRow(
                                icon = Icons.Rounded.Storage,
                                iconBg = Color(0xFF14B8A6),
                                title = "Данные и кеш",
                                moreLabel = strings.moreLabel,
                                onClick = { onOpenSection(SettingsSection.STORAGE) },
                                testTag = "settings_storage"
                            )
                        }
                        if (showLanguage) {
                            maybeDivider()
                            SettingsMenuRow(
                                icon = FluxIcons.Globe,
                                iconBg = Color(0xFF06B6D4),
                                title = strings.appLanguageLabel,
                                moreLabel = strings.moreLabel,
                                onClick = { onOpenSection(SettingsSection.LANGUAGE) },
                                testTag = "settings_language"
                            )
                        }
                    }
                }
            }

            // "flux: Папки и ответы" Card
            if (matchesFilter(strings.fluxForBusiness, "папки", "ответы", "бизнес")) {
                if (isNewDesign) {
                    com.example.ui.components.FluxSettingsCard {
                        com.example.ui.components.FluxSettingsNavTile(
                            icon = Icons.Rounded.FolderCopy,
                            title = strings.fluxForBusiness,
                            onClick = { onOpenSection(SettingsSection.BUSINESS) },
                            testTag = "settings_business"
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenSection(SettingsSection.BUSINESS) }
                            .testTag("settings_business")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = strings.fluxForBusiness,
                                fontFamily = RubikFontFamily,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Icon(
                                imageVector = FluxIcons.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Secondary group
            val showHelp = matchesFilter(strings.help, "помощь", "поддержка")
            val showAbout = matchesFilter(strings.aboutApp, "о приложении", "версия", "flux")
            val showInvite = matchesFilter(strings.inviteFriend, "пригласить", "поделиться")

            if (showHelp || showAbout || showInvite) {
                Surface(
                    shape = RoundedCornerShape(if (isNewDesign) 20.dp else 22.dp),
                    color = cardContainer,
                    border = if (isNewDesign) null else BorderStroke(0.9.dp, cardBorderColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        var renderedAny = false
                        @Composable
                        fun maybeDivider() {
                            if (renderedAny) SettingsGroupDivider()
                            renderedAny = true
                        }
                        if (showHelp) {
                            maybeDivider()
                            SettingsMenuRow(
                                icon = Icons.AutoMirrored.Rounded.HelpOutline,
                                iconBg = Color(0xFFF59E0B),
                                title = strings.help,
                                moreLabel = strings.moreLabel,
                                onClick = { onOpenSection(SettingsSection.HELP) },
                                testTag = "settings_help"
                            )
                        }
                        if (showAbout) {
                            maybeDivider()
                            SettingsMenuRow(
                                icon = Icons.Rounded.Info,
                                iconBg = Color(0xFF6366F1),
                                title = strings.aboutApp,
                                moreLabel = "v1.4",
                                onClick = { onOpenSection(SettingsSection.ABOUT) },
                                testTag = "settings_about"
                            )
                        }
                        if (showInvite) {
                            maybeDivider()
                            SettingsMenuRow(
                                icon = FluxIcons.PersonAdd,
                                iconBg = Color(0xFF22C55E),
                                title = strings.inviteFriend,
                                moreLabel = strings.moreLabel,
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, strings.shareInviteText)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, strings.inviteFriend))
                                },
                                testTag = "settings_invite"
                            )
                        }
                    }
                }
            }

            Text(
                text = "flux • Версия 1.4",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 2.dp)
            )

            Spacer(modifier = Modifier.height(if (showEdgeRail) 16.dp else 92.dp))
        }
    }

    if (showAvatarZoomDialog && !currentUser?.avatarLocalPath.isNullOrBlank()) {
        val avatarPath = currentUser!!.avatarLocalPath!!
        Dialog(
            onDismissRequest = { showAvatarZoomDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.92f))
                    .clickable { showAvatarZoomDialog = false },
                contentAlignment = Alignment.Center
            ) {
                val model: Any = if (avatarPath.startsWith("http", ignoreCase = true)) avatarPath else File(avatarPath)
                AsyncImage(
                    model = model,
                    contentDescription = displayName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .clip(RoundedCornerShape(24.dp))
                )
                IconButton(
                    onClick = { showAvatarZoomDialog = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(12.dp)
                ) {
                    Icon(
                        imageVector = FluxIcons.Close,
                        contentDescription = strings.close,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }

    if (showProfileQrDialog) {
        val qrSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showProfileQrDialog = false },
            sheetState = qrSheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp)
            ) {
                Text(
                    text = "Мой QR-код",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = Color.White,
                    shadowElevation = 6.dp
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(18.dp)
                    ) {
                        FluxQrCodeView(
                            content = profileLink,
                            modifier = Modifier.size(230.dp),
                            foregroundColor = Color(0xFF101828),
                            backgroundColor = Color.White
                        )
                        // Centered Flux monogram badge inside QR
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            border = BorderStroke(3.dp, Color.White),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "F",
                                    fontFamily = RubikFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                        }
                    }
                }
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = profileLink,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = {
                            clipboard.setText(AnnotatedString(profileLink))
                            showProfileQrDialog = false
                        },
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("settings_qr_copy_link_button")
                    ) {
                        Icon(FluxIcons.Copy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Копировать ссылку", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = {
                            showProfileQrDialog = false
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, profileLink)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Поделиться профилем"))
                        },
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("settings_qr_share_button")
                    ) {
                        Icon(FluxIcons.Share, contentDescription = "Поделиться", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupDivider() {
    val visual = LocalFluxVisualConfig.current
    HorizontalDivider(
        thickness = if (visual.isNewDesign) 1.dp else 0.75.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (visual.isNewDesign) 0.35f else 0.22f),
        modifier = Modifier.padding(start = 58.dp, end = if (visual.isNewDesign) 0.dp else 16.dp)
    )
}

@Composable
private fun SwatchSquare(color: Color) {
    Surface(
        modifier = Modifier.size(14.dp),
        shape = RoundedCornerShape(4.dp),
        color = color,
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    ) {}
}

@Composable
private fun SettingsMenuRow(
    icon: ImageVector,
    iconBg: Color,
    title: String,
    moreLabel: String,
    onClick: () -> Unit,
    testTag: String,
    extraSubtitleContent: (@Composable () -> Unit)? = null
) {
    val visual = LocalFluxVisualConfig.current
    if (visual.isNewDesign) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 17.dp)
                .testTag(testTag),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                extraSubtitleContent?.invoke()
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (moreLabel.isNotBlank() && moreLabel != "•••") {
                    Text(
                        text = moreLabel,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = FluxIcons.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = iconBg,
            modifier = Modifier.size(32.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground
            )
            extraSubtitleContent?.invoke()
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (moreLabel.isNotBlank() && moreLabel != "•••") {
                Text(
                    text = moreLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = FluxIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
