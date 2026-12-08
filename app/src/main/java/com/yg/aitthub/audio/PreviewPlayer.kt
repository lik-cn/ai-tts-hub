package com.yg.aitthub.audio

import android.media.AudioAttributes
import android.media.MediaPlayer
import com.yg.aitthub.tts.core.TtsAudio
import java.io.File
import java.io.FileOutputStream

/**
 * 试听播放器。
 *
 * 把合成字节写入临时文件再交给 MediaPlayer —— MediaPlayer 无法直接播内存字节，
 * 用文件最稳，且能 seek / 暂停。
 *
 * 三个必须处理好的点：
 *
 * 1. 不要在 prepare() 上阻塞主线程。网络音频首帧解析可能几十毫秒到几百毫秒，
 *    同步 prepare 会让点击「播放」到出声之间出现明显空档 —— HIG 里这叫
 *    「响应断了」。用 prepareAsync + 回调。
 *
 * 2. 临时文件必须清理。原来只在 stop() 里删当前文件，用户连续试听十次
 *    就会在 cache 里留十个文件。现在开播前清掉上一轮的。
 *
 * 3. Android 17 的后台音频加固：应用不在有效生命周期时调用音频 API 会被
 *    静默静音（不抛异常）。所以播放必须在 Activity 可见时发起 —— 这里靠
 *    setAudioAttributes 声明用途为 MEDIA，并让调用方负责在可见时触发。
 */
class PreviewPlayer(private val cacheDir: File) {

    private var player: MediaPlayer? = null
    private var currentFile: File? = null

    /**
     * 播放状态。
     *
     * 用 MutableStateFlow 而不是普通 var：Compose 需要能观察到变化才会重组。
     * 普通属性改了界面不会更新，这是最容易被忽略的坑。
     */
    private val _isPlaying = kotlinx.coroutines.flow.MutableStateFlow(false)
    val isPlayingFlow: kotlinx.coroutines.flow.StateFlow<Boolean> = _isPlaying

    private val _isPreparing = kotlinx.coroutines.flow.MutableStateFlow(false)
    val isPreparingFlow: kotlinx.coroutines.flow.StateFlow<Boolean> = _isPreparing

    var isPlaying: Boolean
        get() = _isPlaying.value
        private set(v) { _isPlaying.value = v }

    /** 准备中（已发起异步 prepare，还没真正开声） */
    var isPreparing: Boolean
        get() = _isPreparing.value
        private set(v) { _isPreparing.value = v }

    fun play(audio: TtsAudio, onDone: () -> Unit) {
        stop()

        val ext = when {
            audio.mimeType.contains("wav") -> "wav"
            audio.mimeType.contains("opus") -> "opus"
            audio.mimeType.contains("aac") -> "aac"
            audio.mimeType.contains("pcm") -> "pcm"
            else -> "mp3"
        }
        val f = File(cacheDir, "preview_${System.currentTimeMillis()}.$ext")
        runCatching { FileOutputStream(f).use { it.write(audio.bytes) } }
        currentFile = f

        isPreparing = true
        player = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            setOnPreparedListener {
                // 准备完成才真正出声，避免主线程卡顿。
                // 这里必须显式写 this@PreviewPlayer：lambda 参数 it 是 MediaPlayer，
                // 直接写 isPlaying 会解析到 MediaPlayer 的只读同名属性上。
                this@PreviewPlayer.isPreparing = false
                runCatching { it.start() }
                this@PreviewPlayer.isPlaying = true
            }
            setOnCompletionListener {
                this@PreviewPlayer.isPlaying = false
                onDone()
            }
            setOnErrorListener { _, _, _ ->
                this@PreviewPlayer.isPlaying = false
                this@PreviewPlayer.isPreparing = false
                onDone()
                true
            }
            runCatching {
                setDataSource(f.absolutePath)
                prepareAsync()
            }.onFailure {
                this@PreviewPlayer.isPreparing = false
                this@PreviewPlayer.isPlaying = false
                onDone()
            }
        }
    }

    fun pause() {
        player?.let { mp ->
            runCatching {
                if (mp.isPlaying) {
                    mp.pause()
                    this@PreviewPlayer.isPlaying = false
                }
            }
        }
    }

    fun resume() {
        player?.let { mp ->
            runCatching {
                mp.start()
                this@PreviewPlayer.isPlaying = true
            }
        }
    }

    fun stop() {
        player?.let {
            runCatching { if (it.isPlaying) it.stop() }
            runCatching { it.release() }
        }
        player = null
        isPlaying = false
        isPreparing = false
        // 立刻删掉本轮临时文件，避免试听多次后堆积
        currentFile?.let { runCatching { it.delete() } }
        currentFile = null
    }
}
