package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.util.Rational
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.ExperimentalPersistentRecording
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.layout.ContentScale
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import coil.compose.rememberAsyncImagePainter
import com.example.data.GifItemUi
import com.example.data.MaxUiHelpers
import com.example.data.StickerItemUi
import com.example.data.StickerSetUi
import com.example.localization.FluxStrings
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.example.ui.components.FluxIcons
import com.example.ui.theme.LocalFluxVisualConfig
import com.flux.shared.gif.FluxGifService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class AttachSheetTab(val id: String, val label: String) {
    GALLERY("gallery", "Галерея"),
    FILE("file", "Файл"),
    LOCATION("location", "Место"),
    POLL("poll", "Опрос"),
    CONTACT("contact", "Контакт")
}

data class AttachGalleryItem(
    val id: String,
    val model: Any,
    val contentUri: Uri? = null,
    val file: File? = null,
    val isVideo: Boolean = false,
    val durationMs: Long = 0L,
    val modifiedMs: Long = 0L
)

object FluxRecentGalleryStore {
    private const val PREFS_NAME = "flux_recent_gallery_v1"
    private const val KEY_ENTRIES = "entries"
    private const val MAX_ITEMS = 48

    fun recordUri(context: Context, uri: Uri, isVideo: Boolean = false) {
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val entry = "${if (isVideo) "V" else "I"}|U|${System.currentTimeMillis()}|$uri"
            saveEntry(prefs, entry, uri.toString())
        }
    }

    fun recordFile(context: Context, file: File, isVideo: Boolean = false) {
        if (!file.exists() || file.length() <= 0L) return
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val entry = "${if (isVideo) "V" else "I"}|F|${System.currentTimeMillis()}|${file.absolutePath}"
            saveEntry(prefs, entry, file.absolutePath)
        }
    }

    private fun saveEntry(prefs: android.content.SharedPreferences, newEntry: String, dedupKey: String) {
        val current = prefs.getString(KEY_ENTRIES, "").orEmpty()
            .split("\n")
            .filter { it.isNotBlank() && !it.endsWith("|$dedupKey") }
        val updated = (listOf(newEntry) + current).take(MAX_ITEMS).joinToString("\n")
        prefs.edit().putString(KEY_ENTRIES, updated).apply()
    }

    fun loadGalleryItems(context: Context): List<AttachGalleryItem> {
        val items = mutableListOf<AttachGalleryItem>()
        val seenIds = HashSet<String>()

        // 0. Zero-permission SAF connected phone folders (e.g. DCIM / Camera / Pictures)
        FluxSafGalleryStore.loadItemsFromConnectedFolders(context, maxItems = 240).forEach { safItem ->
            if (seenIds.add(safItem.id)) {
                items.add(safItem)
            }
        }

        // 1. Zero-permission MediaStore query (returns all accessible media owned/shared on device)
        fun queryMediaStore(collection: Uri, isVideo: Boolean) {
            runCatching {
                val projection = if (isVideo) {
                    arrayOf(
                        MediaStore.MediaColumns._ID,
                        MediaStore.MediaColumns.DATE_MODIFIED,
                        MediaStore.Video.VideoColumns.DURATION
                    )
                } else {
                    arrayOf(
                        MediaStore.MediaColumns._ID,
                        MediaStore.MediaColumns.DATE_MODIFIED
                    )
                }
                context.contentResolver.query(
                    collection,
                    projection,
                    null,
                    null,
                    "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                    val dateCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                    val durCol = if (isVideo) cursor.getColumnIndex(MediaStore.Video.VideoColumns.DURATION) else -1
                    var count = 0
                    while (cursor.moveToNext() && count < 200) {
                        if (idCol < 0) break
                        val rowId = cursor.getLong(idCol)
                        val contentUri = ContentUris.withAppendedId(collection, rowId)
                        val key = contentUri.toString()
                        if (seenIds.add(key)) {
                            val modMs = if (dateCol >= 0) cursor.getLong(dateCol) * 1000L else 0L
                            val durMs = if (durCol >= 0) cursor.getLong(durCol).coerceAtLeast(0L) else 0L
                            items.add(
                                AttachGalleryItem(
                                    id = key,
                                    model = contentUri,
                                    contentUri = contentUri,
                                    isVideo = isVideo,
                                    durationMs = durMs,
                                    modifiedMs = modMs
                                )
                            )
                            count++
                        }
                    }
                }
            }
        }
        queryMediaStore(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, isVideo = false)
        queryMediaStore(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, isVideo = true)

        // 2. Persisted recent picks from Android Photo Picker / in-app editor
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.getString(KEY_ENTRIES, "").orEmpty()
                .split("\n")
                .filter { it.isNotBlank() }
                .forEach { raw ->
                    val parts = raw.split("|", limit = 4)
                    if (parts.size == 4) {
                        val isVid = parts[0] == "V"
                        val kind = parts[1]
                        val ts = parts[2].toLongOrNull() ?: 0L
                        val target = parts[3]
                        if (kind == "F") {
                            val f = File(target)
                            if (f.exists() && f.length() > 1_024L && seenIds.add(f.absolutePath)) {
                                items.add(
                                    AttachGalleryItem(
                                        id = f.absolutePath,
                                        model = f,
                                        file = f,
                                        isVideo = isVid,
                                        modifiedMs = maxOf(ts, f.lastModified())
                                    )
                                )
                            }
                        } else if (kind == "U" && seenIds.add(target)) {
                            val uri = Uri.parse(target)
                            val readable = runCatching {
                                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
                            }.getOrDefault(false)
                            if (readable) {
                                items.add(
                                    AttachGalleryItem(
                                        id = target,
                                        model = uri,
                                        contentUri = uri,
                                        isVideo = isVid,
                                        modifiedMs = ts
                                    )
                                )
                            }
                        }
                    }
                }
        }

        // 3. App-scoped cached/downloaded photos & videos
        val dirs = listOfNotNull(
            context.cacheDir,
            File(context.cacheDir, "media"),
            File(context.filesDir, "media"),
            File(context.filesDir, "flux_media"),
            File(context.filesDir, "downloads"),
            context.filesDir
        ).distinctBy { it.absolutePath }
        val imgExts = setOf("jpg", "jpeg", "png", "webp")
        val vidExts = setOf("mp4", "mov", "webm")
        dirs.forEach { d ->
            runCatching {
                d.listFiles()
                    ?.filter { f ->
                        val ext = f.extension.lowercase()
                        f.isFile &&
                            f.length() > 4_096L &&
                            (ext in imgExts || ext in vidExts) &&
                            !f.name.startsWith("avatar_") &&
                            !f.name.startsWith("voice_") &&
                            !f.name.startsWith("sticker_")
                    }
                    ?.forEach { f ->
                        if (seenIds.add(f.absolutePath)) {
                            items.add(
                                AttachGalleryItem(
                                    id = f.absolutePath,
                                    model = f,
                                    file = f,
                                    isVideo = f.extension.lowercase() in vidExts,
                                    modifiedMs = f.lastModified()
                                )
                            )
                        }
                    }
            }
        }

        return items.sortedByDescending { it.modifiedMs }.take(240)
    }
}

/**
 * Unified Telegram-style single-window Attachment Sheet ("скрепочка"):
 * tapping any bottom floating glass tab switches the active workspace right inside this sheet
 * without spawning separate disconnected popup dialogs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatAttachmentModalSheet(
    strings: FluxStrings,
    onDismiss: () -> Unit,
    onPickMedia: () -> Unit,
    onRecordVideoNote: () -> Unit = {},
    onPickDocument: () -> Unit,
    onPickAudio: () -> Unit,
    onPickLocation: () -> Unit,
    onPickContact: () -> Unit,
    onCreatePoll: () -> Unit,
    onSendLocalFiles: ((List<File>, String) -> Unit)? = null,
    onSendGalleryItems: ((List<AttachGalleryItem>, String) -> Unit)? = null,
    onCreatePollDirect: ((question: String, options: List<String>, isAnonymous: Boolean, allowMultiple: Boolean) -> Unit)? = null,
    onFetchContactsDirect: (suspend () -> List<com.example.data.UserProfileUi>)? = null,
    onSelectContactDirect: ((com.example.data.UserProfileUi) -> Unit)? = null
) {
    if (LocalFluxVisualConfig.current.isNewDesign) {
        FluxNewAttachmentModalSheet(
            strings = strings,
            onDismiss = onDismiss,
            onPickMedia = onPickMedia,
            onRecordVideoNote = onRecordVideoNote,
            onPickDocument = onPickDocument,
            onPickAudio = onPickAudio,
            onPickLocation = onPickLocation,
            onPickContact = onPickContact,
            onCreatePoll = onCreatePoll,
            onSendLocalFiles = onSendLocalFiles,
            onSendGalleryItems = onSendGalleryItems,
            onCreatePollDirect = onCreatePollDirect,
            onFetchContactsDirect = onFetchContactsDirect,
            onSelectContactDirect = onSelectContactDirect
        )
        return
    }
    val context = LocalContext.current
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val primaryColor = MaterialTheme.colorScheme.primary
    val pickerAccentRgb = remember(primaryColor) {
        val lum = primaryColor.luminance()
        if (lum in 0.06f..0.88f) (primaryColor.toArgb().toLong() and 0xFFFFFFL) else 0x3B82F6L
    }
    var activeTab by remember { mutableStateOf(AttachSheetTab.GALLERY) }
    var selectedGalleryItems by remember { mutableStateOf<List<AttachGalleryItem>>(emptyList()) }
    var photoCaption by remember { mutableStateOf("") }
    var galleryItems by remember { mutableStateOf<List<AttachGalleryItem>>(emptyList()) }
    var galleryLoaded by remember { mutableStateOf(false) }

    val embeddedSupported = remember { isEmbeddedPhotoPickerAvailable() }
    var embeddedFailed by remember { mutableStateOf(false) }
    val useEmbeddedPicker = embeddedSupported && !embeddedFailed && onSendGalleryItems != null
    var selectedEmbeddedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var safConnected by remember { mutableStateOf(FluxSafGalleryStore.hasConnectedFolder(context)) }
    var galleryReloadTick by remember { mutableIntStateOf(0) }

    val safFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            FluxSafGalleryStore.saveConnectedTreeUri(context, treeUri)
            safConnected = true
            galleryReloadTick++
        }
    }

    fun sendEmbeddedSelected(uris: List<Uri>, cap: String) {
        if (uris.isEmpty()) return
        val itemsToSend = uris.map { uri ->
            val isVid = runCatching {
                context.contentResolver.getType(uri)?.startsWith("video/") == true
            }.getOrDefault(false)
            FluxRecentGalleryStore.recordUri(context, uri, isVideo = isVid)
            AttachGalleryItem(
                id = uri.toString(),
                model = uri,
                contentUri = uri,
                isVideo = isVid,
                modifiedMs = System.currentTimeMillis()
            )
        }
        onDismiss()
        onSendGalleryItems?.invoke(itemsToSend, cap)
    }

    LaunchedEffect(context, galleryReloadTick) {
        galleryItems = withContext(Dispatchers.IO) {
            FluxRecentGalleryStore.loadGalleryItems(context)
        }
        galleryLoaded = true
    }

    val recentDocFiles = remember(context) {
        val dirs = listOfNotNull(
            File(context.cacheDir, "files"),
            File(context.filesDir, "files"),
            File(context.filesDir, "downloads")
        ).distinctBy { it.absolutePath }
        dirs.flatMap { d ->
            runCatching { d.listFiles()?.filter { it.isFile && it.length() > 0L }.orEmpty() }.getOrDefault(emptyList())
        }.distinctBy { it.absolutePath }.sortedByDescending { it.lastModified() }.take(12)
    }

    // Inline Poll state
    var pollQuestion by remember { mutableStateOf("") }
    var pollOptions by remember { mutableStateOf(listOf("", "")) }
    var pollAnonymous by remember { mutableStateOf(true) }
    var pollMultiple by remember { mutableStateOf(false) }

    // Inline Contacts state
    var contactsList by remember { mutableStateOf<List<com.example.data.UserProfileUi>>(emptyList()) }
    var contactsLoaded by remember { mutableStateOf(false) }
    var contactsLoading by remember { mutableStateOf(false) }
    var contactSearch by remember { mutableStateOf("") }

    LaunchedEffect(activeTab) {
        if (activeTab == AttachSheetTab.CONTACT && !contactsLoaded && onFetchContactsDirect != null) {
            contactsLoading = true
            contactsList = runCatching { onFetchContactsDirect() }.getOrDefault(emptyList())
            contactsLoaded = true
            contactsLoading = false
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val embeddedGalleryActive = activeTab == AttachSheetTab.GALLERY && useEmbeddedPicker

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.98f),
        contentWindowInsets = { WindowInsets(0) }
    ) {
        val sheetContentModifier = if (embeddedGalleryActive) {
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
        } else {
            Modifier
                .fillMaxWidth()
                .height(540.dp)
        }
        Column(
            modifier = sheetContentModifier
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top contextual header (stable height across all tabs)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = activeTab.label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (activeTab == AttachSheetTab.GALLERY) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (!useEmbeddedPicker) {
                            TextButton(
                                onClick = {
                                    safFolderLauncher.launch(FluxSafGalleryStore.defaultDcimInitialUri())
                                },
                                modifier = Modifier.testTag("attach_connect_folder_header")
                            ) {
                                Text(
                                    text = if (safConnected) "+ Папка" else "Папка фото",
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        TextButton(
                            onClick = {
                                onDismiss()
                                onPickMedia()
                            },
                            modifier = Modifier.testTag("attach_open_system_gallery")
                        ) {
                            Text("Все фото", fontWeight = FontWeight.SemiBold)
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("attach_close_sheet")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Закрыть",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("attach_close_sheet")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Закрыть",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Fixed-weight workspace so switching tabs or scrolling NEVER jumps or collapses the sheet
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (activeTab) {
                    AttachSheetTab.GALLERY -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (useEmbeddedPicker && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                EmbeddedDevicePhotoPickerPane(
                                    isDarkTheme = isDarkTheme,
                                    accentColorRgb = pickerAccentRgb,
                                    expanded = true,
                                    maxSelectionLimit = 10,
                                    onUrisGranted = { granted ->
                                        val existing = selectedEmbeddedUris.toMutableList()
                                        granted.forEach { uri ->
                                            if (existing.none { it == uri }) {
                                                existing.add(uri)
                                            }
                                        }
                                        selectedEmbeddedUris = existing.take(10)
                                    },
                                    onUrisRevoked = { revoked ->
                                        val revokedSet = revoked.toSet()
                                        selectedEmbeddedUris = selectedEmbeddedUris.filterNot { it in revokedSet }
                                    },
                                    onSelectionComplete = {
                                        if (selectedEmbeddedUris.isNotEmpty()) {
                                            sendEmbeddedSelected(selectedEmbeddedUris, photoCaption.trim())
                                        }
                                    },
                                    onFallbackToGrid = {
                                        embeddedFailed = true
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                )

                                if (selectedEmbeddedUris.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = photoCaption,
                                            onValueChange = { photoCaption = it },
                                            placeholder = { Text("Добавить подпись...") },
                                            singleLine = true,
                                            shape = RoundedCornerShape(24.dp),
                                            modifier = Modifier.weight(1f)
                                        )
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .clickable {
                                                    sendEmbeddedSelected(selectedEmbeddedUris, photoCaption.trim())
                                                }
                                                .testTag("attach_send_embedded_photos")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                                    contentDescription = "Отправить (${selectedEmbeddedUris.size})",
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(3),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                ) {
                                    if (!safConnected && galleryLoaded && galleryItems.size < 12) {
                                        item(key = "tile_connect_device_folder", span = { GridItemSpan(3) }) {
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(bottom = 4.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable {
                                                        safFolderLauncher.launch(FluxSafGalleryStore.defaultDcimInitialUri())
                                                    }
                                                    .testTag("attach_connect_saf_folder")
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Folder,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(24.dp)
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "Показать все фото телефона здесь",
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                                        )
                                                        Text(
                                                            text = "Выберите папку DCIM один раз — все снимки появятся прямо в скрепке",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Tile 1: Telegram-style compact photo picker tile (zero storage permissions)
                                    item(key = "tile_picker") {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable {
                                                    onDismiss()
                                                    onPickMedia()
                                                }
                                                .testTag("attach_tile_photo")
                                        ) {
                                            Column(
                                                modifier = Modifier.fillMaxSize().padding(8.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                                    modifier = Modifier.size(40.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            imageVector = FluxIcons.Gallery,
                                                            contentDescription = strings.sendPhoto,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(22.dp)
                                                        )
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(
                                                    text = "Галерея",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }

                                    // Tight 3-column Telegram-style square media grid with numbered badges & video duration
                                    items(galleryItems, key = { it.id }) { item ->
                                        val selIndex = selectedGalleryItems.indexOfFirst { it.id == item.id }
                                        val isSelected = selIndex >= 0
                                        val canSendDirectly = onSendGalleryItems != null || (onSendLocalFiles != null && item.file != null)
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                                .clickable {
                                                    if (canSendDirectly) {
                                                        selectedGalleryItems = if (isSelected) {
                                                            selectedGalleryItems.filterNot { it.id == item.id }
                                                        } else if (selectedGalleryItems.size < 10) {
                                                            selectedGalleryItems + item
                                                        } else {
                                                            selectedGalleryItems
                                                        }
                                                    } else {
                                                        onDismiss()
                                                        onPickMedia()
                                                    }
                                                }
                                        ) {
                                            AsyncImage(
                                                model = item.model,
                                                contentDescription = if (item.isVideo) "Видео из галереи" else "Фото из галереи",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .scale(if (isSelected) 0.90f else 1f)
                                            )
                                            if (item.isVideo) {
                                                val totalSec = (item.durationMs / 1000L).toInt().coerceAtLeast(0)
                                                val durLabel = if (totalSec > 0) {
                                                    String.format("%d:%02d", totalSec / 60, totalSec % 60)
                                                } else {
                                                    "Видео"
                                                }
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = Color.Black.copy(alpha = 0.65f),
                                                    modifier = Modifier
                                                        .align(Alignment.BottomStart)
                                                        .padding(5.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.PlayArrow,
                                                            contentDescription = null,
                                                            tint = Color.White,
                                                            modifier = Modifier.size(11.dp)
                                                        )
                                                        Text(
                                                            text = durLabel,
                                                            color = Color.White,
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    }
                                                }
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(5.dp)
                                                    .size(23.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isSelected) MaterialTheme.colorScheme.primary
                                                        else Color.Black.copy(alpha = 0.34f)
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (isSelected) {
                                                    Text(
                                                        text = "${selIndex + 1}",
                                                        color = MaterialTheme.colorScheme.onPrimary,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                } else {
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = Color.Transparent,
                                                        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.88f)),
                                                        modifier = Modifier.size(19.dp)
                                                    ) {}
                                                }
                                            }
                                        }
                                    }
                                }

                                if (selectedGalleryItems.isNotEmpty() && (onSendGalleryItems != null || onSendLocalFiles != null)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = photoCaption,
                                            onValueChange = { photoCaption = it },
                                            placeholder = { Text("Добавить подпись...") },
                                            singleLine = true,
                                            shape = RoundedCornerShape(24.dp),
                                            modifier = Modifier.weight(1f)
                                        )
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .clickable {
                                                    val chosen = selectedGalleryItems
                                                    val cap = photoCaption.trim()
                                                    onDismiss()
                                                    if (onSendGalleryItems != null) {
                                                        onSendGalleryItems(chosen, cap)
                                                    } else {
                                                        val files = chosen.mapNotNull { it.file }
                                                        if (files.isNotEmpty()) {
                                                            onSendLocalFiles?.invoke(files, cap)
                                                        }
                                                    }
                                                }
                                                .testTag("attach_send_selected_photos")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                                    contentDescription = "Отправить (${selectedGalleryItems.size})",
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AttachSheetTab.FILE -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            item(key = "file_action_storage") {
                                TelegramAttachActionRow(
                                    icon = Icons.Rounded.Folder,
                                    badgeColor = Color(0xFF34C759),
                                    title = "Внутреннее хранилище",
                                    subtitle = "Документы, архивы, PDF, APK и др.",
                                    testTag = "attach_tile_file",
                                    onClick = {
                                        onDismiss()
                                        onPickDocument()
                                    }
                                )
                            }
                            item(key = "file_action_gallery_raw") {
                                TelegramAttachActionRow(
                                    icon = FluxIcons.Gallery,
                                    badgeColor = Color(0xFFFF9F0A),
                                    title = "Галерея",
                                    subtitle = "Отправить фото и видео без сжатия",
                                    testTag = "attach_tile_file_gallery",
                                    onClick = {
                                        onDismiss()
                                        onPickMedia()
                                    }
                                )
                            }
                            item(key = "file_action_audio") {
                                TelegramAttachActionRow(
                                    icon = Icons.Rounded.MusicNote,
                                    badgeColor = Color(0xFFAF52DE),
                                    title = "Аудио и музыка",
                                    subtitle = "Выбрать аудиофайл или запись",
                                    testTag = "attach_tile_audio",
                                    onClick = {
                                        onDismiss()
                                        onPickAudio()
                                    }
                                )
                            }
                            if (recentDocFiles.isNotEmpty()) {
                                item(key = "recent_files_header") {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(vertical = 6.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f)
                                    )
                                    Text(
                                        text = "Недавние файлы",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                items(recentDocFiles, key = { it.absolutePath }) { f ->
                                    val ext = f.extension.lowercase().take(4).ifBlank { "file" }
                                    val extColor = when (ext) {
                                        "mp3", "m4a", "ogg", "wav" -> Color(0xFFAF52DE)
                                        "pdf" -> Color(0xFFFF453A)
                                        "zip", "rar", "7z" -> Color(0xFFFF9F0A)
                                        "apk" -> Color(0xFF34C759)
                                        else -> MaterialTheme.colorScheme.primary
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable {
                                                onDismiss()
                                                if (onSendLocalFiles != null) {
                                                    onSendLocalFiles(listOf(f), "")
                                                } else {
                                                    onPickDocument()
                                                }
                                            }
                                            .padding(horizontal = 6.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = extColor.copy(alpha = 0.20f),
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = ext,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = extColor,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = f.name,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                text = MaxUiHelpers.formatFileSize(f.length()),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AttachSheetTab.LOCATION -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Stylized dark map preview card matching Telegram's Location tab
                            val gridLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f)
                            val roadColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f),
                                border = BorderStroke(0.65.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable {
                                        onDismiss()
                                        onPickLocation()
                                    }
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val stepX = size.width / 6f
                                        val stepY = size.height / 5f
                                        for (i in 1..5) {
                                            drawLine(
                                                color = gridLineColor,
                                                start = androidx.compose.ui.geometry.Offset(stepX * i, 0f),
                                                end = androidx.compose.ui.geometry.Offset(stepX * i, size.height),
                                                strokeWidth = 2f
                                            )
                                        }
                                        for (j in 1..4) {
                                            drawLine(
                                                color = gridLineColor,
                                                start = androidx.compose.ui.geometry.Offset(0f, stepY * j),
                                                end = androidx.compose.ui.geometry.Offset(size.width, stepY * j),
                                                strokeWidth = 2f
                                            )
                                        }
                                        drawLine(
                                            color = roadColor,
                                            start = androidx.compose.ui.geometry.Offset(0f, size.height * 0.72f),
                                            end = androidx.compose.ui.geometry.Offset(size.width, size.height * 0.28f),
                                            strokeWidth = 10f
                                        )
                                        drawLine(
                                            color = roadColor,
                                            start = androidx.compose.ui.geometry.Offset(size.width * 0.22f, 0f),
                                            end = androidx.compose.ui.geometry.Offset(size.width * 0.68f, size.height),
                                            strokeWidth = 8f
                                        )
                                    }
                                    Box(
                                        modifier = Modifier.align(Alignment.Center),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(56.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFFFF3B30).copy(alpha = 0.18f))
                                        )
                                        Surface(
                                            shape = CircleShape,
                                            color = Color(0xFFFF3B30),
                                            shadowElevation = 4.dp,
                                            modifier = Modifier.size(38.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = FluxIcons.Location,
                                                    contentDescription = strings.sendLocation,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            TelegramAttachActionRow(
                                icon = FluxIcons.Location,
                                badgeColor = MaterialTheme.colorScheme.primary,
                                title = "Отправить выбранную геопозицию",
                                subtitle = "Открыть интерактивную карту и выбрать точку",
                                testTag = "attach_tile_location",
                                onClick = {
                                    onDismiss()
                                    onPickLocation()
                                }
                            )
                        }
                    }

                    AttachSheetTab.POLL -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item(key = "poll_question") {
                                OutlinedTextField(
                                    value = pollQuestion,
                                    onValueChange = { pollQuestion = it },
                                    label = { Text("Вопрос опроса") },
                                    singleLine = false,
                                    maxLines = 2,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("attach_poll_question_input")
                                )
                            }
                            items(pollOptions.indices.toList(), key = { "opt_$it" }) { idx ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedTextField(
                                        value = pollOptions[idx],
                                        onValueChange = { next ->
                                            pollOptions = pollOptions.toMutableList().also { it[idx] = next }
                                        },
                                        label = { Text("Вариант ${idx + 1}") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (pollOptions.size > 2) {
                                        IconButton(
                                            onClick = {
                                                pollOptions = pollOptions.toMutableList().also { it.removeAt(idx) }
                                            }
                                        ) {
                                            Icon(FluxIcons.Close, contentDescription = "Удалить вариант", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                            item(key = "poll_controls") {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (pollOptions.size < 8) {
                                        TextButton(
                                            onClick = { pollOptions = pollOptions + "" },
                                            modifier = Modifier.testTag("attach_poll_add_option")
                                        ) {
                                            Text("+ Добавить вариант")
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Анонимное голосование", style = MaterialTheme.typography.bodyMedium)
                                        androidx.compose.material3.Switch(
                                            checked = pollAnonymous,
                                            onCheckedChange = { pollAnonymous = it }
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Несколько ответов", style = MaterialTheme.typography.bodyMedium)
                                        androidx.compose.material3.Switch(
                                            checked = pollMultiple,
                                            onCheckedChange = { pollMultiple = it }
                                        )
                                    }
                                    val validOpts = pollOptions.map { it.trim() }.filter { it.isNotEmpty() }
                                    val canSubmit = pollQuestion.trim().isNotEmpty() && validOpts.size >= 2
                                    Button(
                                        onClick = {
                                            if (onCreatePollDirect != null && canSubmit) {
                                                onDismiss()
                                                onCreatePollDirect(pollQuestion.trim(), validOpts, pollAnonymous, pollMultiple)
                                            } else {
                                                onDismiss()
                                                onCreatePoll()
                                            }
                                        },
                                        enabled = canSubmit || onCreatePollDirect == null,
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("attach_tile_poll")
                                    ) {
                                        Text("Создать опрос", fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }

                    AttachSheetTab.CONTACT -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = contactSearch,
                                onValueChange = { contactSearch = it },
                                placeholder = { Text("Поиск контактов") },
                                leadingIcon = {
                                    Icon(FluxIcons.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (contactsLoading) {
                                Box(
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(26.dp))
                                }
                            } else {
                                val filtered = remember(contactsList, contactSearch) {
                                    val q = contactSearch.trim()
                                    if (q.isEmpty()) contactsList
                                    else contactsList.filter {
                                        it.fullName.contains(q, ignoreCase = true) ||
                                            it.phoneNumber.contains(q, ignoreCase = true) ||
                                            it.username.contains(q, ignoreCase = true)
                                    }
                                }
                                if (filtered.isEmpty()) {
                                    Box(
                                        modifier = Modifier.weight(1f).fillMaxWidth(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Text(
                                                text = "Контакты не найдены",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            TextButton(
                                                onClick = {
                                                    onDismiss()
                                                    onPickContact()
                                                }
                                            ) {
                                                Text("Открыть полный список")
                                            }
                                        }
                                    }
                                } else {
                                    LazyColumn(
                                        modifier = Modifier.weight(1f).fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        items(filtered, key = { it.id }) { contact ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable {
                                                        onDismiss()
                                                        if (onSelectContactDirect != null) {
                                                            onSelectContactDirect(contact)
                                                        } else {
                                                            onPickContact()
                                                        }
                                                    }
                                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                com.example.ui.components.FluxAvatar(
                                                    title = contact.fullName,
                                                    localPath = contact.avatarLocalPath,
                                                    size = 42.dp
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    com.example.ui.components.AppleEmojiText(
                                                        text = contact.fullName,
                                                        style = MaterialTheme.typography.bodyLarge,
                                                        fontWeight = FontWeight.Medium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    val sub = contact.phoneNumber.ifBlank { contact.username.takeIf { it.isNotBlank() }?.let { "@$it" }.orEmpty() }
                                                    if (sub.isNotBlank()) {
                                                        Text(
                                                            text = sub,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Pinned Telegram-style floating bottom tab bar
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f),
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
                shadowElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val tabs = listOf(
                        AttachSheetTab.GALLERY to FluxIcons.Gallery,
                        AttachSheetTab.FILE to FluxIcons.FileDoc,
                        AttachSheetTab.LOCATION to FluxIcons.Location,
                        AttachSheetTab.POLL to FluxIcons.Poll,
                        AttachSheetTab.CONTACT to FluxIcons.Contact
                    )
                    tabs.forEach { (tab, icon) ->
                        val active = activeTab == tab
                        Surface(
                            shape = CircleShape,
                            color = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else Color.Transparent,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(CircleShape)
                                .clickable { activeTab = tab }
                                .testTag("attach_tab_${tab.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(
                                    horizontal = if (active) 14.dp else 12.dp,
                                    vertical = 10.dp
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = tab.label,
                                    tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(21.dp)
                                )
                                AnimatedVisibility(visible = active) {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun TelegramAttachActionRow(
    icon: ImageVector,
    badgeColor: Color,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 9.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = badgeColor,
            modifier = Modifier.size(42.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private val popularEmojis = listOf(
    "😀", "😂", "🥹", "😍", "🥳", "😎", "🤩", "🤔",
    "👍", "👎", "❤️", "🔥", "🎉", "✨", "👏", "🙏",
    "💯", "🤝", "🫶", "😢", "😮", "🤯", "😴", "🚀",
    "🌟", "💬", "📌", "🎵", "📸", "☀️", "🌈", "🫶"
)

/**
 * Dedicated Emoji / Stickers / GIFs bottom sheet separated from Paperclip menu.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmojiStickersGifSheet(
    strings: FluxStrings,
    animojiSets: List<StickerSetUi> = emptyList(),
    onDismiss: () -> Unit,
    onInsertEmoji: (String) -> Unit,
    onInsertAnimoji: ((StickerItemUi) -> Unit)? = null,
    onFetchStickerSets: suspend () -> List<StickerSetUi>,
    onRefreshStickerSets: (suspend () -> List<StickerSetUi>)? = null,
    onSelectSticker: (StickerItemUi) -> Unit,
    onFetchSavedGifs: suspend () -> List<GifItemUi>,
    onSearchGifs: suspend (String) -> List<GifItemUi>,
    onSelectGif: (GifItemUi) -> Unit,
    onOpenStickerCatalog: (() -> Unit)? = null
) {
    var tab by remember { mutableIntStateOf(0) }
    var stickerSets by remember { mutableStateOf<List<StickerSetUi>>(emptyList()) }
    var stickersLoaded by remember { mutableStateOf(false) }
    var gifQuery by remember { mutableStateOf("") }
    var gifs by remember { mutableStateOf<List<GifItemUi>>(emptyList()) }
    var gifsLoaded by remember { mutableStateOf(false) }

    var gifsLoading by remember { mutableStateOf(false) }
    var selectedGifCategory by remember { mutableStateOf("trending") }

    LaunchedEffect(tab) {
        if ((tab == 0 || tab == 1) && !stickersLoaded) {
            stickerSets = onFetchStickerSets()
            stickersLoaded = true
        } else if (tab == 2 && !gifsLoaded) {
            gifsLoading = true
            gifs = onFetchSavedGifs()
            gifsLoaded = true
            gifsLoading = false
        }
    }

    LaunchedEffect(gifQuery, selectedGifCategory, tab) {
        if (tab == 2) {
            gifsLoading = true
            if (gifQuery.isNotBlank()) {
                delay(320)
                gifs = onSearchGifs(gifQuery)
            } else if (selectedGifCategory == "trending") {
                gifs = onFetchSavedGifs()
            } else {
                gifs = onSearchGifs("cat:$selectedGifCategory")
            }
            gifsLoaded = true
            gifsLoading = false
        }
    }

    val ctx = LocalContext.current
    val animojiIndex = com.example.ui.components.LocalFluxAnimojiIndex.current
    var emojiSearchQuery by remember { mutableStateOf("") }
    var recentEmojis by remember { mutableStateOf(com.example.ui.components.FluxRecentEmojiStore.load(ctx)) }

    // Real MAX server animojis first (exact server catalog order), falling back only if server catalog is not yet available
    val serverAnimojis = remember(animojiSets, animojiIndex) {
        val fromSets = animojiSets.flatMap { it.stickers }
            .filter { it.emoji.isNotBlank() && (!it.lottieUrl.isNullOrBlank() || !it.iconUrl.isNullOrBlank() || !it.remoteUrl.isNullOrBlank()) }
            .distinctBy { if (it.stickerId > 0L) it.stickerId else it.emoji.hashCode().toLong() }
        if (fromSets.isNotEmpty()) fromSets else animojiIndex.all
    }
    val filteredServerAnimojis = remember(serverAnimojis, emojiSearchQuery) {
        val q = emojiSearchQuery.trim()
        if (q.isEmpty()) serverAnimojis
        else {
            val matchedEmojis = com.example.ui.components.searchAnimatedEmojis(q).map { it.emoji }.toSet()
            serverAnimojis.filter { st ->
                st.emoji.contains(q) || st.emoji in matchedEmojis
            }
        }
    }
    val fallbackAnimatedEmojis = remember(emojiSearchQuery, serverAnimojis.isEmpty()) {
        if (serverAnimojis.isEmpty()) com.example.ui.components.searchAnimatedEmojis(emojiSearchQuery) else emptyList()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        contentWindowInsets = { WindowInsets(0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
        ) {
            when (tab) {
                0 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(352.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = emojiSearchQuery,
                                onValueChange = { emojiSearchQuery = it },
                                placeholder = { Text("Поиск эмодзи", style = MaterialTheme.typography.bodyMedium) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(19.dp)
                                    )
                                },
                                trailingIcon = if (emojiSearchQuery.isNotBlank()) {
                                    {
                                        IconButton(onClick = { emojiSearchQuery = "" }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Очистить", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                } else null,
                                singleLine = true,
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("emoji_search_input")
                            )
                        }

                        val emojiGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
                        com.example.ui.components.FluxPauseAnimationsWhile(paused = emojiGridState.isScrollInProgress) {
                        LazyVerticalGrid(
                            state = emojiGridState,
                            columns = GridCells.Adaptive(minSize = 48.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            if (emojiSearchQuery.isBlank() && recentEmojis.isNotEmpty()) {
                                item(key = "header_recent", span = { GridItemSpan(maxLineSpan) }) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp, start = 4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Schedule,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "Недавние",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                items(recentEmojis.take(14), key = { "rec_$it" }) { emoji ->
                                    val matchedServer = animojiIndex.lookup(emoji)
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                com.example.ui.components.FluxRecentEmojiStore.record(ctx, emoji)
                                                recentEmojis = com.example.ui.components.FluxRecentEmojiStore.load(ctx)
                                                if (matchedServer != null && onInsertAnimoji != null) {
                                                    onInsertAnimoji(matchedServer)
                                                } else {
                                                    onInsertEmoji(emoji)
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        com.example.ui.components.FluxAnimojiGlyph(
                                            emoji = emoji,
                                            size = 34.dp,
                                            mode = com.example.ui.components.FluxAnimojiMode.Loop,
                                            explicitLottieUrl = matchedServer?.lottieUrl,
                                            entityId = matchedServer?.stickerId ?: 0L
                                        )
                                    }
                                }
                            }

                            item(key = "header_animated", span = { GridItemSpan(maxLineSpan) }) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp, start = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = when {
                                            emojiSearchQuery.isNotBlank() -> "Результаты поиска"
                                            serverAnimojis.isNotEmpty() -> "Анимированные (${serverAnimojis.size})"
                                            else -> "Анимированные эмодзи"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (serverAnimojis.isNotEmpty()) {
                                items(
                                    items = filteredServerAnimojis,
                                    key = { "srv_${it.stickerId}_${it.emoji}" }
                                ) { item ->
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                com.example.ui.components.FluxRecentEmojiStore.record(ctx, item.emoji)
                                                recentEmojis = com.example.ui.components.FluxRecentEmojiStore.load(ctx)
                                                if (onInsertAnimoji != null) {
                                                    onInsertAnimoji(item)
                                                } else {
                                                    onInsertEmoji(item.emoji)
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        com.example.ui.components.FluxAnimojiGlyph(
                                            emoji = item.emoji,
                                            size = 36.dp,
                                            mode = com.example.ui.components.FluxAnimojiMode.Loop,
                                            explicitLottieUrl = item.lottieUrl,
                                            entityId = item.stickerId
                                        )
                                    }
                                }
                            } else {
                                items(fallbackAnimatedEmojis, key = { "anim_${it.emoji}" }) { entry ->
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                com.example.ui.components.FluxRecentEmojiStore.record(ctx, entry.emoji)
                                                recentEmojis = com.example.ui.components.FluxRecentEmojiStore.load(ctx)
                                                onInsertEmoji(entry.emoji)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        com.example.ui.components.FluxAnimojiGlyph(
                                            emoji = entry.emoji,
                                            size = 36.dp,
                                            mode = com.example.ui.components.FluxAnimojiMode.Loop
                                        )
                                    }
                                }
                            }
                        }
                        }
                    }
                }
                1 -> {
                    val sheetScope = rememberCoroutineScope()
                    var selectedPackIdx by remember { mutableIntStateOf(0) }
                    if (!stickersLoaded) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(240.dp),
                            contentAlignment = Alignment.Center
                        ) { CircularProgressIndicator() }
                    } else if (stickerSets.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "Стикеры MAX пока не синхронизированы",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = {
                                        sheetScope.launch {
                                            stickersLoaded = false
                                            stickerSets = (onRefreshStickerSets ?: onFetchStickerSets).invoke()
                                            stickersLoaded = true
                                        }
                                    },
                                    modifier = Modifier.testTag("sync_stickers_button")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Синхронизировать")
                                }
                                if (onOpenStickerCatalog != null) {
                                    TextButton(
                                        onClick = {
                                            onDismiss()
                                            onOpenStickerCatalog()
                                        },
                                        modifier = Modifier.testTag("open_sticker_catalog_empty_button")
                                    ) {
                                        Text("Каталог стикеров")
                                    }
                                }
                            }
                        }
                    } else {
                        val safeIdx = selectedPackIdx.coerceIn(0, stickerSets.lastIndex)
                        val activePack = stickerSets[safeIdx]
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(280.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LazyRow(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(stickerSets.indices.toList()) { idx ->
                                        val isSel = idx == safeIdx
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                            modifier = Modifier.clickable { selectedPackIdx = idx }
                                        ) {
                                            Text(
                                                text = stickerSets[idx].title,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                            )
                                        }
                                    }
                                }
                                if (onOpenStickerCatalog != null) {
                                    TextButton(
                                        onClick = {
                                            onDismiss()
                                            onOpenStickerCatalog()
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("open_sticker_catalog_button")
                                    ) {
                                        Text("Каталог", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        sheetScope.launch {
                                            stickersLoaded = false
                                            stickerSets = (onRefreshStickerSets ?: onFetchStickerSets).invoke()
                                            stickersLoaded = true
                                        }
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "Синхронизировать",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(4),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(activePack.stickers, key = { "${activePack.id}_${it.stickerId}_${it.fileId}" }) { st ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                        modifier = Modifier
                                            .size(72.dp)
                                            .clickable { onSelectSticker(st) }
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(4.dp)) {
                                            com.example.ui.components.StickerBubbleView(
                                                sticker = com.example.data.MessageMediaUi.Sticker(
                                                    fileId = st.fileId,
                                                    localPath = st.localPath,
                                                    remoteUrl = st.remoteUrl ?: st.thumbPath,
                                                    emoji = st.emoji,
                                                    format = st.format,
                                                    stickerId = st.stickerId,
                                                    setId = activePack.id,
                                                    lottieUrl = st.lottieUrl,
                                                    isAnimated = st.isAnimated
                                                ),
                                                size = 62.dp,
                                                onDownloadFile = {},
                                                onClick = { onSelectSticker(st) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = gifQuery,
                            onValueChange = { gifQuery = it },
                            placeholder = { Text("Поиск GIF или вставьте ссылку .gif") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gif_search_input")
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(FluxGifService.categories, key = { it.id }) { cat ->
                                val selected = gifQuery.isBlank() && selectedGifCategory == cat.id
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                    },
                                    modifier = Modifier.clickable {
                                        gifQuery = ""
                                        selectedGifCategory = cat.id
                                    }
                                ) {
                                    Text(
                                        text = cat.labelRu,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                        if (gifsLoading) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        } else if (gifs.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = "GIF не найдены — попробуйте другой запрос или вставьте ссылку .gif",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(3),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(gifs, key = { "${it.resultId}_${it.remoteUrl.orEmpty()}" }) { gif ->
                                    val previewModel = gif.thumbPath ?: gif.remoteUrl ?: gif.localPath
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier
                                            .height(92.dp)
                                            .clickable { onSelectGif(gif) }
                                            .testTag("gif_grid_item_${gif.resultId}")
                                    ) {
                                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            if (!previewModel.isNullOrBlank()) {
                                                AsyncImage(
                                                    model = previewModel,
                                                    contentDescription = gif.title.ifBlank { "GIF" },
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Text("GIF", fontWeight = FontWeight.Bold)
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = Color.Black.copy(alpha = 0.55f),
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(4.dp)
                                            ) {
                                                Text(
                                                    text = "GIF",
                                                    color = Color.White,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontSize = 9.sp,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Floating bottom pill switcher ([Эмодзи | Стикеры | GIF] + catalog)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val tabs = listOf(
                            0 to "Эмодзи",
                            1 to "Стикеры",
                            2 to strings.gifLabel
                        )
                        tabs.forEach { (idx, label) ->
                            val selected = tab == idx
                            Surface(
                                shape = CircleShape,
                                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .clickable { tab = idx }
                                    .testTag("emoji_sheet_tab_$idx")
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable { tab = 1 }
                        .testTag("emoji_sheet_sticker_catalog_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Каталог стикеров",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Telegram-style morphing Voice ↔ Кружок (Video-Note) action button:
 * - Fast tap (<220ms): smoothly morphs between Mic & Videocam mode with haptic click
 * - Press-and-hold (>=220ms): starts recording immediately
 * - Slide left: cancels recording
 * - Slide up: locks recording in place for Voice or Кружок
 */
@Composable
fun MorphingRecordActionButton(
    isVideoNoteMode: Boolean,
    isRecording: Boolean,
    isRecordingLocked: Boolean,
    voiceContentDescription: String,
    videoNoteContentDescription: String,
    onToggleMode: () -> Unit,
    onStartHoldRecord: () -> Unit,
    onLockRecording: () -> Unit,
    onCancelHoldRecord: () -> Unit,
    onStopAndSendHoldRecord: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val cancelThresholdPx = with(density) { 88.dp.toPx() }
    val lockThresholdPx = with(density) { 60.dp.toPx() }

    val curOnToggle by rememberUpdatedState(onToggleMode)
    val curOnStartHold by rememberUpdatedState(onStartHoldRecord)
    val curOnLock by rememberUpdatedState(onLockRecording)
    val curOnCancel by rememberUpdatedState(onCancelHoldRecord)
    val curOnStopAndSend by rememberUpdatedState(onStopAndSendHoldRecord)
    val curIsLocked by rememberUpdatedState(isRecordingLocked)

    val visual = LocalFluxVisualConfig.current
    val animMs = visual.animationDurationMillis.coerceAtLeast(1)
    val recScale by animateFloatAsState(
        targetValue = if (isRecording && !isRecordingLocked) 1.24f else 1f,
        animationSpec = spring(
            dampingRatio = visual.springDamping,
            stiffness = visual.springStiffness
        ),
        label = "rec_scale"
    )

    val buttonShape = when {
        !visual.isNewDesign -> CircleShape
        isRecording -> CircleShape
        else -> RoundedCornerShape(16.dp)
    }
    val buttonBg = when {
        isRecording -> MaterialTheme.colorScheme.error
        visual.isNewDesign -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val buttonFg = when {
        isRecording -> MaterialTheme.colorScheme.onError
        visual.isNewDesign -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }

    Box(
        modifier = Modifier
            .size(48.dp)
            .scale(recScale)
            .clip(buttonShape)
            .background(buttonBg)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var startedHold = false
                    var cancelled = false
                    var lockedNow = false
                    var dragX = 0f
                    var dragY = 0f

                    val holdJob = scope.launch {
                        delay(220L)
                        startedHold = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        curOnStartHold()
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                        if (change == null || !change.pressed) {
                            break
                        }
                        val delta = change.position - change.previousPosition
                        dragX += delta.x
                        dragY += delta.y

                        if (startedHold && !cancelled && !lockedNow) {
                            if (dragX < -cancelThresholdPx) {
                                cancelled = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                curOnCancel()
                                break
                            } else if (dragY < -lockThresholdPx) {
                                lockedNow = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                curOnLock()
                            }
                        }
                    }

                    holdJob.cancel()
                    if (!startedHold) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        curOnToggle()
                    } else if (!cancelled && !lockedNow && !curIsLocked) {
                        curOnStopAndSend()
                    }
                }
            }
            .testTag(if (isVideoNoteMode) "videonote_hold_button" else "voice_record_button"),
        contentAlignment = Alignment.Center
    ) {
        if (visual.isNewDesign && !visual.isUltraLite) {
            com.example.ui.components.FluxComposerMorphIcon(
                mode = if (isVideoNoteMode) com.example.ui.components.FluxComposerActionMode.VIDEOCAM else com.example.ui.components.FluxComposerActionMode.MIC,
                tint = buttonFg,
                size = 24.dp
            )
        } else {
            AnimatedContent(
                targetState = isVideoNoteMode,
                transitionSpec = {
                    (scaleIn(
                        spring(
                            dampingRatio = visual.springDamping,
                            stiffness = visual.springStiffness
                        )
                    ) + fadeIn(tween((animMs * 0.75f).toInt().coerceAtLeast(1), easing = FastOutSlowInEasing)))
                        .togetherWith(
                            scaleOut(tween((animMs * 0.55f).toInt().coerceAtLeast(1), easing = FastOutSlowInEasing)) +
                                fadeOut(tween((animMs * 0.55f).toInt().coerceAtLeast(1), easing = FastOutSlowInEasing))
                        )
                },
                label = "morph_voice_videonote"
            ) { videoMode ->
                Icon(
                    imageVector = if (videoMode) FluxIcons.Camera else FluxIcons.Mic,
                    contentDescription = if (videoMode) videoNoteContentDescription else voiceContentDescription,
                    tint = if (isRecording) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
fun RecordingBottomStrip(
    seconds: Int,
    isLocked: Boolean,
    isVideoMode: Boolean,
    strings: FluxStrings,
    onCancel: () -> Unit,
    onSend: () -> Unit
) {
    val recPulse = rememberInfiniteTransition(label = "rec_pulse")
    val dotScale by recPulse.animateFloat(
        initialValue = 0.82f,
        targetValue = 1.32f,
        animationSpec = infiniteRepeatable(tween(780, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "rec_dot"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(11.dp)
                    .scale(dotScale)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error)
            )
            Text(
                text = MaxUiHelpers.formatDuration(seconds),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.error
            )
            if (isLocked) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(13.dp))
                        Text(strings.recordingLockedLabel, style = MaterialTheme.typography.labelSmall)
                    }
                }
            } else {
                Text(
                    text = "${strings.slideToCancelHint}  •  ${strings.slideUpToLockHint}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (isLocked) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("recording_cancel_button")
                ) {
                    Text(strings.cancel, color = MaterialTheme.colorScheme.error)
                }
                IconButton(
                    onClick = onSend,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .testTag("recording_send_button")
                ) {
                    Icon(
                        imageVector = if (isVideoMode) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.Send,
                        contentDescription = strings.continueAction,
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }
    }
}

/**
 * Inline circular CameraX Кружок overlay displayed in-place while holding or locking Video-Note mode.
 */
@SuppressLint("MissingPermission")
@androidx.annotation.OptIn(ExperimentalPersistentRecording::class)
@Composable
fun InlineVideoNoteRecorderOverlay(
    strings: FluxStrings,
    isLocked: Boolean,
    stopSignal: Int,
    cancelSignal: Int,
    onCancel: () -> Unit,
    onFinished: (path: String, durationSec: Int) -> Unit,
    onRequestPermissionDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val hasPermissions = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { map ->
        val ok = map[Manifest.permission.CAMERA] == true && map[Manifest.permission.RECORD_AUDIO] == true
        if (!ok) onRequestPermissionDismiss()
    }

    LaunchedEffect(hasPermissions) {
        if (!hasPermissions) {
            permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        }
    }

    val initialStopSignal = remember { stopSignal }
    val initialCancelSignal = remember { cancelSignal }
    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_FRONT) }
    var elapsedSec by remember { mutableIntStateOf(0) }
    var activeRecording by remember { mutableStateOf<Recording?>(null) }
    var recordingStarted by remember { mutableStateOf(false) }
    var dropResult by remember { mutableStateOf(false) }
    var pendingEarlyStop by remember { mutableStateOf(false) }
    var isSwitchingCamera by remember { mutableStateOf(false) }
    var recordStartedAtMs by remember { mutableLongStateOf(0L) }

    com.example.ui.components.KeepScreenOnEffect(enabled = true)

    val previewView = remember { PreviewView(context) }
    val previewUseCase = remember {
        Preview.Builder().build().apply {
            surfaceProvider = previewView.surfaceProvider
        }
    }
    val recorder = remember {
        Recorder.Builder()
            .setQualitySelector(QualitySelector.from(Quality.SD))
            .build()
    }
    val videoCaptureUseCase = remember {
        VideoCapture.withOutput(recorder)
    }

    LaunchedEffect(hasPermissions, lensFacing) {
        if (!hasPermissions) return@LaunchedEffect
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            val provider = runCatching { future.get() }.getOrNull() ?: return@addListener
            val requestedSelector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
            val selector = if (runCatching { provider.hasCamera(requestedSelector) }.getOrDefault(false)) {
                requestedSelector
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }
            isSwitchingCamera = true
            val wasRecording = activeRecording != null
            runCatching {
                if (wasRecording) {
                    runCatching { activeRecording?.pause() }
                }
                provider.unbindAll()
                previewUseCase.surfaceProvider = previewView.surfaceProvider
                val rotation = previewView.display?.rotation ?: android.view.Surface.ROTATION_0
                val squareBound = runCatching {
                    val viewPort = ViewPort.Builder(Rational(1, 1), rotation)
                        .setScaleType(ViewPort.FILL_CENTER)
                        .build()
                    val useCaseGroup = UseCaseGroup.Builder()
                        .addUseCase(previewUseCase)
                        .addUseCase(videoCaptureUseCase)
                        .setViewPort(viewPort)
                        .build()
                    provider.bindToLifecycle(lifecycleOwner, selector, useCaseGroup)
                }.isSuccess
                if (!squareBound) {
                    provider.bindToLifecycle(lifecycleOwner, selector, previewUseCase, videoCaptureUseCase)
                }
                if (wasRecording) {
                    runCatching { activeRecording?.resume() }
                } else if (!recordingStarted && activeRecording == null && !pendingEarlyStop && !dropResult) {
                    recordingStarted = true
                    recordStartedAtMs = System.currentTimeMillis()
                    val outDir = File(context.cacheDir, "flux_vnotes").apply { mkdirs() }
                    val outFile = File(outDir, "vnote_inline_${System.currentTimeMillis()}.mp4")
                    val outputOptions = FileOutputOptions.Builder(outFile).build()
                    val rec = videoCaptureUseCase.output
                        .prepareRecording(context, outputOptions)
                        .asPersistentRecording()
                        .withAudioEnabled()
                        .start(ContextCompat.getMainExecutor(context)) { event ->
                            if (event is VideoRecordEvent.Finalize) {
                                activeRecording = null
                                val usableFile = outFile.exists() && outFile.length() > 1024L
                                val durFinal = maxOf(
                                    elapsedSec,
                                    (((System.currentTimeMillis() - recordStartedAtMs) + 499L) / 1000L).toInt()
                                ).coerceAtLeast(1)
                                if (!dropResult && usableFile && (!event.hasError() || event.error == VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED || event.error == VideoRecordEvent.Finalize.ERROR_FILE_SIZE_LIMIT_REACHED)) {
                                    onFinished(outFile.absolutePath, durFinal)
                                } else {
                                    runCatching { outFile.delete() }
                                    if (!dropResult) onCancel()
                                }
                            }
                        }
                    activeRecording = rec
                } else if (pendingEarlyStop) {
                    onCancel()
                }
            }.onFailure {
                if (activeRecording == null) onCancel()
            }
            isSwitchingCamera = false
        }, ContextCompat.getMainExecutor(context))
    }

    LaunchedEffect(Unit) {
        while (elapsedSec < 60) {
            delay(1000)
            elapsedSec++
        }
        activeRecording?.stop()
    }

    LaunchedEffect(stopSignal) {
        if (stopSignal > initialStopSignal) {
            val rec = activeRecording
            if (rec != null) {
                dropResult = false
                runCatching { rec.stop() }
            } else {
                pendingEarlyStop = true
                dropResult = true
                onCancel()
            }
        }
    }

    LaunchedEffect(cancelSignal) {
        if (cancelSignal > initialCancelSignal) {
            dropResult = true
            pendingEarlyStop = true
            runCatching { activeRecording?.stop() }
            onCancel()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            dropResult = true
            runCatching { activeRecording?.stop() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.52f))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        if (!hasPermissions) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(strings.cameraPermissionNeeded, textAlign = TextAlign.Center)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onCancel) { Text(strings.cancel) }
                        Button(onClick = {
                            permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                        }) { Text(strings.continueAction) }
                    }
                }
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier.size(248.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        factory = { previewView },
                        modifier = Modifier
                            .size(230.dp)
                            .clip(CircleShape)
                    )
                    val ringColor = MaterialTheme.colorScheme.primary
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawArc(
                            color = Color.White.copy(alpha = 0.25f),
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = (elapsedSec / 60f).coerceIn(0f, 1f) * 360f,
                            useCenter = false,
                            style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }

                if (isLocked) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    dropResult = true
                                    activeRecording?.stop()
                                    onCancel()
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = strings.cancel, tint = MaterialTheme.colorScheme.error)
                            }
                            Text(
                                text = MaxUiHelpers.formatDuration(elapsedSec),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(
                                onClick = {
                                    if (!isSwitchingCamera) {
                                        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
                                            CameraSelector.LENS_FACING_BACK
                                        } else {
                                            CameraSelector.LENS_FACING_FRONT
                                        }
                                    }
                                },
                                enabled = !isSwitchingCamera,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.Cameraswitch, contentDescription = "Switch camera")
                            }
                            IconButton(
                                onClick = {
                                    dropResult = false
                                    activeRecording?.stop()
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = strings.sendVideoNote,
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
