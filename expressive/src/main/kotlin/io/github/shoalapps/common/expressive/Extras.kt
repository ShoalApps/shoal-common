package io.github.shoalapps.common.expressive

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import io.github.shoalapps.common.plugins.Extra
import io.github.shoalapps.common.plugins.LocalPlugins
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * The silly plugins. Each one does nothing unless it's switched on, and nothing with the phone's
 * animations off. None of them ever takes a touch away from what's underneath.
 */

private class TapBubble(val at: Offset, val seed: Int) { val life = Animatable(0f) }

/**
 * Wrap an app's content: with Bubbly taps on, every tap lets a small bubble rise from your
 * finger. Only watches touches, never consumes them.
 */
@Composable
fun BubblyTaps(content: @Composable () -> Unit) {
    val on = LocalPlugins.current.has(Extra.BUBBLE_TAPS) && rememberMotionAllowed()
    if (!on) { content(); return }
    val bubbles = remember { mutableStateListOf<TapBubble>() }
    val scope = rememberCoroutineScope()
    val color = MaterialTheme.colorScheme.primary
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            var n = 0
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val b = TapBubble(down.position, n++)
                if (bubbles.size < 12) bubbles += b
                scope.launch {
                    b.life.animateTo(1f, tween(1100, easing = LinearEasing))
                    bubbles -= b
                }
            }
        },
    ) {
        content()
        Canvas(Modifier.fillMaxSize().clearAndSetSemantics {}) {
            for (b in bubbles) {
                val life = b.life.value
                val x = b.at.x + 6.dp.toPx() * sin(life * 8f + b.seed)
                val y = b.at.y - 70.dp.toPx() * life
                drawBubble(Offset(x, y), (5f + 5f * life).dp.toPx(), color.copy(alpha = (1f - life) * 0.7f))
            }
        }
    }
}

/**
 * With Puffer likes on, a button puffs up with spines when [liked] turns on, then settles.
 * Put it on the like button's icon.
 */
@Composable
fun Modifier.pufferPop(liked: Boolean): Modifier {
    val on = LocalPlugins.current.has(Extra.PUFFER_LIKES) && rememberMotionAllowed()
    val puff = remember { Animatable(0f) }
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(liked, on) {
        // Not when the screen first shows something you liked earlier: only when you tap.
        if (first[0]) { first[0] = false; return@LaunchedEffect }
        if (on && liked) {
            puff.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
            puff.animateTo(0f, spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow))
        }
    }
    if (!on) return this
    val color = MaterialTheme.colorScheme.primary
    return this
        .drawBehind {
            val p = puff.value
            if (p < 0.02f) return@drawBehind
            val c = Offset(size.width / 2, size.height / 2)
            val inner = size.minDimension * 0.55f
            for (i in 0 until 12) {
                val a = i * 2f * PI.toFloat() / 12
                drawLine(
                    color.copy(alpha = p),
                    Offset(c.x + cos(a) * inner, c.y + sin(a) * inner),
                    Offset(c.x + cos(a) * (inner + size.minDimension * 0.3f * p), c.y + sin(a) * (inner + size.minDimension * 0.3f * p)),
                    2.dp.toPx(), StrokeCap.Round,
                )
            }
        }
        .graphicsLayer {
            val s = 1f + 0.45f * puff.value
            scaleX = s; scaleY = s
        }
}

/**
 * With Aquarium on, fish swim slowly through this space and bubbles rise: put it behind empty
 * pages ("No videos yet"). Draws nothing otherwise.
 */
@Composable
fun Aquarium(modifier: Modifier = Modifier, fish: Int = 4) {
    if (!LocalPlugins.current.has(Extra.AQUARIUM)) return
    val seconds = rememberSeconds()
    val path = remember { Path() }
    val scheme = MaterialTheme.colorScheme
    val colors = listOf(scheme.primary, scheme.tertiary, scheme.secondary)
    Canvas(modifier.fillMaxSize().clearAndSetSemantics {}) {
        val t = seconds?.value ?: 7f
        for (i in 0 until fish) {
            val speed = 0.035f + 0.015f * (i % 3)
            val r = (12 + 5 * (i % 3)).dp.toPx() / 2
            val lane = size.height * (0.2f + 0.6f * ((i * 0.618f) % 1f))
            val span = size.width + r * 6
            val left = i % 2 == 1
            val p = ((t * speed + i * 0.29f) % 1f) * span - r * 3
            val x = if (left) size.width - p else p
            val y = lane + 8.dp.toPx() * sin(t * 0.9f + i * 1.7f)
            val c = Offset(x, y)
            scale(if (left) -1f else 1f, 1f, c) {
                drawFish(path, c, r, colors[i % colors.size].copy(alpha = 0.32f), scheme.surface.copy(alpha = 0.6f), wag = sin(t * 6f + i))
            }
        }
        for (i in 0 until 6) {
            val life = ((t * 0.12f + i * 0.17f) % 1f)
            val x = size.width * ((i * 0.37f + 0.1f) % 1f) + 5.dp.toPx() * sin(life * 10f + i)
            val y = size.height * (1f - life)
            drawBubble(Offset(x, y), (3f + 3f * life).dp.toPx(), scheme.primary.copy(alpha = 0.25f * (1f - life)))
        }
    }
}
