package com.yg.aitthub.data.repo

import android.content.Context
import android.util.Log
import com.yg.aitthub.data.model.ActiveSelection
import com.yg.aitthub.data.model.ApiConfig
import com.yg.aitthub.data.model.AppState
import com.yg.aitthub.data.model.BgmConfig
import com.yg.aitthub.data.model.BgmLibrary
import com.yg.aitthub.data.model.FinishedAudio
import com.yg.aitthub.data.model.LlmConfig
import com.yg.aitthub.data.model.MusicTrack
import com.yg.aitthub.data.model.ProductPlayerConfig
import com.yg.aitthub.data.model.AppThemeStyle
import com.yg.aitthub.data.model.RolePool
import com.yg.aitthub.data.model.ServerConfig
import com.yg.aitthub.data.model.SoundEffect
import com.yg.aitthub.data.model.VoiceRecord
import com.yg.aitthub.data.model.VoiceSettings
import com.yg.aitthub.data.secure.SecretStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

/**
 * 唯一数据源。JSON 落盘（filesDir/state.json），原子写入。
 *
 * 用 JSON 而非 Room 的理由：配置量小（几十条），无需迁移框架，
 * 且天然支持导出/导入与本地服务进程内读取。
 *
 * 反序列化兼容契约（不可随意改动）：
 * - [AppState] 与所有子模型的字段都必须带默认值，`version` 固定为 1；
 * - [Json] 必须保持 `ignoreUnknownKeys = true`，旧版本多余字段被忽略、缺失字段走默认值；
 * - 任何一方改动都可能让旧 state.json 整份解析失败，触发下面的「改名保留 + 空状态启动」，
 *   表现为用户数据全部消失。改动模型前先确认旧 JSON 仍能解析。
 */
class ConfigRepository(context: Context) {

    private val file = File(context.filesDir, "state.json")
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }
    // 落盘用紧凑格式：prettyPrint 会让几 MB 的状态膨胀一倍，
    // 高频保存时序列化开销和 GC 压力都很可观。
    private val compactJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    val secrets = SecretStore(context)

    private val _state = MutableStateFlow(load())
    val state: StateFlow<AppState> = _state.asStateFlow()

    /**
     * 索引层。
     *
     * 状态里有近 2000 条音色，而几乎每个页面每次重组都在做
     * `voices.firstOrNull { it.configId == x && it.voiceId == y }` 这种线性扫描。
     * 2000 条 × 每帧多次 × 每个可见列表项 = 滚动掉帧的主因。
     *
     * 这里在状态变化时重建索引（O(n) 一次），把查询降到 O(1)。
     * [applyState] 是 `_state.value` 的唯一写入口，写状态与重建索引在同一步完成，
     * 因此索引天然与状态同步，不存在「改了状态但索引还是旧的」窗口。
     */
    @Volatile
    private var voiceIndex: Map<String, List<VoiceRecord>> = emptyMap()

    @Volatile
    private var voiceByKey: Map<String, VoiceRecord> = emptyMap()

    @Volatile
    private var settingsIndex: Map<String, VoiceSettings> = emptyMap()

    /**
     * 索引版本号，每次重建 +1。
     *
     * 给 Compose 当 remember 的 key 用：状态对象是 data class，
     * 直接拿 List<VoiceRecord> 当 key 会触发近 2000 条记录的深比较，
     * 比查询本身贵得多。版本号是个 Int，比较是 O(1)。
     */
    @Volatile
    var indexVersion: Int = 0
        private set

    init {
        // 启动时也要建一次索引，否则首屏所有查询都走空索引
        rebuildIndex(_state.value)
    }

    /**
     * 索引与版本号必须一起换。init 阶段单线程调用；
     * 运行期的调用都从 [applyState] 进来（同一把锁），不会并发拆散。
     */
    private fun rebuildIndex(s: AppState) {
        // 先写索引再 +版本号：Compose 把 indexVersion 当 remember key，
        // 一旦读到新版本，后面的索引读必须已经可见，否则会拿到上一版的数据。
        voiceIndex = s.voices.groupBy { it.configId }
        voiceByKey = s.voices.associateBy { "${it.configId}\u0000${it.voiceId}" }
        settingsIndex = s.settings.associateBy { "${it.configId}\u0000${it.voiceId}" }
        indexVersion++
    }

    /**
     * 状态唯一写入口：内存态与索引必须同一步更新。
     * 任何绕过这里直接写 `_state.value` 的代码都会造成索引短暂失配。
     */
    @Synchronized
    private fun applyState(newState: AppState) {
        _state.value = newState
        rebuildIndex(newState)
    }

    /** 落盘串行闸门 */
    private val persistMutex = Mutex()

    /** 语速这类高频改动的防抖任务 */
    private var debounceJob: Job? = null

    /**
     * 防抖与落盘共用的 IO 作用域。
     * 仓库是 App 组合根的进程级单例，生命周期 = 进程，故无需 release()：
     * 与播放器那类可销毁组件不同，这里 cancel() 反而会丢掉待落盘的语速改动。
     */
    private val ioScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private fun load(): AppState {
        if (!file.exists()) return AppState()
        return runCatching {
            val loaded = json.decodeFromString(AppState.serializer(), file.readText())
            // 旧版本音效条目没有 uri，过滤掉避免显示无效项
            loaded.copy(soundEffects = loaded.soundEffects.filter { it.uri.isNotBlank() })
        }.getOrElse { e ->
            // 不再静默用空状态覆盖：把损坏文件改名保留，从空状态启动但不写回损坏数据。
            // 改名而非删除，是反序列化失败时保住用户数据的最后一道防线。
            Log.e("ConfigRepository", "状态文件解析失败，保留原文件", e)
            runCatching {
                file.renameTo(File(file.parentFile, "state.corrupt.${System.currentTimeMillis()}"))
            }
            AppState()
        }
    }

    private suspend fun persist(newState: AppState) = withContext(Dispatchers.IO) {
        // 串行化：滑块拖动会高频调用，多个协程同时写 state.json.tmp 会互相踩，
        // rename 之后另一个协程写入就抛 FileNotFoundException 直接闪退。
        persistMutex.withLock {
            applyState(newState)
            // 用锁内已提交的状态序列化：锁外读的 newState 可能已被更晚的操作覆盖。
            val committed = _state.value
            // 写盘失败也不能让进程崩：内存态已经更新，下次改动会再写一次
            runCatching {
                val tmp = File(file.parentFile, "state.json.tmp")
                tmp.writeText(compactJson.encodeToString(AppState.serializer(), committed))
                if (!tmp.renameTo(file)) {
                    file.writeText(tmp.readText())
                    tmp.delete()
                }
            }.onFailure {
                Log.e("ConfigRepository", "状态落盘失败", it)
            }
        }
    }

    /**
     * 只改全局语速：内存里立刻生效（合成/试听马上读到），
     * 落盘做 400ms 防抖，避免拖动滑块每帧写一次磁盘。
     *
     * 这里必须走 [applyState] 而不是直接赋值：否则状态已经变了、索引却还停在旧版本，
     * 直到 400ms 后 persist 才补建，期间页面拿到的 remember key 与音色列表不配套。
     */
    fun setGlobalSpeed(configId: String, value: Float) {
        val cur = _state.value
        val configs = cur.configs.map {
            if (it.id == configId) it.copy(globalSpeed = value) else it
        }
        if (configs == cur.configs) return
        applyState(cur.copy(configs = configs))
        debounceJob?.cancel()
        debounceJob = ioScope.launch {
            delay(400)
            // 取执行时刻的最新状态，而不是入队时的快照：
            // 400ms 内发生的其他改动不能被旧快照覆盖掉。
            persist(_state.value)
        }
    }

    // ---------- API 配置 ----------

    suspend fun upsertConfig(config: ApiConfig, apiKey: String?) {
        val cur = _state.value
        val exists = cur.configs.any { it.id == config.id }
        val configs = if (exists) cur.configs.map { if (it.id == config.id) config else it }
        else cur.configs + config
        if (apiKey != null) secrets.putApiKey(config.id, apiKey)
        persist(cur.copy(configs = configs))
    }

    suspend fun deleteConfig(id: String) {
        val cur = _state.value
        secrets.remove(id)
        persist(
            cur.copy(
                configs = cur.configs.filterNot { it.id == id },
                voices = cur.voices.filterNot { it.configId == id },
                settings = cur.settings.filterNot { it.configId == id },
                active = if (cur.active.configId == id) ActiveSelection() else cur.active,
            )
        )
    }

    fun apiKeyOf(configId: String): String = secrets.getApiKey(configId)

    // ---------- 音色 ----------

    suspend fun replaceVoices(configId: String, model: String, voices: List<VoiceRecord>) {
        val cur = _state.value
        // 同一 config+model 的自动音色整体替换，保留手动添加的
        val kept = cur.voices.filterNot { it.configId == configId && it.model == model && !it.manual }
        persist(cur.copy(voices = kept + voices))
    }

    suspend fun addManualVoice(record: VoiceRecord) {
        val cur = _state.value
        if (cur.voices.any { it.configId == record.configId && it.voiceId == record.voiceId }) return
        persist(cur.copy(voices = cur.voices + record))
    }

    suspend fun deleteVoice(configId: String, voiceId: String) {
        val cur = _state.value
        persist(
            cur.copy(
                voices = cur.voices.filterNot { it.configId == configId && it.voiceId == voiceId },
                settings = cur.settings.filterNot { it.configId == configId && it.voiceId == voiceId },
            )
        )
    }

    /** O(1) 取某配置下的音色（走索引，不再全表扫描） */
    fun voicesFor(configId: String, model: String? = null): List<VoiceRecord> {
        val list = voiceIndex[configId] ?: return emptyList()
        return if (model == null) list else list.filter { it.model == model }
    }

    /** O(1) 按 (configId, voiceId) 取音色 */
    fun voiceOf(configId: String, voiceId: String): VoiceRecord? =
        voiceByKey["$configId\u0000$voiceId"]

    // ---------- 参数设置 ----------

    suspend fun saveSettings(settings: VoiceSettings) {
        val cur = _state.value
        val list = cur.settings.filterNot {
            it.configId == settings.configId && it.voiceId == settings.voiceId
        } + settings
        persist(cur.copy(settings = list))
    }

    /** O(1) 取音色参数 */
    fun settingsFor(configId: String, voiceId: String): VoiceSettings? =
        settingsIndex["$configId\u0000$voiceId"]

    // ---------- 当前选择 ----------

    suspend fun setActive(configId: String?, voiceId: String?) {
        persist(_state.value.copy(active = ActiveSelection(configId, voiceId)))
    }

    // ---------- 主题风格 ----------

    /** 持久化当前视觉风格，沿用统一的 persist 落盘机制。 */
    suspend fun saveThemeStyle(style: AppThemeStyle) {
        if (_state.value.themeStyle == style) return
        persist(_state.value.copy(themeStyle = style))
    }

    // ---------- 服务配置 ----------

    suspend fun saveServerConfig(cfg: ServerConfig) {
        persist(_state.value.copy(server = cfg))
    }

    // ---------- AI 改写服务 ----------

    suspend fun saveLlmConfig(cfg: LlmConfig, apiKey: String?) {
        if (apiKey != null) secrets.putApiKey(LLM_KEY_ID, apiKey)
        persist(_state.value.copy(llm = cfg))
    }

    fun llmKey(): String = secrets.getApiKey(LLM_KEY_ID)

    // ---------- 背景音乐（含曲库） ----------

    suspend fun addTracks(tracks: List<MusicTrack>) {
        val cur = _state.value
        // 按 uri 去重
        val existing = cur.bgm.tracks.map { it.uri }.toSet()
        val fresh = tracks.filter { it.uri !in existing }
        if (fresh.isEmpty()) return
        persist(cur.copy(bgm = cur.bgm.copy(tracks = cur.bgm.tracks + fresh)))
    }

    suspend fun removeTrack(id: String) {
        val cur = _state.value
        persist(
            cur.copy(
                bgm = cur.bgm.copy(
                    tracks = cur.bgm.tracks.filterNot { it.id == id },
                )
            )
        )
    }

    suspend fun clearTracks() {
        persist(_state.value.copy(bgm = _state.value.bgm.copy(tracks = emptyList())))
    }

    suspend fun saveBgm(cfg: BgmConfig) {
        persist(_state.value.copy(bgm = _state.value.bgm.copy(config = cfg)))
    }

    fun bgmSnapshot(): BgmLibrary = _state.value.bgm

    // ---------- 角色池 ----------

    suspend fun saveRolePool(pool: RolePool) {
        val cur = _state.value
        val exists = cur.rolePools.any { it.id == pool.id }
        val list = if (exists) cur.rolePools.map { if (it.id == pool.id) pool else it }
        else cur.rolePools + pool
        persist(cur.copy(rolePools = list))
    }

    /** 当前选中的角色池 id（用于对话播讲页） */
    suspend fun saveSelectedRolePool(id: String) {
        persist(_state.value.copy(selectedRolePoolId = id))
    }

    suspend fun deleteRolePool(id: String) {
        val cur = _state.value
        persist(cur.copy(
            rolePools = cur.rolePools.filterNot { it.id == id },
            selectedRolePoolId = if (cur.selectedRolePoolId == id) null else cur.selectedRolePoolId,
        ))
    }

    // ---------- 音效库 ----------

    suspend fun replaceSoundEffects(list: List<SoundEffect>) {
        persist(_state.value.copy(soundEffects = list))
    }

    suspend fun addSoundEffect(effect: SoundEffect) {
        val cur = _state.value
        if (cur.soundEffects.any { it.uri == effect.uri }) return
        persist(cur.copy(soundEffects = cur.soundEffects + effect))
    }

    suspend fun updateSoundEffect(effect: SoundEffect) {
        persist(_state.value.copy(
            soundEffects = _state.value.soundEffects.map { if (it.id == effect.id) effect else it }
        ))
    }

    suspend fun removeSoundEffect(id: String) {
        persist(_state.value.copy(soundEffects = _state.value.soundEffects.filterNot { it.id == id }))
    }

    // ---------- 成品音频 ----------

    suspend fun addProduct(p: FinishedAudio) {
        persist(_state.value.copy(products = listOf(p) + _state.value.products))
    }

    suspend fun removeProduct(id: String) {
        persist(_state.value.copy(products = _state.value.products.filterNot { it.id == id }))
    }

    suspend fun removeProducts(ids: Set<String>) {
        persist(_state.value.copy(products = _state.value.products.filterNot { it.id in ids }))
    }

    suspend fun clearProducts() {
        persist(_state.value.copy(products = emptyList()))
    }

    suspend fun saveProductPlayer(cfg: ProductPlayerConfig) {
        persist(_state.value.copy(productPlayer = cfg))
    }

    // ---------- 音色使用状态 ----------

    suspend fun markVoiceUsed(id: String) {
        val cur = _state.value.voiceUsage
        val recent = (listOf(id) + cur.recent.filter { it != id }).distinct().take(20)
        persist(_state.value.copy(voiceUsage = cur.copy(recent = recent)))
    }

    suspend fun toggleFavorite(id: String) {
        val cur = _state.value.voiceUsage
        val fav = if (id in cur.favorites) cur.favorites - id else cur.favorites + id
        persist(_state.value.copy(voiceUsage = cur.copy(favorites = fav)))
    }

    // ---------- 导入导出 ----------

    fun exportJson(): String = json.encodeToString(AppState.serializer(), _state.value)

    suspend fun importJson(text: String): Result<Unit> = runCatching {
        val parsed = json.decodeFromString(AppState.serializer(), text)
        // 导入会整体替换状态；先撤掉待触发的语速防抖，避免旧快照在 400ms 后回写。
        debounceJob?.cancel()
        debounceJob = null
        persist(parsed)
    }

    fun stateSnapshot(): AppState = _state.value

    companion object {
        private const val LLM_KEY_ID = "__llm__"
    }
}
