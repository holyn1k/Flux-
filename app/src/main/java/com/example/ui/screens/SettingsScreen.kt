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
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SupervisorAccount
import androidx.compose.material.icons.rounded.VpnKey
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
import com.example.ui.components.FluxEdgeRail
import com.example.ui.theme.LocalFluxColors
import com.example.ui.theme.RubikFontFamily

enum class SettingsSection {
    PROFILE,
    ACCOUNTS,
    SECURITY,
    APPEARANCE,
    NOTIFICATIONS,
    PRIVACY,
    LANGUAGE,
    VPN,
    GIFTS,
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
    onOpenSection: (SettingsSection) -> Unit
) {
    val context = LocalContext.current
    val fluxColors = LocalFluxColors.current

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Left-edge vertical navigation rail matching Sketch 4 ("Чаты и сообщества")
        FluxEdgeRail(
            label = strings.chatsAndCommunities,
            isLeftEdge = true,
            onClick = onBackToChats,
            testTag = "edge_rail_chats"
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Text(
                text = strings.settings,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            // Profile row matching Sketch 4 ("Профиль +7... >")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenSection(SettingsSection.PROFILE) }
                    .padding(vertical = 10.dp)
                    .testTag("settings_profile_row"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val displayName = listOfNotNull(
                    currentUser?.firstName?.takeIf { it.isNotBlank() },
                    currentUser?.lastName?.takeIf { it.isNotBlank() }
                ).joinToString(" ").ifBlank { strings.profile }

                FluxAvatar(
                    title = displayName,
                    localPath = currentUser?.avatarLocalPath,
                    size = 52.dp
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = currentUser?.phoneNumber?.takeIf { it.isNotBlank() } ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = strings.profile,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (accounts.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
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

            HorizontalDivider(
                thickness = 1.2.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                modifier = Modifier.padding(vertical = 6.dp)
            )

            SettingsMenuRow(
                icon = Icons.Rounded.SupervisorAccount,
                title = strings.accountsLabel,
                moreLabel = "${accounts.size.coerceAtLeast(1)}",
                onClick = { onOpenSection(SettingsSection.ACCOUNTS) },
                testTag = "settings_accounts"
            )

            SettingsMenuRow(
                icon = Icons.Rounded.Lock,
                title = strings.security,
                moreLabel = strings.moreLabel,
                onClick = { onOpenSection(SettingsSection.SECURITY) },
                testTag = "settings_security"
            )

            // Appearance row with the 3 mini theme swatch squares from Sketch 4!
            SettingsMenuRow(
                icon = Icons.Rounded.Brush,
                title = strings.appearance,
                moreLabel = strings.moreLabel,
                onClick = { onOpenSection(SettingsSection.APPEARANCE) },
                testTag = "settings_appearance",
                extraSubtitleContent = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 3.dp)
                    ) {
                        SwatchSquare(fluxColors.stripeMint)
                        SwatchSquare(fluxColors.stripeLavender)
                        SwatchSquare(fluxColors.stripeSky)
                    }
                }
            )

            SettingsMenuRow(
                icon = Icons.Rounded.Notifications,
                title = strings.notifications,
                moreLabel = strings.moreLabel,
                onClick = { onOpenSection(SettingsSection.NOTIFICATIONS) },
                testTag = "settings_notifications"
            )

            SettingsMenuRow(
                icon = Icons.Rounded.Shield,
                title = strings.privacy,
                moreLabel = strings.moreLabel,
                onClick = { onOpenSection(SettingsSection.PRIVACY) },
                testTag = "settings_privacy"
            )

            SettingsMenuRow(
                icon = Icons.Rounded.Language,
                title = strings.appLanguageLabel,
                moreLabel = strings.moreLabel,
                onClick = { onOpenSection(SettingsSection.LANGUAGE) },
                testTag = "settings_language"
            )

            SettingsMenuRow(
                icon = Icons.Rounded.VpnKey,
                title = strings.vpnBypass,
                moreLabel = strings.moreLabel,
                onClick = { onOpenSection(SettingsSection.VPN) },
                testTag = "settings_vpn"
            )

            SettingsMenuRow(
                icon = Icons.Rounded.CardGiftcard,
                title = strings.giftsAndStars,
                moreLabel = strings.moreLabel,
                onClick = { onOpenSection(SettingsSection.GIFTS) },
                testTag = "settings_gifts"
            )

            HorizontalDivider(
                thickness = 1.2.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                modifier = Modifier.padding(vertical = 8.dp)
            )

            // "flux для бизнеса" row matching Sketch 4
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenSection(SettingsSection.BUSINESS) }
                    .padding(vertical = 12.dp)
                    .testTag("settings_business"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = strings.fluxForBusiness,
                    fontFamily = RubikFontFamily,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(
                thickness = 1.2.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                modifier = Modifier.padding(vertical = 8.dp)
            )

            SettingsMenuRow(
                icon = Icons.AutoMirrored.Rounded.HelpOutline,
                title = strings.help,
                moreLabel = strings.moreLabel,
                onClick = { onOpenSection(SettingsSection.HELP) },
                testTag = "settings_help"
            )

            SettingsMenuRow(
                icon = Icons.Rounded.Info,
                title = strings.aboutApp,
                moreLabel = strings.moreLabel,
                onClick = { onOpenSection(SettingsSection.ABOUT) },
                testTag = "settings_about"
            )

            SettingsMenuRow(
                icon = Icons.Rounded.PersonAdd,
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

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SwatchSquare(color: Color) {
    Surface(
        modifier = Modifier.size(14.dp),
        shape = RoundedCornerShape(3.dp),
        color = color,
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline)
    ) {}
}

@Composable
private fun SettingsMenuRow(
    icon: ImageVector,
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
            .padding(vertical = 11.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onBackground
            )
            extraSubtitleContent?.invoke()
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = moreLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
