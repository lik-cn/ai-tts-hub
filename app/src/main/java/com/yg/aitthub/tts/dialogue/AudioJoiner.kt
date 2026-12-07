package com.yg.aitthub.tts.dialogue

/**
 * 音频拼接器。
 *
 * 系统 TTS 和播放器最终都需要统一格式的音频，
 * 这里把多段 WAV/PCM 拼成一条完整 WAV。
 *
 * 只处理 PCM WAV（44 字节头 + 裸 PCM 数据）：
 * - 各段采样率不同时，用最近邻重采样统一到目标采样率
 * - 段间插入静音（默认 350ms）
 *
 * mp3 不在这里处理——需要解码器，交给调用方保证拿到 wav。
 */
object AudioJoiner {

    private const val HEADER_SIZE = 44
    private const val TARGET_RATE = 24000
    private const val SILENCE_MS = 350

    /**
     * 拼接多段音频。
     *
     * 关键修复：必须按 mime 判断格式。
     * mp3 是压缩数据，直接当 PCM 播放会产生呲呲噪音。
     * 这里遇到非 WAV/PCM 明确拒绝，而不是硬拼。
     *
     * @return 成功返回 WAV 字节，失败时 Result.failure 携带原因
     */
    fun joinWithResult(
        segments: List<com.yg.aitthub.tts.core.TtsAudio>,
        gapMs: Int = SILENCE_MS,
    ): Result<ByteArray> {
        if (segments.isEmpty()) return Result.failure(
            IllegalStateException("没有可拼接的音频")
        )

        val pcmParts = mutableListOf<ByteArray>()
        val rates = mutableListOf<Int>()

        for (seg in segments) {
            val mime = seg.mimeType.lowercase()
            when {
                mime.contains("wav") || mime.contains("pcm") -> {
                    val info = extractPcm(seg.bytes, mime)
                    if (info != null) {
                        pcmParts += info.first
                        rates += info.second
                    }
                }
                else -> {
                    // mp3/aac/opus 等压缩格式不能直接拼
                    return Result.failure(
                        IllegalStateException(
                            "厂商返回的是 $mime 压缩音频，无法直接拼接。" +
                            "请在 API 配置的高级参数里设置 format=wav（或 response_format=wav）。"
                        )
                    )
                }
            }
        }
        if (pcmParts.isEmpty()) {
            return Result.failure(IllegalStateException("没有可拼接的 PCM 数据"))
        }

        return Result.success(joinPcm(pcmParts, rates, gapMs))
    }

    /** 兼容旧签名：仅当能确认是 WAV/PCM 时使用 */
    fun join(segments: List<ByteArray>, gapMs: Int = SILENCE_MS): ByteArray? {
        if (segments.isEmpty()) return null
        val pcmParts = mutableListOf<ByteArray>()
        val rates = mutableListOf<Int>()
        for (seg in segments) {
            val info = extractPcm(seg, "audio/wav") ?: continue
            pcmParts += info.first
            rates += info.second
        }
        if (pcmParts.isEmpty()) return null
        return joinPcm(pcmParts, rates, gapMs)
    }

    private fun joinPcm(
        pcmParts: List<ByteArray>,
        rates: List<Int>,
        gapMs: Int,
    ): ByteArray {
        if (pcmParts.isEmpty()) return ByteArray(0)

        // 统一重采样到 TARGET_RATE（最近邻，够用且无依赖）
        val normalized = pcmParts.mapIndexed { i, pcm ->
            resample(pcm, rates[i], TARGET_RATE)
        }

        val silence = ByteArray(TARGET_RATE * gapMs / 1000 * 2) // 16bit mono = 2 bytes/sample
        val out = java.io.ByteArrayOutputStream()
        normalized.forEachIndexed { i, pcm ->
            out.write(pcm)
            if (i < normalized.lastIndex) out.write(silence)
        }

        return wrapWav(out.toByteArray(), TARGET_RATE, 1, 16)
    }

    /** 从 WAV 或裸 PCM 中取出 PCM 数据与采样率 */
    private fun extractPcm(bytes: ByteArray, mime: String = "audio/wav"): Pair<ByteArray, Int>? {
        if (bytes.size < 12) return null

        // 判断是否 RIFF/WAVE
        val isWav = bytes.size > 12 &&
                String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" &&
                String(bytes, 8, 4, Charsets.US_ASCII) == "WAVE"

        if (!isWav) {
            // 只有明确声明 pcm 且不是压缩格式时，才当裸 PCM
            if (mime.contains("pcm")) return bytes to TARGET_RATE
            return null
        }

        var offset = 12
        var sampleRate = TARGET_RATE
        var dataStart = -1
        var dataLen = 0

        while (offset + 8 <= bytes.size) {
            val id = String(bytes, offset, 4, Charsets.US_ASCII)
            val size = le32(bytes, offset + 4)
            when (id) {
                "fmt " -> {
                    if (offset + 8 + 8 <= bytes.size) {
                        sampleRate = le32(bytes, offset + 12)
                    }
                }
                "data" -> {
                    dataStart = offset + 8
                    dataLen = if (size > 0 && dataStart + size <= bytes.size) {
                        size
                    } else {
                        bytes.size - dataStart
                    }
                    break
                }
            }
            if (size <= 0) break
            offset += 8 + size + (size % 2)
        }

        if (dataStart < 0 || dataStart >= bytes.size) return null
        val pcm = bytes.copyOfRange(dataStart, dataStart + dataLen)
        return pcm to (if (sampleRate in 8000..48000) sampleRate else TARGET_RATE)
    }

    private fun le32(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or
                ((b[off + 1].toInt() and 0xFF) shl 8) or
                ((b[off + 2].toInt() and 0xFF) shl 16) or
                ((b[off + 3].toInt() and 0xFF) shl 24)

    /** 最近邻重采样，16bit 单声道 */
    private fun resample(pcm: ByteArray, fromRate: Int, toRate: Int): ByteArray {
        if (fromRate == toRate) return pcm
        val inSamples = pcm.size / 2
        if (inSamples == 0) return pcm
        val outSamples = (inSamples.toLong() * toRate / fromRate).toInt().coerceAtLeast(1)
        val out = ByteArray(outSamples * 2)

        for (i in 0 until outSamples) {
            val srcIdx = (i.toLong() * fromRate / toRate).toInt().coerceIn(0, inSamples - 1)
            val lo = pcm[srcIdx * 2]
            val hi = pcm[srcIdx * 2 + 1]
            out[i * 2] = lo
            out[i * 2 + 1] = hi
        }
        return out
    }

    /** 生成标准 44 字节 WAV 头 */
    fun wrapWav(pcm: ByteArray, sampleRate: Int, channels: Int, bitsPerSample: Int): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val dataSize = pcm.size
        val totalSize = dataSize + 36

        val header = ByteArray(HEADER_SIZE)
        fun putStr(off: Int, s: String) {
            s.toByteArray(Charsets.US_ASCII).copyInto(header, off)
        }
        fun put32(off: Int, v: Int) {
            header[off] = (v and 0xFF).toByte()
            header[off + 1] = ((v shr 8) and 0xFF).toByte()
            header[off + 2] = ((v shr 16) and 0xFF).toByte()
            header[off + 3] = ((v shr 24) and 0xFF).toByte()
        }
        fun put16(off: Int, v: Int) {
            header[off] = (v and 0xFF).toByte()
            header[off + 1] = ((v shr 8) and 0xFF).toByte()
        }

        putStr(0, "RIFF")
        put32(4, totalSize)
        putStr(8, "WAVE")
        putStr(12, "fmt ")
        put32(16, 16)              // fmt chunk size
        put16(20, 1)               // PCM
        put16(22, channels)
        put32(24, sampleRate)
        put32(28, byteRate)
        put16(32, blockAlign)
        put16(34, bitsPerSample)
        putStr(36, "data")
        put32(40, dataSize)

        return header + pcm
    }
}
