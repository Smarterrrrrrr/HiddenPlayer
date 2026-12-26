package com.log.hiddenplayer.util

import android.content.Context
import com.log.hiddenplayer.data.MediaEntry
import com.log.hiddenplayer.data.MediaType
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest

/**
 * 把 Live 图的视频部分解析成 ExoPlayer 可播放的普通文件：
 * - 双文件 Live 图：直接返回配对视频
 * - 单文件内嵌：把文件尾部 MP4 区间抽取到应用缓存目录（不改动原文件）
 */
object LivePhotoCache {
    private const val CACHE_DIR = "live_photos"
    private const val MAX_AGE_MS = 14L * 24 * 60 * 60 * 1000

    fun resolve(context: Context, entry: MediaEntry): File? {
        // 普通视频直接播放原文件
        if (entry.type == MediaType.VIDEO) {
            return entry.file.takeIf { it.isFile && it.length() > 0L }
        }
        entry.pairedVideoFile?.let { paired ->
            if (paired.isFile && paired.length() > 0L) return paired
            return null
        }
        if (!entry.isEmbeddedLive) return null

        val dir = File(context.cacheDir, CACHE_DIR)
        if (!dir.exists() && !dir.mkdirs()) return null

        val key = md5(
            "${entry.path}|${entry.sizeBytes}|${entry.lastModified}|" +
                "${entry.embeddedVideoOffset}|${entry.embeddedVideoLength}",
        )
        val out = File(dir, "live_$key.mp4")
        if (out.isFile && out.length() == entry.embeddedVideoLength) return out

        return try {
            RandomAccessFile(entry.file, "r").use { input ->
                input.seek(entry.embeddedVideoOffset)
                out.outputStream().use { os ->
                    val buffer = ByteArray(256 * 1024)
                    var remaining = entry.embeddedVideoLength
                    while (remaining > 0L) {
                        val want = minOf(buffer.size.toLong(), remaining).toInt()
                        val read = input.read(buffer, 0, want)
                        if (read <= 0) break
                        os.write(buffer, 0, read)
                        remaining -= read
                    }
                    if (remaining > 0L) throw IllegalStateException("truncated")
                }
            }
            if (out.length() == entry.embeddedVideoLength) {
                out
            } else {
                out.delete()
                null
            }
        } catch (e: Exception) {
            out.delete()
            null
        }
    }

    fun cleanup(context: Context) {
        try {
            val dir = File(context.cacheDir, CACHE_DIR)
            val now = System.currentTimeMillis()
            dir.listFiles()?.forEach { f ->
                if (now - f.lastModified() > MAX_AGE_MS) f.delete()
            }
        } catch (_: Exception) {
        }
    }

    private fun md5(text: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(text.toByteArray())
        return digest.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    }
}
