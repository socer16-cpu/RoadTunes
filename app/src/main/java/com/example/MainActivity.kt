package com.example

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.ui.RoadTunesApp
import com.example.ui.RoadTunesViewModel
import com.example.ui.theme.RoadTunesTheme

class MainActivity : ComponentActivity() {

    private val viewModel: RoadTunesViewModel by viewModels {
        val app = application as RoadTunesApplication
        RoadTunesViewModel.Factory(
            repository = app.musicRepository,
            playbackController = app.playbackController,
            coverArtFetcher = app.coverArtFetcher,
            id3ArtworkUpdater = app.id3ArtworkUpdater,
            lyricsRepository = app.lyricsRepository
        )
    }

    private var incomingAudioUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        handleIncomingIntent(intent)

        lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    viewModel.onAppResumed()
                }
            }
        )

        setContent {
            RoadTunesTheme {
                RoadTunesApp(
                    viewModel = viewModel,
                    incomingFileUri = incomingAudioUri,
                    onConsumedIncomingUri = { incomingAudioUri = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            val uri = intent.data
            if (uri != null) {
                incomingAudioUri = uri
            }
        }
    }
}
