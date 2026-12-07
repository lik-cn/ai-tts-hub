package com.yg.aitthub.data.model

import kotlinx.serialization.Serializable

/**
 * 角色池分组：一本书/一个项目对应一组角色设定。
 *
 * 每个池各自有一个旁白 + N 个角色，
 * 用户保存后下次打开软件直接选用，不用重填名称与音色。
 */
@Serializable
data class RolePool(
    val id: String,
    /** 分组名，如「书籍A」「三国演义」 */
    val name: String,
    /** 该池的旁白（唯一） */
    val narrator: PoolRole,
    /** 该池的角色列表 */
    val roles: List<PoolRole> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

/** 角色池里的一个角色：名称 + 音色 */
@Serializable
data class PoolRole(
    val name: String,
    val configId: String,
    val voiceId: String,
)

/**
 * 音效库条目。
 *
 * 来自 MultiTTS 转发的音效类音色（打雷、打斗、环境声等），
 * 独立于人声音色库管理。试听、朗读、对话播讲里都能用。
 */
@Serializable
data class SoundEffect(
    val id: String,
    /** 原始 configId + voiceId，用于调用 */
    val configId: String,
    val voiceId: String,
    /** 显示名，如「🌩️打雷声」 */
    val name: String,
    /** 分类，如「天气」「打斗」「环境」 */
    val category: String? = null,
    val desc: String? = null,
    val addedAt: Long = System.currentTimeMillis(),
)

/** 音色使用状态：最近使用 + 收藏 */
@Serializable
data class VoiceUsage(
    /** 最近使用的音色 id 列表，最新的在前，最多 20 个 */
    val recent: List<String> = emptyList(),
    /** 收藏的音色 id 列表 */
    val favorites: List<String> = emptyList(),
)
