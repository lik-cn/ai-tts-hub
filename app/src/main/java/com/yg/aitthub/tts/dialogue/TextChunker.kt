package com.yg.aitthub.tts.dialogue

import com.yg.aitthub.data.model.DialogueLine
import com.yg.aitthub.tts.core.Emotion

/**
 * 把长文本切成适合 LLM 处理的片段。
 *
 * 切分原则：
 * 1. 优先在段落边界切（\n\n）
 * 2. 段落过长时退到句号/问号/感叹号
 * 3. 实在没有标点就硬切
 * 4. 尽量不切断句子，避免 LLM 拿到半句话
 *
 * 目标：每片 1500-2500 字，既不超过模型上下文，也不至于太碎导致上下文丢失。
 */
object TextChunker {

    /** 分片结果，保留顺序 */
    data class Chunk(val index: Int, val text: String, val isLast: Boolean)

    fun split(text: String, maxChars: Int = 1800): List<Chunk> {
        val normalized = text
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .trim()

        if (normalized.isEmpty()) return emptyList()
        if (normalized.length <= maxChars) {
            return listOf(Chunk(0, normalized, true))
        }

        val chunks = mutableListOf<String>()
        var cursor = 0

        while (cursor < normalized.length) {
            if (normalized.length - cursor <= maxChars) {
                chunks += normalized.substring(cursor).trim()
                break
            }

            val window = normalized.substring(cursor, cursor + maxChars)
            // 依次尝试：段落 → 句号类 → 分号/逗号 → 硬切
            val cut = findCutPoint(window)
            val piece = normalized.substring(cursor, cursor + cut).trim()
            if (piece.isNotEmpty()) chunks += piece
            cursor += cut
        }

        return chunks.mapIndexed { i, s -> Chunk(i, s, i == chunks.lastIndex) }
    }

    /** 在窗口内找一个尽量自然的切点，返回相对偏移 */
    private fun findCutPoint(window: String): Int {
        // 1. 段落边界：最后两个换行
        val para = window.lastIndexOf("\n\n")
        if (para > window.length * 0.5) return para + 2

        // 2. 单个换行
        val line = window.lastIndexOf('\n')
        if (line > window.length * 0.6) return line + 1

        // 3. 句末标点
        val sentenceEnds = charArrayOf('。', '！', '？', '；', '.', '!', '?', '…')
        for (i in window.indices.reversed()) {
            if (window[i] in sentenceEnds && i > window.length * 0.5) return i + 1
        }

        // 4. 逗号类
        val softEnds = charArrayOf('，', '、', ',', ';')
        for (i in window.indices.reversed()) {
            if (window[i] in softEnds && i > window.length * 0.7) return i + 1
        }

        // 5. 硬切
        return window.length
    }

    /**
     * 把 AI 返回的脚本文本解析成台词列表。
     *
     * 容错处理：模型可能返回
     *   A: xxx
     *   A：xxx        （中文冒号）
     *   **A**: xxx    （markdown 加粗）
     *   主持人A：xxx  （带前缀）
     *   [A] xxx
     * 统一归一化。
     */
    /**
     * 情绪标记的正则：行首或说话人后允许 [开心] / （悲伤） 这类标注。
     * 也接受 AI 写成 A[开心]: xxx 或 A: [开心] xxx
     */
    private val emotionTagRegex = Regex("""[\[（(]([^\]）)]{1,6})[\]）)]""")

    fun parseScript(raw: String): List<DialogueLine> {
        val lines = mutableListOf<DialogueLine>()

        for (line in raw.lines()) {
            val t = line.trim()
            if (t.isEmpty()) continue

            val parsed = parseLine(t)
            if (parsed != null) {
                lines += parsed
            } else if (lines.isNotEmpty()) {
                // 续行：模型换行但没写说话人，接到上一句
                val last = lines.last()
                lines[lines.lastIndex] = last.copy(text = last.text + " " + t)
            }
        }

        // 清理：去掉过短的行和纯标点
        return lines.filter { it.text.trim().length > 1 }
    }

    private fun parseLine(line: String): DialogueLine? {
        // 归一化 markdown 与全角符号
        val s = line
            .replace("**", "")
            .replace("*", "")
            .replace("【", "[")
            .replace("】", "]")
            .trim()

        // 匹配说话人前缀：A / B / 甲 / 乙 / 主持人A / 主播A
        val patterns = listOf(
            Regex("""^\[?([ABab])\]?\s*[:：]\s*(.+)$"""),
            Regex("""^(主持人|主播|嘉宾)\s*([ABab甲乙])\s*[:：]\s*(.+)$"""),
            Regex("""^\[?([甲乙])\]?\s*[:：]\s*(.+)$"""),
            Regex("""^([ABab])\s*[）)]\s*(.+)$"""),
        )

        for (p in patterns) {
            val m = p.find(s)
            if (m != null) {
                val speakerRaw = m.groupValues[m.groupValues.size - 2]
                val text = m.groupValues.last().trim()
                if (text.isEmpty()) return null
                val speaker = when (speakerRaw.uppercase()) {
                    "A", "甲" -> "A"
                    "B", "乙" -> "B"
                    else -> return null
                }
                // 从整行里提取情绪标记（[开心] 这类），并从正文中移除
                val emoMatch = emotionTagRegex.find(s)
                val emotion = emoMatch?.let { Emotion.fromKeyCn(it.groupValues[1].trim()) }
                val cleanText = if (emoMatch != null) {
                    s.replace(emoMatch.value, "").trim()
                        .replace(Regex("""^[ABab甲乙][\s:：]+"""), "")
                        .trim()
                } else text

                return DialogueLine(speaker, cleanText.ifBlank { text }, emotion?.key)
            }
        }
        return null
    }
}
