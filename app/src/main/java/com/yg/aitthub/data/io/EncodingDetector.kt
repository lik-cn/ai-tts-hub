package com.yg.aitthub.data.io

import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * 编码探测与乱码修复。
 *
 * 支持 UTF-8（含 BOM）、UTF-16LE/BE（含 BOM）、GBK、GB18030、Big5、
 * Shift_JIS、ISO-8859-1。纯 Kotlin/JVM，无第三方依赖。
 *
 * 策略：
 * 1. BOM 优先（最可靠）
 * 2. UTF-8 严格解码（REPORT）通过即用
 * 3. 启发式统计：按候选编码解码后统计「可读字符占比 + 常见乱码标志」打分
 * 4. 兜底 ISO-8859-1（永不失败）
 */
object EncodingDetector {

    data class Decoded(val text: String, val charset: String, val confidence: Float)

    fun detect(bytes: ByteArray): Decoded {
        if (bytes.isEmpty()) return Decoded("", "UTF-8", 1f)

        // 1) BOM
        bomCharset(bytes)?.let { (charset, offset) ->
            val text = String(bytes, offset, bytes.size - offset, charset)
            return Decoded(text, charset.name(), 1f)
        }

        // 2) UTF-16 无 BOM 启发式：大量 0x00 交替
        if (looksLikeUtf16(bytes)) {
            val le = String(bytes, Charsets.UTF_16LE)
            if (score(le) > 0.85f) return Decoded(le, "UTF-16LE", 0.9f)
            val be = String(bytes, Charsets.UTF_16BE)
            if (score(be) > 0.85f) return Decoded(be, "UTF-16BE", 0.9f)
        }

        // 3) UTF-8 严格解码
        runCatching {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            val text = decoder.decode(ByteBuffer.wrap(bytes)).toString()
            return Decoded(text, "UTF-8", 0.98f)
        }

        // 4) 候选编码打分
        val candidates = listOf(
            charsetOf("GB18030"), charsetOf("GBK"), charsetOf("Big5"),
            charsetOf("Shift_JIS"), charsetOf("windows-1252"),
        )
        var best: Decoded? = null
        for (cs in candidates) {
            val text = runCatching { String(bytes, cs) }.getOrNull() ?: continue
            val s = score(text)
            if (best == null || s > best.confidence) best = Decoded(text, cs.name(), s)
        }
        if (best != null && best.confidence >= 0.5f) return best

        // 5) 兜底
        return Decoded(String(bytes, Charsets.ISO_8859_1), "ISO-8859-1", 0.1f)
    }

    /** 手动指定编码重新解码（乱码修复入口） */
    fun decodeWith(bytes: ByteArray, charsetName: String): Decoded = runCatching {
        val cs = charsetOf(charsetName)
        val text = when {
            bytes.size >= 3 && (bytes[0].toInt() and 0xFF) == 0xEF &&
                (bytes[1].toInt() and 0xFF) == 0xBB &&
                (bytes[2].toInt() and 0xFF) == 0xBF -> String(bytes, 3, bytes.size - 3, cs)
            else -> String(bytes, cs)
        }
        Decoded(text, cs.name(), score(text))
    }.getOrElse { Decoded(String(bytes, Charsets.ISO_8859_1), "ISO-8859-1", 0.1f) }

    private fun bomCharset(bytes: ByteArray): Pair<Charset, Int>? = when {
        bytes.size >= 3 && u8(bytes[0]) == 0xEF && u8(bytes[1]) == 0xBB && u8(bytes[2]) == 0xBF ->
            Charsets.UTF_8 to 3
        bytes.size >= 2 && u8(bytes[0]) == 0xFF && u8(bytes[1]) == 0xFE -> Charsets.UTF_16LE to 2
        bytes.size >= 2 && u8(bytes[0]) == 0xFE && u8(bytes[1]) == 0xFF -> Charsets.UTF_16BE to 2
        else -> null
    }

    /** 可读字符占比打分：排除控制字符与常见乱码区 */
    private fun score(text: String): Float {
        if (text.isEmpty()) return 0f
        var good = 0
        var bad = 0
        for (ch in text) {
            when {
                ch == '\n' || ch == '\r' || ch == '\t' -> good++
                ch.isLetterOrDigit() || ch.isWhitespace() || ch in PUNCTUATION -> good++
                ch.code in 0x20..0x7E -> good++
                ch.code in 0xFFFD..0xFFFF -> bad++ // replacement / 私用区
                else -> bad++
            }
        }
        val ratio = good.toFloat() / (good + bad)
        // 常见乱码标志：连续 锟斤拷 /  replacement char
        val mojibake = Regex("[\uFFFD]{2,}|锟斤拷|烫烫烫").find(text) != null
        return if (mojibake) ratio * 0.5f else ratio
    }

    private fun looksLikeUtf16(bytes: ByteArray): Boolean {
        val limit = minOf(bytes.size, 200)
        if (limit < 4) return false
        var zeros = 0
        for (i in 0 until limit) if (bytes[i] == 0.toByte()) zeros++
        // UTF-16 文本里约一半字节是 0
        return zeros > limit / 4
    }

    private fun charsetOf(name: String): Charset = runCatching { charset(name) }
        .getOrElse { Charsets.ISO_8859_1 }

    private val PUNCTUATION = setOf(
        '，', '。', '！', '？', '；', '：', '「', '」', '『', '』', '（', '）',
        '《', '》', '、', '…', '—', '·', '“', '”', '‘', '’', '【', '】',
    )

    private fun u8(b: Byte): Int = b.toInt() and 0xFF
}
