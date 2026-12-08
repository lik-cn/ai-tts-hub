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

    /** O(1) 查表：byId 在合成热路径上被反复调用，不能线性扫 */
    private val index: Map<String, TtsProvider> = all.associateBy { it.id }

    fun list(): List<TtsProvider> = all

    fun byId(id: String): TtsProvider? = index[id]

    fun require(id: String): TtsProvider =
        index[id] ?: throw IllegalArgumentException("未知厂商：$id")
}
