package com.yg.aitthub.audio

import android.media.MediaPlayer
import com.yg.aitthub.tts.core.TtsAudio
import java.io.File
import java.io.FileOutputStream

/**
 * 试听播放器。把合成字节写入临时文件后交给 MediaPlayer
 * （MediaPlayer 无法直接播内存字节，用文件最稳，且能 seek/暂停）。
 */
class PreviewPlayer(private val cacheDir: File) {

    private var player: MediaPlayer? = null
    private var currentFile: File? = null

    var isPlaying: Boolean = false
        private set

    fun play(audio: TtsAudio, onDone: () -> Unit) {
        stop()
        val ext = when {
            audio.mimeType.contains("wav") -> "wav"
            audio.mimeType.contains("opus") -> "opus"
            audio.mimeType.contains("aac") -> "aac"
            audio.mimeType.contains("pcm") -> "pcm"
            else -> "mp3"
        }
        val f = File(cacheDir, "preview.${System.currentTimeMillis()}.$ext")
        FileOutputStream(f).use { it.write(audio.bytes) }
        currentFile = f

        player = MediaPlayer().apply {
            setDataSource(f.absolutePath)
            setOnCompletionListener {
                this@PreviewPlayer.isPlaying = false
                onDone()
            }
            setOnErrorListener { _, _, _ ->
                this@PreviewPlayer.isPlaying = false
                onDone()
                true
            }
            prepare()
            start()
        }
        isPlaying = true
    }

    fun pause() {
        player?.let {
            if (it.isPlaying) {
                it.pause()
                isPlaying = false
            }
        }
    }

    fun resume() {
        player?.let {
            it.start()
            isPlaying = true
        }
    }

    fun stop() {
        player?.let {
            runCatching { if (it.isPlaying) it.stop() }
            runCatching { it.release() }
        }
        player = null
        isPlaying = false
        currentFile?.delete()
        currentFile = null
    }
}
