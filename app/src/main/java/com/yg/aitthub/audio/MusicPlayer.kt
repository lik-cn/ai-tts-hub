package com.yg.aitthub.audio

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import com.yg.aitthub.data.model.MusicTrack
import com.yg.aitthub.data.model.PlayMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.random.Random

/**
 * 音乐池播放器。
 *
 * 两种角色：
 * 1. 独立播放：用户主动点播放，按 随机/顺序/单曲 模式放歌
 * 2. 背景音乐：朗读或对话播讲时垫底，人声结束后停止
 *
 * 用 MediaPlayer 而非 ExoPlayer：只需放本地文件，不需要流式、
 * 不需要 DASH/HLS，MediaPlayer 足够且体积小。
 */
class MusicPlayer(private val context: Context) {

    private var player: MediaPlayer? = null
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    /** 当前曲目 */
    private val _current = MutableStateFlow<MusicTrack?>(null)
    val current: StateFlow<MusicTrack?> = _current.asStateFlow()

    /** 是否正在播放 */
    private val _playing = MutableStateFlow(false)
    val playing: StateFlow<Boolean> = _playing.asStateFlow()

    /** 播放进度 0..1 */
    private val _progress = MutableStateFlow(0f)
    val progress: StateFlow<Float> = _progress.asStateFlow()

    /** 是否作为背景音乐运行（区别于用户主动播放） */
    private val _asBackground = MutableStateFlow(false)
    val asBackground: StateFlow<Boolean> = _asBackground.asStateFlow()

    private var progressJob: Job? = null
    private var queue: List<MusicTrack> = emptyList()
    private var mode: PlayMode = PlayMode.SEQUENCE
    private var lastIndex = -1
    private var singlePlayed = 0
    private var volume: Float = 0.35f

    // ---------- 独立播放 ----------

    /**
     * 播放音乐池。
     * @param tracks 曲目列表
     * @param startAt 从哪一首开始（-1 表示按模式自动选）
     */
    fun playPool(
        tracks: List<MusicTrack>,
        mode: PlayMode,
        startAt: Int = -1,
        volume: Float = 0.35f,
    ) {
        if (tracks.isEmpty()) return
        queue = tracks
        this.mode = mode
        this.volume = volume
        _asBackground.value = false

        val index = when {
            startAt in tracks.indices -> startAt
            mode == PlayMode.RANDOM -> Random.nextInt(tracks.size)
            else -> 0
        }
        lastIndex = index
        singlePlayed = 0
        playTrack(tracks[index])
    }

    /** 上一首 / 下一首 */
    fun next() = advance(manual = true)
    fun previous() = advance(manual = false, backwards = true)

    private fun advance(manual: Boolean, backwards: Boolean = false) {
        if (queue.isEmpty()) return

        val nextIndex = when (mode) {
            PlayMode.SINGLE -> {
                if (manual) {
                    // 用户手动切，才真的换歌
                    (lastIndex + 1) % queue.size
                } else {
                    // 自动结束：重播同一首
                    lastIndex
                }
            }
            PlayMode.RANDOM -> {
                if (queue.size == 1) 0
                else {
                    var r: Int
                    var guard = 0
                    do {
                        r = Random.nextInt(queue.size)
                        guard++
                    } while (r == lastIndex && guard < 12)
                    r
                }
            }
            PlayMode.SEQUENCE -> {
                if (backwards) {
                    if (lastIndex - 1 < 0) queue.size - 1 else lastIndex - 1
                } else {
                    (lastIndex + 1) % queue.size
                }
            }
        }

        lastIndex = nextIndex
        playTrack(queue[nextIndex])
    }

    private fun playTrack(track: MusicTrack) {
        stopInternal()
        // 全局互斥：页面各自 new 了 MusicPlayer 时，先掐掉别的实例，
        // 否则两个 MediaPlayer 同时出声 = 几首歌一起放。
        activeInstance?.takeIf { it !== this }?.let { other ->
            runCatching { other.stop() }
        }
        activeInstance = this
        try {
            val p = MediaPlayer().apply {
                setDataSource(context, Uri.parse(track.uri))
                setVolume(volume, volume)
                setOnCompletionListener {
                    // 单曲模式：自动结束重播同一首；其他模式顺延下一首
                    advance(manual = false)
                }
                setOnErrorListener { _, _, _ ->
                    _playing.value = false
                    false
                }
                prepare()
                start()
            }
            player = p
            _current.value = track
            _playing.value = true
            startProgressLoop()
        } catch (e: Exception) {
            _playing.value = false
        }
    }

    // ---------- 背景音乐 ----------

    /**
     * 作为背景音乐启动。
     * 与独立播放的区别：音量压低、标记为 background、人声结束后由调用方 stop。
     */
    fun startAsBgm(
        tracks: List<MusicTrack>,
        mode: PlayMode,
        volume: Float,
    ) {
        if (tracks.isEmpty()) return
        queue = tracks
        this.mode = mode
        this.volume = volume
        _asBackground.value = true
        val index = if (mode == PlayMode.RANDOM) Random.nextInt(tracks.size) else 0
        lastIndex = index
        playTrack(tracks[index])
    }

    /** 调整音量（人声开始时压低，结束时恢复） */
    fun setVolume(v: Float) {
        volume = v.coerceIn(0f, 1f)
        runCatching { player?.setVolume(volume, volume) }
    }

    /** 淡出后停止，避免突兀 */
    fun fadeOutAndStop(steps: Int = 12, stepMs: Long = 60) {
        scope.launch {
            val start = volume
            for (i in 1..steps) {
                setVolume(start * (1f - i.toFloat() / steps))
                delay(stepMs)
            }
            stop()
        }
    }

    // ---------- 通用控制 ----------

    fun pause() {
        runCatching { player?.takeIf { it.isPlaying }?.pause() }
        _playing.value = false
    }

    fun resume() {
        runCatching { player?.start() }
        _playing.value = true
    }

    fun toggle() {
        if (_playing.value) pause() else resume()
    }

    fun stop() {
        stopInternal()
        _current.value = null
        _playing.value = false
        _progress.value = 0f
        _asBackground.value = false
    }

    private fun stopInternal() {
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

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (true) {
                val p = player ?: break
                runCatching {
                    val dur = p.duration
                    if (dur > 0) {
                        _progress.value = (p.currentPosition.toFloat() / dur).coerceIn(0f, 1f)
                    }
                }
                delay(500)
            }
        }
    }

    fun release() {
        stopInternal()
        if (activeInstance === this) activeInstance = null
        scope.cancel()
    }

    companion object {
        /** 当前真正在出声的实例。同一时刻只允许一个，避免叠加播放。 */
        @Volatile
        private var activeInstance: MusicPlayer? = null
    }
}
