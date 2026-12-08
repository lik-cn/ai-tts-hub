package com.yg.aitthub.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat.MediaStyle
import com.yg.aitthub.App
import com.yg.aitthub.R
import com.yg.aitthub.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * 成品播放的前台服务。
 *
 * 为什么必须有它：
 * Android 17 的后台音频加固规定 —— 应用不在有效生命周期时调用音频 API，
 * 会被**静默静音**（不抛异常、无失败提示）。锁屏后 App 退到后台，
 * 没有前台服务的话播放会直接没声。这个服务用 mediaPlayback 类型保活，
 * 同时提供通知栏控制。
 *
 * 通知栏按钮：上一首 / 播放暂停 / 下一首 / 停止。
 */
class ProductPlaybackService : Service() {

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private lateinit var player: ProductPlayer
    private var mediaSession: MediaSessionCompat? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        player = (application as App).productPlayer
        createChannel()
        setupMediaSession()
        observePlayer()

        // mediaPlayback 类型：后台音频场景的正规类型，带 WIU 能力，
        // 满足 Android 17 的后台音频加固要求。
        startFg(buildNotification())
    }

    private fun setupMediaSession() {
        mediaSession = MediaSessionCompat(this, "product_playback").apply {
            setFlags(
                MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS or
                        MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS
            )
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() { player.play() }
                override fun onPause() { player.pause() }
                override fun onSkipToNext() { player.next() }
                override fun onSkipToPrevious() { player.previous() }
                override fun onStop() { stopSelf() }
            })
            isActive = true
        }
    }

    private fun observePlayer() {
        scope.launch {
            player.playing.collectLatest {
                updateSessionState()
                refreshNotification()
            }
        }
        scope.launch {
            player.current.collectLatest {
                updateMetadata()
                refreshNotification()
            }
        }
    }

    private fun updateSessionState() {
        val state = if (player.playing.value) {
            PlaybackStateCompat.STATE_PLAYING
        } else {
            PlaybackStateCompat.STATE_PAUSED
        }
        mediaSession?.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setState(state, player.positionMs.value, player.speed.value)
                .setActions(
                    PlaybackStateCompat.ACTION_PLAY or
                            PlaybackStateCompat.ACTION_PAUSE or
                            PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                            PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS
                )
                .build()
        )
    }

    private fun updateMetadata() {
        val p = player.current.value ?: return
        mediaSession?.setMetadata(
            MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, p.title)
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, p.voiceName)
                .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, p.durationMs)
                .build()
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY -> player.play()
            ACTION_PAUSE -> player.pause()
            ACTION_NEXT -> player.next()
            ACTION_PREV -> player.previous()
            ACTION_STOP -> {
                player.stop()
                stopSelf()
                return START_NOT_STICKY
            }
        }
        refreshNotification()
        return START_STICKY
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID, "成品播放", NotificationManager.IMPORTANCE_LOW,
            ).apply { description = "成品音频播放控制" }
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    private fun actionIntent(action: String): PendingIntent {
        val i = Intent(this, ProductPlaybackService::class.java).setAction(action)
        return PendingIntent.getService(
            this, action.hashCode(), i,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val p = player.current.value
        val playing = player.playing.value

        val b = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(p?.title ?: "成品播放")
            .setContentText(p?.voiceName?.takeIf { it.isNotBlank() } ?: "准备播放")
            .setContentIntent(open)
            .setOngoing(playing)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(
                android.R.drawable.ic_media_previous, "上一首", actionIntent(ACTION_PREV),
            )
            .addAction(
                if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (playing) "暂停" else "播放",
                actionIntent(if (playing) ACTION_PAUSE else ACTION_PLAY),
            )
            .addAction(
                android.R.drawable.ic_media_next, "下一首", actionIntent(ACTION_NEXT),
            )
            .setStyle(
                MediaStyle()
                    .setMediaSession(mediaSession?.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )

        return b.build()
    }

    private fun startFg(notif: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                androidx.core.app.ServiceCompat.startForeground(
                    this, NOTIF_ID, notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
                )
            } else {
                startForeground(NOTIF_ID, notif)
            }
        } catch (e: Exception) {
            // 前台失败时不能让服务崩；播放仍可能继续，只是无通知
        }
    }

    private fun refreshNotification() {
        runCatching {
            getSystemService(NotificationManager::class.java)
                .notify(NOTIF_ID, buildNotification())
        }
    }

    override fun onDestroy() {
        mediaSession?.apply {
            isActive = false
            release()
        }
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "product_playback"
        private const val NOTIF_ID = 2002
        private const val ACTION_PLAY = "com.yg.aitthub.PRODUCT_PLAY"
        private const val ACTION_PAUSE = "com.yg.aitthub.PRODUCT_PAUSE"
        private const val ACTION_NEXT = "com.yg.aitthub.PRODUCT_NEXT"
        private const val ACTION_PREV = "com.yg.aitthub.PRODUCT_PREV"
        private const val ACTION_STOP = "com.yg.aitthub.PRODUCT_STOP"

        fun start(ctx: Context) {
            val i = Intent(ctx, ProductPlaybackService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ctx.startForegroundService(i)
            } else {
                ctx.startService(i)
            }
        }

        fun stop(ctx: Context) {
            val i = Intent(ctx, ProductPlaybackService::class.java).setAction(ACTION_STOP)
            ctx.startService(i)
        }
    }
}
