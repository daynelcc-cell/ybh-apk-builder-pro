package com.yourbridgehome.music

import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

class BridgePlaybackService : MediaSessionService() {
    lateinit var player: ExoPlayer
        private set
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        player = ExoPlayer.Builder(this).build()
        mediaSession = MediaSession.Builder(this, player).build()
        instance = this
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
        instance = null
        player.release()
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    companion object {
        @Volatile var instance: BridgePlaybackService? = null
            private set
    }
}
