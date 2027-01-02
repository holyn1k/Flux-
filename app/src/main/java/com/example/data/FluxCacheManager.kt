package com.example.data

import android.content.Context
import coil.Coil
import com.flux.shared.max.MaxClientEngine
import java.io.File

enum class FluxCacheCategory(val label: String) {
    PHOTOS("Фото и аватары"),
    VIDEOS("Видео и кружки"),
    AUDIO("Голосовые и аудио"),
    FILES("Файлы и загрузки"),
    STORIES_ARCHIVE("Архив историй (Публикации)"),
    STICKERS_OTHER("Стикеры и прочее")
}

data class FluxCacheStats(
    val imageCacheBytes: Long,
    val mediaTempBytes: Long,
    val otherCacheBytes: Long,
    val photosBytes: Long = imageCacheBytes,
    val videosBytes: Long = 0L,
    val audioBytes: Long = 0L,
    val filesBytes: Long = mediaTempBytes,
    val storiesArchiveBytes: Long = 0L,
    val stickersOtherBytes: Long = otherCacheBytes,
    val photosCount: Int = 0,
    val videosCount: Int = 0,
    val audioCount: Int = 0,
    val filesCount: Int = 0,
    val storiesArchiveCount: Int = 0,
    val stickersOtherCount: Int = 0
) {
    val totalBytes: Long
        get() = (photosBytes + videosBytes + audioBytes + filesBytes + storiesArchiveBytes + stickersOtherBytes)
            .coerceAtLeast(imageCacheBytes + mediaTempBytes + otherCacheBytes + storiesArchiveBytes)

    fun bytesFor(category: FluxCacheCategory): Long = when (category) {
        FluxCacheCategory.PHOTOS -> photosBytes
        FluxCacheCategory.VIDEOS -> videosBytes
        FluxCacheCategory.AUDIO -> audioBytes
        FluxCacheCategory.FILES -> filesBytes
        FluxCacheCategory.STORIES_ARCHIVE -> storiesArchiveBytes
        FluxCacheCategory.STICKERS_OTHER -> stickersOtherBytes
    }

    fun countFor(category: FluxCacheCategory): Int = when (category) {
        FluxCacheCategory.PHOTOS -> photosCount
        FluxCacheCategory.VIDEOS -> videosCount
        FluxCacheCategory.AUDIO -> audioCount
        FluxCacheCategory.FILES -> filesCount
        FluxCacheCategory.STORIES_ARCHIVE -> storiesArchiveCount
        FluxCacheCategory.STICKERS_OTHER -> stickersOtherCount
    }
}

object FluxCacheManager {
    private const val IMAGE_CACHE_DIR = "image_cache"
    private const val UPLOADS_DIR = "flux_uploads"
    private const val VIDEO_NOTES_DIR = "video_notes"
    private const val VOICE_NOTES_DIR = "voice_notes"
    private const val STORIES_DIR = "flux_stories"
    private const val LOTTIE_DIR = "lottie_stickers"

    private val photoExts = setOf("jpg", "jpeg", "png", "webp", "heic", "gif", "bmp")
    private val videoExts = setOf("mp4", "mov", "mkv", "webm", "3gp", "m4v")
    private val audioExts = setOf("mp3", "m4a", "ogg", "opus", "wav", "aac", "amr", "flac")
    private val stickerExts = setOf("tgs", "json", "lottie")

    private fun classifyFile(file: File, cacheRoot: File): FluxCacheCategory {
        val rel = runCatching { file.relativeTo(cacheRoot).path }.getOrDefault(file.name)
        val top = rel.substringBefore(File.separatorChar)
        val ext = file.extension.lowercase()
        return when {
            top == IMAGE_CACHE_DIR -> FluxCacheCategory.PHOTOS
            top == VIDEO_NOTES_DIR -> FluxCacheCategory.VIDEOS
            top == VOICE_NOTES_DIR -> FluxCacheCategory.AUDIO
            top == LOTTIE_DIR -> FluxCacheCategory.STICKERS_OTHER
            ext in photoExts -> FluxCacheCategory.PHOTOS
            ext in videoExts -> FluxCacheCategory.VIDEOS
            ext in audioExts -> FluxCacheCategory.AUDIO
            ext in stickerExts -> FluxCacheCategory.STICKERS_OTHER
            top == UPLOADS_DIR || rel == file.name -> FluxCacheCategory.FILES
            else -> FluxCacheCategory.STICKERS_OTHER
        }
    }

    fun measureCache(context: Context): FluxCacheStats {
        val cacheRoot = context.cacheDir
        val allFiles = collectFilesRecursive(cacheRoot)
            .filter { !it.absolutePath.contains("${File.separator}$STORIES_DIR${File.separator}") }

        var photosBytes = 0L
        var videosBytes = 0L
        var audioBytes = 0L
        var filesBytes = 0L
        var stickersOtherBytes = 0L
        var photosCount = 0
        var videosCount = 0
        var audioCount = 0
        var filesCount = 0
        var stickersOtherCount = 0

        for (f in allFiles) {
            val len = f.length()
            when (classifyFile(f, cacheRoot)) {
                FluxCacheCategory.PHOTOS -> {
                    photosBytes += len
                    photosCount++
                }
                FluxCacheCategory.VIDEOS -> {
                    videosBytes += len
                    videosCount++
                }
                FluxCacheCategory.AUDIO -> {
                    audioBytes += len
                    audioCount++
                }
                FluxCacheCategory.FILES -> {
                    filesBytes += len
                    filesCount++
                }
                FluxCacheCategory.STORIES_ARCHIVE -> Unit
                FluxCacheCategory.STICKERS_OTHER -> {
                    stickersOtherBytes += len
                    stickersOtherCount++
                }
            }
        }

        val imageDir = File(cacheRoot, IMAGE_CACHE_DIR)
        val imageBytes = dirSize(imageDir)
        val mediaDirs = listOf(
            File(cacheRoot, UPLOADS_DIR),
            File(cacheRoot, VIDEO_NOTES_DIR),
            File(cacheRoot, VOICE_NOTES_DIR)
        )
        val mediaBytes = mediaDirs.sumOf { dirSize(it) } +
            (cacheRoot.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L)

        val knownNames = setOf(IMAGE_CACHE_DIR, UPLOADS_DIR, VIDEO_NOTES_DIR, VOICE_NOTES_DIR, STORIES_DIR)
        val otherBytes = cacheRoot.listFiles()
            ?.filter { it.isDirectory && it.name !in knownNames }
            ?.sumOf { dirSize(it) }
            ?: 0L

        val (storiesArchiveBytes, storiesArchiveCount) = FluxStoryArchiveManager.measureArchive(context)

        return FluxCacheStats(
            imageCacheBytes = imageBytes,
            mediaTempBytes = mediaBytes,
            otherCacheBytes = otherBytes,
            photosBytes = photosBytes,
            videosBytes = videosBytes,
            audioBytes = audioBytes,
            filesBytes = filesBytes,
            storiesArchiveBytes = storiesArchiveBytes,
            stickersOtherBytes = stickersOtherBytes,
            photosCount = photosCount,
            videosCount = videosCount,
            audioCount = audioCount,
            filesCount = filesCount,
            storiesArchiveCount = storiesArchiveCount,
            stickersOtherCount = stickersOtherCount
        )
    }

    /**
     * Automatically prunes stale temp upload/media files (> 24h) and enforces maxBytes cap
     * so flux stays lightweight and never bloats device storage.
     */
    fun autoCleanIfNeeded(context: Context, maxBytes: Long = 100L * 1024L * 1024L) {
        val now = System.currentTimeMillis()
        val staleCutoff = now - 24L * 60L * 60L * 1000L

        listOf(UPLOADS_DIR, VIDEO_NOTES_DIR, VOICE_NOTES_DIR, STORIES_DIR).forEach { name ->
            val dir = File(context.cacheDir, name)
            if (dir.exists()) {
                dir.listFiles()?.forEach { file ->
                    if (file.isFile && file.lastModified() < staleCutoff) {
                        runCatching { file.delete() }
                    }
                }
            }
        }
        val looseCutoff = now - 6L * 60L * 60L * 1000L
        context.cacheDir.listFiles()?.forEach { f ->
            if (f.isFile && f.lastModified() < looseCutoff) {
                runCatching { f.delete() }
            }
        }

        val stats = measureCache(context)
        if (stats.totalBytes > maxBytes) {
            val targetBytes = (maxBytes * 7) / 10
            var remaining = stats.totalBytes
            val allFiles = collectFilesRecursive(context.cacheDir)
                .filter { !it.absolutePath.contains(STORIES_DIR) }
                .sortedBy { it.lastModified() }
            for (file in allFiles) {
                if (remaining <= targetBytes) break
                val size = file.length()
                if (runCatching { file.delete() }.getOrDefault(false)) {
                    remaining = (remaining - size).coerceAtLeast(0L)
                }
            }
        }
    }

    fun clearCacheCategories(
        context: Context,
        categories: Set<FluxCacheCategory>,
        engine: MaxClientEngine? = null
    ): FluxCacheStats {
        if (categories.isEmpty()) return measureCache(context)
        if (categories.containsAll(FluxCacheCategory.entries)) {
            return clearAllCache(context, engine)
        }
        val cacheRoot = context.cacheDir
        if (FluxCacheCategory.PHOTOS in categories) {
            runCatching {
                val loader = Coil.imageLoader(context)
                loader.memoryCache?.clear()
                loader.diskCache?.clear()
            }
        }
        val allFiles = collectFilesRecursive(cacheRoot)
            .filter { !it.absolutePath.contains("${File.separator}$STORIES_DIR${File.separator}") }
        for (file in allFiles) {
            if (classifyFile(file, cacheRoot) in categories) {
                runCatching { file.delete() }
            }
        }
        if (FluxCacheCategory.STORIES_ARCHIVE in categories) {
            FluxStoryArchiveManager.clearArchive(context)
        }
        if (FluxCacheCategory.STICKERS_OTHER in categories) {
            runCatching { File(cacheRoot, LOTTIE_DIR).deleteRecursively() }
            engine?.trimMemoryCaches()
        }
        return measureCache(context)
    }

    fun clearAllCache(context: Context, engine: MaxClientEngine? = null): FluxCacheStats {
        runCatching {
            val loader = Coil.imageLoader(context)
            loader.memoryCache?.clear()
            loader.diskCache?.clear()
        }
        FluxStoryArchiveManager.clearArchive(context)
        val cacheRoot = context.cacheDir
        cacheRoot.listFiles()?.forEach { entry ->
            if (entry.name == STORIES_DIR) {
                val cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
                entry.listFiles()?.filter { it.lastModified() < cutoff }?.forEach {
                    runCatching { it.delete() }
                }
            } else {
                runCatching { entry.deleteRecursively() }
            }
        }
        engine?.trimMemoryCaches()
        return measureCache(context)
    }

    fun deleteTempFileQuietly(file: File?) {
        if (file == null) return
        runCatching {
            if (file.exists()) file.delete()
        }
    }

    fun persistStoryCopy(context: Context, sourceFile: File): File? = runCatching {
        val dir = File(context.cacheDir, STORIES_DIR).apply { mkdirs() }
        val ext = sourceFile.extension.ifBlank { "bin" }
        val dest = File(dir, "story_${System.currentTimeMillis()}.$ext")
        sourceFile.copyTo(dest, overwrite = true)
        dest
    }.getOrNull()

    private fun dirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return dir.listFiles()?.sumOf { dirSize(it) } ?: 0L
    }

    private fun collectFilesRecursive(root: File): List<File> {
        if (!root.exists()) return emptyList()
        val out = mutableListOf<File>()
        fun walk(f: File) {
            if (f.isFile) out.add(f)
            else f.listFiles()?.forEach { walk(it) }
        }
        walk(root)
        return out
    }
}
