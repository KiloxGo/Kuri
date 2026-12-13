package com.kiloxgo.kuri

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** 每种等待有自己的小动画：翻书、写字、摇铃、找东西、寄信、滚栗子。 */
internal enum class Wait(val text: String) {
    Book("正在翻开…"), Pen("正在铺开稿纸…"), Bell("看看谁来过…"), Lens("正在翻找…"), Mail("正在取信…"), Nut("稍等一下…")
}

@Composable
private fun cycle(millis: Int): androidx.compose.runtime.State<Float> =
    rememberInfiniteTransition(label = "等待").animateFloat(0f, 1f, infiniteRepeatable(tween(millis, easing = LinearEasing), RepeatMode.Restart), label = "进度")

@Composable
internal fun Waiting(kind: Wait, modifier: Modifier = Modifier, text: String = kind.text, ink: Color = Theme.colors.chestnut, caption: Color = Theme.colors.muted) {
    val accent = Theme.colors.coral
    Column(modifier.fillMaxWidth().padding(vertical = 56.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        when (kind) {
            Wait.Book -> {
                val t = cycle(1500)
                Canvas(Modifier.size(84.dp, 60.dp)) {
                    val stroke = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round)
                    val middle = size.width / 2
                    val half = size.width * 0.44f
                    val sag = size.height * 0.1f
                    fun sheet(reach: Float, lift: Float) = Path().apply {
                        moveTo(middle, size.height * 0.2f)
                        quadraticTo(middle + reach * 0.5f, size.height * 0.2f - sag - lift, middle + reach, size.height * 0.2f - lift)
                        lineTo(middle + reach, size.height * 0.88f - lift)
                        quadraticTo(middle + reach * 0.5f, size.height * 0.88f - sag - lift, middle, size.height * 0.88f)
                    }
                    drawPath(sheet(half, 0f), ink, style = stroke)
                    drawPath(sheet(-half, 0f), ink, style = stroke)
                    drawLine(ink, Offset(middle, size.height * 0.2f), Offset(middle, size.height * 0.88f), stroke.width, StrokeCap.Round)
                    // 两张纸错开半拍翻过去。
                    listOf(0f, 0.28f).forEach { delay ->
                        val step = ((t.value - delay) / 0.62f)
                        if (step in 0f..1f) {
                            val angle = step * step * (3 - 2 * step) * PI.toFloat()
                            drawPath(sheet(half * cos(angle), sin(angle) * size.height * 0.18f), accent.copy(alpha = 0.35f + 0.65f * sin(angle)), style = stroke)
                        }
                    }
                }
            }
            Wait.Pen -> {
                val t = cycle(1900)
                Box(Modifier.size(110.dp, 60.dp)) {
                    Canvas(Modifier.fillMaxSize()) {
                        val end = (t.value / 0.8f).coerceAtMost(1f)
                        val path = Path()
                        for (i in 0..(60 * end).toInt()) {
                            val x = size.width * (0.08f + 0.8f * i / 60f)
                            val y = size.height * 0.78f + sin(i * 0.55f) * 5.dp.toPx() * (0.5f + 0.5f * sin(i * 0.13f))
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path, ink, 1f - ((t.value - 0.85f) / 0.15f).coerceIn(0f, 1f), Stroke(2.4.dp.toPx(), cap = StrokeCap.Round))
                    }
                    Symbol(Glyph.Pen, accent, Modifier.graphicsLayer {
                        val end = (t.value / 0.8f).coerceAtMost(1f)
                        translationX = 110.dp.toPx() * (0.08f + 0.8f * end) - 5.dp.toPx()
                        translationY = 60.dp.toPx() * 0.78f - 25.dp.toPx() + sin(end * 33f) * 4.dp.toPx()
                    }, 28.dp)
                }
            }
            Wait.Bell -> {
                val t = cycle(1600)
                Symbol(Glyph.Bell, ink, Modifier.graphicsLayer {
                    transformOrigin = TransformOrigin(0.5f, 0.1f)
                    // 摇几下，越摇越小，歇一会儿再来。
                    rotationZ = sin(t.value * 8 * PI.toFloat()) * 24f * (1f - t.value / 0.75f).coerceAtLeast(0f)
                }, 56.dp)
            }
            Wait.Lens -> {
                val t = cycle(2200)
                Box(Modifier.size(100.dp, 64.dp)) {
                    Canvas(Modifier.fillMaxSize()) {
                        listOf(0.9f, 0.65f, 0.8f, 0.5f).forEachIndexed { row, width ->
                            drawRoundRect(ink.copy(alpha = 0.22f), Offset(0f, size.height * (0.08f + row * 0.26f)), Size(size.width * width, 5.dp.toPx()), CornerRadius(9f))
                        }
                    }
                    Symbol(Glyph.Search, accent, Modifier.graphicsLayer {
                        val angle = t.value * 2 * PI.toFloat()
                        translationX = (0.35f + 0.3f * sin(angle)) * 100.dp.toPx()
                        translationY = (0.2f + 0.22f * sin(angle * 2)) * 64.dp.toPx()
                    }, 38.dp)
                }
            }
            Wait.Mail -> {
                val t = cycle(1500)
                // 透明度放在颜色里：用图层做透明会按原来的边界裁掉飞出去的部分。
                Box(Modifier.size(150.dp, 70.dp), contentAlignment = Alignment.Center) {
                    Symbol(Glyph.Mail, ink.copy(alpha = (sin(t.value * PI.toFloat()) * 1.6f).coerceIn(0f, 1f)), Modifier.graphicsLayer {
                        translationX = (t.value - 0.5f) * 90.dp.toPx()
                        translationY = -sin(t.value * PI.toFloat()) * 10.dp.toPx()
                        rotationZ = (t.value - 0.5f) * 14f
                    }, 50.dp)
                }
            }
            Wait.Nut -> Nut(ink, accent)
        }
        if (text.isNotBlank()) Label(text, 13, caption)
    }
}

/** 弹跳的栗子，落地时压扁，影子跟着变大。 */
@Composable
private fun Nut(ink: Color, accent: Color) {
    val t = cycle(820)
    val cap = Theme.colors.raised
    Canvas(Modifier.size(64.dp, 70.dp)) {
        val hop = abs(sin(t.value * PI.toFloat()))
        val ground = size.height * 0.92f
        val shadow = size.width * (0.5f - 0.2f * hop)
        drawOval(ink.copy(alpha = 0.2f), Offset((size.width - shadow) / 2, ground - 3.dp.toPx()), Size(shadow, 6.dp.toPx()))
        val squash = 1f - 0.2f * (1f - hop).let { it * it * it }
        val r = size.width * 0.26f
        val center = Offset(size.width / 2, ground - r * squash - hop * size.height * 0.42f)
        rotate(sin(t.value * 2 * PI.toFloat()) * 10f, center) {
            scale(2f - squash, squash, center) {
                drawPath(Path().apply {
                    moveTo(center.x, center.y - r * 1.25f)
                    cubicTo(center.x + r * 0.5f, center.y - r * 0.8f, center.x + r * 1.2f, center.y - r * 0.5f, center.x + r * 1.1f, center.y + r * 0.35f)
                    cubicTo(center.x + r, center.y + r * 1.15f, center.x - r, center.y + r * 1.15f, center.x - r * 1.1f, center.y + r * 0.35f)
                    cubicTo(center.x - r * 1.2f, center.y - r * 0.5f, center.x - r * 0.5f, center.y - r * 0.8f, center.x, center.y - r * 1.25f)
                }, ink)
                drawOval(cap, Offset(center.x - r * 0.75f, center.y + r * 0.42f), Size(r * 1.5f, r * 0.5f))
                drawCircle(accent.copy(alpha = 0.55f), r * 0.14f, Offset(center.x - r * 0.45f, center.y - r * 0.25f))
            }
        }
    }
}

/** 列表末尾继续加载：三颗小点依次跳起。 */
@Composable
internal fun MoreDots(modifier: Modifier = Modifier) {
    val t = cycle(1050)
    val colors = listOf(Theme.colors.coral, Theme.colors.chestnut, Theme.colors.green)
    Canvas(modifier.fillMaxWidth().height(56.dp)) {
        colors.forEachIndexed { index, color ->
            val step = (t.value - index * 0.14f + 1f) % 1f
            val hop = if (step < 0.5f) sin(step * 2 * PI.toFloat()) else 0f
            drawCircle(color, 4.5.dp.toPx(), Offset(size.width / 2 + (index - 1) * 17.dp.toPx(), size.height * 0.6f - hop * 13.dp.toPx()))
        }
    }
}

/** 漫画列表的骨架：两列书封。 */
@Composable
internal fun SkeletonCovers() {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(2) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.fillMaxWidth().aspectRatio(0.76f).clip(coverShape).shimmer())
                Box(Modifier.fillMaxWidth(0.6f).height(11.dp).clip(pillShape).shimmer())
            }
        }
    }
}

/** 第一次出现时依次浮起。只播放一次，滚动回来不重播。 */
internal fun Modifier.rise(index: Int): Modifier = composed {
    val shown = androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val progress = remember { Animatable(if (shown.value) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (shown.value) return@LaunchedEffect
        kotlinx.coroutines.delay(index.coerceAtMost(8) * 45L)
        shown.value = true
        progress.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 260f))
    }
    graphicsLayer { alpha = progress.value.coerceIn(0f, 1f); translationY = (1f - progress.value) * 26.dp.toPx() }
}

/** 图片还没到时的占位：纸色底上一颗慢慢呼吸的花瓣图案。 */
@Composable
internal fun ImageWaiting(modifier: Modifier = Modifier) {
    val t = cycle(2400)
    val colors = Theme.colors
    Canvas(modifier.fillMaxSize().background(colors.raised)) {
        val r = 13.dp.toPx() * (0.85f + 0.15f * sin(t.value * 2 * PI.toFloat()))
        rotate(t.value * 60f) {
            repeat(6) { petal ->
                rotate(petal * 60f) {
                    drawOval(colors.chestnut.copy(alpha = 0.16f + 0.1f * ((petal / 6f + t.value) % 1f)),
                        Offset(center.x - r * 0.32f, center.y - r * 1.5f), Size(r * 0.64f, r * 1.3f))
                }
            }
        }
    }
}
