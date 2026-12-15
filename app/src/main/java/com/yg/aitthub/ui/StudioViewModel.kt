package com.yg.aitthub.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yg.aitthub.App
import com.yg.aitthub.data.io.TextImporter
import com.yg.aitthub.data.model.Book
import com.yg.aitthub.data.model.Chapter
import com.yg.aitthub.data.model.DialogueSpeaker
import com.yg.aitthub.data.model.NarrationMode
import com.yg.aitthub.data.repo.ConfigRepository
import com.yg.aitthub.tts.dialogue.DialogueGenerator
import com.yg.aitthub.ui.screens.DialogueUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class StudioChapter(val title: String, val text: String)

internal data class StudioState(
    val draft: DialogueUiState = DialogueUiState(),
    val chapters: List<StudioChapter> = emptyList(),
    val selectedChapter: Int = 0,
    val configuring: Boolean = false,
    val importing: Boolean = false,
    val producing: Boolean = false,
    val completed: Boolean = false,
    val error: String? = null,
    val activeTitle: String = "",
    val loadedPoolId: String? = null,
)

/** Owns the production draft and job across destination changes. */
internal class StudioViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as App
    private val _studio = MutableStateFlow(StudioState())
    val studio = _studio.asStateFlow()
    val progress = app.dialogue.progress
    private var task: Job? = null

    fun edit(change: (DialogueUiState) -> DialogueUiState) {
        _studio.update { if (it.producing || it.importing) it else it.copy(draft = change(it.draft), completed = false, error = null) }
    }

    fun applyRolePool(id: String) {
        val settings = app.repo.state.value
        val pool = settings.rolePools.firstOrNull { it.id == id } ?: return
        fun find(config: String, voice: String) = app.repo.voicesFor(config).firstOrNull { it.voiceId == voice }
        _studio.update { state ->
            if (state.producing || state.importing || state.loadedPoolId == id) state else state.copy(
                loadedPoolId = id, completed = false, error = null,
                draft = state.draft.copy(mode = NarrationMode.MULTI,
                    narratorVoice = find(pool.narrator.configId, pool.narrator.voiceId),
                    roles = pool.roles.map { com.yg.aitthub.ui.screens.RoleDraft(name = it.name, voice = find(it.configId, it.voiceId)) }),
            )
        }
    }

    fun importText(uri: Uri) {
        if (_studio.value.importing || _studio.value.producing) return
        _studio.update { it.copy(importing = true, error = null) }
        viewModelScope.launch {
            try {
                val input = TextImporter.import(app, uri)
                require(input.text.isNotBlank()) { "文件没有可演播的正文" }
                _studio.update {
                    it.copy(draft = it.draft.copy(sourceText = input.text, fileName = input.sourceName),
                        chapters = emptyList(), selectedChapter = 0, configuring = false, completed = false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _studio.update { it.copy(error = e.message ?: "文本导入失败") }
            } finally {
                _studio.update { it.copy(importing = false) }
            }
        }
    }

    fun configure() {
        val draft = _studio.value.draft
        if (draft.sourceText.isBlank() || _studio.value.importing || _studio.value.producing) return
        val chapters = splitStudioChapters(draft.sourceText, draft.fileName)
        _studio.update { it.copy(chapters = chapters, selectedChapter = 0, configuring = true, completed = false, error = null) }
    }

    fun editSource() {
        _studio.update { if (it.producing) it else it.copy(configuring = false, error = null) }
    }

    fun selectChapter(index: Int) {
        _studio.update { if (it.producing || index !in it.chapters.indices) it else it.copy(selectedChapter = index, completed = false, error = null) }
    }

    fun start() {
        val state = _studio.value
        if (state.producing || state.importing) return
        val chapter = state.chapters.getOrNull(state.selectedChapter) ?: return
        val draft = state.draft
        val useAi = draft.mode != NarrationMode.SINGLE || draft.singleWithAi
        val key = if (useAi) app.repo.llmKey() else ""
        if (useAi && key.isBlank()) {
            _studio.update { it.copy(error = "请先在 AI 编排设置中配置模型与接口密钥。") }
            return
        }
        val project = when (draft.mode) {
            NarrationMode.DUO -> {
                val a = draft.voiceA ?: return
                val b = draft.voiceB ?: return
                DialogueGenerator.newProject(chapter.title, chapter.text, a.configId, a.voiceId, b.configId, b.voiceId, autoEmotion = draft.autoEmotion)
            }
            NarrationMode.SINGLE, NarrationMode.MULTI -> {
                val narrator = draft.narratorVoice ?: return
                val speakers = mutableListOf(DialogueSpeaker("旁白", narrator.configId, narrator.voiceId, isNarrator = true))
                if (draft.mode == NarrationMode.MULTI) {
                    draft.roles.forEach { role ->
                        val voice = role.voice ?: return@forEach
                        if (role.name.isNotBlank()) speakers += DialogueSpeaker(role.name.trim(), voice.configId, voice.voiceId)
                    }
                    if (speakers.size < 2 || speakers.map { it.name }.distinct().size != speakers.size) {
                        _studio.update { it.copy(error = "请配置至少一位角色，且角色名不能重复或与旁白同名。") }
                        return
                    }
                }
                DialogueGenerator.newMultiProject(chapter.title, chapter.text, speakers, autoEmotion = draft.autoEmotion)
            }
        }
        _studio.update { it.copy(producing = true, completed = false, error = null, activeTitle = chapter.title) }
        task = viewModelScope.launch {
            try {
                val (book, record) = withContext(Dispatchers.Default) {
                    val name = draft.fileName.ifBlank { draft.sourceText.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(48).orEmpty() }
                    val bookId = ConfigRepository.sha256(name + "\n" + draft.sourceText)
                    val hash = ConfigRepository.sha256(chapter.text)
                    Book(id = bookId, title = name.ifBlank { "未命名有声书" }) to Chapter(
                        id = "$bookId:${state.selectedChapter}", bookId = bookId, title = chapter.title,
                        order = state.selectedChapter, text = chapter.text, sourceHash = hash,
                    )
                }
                app.dialogue.generate(project = project, sourceText = chapter.text,
                    llmConfig = app.repo.state.value.llm, llmKey = key, selectedBgmId = draft.bgmId, book = book, chapter = record)
                _studio.update { it.copy(completed = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _studio.update { it.copy(error = e.message ?: "制作失败，请检查语音接口后重试。") }
            } finally {
                _studio.update { it.copy(producing = false) }
            }
        }
    }

    fun cancel() { task?.cancel() }
    fun dismissError() { _studio.update { it.copy(error = null) } }
}

private val chapterHeading = Regex("(?m)^[\\t　 ]*(?:第[零〇一二两三四五六七八九十百千万0-9０-９]+[章回节]|Chapter[ \\t]+[0-9]+\\b)[^\\r\\n]*", RegexOption.IGNORE_CASE)

/** Slice instead of normalizing: concatenating the chapters reproduces the confirmed input. */
internal fun splitStudioChapters(source: String, fileName: String): List<StudioChapter> {
    val headings = chapterHeading.findAll(source).toList()
    if (headings.isEmpty()) return listOf(StudioChapter(fileName.ifBlank { "未命名章节" }, source))
    val chapters = mutableListOf<StudioChapter>()
    val first = headings.first().range.first
    if (first > 0 && source.substring(0, first).isNotBlank()) chapters += StudioChapter("序章", source.substring(0, first))
    headings.forEachIndexed { index, heading ->
        val start = if (index == 0 && chapters.isEmpty()) 0 else heading.range.first
        val end = headings.getOrNull(index + 1)?.range?.first ?: source.length
        chapters += StudioChapter(heading.value.trim(), source.substring(start, end))
    }
    return chapters
}
