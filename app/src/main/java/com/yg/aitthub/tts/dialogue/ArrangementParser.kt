package com.yg.aitthub.tts.dialogue

import com.yg.aitthub.tts.core.Emotion

/**
 * 编排结果解析器。
 *
 * 文本与编排分离：AI 只返回 JSON 对象，含 index/speaker/emotion/soundEffect/soundTiming，
 * 不含原文。合成阶段用 index 从本地切片逐字取回原文，AI 无法改写、丢字、调序。
 *
 * 用轻量正则从模型输出里抽字段，兼容带 ```json 围栏、纯 JSON 对象、逐行 key: value。
 */
object ArrangementParser {

    data class Arrangement(
        val index: Int,
        val speaker: String,
        val emotionKey: String?,
        val soundEffect: String?,
        val soundTiming: String,
        val text: String?,
    )

    private val opt = setOf("null", "none", "nil", "无", "否", "-", "")

    private val indexRegex = Regex("""(?i)(?:^|[{,])\s*"?index"?\s*[:：]\s*(\d+)""")
    private val speakerRegex = Regex(
        """(?i)(?:^|[{,])\s*"?speaker"?\s*[:：]\s*(?:"([^"]{1,24})"|([A-Za-z0-9_\-\u4e00-\u9fa5]{1,24}))"""
    )
    private val emotionRegex = Regex(
        """(?i)(?:^|[{,])\s*"?emotion(?:Key)?"?\s*[:：]\s*(?:"([^"]{1,12})"|([A-Za-z0-9_\u4e00-\u9fa5]{1,12}))"""
    )
    private val soundRegex = Regex(
        """(?i)(?:^|[{,])\s*"?(?:soundEffect|sfx)"?\s*[:：]\s*(?:"([^"]{1,40})"|null|无|([^\s,，;；}\]]{1,40}))"""
    )
    private val timingRegex = Regex(
        """(?i)(?:^|[{,])\s*"?(?:soundTiming|timing)"?\s*[:：]\s*(?:"?(sync|before)"?)"""
    )
    private val textRegex = Regex(
        """(?i)(?:^|[{,])\s*"?text"?\s*[:：]\s*"((?:\\.|[^"\\])*)""""
    )

    /**
     * 解析模型输出。返回空列表表示无法解析，由上层抛 TtsError.Parse。
     */
    fun parse(raw: String): List<Arrangement> {
        val cleaned = stripFence(raw)
        val jsonItems = mutableListOf<String>()
        collectJsonObjects(cleaned, jsonItems)
        if (jsonItems.isNotEmpty()) {
            val parsed = jsonItems.mapNotNull { parseItem(it) }
            if (parsed.isNotEmpty()) return parsed
        }
        return cleaned.lineSequence().mapNotNull { parseItem(it) }.toList()
    }

    private fun stripFence(raw: String): String {
        val trimmed = raw.trim()
        val m = Regex("""(?s)^```(?:json)?\s*(.*?)\s*```$""", RegexOption.IGNORE_CASE).find(trimmed)
        return (m?.groupValues?.get(1) ?: trimmed).trim()
    }

    /** 从文本中找出所有顶层 {...} 对象，忽略字符串内的花括号。 */
    private fun collectJsonObjects(s: String, out: MutableList<String>) {
        var start = -1
        var depth = 0
        var inString = false
        var escaped = false
        for (i in s.indices) {
            val c = s[i]
            if (inString) {
                if (escaped) escaped = false
                else if (c == '\\') escaped = true
                else if (c == '"') inString = false
                continue
            }
            when (c) {
                '"' -> inString = true
                '{' -> {
                    if (depth == 0) start = i
                    depth++
                }
                '}' -> {
                    if (depth > 0) {
                        depth--
                        if (depth == 0 && start >= 0) {
                            out += s.substring(start, i + 1)
                            start = -1
                        }
                    }
                }
            }
        }
    }

    private fun parseItem(s: String): Arrangement? {
        val index = indexRegex.find(s)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        val speakerMatch = speakerRegex.find(s) ?: return null
        val speaker = firstNonBlank(speakerMatch.groupValues[1], speakerMatch.groupValues[2])
            ?: return null
        val emoMatch = emotionRegex.find(s)
        val emotion = emoMatch?.let { firstNonBlank(it.groupValues[1], it.groupValues[2]) }
            ?.let { Emotion.fromKeyCn(it)?.key }
        val soundMatch = soundRegex.find(s)
        val sound = soundMatch?.let { firstNonBlank(it.groupValues[1], it.groupValues[2]) }
            ?.let { value -> value.takeIf { it.lowercase() !in opt } }
        val timing = timingRegex.find(s)?.groupValues?.get(1)?.lowercase() ?: "sync"
        val text = textRegex.find(s)?.groupValues?.get(1)?.unescapeJson()
        return Arrangement(index, speaker, emotion, sound, timing, text)
    }

    private fun firstNonBlank(vararg values: String): String? =
        values.firstOrNull { it.isNotBlank() }?.trim()

    private fun String.unescapeJson(): String = this
        .replace("\\\"", "\"")
        .replace("\\n", "\n")
        .replace("\\r", "\r")
        .replace("\\t", "\t")
        .replace("\\\\", "\\")
}
