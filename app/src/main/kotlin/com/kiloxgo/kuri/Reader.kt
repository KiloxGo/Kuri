package com.kiloxgo.kuri

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.sin

/** 漫画和小说阅读器共用的翻页状态。progress 为 0..1 是往后翻，负值是把上一页翻回来。 */
@Stable
internal class PageTurner {
    val progress = Animatable(0f)
    /** 正在往哪边翻：1 往后，-1 往回，0 静止。 */
    val side by derivedStateOf { progress.value.let { if (it > 0f) 1 else if (it < 0f) -1 else 0 } }
    var can: (forward: Boolean) -> Boolean = { false }
    var move: (forward: Boolean) -> Unit = {}
    private var pending: Boolean? = null

    /** 上一次翻页动画还没放完就又点了：先落定那一页，连点不会丢页。 */
    suspend fun settle() {
        val forward = pending ?: return
        pending = null
        if (can(forward)) move(forward)
        progress.snapTo(0f)
    }

    suspend fun turn(forward: Boolean) {
        settle()
        if (!can(forward)) { progress.snapTo(0f); return }
        pending = forward
        progress.animateTo(if (forward) 1f else -1f, tween(230, easing = FastOutSlowInEasing))
        pending = null
        move(forward)
        progress.snapTo(0f)
    }

    suspend fun drag(delta: Float) {
        progress.snapTo((progress.value + delta).coerceIn(if (can(false)) -1f else 0f, if (can(true)) 1f else 0f))
    }

    suspend fun release(velocity: Float) {
        val value = progress.value
        val forward = value > 0f
        val commit = abs(value) > 0.32f || abs(velocity) > 1.2f && (velocity > 0f) == forward
        if (value != 0f && commit) turn(forward) else progress.animateTo(0f, spring(dampingRatio = 1f, stiffness = 500f))
    }
}

/**
 * 纸质翻页，移植自 Komics。page 的参数是相对当前页的位置（-1、0、1），key 返回 null 表示那里没有页。
 * 从右到左阅读时整体镜像；paper 是纸背颜色。
 */
@Composable
internal fun PaperPages(turner: PageTurner, rtl: Boolean, paper: Color, modifier: Modifier, pageKey: (Int) -> Any?,
    bounds: (Int, Size) -> Rect = { _, size -> Rect(Offset.Zero, size) }, page: @Composable (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    Box(modifier.pointerInput(rtl) {
        val tracker = VelocityTracker()
        detectHorizontalDragGestures(
            onDragStart = { tracker.resetTracking(); scope.launch { turner.settle() } },
            onDragEnd = {
                val speed = tracker.calculateVelocity().x / size.width
                scope.launch { turner.release(if (rtl) speed else -speed) }
            },
            onDragCancel = { scope.launch { turner.release(0f) } },
        ) { change, amount ->
            tracker.addPosition(change.uptimeMillis, change.position)
            change.consume()
            scope.launch { turner.drag((if (rtl) amount else -amount) / size.width) }
        }
    }) {
        // 前后两页一直排好放在屏幕外，翻页时只移动和绘制，不再临时排版。
        for (offset in 1 downTo -1) {
            val id = pageKey(offset)
            if (id != null) key(id) { Leaf(offset, turner, rtl, paper, { bounds(offset, it) }) { page(offset) } }
        }
    }
}

/**
 * 一页纸。静止时照常显示；翻动时把整页画成一张贴图，再切成条弯曲。
 * 文字如果每条都重画，每帧要按几十种缩放重新生成字形，会明显卡顿。
 */
@Composable
private fun Leaf(offset: Int, turner: PageTurner, rtl: Boolean, paper: Color, bounds: (Size) -> Rect, content: @Composable () -> Unit) {
    val layer = rememberGraphicsLayer()
    val taken = remember { booleanArrayOf(false) }
    Box(Modifier.fillMaxSize().layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(if (offset == 0 || offset == turner.side) 0 else placeable.width * 2, 0)
        }
    }.then(if (offset == 0) Modifier else Modifier.clearAndSetSemantics { }).drawWithContent {
        val side = turner.side
        val curling = offset == 0 && side > 0 || offset == -1 && side < 0
        if (!curling) {
            if (taken[0]) { taken[0] = false; layer.compositingStrategy = CompositingStrategy.Auto }
            drawContent()
        } else {
            if (!taken[0]) {
                taken[0] = true
                layer.compositingStrategy = CompositingStrategy.Offscreen
                layer.record { this@drawWithContent.drawContent() }
            }
            // 往回翻等同于把上一页翻到 1 - |p| 的位置。
            val raw = turner.progress.value
            val rect = bounds(size)
            // 只有图片本身是纸，图片外的黑边不参与翻页。
            clipRect(rect.left, rect.top, rect.right, rect.bottom) {
                translate(rect.left, rect.top) { curl(layer, if (raw < 0f) 1f + raw else raw, rtl, rect, paper) }
            }
        }
    }) { content() }
}

/**
 * 折线左侧平铺不动，右侧绕半径为 R 的圆柱卷起。弧长 s 处的内容画到 x = 折线 + R·sin(s/R)，
 * 过了四分之一圈就是纸背。位置先在「从外侧边缘翻起」的坐标 u 里算，从右到左时再镜像。
 */
private fun DrawScope.curl(layer: GraphicsLayer, p: Float, rtl: Boolean, rect: Rect, paper: Color) {
    val w = rect.width
    val h = rect.height
    fun content() = translate(-rect.left, -rect.top) { drawLayer(layer) }
    val radius = w * 0.17f
    val fold = (w + radius) * (1f - p) - radius
    val lifted = w - fold
    if (lifted <= 0f) { content(); return }
    fun x(u: Float) = if (rtl) w - u else u
    fun band(from: Float, to: Float) = minOf(x(from), x(to)) to maxOf(x(from), x(to))

    fun strip(srcFrom: Float, srcTo: Float, dstFrom: Float, dstTo: Float, back: Float, shade: Float) {
        if (abs(dstTo - dstFrom) < 0.3f || srcTo - srcFrom < 0.01f) return
        val k = (dstTo - dstFrom) / (srcTo - srcFrom)
        val offset = if (rtl) w - dstFrom - k * (w - srcFrom) else dstFrom - k * srcFrom
        val (left, right) = band(dstFrom, dstTo)
        clipRect(left - 0.5f, 0f, right + 0.5f, h) {
            withTransform({ translate(offset, 0f); scale(k, 1f, Offset.Zero) }) { content() }
            if (back > 0f) drawRect(paper.copy(alpha = back), Offset(left - 0.5f, 0f), Size(right - left + 1f, h))
            if (shade > 0f) drawRect(Color.Black.copy(alpha = shade), Offset(left - 0.5f, 0f), Size(right - left + 1f, h))
        }
    }

    if (fold > 0f) {
        val (left, right) = band(0f, fold)
        clipRect(left, 0f, right, h) { content() }
    }
    val reach = fold + radius
    val (shadowLeft, shadowRight) = band(reach, reach + radius * 0.5f + 12f)
    val shadow = Color.Black.copy(alpha = 0.38f * (1f - p * 0.5f))
    drawRect(Brush.horizontalGradient(if (rtl) listOf(Color.Transparent, shadow) else listOf(shadow, Color.Transparent), shadowLeft, shadowRight),
        Offset(shadowLeft, 0f), Size(shadowRight - shadowLeft, h))
    val half = Math.PI.toFloat() / 2f
    val arc = minOf(lifted / radius, 2f * half)
    val steps = 16
    for (i in 0 until steps) {
        val t0 = minOf(arc, half) / steps * i
        val t1 = minOf(arc, half) / steps * (i + 1)
        strip(fold + radius * t0, fold + radius * t1, fold + radius * sin(t0), fold + radius * sin(t1), 0f, 0.28f * (t1 / half) * (t1 / half))
    }
    if (arc > half) {
        for (i in 0 until steps) {
            val t0 = half + (arc - half) / steps * i
            val t1 = half + (arc - half) / steps * (i + 1)
            strip(fold + radius * t0, fold + radius * t1, fold + radius * sin(t0), fold + radius * sin(t1), 0.5f, 0.22f * ((t1 - half) / half))
        }
        val (left, right) = band(fold + radius - 3f, fold + radius)
        drawRect(Color.White.copy(alpha = 0.35f), Offset(left, 0f), Size(right - left, h))
    }
}

/** 打开阅读器时，封面从原来的位置放大到整屏，第一页就绪后淡出。移植自 Komics。 */
internal object ReaderHero {
    private class Flight(val bitmap: Bitmap, val from: Rect)

    private var flight by mutableStateOf<Flight?>(null)
    var ready by mutableStateOf(false)

    fun launch(bitmap: Bitmap?, from: Rect) {
        if (bitmap == null || from.isEmpty) return
        ready = false
        flight = Flight(bitmap, from)
    }

    @Composable
    fun Overlay() {
        val current = flight ?: return
        val progress = remember(current) { Animatable(0f) }
        val fade = remember(current) { Animatable(1f) }
        LaunchedEffect(current) {
            progress.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 260f))
            withTimeoutOrNull(1500) { snapshotFlow { ready }.first { it } }
            fade.animateTo(0f, tween(260))
            if (flight === current) flight = null
        }
        val bitmap = current.bitmap
        val image = remember(current) { bitmap.asImageBitmap() }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val width = constraints.maxWidth.toFloat()
            val height = constraints.maxHeight.toFloat()
            val scale = minOf(width / bitmap.width, height / bitmap.height)
            val end = Rect(Offset((width - bitmap.width * scale) / 2, (height - bitmap.height * scale) / 2), Size(bitmap.width * scale, bitmap.height * scale))
            Canvas(Modifier.fillMaxSize()) {
                val t = progress.value
                val alpha = fade.value
                drawRect(Color.Black.copy(alpha = (t * 1.4f).coerceIn(0f, 1f) * alpha))
                val rect = Rect(lerp(current.from.left, end.left, t), lerp(current.from.top, end.top, t), lerp(current.from.right, end.right, t), lerp(current.from.bottom, end.bottom, t))
                clipPath(Path().apply { addRoundRect(RoundRect(rect, CornerRadius(lerp(12.dp.toPx(), 0f, t).coerceAtLeast(0f)))) }) {
                    // 封面原本是裁切显示的，按铺满当前矩形的方式画。
                    val fill = maxOf(rect.width / bitmap.width, rect.height / bitmap.height)
                    val size = IntSize((bitmap.width * fill).toInt(), (bitmap.height * fill).toInt())
                    drawImage(image, dstOffset = IntOffset((rect.center.x - size.width / 2f).toInt(), (rect.center.y - size.height / 2f).toInt()), dstSize = size, alpha = alpha)
                }
            }
        }
    }
}

/** 阅读时保持亮屏；工具栏收起时连状态栏一起隐藏。 */
@Composable
internal fun Immersive(hidden: Boolean) {
    val view = LocalView.current
    val window = (LocalContext.current as? ComponentActivity)?.window ?: return
    val bars = remember(window) { WindowCompat.getInsetsController(window, window.decorView) }
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false; bars.show(WindowInsetsCompat.Type.statusBars()) }
    }
    LaunchedEffect(hidden) { if (hidden) bars.hide(WindowInsetsCompat.Type.statusBars()) else bars.show(WindowInsetsCompat.Type.statusBars()) }
}

/** 屏幕中间一闪而过的提示。 */
@Composable
internal fun Hint(text: String?, modifier: Modifier, clear: () -> Unit) {
    var last by remember { mutableStateOf("") }
    if (text != null) last = text
    LaunchedEffect(text) { if (text != null) { kotlinx.coroutines.delay(1300); clear() } }
    AnimatedVisibility(text != null, modifier, enter = fadeIn(), exit = fadeOut()) {
        Label(last, 15, Color.White, FontWeight.SemiBold, Modifier.background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(14.dp))
            .padding(horizontal = 18.dp, vertical = 11.dp))
    }
}
