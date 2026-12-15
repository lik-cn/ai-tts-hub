package com.yg.aitthub.data.repo

import android.content.Context
import android.util.Log
import com.yg.aitthub.data.model.ActiveSelection
import com.yg.aitthub.data.model.ApiConfig
import com.yg.aitthub.data.model.AppState
import com.yg.aitthub.data.model.AppThemeStyle
import com.yg.aitthub.data.model.AudioOutputConfig
import com.yg.aitthub.data.model.Balance
import com.yg.aitthub.data.model.BgmLibrary
import com.yg.aitthub.data.model.Book
import com.yg.aitthub.data.model.Bookmark
import com.yg.aitthub.data.model.Chapter
import com.yg.aitthub.data.model.ChapterStatus
import com.yg.aitthub.data.model.FinishedAudio
import com.yg.aitthub.data.model.FinishedProduct
import com.yg.aitthub.data.model.LlmConfig
import com.yg.aitthub.data.model.MusicPoolConfig
import com.yg.aitthub.data.model.MusicTrack
import com.yg.aitthub.data.model.MusicTrackV2
import com.yg.aitthub.data.model.NarrationMode
import com.yg.aitthub.data.model.PronunciationDictionary
import com.yg.aitthub.data.model.ProductPlayerConfig
import com.yg.aitthub.data.model.ProductionDefaults
import com.yg.aitthub.data.model.ProductionTemplate
import com.yg.aitthub.data.model.RoleBinding
import com.yg.aitthub.data.model.RoleBindingPool
import com.yg.aitthub.data.model.RolePool
import com.yg.aitthub.data.model.SampleRate
import com.yg.aitthub.data.model.ServerConfig
import com.yg.aitthub.data.model.SoundEffect
import com.yg.aitthub.data.model.SoundEffectV2
import com.yg.aitthub.data.model.SymbolPolicy
import com.yg.aitthub.data.model.TrashEntry
import com.yg.aitthub.data.model.VoiceRecord
import com.yg.aitthub.data.model.VoiceSettings
import com.yg.aitthub.data.model.Volume
import com.yg.aitthub.data.model.WorkBuddyAccount
import com.yg.aitthub.data.model.AccountSelectionPolicy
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
import java.security.MessageDigest

/**
 * 唯一数据源。JSON 落盘（filesDir/state.json），原子写入。
 *
 * V2 契约（docs/V2_ARCHITECTURE.md §2.8 / §6.7）：
 * - AppState.version = 2，保留 [Json] 的 ignoreUnknownKeys = true（向前兼容）；
 * - v1 文件读入后经 [migrate] 转换，原子 rename 写回 version=2，并留 .v1.bak；
 * - 迁移失败保留原文件并报错，绝不静默丢数据；
 * - v1 字段全部保留（server/llm/bgm/rolePools/soundEffects/products），
 *   旧页面可读，V2 数据并行写入新字段。
 *
 * 反序列化兼容契约（不可随意改动）：
 * - AppState 与所有子模型的字段都必须带默认值；
 * - 变更模型前先确认旧 JSON 仍能解析。
 */
class ConfigRepository(context: Context) {

    private val file = File(context.filesDir, "state.json")
    private val prettyJson = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }
    /** 落盘用紧凑格式：prettyPrint 会让几 MB 的状态膨胀一倍 */
    private val compactJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    val secrets = SecretStore(context)

    /** 迁移失败信息，供 UI 显示；null = 正常 */
    @Volatile
    var migrationError: String? = null
        private set

    // 注意：migrationError 必须在 _state 之前初始化——load() 在 _state 初始化时
    // 就会写入该字段；若放在后面，其 `= null` 初始化器会覆盖 load() 写入的错误。
    private val _state = MutableStateFlow(load())
    val state: StateFlow<AppState> = _state.asStateFlow()

    // -----------------------------------------------------------------------
    // 索引层：沿用 REFACTOR_PLAN 的 indexVersion 设计
    // -----------------------------------------------------------------------

    @Volatile
    private var voiceIndex: Map<String, List<VoiceRecord>> = emptyMap()

    @Volatile
    private var voiceByKey: Map<String, VoiceRecord> = emptyMap()

    @Volatile
    private var settingsIndex: Map<String, VoiceSettings> = emptyMap()

    @Volatile
    private var bookById: Map<String, Book> = emptyMap()

    @Volatile
    private var chaptersByBook: Map<String, List<Chapter>> = emptyMap()

    @Volatile
    private var chapterById: Map<String, Chapter> = emptyMap()

    @Volatile
    private var productsByChapter: Map<String, List<FinishedProduct>> = emptyMap()

    @Volatile
    private var productById: Map<String, FinishedProduct> = emptyMap()

    /** 索引版本号，每次重建 +1；Compose 当 remember key 用（O(1) 比较） */
    @Volatile
    var indexVersion: Int = 0
        private set

    init {
        rebuildIndex(_state.value)
    }

    private fun rebuildIndex(s: AppState) {
        voiceIndex = s.voices.groupBy { it.configId }
        voiceByKey = s.voices.associateBy { "${it.configId}\u0000${it.voiceId}" }
        settingsIndex = s.settings.associateBy { "${it.configId}\u0000${it.voiceId}" }
        bookById = s.books.associateBy { it.id }
        chaptersByBook = s.chapters.groupBy { it.bookId }
        chapterById = s.chapters.associateBy { it.id }
        productsByChapter = s.finishedProducts.filter { it.trashedAt == null }
            .groupBy { it.chapterId }
        productById = s.finishedProducts.associateBy { it.id }
        indexVersion++
    }

    /** 状态唯一写入口：内存态与索引必须同一步更新 */
    @Synchronized
    private fun applyState(newState: AppState) {
        _state.value = newState
        rebuildIndex(newState)
    }

    private val persistMutex = Mutex()
    private var debounceJob: Job? = null
    private val ioScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    // -----------------------------------------------------------------------
    // 加载与 v1→v2 迁移
    // -----------------------------------------------------------------------

    private fun load(): AppState {
        if (!file.exists()) return AppState(version = 2)
        return runCatching {
            val raw = file.readText()
            val loaded = compactJson.decodeFromString(AppState.serializer(), raw)
            val migrated = if (loaded.version < 2) migrate(loaded) else loaded
            val normalized = migrated.copy(
                soundEffects = migrated.soundEffects.filter { it.uri.isNotBlank() },
                soundPool = migrated.soundPool.filter { it.uri.isNotBlank() },
            )
            // 迁移后原子写回 v2；失败只记错误，不影响内存态启动
            if (migrated.version != loaded.version) {
                runCatching {
                    val bak = File(file.parentFile, "state.json.v1.bak")
                    if (!bak.exists()) bak.writeText(raw)
                    val tmp = File(file.parentFile, "state.json.tmp")
                    tmp.writeText(compactJson.encodeToString(AppState.serializer(), normalized))
                    if (!tmp.renameTo(file)) {
                        file.writeText(tmp.readText())
                        tmp.delete()
                    }
                }.onFailure { e ->
                    migrationError = "v1→v2 迁移写回失败：${e.message ?: "未知错误"}"
                    Log.e("ConfigRepository", "迁移写回失败，原文件保留", e)
                }
            }
            normalized
        }.getOrElse { e ->
            // 不再静默用空状态覆盖：把损坏文件改名保留，从空状态启动但不写回损坏数据。
            migrationError = "状态文件解析失败：${e.message ?: "未知错误"}"
            Log.e("ConfigRepository", "状态文件解析失败，保留原文件", e)
            runCatching {
                file.renameTo(File(file.parentFile, "state.corrupt.${System.currentTimeMillis()}"))
            }
            AppState(version = 2)
        }
    }

    /**
     * v1 → v2 迁移（§2.8 迁移表）。纯函数，便于单测。
     *
     * 规则：
     * - server.maxConcurrent/cacheEnabled/cacheMaxMb → productionDefaults；服务字段不迁
     * - llm.model → preferredWorkBuddyModel；llm 字段保留但标 @Deprecated，UI 不再展示
     * - products(FinishedAudio) → finishedProducts(FinishedProduct)，
     *   bookId/chapterId = "legacy-<id>"，source=preview/dialogue → mode=SINGLE
     * - bgm.tracks → musicPool(MusicTrackV2)，补 category/volume/fade 默认值；
     *   bgm.config → musicPoolConfig
     * - soundEffects → soundPool，补 aiHint="" / importedFrom="local"
     * - rolePools → roleBindings（bookId 缺失挂 legacy book）
     * - 其余字段原样保留
     */
    internal fun migrate(v1: AppState): AppState {
        if (v1.version >= 2) return v1
        val legacyBookId = "legacy-book"

        val legacyBook = Book(
            id = legacyBookId,
            title = "历史成品",
            sourceFormat = "legacy",
            createdAt = v1.products.firstOrNull()?.createdAt ?: System.currentTimeMillis(),
        )
        val hasLegacyProducts = v1.products.isNotEmpty()

        val finished = v1.products.map { p ->
            FinishedProduct(
                id = p.id,
                bookId = legacyBookId,
                chapterId = "legacy-${p.id}",
                title = p.title,
                fileName = p.fileName,
                mimeType = "audio/wav",
                durationMs = p.durationMs,
                sizeBytes = p.sizeBytes,
                mode = NarrationMode.SINGLE,
                providerIds = listOfNotNull(p.providerId.takeIf { it.isNotBlank() }),
                voiceNames = listOfNotNull(p.voiceName.takeIf { it.isNotBlank() }),
                createdAt = p.createdAt,
                textPreview = p.text.take(120),
                sourceTag = p.source,
            )
        }

        val legacyChapters = v1.products.mapIndexed { idx, p ->
            Chapter(
                id = "legacy-${p.id}",
                bookId = legacyBookId,
                title = p.title,
                order = idx,
                text = p.text,
                sourceHash = sha256(p.text),
                charCount = p.text.length,
                status = ChapterStatus.DONE,
                updatedAt = p.createdAt,
            )
        }

        val musicTracks = v1.bgm.tracks.map { t ->
            MusicTrackV2(
                id = t.id,
                title = t.title,
                uri = t.uri,
                durationMs = t.durationMs,
                sizeBytes = t.sizeBytes,
                mimeType = t.mimeType,
                volume = v1.bgm.config.bgmVolume,
                fadeInMs = v1.bgm.config.fadeMs,
                fadeOutMs = v1.bgm.config.fadeMs,
                loopCount = v1.bgm.config.singleRepeat,
                addedAt = t.addedAt,
            )
        }
        val musicConfig = MusicPoolConfig(
            modeKey = v1.bgm.config.mode.key,
            volume = v1.bgm.config.bgmVolume,
            fadeMs = v1.bgm.config.fadeMs,
            repeatCount = v1.bgm.config.singleRepeat,
        )

        val soundPool = v1.soundEffects.map { s ->
            SoundEffectV2(
                id = s.id,
                name = s.name,
                category = s.category ?: "未分类",
                uri = s.uri,
                durationMs = s.durationMs,
                sizeBytes = s.sizeBytes,
                importedFrom = "local",
                createdAt = s.addedAt,
            )
        }

        val roleBindings = v1.rolePools.map { pool ->
            RoleBindingPool(
                id = pool.id,
                bookId = legacyBookId,
                name = pool.name,
                narrator = RoleBinding(
                    name = pool.narrator.name,
                    configId = pool.narrator.configId,
                    voiceId = pool.narrator.voiceId,
                    isNarrator = true,
                ),
                roles = pool.roles.map {
                    RoleBinding(it.name, it.configId, it.voiceId, false)
                },
                createdAt = pool.createdAt,
                updatedAt = pool.updatedAt,
            )
        }

        val defaults = ProductionDefaults(
            maxConcurrent = v1.server.maxConcurrent,
            cacheEnabled = v1.server.cacheEnabled,
            cacheMaxMb = v1.server.cacheMaxMb,
        )

        return v1.copy(
            version = 2,
            books = (if (hasLegacyProducts) listOf(legacyBook) else emptyList()) + v1.books,
            chapters = legacyChapters + v1.chapters,
            finishedProducts = finished + v1.finishedProducts,
            soundPool = soundPool + v1.soundPool,
            musicPool = if (v1.musicPool.isEmpty()) musicTracks else v1.musicPool,
            // v1 状态没有 musicPool 字段，始终用 v1 BgmConfig 派生；
            // 重复迁移时若已写入过 v2 池，则保留现有配置避免覆盖用户改动。
            musicPoolConfig = if (v1.musicPool.isEmpty()) musicConfig else v1.musicPoolConfig,
            roleBindings = roleBindings + v1.roleBindings,
            productionDefaults = defaults,
            preferredWorkBuddyModel = v1.preferredWorkBuddyModel.ifBlank { v1.llm.model },
        )
    }

    private suspend fun persist(newState: AppState) = withContext(Dispatchers.IO) {
        persistMutex.withLock {
            applyState(newState)
            val committed = _state.value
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

    internal suspend fun commitChapterAudio(book: Book, chapter: Chapter, product: FinishedProduct) = withContext(Dispatchers.IO) {
        persistMutex.withLock {
            val current = _state.value
            val chapters = current.chapters.filterNot { it.id == chapter.id } + chapter.copy(status = ChapterStatus.DONE)
            val updatedBook = (current.books.firstOrNull { it.id == book.id } ?: book).copy(
                chapterCount = chapters.count { it.bookId == book.id }, lastChapterId = chapter.id,
                updatedAt = System.currentTimeMillis(),
            )
            val next = current.copy(books = current.books.filterNot { it.id == book.id } + updatedBook,
                chapters = chapters, finishedProducts = listOf(product) + current.finishedProducts)
            val atomic = android.util.AtomicFile(file)
            val bytes = compactJson.encodeToString(AppState.serializer(), next).toByteArray(Charsets.UTF_8)
            val stream = atomic.startWrite()
            try {
                stream.write(bytes)
                atomic.finishWrite(stream)
            } catch (t: Throwable) {
                atomic.failWrite(stream)
                throw t
            }
            applyState(next)
        }
    }

    fun setGlobalSpeed(configId: String, value: Float) {
        val cur = _state.value
        val configs = cur.configs.map { if (it.id == configId) it.copy(globalSpeed = value) else it }
        if (configs == cur.configs) return
        applyState(cur.copy(configs = configs))
        debounceJob?.cancel()
        debounceJob = ioScope.launch {
            delay(400)
            persist(_state.value)
        }
    }

    // ---------- API 配置（v1 兼容） ----------

    suspend fun upsertConfig(config: ApiConfig, apiKey: String?) {
        val cur = _state.value
        val configs = if (cur.configs.any { it.id == config.id })
            cur.configs.map { if (it.id == config.id) config else it }
        else cur.configs + config
        if (apiKey != null) secrets.putApiKey(config.id, apiKey)
        persist(cur.copy(configs = configs))
    }

    suspend fun deleteConfig(id: String) {
        val cur = _state.value
        secrets.remove(id)
        persist(cur.copy(
            configs = cur.configs.filterNot { it.id == id },
            voices = cur.voices.filterNot { it.configId == id },
            settings = cur.settings.filterNot { it.configId == id },
            active = if (cur.active.configId == id) ActiveSelection() else cur.active,
        ))
    }

    fun apiKeyOf(configId: String): String = secrets.getApiKey(configId)

    // ---------- 音色 ----------

    suspend fun replaceVoices(configId: String, model: String, voices: List<VoiceRecord>) {
        val cur = _state.value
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
        persist(cur.copy(
            voices = cur.voices.filterNot { it.configId == configId && it.voiceId == voiceId },
            settings = cur.settings.filterNot { it.configId == configId && it.voiceId == voiceId },
        ))
    }

    fun voicesFor(configId: String, model: String? = null): List<VoiceRecord> {
        val list = voiceIndex[configId] ?: return emptyList()
        return if (model == null) list else list.filter { it.model == model }
    }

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

    fun settingsFor(configId: String, voiceId: String): VoiceSettings? =
        settingsIndex["$configId\u0000$voiceId"]

    suspend fun setActive(configId: String?, voiceId: String?) {
        persist(_state.value.copy(active = ActiveSelection(configId, voiceId)))
    }

    // ---------- 主题 / v1 兼容配置 ----------

    suspend fun saveThemeStyle(style: AppThemeStyle) {
        if (_state.value.themeStyle == style) return
        persist(_state.value.copy(themeStyle = style))
    }

    suspend fun saveExperience(settings: com.yg.aitthub.data.model.ExperienceSettings) {
        persist(_state.value.copy(experience = settings))
    }

    suspend fun savePlayerExperience(settings: com.yg.aitthub.data.model.PlayerExperience) {
        persist(_state.value.copy(playerExperience = settings))
    }

    suspend fun saveServerConfig(cfg: ServerConfig) {
        persist(_state.value.copy(server = cfg))
    }

    suspend fun saveLlmConfig(cfg: LlmConfig, apiKey: String?) {
        if (apiKey != null) secrets.putApiKey(LLM_KEY_ID, apiKey)
        persist(_state.value.copy(llm = cfg))
    }

    fun llmKey(): String = secrets.getApiKey(LLM_KEY_ID)

    // ---------- 音乐池（v1 + V2 双写） ----------

    suspend fun addTracks(tracks: List<MusicTrack>) {
        val cur = _state.value
        val existing = cur.bgm.tracks.map { it.uri }.toSet()
        val fresh = tracks.filter { it.uri !in existing }
        if (fresh.isEmpty()) return
        val v2Existing = cur.musicPool.map { it.uri }.toSet()
        val v2Fresh = fresh.filter { it.uri !in v2Existing }.map { t ->
            MusicTrackV2(
                id = t.id, title = t.title, uri = t.uri,
                durationMs = t.durationMs, sizeBytes = t.sizeBytes,
                mimeType = t.mimeType, addedAt = t.addedAt,
            )
        }
        persist(cur.copy(
            bgm = cur.bgm.copy(tracks = cur.bgm.tracks + fresh),
            musicPool = cur.musicPool + v2Fresh,
        ))
    }

    suspend fun renameTrack(id: String, title: String) {
        val cur = _state.value
        if (title.isBlank()) return
        persist(cur.copy(
            bgm = cur.bgm.copy(tracks = cur.bgm.tracks.map { if (it.id == id) it.copy(title = title) else it }),
            musicPool = cur.musicPool.map { if (it.id == id) it.copy(title = title) else it },
        ))
    }

    suspend fun removeTrack(id: String) {
        val cur = _state.value
        persist(cur.copy(
            bgm = cur.bgm.copy(tracks = cur.bgm.tracks.filterNot { it.id == id }),
            musicPool = cur.musicPool.filterNot { it.id == id },
        ))
    }

    suspend fun clearTracks() {
        persist(_state.value.copy(
            bgm = _state.value.bgm.copy(tracks = emptyList()),
            musicPool = emptyList(),
        ))
    }

    suspend fun saveBgm(cfg: com.yg.aitthub.data.model.BgmConfig) {
        val cur = _state.value
        persist(cur.copy(
            bgm = cur.bgm.copy(config = cfg),
            musicPoolConfig = MusicPoolConfig(
                modeKey = cfg.mode.key, volume = cfg.bgmVolume,
                fadeMs = cfg.fadeMs, repeatCount = cfg.singleRepeat,
            ),
        ))
    }

    fun bgmSnapshot(): BgmLibrary = _state.value.bgm

    // ---------- 角色池（v1 + V2 双写） ----------

    suspend fun saveRolePool(pool: RolePool) {
        val cur = _state.value
        val list = if (cur.rolePools.any { it.id == pool.id })
            cur.rolePools.map { if (it.id == pool.id) pool else it }
        else cur.rolePools + pool
        val v2 = RoleBindingPool(
            id = pool.id,
            bookId = cur.books.firstOrNull()?.id ?: "legacy-book",
            name = pool.name,
            narrator = RoleBinding(
                pool.narrator.name, pool.narrator.configId,
                pool.narrator.voiceId, true,
            ),
            roles = pool.roles.map { RoleBinding(it.name, it.configId, it.voiceId) },
            createdAt = pool.createdAt,
        )
        val v2List = if (cur.roleBindings.any { it.id == pool.id })
            cur.roleBindings.map { if (it.id == pool.id) v2 else it }
        else cur.roleBindings + v2
        persist(cur.copy(rolePools = list, roleBindings = v2List))
    }

    suspend fun saveSelectedRolePool(id: String) {
        persist(_state.value.copy(selectedRolePoolId = id))
    }

    suspend fun deleteRolePool(id: String) {
        val cur = _state.value
        persist(cur.copy(
            rolePools = cur.rolePools.filterNot { it.id == id },
            roleBindings = cur.roleBindings.filterNot { it.id == id },
            selectedRolePoolId = if (cur.selectedRolePoolId == id) null else cur.selectedRolePoolId,
        ))
    }

    // ---------- 音效库（v1 + V2 双写） ----------

    suspend fun replaceSoundEffects(list: List<SoundEffect>) {
        val cur = _state.value
        persist(cur.copy(
            soundEffects = list,
            soundPool = list.filter { it.uri.isNotBlank() }.map { it.toV2() },
        ))
    }

    suspend fun addSoundEffect(effect: SoundEffect) {
        val cur = _state.value
        if (cur.soundEffects.any { it.uri == effect.uri }) return
        persist(cur.copy(
            soundEffects = cur.soundEffects + effect,
            soundPool = cur.soundPool + effect.toV2(),
        ))
    }

    suspend fun updateSoundEffect(effect: SoundEffect) {
        val cur = _state.value
        persist(cur.copy(
            soundEffects = cur.soundEffects.map { if (it.id == effect.id) effect else it },
            soundPool = cur.soundPool.map { if (it.id == effect.id) effect.toV2() else it },
        ))
    }

    suspend fun removeSoundEffect(id: String) {
        val cur = _state.value
        persist(cur.copy(
            soundEffects = cur.soundEffects.filterNot { it.id == id },
            soundPool = cur.soundPool.filterNot { it.id == id },
        ))
    }

    private fun SoundEffect.toV2() = SoundEffectV2(
        id = id, name = name, category = category ?: "未分类", uri = uri,
        durationMs = durationMs, sizeBytes = sizeBytes, createdAt = addedAt,
    )

    // ---------- 成品（v1 兼容） ----------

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
        persist(_state.value.copy(voiceUsage = cur.copy(
            recent = (listOf(id) + cur.recent.filter { it != id }).distinct().take(20),
        )))
    }

    suspend fun toggleFavorite(id: String) {
        val cur = _state.value.voiceUsage
        val fav = if (id in cur.favorites) cur.favorites - id else cur.favorites + id
        persist(_state.value.copy(voiceUsage = cur.copy(favorites = fav)))
    }

    // =======================================================================
    // V2：书 / 卷 / 章
    // =======================================================================

    suspend fun upsertBook(book: Book) {
        val cur = _state.value
        val list = if (cur.books.any { it.id == book.id })
            cur.books.map { if (it.id == book.id) book else it }
        else cur.books + book
        persist(cur.copy(books = list))
    }

    suspend fun deleteBook(id: String) {
        val cur = _state.value
        persist(cur.copy(
            books = cur.books.filterNot { it.id == id },
            chapters = cur.chapters.filterNot { it.bookId == id },
            volumes = cur.volumes.filterNot { it.bookId == id },
        ))
    }

    suspend fun reorderBooks(ids: List<String>) {
        val cur = _state.value
        val order = ids.withIndex().associate { it.value to it.index }
        persist(cur.copy(books = cur.books.map {
            if (it.id in order) it.copy(sortOrder = order.getValue(it.id), updatedAt = System.currentTimeMillis())
            else it
        }))
    }

    fun bookOf(id: String): Book? = bookById[id]

    suspend fun upsertVolume(volume: Volume) {
        val cur = _state.value
        val list = if (cur.volumes.any { it.id == volume.id })
            cur.volumes.map { if (it.id == volume.id) volume else it }
        else cur.volumes + volume
        persist(cur.copy(volumes = list))
    }

    suspend fun deleteVolume(id: String) {
        val cur = _state.value
        val volume = cur.volumes.firstOrNull { it.id == id }
        persist(cur.copy(
            volumes = cur.volumes.filterNot { it.id == id },
            // 删卷不删章：章回退为无卷
            chapters = cur.chapters.map {
                if (volume != null && it.volumeTitle == volume.title) {
                    it.copy(volumeTitle = null, volumeOrder = -1)
                } else it
            },
        ))
    }

    suspend fun upsertChapter(chapter: Chapter) {
        val cur = _state.value
        val list = if (cur.chapters.any { it.id == chapter.id })
            cur.chapters.map { if (it.id == chapter.id) chapter else it }
        else cur.chapters + chapter
        val book = cur.books.firstOrNull { it.id == chapter.bookId }
        persist(cur.copy(
            chapters = list,
            books = if (book != null) cur.books.map {
                if (it.id == chapter.bookId) it.copy(
                    chapterCount = list.count { c -> c.bookId == chapter.bookId },
                    updatedAt = System.currentTimeMillis(),
                ) else it
            } else cur.books,
        ))
    }

    /** 批量替换某本书的章（导入确认页用） */
    suspend fun replaceChapters(bookId: String, chapters: List<Chapter>) {
        val cur = _state.value
        val list = cur.chapters.filterNot { it.bookId == bookId } + chapters
        persist(cur.copy(
            chapters = list,
            books = cur.books.map {
                if (it.id == bookId) it.copy(
                    chapterCount = chapters.size, updatedAt = System.currentTimeMillis(),
                ) else it
            },
        ))
    }

    suspend fun deleteChapter(id: String) {
        val cur = _state.value
        val chapter = cur.chapters.firstOrNull { it.id == id } ?: return
        persist(cur.copy(
            chapters = cur.chapters.filterNot { it.id == id },
            books = cur.books.map {
                if (it.id == chapter.bookId) it.copy(
                    chapterCount = cur.chapters.count { c -> c.bookId == chapter.bookId } - 1,
                ) else it
            },
        ))
    }

    suspend fun setChapterSkipped(id: String, skipped: Boolean) {
        val cur = _state.value
        persist(cur.copy(chapters = cur.chapters.map {
            if (it.id == id) it.copy(skipped = skipped, updatedAt = System.currentTimeMillis())
            else it
        }))
    }

    suspend fun setChapterStatus(id: String, status: ChapterStatus) {
        val cur = _state.value
        persist(cur.copy(chapters = cur.chapters.map {
            if (it.id == id) it.copy(status = status, updatedAt = System.currentTimeMillis())
            else it
        }))
    }

    fun chaptersOf(bookId: String): List<Chapter> =
        (chaptersByBook[bookId] ?: emptyList()).sortedBy { it.order }

    fun chapterOf(id: String): Chapter? = chapterById[id]

    // =======================================================================
    // V2：成品（每章一条）
    // =======================================================================

    suspend fun upsertFinishedProduct(product: FinishedProduct) {
        val cur = _state.value
        val list = if (cur.finishedProducts.any { it.id == product.id })
            cur.finishedProducts.map { if (it.id == product.id) product else it }
        else cur.finishedProducts + product
        persist(cur.copy(finishedProducts = list))
    }

    suspend fun addFinishedProducts(products: List<FinishedProduct>) {
        if (products.isEmpty()) return
        persist(_state.value.copy(finishedProducts = products + _state.value.finishedProducts))
    }

    suspend fun removeFinishedProduct(id: String) {
        persist(_state.value.copy(
            finishedProducts = _state.value.finishedProducts.filterNot { it.id == id },
        ))
    }

    suspend fun removeFinishedProducts(ids: Set<String>) {
        persist(_state.value.copy(
            finishedProducts = _state.value.finishedProducts.filterNot { it.id in ids },
        ))
    }

    suspend fun updateProductPosition(id: String, positionMs: Long, playCountDelta: Int = 0) {
        val cur = _state.value
        persist(cur.copy(finishedProducts = cur.finishedProducts.map {
            if (it.id == id) it.copy(
                lastPositionMs = positionMs,
                playCount = (it.playCount + playCountDelta).coerceAtLeast(0),
            ) else it
        }))
    }

    suspend fun toggleProductFavorite(id: String) {
        val cur = _state.value
        persist(cur.copy(finishedProducts = cur.finishedProducts.map {
            if (it.id == id) it.copy(favorite = !it.favorite) else it
        }))
    }

    suspend fun addBookmark(productId: String, bookmark: Bookmark) {
        val cur = _state.value
        persist(cur.copy(finishedProducts = cur.finishedProducts.map {
            if (it.id == productId) it.copy(bookmarks = it.bookmarks + bookmark) else it
        }))
    }

    suspend fun removeBookmark(productId: String, bookmarkId: String) {
        val cur = _state.value
        persist(cur.copy(finishedProducts = cur.finishedProducts.map {
            if (it.id == productId) it.copy(bookmarks = it.bookmarks.filterNot { b -> b.id == bookmarkId })
            else it
        }))
    }

    fun finishedProductOf(id: String): FinishedProduct? = productById[id]

    fun activeProductsOf(bookId: String): List<FinishedProduct> =
        _state.value.finishedProducts.filter {
            it.bookId == bookId && it.trashedAt == null
        }.sortedBy { chapterOf(it.chapterId)?.order ?: Int.MAX_VALUE }

    fun productOfChapter(chapterId: String): FinishedProduct? =
        productsByChapter[chapterId]?.firstOrNull()

    // =======================================================================
    // V2：回收站
    // =======================================================================

    /** 软删成品（不删音频文件，可恢复） */
    suspend fun trashProduct(productId: String) {
        val cur = _state.value
        val p = cur.finishedProducts.firstOrNull { it.id == productId } ?: return
        val now = System.currentTimeMillis()
        val entry = TrashEntry(
            id = "trash-$productId",
            productId = productId,
            productTitle = p.title,
            fileName = p.fileName,
            trashedAt = now,
            retainDays = cur.trashRetainDays,
        )
        persist(cur.copy(
            finishedProducts = cur.finishedProducts.map {
                if (it.id == productId) it.copy(trashedAt = now) else it
            },
            trash = listOf(entry) + cur.trash.filterNot { it.id == entry.id },
        ))
    }

    /** 从回收站恢复 */
    suspend fun restoreProduct(productId: String) {
        val cur = _state.value
        persist(cur.copy(
            finishedProducts = cur.finishedProducts.map {
                if (it.id == productId) it.copy(trashedAt = null) else it
            },
            trash = cur.trash.filterNot { it.productId == productId },
        ))
    }

    /** 彻底删除（调用方负责同步删文件） */
    suspend fun purgeTrash(productId: String) {
        val cur = _state.value
        persist(cur.copy(
            finishedProducts = cur.finishedProducts.filterNot { it.id == productId },
            trash = cur.trash.filterNot { it.productId == productId },
        ))
    }

    suspend fun clearTrash() {
        val cur = _state.value
        persist(cur.copy(
            finishedProducts = cur.finishedProducts.filterNot { it.trashedAt != null },
            trash = emptyList(),
        ))
    }

    /** 到期条目（由 integrity check 清理） */
    fun expiredTrash(now: Long = System.currentTimeMillis()): List<TrashEntry> =
        _state.value.trash.filter { e ->
            e.retainDays > 0 && now - e.trashedAt > e.retainDays * 86_400_000L
        }

    suspend fun setTrashRetainDays(days: Int) {
        persist(_state.value.copy(trashRetainDays = days.coerceAtLeast(0)))
    }

    // =======================================================================
    // V2：模板 / 词典 / 符号策略 / WorkBuddy / 配置
    // =======================================================================

    suspend fun upsertTemplate(template: ProductionTemplate) {
        val cur = _state.value
        val list = if (cur.templates.any { it.id == template.id })
            cur.templates.map { if (it.id == template.id) template else it }
        else cur.templates + template
        persist(cur.copy(templates = list))
    }

    suspend fun deleteTemplate(id: String) {
        persist(_state.value.copy(templates = _state.value.templates.filterNot { it.id == id }))
    }

    suspend fun upsertPronunciationDictionary(dict: PronunciationDictionary) {
        val cur = _state.value
        val list = if (cur.pronunciationDictionaries.any { it.id == dict.id })
            cur.pronunciationDictionaries.map { if (it.id == dict.id) dict else it }
        else cur.pronunciationDictionaries + dict
        persist(cur.copy(pronunciationDictionaries = list))
    }

    suspend fun deletePronunciationDictionary(id: String) {
        persist(_state.value.copy(
            pronunciationDictionaries = _state.value.pronunciationDictionaries.filterNot { it.id == id },
        ))
    }

    suspend fun saveSymbolPolicy(policy: SymbolPolicy) {
        persist(_state.value.copy(symbolPolicy = policy))
    }

    suspend fun upsertSoundEffectV2(effect: SoundEffectV2) {
        val cur = _state.value
        val list = if (cur.soundPool.any { it.id == effect.id })
            cur.soundPool.map { if (it.id == effect.id) effect else it }
        else cur.soundPool + effect
        persist(cur.copy(soundPool = list))
    }

    suspend fun removeSoundEffectV2(id: String) {
        persist(_state.value.copy(soundPool = _state.value.soundPool.filterNot { it.id == id }))
    }

    suspend fun upsertMusicTrackV2(track: MusicTrackV2) {
        val cur = _state.value
        val list = if (cur.musicPool.any { it.id == track.id })
            cur.musicPool.map { if (it.id == track.id) track else it }
        else cur.musicPool + track
        persist(cur.copy(musicPool = list))
    }

    suspend fun saveMusicPoolConfig(cfg: MusicPoolConfig) {
        persist(_state.value.copy(musicPoolConfig = cfg))
    }

    suspend fun saveProductionDefaults(defaults: ProductionDefaults) {
        persist(_state.value.copy(productionDefaults = defaults))
    }

    suspend fun saveAudioOutput(cfg: AudioOutputConfig) {
        persist(_state.value.copy(audioOutput = cfg))
    }

    suspend fun saveWorkBuddyAccounts(accounts: List<WorkBuddyAccount>) {
        persist(_state.value.copy(workBuddyAccounts = accounts))
    }

    suspend fun savePreferredWorkBuddyModel(model: String) {
        persist(_state.value.copy(preferredWorkBuddyModel = model))
    }

    suspend fun saveAccountSelectionPolicy(policy: AccountSelectionPolicy) {
        persist(_state.value.copy(accountSelectionPolicy = policy))
    }

    /** 余额只用于展示，不落 AppState（凭据不导出 JSON） */
    @Volatile
    var balance: Balance? = null
        private set

    fun updateBalance(value: Balance?) { balance = value }

    suspend fun recordPlay(productId: String, positionMs: Long) {
        val cur = _state.value
        val history = listOf(com.yg.aitthub.data.model.PlayHistory(productId, positionMs = positionMs)) +
            cur.playHistory.filterNot { it.productId == productId }
        persist(cur.copy(playHistory = history.take(200)))
    }

    // ---------- 导入导出 ----------

    fun exportJson(): String = prettyJson.encodeToString(AppState.serializer(), _state.value)

    suspend fun importJson(text: String): Result<Unit> = runCatching {
        val parsed = compactJson.decodeFromString(AppState.serializer(), text)
        val normalized = if (parsed.version < 2) migrate(parsed) else parsed
        debounceJob?.cancel()
        debounceJob = null
        persist(normalized)
    }

    fun stateSnapshot(): AppState = _state.value

    /** 供 t6/t7 的私有 Locator 复用：不持有 Context，只持有仓库引用 */
    companion object {
        private const val LLM_KEY_ID = "__llm__"

        fun sha256(text: String): String {
            val bytes = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }
}
