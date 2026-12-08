package com.yg.aitthub.tts.dialogue

import com.yg.aitthub.data.model.DialogueLine
import com.yg.aitthub.data.model.DialogueProgress
import com.yg.aitthub.data.model.DialogueProject
import com.yg.aitthub.data.model.DialogueSpeaker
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
    private val appContextForDecode: android.content.Context,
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
            // 音效库，注入提示词让 AI 按分级规则挑选
            val soundEffects = repo.stateSnapshot().soundEffects
                .distinctBy { it.name }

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
                    val parsed = assignSpeakersForChunk(
                        chunk = chunk,
                        project = project,
                        soundEffects = soundEffects,
                        llmConfig = llmConfig,
                        llmKey = llmKey,
                    )
                    chunkCache[chunk.index] = parsed
                    parsed
                }

                allLines += lines
                lines.forEach { onLine?.invoke(it) }
                _script.value = allLines.toList()
            }

            if (allLines.isEmpty()) throw TtsError.Parse("没有生成任何对话内容")

            // ---- 阶段 3：多音色合成 ----
            // 每个说话人解析一次 (config, voice, params)，缓存起来复用
            val resolved = resolveSpeakers(project)
            if (resolved.isEmpty()) throw TtsError.BadRequest("没有可用的说话人音色配置")

            val audioSegments = mutableListOf<com.yg.aitthub.tts.core.TtsAudio>()

            allLines.forEachIndexed { i, line ->
                currentCoroutineContext().ensureActive()

                _progress.value = DialogueProgress(
                    stage = "合成语音",
                    current = i,
                    total = allLines.size,
                    detail = "${line.speaker}：${line.text.take(20)}…",
                )

                val speakerAudio = resolved[line.speaker]
                    ?: run {
                        // AI 生成了未知角色名：跳过该句，不中断整篇
                        _progress.value = _progress.value.copy(
                            detail = "未知角色「${line.speaker}」，已跳过",
                        )
                        return@forEachIndexed
                    }
                val cfg = speakerAudio.config
                val voice = speakerAudio.voice
                val baseParams = speakerAudio.params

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

                // 兜底擦除引导语：即使 AI 没按要求去掉「老陈说：」，
                // 也不能真的念出来 —— 说话人已经由音色区分，再念是重复。
                // 本来就是一整句只有引导语的情况，直接跳过不合成。
                val speakText = TextChunker.stripLeadIns(line.text).trim()
                if (speakText.isEmpty() || speakText == "：") {
                    return@forEachIndexed
                }

                val audio = try {
                    engine.synthesize(cfg, voice, wavParams, speakText, useCache = true)
                } catch (e: TtsError) {
                    // 单句失败不中断整篇：跳过并记录
                    _progress.value = _progress.value.copy(
                        detail = "第 ${i + 1} 句失败，已跳过：${e.message?.take(40)}",
                    )
                    return@forEachIndexed
                }
                if (line.soundEffect.isNullOrBlank()) {
                    audioSegments += audio
                } else {
                    // AI 分配的音效：混入该句台词，按时机同步或提前
                    val mixed = mixEffectIntoLine(audio, line, allLines.size)
                    audioSegments += mixed
                }
            }

            if (audioSegments.isEmpty()) throw TtsError.Parse("所有句子合成都失败了")

            // ---- 阶段 4：拼接 + 背景音乐 ----
            _progress.value = DialogueProgress("拼接音频", audioSegments.size, audioSegments.size, "合并 ${audioSegments.size} 段")
            var joined = AudioJoiner.joinWithResult(audioSegments).getOrElse { e ->
                throw TtsError.Parse(e.message ?: "音频拼接失败")
            }
            joined = mixBackgroundMusic(joined) ?: joined

            _result.value = joined

            // 自动存为成品：对话播出的是完整的一条，用户能在成品页长期保留、变速播放。
            // 保存失败不能影响本次播讲结果，所以包在 runCatching 里。
            runCatching {
                val app = appContextForDecode.applicationContext as com.yg.aitthub.App
                val voiceNames = allLines.map { it.speaker }.distinct().joinToString("、")
                app.products.save(
                    audio = com.yg.aitthub.tts.core.TtsAudio(joined, "audio/wav"),
                    text = sourceText,
                    source = "dialogue",
                    voiceName = voiceNames,
                    durationMs = com.yg.aitthub.audio.AudioMixer.wavDurationMs(joined),
                )
            }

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
     * 对一片原文做说话人分配，并强制校验内容不被改写。
     *
     * 分工：
     * - AI 决定怎么切分、每句给谁、配什么情绪与音效（这才是"分配"）
     * - 本地只做机械校验：所有台词拼回去必须等于原文
     *
     * 校验不过就带着具体差异重试一次；仍不过直接报错，
     * 绝不静默接受被改写的文本。
     */
    private suspend fun assignSpeakersForChunk(
        chunk: TextChunker.Chunk,
        project: DialogueProject,
        soundEffects: List<com.yg.aitthub.data.model.SoundEffect>,
        llmConfig: LlmConfig,
        llmKey: String,
    ): List<DialogueLine> {
        val names = speakerNames(project)
        var lastError: TextChunker.VerifyResult? = null
        var lastRaw = ""

        for (attempt in 0..1) {
            val userPrompt = buildString {
                if (attempt == 0) {
                    appendLine("原文如下（请切分并分配说话人）：")
                } else {
                    appendLine("上一次你的输出改动了原文，这是不允许的。")
                    appendLine("差异：${lastError?.describe()}")
                    appendLine()
                    appendLine("请重新处理。用词、语序必须与原文一致，")
                    appendLine("允许做的只有：切分句子、加说话人前缀与标记、")
                    appendLine("去掉最外层引号、去掉「某某说：」这类引导语。")
                    appendLine("绝对不能同义替换、增减词语、调整语序。")
                    appendLine()
                    appendLine("原文如下：")
                }
                appendLine("---")
                append(chunk.text)
                appendLine()
                appendLine("---")
            }

            lastRaw = llm.chat(
                cfg = llmConfig,
                apiKey = llmKey,
                systemPrompt = buildAssignPrompt(project, soundEffects),
                userPrompt = userPrompt,
            )

            val parsed = TextChunker.parseScript(lastRaw, names)
            if (parsed.isEmpty()) continue

            val check = TextChunker.verifyUnchanged(chunk.text, parsed)
            if (check.ok) return parsed
            lastError = check
        }

        throw TtsError.Parse(
            "AI 改写了原文，已阻止。${lastError?.describe() ?: "无法解析输出"}\n" +
                    "模型输出片段：${lastRaw.take(300)}"
        )
    }

    /**
     * 分配模式的 system prompt。
     *
     * 措辞要点：
     * - 它是分配器，不是作者
     * - 禁止同义替换（模型最常犯的"润色"）
     * - 允许的编辑只有：切句、加说话人前缀、加情绪/音效标记、去外层引号
     * - 引导语（「林昭说：」）必须保留，交给旁白念
     */
    private fun buildAssignPrompt(
        project: DialogueProject,
        soundEffects: List<com.yg.aitthub.data.model.SoundEffect>,
    ): String {
        val narrator = project.narrator()?.name ?: "旁白"
        val roles = project.speakers.map { it.name }
        val roleList = roles.joinToString("、") { "「$it」" }
        val other = roles.firstOrNull { it != narrator } ?: "角色一"

        return buildString {
            appendLine("你是朗读脚本的「说话人分配器」，职责是把原文切分并分配给不同说话人。")
            appendLine("你不是作者，不允许创作、润色、改写。")
            appendLine()
            appendLine("【硬性约束：原文一个字都不能改】")
            appendLine("1. 必须逐字照抄原文，用词、语序、标点保持原样")
            appendLine("2. 严禁同义替换（例如把「很冷」写成「十分寒冷」），严禁增删任何词语")
            appendLine("3. 唯一允许的编辑：在句子之间切分、行首加「说话人: 」、")
            appendLine("   加情绪/音效标记、去掉句子最外层的引号")
            appendLine("4. 「林昭说：」「老陈问：」「他说，」这类说话引导语一概去掉，不要念出来，")
            appendLine("   也不要单独成行 —— 因为说话人已经由音色区分，再念一遍是重复。")
            appendLine("   只保留引号内的对话内容，分配给对应角色")
            appendLine("5. 把全部台词按顺序连起来，去掉说话人标记与引号后，")
            appendLine("   必须与原文一致 —— 唯一允许少掉的就是第 4 条说的那些引导语")
            appendLine()
            appendLine("可选说话人：$roleList")
            appendLine()
            appendLine("输出格式（每行一条）：")
            appendLine("  说话人: 原文内容")
            appendLine("  说话人: [情绪] 原文内容")
            appendLine("  说话人: [情绪][音效:名字] 原文内容")
            appendLine()
            appendLine("分配规则：")
            appendLine("1. 「$narrator」是旁白：叙述、描写、交代背景、引号之外的语句都给它")
            appendLine("2. 其他说话人是角色：引号内的直接引语、对话内容分配给角色")
            appendLine("3. 在哪里切句由你判断，但切分后拼接必须还原原文")
            appendLine("4. 每个角色不必都出现，按内容需要分配")
            appendLine("5. 情绪从下列选一个：${Emotion.promptList()}")
            appendLine()
            if (soundEffects.isNotEmpty()) {
                appendLine("音效标注规则：")
                append(SoundPromptBuilder.build(soundEffects))
                appendLine()
            }
            appendLine("输出示例 —— 原文是：那年冬天特别冷。老陈说：\"风太大了。\"")
            appendLine("$narrator: [自然] 那年冬天特别冷。")
            appendLine("$other: [严肃] 风太大了。")
            appendLine()
            appendLine("注意两点：")
            appendLine("1. 引导语「老陈说：」被去掉了，没有念出来")
            appendLine("2. 除引导语外，其余每个字都与原文相同，用词没有被替换")
        }
    }

    /** 单个说话人解析后的音色与参数 */
    private data class SpeakerAudio(
        val config: com.yg.aitthub.data.model.ApiConfig,
        val voice: com.yg.aitthub.data.model.VoiceRecord,
        val params: com.yg.aitthub.tts.core.TtsParams,
    )

    /**
     * 解析项目的说话人：
     * - 多人模式：按 project.speakers 逐个查 config/voice/params
     * - 双人模式：A/B 两个音色
     * 返回 Map<说话人名, SpeakerAudio>
     */
    private fun resolveSpeakers(project: DialogueProject): Map<String, SpeakerAudio> {
        val snap = repo.stateSnapshot()
        val result = mutableMapOf<String, SpeakerAudio>()

        if (project.isMulti) {
            for (sp in project.speakers) {
                val cfg = snap.configs.firstOrNull { it.id == sp.configId } ?: continue
                val voice = repo.voicesFor(cfg.id).firstOrNull { it.voiceId == sp.voiceId } ?: continue
                val settings = repo.settingsFor(cfg.id, voice.voiceId)
                result[sp.name] = SpeakerAudio(cfg, voice, engine.paramsOf(cfg, voice, settings))
            }
        } else {
            // 旧双人模式
            fun resolve(configId: String, voiceId: String): SpeakerAudio? {
                val cfg = snap.configs.firstOrNull { it.id == configId } ?: return null
                val voice = repo.voicesFor(cfg.id).firstOrNull { it.voiceId == voiceId } ?: return null
                val settings = repo.settingsFor(cfg.id, voice.voiceId)
                return SpeakerAudio(cfg, voice, engine.paramsOf(cfg, voice, settings))
            }
            resolve(project.voiceAConfigId, project.voiceAVoiceId)?.let { result["A"] = it }
            resolve(project.voiceBConfigId, project.voiceBVoiceId)?.let { result["B"] = it }
        }
        return result
    }

    /** 说话人名称列表，用于解析脚本 */
    private fun speakerNames(project: DialogueProject): List<String> {
        return if (project.isMulti) {
            project.speakers.map { it.name }
        } else {
            listOf("A", "B")
        }
    }

    /**
     * 把 AI 分配的音效混入该句台词。
     * sync = 音效与台词同时起；before = 音效提前 400ms（不足部分从 0 开始）。
     */
    private fun mixEffectIntoLine(
        audio: com.yg.aitthub.tts.core.TtsAudio,
        line: com.yg.aitthub.data.model.DialogueLine,
        index: Int,
    ): com.yg.aitthub.tts.core.TtsAudio {
        val effect = repo.stateSnapshot().soundEffects
            .firstOrNull { it.name == line.soundEffect } ?: return audio

        val voicePcm = com.yg.aitthub.audio.AudioMixer.wavToPcm(audio.bytes) ?: return audio
        val effectPcm = com.yg.aitthub.audio.AudioMixer.decodeToPcm(
            appContextForDecode, effect.uri,
        ) ?: return audio

        // 音效压低到 40%，不盖住人声
        val offsetMs = if (line.soundTiming == "before") -400 else 0
        val mixed = com.yg.aitthub.audio.AudioMixer.overlayAt(
            voicePcm, effectPcm, offsetMs, effectGain = 0.4f,
        )
        return com.yg.aitthub.tts.core.TtsAudio(
            com.yg.aitthub.audio.AudioMixer.toWav(mixed),
            "audio/wav",
        )
    }

    /**
     * 把背景音乐铺到整条音频底下。
     *
     * 只取一首（按模式选），循环铺满人声长度；
     * 循环接缝处做交叉淡化，否则「咔嚓」一下会被听成换了首歌。
     * 解码失败自动换下一首，避免整段没声音。
     */
    private fun mixBackgroundMusic(voiceWav: ByteArray): ByteArray? {
        val m = repo.stateSnapshot().bgm
        if (!m.config.enabled || m.tracks.isEmpty()) return null

        val voicePcm = com.yg.aitthub.audio.AudioMixer.wavToPcm(voiceWav) ?: return null

        // 按播放模式挑一首；解不出来的依次往后试
        val ordered = when (m.config.mode) {
            com.yg.aitthub.data.model.PlayMode.RANDOM -> m.tracks.shuffled()
            com.yg.aitthub.data.model.PlayMode.SINGLE -> m.tracks.take(1)
            else -> m.tracks
        }
        var bgmPcm: ShortArray? = null
        for (t in ordered) {
            bgmPcm = com.yg.aitthub.audio.AudioMixer.decodeToPcm(appContextForDecode, t.uri)
            if (bgmPcm != null && bgmPcm.isNotEmpty()) break
            bgmPcm = null
        }
        val track = bgmPcm ?: return null
        if (track.isEmpty()) return null

        // 循环铺满，接缝做 120ms 交叉淡化
        val fade = (com.yg.aitthub.audio.AudioMixer.TARGET_RATE * 0.12f).toInt()
            .coerceAtMost(track.size / 2)
        val padded = ShortArray(voicePcm.size)
        for (i in padded.indices) {
            val pos = i % track.size
            var v = track[pos].toFloat()
            // 接近曲尾时，把开头的声音叠进来做交叉淡化
            if (fade > 0 && pos >= track.size - fade) {
                val k = (pos - (track.size - fade)).toFloat() / fade
                val head = track[(pos - (track.size - fade)).coerceIn(0, track.size - 1)]
                v = v * (1f - k) + head * k
            }
            padded[i] = v.toInt().coerceIn(-32768, 32767).toShort()
        }

        val mixed = com.yg.aitthub.audio.AudioMixer.mix(
            listOf(voicePcm to 1.0f, padded to m.config.bgmVolume)
        )
        return com.yg.aitthub.audio.AudioMixer.toWav(mixed)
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

        /**
         * 创建多人对话项目：旁白 + N 个角色。
         * 用户只提供名称和音色，AI 按内容分配台词。
         */
        fun newMultiProject(
            title: String,
            sourceText: String,
            speakers: List<DialogueSpeaker>,
            chunkSize: Int = 1800,
            autoEmotion: Boolean = true,
        ) = DialogueProject(
            id = UUID.randomUUID().toString(),
            title = title,
            sourceText = sourceText,
            speakers = speakers,
            chunkSize = chunkSize,
            autoEmotion = autoEmotion,
        )
    }
}
