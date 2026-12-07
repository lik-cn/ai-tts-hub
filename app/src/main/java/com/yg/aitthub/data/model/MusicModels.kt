package com.yg.aitthub.data.model

import kotlinx.serialization.Serializable

/**
 * 音乐池里的一首曲子。
 *
 * 只存 URI，不复制文件——用户选的是他自己手机里的歌，
 * 复制一份既占空间又可能涉及版权归属混乱。
 * 用 SAF 的持久化权限保证重启后仍能访问。
 */
@Serializable
data class MusicTrack(
    val id: String,
    /** content:// URI，带持久化读权限 */
    val uri: String,
    /** 显示名（不含扩展名） */
    val title: String,
    /** 时长毫秒，0 表示未知 */
    val durationMs: Long = 0,
    /** 文件大小字节 */
    val sizeBytes: Long = 0,
    /** MIME 类型 */
    val mimeType: String = "audio/mpeg",
    /** 加入时间 */
    val addedAt: Long = System.currentTimeMillis(),
) {
    val durationText: String
        get() {
            if (durationMs <= 0) return "--:--"
            val total = durationMs / 1000
            val m = total / 60
            val s = total % 60
            return "%d:%02d".format(m, s)
        }
}

/** 播放模式 */
enum class PlayMode(val key: String, val label: String) {
    SEQUENCE("sequence", "顺序"),
    RANDOM("random", "随机"),
    SINGLE("single", "单曲");

    companion object {
        fun fromKey(k: String?): PlayMode = entries.firstOrNull { it.key == k } ?: SEQUENCE
    }
}

/**
 * 背景音乐配置。
 *
 * 核心问题：背景音乐只在「App 内播放」时有效。
 * 系统 TTS 引擎朗读时音频由系统播，我们拿不到混音控制权。
 * 所以这个配置只作用于：音乐池独立播放、对话播讲播放。
 */
@Serializable
data class BgmConfig(
    /** 是否在朗读/播讲时自动垫背景音乐 */
    val enabled: Boolean = false,
    /** 人声音量（0..1），背景音乐自动压低到这个比例 */
    val voiceVolume: Float = 1.0f,
    /** 背景音乐音量（0..1） */
    val bgmVolume: Float = 0.35f,
    /** 播放模式 */
    val modeKey: String = PlayMode.SEQUENCE.key,
    /** 淡入淡出时长毫秒 */
    val fadeMs: Int = 1200,
    /** 单曲循环时的重复次数，0 表示无限 */
    val singleRepeat: Int = 0,
) {
    val mode: PlayMode get() = PlayMode.fromKey(modeKey)
}

/**
 * 背景音乐库 —— 本功能的主概念。
 *
 * 曲库只是背景音乐的一个方面：提供可播放的素材。
 * 真正的价值在于「朗读/播讲时垫乐」，曲库为它服务。
 */
@Serializable
data class BgmLibrary(
    /** 曲库：背景音乐的素材来源 */
    val tracks: List<MusicTrack> = emptyList(),
    /** 背景音乐播放配置 */
    val config: BgmConfig = BgmConfig(),
)
