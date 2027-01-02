package com.example.data

import android.content.Context
import com.flux.shared.max.MaxStory
import com.flux.shared.max.platformMaxOkHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File

@Serializable
data class ArchivedStoryRecord(
    val storyId: Long,
    val authorId: Long,
    val chatId: Long,
    val authorName: String,
    val authorAvatarUrl: String? = null,
    val localFilePath: String,
    val mediaUrl: String? = null,
    val isVideo: Boolean = false,
    val caption: String = "",
    val createdAtSec: Long = 0L,
    val expiresAtSec: Long = 0L,
    val archivedAtMs: Long = 0L,
    val fileSizeBytes: Long = 0L
) {
    fun toStoryStatusUi(): StoryStatusUi = StoryStatusUi(
        storyId = storyId,
        senderChatId = if (chatId != 0L) chatId else authorId,
        authorId = authorId,
        senderName = authorName,
        senderAvatarPath = authorAvatarUrl,
        caption = caption,
        date = createdAtSec.toInt(),
        isViewed = true,
        isPublishedToServer = true,
        viewsCount = 0,
        reactionsCount = 0,
        myReaction = "",
        content = if (isVideo) {
            StoryContentUi.Video(
                fileId = storyId.toInt(),
                localPath = localFilePath.takeIf { File(it).exists() } ?: mediaUrl,
                durationSec = 15
            )
        } else {
            StoryContentUi.Photo(
                fileId = storyId.toInt(),
                localPath = localFilePath.takeIf { File(it).exists() } ?: mediaUrl
            )
        }
    )
}

@Serializable
private data class PendingTrackedStory(
    val storyId: Long,
    val authorId: Long,
    val chatId: Long,
    val authorName: String,
    val authorAvatarUrl: String? = null,
    val mediaUrl: String? = null,
    val localPath: String? = null,
    val isVideo: Boolean = false,
    val caption: String = "",
    val createdAtSec: Long = 0L,
    val expiresAtSec: Long = 0L,
    val firstSeenMs: Long = 0L
)

/**
 * Local-only story archive ("Публикации") manager.
 * Stores all archived stories strictly on-device inside filesDir/flux_story_archive
 * (no Firebase or external cloud server).
 *
 * Archiving rule: tracks active stories lightly in metadata while enabled, and downloads
 * the media file locally when <= 5 minutes remain before the story expires (e.g. 23h 55m
 * for standard 24h stories), or immediately if a previously seen story disappears early.
 */
object FluxStoryArchiveManager {
    const val ARCHIVE_DIR_NAME = "flux_story_archive"
    private const val INDEX_FILE_NAME = "index.json"
    private const val PENDING_FILE_NAME = "pending.json"
    private const val DEFAULT_STORY_TTL_SEC = 24L * 60L * 60L
    private const val ARCHIVE_LEAD_WINDOW_MS = 5L * 60L * 1000L // 5 minutes before expiration
    private const val STALE_PENDING_DROP_MS = 36L * 60L * 60L * 1000L

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val mutex = Mutex()

    @Volatile
    private var initialized = false

    private val _archivedStories = MutableStateFlow<List<ArchivedStoryRecord>>(emptyList())
    val archivedStories: StateFlow<List<ArchivedStoryRecord>> = _archivedStories.asStateFlow()

    fun archiveDir(context: Context): File =
        File(context.applicationContext.filesDir, ARCHIVE_DIR_NAME)

    fun ensureLoaded(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val records = readIndexSync(context)
            _archivedStories.value = records
            initialized = true
        }
    }

    fun archivedForUser(context: Context, userId: Long, chatId: Long = 0L): List<ArchivedStoryRecord> {
        ensureLoaded(context)
        val targets = buildSet {
            if (userId != 0L) add(userId)
            if (chatId != 0L) add(chatId)
        }
        if (targets.isEmpty()) return emptyList()
        return _archivedStories.value
            .filter { rec ->
                (rec.authorId in targets || rec.chatId in targets) &&
                    File(rec.localFilePath).exists()
            }
            .sortedByDescending { it.createdAtSec.takeIf { ts -> ts > 0L } ?: (it.archivedAtMs / 1000L) }
    }

    fun measureArchive(context: Context): Pair<Long, Int> {
        val dir = archiveDir(context)
        if (!dir.exists()) return 0L to 0
        var totalBytes = 0L
        var mediaCount = 0
        dir.listFiles()?.forEach { f ->
            if (f.isFile) {
                totalBytes += f.length()
                if (f.name != INDEX_FILE_NAME && f.name != PENDING_FILE_NAME) {
                    mediaCount++
                }
            }
        }
        return totalBytes to mediaCount
    }

    fun clearArchive(context: Context) {
        val dir = archiveDir(context)
        runCatching { dir.deleteRecursively() }
        _archivedStories.value = emptyList()
    }

    fun deleteArchivedStory(context: Context, storyId: Long) {
        ensureLoaded(context)
        val current = _archivedStories.value
        val target = current.firstOrNull { it.storyId == storyId } ?: return
        runCatching { File(target.localFilePath).delete() }
        val updated = current.filterNot { it.storyId == storyId }
        _archivedStories.value = updated
        writeIndexSync(context, updated)
    }

    /**
     * Tracks active stories and locally downloads + archives any story that has
     * <= 5 minutes left before expiration (or disappeared from the active feed early).
     */
    suspend fun processStories(
        context: Context,
        activeStories: List<MaxStory>,
        enabled: Boolean,
        extraLeadWindowMs: Long = 0L
    ) {
        ensureLoaded(context)
        if (!enabled) return
        val appCtx = context.applicationContext
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val nowMs = System.currentTimeMillis()
                val dir = archiveDir(appCtx).apply { mkdirs() }
                val existingArchived = readIndexSync(appCtx)
                    .filter { File(it.localFilePath).exists() }
                    .toMutableList()
                val archivedIds = existingArchived.map { it.storyId }.toHashSet()

                val pendingMap = readPendingSync(appCtx)
                    .associateBy { it.storyId }
                    .toMutableMap()

                val activeIds = HashSet<Long>(activeStories.size)
                for (s in activeStories) {
                    if (s.id == 0L) continue
                    activeIds.add(s.id)
                    if (s.id in archivedIds) {
                        pendingMap.remove(s.id)
                        continue
                    }
                    val createdSec = s.createdAtSec.takeIf { it > 0L } ?: (nowMs / 1000L)
                    val expiresSec = s.expiresAtSec.takeIf { it > createdSec } ?: (createdSec + DEFAULT_STORY_TTL_SEC)
                    val prev = pendingMap[s.id]
                    pendingMap[s.id] = PendingTrackedStory(
                        storyId = s.id,
                        authorId = s.authorId.takeIf { it != 0L } ?: s.chatId,
                        chatId = s.chatId.takeIf { it != 0L } ?: s.authorId,
                        authorName = s.authorName.ifBlank { prev?.authorName ?: "Пользователь" },
                        authorAvatarUrl = s.authorAvatarUrl ?: prev?.authorAvatarUrl,
                        mediaUrl = s.mediaUrl?.takeIf { it.isNotBlank() } ?: prev?.mediaUrl,
                        localPath = s.localPath?.takeIf { it.isNotBlank() } ?: prev?.localPath,
                        isVideo = s.isVideo,
                        caption = s.caption.ifBlank { prev?.caption.orEmpty() },
                        createdAtSec = createdSec,
                        expiresAtSec = expiresSec,
                        firstSeenMs = prev?.firstSeenMs ?: nowMs
                    )
                }

                val leadWindowMs = ARCHIVE_LEAD_WINDOW_MS + extraLeadWindowMs.coerceAtLeast(0L)
                var archivedChanged = false
                val toRemoveFromPending = mutableListOf<Long>()

                for ((storyId, candidate) in pendingMap.entries) {
                    if (storyId in archivedIds) {
                        toRemoveFromPending.add(storyId)
                        continue
                    }
                    val expiresAtMs = if (candidate.expiresAtSec > 0L) {
                        candidate.expiresAtSec * 1000L
                    } else if (candidate.createdAtSec > 0L) {
                        (candidate.createdAtSec + DEFAULT_STORY_TTL_SEC) * 1000L
                    } else {
                        candidate.firstSeenMs + DEFAULT_STORY_TTL_SEC * 1000L
                    }
                    val remainingMs = expiresAtMs - nowMs
                    val disappearedEarly = activeStories.isNotEmpty() && storyId !in activeIds
                    val dueForArchive = remainingMs <= leadWindowMs || disappearedEarly

                    if (!dueForArchive) continue

                    val savedFile = downloadOrCopyStoryMedia(dir, candidate)
                    if (savedFile != null && savedFile.exists() && savedFile.length() > 128L) {
                        val record = ArchivedStoryRecord(
                            storyId = candidate.storyId,
                            authorId = candidate.authorId,
                            chatId = candidate.chatId,
                            authorName = candidate.authorName,
                            authorAvatarUrl = candidate.authorAvatarUrl,
                            localFilePath = savedFile.absolutePath,
                            mediaUrl = candidate.mediaUrl,
                            isVideo = candidate.isVideo,
                            caption = candidate.caption,
                            createdAtSec = candidate.createdAtSec,
                            expiresAtSec = candidate.expiresAtSec,
                            archivedAtMs = nowMs,
                            fileSizeBytes = savedFile.length()
                        )
                        existingArchived.add(0, record)
                        archivedIds.add(storyId)
                        toRemoveFromPending.add(storyId)
                        archivedChanged = true
                    } else if (nowMs - expiresAtMs > STALE_PENDING_DROP_MS) {
                        toRemoveFromPending.add(storyId)
                    }
                }

                toRemoveFromPending.forEach { pendingMap.remove(it) }
                writePendingSync(appCtx, pendingMap.values.toList())
                if (archivedChanged || existingArchived.size != _archivedStories.value.size) {
                    val sorted = existingArchived
                        .distinctBy { it.storyId }
                        .sortedByDescending { it.createdAtSec.takeIf { ts -> ts > 0L } ?: (it.archivedAtMs / 1000L) }
                    writeIndexSync(appCtx, sorted)
                    _archivedStories.value = sorted
                }
            }
        }
    }

    private fun downloadOrCopyStoryMedia(dir: File, story: PendingTrackedStory): File? {
        val ext = if (story.isVideo) "mp4" else "jpg"
        val dest = File(dir, "story_${story.storyId}.$ext")
        if (dest.exists() && dest.length() > 128L) return dest

        // 1. Copy local file if already present on disk
        val lp = story.localPath
        if (!lp.isNullOrBlank()) {
            val src = File(lp)
            if (src.exists() && src.length() > 128L) {
                val copied = runCatching {
                    src.copyTo(dest, overwrite = true)
                    dest
                }.getOrNull()
                if (copied != null && copied.length() > 128L) return copied
            }
        }

        // 2. Download from MAX CDN URL
        val url = story.mediaUrl?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
            ?: return null
        val tmp = File(dir, "story_${story.storyId}.tmp")
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
                .build()
            platformMaxOkHttpClient().newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body ?: return@runCatching null
                body.byteStream().use { input ->
                    tmp.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
            }
            if (tmp.exists() && tmp.length() > 128L) {
                if (dest.exists()) dest.delete()
                if (!tmp.renameTo(dest)) {
                    tmp.copyTo(dest, overwrite = true)
                    tmp.delete()
                }
                dest
            } else {
                tmp.delete()
                null
            }
        }.getOrElse {
            runCatching { tmp.delete() }
            null
        }
    }

    private fun readIndexSync(context: Context): List<ArchivedStoryRecord> {
        val file = File(archiveDir(context), INDEX_FILE_NAME)
        if (!file.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<ArchivedStoryRecord>>(file.readText())
                .filter { File(it.localFilePath).exists() }
        }.getOrDefault(emptyList())
    }

    private fun writeIndexSync(context: Context, list: List<ArchivedStoryRecord>) {
        runCatching {
            val dir = archiveDir(context).apply { mkdirs() }
            File(dir, INDEX_FILE_NAME).writeText(json.encodeToString(list))
        }
    }

    private fun readPendingSync(context: Context): List<PendingTrackedStory> {
        val file = File(archiveDir(context), PENDING_FILE_NAME)
        if (!file.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<PendingTrackedStory>>(file.readText())
        }.getOrDefault(emptyList())
    }

    private fun writePendingSync(context: Context, list: List<PendingTrackedStory>) {
        runCatching {
            val dir = archiveDir(context).apply { mkdirs() }
            File(dir, PENDING_FILE_NAME).writeText(json.encodeToString(list))
        }
    }
}
