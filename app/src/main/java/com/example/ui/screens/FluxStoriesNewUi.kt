package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.view.Surface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.MirrorMode
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.StoryContentUi
import com.example.data.StoryStatusUi
import com.example.ui.components.FluxAvatar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI

private val StoryAvatarSize = 62.dp
private val StoryInnerAvatarSize = 52.dp
private val StoryCellGap = 12.dp
private val StoriesRowPadding = 14.dp

/**
 * Exact 1-to-1 segmented circular story ring matching original StoryRing.kt:
 * 2.5.dp rounded-cap arcs with 5.dp gap, starting at 270 degrees, unseen in primary, seen in outlineVariant.
 */
fun Modifier.fluxStoryRing(
    stories: List<StoryStatusUi>,
    unreadColor: Color,
    readColor: Color,
    strokeWidth: Dp = 2.5.dp,
    gapDp: Dp = 5.dp
): Modifier = drawWithCache {
    val strokePx = strokeWidth.toPx()
    val inset = strokePx / 2f
    val diameter = size.minDimension - strokePx
    val topLeft = Offset(inset, inset)
    val arcSize = Size(diameter, diameter)
    val style = Stroke(width = strokePx, cap = StrokeCap.Round)
    val count = stories.size.coerceAtLeast(1)
    val radius = (diameter / 2f).coerceAtLeast(1f)
    val gapDeg = ((gapDp.toPx() / radius) * (180.0 / PI)).toFloat().coerceIn(4f, 24f)

    onDrawBehind {
        if (count == 1) {
            val unread = !stories.first().isViewed
            drawArc(
                color = if (unread) unreadColor else readColor,
                startAngle = 270f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = style
            )
        } else {
            val step = 360f / count
            val sweep = (step - gapDeg).coerceAtLeast(4f)
            stories.forEachIndexed { idx, st ->
                drawArc(
                    color = if (!st.isViewed) unreadColor else readColor,
                    startAngle = 270f + idx * step + gapDeg / 2f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = style
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FluxNewStoriesRow(
    storyStatuses: List<StoryStatusUi>,
    currentUserId: Long,
    currentUserName: String,
    currentUserAvatarPath: String?,
    nestedScrollLock: NestedScrollConnection,
    onAddStoryClick: () -> Unit,
    onOpenStory: (StoryStatusUi) -> Unit,
    onOpenChat: (Long) -> Unit,
    onRefreshStories: () -> Unit
) {
    val cs = MaterialTheme.colorScheme

    val ownStories = remember(storyStatuses, currentUserId) {
        storyStatuses.filter {
            it.senderChatId == 0L || (currentUserId > 0L && (it.authorId == currentUserId || it.senderChatId == currentUserId))
        }.sortedBy { it.date }
    }
    val otherGroups = remember(storyStatuses, currentUserId) {
        storyStatuses
            .filterNot {
                it.senderChatId == 0L || (currentUserId > 0L && (it.authorId == currentUserId || it.senderChatId == currentUserId))
            }
            .groupBy { it.normalizedAuthorKey() }
            .values
            .map { list ->
                val ordered = list.sortedBy { it.date }
                val first = ordered.first()
                AuthorStoryGroup(
                    key = first.normalizedAuthorKey(),
                    authorId = first.authorId,
                    senderChatId = first.senderChatId,
                    senderName = first.senderName,
                    senderAvatarPath = ordered.firstNotNullOfOrNull { it.senderAvatarPath?.takeIf { p -> p.isNotBlank() } },
                    stories = ordered
                )
            }
            .sortedByDescending { it.hasUnseen }
    }

    LazyRow(
        contentPadding = PaddingValues(horizontal = StoriesRowPadding, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(StoryCellGap),
        modifier = Modifier
            .fillMaxWidth()
            .nestedScroll(nestedScrollLock)
            .testTag("new_stories_row")
    ) {
        // Own story cell with 24.dp MaterialTheme.shapes.small '+' badge
        item(key = "own_story_cell") {
            val hasOwn = ownStories.isNotEmpty()
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(68.dp)
                    .combinedClickable(
                        onClick = {
                            if (hasOwn) onOpenStory(ownStories.firstOrNull { !it.isViewed } ?: ownStories.first())
                            else onAddStoryClick()
                        },
                        onLongClick = onAddStoryClick
                    )
                    .testTag("add_my_story_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(StoryAvatarSize)
                        .then(
                            if (hasOwn) {
                                Modifier.fluxStoryRing(
                                    stories = ownStories,
                                    unreadColor = cs.primary,
                                    readColor = cs.outlineVariant
                                )
                            } else Modifier
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    FluxAvatar(
                        title = currentUserName.ifBlank { "Я" },
                        localPath = currentUserAvatarPath,
                        size = StoryInnerAvatarSize
                    )
                    // 24.dp rounded-square MaterialTheme.shapes.small '+' badge at BottomEnd
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(24.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(cs.primary)
                            .border(2.dp, cs.surface, MaterialTheme.shapes.small)
                            .clickable(onClick = onAddStoryClick),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Добавить историю",
                            tint = cs.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (hasOwn) "Моя история" else "Добавить",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (hasOwn) FontWeight.Medium else FontWeight.SemiBold,
                    color = if (hasOwn) cs.onSurface else cs.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        items(otherGroups, key = { it.key }) { group ->
            var menuExpanded by remember { mutableStateOf(false) }
            val latest = group.stories.last()
            val thumb = group.senderAvatarPath ?: when (val c = latest.content) {
                is StoryContentUi.Photo -> c.localPath?.takeIf { File(it).exists() } ?: c.remoteUrl
                is StoryContentUi.Video -> group.senderAvatarPath
            }
            val hasUnread = group.hasUnseen

            Box {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(68.dp)
                        .combinedClickable(
                            onClick = {
                                val startStory = group.stories.firstOrNull { !it.isViewed } ?: group.stories.first()
                                onOpenStory(startStory)
                            },
                            onLongClick = { menuExpanded = true }
                        )
                ) {
                    Box(
                        modifier = Modifier
                            .size(StoryAvatarSize)
                            .fluxStoryRing(
                                stories = group.stories,
                                unreadColor = cs.primary,
                                readColor = cs.outlineVariant
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        FluxAvatar(
                            title = group.senderName,
                            localPath = thumb,
                            size = StoryInnerAvatarSize
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = group.senderName.substringBefore(" "),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (hasUnread) FontWeight.Medium else FontWeight.Normal,
                        color = if (hasUnread) cs.onSurface else cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    if (group.senderChatId != 0L) {
                        DropdownMenuItem(
                            text = { Text("Написать сообщение") },
                            onClick = {
                                menuExpanded = false
                                onOpenChat(group.senderChatId)
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Обновить истории") },
                        onClick = {
                            menuExpanded = false
                            onRefreshStories()
                        }
                    )
                }
            }
        }

        // Subtle refresh circle at end of stories strip
        item(key = "refresh_stories_cell") {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(60.dp)
                    .clickable(onClick = onRefreshStories)
                    .testTag("refresh_stories_button")
            ) {
                Box(
                    modifier = Modifier.size(StoryAvatarSize),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = cs.surfaceContainerHigh,
                        modifier = Modifier.size(StoryInnerAvatarSize)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Обновить истории",
                                tint = cs.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Обновить",
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Compact folded 3-avatar story stack for scrolled top header (matches StoriesFold.kt).
 */
@Composable
fun FluxNewFoldedStoriesStack(
    storyStatuses: List<StoryStatusUi>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val topGroups = remember(storyStatuses) {
        storyStatuses
            .groupBy { it.normalizedAuthorKey() }
            .values
            .map { it.sortedBy { s -> s.date } }
            .sortedByDescending { list -> list.any { !it.isViewed } }
            .take(3)
    }
    if (topGroups.isEmpty()) return

    val widthDp = 30.dp + 18.dp * (topGroups.size - 1)
    Box(
        modifier = modifier
            .width(widthDp)
            .height(32.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.CenterStart
    ) {
        topGroups.forEachIndexed { idx, list ->
            val first = list.first()
            Box(
                modifier = Modifier
                    .offset(x = (idx * 18).dp)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(cs.surface)
                    .fluxStoryRing(
                        stories = list,
                        unreadColor = cs.primary,
                        readColor = cs.outlineVariant,
                        strokeWidth = 1.8.dp,
                        gapDp = 3.dp
                    ),
                contentAlignment = Alignment.Center
            ) {
                FluxAvatar(
                    title = first.senderName,
                    localPath = first.senderAvatarPath,
                    size = 24.dp
                )
            }
        }
    }
}

/**
 * Exact 1-to-1 dark StoryPublishSheet.kt:
 * Privacy radios (Everyone / Contacts) + expandable Duration picker (6/12/24/48h) + Publish button.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FluxNewStoryPublishSheet(
    initialCaption: String = "",
    isPublishing: Boolean = false,
    onDismiss: () -> Unit,
    onPublish: (caption: String, audience: String, lifetimeHours: Int) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var caption by remember(initialCaption) { mutableStateOf(initialCaption) }
    var audience by remember { mutableStateOf("everyone") } // "everyone" | "contacts"
    var lifetimeHours by remember { mutableIntStateOf(24) }
    var durationExpanded by remember { mutableStateOf(false) }
    val chevronAngle by animateFloatAsState(
        targetValue = if (durationExpanded) 180f else 0f,
        animationSpec = tween(180),
        label = "duration_chevron"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = Color(0xFF1A1B20),
        contentColor = Color.White,
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 38.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.3f))
                )
            }
        },
        contentWindowInsets = { WindowInsets(0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Поделиться историей",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = Color.White.copy(alpha = 0.72f))
                }
            }

            // Optional caption input pill
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (caption.isEmpty()) {
                    Text("Добавить подпись…", color = Color.White.copy(alpha = 0.5f), fontSize = 15.sp)
                }
                BasicTextField(
                    value = caption,
                    onValueChange = { caption = it },
                    textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                    cursorBrush = SolidColor(cs.primary),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Text(
                text = "Кто может видеть историю",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.62f)
            )

            // Audience Option 1: Everyone
            StoryAudienceRow(
                icon = Icons.Rounded.Public,
                iconBg = cs.primaryContainer,
                iconTint = cs.onPrimaryContainer,
                title = "Все",
                subtitle = "Любой пользователь",
                selected = audience == "everyone",
                onClick = { audience = "everyone" }
            )

            // Audience Option 2: Contacts
            StoryAudienceRow(
                icon = Icons.Rounded.Group,
                iconBg = cs.tertiaryContainer,
                iconTint = cs.onTertiaryContainer,
                title = "Контакты",
                subtitle = "Только ваши контакты",
                selected = audience == "contacts",
                onClick = { audience = "contacts" }
            )

            HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

            // Expandable Duration Row (6 / 12 / 24 / 48 hours)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { durationExpanded = !durationExpanded }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.1f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Срок публикации", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text("Исчезнет через $lifetimeHours ч", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
                }
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.rotate(chevronAngle)
                )
            }

            AnimatedVisibility(visible = durationExpanded) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(6, 12, 24, 48).forEach { hrs ->
                        val active = lifetimeHours == hrs
                        Surface(
                            onClick = { lifetimeHours = hrs },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) cs.primary else Color.White.copy(alpha = 0.08f),
                            modifier = Modifier.weight(1f).height(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "$hrs ч",
                                    color = if (active) cs.onPrimary else Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = { onPublish(caption.trim(), audience, lifetimeHours) },
                enabled = !isPublishing,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("story_publish_confirm_btn")
            ) {
                if (isPublishing) {
                    CircularProgressIndicator(color = cs.onPrimary, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                } else {
                    Text("Опубликовать", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun StoryAudienceRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(shape = CircleShape, color = iconBg, modifier = Modifier.size(40.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(21.dp))
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
        }
        RadioButton(selected = selected, onClick = onClick)
    }
}

private val StoryTextGradients = listOf(
    listOf(Color(0xFF4F46E5), Color(0xFF9333EA)),
    listOf(Color(0xFF0EA5E9), Color(0xFF2563EB)),
    listOf(Color(0xFFF97316), Color(0xFFEC4899)),
    listOf(Color(0xFF10B981), Color(0xFF059669)),
    listOf(Color(0xFF1E293B), Color(0xFF0F172A))
)

/**
 * Live CameraX Story Capture dialog:
 * Black background, 14.dp rounded live camera viewfinder (Photo & Video) or gradient Text composer,
 * top controls (Close, Flash/Torch, Mic mute, live recording timer, Text mode),
 * bottom row (48.dp Gallery picker + 72.dp animated shutter + 48.dp Camera Flip), and Фото / Видео / Текст tabs.
 */
@Composable
fun FluxNewStoryCaptureDialog(
    onDismiss: () -> Unit,
    onPickPhotoOrVideo: () -> Unit,
    onTextStoryRendered: (String) -> Unit,
    onCapturedMedia: (path: String, isVideo: Boolean) -> Unit = { path, _ -> onTextStoryRendered(path) }
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val localView = LocalView.current
    val scope = rememberCoroutineScope()
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }

    var captureMode by remember { mutableIntStateOf(0) } // 0 = Фото, 1 = Видео, 2 = Текст
    var gradientIdx by remember { mutableIntStateOf(0) }
    var storyText by remember { mutableStateOf("") }
    var renderingText by remember { mutableStateOf(false) }

    // CameraX state
    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasAudioPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var torchOn by remember { mutableStateOf(false) }
    var hasFlash by remember { mutableStateOf(false) }
    var micMuted by remember { mutableStateOf(false) }
    var isTakingPhoto by remember { mutableStateOf(false) }
    var isRecording by remember { mutableStateOf(false) }
    var recordingSeconds by remember { mutableIntStateOf(0) }
    var cameraError by remember { mutableStateOf<String?>(null) }

    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var activeRecording by remember { mutableStateOf<Recording?>(null) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasCameraPerm = grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        hasAudioPerm = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPerm || !hasAudioPerm) {
            permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        }
    }

    // Live timer while recording video
    LaunchedEffect(isRecording) {
        if (isRecording) {
            recordingSeconds = 0
            while (isRecording) {
                delay(1000L)
                recordingSeconds += 1
                if (recordingSeconds >= 60) {
                    activeRecording?.stop()
                    break
                }
            }
        } else {
            recordingSeconds = 0
        }
    }

    // Bind / rebind CameraX when mode, lens, or permission changes
    LaunchedEffect(captureMode, lensFacing, hasCameraPerm, previewView) {
        val pv = previewView
        if (captureMode == 2 || !hasCameraPerm || pv == null) {
            runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() }
            boundCamera = null
            imageCapture = null
            videoCapture = null
            return@LaunchedEffect
        }
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            runCatching {
                val provider = future.get()
                provider.unbindAll()
                val rotation = localView.display?.rotation ?: Surface.ROTATION_0
                val preview = Preview.Builder()
                    .setTargetRotation(rotation)
                    .build()
                    .also { it.setSurfaceProvider(pv.surfaceProvider) }
                val primarySelector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
                val selector = when {
                    runCatching { provider.hasCamera(primarySelector) }.getOrDefault(false) -> primarySelector
                    runCatching { provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false) -> CameraSelector.DEFAULT_BACK_CAMERA
                    else -> CameraSelector.DEFAULT_FRONT_CAMERA
                }
                if (captureMode == 0) {
                    val imgCap = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .setTargetRotation(rotation)
                        .build()
                    val cam = provider.bindToLifecycle(lifecycleOwner, selector, preview, imgCap)
                    boundCamera = cam
                    imageCapture = imgCap
                    videoCapture = null
                    hasFlash = cam.cameraInfo.hasFlashUnit()
                    torchOn = false
                    cameraError = null
                } else {
                    val recorder = Recorder.Builder()
                        .setQualitySelector(
                            QualitySelector.from(
                                Quality.HD,
                                FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
                            )
                        )
                        .build()
                    val vidCap = VideoCapture.Builder(recorder)
                        .setMirrorMode(MirrorMode.MIRROR_MODE_ON_FRONT_ONLY)
                        .build()
                    val cam = provider.bindToLifecycle(lifecycleOwner, selector, preview, vidCap)
                    boundCamera = cam
                    videoCapture = vidCap
                    imageCapture = null
                    hasFlash = cam.cameraInfo.hasFlashUnit()
                    torchOn = false
                    cameraError = null
                }
            }.onFailure { err ->
                cameraError = err.message ?: "Не удалось открыть камеру"
            }
        }, mainExecutor)
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { activeRecording?.stop() }
            runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() }
        }
    }

    fun takePhotoNow() {
        val cap = imageCapture ?: return
        if (isTakingPhoto) return
        isTakingPhoto = true
        val outFile = File(context.cacheDir, "story_cam_${System.currentTimeMillis()}.jpg")
        val metadata = ImageCapture.Metadata().apply {
            isReversedHorizontal = (lensFacing == CameraSelector.LENS_FACING_FRONT)
        }
        val outputOptions = ImageCapture.OutputFileOptions.Builder(outFile)
            .setMetadata(metadata)
            .build()
        cap.takePicture(
            outputOptions,
            mainExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    isTakingPhoto = false
                    if (outFile.exists() && outFile.length() > 0L) {
                        onCapturedMedia(outFile.absolutePath, false)
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    isTakingPhoto = false
                    cameraError = exception.message ?: "Ошибка съёмки фото"
                }
            }
        )
    }

    fun toggleVideoRecording() {
        if (isRecording) {
            runCatching { activeRecording?.stop() }
            return
        }
        val cap = videoCapture ?: return
        val outFile = File(context.cacheDir, "story_vid_${System.currentTimeMillis()}.mp4")
        val outputOptions = FileOutputOptions.Builder(outFile).build()
        var pending = cap.output.prepareRecording(context, outputOptions)
        if (hasAudioPerm && !micMuted) {
            @Suppress("MissingPermission")
            pending = pending.withAudioEnabled()
        }
        isRecording = true
        activeRecording = pending.start(mainExecutor) { event ->
            when (event) {
                is VideoRecordEvent.Finalize -> {
                    isRecording = false
                    activeRecording = null
                    if (!event.hasError() && outFile.exists() && outFile.length() > 0L) {
                        onCapturedMedia(outFile.absolutePath, true)
                    } else if (event.hasError()) {
                        cameraError = "Не удалось сохранить видео"
                    }
                }
                else -> Unit
            }
        }
    }

    val gradient = StoryTextGradients[gradientIdx % StoryTextGradients.size]
    val shutterInnerSize by animateDpAsState(
        targetValue = if (isRecording) 30.dp else 54.dp,
        animationSpec = tween(180),
        label = "shutter_inner_size"
    )
    val shutterCorner by animateDpAsState(
        targetValue = if (isRecording) 8.dp else 27.dp,
        animationSpec = tween(180),
        label = "shutter_corner"
    )
    val shutterColor by animateColorAsState(
        targetValue = when {
            captureMode == 1 -> Color(0xFFFF454B)
            captureMode == 2 -> MaterialTheme.colorScheme.primary
            else -> Color.White
        },
        animationSpec = tween(180),
        label = "shutter_color"
    )

    Dialog(
        onDismissRequest = {
            runCatching { activeRecording?.stop() }
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 14.dp rounded live camera / text-story stage
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (captureMode == 2) Brush.linearGradient(gradient)
                        else Brush.verticalGradient(listOf(Color(0xFF14161D), Color(0xFF0A0B0F)))
                    )
                    .pointerInput(captureMode, isRecording) {
                        if (captureMode != 2 && !isRecording) {
                            detectTapGestures(
                                onDoubleTap = {
                                    lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                                        CameraSelector.LENS_FACING_FRONT
                                    } else {
                                        CameraSelector.LENS_FACING_BACK
                                    }
                                }
                            )
                        }
                    }
            ) {
                // Center stage content
                if (captureMode == 2) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (storyText.isEmpty()) {
                            Text(
                                text = "Напишите историю…",
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        }
                        BasicTextField(
                            value = storyText,
                            onValueChange = { storyText = it },
                            textStyle = TextStyle(
                                color = Color.White,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            ),
                            cursorBrush = SolidColor(Color.White),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else if (hasCameraPerm) {
                    AndroidView(
                        factory = { ctx ->
                            PreviewView(ctx).apply {
                                scaleType = PreviewView.ScaleType.FILL_CENTER
                                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                previewView = this
                            }
                        },
                        update = { pv ->
                            if (previewView !== pv) previewView = pv
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    cameraError?.let { err ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Black.copy(alpha = 0.68f),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 24.dp)
                        ) {
                            Text(
                                text = err,
                                color = Color.White,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.12f),
                            modifier = Modifier.size(72.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Videocam,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                        Text(
                            text = "Нужен доступ к камере",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Чтобы снимать фото и видео для историй прямо здесь, разрешите доступ к камере и микрофону.",
                            color = Color.White.copy(alpha = 0.68f),
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = {
                                permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                            },
                            shape = CircleShape,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Разрешить камеру", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Top Scrim Controls
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        runCatching { activeRecording?.stop() }
                        onDismiss()
                    }) {
                        Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.45f), modifier = Modifier.size(40.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = Color.White)
                            }
                        }
                    }

                    // Live red recording timer pill
                    if (isRecording) {
                        val mins = recordingSeconds / 60
                        val secs = recordingSeconds % 60
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFFFF454B)
                        ) {
                            Text(
                                text = "● %02d:%02d".format(mins, secs),
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (captureMode != 2 && hasFlash) {
                            IconButton(onClick = {
                                val next = !torchOn
                                torchOn = next
                                runCatching { boundCamera?.cameraControl?.enableTorch(next) }
                            }) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (torchOn) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.45f),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (torchOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                                            contentDescription = "Вспышка",
                                            tint = Color.White
                                        )
                                    }
                                }
                            }
                        }
                        if (captureMode == 1 && !isRecording) {
                            IconButton(onClick = { micMuted = !micMuted }) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (micMuted) Color(0xFFFF454B).copy(alpha = 0.8f) else Color.Black.copy(alpha = 0.45f),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (micMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                            contentDescription = if (micMuted) "Микрофон выкл" else "Микрофон вкл",
                                            tint = Color.White
                                        )
                                    }
                                }
                            }
                        }
                        if (captureMode == 2) {
                            IconButton(onClick = { gradientIdx = (gradientIdx + 1) % StoryTextGradients.size }) {
                                Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.45f), modifier = Modifier.size(40.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Palette, contentDescription = "Фон", tint = Color.White)
                                    }
                                }
                            }
                        }
                        if (!isRecording) {
                            IconButton(onClick = { captureMode = if (captureMode == 2) 0 else 2 }) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (captureMode == 2) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.45f),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.TextFields, contentDescription = "Текстовая история", tint = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom Overlay Shutter Row inside stage
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // 48.dp rounded Gallery button (separate from shutter!)
                    Surface(
                        onClick = {
                            if (!isRecording) onPickPhotoOrVideo()
                        },
                        enabled = !isRecording,
                        shape = RoundedCornerShape(12.dp),
                        color = Color.Black.copy(alpha = 0.42f),
                        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.72f)),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("story_capture_gallery_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = "Галерея", tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                    }

                    // 72.dp Animated Real Capture Shutter Button
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .border(3.dp, Color.White, CircleShape)
                            .clickable(enabled = !renderingText && !isTakingPhoto) {
                                when (captureMode) {
                                    0 -> {
                                        if (hasCameraPerm) takePhotoNow()
                                        else permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                                    }
                                    1 -> {
                                        if (hasCameraPerm) toggleVideoRecording()
                                        else permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                                    }
                                    else -> {
                                        if (storyText.isNotBlank()) {
                                            renderingText = true
                                            scope.launch {
                                                val path = renderTextStoryBitmap(context, storyText.trim(), gradient)
                                                renderingText = false
                                                if (path != null) onTextStoryRendered(path)
                                            }
                                        }
                                    }
                                }
                            }
                            .testTag("story_capture_shutter_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(shutterInnerSize)
                                .clip(RoundedCornerShape(shutterCorner))
                                .background(shutterColor),
                            contentAlignment = Alignment.Center
                        ) {
                            if (renderingText || isTakingPhoto) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                            } else if (captureMode == 2) {
                                Icon(Icons.Rounded.Check, contentDescription = "Далее", tint = Color.White, modifier = Modifier.size(28.dp))
                            }
                        }
                    }

                    // Right symmetry button: Flip front/back camera in Photo/Video modes, Palette in Text mode
                    Surface(
                        onClick = {
                            if (captureMode == 2) {
                                gradientIdx = (gradientIdx + 1) % StoryTextGradients.size
                            } else if (!isRecording) {
                                lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                                    CameraSelector.LENS_FACING_FRONT
                                } else {
                                    CameraSelector.LENS_FACING_BACK
                                }
                            }
                        },
                        enabled = !isRecording,
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.42f),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("story_capture_flip_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (captureMode == 2) Icons.Rounded.Palette else Icons.Rounded.Cameraswitch,
                                contentDescription = if (captureMode == 2) "Фон" else "Переключить камеру",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            // Bottom Mode Tabs: Фото | Видео | Текст
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf("Фото", "Видео", "Текст").forEachIndexed { idx, label ->
                    val active = captureMode == idx
                    Text(
                        text = label,
                        color = if (active) Color.White else Color.White.copy(alpha = 0.48f),
                        fontSize = 14.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(enabled = !isRecording) { captureMode = idx }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

private suspend fun renderTextStoryBitmap(
    context: Context,
    text: String,
    gradient: List<Color>
): String? = withContext(Dispatchers.IO) {
    runCatching {
        val w = 1080
        val h = 1920
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = AndroidCanvas(bmp)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                gradient.first().toArgb(), gradient.last().toArgb(),
                Shader.TileMode.CLAMP
            )
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 78f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val words = text.split(Regex("\\s+"))
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        for (word in words) {
            val test = if (current.isEmpty()) word else "$current $word"
            if (textPaint.measureText(test) <= w - 160f) {
                current = StringBuilder(test)
            } else {
                if (current.isNotEmpty()) lines.add(current.toString())
                current = StringBuilder(word)
            }
        }
        if (current.isNotEmpty()) lines.add(current.toString())
        val lineHeight = 100f
        var y = h / 2f - (lines.size - 1) * lineHeight / 2f
        lines.forEach { line ->
            c.drawText(line, w / 2f, y, textPaint)
            y += lineHeight
        }

        val outFile = File(context.cacheDir, "story_text_${System.currentTimeMillis()}.jpg")
        FileOutputStream(outFile).use { fos -> bmp.compress(Bitmap.CompressFormat.JPEG, 92, fos) }
        bmp.recycle()
        outFile.absolutePath
    }.getOrNull()
}
