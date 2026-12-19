package com.glitchbeat

import android.graphics.Typeface
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.net.Uri
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

// ───────────── палитра «кровавого» стиля ─────────────
val Blood = Color(0xFFD7141F)       // артериальный красный — основной акцент
val BloodDeep = Color(0xFF7A0C14)   // запёкшаяся кровь — выбранные состояния
val Ember = Color(0xFFFF4D4D)       // подсветка / бегунки
val Ink = Color(0xFF080405)         // фон
val Panel = Color(0xFF130A0B)       // панели
val Panel2 = Color(0xFF1D0F11)      // карточки, чипы
val Line = Color(0xFF3A1A1E)        // границы
val Bone = Color(0xFFF2E6E1)        // текст (тёплый белый)
val Dim = Color(0xFFA08C87)         // вторичный текст

val Head = FontFamily(Typeface.create("sans-serif-condensed", Typeface.BOLD))

@Composable
fun BloodTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = Blood, onPrimary = Bone, secondary = BloodDeep, background = Ink, onBackground = Bone,
        surface = Panel, onSurface = Bone, surfaceVariant = Panel2, onSurfaceVariant = Dim, outline = Line, error = Ember),
    content = content)

// ───────────── цвет эффектов, подписи ─────────────
fun FxType.title() = when (this) {
    FxType.NONE -> "Без эффекта"; FxType.GLITCH -> "Глитч"; FxType.PUNCH -> "Панч"
    FxType.FLASH -> "Вспышка"; FxType.INVERT -> "Инверсия"; FxType.VHS -> "VHS"
}

fun FxType.color() = when (this) {
    FxType.NONE -> Color(0xFF3A2A2C); FxType.GLITCH -> Blood; FxType.PUNCH -> Color(0xFFFF9100)
    FxType.FLASH -> Color(0xFFFFEB3B); FxType.INVERT -> Color(0xFF40C4FF); FxType.VHS -> Color(0xFF69F0AE)
}

fun fmt(ms: Long): String { val s = ms / 1000; return "%d:%02d".format(s / 60, s % 60) }

/** То же преобразование цвета, что и в шейдере (контраст/экспозиция/тон → насыщенность), для миниатюр. */
fun Grade.toMatrix(): ColorMatrix {
    val ct = floatArrayOf(con * r, con * g, con * b)
    val k = 0.5f - 0.5f * con + exp
    val t = floatArrayOf(k * r, k * g, k * b)
    val lr = 0.299f; val lg = 0.587f; val lb = 0.114f; val s = sat
    val sm = arrayOf(
        floatArrayOf(lr * (1 - s) + s, lg * (1 - s), lb * (1 - s)),
        floatArrayOf(lr * (1 - s), lg * (1 - s) + s, lb * (1 - s)),
        floatArrayOf(lr * (1 - s), lg * (1 - s), lb * (1 - s) + s))
    val m = FloatArray(20)
    for (i in 0..2) {
        for (j in 0..2) m[i * 5 + j] = sm[i][j] * ct[j]
        m[i * 5 + 4] = (sm[i][0] * t[0] + sm[i][1] * t[1] + sm[i][2] * t[2]) * 255f
    }
    m[18] = 1f
    return ColorMatrix(m)
}

// ───────────── миниатюры ─────────────
@Composable
fun Thumb(uri: Uri, ms: Long, modifier: Modifier = Modifier, grade: Grade? = null) {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(null, uri, ms) { value = Thumbs.get(ctx, uri, ms) }
    val cf = remember(grade) { grade?.let { ColorFilter.colorMatrix(it.toMatrix()) } }
    Box(modifier.background(Panel2)) {
        bmp?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, colorFilter = cf) }
    }
}

@Composable
fun Poster(uri: Uri, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(null, uri) { value = Thumbs.poster(ctx, uri) }
    Box(modifier.background(Panel2)) {
        bmp?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

// ───────────── компоненты ─────────────
@Composable
fun BChip(label: String, selected: Boolean, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Row(modifier.clip(shape).background(if (selected) BloodDeep else Panel2)
        .border(1.dp, if (selected) Blood else Line, shape).clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, Modifier.size(16.dp), tint = Bone); Spacer(Modifier.width(6.dp)) }
        Text(label, color = if (selected) Bone else Dim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun BButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null,
            ghost: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    val bg = when { !enabled -> Modifier.background(Panel2); ghost -> Modifier; else -> Modifier.background(Brush.verticalGradient(listOf(Blood, BloodDeep))) }
    Row(modifier.clip(shape).then(bg).border(1.dp, if (!enabled) Line else Blood, shape)
        .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp), tint = if (enabled) Bone else Dim); Spacer(Modifier.width(8.dp)) }
        Text(text, color = if (enabled) Bone else Dim, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
    }
}

@Composable
fun BSlider(value: Float, onChange: (Float) -> Unit, range: ClosedFloatingPointRange<Float>,
            modifier: Modifier = Modifier, onDone: (() -> Unit)? = null) =
    Slider(value, onChange, modifier, valueRange = range, onValueChangeFinished = onDone,
        colors = SliderDefaults.colors(thumbColor = Ember, activeTrackColor = Blood, inactiveTrackColor = Line))

/** Подпись + ползунок в одной строке. */
@Composable
fun LabeledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Dim, fontSize = 12.sp, modifier = Modifier.width(96.dp))
        BSlider(value, onChange, range, Modifier.weight(1f))
    }
}

/** Заголовок панели + необязательные действия справа. */
@Composable
fun PanelBar(title: String, action: String? = null, onAction: () -> Unit = {}, action2: String? = null, onAction2: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Dim, fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1)
        if (action2 != null) { Text(action2, color = Ember, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable(onClick = onAction2).padding(6.dp)) }
        if (action != null) { Text(action, color = Ember, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable(onClick = onAction).padding(6.dp)) }
    }
}

private fun frac(x: Float) = x - floor(x)

/** Капающая кровь — фирменный элемент шапки. Медленно «стекает», остальное статично. */
@Composable
fun Drip(modifier: Modifier = Modifier, barHeight: Dp = 10.dp, maxDrip: Dp = 46.dp) {
    val phase by rememberInfiniteTransition(label = "drip").animateFloat(
        0f, 1f, infiniteRepeatable(tween(8000, easing = LinearEasing), RepeatMode.Restart), label = "p")
    Canvas(modifier.fillMaxWidth().height(barHeight + maxDrip)) {
        val bar = barHeight.toPx()
        drawRect(Brush.verticalGradient(listOf(Blood, BloodDeep), 0f, bar * 2), size = Size(size.width, bar))
        val n = 9
        for (i in 0 until n) {
            val cx = size.width * (i + 0.5f + 0.35f * sin(i * 12.9898f)) / n
            val base = 0.35f + 0.65f * frac(sin(i * 78.233f) * 43758.5f)
            val grow = base * (0.88f + 0.12f * sin(2f * PI.toFloat() * (phase + i * 0.13f)))
            val len = maxDrip.toPx() * grow
            val w = (5f + 4f * frac(sin(i * 3.7f) * 1000f)).dp.toPx()
            drawRoundRect(Blood, Offset(cx - w / 2, bar - 2f), Size(w, len + 2f), CornerRadius(w / 2))
            drawCircle(Blood, w * 0.85f, Offset(cx, bar + len))
            drawCircle(Ember.copy(alpha = 0.35f), w * 0.25f, Offset(cx - w * 0.2f, bar + len - w * 0.2f))
        }
    }
}

/** Маленькая пропорциональная рамка формата (как значки aspect в Quik). */
@Composable
fun RatioGlyph(r: Ratio, selected: Boolean) {
    val k = 22f / maxOf(r.w, r.h)
    Box(Modifier.size((r.w * k).dp, (r.h * k).dp).border(2.dp, if (selected) Bone else Dim, RoundedCornerShape(3.dp)))
}

@Composable
fun Fill(content: @Composable () -> Unit) = Box(Modifier.fillMaxSize().background(Ink)) { content() }
