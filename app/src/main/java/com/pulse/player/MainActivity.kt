package com.pulse.player

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.pulse.player.player.VideoBackgroundSessionBridge
import com.pulse.player.ui.videos.player.VideoPipController
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val SPLASH_SAFETY_TIMEOUT_MS = 1500L

class MainActivity : ComponentActivity() {

    private var resumeBackgroundVideoNonce by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (intent?.getBooleanExtra(VideoBackgroundSessionBridge.EXTRA_RESUME_VIDEO_PLAYER, false) == true) {
            resumeBackgroundVideoNonce++
        }

        var isInitialLoadComplete by mutableStateOf(false)
        var hasSplashTimedOut by mutableStateOf(false)
        val splashStartUptimeMs = SystemClock.uptimeMillis()

        splashScreen.setKeepOnScreenCondition {
            val timedOut = hasSplashTimedOut ||
                (SystemClock.uptimeMillis() - splashStartUptimeMs) >= SPLASH_SAFETY_TIMEOUT_MS
            !isInitialLoadComplete && !timedOut
        }

        lifecycleScope.launch {
            delay(SPLASH_SAFETY_TIMEOUT_MS)
            hasSplashTimedOut = true
        }

        val appContainer = (application as PulsePlayerApp).container

        setContent {
            PulsePlayerRoot(
                songRepository = appContainer.songRepository,
                sortPreferencesRepository = appContainer.sortPreferencesRepository,
                playerController = appContainer.playerController,
                settingsPreferencesRepository = appContainer.settingsPreferencesRepository,
                listeningHistoryRepository = appContainer.listeningHistoryRepository,
                searchHistoryRepository = appContainer.searchHistoryRepository,
                playlistRepository = appContainer.playlistRepository,
                videoRepository = appContainer.videoRepository,
                videoPreferencesRepository = appContainer.videoPreferencesRepository,
                networkConnectivityRepository = appContainer.networkConnectivityRepository,
                onlineApiKeyRepository = appContainer.onlineApiKeyRepository,
                onlineMusicRepository = appContainer.onlineMusicRepository,
                resumeBackgroundVideoNonce = resumeBackgroundVideoNonce,
                onInitialLoadCompleteChanged = { complete ->
                    isInitialLoadComplete = complete
                }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(VideoBackgroundSessionBridge.EXTRA_RESUME_VIDEO_PLAYER, false)) {
            resumeBackgroundVideoNonce++
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        VideoPipController.onPipModeChanged(isInPictureInPictureMode)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        VideoPipController.onUserLeaveHint(this)
    }
}
