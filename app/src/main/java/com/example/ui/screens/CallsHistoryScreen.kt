package com.example.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.VideoCall
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CallRecordUi
import com.example.data.MaxUiHelpers
import com.example.localization.FluxStrings
import com.example.ui.components.FluxAvatar
import com.example.ui.components.FluxPastelBanner
import com.example.ui.components.FluxWallpaperBackground

@Composable
fun CallsHistoryScreen(
    strings: FluxStrings,
    callHistory: List<CallRecordUi>,
    onBack: (() -> Unit)? = null,
    onStartCall: (Long, Boolean) -> Unit,
    onClearHistory: () -> Unit,
    onCreateCallLink: (title: String, isVideo: Boolean) -> Unit = { _, _ -> },
    onJoinCallByLink: (link: String) -> Unit = {},
    onRefreshCalls: () -> Unit = {}
) {
    androidx.compose.runtime.LaunchedEffect(Unit) {
        onRefreshCalls()
    }
    var confirmClear by remember { mutableStateOf(false) }
    var showCreateLinkDialog by remember { mutableStateOf(false) }
    var showJoinLinkDialog by remember { mutableStateOf(false) }
    var conferenceTitleInput by remember { mutableStateOf("") }
    var joinLinkInput by remember { mutableStateOf("") }
    var showMissedOnly by remember { mutableStateOf(false) }
    val visual = com.example.ui.theme.LocalFluxVisualConfig.current
    val isNew = visual.isNewDesign
    val displayedCalls = remember(callHistory, showMissedOnly) {
        if (showMissedOnly) callHistory.filter { it.isMissed } else callHistory
    }
    val missedCount = remember(callHistory) { callHistory.count { it.isMissed } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            FluxPastelBanner {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(
                                start = if (onBack != null) 8.dp else 20.dp,
                                end = 8.dp,
                                top = if (isNew) 14.dp else 10.dp,
                                bottom = 8.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (onBack != null) {
                                IconButton(
                                    onClick = onBack,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("calls_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = strings.close
                                    )
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text = if (isNew) "Звонки" else strings.callsHistoryTitle,
                                fontFamily = if (isNew) com.example.ui.theme.UnboundedFontFamily else null,
                                fontSize = if (isNew) androidx.compose.ui.unit.TextUnit(24f, androidx.compose.ui.unit.TextUnitType.Sp) else androidx.compose.ui.unit.TextUnit.Unspecified,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (callHistory.isNotEmpty()) {
                            IconButton(
                                onClick = { confirmClear = true },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("calls_clear_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteSweep,
                                    contentDescription = strings.clearHistory,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                    if (isNew) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            com.example.ui.components.FluxUnderlineTabPill(
                                label = "Все",
                                selected = !showMissedOnly,
                                onClick = { showMissedOnly = false },
                                testTag = "calls_tab_all"
                            )
                            com.example.ui.components.FluxUnderlineTabPill(
                                label = "Пропущенные",
                                count = missedCount,
                                selected = showMissedOnly,
                                onClick = { showMissedOnly = true },
                                testTag = "calls_tab_missed"
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            FluxWallpaperBackground()

            LazyColumn(
                contentPadding = PaddingValues(
                    horizontal = if (isNew) 0.dp else 14.dp,
                    vertical = 12.dp
                ),
                verticalArrangement = Arrangement.spacedBy(if (isNew) 2.dp else 10.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("calls_history_list")
            ) {
                item(key = "call_conference_actions") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = if (isNew) 16.dp else 0.dp, vertical = if (isNew) 6.dp else 0.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(if (isNew) 20.dp else 18.dp),
                            color = if (isNew) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                            border = if (isNew) null else BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    conferenceTitleInput = ""
                                    showCreateLinkDialog = true
                                }
                                .testTag("create_call_link_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.VideoCall,
                                            contentDescription = "Создать ссылку",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "Создать ссылку",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Групповой видеозвонок MAX",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                                    maxLines = 2
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(if (isNew) 20.dp else 18.dp),
                            color = if (isNew) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                            border = if (isNew) null else BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.30f)),
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    joinLinkInput = ""
                                    showJoinLinkDialog = true
                                }
                                .testTag("join_call_link_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Link,
                                            contentDescription = "Войти по ссылке",
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "Войти по ссылке",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Вставьте max.ru/call/…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2
                                )
                            }
                        }
                    }
                }

                if (displayedCalls.isEmpty()) {
                    item(key = "empty_calls") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 56.dp, horizontal = 24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                modifier = Modifier.size(72.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.PhoneInTalk,
                                        contentDescription = strings.callsHistoryTitle,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = if (showMissedOnly) "Нет пропущенных звонков" else strings.noCallsYet,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                } else {
                    items(displayedCalls, key = { it.id }) { item ->
                        Surface(
                            shape = if (isNew) RoundedCornerShape(0.dp) else RoundedCornerShape(18.dp),
                            color = if (isNew) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                            border = if (isNew) null else BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateContentSize()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = if (isNew) 20.dp else 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FluxAvatar(
                                    title = item.peerName,
                                    localPath = item.peerAvatarPath,
                                    size = 48.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.peerName.ifBlank { "MAX" },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        val dirIcon = when {
                                            item.isMissed -> Icons.AutoMirrored.Rounded.CallMissed
                                            item.isOutgoing -> Icons.AutoMirrored.Rounded.CallMade
                                            else -> Icons.AutoMirrored.Rounded.CallReceived
                                        }
                                        val dirColor = if (item.isMissed) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        }
                                        Icon(
                                            imageVector = dirIcon,
                                            contentDescription = null,
                                            tint = dirColor,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        val durPart = if (item.durationSec > 0) {
                                            " • ${MaxUiHelpers.formatDuration(item.durationSec)}"
                                        } else {
                                            ""
                                        }
                                        Text(
                                            text = "${MaxUiHelpers.formatTimestamp(item.timestampSec.toInt())}$durPart",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onStartCall(item.peerUserId, false) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("call_back_audio_${item.peerUserId}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Call,
                                        contentDescription = strings.callAction,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = { onStartCall(item.peerUserId, true) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("call_back_video_${item.peerUserId}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Videocam,
                                        contentDescription = strings.videoCallAction,
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateLinkDialog) {
        AlertDialog(
            onDismissRequest = { showCreateLinkDialog = false },
            title = { Text("Создать видеоконференцию", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Будет создана ссылка MAX, по которой смогут присоединиться другие участники.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = conferenceTitleInput,
                        onValueChange = { conferenceTitleInput = it },
                        label = { Text("Название (необязательно)") },
                        placeholder = { Text("Видеоконференция MAX") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val t = conferenceTitleInput.trim()
                    showCreateLinkDialog = false
                    onCreateCallLink(t, true)
                }) {
                    Text("Создать")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateLinkDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (showJoinLinkDialog) {
        AlertDialog(
            onDismissRequest = { showJoinLinkDialog = false },
            title = { Text("Войти в звонок по ссылке", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = joinLinkInput,
                        onValueChange = { joinLinkInput = it },
                        label = { Text("Ссылка на конференцию") },
                        placeholder = { Text("https://max.ru/call/…") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val l = joinLinkInput.trim()
                        showJoinLinkDialog = false
                        onJoinCallByLink(l)
                    },
                    enabled = joinLinkInput.isNotBlank()
                ) {
                    Text("Войти")
                }
            },
            dismissButton = {
                TextButton(onClick = { showJoinLinkDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(strings.clearHistory) },
            text = { Text(strings.callsHistoryTitle) },
            confirmButton = {
                Button(
                    onClick = {
                        confirmClear = false
                        onClearHistory()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(strings.delete)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}
