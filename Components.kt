package com.versionhunterx.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.versionhunterx.core.*
import kotlin.math.cos
import kotlin.math.sin

fun riskColor(r: RiskLevel) = when (r) {
    RiskLevel.SAFE -> Good; RiskLevel.LOW -> Good; RiskLevel.MEDIUM -> Warn
    RiskLevel.HIGH -> Bad; RiskLevel.UNKNOWN -> TextDim
}

fun formatSize(b: Long): String = when {
    b <= 0 -> ""
    b < 1024 * 1024 -> "${b / 1024} КБ"
    else -> "%.1f МБ".format(b / 1024.0 / 1024.0)
}

fun sourceColor(s: Source) = when (s) {
    Source.GITHUB -> Purple; Source.CODEBERG -> Cyan; Source.GITLAB -> Pink
    Source.FDROID -> Good; Source.GOOGLE_PLAY -> Warn
}

/** Анимированный радар — фирменный логотип. */
@Composable
fun RadarLogo(size: Dp = 120.dp) {
    val t = rememberInfiniteTransition(label = "radar")
    val angle by t.animateFloat(0f, 360f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "a")
    val pulse by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "p")
    Canvas(Modifier.size(size)) {
        val r = this.size.minDimension / 2
        val c = center
        for (k in 1..3) drawCircle(Cyan.copy(alpha = 0.45f), r * k / 3, c, style = Stroke(1.5.dp.toPx()))
        drawLine(Cyan.copy(alpha = 0.25f), Offset(c.x - r, c.y), Offset(c.x + r, c.y), 1.dp.toPx())
        drawLine(Cyan.copy(alpha = 0.25f), Offset(c.x, c.y - r), Offset(c.x, c.y + r), 1.dp.toPx())
        rotate(angle, c) {
            for (i in 0 until 22) {
                drawArc(Purple.copy(alpha = 0.55f * (1 - i / 22f)), -i * 3f - 3f, 3.6f, true,
                    Offset(c.x - r, c.y - r), Size(2 * r, 2 * r))
            }
            drawLine(Color.White, c, Offset(c.x + r, c.y), 2.5.dp.toPx(), StrokeCap.Round)
        }
        listOf(0.5f to -0.3f, -0.4f to 0.4f, 0.25f to 0.6f).forEachIndexed { i, (bx, by) ->
            val rr = (3 + 3 * (if (i % 2 == 0) pulse else 1 - pulse)).dp.toPx()
            drawCircle(Pink, rr, Offset(c.x + bx * r, c.y + by * r))
        }
    }
}

@Composable
fun GradientText(text: String, size: Int = 26) {
    Text(text, fontSize = size.sp, fontWeight = FontWeight.ExtraBold,
        style = MaterialTheme.typography.headlineMedium.copy(brush = BrandBrush, fontSize = size.sp, fontWeight = FontWeight.ExtraBold))
}

@Composable
fun AppAvatar(name: String, size: Dp = 48.dp) {
    val hue = (name.hashCode().rem(360) + 360) % 360
    val a = Color.hsv(hue.toFloat(), 0.55f, 0.95f); val b = Color.hsv(((hue + 60) % 360).toFloat(), 0.7f, 0.75f)
    Box(Modifier.size(size).clip(CircleShape).background(Brush.linearGradient(listOf(a, b))), contentAlignment = Alignment.Center) {
        Text(name.substringAfter('/').firstOrNull()?.uppercase() ?: "?", color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value / 2.2f).sp)
    }
}

@Composable
fun Pill(text: String, color: Color = Purple, filled: Boolean = false, onClick: (() -> Unit)? = null) {
    val m = Modifier.clip(RoundedCornerShape(50)).let { if (onClick != null) it.clickable { onClick() } else it }
    Surface(m, color = if (filled) color else color.copy(alpha = 0.16f), shape = RoundedCornerShape(50)) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 4.dp), color = if (filled) Color.White else color,
            fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun SoftCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val m = if (onClick != null) modifier.clickable { onClick() } else modifier
    Surface(m, shape = RoundedCornerShape(22.dp), color = Card1, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))) {
        Column(Modifier.padding(16.dp), content = content)
    }
}

@Composable
fun SectionTitle(text: String) = Text(text, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))

@Composable
fun GradientButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val bg = if (enabled) BrandBrush else Brush.linearGradient(listOf(Card2, Card2))
    Box(modifier.clip(RoundedCornerShape(16.dp)).background(bg).clickable(enabled = enabled) { onClick() }.padding(vertical = 14.dp, horizontal = 20.dp),
        contentAlignment = Alignment.Center) {
        Text(text, color = if (enabled) Color.White else TextDim, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** Круговая шкала безопасности. */
@Composable
fun RiskGauge(risk: RiskLevel, size: Dp = 150.dp) {
    val color = riskColor(risk)
    val target = when (risk) { RiskLevel.SAFE -> 1f; RiskLevel.LOW -> 0.8f; RiskLevel.MEDIUM -> 0.5f; RiskLevel.HIGH -> 0.2f; RiskLevel.UNKNOWN -> 0.05f }
    val p by animateFloatAsState(target, tween(1000, easing = FastOutSlowInEasing), label = "gauge")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = 14.dp.toPx()
            val tl = Offset(sw / 2, sw / 2); val sz = Size(this.size.width - sw, this.size.height - sw)
            drawArc(Color.White.copy(alpha = 0.08f), 135f, 270f, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round))
            drawArc(color, 135f, 270f * p, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${(p * 100).toInt()}%", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = color)
            Text(risk.label, fontSize = 13.sp, color = color, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun SkeletonCard() {
    val t = rememberInfiniteTransition(label = "sk")
    val a by t.animateFloat(0.25f, 0.6f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "a")
    Surface(Modifier.fillMaxWidth().height(96.dp), shape = RoundedCornerShape(22.dp), color = Card1) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(Card2.copy(alpha = a + 0.3f)))
            Spacer(Modifier.width(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.width(160.dp).height(14.dp).clip(RoundedCornerShape(6.dp)).background(Card2.copy(alpha = a + 0.3f)))
                Box(Modifier.width(240.dp).height(10.dp).clip(RoundedCornerShape(6.dp)).background(Card2.copy(alpha = a + 0.2f)))
            }
        }
    }
}

@Composable
fun EmptyState(title: String, text: String) {
    Column(Modifier.fillMaxWidth().padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        RadarLogo(110.dp)
        Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text(text, color = TextDim, fontSize = 14.sp)
    }
}
