package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Build
import android.util.LruCache
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.airbnb.lottie.LottieComposition
import com.airbnb.lottie.LottieCompositionFactory
import com.airbnb.lottie.LottieDrawable
import com.airbnb.lottie.LottieResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.GZIPInputStream

/**
 * When true, animated emoji / Lottie loops freeze on their current frame so scrolling stays silky smooth.
 */
val LocalFluxPauseAnimations = compositionLocalOf { false }

@Composable
fun FluxPauseAnimationsWhile(
    paused: Boolean,
    content: @Composable () -> Unit
) {
    val parent = LocalFluxPauseAnimations.current
    CompositionLocalProvider(LocalFluxPauseAnimations provides (parent || paused)) {
        content()
    }
}

/**
 * On-disk + in-memory frame cache for Lottie first-frame stills and decoded Lottie JSON compositions,
 * ensuring animated emojis appear instantly with zero blank frames.
 */
object FluxLottieFrameCache {
    private const val DIR_NAME = "flux_lottie_frames"
    private const val JSON_DIR_NAME = "flux_lottie_json"
    private const val DISK_BUDGET_BYTES = 24L * 1024L * 1024L
    private const val MAX_JSON_CACHE_BYTES = 18L * 1024L * 1024L

    private val memory = LruCache<String, Bitmap>(240)
    private val compositionCache = LruCache<String, LottieComposition>(120)
    private val failedUrls = ConcurrentHashMap.newKeySet<String>()
    private val inflight = ConcurrentHashMap<String, CompletableDeferred<LottieComposition?>>()

    @Volatile
    private var frameDir: File? = null

    @Volatile
    private var jsonDir: File? = null

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun install(context: Context) {
        if (frameDir != null) return
        val fDir = File(context.cacheDir, DIR_NAME).apply { mkdirs() }
        val jDir = File(context.cacheDir, JSON_DIR_NAME).apply { mkdirs() }
        frameDir = fDir
        jsonDir = jDir
        ioScope.launch {
            trimDirectory(fDir, DISK_BUDGET_BYTES)
            trimDirectory(jDir, MAX_JSON_CACHE_BYTES)
        }
    }

    fun hasFailed(url: String): Boolean = failedUrls.contains(url)

    fun getMemoryFrame(url: String, px: Int): Bitmap? = memory.get(cacheKey(url, px))

    fun getDiskFrame(url: String, px: Int): Bitmap? {
        val key = cacheKey(url, px)
        memory.get(key)?.let { return it }
        val dir = frameDir ?: return null
        val file = File(dir, "$key.webp")
        if (!file.exists()) return null
        val bmp = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() ?: return null
        memory.put(key, bmp)
        file.setLastModified(System.currentTimeMillis())
        return bmp
    }

    fun putFrame(url: String, px: Int, bitmap: Bitmap) {
        val key = cacheKey(url, px)
        val copy = bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return
        memory.put(key, copy)
        val dir = frameDir ?: return
        ioScope.launch {
            runCatching {
                val target = File(dir, "$key.webp")
                val tmp = File(dir, "$key.tmp")
                val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSLESS
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                FileOutputStream(tmp).use { out ->
                    copy.compress(format, 95, out)
                }
                tmp.renameTo(target)
            }
        }
    }

    suspend fun loadComposition(context: Context, url: String): LottieComposition? {
        if (url.isBlank() || failedUrls.contains(url)) return null
        val key = sha1Hex(url)
        compositionCache.get(key)?.let { return it }

        val existing = inflight[key]
        if (existing != null) return existing.await()

        val deferred = CompletableDeferred<LottieComposition?>()
        val prev = inflight.putIfAbsent(key, deferred)
        if (prev != null) return prev.await()

        return try {
            val comp = withContext(Dispatchers.IO) {
                install(context)
                val cachedFile = jsonDir?.let { File(it, "$key.json") }
                var jsonText: String? = null
                if (cachedFile != null && cachedFile.exists() && cachedFile.length() > 8L) {
                    jsonText = runCatching { cachedFile.readText() }.getOrNull()
                    cachedFile.setLastModified(System.currentTimeMillis())
                }
                if (jsonText.isNullOrBlank()) {
                    jsonText = downloadLottieJson(url)
                    if (!jsonText.isNullOrBlank() && cachedFile != null) {
                        runCatching {
                            val tmp = File(cachedFile.parentFile, "$key.tmp")
                            tmp.writeText(jsonText)
                            tmp.renameTo(cachedFile)
                        }
                    }
                }
                if (jsonText.isNullOrBlank()) {
                    failedUrls.add(url)
                    return@withContext null
                }
                val result: LottieResult<LottieComposition> =
                    LottieCompositionFactory.fromJsonStringSync(jsonText, key)
                val parsed = result.value
                if (parsed == null) {
                    failedUrls.add(url)
                    cachedFile?.delete()
                } else {
                    compositionCache.put(key, parsed)
                }
                parsed
            }
            deferred.complete(comp)
            comp
        } catch (t: Throwable) {
            deferred.complete(null)
            if (t is CancellationException) throw t
            null
        } finally {
            inflight.remove(key, deferred)
        }
    }

    private fun downloadLottieJson(url: String): String? = runCatching {
        val client = com.flux.shared.max.platformMaxOkHttpClient()
        val req = okhttp3.Request.Builder()
            .url(url)
            .header("Accept", "application/json, */*")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            val bytes = resp.body?.bytes() ?: return@runCatching null
            if (bytes.size < 2) return@runCatching null
            val decoded = if (bytes[0] == 0x1F.toByte() && bytes[1] == 0x8B.toByte()) {
                GZIPInputStream(ByteArrayInputStream(bytes)).bufferedReader().use { it.readText() }
            } else {
                String(bytes, Charsets.UTF_8)
            }
            val trimmed = decoded.trim()
            if (trimmed.startsWith("{") && trimmed.contains("\"layers\"")) trimmed else null
        }
    }.getOrNull()

    private fun cacheKey(url: String, px: Int): String {
        val bucket = ((px + 15) / 16) * 16
        return "${sha1Hex(url)}_$bucket"
    }

    private fun sha1Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray())
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            sb.append(String.format("%02x", b))
        }
        return sb.toString()
    }

    private fun trimDirectory(dir: File, budgetBytes: Long) {
        val files = dir.listFiles()?.toList().orEmpty()
        var total = files.sumOf { it.length() }
        if (total <= budgetBytes) return
        val sorted = files.sortedBy { it.lastModified() }
        for (f in sorted) {
            if (total <= budgetBytes * 8 / 10) break
            val len = f.length()
            if (f.delete()) total -= len
        }
    }
}

private object FluxLottieRendererPool {
    private val counter = AtomicInteger(0)
    val dispatcher: CoroutineDispatcher = Executors.newFixedThreadPool(2) { r ->
        Thread(r, "flux-lottie-${counter.incrementAndGet()}").apply {
            priority = Thread.NORM_PRIORITY - 1
            isDaemon = true
        }
    }.asCoroutineDispatcher()
}

private val FLUX_LOTTIE_FRAME_SLOTS = listOf(1, 2, 3, 4)
const val FLUX_GRID_LOTTIE_FPS = 30f

/**
 * Off-main-thread Lottie player ported from the new Flux design engine:
 * renders vector frames on a dedicated 2-thread pool into a double-buffered Bitmap
 * and caches the first frame on disk so emoji grids never flicker or stall scrolling.
 */
@Composable
fun FluxContentLottie(
    url: String,
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    iterations: Int = Int.MAX_VALUE,
    targetFps: Float = 0f,
    onLoaded: (() -> Unit)? = null,
    onFailed: (() -> Unit)? = null,
    onFinished: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val paused = LocalFluxPauseAnimations.current
    val onLoadedState by rememberUpdatedState(onLoaded)
    val onFailedState by rememberUpdatedState(onFailed)
    val onFinishedState by rememberUpdatedState(onFinished)

    BoxWithConstraints(modifier = modifier) {
        val sizePx = remember(maxWidth, maxHeight, density) {
            val wPx = with(density) { maxWidth.roundToPx() }
            val hPx = with(density) { maxHeight.roundToPx() }
            minOf(wPx, hPx).coerceIn(32, 320)
        }

        var currentFrame by remember(url, sizePx) {
            mutableStateOf<ImageBitmap?>(FluxLottieFrameCache.getMemoryFrame(url, sizePx)?.asImageBitmap())
        }
        var composition by remember(url) { mutableStateOf<LottieComposition?>(null) }

        LaunchedEffect(url, sizePx) {
            if (currentFrame == null) {
                val diskBmp = withContext(Dispatchers.IO) {
                    FluxLottieFrameCache.getDiskFrame(url, sizePx)
                }
                if (diskBmp != null) {
                    currentFrame = diskBmp.asImageBitmap()
                    onLoadedState?.invoke()
                }
            } else {
                onLoadedState?.invoke()
            }
            val loaded = FluxLottieFrameCache.loadComposition(context, url)
            if (loaded == null) {
                if (currentFrame == null) onFailedState?.invoke()
            } else {
                composition = loaded
            }
        }

        val activePlaying = playing && !paused
        val playingState by rememberUpdatedState(activePlaying)

        LaunchedEffect(composition, sizePx, iterations, targetFps) {
            val comp = composition ?: return@LaunchedEffect
            val drawable = LottieDrawable().apply {
                this.composition = comp
                setBounds(0, 0, sizePx, sizePx)
                repeatCount = if (iterations == Int.MAX_VALUE) LottieDrawable.INFINITE else (iterations - 1).coerceAtLeast(0)
            }
            val bitmaps = arrayOf(
                Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888),
                Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            )
            val canvases = arrayOf(Canvas(bitmaps[0]), Canvas(bitmaps[1]))
            var bufferIdx = 0

            suspend fun renderAt(progress: Float): ImageBitmap = withContext(FluxLottieRendererPool.dispatcher) {
                val idx = bufferIdx
                bufferIdx = 1 - bufferIdx
                val bmp = bitmaps[idx]
                bmp.eraseColor(android.graphics.Color.TRANSPARENT)
                drawable.progress = progress.coerceIn(0f, 1f)
                drawable.draw(canvases[idx])
                bmp.asImageBitmap()
            }

            try {
                // Render & cache frame 0 immediately if not cached yet
                val firstFrame = renderAt(0f)
                currentFrame = firstFrame
                onLoadedState?.invoke()
                if (FluxLottieFrameCache.getMemoryFrame(url, sizePx) == null) {
                    FluxLottieFrameCache.putFrame(url, sizePx, bitmaps[1 - bufferIdx])
                }

                val durationNs = (comp.duration.coerceAtLeast(250f) * 1_000_000f).toLong()
                val minFrameGapNs = if (targetFps > 0f) (1_000_000_000L / targetFps).toLong() else 16_000_000L

                var elapsedNs = 0L
                var completedLoops = 0
                var lastTickNs = 0L
                var lastRenderNs = 0L

                while (isActive) {
                    if (!playingState) {
                        lastTickNs = 0L
                        snapshotFlow { playingState }.first { it }
                    }
                    val frameTime = withFrameNanos { it }
                    if (lastTickNs == 0L) {
                        lastTickNs = frameTime
                        lastRenderNs = frameTime
                        continue
                    }
                    val dt = (frameTime - lastTickNs).coerceIn(0L, 100_000_000L)
                    lastTickNs = frameTime
                    elapsedNs += dt

                    if (elapsedNs >= durationNs) {
                        completedLoops += (elapsedNs / durationNs).toInt()
                        if (iterations != Int.MAX_VALUE && completedLoops >= iterations) {
                            currentFrame = renderAt(1f)
                            onFinishedState?.invoke()
                            break
                        }
                        elapsedNs %= durationNs
                    }

                    if (frameTime - lastRenderNs >= minFrameGapNs) {
                        lastRenderNs = frameTime
                        val progress = (elapsedNs.toFloat() / durationNs.toFloat()).coerceIn(0f, 1f)
                        currentFrame = renderAt(progress)
                    }
                }
            } finally {
                // Leave rendered bitmap for Compose until GC cleans up
                drawable.clearComposition()
            }
        }

        val frame = currentFrame
        if (frame != null) {
            ComposeCanvas(modifier = Modifier.fillMaxSize()) {
                val dstW = size.width.toInt().coerceAtLeast(1)
                val dstH = size.height.toInt().coerceAtLeast(1)
                drawImage(
                    image = frame,
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(dstW, dstH)
                )
            }
        } else {
            Box(modifier = Modifier.fillMaxSize())
        }
    }
}
