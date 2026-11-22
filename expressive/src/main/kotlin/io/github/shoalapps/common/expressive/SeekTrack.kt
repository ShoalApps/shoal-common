package io.github.shoalapps.common.expressive

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.shoalapps.common.plugins.LocalPlugins
import io.github.shoalapps.common.plugins.SeekBarStyle
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.sin

/** The seek track's colours. [accent] colours the fish and bubbles; [eye] the fish's eyes. */
@Immutable
data class SeekTrackColors(val played: Color, val buffered: Color, val track: Color, val accent: Color, val eye: Color)

object SeekTrackDefaults {
    /** For a track on the app's surfaces. */
    @Composable
    fun colors() = MaterialTheme.colorScheme.let {
        SeekTrackColors(it.primary, it.primary.copy(alpha = 0.38f), it.primary.copy(alpha = 0.2f), it.tertiary, it.surface)
    }

    /** For a track over video: white tracks, the played part in [played]. */
    fun overVideo(played: Color, accent: Color = played) =
        SeekTrackColors(played, Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.25f), accent, Color.Black)
}

/**
 * A seek bar's track and thumb, drawn in the style the plugins pick ([style] overrides it). The
 * caller owns the gestures and lays anything else (chapters, segments) over the top. [playing]
 * lets the water move; [thick] is for while you're dragging. Draws only: reading the clock in the
 * Canvas means playback never recomposes the player.
 */
@Composable
fun SeekTrack(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    buffered: () -> Float = { 0f },
    playing: Boolean = true,
    thick: Boolean = false,
    colors: SeekTrackColors = SeekTrackDefaults.colors(),
    style: SeekBarStyle = LocalPlugins.current.seekBar,
    trackHeight: Dp = 4.dp,
    thumbRadius: Dp = 6.dp,
) {
    val animated = style != SeekBarStyle.CLASSIC
    val seconds = if (animated) rememberSeconds() else null
    val amplitude by animateFloatAsState(if (playing && !thick && seconds != null) 1f else 0f, label = "water")
    val grow by animateFloatAsState(if (thick) 1f else 0f, label = "thick")
    val fish = remember { Path() }
    val wave = remember { Path() }
    Canvas(modifier.clearAndSetSemantics {}) {
        val t = seconds?.value ?: 0f
        val h = (trackHeight.toPx() * (1f + 0.5f * grow))
        val mid = size.height / 2f
        val played = progress().coerceIn(0f, 1f) * size.width
        val buf = buffered().coerceIn(0f, 1f) * size.width
        val amp = amplitude * 3.dp.toPx()
        val wl = 30.dp.toPx()
        fun waveY(x: Float) = mid + amp * sin((x / wl - t * 1.4f) * 2f * PI.toFloat())

        // The rest: flat, in the track colour, the buffered part a little brighter.
        val gap = if (style == SeekBarStyle.CLASSIC || style == SeekBarStyle.BUBBLES) 0f else 4.dp.toPx() * amplitude
        val restFrom = played + gap
        if (restFrom < size.width) {
            roundBar(colors.track, restFrom, size.width, mid, h)
            if (buf > restFrom) roundBar(colors.buffered, restFrom, buf, mid, h)
        }
        if (played > 0f) when (style) {
            SeekBarStyle.CLASSIC, SeekBarStyle.BUBBLES -> roundBar(colors.played, 0f, played, mid, h)
            SeekBarStyle.WAVY, SeekBarStyle.FISH -> wavePath(wave, played, h, colors.played, ::waveY)
            SeekBarStyle.RAINBOW -> {
                val brush = Brush.linearGradient(
                    Rainbow, start = Offset(-t * 120f, 0f), end = Offset(-t * 120f + 160.dp.toPx(), 0f), tileMode = TileMode.Mirror,
                )
                wavePath(wave, played, h * 1.6f, null, ::waveY, brush)
            }
        }
        if (style == SeekBarStyle.BUBBLES && seconds != null) bubbles(t, played, mid, colors.accent)
        if (style == SeekBarStyle.FISH && seconds != null && amplitude > 0.1f) leapingFish(fish, t, played, amplitude, colors, ::waveY)

        val thumb = thumbRadius.toPx() * (1f + 0.5f * grow)
        val at = Offset(played, if (style == SeekBarStyle.CLASSIC || style == SeekBarStyle.BUBBLES) mid else waveY(played))
        if (style == SeekBarStyle.FISH) {
            // The thumb is a fish too, swimming towards where it's going.
            drawFish(fish, at, thumb * 1.1f, colors.played, colors.eye, wag = if (seconds != null) sin(t * 10f) * amplitude else 0f)
        } else {
            drawCircle(colors.played, thumb, at)
        }
    }
}

private val Rainbow = listOf(
    Color(0xFFFF5252), Color(0xFFFFA726), Color(0xFFFFEE58), Color(0xFF66BB6A), Color(0xFF42A5F5), Color(0xFFAB47BC),
)

private fun DrawScope.roundBar(color: Color, from: Float, to: Float, mid: Float, h: Float) {
    if (to <= from) return
    drawRoundRect(color, Offset(from, mid - h / 2), Size(to - from, h), CornerRadius(h / 2))
}

private fun DrawScope.wavePath(path: Path, to: Float, h: Float, color: Color?, y: (Float) -> Float, brush: Brush? = null) {
    path.reset()
    path.moveTo(0f, y(0f))
    var x = 0f
    val step = 2.dp.toPx()
    while (x < to) { x = (x + step).coerceAtMost(to); path.lineTo(x, y(x)) }
    val stroke = Stroke(h, cap = StrokeCap.Round, join = StrokeJoin.Round)
    if (brush != null) drawPath(path, brush, style = stroke) else drawPath(path, color!!, style = stroke)
}

/** Bubbles rising out of the played part, each from its own steady spot. */
private fun DrawScope.bubbles(t: Float, played: Float, mid: Float, color: Color) {
    if (played < 8.dp.toPx()) return
    val count = (played / 28.dp.toPx()).toInt().coerceIn(1, 8)
    for (i in 0 until count) {
        val period = 1.6f + (i % 3) * 0.45f
        val local = (t + i * 0.37f) / period
        val cycle = floor(local).toInt()
        val life = local - cycle
        val r = (((cycle * 7919 + i * 104729) % 1000 + 1000) % 1000) / 1000f
        val x = r * played + 2.dp.toPx() * sin(life * 9f + i)
        val y = mid - life * 16.dp.toPx()
        drawBubble(Offset(x, y), (1.4f + 1.6f * life).dp.toPx(), color.copy(alpha = (1f - life) * 0.85f))
    }
}

/**
 * Up to three fish take turns leaping out of the played water in arcs, tilting along their path,
 * with a splash as they leave and land. Only as many as the water has room for.
 */
private fun DrawScope.leapingFish(path: Path, t: Float, played: Float, amplitude: Float, colors: SeekTrackColors, waveY: (Float) -> Float) {
    val span = 30.dp.toPx()
    val height = 13.dp.toPx() * amplitude
    val room = (played / (span * 2.2f)).toInt().coerceAtMost(3)
    for (slot in 0 until room) {
        val period = 3.1f + slot * 0.7f
        val local = (t + slot * 1.3f) / period
        val cycle = floor(local).toInt()
        val phase = local - cycle
        val jump = 0.42f
        val r = (((cycle * 7919 + slot * 104729) % 1000 + 1000) % 1000) / 1000f
        val lane = played / room
        val start = slot * lane + r * (lane - span).coerceAtLeast(0f)
        fun splash(x: Float, k: Float) {
            for (d in -1..1) {
                val dx = d * 4.dp.toPx() * (0.6f + k)
                val dy = -6.dp.toPx() * k * (1f - k) * 4f * (if (d == 0) 1.2f else 0.8f)
                drawCircle(colors.played.copy(alpha = (1f - k) * 0.8f), 1.6.dp.toPx() * (1f - k * 0.5f), Offset(x + dx, waveY(x) + dy))
            }
        }
        if (phase < jump) {
            val p = phase / jump
            val x = start + span * p
            val y = waveY(x) - height * 4f * p * (1f - p)
            val dy = (waveY(x + 1f) - waveY(x)) * span - height * 4f * (1f - 2f * p)
            val angle = Math.toDegrees(atan2(dy.toDouble(), span.toDouble())).toFloat()
            if (p < 0.25f) splash(start, p / 0.25f)
            rotate(angle, Offset(x, y)) { drawFish(path, Offset(x, y), 4.5.dp.toPx(), colors.accent, colors.eye, wag = sin(t * 16f)) }
        } else if (phase < jump + 0.12f) {
            splash(start + span, (phase - jump) / 0.12f)
        }
    }
}
