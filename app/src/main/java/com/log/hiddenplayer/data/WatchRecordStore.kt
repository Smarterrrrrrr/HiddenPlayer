package com.log.hiddenplayer.data

import java.io.File
import java.io.FileOutputStream

/**
 * 观看记录独立存储（应用私有文件 watch_records.txt），从设置所在的 SharedPreferences 里拆出来：
 * - 以前每条 wr:<path> 都存在 hidden_player 这份 prefs 里，每次 apply() 都要把整份 XML 重新序列化，
 *   记录几千条后自动连播每 3 秒标一次已看都会触发整份重写，冷启动读取也会一次性解析整份 XML；
 * - 现在每次变化只向日志文件追加一行（U=写入/更新，D=删除），加载时按顺序回放；
 * - 日志行数明显多于有效记录时（反复更新 / 删除积累），在加载时压缩重写一次。
 * 所有方法都是同步文件操作，必须在 IO 线程调用；内部加锁保证同一进程内的写入顺序与整份替换的原子性。
 */
class WatchRecordStore(private val file: File) {
    private val lock = Any()

    fun exists(): Boolean = file.isFile

    fun load(): Map<String, WatchRecord> = synchronized(lock) {
        val map = LinkedHashMap<String, WatchRecord>()
        var lines = 0
        if (file.isFile) {
            runCatching {
                file.bufferedReader().use { reader ->
                    reader.forEachLine { line ->
                        if (line.isEmpty()) return@forEachLine
                        lines++
                        applyLine(map, line)
                    }
                }
            }
        }
        if (lines > map.size * 2 + 512) rewriteLocked(map)
        map
    }

    /** 追加一批变更：先写删除（旧路径），再写写入（新路径）；同一批里同时出现的新路径不会再写删除 */
    fun append(upserts: Map<String, WatchRecord>, removals: Collection<String>) {
        if (upserts.isEmpty() && removals.isEmpty()) return
        synchronized(lock) {
            runCatching {
                ensureParent()
                FileOutputStream(file, true).bufferedWriter().use { writer ->
                    for (path in removals) {
                        if (path in upserts) continue
                        writer.write("D\t")
                        writer.write(escape(path))
                        writer.newLine()
                    }
                    for ((path, record) in upserts) {
                        writer.write("U\t")
                        writer.write(escape(path))
                        writer.write("\t")
                        writer.write(encodeRecord(record))
                        writer.newLine()
                    }
                }
            }
        }
    }

    /** 整份替换（备份恢复 / 旧数据迁移）：先写临时文件再改名，避免写一半断电留下坏文件 */
    fun replaceAll(records: Map<String, WatchRecord>) {
        synchronized(lock) { rewriteLocked(records) }
    }

    private fun rewriteLocked(records: Map<String, WatchRecord>) {
        runCatching {
            ensureParent()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.bufferedWriter().use { writer ->
                for ((path, record) in records) {
                    writer.write("U\t")
                    writer.write(escape(path))
                    writer.write("\t")
                    writer.write(encodeRecord(record))
                    writer.newLine()
                }
            }
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }

    private fun ensureParent() {
        file.parentFile?.let { if (!it.exists()) it.mkdirs() }
    }

    private fun applyLine(map: MutableMap<String, WatchRecord>, line: String) {
        when {
            line.startsWith("U\t") -> {
                val rest = line.substring(2)
                val sep = rest.indexOf('\t')
                if (sep <= 0) return
                val path = unescape(rest.substring(0, sep))
                val record = decodeRecord(rest.substring(sep + 1)) ?: return
                map[path] = record
            }

            line.startsWith("D\t") -> {
                val path = unescape(line.substring(2))
                map.remove(path)
            }
        }
    }

    private fun encodeRecord(rec: WatchRecord): String =
        "${if (rec.watched) 1 else 0}|${rec.positionMs}|${rec.durationMs}|${rec.lastWatchedAt}"

    private fun decodeRecord(raw: String): WatchRecord? {
        val p = raw.split('|')
        if (p.size < 4) return null
        return WatchRecord(
            watched = p[0] == "1",
            positionMs = p[1].toLongOrNull() ?: 0L,
            durationMs = p[2].toLongOrNull() ?: 0L,
            lastWatchedAt = p[3].toLongOrNull() ?: 0L,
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
                    else -> {
                        sb.append(c)
                        sb.append(s[i + 1])
                    }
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
