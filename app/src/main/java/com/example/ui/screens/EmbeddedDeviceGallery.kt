package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.ext.SdkExtensions
import android.provider.DocumentsContract
import android.view.Display
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.photopicker.EmbeddedPhotoPickerClient
import android.widget.photopicker.EmbeddedPhotoPickerFeatureInfo
import android.widget.photopicker.EmbeddedPhotoPickerProviderFactory
import android.widget.photopicker.EmbeddedPhotoPickerSession
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay

/**
 * Checks whether the zero-permission Android Embedded Photo Picker service API
 * (Android 14+ with SDK Extensions >= 15, including Android 15/16) is supported.
 */
fun isEmbeddedPhotoPickerAvailable(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
        runCatching {
            SdkExtensions.getExtensionVersion(Build.VERSION_CODES.UPSIDE_DOWN_CAKE) >= 15
        }.getOrDefault(false)

/**
 * Zero-permission Storage Access Framework (SAF) folder persistence for showing ALL device
 * photos (e.g. DCIM/Camera, Screenshots, Pictures) inside the paperclip gallery grid on
 * Android < 14 or ROMs where the system Embedded Photo Picker service is unavailable.
 */
object FluxSafGalleryStore {
    private const val PREFS_NAME = "flux_saf_gallery_v1"
    private const val KEY_TREE_URIS = "tree_uris"

    fun defaultDcimInitialUri(): Uri =
        DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:DCIM")

    fun saveConnectedTreeUri(context: Context, treeUri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val target = treeUri.toString()
            val existing = prefs.getString(KEY_TREE_URIS, "").orEmpty()
                .split("\n")
                .filter { it.isNotBlank() && it != target }
            val updated = (listOf(target) + existing).take(6).joinToString("\n")
            prefs.edit().putString(KEY_TREE_URIS, updated).apply()
        }
    }

    fun getValidTreeUris(context: Context): List<Uri> {
        val persistedSet = runCatching {
            context.contentResolver.persistedUriPermissions
                .filter { it.isReadPermission }
                .map { it.uri.toString() }
                .toSet()
        }.getOrDefault(emptySet())
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_TREE_URIS, "").orEmpty()
            .split("\n")
            .filter { it.isNotBlank() }
        val valid = saved.filter { it in persistedSet }
        if (valid.size != saved.size) {
            prefs.edit().putString(KEY_TREE_URIS, valid.joinToString("\n")).apply()
        }
        return valid.map { Uri.parse(it) }
    }

    fun hasConnectedFolder(context: Context): Boolean = getValidTreeUris(context).isNotEmpty()

    fun loadItemsFromConnectedFolders(
        context: Context,
        maxItems: Int = 240
    ): List<AttachGalleryItem> {
        val treeUris = getValidTreeUris(context)
        if (treeUris.isEmpty()) return emptyList()

        val result = mutableListOf<AttachGalleryItem>()
        val seenIds = HashSet<String>()
        val imageExts = setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "gif")
        val videoExts = setOf("mp4", "mov", "webm", "mkv", "3gp", "m4v")
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE
        )

        fun scanDirectory(treeUri: Uri, parentDocId: String, depth: Int) {
            if (depth > 3 || result.size >= maxItems * 2) return
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
            val subDirs = mutableListOf<String>()
            runCatching {
                context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                    val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                    while (cursor.moveToNext()) {
                        if (idCol < 0) break
                        val docId = cursor.getString(idCol) ?: continue
                        val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                        if (name.startsWith(".")) continue
                        val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty().lowercase() else ""
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            if (depth < 3 && !name.equals(".thumbnails", ignoreCase = true)) {
                                subDirs.add(docId)
                            }
                            continue
                        }
                        val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 1L
                        if (size <= 0L) continue
                        val ext = name.substringAfterLast('.', "").lowercase()
                        val isImage = mime.startsWith("image/") || ext in imageExts
                        val isVideo = mime.startsWith("video/") || ext in videoExts
                        if (!isImage && !isVideo) continue
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        val key = docUri.toString()
                        if (seenIds.add(key)) {
                            val modMs = if (modCol >= 0) cursor.getLong(modCol) else 0L
                            result.add(
                                AttachGalleryItem(
                                    id = key,
                                    model = docUri,
                                    contentUri = docUri,
                                    isVideo = isVideo,
                                    modifiedMs = modMs
                                )
                            )
                        }
                    }
                }
            }
            for (subId in subDirs) {
                if (result.size >= maxItems * 2) break
                scanDirectory(treeUri, subId, depth + 1)
            }
        }

        for (treeUri in treeUris) {
            val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: continue
            scanDirectory(treeUri, rootDocId, depth = 0)
        }

        return result.sortedByDescending { it.modifiedMs }.take(maxItems)
    }
}

/**
 * Native Android Embedded Photo Picker hosted directly inside the paperclip bottom sheet.
 * Displays ALL photos & videos on the phone (including albums & cloud photos) with zero
 * storage permissions and full Google Play compliance.
 */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
@Composable
fun EmbeddedDevicePhotoPickerPane(
    isDarkTheme: Boolean,
    accentColorRgb: Long? = null,
    expanded: Boolean = true,
    maxSelectionLimit: Int = 10,
    onUrisGranted: (List<Uri>) -> Unit,
    onUrisRevoked: (List<Uri>) -> Unit,
    onSelectionComplete: () -> Unit,
    onFallbackToGrid: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val latestGranted by rememberUpdatedState(onUrisGranted)
    val latestRevoked by rememberUpdatedState(onUrisRevoked)
    val latestComplete by rememberUpdatedState(onSelectionComplete)
    val latestFallback by rememberUpdatedState(onFallbackToGrid)
    val latestExpanded by rememberUpdatedState(expanded)

    var sessionReady by remember { mutableStateOf(false) }
    var activeSession by remember { mutableStateOf<EmbeddedPhotoPickerSession?>(null) }

    LaunchedEffect(expanded, activeSession) {
        activeSession?.let { s ->
            runCatching { s.notifyPhotoPickerExpanded(expanded) }
        }
    }

    // If the device ROM does not ship or respond to the Embedded Photo Picker service within 2.5s,
    // seamlessly fall back to the built-in gallery grid + SAF folder connector.
    LaunchedEffect(Unit) {
        delay(2_500L)
        if (!sessionReady) {
            latestFallback()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { activeSession?.close() }
            activeSession = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                var sessionRequested = false
                SurfaceView(ctx).apply {
                    setZOrderOnTop(true)
                    setOnTouchListener { v, event ->
                        when (event.actionMasked) {
                            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                                v.parent?.requestDisallowInterceptTouchEvent(true)
                            }
                            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                v.parent?.requestDisallowInterceptTouchEvent(false)
                            }
                        }
                        false
                    }
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) {
                            tryOpenSession(this@apply)
                        }

                        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                            val current = activeSession
                            if (current != null && width > 0 && height > 0) {
                                runCatching {
                                    current.notifyResized(width, height)
                                    current.notifyPhotoPickerExpanded(latestExpanded)
                                }
                            } else {
                                tryOpenSession(this@apply, width, height)
                            }
                        }

                        override fun surfaceDestroyed(holder: SurfaceHolder) {
                            runCatching { activeSession?.close() }
                            activeSession = null
                            sessionRequested = false
                        }

                        private fun tryOpenSession(
                            sv: SurfaceView,
                            explicitW: Int = sv.width,
                            explicitH: Int = sv.height
                        ) {
                            if (sessionRequested || activeSession != null) return
                            val token = sv.hostToken ?: return
                            val w = explicitW.takeIf { it > 0 } ?: return
                            val h = explicitH.takeIf { it > 0 } ?: return
                            val displayId = sv.display?.displayId ?: Display.DEFAULT_DISPLAY
                            sessionRequested = true
                            runCatching {
                                val provider = EmbeddedPhotoPickerProviderFactory.create(ctx)
                                val featureBuilder = EmbeddedPhotoPickerFeatureInfo.Builder()
                                    .setMaxSelectionLimit(maxSelectionLimit.coerceIn(1, 10))
                                    .setOrderedSelection(true)
                                    .setThemeNightMode(
                                        if (isDarkTheme) Configuration.UI_MODE_NIGHT_YES
                                        else Configuration.UI_MODE_NIGHT_NO
                                    )
                                if (accentColorRgb != null) {
                                    runCatching { featureBuilder.setAccentColor(accentColorRgb) }
                                }
                                val featureInfo = featureBuilder.build()
                                val client = object : EmbeddedPhotoPickerClient {
                                    override fun onSessionOpened(session: EmbeddedPhotoPickerSession) {
                                        activeSession = session
                                        sessionReady = true
                                        runCatching {
                                            sv.setChildSurfacePackage(session.surfacePackage)
                                            session.notifyPhotoPickerExpanded(latestExpanded)
                                            sv.post {
                                                runCatching { session.notifyPhotoPickerExpanded(latestExpanded) }
                                            }
                                            sv.postDelayed({
                                                runCatching { session.notifyPhotoPickerExpanded(latestExpanded) }
                                            }, 120L)
                                        }.onFailure {
                                            latestFallback()
                                        }
                                    }

                                    override fun onSessionError(cause: Throwable) {
                                        activeSession = null
                                        latestFallback()
                                    }

                                    override fun onUriPermissionGranted(uris: List<Uri>) {
                                        if (uris.isNotEmpty()) {
                                            latestGranted(uris.toList())
                                        }
                                    }

                                    override fun onUriPermissionRevoked(uris: List<Uri>) {
                                        if (uris.isNotEmpty()) {
                                            latestRevoked(uris.toList())
                                        }
                                    }

                                    override fun onSelectionComplete() {
                                        latestComplete()
                                    }
                                }
                                provider.openSession(
                                    token,
                                    displayId,
                                    w,
                                    h,
                                    featureInfo,
                                    ContextCompat.getMainExecutor(ctx),
                                    client
                                )
                            }.onFailure {
                                latestFallback()
                            }
                        }
                    })
                }
            }
        )

        if (!sessionReady) {
            CircularProgressIndicator()
        }
    }
}
