package com.yg.aitthub.util

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/**
 * 后台保活助手。
 *
 * 为什么需要它：
 * 本地 TTS 服务靠前台服务常驻，但国产 ROM 普遍有自己的第二层管控。
 * ColorOS 会额外掐掉「没有允许自启动 / 没有加锁」的应用的后台进程，
 * 表现为：服务明明开着，锁屏一段时间后阅读软件就连接失败。
 *
 * 这里只做两件事：
 * 1. 请求忽略电池优化（标准 API，所有 Android 都有）
 * 2. 跳到厂商的自启动管理页（各家页面名不同，逐个尝试，失败就落到应用详情页）
 *
 * 不做任何 hack：不常驻通知反复唤醒、不监听系统广播自启、不滥用 JobScheduler。
 * 那些手段在 ColorOS 17 上反而更容易被判定为异常行为。
 */
object KeepAlive {

    /** 是否已经忽略电池优化（即不受 Doze 限制） */
    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    /**
     * 请求忽略电池优化。
     *
     * 用 ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS 直接弹系统对话框，
     * 比跳到设置列表让用户自己找要少两步。
     */
    fun requestIgnoreBatteryOptimizations(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false
        if (isIgnoringBatteryOptimizations(context)) return false
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    /** 打开本应用的系统详情页（兜底） */
    fun openAppDetails(context: Context): Boolean {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    /**
     * 尝试打开厂商的自启动管理页。
     *
     * 这些 ComponentName 是各家 ROM 的公开入口，不同版本可能改名。
     * 逐个试，全部失败就返回 false，由调用方落到应用详情页。
     */
    fun openAutoStartSettings(context: Context): Boolean {
        val candidates = buildList {
            // ColorOS / OPPO / 一加 / realme
            add(ComponentName(
                "com.coloros.safecenter",
                "com.coloros.safecenter.permission.startup.StartupAppListActivity",
            ))
            add(ComponentName(
                "com.coloros.safecenter",
                "com.coloros.safecenter.startupapp.StartupAppListActivity",
            ))
            add(ComponentName(
                "com.oplus.safecenter",
                "com.oplus.safecenter.permission.startup.StartupAppListActivity",
            ))
            add(ComponentName(
                "com.oplus.battery",
                "com.oplus.powermanager.fuelgaue.PowerUsageModelActivity",
            ))
            // 其他常见 ROM
            add(ComponentName(
                "com.miui.securitycenter",
                "com.miui.permcenter.autostart.AutoStartManagementActivity",
            ))
            add(ComponentName(
                "com.huawei.systemmanager",
                "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
            ))
            add(ComponentName(
                "com.vivo.permissionmanager",
                "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
            ))
        }

        for (component in candidates) {
            val intent = Intent().apply {
                this.component = component
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(intent) }.isSuccess) return true
        }
        return false
    }

    /** 当前 ROM 是不是 ColorOS 系（OPPO / 一加 / realme） */
    fun isColorOs(): Boolean {
        val brand = (Build.BRAND ?: "").lowercase()
        val manufacturer = (Build.MANUFACTURER ?: "").lowercase()
        return listOf("oppo", "oneplus", "realme").any {
            brand.contains(it) || manufacturer.contains(it)
        }
    }
}
