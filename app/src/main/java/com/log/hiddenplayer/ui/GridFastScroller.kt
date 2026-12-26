package com.log.hiddenplayer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 相册右侧快速滑动条（类似联系人列表的 fast scroller）：
 * - 网格最右侧一条细轨道 + 可拖动滑块，按住即可上下快速拖动；
 * - 拖动时滑块加粗发光，旁边浮出当前日期分组（按日期排序时）或序号提示；
 * - 只在列表超过一屏时显示；不拖动时不拦截网格其余区域的点击与滑动。
 * 拖动过程中用 gridState.scrollToItem 直接定位，松手即停在目标位置（不带惯性滚动）。
 */
@Composable
fun GridFastScroller(
    gridState: LazyGridState,
    itemCount: Int,
    labelForIndex: (Int) -> String,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val stripWidth = 24.dp
    val stripWidthPx = with(density) { stripWidth.toPx() }
    val trackPadPx = with(density) { 18.dp.toPx() }
    val thumbHeightPx = with(density) { 44.dp.toPx() }
    val bubbleHalfPx = with(density) { 17.dp.toPx() }
    val bubbleGapPx = with(density) { 10.dp.toPx() }

    var containerHeightPx by remember { mutableIntStateOf(0) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val currentLabel by rememberUpdatedState(labelForIndex)
    val scope = rememberCoroutineScope()

    val primary = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
    val bubbleContainer = MaterialTheme.colorScheme.surfaceContainerHighest
    val bubbleContent = MaterialTheme.colorScheme.onSurface

    // 列表是否超过一屏：visibleItemsInfo 只包含当前可见的条目
    val canScroll by remember(gridState, itemCount) {
        derivedStateOf {
            val info = gridState.layoutInfo
            val total = info.totalItemsCount
            if (total <= 0) return@derivedStateOf false
            val visible = info.visibleItemsInfo.size
            total > visible || gridState.firstVisibleItemIndex > 0 ||
                gridState.firstVisibleItemScrollOffset > 0
        }
    }
    // 按“最大可滚动到的首个可见条目下标”归一化，滑到底部时滑块能正好走完轨道
    val idleFraction by remember(gridState, itemCount) {
        derivedStateOf {
            val info = gridState.layoutInfo
            val maxFirst = (info.totalItemsCount - info.visibleItemsInfo.size).coerceAtLeast(0)
            if (maxFirst <= 0) 0f
            else (gridState.firstVisibleItemIndex.toFloat() / maxFirst).coerceIn(0f, 1f)
        }
    }

    LaunchedEffect(canScroll) {
        if (!canScroll) dragFraction = null
    }
    if (!canScroll) return

    val height = containerHeightPx.toFloat()
    val trackHeight = (height - trackPadPx * 2f).coerceAtLeast(1f)
    val thumbHeight = thumbHeightPx.coerceAtMost(trackHeight)
    val usable = (trackHeight - thumbHeight).coerceAtLeast(0f)

    Box(modifier.fillMaxSize().onSizeChanged { containerHeightPx = it.height }) {
        // 只占最右侧一条窄区域，负责接收拖动并绘制轨道 / 滑块
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(stripWidth)
                .pointerInput(gridState, itemCount) {
                    // 手势回调是受限挂起作用域，定位滚动交给外部的 composition scope 执行；
                    // 每次新的目标下标会取消上一次还没完成的 scrollToItem，避免拖动时任务堆积
                    var scrollJob: Job? = null
                    try {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val h = size.height.toFloat()
                            if (h <= 0f || gridState.layoutInfo.totalItemsCount <= 0) {
                                return@awaitEachGesture
                            }
                            val pad = trackPadPx
                            val thPx = thumbHeightPx
                            val track = (h - pad * 2f).coerceAtLeast(1f)
                            val travel = (track - thPx.coerceAtMost(track)).coerceAtLeast(1f)
                            // 手指位置对应滑块中心，映射到 0..1
                            fun fractionFor(y: Float): Float =
                                ((y - pad - thPx / 2f) / travel).coerceIn(0f, 1f)

                            fun targetIndex(fraction: Float): Int {
                                val info = gridState.layoutInfo
                                val maxFirst =
                                    (info.totalItemsCount - info.visibleItemsInfo.size).coerceAtLeast(0)
                                return (fraction * maxFirst).roundToInt().coerceIn(0, maxFirst)
                            }

                            var fraction = fractionFor(down.position.y)
                            down.consume()
                            dragFraction = fraction
                            var lastTarget = targetIndex(fraction)
                            scrollJob?.cancel()
                            scrollJob = scope.launch { gridState.scrollToItem(lastTarget) }
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                fraction = fractionFor(change.position.y)
                                dragFraction = fraction
                                change.consume()
                                if (!change.pressed) break
                                val target = targetIndex(fraction)
                                if (target != lastTarget) {
                                    lastTarget = target
                                    scrollJob?.cancel()
                                    scrollJob = scope.launch { gridState.scrollToItem(target) }
                                }
                            }
                            dragFraction = null
                        }
                    } finally {
                        // 手势被打断（例如列表被筛选 / 重组取消）时也要清掉拖动状态
                        scrollJob?.cancel()
                        dragFraction = null
                    }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val h = size.height.toFloat()
                val pad = trackPadPx
                val track = (h - pad * 2f).coerceAtLeast(1f)
                val fraction = (dragFraction ?: idleFraction).coerceIn(0f, 1f)
                val dragging = dragFraction != null
                val scrolling = dragging || gridState.isScrollInProgress
                val cx = size.width - 8.dp.toPx()
                val trackW = 2.5.dp.toPx()
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(cx - trackW / 2f, pad),
                    size = Size(trackW, track),
                    cornerRadius = CornerRadius(trackW / 2f, trackW / 2f),
                )
                val thPx = thumbHeightPx.coerceAtMost(track)
                val top = pad + (track - thPx).coerceAtLeast(0f) * fraction
                val thumbW = (if (scrolling) 5.5.dp else 4.dp).toPx()
                if (scrolling) {
                    val glowW = thumbW * 3.2f
                    drawRoundRect(
                        color = primary.copy(alpha = 0.20f),
                        topLeft = Offset(cx - glowW / 2f, top - 2.dp.toPx()),
                        size = Size(glowW, thPx + 4.dp.toPx()),
                        cornerRadius = CornerRadius(glowW / 2f, glowW / 2f),
                    )
                }
                drawRoundRect(
                    color = primary.copy(alpha = if (scrolling) 0.95f else 0.62f),
                    topLeft = Offset(cx - thumbW / 2f, top),
                    size = Size(thumbW, thPx),
                    cornerRadius = CornerRadius(thumbW / 2f, thumbW / 2f),
                )
            }
        }

        // 拖动中的浮动提示（日期分组标题 / 序号）
        val df = dragFraction
        if (df != null && containerHeightPx > 0) {
            val centerY = trackPadPx + thumbHeight / 2f + df.coerceIn(0f, 1f) * usable
            val info = gridState.layoutInfo
            val maxFirst = (info.totalItemsCount - info.visibleItemsInfo.size).coerceAtLeast(0)
            val target = (df * maxFirst).roundToInt().coerceIn(0, maxFirst)
            val label = currentLabel(target)
            if (label.isNotEmpty()) {
                Surface(
                    color = bubbleContainer,
                    contentColor = bubbleContent,
                    shape = RoundedCornerShape(10.dp),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset {
                            IntOffset(
                                x = -(stripWidthPx + bubbleGapPx).roundToInt(),
                                y = (centerY - bubbleHalfPx).roundToInt().coerceAtLeast(0),
                            )
                        },
                ) {
                    Text(
                        text = label,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}
