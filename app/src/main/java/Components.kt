package io.github.aidem12.caratulas

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A gray rounded button with red text: Play and Shuffle on albums. `busy` makes it breathe (refreshing). */
@Composable
fun Pill(text: String, icon: ImageVector?, modifier: Modifier = Modifier, enabled: Boolean = true, busy: Boolean = false, onClick: () -> Unit) {
    val alpha by animateFloatAsState(if (enabled) 1f else .45f, tween(250), label = "enabled")
    val breathe = rememberInfiniteTransition(label = "busy")
    val pulse by breathe.animateFloat(0f, 1f, infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "pulse")
    Row(
        modifier.heightIn(min = 46.dp).pressable(scale = .95f) { if (enabled) onClick() }
            .clip(RoundedCornerShape(12.dp))
            .drawBehind { drawRect(if (busy) Palette.Fill.copy(alpha = Palette.Fill.alpha + .21f * pulse) else Palette.Fill) }
            .padding(horizontal = 18.dp).graphicsLayer { this.alpha = alpha },
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = Palette.Accent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = Palette.Accent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/**
 * A plain icon button. It dips when tapped. `flow` (+1 right, −1 left) makes the icon run off that way
 * and come back in from the other side.
 */
@Composable
fun IconTap(
    icon: ImageVector,
    label: String,
    size: Dp = 24.dp,
    tint: Color = Color.White,
    modifier: Modifier = Modifier,
    flow: Int = 0,
    onClick: () -> Unit,
) {
    val shift = remember { Animatable(0f) }
    val seen = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val tintNow by animateColorAsState(tint, tween(250), label = "tint")
    Box(
        modifier.size(size + 20.dp).pressable(scale = .8f) {
            onClick()
            if (flow != 0) scope.launch {
                launch { seen.animateTo(0f, tween(130)); seen.animateTo(1f, tween(260, delayMillis = 20)) }
                shift.animateTo(flow * 18f, tween(140, easing = EaseOut))
                shift.snapTo(-flow * 14f)
                shift.animateTo(0f, spring(dampingRatio = .6f, stiffness = 300f))
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = tintNow,
            modifier = Modifier.size(size).graphicsLayer { translationX = shift.value * density; alpha = seen.value })
    }
}

/**
 * Tabs with a thumb that slides to the chosen one and overshoots a little; the labels fade to white.
 * With `position` (pages being swiped) the thumb follows the pages exactly instead.
 */
@Composable
fun Segmented(items: List<String>, selected: Int, modifier: Modifier = Modifier, position: (() -> Float)? = null, onSelect: (Int) -> Unit) {
    BoxWithConstraints(modifier.clip(RoundedCornerShape(10.dp)).background(Palette.Fill).padding(2.dp)) {
        val width = maxWidth / items.size
        val animated = animateDpAsState(width * selected, spring(dampingRatio = .62f, stiffness = Spring.StiffnessMediumLow), label = "thumb")
        val last = (items.size - 1).toFloat()
        // Read while placing and drawing only: following a swipe redraws the thumb, nothing else.
        Box(Modifier.offset {
            val at = position?.invoke()?.coerceIn(0f, last)
            IntOffset((if (at != null) width * at else animated.value).roundToPx(), 0)
        }.width(width).height(32.dp)
            .graphicsLayer {
                // The thumb stretches a little while it travels between two tabs.
                val between = position?.invoke()?.let { abs(it - Math.round(it)) * 2f } ?: 0f
                scaleX = 1f + .08f * between; scaleY = 1f - .06f * between
            }
            .clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = .28f)))
        Row(Modifier.fillMaxWidth()) {
            items.forEachIndexed { index, item ->
                val color by animateColorAsState(if (index == selected) Color.White else Color.White.copy(alpha = .7f), tween(250), label = "label")
                Box(Modifier.weight(1f).height(32.dp).pressable(scale = .92f) { onSelect(index) }, contentAlignment = Alignment.Center) {
                    Text(item, color = color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/**
 * "‹ Carátulas": the way back at the top of albums and playlists. It comes in after the page with the
 * chevron leading (wv-back-in); pressed, it dips and the chevron leans back.
 */
@Composable
fun BackRow(label: String, hidden: Boolean = false, onBack: () -> Unit) {
    val row = remember { Animatable(0f) }
    val chevron = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { delay(120); row.animateTo(1f, tween(500, easing = EaseOut)) }
        launch { delay(200); chevron.animateTo(1f, spring(dampingRatio = .5f, stiffness = 300f)) }
    }
    var leaning by remember { mutableStateOf(false) }
    val lean by animateFloatAsState(if (leaning) 1f else 0f, spring(dampingRatio = .45f, stiffness = 500f), label = "lean")
    Row(
        Modifier.padding(start = 4.dp, top = 4.dp, bottom = 4.dp)
            .graphicsLayer {
                // Hidden (gesture navigation): it keeps its room, so the page looks and moves the same.
                alpha = if (hidden) 0f else row.value
                translationX = (1f - row.value) * 22.dp.toPx()
                val scale = 1f - .04f * lean
                scaleX = scale; scaleY = scale
            }
            .clip(RoundedCornerShape(10.dp))
            .then(if (hidden) Modifier.clearAndSetSemantics {} else Modifier.pointerInput(Unit) {
                detectTapGestures(onPress = { leaning = true; tryAwaitRelease(); leaning = false }, onTap = { onBack() })
            })
            .padding(end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.ChevronLeft, contentDescription = tr("Atrás", "Back"), tint = Palette.Accent,
            modifier = Modifier.size(30.dp).graphicsLayer {
                alpha = chevron.value.coerceIn(0f, 1f)
                translationX = (1f - chevron.value) * 14.dp.toPx() - lean * 5.dp.toPx()
            })
        Text(label, color = Palette.Accent, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.graphicsLayer { translationX = -lean * 2.dp.toPx() })
    }
}

/** A gray note box (empty library, hints). */
@Composable
fun Note(text: String, modifier: Modifier = Modifier) {
    Text(text, color = Color.White, fontSize = 15.sp, lineHeight = 21.sp,
        modifier = modifier.enter().fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = .07f)).padding(16.dp))
}

