package com.yg.aitthub.tts.dialogue

import com.yg.aitthub.data.model.DialogueLine
import com.yg.aitthub.tts.core.Emotion

/**
 * 文本切分与脚本解析。
 *
 * 切分：长文本按段落/句号/逗号三级回退，不切断句子。
 * 原文逐字保留，只有空白归一化；切句结果用 index 与 AI 编排结果一一对应。
 */
object TextChunker {

    data class Chunk(val index: Int, val text: String, val isLast: Boolean)

    /** 把组合片段按段落/句子再切成可编排单元，不改写任何字符。 */
    fun splitForArrangement(text: String, maxChars: Int = 600): List<Chunk> {
        require(maxChars >= 2)
        if (text.isBlank()) return emptyList()
        if (text.length <= maxChars) return listOf(Chunk(0, text, true))

        val units = mutableListOf<String>()
        var cursor = 0
        while (cursor < text.length) {
            val end = cursor + minOf(maxChars, text.length - cursor)
            if (end == text.length) {
                units += text.substring(cursor)
                break
            }
            val window = text.substring(cursor, end)
            var cut = -1
            // 段落 > 换行 > 句末 > 逗号，全部只选位置，不裁剪内容
            for (marker in listOf("\n\n", "\n")) {
                val at = window.lastIndexOf(marker)
                if (at >= maxChars / 2) { cut = at + marker.length; break }
            }
            if (cut < 0) {
                val ends = charArrayOf('。', '！', '？', '；', '!', '?', ';')
                for (i in window.indices.reversed()) {
                    if (window[i] in ends && i >= maxChars / 2) { cut = i + 1; break }
                }
            }
            if (cut < 0) {
                val soft = charArrayOf('，', '、', ',')
                for (i in window.indices.reversed()) {
                    if (window[i] in soft && i >= maxChars * 3 / 4) { cut = i + 1; break }
                }
            }
            if (cut <= 0) cut = maxChars
            if (text[cursor + cut - 1].isHighSurrogate() && text[cursor + cut].isLowSurrogate()) cut--
            units += text.substring(cursor, cursor + cut)
            cursor += cut
        }
        return units.mapIndexed { i, s -> Chunk(i, s, i == units.lastIndex) }
    }

    fun split(text: String, maxChars: Int = 1800): List<Chunk> {
        val normalized = normalize(text)
        if (normalized.isEmpty()) return emptyList()
        if (normalized.length <= maxChars) return listOf(Chunk(0, normalized, true))

        val chunks = mutableListOf<String>()
        var cursor = 0
        while (cursor < normalized.length) {
            if (normalized.length - cursor <= maxChars) {
                chunks += normalized.substring(cursor).trim()
                break
            }

            val window = normalized.substring(cursor, cursor + maxChars)
            val cut = findCutPoint(window)
            val piece = normalized.substring(cursor, cursor + cut).trim()
            if (piece.isNotEmpty()) chunks += piece
            cursor += cut
        }

        return chunks.mapIndexed { i, s -> Chunk(i, s, i == chunks.lastIndex) }
    }

    private fun normalize(text: String): String = text
        .replace("\r\n", "\n")
        .replace("\r", "\n")
        .trim()

    private fun findCutPoint(window: String): Int {
        val para = window.lastIndexOf("\n\n")
        if (para > window.length * 0.5) return para + 2

        val line = window.lastIndexOf('\n')
        if (line > window.length * 0.6) return line + 1

        val sentenceEnds = charArrayOf('。', '！', '？', '；', '.', '!', '?', '…')
        for (i in window.indices.reversed()) {
            if (window[i] in sentenceEnds && i > window.length * 0.5) return i + 1
        }

        val softEnds = charArrayOf('，', '、', ',', ';')
        for (i in window.indices.reversed()) {
            if (window[i] in softEnds && i > window.length * 0.7) return i + 1
        }

        return window.length
    }

    /** 把原文按 index 重建为台词：文本永远来自原文，不来自 AI。 */
    fun buildLines(
        chunks: List<Chunk>,
        arrangements: List<ArrangementParser.Arrangement>,
        defaultSpeaker: String,
    ): List<DialogueLine> {
        require(arrangements.size == chunks.size) {
            "编排数量 ${arrangements.size} 与原文片段数量 ${chunks.size} 不一致"
        }
        val byIndex = arrangements.associateBy { it.index }
        val expected = chunks.indices.toSet()
        val actual = arrangements.map { it.index }.toSet()
        require(actual == expected) {
            "编排索引异常：期望 $expected，实际 $actual"
        }
        return chunks.map { chunk ->
            val a = byIndex.getValue(chunk.index)
            DialogueLine(
                speaker = a.speaker.ifBlank { defaultSpeaker },
                text = chunk.text,
                emotionKey = a.emotionKey,
                soundEffect = a.soundEffect,
                soundTiming = a.soundTiming,
            )
        }
    }

    /**
     * 旧脚本解析：仅兼容旧调用，不再进入新版生成流程。
     * AI 输出的文本会被逐行保留，但由调用方决定是否信任。
     */
    fun parseScript(
        raw: String,
        speakerNames: List<String> = listOf("A", "B"),
    ): List<DialogueLine> {
        val names = speakerNames.sortedByDescending { it.length }
        val lines = mutableListOf<DialogueLine>()

        for (line in raw.lines()) {
            val t = line.trim()
            if (t.isEmpty()) continue

            val parsed = parseLine(t, names)
            if (parsed != null) {
                lines += parsed
            } else if (lines.isNotEmpty()) {
                val last = lines.last()
                lines[lines.lastIndex] = last.copy(text = last.text + " " + t)
            }
        }
        return lines.filter { it.text.trim().isNotEmpty() }
    }

    private fun parseLine(line: String, names: List<String>): DialogueLine? {
        val s = line
            .replace("**", "")
            .replace("*", "")
            .replace("【", "[")
            .replace("】", "]")
            .trim()

        val emoMatch = emotionTagRegex.find(s)
        val emotion = emoMatch?.let { Emotion.fromKeyCn(it.groupValues[1].trim()) }
        var withoutEmo = if (emoMatch != null) {
            s.replace(emoMatch.value, "").trim()
        } else s

        val soundMatch = soundTagRegex.find(withoutEmo)
        var soundEffect: String? = null
        var soundTiming = "sync"
        if (soundMatch != null) {
            val spec = soundMatch.groupValues[1].trim()
            val parts = spec.split("/", "，", ",", limit = 2)
            soundEffect = parts[0].trim().takeIf { it.isNotBlank() }
            if (parts.size > 1 && (parts[1].contains("提前") || parts[1].contains("before", true))) {
                soundTiming = "before"
            }
            withoutEmo = withoutEmo.replace(soundMatch.value, "").trim()
        }

        for (name in names) {
            val pattern = Regex("""^\[?${Regex.escape(name)}\]?\s*[:：]\s*(.+)$""")
            val m = pattern.find(withoutEmo)
            if (m != null) {
                val text = m.groupValues[1].trim()
                if (text.isEmpty()) return null
                return DialogueLine(name, text, emotion?.key, soundEffect, soundTiming)
            }
        }

        val fallbackPatterns = listOf(
            Regex("""^\[?([ABab])\]?\s*[:：]\s*(.+)$"""),
            Regex("""^(?:主持人|主播|嘉宾)\s*([ABab甲乙])\s*[:：]\s*(.+)$"""),
            Regex("""^\[?([甲乙])\]?\s*[:：]\s*(.+)$"""),
        )
        for (p in fallbackPatterns) {
            val m = p.find(withoutEmo)
            if (m != null) {
                val raw = m.groupValues[m.groupValues.size - 2]
                val text = m.groupValues.last().trim()
                if (text.isEmpty()) return null
                val speaker = when (raw.uppercase()) {
                    "A", "甲" -> "A"
                    "B", "乙" -> "B"
                    else -> return null
                }
                return DialogueLine(speaker, text, emotion?.key, soundEffect, soundTiming)
            }
        }
        return null
    }

    private val emotionTagRegex = Regex("""[\[（(]([^\]）)]{1,6})[\]）)]""")
    private val soundTagRegex = Regex("""\[音效[:：]\s*([^\]]+)\]""")
}
