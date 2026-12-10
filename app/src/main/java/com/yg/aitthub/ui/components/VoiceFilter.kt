package com.yg.aitthub.ui.components

import com.yg.aitthub.data.model.VoiceRecord

/**
 * 音色搜索的统一语义。
 *
 * 抽取理由：DialogueScreen / RolePoolScreen 的 VoicePickerRow 把同一段过滤写了两遍
 * （一次取前 60 条渲染、一次统计是否超过 60），VoiceScreen 又抄了第三遍。
 * 只要任意一处漏掉 tags 或大小写规则，用户就会看到「明明搜得到却没列出」。
 *
 * 规则保持不变：query 为空 → 全量；否则匹配 name / voiceId / 任一 tag，忽略大小写。
 */
fun filterVoices(
    voices: List<VoiceRecord>,
    query: String,
): List<VoiceRecord> {
    if (query.isBlank()) return voices
    return voices.filter { voice ->
        voice.name.contains(query, ignoreCase = true) ||
                voice.voiceId.contains(query, ignoreCase = true) ||
                voice.tags.any { it.contains(query, ignoreCase = true) }
    }
}
