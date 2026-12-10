package com.yg.aitthub.data.repo

import android.content.Context
import android.util.Log
import com.yg.aitthub.data.model.FinishedAudio
import com.yg.aitthub.data.model.ProductPlayerConfig
import com.yg.aitthub.tts.core.TtsAudio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * 成品音频仓库。
 *
 * 职责：
 * 1. 把 TtsAudio 落盘到 filesDir/products/
 * 2. 元数据交给 ConfigRepository 统一持久化（state.json）
 * 3. 删除时同步删文件和记录
 *
 * 长期保留策略：不做自动清理，完全由用户自行删除。
 */
class ProductRepository(
    private val context: Context,
    private val configRepo: ConfigRepository,
) {
    private val dir = File(context.filesDir, "products").apply { mkdirs() }

    fun fileOf(product: FinishedAudio): File = File(dir, product.fileName)

    /** 保存一份成品，返回元数据。 */
    suspend fun save(
        audio: TtsAudio,
        text: String,
        source: String,
        providerId: String = "",
        voiceName: String = "",
        durationMs: Long = 0,
    ): FinishedAudio = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val fileName = "$id.wav"
        val target = File(dir, fileName)
        target.writeBytes(audio.bytes)

        val meta = FinishedAudio(
            id = id,
            title = text.trim().take(24).ifBlank { "未命名成品" },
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
     * 删除单个成品：先删文件，再删记录。
     * 文件删失败也不影响记录清理——留一个孤儿文件比留一条打不开的记录更好收拾。
     */
    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        deleteFilesByIds(setOf(id))
        configRepo.removeProduct(id)
    }

    /** 批量删除 */
    suspend fun deleteMany(ids: Set<String>) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        deleteFilesByIds(ids)
        configRepo.removeProducts(ids)
    }

    /** 清空所有成品 */
    suspend fun clearAll() = withContext(Dispatchers.IO) {
        allFiles().forEach(::deleteQuietly)
        configRepo.clearProducts()
    }

    /**
     * 清理孤儿文件：目录里有、但状态里没有记录的文件。
     * 异常中断（写了 wav 但没来得及写元数据）会留下这种残留，进成品页时顺手清一次。
     *
     * 判定用 file.name 对 fileName：两边都是纯文件名，
     * 不要拿绝对路径去比，否则永远匹配不上、会把有效成品全删掉。
     */
    suspend fun cleanOrphans() = withContext(Dispatchers.IO) {
        val known = configRepo.stateSnapshot().products.map { it.fileName }.toSet()
        allFiles().filterNot { it.name in known }.forEach(::deleteQuietly)
    }

    /** 按 id 集合删文件：一次取快照、一次遍历，避免逐条全表扫描 */
    private fun deleteFilesByIds(ids: Set<String>) {
        configRepo.stateSnapshot().products
            .asSequence()
            .filter { it.id in ids }
            .forEach { deleteQuietly(fileOf(it)) }
    }

    private fun deleteQuietly(file: File) {
        runCatching { file.delete() }.onFailure {
            Log.w("ProductRepository", "成品文件删除失败：${file.name}", it)
        }
    }

    private fun allFiles(): List<File> =
        dir.listFiles { f -> f.isFile && f.name.endsWith(".wav") }?.toList() ?: emptyList()

    suspend fun savePlayerConfig(cfg: ProductPlayerConfig) {
        configRepo.saveProductPlayer(cfg)
    }
}
