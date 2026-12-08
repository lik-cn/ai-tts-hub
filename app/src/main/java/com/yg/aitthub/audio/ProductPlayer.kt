package com.yg.aitthub.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import com.yg.aitthub.data.model.FinishedAudio
import com.yg.aitthub.data.model.ProductPlayMode
import com.yg.aitthub.data.repo.ProductRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.random.Random

/**
 * 成品播放器。
 *
 * 音乐播放器形态：队列 + 播放/暂停 + 上一首/下一首 + 进度 + 循环模式。
 * 额外能力：调速（0.25..3.0，变速不变调）、定时关闭。
 *
 * 调速实现：把成品 WAV 解成 PCM → AudioMixer.timeStretch → 写临时 WAV → MediaPlayer 播。
 * 因为 Android 的 MediaPlayer.playbackParams 在部分机型上会变调，这里用 WSOLA 保证不变调。
 *
 * 由 App 持有单例，UI 与通知栏服务都操作同一个实例，避免两套状态。
 */
class ProductPlayer(
    private val context: Context,
    private val products: ProductRepository,
) {
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private var player: MediaPlayer? = null
    private var queue: List<FinishedAudio> = emptyList()
    private var currentIndex = -1
    private var tempFile: File? = null

    private val _current = MutableStateFlow<FinishedAudio?>(null)
    val current: StateFlow<FinishedAudio?> = _current.asStateFlow()

    private val _playing = MutableStateFlow(false)
    val playing: StateFlow<Boolean> = _playing.asStateFlow()

    private val _preparing = MutableStateFlow(false)
    val preparing: StateFlow<Boolean> = _preparing.asStateFlow()

    /** 播放进度 0..1 */
    private val _progress = MutableStateFlow(0f)
    val progress: StateFlow<Float> = _progress.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _speed = MutableStateFlow(1.0f)
    val speed: StateFlow<Float> = _speed.asStateFlow()

    private val _mode = MutableStateFlow(ProductPlayMode.SEQUENCE)
    val mode: StateFlow<ProductPlayMode> = _mode.asStateFlow()

    /** 定时剩余秒，0 = 未设定 */
    private val _sleepRemaining = MutableStateFlow(0)
    val sleepRemaining: StateFlow<Int> = _sleepRemaining.asStateFlow()

    private var progressJob: Job? = null
    private var sleepJob: Job? = null
    private var playedIndexes = mutableSetOf<Int>()

    /** 设置播放队列并开始播放指定项 */
    fun setQueue(list: List<FinishedAudio>, startIndex: Int = 0) {
        queue = list
        playedIndexes.clear()
        currentIndex = -1
        if (list.isNotEmpty()) {
            playAt(startIndex.coerceIn(list.indices))
        }
    }

    fun play() {
        if (queue.isEmpty()) return
        if (currentIndex < 0) {
            playAt(0)
        } else if (player != null) {
            runCatching { player?.start() }
            _playing.value = true
        }
    }

    fun pause() {
        runCatching { player?.takeIf { it.isPlaying }?.pause() }
        _playing.value = false
    }

    fun toggle() {
        if (_playing.value) pause() else play()
    }

    fun next() = skip(forward = true, manual = true)

    fun previous() = skip(forward = false, manual = true)

    private fun skip(forward: Boolean, manual: Boolean) {
        if (queue.isEmpty()) return
        val idx = when (_mode.value) {
            ProductPlayMode.SINGLE -> {
                if (manual) stepIndex(currentIndex, forward) else currentIndex
            }
            ProductPlayMode.RANDOM -> randomIndex()
            ProductPlayMode.SEQUENCE -> stepIndex(currentIndex, forward)
        }
        playAt(idx)
    }

    private fun stepIndex(from: Int, forward: Boolean): Int {
        if (queue.size <= 1) return 0
        return if (forward) {
            if (from + 1 >= queue.size) 0 else from + 1
        } else {
            if (from - 1 < 0) queue.size - 1 else from - 1
        }
    }

    private fun randomIndex(): Int {
        if (queue.size <= 1) return 0
        val remaining = queue.indices.filterNot { playedIndexes.contains(it) }
        if (remaining.isEmpty()) {
            playedIndexes.clear()
            return Random.nextInt(queue.size)
        }
        return remaining.random()
    }

    /** 播指定下标（变速处理在后台线程） */
    private fun playAt(index: Int, autoPlay: Boolean = true) {
        if (index !in queue.indices) return
        releasePlayer()
        currentIndex = index
        playedIndexes += index
        val item = queue[index]
        _current.value = item
        _preparing.value = true
        _playing.value = false
        _progress.value = 0f
        _positionMs.value = 0L
        _durationMs.value = item.durationMs

        scope.launch {
            val prepared = withContext(Dispatchers.IO) { prepareDataSource(item) }
            if (!prepared) {
                _preparing.value = false
                return@launch
            }
            _preparing.value = false
            if (autoPlay) {
                val mp = player ?: return@launch
                runCatching { mp.start() }
                _playing.value = true
                startProgressLoop()
            }
        }
    }

    /** 把成品 WAV 按当前速度处理成临时文件，返回是否成功 */
    private fun prepareDataSource(item: FinishedAudio): Boolean {
        val file = products.fileOf(item)
        if (!file.exists()) return false
        return try {
            val bytes = file.readBytes()
            val pcm = AudioMixer.wavToPcm(bytes) ?: return false
            val out = if (_speed.value in 0.98f..1.02f) {
                pcm
            } else {
                AudioMixer.timeStretch(pcm, _speed.value)
            }
            tempFile?.let { runCatching { it.delete() } }
            val tmp = File(context.cacheDir, "product_play_${System.currentTimeMillis()}.wav")
            FileOutputStream(tmp).use { it.write(AudioMixer.toWav(out)) }
            tempFile = tmp

            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setOnCompletionListener { onTrackComplete() }
                setOnErrorListener { _, _, _ -> onTrackError(); true }
                setDataSource(tmp.absolutePath)
                prepare() // 后台线程调用，安全
            }
            player = mp
            _durationMs.value = (out.size / AudioMixer.TARGET_RATE * 1000L)
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun onTrackComplete() {
        _playing.value = false
        // 定时到点时不自动切下一首
        if (_sleepRemaining.value == 0) {
            skip(forward = true, manual = false)
        }
    }

    private fun onTrackError() {
        _playing.value = false
        _preparing.value = false
    }

    fun seekTo(ratio: Float) {
        val mp = player ?: return
        val dur = mp.duration.takeIf { it > 0 } ?: return
        runCatching { mp.seekTo((dur * ratio.coerceIn(0f, 1f)).toInt()) }
    }

    /**
     * 调整速度：会重新准备当前曲目（从头播），这是变速不变调的代价。
     * 保持原来的播放/暂停状态，不用猜时间延迟。
     */
    fun setSpeed(value: Float) {
        val v = value.coerceIn(0.25f, 3.0f)
        if (v == _speed.value) return
        _speed.value = v
        if (currentIndex >= 0) {
            playAt(currentIndex, autoPlay = _playing.value)
        }
    }

    fun setMode(m: ProductPlayMode) {
        _mode.value = m
        playedIndexes.clear()
        if (currentIndex >= 0) playedIndexes += currentIndex
    }

    /** 设置定时（秒）。0 = 取消 */
    fun setSleepTimer(seconds: Int) {
        sleepJob?.cancel()
        _sleepRemaining.value = seconds.coerceAtLeast(0)
        if (seconds <= 0) return
        sleepJob = scope.launch {
            var left = seconds
            while (left > 0) {
                delay(1000)
                left--
                _sleepRemaining.value = left
            }
            pause()
        }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (true) {
                val mp = player ?: break
                runCatching {
                    val dur = mp.duration
                    val pos = mp.currentPosition
                    if (dur > 0) {
                        _progress.value = (pos.toFloat() / dur).coerceIn(0f, 1f)
                        _positionMs.value = pos.toLong()
                        _durationMs.value = dur.toLong()
                    }
                }
                delay(400)
            }
        }
    }

    private fun releasePlayer() {
        progressJob?.cancel()
        progressJob = null
        runCatching {
            player?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        }
        player = null
    }

    fun stop() {
        releasePlayer()
        tempFile?.let { runCatching { it.delete() } }
        tempFile = null
        sleepJob?.cancel()
        _sleepRemaining.value = 0
        _playing.value = false
        _preparing.value = false
        _progress.value = 0f
        _current.value = null
        currentIndex = -1
    }

    fun hasQueue(): Boolean = queue.isNotEmpty()
}
