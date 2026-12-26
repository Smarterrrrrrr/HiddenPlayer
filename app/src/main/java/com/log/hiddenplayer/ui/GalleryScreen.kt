package com.log.hiddenplayer.ui

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.log.hiddenplayer.data.MediaEntry
import com.log.hiddenplayer.data.MediaSort
import com.log.hiddenplayer.data.MediaType
import com.log.hiddenplayer.ui.theme.appBackground
import com.log.hiddenplayer.util.formatFileSize
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class MediaFilter(val label: String) {
    ALL("全部"),
    UNWATCHED("未看"),
    WATCHED("已看"),
    FAVORITES("收藏"),
}

/** 媒体类型筛选：在“全部 / 未看 / 已看 / 收藏”之外再按 图片 / Live 图 / 视频 过滤 */
enum class MediaKindFilter(val label: String) {
    ALL("全部类型"),
    IMAGE("图片"),
    LIVE("Live"),
    VIDEO("视频"),
}

private fun MediaKindFilter.matches(type: MediaType): Boolean = when (this) {
    MediaKindFilter.ALL -> true
    MediaKindFilter.IMAGE -> type == MediaType.IMAGE
    MediaKindFilter.LIVE -> type == MediaType.LIVE
    MediaKindFilter.VIDEO -> type == MediaType.VIDEO
}

/** 当前状态筛选下各媒体类型的数量（用于类型筛选条上的计数） */
private data class TypeCounts(
    val all: Int,
    val images: Int,
    val lives: Int,
    val videos: Int,
)

data class FeedRequest(
    val items: List<MediaEntry>,
    val startIndex: Int,
    val filter: MediaFilter,
)

/** 网格条目：按日期排序时在每组缩略图前插入日期分组标题 */
private sealed interface GalleryGridItem {
    data class Header(val key: String, val title: String, val count: Int) : GalleryGridItem
    data class Cell(val entry: MediaEntry, val index: Int) : GalleryGridItem
}

@Composable
fun GalleryFlow(vm: MainViewModel) {
    var showSettings by remember { mutableStateOf(false) }
    var feed by remember { mutableStateOf<FeedRequest?>(null) }
    var filter by remember { mutableStateOf(MediaFilter.ALL) }
    var typeFilter by remember { mutableStateOf(MediaKindFilter.ALL) }
    // 自动播放开关放在主界面（顶栏搜索图标旁），进入播放页后沿用这个开关
    var autoPlay by remember { mutableStateOf(false) }
    // 网格滚动位置提升到外层：从播放页返回时由 GalleryScreen 决定是否回到顶部
    // （全部筛选下自动回顶；其它筛选沿用外层 gridState 保留的位置）
    val gridState = rememberLazyGridState()

    Box(
        Modifier
            .fillMaxSize()
            .appBackground(),
    ) {
        // 播放页与相册页互斥组合（回到 v0.2.4 的做法）：
        // 进入播放页时把相册页彻底移出组合，LazyVerticalGrid 节点、Coil 位图、缩略图解码协程全部释放。
        // 否则播放期间底层相册仍会被 markWatched 触发的观看记录变化整页重组（重新排序 + 日期分组），
        // 并且每帧仍在绘制，正好砸在 Live 图开头那几百毫秒上，造成明显卡顿。
        // 滚动位置保存在外层 gridState 上，返回时重新组合即可沿用。
        val request = feed
        if (request == null) {
            GalleryScreen(
                vm = vm,
                filter = filter,
                onFilterChange = { filter = it },
                typeFilter = typeFilter,
                onTypeFilterChange = { typeFilter = it },
                autoPlay = autoPlay,
                onToggleAutoPlay = { autoPlay = !autoPlay },
                gridState = gridState,
                onOpenSettings = { showSettings = true },
                onOpenFeed = { list, index -> feed = FeedRequest(list, index, filter) },
            )
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black),
            ) {
                FeedScreen(
                    items = request.items,
                    startIndex = request.startIndex,
                    filter = request.filter,
                    autoPlay = autoPlay,
                    vm = vm,
                    onClose = { feed = null },
                )
            }
        }
        if (showSettings) {
            SettingsScreen(vm = vm, onBack = { showSettings = false })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(
    vm: MainViewModel,
    filter: MediaFilter,
    onFilterChange: (MediaFilter) -> Unit,
    typeFilter: MediaKindFilter,
    onTypeFilterChange: (MediaKindFilter) -> Unit,
    autoPlay: Boolean,
    onToggleAutoPlay: () -> Unit,
    gridState: LazyGridState,
    onOpenSettings: () -> Unit,
    onOpenFeed: (List<MediaEntry>, Int) -> Unit,
) {
    val entries = vm.entries
    val folderName = remember(vm.selectedFolderPath) {
        vm.selectedFolderPath?.let { File(it).name } ?: ""
    }
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var folderMenu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // 切换筛选后回到最上方：列表内容变了，保留旧下标会停在新列表中间，而且“全部”也符合进入即回顶的预期
    val selectFilter: (MediaFilter) -> Unit = { next ->
        if (next != filter) {
            onFilterChange(next)
            scope.launch { gridState.scrollToItem(0) }
        }
    }
    // 切换媒体类型筛选（全部类型 / 图片 / Live / 视频）同样回到最上方
    val selectTypeFilter: (MediaKindFilter) -> Unit = { next ->
        if (next != typeFilter) {
            onTypeFilterChange(next)
            scope.launch { gridState.scrollToItem(0) }
        }
    }

    val columns = vm.settings.gridColumns.coerceIn(2, 5)
    val sortMode = vm.settings.sortMode
    val shuffled = vm.shuffleEnabled
    val dateGrouped = !shuffled && (sortMode == MediaSort.DATE_DESC || sortMode == MediaSort.DATE_ASC)
    val showSize = !shuffled && (sortMode == MediaSort.SIZE_DESC || sortMode == MediaSort.SIZE_ASC)

    // 切换乱序开关时回到最上方（首次进入不滚动，交给“恢复上次位置”处理）
    var shuffleReady by remember { mutableStateOf(false) }
    LaunchedEffect(vm.shuffleEnabled) {
        if (!shuffleReady) {
            shuffleReady = true
        } else {
            gridState.scrollToItem(0)
        }
    }

    val trimmedQuery = query.trim()
    // 相册页只在“数据 / 筛选 / 排序 / 搜索词”真正变化时才重新做过滤与排序。
    // 之前 vm.ordered(...) 直接写在组合里，每次重组（点选多选、搜索输入、扫描进度刷新…）都会
    // 全量重新排序 + 重新分组，而且 ordered 每次都是新列表，导致下面的 remember(ordered) 也永远失效。
    // 两级筛选：先按状态（全部 / 未看 / 已看 / 收藏）取列表并统计各类型数量，再按媒体类型（全部 / 图片 / Live / 视频）过滤。
    val statusList = remember(
        entries,
        filter,
        vm.watchRecords,
        vm.favorites,
        vm.favoriteDirEntries,
        vm.favoritesDirPath,
    ) {
        vm.listFor(filter)
    }
    val typeCounts = remember(statusList) {
        var images = 0
        var lives = 0
        var videos = 0
        for (entry in statusList) {
            when (entry.type) {
                MediaType.IMAGE -> images++
                MediaType.LIVE -> lives++
                MediaType.VIDEO -> videos++
            }
        }
        TypeCounts(all = statusList.size, images = images, lives = lives, videos = videos)
    }
    val typeFiltered = remember(statusList, typeFilter) {
        if (typeFilter == MediaKindFilter.ALL) statusList
        else statusList.filter { typeFilter.matches(it.type) }
    }
    val baseOrdered = remember(
        typeFiltered,
        sortMode,
        shuffled,
        vm.shuffleSeed,
    ) {
        vm.ordered(typeFiltered)
    }
    val ordered = remember(baseOrdered, trimmedQuery) {
        if (trimmedQuery.isEmpty()) {
            baseOrdered
        } else {
            baseOrdered.filter { it.name.contains(trimmedQuery, ignoreCase = true) }
        }
    }
    val gridItems = remember(ordered, dateGrouped) {
        if (dateGrouped) buildDateGridItems(ordered)
        else ordered.mapIndexed { index, entry -> GalleryGridItem.Cell(entry, index) }
    }

    val allCount = entries.size
    val watchedCount = remember(entries, vm.watchRecords) {
        entries.count { vm.isWatched(it.path) }
    }
    val unwatchedCount = allCount - watchedCount
    val favoriteCount = remember(entries, vm.favorites, vm.favoriteDirEntries, vm.favoritesDirPath) {
        vm.listFor(MediaFilter.FAVORITES).size
    }

    val selectedEntries = remember(ordered, selected) {
        ordered.filter { it.path in selected }
    }
    val selecting = selectedEntries.isNotEmpty()
    val allFavorite = remember(selecting, selectedEntries, vm.favorites, vm.favoritesDirPath) {
        selecting && selectedEntries.all { vm.isFavorite(it) }
    }
    val allInFavDir = remember(selecting, selectedEntries, vm.favoritesDirPath) {
        selecting && selectedEntries.all { vm.isInsideFavoritesDir(it.file) }
    }

    // 筛选（状态 / 类型）/ 搜索变化时退出多选
    LaunchedEffect(filter, typeFilter, trimmedQuery) { selected = emptySet() }
    // 列表变化后清理已不存在的选中项
    LaunchedEffect(filter, typeFilter, trimmedQuery, ordered.size) {
        if (selected.isNotEmpty()) {
            val valid = ordered.map { it.path }.toSet()
            val next = selected.filter { it in valid }.toSet()
            if (next != selected) selected = next
        }
    }

    // 每次进入主界面（首次进入 / 从播放页返回，相册页都会重新组合）：
    // 在“全部”筛选下自动回到最上方，不再恢复上次停留的网格位置。
    // 其它筛选仍沿用外层 gridState 保留的位置。
    LaunchedEffect(Unit) {
        if (filter == MediaFilter.ALL) {
            gridState.scrollToItem(0)
        }
    }

    // 在当前界面内切换隐藏文件夹后回到最上方；
    // 用“进入时的文件夹”做基线，避免从播放页返回重新组合时把其它筛选的滚动位置也重置掉
    var folderAtEnter by remember { mutableStateOf(vm.selectedFolderPath) }
    LaunchedEffect(vm.selectedFolderPath) {
        val current = vm.selectedFolderPath
        if (current != folderAtEnter) {
            folderAtEnter = current
            if (current != null) gridState.scrollToItem(0)
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            if (selecting) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                    ),
                    navigationIcon = {
                        IconButton(onClick = { selected = emptySet() }) {
                            Icon(Icons.Filled.Close, contentDescription = "退出多选")
                        }
                    },
                    title = { Text("已选 ${selectedEntries.size} 项") },
                    actions = {
                        TextButton(
                            onClick = {
                                selected = if (selectedEntries.size == ordered.size) {
                                    emptySet()
                                } else {
                                    ordered.map { it.path }.toSet()
                                }
                            },
                        ) {
                            Text(if (selectedEntries.size == ordered.size) "取消全选" else "全选")
                        }
                    },
                )
            } else {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                    ),
                    title = {
                        Box {
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { folderMenu = true }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = folderName,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                )
                                Text(
                                    text = "${entries.size} 个文件 · 已看 $watchedCount",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            DropdownMenu(
                                expanded = folderMenu,
                                onDismissRequest = { folderMenu = false },
                            ) {
                                vm.knownFolders.forEach { path ->
                                    val current = path == vm.selectedFolderPath
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = (if (current) "✓ " else "") + File(path).name,
                                                color = if (current) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        onClick = {
                                            folderMenu = false
                                            if (!current) {
                                                selected = emptySet()
                                                query = ""
                                                vm.switchFolder(path)
                                            }
                                        },
                                    )
                                }
                                if (vm.knownFolders.isNotEmpty()) {
                                    HorizontalDivider()
                                }
                                DropdownMenuItem(
                                    text = { Text("管理隐藏文件夹…") },
                                    onClick = {
                                        folderMenu = false
                                        onOpenSettings()
                                    },
                                )
                            }
                        }
                    },
                    actions = {
                        // 自动播放开关：开启后（图标高亮为主色圆底）进入播放页，视频 / Live / 图片会连续自动下滑
                        IconButton(
                            onClick = {
                                onToggleAutoPlay()
                                Toast.makeText(
                                    context,
                                    if (autoPlay) {
                                        "自动播放已关闭"
                                    } else {
                                        "自动播放已开启：进入播放页后会自动连续下滑（图片停留 ${vm.settings.imageAutoPlaySec} 秒，可在设置调整）"
                                    },
                                    Toast.LENGTH_SHORT,
                                ).show()
                            },
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (autoPlay) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = if (autoPlay) "关闭自动播放" else "开启自动播放",
                                    tint = if (autoPlay) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                searchOpen = !searchOpen
                                if (!searchOpen) query = ""
                            },
                        ) {
                            Icon(
                                imageVector = if (searchOpen) Icons.Filled.Close else Icons.Filled.Search,
                                contentDescription = if (searchOpen) "关闭搜索" else "搜索",
                            )
                        }
                        IconButton(onClick = vm::rescan) {
                            Icon(Icons.Filled.Refresh, contentDescription = "重新扫描")
                        }
                        IconButton(onClick = onOpenSettings) {
                            Icon(Icons.Filled.Settings, contentDescription = "设置")
                        }
                    },
                )
            }
        },
        bottomBar = {
            if (selecting) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 3.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SelectionButton("已看", Modifier.weight(1f)) {
                            val paths = selectedEntries.map { it.path }
                            selected = emptySet()
                            vm.setWatched(paths, true)
                        }
                        SelectionButton("未看", Modifier.weight(1f)) {
                            val paths = selectedEntries.map { it.path }
                            selected = emptySet()
                            vm.setWatched(paths, false)
                        }
                        SelectionButton(if (allFavorite) "取消收藏" else "收藏", Modifier.weight(1f)) {
                            val targets = selectedEntries
                            val makeFavorite = !allFavorite
                            selected = emptySet()
                            vm.batchSetFavorite(targets, makeFavorite)
                        }
                        SelectionButton(
                            if (allInFavDir) "移回隐藏" else "移入收藏",
                            Modifier.weight(1f),
                        ) {
                            val targets = selectedEntries
                            val moveBack = allInFavDir
                            selected = emptySet()
                            if (moveBack) vm.batchMoveBack(targets) else vm.batchMoveToFavorites(targets)
                        }
                        SelectionButton(
                            "删除",
                            Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.error,
                        ) {
                            confirmDelete = true
                        }
                    }
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            if (searchOpen) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text("搜索文件名") },
                    leadingIcon = {
                        Icon(Icons.Filled.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "清空搜索")
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    ),
                )
            }
            if (vm.scanning && entries.isNotEmpty()) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterPill("全部 $allCount", filter == MediaFilter.ALL) {
                        selectFilter(MediaFilter.ALL)
                    }
                    FilterPill("未看 $unwatchedCount", filter == MediaFilter.UNWATCHED) {
                        selectFilter(MediaFilter.UNWATCHED)
                    }
                    FilterPill("已看 $watchedCount", filter == MediaFilter.WATCHED) {
                        selectFilter(MediaFilter.WATCHED)
                    }
                    FilterPill("收藏 $favoriteCount", filter == MediaFilter.FAVORITES) {
                        selectFilter(MediaFilter.FAVORITES)
                    }
                }
                Spacer(Modifier.width(6.dp))
                SortPill(
                    mode = sortMode,
                    onSelect = { mode ->
                        val hadItems = ordered.isNotEmpty()
                        vm.setSortMode(mode)
                        // 切换排序后自动回到最上方（日期排序时为最新/最早那一天，大小排序时为最大/最小文件）
                        if (hadItems) scope.launch { gridState.scrollToItem(0) }
                    },
                )
                Spacer(Modifier.width(6.dp))
                ShuffleToggle(enabled = vm.shuffleEnabled, onClick = vm::toggleShuffle)
            }
            // 媒体类型筛选条：全部类型 / 图片 / Live / 视频，数量随当前状态筛选实时变化
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterPill("${MediaKindFilter.ALL.label} ${typeCounts.all}", typeFilter == MediaKindFilter.ALL) {
                        selectTypeFilter(MediaKindFilter.ALL)
                    }
                    FilterPill("${MediaKindFilter.IMAGE.label} ${typeCounts.images}", typeFilter == MediaKindFilter.IMAGE) {
                        selectTypeFilter(MediaKindFilter.IMAGE)
                    }
                    FilterPill("${MediaKindFilter.LIVE.label} ${typeCounts.lives}", typeFilter == MediaKindFilter.LIVE) {
                        selectTypeFilter(MediaKindFilter.LIVE)
                    }
                    FilterPill("${MediaKindFilter.VIDEO.label} ${typeCounts.videos}", typeFilter == MediaKindFilter.VIDEO) {
                        selectTypeFilter(MediaKindFilter.VIDEO)
                    }
                }
            }

            Box(Modifier.fillMaxSize()) {
                when {
                    vm.scanning && entries.isEmpty() -> Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = if (vm.scanProgress.second > 0) {
                                "正在扫描 ${vm.scanProgress.first} / ${vm.scanProgress.second}…"
                            } else {
                                "正在扫描…"
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    vm.scanError != null -> Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "扫描失败：${vm.scanError}",
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = vm::rescan) { Text("重试") }
                    }

                    ordered.isEmpty() -> Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = if (trimmedQuery.isNotEmpty()) {
                                "没有找到匹配“$trimmedQuery”的文件"
                            } else {
                                emptyText(filter, typeFilter, entries.isEmpty(), statusList.isEmpty())
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        if (trimmedQuery.isEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            TextButton(onClick = onOpenSettings) { Text("打开设置") }
                        }
                    }

                    else -> Box(Modifier.fillMaxSize()) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columns),
                            state = gridState,
                            modifier = Modifier.fillMaxSize(),
                            // 右侧留出 12dp：侧边快速滑动条的轨道画在这段留白里，不压住最后一列缩略图
                            contentPadding = PaddingValues(start = 8.dp, end = 12.dp, top = 2.dp, bottom = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(
                                count = gridItems.size,
                                key = { index ->
                                    when (val item = gridItems[index]) {
                                        is GalleryGridItem.Header -> item.key
                                        is GalleryGridItem.Cell -> item.entry.path
                                    }
                                },
                                span = { index ->
                                    if (gridItems[index] is GalleryGridItem.Header) {
                                        GridItemSpan(maxLineSpan)
                                    } else {
                                        GridItemSpan(1)
                                    }
                                },
                                contentType = { index ->
                                    if (gridItems[index] is GalleryGridItem.Header) "header" else "cell"
                                },
                            ) { index ->
                                when (val item = gridItems[index]) {
                                    is GalleryGridItem.Header -> DateHeaderItem(item)
                                    is GalleryGridItem.Cell -> {
                                        val entry = item.entry
                                        MediaCell(
                                            entry = entry,
                                            watched = vm.isWatched(entry.path),
                                            favorite = vm.isFavorite(entry),
                                            source = vm.sourceLabel(entry),
                                            showSize = showSize,
                                            selecting = selecting,
                                            selected = entry.path in selected,
                                            onClick = {
                                                if (selecting) {
                                                    selected = if (entry.path in selected) {
                                                        selected - entry.path
                                                    } else {
                                                        selected + entry.path
                                                    }
                                                } else {
                                                    onOpenFeed(ordered, item.index)
                                                }
                                            },
                                            onLongClick = {
                                                if (selected.isEmpty()) selected = setOf(entry.path)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        // 右侧快速滑动条：拖动快速跳转，列表不足一屏时自动隐藏
                        GridFastScroller(
                            gridState = gridState,
                            itemCount = gridItems.size,
                            labelForIndex = { index ->
                                fastScrollLabel(gridItems, dateGrouped, ordered.size, index)
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("移入回收站？") },
            text = {
                Text("将把所选的 ${selectedEntries.size} 个文件移入应用内回收站，可在 设置 → 回收站 里恢复或永久删除。")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    val targets = selectedEntries
                    selected = emptySet()
                    vm.deleteToTrash(targets)
                }) { Text("移入回收站") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("取消") }
            },
        )
    }
}

/** 按日期分组：ordered 已按日期排序，这里在日期变化处插入分组标题并统计每组数量 */
private fun buildDateGridItems(ordered: List<MediaEntry>): List<GalleryGridItem> {
    if (ordered.isEmpty()) return emptyList()
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val result = ArrayList<GalleryGridItem>(ordered.size + 8)
    var currentDate: LocalDate? = null
    var headerIndex = -1
    var count = 0

    fun updateHeaderCount() {
        if (headerIndex >= 0) {
            val header = result[headerIndex] as GalleryGridItem.Header
            result[headerIndex] = header.copy(count = count)
        }
    }

    for ((index, entry) in ordered.withIndex()) {
        val date = Instant.ofEpochMilli(entry.lastModified).atZone(zone).toLocalDate()
        if (date != currentDate) {
            updateHeaderCount()
            currentDate = date
            count = 0
            headerIndex = result.size
            result.add(
                GalleryGridItem.Header(
                    key = "date_$date",
                    title = dateGroupLabel(date, today),
                    count = 0,
                ),
            )
        }
        result.add(GalleryGridItem.Cell(entry, index))
        count++
    }
    updateHeaderCount()
    return result
}

/** 快速滑动条拖动时显示的提示：按日期分组时显示所在日期标题，否则显示当前序号 / 总数 */
private fun fastScrollLabel(
    items: List<GalleryGridItem>,
    dateGrouped: Boolean,
    mediaCount: Int,
    index: Int,
): String {
    if (items.isEmpty()) return ""
    val safe = index.coerceIn(0, items.lastIndex)
    if (dateGrouped) {
        var i = safe
        while (i >= 0) {
            val cur = items[i]
            if (cur is GalleryGridItem.Header) return cur.title
            i--
        }
    }
    return when (val item = items[safe]) {
        is GalleryGridItem.Cell -> "${item.index + 1} / $mediaCount"
        is GalleryGridItem.Header -> item.title
    }
}

private fun dateGroupLabel(date: LocalDate, today: LocalDate): String {
    return when (date) {
        today -> "今天"
        today.minusDays(1) -> "昨天"
        else -> {
            val week = "周" + "一二三四五六日"[date.dayOfWeek.value - 1]
            if (date.year == today.year) {
                "${date.monthValue}月${date.dayOfMonth}日 · $week"
            } else {
                "${date.year}年${date.monthValue}月${date.dayOfMonth}日 · $week"
            }
        }
    }
}

@Composable
private fun DateHeaderItem(item: GalleryGridItem.Header) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 10.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(width = 3.dp, height = 13.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.primary),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "${item.count} 项",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun FilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = label, color = fg, fontSize = 12.5.sp, maxLines = 1)
    }
}

/** 固定在筛选条右侧的乱序开关，始终可见（开启时高亮并显示“乱序中”） */
@Composable
private fun ShuffleToggle(enabled: Boolean, onClick: () -> Unit) {
    val bg = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (enabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Canvas(modifier = Modifier.size(14.dp)) {
            val w = size.width
            val h = size.height
            val sw = 1.6.dp.toPx()
            val cap = StrokeCap.Round
            drawLine(fg, Offset(w * 0.08f, h * 0.25f), Offset(w * 0.66f, h * 0.75f), sw, cap = cap)
            drawLine(fg, Offset(w * 0.08f, h * 0.75f), Offset(w * 0.66f, h * 0.25f), sw, cap = cap)
            drawLine(fg, Offset(w * 0.64f, h * 0.22f), Offset(w * 0.88f, h * 0.25f), sw, cap = cap)
            drawLine(fg, Offset(w * 0.88f, h * 0.25f), Offset(w * 0.85f, h * 0.48f), sw, cap = cap)
            drawLine(fg, Offset(w * 0.64f, h * 0.78f), Offset(w * 0.88f, h * 0.75f), sw, cap = cap)
            drawLine(fg, Offset(w * 0.88f, h * 0.75f), Offset(w * 0.85f, h * 0.52f), sw, cap = cap)
        }
        Text(
            text = if (enabled) "乱序中" else "乱序",
            color = fg,
            fontSize = 12.5.sp,
            maxLines = 1,
        )
    }
}

/** 排序方式选择胶囊：显示当前排序简称，点开选择日期 / 大小排序 */
@Composable
private fun SortPill(mode: MediaSort, onSelect: (MediaSort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val fg = MaterialTheme.colorScheme.onSurfaceVariant
    Box {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable { open = true }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = mode.shortLabel,
                color = fg,
                fontSize = 12.5.sp,
                maxLines = 1,
            )
            Canvas(modifier = Modifier.size(8.dp)) {
                val w = size.width
                val h = size.height
                val sw = 1.4.dp.toPx()
                drawLine(fg, Offset(w * 0.1f, h * 0.34f), Offset(w * 0.5f, h * 0.74f), sw, cap = StrokeCap.Round)
                drawLine(fg, Offset(w * 0.9f, h * 0.34f), Offset(w * 0.5f, h * 0.74f), sw, cap = StrokeCap.Round)
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            MediaSort.entries.forEach { m ->
                val selected = m == mode
                DropdownMenuItem(
                    text = {
                        Text(
                            text = (if (selected) "✓ " else "") + m.label,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    },
                    onClick = {
                        open = false
                        onSelect(m)
                    },
                )
            }
        }
    }
}

@Composable
private fun SelectionButton(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = color,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
        )
    }
}

private fun emptyText(
    filter: MediaFilter,
    typeFilter: MediaKindFilter,
    folderEmpty: Boolean,
    statusEmpty: Boolean,
): String {
    if (statusEmpty) {
        return when (filter) {
            MediaFilter.ALL -> if (folderEmpty) "这个隐藏文件夹里没有图片、Live 图或视频" else "没有可显示的文件"
            MediaFilter.UNWATCHED -> "没有未看的内容了"
            MediaFilter.WATCHED -> "还没有已看的内容"
            MediaFilter.FAVORITES -> "还没有收藏\n播放时点底部的“收藏”即可加入"
        }
    }
    // 状态筛选下有内容，但被媒体类型筛选过滤空了
    val noun = when (typeFilter) {
        MediaKindFilter.ALL -> "内容"
        MediaKindFilter.IMAGE -> "图片"
        MediaKindFilter.LIVE -> "Live 图"
        MediaKindFilter.VIDEO -> "视频"
    }
    return when (filter) {
        MediaFilter.ALL -> "这个隐藏文件夹里没有$noun"
        MediaFilter.UNWATCHED -> "没有未看的$noun"
        MediaFilter.WATCHED -> "还没有已看的$noun"
        MediaFilter.FAVORITES -> "还没有收藏的$noun"
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MediaCell(
    entry: MediaEntry,
    watched: Boolean,
    favorite: Boolean,
    source: String?,
    showSize: Boolean,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val context = LocalContext.current
    // 记住图片请求：播放页返回后底层网格重组时不会重新发起加载，画面不会闪一下
    val imageRequest = remember(entry.path, entry.sizeBytes, entry.lastModified) {
        ImageRequest.Builder(context)
            .data(entry.file)
            .crossfade(false)
            .build()
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        when (entry.type) {
            MediaType.IMAGE, MediaType.LIVE -> {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = entry.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            MediaType.VIDEO -> {
                VideoThumb(file = entry.file, modifier = Modifier.fillMaxSize())
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "视频",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }

        if (entry.type == MediaType.LIVE) {
            Surface(
                color = Color.Black.copy(alpha = 0.55f),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(5.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Box(
                        Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                    Text(
                        text = "Live",
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // 按大小排序时在缩略图右上角显示文件大小（多选时让位给选择圆圈）
        if (showSize && !selecting) {
            Surface(
                color = Color.Black.copy(alpha = 0.62f),
                shape = RoundedCornerShape(5.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp),
            ) {
                Text(
                    text = formatFileSize(entry.totalSizeBytes),
                    color = Color.White,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp),
                )
            }
        }

        if (selecting) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary
                        else Color.Black.copy(alpha = 0.35f),
                    )
                    .border(1.5.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "已选中",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }

        if (selected) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
                    .border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)),
            )
        }

        if (watched || favorite || source != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.66f)),
                        ),
                    )
                    .padding(start = 5.dp, end = 5.dp, top = 14.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (source != null) {
                    Text(
                        text = source,
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                if (watched) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "已看",
                        tint = Color(0xFF7EE787),
                        modifier = Modifier.size(16.dp),
                    )
                }
                if (favorite) {
                    Icon(
                        imageVector = Icons.Filled.Favorite,
                        contentDescription = "已收藏",
                        tint = Color(0xFFFF8FB1),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}
