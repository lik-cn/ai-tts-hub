package com.yg.aitthub.tts.dialogue

import com.yg.aitthub.data.model.DialogueLine
import com.yg.aitthub.data.model.DialogueProgress
import com.yg.aitthub.data.model.DialogueProject
import com.yg.aitthub.data.model.LlmConfig
import com.yg.aitthub.data.repo.ConfigRepository
import com.yg.aitthub.tts.TtsEngine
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

            val audioSegments = mutableListOf<ByteArray>()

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
                val params = if (isA) paramsA else paramsB

                val audio = try {
                    engine.synthesize(cfg, voice, params, line.text, useCache = true)
                } catch (e: TtsError) {
                    // 单句失败不中断整篇：跳过并记录
                    _progress.value = _progress.value.copy(
                        detail = "第 ${i + 1} 句失败，已跳过：${e.message?.take(40)}",
                    )
                    return@forEachIndexed
                }
                audioSegments += audio.bytes
            }

            if (audioSegments.isEmpty()) throw TtsError.Parse("所有句子合成都失败了")

            // ---- 阶段 4：拼接 ----
            _progress.value = DialogueProgress("拼接音频", audioSegments.size, audioSegments.size, "合并 ${audioSegments.size} 段")
            val joined = AudioJoiner.join(audioSegments)
                ?: throw TtsError.Parse("音频拼接失败（可能厂商返回的不是 WAV/PCM）")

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

输出示例：
A: 你有没有想过，为什么天空是蓝色的？
B: 这个问题的答案其实挺有意思的，跟光的散射有关。
A: 散射？能具体说说吗？
B: 简单讲，阳光穿过大气层时，波长较短的蓝光更容易被空气分子打散。
""".trimIndent()

        fun newProject(
            title: String,
            sourceText: String,
            configA: String, voiceA: String,
            configB: String, voiceB: String,
            chunkSize: Int = 1800,
        ) = DialogueProject(
            id = UUID.randomUUID().toString(),
            title = title,
            sourceText = sourceText,
            voiceAConfigId = configA,
            voiceAVoiceId = voiceA,
            voiceBConfigId = configB,
            voiceBVoiceId = voiceB,
            chunkSize = chunkSize,
        )
    }
}
