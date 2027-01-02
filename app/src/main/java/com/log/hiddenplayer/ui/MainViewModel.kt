package com.log.hiddenplayer.ui

import android.app.Application
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.log.hiddenplayer.data.AppSettings
import com.log.hiddenplayer.data.AppStore
import com.log.hiddenplayer.data.BackupImportResult
import com.log.hiddenplayer.data.IMAGE_AUTOPLAY_MAX_SEC
import com.log.hiddenplayer.data.IMAGE_AUTOPLAY_MIN_SEC
import com.log.hiddenplayer.data.LivePlayMode
import com.log.hiddenplayer.data.MediaEntry
import com.log.hiddenplayer.data.MediaScanner
import com.log.hiddenplayer.data.MediaSort
import com.log.hiddenplayer.data.SEEK_SENSITIVITY_MAX
import com.log.hiddenplayer.data.SEEK_SENSITIVITY_MIN
import com.log.hiddenplayer.data.SIDE_FAVORITE_Y_MAX
import com.log.hiddenplayer.data.SIDE_FAVORITE_Y_MIN
import com.log.hiddenplayer.data.ScanCache
import com.log.hiddenplayer.data.TrashRecord
import com.log.hiddenplayer.data.WatchRecord
import com.log.hiddenplayer.util.LivePhotoCache
import com.log.hiddenplayer.util.VideoThumbCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt
import kotlin.random.Random

/** 观看记录落盘操作：单消费者队列按顺序在 IO 线程写独立文件，避免主线程做文件 IO、也保证移动/恢复顺序 */
private sealed interface WatchOp {
    data class Changes(
        val upserts: Map<String, WatchRecord> = emptyMap(),
        val removals: Collection<String> = emptyList(),
    ) : WatchOp

    data class Replace(val records: Map<String, WatchRecord>) : WatchOp
}

private class LoadedPersistentData(
    val watch: Map<String, WatchRecord>,
    val origins: Map<String, String>,
    val trash: List<TrashRecord>,
)

private class ReloadedSettings(
    val favorites: Set<String>,
    val moveOrigins: Map<String, String>,
    val knownFolders: List<String>,
    val lastViewedPath: String?,
    val autoMoveFavorite: Boolean,
    val nameColorArgb: Long,
    val extColorArgb: Long,
    val gridColumns: Int,
    val livePlayMode: String,
    val imageAutoPlaySec: Int,
    val themeAccentArgb: Long,
    val sortMode: String,
    val seekGestureEnabled: Boolean,
    val seekSensitivity: Int,
    val feedDeleteButtonEnabled: Boolean,
    val longPressFastForwardEnabled: Boolean,
    val sideFavoriteEnabled: Boolean,
    val sideFavoriteOnLeft: Boolean,
    val sideFavoriteY: Float,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val store = AppStore(app)
    private val scanCache = ScanCache(File(app.filesDir, "scan_index.txt"))
    private val scanMutex = Mutex()
    private var scanJob: Job? = null
    /** 观看记录写队列：markWatched / 移动 / 删除 / 恢复备份都按调用顺序入队，由 IO 单消费者落盘 */
    private val watchOps = Channel<WatchOp>(Channel.UNLIMITED)
    /** 备份恢复已经整份替换过观看记录：冷启动异步读到的旧文件内容不要再合并回内存 */
    private var watchResetByImport = false
    /** 移动来源：从 IO 线程异步读入后只在主线程合并 / 修改 */
    private val moveOrigins: MutableMap<String, String> = HashMap()

    /** 乱序顺序表：开启乱序时生成一次，之后删除/筛选只过滤条目、不重新打乱 */
    private val shuffleRanks: MutableMap<String, Int> = HashMap()
    private var shuffleNextRank = 0

    var hasAccess by mutableStateOf(Environment.isExternalStorageManager())
        private set

    var selectedFolderPath by mutableStateOf<String?>(null)
        private set

    /** 记住的隐藏文件夹列表，可在信息流标题或设置页快速切换 */
    var knownFolders by mutableStateOf(store.knownFolders)
        private set

    var favoritesDirPath by mutableStateOf(store.favoritesDirPath)
        private set

    var lastViewedPath by mutableStateOf(store.lastViewedPath)
        private set

    /** 当前隐藏文件夹扫描出的媒体（图片 / Live 图 / 视频混合） */
    var entries by mutableStateOf<List<MediaEntry>>(emptyList())
        private set

    /** 真实收藏文件夹里的媒体 */
    var favoriteDirEntries by mutableStateOf<List<MediaEntry>>(emptyList())
        private set

    var scanning by mutableStateOf(false)
        private set

    /** 扫描进度：已处理文件数 / 总媒体文件数（用于“正在扫描 x / y”） */
    var scanProgress by mutableStateOf(0 to 0)
        private set

    var scanError by mutableStateOf<String?>(null)
        private set

    var favorites by mutableStateOf(store.favorites)
        private set

    /** 观看记录 / 移动来源 / 回收站都在 IO 线程异步加载，初始为空，加载完成后自动刷新界面 */
    var watchRecords by mutableStateOf<Map<String, WatchRecord>>(emptyMap())
        private set

    var trashRecords by mutableStateOf<List<TrashRecord>>(emptyList())
        private set

    var settings by mutableStateOf(
        AppSettings(
            autoMoveFavorite = store.autoMoveFavorite,
            nameColorArgb = store.nameColorArgb,
            extColorArgb = store.extColorArgb,
            lockEnabled = store.lockEnabled,
            biometricUnlock = store.biometricUnlock,
            gridColumns = store.gridColumns,
            livePlayMode = LivePlayMode.fromStorage(store.livePlayMode),
            imageAutoPlaySec = store.imageAutoPlaySec,
            themeAccentArgb = store.themeAccentArgb,
            sortMode = MediaSort.fromStorage(store.sortMode),
            seekGestureEnabled = store.seekGestureEnabled,
            seekSensitivity = store.seekSensitivity,
            feedDeleteButtonEnabled = store.feedDeleteButtonEnabled,
            longPressFastForwardEnabled = store.longPressFastForwardEnabled,
            sideFavoriteEnabled = store.sideFavoriteEnabled,
            sideFavoriteOnLeft = store.sideFavoriteOnLeft,
            sideFavoriteY = store.sideFavoriteY,
        ),
    )
        private set

    init {
        // 旧版本的应用锁是数字 PIN（没有 lockKind 标记），与九宫格图案锁不兼容：
        // 升级后清掉旧 PIN 摘要并关闭应用锁，用户再到设置里重新绘制图案即可
        if (store.lockHash.isNotEmpty() && store.lockKind != LOCK_KIND_PATTERN) {
            store.lockSalt = ""
            store.lockHash = ""
            store.lockKind = ""
            store.lockEnabled = false
            if (settings.lockEnabled) settings = settings.copy(lockEnabled = false)
        }
    }

    /** 应用锁：启动或从后台返回时为 true，解锁后置 false */
    var locked by mutableStateOf(
        store.lockEnabled && store.lockKind == LOCK_KIND_PATTERN && store.lockHash.isNotEmpty(),
    )
        private set

    var shuffleEnabled by mutableStateOf(false)
        private set

    var shuffleSeed by mutableLongStateOf(System.nanoTime())
        private set

    /** 真实收藏目录：默认内部存储根目录 .HiddenFavorites，可在设置里更换（需旧目录为空） */
    val favoritesDir: File
        @Suppress("DEPRECATION")
        get() = File(
            favoritesDirPath
                ?: File(Environment.getExternalStorageDirectory(), ".HiddenFavorites").absolutePath,
        )

    /** 应用内回收站目录 */
    val trashDir: File
        @Suppress("DEPRECATION")
        get() = File(Environment.getExternalStorageDirectory(), ".HiddenPlayerTrash")

    init {
        VideoThumbCache.init(app)
        // 冷启动：观看记录 / 移动来源 / 回收站校验全部移到 IO 线程异步读，不阻塞首帧。
        // 观看记录的写队列也要等首次加载（含旧 prefs 数据迁移）完成后再启动，
        // 避免极端的写入抢先创建了独立文件、导致旧记录跳过迁移。
        // 加载期间用户可能已经点了已看/未看或做了移动：合并时以内存里的最新状态优先。
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                LoadedPersistentData(
                    watch = runCatching { store.loadWatchRecords() }.getOrDefault(emptyMap()),
                    origins = runCatching { store.loadMoveOrigins() }.getOrDefault(emptyMap()),
                    trash = runCatching {
                        store.loadTrashRecords().filter { File(it.trashPath).isFile }
                    }.getOrDefault(emptyList()),
                )
            }
            if (!watchResetByImport && loaded.watch.isNotEmpty()) {
                watchRecords = if (watchRecords.isEmpty()) {
                    loaded.watch
                } else {
                    // 内存里已有的新状态优先于文件里读到的旧值
                    loaded.watch + watchRecords
                }
            }
            for ((moved, origin) in loaded.origins) moveOrigins.putIfAbsent(moved, origin)
            if (loaded.trash.isNotEmpty()) {
                trashRecords = if (trashRecords.isEmpty()) {
                    loaded.trash
                } else {
                    (trashRecords + loaded.trash).distinctBy { it.id }
                }
            }
            // 首次加载完成后再启动写入消费：队列里积压的变更按入队顺序落盘
            startWatchWriter()
        }
        viewModelScope.launch(Dispatchers.IO) { LivePhotoCache.cleanup(getApplication()) }
        if (hasAccess) restoreSelection()
    }

    private fun startWatchWriter() {
        viewModelScope.launch(Dispatchers.IO) {
            for (op in watchOps) {
                runCatching {
                    when (op) {
                        is WatchOp.Changes -> store.applyWatchChanges(op.upserts, op.removals)
                        is WatchOp.Replace -> store.replaceWatchRecords(op.records)
                    }
                }
            }
        }
    }

    private fun restoreSelection() {
        val saved = store.selectedFolderPath
        val merged = (store.knownFolders + listOfNotNull(saved)).distinct()
        if (merged != knownFolders) {
            knownFolders = merged
            store.knownFolders = merged
        }
        if (saved == null) return
        // 先用记住的文件夹路径秒开相册（列表由 scanAll 从缓存索引异步载入）；
        // 目录是否还存在在 IO 线程校验，避免在主线程做文件系统访问
        selectedFolderPath = saved
        scanning = true
        viewModelScope.launch {
            val exists = withContext(Dispatchers.IO) { File(saved).isDirectory }
            if (exists) {
                // 校验期间用户可能已经切到别的文件夹，只在仍选中这个文件夹时才启动扫描
                if (selectedFolderPath == saved) scanAll()
            } else if (selectedFolderPath == saved) {
                scanning = false
                selectedFolderPath = null
                store.clearSelectedFolder()
            }
        }
    }

    fun refreshAccess() {
        val now = Environment.isExternalStorageManager()
        val was = hasAccess
        hasAccess = now
        if (now && !was) {
            if (selectedFolderPath == null) {
                restoreSelection()
            } else if (entries.isEmpty() && !scanning) {
                scanAll()
            }
        }
    }

    // ---------- 隐藏文件夹（多个） ----------

    fun rescan() = scanAll()

    fun selectFolder(dir: File) {
        if (!dir.name.startsWith(".")) return
        val path = dir.absolutePath
        selectedFolderPath = path
        store.selectedFolderPath = path
        resetShuffleOrder()
        val next = (knownFolders + path).distinct()
        if (next != knownFolders) {
            knownFolders = next
            store.knownFolders = next
        }
        scanAll()
    }

    fun switchFolder(path: String) {
        val dir = File(path)
        if (!dir.isDirectory) {
            toast("文件夹不存在或无法访问")
            return
        }
        if (path == selectedFolderPath) return
        selectFolder(dir)
    }

    fun removeKnownFolder(path: String) {
        val next = knownFolders - path
        knownFolders = next
        store.knownFolders = next
        if (selectedFolderPath == path) {
            val fallback = next.firstOrNull { File(it).isDirectory }
            if (fallback != null) {
                selectFolder(File(fallback))
            } else {
                selectedFolderPath = null
                store.clearSelectedFolder()
                entries = emptyList()
                favoriteDirEntries = emptyList()
            }
        }
    }

    fun changeFavoritesDir(dir: File) {
        if (!dir.name.startsWith(".")) return
        val old = favoritesDir
        if (dir.absolutePath == old.absolutePath) return
        val selected = selectedFolderPath?.let { File(it) }
        if (selected != null && (isUnder(dir, selected) || isUnder(selected, dir))) {
            toast("收藏文件夹不能与当前隐藏文件夹重叠")
            return
        }
        viewModelScope.launch {
            val oldHasFiles = withContext(Dispatchers.IO) {
                old.isDirectory && old.listFiles()?.any { it.isFile } == true
            }
            if (oldHasFiles) {
                toast("旧收藏文件夹里还有文件，请先移回再更换")
                return@launch
            }
            favoritesDirPath = dir.absolutePath
            store.favoritesDirPath = dir.absolutePath
            scanAll()
            toast("收藏文件夹已更换")
        }
    }

    // ---------- 观看记录 ----------

    /** 把观看记录变更丢进 IO 单消费者队列（追加写独立文件），调用方无需关心落盘时机 */
    private fun enqueueWatchChanges(
        upserts: Map<String, WatchRecord> = emptyMap(),
        removals: Collection<String> = emptyList(),
    ) {
        if (upserts.isEmpty() && removals.isEmpty()) return
        watchOps.trySend(WatchOp.Changes(upserts, removals))
    }

    private fun enqueueWatchReplace(records: Map<String, WatchRecord>) {
        watchOps.trySend(WatchOp.Replace(records))
    }

    fun isWatched(path: String): Boolean = watchRecords[path]?.watched == true

    private fun updateWatch(path: String, record: WatchRecord) {
        val map = watchRecords.toMutableMap()
        map[path] = record
        watchRecords = map
        enqueueWatchChanges(upserts = mapOf(path to record))
    }

    fun markWatched(path: String) {
        val current = watchRecords[path]
        if (current?.watched == true) return
        updateWatch(
            path,
            (current ?: WatchRecord()).copy(
                watched = true,
                lastWatchedAt = System.currentTimeMillis(),
            ),
        )
    }

    fun toggleWatched(path: String) {
        val current = watchRecords[path] ?: WatchRecord()
        updateWatch(
            path,
            current.copy(
                watched = !current.watched,
                lastWatchedAt = System.currentTimeMillis(),
            ),
        )
    }

    /** 多选批量标记已看 / 未看 */
    fun setWatched(paths: Collection<String>, watched: Boolean) {
        if (paths.isEmpty()) return
        val map = watchRecords.toMutableMap()
        val now = System.currentTimeMillis()
        val changed = HashMap<String, WatchRecord>()
        for (p in paths) {
            val cur = map[p] ?: WatchRecord()
            if (cur.watched == watched) continue
            val next = cur.copy(
                watched = watched,
                lastWatchedAt = if (watched) now else cur.lastWatchedAt,
            )
            map[p] = next
            changed[p] = next
        }
        if (changed.isNotEmpty()) {
            watchRecords = map
            enqueueWatchChanges(upserts = changed)
        }
    }

    // ---------- 筛选 / 乱序 / 来源标签 ----------

    // 收藏目录成员判断缓存：相册每个格子每次重组都会判断，原先每个未收藏条目都要做
    // 两次 File.canonicalPath（文件系统调用）。这里缓存根目录与每个路径的判断结果，
    // 并先用绝对路径前缀做 O(1) 快速排除；切换收藏目录时自动失效重建。
    // 注意：favoritesDirPath 默认是 null（使用默认 .HiddenFavorites），
    // 所以缓存必须用“未初始化”哨兵判断，不能拿 null 和 null 比较，否则根目录会一直是空串，
    // 任何绝对路径都会被误判为“在收藏文件夹里”。
    private var favRootRawPath: String? = null
    private var favRootCanonicalPath: String? = null
    private var favRootAbsPath: String? = null
    private val favDirMembership = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    private fun ensureFavoritesRootCached() {
        val raw = favoritesDirPath
        if (favRootAbsPath != null && raw == favRootRawPath) return
        val dir = favoritesDir
        val abs = dir.absolutePath
        val canonical = runCatching { dir.canonicalPath }.getOrElse { abs }
        favRootRawPath = raw
        favRootAbsPath = abs
        favRootCanonicalPath = canonical
        favDirMembership.clear()
    }

    private fun isPathUnder(path: String, root: String): Boolean {
        if (root.isEmpty() || path.length <= root.length) return false
        if (!path.startsWith(root)) return false
        return root.endsWith(File.separator) || path[root.length] == File.separatorChar
    }

    fun isInsideFavoritesDir(file: File): Boolean {
        ensureFavoritesRootCached()
        val absRoot = favRootAbsPath ?: return false
        val abs = file.absolutePath
        // 快速路径：扫描收藏目录得到的条目路径直接以收藏目录绝对路径开头
        if (isPathUnder(abs, absRoot)) return true
        val canonicalRoot = favRootCanonicalPath ?: return false
        if (canonicalRoot == absRoot) return false
        // 慢速路径（符号链接 / 不同挂载路径，如 /sdcard 与 /storage/emulated/0）：解析规范路径并缓存
        return favDirMembership.getOrPut(abs) {
            val canonical = runCatching { file.canonicalPath }.getOrElse { abs }
            isPathUnder(canonical, canonicalRoot)
        }
    }

    fun isFavorite(entry: MediaEntry): Boolean =
        entry.path in favorites || isInsideFavoritesDir(entry.file)

    fun listFor(filter: MediaFilter): List<MediaEntry> = when (filter) {
        MediaFilter.ALL -> entries
        MediaFilter.UNWATCHED -> entries.filter { !isWatched(it.path) }
        MediaFilter.WATCHED -> entries.filter { isWatched(it.path) }
        MediaFilter.FAVORITES ->
            (entries.filter { isFavorite(it) } + favoriteDirEntries).distinctBy { it.path }
    }

    fun ordered(list: List<MediaEntry>): List<MediaEntry> {
        if (shuffleEnabled) {
            // 只为第一次见到的路径分配乱序名次；删除文件后其余条目的相对顺序保持不变
            val missing = list.filter { it.path !in shuffleRanks }
            if (missing.isNotEmpty()) {
                val randomized = missing.shuffled(Random(shuffleSeed + shuffleNextRank))
                for (entry in randomized) {
                    shuffleRanks[entry.path] = shuffleNextRank++
                }
            }
            return list.sortedBy { shuffleRanks[it.path] ?: Int.MAX_VALUE }
        }
        return sortMedia(list, settings.sortMode)
    }

    private fun sortMedia(list: List<MediaEntry>, mode: MediaSort): List<MediaEntry> {
        if (list.size <= 1) return list
        // 排序键预先算好（小写文件名、大小、修改时间各算一次）：
        // 原来在比较器里调用 name.lowercase(Locale.ROOT)，每次比较都要重新分配字符串，
        // 几千个文件排序会产生几万次临时字符串分配
        val keys = list.map { SortKey(it, it.name.lowercase(Locale.ROOT)) }
        val comparator: Comparator<SortKey> = when (mode) {
            MediaSort.DATE_DESC -> compareByDescending<SortKey> { it.modified }.thenBy { it.name }
            MediaSort.DATE_ASC -> compareBy<SortKey> { it.modified }.thenBy { it.name }
            MediaSort.SIZE_DESC -> compareByDescending<SortKey> { it.size }.thenBy { it.name }
            MediaSort.SIZE_ASC -> compareBy<SortKey> { it.size }.thenBy { it.name }
        }
        return keys.sortedWith(comparator).map { it.entry }
    }

    private class SortKey(val entry: MediaEntry, val name: String) {
        val modified: Long = entry.lastModified
        val size: Long = entry.totalSizeBytes
    }

    private fun resetShuffleOrder() {
        shuffleRanks.clear()
        shuffleNextRank = 0
    }

    fun setSortMode(mode: MediaSort) {
        if (shuffleEnabled) shuffleEnabled = false
        if (settings.sortMode == mode) return
        settings = settings.copy(sortMode = mode)
        store.sortMode = mode.storage
    }

    fun toggleShuffle() {
        shuffleEnabled = !shuffleEnabled
        resetShuffleOrder()
        if (shuffleEnabled) shuffleSeed = System.nanoTime()
    }

    /**
     * 网格格子上的来源提示：
     * - 在隐藏文件夹子目录里：显示相对路径（根目录不显示）
     * - 在收藏文件夹里：显示“原：xxx”子目录或“收藏文件夹”
     */
    fun sourceLabel(entry: MediaEntry): String? {
        if (isInsideFavoritesDir(entry.file)) {
            val origin = moveOrigins[entry.path]
            val sel = selectedFolderPath
            if (origin != null && sel != null) {
                val originDir = File(origin).parentFile?.absolutePath
                val rel = when {
                    originDir == sel -> ""
                    originDir != null && originDir.startsWith(sel + File.separator) ->
                        originDir.removePrefix(sel + File.separator)
                    else -> null
                }
                if (rel != null) return if (rel.isEmpty()) "原：根目录" else "原：$rel"
            }
            return "收藏文件夹"
        }
        val sel = selectedFolderPath ?: return null
        val dir = entry.file.parentFile?.absolutePath ?: return null
        if (dir == sel) return null
        return if (dir.startsWith(sel + File.separator)) dir.removePrefix(sel + File.separator) else null
    }

    // ---------- 设置 ----------

    fun setAutoMoveFavorite(enabled: Boolean) {
        settings = settings.copy(autoMoveFavorite = enabled)
        store.autoMoveFavorite = enabled
    }

    fun setNameColor(argb: Long) {
        settings = settings.copy(nameColorArgb = argb)
        store.nameColorArgb = argb
    }

    fun setExtColor(argb: Long) {
        settings = settings.copy(extColorArgb = argb)
        store.extColorArgb = argb
    }

    fun setGridColumns(count: Int) {
        val value = count.coerceIn(2, 5)
        if (settings.gridColumns == value) return
        settings = settings.copy(gridColumns = value)
        store.gridColumns = value
    }

    fun setLivePlayMode(mode: LivePlayMode) {
        if (settings.livePlayMode == mode) return
        settings = settings.copy(livePlayMode = mode)
        store.livePlayMode = mode.storage
    }

    /** 自动连播时图片停留时间（秒），1~60 秒；播放页正在计时时会按新值重新计时 */
    fun setImageAutoPlaySec(seconds: Int) {
        val value = seconds.coerceIn(IMAGE_AUTOPLAY_MIN_SEC, IMAGE_AUTOPLAY_MAX_SEC)
        if (settings.imageAutoPlaySec == value) return
        settings = settings.copy(imageAutoPlaySec = value)
        store.imageAutoPlaySec = value
    }

    fun setThemeAccent(argb: Long) {
        if (settings.themeAccentArgb == argb) return
        settings = settings.copy(themeAccentArgb = argb)
        store.themeAccentArgb = argb
    }

    /** 播放视频时左右滑动快进 / 倒退 */
    fun setSeekGestureEnabled(enabled: Boolean) {
        if (settings.seekGestureEnabled == enabled) return
        settings = settings.copy(seekGestureEnabled = enabled)
        store.seekGestureEnabled = enabled
    }

    /** 滑动快进灵敏度档位（1~20） */
    fun setSeekSensitivity(level: Int) {
        val value = level.coerceIn(SEEK_SENSITIVITY_MIN, SEEK_SENSITIVITY_MAX)
        if (settings.seekSensitivity == value) return
        settings = settings.copy(seekSensitivity = value)
        store.seekSensitivity = value
    }

    /** 播放页底部收藏按钮左侧的删除按钮 */
    fun setFeedDeleteButtonEnabled(enabled: Boolean) {
        if (settings.feedDeleteButtonEnabled == enabled) return
        settings = settings.copy(feedDeleteButtonEnabled = enabled)
        store.feedDeleteButtonEnabled = enabled
    }

    /** 长按屏幕侧边 2 倍速快进视频 */
    fun setLongPressFastForwardEnabled(enabled: Boolean) {
        if (settings.longPressFastForwardEnabled == enabled) return
        settings = settings.copy(longPressFastForwardEnabled = enabled)
        store.longPressFastForwardEnabled = enabled
    }

    /** 屏幕侧边小收藏按钮 */
    fun setSideFavoriteEnabled(enabled: Boolean) {
        if (settings.sideFavoriteEnabled == enabled) return
        settings = settings.copy(sideFavoriteEnabled = enabled)
        store.sideFavoriteEnabled = enabled
    }

    fun setSideFavoriteOnLeft(onLeft: Boolean) {
        if (settings.sideFavoriteOnLeft == onLeft) return
        settings = settings.copy(sideFavoriteOnLeft = onLeft)
        store.sideFavoriteOnLeft = onLeft
    }

    /** 侧边收藏按钮纵向位置（0~1 的屏高比例，按 1% 取整保存） */
    fun setSideFavoriteY(fraction: Float) {
        val value = ((fraction.coerceIn(SIDE_FAVORITE_Y_MIN, SIDE_FAVORITE_Y_MAX) * 100f).roundToInt() / 100f)
        if (settings.sideFavoriteY == value) return
        settings = settings.copy(sideFavoriteY = value)
        store.sideFavoriteY = value
    }

    // ---------- 应用锁 ----------

    fun setBiometricUnlock(enabled: Boolean) {
        settings = settings.copy(biometricUnlock = enabled)
        store.biometricUnlock = enabled
    }

    /** 设置/修改图案并确保应用锁开启（图案只保存加盐 SHA-256 摘要，不存明文） */
    fun savePattern(pattern: String) {
        val salt = UUID.randomUUID().toString().replace("-", "")
        store.lockSalt = salt
        store.lockHash = hashSecret(salt, pattern)
        store.lockKind = LOCK_KIND_PATTERN
        settings = settings.copy(lockEnabled = true)
        store.lockEnabled = true
        locked = false
    }

    fun verifyPattern(pattern: String): Boolean {
        if (store.lockKind != LOCK_KIND_PATTERN) return false
        val salt = store.lockSalt
        val hash = store.lockHash
        if (salt.isEmpty() || hash.isEmpty()) return false
        return MessageDigest.isEqual(
            hashSecret(salt, pattern).toByteArray(),
            hash.toByteArray(),
        )
    }

    fun disableLock() {
        store.lockSalt = ""
        store.lockHash = ""
        store.lockKind = ""
        settings = settings.copy(lockEnabled = false)
        store.lockEnabled = false
        locked = false
    }

    fun lockNow() {
        if (settings.lockEnabled && !locked) locked = true
    }

    fun unlock() {
        if (locked) locked = false
    }

    private fun hashSecret(salt: String, value: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$salt:$value".toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        /** 应用锁类型：九宫格图案解锁 */
        const val LOCK_KIND_PATTERN = "pattern"
    }

    // ---------- 收藏与文件移动 ----------

    private fun setFavoriteMark(path: String, favorite: Boolean) {
        val next = if (favorite) favorites + path else favorites - path
        if (next != favorites) {
            favorites = next
            store.favorites = next
        }
    }

    private fun setFavoriteMarks(entries: List<MediaEntry>, favorite: Boolean) {
        val next = favorites.toMutableSet()
        for (e in entries) {
            if (favorite) next.add(e.path) else next.remove(e.path)
        }
        if (next != favorites) {
            favorites = next
            store.favorites = next
        }
    }

    /**
     * 播放页心形按钮：
     * - 普通文件：切换应用内收藏标记；若开启“收藏时自动移动”，收藏时同时移入真实收藏目录
     * - 位于真实收藏目录的文件：取消收藏会把文件移回隐藏文件夹
     * 点击收藏只切换状态，不弹“已移动到收藏文件夹 / 已移回隐藏文件夹”提示（移动失败等其他提示照旧）；
     * onChanged 在状态更新（含可能的文件移动）结束后回调，调用方据此刷新列表
     */
    fun toggleFavorite(entry: MediaEntry, onChanged: () -> Unit = {}) {
        viewModelScope.launch {
            if (isInsideFavoritesDir(entry.file)) {
                moveEntry(entry, toFavorites = false, notifySuccess = false)
            } else if (entry.path in favorites) {
                setFavoriteMark(entry.path, false)
            } else {
                setFavoriteMark(entry.path, true)
                if (settings.autoMoveFavorite) {
                    moveEntry(entry, toFavorites = true, notifySuccess = false)
                }
            }
            onChanged()
        }
    }

    fun moveToFavoritesFolder(entry: MediaEntry, onChanged: () -> Unit = {}) {
        viewModelScope.launch {
            if (isInsideFavoritesDir(entry.file)) return@launch
            setFavoriteMark(entry.path, true)
            moveEntry(entry, toFavorites = true)
            onChanged()
        }
    }

    fun moveBackFromFavorites(entry: MediaEntry, onChanged: () -> Unit = {}) {
        viewModelScope.launch {
            if (!isInsideFavoritesDir(entry.file)) return@launch
            moveEntry(entry, toFavorites = false)
            onChanged()
        }
    }

    // ---------- 批量操作 ----------

    fun batchSetFavorite(entries: List<MediaEntry>, favorite: Boolean, onDone: () -> Unit = {}) {
        if (entries.isEmpty()) {
            onDone()
            return
        }
        viewModelScope.launch {
            if (favorite) {
                setFavoriteMarks(entries, true)
                toast("已收藏 ${entries.size} 项")
            } else {
                setFavoriteMarks(entries.filter { !isInsideFavoritesDir(it.file) }, false)
                val inDir = entries.filter { isInsideFavoritesDir(it.file) }
                for (e in inDir) {
                    moveEntry(e, toFavorites = false, notify = false, rescan = false)
                }
                if (inDir.isNotEmpty()) scanAll()
                toast("已取消收藏 ${entries.size} 项")
            }
            onDone()
        }
    }

    fun batchMoveToFavorites(entries: List<MediaEntry>, onDone: () -> Unit = {}) {
        val targets = entries.filter { !isInsideFavoritesDir(it.file) }
        if (targets.isEmpty()) {
            toast("所选文件已在收藏文件夹")
            onDone()
            return
        }
        viewModelScope.launch {
            var ok = 0
            for (e in targets) {
                setFavoriteMark(e.path, true)
                if (moveEntry(e, toFavorites = true, notify = false, rescan = false)) ok++
            }
            scanAll()
            toast("已移入收藏文件夹 $ok 个")
            onDone()
        }
    }

    fun batchMoveBack(entries: List<MediaEntry>, onDone: () -> Unit = {}) {
        val targets = entries.filter { isInsideFavoritesDir(it.file) }
        if (targets.isEmpty()) {
            toast("所选文件不在收藏文件夹")
            onDone()
            return
        }
        viewModelScope.launch {
            var ok = 0
            for (e in targets) {
                if (moveEntry(e, toFavorites = false, notify = false, rescan = false)) ok++
            }
            scanAll()
            toast("已移回隐藏文件夹 $ok 个")
            onDone()
        }
    }

    private suspend fun moveEntry(
        entry: MediaEntry,
        toFavorites: Boolean,
        notify: Boolean = true,
        rescan: Boolean = true,
        /** 是否在成功时提示“已移动到收藏文件夹 / 已移回隐藏文件夹”；点收藏触发的移动传 false */
        notifySuccess: Boolean = true,
    ): Boolean {
        val selected = selectedFolderPath?.let { File(it) }
        val destDir: File = if (toFavorites) {
            favoritesDir
        } else {
            val preferred = moveOrigins[entry.path]?.let { File(it).parentFile }
            when {
                preferred != null && selected != null && isUnder(preferred, selected) -> preferred
                selected != null -> selected
                else -> {
                    if (notify) toast("尚未设置隐藏文件夹")
                    return false
                }
            }
        }
        val moved = withContext(Dispatchers.IO) { moveEntryFiles(entry, destDir) }
        if (moved == null) {
            if (notify) toast("移动失败，请检查存储权限或剩余空间")
            return false
        }
        val (newPrimary, newPaired) = moved
        val oldPath = entry.path
        val newPath = newPrimary.absolutePath
        val oldVideoPath = entry.pairedVideoFile?.absolutePath
        val newVideoPath = newPaired?.absolutePath

        val favs = favorites.toMutableSet()
        favs.remove(oldPath)
        if (oldVideoPath != null) favs.remove(oldVideoPath)
        if (toFavorites) favs.add(newPath)
        if (newVideoPath != null && !toFavorites) favs.remove(newVideoPath)
        favorites = favs
        store.favorites = favs

        val map = watchRecords.toMutableMap()
        val oldRecord = map.remove(oldPath)
        if (oldVideoPath != null) map.remove(oldVideoPath)
        if (oldRecord != null) map[newPath] = oldRecord
        watchRecords = map
        enqueueWatchChanges(
            upserts = if (oldRecord != null) mapOf(newPath to oldRecord) else emptyMap(),
            removals = listOfNotNull(oldPath, oldVideoPath),
        )

        if (toFavorites) {
            moveOrigins[newPath] = oldPath
        } else {
            moveOrigins.remove(oldPath)
            moveOrigins.remove(newPath)
        }
        store.saveMoveOrigins(moveOrigins)

        if (rescan) scanAll()
        if (notify && notifySuccess) {
            toast(if (toFavorites) "已移动到收藏文件夹" else "已移回隐藏文件夹")
        }
        return true
    }

    private fun isUnder(child: File, root: File): Boolean = try {
        val c = child.canonicalPath
        val r = root.canonicalPath
        c == r || c.startsWith(r + File.separator)
    } catch (e: Exception) {
        false
    }

    private fun moveEntryFiles(entry: MediaEntry, destDir: File): Pair<File, File?>? {
        val srcPrimary = entry.file
        if (!srcPrimary.isFile) return null
        if (!destDir.exists() && !destDir.mkdirs()) return null
        val srcPaired = entry.pairedVideoFile?.takeIf { it.isFile }

        val base = srcPrimary.nameWithoutExtension
        val ext = srcPrimary.extension
        val pairedExt = srcPaired?.extension
        var index = 0
        while (index <= 1000) {
            val candidateBase = if (index == 0) base else "$base ($index)"
            val dstPrimary = File(destDir, if (ext.isEmpty()) candidateBase else "$candidateBase.$ext")
            val dstPaired = if (srcPaired != null && !pairedExt.isNullOrEmpty()) {
                File(destDir, "$candidateBase.$pairedExt")
            } else {
                null
            }
            val primaryClash = dstPrimary.exists() && dstPrimary.absolutePath != srcPrimary.absolutePath
            val pairedClash = dstPaired != null && dstPaired.exists() &&
                dstPaired.absolutePath != srcPaired?.absolutePath
            if (!primaryClash && !pairedClash) {
                if (!moveFile(srcPrimary, dstPrimary)) return null
                if (srcPaired != null && dstPaired != null) {
                    if (!moveFile(srcPaired, dstPaired)) {
                        // 回滚主文件，避免 Live 图拆散
                        moveFile(dstPrimary, srcPrimary)
                        return null
                    }
                }
                return dstPrimary to dstPaired
            }
            index++
        }
        return null
    }

    private fun moveFile(src: File, dst: File): Boolean {
        if (src.absolutePath == dst.absolutePath) return true
        val parent = dst.parentFile
        if (parent != null && !parent.exists() && !parent.mkdirs()) return false
        if (src.renameTo(dst)) return true
        // 跨存储等场景退化为复制 + 校验 + 删除
        return try {
            src.inputStream().use { input ->
                dst.outputStream().use { output -> input.copyTo(output) }
            }
            if (dst.length() == src.length()) {
                dst.setLastModified(src.lastModified())
                src.delete()
                true
            } else {
                dst.delete()
                false
            }
        } catch (e: Exception) {
            dst.delete()
            false
        }
    }

    // ---------- 回收站 ----------

    fun deleteToTrash(entries: List<MediaEntry>, onDone: () -> Unit = {}) {
        if (entries.isEmpty()) {
            onDone()
            return
        }
        viewModelScope.launch {
            var ok = 0
            var failed = 0
            val records = trashRecords.toMutableList()
            for (entry in entries) {
                val rec = withContext(Dispatchers.IO) { moveToTrash(entry) }
                if (rec != null) {
                    records.add(0, rec)
                    ok++
                    removeEntryMetadata(entry)
                } else {
                    failed++
                }
            }
            trashRecords = records
            store.saveTrashRecords(records)
            if (ok > 0) scanAll()
            val msg = when {
                failed == 0 -> "已将 $ok 个文件移入回收站"
                ok == 0 -> "删除失败，请检查存储权限"
                else -> "已移入回收站 $ok 个，$failed 个失败"
            }
            toast(msg)
            onDone()
        }
    }

    private fun removeEntryMetadata(entry: MediaEntry) {
        val paths = listOfNotNull(entry.path, entry.pairedVideoFile?.absolutePath).toSet()
        val favs = favorites.toMutableSet()
        var favChanged = false
        for (p in paths) if (favs.remove(p)) favChanged = true
        if (favChanged) {
            favorites = favs
            store.favorites = favs
        }
        val map = watchRecords.toMutableMap()
        val removed = ArrayList<String>()
        for (p in paths) {
            if (map.remove(p) != null) removed.add(p)
        }
        if (removed.isNotEmpty()) {
            watchRecords = map
            enqueueWatchChanges(removals = removed)
        }
        var originsChanged = false
        for (p in paths) if (moveOrigins.remove(p) != null) originsChanged = true
        if (originsChanged) store.saveMoveOrigins(moveOrigins)
    }

    private fun moveToTrash(entry: MediaEntry): TrashRecord? {
        val src = entry.file
        if (!src.isFile) return null
        val dir = trashDir
        if (!dir.exists() && !dir.mkdirs()) return null

        val stamp = System.currentTimeMillis()
        val ext = src.extension
        var idx = 0
        var dst: File? = null
        while (idx <= 1000) {
            val candidate = File(dir, "t${stamp}_$idx${if (ext.isEmpty()) "" else ".$ext"}")
            if (!candidate.exists()) {
                dst = candidate
                break
            }
            idx++
        }
        val target = dst ?: return null
        if (!moveFile(src, target)) return null

        val paired = entry.pairedVideoFile?.takeIf { it.isFile }
        val pairedSize = paired?.length() ?: 0L
        var companionDst: File? = null
        if (paired != null) {
            val pext = paired.extension
            val c = File(dir, "t${stamp}_${idx}_v${if (pext.isEmpty()) "" else ".$pext"}")
            if (moveFile(paired, c)) {
                companionDst = c
            } else {
                // 回滚主文件，避免 Live 图拆散
                moveFile(target, src)
                return null
            }
        }

        return TrashRecord(
            id = "t${stamp}_$idx",
            name = entry.name,
            kind = entry.type.name.lowercase(Locale.ROOT),
            sizeBytes = entry.sizeBytes + pairedSize,
            deletedAt = stamp,
            originalPath = src.absolutePath,
            trashPath = target.absolutePath,
            companionOriginalPath = paired?.absolutePath,
            companionTrashPath = companionDst?.absolutePath,
        )
    }

    fun restoreFromTrash(record: TrashRecord, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { restoreTrash(record) }
            if (ok) {
                val next = trashRecords - record
                trashRecords = next
                store.saveTrashRecords(next)
                scanAll()
                toast("已恢复 ${record.name}")
            } else {
                toast("恢复失败，请检查存储权限或剩余空间")
            }
            onDone()
        }
    }

    private fun restoreTrash(record: TrashRecord): Boolean {
        val trashPrimary = File(record.trashPath)
        if (!trashPrimary.isFile) return false
        val origPrimary = File(record.originalPath)
        val destDir = origPrimary.parentFile ?: return false
        if (!destDir.exists() && !destDir.mkdirs()) return false

        val trashCompanion = record.companionTrashPath?.let { File(it) }?.takeIf { it.isFile }
        val origCompanion = record.companionOriginalPath?.let { File(it) }

        val base = origPrimary.nameWithoutExtension
        val ext = origPrimary.extension
        val cext = origCompanion?.extension ?: ""
        var i = 0
        var dstPrimary: File? = null
        var dstCompanion: File? = null
        while (i <= 1000) {
            val candBase = if (i == 0) base else "$base ($i)"
            val p = File(destDir, if (ext.isEmpty()) candBase else "$candBase.$ext")
            val c = if (origCompanion != null && cext.isNotEmpty()) {
                File(destDir, "$candBase.$cext")
            } else {
                null
            }
            if (!p.exists() && (c == null || !c.exists())) {
                dstPrimary = p
                dstCompanion = c
                break
            }
            i++
        }
        val targetPrimary = dstPrimary ?: return false
        if (!moveFile(trashPrimary, targetPrimary)) return false
        if (trashCompanion != null) {
            val targetCompanion = dstCompanion
            if (targetCompanion == null || !moveFile(trashCompanion, targetCompanion)) {
                moveFile(targetPrimary, trashPrimary) // 回滚
                return false
            }
        }
        return true
    }

    fun emptyTrash(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            val records = trashRecords
            if (records.isEmpty()) {
                onDone()
                return@launch
            }
            val count = records.size
            withContext(Dispatchers.IO) {
                for (r in records) {
                    File(r.trashPath).delete()
                    r.companionTrashPath?.let { File(it).delete() }
                }
                trashDir.listFiles()?.forEach { it.delete() }
            }
            trashRecords = emptyList()
            store.saveTrashRecords(emptyList())
            toast("已永久删除 $count 个文件")
            onDone()
        }
    }

    // ---------- 备份 / 恢复 ----------

    fun backupToSelectedFolder() {
        viewModelScope.launch {
            val folder = selectedFolderPath?.let { File(it) }
            if (folder == null) {
                toast("尚未选择隐藏文件夹")
                return@launch
            }
            // 观看记录用当前内存快照导出，避免文件写入队列里还没落盘的最新状态漏掉
            val snapshot = watchRecords
            val file = withContext(Dispatchers.IO) { store.exportBackup(folder, snapshot) }
            toast(if (file != null) "已备份到 ${file.name}" else "备份失败，请检查存储权限")
        }
    }

    fun restoreFromSelectedFolder() {
        viewModelScope.launch {
            val folder = selectedFolderPath?.let { File(it) }
            if (folder == null) {
                toast("尚未选择隐藏文件夹")
                return@launch
            }
            val result = withContext(Dispatchers.IO) { store.importLatestBackup(folder) }
            if (result == null) {
                toast("这个隐藏文件夹里没有找到备份文件")
                return@launch
            }
            reloadFromStore(result)
            toast("已从 ${result.file.name} 恢复")
        }
    }

    private suspend fun reloadFromStore(result: BackupImportResult) {
        // 恢复备份后需要读取的设置 / 收藏 / 移动来源都在 IO 线程读，读完整份再切回主线程一次性更新
        val loaded = withContext(Dispatchers.IO) {
            ReloadedSettings(
                favorites = store.favorites,
                moveOrigins = store.loadMoveOrigins(),
                knownFolders = store.knownFolders,
                lastViewedPath = store.lastViewedPath,
                autoMoveFavorite = store.autoMoveFavorite,
                nameColorArgb = store.nameColorArgb,
                extColorArgb = store.extColorArgb,
                gridColumns = store.gridColumns,
                livePlayMode = store.livePlayMode,
                imageAutoPlaySec = store.imageAutoPlaySec,
                themeAccentArgb = store.themeAccentArgb,
                sortMode = store.sortMode,
                seekGestureEnabled = store.seekGestureEnabled,
                seekSensitivity = store.seekSensitivity,
                feedDeleteButtonEnabled = store.feedDeleteButtonEnabled,
                longPressFastForwardEnabled = store.longPressFastForwardEnabled,
                sideFavoriteEnabled = store.sideFavoriteEnabled,
                sideFavoriteOnLeft = store.sideFavoriteOnLeft,
                sideFavoriteY = store.sideFavoriteY,
            )
        }
        favorites = loaded.favorites
        val importedWatch = result.watchRecords
        if (importedWatch != null) {
            watchResetByImport = true
            watchRecords = importedWatch
            // 通过观看记录写队列整份替换：排在之前所有未落盘变更之后，不会被旧数据覆盖
            enqueueWatchReplace(importedWatch)
        }
        settings = settings.copy(
            autoMoveFavorite = loaded.autoMoveFavorite,
            nameColorArgb = loaded.nameColorArgb,
            extColorArgb = loaded.extColorArgb,
            gridColumns = loaded.gridColumns,
            livePlayMode = LivePlayMode.fromStorage(loaded.livePlayMode),
            imageAutoPlaySec = loaded.imageAutoPlaySec,
            themeAccentArgb = loaded.themeAccentArgb,
            sortMode = MediaSort.fromStorage(loaded.sortMode),
            seekGestureEnabled = loaded.seekGestureEnabled,
            seekSensitivity = loaded.seekSensitivity,
            feedDeleteButtonEnabled = loaded.feedDeleteButtonEnabled,
            longPressFastForwardEnabled = loaded.longPressFastForwardEnabled,
            sideFavoriteEnabled = loaded.sideFavoriteEnabled,
            sideFavoriteOnLeft = loaded.sideFavoriteOnLeft,
            sideFavoriteY = loaded.sideFavoriteY,
        )
        moveOrigins.clear()
        moveOrigins.putAll(loaded.moveOrigins)
        knownFolders = loaded.knownFolders
        lastViewedPath = loaded.lastViewedPath
        scanAll()
    }

    private fun scanAll() {
        val path = selectedFolderPath ?: return
        val favDir = favoritesDir
        scanJob?.cancel()
        scanError = null
        // 一开始就进入扫描中状态：在读取缓存快照的那几十毫秒里界面显示“正在扫描…”而不是空列表提示
        scanning = true
        scanProgress = 0 to 0
        val mainHandler = Handler(Looper.getMainLooper())
        scanJob = viewModelScope.launch {
            // 有缓存时先秒开旧列表：读索引、核对文件是否仍存在全部放到 IO 线程，
            // 不在冷启动的主线程上对上千个文件做 stat 和排序（原来这一步在 scanAll 里同步执行）
            if (entries.isEmpty() || favoriteDirEntries.isEmpty()) {
                val (cachedMain, cachedFav) = withContext(Dispatchers.IO) {
                    val mainSnap = if (entries.isEmpty()) {
                        runCatching { scanCache.snapshotUnder(File(path).absolutePath) }.getOrNull()
                    } else {
                        null
                    }
                    val favSnap = if (favoriteDirEntries.isEmpty()) {
                        runCatching { scanCache.snapshotUnder(favDir.absolutePath) }.getOrNull()
                    } else {
                        null
                    }
                    mainSnap to favSnap
                }
                if (!cachedMain.isNullOrEmpty()) entries = cachedMain
                if (!cachedFav.isNullOrEmpty()) favoriteDirEntries = cachedFav
            }
            val (mainResult, favEntries) = withContext(Dispatchers.IO) {
                scanMutex.withLock {
                    val main = runCatching {
                        MediaScanner.scan(File(path), scanCache) { done, total ->
                            mainHandler.post {
                                if (scanning) scanProgress = done to total
                            }
                        }
                    }
                    val fav = runCatching { MediaScanner.scan(favDir, scanCache) }.getOrDefault(emptyList())
                    runCatching { scanCache.save() }
                    main to fav
                }
            }
            scanning = false
            favoriteDirEntries = favEntries

            // 真实收藏文件夹里的媒体自动视为已收藏
            val favPaths = favEntries.map { it.path }.toSet()
            if (favPaths.isNotEmpty() && !favorites.containsAll(favPaths)) {
                val merged = favorites + favPaths
                favorites = merged
                store.favorites = merged
            }

            mainResult
                .onSuccess {
                    entries = it
                    pruneOrphanRecords(path, favDir)
                }
                .onFailure {
                    entries = emptyList()
                    scanError = it.message ?: "扫描失败"
                }
        }
    }

    /**
     * 外部删除 / 重命名文件后，清理已失效的收藏标记、观看记录和移动来源。
     * 只清理当前隐藏文件夹与收藏文件夹范围内的路径，避免误删其它文件夹（如未挂载的 SD 卡）的记录。
     */
    private suspend fun pruneOrphanRecords(mainRoot: String, favDir: File) {
        val favRoot = favDir.absolutePath
        val mainPrefix = mainRoot + File.separator
        val favPrefix = favRoot + File.separator
        val watchKeys = watchRecords.keys.toList()
        val favKeys = favorites.toList()
        val originKeys = moveOrigins.keys.toList()

        val (missingWatch, missingFav, missingOrigins) = withContext(Dispatchers.IO) {
            fun inScope(p: String, prefix: String) = p.startsWith(prefix)
            Triple(
                watchKeys.filter { (inScope(it, mainPrefix) || inScope(it, favPrefix)) && !File(it).isFile },
                favKeys.filter { (inScope(it, mainPrefix) || inScope(it, favPrefix)) && !File(it).isFile },
                originKeys.filter { (inScope(it, mainPrefix) || inScope(it, favPrefix)) && !File(it).isFile },
            )
        }

        if (missingWatch.isNotEmpty()) {
            val removeSet = missingWatch.toSet()
            watchRecords = watchRecords.filterKeys { it !in removeSet }
            enqueueWatchChanges(removals = missingWatch)
        }
        if (missingFav.isNotEmpty()) {
            favorites = favorites - missingFav.toSet()
            store.favorites = favorites
        }
        if (missingOrigins.isNotEmpty()) {
            for (p in missingOrigins) moveOrigins.remove(p)
            store.saveMoveOrigins(moveOrigins)
        }
    }

    private fun toast(message: String) {
        Toast.makeText(getApplication(), message, Toast.LENGTH_SHORT).show()
    }
}
