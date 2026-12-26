package com.log.hiddenplayer.data

data class WatchRecord(
    val watched: Boolean = false,
    /** 旧版本遗留的播放进度字段：现在不记忆播放位置、不再写入，仅随旧数据 / 备份原样保留 */
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val lastWatchedAt: Long = 0L,
)

/** Live 图滑入后的播放策略 */
enum class LivePlayMode(val storage: String, val label: String) {
    /** 滑入自动播放一次，播完停在封面（默认） */
    AUTO_ONCE("auto_once", "自动播放一次"),
    /** 滑入后循环播放，直到离开这一页 */
    LOOP("loop", "循环播放"),
    /** 滑入只显示封面，点击后才播放 */
    MANUAL("manual", "点击播放");

    companion object {
        fun fromStorage(value: String?): LivePlayMode =
            entries.firstOrNull { it.storage == value } ?: AUTO_ONCE
    }
}

/** 网格排序方式（乱序开启时以乱序为准） */
enum class MediaSort(val storage: String, val label: String, val shortLabel: String) {
    DATE_DESC("date_desc", "日期（最新优先）", "日期↓"),
    DATE_ASC("date_asc", "日期（最早优先）", "日期↑"),
    SIZE_DESC("size_desc", "大小（大到小）", "大小↓"),
    SIZE_ASC("size_asc", "大小（小到大）", "大小↑");

    companion object {
        fun fromStorage(value: String?): MediaSort =
            entries.firstOrNull { it.storage == value } ?: DATE_DESC
    }
}

/** 自动播放时图片停留秒数的可选范围（秒） */
const val IMAGE_AUTOPLAY_MIN_SEC = 1
const val IMAGE_AUTOPLAY_MAX_SEC = 20
const val IMAGE_AUTOPLAY_DEFAULT_SEC = 3

data class AppSettings(
    val autoMoveFavorite: Boolean = false,
    val nameColorArgb: Long = 0xFFFFFFFFL,
    val extColorArgb: Long = 0xFFF2C14EL,
    val lockEnabled: Boolean = false,
    val biometricUnlock: Boolean = true,
    val gridColumns: Int = 3,
    val livePlayMode: LivePlayMode = LivePlayMode.AUTO_ONCE,
    /** 自动连播开启时，图片停留在屏幕上的秒数 */
    val imageAutoPlaySec: Int = IMAGE_AUTOPLAY_DEFAULT_SEC,
    val themeAccentArgb: Long = 0xFFF5B942L,
    val sortMode: MediaSort = MediaSort.DATE_DESC,
)

/** 应用内回收站条目：主文件与可选的 Live 配对视频 */
data class TrashRecord(
    val id: String,
    val name: String,
    val kind: String,
    val sizeBytes: Long,
    val deletedAt: Long,
    val originalPath: String,
    val trashPath: String,
    val companionOriginalPath: String? = null,
    val companionTrashPath: String? = null,
)
