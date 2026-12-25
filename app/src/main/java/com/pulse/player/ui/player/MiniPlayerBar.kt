package com.pulse.player.ui.player

import android.graphics.Bitmap
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.bitmapConfig
import coil3.request.crossfade
import com.pulse.player.R
import com.pulse.player.domain.model.PlayerState
import com.pulse.player.ui.components.pulsePressClickable
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseMotion
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTheme
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs

@Composable
fun MiniPlayerBar(
    playerState: PlayerState,
    isLiked: Boolean,
    hasBottomNavBelow: Boolean = true,
    useDynamicColors: Boolean = true,
    onTogglePlayPause: () -> Unit,
    onToggleFavorite: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    playbackPositionMsFlow: StateFlow<Long>? = null
) {
    val currentSong = playerState.currentSong
    val reduceMotion = PulseTheme.reduceMotion

    AnimatedVisibility(
        visible = currentSong != null,
        enter = slideInVertically(
            animationSpec = PulseMotion.standardTween(reduceMotion),
            initialOffsetY = { it }
        ) + fadeIn(animationSpec = PulseMotion.standardTween(reduceMotion)),
        exit = slideOutVertically(
            animationSpec = PulseMotion.standardTween(reduceMotion),
            targetOffsetY = { it }
        ) + fadeOut(animationSpec = PulseMotion.fastTween(reduceMotion)),
        modifier = modifier
    ) {
        if (currentSong != null) {
            val context = LocalContext.current
            val view = LocalView.current
            val colors = PulseTheme.colors
            val placeholderPainter = painterResource(id = R.drawable.ic_music_note_placeholder)
            val tintedBackground = rememberMiniPlayerContainerColor(
                albumArtUri = currentSong.albumArtUri,
                enabled = useDynamicColors
            )
            val isDarkSurface = tintedBackground.luminance() < 0.35f
            val primaryContent = if (isDarkSurface) Color.White else colors.textPrimary
            val secondaryContent = if (isDarkSurface) Color.White.copy(alpha = 0.70f) else colors.textSecondary
            val trackBg = primaryContent.copy(alpha = 0.16f)

            var dragOffsetX by remember(currentSong.id) { mutableFloatStateOf(0f) }
            val animatedDragX by animateFloatAsState(
                targetValue = dragOffsetX,
                animationSpec = PulseMotion.fastTween(reduceMotion),
                label = "mini_player_drag_x"
            )

            val containerModifier = if (hasBottomNavBelow) {
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PulseSpacing.Sm)
            } else {
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = PulseSpacing.Sm, vertical = PulseSpacing.Xs)
            }

            Box(
                modifier = containerModifier,
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .graphicsLayer {
                            translationX = animatedDragX
                            alpha = (1f - (abs(animatedDragX) / 420f)).coerceIn(0.78f, 1f)
                        }
                        .clip(PulseShapes.Small)
                        .background(tintedBackground)
                        .pulsePressClickable(pressedScale = 0.99f, onClick = onClick)
                        .pointerInput(currentSong.id) {
                            detectHorizontalDragGestures(
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    dragOffsetX = (dragOffsetX + dragAmount).coerceIn(-160f, 160f)
                                },
                                onDragEnd = {
                                    when {
                                        dragOffsetX < -64f -> {
                                            dragOffsetX = 0f
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            onNext()
                                        }
                                        dragOffsetX > 64f -> {
                                            dragOffsetX = 0f
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            onPrevious()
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
                        .testTag("mini_player_bar")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = PulseSpacing.Sm, end = PulseSpacing.Xs, top = 7.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.surface)
                        ) {
                            val artRequest = remember(context, currentSong.albumArtUri) {
                                ImageRequest.Builder(context)
                                    .data(currentSong.albumArtUri)
                                    .crossfade(false)
                                    .bitmapConfig(Bitmap.Config.RGB_565)
                                    .size(144)
                                    .build()
                            }
                            AsyncImage(
                                model = artRequest,
                                contentDescription = stringResource(
                                    R.string.album_art_desc,
                                    currentSong.title
                                ),
                                placeholder = placeholderPainter,
                                error = placeholderPainter,
                                fallback = placeholderPainter,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("mini_player_album_art")
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = currentSong.title,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    lineHeight = 18.sp
                                ),
                                color = primaryContent,
                                maxLines = 1,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .basicMarquee()
                                    .testTag("mini_player_title")
                            )
                            Text(
                                text = currentSong.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = secondaryContent,
                                maxLines = 1,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .basicMarquee()
                                    .testTag("mini_player_artist")
                            )
                        }

                        IconButton(
                            onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onToggleFavorite()
                            },
                            modifier = Modifier
                                .size(PulseIconSize.TouchTarget)
                                .testTag("mini_player_like_button")
                        ) {
                            Icon(
                                imageVector = if (isLiked) {
                                    Icons.Rounded.CheckCircle
                                } else {
                                    Icons.Rounded.AddCircleOutline
                                },
                                contentDescription = stringResource(
                                    if (isLiked) R.string.unlike_song_desc else R.string.like_song_desc
                                ),
                                tint = if (isLiked) colors.accent else secondaryContent,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onTogglePlayPause()
                            },
                            modifier = Modifier
                                .size(PulseIconSize.TouchTarget)
                                .testTag("mini_player_play_pause_button")
                        ) {
                            if (playerState.isBuffering) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = primaryContent
                                )
                            } else {
                                Icon(
                                    imageVector = if (playerState.isPlaying) {
                                        Icons.Rounded.Pause
                                    } else {
                                        Icons.Rounded.PlayArrow
                                    },
                                    contentDescription = stringResource(
                                        if (playerState.isPlaying) {
                                            R.string.mini_player_pause_desc
                                        } else {
                                            R.string.mini_player_play_desc
                                        }
                                    ),
                                    tint = primaryContent,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }

                    MiniPlayerProgressBar(
                        durationMs = playerState.durationMs,
                        fallbackPositionMs = playerState.positionMs,
                        playbackPositionMsFlow = playbackPositionMsFlow,
                        accentColor = colors.accent,
                        trackColor = trackBg
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniPlayerProgressBar(
    durationMs: Long,
    fallbackPositionMs: Long,
    playbackPositionMsFlow: StateFlow<Long>?,
    accentColor: Color,
    trackColor: Color
) {
    val livePositionMs = playbackPositionMsFlow?.collectAsStateWithLifecycle()?.value ?: fallbackPositionMs
    val progress = if (durationMs > 0L) {
        (livePositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier
            .fillMaxWidth()
            .height(2.dp)
            .testTag("mini_player_progress"),
        color = accentColor,
        trackColor = trackColor
    )
}
