package com.yg.aitthub.audio

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.MediaPlayer
import com.yg.aitthub.data.model.FinishedAudio
import com.yg.aitthub.data.model.ProductPlayMode
import com.yg.aitthub.data.repo.ProductRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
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

    /**
     * 进度持久化：只记「条目 id -> 内容进度比例(0..1)」，放应用私有偏好。
     * 存比例而非绝对毫秒，是为了变速后仍能恢复到同一内容位置（变速会改变临时文件时长）。
     * 用 apply() 异步写、且只在低频节点写，避免卡 UI 线程、避免每 400ms 频繁落盘。
     */
    private val progressPrefs: SharedPreferences by lazy {
        context.getSharedPreferences("product_play_progress", Context.MODE_PRIVATE)
    }

    private fun saveProgress(item: FinishedAudio, ratio: Float) {
        runCatching {
            progressPrefs.edit().putFloat(item.id, ratio.coerceIn(0f, 1f)).apply()
        }
    }

    private fun savedProgress(item: FinishedAudio): Float =
        runCatching { progressPrefs.getFloat(item.id, 0f) }.getOrDefault(0f)

    /** 当前内容进度比例：优先取真实播放器，准备中/无播放器时回落到已发布的 StateFlow。 */
    private fun currentRatio(): Float {
        val mp = player
        if (mp != null) {
            runCatching {
                val d = mp.duration
                if (d > 0) return (mp.currentPosition.toFloat() / d).coerceIn(0f, 1f)
            }
        }
        return _progress.value.coerceIn(0f, 1f)
    }

    /** 队列只读快照：toList() 复制一份，调用方改动不影响播放器内部队列。 */
    fun queueSnapshot(): List<FinishedAudio> = queue.toList()

    /** Keep the same item playing when other rows are removed or reordered. */
    fun removeFromQueue(ids: Set<String>) {
        if (ids.isEmpty()) return
        val currentId = _current.value?.id
        val playedIds = playedIndexes.mapNotNull { queue.getOrNull(it)?.id }.toSet()
        if (currentId != null && currentId in ids) stop()
        queue = queue.filterNot { it.id in ids }
        currentIndex = queue.indexOfFirst { it.id == currentId }
        playedIndexes = queue.indices.filterTo(mutableSetOf()) { queue[it].id in playedIds }
        val editor = progressPrefs.edit()
        ids.forEach { editor.remove(it) }
        editor.apply()
    }

    /**
     * 准备代次：每次 playAt/stop 都自增。
     *
     * prepareDataSource 在 IO 线程跑，切歌/调速/stop 时上一轮可能还没结束；
     * 若不加区分，旧任务完成后仍会 start() 并覆盖新曲目的状态（典型异步竞态）。
     * 回调时比对代次，只让最新一轮提交状态。
     */
    private var prepareGeneration = 0

    /** 一次成功准备的产物，先备齐再统一提交，避免中途污染 StateFlow。 */
    private data class PreparedTrack(
        val player: MediaPlayer,
        val tempFile: File,
        val durationMs: Long,
    )

    /** 设置播放队列并开始播放指定项 */
    fun setQueue(list: List<FinishedAudio>, startIndex: Int = 0) {
        // 换队列前先留住旧队列当前项的进度（此时 currentIndex 还指向旧队列）
        if (currentIndex in queue.indices) saveProgress(queue[currentIndex], currentRatio())
        queue = list
        playedIndexes.clear()
        currentIndex = -1
        if (list.isNotEmpty()) {
            playAt(startIndex.coerceIn(list.indices))
        }
    }

    fun play() {
        if (queue.isEmpty()) return
        when {
            currentIndex < 0 -> playAt(0)
            // 准备中：不能拿上一首的旧 player 去 start，否则会先响一声错的内容。
            // 准备完成后会自动按 autoPlay 启动，这里只需等待。
            _preparing.value -> return
            player != null -> {
                runCatching { player?.start() }
                _playing.value = true
                startProgressLoop()
            }
            // currentIndex 有效但播放器已被释放（如 prepare 失败）：重新准备当前项。
            else -> playAt(currentIndex)
        }
    }

    fun pause() {
        runCatching { player?.takeIf { it.isPlaying }?.pause() }
        _playing.value = false
        progressJob?.cancel()
        progressJob = null
        // 暂停会停掉进度循环，此刻位置最准确，顺手落盘（低频）
        if (currentIndex in queue.indices) saveProgress(queue[currentIndex], currentRatio())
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
        // 自动切换（manual=false，通常刚播完并已清零）不要再写回旧项末尾位置；
        // 手动 next/previous 则顺手保存当前进度。
        playAt(idx, saveCurrent = manual)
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
    private fun playAt(
        index: Int,
        autoPlay: Boolean = true,
        restoreRatio: Float? = null,
        saveCurrent: Boolean = true,
    ) {
        if (index !in queue.indices) return
        // 切歌/变速前的旧项进度先留住（currentIndex == index 时由调用方自行保存）
        if (saveCurrent && currentIndex in queue.indices && currentIndex != index) {
            saveProgress(queue[currentIndex], currentRatio())
        }
        val generation = ++prepareGeneration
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
            val result = withContext(Dispatchers.IO) { prepareDataSource(item) }
            // 只有最新一轮的准备结果可以提交；切歌/stop 后旧结果直接丢弃，
            // 并释放其资源，防止泄漏一个没人引用的 MediaPlayer。
            if (generation != prepareGeneration) {
                result?.let { releasePrepared(it) }
                return@launch
            }
            if (result == null) {
                _preparing.value = false
                onTrackError()
                return@launch
            }
            // 一次性提交：播放器、临时文件、时长。
            player = result.player
            tempFile = result.tempFile
            _durationMs.value = result.durationMs

            // 恢复进度：外部显式指定（变速保留位置）优先，否则读持久化。
            // seek 在 prepare 完成后、start 之前执行，暂停态下也能正确就位。
            val restored = restoreRatio ?: savedProgress(item)
            val prepareDur = result.player.duration.toLong().takeIf { it > 0L } ?: result.durationMs
            if (restored > 0f && restored < 1f && prepareDur > 0L) {
                val pos = (prepareDur * restored.toDouble()).toInt()
                runCatching { result.player.seekTo(pos) }
            }
            // 主动推一次状态：暂停时没有进度循环，seek 后 UI/通知栏不会自己刷新
            runCatching {
                val realDur = result.player.duration
                val pos = result.player.currentPosition
                if (realDur > 0) {
                    _progress.value = (pos.toFloat() / realDur).coerceIn(0f, 1f)
                    _positionMs.value = pos.toLong()
                    _durationMs.value = realDur.toLong()
                }
            }

            _preparing.value = false
            if (autoPlay) {
                runCatching { result.player.start() }
                _playing.value = true
                startProgressLoop()
            }
        }
    }

    /**
     * 把成品 WAV 按当前速度处理成临时文件。
     * 只负责准备、不改动任何共享状态或 StateFlow，返回产物由调用方按代次决定是否提交。
     */
    private fun prepareDataSource(item: FinishedAudio): PreparedTrack? {
        val file = products.fileOf(item)
        if (!file.exists()) return null
        return try {
            val bytes = file.readBytes()
            val pcm = AudioMixer.wavToPcm(bytes) ?: return null
            val out = if (_speed.value in 0.98f..1.02f) {
                pcm
            } else {
                AudioMixer.timeStretch(pcm, _speed.value)
            }
            val tmp = File(context.cacheDir, "product_play_${System.currentTimeMillis()}_${item.id}.wav")
            FileOutputStream(tmp).use { it.write(AudioMixer.toWav(out)) }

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
            PreparedTrack(mp, tmp, out.size.toLong() * 1000L / AudioMixer.TARGET_RATE)
        } catch (e: Exception) {
            null
        }
    }

    /** 释放一份未被提交的准备产物。 */
    private fun releasePrepared(prepared: PreparedTrack) {
        runCatching {
            if (prepared.player.isPlaying) prepared.player.stop()
            prepared.player.release()
        }
        runCatching { prepared.tempFile.delete() }
    }

    private fun onTrackComplete() {
        _playing.value = false
        // 播完清零：落盘 0 并即时推状态，切歌/单曲重播都从头开始
        if (currentIndex in queue.indices) saveProgress(queue[currentIndex], 0f)
        _progress.value = 0f
        _positionMs.value = 0L
        // 把底层播放器也拨回开头：否则 completion 后 currentPosition 仍在末尾，
        // 后续 stop()/pause() 经 currentRatio() 会把刚清零的进度又写回 ~1.0。
        runCatching { player?.seekTo(0) }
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
        val r = ratio.coerceIn(0f, 1f)
        val mp = player
        if (mp != null) {
            val dur = mp.duration.takeIf { it > 0 } ?: return
            val pos = (dur * r).toInt()
            runCatching { mp.seekTo(pos) }
            // 暂停时进度循环已取消，必须手动刷新 progress/positionMs
            _progress.value = pos.toFloat() / dur
            _positionMs.value = pos.toLong()
        } else {
            // 准备中还没有 player，先更新显示；prepare 完成后会用落盘比例精确 seek 并再次刷新
            _progress.value = r
            _positionMs.value = (durationMs.value * r).toLong()
        }
        // seek 是用户主动、低频操作，顺手落盘
        if (currentIndex in queue.indices) saveProgress(queue[currentIndex], r)
    }

    /**
     * 调整速度：重新准备当前曲目（WSOLA 变速不变调的代价），但保留当前内容位置
     * 与播放/暂停状态，不会因重播从头而跳进度。
     */
    fun setSpeed(value: Float) {
        val v = value.coerceIn(0.25f, 3.0f)
        if (v == _speed.value) return
        val wasPlaying = _playing.value
        val ratio = currentRatio()
        if (currentIndex in queue.indices) saveProgress(queue[currentIndex], ratio)
        _speed.value = v
        if (currentIndex >= 0) {
            playAt(currentIndex, autoPlay = wasPlaying, restoreRatio = ratio)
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
        // 播放器与临时文件是成对产物，播放器释放时旧临时文件也必须删，
        // 否则连续切歌会在 cacheDir 留下一串 product_play_*.wav。
        tempFile?.let { runCatching { it.delete() } }
        tempFile = null
    }

    fun stop() {
        // 释放前留住当前项进度，供下次进入同一条目恢复
        if (currentIndex in queue.indices) saveProgress(queue[currentIndex], currentRatio())
        // 让在途 prepare 失效：其回调发现代次不匹配会自行释放资源，不污染状态。
        prepareGeneration++
        releasePlayer()
        sleepJob?.cancel()
        sleepJob = null
        _sleepRemaining.value = 0
        _playing.value = false
        _preparing.value = false
        _progress.value = 0f
        _positionMs.value = 0L
        _current.value = null
        currentIndex = -1
    }

    /** 进程退出/宿主销毁时调用：取消全部协程并释放播放器。 */
    fun release() {
        stop()
        scope.cancel()
    }

    fun hasQueue(): Boolean = queue.isNotEmpty()
}
