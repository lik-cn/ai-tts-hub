package com.yg.aitthub.server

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
import com.yg.aitthub.App
import com.yg.aitthub.ui.MainActivity

/**
 * 本地 HTTP 服务的前台载体。
 *
 * 生命周期要点（这些都是踩过的坑）：
 * 1. startForegroundService 之后必须在 5 秒内 startForeground，否则系统抛异常
 * 2. 重启服务时不能调用带 stopSelf() 的清理函数，否则服务自杀
 * 3. 停止服务要用 startForegroundService + 带 ACTION 的 Intent，
 *    不能用 startService（Android 8+ 后台启动会抛 IllegalStateException）
 *
 * 前台服务类型的选择（Android 15+ / ColorOS 17 关键）：
 *
 * 原本用 dataSync —— 这是错的。Android 15 起 dataSync 有硬性时间上限
 * （24 小时内累计最多 6 小时），超时系统会直接调用 onTimeout 并杀掉服务。
 * 本地 TTS 服务需要长期驻留，一超时阅读软件就断连。
 *
 * 改用 specialUse 并声明用途：这是给「无法归入其他类型」的合法长期用途准备的，
 * 没有累计时长限制，但需要在清单里写明 property，且上架时会被审核。
 * 本应用是自用分发，specialUse 是正确选择。
 */
class TtsServerService : Service() {

    private var server: TtsHttpServer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        // 立即进入前台，避免 startForegroundService 的 5 秒超时
        startFg(failed = false)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                shutdown()
                return START_NOT_STICKY
            }
            else -> startServer()
        }
        return START_STICKY
    }

    private fun startServer() {
        val app = application as App
        val cfg = app.repo.stateSnapshot().server
        app.engine.setConcurrency(cfg.maxConcurrent)

        // 先停掉旧的监听器，但绝不调用 stopSelf
        server?.stop()
        server = null

        val srv = TtsHttpServer(app.repo, app.engine, cfg.port)
        try {
            srv.start(SOCKET_READ_TIMEOUT, true)
            server = srv
            refreshNotification(ok = true, port = cfg.port)
        } catch (e: Exception) {
            server = null
            refreshNotification(ok = false, port = cfg.port)
            // 启动失败：保持前台一会儿让用户看到通知，然后退出
            stopSelf()
        }
    }

    /** 彻底关闭：停监听 + 退前台 + 结束自己 */
    private fun shutdown() {
        server?.stop()
        server = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    /** 进入前台并显示状态。API 33+ 必须带服务类型。 */
    private fun startFg(failed: Boolean) {
        val port = (application as App).repo.stateSnapshot().server.port
        val notif = buildNotification(port, !failed)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                androidx.core.app.ServiceCompat.startForeground(
                    this, NOTIF_ID, notif,
                    if (Build.VERSION.SDK_INT >= 35) {
                        // Android 15+：specialUse 不受 dataSync 的 6 小时上限约束
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                    } else {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    },
                )
            } else {
                startForeground(NOTIF_ID, notif)
            }
        } catch (e: Exception) {
            // 极端情况下前台失败，不要让服务崩溃
        }
    }

    /** 只更新通知内容，不影响前台状态 */
    private fun refreshNotification(ok: Boolean, port: Int) {
        runCatching {
            val nm = getSystemService(NotificationManager::class.java)
            nm.notify(NOTIF_ID, buildNotification(port, ok))
        }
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
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setContentTitle(title)
            .setContentText(body)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
    }

    /**
     * Android 15+ 的前台服务超时回调。
     *
     * 走到这里说明系统已经判定超时（dataSync 累计 6 小时等）。
     * 不能在这里静默自杀 —— 用户会以为服务还在跑。
     * 先更新通知说明原因，再有序退出。
     */
    override fun onTimeout(startId: Int, fgsType: Int) {
        runCatching {
            refreshNotification(ok = false, port = NOTIF_PORT_FALLBACK)
        }
        shutdown()
    }

    override fun onDestroy() {
        server?.stop()
        server = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "tts_server"
        private const val NOTIF_ID = 1001
        private const val SOCKET_READ_TIMEOUT = 300_000
        private const val NOTIF_PORT_FALLBACK = 18080
        const val ACTION_STOP = "com.yg.aitthub.STOP_SERVER"

        /** 启动：一律用 startForegroundService（Android 8+ 强制） */
        fun start(ctx: Context) {
            val i = Intent(ctx, TtsServerService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ctx.startForegroundService(i)
            } else {
                ctx.startService(i)
            }
        }

        /**
         * 停止：也必须用 startForegroundService 发送 ACTION_STOP。
         * 用 startService 在后台会抛 IllegalStateException。
         */
        fun stop(ctx: Context) {
            val i = Intent(ctx, TtsServerService::class.java).setAction(ACTION_STOP)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ctx.startForegroundService(i)
            } else {
                ctx.startService(i)
            }
        }
    }
}
