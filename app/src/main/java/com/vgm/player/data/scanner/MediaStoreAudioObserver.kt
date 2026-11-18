package com.vgm.player.data.scanner

import android.content.ContentResolver
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Permission-aware, debounced MediaStore audio ContentObserver.
 * Registers only while the UI is active and audio permission is granted, collapsing bursts
 * of file additions/deletions/edits into a single library rescan callback.
 */
class MediaStoreAudioObserver(
    private val contentResolver: ContentResolver,
    private val scope: CoroutineScope,
    private val debounceMs: Long = 1_200L,
    private val onMediaStoreChanged: () -> Unit
) : ContentObserver(Handler(Looper.getMainLooper())) {

    private var isRegistered = false
    private var debounceJob: Job? = null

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
        debounceJob?.cancel()
        debounceJob = null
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
        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(debounceMs)
            onMediaStoreChanged()
        }
    }
}
