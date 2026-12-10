package com.yg.aitthub.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.File

/**
 * 音频混音器：把背景音乐/音效解码成 PCM，与人声混合。
 *
 * 用于：
 * - 对话播讲：人声 + 背景音乐 + AI 分配的音效
 * - 本地 HTTP 服务：朗读音频 + 背景音乐
 *
 * 解码用 MediaCodec（系统自带），不需要额外依赖。
 * 输出统一为 16bit / 单声道 / 24kHz PCM。
 */
object AudioMixer {

    const val TARGET_RATE = 24000

    /**
     * 把音频文件解码成 16bit mono PCM。
     * @param pathOrUri 本地文件路径或 content:// URI
     */
    fun decodeToPcm(context: Context, pathOrUri: String): ShortArray? {
        var extractor: MediaExtractor? = null
        var codec: MediaCodec? = null
        return try {
            val ex = MediaExtractor().also { extractor = it }
            val uri = if (pathOrUri.startsWith("/")) {
                Uri.fromFile(File(pathOrUri))
            } else Uri.parse(pathOrUri)
            ex.setDataSource(context, uri, null)

            var audioTrack = -1
            for (i in 0 until ex.trackCount) {
                val fmt = ex.getTrackFormat(i)
                if (fmt.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    audioTrack = i
                    break
                }
            }
            if (audioTrack < 0) return null

            ex.selectTrack(audioTrack)
            val format = ex.getTrackFormat(audioTrack)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            // 边界：采样率/声道数非法时 MediaCodec 解码可能产出空缓冲或抛异常，
            // 这里给安全默认值，避免后续 resample/声道合并出现除零或越界。
            val srcRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE).takeIf { it > 0 }
                ?: TARGET_RATE
            val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)

            val dec = MediaCodec.createDecoderByType(mime).also { codec = it }
            dec.configure(format, null, null, 0)
            dec.start()

            // 用可增长的 ShortArray 累积，而不是 mutableListOf<Short>：
            // 后者会把每个采样装箱成 Short 对象，几分钟音频就是几十万个对象，
            // 低端机很容易 OOM。累积结构内部只有一份原始数组。
            val out = ShortAccumulator()
            val bufferInfo = MediaCodec.BufferInfo()
            var sawInputEOS = false
            var sawOutputEOS = false
            val timeout = 10_000L

            while (!sawOutputEOS) {
                if (!sawInputEOS) {
                    val inIndex = dec.dequeueInputBuffer(timeout)
                    if (inIndex >= 0) {
                        val buf = dec.getInputBuffer(inIndex) ?: break
                        buf.clear()
                        val size = ex.readSampleData(buf, 0)
                        if (size < 0) {
                            dec.queueInputBuffer(
                                inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            sawInputEOS = true
                        } else {
                            dec.queueInputBuffer(inIndex, 0, size, ex.sampleTime, 0)
                            ex.advance()
                        }
                    }
                }

                val outIndex = dec.dequeueOutputBuffer(bufferInfo, timeout)
                if (outIndex >= 0) {
                    val outBuf = dec.getOutputBuffer(outIndex)
                    if (outBuf != null) {
                        // 边界：size 必须是非负偶数，且 offset+size 不越界，
                        // 否则 asShortBuffer().get() 会抛异常或读到脏数据。
                        val validSize = bufferInfo.size
                            .takeIf { it >= 2 && it % 2 == 0 }
                            ?.coerceAtMost(outBuf.capacity() - bufferInfo.offset.coerceAtLeast(0))
                            ?: 0
                        if (validSize > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + validSize)
                            val s = ShortArray(validSize / 2)
                            outBuf.asShortBuffer().get(s)
                            // 重采样到目标采样率（最近邻）
                            val resampled = resampleShorts(s, srcRate, TARGET_RATE)
                            // 立体声 → 单声道
                            if (channels >= 2) {
                                var i = 0
                                while (i < resampled.size) {
                                    val l = resampled[i].toInt()
                                    val r = resampled.getOrElse(i + 1) { resampled[i] }.toInt()
                                    out.add(((l + r) / 2).toShort())
                                    i += 2
                                }
                            } else {
                                out.addAll(resampled)
                            }
                        }
                    }
                    dec.releaseOutputBuffer(outIndex, false)
                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        sawOutputEOS = true
                    }
                } else if (outIndex == MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED) {
                    // 缓冲区变了由 getOutputBuffer(index) 自动适配，无需处理
                }
            }

            return out.toShortArray()
        } catch (e: Exception) {
            null
        } finally {
            // 无论成功/失败/中途 return，都必须释放底层解码器，否则连续试听会耗尽 MediaCodec 实例。
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor?.release() }
        }
    }

    /** 可增长的 Short 累积器，避免逐采样装箱。 */
    private class ShortAccumulator(initialCapacity: Int = 4096) {
        private var data = ShortArray(initialCapacity)
        private var size = 0

        fun add(value: Short) {
            ensureCapacity(size + 1)
            data[size++] = value
        }

        fun addAll(values: ShortArray) {
            ensureCapacity(size + values.size)
            values.copyInto(data, size)
            size += values.size
        }

        private fun ensureCapacity(needed: Int) {
            if (needed <= data.size) return
            var cap = data.size
            while (cap < needed) cap = if (cap > Int.MAX_VALUE / 2) Int.MAX_VALUE else cap * 2
            data = data.copyOf(cap)
        }

        fun toShortArray(): ShortArray = data.copyOf(size)
    }

    /**
     * 混合 PCM 轨道。
     * @param tracks 每条轨道 = (pcm, gain)，gain 0..1
     * @return 混合后的 PCM（时长取最长轨道）
     */
    fun mix(tracks: List<Pair<ShortArray, Float>>): ShortArray {
        if (tracks.isEmpty()) return ShortArray(0)
        val maxLen = tracks.maxOf { it.first.size }
        val out = ShortArray(maxLen)

        for (i in 0 until maxLen) {
            var sum = 0.0
            for ((pcm, gain) in tracks) {
                if (i < pcm.size) {
                    sum += pcm[i].toDouble() * gain.coerceIn(0f, 1f)
                }
            }
            // 防止削波
            out[i] = sum.coerceIn(-32768.0, 32767.0).toInt().toShort()
        }
        return out
    }

    /**
     * 在指定位置插入音效并混合。
     *
     * offsetMs > 0：音效在台词开始后 N 毫秒响起（与台词重叠）
     * offsetMs = 0：音效与台词同时开始
     * offsetMs < 0：音效先响 |N| 毫秒，人声整体后移 |N| 毫秒
     *               —— 这才是真正的「提前」，用于「外面打雷了」这类引用已发生声音的场景
     *
     * @return 混合后的 PCM，长度可能比 voice 长（提前场景）
     */
    fun overlayAt(
        voice: ShortArray,
        effect: ShortArray,
        offsetMs: Int,
        effectGain: Float = 0.5f,
    ): ShortArray {
        val samplesPerMs = TARGET_RATE / 1000

        if (offsetMs < 0) {
            // 提前：音效从 0 开始，人声后移 |offsetMs|
            // 边界：offsetMs 极小（Int.MIN_VALUE）取负会溢出成负数，导致 ShortArray(负数) 崩溃。
            val leadSamples = (-offsetMs.toLong() * samplesPerMs)
                .coerceAtLeast(0L)
                .coerceAtMost(Int.MAX_VALUE.toLong() / 2)
                .toInt()
            val out = ShortArray(leadSamples + maxOf(voice.size, effect.size))
            // 音效铺在前段
            for (i in effect.indices) {
                out[i] = (effect[i].toDouble() * effectGain.coerceIn(0f, 1f))
                    .coerceIn(-32768.0, 32767.0).toInt().toShort()
            }
            // 人声后移叠加（如果音效还没结束，会重叠）
            for (i in voice.indices) {
                val pos = leadSamples + i
                if (pos >= out.size) break
                val e = if (pos < effect.size) {
                    effect[pos].toDouble() * effectGain.coerceIn(0f, 1f)
                } else 0.0
                val v = voice[i].toDouble()
                out[pos] = (v + e).coerceIn(-32768.0, 32767.0).toInt().toShort()
            }
            return out
        }

        // 同步或延后：音效从 offsetMs 处开始
        // 边界：offsetMs 很大时乘法溢出会变成负数，进而 out[pos] 越界；夹紧到安全上限即可。
        val start = (offsetMs.toLong() * samplesPerMs).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val out = voice.copyOf()
        for (i in effect.indices) {
            val pos = start + i
            if (pos >= out.size) break
            val e = effect[i].toDouble() * effectGain.coerceIn(0f, 1f)
            val v = out[pos].toDouble()
            out[pos] = (v + e).coerceIn(-32768.0, 32767.0).toInt().toShort()
        }
        return out
    }

    /**
     * 时间伸缩（WSOLA）：改变语速但不变调。
     *
     * 为什么需要它：MultiTTS 转发器的 /forward 接口虽然收 speed/volume/pitch，
     * 但实测被完全忽略（speed=0 与 speed=100 返回的音频时长、字节数一致），
     * 所以语速只能在本地用 DSP 补偿。
     *
     * @param factor > 1 加快（时长变短），< 1 放慢（时长变长），1.0 原样返回
     */
    fun timeStretch(src: ShortArray, factor: Float): ShortArray {
        if (src.isEmpty() || factor <= 0f) return src
        if (factor in 0.98f..1.02f) return src

        val n = 1024                                      // 分析窗长
        val hs = n / 2                                    // 合成跳距（输出步进，固定）
        // 分析跳距必须 = hs × factor，不是 hs / factor。
        //
        // 推导：每合成一帧（输出 hs 个采样），输入前进 ha 个采样。
        // 总输出长度 ≈ 源长度 × hs / ha，要让输出时长 = 源时长 / factor，
        // 则需 ha = hs × factor。
        //
        // 之前写成 hs / factor，方向正好相反：
        // 0.5x（放慢）时 ha 翻倍，输入很快读不完、输出窗只填了 1/4，
        // 剩下全是静音 —— 用户听到"调慢反而像快进后卡住"。
        val ha = (hs * factor).toInt().coerceAtLeast(1)   // 分析跳距
        val tol = n / 4                                   // 相似度搜索容差

        // Hann 窗
        val win = FloatArray(n) { i ->
            (0.5 - 0.5 * kotlin.math.cos(2.0 * Math.PI * i / n)).toFloat()
        }

        val targetLen = (src.size / factor).toInt().coerceAtLeast(1)
        val out = ShortArray(targetLen)

        // 只保留一个窗长的累加缓冲，按 hs 滑动复用。
        // 整段缓冲对几分钟的文本要几十 MB，低端机会 OOM。
        val acc = FloatArray(n)
        val wsum = FloatArray(n)
        var base = 0

        var prev: ShortArray? = null
        var k = 0
        var pos = 0

        while (pos + n + tol < src.size) {
            // 在 pos 附近找与上一帧尾部最相似的起点，保证相位连续
            var best = pos
            val p = prev
            if (p != null) {
                var bestScore = Long.MIN_VALUE
                var d = -tol
                while (d <= tol) {
                    val c = pos + d
                    if (c < 0 || c + hs >= src.size) { d += 4; continue }
                    var s = 0L
                    var i = 0
                    while (i < hs) {
                        s += src[c + i].toLong() * p[i].toLong()
                        i += 4
                    }
                    if (s > bestScore) { bestScore = s; best = c }
                    d += 4
                }
            }

            val outBase = k * hs
            // 缓冲窗口跟不上了：先把前面已定稿的部分吐出，再把缓冲左移
            val shift = outBase - base
            if (shift > 0) {
                for (i in 0 until shift) {
                    val o = base + i
                    if (o >= targetLen) break
                    val w = wsum[i]
                    out[o] = (if (w > 1e-6f) acc[i] / w else 0f)
                        .coerceIn(-32768f, 32767f).toInt().toShort()
                }
                val keep = n - shift
                for (j in 0 until keep) {
                    acc[j] = acc[j + shift]
                    wsum[j] = wsum[j + shift]
                }
                for (j in keep until n) {
                    acc[j] = 0f
                    wsum[j] = 0f
                }
                base = outBase
            }

            for (i in 0 until n) {
                acc[i] += src[best + i] * win[i]
                wsum[i] += win[i]
            }

            prev = ShortArray(hs) { src[minOf(best + hs + it, src.size - 1)] }
            k++
            pos += ha
        }

        // 收尾：把缓冲里剩下的全部写出
        for (i in 0 until n) {
            val o = base + i
            if (o >= targetLen) break
            val w = wsum[i]
            out[o] = (if (w > 1e-6f) acc[i] / w else 0f)
                .coerceIn(-32768f, 32767f).toInt().toShort()
        }
        return out
    }

    /** 线性增益（就地生成新数组），用于本地补偿厂商忽略的音量参数 */
    fun applyGain(src: ShortArray, gain: Float): ShortArray {
        if (gain == 1f) return src
        val g = gain.coerceIn(0f, 2f)
        val out = ShortArray(src.size)
        for (i in src.indices) {
            out[i] = (src[i] * g).coerceIn(-32768f, 32767f).toInt().toShort()
        }
        return out
    }

    /** 把 PCM 转成 WAV 字节 */
    fun toWav(pcm: ShortArray): ByteArray {
        // 边界：WAV 头用 32bit 无符号长度字段，超过 4GiB 会回绕成错误时长。
        // 用 Long 计算并在溢出前夹紧，避免分配超大数组。
        val dataSize = pcm.size.toLong() * 2L
        require(dataSize <= Int.MAX_VALUE - 44L) { "PCM 过大，无法封装为 WAV" }
        val out = ByteArray(44 + dataSize.toInt())
        fun putStr(off: Int, s: String) = s.toByteArray(Charsets.US_ASCII).copyInto(out, off)
        fun put32(off: Int, v: Int) {
            out[off] = (v and 0xFF).toByte()
            out[off + 1] = ((v shr 8) and 0xFF).toByte()
            out[off + 2] = ((v shr 16) and 0xFF).toByte()
            out[off + 3] = ((v shr 24) and 0xFF).toByte()
        }
        fun put16(off: Int, v: Int) {
            out[off] = (v and 0xFF).toByte()
            out[off + 1] = ((v shr 8) and 0xFF).toByte()
        }
        putStr(0, "RIFF")
        put32(4, dataSize.toInt() + 36)
        putStr(8, "WAVE")
        putStr(12, "fmt ")
        put32(16, 16)
        put16(20, 1)      // PCM
        put16(22, 1)      // mono
        put32(24, TARGET_RATE)
        put32(28, TARGET_RATE * 2)
        put16(32, 2)
        put16(34, 16)
        putStr(36, "data")
        put32(40, dataSize.toInt())
        for (i in pcm.indices) {
            val b = pcm[i].toInt()
            out[44 + i * 2] = (b and 0xFF).toByte()
            out[45 + i * 2] = ((b shr 8) and 0xFF).toByte()
        }
        return out
    }

    /** WAV 字节 → PCM（复用 AudioJoiner 的逻辑思路） */
    fun wavToPcm(bytes: ByteArray): ShortArray? {
        if (bytes.size < 44) return null
        var offset = 12
        var dataStart = -1
        var dataLen = 0
        while (offset + 8 <= bytes.size) {
            val id = String(bytes, offset, 4, Charsets.US_ASCII)
            val size = le32(bytes, offset + 4)
            if (id == "data") {
                dataStart = offset + 8
                dataLen = minOf(size, bytes.size - dataStart)
                break
            }
            if (size <= 0) break
            offset += 8 + size + (size % 2)
        }
        if (dataStart < 0) return null
        // 边界：dataLen 为奇数时最后一字节不成采样，向下取整；dataStart 可能被畸形头推到文件外。
        val safeDataLen = (dataLen / 2) * 2
        if (safeDataLen <= 0 || dataStart + safeDataLen > bytes.size) return null
        val out = ShortArray(safeDataLen / 2)
        for (i in out.indices) {
            val lo = bytes[dataStart + i * 2].toInt() and 0xFF
            val hi = bytes[dataStart + i * 2 + 1].toInt() and 0xFF
            out[i] = (lo or (hi shl 8)).toShort()
        }
        val rate = le32(bytes, 24).takeIf { it > 0 } ?: TARGET_RATE
        return resampleShorts(out, rate, TARGET_RATE)
    }

    private fun le32(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or
                ((b[off + 1].toInt() and 0xFF) shl 8) or
                ((b[off + 2].toInt() and 0xFF) shl 16) or
                ((b[off + 3].toInt() and 0xFF) shl 24)

    /** 公开的重采样入口（变采样率，用于本地变调） */
    fun resample(src: ShortArray, fromRate: Int, toRate: Int): ShortArray =
        resampleShorts(src, fromRate, toRate)

    /** 估算 WAV 时长（毫秒），用于成品元数据 */
    fun wavDurationMs(bytes: ByteArray): Long {
        if (bytes.size < 44) return 0L
        var off = 12
        while (off + 8 <= bytes.size) {
            val id = String(bytes, off, 4, Charsets.US_ASCII)
            val size = le32(bytes, off + 4)
            if (id == "data") {
                val rate = le32(bytes, 24).takeIf { it > 0 } ?: TARGET_RATE
                val ch = bytes[22].toInt() and 0xFF
                val bits = bytes[34].toInt() and 0xFF
                val bytesPerSec = rate * ch * (bits / 8)
                return if (bytesPerSec > 0) size * 1000L / bytesPerSec else 0L
            }
            if (size <= 0) break
            off += 8 + size + (size % 2)
        }
        return 0L
    }

    private fun resampleShorts(src: ShortArray, fromRate: Int, toRate: Int): ShortArray {
        if (src.isEmpty() || fromRate == toRate || fromRate <= 0 || toRate <= 0) return src
        // 边界：用 Long 算长度，防止极端采样率下 Int 溢出成负数导致 ShortArray(负数)。
        val outSize = (src.size.toLong() * toRate / fromRate)
            .coerceAtMost(Int.MAX_VALUE.toLong()).toInt().coerceAtLeast(1)
        val out = ShortArray(outSize)
        for (i in 0 until outSize) {
            val srcIdx = (i.toLong() * fromRate / toRate).toInt().coerceIn(0, src.size - 1)
            out[i] = src[srcIdx]
        }
        return out
    }
}
