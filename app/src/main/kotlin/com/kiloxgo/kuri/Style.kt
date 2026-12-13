package com.kiloxgo.kuri

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.miglasskit.MiGlassMaterial
import dev.miglasskit.compose.MiGlassSurface

/** 配色取自应用图标：栗色头发、奶油肤色、墨绿问号、珊瑚红领结。 */
internal data class Palette(
    val dark: Boolean,
    val paper: Color,
    val card: Color,
    val raised: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val chestnut: Color,
    val green: Color,
    val coral: Color,
    val glass: Color,
)

private val LightPalette = Palette(
    dark = false, paper = Color(0xFFFBF5EA), card = Color(0xFFFFFDF8), raised = Color(0xFFF1E6D3),
    ink = Color(0xFF35241A), muted = Color(0xFF7F6A58), line = Color(0x1F5A3A22),
    chestnut = Color(0xFF8C5A30), green = Color(0xFF3F7137), coral = Color(0xFFC94F38), glass = Color(0xF5FFFAF0),
)
private val DarkPalette = Palette(
    dark = true, paper = Color(0xFF1B1512), card = Color(0xFF261E19), raised = Color(0xFF352A23),
    ink = Color(0xFFF3E7D6), muted = Color(0xFFB09C88), line = Color(0x1FFFE6C8),
    chestnut = Color(0xFFDDB587), green = Color(0xFF9CC48F), coral = Color(0xFFF08D75), glass = Color(0xF52E2520),
)

/** 全局只有一套当前配色，切换时所有读取处自动重组。 */
internal object Theme {
    val light = LightPalette
    val dark = DarkPalette
    var colors by mutableStateOf(LightPalette)
        private set

    fun use(dark: Boolean) { colors = if (dark) DarkPalette else LightPalette }
}

internal val cardShape = RoundedCornerShape(20.dp)
internal val smallShape = RoundedCornerShape(12.dp)
internal val pillShape = RoundedCornerShape(100)

@Composable
internal fun Label(
    text: String,
    size: Int = 14,
    color: Color = Theme.colors.ink,
    weight: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier,
    lines: Int = Int.MAX_VALUE,
    align: TextAlign = TextAlign.Start,
    serif: Boolean = false,
) {
    BasicText(text, modifier, TextStyle(color = color, fontWeight = weight, fontSize = size.sp,
        lineHeight = (size * 1.4f).sp, textAlign = align,
        fontFamily = if (serif) androidx.compose.ui.text.font.FontFamily.Serif else null), maxLines = lines,
        overflow = if (lines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis)
}

/** 弹出面板拿不到设置，从这里读是否启用玻璃。 */
internal val LocalGlass = staticCompositionLocalOf { false }

/** 玻璃上再叠的一层纸色。按钮越薄越通透，大段文字的面板要厚一些才好读。 */
internal enum class Veil(val light: Float, val dark: Float) { Thin(0.42f, 0.36f), Thick(0.66f, 0.6f) }

/** 玻璃面板。系统没有原生材质时直接用近乎不透明的纸色，不创建原生图层。 */
@Composable
internal fun GlassPanel(enabled: Boolean, radius: Dp, modifier: Modifier = Modifier, colors: Palette = Theme.colors, veil: Veil = Veil.Thin,
    content: @Composable BoxScope.() -> Unit) {
    val shape = RoundedCornerShape(radius)
    if (!enabled) {
        Box(modifier.background(colors.glass, shape).border(0.7.dp, colors.line, shape), content = content)
        return
    }
    MiGlassSurface(modifier, material = if (colors.dark) MiGlassMaterial.Glass(80, 80, 1.6f, 1.7f, -0.06f, 0.4f) else MiGlassMaterial.Glass(80, 80, 1.6f, 1.7f, 0.2f, 0f),
        cornerRadius = radius, fallbackColor = colors.glass) {
        Box(Modifier.matchParentSize().background(colors.paper.copy(alpha = if (colors.dark) veil.dark else veil.light), shape))
        content()
    }
}

/** 按下时轻微缩小，松开回弹。 */
internal fun Modifier.pressable(
    role: Role = Role.Button,
    description: String? = null,
    chosen: Boolean? = null,
    depth: Float = 0.96f,
    onClick: () -> Unit,
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) depth else 1f, spring(dampingRatio = 0.55f, stiffness = 700f), label = "按压")
    graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interaction, indication = null, role = role, onClick = onClick)
        .semantics {
            if (description != null) contentDescription = description
            if (chosen != null) selected = chosen
        }
}

/** 加载中的骨架闪光。所有骨架按屏幕坐标同步扫过，连成一道光。 */
internal fun Modifier.shimmer(): Modifier = composed {
    val screen = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.toPx() }
    val base = Theme.colors.raised
    val shine = Color.White.copy(alpha = if (Theme.colors.dark) 0.06f else 0.5f)
    var phase by remember { mutableFloatStateOf(0f) }
    var left by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { while (true) withFrameMillis { phase = (it % 1700L) / 1700f } }
    onGloballyPositioned { left = it.positionInRoot().x }.drawBehind {
        drawRect(base)
        val band = screen * 0.55f
        val sweep = (phase / 0.8f).coerceAtMost(1f)
        val eased = sweep * sweep * (3f - 2f * sweep)
        val center = -band + (screen + band * 2f) * eased - left
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, shine, Color.Transparent),
            startX = center - band / 2f, endX = center + band / 2f))
    }
}

@Composable
internal fun RoundButton(glyph: Glyph, description: String, glass: Boolean, modifier: Modifier = Modifier,
    size: Dp = 46.dp, colors: Palette = Theme.colors, tint: Color = colors.ink, onClick: () -> Unit) {
    GlassPanel(glass, size / 2, modifier.size(size).pressable(description = description, depth = 0.9f, onClick = onClick), colors) {
        Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) { Symbol(glyph, tint, size = size * 0.46f) }
    }
}

@Composable
internal fun PrimaryButton(text: String, modifier: Modifier = Modifier, filled: Boolean = true, onClick: () -> Unit) {
    val colors = Theme.colors
    Box(modifier.clip(pillShape).background(if (filled) colors.chestnut else colors.raised)
        .pressable(onClick = onClick).padding(horizontal = 24.dp, vertical = 13.dp), contentAlignment = Alignment.Center) {
        Label(text, 15, if (filled) colors.paper else colors.ink, FontWeight.SemiBold, lines = 1)
    }
}

@Composable
internal fun Chip(text: String, active: Boolean, onClick: () -> Unit) {
    val colors = Theme.colors
    Label(text, 14, if (active) colors.paper else colors.ink, if (active) FontWeight.SemiBold else FontWeight.Normal,
        Modifier.clip(pillShape).background(if (active) colors.chestnut else colors.raised)
            .pressable(Role.Tab, chosen = active, onClick = onClick).padding(horizontal = 15.dp, vertical = 8.dp), lines = 1)
}

@Composable
internal fun Toggle(label: String, active: Boolean, change: (Boolean) -> Unit) {
    val offset by animateFloatAsState(if (active) 1f else 0f, spring(stiffness = 600f), label = "开关")
    Box(Modifier.size(52.dp, 32.dp).clip(CircleShape).background(if (active) Theme.colors.chestnut else Theme.colors.raised)
        .pressable(Role.Switch, label, active) { change(!active) }.padding(3.dp)) {
        Box(Modifier.graphicsLayer { translationX = offset * 20.dp.toPx() }.size(26.dp).background(Color.White, CircleShape))
    }
}

/** 图标加一两个字的小数据，例如浏览量、回复数。 */
@Composable
internal fun Stat(glyph: Glyph, text: String) {
    if (text.isBlank()) return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Symbol(glyph, Theme.colors.muted, size = 14.dp)
        Label(compact(text), 12, Theme.colors.muted, lines = 1)
    }
}

internal fun compact(text: String): String {
    val value = text.toIntOrNull() ?: return text
    return if (value < 10_000) text else "${value / 1000 / 10f}".removeSuffix(".0") + "万"
}

/** 帖子里的自定义颜色常按白底挑选，在当前底色上看不清时换回正文色。 */
internal fun readable(rgb: Int, colors: Palette): Color {
    val color = Color(0xFF000000 or rgb.toLong())
    val a = color.luminance() + 0.05f
    val b = colors.card.luminance() + 0.05f
    return if (maxOf(a, b) / minOf(a, b) >= 4.5f) color else colors.ink
}

internal enum class Glyph { Forum, Book, Person, Search, Back, Next, Close, More, Eye, Chat, Star, StarFilled, Pin, Refresh, Image, Globe, Pen, Note, Clock, Bell, Mail, People, Check, Coin, Gear, Panels, Shelf, Edit }

@Composable
internal fun Symbol(glyph: Glyph, tint: Color = Theme.colors.ink, modifier: Modifier = Modifier, size: Dp = 22.dp) {
    Canvas(modifier.size(size)) {
        when (glyph) {
            Glyph.Forum -> {
                drawRoundRect(tint, Offset(p(3f), p(4f)), Size(p(18f), p(13f)), CornerRadius(p(4f)), style = Stroke(p(1.9f)))
                line(tint, 8f to 17f, 8f to 21f, 12.5f to 17f)
                line(tint, 8f to 9f, 16f to 9f); line(tint, 8f to 12.5f, 13f to 12.5f)
            }
            Glyph.Book -> {
                line(tint, 12f to 6.5f, 8.5f to 4.5f, 3f to 4.5f, 3f to 18.5f, 8.5f to 18.5f, 12f to 20.5f,
                    15.5f to 18.5f, 21f to 18.5f, 21f to 4.5f, 15.5f to 4.5f, 12f to 6.5f, 12f to 20.5f)
            }
            Glyph.Person -> {
                drawCircle(tint, p(4f), Offset(p(12f), p(8f)), style = Stroke(p(1.9f)))
                drawPath(Path().apply {
                    moveTo(p(4.5f), p(20.5f)); cubicTo(p(5.5f), p(13.5f), p(18.5f), p(13.5f), p(19.5f), p(20.5f))
                }, tint, style = Stroke(p(1.9f), cap = StrokeCap.Round))
            }
            Glyph.Search -> { ring(tint, 10.5f, 10.5f, 6.5f); line(tint, 15.4f to 15.4f, 20.5f to 20.5f) }
            Glyph.Back -> line(tint, 15f to 5f, 8f to 12f, 15f to 19f)
            Glyph.Next -> line(tint, 9f to 5f, 16f to 12f, 9f to 19f)
            Glyph.Close -> { line(tint, 6.5f to 6.5f, 17.5f to 17.5f); line(tint, 17.5f to 6.5f, 6.5f to 17.5f) }
            Glyph.More -> listOf(5f, 12f, 19f).forEach { drawCircle(tint, p(1.8f), Offset(p(it), p(12f))) }
            Glyph.Eye -> {
                drawPath(Path().apply {
                    moveTo(p(2.5f), p(12f)); cubicTo(p(7f), p(4.5f), p(17f), p(4.5f), p(21.5f), p(12f))
                    cubicTo(p(17f), p(19.5f), p(7f), p(19.5f), p(2.5f), p(12f)); close()
                }, tint, style = Stroke(p(1.9f), join = StrokeJoin.Round))
                drawCircle(tint, p(3f), Offset(p(12f), p(12f)))
            }
            Glyph.Chat -> {
                drawRoundRect(tint, Offset(p(3f), p(4f)), Size(p(18f), p(13f)), CornerRadius(p(5f)), style = Stroke(p(1.9f)))
                line(tint, 8f to 17f, 8f to 21f, 12.5f to 17f)
            }
            Glyph.Star, Glyph.StarFilled -> {
                val path = Path()
                repeat(10) { index ->
                    val radius = if (index % 2 == 0) 9.2f else 4.2f
                    val angle = Math.toRadians(-90.0 + index * 36.0)
                    val x = p(12f + radius * Math.cos(angle).toFloat())
                    val y = p(12.6f + radius * Math.sin(angle).toFloat())
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                if (glyph == Glyph.StarFilled) drawPath(path, tint)
                drawPath(path, tint, style = Stroke(p(1.9f), join = StrokeJoin.Round))
            }
            Glyph.Pin -> { line(tint, 8f to 4f, 16f to 4f); line(tint, 9.5f to 4f, 9f to 11f, 6.5f to 14f, 17.5f to 14f, 15f to 11f, 14.5f to 4f); line(tint, 12f to 14f, 12f to 21f) }
            Glyph.Refresh -> {
                drawArc(tint, 20f, 290f, false, Offset(p(5f), p(5f)), Size(p(14f), p(14f)), style = Stroke(p(1.9f), cap = StrokeCap.Round))
                line(tint, 19.5f to 4f, 19.5f to 9f, 14.5f to 9f)
            }
            Glyph.Image -> {
                drawRoundRect(tint, Offset(p(3.5f), p(5f)), Size(p(17f), p(14f)), CornerRadius(p(3f)), style = Stroke(p(1.8f)))
                drawCircle(tint, p(1.7f), Offset(p(9f), p(9.6f)))
                line(tint, 5f to 17f, 10f to 12.5f, 13f to 15f, 15.5f to 13f, 19f to 16.5f)
            }
            Glyph.Globe -> {
                ring(tint, 12f, 12f, 8.5f)
                drawOval(tint, Offset(p(8f), p(3.5f)), Size(p(8f), p(17f)), style = Stroke(p(1.6f)))
                line(tint, 4f to 12f, 20f to 12f)
            }
            Glyph.Pen -> { line(tint, 4.5f to 19.5f, 5.5f to 15f, 16f to 4.5f, 19.5f to 8f, 9f to 18.5f, 4.5f to 19.5f); line(tint, 13.5f to 7f, 17f to 10.5f) }
            Glyph.Note -> {
                drawRoundRect(tint, Offset(p(5f), p(3.5f)), Size(p(14f), p(17f)), CornerRadius(p(3f)), style = Stroke(p(1.9f)))
                line(tint, 9f to 8.5f, 15f to 8.5f); line(tint, 9f to 12f, 15f to 12f); line(tint, 9f to 15.5f, 12.5f to 15.5f)
            }
            Glyph.Clock -> { ring(tint, 12f, 12f, 8.5f); line(tint, 12f to 7.2f, 12f to 12f, 15.2f to 14f) }
            Glyph.Bell -> {
                drawPath(Path().apply {
                    moveTo(p(4.5f), p(17f)); cubicTo(p(7.5f), p(14f), p(5f), p(4f), p(12f), p(4f))
                    cubicTo(p(19f), p(4f), p(16.5f), p(14f), p(19.5f), p(17f)); close()
                }, tint, style = Stroke(p(1.9f), join = StrokeJoin.Round))
                line(tint, 10f to 20.5f, 14f to 20.5f)
            }
            Glyph.Mail -> {
                drawRoundRect(tint, Offset(p(3f), p(5f)), Size(p(18f), p(14f)), CornerRadius(p(3f)), style = Stroke(p(1.9f)))
                line(tint, 4.5f to 7.5f, 12f to 13f, 19.5f to 7.5f)
            }
            Glyph.People -> {
                val stroke = Stroke(p(1.9f), cap = StrokeCap.Round)
                ring(tint, 9f, 8.5f, 3.4f)
                drawArc(tint, 190f, 160f, false, Offset(p(2.8f), p(14f)), Size(p(12.4f), p(12f)), style = stroke)
                drawArc(tint, -80f, 160f, false, Offset(p(13f), p(5.3f)), Size(p(6f), p(6.4f)), style = stroke)
                drawArc(tint, 275f, 75f, false, Offset(p(10.5f), p(14.2f)), Size(p(10.7f), p(12f)), style = stroke)
            }
            Glyph.Check -> {
                drawRoundRect(tint, Offset(p(3.5f), p(5f)), Size(p(17f), p(15.5f)), CornerRadius(p(3.5f)), style = Stroke(p(1.9f)))
                line(tint, 8f to 2.8f, 8f to 6.5f); line(tint, 16f to 2.8f, 16f to 6.5f); line(tint, 8.3f to 13f, 11f to 15.7f, 15.8f to 10.8f)
            }
            Glyph.Panels -> {
                drawRoundRect(tint, Offset(p(3.5f), p(3.5f)), Size(p(17f), p(17f)), CornerRadius(p(3f)), style = Stroke(p(1.9f)))
                line(tint, 10.5f to 3.8f, 13.5f to 12f); line(tint, 3.8f to 12f, 20.2f to 12f); line(tint, 12f to 12f, 10f to 20.2f)
            }
            Glyph.Shelf -> {
                drawRoundRect(tint, Offset(p(3.5f), p(4f)), Size(p(4.6f), p(15f)), CornerRadius(p(1.2f)), style = Stroke(p(1.8f)))
                drawRoundRect(tint, Offset(p(8.1f), p(6.5f)), Size(p(4.6f), p(12.5f)), CornerRadius(p(1.2f)), style = Stroke(p(1.8f)))
                line(tint, 14.6f to 6.2f, 17.8f to 5.2f, 21f to 18f, 17.6f to 19f, 14.6f to 6.2f)
            }
            Glyph.Edit -> { line(tint, 13f to 4.5f, 5f to 4.5f, 5f to 19.5f, 19f to 19.5f, 19f to 12f); line(tint, 10f to 14.5f, 10.6f to 11.6f, 18f to 4.2f, 20.3f to 6.5f, 12.9f to 13.9f, 10f to 14.5f) }
            Glyph.Coin -> { ring(tint, 12f, 12f, 8.5f); line(tint, 12f to 7.8f, 15.4f to 12f, 12f to 16.2f, 8.6f to 12f, 12f to 7.8f) }
            Glyph.Gear -> {
                line(tint, 3.5f to 7.5f, 11.5f to 7.5f); line(tint, 18f to 7.5f, 20.5f to 7.5f); ring(tint, 14.8f, 7.5f, 2.7f)
                line(tint, 3.5f to 16.5f, 6f to 16.5f); line(tint, 12.5f to 16.5f, 20.5f to 16.5f); ring(tint, 9.2f, 16.5f, 2.7f)
            }
        }
    }
}

private fun DrawScope.p(value: Float) = value * size.minDimension / 24f

private fun DrawScope.line(tint: Color, vararg points: Pair<Float, Float>) {
    val path = Path().apply {
        moveTo(p(points[0].first), p(points[0].second))
        points.drop(1).forEach { (x, y) -> lineTo(p(x), p(y)) }
    }
    drawPath(path, tint, style = Stroke(p(1.9f), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.ring(tint: Color, x: Float, y: Float, radius: Float) =
    drawCircle(tint, p(radius), Offset(p(x), p(y)), style = Stroke(p(1.9f)))
