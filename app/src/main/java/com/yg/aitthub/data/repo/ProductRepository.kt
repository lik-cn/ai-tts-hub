package com.yg.aitthub.data.repo

import android.content.Context
import android.util.Log
import com.yg.aitthub.data.model.AudioFormat
import com.yg.aitthub.data.model.Book
import com.yg.aitthub.data.model.Chapter
import com.yg.aitthub.data.model.FinishedAudio
import com.yg.aitthub.data.model.FinishedProduct
import com.yg.aitthub.data.model.NarrationMode
import com.yg.aitthub.data.model.ProductPlayerConfig
import com.yg.aitthub.tts.core.TtsAudio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * 成品音频仓库。
 *
 * 职责（§1.2 / §2.4）：
 * 1. 把 TtsAudio 落盘到 filesDir/products/
 * 2. 元数据交给 ConfigRepository 统一持久化（state.json）
 * 3. 删除时同步删文件和记录；回收站软删不删文件，彻底删除才删
 *
 * 长期保留策略：不做自动清理，完全由用户自行删除。
 * 元数据迁移不删音频；孤儿文件清理只在 integrity check 显式触发。
 */
class ProductRepository(
    private val context: Context,
    private val configRepo: ConfigRepository,
) {
    private val dir = File(context.filesDir, "products").apply { mkdirs() }

    fun fileOf(product: FinishedProduct): File = File(dir, product.fileName)

    /** v1 兼容取文件路径 */
    fun fileOf(product: FinishedAudio): File = File(dir, product.fileName)

    /** 保存一份成品，返回元数据（v1 兼容入口） */
    suspend fun save(
        audio: TtsAudio,
        text: String,
        source: String,
        providerId: String = "",
        voiceName: String = "",
        durationMs: Long = 0,
        title: String = "",
    ): FinishedAudio = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val fileName = "$id.wav"
        File(dir, fileName).writeBytes(audio.bytes)

        val meta = FinishedAudio(
            id = id,
            title = title.trim().take(24).ifBlank { text.trim().take(24) }.ifBlank { "未命名成品" },
            text = text,
            source = source,
            providerId = providerId,
            voiceName = voiceName,
            sizeBytes = audio.bytes.size.toLong(),
            durationMs = durationMs,
            fileName = fileName,
        )
        configRepo.addProduct(meta)
        meta
    }

    /**
     * V2 保存：每章一条成品（A2）。
     * 只写文件名，不写绝对路径；id 关联 state.json。
     */
    suspend fun saveForChapter(
        audio: TtsAudio,
        bookId: String,
        chapterId: String,
        title: String,
        mode: NarrationMode = NarrationMode.SINGLE,
        providerIds: List<String> = emptyList(),
        voiceNames: List<String> = emptyList(),
        bgmTrackId: String? = null,
        durationMs: Long = 0,
        format: AudioFormat = AudioFormat.WAV,
        textPreview: String = "",
        book: Book? = null,
        chapter: Chapter? = null,
    ): FinishedProduct = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val fileName = "$id.${format.ext}"
        File(dir, fileName).writeBytes(audio.bytes)

        val product = FinishedProduct(
            id = id,
            bookId = bookId,
            chapterId = chapterId,
            title = title.trim().take(48).ifBlank { "未命名成品" },
            fileName = fileName,
            mimeType = format.mime,
            durationMs = durationMs,
            sizeBytes = audio.bytes.size.toLong(),
            mode = mode,
            providerIds = providerIds,
            voiceNames = voiceNames,
            bgmTrackId = bgmTrackId,
            sourceTag = "dialogue",
            textPreview = textPreview.take(120),
        )
        try {
            if (book != null && chapter != null) configRepo.commitChapterAudio(book, chapter, product)
            else configRepo.upsertFinishedProduct(product)
        } catch (e: Exception) {
            // A cancellation may arrive after the metadata commit reached disk.
            if (configRepo.stateSnapshot().finishedProducts.none { it.id == id }) File(dir, fileName).delete()
            throw e
        }
        product
    }

    /** 读取成品音频字节（供播放器/导出） */
    suspend fun readBytes(product: FinishedProduct): ByteArray? = withContext(Dispatchers.IO) {
        runCatching { fileOf(product).readBytes() }.getOrNull()
    }

    /** 导出到用户目录：由调用方给出目标 File（SAF 写入由 UI 层处理） */
    suspend fun copyTo(product: FinishedProduct, target: File): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                fileOf(product).copyTo(target, overwrite = true)
                true
            }.getOrElse { false }
        }

    /** 删除单个成品：先删文件，再删记录 */
    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        deleteFilesByIds(setOf(id))
        configRepo.removeProduct(id)
        configRepo.removeFinishedProduct(id)
        configRepo.purgeTrash(id)
    }

    /** 批量删除 */
    suspend fun deleteMany(ids: Set<String>) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        deleteFilesByIds(ids)
        configRepo.removeProducts(ids)
        configRepo.removeFinishedProducts(ids)
    }

    /** 软删到回收站：不删文件，可恢复 */
    suspend fun trash(id: String) = withContext(Dispatchers.IO) {
        configRepo.trashProduct(id)
    }

    suspend fun restore(id: String) = withContext(Dispatchers.IO) {
        configRepo.restoreProduct(id)
    }

    /** 彻底删除回收站条目：删文件 + 删记录 */
    suspend fun purge(id: String) = withContext(Dispatchers.IO) {
        deleteFilesByIds(setOf(id))
        configRepo.removeFinishedProduct(id)
        configRepo.purgeTrash(id)
    }

    /** 清空回收站 */
    suspend fun emptyTrash() = withContext(Dispatchers.IO) {
        val ids = configRepo.stateSnapshot().trash.map { it.productId }.toSet()
        deleteFilesByIds(ids)
        configRepo.clearTrash()
    }

    /** 清理到期的回收站条目 */
    suspend fun cleanExpiredTrash() = withContext(Dispatchers.IO) {
        val ids = configRepo.expiredTrash().map { it.productId }.toSet()
        if (ids.isEmpty()) return@withContext
        deleteFilesByIds(ids)
        configRepo.removeFinishedProducts(ids)
        configRepo.clearTrash()
    }

    /** 清空所有成品 */
    suspend fun clearAll() = withContext(Dispatchers.IO) {
        allFiles().forEach(::deleteQuietly)
        configRepo.clearProducts()
    }

    /**
     * 清理孤儿文件：目录里有、但状态里没有记录的文件。
     * 判定用 file.name 对 fileName：两边都是纯文件名。
     * 回收站中的文件也算「已知」，不能清掉。
     */
    suspend fun cleanOrphans() = withContext(Dispatchers.IO) {
        val st = configRepo.stateSnapshot()
        val known = (st.products.map { it.fileName } +
            st.finishedProducts.map { it.fileName }).toSet()
        allFiles().filterNot { it.name in known }.forEach(::deleteQuietly)
    }

    /** 按 id 集合删文件：一次取快照、一次遍历 */
    private fun deleteFilesByIds(ids: Set<String>) {
        val st = configRepo.stateSnapshot()
        st.products.asSequence()
            .filter { it.id in ids }
            .forEach { deleteQuietly(File(dir, it.fileName)) }
        st.finishedProducts.asSequence()
            .filter { it.id in ids }
            .forEach { deleteQuietly(File(dir, it.fileName)) }
    }

    private fun deleteQuietly(file: File) {
        runCatching { file.delete() }.onFailure {
            Log.w("ProductRepository", "成品文件删除失败：${file.name}", it)
        }
    }

    private fun allFiles(): List<File> =
        dir.listFiles { f -> f.isFile }?.toList() ?: emptyList()

    suspend fun savePlayerConfig(cfg: ProductPlayerConfig) {
        configRepo.saveProductPlayer(cfg)
    }
}
