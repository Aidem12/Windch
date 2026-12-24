@file:OptIn(ExperimentalFoundationApi::class)

package io.github.aidem12.caratulas

import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/* The motion of WavesApp: every button dips and springs back, lists rise in, icons turn into the new one. */

/** cubic-bezier(.2, .8, .2, 1): the easing for things coming in. */
val EaseOut = CubicBezierEasing(.2f, .8f, .2f, 1f)

/** The curve of sheets and pushed pages: a quick start that glides a long way into place (cubic-bezier(.32, .72, 0, 1)). */
val EaseSheet = CubicBezierEasing(.32f, .72f, 0f, 1f)

/**
 * Tap and long press. The item dips while the finger is on it and springs back past its size when let
 * go; a quick tap still plays the whole dip, so every tap shows. `glow` also lights it up while pressed.
 * A long press gives a little vibration, like the menus of the system. `shape` clips the item (and its
 * glow) so it keeps its rounded corners while it dips.
 */
fun Modifier.pressable(
    onLongClick: (() -> Unit)? = null,
    scale: Float = .94f,
    glow: Boolean = false,
    shape: Shape? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val size = remember { Animatable(1f) }
    val light = remember { Animatable(0f) }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(source) {
        source.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    launch { size.animateTo(scale, tween(120, easing = EaseOut)) }
                    if (glow) launch { light.animateTo(1f, tween(90)) }
                }
                is PressInteraction.Release -> {
                    launch {
                        // Let go before the dip showed (a quick tap): dip first, then spring back.
                        if (size.value > 1f - (1f - scale) * .6f) size.animateTo(scale, tween(90, easing = EaseOut))
                        size.animateTo(1f, spring(dampingRatio = .42f, stiffness = 520f))
                    }
                    if (glow) launch { light.animateTo(1f, tween(60)); light.animateTo(0f, tween(380)) }
                }
                is PressInteraction.Cancel -> {
                    launch { size.animateTo(1f, spring(dampingRatio = .7f, stiffness = 520f)) }
                    if (glow) launch { light.animateTo(0f, tween(250)) }
                }
            }
        }
    }
    this
        .graphicsLayer {
            scaleX = size.value
            scaleY = size.value
            if (shape != null) { this.shape = shape; clip = true }
        }
        .then(if (glow) Modifier.drawBehind { if (light.value > 0f) drawRect(Color.White.copy(alpha = .09f * light.value)) } else Modifier)
        .combinedClickable(
            interactionSource = source,
            indication = null,
            enabled = enabled,
            onLongClick = onLongClick?.let { menu -> { haptics.performHapticFeedback(HapticFeedbackType.LongPress); menu() } },
            onClick = onClick,
        )
}

/** When the page on screen appeared (uptime in ms): only what shows then rises in, not rows scrolled to later. */
val LocalEnter = staticCompositionLocalOf { 0L }

private const val ENTER_WINDOW = 650L

/** Marks the start of a page for [enter]: its content rises in one item after the other. */
@Composable
fun EnterPage(content: @Composable () -> Unit) {
    val start = remember { SystemClock.uptimeMillis() }
    CompositionLocalProvider(LocalEnter provides start, content = content)
}

/**
 * The item rises a little and fades in, `index` steps of `step` ms after the page appeared (wv-enter);
 * `pop` also grows it from a bit smaller (the covers, wv-cover-in).
 */
fun Modifier.enter(index: Int = 0, step: Int = 35, distance: Dp = 22.dp, pop: Boolean = false, duration: Int = 600): Modifier = composed {
    val start = LocalEnter.current
    val fresh = remember { start != 0L && SystemClock.uptimeMillis() - start < ENTER_WINDOW }
    if (!fresh) return@composed this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay((index.coerceIn(0, 16) * step).toLong())
        progress.animateTo(1f, tween(duration, easing = EaseOut))
    }
    val grow = remember { Animatable(if (pop) .86f else .97f) }
    LaunchedEffect(Unit) {
        delay((index.coerceIn(0, 16) * step).toLong())
        grow.animateTo(1f, spring(dampingRatio = if (pop) .62f else .8f, stiffness = 220f))
    }
    graphicsLayer {
        alpha = progress.value
        translationY = if (pop) 0f else (1f - progress.value) * distance.toPx()
        scaleX = grow.value
        scaleY = grow.value
    }
}

/** The icon turns into the new one: the old one shrinks away, the new one grows in with a little turn (wv-swap). */
@Composable
fun <T> Swap(value: T, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    AnimatedContent(
        value, modifier,
        transitionSpec = {
            (scaleIn(spring(dampingRatio = .5f, stiffness = 600f), initialScale = .5f) + fadeIn(tween(180))) togetherWith
                (scaleOut(tween(150), targetScale = .5f) + fadeOut(tween(120))) using SizeTransform(clip = false)
        },
        contentAlignment = Alignment.Center,
        label = "swap",
    ) { shown ->
        val turn by transition.animateFloat(transitionSpec = { spring(dampingRatio = .5f, stiffness = 500f) }, label = "turn") {
            if (it == EnterExitState.Visible) 0f else -30f
        }
        Box(Modifier.graphicsLayer { rotationZ = turn }, contentAlignment = Alignment.Center) { content(shown) }
    }
}
