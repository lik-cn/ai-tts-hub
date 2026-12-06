package com.yg.aitthub.server

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import com.yg.aitthub.App
import com.yg.aitthub.R
import com.yg.aitthub.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 本地 HTTP 服务的前台载体（需求 4：后台稳定运行）。
 *
 * dataSync 类型 + 常驻通知，避免被系统回收。
 * 端口固定取自 ServerConfig，重复 start 会先停旧实例。
 */
class TtsServerService : Service() {

    private var server: TtsHttpServer? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopServer()
                return START_NOT_STICKY
            }
            else -> startServer()
        }
        return START_STICKY
    }

    private fun startServer() {
        val app = application as App
        val serverCfg = app.repo.stateSnapshot().server
        app.engine.setConcurrency(serverCfg.maxConcurrent)
        val port = serverCfg.port
        stopServer()
        val srv = TtsHttpServer(app.repo, app.engine, port)
        try {
            srv.start(SOCKET_READ_TIMEOUT, true)
            server = srv
            startFg()
        } catch (e: Exception) {
            // 启动失败也要进前台（Android 8+ 要求 startForegroundService 后必须 startForeground），
            // 但显示失败状态
            startFg(failed = true)
            stopSelf()
        }
    }

    /** API33+ 需带服务类型的 startForeground，低版本走两参重载 */
    private fun startFg(failed: Boolean = false) {
        val port = (application as App).repo.stateSnapshot().server.port
        val notif = buildNotification(port, !failed)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            androidx.core.app.ServiceCompat.startForeground(
                this, NOTIF_ID, notif,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun stopServer() {
        server?.stop()
        server = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "TTS 本地服务",
                NotificationManager.IMPORTANCE_LOW,
            ).apply { description = "保持本地 HTTP TTS 服务运行" }
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    private fun buildNotification(port: Int, ok: Boolean): Notification {
        val pi = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val title = if (ok) "TTS 服务运行中" else "TTS 服务启动失败"
        val body = if (ok) "http://127.0.0.1:$port/tts" else "端口 $port 可能被占用"
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(body)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        scope.cancel()
        server?.stop()
        server = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "tts_server"
        private const val NOTIF_ID = 1001
        private const val SOCKET_READ_TIMEOUT = 300_000
        const val ACTION_STOP = "com.yg.aitthub.STOP_SERVER"

        fun start(ctx: Context) {
            val i = Intent(ctx, TtsServerService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ctx.startForegroundService(i)
            } else {
                ctx.startService(i)
            }
        }

        fun stop(ctx: Context) {
            val i = Intent(ctx, TtsServerService::class.java).setAction(ACTION_STOP)
            ctx.startService(i)
        }
    }
}
