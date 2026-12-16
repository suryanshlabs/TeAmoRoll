package dev.teamoroll.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import dev.teamoroll.android.core.designsystem.theme.TeAmoTheme
import dev.teamoroll.android.core.media.PlaybackEngine
import dev.teamoroll.android.core.model.UserSettings
import dev.teamoroll.android.domain.storage.SettingsRepository
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var playbackEngine: PlaybackEngine

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by settingsRepository.settings.collectAsStateWithLifecycle(
                initialValue = UserSettings(),
            )
            TeAmoTheme(
                themeMode = settings.themeMode,
                dataSaverEnabled = settings.dataSaverEnabled,
            ) {
                TeAmoApp()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) {
            playbackEngine.release()
        }
    }
}
