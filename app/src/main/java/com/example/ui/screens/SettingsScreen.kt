package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SupervisorAccount
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AccountSlotUi
import com.example.data.UserProfileUi
import com.example.localization.FluxStrings
import com.example.ui.components.FluxAvatar
import com.example.ui.components.FluxBadge
import com.example.ui.components.FluxEdgeRail
import com.example.ui.components.FluxFlowEntrance
import com.example.ui.components.FluxVerifiedBadge
import com.example.ui.theme.LocalFluxColors
import com.example.ui.theme.RubikFontFamily

import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.VerifiedUser

enum class SettingsSection {
    PROFILE,
    DIGITAL_ID,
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

@Composable
fun SettingsScreen(
    strings: FluxStrings,
    currentUser: UserProfileUi?,
    accounts: List<AccountSlotUi> = emptyList(),
    activeAccountId: String = "default",
    onSwitchAccount: (String) -> Unit = {},
    onBackToChats: () -> Unit,
    onOpenSection: (SettingsSection) -> Unit,
    showEdgeRail: Boolean = true
) {
    val context = LocalContext.current
    val fluxColors = LocalFluxColors.current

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
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = strings.settings,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenSection(SettingsSection.PROFILE) }
                    .testTag("settings_profile_row")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val displayName = listOfNotNull(
                        currentUser?.firstName?.takeIf { it.isNotBlank() },
                        currentUser?.lastName?.takeIf { it.isNotBlank() }
                    ).joinToString(" ").ifBlank { strings.profile }

                    FluxAvatar(
                        title = displayName,
                        localPath = currentUser?.avatarLocalPath,
                        size = 54.dp
                    )

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = displayName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (currentUser?.isVerified == true) {
                                FluxVerifiedBadge(
                                    size = 16.dp,
                                    contentDescription = strings.verifiedBadgeLabel
                                )
                            }
                            FluxBadge(
                                userId = currentUser?.id,
                                displayName = displayName,
                                size = 17.dp
                            )
                        }
                        val subtitle = buildString {
                            currentUser?.phoneNumber?.takeIf { it.isNotBlank() }?.let { append(it) }
                            currentUser?.username?.takeIf { it.isNotBlank() }?.let {
                                if (isNotEmpty()) append(" • ")
                                append("@$it")
                            }
                        }
                        if (subtitle.isNotEmpty()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = strings.profile,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Digital ID quick-access card right under Profile
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenSection(SettingsSection.DIGITAL_ID) }
                    .testTag("settings_digital_id_card")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.QrCode2,
                                contentDescription = "Цифровой ID",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Цифровой ID",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = if ((currentUser?.id ?: 0L) > 0L) {
                                "ID: ${currentUser?.id} • QR-код и поиск по ID"
                            } else {
                                "Ваш цифровой ID, QR-код и поиск"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (accounts.size > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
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

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.32f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    SettingsMenuRow(
                        icon = Icons.Rounded.SupervisorAccount,
                        iconBg = Color(0xFF4C8BF5),
                        title = strings.accountsLabel,
                        moreLabel = "${accounts.size.coerceAtLeast(1)}",
                        onClick = { onOpenSection(SettingsSection.ACCOUNTS) },
                        testTag = "settings_accounts"
                    )
                    SettingsGroupDivider()
                    SettingsMenuRow(
                        icon = Icons.Rounded.Lock,
                        iconBg = Color(0xFF43A047),
                        title = strings.security,
                        moreLabel = strings.moreLabel,
                        onClick = { onOpenSection(SettingsSection.SECURITY) },
                        testTag = "settings_security"
                    )
                    SettingsGroupDivider()
                    SettingsMenuRow(
                        icon = Icons.Rounded.Brush,
                        iconBg = Color(0xFF8E5AE0),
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
                    SettingsGroupDivider()
                    SettingsMenuRow(
                        icon = Icons.Rounded.Notifications,
                        iconBg = Color(0xFFEF5350),
                        title = strings.notifications,
                        moreLabel = strings.moreLabel,
                        onClick = { onOpenSection(SettingsSection.NOTIFICATIONS) },
                        testTag = "settings_notifications"
                    )
                    SettingsGroupDivider()
                    SettingsMenuRow(
                        icon = Icons.Rounded.Shield,
                        iconBg = Color(0xFF546E7A),
                        title = strings.privacy,
                        moreLabel = strings.moreLabel,
                        onClick = { onOpenSection(SettingsSection.PRIVACY) },
                        testTag = "settings_privacy"
                    )
                    SettingsGroupDivider()
                    SettingsMenuRow(
                        icon = Icons.Rounded.VerifiedUser,
                        iconBg = Color(0xFF2E7D32),
                        title = "Разрешения",
                        moreLabel = "Камера, микр., гео",
                        onClick = { onOpenSection(SettingsSection.PERMISSIONS) },
                        testTag = "settings_permissions"
                    )
                    SettingsGroupDivider()
                    SettingsMenuRow(
                        icon = Icons.Rounded.Storage,
                        iconBg = Color(0xFF26A69A),
                        title = "Память и кеш",
                        moreLabel = strings.moreLabel,
                        onClick = { onOpenSection(SettingsSection.STORAGE) },
                        testTag = "settings_storage"
                    )
                    SettingsGroupDivider()
                    SettingsMenuRow(
                        icon = Icons.Rounded.Language,
                        iconBg = Color(0xFF00ACC1),
                        title = strings.appLanguageLabel,
                        moreLabel = strings.moreLabel,
                        onClick = { onOpenSection(SettingsSection.LANGUAGE) },
                        testTag = "settings_language"
                    )
                }
            }

            // "flux: Папки и ответы" Highlight Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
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
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.32f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    SettingsMenuRow(
                        icon = Icons.AutoMirrored.Rounded.HelpOutline,
                        iconBg = Color(0xFFFF9800),
                        title = strings.help,
                        moreLabel = strings.moreLabel,
                        onClick = { onOpenSection(SettingsSection.HELP) },
                        testTag = "settings_help"
                    )
                    SettingsGroupDivider()
                    SettingsMenuRow(
                        icon = Icons.Rounded.Info,
                        iconBg = Color(0xFF5C6BC0),
                        title = strings.aboutApp,
                        moreLabel = "v1.3",
                        onClick = { onOpenSection(SettingsSection.ABOUT) },
                        testTag = "settings_about"
                    )
                    SettingsGroupDivider()
                    SettingsMenuRow(
                        icon = Icons.Rounded.PersonAdd,
                        iconBg = Color(0xFF66BB6A),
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

            Text(
                text = "flux • Версия 1.3",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 2.dp)
            )

            Spacer(modifier = Modifier.height(if (showEdgeRail) 16.dp else 92.dp))
        }
    }
}

@Composable
private fun SettingsGroupDivider() {
    HorizontalDivider(
        thickness = 0.75.dp,
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f),
        modifier = Modifier.padding(start = 56.dp, end = 14.dp)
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(9.dp),
            color = iconBg,
            modifier = Modifier.size(30.dp)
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
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
