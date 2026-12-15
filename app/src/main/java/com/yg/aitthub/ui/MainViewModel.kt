package com.yg.aitthub.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yg.aitthub.App
import com.yg.aitthub.data.model.ApiConfig
import com.yg.aitthub.data.model.VoiceRecord
import com.yg.aitthub.data.model.VoiceSettings
import com.yg.aitthub.tts.core.ConnectionTestResult
import com.yg.aitthub.tts.core.Emotion
import com.yg.aitthub.tts.core.TtsAudio
import com.yg.aitthub.tts.core.TtsError
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

/** 单页面状态：加载/错误/提示，避免每个 screen 各写一套。 */
data class UiMsg(val text: String? = null, val isError: Boolean = false)

class MainViewModel(private val app: App) : ViewModel() {

    private val repo = app.repo
    private val engine = app.engine

    val state = repo.state

    private val _msg = MutableStateFlow(UiMsg())
    val msg: StateFlow<UiMsg> = _msg.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    /** 试听专用 busy，避免与连接测试互相干扰 */
    private val _previewBusy = MutableStateFlow(false)
    val previewBusy: StateFlow<Boolean> = _previewBusy.asStateFlow()

    private val _testResult = MutableStateFlow<Pair<String, ConnectionTestResult>?>(null)
    val testResult: StateFlow<Pair<String, ConnectionTestResult>?> = _testResult.asStateFlow()

    private val _voicesLoading = MutableStateFlow(false)
    val voicesLoading: StateFlow<Boolean> = _voicesLoading.asStateFlow()

    private var previewJob: Job? = null

    fun clearMsg() { _msg.value = UiMsg() }

    private fun toast(text: String, error: Boolean = false) {
        _msg.value = UiMsg(text, error)
    }

    // ---------- 配置 ----------

    fun newConfigTemplate(providerId: String): ApiConfig {
        val p = com.yg.aitthub.tts.ProviderRegistry.require(providerId)
        return ApiConfig(
            id = UUID.randomUUID().toString(),
            name = p.displayName,
            providerId = providerId,
            baseUrl = p.defaultBaseUrl,
            model = p.defaultModel,
        )
    }

    fun saveConfig(config: ApiConfig, apiKey: String?) {
        viewModelScope.launch {
            _busy.value = true
            try {
                repo.upsertConfig(config, apiKey)
                toast("已保存")
            } catch (e: Exception) {
                toast("保存失败：${e.message}", true)
            } finally {
                _busy.value = false
            }
        }
    }

    fun deleteConfig(id: String) {
        viewModelScope.launch {
            repo.deleteConfig(id)
            toast("已删除")
        }
    }

    fun testConfig(config: ApiConfig) {
        viewModelScope.launch {
            _busy.value = true
            _testResult.value = null
            try {
                val r = engine.testConnection(config)
                _testResult.value = config.id to r
                toast(r.message, !r.ok)
            } catch (e: Exception) {
                val r = ConnectionTestResult(false, e.message ?: "未知错误")
                _testResult.value = config.id to r
                toast(r.message, true)
            } finally {
                _busy.value = false
            }
        }
    }

    // ---------- 音色 ----------

    fun refreshVoices(config: ApiConfig) {
        viewModelScope.launch {
            _voicesLoading.value = true
            try {
                val list = engine.refreshVoices(config)
                // 拉完音色后自动激活该配置，确保音色页显示的就是刚拉取的结果
                repo.setActive(config.id, list.firstOrNull()?.voiceId)
                toast("已获取 ${list.size} 个音色")
            } catch (e: TtsError) {
                toast("获取失败：${e.message}", true)
            } catch (e: Exception) {
                toast("获取失败：${e.message}", true)
            } finally {
                _voicesLoading.value = false
            }
        }
    }

    fun addManualVoice(config: ApiConfig, voiceId: String, name: String, desc: String?, lang: String?) {
        viewModelScope.launch {
            repo.addManualVoice(
                VoiceRecord(
                    id = "${config.id}_${config.model}_$voiceId",
                    configId = config.id,
                    model = config.model,
                    voiceId = voiceId,
                    name = name.ifBlank { voiceId },
                    description = desc,
                    language = lang,
                    manual = true,
                )
            )
            toast("已添加音色")
        }
    }

    fun deleteVoice(configId: String, voiceId: String) {
        viewModelScope.launch {
            repo.deleteVoice(configId, voiceId)
            toast("已删除音色")
        }
    }

    fun selectVoice(configId: String, voiceId: String) {
        viewModelScope.launch {
            repo.setActive(configId, voiceId)
            repo.markVoiceUsed("${configId}_${repo.stateSnapshot().configs
                .firstOrNull { it.id == configId }?.model ?: ""}_${voiceId}")
            toast("已设为当前音色")
        }
    }

    /** 启用某个 API 配置；若该配置下已有音色，顺带选第一个，避免出现「有配置无音色」的悬空状态。 */
    fun activateConfig(configId: String) {
        viewModelScope.launch {
            val voice = repo.voicesFor(configId).firstOrNull()
            repo.setActive(configId, voice?.voiceId)
            toast(if (voice != null) "已启用：${voice.name}" else "已启用，请先获取音色")
        }
    }

    // ---------- 参数 ----------

    fun saveSettings(s: VoiceSettings) {
        viewModelScope.launch {
            repo.saveSettings(s)
            toast("参数已保存")
        }
    }

    // ---------- 试听 ----------

    fun preview(
        config: ApiConfig,
        voice: VoiceRecord,
        settings: VoiceSettings,
        text: String,
        onAudio: (TtsAudio) -> Unit,
    ) {
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            _previewBusy.value = true
            try {
                val params = engine.paramsOf(config, voice, settings)
                // 试听不走缓存，确保听到的是「当前参数的真实效果」
                val audio = engine.synthesize(config, voice, params, text, useCache = false)
                // 自动存为成品，供成品页长期保留与变速播放
                app.products.save(
                    audio = audio,
                    text = text,
                    source = "preview",
                    providerId = config.providerId,
                    voiceName = voice.name,
                    durationMs = estimateWavDurationMs(audio.bytes),
                )
                onAudio(audio)
                toast("合成成功，已存入成品")
            } catch (e: TtsError) {
                toast(e.message ?: "合成失败", true)
            } catch (e: Exception) {
                toast("合成失败：${e.message}", true)
            } finally {
                _previewBusy.value = false
            }
        }
    }

    private fun estimateWavDurationMs(bytes: ByteArray): Long =
        com.yg.aitthub.audio.AudioMixer.wavDurationMs(bytes)

    /** 保存对话播讲成品 */
    fun saveDialogueProduct(audio: TtsAudio, text: String, voiceName: String) {
        viewModelScope.launch {
            runCatching {
                app.products.save(
                    audio = audio,
                    text = text,
                    source = "dialogue",
                    voiceName = voiceName,
                    durationMs = estimateWavDurationMs(audio.bytes),
                )
            }
        }
    }

    fun cancelPreview() {
        previewJob?.cancel()
        _previewBusy.value = false
        toast("已取消")
    }

    // ---------- 音色使用状态 ----------

    fun toggleFavorite(id: String) {
        viewModelScope.launch { repo.toggleFavorite(id) }
    }

    fun markVoiceUsed(id: String) {
        viewModelScope.launch { repo.markVoiceUsed(id) }
    }

    // ---------- 其他 ----------

    fun setCacheEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repo.saveProductionDefaults(repo.stateSnapshot().productionDefaults.copy(cacheEnabled = enabled))
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            app.cache.clear()
            toast("缓存已清空")
        }
    }

    fun exportJson(): String = repo.exportJson()

    fun importJson(text: String) {
        viewModelScope.launch {
            repo.importJson(text).onSuccess { toast("导入成功") }
                .onFailure { toast("导入失败：${it.message}", true) }
        }
    }

    fun emotionsFor(config: ApiConfig): List<Emotion>? =
        engine.providerOf(config).capabilities.emotions

    fun capsFor(config: ApiConfig) = engine.providerOf(config).capabilities
}
