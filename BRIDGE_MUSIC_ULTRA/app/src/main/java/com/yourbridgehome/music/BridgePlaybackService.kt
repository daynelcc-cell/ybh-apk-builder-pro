package com.yourbridgehome.music

import android.app.PendingIntent
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Base64
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import org.json.JSONArray

@OptIn(UnstableApi::class)
class BridgePlaybackService : MediaSessionService() {
    lateinit var player: ExoPlayer
        private set
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        player = ExoPlayer.Builder(this).build().apply {
            setAudioAttributes(AudioAttributes.DEFAULT, true)
            setHandleAudioBecomingNoisy(true)
            setWakeMode(C.WAKE_MODE_LOCAL)
        }
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(openAppIntent)
            .build()
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                MainActivity.dispatchToWeb("window.onBridgeNativeState && window.onBridgeNativeState($isPlaying)")
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                MainActivity.dispatchToWeb(
                    "window.onBridgeNativeTrackChanged && window.onBridgeNativeTrackChanged(${player.currentMediaItemIndex})"
                )
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                MainActivity.dispatchToWeb(
                    "window.onBridgeNativeBuffering && window.onBridgeNativeBuffering(${playbackState == Player.STATE_BUFFERING})"
                )
            }
        })
        instance = this
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val result = super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_SET_QUEUE -> setQueue(intent.getStringExtra(EXTRA_QUEUE).orEmpty(), intent.getIntExtra(EXTRA_INDEX, 0))
            ACTION_PAUSE -> if (::player.isInitialized) player.pause()
            ACTION_RESUME -> if (::player.isInitialized) player.play()
            ACTION_SEEK -> if (::player.isInitialized) player.seekTo(intent.getLongExtra(EXTRA_POSITION, 0L).coerceAtLeast(0L))
            ACTION_VOLUME -> if (::player.isInitialized) player.volume = intent.getFloatExtra(EXTRA_VOLUME, 1f).coerceIn(0f, 1f)
        }
        return result
    }

    private fun setQueue(queueJson: String, requestedIndex: Int) {
        val source = JSONArray(queueJson)
        if (source.length() == 0) return
        val items = ArrayList<MediaItem>(source.length())
        for (i in 0 until source.length()) {
            val item = source.getJSONObject(i)
            val metadataBuilder = MediaMetadata.Builder()
                .setTitle(item.optString("title", "YOUR BRIDGE HOME MUSIC"))
                .setArtist(item.optString("artist", "Artista desconocido"))
            val artwork = item.optString("artworkData", "")
            var artworkBytes: ByteArray? = null
            if (artwork.isNotBlank()) {
                try {
                    val clean = artwork.substringAfter(',', artwork)
                    artworkBytes = Base64.decode(clean, Base64.DEFAULT)
                } catch (_: IllegalArgumentException) { }
            }
            if (artworkBytes == null) {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(this, Uri.parse(item.getString("uri")))
                    artworkBytes = retriever.embeddedPicture
                } catch (_: Exception) {
                    artworkBytes = null
                } finally {
                    try { retriever.release() } catch (_: Exception) { }
                }
            }
            if (artworkBytes != null) {
                metadataBuilder.setArtworkData(artworkBytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
            }
            items.add(
                MediaItem.Builder()
                    .setUri(Uri.parse(item.getString("uri")))
                    .setMediaMetadata(metadataBuilder.build())
                    .build()
            )
        }
        val index = requestedIndex.coerceIn(0, items.lastIndex)
        player.setMediaItems(items, index, 0L)
        player.prepare()
        player.play()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep the media foreground service alive when the user swipes the UI away
        // while audio is playing. If playback is stopped, release the service.
        if (::player.isInitialized && player.isPlaying) {
            return
        }
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        instance = null
        player.release()
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_SET_QUEUE = "com.yourbridgehome.music.SET_QUEUE"
        const val ACTION_PAUSE = "com.yourbridgehome.music.PAUSE"
        const val ACTION_RESUME = "com.yourbridgehome.music.RESUME"
        const val ACTION_SEEK = "com.yourbridgehome.music.SEEK"
        const val ACTION_VOLUME = "com.yourbridgehome.music.VOLUME"
        const val EXTRA_QUEUE = "queue"
        const val EXTRA_INDEX = "index"
        const val EXTRA_POSITION = "position"
        const val EXTRA_VOLUME = "volume"

        @Volatile var instance: BridgePlaybackService? = null
            private set
    }
}
