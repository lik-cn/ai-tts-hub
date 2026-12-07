package com.yg.aitthub.data.io

import android.content.Context
import android.net.Uri
import com.yg.aitthub.data.model.SoundEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.zip.ZipInputStream

/**
 * MultiTTS 音效包批量导入。
 *
 * zip 结构：
 *   config.yaml   —— 每个音效的 name / code / param(文件名) / desc
 *   audio/audio-04.mp3 ...
 *
 * 导入流程：
 * 1. 解压所有 mp3 到 App 私有目录 sounds/
 * 2. 解析 config.yaml 建立「文件名 → 名称/描述」映射
 * 3. 生成 SoundEffect 列表（uri 指向解压后的本地文件）
 *
 * 这样 1239 个音效一次导入，不用一个个点选。
 */
object SoundPackImporter {

    data class ImportResult(
        val effects: List<SoundEffect>,
        val total: Int,
        val skipped: Int,
    )

    /** 结构化解析出的单个 Speaker 条目 */
    private data class Entry(
        val code: String?,
        val name: String?,
        val param: String?,
        val desc: String?,
    )

    suspend fun import(context: Context, uri: Uri): ImportResult = withContext(Dispatchers.IO) {
        val outDir = File(context.filesDir, "sounds").apply { mkdirs() }

        // ---- 1) 读取 zip 全部内容 ----
        // config.yaml 文本 + 音频文件列表
        var configText: String? = null
        val audioBytes = mutableMapOf<String, ByteArray>()

        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val name = entry.name
                    if (name.endsWith("config.yaml", true)) {
                        configText = zip.readBytes().toString(Charsets.UTF_8)
                    } else if (name.endsWith(".mp3", true) || name.endsWith(".wav", true) ||
                        name.endsWith(".ogg", true) || name.endsWith(".m4a", true)
                    ) {
                        val fileName = name.substringAfterLast('/')
                        audioBytes[fileName] = zip.readBytes()
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        } ?: throw IllegalStateException("无法读取音效包")

        if (configText == null) throw IllegalStateException("音效包缺少 config.yaml")
        if (audioBytes.isEmpty()) throw IllegalStateException("音效包里没有音频文件")

        // ---- 2) 解析 config.yaml（宽松解析，只取需要的字段）----
        val entries = parseConfig(configText!!)

        // ---- 3) 写文件 + 生成 SoundEffect ----
        val effects = mutableListOf<SoundEffect>()
        var skipped = 0

        for (e in entries) {
            val fileName = e.param ?: continue
            val bytes = audioBytes[fileName]
            if (bytes == null) {
                skipped++
                continue
            }

            val target = File(outDir, fileName)
            if (!target.exists()) target.writeBytes(bytes)

            effects += SoundEffect(
                id = UUID.randomUUID().toString(),
                uri = target.absolutePath,   // 本地文件路径，不是 content://
                name = cleanName(e.name ?: e.code ?: fileName),
                category = e.desc?.substringBefore("｜")?.takeIf { it.isNotBlank() },
                sizeBytes = bytes.size.toLong(),
            )
        }

        // config 里没列出的音频文件，也导入（用文件名当名字）
        for ((fileName, bytes) in audioBytes) {
            if (entries.any { it.param == fileName }) continue
            val target = File(outDir, fileName)
            if (!target.exists()) target.writeBytes(bytes)
            effects += SoundEffect(
                id = UUID.randomUUID().toString(),
                uri = target.absolutePath,
                name = fileName.substringBeforeLast('.'),
                category = "未分类",
                sizeBytes = bytes.size.toLong(),
            )
        }

        ImportResult(effects, effects.size, skipped)
    }

    /** 宽松解析 config.yaml：按 "- !!...Speaker" 分块，逐行取 key: value */
    private fun parseConfig(text: String): List<Entry> {
        val result = mutableListOf<Entry>()
        var curCode: String? = null
        var curName: String? = null
        var curParam: String? = null
        var curDesc: String? = null

        fun flush() {
            if (curParam != null) {
                result += Entry(curCode, curName, curParam, curDesc)
            }
            curCode = null; curName = null; curParam = null; curDesc = null
        }

        var inBlockScalar = false  // 处理 |- 多行文本
        var scalarKey: String? = null

        for (rawLine in text.lines()) {
            val line = rawLine.trimEnd()

            // 多行块（|-）内容：缩进的行，收集到对应字段
            if (inBlockScalar && rawLine.startsWith("    ")) {
                val v = rawLine.trim()
                if (v.isNotBlank()) {
                    when (scalarKey) {
                        "name" -> curName = (curName.orEmpty() + "\n" + v).trim()
                        "desc" -> curDesc = (curDesc.orEmpty() + "\n" + v).trim()
                    }
                }
                continue
            } else if (inBlockScalar) {
                inBlockScalar = false
                scalarKey = null
            }

            // 新条目开始
            if (rawLine.contains("!!org.nobody.multitts.tts.speaker.Speaker")) {
                flush()
                continue
            }

            val trimmed = rawLine.trim()
            val colon = trimmed.indexOf(':')
            if (colon <= 0 || trimmed.startsWith("#")) continue

            val key = trimmed.substring(0, colon).trim()
            var value = trimmed.substring(colon + 1).trim()
            if (value == "|-" || value == "|") {
                inBlockScalar = true
                scalarKey = key
                value = ""
            }

            when (key) {
                "code" -> curCode = value.takeIf { it.isNotBlank() }
                "name" -> curName = value.takeIf { it.isNotBlank() }
                "param" -> curParam = value.takeIf { it.isNotBlank() }
                "desc" -> curDesc = value.takeIf { it.isNotBlank() }
            }
        }
        flush()
        return result
    }

    /** 清理名称：去掉 emoji 装饰行、换行，取有意义的一行 */
    private fun cleanName(raw: String): String {
        val lines = raw.lines().map { it.trim() }.filter { it.isNotBlank() }
        // 优先取含文字（字母/数字/汉字）的行，跳过纯 emoji 装饰行
        val meaningful = lines.firstOrNull { line ->
            line.any { it.isLetterOrDigit() }
        } ?: lines.lastOrNull()
        return meaningful?.take(60) ?: "未命名音效"
    }
}
