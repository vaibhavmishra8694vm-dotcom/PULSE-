package com.pulse.player.ui.videos

import android.content.ClipData
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.pulse.player.R
import com.pulse.player.domain.model.Video

fun shareVideos(
    context: Context,
    videos: List<Video>,
    onFailure: () -> Unit
) {
    if (videos.isEmpty()) return
    runCatching {
        if (videos.size == 1) {
            val video = videos.first()
            val uri = Uri.parse(video.contentUri)
            if (uri.scheme != ContentResolver.SCHEME_CONTENT) {
                onFailure()
                return
            }
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = video.mimeType ?: "video/*"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, video.title)
                clipData = ClipData.newUri(context.contentResolver, video.title, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(
                sendIntent,
                context.getString(R.string.videos_share_title, video.title)
            ).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(chooser)
        } else {
            val uris = ArrayList(
                videos.mapNotNull { video ->
                    Uri.parse(video.contentUri).takeIf { it.scheme == ContentResolver.SCHEME_CONTENT }
                }
            )
            if (uris.isEmpty()) {
                onFailure()
                return
            }
            val clipData = ClipData.newUri(context.contentResolver, "videos", uris.first()).apply {
                for (index in 1 until uris.size) {
                    addItem(ClipData.Item(uris[index]))
                }
            }
            val sendIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "video/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                this.clipData = clipData
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(
                sendIntent,
                context.resources.getQuantityString(
                    R.plurals.videos_share_multi_title_plural,
                    uris.size,
                    uris.size
                )
            ).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(chooser)
        }
    }.onFailure {
        onFailure()
    }
}
