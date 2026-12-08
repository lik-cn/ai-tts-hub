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
    lateinit var dialogue: com.yg.aitthub.tts.dialogue.DialogueGenerator
        private set
    lateinit var products: com.yg.aitthub.data.repo.ProductRepository
        private set
    lateinit var productPlayer: com.yg.aitthub.audio.ProductPlayer
        private set

    override fun onCreate() {
        super.onCreate()
        repo = ConfigRepository(this)
        cache = AudioCache(this)
        engine = TtsEngine(repo, cache)
        dialogue = com.yg.aitthub.tts.dialogue.DialogueGenerator(repo, engine, this)
        products = com.yg.aitthub.data.repo.ProductRepository(this, repo)
        productPlayer = com.yg.aitthub.audio.ProductPlayer(this, products)
    }
}
