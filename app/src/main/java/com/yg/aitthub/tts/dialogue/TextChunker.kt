package com.yg.aitthub.tts.dialogue

import com.yg.aitthub.data.model.DialogueLine
import com.yg.aitthub.tts.core.Emotion

/**
 * 文本切分与脚本解析。
 *
 * 切分：长文本按段落/句号/逗号三级回退，不切断句子。
 * 解析：把 AI 返回的脚本文本转成台词列表，支持任意角色名 + 情绪标记。
 */
object TextChunker {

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
            val cut = findCutPoint(window)
            val piece = normalized.substring(cursor, cursor + cut).trim()
            if (piece.isNotEmpty()) chunks += piece
            cursor += cut
        }

        return chunks.mapIndexed { i, s -> Chunk(i, s, i == chunks.lastIndex) }
    }

    private fun findCutPoint(window: String): Int {        val para = window.lastIndexOf("\n\n")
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

    /** 情绪标记：[开心] / （悲伤） 这类，1-6 个字符 */
    private val emotionTagRegex = Regex("""[\[（(]([^\]）)]{1,6})[\]）)]""")

    /** 音效标记：[音效:雷声] / [音效:飓风/提前] */
    private val soundTagRegex = Regex("""\[音效[:：]\s*([^\]]+)\]""")

    
/**
     * 原文一致性校验。
     *
     * 目的：确认 AI 只是「分配给谁」，没有改写内容。
     *
     * 判定方式：把所有台词按顺序拼起来，去掉空白与标点后，
     * 必须与原文同法归一化的结果一致。
     *
     * 为什么连标点也要去掉再比：
     * AI 有时会把「,」写成「，」、把引号换一种写法。这属于格式差异，
     * 不该算改内容。但任何**文字**的增删改都会导致长度或字符不一致，
     * 一定能被抓到。
     */
    fun verifyUnchanged(original: String, lines: List<DialogueLine>): VerifyResult {
        val originalNorm = normalizeForCompare(original)
        val joinedNorm = normalizeForCompare(lines.joinToString("") { it.text })

        if (originalNorm == joinedNorm) {
            return VerifyResult(ok = true)
        }

        // 找出第一个分歧位置，方便用户/日志定位
        val minLen = minOf(originalNorm.length, joinedNorm.length)
        var diffAt = minLen
        for (i in 0 until minLen) {
            if (originalNorm[i] != joinedNorm[i]) { diffAt = i; break }
        }
        val ctxStart = (diffAt - 12).coerceAtLeast(0)
        val origCtx = originalNorm.substring(ctxStart, (diffAt + 24).coerceAtMost(originalNorm.length))
        val outCtx = joinedNorm.substring(ctxStart, (diffAt + 24).coerceAtMost(joinedNorm.length))

        return VerifyResult(
            ok = false,
            originalLength = originalNorm.length,
            outputLength = joinedNorm.length,
            divergeAt = diffAt,
            originalContext = origCtx,
            outputContext = outCtx,
        )
    }

    data class VerifyResult(
        val ok: Boolean,
        val originalLength: Int = 0,
        val outputLength: Int = 0,
        val divergeAt: Int = 0,
        val originalContext: String = "",
        val outputContext: String = "",
    ) {
        /** 一句话描述差异，给错误提示用 */
        fun describe(): String {
            if (ok) return "一致"
            val delta = outputLength - originalLength
            val sign = if (delta > 0) "+" else ""
            return "文本被改写：原文 ${originalLength} 字，输出 ${outputLength} 字（${sign}${delta}）。" +
                    "分歧处原文「${originalContext}」，输出「${outputContext}」"
        }
    }

    /**
     * 说话引导语：「老陈说：」「他问：」「林昭答道，」这类。
     *
     * 为什么不念它：引导语的作用是标记谁在说话，而配音里说话人已经由
     * 不同音色承担，再念一遍「老陈说」是重复。
     *
     * 所以校验时两侧都要剥离它 ——
     * AI 保留也好、去掉也好，都不该被判成改写原文。
     *
     * 正则刻意保守：必须是「引导动词 + 冒号/逗号 + 可选开引号」，
     * 且主语不超过 8 个非标点字符。
     * 这样「他说的话很有道理」不会被误伤（「说」后面没有冒号或引号）。
     */
    private val leadInRegex = Regex(
        """[^。！？；\n“”"「」『』：:]{0,8}(?:说|问|道|答|喊|叫|嚷|回答|反问|笑道|答道|问道|说道|嘀咕|嘟囔|补充|解释|接着|又说)[：:]\s*[“"「『]?"""
    )

    /** 带逗号或直接接引号的引导语：他说，"…"  他答道，'…' */
    private val leadInCommaRegex = Regex(
        """[^。！？；\n“”"「」『』：:,，]{0,8}(?:说|问|道|答|喊|叫|嚷)[，,]\s*[“"「『]"""
    )

    /** 剥离引导语，用于比对与合成前的清理 */
    fun stripLeadIns(s: String): String {
        return s
            .replace(leadInRegex, "")
            .replace(leadInCommaRegex, "")
    }

    /** 归一化：剥引导语 → 只保留文字与数字，用于宽松比对 */
    private fun normalizeForCompare(s: String): String {
        val stripped = stripLeadIns(s)
        val sb = StringBuilder(stripped.length)
        for (c in stripped) {
            if (c.isLetterOrDigit()) sb.append(c)
        }
        return sb.toString()
    }

/**
     * 解析脚本。
     *
     * @param raw AI 返回的脚本文本
     * @param speakerNames 已知说话人名称列表（旁白 + 角色）。
     *        为空时用双人模式默认 A/B。
     *        解析器优先按这些名字精确匹配，避免把正文里的冒号误判成说话人。
     */
    fun parseScript(
        raw: String,
        speakerNames: List<String> = listOf("A", "B"),
    ): List<DialogueLine> {
        // 按名字长度降序，优先匹配长名字（如"诸葛亮"先于"诸"）
        val names = speakerNames.sortedByDescending { it.length }
        val lines = mutableListOf<DialogueLine>()

        for (line in raw.lines()) {
            val t = line.trim()
            if (t.isEmpty()) continue

            val parsed = parseLine(t, names)
            if (parsed != null) {
                lines += parsed
            } else if (lines.isNotEmpty()) {
                // 续行：没写说话人的行，接到上一句
                val last = lines.last()
                lines[lines.lastIndex] = last.copy(text = last.text + " " + t)
            }
        }

        // 只丢掉完全空的行。
        // 原来会过滤长度 <=1 的行（如「好。」的单字台词），
        // 那会导致原文丢字，而现在有 verifyUnchanged 兜底，丢字会被判为改写。
        return lines.filter { it.text.trim().isNotEmpty() }
    }

    private fun parseLine(line: String, names: List<String>): DialogueLine? {
        // 归一化 markdown 标记
        val s = line
            .replace("**", "")
            .replace("*", "")
            .replace("【", "[")
            .replace("】", "]")
            .trim()

        // 提取情绪与音效标记，并从行里移除，避免念出来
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

        // 按已知角色名匹配「名字: 正文」
        for (name in names) {
            val pattern = Regex("""^\[?${Regex.escape(name)}\]?\s*[:：]\s*(.+)$""")
            val m = pattern.find(withoutEmo)
            if (m != null) {
                val text = m.groupValues[1].trim()
                if (text.isEmpty()) return null
                return DialogueLine(name, text, emotion?.key, soundEffect, soundTiming)
            }
        }

        // 兜底：兼容双人模式的 A:/B: 与中文标注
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
}
