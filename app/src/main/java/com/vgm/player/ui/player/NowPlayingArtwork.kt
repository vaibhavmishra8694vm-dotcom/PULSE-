package com.vgm.player.ui.player

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.vgm.player.R
import com.vgm.player.domain.model.Song
import com.vgm.player.ui.theme.VgmMotion
import com.vgm.player.ui.theme.VgmShapes
import com.vgm.player.ui.theme.VgmTheme
import kotlin.math.abs

@Composable
internal fun NowPlayingArtwork(
    song: Song,
    accentColor: Color,
    glowColor: Color = Color.Transparent,
    slideDirection: Int,
    onSwipeNext: () -> Unit,
    onSwipePrevious: () -> Unit,
    onDoubleTapPlayPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val colors = VgmTheme.colors
    val reduceMotion = VgmTheme.reduceMotion

    var dragOffsetX by remember(song.id) { mutableFloatStateOf(0f) }
    var isPressed by remember(song.id) { mutableStateOf(false) }

    val animatedDragX by animateFloatAsState(
        targetValue = dragOffsetX,
        animationSpec = VgmMotion.fastTween(reduceMotion),
        label = "artwork_drag_x"
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) 0.97f else 1f,
        animationSpec = VgmMotion.pressSpring(reduceMotion),
        label = "artwork_press_scale"
    )

    Box(
        modifier = modifier
            .drawBehind {
                if (glowColor.alpha > 0.01f) {
                    val radius = size.maxDimension * 0.72f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                glowColor,
                                glowColor.copy(alpha = glowColor.alpha * 0.35f),
                                Color.Transparent
                            ),
                            center = Offset(size.width / 2f, size.height / 2f),
                            radius = radius
                        ),
                        radius = radius,
                        center = Offset(size.width / 2f, size.height / 2f)
                    )
                }
            }
            .graphicsLayer {
                translationX = animatedDragX
                scaleX = pressScale
                scaleY = pressScale
                rotationZ = if (reduceMotion) 0f else (animatedDragX / 44f).coerceIn(-3f, 3f)
                alpha = (1f - (abs(animatedDragX) / 420f)).coerceIn(0.68f, 1f)
            }
            .pointerInput(song.id) {
                detectTapGestures(
                    onPress = {
                        isPressed = true
                        tryAwaitRelease()
                        isPressed = false
                    },
                    onDoubleTap = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onDoubleTapPlayPause()
                    }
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
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onSwipeNext()
                            }
                            dragOffsetX > 72f -> {
                                dragOffsetX = 0f
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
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
                if (reduceMotion) {
                    fadeIn(VgmMotion.fastTween(true)).togetherWith(fadeOut(VgmMotion.fastTween(true)))
                } else {
                    val enterSlide = slideInHorizontally(
                        animationSpec = VgmMotion.standardTween(false),
                        initialOffsetX = { fullWidth ->
                            if (slideDirection >= 0) fullWidth / 4 else -fullWidth / 4
                        }
                    ) + fadeIn(animationSpec = VgmMotion.standardTween(false))

                    val exitSlide = slideOutHorizontally(
                        animationSpec = VgmMotion.standardTween(false),
                        targetOffsetX = { fullWidth ->
                            if (slideDirection >= 0) -fullWidth / 4 else fullWidth / 4
                        }
                    ) + fadeOut(animationSpec = VgmMotion.fastTween(false))

                    enterSlide.togetherWith(exitSlide)
                }
            },
            label = "now_playing_artwork_transition",
            modifier = Modifier.fillMaxSize()
        ) { targetSong ->
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = VgmShapes.Large,
                color = colors.surface
            ) {
                if (targetSong.albumArtUri.isNullOrBlank()) {
                    DefaultAlbumArtwork(
                        accentColor = accentColor,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("now_playing_artwork_placeholder")
                    )
                } else {
                    val artworkRequest = remember(context, targetSong.albumArtUri, reduceMotion) {
                        ImageRequest.Builder(context)
                            .data(targetSong.albumArtUri)
                            .crossfade(!reduceMotion)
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
                            .clip(VgmShapes.Large)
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
    val colors = VgmTheme.colors
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.size(92.dp),
            shape = CircleShape,
            color = colors.surfaceElevated
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(44.dp)
                )
            }
        }
    }
}
