package com.log.hiddenplayer.data

import java.io.File
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/**
 * 直接通过 File API 递归扫描目录，不依赖 MediaStore（它不索引 "." 开头的隐藏目录）。
 * 同时识别 Live 图：
 * 1) 单文件：JPEG / HEIC / AVIF 头部 XMP 声明并在文件尾部内嵌 MP4（小米、OPPO、Google 动态照片）
 * 2) 双文件：同目录下同名主图 + MP4/MOV（iPhone、vivo 等；兼容 xxx.jpg 与 xxx_motion.mp4）
 *
 * 性能：
 * - 传入 [ScanCache] 时先按 路径+大小+修改时间 命中缓存，只解析新增/改动文件；
 * - walk 时每个文件只取一次长度与修改时间，后面配对 / 构造条目 / 配对视频大小都直接用这份结果；
 * - 还需要解析的文件用固定线程池并行解析；
 * - 支持 [onProgress] 进度回调（当前完成数 / 总数）；
 * - 返回结果不排序：展示前由 MainViewModel.ordered() 按当前排序方式统一排序，避免每次扫描白排一遍。
 */
object MediaScanner {
    private val VIDEO_EXTS = setOf(
        "mp4", "mkv", "webm", "mov", "m4v", "avi", "flv", "wmv",
        "3gp", "ts", "m2ts", "mpg", "mpeg", "rmvb", "rm", "vob", "ogv",
    )
    private val IMAGE_EXTS = setOf(
        "jpg", "jpeg", "png", "gif", "webp", "bmp",
        "heic", "heif", "avif", "jfif", "dng",
    )
    internal val VIDEO_EXTS_PUBLIC: Set<String> get() = VIDEO_EXTS
    internal val IMAGE_EXTS_PUBLIC: Set<String> get() = IMAGE_EXTS
    private val MOTION_PARSE_EXTS = setOf("jpg", "jpeg", "heic", "heif", "avif")
    private val PAIR_SUFFIXES = listOf("_motion", "_live", "_dynamic")

    private const val MAX_DEPTH = 16
    private const val PARALLEL_THRESHOLD = 3
    private const val PARSE_THREADS = 4

    /** walk 阶段一次取好的文件元信息：避免后面图片 / 视频两遍扫描重复 stat */
    private class ScannedFile(val file: File, val size: Long, val modified: Long)

    fun extensionOf(name: String): String = name.substringAfterLast('.', "").lowercase(Locale.ROOT)

    fun typeOf(name: String): MediaType? = when (extensionOf(name)) {
        in VIDEO_EXTS -> MediaType.VIDEO
        in IMAGE_EXTS -> MediaType.IMAGE
        else -> null
    }

    fun scan(
        dir: File,
        cache: ScanCache? = null,
        onProgress: ((done: Int, total: Int) -> Unit)? = null,
    ): List<MediaEntry> {
        val files = ArrayList<ScannedFile>()
        walk(dir, files, 0)

        val imageInfos = files.filter { extensionOf(it.file.name) in IMAGE_EXTS }
        val videoInfos = files.filter { extensionOf(it.file.name) in VIDEO_EXTS }
        val total = imageInfos.size + videoInfos.size
        var done = 0
        var lastReported = -1
        var lastReportNs = 0L
        // 进度回调按时间节流（约 80ms 一次）：以前每 8 个文件就回调一次，
        // 扫描几千个文件的文件夹时会在主线程堆积大量进度更新与界面重组
        fun report(force: Boolean = false) {
            if (total <= 0) return
            val now = System.nanoTime()
            if (!force && done != total && now - lastReportNs < 80_000_000L) return
            if (done != lastReported) {
                lastReported = done
                lastReportNs = now
                onProgress?.invoke(done, total)
            }
        }

        val videoByPath = HashMap<String, ScannedFile>(videoInfos.size)
        for (v in videoInfos) videoByPath[v.file.absolutePath] = v

        // 同目录视频：先按精确同名，再按去掉 _motion/_live 等后缀的宽松同名
        val exactVideos = HashMap<String, MutableList<ScannedFile>>()
        val looseVideos = HashMap<String, MutableList<ScannedFile>>()
        for (v in videoInfos) {
            exactVideos.getOrPut(baseKey(v.file)) { ArrayList() }.add(v)
            looseVideos.getOrPut(looseVideoKey(v.file)) { ArrayList() }.add(v)
        }

        val usedVideos = HashSet<String>()
        val imageOut = arrayOfNulls<MediaEntry>(imageInfos.size)
        val toParse = ArrayList<Int>()

        fun takeUnused(map: Map<String, List<ScannedFile>>, key: String, selfPath: String): ScannedFile? {
            val list = map[key] ?: return null
            for (v in list) {
                val path = v.file.absolutePath
                if (path == selfPath) continue
                if (path in usedVideos) continue
                return v
            }
            return null
        }

        // 第一遍：图片（命中缓存 / 双文件配对 / 放入待解析队列）
        for (idx in imageInfos.indices) {
            val info = imageInfos[idx]
            val f = info.file
            val ext = extensionOf(f.name)
            val size = info.size
            val mtime = info.modified

            val cached = cache?.get(f.absolutePath, size, mtime)
            if (cached != null) {
                when {
                    cached.type == MediaType.LIVE && cached.embeddedLength > 0L && cached.embeddedOffset >= 0L -> {
                        imageOut[idx] = MediaEntry(
                            file = f,
                            type = MediaType.LIVE,
                            sizeBytes = size,
                            lastModified = mtime,
                            embeddedVideoOffset = cached.embeddedOffset,
                            embeddedVideoLength = cached.embeddedLength,
                        )
                        done++
                        report()
                        continue
                    }

                    cached.type == MediaType.LIVE && cached.pairedVideoPath != null -> {
                        val pv = cached.pairedVideoPath
                        val pairedInfo = videoByPath[pv]
                        if (pairedInfo != null && pv !in usedVideos) {
                            usedVideos += pv
                            imageOut[idx] = MediaEntry(
                                file = f,
                                type = MediaType.LIVE,
                                sizeBytes = size,
                                lastModified = mtime,
                                pairedVideoFile = pairedInfo.file,
                                pairedVideoSizeBytes = pairedInfo.size,
                            )
                            done++
                            report()
                            continue
                        }
                        // 配对视频丢失或被占用 → 落到下面重新配对 / 重新解析
                    }

                    cached.type == MediaType.IMAGE -> {
                        imageOut[idx] = MediaEntry(f, MediaType.IMAGE, size, mtime)
                        done++
                        report()
                        continue
                    }
                }
            }

            val paired = takeUnused(exactVideos, baseKey(f), f.absolutePath)
                ?: takeUnused(looseVideos, baseKey(f), f.absolutePath)
            if (paired != null) {
                val pairedPath = paired.file.absolutePath
                usedVideos += pairedPath
                imageOut[idx] = MediaEntry(
                    file = f,
                    type = MediaType.LIVE,
                    sizeBytes = size,
                    lastModified = mtime,
                    pairedVideoFile = paired.file,
                    pairedVideoSizeBytes = paired.size,
                )
                cache?.put(
                    CachedMeta(
                        path = f.absolutePath,
                        size = size,
                        modified = mtime,
                        type = MediaType.LIVE,
                        pairedVideoPath = pairedPath,
                    ),
                )
                done++
                report()
                continue
            }

            if (ext in MOTION_PARSE_EXTS) {
                toParse.add(idx)
            } else {
                imageOut[idx] = MediaEntry(f, MediaType.IMAGE, size, mtime)
                cache?.put(CachedMeta(f.absolutePath, size, mtime, MediaType.IMAGE))
                done++
                report()
            }
        }

        // 第二遍：并行解析尚未缓存的图片是否内嵌动态照片视频
        if (toParse.isNotEmpty()) {
            val parsed = arrayOfNulls<MotionPhotoParser.EmbeddedVideo>(toParse.size)
            if (toParse.size <= PARALLEL_THRESHOLD) {
                for (i in toParse.indices) {
                    parsed[i] = runCatching { MotionPhotoParser.parse(imageInfos[toParse[i]].file) }.getOrNull()
                }
            } else {
                val threads = minOf(PARSE_THREADS, Runtime.getRuntime().availableProcessors().coerceAtLeast(1))
                val pool = Executors.newFixedThreadPool(threads)
                try {
                    val futures = toParse.indices.map { i ->
                        val file = imageInfos[toParse[i]].file
                        pool.submit(Callable { runCatching { MotionPhotoParser.parse(file) }.getOrNull() })
                    }
                    for (i in toParse.indices) {
                        parsed[i] = runCatching { futures[i].get() }.getOrNull()
                    }
                } finally {
                    runCatching { pool.shutdownNow() }
                }
            }
            for (i in toParse.indices) {
                val idx = toParse[i]
                val info = imageInfos[idx]
                val f = info.file
                val size = info.size
                val mtime = info.modified
                val e = parsed[i]
                if (e != null) {
                    imageOut[idx] = MediaEntry(
                        file = f,
                        type = MediaType.LIVE,
                        sizeBytes = size,
                        lastModified = mtime,
                        embeddedVideoOffset = e.offset,
                        embeddedVideoLength = e.length,
                    )
                    cache?.put(
                        CachedMeta(
                            path = f.absolutePath,
                            size = size,
                            modified = mtime,
                            type = MediaType.LIVE,
                            embeddedOffset = e.offset,
                            embeddedLength = e.length,
                        ),
                    )
                } else {
                    imageOut[idx] = MediaEntry(f, MediaType.IMAGE, size, mtime)
                    cache?.put(CachedMeta(f.absolutePath, size, mtime, MediaType.IMAGE))
                }
                done++
                report()
            }
        }

        val result = ArrayList<MediaEntry>(total)
        for (m in imageOut) if (m != null) result.add(m)

        // 第三遍：独立视频（已被配对成 Live 图的视频不重复出现）
        for (info in videoInfos) {
            val f = info.file
            val path = f.absolutePath
            if (path in usedVideos) {
                // 已作为 Live 配对视频，不再作为独立视频出现，同时清掉旧的独立视频缓存
                cache?.remove(path)
                done++
                report()
                continue
            }
            result += MediaEntry(f, MediaType.VIDEO, info.size, info.modified)
            cache?.put(CachedMeta(path, info.size, info.modified, MediaType.VIDEO))
            done++
            report()
        }
        report(force = true)

        // 清理该目录下已不存在的缓存条目
        if (cache != null) {
            val seen = HashSet<String>(total)
            for (info in imageInfos) seen.add(info.file.absolutePath)
            for (info in videoInfos) seen.add(info.file.absolutePath)
            cache.pruneUnder(dir.absolutePath, seen)
        }

        // 不在这里排序：由 MainViewModel.ordered() 按用户当前排序方式（日期 / 大小 / 乱序）统一排序
        return result
    }

    private fun baseKey(file: File): String =
        file.parent.orEmpty() + "/" + file.nameWithoutExtension.lowercase(Locale.ROOT)

    private fun looseVideoKey(file: File): String {
        var base = file.nameWithoutExtension.lowercase(Locale.ROOT)
        for (suffix in PAIR_SUFFIXES) {
            if (base.endsWith(suffix) && base.length > suffix.length) {
                base = base.dropLast(suffix.length)
                break
            }
        }
        return file.parent.orEmpty() + "/" + base
    }

    private fun walk(dir: File, out: MutableList<ScannedFile>, depth: Int) {
        if (depth > MAX_DEPTH) return
        val children = dir.listFiles() ?: return
        for (f in children) {
            if (f.isDirectory) {
                walk(f, out, depth + 1)
            } else {
                val ext = extensionOf(f.name)
                if (ext !in VIDEO_EXTS && ext !in IMAGE_EXTS) continue
                val size = f.length()
                if (size <= 0L) continue
                // 这里一次取好 length + lastModified，后面图片 / 视频处理与配对视频大小都复用
                out += ScannedFile(f, size, f.lastModified())
            }
        }
    }
}
