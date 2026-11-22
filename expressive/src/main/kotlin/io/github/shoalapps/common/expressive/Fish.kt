@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.github.shoalapps.common.expressive

import android.animation.ValueAnimator
import androidx.compose.animation.core.LinearEasing
import androidx.compose.runtime.State
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.shoalapps.common.plugins.LoaderStyle
import io.github.shoalapps.common.plugins.LocalPlugins
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * Shoal's fish: the loaders every app shows while something loads, and the fish drawing the fish
 * seek bar shares. Everything is drawn in a Canvas from a clock that's only read while drawing, so
 * a loader never recomposes what's around it. With the phone's animations off, the fish hold still.
 */

/** Whether the phone allows animations (Settings › Accessibility › Remove animations). */
@Composable
fun rememberMotionAllowed(): Boolean = remember { ValueAnimator.areAnimatorsEnabled() }

/** Seconds since this was first shown, looping every ~16 minutes; null with animations off. */
@Composable
internal fun rememberSeconds(): State<Float>? {
    if (!rememberMotionAllowed()) return null
    val clock = rememberInfiniteTransition(label = "fish")
    return clock.animateFloat(0f, 1000f, infiniteRepeatable(tween(1_000_000, easing = LinearEasing)), label = "seconds")
}

/**
 * A little fish facing right, centred on [center], [r] half its body's length: forked tail, back
 * fin, body and eye. [wag] (-1..1) swings the tail; [puff] (0..1) rounds the body out, pufferfish
 * style. [path] is reused between frames.
 */
fun DrawScope.drawFish(path: Path, center: Offset, r: Float, body: Color, eye: Color, wag: Float = 0f, puff: Float = 0f) {
    val cx = center.x
    val cy = center.y
    val swing = wag * r * 0.35f
    path.reset()
    path.moveTo(cx - r * 0.75f, cy)
    path.quadraticTo(cx - r * 1.3f, cy - r * 0.2f + swing, cx - r * 1.65f, cy - r * 0.7f + swing)
    path.quadraticTo(cx - r * 1.4f, cy + swing, cx - r * 1.65f, cy + r * 0.7f + swing)
    path.quadraticTo(cx - r * 1.3f, cy + r * 0.2f + swing, cx - r * 0.75f, cy)
    path.close()
    path.moveTo(cx - r * 0.35f, cy - r * 0.55f)
    path.quadraticTo(cx - r * 0.1f, cy - r * 1.05f, cx + r * 0.35f, cy - r * 0.6f)
    path.close()
    drawPath(path, body)
    val h = r * (1.44f + 0.56f * puff)
    val w = r * (2f + 0.2f * puff)
    drawOval(body, Offset(cx - w / 2, cy - h / 2), Size(w, h))
    if (puff > 0.05f) {
        // Spines, as it puffs up.
        val spines = 10
        for (i in 0 until spines) {
            val a = i * 2f * PI.toFloat() / spines
            val from = Offset(cx + cos(a) * w / 2, cy + sin(a) * h / 2)
            val to = Offset(cx + cos(a) * (w / 2 + r * 0.35f * puff), cy + sin(a) * (h / 2 + r * 0.35f * puff))
            drawLine(body, from, to, r * 0.12f, StrokeCap.Round)
        }
    }
    drawCircle(eye, r * 0.2f, Offset(cx + r * 0.5f, cy - r * 0.18f))
}

/** A bubble: a thin ring with a highlight. */
fun DrawScope.drawBubble(center: Offset, radius: Float, color: Color) {
    drawCircle(color, radius, center, style = Stroke(maxOf(1f, radius * 0.22f)))
    drawCircle(color.copy(alpha = color.alpha * 0.9f), radius * 0.24f, Offset(center.x - radius * 0.35f, center.y - radius * 0.35f))
}

/**
 * The fish loader: a fish swimming round in a circle, chasing the bubbles it leaves. Use it
 * wherever Material's LoadingIndicator would go; [ShoalLoadingIndicator] picks between the two.
 */
@Composable
fun FishLoadingIndicator(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    eyeColor: Color = MaterialTheme.colorScheme.surface,
) {
    val seconds = rememberSeconds()
    val path = remember { Path() }
    Canvas(modifier.size(48.dp).semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate }) {
        val t = seconds?.value ?: 0.3f
        val c = Offset(size.width / 2, size.height / 2)
        val ring = size.minDimension * 0.3f
        val angle = t * 2f * PI.toFloat() / 1.5f
        // Bubbles trail behind, drifting outwards and fading.
        for (k in 1..4) {
            val a = angle - k * 0.62f
            val drift = ring + k * size.minDimension * 0.025f
            val b = Offset(c.x + cos(a) * drift, c.y + sin(a) * drift)
            drawBubble(b, size.minDimension * (0.028f + k * 0.012f), color.copy(alpha = (1f - k / 5f) * 0.8f))
        }
        val pos = Offset(c.x + cos(angle) * ring, c.y + sin(angle) * ring)
        // Facing along the circle (clockwise), its tail beating.
        rotate(Math.toDegrees(angle.toDouble()).toFloat() + 90f, pos) {
            drawFish(path, pos, size.minDimension * 0.15f, color, eyeColor, wag = sin(t * 14f))
        }
    }
}

/**
 * A fish linear progress bar. With [progress], a fish swims at the front of the water you've
 * filled; without it, it swims back and forth along the track.
 */
@Composable
fun FishLinearProgress(
    modifier: Modifier = Modifier,
    progress: (() -> Float)? = null,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    eyeColor: Color = MaterialTheme.colorScheme.surface,
) {
    val seconds = rememberSeconds()
    val path = remember { Path() }
    val wave = remember { Path() }
    val semantics = if (progress == null) Modifier.semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate }
    else Modifier.semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress().coerceIn(0f, 1f), 0f..1f) }
    Canvas(modifier.fillMaxWidth().height(16.dp).then(semantics)) {
        val t = seconds?.value ?: 0f
        val mid = size.height * 0.62f
        val stroke = 4.dp.toPx()
        val amp = if (seconds == null) 0f else 2.dp.toPx()
        val wl = 24.dp.toPx()
        fun y(x: Float) = mid + amp * sin((x / wl - t * 1.2f) * 2f * PI.toFloat())
        val r = 4.dp.toPx()
        val (from, to) = if (progress != null) {
            0f to progress().coerceIn(0f, 1f) * size.width
        } else {
            // Swims across and back, with a little water behind it.
            val p = (t / 1.8f) % 2f
            val head = (if (p < 1f) p else 2f - p) * (size.width + r * 4f) - r * 2f
            val len = size.width * 0.28f
            if (p < 1f) (head - len).coerceAtLeast(0f) to head.coerceIn(0f, size.width)
            else head.coerceIn(0f, size.width) to (head + len).coerceAtMost(size.width)
        }
        val gap = 4.dp.toPx()
        // Track either side of the water.
        if (from - gap > 0f) drawLine(trackColor, Offset(0f, mid), Offset(from - gap, mid), stroke, StrokeCap.Round)
        if (to + gap < size.width) drawLine(trackColor, Offset(to + gap, mid), Offset(size.width, mid), stroke, StrokeCap.Round)
        if (to > from) {
            wave.reset()
            wave.moveTo(from, y(from))
            var x = from
            val step = 2.dp.toPx()
            while (x < to) { x = (x + step).coerceAtMost(to); wave.lineTo(x, y(x)) }
            drawPath(wave, color, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        val backwards = progress == null && (t / 1.8f) % 2f >= 1f
        val fishX = if (backwards) from else to
        if (fishX > 0f && fishX < size.width + r) {
            val pos = Offset(fishX, y(fishX) - r * 0.9f)
            scale(if (backwards) -1f else 1f, 1f, pos) {
                drawFish(path, pos, r, color, eyeColor, wag = sin(t * 12f))
            }
        }
    }
}

/** The loader to show while something loads: the fish, or Material's shapes if a plugin says so. */
@Composable
fun ShoalLoadingIndicator(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    if (LocalPlugins.current.loader == LoaderStyle.EXPRESSIVE) LoadingIndicator(modifier, color = color)
    else FishLoadingIndicator(modifier, color = color)
}

/** A linear loader: the fish, or Material's wavy bar if a plugin says so. */
@Composable
fun ShoalLinearProgress(
    modifier: Modifier = Modifier,
    progress: (() -> Float)? = null,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.secondaryContainer,
) {
    if (LocalPlugins.current.loader == LoaderStyle.EXPRESSIVE) {
        if (progress != null) LinearWavyProgressIndicator(progress = progress, modifier = modifier, color = color, trackColor = trackColor)
        else LinearWavyProgressIndicator(modifier = modifier, color = color, trackColor = trackColor)
    } else {
        FishLinearProgress(modifier, progress, color, trackColor)
    }
}

/**
 * Pull-to-refresh, fish style: the fish turns as you pull and swims round once it's refreshing.
 * Material's shapes instead if the plugins say so. Same arguments as
 * PullToRefreshDefaults.LoadingIndicator.
 */
@Composable
fun ShoalPullToRefreshIndicator(
    state: androidx.compose.material3.pulltorefresh.PullToRefreshState,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier,
) {
    if (LocalPlugins.current.loader == LoaderStyle.EXPRESSIVE) {
        androidx.compose.material3.pulltorefresh.PullToRefreshDefaults.LoadingIndicator(state = state, isRefreshing = isRefreshing, modifier = modifier)
        return
    }
    androidx.compose.material3.pulltorefresh.PullToRefreshDefaults.IndicatorBox(
        state = state,
        isRefreshing = isRefreshing,
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.primaryContainer,
    ) {
        if (isRefreshing) {
            FishLoadingIndicator(Modifier.size(36.dp), color = MaterialTheme.colorScheme.onPrimaryContainer, eyeColor = MaterialTheme.colorScheme.primaryContainer)
        } else {
            val path = remember { Path() }
            val color = MaterialTheme.colorScheme.onPrimaryContainer
            val eye = MaterialTheme.colorScheme.primaryContainer
            Canvas(Modifier.size(36.dp)) {
                val f = state.distanceFraction.coerceIn(0f, 1.5f)
                val c = Offset(size.width / 2, size.height / 2)
                val ring = size.minDimension * 0.3f
                val angle = -PI.toFloat() / 2 + f * 2f * PI.toFloat() * 0.8f
                val pos = Offset(c.x + cos(angle) * ring, c.y + sin(angle) * ring)
                rotate(Math.toDegrees(angle.toDouble()).toFloat() + 90f, pos) {
                    drawFish(path, pos, size.minDimension * 0.15f, color.copy(alpha = f.coerceAtMost(1f)), eye)
                }
            }
        }
    }
}
