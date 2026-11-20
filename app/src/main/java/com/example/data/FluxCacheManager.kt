package com.example.data

import android.content.Context
import coil.Coil
import com.flux.shared.max.MaxClientEngine
import java.io.File

data class FluxCacheStats(
    val imageCacheBytes: Long,
    val mediaTempBytes: Long,
    val otherCacheBytes: Long
) {
    val totalBytes: Long get() = imageCacheBytes + mediaTempBytes + otherCacheBytes
}

object FluxCacheManager {
    private const val IMAGE_CACHE_DIR = "image_cache"
    private const val UPLOADS_DIR = "flux_uploads"
    private const val VIDEO_NOTES_DIR = "video_notes"
    private const val VOICE_NOTES_DIR = "voice_notes"
    private const val STORIES_DIR = "flux_stories"

    fun measureCache(context: Context): FluxCacheStats {
        val cacheRoot = context.cacheDir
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

        return FluxCacheStats(
            imageCacheBytes = imageBytes,
            mediaTempBytes = mediaBytes,
            otherCacheBytes = otherBytes
        )
    }

    /**
     * Automatically prunes stale temp upload/media files (> 24h) and enforces maxBytes cap
     * so flux stays lightweight and never bloats device storage.
     */
    fun autoCleanIfNeeded(context: Context, maxBytes: Long = 100L * 1024L * 1024L) {
        val now = System.currentTimeMillis()
        val staleCutoff = now - 24L * 60L * 60L * 1000L

        // Always prune stale temp upload & recording files older than 24h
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
        // Prune loose root cache files older than 6h
        val looseCutoff = now - 6L * 60L * 60L * 1000L
        context.cacheDir.listFiles()?.forEach { f ->
            if (f.isFile && f.lastModified() < looseCutoff) {
                runCatching { f.delete() }
            }
        }

        // If total cache exceeds user cap, trim oldest files until under 70% of cap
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

    fun clearAllCache(context: Context, engine: MaxClientEngine? = null): FluxCacheStats {
        runCatching {
            val loader = Coil.imageLoader(context)
            loader.memoryCache?.clear()
            loader.diskCache?.clear()
        }
        val cacheRoot = context.cacheDir
        cacheRoot.listFiles()?.forEach { entry ->
            if (entry.name == STORIES_DIR) {
                // Keep active (<24h) user stories; only remove expired ones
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
