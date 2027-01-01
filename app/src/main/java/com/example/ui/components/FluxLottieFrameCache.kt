package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.airbnb.lottie.LottieComposition
import com.airbnb.lottie.LottieCompositionFactory
import com.airbnb.lottie.LottieDrawable
import com.airbnb.lottie.LottieTask
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.Closeable
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.Deflater
import java.util.zip.Inflater
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Process-wide Lottie defaults installed once at app start:
 * raises the composition cache from 20 to 200 entries so emoji panels never re-parse JSON
 * and bounds parsing to 2 background-priority threads so UI stays fluid.
 */
object FluxLottieSetup {
    private const val COMPOSITIONS = 200
    private const val PARSERS = 2

    fun install(context: Context) {
        FluxLottieFrameCache.install(context)
        LottieCompositionFactory.setMaxCacheSize(COMPOSITIONS)
        LottieTask.EXECUTOR = Executors.newFixedThreadPool(PARSERS) { task ->
            Thread({
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
                task.run()
            }, "flux-lottie-parse").apply { isDaemon = true }
        }
    }
}

/**
 * Rendered frames of looping animations kept on disk as raw deflated ARGB frames:
 * the first loop renders vector layers and records each frame; every subsequent loop
 * (in this session or the next) inflates pre-rendered frames directly from disk.
 */
object FluxLottieFrameCache {
    const val DIRECTORY = "lottie_frames"
    private const val MAGIC = 0x4b4c4631
    private const val FOOTER = 4 * 4 + 8
    private const val PART = ".part"

    @Volatile
    private var directory: File? = null

    fun install(context: Context) {
        directory = File(context.cacheDir, DIRECTORY)
    }

    fun fileFor(key: String, width: Int, height: Int, fps: Int): File? {
        val dir = directory ?: return null
        val digest = MessageDigest.getInstance("SHA-1").digest("$key|$width|$height|$fps".toByteArray())
        return File(dir, digest.joinToString("") { "%02x".format(it) } + ".frames")
    }

    fun open(file: File, width: Int, height: Int, count: Int): Reader? {
        if (!file.isFile) return null
        val reader = runCatching { Reader(file) }.getOrNull()
        if (reader == null || reader.width != width || reader.height != height || reader.count != count) {
            reader?.close()
            file.delete()
            return null
        }
        file.setLastModified(System.currentTimeMillis())
        return reader
    }

    fun writer(file: File, width: Int, height: Int): Writer? = runCatching {
        file.parentFile?.mkdirs()
        Writer(file, width, height)
    }.getOrNull()

    class Reader(file: File) : Closeable {
        private val input = RandomAccessFile(file, "r")
        val width: Int
        val height: Int
        val count: Int
        private val offsets: LongArray
        private val inflater = Inflater(true)
        private var compressed = ByteArray(0)
        private val pixels: ByteBuffer

        init {
            val length = input.length()
            check(length > FOOTER)
            input.seek(length - FOOTER)
            width = input.readInt()
            height = input.readInt()
            count = input.readInt()
            val table = input.readLong()
            check(input.readInt() == MAGIC && count > 0 && width > 0 && height > 0)
            input.seek(table)
            offsets = LongArray(count + 1) { input.readLong() }
            pixels = ByteBuffer.allocate(width * height * 4)
        }

        fun read(index: Int, bitmap: Bitmap): Boolean = runCatching {
            val start = offsets[index]
            val size = (offsets[index + 1] - start).toInt()
            if (compressed.size < size) compressed = ByteArray(size)
            input.seek(start)
            input.readFully(compressed, 0, size)
            inflater.reset()
            inflater.setInput(compressed, 0, size)
            pixels.clear()
            val array = pixels.array()
            var produced = 0
            while (produced < array.size && !inflater.finished()) {
                val n = inflater.inflate(array, produced, array.size - produced)
                if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
                produced += n
            }
            check(produced == array.size)
            pixels.position(0)
            bitmap.copyPixelsFromBuffer(pixels)
            true
        }.getOrDefault(false)

        override fun close() {
            inflater.end()
            runCatching { input.close() }
        }
    }

    class Writer(private val target: File, private val width: Int, private val height: Int) {
        private val part = File(target.parentFile, target.name + PART + System.nanoTime())
        private val output = DataOutputStream(FileOutputStream(part).buffered())
        private val deflater = Deflater(Deflater.BEST_SPEED, true)
        private val pixels = ByteBuffer.allocate(width * height * 4)
        private var chunk = ByteArray(width * height * 4 + 64)
        private val offsets = ArrayList<Long>()
        private var written = 0L

        fun append(bitmap: Bitmap) {
            pixels.clear()
            bitmap.copyPixelsToBuffer(pixels)
            deflater.reset()
            deflater.setInput(pixels.array(), 0, pixels.position())
            deflater.finish()
            offsets += written
            while (!deflater.finished()) {
                val n = deflater.deflate(chunk)
                output.write(chunk, 0, n)
                written += n
            }
        }

        fun finish(): Boolean = runCatching {
            val table = written
            offsets.forEach(output::writeLong)
            output.writeLong(written)
            output.writeInt(width)
            output.writeInt(height)
            output.writeInt(offsets.size)
            output.writeLong(table)
            output.writeInt(MAGIC)
            output.close()
            deflater.end()
            check(part.renameTo(target))
            true
        }.getOrElse {
            abort()
            false
        }

        fun abort() {
            runCatching { output.close() }
            deflater.end()
            part.delete()
        }
    }
}

/**
 * Holds every content animation on its current frame while a list/grid scrolls or flings,
 * resuming cleanly from where it stopped.
 */
object FluxAnimationPause {
    private val holds = MutableStateFlow(0)

    val paused: Boolean get() = holds.value > 0

    fun hold() = holds.update { it + 1 }

    fun release() = holds.update { (it - 1).coerceAtLeast(0) }

    suspend fun awaitResumed() {
        holds.first { it <= 0 }
    }
}

/** Pauses all content Lottie animations for as long as [moving] evaluates to true. */
@Composable
fun FluxPauseAnimationsWhile(moving: () -> Boolean) {
    val current by rememberUpdatedState(moving)
    LaunchedEffect(Unit) {
        var held = false
        try {
            snapshotFlow { current() }.collect { now ->
                if (now != held) {
                    if (now) FluxAnimationPause.hold() else FluxAnimationPause.release()
                    held = now
                }
            }
        } finally {
            if (held) FluxAnimationPause.release()
        }
    }
}

val LocalFluxPauseAnimations = compositionLocalOf { false }

@Composable
fun FluxPauseAnimationsWhile(
    paused: Boolean,
    content: @Composable () -> Unit
) {
    FluxPauseAnimationsWhile { paused }
    val parent = LocalFluxPauseAnimations.current
    CompositionLocalProvider(LocalFluxPauseAnimations provides (parent || paused)) {
        content()
    }
}

const val FLUX_GRID_FPS = 30
const val FLUX_GRID_LOTTIE_FPS = 30f
private const val MAX_RENDER_DENSITY = 2f

/**
 * Shared 3-buffered off-main-thread Lottie renderer:
 * - Renders frames on 2 background-priority threads at up to [maxFps] and 2x render density.
 * - Shares one renderer track across identical looping animations (e.g., Recents + All grid).
 * - Automatically pauses on lifecycle STOP and during active scroll via [FluxAnimationPause].
 * - Caches rendered loop frames to disk via [FluxLottieFrameCache].
 */
@Composable
fun FluxContentLottie(
    composition: LottieComposition?,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = true,
    iterations: Int = LottieConstants.IterateForever,
    maxFps: Int = 60,
    cacheKey: String? = null,
    onFinished: (() -> Unit)? = null
) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    val loop = iterations == LottieConstants.IterateForever
    val scale = min(1f, MAX_RENDER_DENSITY / LocalDensity.current.density)
    val handle = remember(composition, size, scale, isPlaying, loop, maxFps, cacheKey) {
        if (composition == null || size.width <= 0 || size.height <= 0) {
            null
        } else {
            val rendered = IntSize(
                (size.width * scale).roundToInt().coerceAtLeast(1),
                (size.height * scale).roundToInt().coerceAtLeast(1)
            )
            TrackHandle(LottieTracks.lookup(TrackKey(composition, rendered, isPlaying, loop, maxFps, cacheKey)))
        }
    }
    val track = handle?.track
    if (track != null) {
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(track) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                track.resume()
                try {
                    awaitCancellation()
                } finally {
                    track.pause()
                }
            }
        }
        if (onFinished != null && !loop) {
            val finished by rememberUpdatedState(onFinished)
            LaunchedEffect(track) {
                snapshotFlow { track.finished }.first { it }
                finished()
            }
        }
    }
    Spacer(
        modifier
            .onSizeChanged { size = it }
            .graphicsLayer()
            .drawBehind {
                val current = track ?: return@drawBehind
                current.frame.intValue
                val bitmap = current.front ?: return@drawBehind
                drawImage(
                    bitmap.asImageBitmap(),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(this.size.width.toInt(), this.size.height.toInt())
                )
            }
    )
}

/**
 * Convenience URL wrapper backed by Lottie's native [rememberLottieComposition] + [FluxContentLottie].
 */
@Composable
fun FluxContentLottie(
    url: String,
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    iterations: Int = LottieConstants.IterateForever,
    targetFps: Float = 60f,
    onLoaded: (() -> Unit)? = null,
    onFailed: (() -> Unit)? = null,
    onFinished: (() -> Unit)? = null
) {
    val result = rememberLottieComposition(LottieCompositionSpec.Url(url))
    val onLoadedState by rememberUpdatedState(onLoaded)
    val onFailedState by rememberUpdatedState(onFailed)
    LaunchedEffect(result.value, result.error) {
        if (result.value != null) onLoadedState?.invoke()
        else if (result.error != null) onFailedState?.invoke()
    }
    FluxContentLottie(
        composition = result.value,
        modifier = modifier,
        isPlaying = playing,
        iterations = iterations,
        maxFps = if (targetFps > 0f) targetFps.roundToInt() else 60,
        cacheKey = url,
        onFinished = onFinished
    )
}

private data class TrackKey(
    val composition: LottieComposition,
    val size: IntSize,
    val playing: Boolean,
    val loop: Boolean,
    val maxFps: Int,
    val cacheKey: String?
)

private class TrackHandle(val track: LottieTrack) : RememberObserver {
    override fun onRemembered() = LottieTracks.retain(track)
    override fun onForgotten() = LottieTracks.release(track)
    override fun onAbandoned() = LottieTracks.dropIfUnused(track)
}

private object LottieTracks {
    private val threads = ThreadFactory { task ->
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            task.run()
        }, "flux-lottie-render").apply { isDaemon = true }
    }
    private val exceptionHandler = CoroutineExceptionHandler { _, _ -> }
    val scope = CoroutineScope(
        SupervisorJob() + Executors.newFixedThreadPool(RENDER_THREADS, threads).asCoroutineDispatcher() + exceptionHandler
    )
    private val main = Handler(Looper.getMainLooper())
    private val shared = HashMap<TrackKey, LottieTrack>()
    private val ready = ConcurrentLinkedQueue<LottieTrack>()
    private val scheduled = AtomicBoolean(false)
    private val flipAll = Runnable {
        scheduled.set(false)
        while (true) {
            val track = ready.poll() ?: break
            track.flip()
        }
    }

    fun lookup(key: TrackKey): LottieTrack =
        if (key.loop) shared.getOrPut(key) { LottieTrack(key) } else LottieTrack(key)

    fun retain(track: LottieTrack) {
        track.references++
    }

    fun release(track: LottieTrack) {
        track.references--
        dropIfUnused(track)
    }

    fun dropIfUnused(track: LottieTrack) {
        if (track.references > 0) return
        track.stop()
        if (shared[track.key] === track) shared.remove(track.key)
    }

    fun publish(track: LottieTrack) {
        ready.add(track)
        if (scheduled.compareAndSet(false, true)) main.post(flipAll)
    }

    fun post(action: () -> Unit) {
        main.post(action)
    }

    private const val RENDER_THREADS = 2
}

private class LottieTrack(val key: TrackKey) {
    var references = 0
    val frame = mutableIntStateOf(0)
    var finished by mutableStateOf(false)
        private set
    var front: Bitmap? = null
        private set

    private val size = key.size
    private val durationMs = key.composition.duration.coerceAtLeast(1f)
    private val frameMs = 1000f / key.composition.frameRate.coerceIn(1f, key.maxFps.toFloat())
    private val lock = Any()
    private val spares = ArrayDeque<Bitmap>()
    private var pending: Bitmap? = null
    private var retiring: Bitmap? = null
    private var allocated = 0
    private val spareReady = Channel<Unit>(Channel.CONFLATED)
    private var startedAt = SystemClock.uptimeMillis()
    private var shown = false
    private var drawable: LottieDrawable? = null
    private var running = 0
    private var job: Job? = null
    @Volatile
    private var stopped = false

    fun resume() {
        running++
        if (running == 1 && !finished && !stopped) job = LottieTracks.scope.launch { render() }
    }

    fun pause() {
        running--
        if (running == 0) {
            job?.cancel()
            job = null
        }
    }

    fun stop() {
        stopped = true
        job?.cancel()
        job = null
    }

    private suspend fun render() {
        val count = (durationMs / frameMs).roundToInt().coerceAtLeast(1)
        val fps = (1000f / frameMs).roundToInt()
        val file = key.cacheKey?.takeIf { key.loop && key.playing }
            ?.let { FluxLottieFrameCache.fileFor(it, size.width, size.height, fps) }
        var reader = file?.let { FluxLottieFrameCache.open(it, size.width, size.height, count) }
        var writer = if (reader == null && file != null) FluxLottieFrameCache.writer(file, size.width, size.height) else null
        var recorded = 0
        val canvas = Canvas()
        try {
            while (currentCoroutineContext().isActive && !stopped) {
                val bitmap = takeSpare()
                if (bitmap == null) {
                    spareReady.receive()
                    continue
                }
                if (shown && FluxAnimationPause.paused) {
                    val stoppedAt = SystemClock.uptimeMillis()
                    synchronized(lock) { spares.addFirst(bitmap) }
                    FluxAnimationPause.awaitResumed()
                    startedAt += SystemClock.uptimeMillis() - stoppedAt
                    continue
                }
                shown = true
                val began = SystemClock.uptimeMillis()
                val elapsed = (began - startedAt).toFloat()
                val cached = reader
                val recording = writer
                when {
                    cached != null -> {
                        if (!cached.read(((elapsed / frameMs).toInt()) % count, bitmap)) {
                            cached.close()
                            reader = null
                            file?.delete()
                            draw(bitmap, canvas, (elapsed % durationMs) / durationMs)
                        }
                    }
                    recording != null -> {
                        draw(bitmap, canvas, recorded.toFloat() / count)
                        if (runCatching { recording.append(bitmap) }.isFailure) {
                            recording.abort()
                            writer = null
                            startedAt = SystemClock.uptimeMillis() - (recorded * frameMs).toLong()
                        } else {
                            recorded++
                            if (recorded == count) {
                                writer = null
                                if (recording.finish() && file != null) {
                                    reader = FluxLottieFrameCache.open(file, size.width, size.height, count)
                                }
                                startedAt = SystemClock.uptimeMillis()
                            }
                        }
                    }
                    else -> draw(
                        bitmap,
                        canvas,
                        when {
                            !key.playing -> 0f
                            key.loop -> (elapsed % durationMs) / durationMs
                            else -> (elapsed / durationMs).coerceAtMost(1f)
                        }
                    )
                }
                synchronized(lock) {
                    pending?.let(spares::addLast)
                    pending = bitmap
                }
                LottieTracks.publish(this)
                if (!key.playing || (!key.loop && elapsed >= durationMs)) {
                    LottieTracks.post { finished = true }
                    return
                }
                delay((frameMs - (SystemClock.uptimeMillis() - began)).toLong().coerceAtLeast(1L))
            }
        } finally {
            writer?.abort()
            reader?.close()
        }
    }

    private fun draw(bitmap: Bitmap, canvas: Canvas, progress: Float) {
        val lottie = drawable ?: LottieDrawable().apply {
            setComposition(key.composition)
            setBounds(0, 0, size.width, size.height)
        }.also { drawable = it }
        bitmap.eraseColor(0)
        canvas.setBitmap(bitmap)
        lottie.progress = progress
        lottie.draw(canvas)
        canvas.setBitmap(null)
    }

    private fun takeSpare(): Bitmap? = synchronized(lock) {
        spares.removeFirstOrNull() ?: if (allocated < BUFFERS) {
            allocated++
            Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
        } else {
            null
        }
    }

    fun flip() {
        if (stopped) return
        synchronized(lock) {
            val next = pending ?: return
            pending = null
            retiring?.let(spares::addLast)
            retiring = front
            front = next
        }
        frame.intValue++
        spareReady.trySend(Unit)
    }

    private companion object {
        const val BUFFERS = 3
    }
}
