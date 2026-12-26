package com.log.hiddenplayer.data

import java.io.File
import java.io.RandomAccessFile

/**
 * 单文件动态照片（Motion Photo / Live 图）解析：
 * - 小米 HyperOS：新版 Container:Directory(Item:Length) / 旧版 GCamera:MicroVideoOffset
 * - OPPO ColorOS：OpCamera:VideoLength + Container:Directory（可能带 GainMap 项、Item: Length 带空格）
 * - Google Pixel 等其余兼容 Google Motion Photo 规范的 JPEG / HEIC / AVIF
 *
 * 结构：完整封面图片 + 文件末尾追加的 MP4。常见思路是用 XMP 里的视频字节长度倒推
 * 视频起点（offset = 文件大小 - 视频长度），再校验起点处是 MP4 的 ftyp 头。
 * 为了兼容厂商在长度上的误差（隐式 padding、属性和元素两种写法等），本解析器会：
 * 1) 解析 Container Item 中的 video 项长度、以及 MicroVideoOffset / VideoLength 等旧字段；
 * 2) 对每个候选长度先做精确校验，失败时在附近窗口搜索真正的 ftyp 起点；
 * 3) 若仍失败但 XMP 明确声明是动态照片，则在文件尾部扫描带完整盒子校验的 ftyp 起点兜底。
 */
object MotionPhotoParser {
    data class EmbeddedVideo(val offset: Long, val length: Long)

    private const val MAX_HEAD_BYTES = 256 * 1024
    private const val NEAR_WINDOW_BYTES = 512 * 1024
    private const val MAX_TAIL_SCAN_BYTES = 16L * 1024 * 1024
    private const val CHUNK = 256 * 1024

    private val VIDEO_BRANDS = setOf(
        "isom", "iso2", "iso3", "iso4", "iso5", "iso6",
        "mp41", "mp42", "mp71", "avc1", "hev1", "hvc1",
        "mmp4", "msnv", "3gp4", "3gp5", "3gp6", "3g2a",
        "dash", "qt  ", "M4V ", "f4v ", "MSNV",
    )

    private val itemStartRegex = Regex("(?i)<(?:[A-Za-z0-9_.-]+:)?Item(?![A-Za-z0-9_:.-])")
    private val mimeAttrRegex = Regex("(?i)\\bMime\\s*=\\s*[\"']([^\"']+)[\"']")
    private val mimeElemRegex = Regex("(?i)<[^>]*Mime[^>]*>\\s*([^<]+?)\\s*<")
    private val lenAttrRegex = Regex("(?i)\\bLength\\s*=\\s*[\"']?(\\d+)")
    private val lenElemRegex = Regex("(?i)<[^>]*Length[^>]*>\\s*(\\d+)\\s*<")
    private val semanticAttrRegex = Regex("(?i)\\bSemantic\\s*=\\s*[\"']([^\"']+)[\"']")
    private val semanticElemRegex = Regex("(?i)<[^>]*Semantic[^>]*>\\s*([^<]+?)\\s*<")
    private val cameraLengthRegex = Regex(
        "(?i)\\b(?:MicroVideoOffset|MotionPhotoVideoLength|VideoLength)\\b\\s*[:=]\\s*[\"']?(\\d+)",
    )
    /** 明确表示“这是动态照片”的写法：MotionPhoto="1" / MicroVideo="1" / 元素内容为 1 */
    private val motionTrueRegex = Regex(
        "(?i)\\b(?:MotionPhoto|MicroVideo)\\s*(?:=\\s*[\"']?\\s*(?:1|true)\\s*[\"']?|>\\s*(?:1|true)\\s*<)",
    )
    /** 头部快速筛查关键字：普通照片通常一个都不含，可直接跳过全部解析 */
    private val motionHints = arrayOf(
        "MotionPhoto", "MicroVideo", "VideoLength", "Container:Directory", "Item:Length", "Item: Length",
    )

    fun parse(file: File): EmbeddedVideo? {
        val fileLength = file.length()
        if (fileLength < 64L) return null

        val readLength = minOf(fileLength, MAX_HEAD_BYTES.toLong()).toInt()
        val headBytes = ByteArray(readLength)
        try {
            RandomAccessFile(file, "r").use { raf -> raf.readFully(headBytes) }
        } catch (e: Exception) {
            return null
        }

        // 仅处理 JPEG 与 ISO-BMFF 图片（HEIC / HEIF / AVIF）
        val isJpeg = headBytes.size >= 2 &&
            headBytes[0] == 0xFF.toByte() && headBytes[1] == 0xD8.toByte()
        val isIsoBmff = headBytes.size >= 12 &&
            headBytes[4] == 'f'.code.toByte() && headBytes[5] == 't'.code.toByte() &&
            headBytes[6] == 'y'.code.toByte() && headBytes[7] == 'p'.code.toByte()
        if (!isJpeg && !isIsoBmff) return null

        val head = String(headBytes, Charsets.ISO_8859_1)
        // 快速门：头部没有任何动态照片相关字样 → 普通图片，立刻返回，不做正则也不扫文件尾部
        var hasHint = false
        for (hint in motionHints) {
            if (head.contains(hint, ignoreCase = true)) {
                hasHint = true
                break
            }
        }
        if (!hasHint) return null

        val candidates = LinkedHashSet<Long>()
        if (head.contains("Item", ignoreCase = true) && head.contains("Length", ignoreCase = true)) {
            collectContainerVideoLengths(head, candidates)
        }
        for (m in cameraLengthRegex.findAll(head)) {
            m.groupValues[1].toLongOrNull()?.takeIf { it > 16L }?.let { candidates.add(it) }
        }
        // 普通照片的 XMP 里常带 MotionPhoto="0"：既没有视频项长度、也没有明确声明为 1，直接当普通图片
        val explicitMotion = motionTrueRegex.containsMatchIn(head)
        if (candidates.isEmpty() && !explicitMotion) return null

        try {
            RandomAccessFile(file, "r").use { raf ->
                // 1) 候选长度：先精确倒推，再在附近窗口找真正的 ftyp
                for (videoLength in candidates) {
                    if (videoLength <= 16L || videoLength >= fileLength) continue
                    val estOffset = fileLength - videoLength
                    if (looksLikeMp4Start(raf, fileLength, estOffset)) {
                        return EmbeddedVideo(estOffset, fileLength - estOffset)
                    }
                    val nearStart = (estOffset - NEAR_WINDOW_BYTES).coerceAtLeast(0L)
                    val nearEnd = (estOffset + NEAR_WINDOW_BYTES).coerceAtMost(fileLength)
                    scanForFtyp(raf, fileLength, nearStart, nearEnd)?.let { found ->
                        return EmbeddedVideo(found, fileLength - found)
                    }
                }

                // 2) 声明是动态照片但长度字段解析不到 / 偏差过大：尾部扫描兜底
                val tailStart = (fileLength - MAX_TAIL_SCAN_BYTES).coerceAtLeast(0L)
                scanForFtyp(raf, fileLength, tailStart, fileLength)?.let { found ->
                    return EmbeddedVideo(found, fileLength - found)
                }
            }
        } catch (_: Exception) {
            return null
        }
        return null
    }

    /** 解析 <Container:Item .../>（属性式或子元素式），取出 Mime 为视频的项长度 */
    private fun collectContainerVideoLengths(head: String, out: MutableSet<Long>) {
        var searchFrom = 0
        while (searchFrom < head.length) {
            val m = itemStartRegex.find(head, searchFrom) ?: break
            val tagStart = m.range.first
            val tagOpenEnd = head.indexOf('>', m.range.last + 1)
            if (tagOpenEnd < 0) break
            val selfClosing = head.getOrNull(tagOpenEnd - 1) == '/'
            val blockEnd = if (selfClosing) {
                tagOpenEnd + 1
            } else {
                val closeIdx = head.indexOf("</", tagOpenEnd + 1).let { idx ->
                    // 仅当紧随的是本 Item 的闭合标签时才视为块结尾，否则退化为只解析开标签
                    if (idx >= 0) {
                        val closeTagEnd = head.indexOf('>', idx)
                        if (closeTagEnd >= 0 &&
                            head.substring(idx, closeTagEnd).contains("Item", ignoreCase = true)
                        ) {
                            closeTagEnd + 1
                        } else {
                            tagOpenEnd + 1
                        }
                    } else {
                        tagOpenEnd + 1
                    }
                }
                closeIdx
            }
            val block = head.substring(tagStart, blockEnd)
            searchFrom = blockEnd

            val mime = mimeAttrRegex.find(block)?.groupValues?.get(1)
                ?: mimeElemRegex.find(block)?.groupValues?.get(1)
                ?: ""
            val semantic = semanticAttrRegex.find(block)?.groupValues?.get(1)
                ?: semanticElemRegex.find(block)?.groupValues?.get(1)
                ?: ""
            val length = lenAttrRegex.find(block)?.groupValues?.get(1)?.toLongOrNull()
                ?: lenElemRegex.find(block)?.groupValues?.get(1)?.toLongOrNull()
            if (length != null && length > 16L) {
                val isVideo = mime.contains("video/", ignoreCase = true)
                val isMotion = semantic.contains("MotionPhoto", ignoreCase = true)
                if (isVideo || isMotion) out.add(length)
            }
        }
    }

    /** 校验 offset 处是否为合法的 MP4 开头：boxSize + 'ftyp' + 常见视频 brand */
    private fun looksLikeMp4Start(raf: RandomAccessFile, fileLen: Long, offset: Long): Boolean {
        if (offset < 0L || offset + 12L > fileLen) return false
        return try {
            raf.seek(offset)
            val buf = ByteArray(16)
            val read = raf.read(buf)
            if (read < 12) return false
            val boxSize = readUInt32(buf, 0)
            if (boxSize < 16L || boxSize > 4096L) return false
            if (!(buf[4] == 'f'.code.toByte() && buf[5] == 't'.code.toByte() &&
                    buf[6] == 'y'.code.toByte() && buf[7] == 'p'.code.toByte())
            ) return false
            val brand = String(buf, 8, 4, Charsets.ISO_8859_1)
            if (brand !in VIDEO_BRANDS) return false

            // 校验下一个 box 头（如果存在）看起来合理，降低随机字节误判
            val next = offset + boxSize
            if (next + 8L <= fileLen) {
                raf.seek(next)
                val nb = ByteArray(8)
                if (raf.read(nb) >= 8) {
                    val nextSize = readUInt32(nb, 0)
                    val nextType = String(nb, 4, 4, Charsets.ISO_8859_1)
                    if (nextType.any { it.code !in 32..126 }) return false
                    if (nextSize > fileLen - next) return false
                }
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    /** 在 [start, endExclusive) 范围内分块查找 ftyp 起点，返回 MP4 起始偏移 */
    private fun scanForFtyp(
        raf: RandomAccessFile,
        fileLen: Long,
        startIn: Long,
        endExclusiveIn: Long,
    ): Long? {
        val start = (startIn - 4L).coerceAtLeast(0L)
        val endExclusive = endExclusiveIn.coerceAtMost(fileLen)
        if (endExclusive - start < 12L) return null
        val buf = ByteArray(CHUNK)
        var pos = start
        while (pos < endExclusive) {
            val toRead = minOf(CHUNK.toLong(), endExclusive - pos).toInt()
            raf.seek(pos)
            var read = 0
            while (read < toRead) {
                val r = raf.read(buf, read, toRead - read)
                if (r <= 0) break
                read += r
            }
            if (read < 12) break
            var i = 4
            val limit = read - 4
            while (i < limit) {
                if (buf[i] == 'f'.code.toByte() && buf[i + 1] == 't'.code.toByte() &&
                    buf[i + 2] == 'y'.code.toByte() && buf[i + 3] == 'p'.code.toByte()
                ) {
                    val candidate = pos + i - 4
                    if (looksLikeMp4Start(raf, fileLen, candidate)) return candidate
                }
                i++
            }
            if (read < toRead) break
            pos += (read - 8).coerceAtLeast(1)
        }
        return null
    }

    private fun readUInt32(buf: ByteArray, at: Int): Long =
        ((buf[at].toLong() and 0xFF) shl 24) or
            ((buf[at + 1].toLong() and 0xFF) shl 16) or
            ((buf[at + 2].toLong() and 0xFF) shl 8) or
            (buf[at + 3].toLong() and 0xFF)
}
