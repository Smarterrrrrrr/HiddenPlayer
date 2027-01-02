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

/** 自动播放时图片停留秒数的可选范围（秒，可在设置中滑块调节或手动输入） */
const val IMAGE_AUTOPLAY_MIN_SEC = 1
const val IMAGE_AUTOPLAY_MAX_SEC = 60
const val IMAGE_AUTOPLAY_DEFAULT_SEC = 3

/**
 * 视频左右滑动快进 / 倒退的灵敏度档位（1~20，可在设置中滑块调节或手动输入）。
 * 每 1 档表示横向每滑动 1dp 跳转 50ms（即滑动 100dp ≈ 5 秒 × 档位）；
 * 档位越高，相同滑动距离对应的跳转时长越长。
 */
const val SEEK_SENSITIVITY_MIN = 1
const val SEEK_SENSITIVITY_MAX = 20
const val SEEK_SENSITIVITY_DEFAULT = 3
const val SEEK_MS_PER_DP_PER_LEVEL = 50f

/** 侧边收藏按钮纵向位置（占屏幕高度比例，从屏幕顶部算起；默认 0.62 参考抖音右侧“喜欢”按钮） */
const val SIDE_FAVORITE_Y_MIN = 0.15f
const val SIDE_FAVORITE_Y_MAX = 0.85f
const val SIDE_FAVORITE_Y_DEFAULT = 0.62f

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
    /** 播放视频时是否允许左右滑动快进 / 倒退（右滑快进、左滑倒退） */
    val seekGestureEnabled: Boolean = true,
    /** 左右滑动快进的灵敏度档位（见 SEEK_SENSITIVITY_* 常量） */
    val seekSensitivity: Int = SEEK_SENSITIVITY_DEFAULT,
    /** 播放页底部收藏按钮左侧是否显示删除按钮 */
    val feedDeleteButtonEnabled: Boolean = true,
    /** 播放视频时是否允许长按屏幕侧边 2 倍速快进 */
    val longPressFastForwardEnabled: Boolean = true,
    /** 是否在屏幕侧边显示小收藏按钮 */
    val sideFavoriteEnabled: Boolean = true,
    /** 侧边收藏按钮是否放在左侧（默认右侧） */
    val sideFavoriteOnLeft: Boolean = false,
    /** 侧边收藏按钮纵向位置比例（0 = 顶部，1 = 底部） */
    val sideFavoriteY: Float = SIDE_FAVORITE_Y_DEFAULT,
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
