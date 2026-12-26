package com.log.hiddenplayer.data

import java.io.BufferedWriter
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** 单个媒体文件的扫描结果缓存（路径 + 大小 + 修改时间 匹配才复用） */
data class CachedMeta(
    val path: String,
    val size: Long,
    val modified: Long,
    val type: MediaType,
    val embeddedOffset: Long = -1L,
    val embeddedLength: Long = -1L,
    val pairedVideoPath: String? = null,
)

/**
 * 扫描结果索引：持久化在应用私有目录 scan_index.txt。
 * 启动时先用快照秒开列表，再增量核对文件系统，只有新增/改动文件才重新解析。
 */
class ScanCache(private val file: File) {
    private val map = ConcurrentHashMap<String, CachedMeta>()

    @Volatile
    private var dirty = false

    /** 索引延迟加载：第一次真正用到时才读文件（在 IO 线程），避免在 ViewModel 构造时占用主线程 */
    @Volatile
    private var loaded = false
    private val loadLock = Any()

    private fun ensureLoaded() {
        if (loaded) return
        synchronized(loadLock) {
            if (loaded) return
            runCatching { load() }
            loaded = true
        }
    }

    fun get(path: String, size: Long, modified: Long): CachedMeta? {
        ensureLoaded()
        val m = map[path] ?: return null
        return if (m.size == size && m.modified == modified) m else null
    }

    fun put(meta: CachedMeta) {
        ensureLoaded()
        // 值没有变化就不置脏：之前每次扫描都会无条件置脏，导致每次启动都要把整份索引重写一遍
        val changed = map.put(meta.path, meta) != meta
        if (changed) dirty = true
    }

    fun remove(path: String) {
        ensureLoaded()
        if (map.remove(path) != null) dirty = true
    }

    /** 删除某个目录下已经不存在的文件缓存（前缀按目录边界匹配，避免误删同名前缀的其它目录） */
    fun pruneUnder(rootPath: String, seen: Set<String>) {
        ensureLoaded()
        val prefix = rootPath.trimEnd(File.separatorChar) + File.separator
        val it = map.keys.iterator()
        var changed = false
        while (it.hasNext()) {
            val key = it.next()
            if (key.startsWith(prefix) && key !in seen) {
                it.remove()
                changed = true
            }
        }
        if (changed) dirty = true
    }

    /** 先用缓存里的旧结果立即展示（只保留磁盘上仍存在的文件），随后再由真实扫描校正 */
    fun snapshotUnder(rootPath: String): List<MediaEntry> {
        ensureLoaded()
        val prefix = rootPath.trimEnd(File.separatorChar) + File.separator
        val pairedVideos = HashSet<String>()
        for (meta in map.values) {
            if (meta.path.startsWith(prefix) && meta.type == MediaType.LIVE) {
                meta.pairedVideoPath?.let { pairedVideos.add(it) }
            }
        }
        val out = ArrayList<MediaEntry>()
        for (meta in map.values) {
            if (!meta.path.startsWith(prefix)) continue
            val f = File(meta.path)
            if (!f.isFile) continue
            when (meta.type) {
                MediaType.IMAGE -> {
                    if (MediaScanner.extensionOf(f.name) !in MediaScanner.IMAGE_EXTS_PUBLIC) continue
                    out.add(MediaEntry(f, MediaType.IMAGE, meta.size, meta.modified))
                }

                MediaType.VIDEO -> {
                    if (meta.path in pairedVideos) continue
                    if (MediaScanner.extensionOf(f.name) !in MediaScanner.VIDEO_EXTS_PUBLIC) continue
                    out.add(MediaEntry(f, MediaType.VIDEO, meta.size, meta.modified))
                }

                MediaType.LIVE -> {
                    if (meta.embeddedLength > 0L && meta.embeddedOffset >= 0L) {
                        out.add(
                            MediaEntry(
                                file = f,
                                type = MediaType.LIVE,
                                sizeBytes = meta.size,
                                lastModified = meta.modified,
                                embeddedVideoOffset = meta.embeddedOffset,
                                embeddedVideoLength = meta.embeddedLength,
                            ),
                        )
                    } else {
                        val pairedPath = meta.pairedVideoPath ?: continue
                        val paired = File(pairedPath)
                        if (!paired.isFile) continue
                        // 快照构造在 IO 线程执行：这里顺手取一次配对视频大小，
                        // 之后的排序 / 界面显示直接用 totalSizeBytes，不再做文件 stat
                        out.add(
                            MediaEntry(
                                file = f,
                                type = MediaType.LIVE,
                                sizeBytes = meta.size,
                                lastModified = meta.modified,
                                pairedVideoFile = paired,
                                pairedVideoSizeBytes = paired.length(),
                            ),
                        )
                    }
                }
            }
        }
        // 不在这里排序：展示前会由 MainViewModel.ordered() 按当前排序方式统一排序
        return out
    }

    fun save() {
        ensureLoaded()
        if (!dirty) return
        dirty = false
        runCatching {
            file.parentFile?.let { if (!it.exists()) it.mkdirs() }
            val tmp = File(file.parentFile, file.name + ".tmp")
            BufferedWriter(tmp.bufferedWriter()).use { w ->
                w.write("v1\n")
                for (m in map.values) {
                    w.write(encode(m))
                    w.newLine()
                }
            }
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }

    private fun load() {
        if (!file.isFile) return
        file.forEachLine { line ->
            if (line.isEmpty() || line == "v1") return@forEachLine
            decode(line)?.let { map[it.path] = it }
        }
    }

    private fun encode(m: CachedMeta): String {
        val t = when (m.type) {
            MediaType.IMAGE -> "I"
            MediaType.VIDEO -> "V"
            MediaType.LIVE -> "L"
        }
        return listOf(
            escape(m.path),
            m.size.toString(),
            m.modified.toString(),
            t,
            m.embeddedOffset.toString(),
            m.embeddedLength.toString(),
            escape(m.pairedVideoPath ?: ""),
        ).joinToString("\t")
    }

    private fun decode(line: String): CachedMeta? {
        val p = line.split('\t')
        if (p.size < 7) return null
        val path = unescape(p[0])
        val type = when (p[3]) {
            "I" -> MediaType.IMAGE
            "V" -> MediaType.VIDEO
            "L" -> MediaType.LIVE
            else -> return null
        }
        return CachedMeta(
            path = path,
            size = p[1].toLongOrNull() ?: return null,
            modified = p[2].toLongOrNull() ?: return null,
            type = type,
            embeddedOffset = p[4].toLongOrNull() ?: -1L,
            embeddedLength = p[5].toLongOrNull() ?: -1L,
            pairedVideoPath = unescape(p[6]).takeIf { it.isNotEmpty() },
        )
    }

    private fun escape(s: String): String = buildString(s.length + 8) {
        for (c in s) {
            when (c) {
                '\\' -> append("\\\\")
                '\t' -> append("\\t")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                else -> append(c)
            }
        }
    }

    private fun unescape(s: String): String {
        if ('\\' !in s) return s
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (s[i + 1]) {
                    't' -> sb.append('\t')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    '\\' -> sb.append('\\')
                    else -> { sb.append(c); sb.append(s[i + 1]) }
                }
                i += 2
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }
}
