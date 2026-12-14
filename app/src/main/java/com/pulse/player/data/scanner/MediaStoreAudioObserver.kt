package com.pulse.player.data.scanner

import android.content.ContentResolver
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import kotlinx.coroutines.CoroutineScope

/**
 * Permission-aware, throttled MediaStore audio ContentObserver.
 * Registers only while the UI is active and audio permission is granted, collapsing bursts
 * of file additions/deletions/edits into a single incremental library rescan callback.
 */
class MediaStoreAudioObserver(
    private val contentResolver: ContentResolver,
    scope: CoroutineScope,
    debounceMs: Long = DebouncedObserverThrottler.DEFAULT_DEBOUNCE_MS,
    onMediaStoreChanged: () -> Unit
) : ContentObserver(Handler(Looper.getMainLooper())) {

    private var isRegistered = false
    private val throttler = DebouncedObserverThrottler(
        scope = scope,
        debounceMs = debounceMs,
        onFlush = onMediaStoreChanged
    )

    fun startObserving() {
        if (isRegistered) return
        runCatching {
            contentResolver.registerContentObserver(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                true,
                this
            )
            isRegistered = true
        }
    }

    fun stopObserving() {
        throttler.cancel()
        if (!isRegistered) return
        runCatching {
            contentResolver.unregisterContentObserver(this)
        }
        isRegistered = false
    }

    override fun onChange(selfChange: Boolean) {
        super.onChange(selfChange)
        scheduleDebouncedCallback()
    }

    override fun onChange(selfChange: Boolean, uri: Uri?) {
        super.onChange(selfChange, uri)
        scheduleDebouncedCallback()
    }

    internal fun scheduleDebouncedCallback() {
        throttler.notifyChange()
    }
}
