package com.aistudio.storystudio3d.kxmpzq

import android.graphics.Color
import android.media.AudioManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.audio.configureAppCheck
import com.example.ui.StoryStudioApp
import com.example.ui.theme.StoryStudioTheme

/**
 * Primary launcher activity for 3D Story Studio.
 */
class StoryStudioActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        volumeControlStream = AudioManager.STREAM_MUSIC
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            StoryStudioTheme {
                StoryStudioApp()
            }
        }
    }
}
