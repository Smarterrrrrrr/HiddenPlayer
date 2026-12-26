package com.log.hiddenplayer.util

import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import com.log.hiddenplayer.data.MediaEntry
import com.log.hiddenplayer.data.MediaType

/**
 * 懒加载媒体像素尺寸（宽 × 高）：
 * - 图片 / Live 图：只读文件头解析边界，不解码整张图；
 * - 视频：MediaMetadataRetriever 读取宽高，并按旋转角换算成显示方向。
 * 结果按 路径 + 大小 + 修改时间 缓存在内存 LRU 里，滑动回看时不再重复读取。
 * 只用于播放页底部信息展示，不参与扫描索引，因此不会拖慢首次扫描。
 */
object MediaDimensions {
    private data class Key(val path: String, val size: Long, val modified: Long)

    private const val MAX_ENTRIES = 300
    private val lock = Any()
    private val cache = object : LinkedHashMap<Key, Pair<Int, Int>>(64, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<Key, Pair<Int, Int>>?,
        ): Boolean = size > MAX_ENTRIES
    }

    private fun keyOf(entry: MediaEntry) = Key(entry.path, entry.sizeBytes, entry.lastModified)

    /** 仅查内存缓存，不触发 IO；未命中返回 null */
    fun cached(entry: MediaEntry): Pair<Int, Int>? {
        val key = keyOf(entry)
        synchronized(lock) {
            val value = cache[key] ?: return null
            return value.takeIf { it.first > 0 && it.second > 0 }
        }
    }

    /** 解析像素尺寸；失败记为 0×0，避免反复重试拖慢滑动 */
    fun resolve(entry: MediaEntry): Pair<Int, Int>? {
        val key = keyOf(entry)
        synchronized(lock) {
            cache[key]?.let { return it.takeIf { p -> p.first > 0 && p.second > 0 } }
        }
        val resolved = runCatching {
            if (entry.type == MediaType.VIDEO) videoSize(entry.path) else imageSize(entry.path)
        }.getOrNull() ?: (0 to 0)
        synchronized(lock) { cache[key] = resolved }
        return resolved.takeIf { it.first > 0 && it.second > 0 }
    }

    private fun imageSize(path: String): Pair<Int, Int>? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, opts)
        val w = opts.outWidth
        val h = opts.outHeight
        return if (w > 0 && h > 0) w to h else null
    }

    private fun videoSize(path: String): Pair<Int, Int>? {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(path)
            val w = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val h = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            if (w <= 0 || h <= 0) return null
            val rotation = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            return if (rotation % 180 != 0) h to w else w to h
        } finally {
            runCatching { retriever.release() }
        }
    }
}
