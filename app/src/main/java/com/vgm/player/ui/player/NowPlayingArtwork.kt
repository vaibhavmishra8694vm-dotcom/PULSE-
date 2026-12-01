package com.vgm.player.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.vgm.player.R
import com.vgm.player.domain.model.Song
import kotlin.math.abs

@Composable
internal fun NowPlayingArtwork(
    song: Song,
    accentColor: Color,
    slideDirection: Int,
    onSwipeNext: () -> Unit,
    onSwipePrevious: () -> Unit,
    onDoubleTapPlayPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var dragOffsetX by remember(song.id) { mutableFloatStateOf(0f) }
    var isPressedOrPulsing by remember(song.id) { mutableStateOf(false) }

    val animatedDragX by animateFloatAsState(
        targetValue = dragOffsetX,
        animationSpec = tween(durationMillis = 160),
        label = "artwork_drag_x"
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressedOrPulsing) 0.96f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "artwork_press_scale"
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                translationX = animatedDragX
                scaleX = pressScale
                scaleY = pressScale
                rotationZ = (animatedDragX / 36f).coerceIn(-4f, 4f)
                alpha = (1f - (abs(animatedDragX) / 420f)).coerceIn(0.65f, 1f)
            }
            .pointerInput(song.id) {
                detectTapGestures(
                    onPress = {
                        isPressedOrPulsing = true
                        tryAwaitRelease()
                        isPressedOrPulsing = false
                    },
                    onDoubleTap = { onDoubleTapPlayPause() }
                )
            }
            .pointerInput(song.id) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        dragOffsetX = (dragOffsetX + dragAmount).coerceIn(-220f, 220f)
                    },
                    onDragEnd = {
                        when {
                            dragOffsetX < -72f -> {
                                dragOffsetX = 0f
                                onSwipeNext()
                            }
                            dragOffsetX > 72f -> {
                                dragOffsetX = 0f
                                onSwipePrevious()
                            }
                            else -> {
                                dragOffsetX = 0f
                            }
                        }
                    },
                    onDragCancel = {
                        dragOffsetX = 0f
                    }
                )
            }
            .testTag("now_playing_artwork_container")
    ) {
        AnimatedContent(
            targetState = song,
            contentKey = { it.id },
            transitionSpec = {
                val enterSlide = slideInHorizontally(
                    animationSpec = tween(durationMillis = 280),
                    initialOffsetX = { fullWidth ->
                        if (slideDirection >= 0) fullWidth / 3 else -fullWidth / 3
                    }
                ) + fadeIn(animationSpec = tween(240))

                val exitSlide = slideOutHorizontally(
                    animationSpec = tween(durationMillis = 240),
                    targetOffsetX = { fullWidth ->
                        if (slideDirection >= 0) -fullWidth / 3 else fullWidth / 3
                    }
                ) + fadeOut(animationSpec = tween(200))

                enterSlide.togetherWith(exitSlide)
            },
            label = "now_playing_artwork_transition",
            modifier = Modifier.fillMaxSize()
        ) { targetSong ->
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .shadow(
                        elevation = 12.dp,
                        shape = RoundedCornerShape(20.dp)
                    ),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                if (targetSong.albumArtUri.isNullOrBlank()) {
                    DefaultAlbumArtwork(
                        accentColor = accentColor,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("now_playing_artwork_placeholder")
                    )
                } else {
                    val artworkRequest = remember(context, targetSong.albumArtUri) {
                        ImageRequest.Builder(context)
                            .data(targetSong.albumArtUri)
                            .crossfade(true)
                            .size(512)
                            .build()
                    }
                    SubcomposeAsyncImage(
                        model = artworkRequest,
                        contentDescription = stringResource(
                            R.string.album_art_desc,
                            targetSong.title
                        ),
                        contentScale = ContentScale.Crop,
                        loading = {
                            DefaultAlbumArtwork(accentColor = accentColor)
                        },
                        error = {
                            DefaultAlbumArtwork(accentColor = accentColor)
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(20.dp))
                            .testTag("now_playing_artwork_image")
                    )
                }
            }
        }
    }
}

@Composable
internal fun DefaultAlbumArtwork(
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainer),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.size(96.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(46.dp)
                )
            }
        }
    }
}
