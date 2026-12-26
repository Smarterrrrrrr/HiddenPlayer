package com.log.hiddenplayer.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger

/**
 * 视频首帧缩略图缓存：
 * - 内存 LRU（按当前路径）
 * - 磁盘缓存（cacheDir/video_thumbs/<hash>.jpg，key 含路径+大小+修改时间，文件变了自动失效）
 * - 最多同时解码 2 个视频，避免滚动网格时并发解码把主线程/CPU 拖卡
 * - 播放页打开时相册页已整体移出组合，不会再有缩略图请求；这里不再做 80ms 轮询等待，
 *   避免播放期间后台协程反复空转唤醒
 */
object VideoThumbCache {
    private const val MAX_DISK_FILES = 400
    private const val DISK_DIR = "video_thumbs"
    /** 每写入这么多张缩略图才检查一次磁盘裁剪，不再每张都 listFiles + 全排序 */
    private const val TRIM_CHECK_EVERY = 32

    private val maxKb = (Runtime.getRuntime().maxMemory() / 1024L / 8L)
        .coerceAtMost(32L * 1024L)
        .toInt()

    private val cache = object : LruCache<String, Bitmap>(maxKb) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.byteCount / 1024).coerceAtLeast(1)
    }

    private val decodeLimiter = Semaphore(2)
    private val diskWritesSinceTrim = AtomicInteger(0)

    @Volatile
    private var diskDir: File? = null

    fun init(context: Context) {
        if (diskDir != null) return
        synchronized(this) {
            if (diskDir == null) {
                val dir = File(context.applicationContext.cacheDir, DISK_DIR)
                if (!dir.exists()) dir.mkdirs()
                diskDir = dir
            }
        }
    }

    fun peek(path: String): Bitmap? = cache.get(path)

    suspend fun load(context: Context, file: File): Bitmap? = withContext(Dispatchers.IO) {
        val memKey = file.absolutePath
        cache.get(memKey)?.let { return@withContext it }
        init(context)

        val disk = diskFile(file)
        if (disk != null && disk.isFile) {
            val fromDisk = runCatching { BitmapFactory.decodeFile(disk.absolutePath) }.getOrNull()
            if (fromDisk != null) {
                cache.put(memKey, fromDisk)
                runCatching { disk.setLastModified(System.currentTimeMillis()) }
                return@withContext fromDisk
            }
            runCatching { disk.delete() }
        }

        decodeLimiter.acquire()
        try {
            cache.get(memKey)?.let { return@withContext it }
            val bmp = createThumb(file) ?: return@withContext null
            cache.put(memKey, bmp)
            if (disk != null) {
                runCatching {
                    FileOutputStream(disk).use { os ->
                        bmp.compress(Bitmap.CompressFormat.JPEG, 85, os)
                    }
                }.onFailure { runCatching { disk.delete() } }
                if (diskWritesSinceTrim.incrementAndGet() >= TRIM_CHECK_EVERY) {
                    diskWritesSinceTrim.set(0)
                    trimDiskIfNeeded()
                }
            }
            bmp
        } finally {
            decodeLimiter.release()
        }
    }

    private fun diskFile(file: File): File? {
        val dir = diskDir ?: return null
        if (!dir.exists() && !dir.mkdirs()) return null
        val raw = "${file.absolutePath}|${file.length()}|${file.lastModified()}"
        val digest = MessageDigest.getInstance("MD5").digest(raw.toByteArray())
        val name = digest.joinToString("") { "%02x".format(it.toInt() and 0xFF) } + ".jpg"
        return File(dir, name)
    }

    private fun trimDiskIfNeeded() {
        val dir = diskDir ?: return
        val files = runCatching { dir.listFiles() }.getOrNull() ?: return
        if (files.size <= MAX_DISK_FILES) return
        val keep = (MAX_DISK_FILES * 4 / 5).coerceAtLeast(1)
        runCatching {
            files.sortedBy { it.lastModified() }
                .take((files.size - keep).coerceAtLeast(0))
                .forEach { it.delete() }
        }
    }

    private fun createThumb(file: File): Bitmap? {
        // 直接用 getScaledFrameAtTime 按 480px 解码：不会先解出一张 4K/8K 全尺寸帧再缩放，
        // 大视频滚动时内存峰值低很多，也不会因为超大 Bitmap 触发 OOM
        val mmr = MediaMetadataRetriever()
        return try {
            runCatching {
                mmr.setDataSource(file.absolutePath)
                mmr.getScaledFrameAtTime(
                    1_000_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    480,
                    480,
                ) ?: mmr.getScaledFrameAtTime(
                    0L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    480,
                    480,
                )
            }.getOrNull()
        } finally {
            runCatching { mmr.release() }
        }
    }
}
