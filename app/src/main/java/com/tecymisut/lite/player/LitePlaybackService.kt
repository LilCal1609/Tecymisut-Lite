package com.tecymisut.lite.player

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.tecymisut.lite.MainActivity
import com.tecymisut.lite.R
import com.tecymisut.lite.data.LiteInnerTube
import okhttp3.Call
import okhttp3.Request

object LitePlayerBridge {
    @Volatile var onNext: (() -> Unit)? = null
    @Volatile var onPrev: (() -> Unit)? = null
}

@OptIn(UnstableApi::class)
class LitePlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()

        val notifProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId("tecymisut_lite_music")
            .build()
            .apply { setSmallIcon(R.drawable.ic_notif_music) }
        setMediaNotificationProvider(notifProvider)

        val callFactory = Call.Factory { req: Request ->
            val withUa = req.newBuilder().header("User-Agent", LiteInnerTube.ANDROID_UA).build()
            LiteInnerTube.httpClient.newCall(withUa)
        }
        val dataSourceFactory = DefaultDataSource.Factory(this, OkHttpDataSource.Factory(callFactory))

        // Tối ưu siêu cấp cho máy RAM 1GB–2GB: giới hạn bộ đệm âm thanh tối đa 4MB RAM, phát ngay sau 500ms!
        val ultraLightLoadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(8_000, 15_000, 500, 1_000)
            .setTargetBufferBytes(4 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val exoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setLoadControl(ultraLightLoadControl)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        // Tắt hoàn toàn bộ giải mã video — chỉ giải mã luồng âm thanh AAC để tiết kiệm tối đa CPU & pin
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
            .build()

        val sessionPlayer = object : ForwardingPlayer(exoPlayer) {
            override fun getAvailableCommands(): Player.Commands =
                super.getAvailableCommands().buildUpon()
                    .add(Player.COMMAND_SEEK_TO_NEXT)
                    .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .build()

            override fun isCommandAvailable(command: Int): Boolean = when (command) {
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> true
                else -> super.isCommandAvailable(command)
            }

            override fun hasNextMediaItem(): Boolean = true
            override fun hasPreviousMediaItem(): Boolean = true
            override fun seekToNext() { LitePlayerBridge.onNext?.invoke() }
            override fun seekToNextMediaItem() { LitePlayerBridge.onNext?.invoke() }
            override fun seekToPrevious() { LitePlayerBridge.onPrev?.invoke() }
            override fun seekToPreviousMediaItem() { LitePlayerBridge.onPrev?.invoke() }
        }

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val piFlags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val sessionActivity = PendingIntent.getActivity(this, 0, launchIntent, piFlags)

        mediaSession = MediaSession.Builder(this, sessionPlayer)
            .setSessionActivity(sessionActivity)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }
}
