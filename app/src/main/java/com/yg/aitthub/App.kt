package com.yg.aitthub

import android.app.Application
import com.yg.aitthub.audio.AudioCache
import com.yg.aitthub.audio.ProductPlayer
import com.yg.aitthub.data.repo.ConfigRepository
import com.yg.aitthub.data.repo.ProductRepository
import com.yg.aitthub.tts.TtsEngine
import com.yg.aitthub.tts.dialogue.DialogueGenerator

/**
 * 全应用唯一的组合根。
 *
 * 生命周期 = 进程：这里持有的六个单例（repo/cache/engine/dialogue/products/productPlayer）
 * 在 [onCreate] 一次性装配，进程结束才释放。装配顺序有依赖：repo 先于所有消费者，
 * cache 先于 engine，engine 先于 dialogue，products 先于 productPlayer。
 *
 * 这里只做依赖装配，不放业务逻辑；新增全局单例必须在此登记，
 * 禁止在别的类里用 object 偷偷持有 Android Context。
 */
class App : Application() {

    lateinit var repo: ConfigRepository
        private set
    lateinit var cache: AudioCache
        private set
    lateinit var engine: TtsEngine
        private set
    lateinit var dialogue: DialogueGenerator
        private set
    lateinit var products: ProductRepository
        private set
    lateinit var productPlayer: ProductPlayer
        private set

    override fun onCreate() {
        super.onCreate()
        repo = ConfigRepository(this)
        cache = AudioCache(this)
        engine = TtsEngine(repo, cache)
        dialogue = DialogueGenerator(repo, engine, this)
        products = ProductRepository(this, repo)
        productPlayer = ProductPlayer(this, products)
    }
}
