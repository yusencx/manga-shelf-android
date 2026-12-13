package com.yusencx.mangashelf.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ArrowForward
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.FitScreen
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.yusencx.mangashelf.data.ComicDetail
import com.yusencx.mangashelf.data.ComicPage
import com.yusencx.mangashelf.data.FitMode
import com.yusencx.mangashelf.data.PagedLayout
import com.yusencx.mangashelf.data.PreloadMode
import com.yusencx.mangashelf.data.ReadingDirection
import com.yusencx.mangashelf.data.ReadingMode
import com.yusencx.mangashelf.data.ReadingProgress
import com.yusencx.mangashelf.data.Settings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private const val ZOOM_MIN = 0.25f
private const val ZOOM_MAX = 2f
// 滚动模式下未加载页面的占位宽高比（宽/高），让列表先按固定高度布局，避免高度为 0 时整章同时加载
private const val SCROLL_PLACEHOLDER_ASPECT = 0.7f

@Composable
fun ReaderScreen(
    detail: ComicDetail,
    settings: Settings,
    initialProgress: ReadingProgress?,
    hasNext: Boolean,
    hasPrevious: Boolean,
    nextComicCoverUri: String?,
    previousComicLastPageUri: String?,
    nextLoading: Boolean,
    onClose: (ReadingProgress) -> Unit,
    onProgress: (String, ReadingProgress) -> Unit,
    onZoomChange: (Float, Float) -> Unit,
    onSettingsChange: (Settings) -> Unit,
    onNext: (ReadingProgress) -> Unit,
    onPrevious: (ReadingProgress) -> Unit,
    onPreviousAtEnd: (ReadingProgress) -> Unit
) {
    val pages = detail.pages
    val total = pages.size
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val savedPage = (initialProgress?.page ?: 0).coerceIn(0, (total - 1).coerceAtLeast(0))
    var mode by remember { mutableStateOf(settings.defaultMode) }
    var direction by remember { mutableStateOf(settings.direction) }
    var fitMode by remember { mutableStateOf(settings.fitMode) }
    var page by remember { mutableStateOf(savedPage) }
    var scrollRatio by remember {
        mutableStateOf(initialProgress?.ratio ?: 0f)
    }
    var pagedZoom by remember { mutableStateOf(settings.pagedZoom.coerceIn(ZOOM_MIN, ZOOM_MAX)) }
    var scrollZoom by remember { mutableStateOf(settings.scrollZoom.coerceIn(ZOOM_MIN, ZOOM_MAX)) }
    var uiVisible by remember { mutableStateOf(true) }
    var immersive by remember { mutableStateOf(true) }

    val zoom = if (mode == ReadingMode.PAGED) pagedZoom else scrollZoom
    val readerProgress = if (mode == ReadingMode.PAGED) {
        if (total > 1) page.toFloat() / (total - 1) else 0f
    } else {
        scrollRatio
    }
    val latestZoom = rememberUpdatedState(zoom)
    val pagerState = rememberPagerState(initialPage = savedPage, pageCount = { total })
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = savedPage)
    // 记录已解码页面的宽高比，滚动列表用它做占位高度，避免图片加载前高度为 0 导致整章同时进入组合
    val pageAspects = remember { HashMap<String, Float>() }
    // 拖拽下一本时的内容位移与预览显示
    var pullOffset by remember { mutableStateOf(Offset.Zero) }
    var pullActive by remember { mutableStateOf(false) }
    var pullTarget by remember { mutableStateOf(0) }
    var pullAxis by remember { mutableStateOf(1) }
    var pullSettle by remember { mutableStateOf<Job?>(null) }
    var readerSize by remember { mutableStateOf(Size.Zero) }

    val latestPaged by rememberUpdatedState(pagedZoom)
    val latestScroll by rememberUpdatedState(scrollZoom)

    fun currentProgress(): ReadingProgress {
        val ratio = if (mode == ReadingMode.PAGED) {
            if (total > 1) page.toFloat() / (total - 1) else 0f
        } else {
            scrollRatio
        }
        return ReadingProgress(
            page = page.coerceIn(0, (total - 1).coerceAtLeast(0)),
            total = total,
            ratio = ratio.coerceIn(0f, 1f),
            updatedAt = System.currentTimeMillis()
        )
    }

    fun close() {
        onZoomChange(latestPaged, latestScroll)
        onClose(currentProgress())
    }

    fun setZoom(value: Float) {
        val next = value.coerceIn(ZOOM_MIN, ZOOM_MAX)
        if (mode == ReadingMode.PAGED) pagedZoom = next else scrollZoom = next
    }

    BackHandler { close() }

    // 沉浸模式
    LaunchedEffect(immersive) {
        val activity = context as? Activity ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (immersive) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            val activity = context as? Activity
            if (activity != null) {
                val controller = WindowCompat.getInsetsController(
                    activity.window,
                    activity.window.decorView
                )
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // chrome 自动隐藏
    LaunchedEffect(uiVisible, page, mode, zoom) {
        if (!uiVisible) return@LaunchedEffect
        delay(2800)
        uiVisible = false
    }

    // 翻页状态同步（只在左右翻页模式生效，避免滚动模式被不可见的 Pager 改页）
    LaunchedEffect(pagerState, mode) {
        if (mode != ReadingMode.PAGED) return@LaunchedEffect
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect {
                page = it
            }
    }

    // 滚动位置与当前页同步
    LaunchedEffect(mode, total) {
        if (mode == ReadingMode.PAGED) return@LaunchedEffect
        val target = page.coerceIn(0, (total - 1).coerceAtLeast(0))
        if (scrollRatio >= 0.999f && total > 0) {
            // 从尾页进入时滚到列表真正的末尾，最后一页比屏幕高也能看到底部
            listState.scrollToItem(total - 1, Int.MAX_VALUE)
        } else {
            listState.scrollToItem(target)
        }
        snapshotFlow {
            val info = listState.layoutInfo
            val visible = info.visibleItemsInfo
            val first = visible.firstOrNull()
            if (first == null || info.totalItemsCount == 0) {
                Triple(0, 0f, false)
            } else {
                val last = visible.last()
                val endVisible = last.index >= total - 1 &&
                    last.offset + last.size <= info.viewportEndOffset + 1
                val scrolled = first.index > 0 || listState.firstVisibleItemScrollOffset > 0
                if (endVisible && scrolled) {
                    Triple((total - 1).coerceAtLeast(0), 0f, true)
                } else {
                    val fraction = if (first.size > 0) {
                        (-first.offset.toFloat() / first.size).coerceIn(0f, 1f)
                    } else 0f
                    Triple(first.index, fraction, false)
                }
            }
        }
            .distinctUntilChanged()
            .collect { (index, fraction, atEnd) ->
                page = index.coerceIn(0, (total - 1).coerceAtLeast(0))
                scrollRatio = when {
                    atEnd -> 1f
                    total > 1 -> ((index + fraction) / (total - 1)).coerceIn(0f, 1f)
                    else -> 0f
                }
            }
    }

    // 进度保存
    val currentPage by rememberUpdatedState(page)
    val currentMode by rememberUpdatedState(mode)
    LaunchedEffect(page, scrollRatio, mode, total) {
        delay(700)
        val ratio = if (currentMode == ReadingMode.PAGED) {
            if (total > 1) currentPage.toFloat() / (total - 1) else 0f
        } else {
            scrollRatio
        }
        onProgress(
            detail.summary.folderUri,
            ReadingProgress(
                page = currentPage,
                total = total,
                ratio = ratio.coerceIn(0f, 1f),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    // 缩放持久化（全局按模式）
    LaunchedEffect(pagedZoom, scrollZoom) {
        delay(300)
        onZoomChange(pagedZoom, scrollZoom)
    }

    // 接近章节末尾/开头时预加载相邻漫画的首图/尾页，拖拽时能立即看到预览
    val nearEnd = total > 0 && page >= total - 3
    val nearStart = page <= 2
    LaunchedEffect(nextComicCoverUri, nearEnd) {
        val uri = nextComicCoverUri
        if (!nearEnd || uri.isNullOrBlank()) return@LaunchedEffect
        val loader = SingletonImageLoader.get(context)
        runCatching {
            loader.execute(
                ImageRequest.Builder(context)
                    .data(uri)
                    .size(2048, 4096)
                    .build()
            )
        }
    }
    LaunchedEffect(previousComicLastPageUri, nearStart) {
        val uri = previousComicLastPageUri
        if (!nearStart || uri.isNullOrBlank()) return@LaunchedEffect
        val loader = SingletonImageLoader.get(context)
        runCatching {
            loader.execute(
                ImageRequest.Builder(context)
                    .data(uri)
                    .size(2048, 4096)
                    .build()
            )
        }
    }

    // 预加载：当前页前后 2 张最优先，然后按顺序加载后面的页，最后按倒序加载前面的页。
    // 串行执行，避免并发导致后面的图片先加载、当前区域反而空白。
    LaunchedEffect(mode, total, settings.preloadMode, settings.preloadCount, settings.memoryBudgetMB) {
        if (total == 0) return@LaunchedEffect
        val count = when (settings.preloadMode) {
            PreloadMode.ALL -> total
            PreloadMode.COUNT -> settings.preloadCount.coerceIn(1, 64)
            PreloadMode.AUTO -> {
                val average = if (total > 0) detail.summary.totalBytes / total else 512 * 1024
                val estimated = average * 32 / 10
                val budget = settings.memoryBudgetMB.toLong() * 1024 * 1024
                val byBudget = (budget / estimated.coerceAtLeast(24L * 1024 * 1024))
                    .toInt()
                byBudget.coerceIn(4, 8)
            }
        }
        val near = if (mode == ReadingMode.SCROLL) 2 else 1
        val limit = if (settings.preloadMode == PreloadMode.ALL) total else count

        fun buildQueue(target: Int): List<Int> {
            val ordered = LinkedHashSet<Int>()
            for (offset in 0..near) {
                if (offset > 0) {
                    val previous = target - offset
                    if (previous >= 0) ordered += previous
                }
                val next = target + offset
                if (next < total) ordered += next
            }
            for (offset in near + 1..limit) {
                val next = target + offset
                if (next < total) ordered += next
            }
            for (offset in near + 1..limit) {
                val previous = target - offset
                if (previous >= 0) ordered += previous
            }
            return ordered.toList()
        }

        val loader = SingletonImageLoader.get(context)
        delay(100)
        while (isActive) {
            val target = currentPage
            var targetMoved = false
            for (index in buildQueue(target)) {
                if (!isActive) return@LaunchedEffect
                if (currentPage != target) {
                    targetMoved = true
                    break
                }
                val item = pages.getOrNull(index) ?: continue
                val request = ImageRequest.Builder(context)
                    .data(item.uri)
                    .size(2048, 4096)
                    .build()
                try {
                    val result = loader.execute(request)
                    if (result is SuccessResult && result.image.height > 0) {
                        pageAspects[item.uri] =
                            result.image.width.toFloat() / result.image.height
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Throwable) {
                    // 单页失败不影响后续页面
                }
            }
            if (!targetMoved && currentPage == target) {
                snapshotFlow { currentPage }.first { it != target }
            }
        }
    }

    fun seekToPage(target: Int, animate: Boolean = false) {
        val next = target.coerceIn(0, (total - 1).coerceAtLeast(0))
        page = next
        if (mode == ReadingMode.PAGED) {
            scope.launch {
                if (animate) pagerState.animateScrollToPage(next)
                else pagerState.scrollToPage(next)
            }
        } else {
            scope.launch { listState.scrollToItem(next) }
        }
    }

    fun navigate(delta: Int) {
        if (mode == ReadingMode.PAGED) {
            seekToPage(page + delta, animate = true)
        } else {
            scope.launch {
                val next = (page + delta).coerceIn(0, (total - 1).coerceAtLeast(0))
                listState.scrollToItem(next)
            }
        }
    }

    fun handleContentTap(xRatio: Float, yRatio: Float) {
        if (yRatio <= 0.12f || yRatio >= 0.84f) {
            uiVisible = true
            return
        }
        if (mode == ReadingMode.PAGED && zoom <= 1.01f) {
            val forward = if (direction == ReadingDirection.LTR) 1 else -1
            when {
                xRatio < 0.10f || xRatio > 0.90f -> Unit
                xRatio < 0.30f -> navigate(-forward)
                xRatio > 0.70f -> navigate(forward)
                else -> uiVisible = !uiVisible
            }
        } else {
            uiVisible = !uiVisible
        }
    }

    val gradientAlpha = 0.72f * settings.chromeGradientOpacity

    // 滚动模式按真实滚动边界判断首尾，最后一页比屏幕高时也能触发拖拽
    val canPullNext = hasNext && if (mode == ReadingMode.PAGED) {
        page >= total - 1
    } else {
        !listState.canScrollForward
    }
    val canPullPrevious = hasPrevious && if (mode == ReadingMode.PAGED) {
        page <= 0
    } else {
        !listState.canScrollBackward
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(mode) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var pinching = false
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pressed = event.changes.count { it.pressed }
                        if (pressed >= 2) {
                            pinching = true
                            val zoomChange = event.calculateZoom()
                            if (zoomChange.isFinite() && zoomChange != 1f) {
                                setZoom(latestZoom.value * zoomChange)
                            }
                            event.changes.forEach { it.consume() }
                        } else if (pinching) {
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        if (pullActive) {
            AdjacentComicPreview(
                imageUri = if (pullTarget > 0) nextComicCoverUri else previousComicLastPageUri,
                label = if (pullTarget > 0) "下一本" else "上一本",
                axis = pullAxis,
                target = pullTarget,
                direction = direction,
                pull = pullOffset,
                size = readerSize
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged {
                    readerSize = Size(it.width.toFloat(), it.height.toFloat())
                }
                .graphicsLayer {
                    translationX = pullOffset.x
                    translationY = pullOffset.y
                }
                .background(Color.Black)
                .pointerInput(
                    mode,
                    direction,
                    total,
                    canPullNext,
                    canPullPrevious,
                    nextLoading,
                    pagedZoom,
                    scrollZoom,
                    readerSize
                ) {
                    if (nextLoading || readerSize == Size.Zero || total == 0) {
                        return@pointerInput
                    }
                    val atEnd = canPullNext
                    val atStart = canPullPrevious
                    if (!atEnd && !atStart) return@pointerInput
                    if (mode == ReadingMode.PAGED && pagedZoom > 1.01f) {
                        return@pointerInput
                    }
                    val slop = viewConfiguration.touchSlop
                    val triggerSpeed = 1000.dp.toPx()

                    fun settle(target: Offset, done: () -> Unit) {
                        pullSettle?.cancel()
                        pullSettle = scope.launch {
                            animate(
                                initialValue = pullOffset,
                                targetValue = target,
                                typeConverter = Offset.VectorConverter,
                                animationSpec = tween(240)
                            ) { value, _ ->
                                pullOffset = value
                            }
                            done()
                        }
                    }

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (pullSettle?.isActive == true) {
                            pullSettle?.cancel()
                            pullOffset = Offset.Zero
                            pullActive = false
                        }
                        val tracker = VelocityTracker()
                        tracker.addPosition(down.uptimeMillis, down.position)
                        var axis = 0
                        var target = 0
                        var pulling = false
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            tracker.addPosition(change.uptimeMillis, change.position)
                            val dx = change.position.x - down.position.x
                            val dy = change.position.y - down.position.y
                            if (!pulling) {
                                if (abs(dx) <= slop && abs(dy) <= slop) {
                                    continue
                                }
                                val horizontal = abs(dx) > abs(dy)
                                val nextDirection = when {
                                    mode == ReadingMode.PAGED && !horizontal -> 0
                                    mode == ReadingMode.PAGED -> {
                                        if (direction == ReadingDirection.LTR) {
                                            if (dx < 0) 1 else -1
                                        } else {
                                            if (dx > 0) 1 else -1
                                        }
                                    }
                                    horizontal -> {
                                        if (scrollZoom > 1.01f) {
                                            0
                                        } else if (direction == ReadingDirection.LTR) {
                                            if (dx < 0) 1 else -1
                                        } else {
                                            if (dx > 0) 1 else -1
                                        }
                                    }
                                    else -> if (dy < 0) 1 else -1
                                }
                                if (nextDirection == 0) break
                                val allowed = if (nextDirection > 0) atEnd else atStart
                                if (!allowed) break
                                axis = if (horizontal) 1 else 2
                                target = nextDirection
                                pulling = true
                                pullTarget = target
                                pullAxis = axis
                                pullActive = true
                            }
                            if (pulling) {
                                change.consume()
                                val maxExtent = if (axis == 1) {
                                    readerSize.width
                                } else {
                                    readerSize.height
                                }
                                val raw = if (axis == 1) dx else dy
                                val pullSign = if (axis == 1) {
                                    when {
                                        target > 0 && direction == ReadingDirection.LTR -> -1f
                                        target > 0 -> 1f
                                        direction == ReadingDirection.LTR -> 1f
                                        else -> -1f
                                    }
                                } else {
                                    if (target > 0) -1f else 1f
                                }
                                val clamped = if (pullSign > 0f) {
                                    raw.coerceIn(0f, maxExtent)
                                } else {
                                    raw.coerceIn(-maxExtent, 0f)
                                }
                                pullOffset = if (axis == 1) {
                                    Offset(clamped, 0f)
                                } else {
                                    Offset(0f, clamped)
                                }
                            }
                        } while (event.changes.any { it.pressed })
                        if (!pulling) return@awaitEachGesture
                        val velocity = tracker.calculateVelocity()
                        val current = pullOffset
                        val maxExtent = if (axis == 1) {
                            readerSize.width
                        } else {
                            readerSize.height
                        }
                        val shown = if (axis == 1) abs(current.x) else abs(current.y)
                        val progress = if (maxExtent > 0f) shown / maxExtent else 0f
                        val pullSign = if (axis == 1) {
                            if (current.x < 0f) -1f else if (current.x > 0f) 1f else 0f
                        } else {
                            if (current.y < 0f) -1f else if (current.y > 0f) 1f else 0f
                        }
                        val velocityAlong = if (axis == 1) {
                            velocity.x * pullSign
                        } else {
                            velocity.y * pullSign
                        }
                        if (progress > 0.22f || velocityAlong > triggerSpeed) {
                            val full = if (axis == 1) {
                                Offset(maxExtent * pullSign, 0f)
                            } else {
                                Offset(0f, maxExtent * pullSign)
                            }
                            settle(full) {
                                if (target > 0) {
                                    onNext(currentProgress())
                                } else {
                                    onPreviousAtEnd(currentProgress())
                                }
                                scope.launch {
                                    delay(700)
                                    if (pullOffset != Offset.Zero) {
                                        animate(
                                            initialValue = pullOffset,
                                            targetValue = Offset.Zero,
                                            typeConverter = Offset.VectorConverter,
                                            animationSpec = tween(200)
                                        ) { value, _ ->
                                            pullOffset = value
                                        }
                                        pullActive = false
                                    }
                                }
                            }
                        } else {
                            settle(Offset.Zero) { pullActive = false }
                        }
                    }
                }
        ) {
            if (mode == ReadingMode.PAGED) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    reverseLayout = direction == ReadingDirection.RTL,
                    userScrollEnabled = zoom <= 1.01f,
                    contentPadding = if (settings.pagedLayout == PagedLayout.ADJACENT) {
                        androidx.compose.foundation.layout.PaddingValues(horizontal = 34.dp)
                    } else {
                        androidx.compose.foundation.layout.PaddingValues(0.dp)
                    },
                    pageSpacing = if (settings.pagedLayout == PagedLayout.ADJACENT) 8.dp else 0.dp,
                    beyondViewportPageCount = 1
                ) { index ->
                    val item = pages.getOrNull(index)
                    if (item != null) {
                        PagedPage(
                            page = item,
                            fitMode = fitMode,
                            zoom = zoom,
                            onTap = { x, y -> handleContentTap(x, y) }
                        )
                    }
                }
            } else {
                ScrollReader(
                    pages = pages,
                    state = listState,
                    zoom = scrollZoom,
                    aspects = pageAspects,
                    flingSpeed = settings.scrollFlingSpeed,
                    onTap = { x, y -> handleContentTap(x, y) }
                )
            }
        }

        // 顶部渐变与控制栏
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(120.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = gradientAlpha), Color.Transparent)
                    )
                )
        )
        AnimatedVisibility(
            visible = uiVisible,
            enter = fadeIn() + slideInVertically { -it / 3 },
            exit = fadeOut() + slideOutVertically { -it / 3 },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { close() }, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.Outlined.ArrowBack,
                        contentDescription = "返回书架",
                        tint = Color.White
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = detail.summary.title,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${page + 1} / $total",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 11.sp
                    )
                }
                ReaderIconButton(
                    selected = mode == ReadingMode.PAGED,
                    onClick = {
                        if (mode != ReadingMode.PAGED) {
                            mode = ReadingMode.PAGED
                            uiVisible = true
                            onSettingsChange(
                                settings.copy(
                                    defaultMode = ReadingMode.PAGED,
                                    direction = direction,
                                    fitMode = fitMode
                                )
                            )
                            scope.launch { pagerState.scrollToPage(page) }
                        }
                    }
                ) {
                    Icon(
                        Icons.Outlined.SwapHoriz,
                        contentDescription = "左右翻页",
                        tint = Color.White
                    )
                }
                ReaderIconButton(
                    selected = mode == ReadingMode.SCROLL,
                    onClick = {
                        if (mode != ReadingMode.SCROLL) {
                            mode = ReadingMode.SCROLL
                            uiVisible = true
                            onSettingsChange(
                                settings.copy(
                                    defaultMode = ReadingMode.SCROLL,
                                    direction = direction,
                                    fitMode = fitMode
                                )
                            )
                        }
                    }
                ) {
                    Icon(
                        Icons.Outlined.SwapVert,
                        contentDescription = "上下滚动",
                        tint = Color.White
                    )
                }
                if (mode == ReadingMode.PAGED) {
                    ReaderIconButton(onClick = {
                        val nextDirection = if (direction == ReadingDirection.LTR) {
                            ReadingDirection.RTL
                        } else {
                            ReadingDirection.LTR
                        }
                        direction = nextDirection
                        uiVisible = true
                        onSettingsChange(
                            settings.copy(
                                defaultMode = mode,
                                direction = nextDirection,
                                fitMode = fitMode
                            )
                        )
                    }) {
                        Icon(
                            if (direction == ReadingDirection.LTR) {
                                Icons.Outlined.ArrowForward
                            } else {
                                Icons.Outlined.ArrowBack
                            },
                            contentDescription = "切换阅读方向",
                            tint = Color.White
                        )
                    }
                    ReaderIconButton(onClick = {
                        val nextFitMode = when (fitMode) {
                            FitMode.CONTAIN -> FitMode.WIDTH
                            FitMode.WIDTH -> FitMode.HEIGHT
                            FitMode.HEIGHT -> FitMode.CONTAIN
                        }
                        fitMode = nextFitMode
                        uiVisible = true
                        onSettingsChange(
                            settings.copy(
                                defaultMode = mode,
                                direction = direction,
                                fitMode = nextFitMode
                            )
                        )
                    }) {
                        Icon(
                            Icons.Outlined.FitScreen,
                            contentDescription = "切换页面适应",
                            tint = Color.White
                        )
                    }
                }
                ReaderIconButton(onClick = { immersive = !immersive }) {
                    Icon(
                        if (immersive) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                        contentDescription = "切换沉浸模式",
                        tint = Color.White
                    )
                }
                ReaderIconButton(
                    enabled = hasNext && !nextLoading,
                    onClick = {
                        if (hasNext && !nextLoading) onNext(currentProgress())
                    }
                ) {
                    Icon(
                        Icons.Outlined.ChevronRight,
                        contentDescription = "下一本漫画",
                        tint = Color.White
                    )
                }
            }
        }

        // 底部渐变与滚动栏
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(150.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = gradientAlpha)
                        )
                    )
                )
        )
        AnimatedVisibility(
            visible = uiVisible,
            enter = fadeIn() + slideInVertically { it / 3 },
            exit = fadeOut() + slideOutVertically { it / 3 },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 40.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (hasPrevious && !nextLoading) onPrevious(currentProgress())
                        },
                        enabled = hasPrevious && !nextLoading,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Outlined.ChevronLeft,
                            contentDescription = "上一本漫画",
                            tint = Color.White.copy(
                                alpha = if (hasPrevious && !nextLoading) 0.9f else 0.3f
                            )
                        )
                    }
                    Text(
                        text = "${page + 1} / $total",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 12.sp,
                        modifier = Modifier.width(58.dp)
                    )
                    ReaderScrollBar(
                        value = readerProgress,
                        onChange = { ratio ->
                            val target = (ratio * (total - 1).coerceAtLeast(1)).roundToInt()
                            seekToPage(target)
                        },
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            if (hasNext && !nextLoading) onNext(currentProgress())
                        },
                        enabled = hasNext && !nextLoading,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Outlined.ChevronRight,
                            contentDescription = "下一本漫画",
                            tint = Color.White.copy(
                                alpha = if (hasNext && !nextLoading) 0.9f else 0.3f
                            )
                        )
                    }
                }
            }
        }

    }
}

@Composable
private fun PagedPage(
    page: ComicPage,
    fitMode: FitMode,
    zoom: Float,
    onTap: (Float, Float) -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var pan by remember(page.uri) { mutableStateOf(Offset.Zero) }
    val latestOnTap by rememberUpdatedState(onTap)

    LaunchedEffect(zoom) {
        if (zoom <= 1.01f) pan = Offset.Zero
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
    ) {
        val viewportWidth = maxWidth
        val viewportHeight = maxHeight

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(zoom, viewportWidth, viewportHeight) {
                    if (zoom <= 1.01f) return@pointerInput
                    detectDragGestures { change, drag ->
                        val maxX = with(density) {
                            (viewportWidth.toPx() * (zoom - 1f) / 2f).coerceAtLeast(0f)
                        }
                        val maxY = with(density) {
                            (viewportHeight.toPx() * (zoom - 1f) / 2f).coerceAtLeast(0f)
                        }
                        pan = Offset(
                            (pan.x + drag.x).coerceIn(-maxX, maxX),
                            (pan.y + drag.y).coerceIn(-maxY, maxY)
                        )
                        change.consume()
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val width = size.width.coerceAtLeast(1)
                        val height = size.height.coerceAtLeast(1)
                        latestOnTap(offset.x / width, offset.y / height)
                    }
                }
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(page.uri)
                    .size(2048, 4096)
                    .build(),
                contentDescription = page.name,
                contentScale = when (fitMode) {
                    FitMode.CONTAIN -> ContentScale.Fit
                    FitMode.WIDTH -> ContentScale.FillWidth
                    FitMode.HEIGHT -> ContentScale.FillHeight
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoom
                        scaleY = zoom
                        translationX = pan.x
                        translationY = pan.y
                    }
            )
        }
    }
}

@Composable
private fun ScrollReader(
    pages: List<ComicPage>,
    state: androidx.compose.foundation.lazy.LazyListState,
    zoom: Float,
    aspects: MutableMap<String, Float>,
    flingSpeed: Float,
    onTap: (Float, Float) -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val horizontal = rememberScrollState()
    val latestOnTap by rememberUpdatedState(onTap)
    val baseFling = ScrollableDefaults.flingBehavior()
    val flingBehavior = remember(baseFling, flingSpeed) {
        ScaledFlingBehavior(baseFling, flingSpeed.coerceIn(0.5f, 3f))
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
    ) {
        val contentWidth = maxWidth * zoom
        val scrollContentWidth = maxOf(maxWidth, contentWidth)
        val viewportWidthPx = with(density) { maxWidth.toPx() }
        LaunchedEffect(zoom, viewportWidthPx) {
            snapshotFlow { horizontal.maxValue }
                .first { zoom <= 1.01f || it > 0 }
            horizontal.scrollTo(if (zoom <= 1.01f) 0 else horizontal.maxValue / 2)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val width = size.width.coerceAtLeast(1)
                        val height = size.height.coerceAtLeast(1)
                        latestOnTap(offset.x / width, offset.y / height)
                    }
                },
            contentAlignment = Alignment.TopCenter
        ) {
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .horizontalScroll(horizontal)
            ) {
                Box(
                    modifier = Modifier
                        .width(scrollContentWidth)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    LazyColumn(
                        state = state,
                        modifier = Modifier
                            .requiredWidth(contentWidth)
                            .fillMaxHeight(),
                        flingBehavior = flingBehavior,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        itemsIndexed(pages, key = { _, item -> item.uri }) { index, item ->
                            val placeholderAspect = aspects[item.uri] ?: SCROLL_PLACEHOLDER_ASPECT
                            var aspect by remember(item.uri) { mutableStateOf(placeholderAspect) }
                            val request = remember(item.uri) {
                                ImageRequest.Builder(context)
                                    .data(item.uri)
                                    .size(2048, 4096)
                                    .build()
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 1.dp)
                                    .aspectRatio(aspect)
                                    .background(Color(0xFF101010))
                            ) {
                                AsyncImage(
                                    model = request,
                                    contentDescription = item.name,
                                    contentScale = ContentScale.FillWidth,
                                    onSuccess = { state ->
                                        val image = state.result.image
                                        if (image.height > 0) {
                                            val actual = image.width.toFloat() / image.height
                                            aspects[item.uri] = actual
                                            aspect = actual
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderScrollBar(
    value: Float,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestOnChange by rememberUpdatedState(onChange)
    Canvas(
        modifier = modifier
            .height(36.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var moved = false
                    var change = down
                    do {
                        val event = awaitPointerEvent()
                        change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.position != down.position) {
                            moved = true
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            latestOnChange((change.position.x / width).coerceIn(0f, 1f))
                            change.consume()
                        }
                    } while (change.pressed)
                    if (!moved) {
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        latestOnChange((down.position.x / width).coerceIn(0f, 1f))
                    }
                }
            }
    ) {
        val radius = 6.dp.toPx()
        val centerY = size.height / 2f
        val left = radius
        val right = (size.width - radius).coerceAtLeast(left)
        val clamped = value.coerceIn(0f, 1f)
        val thumbX = left + (right - left) * clamped
        val trackColor = Color.White.copy(alpha = 0.24f)
        val activeColor = Color.White.copy(alpha = 0.85f)

        drawLine(
            color = trackColor,
            start = Offset(left, centerY),
            end = Offset(right, centerY),
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = activeColor,
            start = Offset(left, centerY),
            end = Offset(thumbX, centerY),
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawCircle(
            color = Color.White,
            radius = radius,
            center = Offset(thumbX, centerY)
        )
    }
}

@Composable
private fun AdjacentComicPreview(
    imageUri: String?,
    label: String,
    axis: Int,
    target: Int,
    direction: ReadingDirection,
    pull: Offset,
    size: Size
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val revealRight = (target > 0 && direction == ReadingDirection.LTR) ||
        (target < 0 && direction == ReadingDirection.RTL)
    val distance = if (axis == 1) abs(pull.x) else abs(pull.y)
    val span = if (axis == 1) size.width else size.height
    val hidden = (span - distance).coerceAtLeast(0f)
    val hiddenDp = with(density) { hidden.toDp() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (!imageUri.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(imageUri)
                    .size(2048, 4096)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.42f))
        )
        // 文字只放在已经露出的那条区域内，拖出多少就显示多少
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = if (axis == 1 && revealRight) hiddenDp else 0.dp,
                    end = if (axis == 1 && !revealRight) hiddenDp else 0.dp,
                    top = if (axis != 1 && target > 0) hiddenDp else 0.dp,
                    bottom = if (axis != 1 && target < 0) hiddenDp else 0.dp
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun ReaderIconButton(
    selected: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .background(
                if (selected) Color.White.copy(alpha = 0.16f) else Color.Transparent,
                RoundedCornerShape(8.dp)
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(modifier = Modifier.alpha(if (enabled) 1f else 0.35f)) {
            content()
        }
    }
}

/**
 * 按倍率缩放惯性速度的 FlingBehavior，用于“滚动惯性”设置。
 */
private class ScaledFlingBehavior(
    private val delegate: FlingBehavior,
    private val speed: Float
) : FlingBehavior {
    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
        return delegate.run { performFling(initialVelocity * speed) }
    }
}
