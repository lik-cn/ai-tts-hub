package com.yg.aitthub.audio

import android.content.Context
import com.yg.aitthub.tts.core.TtsAudio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * 音频磁盘缓存（需求 4：避免重复生成造成额外费用）。
 *
 * key = SHA-256(providerId|baseUrl|model|voiceId|text|speed|pitch|volume|emotion|instr|extras)
 * 只缓存成功合成结果；LRU 按最后访问时间淘汰，超过上限清理最旧的 25%。
 * 容量上限可由 TtsEngine 依据 productionDefaults.cacheMaxMb 在运行期同步。
 */
class AudioCache(context: Context, @field:Volatile private var maxBytes: Long = 256L * 1024 * 1024) {

    private val dir = File(context.cacheDir, "tts").apply { mkdirs() }

    /**
     * 运行期同步容量上限（MB）。由 TtsEngine 每次合成前依据
     * productionDefaults.cacheMaxMb 调用；缩容在下一次 put 时由 trimIfNeeded 生效。
     */
    fun setLimitMb(mb: Int) {
        maxBytes = mb.coerceAtLeast(0).toLong() * 1024L * 1024L
    }

    fun keyOf(vararg parts: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val raw = parts.joinToString("|")
        return md.digest(raw.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    suspend fun get(key: String): TtsAudio? = withContext(Dispatchers.IO) {
        val f = File(dir, "$key.bin")
        val meta = File(dir, "$key.meta")
        if (!f.exists() || !meta.exists()) return@withContext null
        runCatching {
            f.setLastModified(System.currentTimeMillis())
            TtsAudio(f.readBytes(), meta.readText().trim())
        }.getOrNull()
    }

    suspend fun put(key: String, audio: TtsAudio) = withContext(Dispatchers.IO) {
        runCatching {
            File(dir, "$key.bin").writeBytes(audio.bytes)
            File(dir, "$key.meta").writeText(audio.mimeType)
            trimIfNeeded()
        }
        Unit
    }

    private fun trimIfNeeded() {
        val files = dir.listFiles()?.filter { it.name.endsWith(".bin") } ?: return
        val total = files.sumOf { it.length() }
        if (total <= maxBytes) return
        // 按最后访问时间升序，删掉最旧的 25%
        val sorted = files.sortedBy { it.lastModified() }
        var freed = 0L
        val target = total - maxBytes * 3 / 4
        for (f in sorted) {
            if (freed >= target) break
            val k = f.nameWithoutExtension
            freed += f.length()
            f.delete()
            File(dir, "$k.meta").delete()
        }
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        dir.listFiles()?.forEach { it.delete() }
    }

    suspend fun sizeBytes(): Long = withContext(Dispatchers.IO) {
        dir.listFiles()?.sumOf { it.length() } ?: 0L
    }
}
