package com.yg.aitthub.tts

import com.yg.aitthub.tts.core.TtsProvider
import com.yg.aitthub.tts.providers.CosyVoiceProvider
import com.yg.aitthub.tts.providers.FishAudioProvider
import com.yg.aitthub.tts.providers.MiMoProvider
import com.yg.aitthub.tts.providers.MultiTtsProvider
import com.yg.aitthub.tts.providers.OpenAiCompatProvider

/**
 * 厂商注册表。新增厂商只需在此加一行，不动其他任何代码（需求 5.6）。
 */
object ProviderRegistry {

    private val all: List<TtsProvider> = listOf(
        MiMoProvider(),
        FishAudioProvider(),
        CosyVoiceProvider(),
        OpenAiCompatProvider(),
        MultiTtsProvider(),
    )

    fun list(): List<TtsProvider> = all

    fun byId(id: String): TtsProvider? = all.firstOrNull { it.id == id }

    fun require(id: String): TtsProvider =
        byId(id) ?: throw IllegalArgumentException("未知厂商：$id")
}
