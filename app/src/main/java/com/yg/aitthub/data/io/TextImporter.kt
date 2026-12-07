package com.yg.aitthub.data.io

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * 文本文件导入。
 *
 * 支持 TXT / MD / HTML / EPUB（EPUB 需要解压，先做基础支持）。
 * 统一处理编码：优先 UTF-8，失败则尝试 GBK（中文 TXT 常见）。
 */
object TextImporter {

    data class ImportResult(
        val text: String,
        val charCount: Int,
        val sourceName: String,
        val encoding: String,
    )

    suspend fun import(context: Context, uri: Uri): ImportResult = withContext(Dispatchers.IO) {
        val name = queryName(context, uri) ?: "未命名"
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("无法读取文件")

        val ext = name.substringAfterLast('.', "").lowercase()

        val (text, encoding) = when (ext) {
            "epub" -> extractEpub(bytes) to "EPUB"
            "html", "htm", "xhtml" -> htmlToText(decode(bytes)) to "HTML"
            else -> {
                val (t, enc) = decodeWithFallback(bytes)
                t to enc
            }
        }

        val cleaned = cleanText(text)
        ImportResult(cleaned, cleaned.length, name, encoding)
    }

    /** 先试 UTF-8（严格），失败退回 GBK */
    private fun decodeWithFallback(bytes: ByteArray): Pair<String, String> {
        // BOM 检测
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8) to "UTF-8(BOM)"
        }
        return try {
            val decoder = Charsets.UTF_8.newDecoder()
            decoder.decode(java.nio.ByteBuffer.wrap(bytes)).toString() to "UTF-8"
        } catch (e: Exception) {
            try {
                String(bytes, charset("GBK")) to "GBK"
            } catch (e2: Exception) {
                String(bytes, Charsets.ISO_8859_1) to "ISO-8859-1"
            }
        }
    }

    private fun decode(bytes: ByteArray): String = decodeWithFallback(bytes).first

    /** 极简 HTML 转文本，不引入解析库 */
    private fun htmlToText(html: String): String {
        return html
            .replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), "")
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</(p|div|h[1-6]|li|tr)>"), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
    }

    /**
     * EPUB 提取：EPUB 是 zip，正文在 XHTML 里。
     * 这里只取文本内容，不处理排版和图片。
     */
    private fun extractEpub(bytes: ByteArray): String {
        return try {
            java.util.zip.ZipInputStream(bytes.inputStream()).use { zip ->
                val sb = StringBuilder()
                var entry = zip.nextEntry
                while (entry != null) {
                    val n = entry.name.lowercase()
                    if (n.endsWith(".xhtml") || n.endsWith(".html") || n.endsWith(".htm")) {
                        val content = zip.readBytes().toString(Charsets.UTF_8)
                        sb.append(htmlToText(content)).append("\n\n")
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
                sb.toString()
            }
        } catch (e: Exception) {
            throw IllegalStateException("EPUB 解析失败：${e.message}")
        }
    }

    /** 清理：统一换行、压缩多余空行、去掉首尾空白 */
    private fun cleanText(raw: String): String {
        return raw
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .replace(Regex("[ \t]{2,}"), " ")
            .lines()
            .joinToString("\n") { it.trim() }
            .trim()
    }

    private fun queryName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
            }
        }.getOrNull()
    }
}
