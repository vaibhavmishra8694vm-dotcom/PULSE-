package com.pulse.player.ui.videos.player

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.runtime.Immutable
import com.pulse.player.security.UrlValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

internal const val SCRUB_PREVIEW_DEBOUNCE_MS = 80L
internal const val SCRUB_PREVIEW_MIN_DECODE_INTERVAL_MS = 55L
internal const val SCRUB_UNSUPPORTED_TTL_MS = 5L * 60L * 1000L
internal const val SCRUB_UNSUPPORTED_MAX_KEYS = 200
private const val SCRUB_PREVIEW_CACHE_MAX_KB = 6 * 1024 // 6 MB bounded bitmap cache
private const val SCRUB_PREVIEW_MAX_DECODE_WIDTH_PX = 320
private const val SCRUB_PREVIEW_MAX_DECODE_HEIGHT_PX = 220
private const val MIN_PREVIEW_ASPECT_RATIO = 0.75f
private const val MAX_PREVIEW_ASPECT_RATIO = 2.0f
private const val DEFAULT_PREVIEW_ASPECT_RATIO = 16f / 9f

@Immutable
data class ScrubPreviewSource(
    val key: String,
    val contentUri: String,
    val filePath: String?,
    val isNetworkStream: Boolean,
    val durationMs: Long,
    val videoWidth: Int,
    val videoHeight: Int
)

/**
 * Selects a timestamp quantization bucket sized to the video duration so rapid scrubbing hits
 * cached keyframes frequently without excessive memory churn.
 */
internal fun resolveScrubBucketIntervalMs(durationMs: Long): Long = when {
    durationMs <= 120_000L -> 500L
    durationMs <= 1_200_000L -> 1_000L
    else -> 2_000L
}

/**
 * Rounds and clamps a scrub target timestamp to the nearest preview cache bucket.
 */
internal fun quantizeScrubTimestampMs(targetMs: Long, durationMs: Long): Long {
    if (durationMs <= 0L) return targetMs.coerceAtLeast(0L)
    val clamped = targetMs.coerceIn(0L, durationMs)
    val bucketMs = resolveScrubBucketIntervalMs(durationMs)
    val rounded = ((clamped + bucketMs / 2L) / bucketMs) * bucketMs
    return rounded.coerceIn(0L, durationMs)
}

/**
 * Computes the horizontal top-left X offset of the floating preview card so it tracks the seek
 * thumb while remaining strictly clamped inside the container with [edgePaddingPx] margin.
 */
internal fun computeClampedPreviewOffsetPx(
    thumbCenterXPx: Float,
    cardWidthPx: Float,
    containerWidthPx: Float,
    edgePaddingPx: Float
): Float {
    if (containerWidthPx <= 0f || cardWidthPx <= 0f) return 0f
    val minX = edgePaddingPx.coerceAtLeast(0f)
    val maxX = containerWidthPx - cardWidthPx - minX
    if (maxX <= minX) {
        return ((containerWidthPx - cardWidthPx) / 2f).coerceAtLeast(0f)
    }
    return (thumbCenterXPx - cardWidthPx / 2f).coerceIn(minX, maxX)
}

/**
 * Resolves a compact preview frame aspect ratio from video dimensions, falling back to 16:9 and
 * clamping extreme portrait/ultrawide ratios so the floating preview stays well-proportioned.
 */
internal fun resolvePreviewAspectRatio(videoWidth: Int, videoHeight: Int): Float {
    if (videoWidth <= 0 || videoHeight <= 0) return DEFAULT_PREVIEW_ASPECT_RATIO
    return (videoWidth.toFloat() / videoHeight.toFloat())
        .coerceIn(MIN_PREVIEW_ASPECT_RATIO, MAX_PREVIEW_ASPECT_RATIO)
}

/**
 * Returns true only for local device media sources that are safe to pass to MediaMetadataRetriever.
 * Network streams are excluded so scrubbing never blocks on remote HTTP/RTSP I/O.
 */
internal fun isLocalScrubPreviewSupported(
    contentUri: String,
    filePath: String?,
    isNetworkStream: Boolean
): Boolean {
    if (isNetworkStream) return false
    if (UrlValidator.isLocalMediaUri(contentUri)) return true
    return !filePath.isNullOrBlank() && UrlValidator.isLocalMediaUri(filePath)
}

/**
 * Thread-safe, lifecycle-managed video scrubbing frame extractor with bounded LRU caching.
 *
 * All [MediaMetadataRetriever] operations are serialized behind [retrieverMutex] on [Dispatchers.IO]
 * because MediaMetadataRetriever is not thread-safe. Cached frames can be read synchronously via
 * [getCachedFrame] for zero-latency re-scrubbing.
 */
/**
 * Bounded, expiring set of source keys that previously failed [MediaMetadataRetriever] open.
 * Automatically expires entries after [ttlMs] (default 5 minutes) and evicts the oldest
 * entries once [maxEntries] (default 200) is exceeded.
 */
internal class ExpiringKeyCache(
    private val ttlMs: Long = SCRUB_UNSUPPORTED_TTL_MS,
    private val maxEntries: Int = SCRUB_UNSUPPORTED_MAX_KEYS,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val entries = LinkedHashMap<String, Long>()

    @Synchronized
    fun add(key: String) {
        val now = clockMs()
        pruneExpiredLocked(now)
        entries.remove(key)
        entries[key] = now
        while (entries.size > maxEntries) {
            val eldest = entries.entries.iterator()
            if (eldest.hasNext()) {
                eldest.next()
                eldest.remove()
            } else {
                break
            }
        }
    }

    @Synchronized
    operator fun contains(key: String): Boolean {
        val now = clockMs()
        pruneExpiredLocked(now)
        return entries.containsKey(key)
    }

    @Synchronized
    fun size(): Int {
        pruneExpiredLocked(clockMs())
        return entries.size
    }

    @Synchronized
    fun clear() {
        entries.clear()
    }

    private fun pruneExpiredLocked(nowMs: Long) {
        val iter = entries.entries.iterator()
        while (iter.hasNext()) {
            val entry = iter.next()
            if (nowMs - entry.value >= ttlMs) {
                iter.remove()
            }
        }
    }
}

class VideoScrubPreviewLoader(context: Context) {

    private val appContext: Context = context.applicationContext
    private val retrieverMutex = Mutex()

    @Volatile
    private var released: Boolean = false

    private var activeSourceKey: String? = null
    private var retriever: MediaMetadataRetriever? = null
    private var consecutiveDecodeFailures: Int = 0

    private val unsupportedSourceKeys = ExpiringKeyCache()

    private val bitmapCache = object : LruCache<String, Bitmap>(SCRUB_PREVIEW_CACHE_MAX_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.allocationByteCount / 1024).coerceAtLeast(1)
        }
    }

    fun isSourceSupported(source: ScrubPreviewSource): Boolean {
        if (released) return false
        if (source.key in unsupportedSourceKeys) return false
        return isLocalScrubPreviewSupported(
            contentUri = source.contentUri,
            filePath = source.filePath,
            isNetworkStream = source.isNetworkStream
        )
    }

    fun getCachedFrame(sourceKey: String, bucketMs: Long): Bitmap? {
        if (released) return null
        val bitmap = bitmapCache.get(cacheKey(sourceKey, bucketMs)) ?: return null
        return bitmap.takeUnless { it.isRecycled }
    }

    /**
     * Pre-opens [MediaMetadataRetriever] asynchronously on [Dispatchers.IO] for local videos so
     * the very first seek-bar scrub renders immediately without cold setDataSource latency.
     */
    fun warmUp(source: ScrubPreviewSource, scope: CoroutineScope) {
        if (released || !isSourceSupported(source)) return
        scope.launch(Dispatchers.IO) {
            retrieverMutex.withLock {
                if (released || !isSourceSupported(source)) return@withLock
                if (activeSourceKey == source.key && retriever != null) return@withLock
                ensureRetrieverLocked(source)
            }
        }
    }

    suspend fun loadFrame(
        source: ScrubPreviewSource,
        bucketMs: Long,
        maxWidthPx: Int,
        maxHeightPx: Int
    ): Bitmap? {
        if (released || !isSourceSupported(source)) return null
        val key = cacheKey(source.key, bucketMs)
        bitmapCache.get(key)?.takeUnless { it.isRecycled }?.let { return it }

        val targetW = maxWidthPx.coerceIn(96, SCRUB_PREVIEW_MAX_DECODE_WIDTH_PX)
        val targetH = maxHeightPx.coerceIn(54, SCRUB_PREVIEW_MAX_DECODE_HEIGHT_PX)

        return withContext(Dispatchers.IO) {
            retrieverMutex.withLock {
                if (released || !isSourceSupported(source)) return@withLock null
                bitmapCache.get(key)?.takeUnless { it.isRecycled }?.let { return@withLock it }

                val activeRetriever = ensureRetrieverLocked(source) ?: return@withLock null
                val timeUs = bucketMs.coerceAtLeast(0L) * 1_000L

                val decoded = try {
                    extractScaledFrameLocked(
                        retriever = activeRetriever,
                        timeUs = timeUs,
                        option = MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        targetWidth = targetW,
                        targetHeight = targetH
                    ) ?: if (bucketMs == 0L) {
                        extractScaledFrameLocked(
                            retriever = activeRetriever,
                            timeUs = 0L,
                            option = MediaMetadataRetriever.OPTION_NEXT_SYNC,
                            targetWidth = targetW,
                            targetHeight = targetH
                        )
                    } else {
                        null
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    null
                }

                if (decoded != null && !decoded.isRecycled && !released) {
                    consecutiveDecodeFailures = 0
                    bitmapCache.put(key, decoded)
                    decoded
                } else {
                    if (!released && activeSourceKey == source.key) {
                        consecutiveDecodeFailures++
                        if (consecutiveDecodeFailures >= MAX_CONSECUTIVE_DECODE_FAILURES) {
                            releaseRetrieverLocked()
                            unsupportedSourceKeys.add(source.key)
                        }
                    }
                    null
                }
            }
        }
    }

    /**
     * Releases any active retriever if the player switches to a different media item.
     */
    fun onMediaChanged(newSourceKey: String?, cleanupScope: CoroutineScope) {
        if (released) return
        cleanupScope.launch(Dispatchers.IO) {
            retrieverMutex.withLock {
                if (activeSourceKey != newSourceKey) {
                    releaseRetrieverLocked()
                }
            }
        }
    }

    /**
     * Evicts cached bitmaps and releases the native MediaMetadataRetriever cleanly.
     */
    fun release(cleanupScope: CoroutineScope? = null) {
        released = true
        bitmapCache.evictAll()
        unsupportedSourceKeys.clear()

        if (retrieverMutex.tryLock()) {
            try {
                releaseRetrieverLocked()
            } finally {
                retrieverMutex.unlock()
            }
        } else {
            val scope = cleanupScope ?: CoroutineScope(Dispatchers.IO)
            scope.launch(Dispatchers.IO) {
                retrieverMutex.withLock {
                    releaseRetrieverLocked()
                }
            }
        }
    }

    private fun ensureRetrieverLocked(source: ScrubPreviewSource): MediaMetadataRetriever? {
        if (activeSourceKey == source.key && retriever != null) {
            return retriever
        }
        releaseRetrieverLocked()

        val candidate = MediaMetadataRetriever()
        val opened = openDataSource(candidate, source)
        if (!opened) {
            runCatching { candidate.release() }
            unsupportedSourceKeys.add(source.key)
            return null
        }

        activeSourceKey = source.key
        retriever = candidate
        return candidate
    }

    private fun openDataSource(
        candidate: MediaMetadataRetriever,
        source: ScrubPreviewSource
    ): Boolean {
        if (UrlValidator.isLocalMediaUri(source.contentUri)) {
            val contentOpened = runCatching {
                candidate.setDataSource(appContext, Uri.parse(source.contentUri))
                true
            }.getOrDefault(false)
            if (contentOpened) return true
        }

        val path = source.filePath?.takeIf { it.isNotBlank() }
        if (path != null) {
            val file = File(path)
            if (file.exists() && file.canRead()) {
                val fileOpened = runCatching {
                    candidate.setDataSource(path)
                    true
                }.getOrDefault(false)
                if (fileOpened) return true
            }
        }
        return false
    }

    private fun extractScaledFrameLocked(
        retriever: MediaMetadataRetriever,
        timeUs: Long,
        option: Int,
        targetWidth: Int,
        targetHeight: Int
    ): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            return retriever.getScaledFrameAtTime(timeUs, option, targetWidth, targetHeight)
        }
        val raw = retriever.getFrameAtTime(timeUs, option) ?: return null
        if (raw.width <= targetWidth && raw.height <= targetHeight) {
            return raw
        }
        val scale = minOf(
            targetWidth.toFloat() / raw.width.coerceAtLeast(1),
            targetHeight.toFloat() / raw.height.coerceAtLeast(1)
        ).coerceAtMost(1f)
        val scaledW = (raw.width * scale).toInt().coerceAtLeast(1)
        val scaledH = (raw.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(raw, scaledW, scaledH, true)
        if (scaled !== raw) {
            raw.recycle()
        }
        return scaled
    }

    private fun releaseRetrieverLocked() {
        runCatching { retriever?.release() }
        retriever = null
        activeSourceKey = null
        consecutiveDecodeFailures = 0
    }

    private fun cacheKey(sourceKey: String, bucketMs: Long): String = "$sourceKey@$bucketMs"

    private companion object {
        const val MAX_CONSECUTIVE_DECODE_FAILURES = 3
    }
}
