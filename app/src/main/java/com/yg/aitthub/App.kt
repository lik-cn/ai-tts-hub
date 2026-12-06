package com.yg.aitthub

import android.app.Application
import com.yg.aitthub.audio.AudioCache
import com.yg.aitthub.data.repo.ConfigRepository
import com.yg.aitthub.tts.TtsEngine

class App : Application() {

    lateinit var repo: ConfigRepository
        private set
    lateinit var cache: AudioCache
        private set
    lateinit var engine: TtsEngine
        private set

    override fun onCreate() {
        super.onCreate()
        repo = ConfigRepository(this)
        cache = AudioCache(this)
        engine = TtsEngine(repo, cache)
    }
}
