package com.example.ui.screens

import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.UserProfileUi
import com.example.localization.FluxStrings
import com.example.ui.components.AppleEmojiText
import com.example.ui.components.FluxAvatar
import com.example.ui.components.FluxBadge
import com.example.ui.theme.UnboundedFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class NewAttachTab(val label: String, val icon: ImageVector) {
    GALLERY("Галерея", Icons.Rounded.PhotoLibrary),
    FILE("Файл", Icons.Rounded.InsertDriveFile),
    LOCATION("Место", Icons.Rounded.LocationOn),
    POLL("Опрос", Icons.Rounded.Poll),
    CONTACT("Контакт", Icons.Rounded.Person)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FluxNewAttachmentModalSheet(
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
    onFetchContactsDirect: (suspend () -> List<UserProfileUi>)? = null,
    onSelectContactDirect: ((UserProfileUi) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    val isDarkTheme = cs.background.luminance() < 0.5f
    val pickerAccentRgb = remember(cs.primary) {
        val lum = cs.primary.luminance()
        if (lum in 0.06f..0.88f) (cs.primary.toArgb().toLong() and 0xFFFFFFL) else 0x5664D2L
    }

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { NewAttachTab.entries.size })
    val gridState = rememberLazyGridState()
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
    var showInlinePollSheet by remember { mutableStateOf(false) }

    var contactsList by remember { mutableStateOf<List<UserProfileUi>>(emptyList()) }
    var contactsLoaded by remember { mutableStateOf(false) }
    var contactsLoading by remember { mutableStateOf(false) }
    var contactSearch by remember { mutableStateOf("") }

    val safFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            FluxSafGalleryStore.saveConnectedTreeUri(context, treeUri)
            safConnected = true
            galleryReloadTick++
        }
    }

    LaunchedEffect(context, galleryReloadTick) {
        galleryItems = withContext(Dispatchers.IO) {
            FluxRecentGalleryStore.loadGalleryItems(context)
        }
        galleryLoaded = true
    }

    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage == NewAttachTab.CONTACT.ordinal && !contactsLoaded && onFetchContactsDirect != null) {
            contactsLoading = true
            contactsList = runCatching { onFetchContactsDirect() }.getOrDefault(emptyList())
            contactsLoaded = true
            contactsLoading = false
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

    fun sendSelectedGallery() {
        val cap = photoCaption.trim()
        if (useEmbeddedPicker && selectedEmbeddedUris.isNotEmpty()) {
            sendEmbeddedSelected(selectedEmbeddedUris, cap)
            return
        }
        if (selectedGalleryItems.isNotEmpty()) {
            val chosen = selectedGalleryItems
            onDismiss()
            if (onSendGalleryItems != null) {
                onSendGalleryItems(chosen, cap)
            } else {
                val files = chosen.mapNotNull { it.file }
                if (files.isNotEmpty()) onSendLocalFiles?.invoke(files, cap)
            }
        }
    }

    val selectedCount = if (useEmbeddedPicker) selectedEmbeddedUris.size else selectedGalleryItems.size
    val gridScrolled by remember {
        derivedStateOf {
            gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 40
        }
    }
    val sheetHeightFraction by animateFloatAsState(
        targetValue = when {
            useEmbeddedPicker && pagerState.currentPage == 0 -> 0.88f
            pagerState.currentPage == NewAttachTab.CONTACT.ordinal -> 0.84f
            gridScrolled -> 0.94f
            else -> 0.68f
        },
        animationSpec = tween(220),
        label = "attach_sheet_height"
    )
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = cs.surfaceContainerLow,
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 40.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(cs.onSurfaceVariant.copy(alpha = 0.35f))
                )
            }
        },
        contentWindowInsets = { WindowInsets(0) }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(sheetHeightFraction)
                .navigationBarsPadding()
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 1
            ) { page ->
                when (NewAttachTab.entries[page]) {
                    NewAttachTab.GALLERY -> {
                        if (useEmbeddedPicker && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 8.dp)
                                    .padding(bottom = 86.dp)
                            ) {
                                EmbeddedDevicePhotoPickerPane(
                                    isDarkTheme = isDarkTheme,
                                    accentColorRgb = pickerAccentRgb,
                                    expanded = true,
                                    maxSelectionLimit = 10,
                                    onUrisGranted = { granted ->
                                        val existing = selectedEmbeddedUris.toMutableList()
                                        granted.forEach { uri ->
                                            if (existing.none { it == uri }) existing.add(uri)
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
                                    onFallbackToGrid = { embeddedFailed = true },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                )
                            }
                        } else {
                            NewAttachGalleryGrid(
                                items = galleryItems,
                                selectedItems = selectedGalleryItems,
                                gridState = gridState,
                                safConnected = safConnected,
                                galleryLoaded = galleryLoaded,
                                onConnectFolder = {
                                    safFolderLauncher.launch(FluxSafGalleryStore.defaultDcimInitialUri())
                                },
                                onOpenCameraOrPicker = {
                                    onDismiss()
                                    onPickMedia()
                                },
                                onToggleSelect = { item ->
                                    val idx = selectedGalleryItems.indexOfFirst { it.id == item.id }
                                    selectedGalleryItems = if (idx >= 0) {
                                        selectedGalleryItems.filterNot { it.id == item.id }
                                    } else if (selectedGalleryItems.size < 10) {
                                        selectedGalleryItems + item
                                    } else {
                                        selectedGalleryItems
                                    }
                                },
                                onPreviewItem = { item ->
                                    if (onSendGalleryItems != null) {
                                        val ordered = if (selectedGalleryItems.any { it.id == item.id }) {
                                            selectedGalleryItems
                                        } else {
                                            listOf(item)
                                        }
                                        onDismiss()
                                        onSendGalleryItems(ordered, photoCaption.trim())
                                    } else {
                                        onDismiss()
                                        onPickMedia()
                                    }
                                }
                            )
                        }
                    }

                    NewAttachTab.FILE -> {
                        AttachActionPage(
                            icon = Icons.Rounded.InsertDriveFile,
                            title = "Отправить файл",
                            subtitle = "Документ, архив, изображение без сжатия или аудиофайл",
                            buttonLabel = "Выбрать файл",
                            testTag = "attach_tile_file",
                            onAction = {
                                onDismiss()
                                onPickDocument()
                            },
                            secondaryLabel = "Выбрать аудио",
                            secondaryIcon = Icons.Rounded.MusicNote,
                            onSecondaryAction = {
                                onDismiss()
                                onPickAudio()
                            }
                        )
                    }

                    NewAttachTab.LOCATION -> {
                        AttachActionPage(
                            icon = Icons.Rounded.LocationOn,
                            title = "Геопозиция",
                            subtitle = "Отправьте текущее местоположение или выберите точку на карте",
                            buttonLabel = "Выбрать на карте",
                            testTag = "attach_tile_location",
                            onAction = {
                                onDismiss()
                                onPickLocation()
                            }
                        )
                    }

                    NewAttachTab.POLL -> {
                        AttachActionPage(
                            icon = Icons.Rounded.Poll,
                            title = "Создать опрос",
                            subtitle = "Задайте вопрос и добавьте варианты ответа для участников",
                            buttonLabel = "Создать опрос",
                            testTag = "attach_tile_poll",
                            onAction = {
                                if (onCreatePollDirect != null) {
                                    showInlinePollSheet = true
                                } else {
                                    onDismiss()
                                    onCreatePoll()
                                }
                            }
                        )
                    }

                    NewAttachTab.CONTACT -> {
                        NewContactPickerPage(
                            contacts = contactsList,
                            loading = contactsLoading,
                            query = contactSearch,
                            onQueryChange = { contactSearch = it },
                            onSelectContact = { contact ->
                                onDismiss()
                                if (onSelectContactDirect != null) {
                                    onSelectContactDirect(contact)
                                } else {
                                    onPickContact()
                                }
                            },
                            onOpenAllContacts = {
                                onDismiss()
                                onPickContact()
                            }
                        )
                    }
                }
            }

            // Floating bottom bar: SlidingPillNav <-> CaptionBar + floating SendButton
            val onGalleryPage = pagerState.currentPage == 0 && abs(pagerState.currentPageOffsetFraction) < 0.35f
            val showSelectionBar = selectedCount > 0 && onGalleryPage

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Crossfade(
                    targetState = showSelectionBar,
                    animationSpec = tween(180),
                    label = "attach_bottom_bar"
                ) { selecting ->
                    if (selecting) {
                        AttachSelectionCaptionBar(
                            caption = photoCaption,
                            onCaptionChange = { photoCaption = it },
                            selectedCount = selectedCount,
                            onSend = { sendSelectedGallery() }
                        )
                    } else {
                        AttachSlidingPillNav(
                            tabs = NewAttachTab.entries,
                            currentPage = pagerState.currentPage,
                            pageOffsetFraction = pagerState.currentPageOffsetFraction,
                            onSelectTab = { idx ->
                                scope.launch { pagerState.animateScrollToPage(idx) }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showInlinePollSheet) {
        FluxNewPollCreateSheet(
            strings = strings,
            onDismiss = { showInlinePollSheet = false },
            onCreatePoll = { question, options, isAnon, allowMulti ->
                showInlinePollSheet = false
                onDismiss()
                onCreatePollDirect?.invoke(question, options, isAnon, allowMulti)
            }
        )
    }
}

@Composable
private fun NewAttachGalleryGrid(
    items: List<AttachGalleryItem>,
    selectedItems: List<AttachGalleryItem>,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    safConnected: Boolean,
    galleryLoaded: Boolean,
    onConnectFolder: () -> Unit,
    onOpenCameraOrPicker: () -> Unit,
    onToggleSelect: (AttachGalleryItem) -> Unit,
    onPreviewItem: (AttachGalleryItem) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val topFour = items.take(4)
    val restItems = if (items.size > 4) items.drop(4) else emptyList()

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        state = gridState,
        contentPadding = PaddingValues(start = 2.dp, end = 2.dp, top = 2.dp, bottom = 92.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        if (!safConnected && galleryLoaded && items.size < 8) {
            item(key = "connect_saf_banner", span = { GridItemSpan(3) }) {
                Surface(
                    onClick = onConnectFolder,
                    shape = RoundedCornerShape(14.dp),
                    color = cs.primaryContainer.copy(alpha = 0.72f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("attach_connect_saf_folder")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Folder,
                            contentDescription = null,
                            tint = cs.onPrimaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Показать фото устройства здесь",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onPrimaryContainer
                            )
                            Text(
                                text = "Выберите папку DCIM один раз или откройте системную галерею",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }
        }

        // Original 2-row header: tall Camera / Gallery tile on the left + 2x2 grid on the right
        item(key = "gallery_hero_header", span = { GridItemSpan(3) }) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val cellSize = (maxWidth - 4.dp) / 3f
                val headerHeight = cellSize * 2f + 2.dp
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(headerHeight),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // Tall left Camera / All Media tile
                    Box(
                        modifier = Modifier
                            .width(cellSize)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFF1A1C22))
                            .clickable(onClick = onOpenCameraOrPicker)
                            .testTag("attach_tile_photo"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.14f),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.PhotoCamera,
                                        contentDescription = "Галерея и камера",
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Все фото",
                                color = Color.White.copy(alpha = 0.9f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    // Right 2x2 grid of newest items
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        for (row in 0..1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                for (col in 0..1) {
                                    val idx = row * 2 + col
                                    val item = topFour.getOrNull(idx)
                                    if (item != null) {
                                        val selIdx = selectedItems.indexOfFirst { it.id == item.id }
                                        GalleryGridTile(
                                            item = item,
                                            selectedOrder = if (selIdx >= 0) selIdx + 1 else 0,
                                            onTileClick = { onPreviewItem(item) },
                                            onBadgeClick = { onToggleSelect(item) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .background(cs.surfaceContainerHighest.copy(alpha = 0.45f))
                                                .clickable(onClick = onOpenCameraOrPicker)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        items(restItems, key = { it.id }) { item ->
            val selIdx = selectedItems.indexOfFirst { it.id == item.id }
            GalleryGridTile(
                item = item,
                selectedOrder = if (selIdx >= 0) selIdx + 1 else 0,
                onTileClick = { onPreviewItem(item) },
                onBadgeClick = { onToggleSelect(item) },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
            )
        }
    }
}

@Composable
private fun GalleryGridTile(
    item: AttachGalleryItem,
    selectedOrder: Int,
    onTileClick: () -> Unit,
    onBadgeClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val isSelected = selectedOrder > 0
    val scale by animateFloatAsState(
        targetValue = if (isSelected) 0.86f else 1f,
        animationSpec = tween(150),
        label = "gallery_tile_scale"
    )
    val cornerRadius = if (isSelected) 10.dp else 0.dp

    Box(
        modifier = modifier
            .background(cs.surfaceContainerHighest)
            .clickable(onClick = onTileClick)
    ) {
        AsyncImage(
            model = item.model,
            contentDescription = if (item.isVideo) "Видео из галереи" else "Фото из галереи",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .scale(scale)
                .clip(RoundedCornerShape(cornerRadius))
        )

        if (item.isVideo) {
            val totalSec = (item.durationMs / 1000L).toInt().coerceAtLeast(0)
            val durLabel = if (totalSec > 0) String.format("%d:%02d", totalSec / 60, totalSec % 60) else "0:00"
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f)))
                    )
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = durLabel,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // Top-right 24.dp circular SelectionCheck with 48.dp touch target
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .minimumInteractiveComponentSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onBadgeClick
                )
                .padding(6.dp),
            contentAlignment = Alignment.TopEnd
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) cs.primary else Color.Black.copy(alpha = 0.30f))
                    .border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Text(
                        text = selectedOrder.toString(),
                        color = cs.onPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun AttachActionPage(
    icon: ImageVector,
    title: String,
    subtitle: String,
    buttonLabel: String,
    testTag: String,
    onAction: () -> Unit,
    secondaryLabel: String? = null,
    secondaryIcon: ImageVector? = null,
    onSecondaryAction: (() -> Unit)? = null
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp)
            .padding(bottom = 84.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = cs.primaryContainer,
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = cs.onPrimaryContainer,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            color = cs.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            fontSize = 13.sp,
            color = cs.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = onAction,
            shape = CircleShape,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag(testTag)
        ) {
            Text(
                text = buttonLabel,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }
        if (secondaryLabel != null && onSecondaryAction != null) {
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(onClick = onSecondaryAction) {
                if (secondaryIcon != null) {
                    Icon(secondaryIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(secondaryLabel)
            }
        }
    }
}

@Composable
private fun NewContactPickerPage(
    contacts: List<UserProfileUi>,
    loading: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onSelectContact: (UserProfileUi) -> Unit,
    onOpenAllContacts: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 84.dp)
    ) {
        // 14.dp rounded surfaceContainerHighest search bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .height(46.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(cs.surfaceContainerHighest)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = cs.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        text = "Поиск контактов…",
                        color = cs.onSurfaceVariant.copy(alpha = 0.7f),
                        fontSize = 15.sp
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(color = cs.onSurface, fontSize = 15.sp),
                    cursorBrush = SolidColor(cs.primary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Очистить",
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (loading) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
            }
        } else {
            val filtered = remember(contacts, query) {
                val q = query.trim()
                if (q.isEmpty()) contacts
                else contacts.filter {
                    it.fullName.contains(q, ignoreCase = true) ||
                        it.phoneNumber.contains(q, ignoreCase = true) ||
                        it.username.contains(q, ignoreCase = true)
                }
            }
            if (filtered.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Контакты не найдены",
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant
                        )
                        TextButton(onClick = onOpenAllContacts) {
                            Text("Открыть список контактов")
                        }
                    }
                }
            } else {
                LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    items(filtered, key = { it.id }) { contact ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectContact(contact) }
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            FluxAvatar(
                                title = contact.fullName,
                                localPath = contact.avatarLocalPath,
                                size = 44.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    AppleEmojiText(
                                        text = contact.fullName,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    FluxBadge(userId = contact.id, displayName = contact.fullName, size = 16.dp)
                                }
                                val sub = contact.phoneNumber.ifBlank {
                                    contact.username.takeIf { it.isNotBlank() }?.let { "@$it" }.orEmpty()
                                }
                                if (sub.isNotBlank()) {
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant,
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

@Composable
private fun AttachSlidingPillNav(
    tabs: List<NewAttachTab>,
    currentPage: Int,
    pageOffsetFraction: Float,
    onSelectTab: (Int) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val barBg = cs.surfaceContainerHighest.copy(alpha = 0.92f).compositeOver(cs.surface)

    Surface(
        shape = CircleShape,
        color = barBg,
        border = BorderStroke(0.5.dp, cs.outlineVariant.copy(alpha = 0.45f)),
        shadowElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 4.dp)
        ) {
            val count = tabs.size.coerceAtLeast(1)
            val tabWidth = maxWidth / count
            val fractionalIndex = (currentPage + pageOffsetFraction).coerceIn(0f, (count - 1).toFloat())

            // Sliding pill indicator
            Box(
                modifier = Modifier
                    .offset { IntOffset((tabWidth.toPx() * fractionalIndex).roundToInt(), 0) }
                    .width(tabWidth)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(cs.secondaryContainer)
            )

            Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                tabs.forEachIndexed { idx, tab ->
                    val selected = idx == currentPage
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onSelectTab(idx) }
                            .testTag("attach_tab_${tab.name.lowercase()}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = if (selected) cs.onSecondaryContainer else cs.onSurfaceVariant,
                            modifier = Modifier.size(21.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) cs.onSecondaryContainer else cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachSelectionCaptionBar(
    caption: String,
    onCaptionChange: (String) -> Unit,
    selectedCount: Int,
    onSend: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = cs.surfaceContainerHighest.copy(alpha = 0.96f),
            border = BorderStroke(0.5.dp, cs.outlineVariant.copy(alpha = 0.45f)),
            shadowElevation = 4.dp,
            modifier = Modifier
                .weight(1f)
                .height(52.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (caption.isEmpty()) {
                    Text(
                        text = "Добавить подпись…",
                        color = cs.onSurfaceVariant.copy(alpha = 0.72f),
                        fontSize = 15.sp
                    )
                }
                BasicTextField(
                    value = caption,
                    onValueChange = onCaptionChange,
                    singleLine = true,
                    textStyle = TextStyle(color = cs.onSurface, fontSize = 15.sp),
                    cursorBrush = SolidColor(cs.primary),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Surface(
            onClick = onSend,
            shape = CircleShape,
            color = cs.primary,
            contentColor = cs.onPrimary,
            shadowElevation = 6.dp,
            modifier = Modifier
                .size(52.dp)
                .testTag("attach_send_selected_photos")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "Отправить ($selectedCount)",
                    tint = cs.onPrimary,
                    modifier = Modifier.size(22.dp)
                )
                if (selectedCount > 1) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 4.dp, end = 4.dp)
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(cs.onPrimary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = selectedCount.toString(),
                            color = cs.primary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FluxNewPollCreateSheet(
    strings: FluxStrings,
    onDismiss: () -> Unit,
    onCreatePoll: (question: String, options: List<String>, isAnonymous: Boolean, allowMultiple: Boolean) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var question by remember { mutableStateOf("") }
    val options = remember { mutableStateListOf("", "") }
    var isAnonymous by remember { mutableStateOf(true) }
    var allowMultiple by remember { mutableStateOf(false) }

    val validOptions = options.map { it.trim() }.filter { it.isNotEmpty() }
    val canSubmit = question.trim().isNotEmpty() && validOptions.size >= 2
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = cs.surfaceContainerHigh,
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .navigationBarsPadding()
        ) {
            // Top bar: Close | centered Unbounded title | Создать
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = strings.cancel,
                        tint = cs.onSurface
                    )
                }
                Text(
                    text = "Создать опрос",
                    fontFamily = UnboundedFontFamily,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = { onCreatePoll(question.trim(), validOptions, isAnonymous, allowMultiple) },
                    enabled = canSubmit,
                    modifier = Modifier.testTag("poll_create_submit_btn")
                ) {
                    Text("Создать", fontWeight = FontWeight.SemiBold)
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "ВОПРОС",
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 4.dp)
                )
                PollFieldBox(
                    value = question,
                    onValueChange = { question = it },
                    placeholder = "Задайте вопрос…",
                    singleLine = false,
                    modifier = Modifier.testTag("attach_poll_question_input")
                )

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "ВАРИАНТЫ ОТВЕТА",
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 4.dp)
                )

                options.forEachIndexed { idx, opt ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PollFieldBox(
                            value = opt,
                            onValueChange = { options[idx] = it },
                            placeholder = "Вариант ${idx + 1}",
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        if (options.size > 2) {
                            IconButton(onClick = { options.removeAt(idx) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Удалить вариант",
                                    tint = cs.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                if (options.size < 10) {
                    TextButton(
                        onClick = { options.add("") },
                        modifier = Modifier.testTag("attach_poll_add_option")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Добавить вариант")
                    }
                }

                HorizontalDivider(
                    color = cs.outlineVariant.copy(alpha = 0.4f),
                    modifier = Modifier.padding(vertical = 4.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Несколько ответов", style = MaterialTheme.typography.bodyLarge, color = cs.onSurface)
                    Switch(checked = allowMultiple, onCheckedChange = { allowMultiple = it })
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Анонимное голосование", style = MaterialTheme.typography.bodyLarge, color = cs.onSurface)
                    Switch(checked = isAnonymous, onCheckedChange = { isAnonymous = it })
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun PollFieldBox(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    singleLine: Boolean,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(cs.surfaceContainerHighest)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                color = cs.onSurfaceVariant.copy(alpha = 0.65f),
                fontSize = 15.sp
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            maxLines = if (singleLine) 1 else 4,
            textStyle = TextStyle(color = cs.onSurface, fontSize = 15.sp),
            cursorBrush = SolidColor(cs.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
