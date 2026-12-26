package com.log.hiddenplayer.data

import androidx.compose.runtime.Immutable
import java.io.File

enum class MediaType { IMAGE, VIDEO, LIVE }

@Immutable
data class MediaEntry(
    val file: File,
    val type: MediaType,
    val sizeBytes: Long,
    val lastModified: Long,
    /** 双文件 Live 图（iPhone / vivo 风格）的配对视频；单文件内嵌时为 null */
    val pairedVideoFile: File? = null,
    /** 双文件 Live 图配对视频的字节数：扫描时一次取好，排序 / 底部信息显示不再做文件 IO */
    val pairedVideoSizeBytes: Long = 0L,
    /** 单文件 Live 图内嵌 MP4 的起始偏移；无内嵌时为 -1 */
    val embeddedVideoOffset: Long = -1L,
    /** 单文件 Live 图内嵌 MP4 的字节长度；无内嵌时为 -1 */
    val embeddedVideoLength: Long = -1L,
) {
    val name: String get() = file.name
    val path: String get() = file.absolutePath

    /** 主文件去掉扩展名后的名称（用于拼配对视频与显示） */
    val baseName: String get() = file.nameWithoutExtension

    /** 显示 / 排序用总大小：双文件 Live 图把配对视频也算进去（纯内存计算，不再访问文件系统） */
    val totalSizeBytes: Long
        get() = sizeBytes + pairedVideoSizeBytes

    val isEmbeddedLive: Boolean
        get() = embeddedVideoOffset >= 0L && embeddedVideoLength > 0L
}
