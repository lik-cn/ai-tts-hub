package com.yg.aitthub.data.model

import kotlinx.serialization.Serializable

/**
 * 成品音频。
 *
 * 为什么单独落盘长期保存：
 * 原来的成品用完即弃 —— 对话播讲的结果只在内存，试听音频播完就删。
 * 用户没法回头找之前生成的内容。成品页把这些结果沉淀成可管理的资产。
 *
 * 文件存应用私有目录 filesDir/products/<id>.wav，元数据放 state.json。
 * 两者用 id 关联，删记录时同步删文件。
 */
@Serializable
data class FinishedAudio(
    val id: String,
    /** 显示名（取原文前 24 字） */
    val title: String,
    /** 完整原文 */
    val text: String,
    /** 来源：preview=试听，dialogue=对话播讲 */
    val source: String,
    /** 厂商 id */
    val providerId: String = "",
    /** 音色名（对话播讲可能是多角色，记主要音色） */
    val voiceName: String = "",
    /** 生成时间 */
    val createdAt: Long = System.currentTimeMillis(),
    /** 文件字节数 */
    val sizeBytes: Long = 0,
    /** 时长毫秒 */
    val durationMs: Long = 0,
    /** 相对文件名（只有文件名，不含路径） */
    val fileName: String = "$id.wav",
)

/** 播放器播放模式 */
@Serializable
enum class ProductPlayMode(val key: String, val label: String) {
    SEQUENCE("sequence", "顺序"),
    RANDOM("random", "随机"),
    SINGLE("single", "单曲");

    companion object {
        fun fromKey(k: String?): ProductPlayMode =
            entries.firstOrNull { it.key == k } ?: SEQUENCE
    }
}

/** 播放器持久配置（让它跨页面保留） */
@Serializable
data class ProductPlayerConfig(
    /** 播放速度，0.25..3.0 */
    val speed: Float = 1.0f,
    val modeKey: String = ProductPlayMode.SEQUENCE.key,
    /** 定时关闭：剩余秒数，0=不定时 */
    val sleepSeconds: Int = 0,
) {
    val mode: ProductPlayMode get() = ProductPlayMode.fromKey(modeKey)
}
