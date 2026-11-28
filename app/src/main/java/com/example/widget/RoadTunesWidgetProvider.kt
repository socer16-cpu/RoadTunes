package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.RoadTunesApplication
import com.example.playback.RoadTunesMediaService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

data class WidgetPlaybackSnapshot(
    val title: String,
    val subtitle: String,
    val trackUri: String?,
    val albumArtUri: String?,
    val isPlaying: Boolean
)

class RoadTunesWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_PLAY_PAUSE = "com.example.roadtunes.WIDGET_PLAY_PAUSE"
        const val ACTION_NEXT = "com.example.roadtunes.WIDGET_NEXT"
        const val ACTION_PREVIOUS = "com.example.roadtunes.WIDGET_PREVIOUS"

        fun requestPinWidget(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
            val appWidgetManager = AppWidgetManager.getInstance(context)
            if (!appWidgetManager.isRequestPinAppWidgetSupported) return false
            val provider = ComponentName(context, RoadTunesWidgetProvider::class.java)
            return runCatching {
                appWidgetManager.requestPinAppWidget(provider, null, null)
            }.getOrDefault(false)
        }

        fun updateAllWidgets(context: Context, snapshot: WidgetPlaybackSnapshot) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val componentName = ComponentName(context, RoadTunesWidgetProvider::class.java)
            val widgetIds = appWidgetManager.getAppWidgetIds(componentName)
            if (widgetIds.isEmpty()) return

            val artBitmap = loadRoundedArtworkBitmap(
                context = context,
                trackUri = snapshot.trackUri,
                albumArtUri = snapshot.albumArtUri
            )

            for (appWidgetId in widgetIds) {
                val views = buildRemoteViews(context, snapshot, artBitmap)
                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        }

        private fun buildRemoteViews(
            context: Context,
            snapshot: WidgetPlaybackSnapshot,
            artworkBitmap: Bitmap?
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_roadtunes)

            views.setTextViewText(R.id.widget_title, snapshot.title)
            views.setTextViewText(R.id.widget_subtitle, snapshot.subtitle)

            if (artworkBitmap != null) {
                views.setImageViewBitmap(R.id.widget_artwork, artworkBitmap)
            } else {
                views.setImageViewResource(R.id.widget_artwork, R.drawable.img_default_album_art)
            }

            views.setImageViewResource(
                R.id.widget_btn_play_pause,
                if (snapshot.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
            )
            views.setContentDescription(
                R.id.widget_btn_play_pause,
                context.getString(if (snapshot.isPlaying) R.string.cd_pause else R.string.cd_play)
            )

            // Open RoadTunes when tapping artwork or title area
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openAppPendingIntent = PendingIntent.getActivity(
                context,
                100,
                launchIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            views.setOnClickPendingIntent(R.id.widget_artwork, openAppPendingIntent)
            views.setOnClickPendingIntent(R.id.widget_info_container, openAppPendingIntent)

            // Transport controls
            views.setOnClickPendingIntent(
                R.id.widget_btn_prev,
                actionPendingIntent(context, ACTION_PREVIOUS, 101)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_play_pause,
                actionPendingIntent(context, ACTION_PLAY_PAUSE, 102)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_next,
                actionPendingIntent(context, ACTION_NEXT, 103)
            )

            return views
        }

        private fun actionPendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
            val intent = Intent(context, RoadTunesWidgetProvider::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }

        private fun loadRoundedArtworkBitmap(
            context: Context,
            trackUri: String?,
            albumArtUri: String?
        ): Bitmap? {
            val targetPx = 192
            var rawBitmap: Bitmap? = null

            if (!trackUri.isNullOrBlank()) {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, Uri.parse(trackUri))
                    val bytes = retriever.embeddedPicture
                    if (bytes != null) {
                        rawBitmap = decodeSampledBitmap(bytes, targetPx)
                    }
                } catch (_: Exception) {
                    // fallback below
                } finally {
                    runCatching { retriever.release() }
                }
            }

            if (rawBitmap == null && !albumArtUri.isNullOrBlank()) {
                runCatching {
                    context.contentResolver.openInputStream(Uri.parse(albumArtUri))?.use { stream ->
                        val bytes = stream.readBytes()
                        rawBitmap = decodeSampledBitmap(bytes, targetPx)
                    }
                }
            }

            val source = rawBitmap ?: return null
            return createRoundedCenterCrop(source, targetPx, 28f).also {
                if (it !== source) source.recycle()
            }
        }

        private fun decodeSampledBitmap(bytes: ByteArray, reqSize: Int): Bitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sampleSize = 1
            while (bounds.outWidth / (sampleSize * 2) >= reqSize &&
                bounds.outHeight / (sampleSize * 2) >= reqSize
            ) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        }

        private fun createRoundedCenterCrop(source: Bitmap, sizePx: Int, cornerRadiusPx: Float): Bitmap {
            val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val rect = Rect(0, 0, sizePx, sizePx)
            val rectF = RectF(rect)

            canvas.drawRoundRect(rectF, cornerRadiusPx, cornerRadiusPx, paint)
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)

            val minSide = minOf(source.width, source.height)
            val left = (source.width - minSide) / 2
            val top = (source.height - minSide) / 2
            val srcRect = Rect(left, top, left + minSide, top + minSide)
            canvas.drawBitmap(source, srcRect, rect, paint)
            return output
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as? RoadTunesApplication
                val saved = app?.playbackPreferences?.getSavedPlaybackState()
                val snapshot = if (saved != null && saved.lastTitle.isNotBlank()) {
                    WidgetPlaybackSnapshot(
                        title = saved.lastTitle,
                        subtitle = saved.lastArtist.ifBlank { context.getString(R.string.widget_idle_subtitle) },
                        trackUri = saved.queueUris.getOrNull(saved.currentIndex),
                        albumArtUri = saved.lastAlbumArtUri.ifBlank { null },
                        isPlaying = false
                    )
                } else {
                    WidgetPlaybackSnapshot(
                        title = context.getString(R.string.widget_idle_title),
                        subtitle = context.getString(R.string.widget_idle_subtitle),
                        trackUri = null,
                        albumArtUri = null,
                        isPlaying = false
                    )
                }
                updateAllWidgets(context, snapshot)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val serviceAction = when (intent.action) {
            ACTION_PLAY_PAUSE -> RoadTunesMediaService.ACTION_WIDGET_PLAY_PAUSE
            ACTION_NEXT -> RoadTunesMediaService.ACTION_WIDGET_NEXT
            ACTION_PREVIOUS -> RoadTunesMediaService.ACTION_WIDGET_PREVIOUS
            else -> null
        } ?: return

        val serviceIntent = Intent(context, RoadTunesMediaService::class.java).apply {
            action = serviceAction
        }
        runCatching {
            ContextCompat.startForegroundService(context, serviceIntent)
        }.onFailure {
            runCatching { context.startService(serviceIntent) }
        }
    }
}
