package com.log.hiddenplayer.ui

import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.LayoutInflater
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.upstream.DefaultAllocator
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Scale
import com.log.hiddenplayer.R
import com.log.hiddenplayer.data.IMAGE_AUTOPLAY_MAX_SEC
import com.log.hiddenplayer.data.IMAGE_AUTOPLAY_MIN_SEC
import com.log.hiddenplayer.data.LivePlayMode
import com.log.hiddenplayer.data.MediaEntry
import com.log.hiddenplayer.data.MediaType
import com.log.hiddenplayer.data.SEEK_MS_PER_DP_PER_LEVEL
import com.log.hiddenplayer.data.SEEK_SENSITIVITY_MAX
import com.log.hiddenplayer.data.SEEK_SENSITIVITY_MIN
import com.log.hiddenplayer.data.SIDE_FAVORITE_Y_MAX
import com.log.hiddenplayer.data.SIDE_FAVORITE_Y_MIN
import com.log.hiddenplayer.util.LivePhotoCache
import com.log.hiddenplayer.util.formatFileSize
import com.log.hiddenplayer.util.MediaDimensions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * 播放器槽位固定 3 个：当前页 + 上一页 + 下一页（v0.2.4 验证过最顺滑的配置）。
 * 相邻页全部提前静音预播到首帧，往回滑也有热好的解码器。
 */
private const val FEED_SLOT_COUNT = 3

/**
 * 缓冲分两档（见 TieredLoadControl）：
 * - 预加载 / 邻居页：只缓冲到约 1.5 秒且不超过 12MB 就停止读取，够渲染首帧即可；
 * - 当前播放页：放开到 15 秒，同时按 40MB 封顶（本地 4K 高码率也有约 3~4 秒余量）。
 *
 * 为什么上限压得这么低：
 * ExoPlayer 的缓冲是 Java 堆上的 byte[] 片段。之前三个槽位都按 15 秒 / 96MB 无上限保留，
 * 滑走后的槽位虽然暂停，但已经缓冲的几十 MB 不会释放，连续播放几个 4K 大视频后
 * 三个槽位各留 96MB（约 288MB 堆）直接 OOM 闪退。
 * 现在：当前页最多 40MB，邻居页最多各 12MB；刚滑走的页在停稳空闲约 1.5 秒后
 * 才 stop 并按预加载档重建（见 SHRINK_IDLE_DELAY_MS 的错峰缩容），
 * 常驻内存约 40 + 12 + 12 = 64MB，连续快滑的最坏瞬间也只有 3 × 40 = 120MB。
 * 本地文件读取速度远高于解码码率，几秒缓冲已经足够，不会因为上限变小而卡顿。
 */
private const val PRELOAD_MAX_BUFFER_MS = 1500
private const val PRELOAD_FOR_PLAYBACK_MS = 200
private const val PRELOAD_BUFFER_BYTES = 12 * 1024 * 1024

private const val ACTIVE_MIN_BUFFER_MS = 1500
private const val ACTIVE_MAX_BUFFER_MS = 15000
private const val ACTIVE_FOR_PLAYBACK_MS = 500
private const val ACTIVE_AFTER_REBUFFER_MS = 1500
private const val ACTIVE_BUFFER_BYTES = 40 * 1024 * 1024

/** 错峰缩容延时：新页停稳后空闲这么久，才把滑走槽位的大缓冲停掉重建成轻量预加载 */
private const val SHRINK_IDLE_DELAY_MS = 1500L

/** 自动连播：视频 / Live 播完一轮后自动下滑的缓冲延时；出错时跳过的延时（图片停留时长由设置决定） */
private const val MEDIA_END_ADVANCE_DELAY_MS = 160L
private const val ERROR_ADVANCE_DELAY_MS = 900L

/** 滑动提前接管播放的阈值：向下一页/上一页滑过约 1/4 页时就先播目标页 */
private const val PREPLAY_THRESHOLD = 0.24f

/** 回弹迟滞：提前切到目标页后，退回原页约 12% 才切回，避免边界来回抖动 */
private const val PREPLAY_RETURN_HYST = 0.12f

/** 松手后超过该比例即吸附到下一页（与提前播放阈值配套，避免刚播又弹回） */
private const val PAGER_SNAP_THRESHOLD = 0.22f

/** 点击屏幕正中间切换全屏（隐藏 / 显示所有界面元素）的命中区域：屏幕中央这一比例范围 */
private const val CENTER_TAP_MIN_FRACTION = 0.32f
private const val CENTER_TAP_MAX_FRACTION = 0.68f

/** 长按屏幕侧边 2 倍速快进的命中区域：左 / 右侧各占屏宽的比例 */
private const val SIDE_LONG_PRESS_FRACTION = 0.20f
private const val LONG_PRESS_FAST_FORWARD_SPEED = 2f

/**
 * 进入一页时允许从当前位置直接续播的上限：
 * 预加载静音预播到首帧后停住，位置一般只有几十毫秒；
 * 超过该值就 seekTo(0) 回到开头（v0.2.4 的做法），让解码器与音频管线在第 0 帧重新对齐后再出声，
 * Live 图开头不会吞帧或顿一下
 */
private const val RESTART_SEEK_TOLERANCE_MS = 150L

/**
 * 两档缓冲控制：
 * - 邻居 / 预加载槽位（active=false）：缓冲到 1.5 秒或 12MB 就停，只保证首帧能渲染、解码器保持热态；
 * - 当前播放槽位（active=true）：1.5s~15s 缓冲时长，同时按 40MB 封顶，防止大文件吃爆内存。
 * shouldStartPlayback 决定何时起播：预加载只需 200ms 就静音起播渲染首帧，
 * 当前页沿用 500ms（卡顿重缓冲后 1.5s）。
 */
private class TieredLoadControl(
    private val alloc: DefaultAllocator = DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE),
) : DefaultLoadControl(
    alloc,
    ACTIVE_MIN_BUFFER_MS,
    ACTIVE_MAX_BUFFER_MS,
    ACTIVE_FOR_PLAYBACK_MS,
    ACTIVE_AFTER_REBUFFER_MS,
    ACTIVE_BUFFER_BYTES,
    false,
    0,
    false,
) {
    @Volatile
    var active: Boolean = false

    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean {
        val bufferedUs = parameters.bufferedDurationUs
        val allocatedBytes = alloc.totalBytesAllocated
        return if (active) {
            bufferedUs < ACTIVE_MAX_BUFFER_MS * 1000L && allocatedBytes < ACTIVE_BUFFER_BYTES
        } else {
            bufferedUs < PRELOAD_MAX_BUFFER_MS * 1000L && allocatedBytes < PRELOAD_BUFFER_BYTES
        }
    }

    override fun shouldStartPlayback(parameters: LoadControl.Parameters): Boolean {
        val bufferedUs = parameters.bufferedDurationUs
        return if (active) {
            val needMs = if (parameters.rebuffering) {
                ACTIVE_AFTER_REBUFFER_MS
            } else {
                ACTIVE_FOR_PLAYBACK_MS
            }
            bufferedUs >= needMs * 1000L
        } else {
            bufferedUs >= PRELOAD_FOR_PLAYBACK_MS * 1000L
        }
    }
}

/**
 * 播放器槽位：每个槽位持有一个 ExoPlayer，绑定到某个媒体路径。
 * 当前页 + 上下相邻页共占用最多 3 个槽位；相邻页提前“静音预播”：
 * prepare 后直接 playWhenReady=true 静音起播，首帧渲染出来立刻暂停，解码器保持热态待滑入。
 * 缓冲由 TieredLoadControl 分两档控制：预加载只留首帧 + 一小段缓冲，当前页才放宽到 15 秒 / 40MB。
 */
private class FeedSlot(context: Context) {
    val loadControl = TieredLoadControl()

    val player: ExoPlayer = ExoPlayer.Builder(context.applicationContext)
        .setLoadControl(loadControl)
        .build()
        .apply {
            // 预热阶段一律不处理音频焦点（handleAudioFocus=false），静音预播不会把当前页的声音抢走；
            // 真正滑入成为当前页时才通过 applyAudioFocus(true) 动态打开
            setAudioAttributes(audioAttributes(), false)
            setHandleAudioBecomingNoisy(true)
            volume = 0f
            playWhenReady = false
        }

    fun setBufferingActive(active: Boolean) {
        loadControl.active = active
    }

    var boundPath by mutableStateOf<String?>(null)
    var ready by mutableStateOf(false)
    var ended by mutableStateOf(false)
    var errorTitle by mutableStateOf<String?>(null)
    var errorHint by mutableStateOf<String?>(null)
    var generation: Int = 0
    var wantActive: Boolean = false
    /** 该槽位是否曾按当前播放页的“大缓冲档”工作过：滑走后需要重建以释放几十 MB 缓冲 */
    var fullBuffer: Boolean = false
    /** 静音预播中（等待首帧渲染后自动暂停）：期间不要被播放控制提前 pause 打断 */
    var preloading: Boolean = false
    var audioFocusEnabled: Boolean? = null

    init {
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                ready = playbackState == Player.STATE_READY || playbackState == Player.STATE_ENDED
                ended = playbackState == Player.STATE_ENDED
            }

            override fun onRenderedFirstFrame() {
                // 非当前页的预加载：首帧出来后就暂停，解码器保持热态，
                // 避免后台继续播放（Live 图会提前播完/前进）
                preloading = false
                if (wantActive) return
                if (player.isPlaying) {
                    player.pause()
                    player.playWhenReady = false
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                errorTitle = "这个文件无法播放"
                errorHint = "可能是视频格式或编码暂不支持"
                ready = false
                preloading = false
                runCatching { player.pause() }
            }
        })
    }

    fun applyAudioFocus(enabled: Boolean) {
        if (audioFocusEnabled == enabled) return
        audioFocusEnabled = enabled
        runCatching { player.setAudioAttributes(audioAttributes(), enabled) }
    }
}

private fun audioAttributes(): AudioAttributes =
    AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
        .build()

private fun releaseSlot(slot: FeedSlot, bindings: MutableMap<String, FeedSlot>) {
    val path = slot.boundPath
    slot.generation++
    if (path != null && bindings[path] === slot) bindings.remove(path)
    slot.boundPath = null
    slot.ready = false
    slot.ended = false
    slot.errorTitle = null
    slot.errorHint = null
    slot.wantActive = false
    slot.fullBuffer = false
    slot.preloading = false
    slot.audioFocusEnabled = null
    slot.setBufferingActive(false)
    runCatching {
        slot.player.stop()
        slot.player.clearMediaItems()
        slot.player.setPlaybackSpeed(1f)
        slot.player.volume = 0f
        slot.player.playWhenReady = false
    }
}

private fun repeatModeFor(entry: MediaEntry, liveMode: LivePlayMode, autoPlay: Boolean): Int {
    val repeatOne = !autoPlay && (
        entry.type == MediaType.VIDEO ||
            (entry.type == MediaType.LIVE && liveMode == LivePlayMode.LOOP)
        )
    return if (repeatOne) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
}

/**
 * 把一个槽位绑定到 entry 并静音预播首帧。
 * 同一个函数用于：
 * 1) 新绑定当前页 / 相邻页；
 * 2) 滑走后的槽位重建为轻量预加载：先 stop 释放几十 MB 大缓冲，再按预加载档重新准备。
 * 绑定完成时如果该槽位在 IO 解析期间已经被播放控制设为当前页（wantActive=true），
 * 这里会重新接上音频焦点和音量，避免“先被设为当前页、随后 prepare 又把它重置成静音”的竞态。
 */
private suspend fun prepareSlot(
    slot: FeedSlot,
    entry: MediaEntry,
    path: String,
    context: Context,
    liveMode: LivePlayMode,
    autoPlay: Boolean,
    bindings: MutableMap<String, FeedSlot>,
) {
    val gen = ++slot.generation
    slot.boundPath = path
    slot.ready = false
    slot.ended = false
    slot.errorTitle = null
    slot.errorHint = null
    slot.wantActive = false
    slot.fullBuffer = false
    slot.preloading = false
    slot.setBufferingActive(false)
    bindings[path] = slot

    withContext(NonCancellable) {
        val resolved = withContext(Dispatchers.IO) {
            runCatching { LivePhotoCache.resolve(context, entry) }.getOrNull()
        }
        if (slot.generation != gen || slot.boundPath != path) return@withContext
        if (resolved == null) {
            slot.preloading = false
            slot.errorTitle =
                if (entry.type == MediaType.LIVE) "无法解析这张 Live 图的视频部分" else "找不到视频文件"
            slot.errorHint =
                if (entry.type == MediaType.LIVE) "可能是暂不支持的动态照片格式" else null
            return@withContext
        }
        val p = slot.player
        slot.preloading = true
        val started = runCatching {
            p.stop()
            p.clearMediaItems()
            p.setPlaybackSpeed(1f)
            // 预热阶段不触碰音频焦点，静音预播不会抢走当前页的焦点
            p.setAudioAttributes(audioAttributes(), false)
            slot.audioFocusEnabled = false
            p.volume = 0f
            slot.setBufferingActive(false)
            p.repeatMode = repeatModeFor(entry, liveMode, autoPlay)
            // 视频 / Live 每次从头播放，不记忆上次播放位置
            p.setMediaItem(MediaItem.fromUri(Uri.fromFile(resolved)), 0L)
            p.prepare()
            // 静音预播：首帧渲染出来后被 onRenderedFirstFrame 暂停，解码器 / 音频管线 / 首帧全部预热；
            // 邻居页停在首帧等滑入，当前页会带声继续播放
            p.playWhenReady = true
            p.play()
            if (slot.wantActive) {
                // 解析期间已被播放控制设为当前页：重新打开音频焦点、放开缓冲档位并恢复音量
                slot.fullBuffer = true
                slot.setBufferingActive(true)
                slot.applyAudioFocus(true)
                p.volume = 1f
            }
        }.isSuccess
        if (!started) {
            slot.preloading = false
            slot.ready = false
            slot.errorTitle = "这个文件无法播放"
            slot.errorHint = "可能是视频格式或编码暂不支持"
        }
    }
}

/**
 * 抖音式全屏信息流：图片 / Live 图 / 视频混合，上下滑切换，滑入自动播放。
 */
@Composable
fun FeedScreen(
    items: List<MediaEntry>,
    startIndex: Int,
    filter: MediaFilter,
    autoPlay: Boolean,
    vm: MainViewModel,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    if (items.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
        return
    }

    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val isLandscape =
        LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    // 浏览中的列表副本：收藏 / 移动文件后据此刷新，避免停留在进入时的旧快照
    var feedItems by remember { mutableStateOf(items) }
    val pagerState = rememberPagerState(
        initialPage = startIndex.coerceIn(0, feedItems.lastIndex),
    ) { feedItems.size }

    var zoomed by remember { mutableStateOf(false) }
    // 全屏沉浸：点击屏幕正中间后隐藏顶栏、底部信息、侧边按钮等所有界面元素，只留画面；再次点击恢复
    var chromeHidden by remember { mutableStateOf(false) }
    // 自动播放由主界面顶栏的开关控制；进入播放页后沿用，视频 / Live 播完一轮、图片停留设置时长后自动下滑
    var reconcileTick by remember { mutableIntStateOf(0) }
    var retryTick by remember { mutableIntStateOf(0) }
    var foregroundTick by remember { mutableIntStateOf(0) }
    // 用户主动暂停只作用于当前正在播放的那一项（记录其路径）；离开这一页即清空，不记忆到下一次
    var pausedPath by remember { mutableStateOf<String?>(null) }
    var liveManualArmed by remember { mutableStateOf<String?>(null) }
    val lastActivatedPage = remember { intArrayOf(-1) }

    val positionState = remember { mutableLongStateOf(0L) }
    val durationState = remember { mutableLongStateOf(0L) }
    // 当前视频的像素尺寸：等播放器选定视频轨后直接从 videoFormat 读取，
    // 不再为视频额外开 MediaMetadataRetriever 和大文件加载抢资源（图片 / Live 仍读文件头）
    var videoDimsState by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    val slots = remember { List(FEED_SLOT_COUNT) { FeedSlot(context) } }
    val bindings = remember { mutableStateMapOf<String, FeedSlot>() }

    DisposableEffect(slots) {
        onDispose {
            for (slot in slots) {
                slot.generation++
                slot.wantActive = false
                bindings.remove(slot.boundPath)
                runCatching { slot.player.release() }
            }
            bindings.clear()
        }
    }

    val settledPage = pagerState.settledPage
    val scrolling = pagerState.isScrollInProgress
    var activePage by remember { mutableIntStateOf(pagerState.currentPage) }
    val activeEntry = feedItems.getOrNull(activePage.coerceIn(0, feedItems.lastIndex))
    val panelPage = activePage.coerceIn(0, feedItems.lastIndex)
    val activePath = activeEntry?.path
    val activeSlot = activePath?.let { bindings[it] }

    // 隐藏界面时当前页若播放出错，自动恢复界面，方便看到错误提示并重试 / 下一项
    val activeErrorTitle = activeSlot?.errorTitle
    LaunchedEffect(activeErrorTitle, chromeHidden) {
        if (chromeHidden && activeErrorTitle != null) chromeHidden = false
    }

    // 滑动时提前切换活动页：向下一页/上一页滑过约 1/4 页就切到目标页并开始播放，
    // 不必等停稳；松手回弹或停稳后以 settledPage 为准。提前切换后保留迟滞，避免边界来回抖动。
    LaunchedEffect(pagerState, feedItems) {
        var prevPos = pagerState.currentPage + pagerState.currentPageOffsetFraction
        var preplayOrigin = -1
        snapshotFlow {
            val last = feedItems.lastIndex.coerceAtLeast(0)
            val cur = pagerState.currentPage.coerceIn(0, last)
            val off = pagerState.currentPageOffsetFraction
            Triple(
                cur + off,
                pagerState.isScrollInProgress,
                pagerState.settledPage.coerceIn(0, last),
            )
        }.collect { (pos, isScrolling, settled) ->
            val last = feedItems.lastIndex
            if (last < 0) return@collect
            if (!isScrolling) {
                val target = settled.coerceIn(0, last)
                if (activePage != target) activePage = target
                preplayOrigin = -1
            } else {
                val delta = pos - prevPos
                when {
                    delta > 0.0005f -> {
                        if (preplayOrigin >= 0 && activePage < preplayOrigin) {
                            // 之前提前切到了上一页，现在往回滑：退回原页附近时切回去
                            if (pos >= preplayOrigin - PREPLAY_RETURN_HYST) {
                                activePage = preplayOrigin
                                preplayOrigin = -1
                            }
                        } else {
                            var target = activePage
                            while (target < last && pos >= target + PREPLAY_THRESHOLD) target++
                            if (target != activePage) {
                                preplayOrigin = target - 1
                                activePage = target
                            }
                        }
                    }

                    delta < -0.0005f -> {
                        if (preplayOrigin >= 0 && activePage > preplayOrigin) {
                            // 之前提前切到了下一页，现在往回滑：退回原页附近时切回去
                            if (pos <= preplayOrigin + PREPLAY_RETURN_HYST) {
                                activePage = preplayOrigin
                                preplayOrigin = -1
                            }
                        } else {
                            var target = activePage
                            while (target > 0 && pos <= target - PREPLAY_THRESHOLD) target--
                            if (target != activePage) {
                                preplayOrigin = target + 1
                                activePage = target
                            }
                        }
                    }
                }
            }
            prevPos = pos
        }
    }

    // 全屏沉浸 + 旋转：隐藏系统栏，切回前台重新隐藏；退出时恢复；进入后默认跟随系统自动旋转
    DisposableEffect(activity, view, lifecycleOwner) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())

        val prevOrientation = activity?.requestedOrientation
            ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    controller?.hide(WindowInsetsCompat.Type.systemBars())
                    foregroundTick++
                }
                Lifecycle.Event.ON_STOP -> {
                    for (slot in slots) {
                        slot.wantActive = false
                        slot.setBufferingActive(false)
                        slot.player.pause()
                        slot.player.playWhenReady = false
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = prevOrientation
        }
    }

    val liveModeState = rememberUpdatedState(vm.settings.livePlayMode)

    // 页面停稳后：先为当前页与上下相邻页绑定播放器并静音预播（与 v0.2.4 一致：滑动过程中不打断现有绑定）。
    // 内存上限由 TieredLoadControl 的“预加载 12MB / 当前页 40MB”兜底；
    // 刚滑走槽位的缩容重建不再在这里立刻做，而是等新页稳定空闲后由下面的错峰缩容 effect 处理，
    // 避免新页起播 / 新邻居绑定同时和 stop→重新 prepare（释放并重新申请解码器、读盘）抢资源。
    LaunchedEffect(settledPage, scrolling, feedItems, retryTick) {
        if (scrolling) return@LaunchedEffect
        if (feedItems.isEmpty()) return@LaunchedEffect
        val desired = ArrayList<MediaEntry>(FEED_SLOT_COUNT)

        fun addAt(index: Int) {
            val e = feedItems.getOrNull(index) ?: return
            if (e.type == MediaType.IMAGE) return
            if (desired.none { it.path == e.path }) desired.add(e)
        }
        addAt(settledPage)
        addAt(settledPage + 1)
        addAt(settledPage - 1)

        val wantedPaths = desired.map { it.path }.toSet()
        for (slot in slots) {
            val p = slot.boundPath ?: continue
            if (p !in wantedPaths) releaseSlot(slot, bindings)
        }

        for (entry in desired) {
            // 每次绑定前检查协程是否已被取消（例如绑定途中又开始滑动 / 切换页面）：
            // prepareSlot 内部的 withContext(NonCancellable) 保证在途的那一个绑定完整收尾，
            // 但之后不再继续为其它槽位做无谓的解析与 prepare，避免滑动中白白占用主线程和解码器
            if (!isActive) break
            if (bindings.containsKey(entry.path)) continue
            val slot = slots.firstOrNull { it.boundPath == null } ?: break
            prepareSlot(
                slot = slot,
                entry = entry,
                path = entry.path,
                context = context,
                liveMode = liveModeState.value,
                autoPlay = autoPlay,
                bindings = bindings,
            )
        }
    }

    // 错峰缩容：把刚滑走、仍保留大缓冲的邻居槽位，延后到“当前页已停稳空闲约 1.5 秒且没有再次滑动”
    // 之后再 stop 并按预加载档重建（释放几十 MB 缓冲，保留解码器热态与首帧预播）。
    // 在此之前当前页刚起播、新邻居刚绑定，不和它们抢解码器 / IO；
    // 一旦又开始滑动或换页，本 effect 被取消，等下一次停稳空闲后再处理。
    LaunchedEffect(settledPage, scrolling, feedItems) {
        if (scrolling) return@LaunchedEffect
        delay(SHRINK_IDLE_DELAY_MS)
        if (scrolling) return@LaunchedEffect
        val activePathAtSettle = feedItems.getOrNull(settledPage)?.path
        for (slot in slots) {
            if (!isActive) break
            val p = slot.boundPath ?: continue
            if (p == activePathAtSettle || !slot.fullBuffer) continue
            val entry = feedItems.firstOrNull { it.path == p } ?: continue
            prepareSlot(
                slot = slot,
                entry = entry,
                path = p,
                context = context,
                liveMode = liveModeState.value,
                autoPlay = autoPlay,
                bindings = bindings,
            )
        }
    }

    // 自动连播开关 / Live 播放模式变化时，同步已绑定槽位的循环模式：
    // 自动连播时视频和 Live 都只播一轮（REPEAT_MODE_OFF），播完由下面的自动连播逻辑下滑；
    // 非自动连播时恢复原有语义（视频循环，Live 仅循环模式才循环）。
    LaunchedEffect(autoPlay, vm.settings.livePlayMode, feedItems) {
        val mode = vm.settings.livePlayMode
        for (slot in slots) {
            val path = slot.boundPath ?: continue
            val entry = feedItems.firstOrNull { it.path == path } ?: continue
            val target = repeatModeFor(entry, mode, autoPlay)
            runCatching {
                if (slot.player.repeatMode != target) slot.player.repeatMode = target
            }
        }
    }

    // 播放控制（与 v0.2.4 一致的单循环结构）：当前页带声播放（滑过约 1/4 页时提前切到目标页）；
    // 其余槽位静音暂停，并退回“预加载档”缓冲上限（不再继续读取，只保留已预热的首帧）。
    // 每次进入新页都会在位置超过 150ms 时 seekTo(0) 回到第 0 帧再出声（v0.2.4 起播语义），
    // 视频 / Live 每次从头播放，不记忆位置。
    // 切的是一页新的内容时清掉上一页的暂停状态：每次进入都自动播放。
    // 注意：这里不能把“槽位绑定完成”的 tick 作为 key。v0.2.4 丝滑的关键是绑定邻居槽位后
    // onRenderedFirstFrame 能完整渲染出首帧再暂停；一旦绑定完成触发这里的重跑，循环会把
    // 还没渲染出首帧的邻居播放器直接 pause + playWhenReady=false，邻居变成“没预热”的冷启动，
    // Live 图滑入开头就会顿一下。当前页槽位写入 bindings 时 activeSlot 会变化，足以触发播放。
    LaunchedEffect(
        activePage, scrolling, pausedPath, activePath, activeSlot,
        foregroundTick, liveManualArmed, feedItems, autoPlay,
    ) {
        val entry = activeEntry
        val mode = vm.settings.livePlayMode
        val pageChanged = lastActivatedPage[0] != activePage
        val paused = pausedPath != null && pausedPath == activePath
        val armedPath = if (pageChanged) null else liveManualArmed

        for (slot in slots) {
            val path = slot.boundPath ?: continue
            val p = slot.player
            val playable = entry != null &&
                (entry.type == MediaType.VIDEO || entry.type == MediaType.LIVE)
            val isActive = playable && path == activePath &&
                !paused && slot.errorTitle == null
            if (!isActive) {
                // 仍在静音预播、尚未渲染出首帧的邻居槽位：不要在这里提前 pause，
                // 让它继续播到首帧后由 onRenderedFirstFrame 自己暂停，否则邻居预热会被打断
                // （例如刚停稳时点了自动播放按钮 / 前后台切换导致本 effect 重跑）。
                if (slot.preloading && !slot.fullBuffer) continue
                slot.wantActive = false
                slot.setBufferingActive(false)
                p.volume = 0f
                runCatching { if (p.isPlaying) p.pause() }
                p.playWhenReady = false
                continue
            }
            val activeEntryNonNull = entry ?: continue
            val isLive = activeEntryNonNull.type == MediaType.LIVE
            // 自动连播开启时不再受 Live“手动/循环”设置影响：统一点击连播就自动播一轮然后下滑
            val allowedAuto = autoPlay ||
                !(isLive && mode == LivePlayMode.MANUAL && armedPath != activeEntryNonNull.path)
            if (!allowedAuto) {
                slot.wantActive = false
                slot.setBufferingActive(false)
                p.volume = 0f
                p.playWhenReady = false
                runCatching { if (p.isPlaying) p.pause() }
                continue
            }

            slot.wantActive = true
            slot.fullBuffer = true
            // 当前播放页放开到 15 秒 / 40MB 的完整缓冲
            slot.setBufferingActive(true)
            slot.applyAudioFocus(true)
            p.volume = 1f

            if (pageChanged) {
                // 恢复 v0.2.4 的起播语义：每次进入新的一页（视频 / Live 一样），
                // 只要播放位置已经超过 150ms（预加载静音预播走了一点，或之前真的播过一段），
                // 一律先 seekTo(0) 回到第 0 帧再出声：解码器与音频管线重新对齐，
                // 不会从半途续播导致 Live 开头吞帧 / 顿一下
                val st = p.playbackState
                if (st == Player.STATE_ENDED) {
                    runCatching { p.seekTo(0L) }
                    slot.ended = false
                } else if (st != Player.STATE_IDLE) {
                    val pos = runCatching { p.currentPosition }.getOrDefault(0L)
                    if (pos > RESTART_SEEK_TOLERANCE_MS) runCatching { p.seekTo(0L) }
                    slot.ended = false
                }
            } else if (isLive && p.playbackState == Player.STATE_ENDED) {
                // 已播完停在封面，等用户点击重播（自动连播时由自动下滑逻辑接管）
                slot.wantActive = false
                slot.setBufferingActive(false)
                p.volume = 0f
                p.playWhenReady = false
                continue
            }
            runCatching {
                p.playWhenReady = true
                p.play()
            }
        }

        if (entry != null) {
            lastActivatedPage[0] = activePage
            if (pageChanged) {
                // 新进入一页：丢弃上一页的暂停状态，一律自动播放
                if (pausedPath != null) pausedPath = null
                if (liveManualArmed != null) liveManualArmed = null
            } else if (pausedPath != null && pausedPath != activePath) {
                pausedPath = null
            }
        }
    }

    // 自动连播：视频 / Live 播完一轮（STATE_ENDED）或出错后自动下滑；图片停留设置好的秒数后自动下滑。
    // 到最后一项即停住（不循环）；手动暂停、放大图片、正在滑动时不会触发。
    // 下滑动画放到独立的 scope 里执行，避免 key 变化（scrolling 变 true）把动画协程取消掉。
    val imageAutoPlaySec = vm.settings.imageAutoPlaySec
        .coerceIn(IMAGE_AUTOPLAY_MIN_SEC, IMAGE_AUTOPLAY_MAX_SEC)
    LaunchedEffect(
        autoPlay, activePage, scrolling, activePath, activeSlot, feedItems, zoomed, pausedPath,
        foregroundTick, imageAutoPlaySec,
    ) {
        if (!autoPlay || scrolling) return@LaunchedEffect
        val entry = activeEntry ?: return@LaunchedEffect
        val page = activePage
        if (page >= feedItems.lastIndex) return@LaunchedEffect
        when (entry.type) {
            MediaType.IMAGE -> {
                if (zoomed || pausedPath == entry.path) return@LaunchedEffect
                delay(imageAutoPlaySec * 1000L)
            }

            MediaType.VIDEO, MediaType.LIVE -> {
                val slot = activeSlot ?: return@LaunchedEffect
                snapshotFlow { slot.ended || slot.errorTitle != null }
                    .filter { it }
                    .first()
                if (slot.boundPath != entry.path) return@LaunchedEffect
                delay(
                    if (slot.errorTitle != null) ERROR_ADVANCE_DELAY_MS else MEDIA_END_ADVANCE_DELAY_MS,
                )
            }
        }
        // 等待期间状态可能已变化，再确认目标仍是当前页，且应用仍在前台
        if (!autoPlay || pagerState.isScrollInProgress || zoomed) return@LaunchedEffect
        if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            return@LaunchedEffect
        }
        if (pagerState.settledPage != page || activePage != page) return@LaunchedEffect
        if (feedItems.getOrNull(page)?.path != entry.path) return@LaunchedEffect
        if (page >= feedItems.lastIndex) return@LaunchedEffect
        scope.launch { pagerState.animateScrollToPage(page + 1) }
    }

    // 视频进度轮询（图片 / Live 图和视频的已看判定统一见下方“滑到即已看”）；不记忆播放位置。
    // 视频的像素尺寸也在这里顺便从播放器已选中的视频轨格式读取（带旋转换算），
    // 不再为视频单独开 MediaMetadataRetriever
    LaunchedEffect(activePath, activeSlot) {
        val entry = activeEntry ?: return@LaunchedEffect
        val slot = activeSlot ?: return@LaunchedEffect
        // 只有视频需要轮询进度/已看判定；图片、Live 图不跑轮询，减少无谓刷新
        if (entry.type != MediaType.VIDEO) return@LaunchedEffect
        positionState.longValue = 0L
        durationState.longValue = 0L
        videoDimsState = null
        while (isActive) {
            var playing = false
            if (slot.boundPath == entry.path) {
                val p = slot.player
                playing = runCatching { p.isPlaying }.getOrDefault(false)
                val pos = runCatching { p.currentPosition }.getOrDefault(0L).coerceAtLeast(0L)
                val dur = runCatching { p.duration }.getOrDefault(0L)
                positionState.longValue = pos
                durationState.longValue = if (dur > 0L) dur else 0L
                val format = runCatching { p.videoFormat }.getOrNull()
                if (format != null && format.width > 0 && format.height > 0) {
                    val rotated = format.rotationDegrees % 180 != 0
                    val dims = if (rotated) {
                        format.height to format.width
                    } else {
                        format.width to format.height
                    }
                    if (videoDimsState != dims) videoDimsState = dims
                }
            }
            // 播放中保持 150ms 高频刷新进度；暂停 / 切后台时降到 1 秒，减少无谓唤醒
            delay(if (playing) 150L else 1000L)
        }
    }

    // 所有类型（视频 / 图片 / Live 图）：滑到并停在这一页即视为已看过，不设播放秒数或停留时长门槛
    LaunchedEffect(activePath, activePage, scrolling, feedItems) {
        if (scrolling) return@LaunchedEffect
        val entry = feedItems.getOrNull(activePage) ?: return@LaunchedEffect
        vm.markWatched(entry.path)
    }

    // 收藏 / 移动文件后刷新列表：去掉已移走的文件，以及收藏筛选里已取消收藏的项
    LaunchedEffect(reconcileTick) {
        if (reconcileTick == 0) return@LaunchedEffect
        val snapshot = feedItems
        if (snapshot.isEmpty()) return@LaunchedEffect
        val alive = withContext(Dispatchers.IO) {
            snapshot.filter { it.file.isFile }.map { it.path }.toSet()
        }
        val kept = snapshot.filter { entry ->
            entry.path in alive && (filter != MediaFilter.FAVORITES || vm.isFavorite(entry))
        }
        if (kept.size == snapshot.size) return@LaunchedEffect
        if (kept.isEmpty()) {
            onClose()
        } else {
            feedItems = kept
        }
    }

    LaunchedEffect(feedItems.size) {
        if (feedItems.isNotEmpty() && pagerState.currentPage > feedItems.lastIndex) {
            pagerState.scrollToPage(feedItems.lastIndex)
        }
    }

    fun togglePlay() {
        val entry = activeEntry ?: return
        if (entry.type == MediaType.IMAGE) return
        val slot = activeSlot ?: return
        if (slot.errorTitle != null) return
        val p = slot.player
        if (runCatching { p.isPlaying }.getOrDefault(false)) {
            pausedPath = entry.path
            if (entry.type == MediaType.LIVE) liveManualArmed = null
            runCatching { p.pause() }
        } else {
            pausedPath = null
            if (entry.type == MediaType.LIVE) liveManualArmed = entry.path
            if (p.playbackState == Player.STATE_ENDED) {
                runCatching { p.seekTo(0L) }
                slot.ended = false
            }
            slot.wantActive = true
            slot.setBufferingActive(true)
            slot.applyAudioFocus(true)
            p.volume = 1f
            runCatching {
                p.playWhenReady = true
                p.play()
            }
        }
    }

    fun onScrubStart(): Boolean {
        val slot = activeSlot ?: return false
        val p = slot.player
        val wasPlaying = runCatching { p.isPlaying }.getOrDefault(false)
        if (wasPlaying) runCatching { p.pause() }
        return wasPlaying
    }

    fun onScrubEnd(ms: Long, wasPlaying: Boolean) {
        val slot = activeSlot ?: return
        val p = slot.player
        val path = activePath ?: return
        if (slot.boundPath != path) return
        runCatching { p.seekTo(ms) }
        positionState.longValue = ms
        if (wasPlaying && pausedPath != path && slot.errorTitle == null &&
            p.playbackState != Player.STATE_ENDED
        ) {
            slot.setBufferingActive(true)
            slot.applyAudioFocus(true)
            p.volume = 1f
            runCatching {
                p.playWhenReady = true
                p.play()
            }
        }
    }

    fun retryActive() {
        val slot = activeSlot
        pausedPath = null
        liveManualArmed = null
        if (slot != null) releaseSlot(slot, bindings)
        retryTick++
    }

    fun goNext() {
        scope.launch {
            val target = (settledPage + 1).coerceAtMost(feedItems.lastIndex)
            if (target != settledPage) pagerState.animateScrollToPage(target)
        }
    }

    // ---------- 视频左右滑动快进 / 倒退 ----------
    // 只对当前正在播放的视频页生效：向右滑（dx 为正）快进，向左滑（dx 为负）倒退；
    // 滑动距离按 dp 换算成跳转毫秒数（灵敏度档位 × 50ms/dp），松手才 seek 一次（复用进度条的拖动手势逻辑），
    // 拖动过程中用 SeekOsd 居中气泡显示“快进 / 倒退 多少秒 + 目标时间”。
    val density = LocalDensity.current.density
    val seekGestureEnabled = vm.settings.seekGestureEnabled
    val seekOsdState = remember { mutableStateOf<SeekOsd?>(null) }
    val seekTracker = remember { SeekDragTracker() }
    // 防止底部删除按钮被连续快速点击重复触发删除
    val deletingPaths = remember { mutableSetOf<String>() }

    fun beginSeekDrag() {
        if (!seekGestureEnabled) return
        val entry = activeEntry ?: return
        if (entry.type != MediaType.VIDEO) return
        val slot = activeSlot ?: return
        if (slot.boundPath != entry.path || slot.errorTitle != null) return
        val p = slot.player
        val dur = runCatching { p.duration }.getOrDefault(0L)
        if (dur <= 0L) return
        val start = runCatching { p.currentPosition }.getOrDefault(0L).coerceIn(0L, dur)
        // 拖动期间先暂停，松手后由 onScrubEnd 按原播放状态恢复
        val wasPlaying = onScrubStart()
        seekTracker.reset(entry.path, start, dur, wasPlaying)
        seekOsdState.value = SeekOsd(targetMs = start, startMs = start, durationMs = dur)
    }

    fun updateSeekDrag(dragPx: Float) {
        val session = seekTracker.session ?: return
        if (activePath != session.path) return
        seekTracker.dxPx += dragPx
        val msPerDp = vm.settings.seekSensitivity
            .coerceIn(SEEK_SENSITIVITY_MIN, SEEK_SENSITIVITY_MAX) * SEEK_MS_PER_DP_PER_LEVEL
        // 向右滑（dxPx 为正）对应正向跳转（快进），向左滑为倒退回溯
        val deltaMs = (seekTracker.dxPx / density * msPerDp).toLong()
        val target = (session.startMs + deltaMs).coerceIn(0L, session.durationMs)
        seekTracker.targetMs = target
        seekOsdState.value = SeekOsd(
            targetMs = target,
            startMs = session.startMs,
            durationMs = session.durationMs,
        )
    }

    fun finishSeekDrag(cancel: Boolean) {
        val session = seekTracker.session ?: return
        seekTracker.session = null
        seekOsdState.value = null
        // 取消时回到起始位置（若原先在播放会恢复播放），与进度条拖动结束后统一走 onScrubEnd
        val target = if (cancel) session.startMs else seekTracker.targetMs
        onScrubEnd(target, session.wasPlaying)
    }

    // ---------- 长按侧边 2 倍速快进 ----------
    // 仅对当前播放的视频生效：按住屏幕左 / 右侧边超过长按阈值后以 2 倍速播放，松手恢复 1 倍速；
    // 若长按前处于手动暂停，松手后按原状态暂停（停在快进到的位置）。
    val longPressFastForwardEnabled = vm.settings.longPressFastForwardEnabled
    var fastForwardPath by remember { mutableStateOf<String?>(null) }
    var fastForwardRestorePaused by remember { mutableStateOf(false) }

    fun startFastForward() {
        val entry = activeEntry ?: return
        if (entry.type != MediaType.VIDEO) return
        val slot = activeSlot ?: return
        if (slot.boundPath != entry.path || slot.errorTitle != null) return
        val p = slot.player
        val st = runCatching { p.playbackState }.getOrDefault(Player.STATE_IDLE)
        if (st == Player.STATE_IDLE || st == Player.STATE_ENDED) return
        val wasPaused = pausedPath == entry.path
        fastForwardPath = entry.path
        fastForwardRestorePaused = wasPaused
        if (wasPaused) {
            // 暂停状态下长按：先恢复播放，松手后再恢复暂停
            pausedPath = null
            slot.wantActive = true
            slot.setBufferingActive(true)
            slot.applyAudioFocus(true)
            p.volume = 1f
            runCatching {
                p.playWhenReady = true
                p.play()
            }
        }
        runCatching { p.setPlaybackSpeed(LONG_PRESS_FAST_FORWARD_SPEED) }
    }

    fun stopFastForward() {
        val path = fastForwardPath ?: return
        fastForwardPath = null
        val slot = bindings[path]
        runCatching { slot?.player?.setPlaybackSpeed(1f) }
        val restorePaused = fastForwardRestorePaused
        fastForwardRestorePaused = false
        if (restorePaused && activePath == path && pausedPath == null) {
            pausedPath = path
            if (activeEntry?.type == MediaType.LIVE) liveManualArmed = null
            runCatching {
                if (slot?.player?.isPlaying == true) slot.player.pause()
            }
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        // 媒体层铺满整屏（顶部/底部信息以半透明遮罩叠在上方）：
        // 画面按整屏居中，不会因底部有无进度条而上下偏移或切换时抖动
        VerticalPager(
            state = pagerState,
            userScrollEnabled = !zoomed,
            beyondViewportPageCount = 1,
            // 松手后滑过约 1/5 页即吸附到目标页，配合提前播放阈值，避免刚播又弹回
            flingBehavior = PagerDefaults.flingBehavior(
                state = pagerState,
                snapPositionalThreshold = PAGER_SNAP_THRESHOLD,
            ),
            key = { feedItems[it].path },
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val entry = feedItems.getOrNull(page) ?: return@VerticalPager
            FeedPage(
                entry = entry,
                slot = bindings[entry.path],
                isActive = page == activePage && !scrolling,
                seekGestureEnabled = seekGestureEnabled && entry.type == MediaType.VIDEO,
                longPressFastForwardEnabled = longPressFastForwardEnabled &&
                    entry.type == MediaType.VIDEO,
                onZoomChanged = { zoomed = it },
                onCenterTap = { chromeHidden = !chromeHidden },
                onTogglePlay = { togglePlay() },
                onFastForwardStart = { startFastForward() },
                onFastForwardEnd = { stopFastForward() },
                onSeekDragStart = { beginSeekDrag() },
                onSeekDrag = { dx -> updateSeekDrag(dx) },
                onSeekDragEnd = { finishSeekDrag(false) },
                onSeekDragCancel = { finishSeekDrag(true) },
            )
        }

        AnimatedVisibility(
            visible = !chromeHidden,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = slideInVertically(animationSpec = tween(200)) { -it } +
                fadeIn(animationSpec = tween(180)),
            exit = slideOutVertically(animationSpec = tween(180)) { -it } +
                fadeOut(animationSpec = tween(150)),
        ) {
            FeedTopBar(
                index = panelPage,
                total = feedItems.size,
                isLandscape = isLandscape,
                entry = activeEntry,
                vm = vm,
                onBack = onClose,
                onToggleOrientation = {
                    activity?.requestedOrientation = if (isLandscape) {
                        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    } else {
                        ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                    }
                },
                onMutated = { reconcileTick++ },
            )
        }

        // 仅在停稳且当前页就是活动页、且是视频/Live 时显示加载/错误提示：
        // 滑动过程中、切到图片时、以及图片本身上都不出现任何居中图标；全屏隐藏界面时也不显示
        AnimatedVisibility(
            visible = !chromeHidden && !scrolling && activePage == settledPage &&
                activeEntry != null && activeEntry?.type != MediaType.IMAGE,
            modifier = Modifier.align(Alignment.Center),
            enter = fadeIn(animationSpec = tween(150)),
            exit = fadeOut(animationSpec = tween(150)),
        ) {
            val centerEntry = activeEntry
            if (centerEntry != null && centerEntry.type != MediaType.IMAGE) {
                FeedCenterStatus(
                    entry = centerEntry,
                    slot = activeSlot,
                    hasNext = activePage < feedItems.lastIndex,
                    onRetry = { retryActive() },
                    onNext = { goNext() },
                )
            }
        }

        // 底部描述跟随 activePage：滑动到约 1/4 页时就和播放一起提前切换，并带上下滑动淡入淡出，
        // 不会等到整页停稳才姗姗来迟；全屏隐藏界面时整体滑出隐藏
        AnimatedVisibility(
            visible = !chromeHidden,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            enter = slideInVertically(animationSpec = tween(200)) { it } +
                fadeIn(animationSpec = tween(180)),
            exit = slideOutVertically(animationSpec = tween(180)) { it } +
                fadeOut(animationSpec = tween(150)),
        ) {
            AnimatedContent(
                targetState = panelPage,
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (slideInVertically(animationSpec = tween(190)) { h -> dir * h / 5 } +
                        fadeIn(animationSpec = tween(160)))
                        .togetherWith(
                            slideOutVertically(animationSpec = tween(150)) { h -> -dir * h / 5 } +
                                fadeOut(animationSpec = tween(120)),
                        )
                },
                contentAlignment = Alignment.BottomStart,
                label = "feedBottomPanel",
                modifier = Modifier.fillMaxWidth(),
            ) { page ->
                val entry = feedItems.getOrNull(page) ?: return@AnimatedContent
                FeedBottomPanel(
                    entry = entry,
                    vm = vm,
                    isActive = entry.path == activePath,
                    paused = pausedPath == entry.path,
                    positionState = positionState,
                    durationState = durationState,
                    playerDims = if (entry.path == activePath) videoDimsState else null,
                    onScrubStart = { onScrubStart() },
                    onScrubEnd = { ms, was -> onScrubEnd(ms, was) },
                    onDelete = {
                        // 同一个文件删除中忽略重复点击，避免二次删除报“删除失败”
                        if (deletingPaths.add(entry.path)) {
                            vm.deleteToTrash(listOf(entry)) {
                                deletingPaths.remove(entry.path)
                                reconcileTick++
                            }
                        }
                    },
                    onFavoriteChanged = {
                        // 普通“全部”列表里点收藏只是改标记，不需要对所有文件做一遍 IO 存在性检查；
                        // 只有收藏筛选（取消收藏要移除条目）或开启自动移动（文件路径会变）才需要刷新列表
                        if (filter == MediaFilter.FAVORITES || vm.settings.autoMoveFavorite) reconcileTick++
                    },
                )
            }
        }

        // 屏幕侧边小收藏按钮（默认位置参考抖音右侧“喜欢”按钮）：收藏状态与底部收藏按钮共用同一份数据
        val sideEntry = activeEntry
        if (vm.settings.sideFavoriteEnabled && sideEntry != null) {
            val favorite = vm.isFavorite(sideEntry)
            val onLeft = vm.settings.sideFavoriteOnLeft
            val yFraction = vm.settings.sideFavoriteY
                .coerceIn(SIDE_FAVORITE_Y_MIN, SIDE_FAVORITE_Y_MAX)
            val edge = 12.dp
            val buttonSize = 46.dp
            val x = if (onLeft) edge else (maxWidth - buttonSize - edge).coerceAtLeast(edge)
            // 避开顶部栏与底部信息栏
            val minY = 76.dp
            val maxY = (maxHeight - 156.dp).coerceAtLeast(minY)
            val y = (maxHeight * yFraction - buttonSize / 2f).coerceIn(minY, maxY)
            AnimatedVisibility(
                visible = !chromeHidden,
                modifier = Modifier.offset(x = x, y = y),
                enter = fadeIn(animationSpec = tween(180)),
                exit = fadeOut(animationSpec = tween(150)),
            ) {
                SideFavoriteButton(
                    favorite = favorite,
                    onClick = {
                        vm.toggleFavorite(sideEntry) {
                            if (filter == MediaFilter.FAVORITES || vm.settings.autoMoveFavorite) {
                                reconcileTick++
                            }
                        }
                    },
                    modifier = Modifier.size(buttonSize),
                )
            }
        }

        // 左右滑动快进 / 倒退时的居中预览气泡（只在拖动期间出现；全屏隐藏界面时拖动仍显示反馈）
        SeekOsdOverlay(
            state = seekOsdState,
            modifier = Modifier.align(Alignment.Center),
        )

        // 长按侧边 2 倍速快进的顶部提示（只在按住期间出现）
        if (fastForwardPath != null && fastForwardPath == activePath) {
            FastForwardOsd(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 72.dp),
            )
        }
    }
}

@Composable
private fun FeedPage(
    entry: MediaEntry,
    slot: FeedSlot?,
    isActive: Boolean,
    seekGestureEnabled: Boolean,
    longPressFastForwardEnabled: Boolean,
    onZoomChanged: (Boolean) -> Unit,
    onCenterTap: () -> Unit,
    onTogglePlay: () -> Unit,
    onFastForwardStart: () -> Unit,
    onFastForwardEnd: () -> Unit,
    onSeekDragStart: () -> Unit,
    onSeekDrag: (Float) -> Unit,
    onSeekDragEnd: () -> Unit,
    onSeekDragCancel: () -> Unit,
) {
    val context = LocalContext.current
    // 手势协程的 pointerInput 只按路径创建一次，回调必须经 rememberUpdatedState 读取最新值，
    // 否则翻页后仍会调用旧组合里的回调（操作到上一页或旧的 activity 状态）
    val currentCenterTap by rememberUpdatedState(onCenterTap)
    val currentTogglePlay by rememberUpdatedState(onTogglePlay)
    val currentFastForwardStart by rememberUpdatedState(onFastForwardStart)
    val currentFastForwardEnd by rememberUpdatedState(onFastForwardEnd)
    val currentSeekStart by rememberUpdatedState(onSeekDragStart)
    val currentSeekDrag by rememberUpdatedState(onSeekDrag)
    val currentSeekEnd by rememberUpdatedState(onSeekDragEnd)
    val currentSeekCancel by rememberUpdatedState(onSeekDragCancel)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        when (entry.type) {
            MediaType.IMAGE -> {
                ZoomableFeedImage(
                    file = entry.file,
                    isActive = isActive,
                    onZoomChanged = onZoomChanged,
                    onCenterTap = onCenterTap,
                )
            }

            MediaType.VIDEO, MediaType.LIVE -> {
                // 封面/首帧兜底：播放器首帧出来前不黑屏
                if (entry.type == MediaType.VIDEO) {
                    // 只复用已缓存的首帧，不在播放页现场解码视频（避免和 ExoPlayer 抢解码器/内存）
                    VideoThumb(
                        file = entry.file,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                        allowLoad = false,
                    )
                } else {
                    // Live 图：底层始终垫一张按屏幕 0.6 倍快速解码的小封面（避免解码超大原图/HDR/HEIF）。
                    // 预加载槽位静音预播时就把首帧渲染进 PlayerView（透明快门随之隐藏），正常看到的都是视频；
                    // 封面常驻、不随首帧状态增删，起播瞬间没有任何重组/布局变化。
                    val configuration = LocalConfiguration.current
                    val density = LocalDensity.current
                    val coverWidth = with(density) {
                        (configuration.screenWidthDp * 0.6f).dp.roundToPx()
                    }.coerceAtLeast(64)
                    val coverHeight = with(density) {
                        (configuration.screenHeightDp * 0.6f).dp.roundToPx()
                    }.coerceAtLeast(64)
                    val coverRequest = remember(
                        entry.path, entry.sizeBytes, entry.lastModified, coverWidth, coverHeight,
                    ) {
                        ImageRequest.Builder(context)
                            .data(entry.file)
                            .size(coverWidth, coverHeight)
                            .scale(Scale.FIT)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = coverRequest,
                        contentDescription = entry.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (slot != null) {
                    PlayerSurface(player = slot.player)
                }
                Box(
                    Modifier
                        .matchParentSize()
                        .pointerInput(entry.path, seekGestureEnabled, longPressFastForwardEnabled) {
                            val pointerScope = this
                            detectFeedGestures(
                                seekEnabled = seekGestureEnabled,
                                longPressEnabled = longPressFastForwardEnabled,
                                onTap = { pos ->
                                    val w = pointerScope.size.width.toFloat()
                                    val h = pointerScope.size.height.toFloat()
                                    if (isCenterTap(pos, w, h)) {
                                        currentCenterTap()
                                    } else {
                                        currentTogglePlay()
                                    }
                                },
                                onLongPressStart = { currentFastForwardStart() },
                                onLongPressEnd = { currentFastForwardEnd() },
                                onSeekStart = { currentSeekStart() },
                                onSeekDrag = { dx -> currentSeekDrag(dx) },
                                onSeekEnd = { currentSeekEnd() },
                                onSeekCancel = { currentSeekCancel() },
                            )
                        },
                )
            }
        }
    }
}

/** 点击位置是否落在屏幕正中间的全屏切换区域 */
private fun isCenterTap(pos: Offset, width: Float, height: Float): Boolean {
    if (width <= 0f || height <= 0f) return false
    val nx = pos.x / width
    val ny = pos.y / height
    return nx in CENTER_TAP_MIN_FRACTION..CENTER_TAP_MAX_FRACTION &&
        ny in CENTER_TAP_MIN_FRACTION..CENTER_TAP_MAX_FRACTION
}

/** 长按位置是否落在屏幕左 / 右侧边的快进区域 */
private fun isSideLongPressZone(x: Float, width: Float): Boolean {
    if (width <= 0f) return false
    return x <= width * SIDE_LONG_PRESS_FRACTION ||
        x >= width * (1f - SIDE_LONG_PRESS_FRACTION)
}

private const val DECISION_NONE = 0
private const val DECISION_TAP = 1
private const val DECISION_SEEK = 2
private const val DECISION_CANCEL = 3
private const val DECISION_LONG_PRESS = 4

private class FeedDecisionProbe(
    val downId: PointerId,
    val downPos: Offset,
    val seekEnabled: Boolean,
    val slop: Float,
) {
    var upPos: Offset = downPos
    var totalDx: Float = 0f
}

/**
 * 在判定出手势类型前不消费事件：纵向移动交还给 VerticalPager。
 * 返回 DECISION_TAP / DECISION_SEEK / DECISION_CANCEL 之一，判定为横向拖动时消费当前事件。
 */
private suspend fun AwaitPointerEventScope.awaitFeedDecision(probe: FeedDecisionProbe): Int {
    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == probe.downId } ?: return DECISION_CANCEL
        if (!change.pressed) {
            probe.upPos = change.position
            return DECISION_TAP
        }
        if (change.isConsumed) return DECISION_CANCEL
        val dx = change.position.x - probe.downPos.x
        val dy = change.position.y - probe.downPos.y
        val absX = kotlin.math.abs(dx)
        val absY = kotlin.math.abs(dy)
        if (absX > probe.slop && absX >= absY) {
            if (!probe.seekEnabled) return DECISION_CANCEL
            probe.totalDx = dx
            change.consume()
            return DECISION_SEEK
        }
        if (absY > probe.slop) return DECISION_CANCEL
    }
}

/**
 * 播放页统一手势：
 * - 点按：落在屏幕正中间时切换全屏（隐藏 / 显示界面元素），其余位置切换播放 / 暂停；
 * - 横向拖动（开启时）：向右快进、向左倒退，纵向与斜向交给 VerticalPager 翻页；
 * - 长按（开启时）：在屏幕左 / 右侧边按住超过系统长按时间即触发 2 倍速快进，松手结束。
 * 三种手势合在一个指针循环里判断，避免长按松开时被当成一次点按。
 */
private suspend fun PointerInputScope.detectFeedGestures(
    seekEnabled: Boolean,
    longPressEnabled: Boolean,
    onTap: (Offset) -> Unit,
    onLongPressStart: () -> Unit,
    onLongPressEnd: () -> Unit,
    onSeekStart: () -> Unit,
    onSeekDrag: (Float) -> Unit,
    onSeekEnd: () -> Unit,
    onSeekCancel: () -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (down.isConsumed) return@awaitEachGesture
        val downPos = down.position
        val viewWidth = size.width.toFloat()
        val canLongPress = longPressEnabled && isSideLongPressZone(downPos.x, viewWidth)
        val longPressTimeout = viewConfiguration.longPressTimeoutMillis
        val probe = FeedDecisionProbe(
            downId = down.id,
            downPos = downPos,
            seekEnabled = seekEnabled,
            slop = viewConfiguration.touchSlop,
        )

        val decision = if (canLongPress) {
            var result = DECISION_CANCEL
            val finished = withTimeoutOrNull(longPressTimeout) {
                result = awaitFeedDecision(probe)
                true
            }
            if (finished == null) DECISION_LONG_PRESS else result
        } else {
            awaitFeedDecision(probe)
        }

        when (decision) {
            DECISION_LONG_PRESS -> {
                var started = false
                try {
                    started = true
                    onLongPressStart()
                    // 长按生效后吞掉后续移动与抬手，避免触发翻页或点按
                    while (true) {
                        val event = awaitPointerEvent()
                        val anyPressed = event.changes.any { it.pressed }
                        event.changes.forEach { it.consume() }
                        if (!anyPressed) break
                    }
                } finally {
                    if (started) onLongPressEnd()
                }
            }

            DECISION_SEEK -> {
                var ended = false
                try {
                    onSeekStart()
                    onSeekDrag(probe.totalDx)
                    var lastX = downPos.x + probe.totalDx
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            change.consume()
                            ended = true
                            break
                        }
                        val x = change.position.x
                        val dragAmount = x - lastX
                        lastX = x
                        change.consume()
                        if (dragAmount != 0f) onSeekDrag(dragAmount)
                    }
                } finally {
                    if (ended) onSeekEnd() else onSeekCancel()
                }
            }

            DECISION_TAP -> {
                if (!down.isConsumed) onTap(probe.upPos)
            }

            else -> Unit
        }
    }
}

@Composable
private fun PlayerSurface(player: ExoPlayer) {
    AndroidView(
        factory = { ctx ->
            // 布局里配置了 texture_view + 透明快门：首帧渲染前透出底层封面，避免黑屏闪烁
            (LayoutInflater.from(ctx).inflate(R.layout.view_feed_player, null) as PlayerView)
                .apply { this.player = player }
        },
        update = { view ->
            if (view.player !== player) view.player = player
        },
        onRelease = { view ->
            // 页面滑出组合时立刻断开 PlayerView 与播放器的引用，不靠 GC 回收旧 TextureView
            view.player = null
        },
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun FeedTopBar(
    index: Int,
    total: Int,
    isLandscape: Boolean,
    entry: MediaEntry?,
    vm: MainViewModel,
    onBack: () -> Unit,
    onToggleOrientation: () -> Unit,
    onMutated: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val watched = entry?.let { vm.isWatched(it.path) } == true
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent),
                ),
            )
            .statusBarsPadding()
            .padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "返回",
                tint = Color.White,
            )
        }
        Text(
            text = "${index + 1} / $total",
            color = Color.White,
            style = MaterialTheme.typography.labelLarge,
        )
        Spacer(Modifier.weight(1f))
        // 已看 / 未看 移到屏幕上方，点按即可切换
        if (entry != null) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.28f))
                    .clickable { vm.toggleWatched(entry.path) }
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = if (watched) "已看" else "未看",
                    tint = if (watched) Color(0xFF8BE28B) else Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(19.dp),
                )
                Text(
                    text = if (watched) "已看" else "未看",
                    color = if (watched) Color(0xFF8BE28B) else Color.White,
                    fontSize = 12.sp,
                )
            }
            Spacer(Modifier.width(2.dp))
        }
        TextButton(
            onClick = onToggleOrientation,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        ) {
            Text(
                text = if (isLandscape) "竖屏" else "横屏",
                color = Color.White,
                fontSize = 12.sp,
            )
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = "更多",
                    tint = Color.White,
                )
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
            ) {
                val e = entry
                if (e != null) {
                    if (!vm.isInsideFavoritesDir(e.file)) {
                        DropdownMenuItem(
                            text = { Text("移动到收藏文件夹") },
                            onClick = {
                                menuOpen = false
                                vm.moveToFavoritesFolder(e) { onMutated() }
                            },
                        )
                    } else {
                        DropdownMenuItem(
                            text = { Text("移回隐藏文件夹") },
                            onClick = {
                                menuOpen = false
                                vm.moveBackFromFavorites(e) { onMutated() }
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "删除（移入回收站）",
                                color = MaterialTheme.colorScheme.error,
                            )
                        },
                        onClick = {
                            menuOpen = false
                            vm.deleteToTrash(listOf(e)) { onMutated() }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedCenterStatus(
    entry: MediaEntry,
    slot: FeedSlot?,
    hasNext: Boolean,
    onRetry: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (entry.type == MediaType.IMAGE) return
    val errorTitle = slot?.errorTitle
    if (errorTitle != null) {
        Column(
            modifier = modifier.padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = errorTitle,
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            val hint = slot.errorHint
            if (hint != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = hint,
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onRetry,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)),
                ) {
                    Text("重试", color = Color.White)
                }
                if (hasNext) {
                    Button(
                        onClick = onNext,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White.copy(alpha = 0.2f),
                            contentColor = Color.White,
                        ),
                    ) {
                        Text("下一项")
                    }
                }
            }
        }
        return
    }

    // 只保留加载/缓冲时的细小进度圈；暂停、播放都不显示任何三角形播放图标
    val waiting = slot == null || !slot.ready
    if (waiting) {
        CircularProgressIndicator(
            modifier = modifier.size(30.dp),
            color = Color.White.copy(alpha = 0.82f),
            strokeWidth = 2.dp,
        )
    }
}

@Composable
private fun FeedBottomPanel(
    entry: MediaEntry,
    vm: MainViewModel,
    isActive: Boolean,
    paused: Boolean,
    positionState: MutableLongState,
    durationState: MutableLongState,
    playerDims: Pair<Int, Int>?,
    onScrubStart: () -> Boolean,
    onScrubEnd: (Long, Boolean) -> Unit,
    onDelete: () -> Unit,
    onFavoriteChanged: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings = vm.settings
    val favorite = vm.isFavorite(entry)
    // 像素尺寸懒加载：
    // - 图片 / Live 图：先取内存缓存，没有再到 IO 线程只读文件头；
    // - 视频：直接用播放器已选中视频轨的尺寸（由外层传入），不再为视频开 MediaMetadataRetriever
    val dimensions by produceState<Pair<Int, Int>?>(
        MediaDimensions.cached(entry),
        entry.path,
        entry.sizeBytes,
        entry.lastModified,
    ) {
        if (value == null && entry.type != MediaType.VIDEO) {
            value = withContext(Dispatchers.IO) { MediaDimensions.resolve(entry) }
        }
    }
    val dims = if (entry.type == MediaType.VIDEO) {
        playerDims ?: MediaDimensions.cached(entry)
    } else {
        dimensions
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.58f),
                        Color.Black.copy(alpha = 0.86f),
                    ),
                ),
            )
            .navigationBarsPadding()
            .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
    ) {
        // 只有视频显示进度条；图片、Live 图不显示也不占位，文件名行始终贴在屏幕底部同一位置
        if (entry.type == MediaType.VIDEO) {
            SleekSeekBar(
                positionState = positionState,
                durationState = durationState,
                active = isActive,
                paused = paused,
                onScrubStart = onScrubStart,
                onScrubEnd = onScrubEnd,
            )
            Spacer(Modifier.height(2.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                FileNameText(
                    entry = entry,
                    nameColor = Color(settings.nameColorArgb.toInt()),
                    extColor = Color(settings.extColorArgb.toInt()),
                )
                Spacer(Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = typeLabel(entry.type),
                        color = Color.White.copy(alpha = 0.58f),
                        fontSize = 10.5.sp,
                        maxLines = 1,
                    )
                    MetaDot()
                    Text(
                        text = formatFileSize(entry.totalSizeBytes),
                        color = Color.White.copy(alpha = 0.80f),
                        fontSize = 10.5.sp,
                        maxLines = 1,
                    )
                    if (dims != null) {
                        MetaDot()
                        Text(
                            text = "${dims.first}×${dims.second}",
                            color = Color.White.copy(alpha = 0.80f),
                            fontSize = 10.5.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
            Spacer(Modifier.width(6.dp))
            // 删除按钮放在收藏按钮左侧（可在设置中关闭），点击把当前文件移入应用内回收站。
            // 两个按钮都用固定宽度并居中：收藏切换成“已收藏”时不会把删除按钮挤着左右移动。
            if (settings.feedDeleteButtonEnabled) {
                FeedAction(
                    icon = Icons.Filled.Delete,
                    label = "删除",
                    active = false,
                    activeColor = Color.White,
                    modifier = Modifier.width(48.dp),
                ) { onDelete() }
                Spacer(Modifier.width(12.dp))
            }
            // 收藏放在最右下角，图标和文字比之前略大一点（自动播放开关已移到主界面筛选栏右侧）
            FeedAction(
                icon = if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                label = if (favorite) "已收藏" else "收藏",
                active = favorite,
                activeColor = Color(0xFFFF8FB1),
                modifier = Modifier.width(64.dp),
                large = true,
            ) { vm.toggleFavorite(entry) { onFavoriteChanged() } }
        }
    }
}

@Composable
private fun MetaDot() {
    Text(
        text = "·",
        color = Color.White.copy(alpha = 0.38f),
        fontSize = 10.5.sp,
        maxLines = 1,
    )
}

/**
 * 底部细进度条：拖动过程中只更新画面不 seek，松手后才真正 seek 一次，
 * 避免每帧 seek 导致的解码卡顿；拖动时轨道加粗、出现光晕与放大滑块。
 * 用户点按暂停时，在进度条当前进度处显示一个圆形暂停小图标（两条竖线）。
 */
@Composable
private fun SleekSeekBar(
    positionState: MutableLongState,
    durationState: MutableLongState,
    active: Boolean,
    paused: Boolean,
    onScrubStart: () -> Boolean,
    onScrubEnd: (Long, Boolean) -> Unit,
) {
    // 只在进度条内部读取位置/时长，播放时每 150ms 的进度刷新不会重组整个底部面板；
    // 切换动画中还没接管播放的页按 00:00 / 00:00 显示，避免串用上一页的进度
    val positionMs = if (active) positionState.longValue else 0L
    val durationMs = if (active) durationState.longValue else 0L
    val duration = durationMs.coerceAtLeast(0L)
    var scrubMs by remember { mutableStateOf<Long?>(null) }
    var dragging by remember { mutableStateOf(false) }
    val shown = (scrubMs ?: positionMs).coerceIn(0L, if (duration > 0L) duration else Long.MAX_VALUE)
    val fraction = if (duration > 0L) {
        (shown.toDouble() / duration.toDouble()).toFloat().coerceIn(0f, 1f)
    } else {
        0f
    }
    val trackHeight by animateDpAsState(if (dragging) 5.dp else 3.dp, label = "seekTrack")
    val thumbRadius by animateDpAsState(if (dragging) 7.dp else 4.dp, label = "seekThumb")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = formatTime(shown),
            color = Color.White.copy(alpha = 0.86f),
            fontSize = 11.sp,
            style = TextStyle(fontFeatureSettings = "tnum"),
            modifier = Modifier.width(44.dp),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .pointerInput(duration, active) {
                    if (!active || duration <= 0L) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val width = size.width.toFloat()
                        if (width <= 0f) return@awaitEachGesture
                        fun msAt(x: Float): Long =
                            ((x.coerceIn(0f, width) / width) * duration).toLong().coerceIn(0L, duration)

                        val wasPlaying = onScrubStart()
                        dragging = true
                        var target = msAt(down.position.x)
                        scrubMs = target
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            target = msAt(change.position.x)
                            scrubMs = target
                            change.consume()
                            if (!change.pressed) break
                        }
                        dragging = false
                        scrubMs = null
                        onScrubEnd(target, wasPlaying)
                    }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val cy = size.height / 2f
                val stroke = trackHeight.toPx()
                val radius = CornerRadius(stroke / 2f, stroke / 2f)
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.22f),
                    topLeft = Offset(0f, cy - stroke / 2f),
                    size = Size(size.width, stroke),
                    cornerRadius = radius,
                )
                val activeWidth = size.width * fraction
                if (activeWidth > 0.5f) {
                    drawRoundRect(
                        color = Color.White.copy(alpha = if (paused && !dragging) 0.55f else 1f),
                        topLeft = Offset(0f, cy - stroke / 2f),
                        size = Size(activeWidth.coerceAtLeast(stroke), stroke),
                        cornerRadius = radius,
                    )
                }
                val tr = thumbRadius.toPx()
                val showPauseBadge = paused && !dragging
                val badgeRadius = 10.dp.toPx()
                val edge = if (showPauseBadge) badgeRadius else tr
                val cx = (size.width * fraction).coerceIn(edge, (size.width - edge).coerceAtLeast(edge))
                if (dragging) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.22f),
                        radius = tr * 2.1f,
                        center = Offset(cx, cy),
                    )
                }
                if (showPauseBadge) {
                    // 暂停标记：柔和光晕 + 白色圆底 + 深色双竖线
                    drawCircle(
                        color = Color.White.copy(alpha = 0.20f),
                        radius = badgeRadius * 1.55f,
                        center = Offset(cx, cy),
                    )
                    drawCircle(color = Color.White, radius = badgeRadius, center = Offset(cx, cy))
                    val barW = 2.5.dp.toPx()
                    val barH = 9.5.dp.toPx()
                    val gap = 3.dp.toPx()
                    val barRadius = CornerRadius(barW / 2f, barW / 2f)
                    val barColor = Color(0xFF15171C)
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(cx - gap / 2f - barW, cy - barH / 2f),
                        size = Size(barW, barH),
                        cornerRadius = barRadius,
                    )
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(cx + gap / 2f, cy - barH / 2f),
                        size = Size(barW, barH),
                        cornerRadius = barRadius,
                    )
                } else {
                    drawCircle(color = Color.White, radius = tr, center = Offset(cx, cy))
                }
            }
        }
        Text(
            text = formatTime(duration),
            color = Color.White.copy(alpha = 0.62f),
            fontSize = 11.sp,
            style = TextStyle(fontFeatureSettings = "tnum"),
            textAlign = TextAlign.End,
            modifier = Modifier.width(44.dp),
        )
    }
}

@Composable
private fun FileNameText(
    entry: MediaEntry,
    nameColor: Color,
    extColor: Color,
    modifier: Modifier = Modifier,
) {
    val base = entry.file.nameWithoutExtension
    val ext = entry.file.extension.let { if (it.isEmpty()) "" else ".$it" }
    val text = buildAnnotatedString {
        withStyle(SpanStyle(color = nameColor)) { append(base) }
        withStyle(SpanStyle(color = extColor)) { append(ext) }
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        // 字号比之前略小，单行能显示更多文件名字符
        fontSize = 13.5.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
private fun FeedAction(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeColor: Color,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(
                horizontal = if (large) 6.dp else 4.dp,
                vertical = if (large) 6.dp else 4.dp,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) activeColor else Color.White,
            modifier = Modifier.size(if (large) 27.dp else 22.dp),
        )
        Text(
            text = label,
            color = if (active) activeColor else Color.White.copy(alpha = 0.85f),
            fontSize = if (large) 11.5.sp else 10.sp,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun ZoomableFeedImage(
    file: File,
    isActive: Boolean,
    onZoomChanged: (Boolean) -> Unit,
    onCenterTap: () -> Unit,
) {
    val context = LocalContext.current
    val currentCenterTap by rememberUpdatedState(onCenterTap)
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    // 图片宽高比（宽/高），用于按图片实际 Fit 后的显示区域计算拖动边界；0 表示未知
    var aspect by remember(file.absolutePath) { mutableStateOf(0f) }

    LaunchedEffect(file.absolutePath) {
        if (aspect <= 0f) {
            aspect = withContext(Dispatchers.IO) {
                runCatching {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.absolutePath, opts)
                    if (opts.outWidth > 0 && opts.outHeight > 0) {
                        opts.outWidth.toFloat() / opts.outHeight.toFloat()
                    } else {
                        0f
                    }
                }.getOrDefault(0f)
            }
        }
    }

    LaunchedEffect(scale, isActive) {
        if (isActive) onZoomChanged(scale > 1.01f)
    }
    LaunchedEffect(isActive) {
        if (!isActive) {
            scale = 1f
            offset = Offset.Zero
        }
    }
    DisposableEffect(isActive) {
        onDispose { if (isActive) onZoomChanged(false) }
    }

    // 计算图片 Fit 后在容器中的实际宽高，再得到放大后可拖动的最大偏移
    fun maxOffset(containerW: Float, containerH: Float, s: Float): Pair<Float, Float> {
        val fittedW: Float
        val fittedH: Float
        if (aspect > 0f) {
            val containerAspect = containerW / containerH
            if (aspect >= containerAspect) {
                fittedW = containerW
                fittedH = containerW / aspect
            } else {
                fittedH = containerH
                fittedW = containerH * aspect
            }
        } else {
            fittedW = containerW
            fittedH = containerH
        }
        val maxX = ((fittedW * s - containerW) / 2f).coerceAtLeast(0f)
        val maxY = ((fittedH * s - containerH) / 2f).coerceAtLeast(0f)
        return maxX to maxY
    }

    // 记住图片请求：isActive 等状态变化引起重组时不会因为新建 ImageRequest 实例而重新发起加载
    val imageRequest = remember(file.absolutePath) {
        ImageRequest.Builder(context)
            .data(file)
            .size(2048)
            .build()
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .pointerInput(aspect) {
                detectTapGestures(
                    onDoubleTap = { tap ->
                        if (scale > 1.01f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            val target = 2.5f
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val next = (center - tap) * (target - 1f)
                            val (maxX, maxY) =
                                maxOffset(size.width.toFloat(), size.height.toFloat(), target)
                            scale = target
                            offset = Offset(
                                next.x.coerceIn(-maxX, maxX),
                                next.y.coerceIn(-maxY, maxY),
                            )
                        }
                    },
                    onTap = { tap ->
                        // 未放大时点击屏幕正中间切换全屏（隐藏 / 显示界面元素）；放大状态下忽略以免误触
                        if (scale <= 1.01f &&
                            isCenterTap(tap, size.width.toFloat(), size.height.toFloat())
                        ) {
                            currentCenterTap()
                        }
                    },
                )
            }
            .pointerInput(aspect) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        val zooming = pressedCount >= 2 || scale > 1.01f
                        if (zooming) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = false)
                            if (zoomChange != 1f || panChange != Offset.Zero) {
                                val oldScale = scale
                                val newScale = (oldScale * zoomChange).coerceIn(1f, 5f)
                                if (newScale <= 1.01f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    val factor = newScale / oldScale
                                    val center = Offset(size.width / 2f, size.height / 2f)
                                    val c = centroid - center
                                    var next = offset * factor + c * (1f - factor) + panChange
                                    val (maxX, maxY) =
                                        maxOffset(size.width.toFloat(), size.height.toFloat(), newScale)
                                    next = Offset(
                                        next.x.coerceIn(-maxX, maxX),
                                        next.y.coerceIn(-maxY, maxY),
                                    )
                                    scale = newScale
                                    offset = next
                                }
                            }
                            // 缩放或已放大时消费事件，避免父级 VerticalPager 抢走手势
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        AsyncImage(
            model = imageRequest,
            contentDescription = file.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
        )
    }
}

private fun typeLabel(type: MediaType): String = when (type) {
    MediaType.VIDEO -> "视频"
    MediaType.LIVE -> "Live 图"
    MediaType.IMAGE -> "图片"
}

private fun formatTime(ms: Long): String {
    val totalSec = ms.coerceAtLeast(0L) / 1000L
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

/** 侧边小收藏按钮：半透明圆形底 + 心形，已收藏时粉色实心并略微放大 */
@Composable
private fun SideFavoriteButton(
    favorite: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale by animateFloatAsState(
        targetValue = if (favorite) 1.08f else 1f,
        label = "sideFavoriteScale",
    )
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.36f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            contentDescription = if (favorite) "取消收藏" else "收藏",
            tint = if (favorite) Color(0xFFFF8FB1) else Color.White,
            modifier = Modifier.size(25.dp),
        )
    }
}

private class SeekSession(
    val path: String,
    val startMs: Long,
    val durationMs: Long,
    val wasPlaying: Boolean,
)

/** 一次左右滑动快进 / 倒退过程中的临时状态（不参与重组，由 SeekOsd 单独驱动界面刷新） */
private class SeekDragTracker {
    var session: SeekSession? = null
    var dxPx: Float = 0f
    var targetMs: Long = 0L

    fun reset(path: String, startMs: Long, durationMs: Long, wasPlaying: Boolean) {
        session = SeekSession(path, startMs, durationMs, wasPlaying)
        dxPx = 0f
        targetMs = startMs
    }
}

private data class SeekOsd(
    val targetMs: Long,
    val startMs: Long,
    val durationMs: Long,
)

/** 左右滑动快进 / 倒退时的居中预览：跳转时长、目标时间与目标位置进度条 */
@Composable
private fun SeekOsdOverlay(
    state: State<SeekOsd?>,
    modifier: Modifier = Modifier,
) {
    val osd = state.value ?: return
    val diff = osd.targetMs - osd.startMs
    val forward = diff >= 0
    val fraction = if (osd.durationMs > 0L) {
        (osd.targetMs.toDouble() / osd.durationMs.toDouble()).toFloat().coerceIn(0f, 1f)
    } else {
        0f
    }
    Surface(
        modifier = modifier,
        color = Color.Black.copy(alpha = 0.62f),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = (if (forward) "快进 +" else "倒退 -") + formatSeekDelta(kotlin.math.abs(diff)),
                color = Color.White,
                fontSize = 17.sp,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${formatTime(osd.targetMs)} / ${formatTime(osd.durationMs)}",
                color = Color.White.copy(alpha = 0.78f),
                fontSize = 12.sp,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .width(150.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.22f)),
            ) {
                if (fraction > 0.001f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .fillMaxHeight()
                            .background(Color.White),
                    )
                }
            }
        }
    }
}

/** 长按侧边 2 倍速快进时的顶部提示 */
@Composable
private fun FastForwardOsd(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = Color.Black.copy(alpha = 0.58f),
        shape = RoundedCornerShape(50),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "2×",
                color = Color.White,
                fontSize = 15.sp,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
            Text(
                text = "快进中",
                color = Color.White.copy(alpha = 0.88f),
                fontSize = 12.sp,
            )
        }
    }
}

private fun formatSeekDelta(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) + 500L) / 1000L
    val m = totalSec / 60L
    val s = totalSec % 60L
    return if (m > 0L) "${m} 分 ${s} 秒" else "${s} 秒"
}
