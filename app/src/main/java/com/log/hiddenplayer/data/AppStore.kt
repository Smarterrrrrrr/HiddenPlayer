package com.log.hiddenplayer.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 本地持久化：所选/已知隐藏文件夹、收藏、设置、回收站与备份。
 * 全部保存在本机（SharedPreferences / 隐藏文件夹内的 json），不联网、不上传。
 *
 * 观看记录单独存放在应用私有文件 watch_records.txt（见 [WatchRecordStore]）：
 * 以前每条 wr:<path> 都存在 hidden_player 这份 SharedPreferences 里，记录多了以后
 * 每次 apply() 都要把整份 XML 重新序列化，冷启动也要同步解析整份 XML；
 * 现在设置所在的 prefs 只保留少量配置，观看记录改为独立文件追加写。
 */
class AppStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("hidden_player", Context.MODE_PRIVATE)
    private val watchStore = WatchRecordStore(File(appContext.filesDir, "watch_records.txt"))

    var selectedFolderPath: String?
        get() = prefs.getString(KEY_FOLDER, null)
        set(value) {
            prefs.edit().putString(KEY_FOLDER, value).apply()
        }

    fun clearSelectedFolder() {
        prefs.edit().remove(KEY_FOLDER).apply()
    }

    /** 记住的多个隐藏文件夹（绝对路径，按添加顺序） */
    var knownFolders: List<String>
        get() {
            return try {
                val raw = prefs.getString(KEY_KNOWN_FOLDERS, null) ?: return emptyList()
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { i ->
                    arr.optString(i).takeIf { it.isNotEmpty() }
                }
            } catch (e: Exception) {
                emptyList()
            }
        }
        set(value) {
            prefs.edit().putString(KEY_KNOWN_FOLDERS, JSONArray(value).toString()).apply()
        }

    var favoritesDirPath: String?
        get() = prefs.getString(KEY_FAVORITES_DIR, null)
        set(value) {
            prefs.edit().putString(KEY_FAVORITES_DIR, value).apply()
        }

    var lastViewedPath: String?
        get() = prefs.getString(KEY_LAST_VIEWED, null)
        set(value) {
            prefs.edit().putString(KEY_LAST_VIEWED, value).apply()
        }

    var favorites: Set<String>
        get() = prefs.getStringSet(KEY_FAVORITES, emptySet())?.toSet() ?: emptySet()
        set(value) {
            prefs.edit().putStringSet(KEY_FAVORITES, value).apply()
        }

    var autoMoveFavorite: Boolean
        get() = prefs.getBoolean(KEY_AUTO_MOVE, false)
        set(value) {
            prefs.edit().putBoolean(KEY_AUTO_MOVE, value).apply()
        }

    var nameColorArgb: Long
        get() = prefs.getLong(KEY_NAME_COLOR, 0xFFFFFFFFL)
        set(value) {
            prefs.edit().putLong(KEY_NAME_COLOR, value).apply()
        }

    var extColorArgb: Long
        get() = prefs.getLong(KEY_EXT_COLOR, 0xFFF2C14EL)
        set(value) {
            prefs.edit().putLong(KEY_EXT_COLOR, value).apply()
        }

    var gridColumns: Int
        get() = prefs.getInt(KEY_GRID_COLUMNS, 3).coerceIn(2, 5)
        set(value) {
            prefs.edit().putInt(KEY_GRID_COLUMNS, value.coerceIn(2, 5)).apply()
        }

    var livePlayMode: String
        get() = prefs.getString(KEY_LIVE_MODE, LivePlayMode.AUTO_ONCE.storage)
            ?: LivePlayMode.AUTO_ONCE.storage
        set(value) {
            prefs.edit().putString(KEY_LIVE_MODE, value).apply()
        }

    /** 自动播放时图片停留秒数（1~20 秒） */
    var imageAutoPlaySec: Int
        get() = prefs.getInt(KEY_IMAGE_AUTOPLAY_SEC, IMAGE_AUTOPLAY_DEFAULT_SEC)
            .coerceIn(IMAGE_AUTOPLAY_MIN_SEC, IMAGE_AUTOPLAY_MAX_SEC)
        set(value) {
            prefs.edit()
                .putInt(
                    KEY_IMAGE_AUTOPLAY_SEC,
                    value.coerceIn(IMAGE_AUTOPLAY_MIN_SEC, IMAGE_AUTOPLAY_MAX_SEC),
                )
                .apply()
        }

    /** 主题强调色（ARGB），默认琥珀金 */
    var themeAccentArgb: Long
        get() = prefs.getLong(KEY_THEME_ACCENT, 0xFFF5B942L)
        set(value) {
            prefs.edit().putLong(KEY_THEME_ACCENT, value).apply()
        }

    /** 网格排序方式 */
    var sortMode: String
        get() = prefs.getString(KEY_SORT_MODE, MediaSort.DATE_DESC.storage)
            ?: MediaSort.DATE_DESC.storage
        set(value) {
            prefs.edit().putString(KEY_SORT_MODE, value).apply()
        }

    /** 视频左右滑动快进 / 倒退手势 */
    var seekGestureEnabled: Boolean
        get() = prefs.getBoolean(KEY_SEEK_GESTURE, true)
        set(value) {
            prefs.edit().putBoolean(KEY_SEEK_GESTURE, value).apply()
        }

    /** 滑动快进灵敏度档位（1~10） */
    var seekSensitivity: Int
        get() = prefs.getInt(KEY_SEEK_SENSITIVITY, SEEK_SENSITIVITY_DEFAULT)
            .coerceIn(SEEK_SENSITIVITY_MIN, SEEK_SENSITIVITY_MAX)
        set(value) {
            prefs.edit()
                .putInt(KEY_SEEK_SENSITIVITY, value.coerceIn(SEEK_SENSITIVITY_MIN, SEEK_SENSITIVITY_MAX))
                .apply()
        }

    /** 播放页底部删除按钮 */
    var feedDeleteButtonEnabled: Boolean
        get() = prefs.getBoolean(KEY_FEED_DELETE_BUTTON, true)
        set(value) {
            prefs.edit().putBoolean(KEY_FEED_DELETE_BUTTON, value).apply()
        }

    /** 长按屏幕侧边 2 倍速快进视频 */
    var longPressFastForwardEnabled: Boolean
        get() = prefs.getBoolean(KEY_LONG_PRESS_FAST_FORWARD, true)
        set(value) {
            prefs.edit().putBoolean(KEY_LONG_PRESS_FAST_FORWARD, value).apply()
        }

    /** 屏幕侧边小收藏按钮 */
    var sideFavoriteEnabled: Boolean
        get() = prefs.getBoolean(KEY_SIDE_FAVORITE, true)
        set(value) {
            prefs.edit().putBoolean(KEY_SIDE_FAVORITE, value).apply()
        }

    /** 侧边收藏按钮放在左侧（默认右侧） */
    var sideFavoriteOnLeft: Boolean
        get() = prefs.getBoolean(KEY_SIDE_FAVORITE_LEFT, false)
        set(value) {
            prefs.edit().putBoolean(KEY_SIDE_FAVORITE_LEFT, value).apply()
        }

    /** 侧边收藏按钮纵向位置比例（0~1） */
    var sideFavoriteY: Float
        get() = prefs.getFloat(KEY_SIDE_FAVORITE_Y, SIDE_FAVORITE_Y_DEFAULT)
            .coerceIn(SIDE_FAVORITE_Y_MIN, SIDE_FAVORITE_Y_MAX)
        set(value) {
            prefs.edit()
                .putFloat(
                    KEY_SIDE_FAVORITE_Y,
                    value.coerceIn(SIDE_FAVORITE_Y_MIN, SIDE_FAVORITE_Y_MAX),
                )
                .apply()
        }

    // ---------- 应用锁 ----------

    var lockEnabled: Boolean
        get() = prefs.getBoolean(KEY_LOCK_ENABLED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_LOCK_ENABLED, value).apply()
        }

    var biometricUnlock: Boolean
        get() = prefs.getBoolean(KEY_BIOMETRIC, true)
        set(value) {
            prefs.edit().putBoolean(KEY_BIOMETRIC, value).apply()
        }

    var lockSalt: String
        get() = prefs.getString(KEY_LOCK_SALT, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_LOCK_SALT, value).apply()
        }

    var lockHash: String
        get() = prefs.getString(KEY_LOCK_HASH, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_LOCK_HASH, value).apply()
        }

    /**
     * 应用锁类型：目前只有 "pattern"（九宫格图案解锁）。
     * 旧版本只有 PIN 锁、没有这个字段（为空字符串），升级后会把旧 PIN 锁视为失效并要求重新设置图案。
     */
    var lockKind: String
        get() = prefs.getString(KEY_LOCK_KIND, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_LOCK_KIND, value).apply()
        }

    // ---------- 观看记录（独立文件追加写；旧数据从 prefs 迁移一次） ----------

    /**
     * 加载全部观看记录（必须只在 IO 线程调用）：
     * 已有独立文件时直接回放；还没有独立文件时，把旧版本存在 prefs 里的
     * wr:<path> 键与更早的整份 JSON 迁移到独立文件，然后清掉 prefs 里的旧键（只迁移一次）。
     */
    fun loadWatchRecords(): Map<String, WatchRecord> {
        if (watchStore.exists()) return watchStore.load()
        val legacy = loadLegacyWatchRecords()
        watchStore.replaceAll(legacy)
        // 独立文件确实写成功了才清理旧 prefs 键，写失败（如存储满）时保留旧数据下次再迁移
        if (watchStore.exists()) clearLegacyWatchRecords()
        return legacy
    }

    /** 追加观看记录变更（upserts 写入/更新，removals 删除）；只在 IO 线程调用 */
    fun applyWatchChanges(upserts: Map<String, WatchRecord>, removals: Collection<String>) {
        watchStore.append(upserts, removals)
    }

    /** 整份替换观看记录（备份恢复）；只在 IO 线程调用 */
    fun replaceWatchRecords(records: Map<String, WatchRecord>) {
        watchStore.replaceAll(records)
    }

    private fun loadLegacyWatchRecords(): Map<String, WatchRecord> {
        val result = HashMap<String, WatchRecord>()
        try {
            for ((k, v) in prefs.all) {
                if (k.startsWith(WR_PREFIX) && v is String) {
                    decodeRecord(v)?.let { result[k.substring(WR_PREFIX.length)] = it }
                }
            }
            val legacy = prefs.getString(KEY_WATCH, null)
            if (!legacy.isNullOrEmpty()) {
                for ((path, rec) in parseLegacyWatchJson(legacy)) {
                    if (path !in result) result[path] = rec
                }
            }
        } catch (_: Exception) {
        }
        return result
    }

    private fun clearLegacyWatchRecords() {
        try {
            val ed = prefs.edit()
            var changed = false
            for (k in prefs.all.keys) {
                if (k.startsWith(WR_PREFIX) || k == KEY_WATCH) {
                    ed.remove(k)
                    changed = true
                }
            }
            if (changed) ed.apply()
        } catch (_: Exception) {
        }
    }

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

    private fun parseLegacyWatchJson(raw: String): Map<String, WatchRecord> {
        return try {
            val obj = JSONObject(raw)
            val out = HashMap<String, WatchRecord>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val path = keys.next()
                val item = obj.optJSONObject(path) ?: continue
                out[path] = WatchRecord(
                    watched = item.optBoolean("w", false),
                    positionMs = item.optLong("p", 0L),
                    durationMs = item.optLong("d", 0L),
                    lastWatchedAt = item.optLong("t", 0L),
                )
            }
            out
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun loadMoveOrigins(): Map<String, String> {
        return try {
            val raw = prefs.getString(KEY_MOVE_ORIGINS, null) ?: return emptyMap()
            val obj = JSONObject(raw)
            val result = HashMap<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val path = keys.next()
                result[path] = obj.optString(path, "")
            }
            result.filterValues { it.isNotEmpty() }
        } catch (e: Exception) {
            emptyMap()
        }
    }

    fun saveMoveOrigins(origins: Map<String, String>) {
        try {
            val obj = JSONObject()
            for ((moved, origin) in origins) obj.put(moved, origin)
            prefs.edit().putString(KEY_MOVE_ORIGINS, obj.toString()).apply()
        } catch (_: Exception) {
        }
    }

    // ---------- 回收站 ----------

    fun loadTrashRecords(): List<TrashRecord> {
        return try {
            val raw = prefs.getString(KEY_TRASH, null) ?: return emptyList()
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                TrashRecord(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    kind = o.optString("kind"),
                    sizeBytes = o.optLong("size"),
                    deletedAt = o.optLong("at"),
                    originalPath = o.optString("orig"),
                    trashPath = o.optString("trash"),
                    companionOriginalPath = o.optString("corig").takeIf { it.isNotEmpty() },
                    companionTrashPath = o.optString("ctrash").takeIf { it.isNotEmpty() },
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveTrashRecords(records: List<TrashRecord>) {
        try {
            val arr = JSONArray()
            for (r in records) {
                arr.put(
                    JSONObject()
                        .put("id", r.id)
                        .put("name", r.name)
                        .put("kind", r.kind)
                        .put("size", r.sizeBytes)
                        .put("at", r.deletedAt)
                        .put("orig", r.originalPath)
                        .put("trash", r.trashPath)
                        .put("corig", r.companionOriginalPath ?: "")
                        .put("ctrash", r.companionTrashPath ?: ""),
                )
            }
            prefs.edit().putString(KEY_TRASH, arr.toString()).apply()
        } catch (_: Exception) {
        }
    }

    // ---------- 备份 / 恢复（不包含应用锁） ----------

    /** 导出备份（IO 线程调用）；观看记录由调用方传入当前内存快照，避免读到尚未落盘的旧数据 */
    fun exportBackup(folder: File, watchRecords: Map<String, WatchRecord>): File? {
        return try {
            if (!folder.isDirectory && !folder.mkdirs()) return null
            val watchObj = JSONObject()
            for ((path, rec) in watchRecords) {
                watchObj.put(
                    path,
                    JSONObject()
                        .put("w", rec.watched)
                        .put("p", rec.positionMs)
                        .put("d", rec.durationMs)
                        .put("t", rec.lastWatchedAt),
                )
            }
            val originsObj = JSONObject()
            for ((moved, origin) in loadMoveOrigins()) originsObj.put(moved, origin)
            val obj = JSONObject()
            obj.put("version", 2)
            obj.put("savedAt", System.currentTimeMillis())
            obj.put("favorites", JSONArray(favorites.toList()))
            obj.put("watchRecords", watchObj)
            obj.put("moveOrigins", originsObj)
            obj.put("autoMoveFavorite", autoMoveFavorite)
            obj.put("nameColorArgb", nameColorArgb)
            obj.put("extColorArgb", extColorArgb)
            obj.put("gridColumns", gridColumns)
            obj.put("livePlayMode", livePlayMode)
            obj.put("imageAutoPlaySec", imageAutoPlaySec)
            obj.put("themeAccentArgb", themeAccentArgb)
            obj.put("sortMode", sortMode)
            obj.put("seekGestureEnabled", seekGestureEnabled)
            obj.put("seekSensitivity", seekSensitivity)
            obj.put("feedDeleteButtonEnabled", feedDeleteButtonEnabled)
            obj.put("longPressFastForwardEnabled", longPressFastForwardEnabled)
            obj.put("sideFavoriteEnabled", sideFavoriteEnabled)
            obj.put("sideFavoriteOnLeft", sideFavoriteOnLeft)
            obj.put("sideFavoriteY", sideFavoriteY.toDouble())
            obj.put("knownFolders", JSONArray(knownFolders))
            obj.put("lastViewedPath", lastViewedPath ?: "")
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val file = File(folder, ".hiddenplayer_backup_$stamp.json")
            file.writeText(obj.toString())
            file
        } catch (e: Exception) {
            null
        }
    }

    /**
     * 导入最新备份（IO 线程调用）：收藏、设置、移动来源直接写 prefs；
     * 观看记录不在这里写文件，而是随结果返回，由 MainViewModel 更新内存状态后
     * 通过观看记录写入队列整份替换，保证和之前的变更按顺序落盘。
     */
    fun importLatestBackup(folder: File): BackupImportResult? {
        val backup = try {
            folder.listFiles()
                ?.filter {
                    it.isFile && it.name.startsWith(".hiddenplayer_backup_") && it.name.endsWith(".json")
                }
                ?.maxByOrNull { it.lastModified() }
        } catch (e: Exception) {
            null
        } ?: return null

        return try {
            val obj = JSONObject(backup.readText())
            val ed = prefs.edit()
            val favs = obj.optJSONArray("favorites")
            if (favs != null) {
                val set = HashSet<String>()
                for (i in 0 until favs.length()) {
                    favs.optString(i).takeIf { it.isNotEmpty() }?.let { set.add(it) }
                }
                ed.putStringSet(KEY_FAVORITES, set)
            }
            val importedWatch: Map<String, WatchRecord>? = obj.optJSONObject("watchRecords")?.let { watchObj ->
                val out = HashMap<String, WatchRecord>()
                val keys = watchObj.keys()
                while (keys.hasNext()) {
                    val path = keys.next()
                    val item = watchObj.optJSONObject(path) ?: continue
                    out[path] = WatchRecord(
                        watched = item.optBoolean("w", false),
                        positionMs = item.optLong("p", 0L),
                        durationMs = item.optLong("d", 0L),
                        lastWatchedAt = item.optLong("t", 0L),
                    )
                }
                out
            }
            obj.optJSONObject("moveOrigins")?.let { origins ->
                ed.putString(KEY_MOVE_ORIGINS, origins.toString())
            }
            ed.putBoolean(KEY_AUTO_MOVE, obj.optBoolean("autoMoveFavorite", autoMoveFavorite))
            ed.putLong(KEY_NAME_COLOR, obj.optLong("nameColorArgb", nameColorArgb))
            ed.putLong(KEY_EXT_COLOR, obj.optLong("extColorArgb", extColorArgb))
            if (obj.has("gridColumns")) ed.putInt(KEY_GRID_COLUMNS, obj.optInt("gridColumns", gridColumns).coerceIn(2, 5))
            if (obj.has("livePlayMode")) {
                ed.putString(KEY_LIVE_MODE, LivePlayMode.fromStorage(obj.optString("livePlayMode")).storage)
            }
            if (obj.has("imageAutoPlaySec")) {
                ed.putInt(
                    KEY_IMAGE_AUTOPLAY_SEC,
                    obj.optInt("imageAutoPlaySec", IMAGE_AUTOPLAY_DEFAULT_SEC)
                        .coerceIn(IMAGE_AUTOPLAY_MIN_SEC, IMAGE_AUTOPLAY_MAX_SEC),
                )
            }
            if (obj.has("themeAccentArgb")) {
                ed.putLong(KEY_THEME_ACCENT, obj.optLong("themeAccentArgb", themeAccentArgb))
            }
            if (obj.has("sortMode")) {
                ed.putString(KEY_SORT_MODE, MediaSort.fromStorage(obj.optString("sortMode")).storage)
            }
            if (obj.has("seekGestureEnabled")) {
                ed.putBoolean(KEY_SEEK_GESTURE, obj.optBoolean("seekGestureEnabled", seekGestureEnabled))
            }
            if (obj.has("seekSensitivity")) {
                ed.putInt(
                    KEY_SEEK_SENSITIVITY,
                    obj.optInt("seekSensitivity", seekSensitivity)
                        .coerceIn(SEEK_SENSITIVITY_MIN, SEEK_SENSITIVITY_MAX),
                )
            }
            if (obj.has("feedDeleteButtonEnabled")) {
                ed.putBoolean(
                    KEY_FEED_DELETE_BUTTON,
                    obj.optBoolean("feedDeleteButtonEnabled", feedDeleteButtonEnabled),
                )
            }
            if (obj.has("longPressFastForwardEnabled")) {
                ed.putBoolean(
                    KEY_LONG_PRESS_FAST_FORWARD,
                    obj.optBoolean("longPressFastForwardEnabled", longPressFastForwardEnabled),
                )
            }
            if (obj.has("sideFavoriteEnabled")) {
                ed.putBoolean(KEY_SIDE_FAVORITE, obj.optBoolean("sideFavoriteEnabled", sideFavoriteEnabled))
            }
            if (obj.has("sideFavoriteOnLeft")) {
                ed.putBoolean(KEY_SIDE_FAVORITE_LEFT, obj.optBoolean("sideFavoriteOnLeft", sideFavoriteOnLeft))
            }
            if (obj.has("sideFavoriteY")) {
                ed.putFloat(
                    KEY_SIDE_FAVORITE_Y,
                    obj.optDouble("sideFavoriteY", sideFavoriteY.toDouble())
                        .toFloat()
                        .coerceIn(SIDE_FAVORITE_Y_MIN, SIDE_FAVORITE_Y_MAX),
                )
            }
            obj.optJSONArray("knownFolders")?.let { arr ->
                val list = ArrayList<String>()
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf { it.isNotEmpty() }?.let { list.add(it) }
                }
                ed.putString(KEY_KNOWN_FOLDERS, JSONArray(list).toString())
            }
            val lv = obj.optString("lastViewedPath", "")
            if (lv.isNotEmpty()) ed.putString(KEY_LAST_VIEWED, lv)
            ed.apply()
            BackupImportResult(backup, importedWatch)
        } catch (e: Exception) {
            null
        }
    }

    private companion object {
        const val WR_PREFIX = "wr:"
        const val KEY_FOLDER = "selected_folder"
        const val KEY_KNOWN_FOLDERS = "known_folders"
        const val KEY_FAVORITES_DIR = "favorites_dir"
        const val KEY_LAST_VIEWED = "last_viewed"
        const val KEY_FAVORITES = "favorites"
        const val KEY_AUTO_MOVE = "auto_move_favorite"
        const val KEY_NAME_COLOR = "name_color_argb"
        const val KEY_EXT_COLOR = "ext_color_argb"
        const val KEY_GRID_COLUMNS = "grid_columns"
        const val KEY_LIVE_MODE = "live_play_mode"
        const val KEY_IMAGE_AUTOPLAY_SEC = "image_autoplay_sec"
        const val KEY_THEME_ACCENT = "theme_accent_argb"
        const val KEY_SORT_MODE = "sort_mode"
        const val KEY_SEEK_GESTURE = "seek_gesture_enabled"
        const val KEY_SEEK_SENSITIVITY = "seek_sensitivity"
        const val KEY_FEED_DELETE_BUTTON = "feed_delete_button_enabled"
        const val KEY_LONG_PRESS_FAST_FORWARD = "long_press_fast_forward_enabled"
        const val KEY_SIDE_FAVORITE = "side_favorite_enabled"
        const val KEY_SIDE_FAVORITE_LEFT = "side_favorite_on_left"
        const val KEY_SIDE_FAVORITE_Y = "side_favorite_y"
        const val KEY_WATCH = "watch_records"
        const val KEY_MOVE_ORIGINS = "move_origins"
        const val KEY_LOCK_ENABLED = "lock_enabled"
        const val KEY_BIOMETRIC = "biometric_unlock"
        const val KEY_LOCK_SALT = "lock_salt"
        const val KEY_LOCK_HASH = "lock_hash"
        const val KEY_LOCK_KIND = "lock_kind"
        const val KEY_TRASH = "trash_records"
    }
}

/** 备份导入结果：备份文件 + 备份里的观看记录（备份没有该字段时为 null，表示保留现有记录） */
data class BackupImportResult(
    val file: File,
    val watchRecords: Map<String, WatchRecord>?,
)
