package com.yg.aitthub.tts.dialogue

import com.yg.aitthub.data.model.DialogueLine
import com.yg.aitthub.data.model.DialogueProgress
import com.yg.aitthub.data.model.DialogueProject
import com.yg.aitthub.data.model.LlmConfig
import com.yg.aitthub.data.repo.ConfigRepository
import com.yg.aitthub.tts.TtsEngine
import com.yg.aitthub.tts.core.Emotion
import com.yg.aitthub.tts.core.TtsError
import com.yg.aitthub.tts.llm.LlmClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * 对话播讲编排器。
 *
 * 全流程：
 * 1. 长文本切片（TextChunker）
 * 2. 每片调 LLM 改写成 A/B 对话脚本（可断点续做）
 * 3. 解析脚本文本 → 台词列表
 * 4. 按说话人分配音色，逐条合成音频
 * 5. AudioJoiner 拼接成一条 WAV
 *
 * 设计要点：
 * - 每步都可取消（用户点取消立即停）
 * - 分片级断点：已完成的片缓存在内存，失败重试不重跑前面的
 * - 进度通过 StateFlow 暴露给 UI
 */
class DialogueGenerator(
    private val repo: ConfigRepository,
    private val engine: TtsEngine,
    private val llm: LlmClient = LlmClient(),
) {

    private val _progress = MutableStateFlow(DialogueProgress("空闲"))
    val progress: StateFlow<DialogueProgress> = _progress.asStateFlow()

    private val _script = MutableStateFlow<List<DialogueLine>>(emptyList())
    val script: StateFlow<List<DialogueLine>> = _script.asStateFlow()

    private val _result = MutableStateFlow<ByteArray?>(null)
    val result: StateFlow<ByteArray?> = _result.asStateFlow()

    /** 分片级断点缓存：chunkIndex -> 脚本行 */
    private val chunkCache = mutableMapOf<Int, List<DialogueLine>>()

    fun reset() {
        _progress.value = DialogueProgress("空闲")
        _script.value = emptyList()
        _result.value = null
        chunkCache.clear()
    }

    /**
     * 完整流程：文本 → 脚本 → 音频。
     *
     * @param project 项目配置（含两个音色）
     * @param sourceText 原文
     * @param llmConfig AI 服务配置
     * @param llmKey AI 服务 Key
     * @param onLine 每生成一句台词的回调（用于边生成边显示）
     */
    suspend fun generate(
        project: DialogueProject,
        sourceText: String,
        llmConfig: LlmConfig,
        llmKey: String,
        onLine: ((DialogueLine) -> Unit)? = null,
    ): ByteArray {
        reset()
        try {
            // ---- 阶段 1：切片 ----
            _progress.value = DialogueProgress("切分文本", 0, 0, "分析段落结构")
            val chunks = TextChunker.split(sourceText, project.chunkSize)
            if (chunks.isEmpty()) throw TtsError.BadRequest("文本为空")

            // ---- 阶段 2：逐片生成脚本 ----
            val allLines = mutableListOf<DialogueLine>()
            chunks.forEachIndexed { i, chunk ->
                currentCoroutineContext().ensureActive()

                _progress.value = DialogueProgress(
                    stage = "生成对话脚本",
                    current = i,
                    total = chunks.size,
                    detail = "第 ${i + 1}/${chunks.size} 片",
                )

                // 断点：这片已生成过就直接用
                val lines = chunkCache[chunk.index] ?: run {
                    val raw = llm.chat(
                        cfg = llmConfig,
                        apiKey = llmKey,
                        systemPrompt = SYSTEM_PROMPT,
                        userPrompt = buildUserPrompt(chunk.text, isFirst = i == 0, isLast = chunk.isLast),
                    )
                    val parsed = TextChunker.parseScript(raw)
                    if (parsed.isEmpty()) {
                        throw TtsError.Parse("第 ${i + 1} 片没有解析出对话，模型返回：${raw.take(200)}")
                    }
                    chunkCache[chunk.index] = parsed
                    parsed
                }

                allLines += lines
                lines.forEach { onLine?.invoke(it) }
                _script.value = allLines.toList()
            }

            if (allLines.isEmpty()) throw TtsError.Parse("没有生成任何对话内容")

            // ---- 阶段 3：双音色合成 ----
            val configA = repo.stateSnapshot().configs.firstOrNull { it.id == project.voiceAConfigId }
                ?: throw TtsError.BadRequest("主持人 A 的 API 配置不存在")
            val configB = repo.stateSnapshot().configs.firstOrNull { it.id == project.voiceBConfigId }
                ?: throw TtsError.BadRequest("主持人 B 的 API 配置不存在")
            val voiceA = repo.voicesFor(configA.id).firstOrNull { it.voiceId == project.voiceAVoiceId }
                ?: throw TtsError.BadRequest("主持人 A 的音色不存在")
            val voiceB = repo.voicesFor(configB.id).firstOrNull { it.voiceId == project.voiceBVoiceId }
                ?: throw TtsError.BadRequest("主持人 B 的音色不存在")

            val settingsA = repo.settingsFor(configA.id, voiceA.voiceId)
            val settingsB = repo.settingsFor(configB.id, voiceB.voiceId)
            val paramsA = engine.paramsOf(configA, voiceA, settingsA)
            val paramsB = engine.paramsOf(configB, voiceB, settingsB)

            val audioSegments = mutableListOf<com.yg.aitthub.tts.core.TtsAudio>()

            allLines.forEachIndexed { i, line ->
                currentCoroutineContext().ensureActive()

                _progress.value = DialogueProgress(
                    stage = "合成语音",
                    current = i,
                    total = allLines.size,
                    detail = "${line.speaker}：${line.text.take(20)}…",
                )

                val isA = line.speaker == "A"
                val cfg = if (isA) configA else configB
                val voice = if (isA) voiceA else voiceB
                val baseParams = if (isA) paramsA else paramsB

                // AI 选的情绪按厂商能力降级：
                // 支持 emotion → 直接传；支持 instructions → 翻译成自然语言；都不支持 → 忽略
                val caps = engine.providerOf(cfg).capabilities
                val aiEmotion = if (project.autoEmotion) Emotion.fromKey(line.emotionKey) else null
                val params = when {
                    aiEmotion == null -> baseParams
                    caps.emotions != null && aiEmotion in caps.emotions -> {
                        // 厂商原生支持这个情绪
                        baseParams.copy(emotion = aiEmotion)
                    }
                    caps.emotions != null -> {
                        // 厂商支持情绪，但不支持这一种：退到最接近的或默认
                        val fallback = nearestEmotion(aiEmotion, caps.emotions)
                        baseParams.copy(emotion = fallback ?: baseParams.emotion)
                    }
                    caps.instructions -> {
                        // 无 emotion 参数，但有自然语言指令
                        val desc = emotionDescription(aiEmotion)
                        val merged = listOfNotNull(
                            baseParams.instructions?.takeIf { it.isNotBlank() },
                            desc,
                        ).joinToString("，")
                        baseParams.copy(instructions = merged)
                    }
                    else -> baseParams  // 完全不支持，忽略
                }

                // 对话播讲必须拿 PCM/WAV：mp3 无法直接拼接（会变成呲呲噪音）。
                // 按厂商的参数名注入 wav，覆盖用户配置。
                val wavParams = params.copy(extras = forceWavFormat(cfg.providerId, params.extras))

                val audio = try {
                    engine.synthesize(cfg, voice, wavParams, line.text, useCache = true)
                } catch (e: TtsError) {
                    // 单句失败不中断整篇：跳过并记录
                    _progress.value = _progress.value.copy(
                        detail = "第 ${i + 1} 句失败，已跳过：${e.message?.take(40)}",
                    )
                    return@forEachIndexed
                }
                audioSegments += audio
            }

            if (audioSegments.isEmpty()) throw TtsError.Parse("所有句子合成都失败了")

            // ---- 阶段 4：拼接 ----
            _progress.value = DialogueProgress("拼接音频", audioSegments.size, audioSegments.size, "合并 ${audioSegments.size} 段")
            val joined = AudioJoiner.joinWithResult(audioSegments).getOrElse { e ->
                throw TtsError.Parse(e.message ?: "音频拼接失败")
            }

            _result.value = joined
            _progress.value = DialogueProgress(
                stage = "完成",
                current = allLines.size,
                total = allLines.size,
                detail = "共 ${allLines.size} 句，${joined.size / 1024} KB",
            )
            return joined

        } catch (e: CancellationException) {
            _progress.value = DialogueProgress("已取消")
            throw e
        } catch (e: Exception) {
            _progress.value = DialogueProgress("失败", detail = e.message ?: "未知错误")
            throw e
        }
    }

    /**
     * 只生成脚本，不合成音频。
     * 用于「先看看 AI 写的对话什么样」再决定要不要花钱合成。
     */
    suspend fun generateScriptOnly(
        sourceText: String,
        chunkSize: Int,
        llmConfig: LlmConfig,
        llmKey: String,
    ): List<DialogueLine> {
        reset()
        val chunks = TextChunker.split(sourceText, chunkSize)
        if (chunks.isEmpty()) throw TtsError.BadRequest("文本为空")

        val all = mutableListOf<DialogueLine>()
        chunks.forEachIndexed { i, chunk ->
            currentCoroutineContext().ensureActive()
            _progress.value = DialogueProgress(
                "生成对话脚本", i, chunks.size, "第 ${i + 1}/${chunks.size} 片",
            )
            val raw = llm.chat(
                llmConfig, llmKey, SYSTEM_PROMPT,
                buildUserPrompt(chunk.text, isFirst = i == 0, isLast = chunk.isLast),
            )
            val parsed = TextChunker.parseScript(raw)
            all += parsed
            _script.value = all.toList()
        }
        _progress.value = DialogueProgress("完成", chunks.size, chunks.size, "共 ${all.size} 句")
        return all
    }

    private fun buildUserPrompt(text: String, isFirst: Boolean, isLast: Boolean): String {
        return buildString {
            if (isFirst) {
                appendLine("这是全文的开头。请先用一两句话开场，点明今天聊的主题。")
            } else {
                appendLine("这是文章的中间片段。直接接着聊，不要重复开场白，不要总结全文。")
            }
            if (isLast) {
                appendLine("这是最后一片，结尾可以简短收束。")
            }
            appendLine()
            appendLine("原文如下：")
            appendLine("---")
            append(text)
        }
    }



    /**
     * 对话播讲强制用 WAV/PCM。
     * 不同厂商的格式参数名不同，这里统一映射。
     */
    private fun forceWavFormat(
        providerId: String,
        extras: Map<String, String>,
    ): Map<String, String> {
        val mutable = extras.toMutableMap()
        when (providerId) {
            "mimo" -> mutable["audio.format"] = "wav"
            "fish" -> mutable["format"] = "wav"
            "cosyvoice" -> mutable["format"] = "wav"
            "openai" -> mutable["response_format"] = "wav"
        }
        return mutable
    }

    /**
     * 情绪近似映射：AI 选了某情绪但厂商不支持时，找语义最近的。
     * 映射表基于情绪效价（正面/负面/中性）与唤醒度（高/低）。
     */
    private fun nearestEmotion(target: Emotion, supported: List<Emotion>): Emotion? {
        if (supported.isEmpty()) return null
        if (target in supported) return target

        val affinity: Map<Emotion, List<Emotion>> = mapOf(
            Emotion.HAPPY to listOf(Emotion.EXCITED, Emotion.GENTLE, Emotion.NEUTRAL),
            Emotion.EXCITED to listOf(Emotion.HAPPY, Emotion.SURPRISE, Emotion.NEUTRAL),
            Emotion.SAD to listOf(Emotion.GENTLE, Emotion.NEUTRAL, Emotion.SERIOUS),
            Emotion.ANGRY to listOf(Emotion.SERIOUS, Emotion.FEAR, Emotion.NEUTRAL),
            Emotion.FEAR to listOf(Emotion.SURPRISE, Emotion.SERIOUS, Emotion.NEUTRAL),
            Emotion.SURPRISE to listOf(Emotion.EXCITED, Emotion.FEAR, Emotion.NEUTRAL),
            Emotion.GENTLE to listOf(Emotion.NEUTRAL, Emotion.SAD, Emotion.HAPPY),
            Emotion.SERIOUS to listOf(Emotion.NEUTRAL, Emotion.ANGRY, Emotion.SAD),
            Emotion.WHISPER to listOf(Emotion.GENTLE, Emotion.FEAR, Emotion.NEUTRAL),
            Emotion.NEUTRAL to listOf(Emotion.GENTLE, Emotion.SERIOUS),
        )

        val candidates = affinity[target].orEmpty()
        for (c in candidates) if (c in supported) return c
        return supported.firstOrNull { it == Emotion.NEUTRAL } ?: supported.first()
    }

    /** 把情绪翻译成自然语言指令，给只支持 instructions 的厂商用 */
    private fun emotionDescription(e: Emotion): String = when (e) {
        Emotion.NEUTRAL -> "用自然平和的语气"
        Emotion.HAPPY -> "用开心愉悦的语气"
        Emotion.SAD -> "用悲伤低落的语气"
        Emotion.ANGRY -> "用愤怒的语气"
        Emotion.FEAR -> "用紧张不安的语气"
        Emotion.SURPRISE -> "用惊讶的语气"
        Emotion.EXCITED -> "用兴奋有力的语气"
        Emotion.GENTLE -> "用温柔轻柔的语气"
        Emotion.SERIOUS -> "用严肃庄重的语气"
        Emotion.WHISPER -> "用接近耳语的轻声"
    }

    companion object {
        private val SYSTEM_PROMPT = """
你是一位播客编剧。把用户给的文字材料改写成两位主持人 A 和 B 的对话脚本。

要求：
1. 只输出对话，每行以「A: 」或「B: 」开头，不要任何旁白、标题、markdown 标记
2. A 负责提问、引导、追问、抛出观众会有的疑问
3. B 负责解答、展开、举例、补充细节
4. 口语化，像真人聊天，可以有「对」「嗯」「确实」这类语气词
5. 严格基于原文信息，不要编造原文没有的事实、数据、人名
6. 一段文字大约 6-14 轮对话，不要过长
7. 不要出现「主持人」「旁白」「（笑）」这类标注
8. 每句台词前用方括号标注这句话应有的情绪，从下列选一个：
   自然、开心、悲伤、愤怒、恐惧、惊讶、兴奋、温柔、严肃、耳语

情绪标注规则：
- 根据这句话的内容和语境判断，不要每句都用「自然」
- 提问、好奇、疑惑 → 自然或惊讶
- 讲解、陈述事实 → 自然或严肃
- 举例、生动描述 → 开心或兴奋
- 转折、警告、强调 → 严肃
- 收尾、安慰 → 温柔
- 紧张、悬念 → 耳语或恐惧

输出示例：
A: [自然] 你有没有想过，为什么天空是蓝色的？
B: [开心] 这个问题的答案其实挺有意思的，跟光的散射有关。
A: [惊讶] 散射？能具体说说吗？
B: [严肃] 简单讲，阳光穿过大气层时，波长较短的蓝光更容易被空气分子打散。
A: [温柔] 原来如此，所以傍晚会变红。
B: [兴奋] 对，那时候光要穿过更厚的大气层，蓝光被散射光了。
""".trimIndent()

        fun newProject(
            title: String,
            sourceText: String,
            configA: String, voiceA: String,
            configB: String, voiceB: String,
            chunkSize: Int = 1800,
            autoEmotion: Boolean = true,
        ) = DialogueProject(
            id = UUID.randomUUID().toString(),
            title = title,
            sourceText = sourceText,
            voiceAConfigId = configA,
            voiceAVoiceId = voiceA,
            voiceBConfigId = configB,
            voiceBVoiceId = voiceB,
            chunkSize = chunkSize,
            autoEmotion = autoEmotion,
        )
    }
}
