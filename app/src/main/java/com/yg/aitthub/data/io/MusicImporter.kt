package com.yg.aitthub.data.io

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.yg.aitthub.data.model.MusicTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * 音乐文件导入。
 *
 * 关键点：
 * 1. 用 SAF（OpenDocument）拿 URI，不申请存储权限
 * 2. 立刻申请持久化读权限，否则重启后 URI 失效
 * 3. 用 MediaMetadataRetriever 读时长，失败不影响导入
 */
object MusicImporter {

    /** 支持的音频 MIME */
    val MIME_FILTER = arrayOf(
        "audio/*",
        "audio/mpeg",
        "audio/mp4",
        "audio/aac",
        "audio/flac",
        "audio/ogg",
        "audio/wav",
        "audio/x-wav",
        "audio/x-m4a",
    )

    suspend fun import(context: Context, uris: List<Uri>): List<MusicTrack> =
        withContext(Dispatchers.IO) {
            uris.mapNotNull { importOne(context, it) }
        }

    private fun importOne(context: Context, uri: Uri): MusicTrack? {
        return try {
            // 持久化权限：不申请的话重启后读不到
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }

            val meta = queryMeta(context, uri)
            val name = meta.first
            val size = meta.second

            val mime = context.contentResolver.getType(uri) ?: guessMime(name)
            val duration = readDuration(context, uri)

            MusicTrack(
                id = UUID.randomUUID().toString(),
                uri = uri.toString(),
                title = name.substringBeforeLast('.', name).ifBlank { "未命名" },
                durationMs = duration,
                sizeBytes = size,
                mimeType = mime,
            )
        } catch (e: Exception) {
            null
        }
    }

    /** 查询显示名与大小 */
    private fun queryMeta(context: Context, uri: Uri): Pair<String, Long> {
        return runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                if (c.moveToFirst()) {
                    val name = if (nameIdx >= 0) c.getString(nameIdx) ?: "未命名" else "未命名"
                    val size = if (sizeIdx >= 0) c.getLong(sizeIdx) else 0L
                    name to size
                } else "未命名" to 0L
            } ?: ("未命名" to 0L)
        }.getOrDefault("未命名" to 0L)
    }

    /** 读时长，失败返回 0 */
    private fun readDuration(context: Context, uri: Uri): Long {
        return runCatching {
            MediaMetadataRetriever().use { r ->
                r.setDataSource(context, uri)
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
            }
        }.getOrDefault(0L)
    }

    private fun guessMime(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "mp3" -> "audio/mpeg"
        "m4a", "aac" -> "audio/mp4"
        "flac" -> "audio/flac"
        "ogg", "opus" -> "audio/ogg"
        "wav" -> "audio/wav"
        else -> "audio/mpeg"
    }

    /** 格式化文件大小 */
    fun formatSize(bytes: Long): String = when {
        bytes <= 0 -> ""
        bytes < 1024 -> "${bytes}B"
        bytes < 1024 * 1024 -> "${bytes / 1024}KB"
        else -> String.format("%.1fMB", bytes / 1024f / 1024f)
    }
}
