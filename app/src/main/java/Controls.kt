package io.github.aidem12.caratulas

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlin.math.abs

/** WavesApp's bar: it is dragged from where it was, never jumps under the finger, and leaves up and down to the page. */
@Composable
fun Bar(value: Float, label: String, modifier: Modifier = Modifier, track: Brush? = null, onChange: (Float) -> Unit) {
    val current by rememberUpdatedState(value.coerceIn(0f, 1f))
    val change by rememberUpdatedState(onChange)
    var touching by remember { mutableStateOf(false) }
    val grow by animateFloatAsState(if (touching) 1f else 0f, spring(dampingRatio = .55f, stiffness = 380f), label = "grow")
    Box(modifier.fillMaxWidth().height(34.dp)
        .semantics { contentDescription = label; progressBarRangeInfo = ProgressBarRangeInfo(current, 0f..1f); setProgress { change(it.coerceIn(0f, 1f)); true } }
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val width = size.width.toFloat().coerceAtLeast(1f)
                val start = current
                var moved = false
                touching = true
                while (true) {
                    val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!moved && c.isConsumed) break                 // the page is scrolling
                    if (!c.pressed) { if (!moved) change((down.position.x / width).coerceIn(0f, 1f)); break }
                    val dx = c.position.x - down.position.x
                    if (!moved && abs(dx) > viewConfiguration.touchSlop) moved = true
                    if (moved) { c.consume(); change((start + dx / width).coerceIn(0f, 1f)) }
                }
                touching = false
            }
        }, contentAlignment = Alignment.CenterStart) {
        val thick = 6.dp + 6.dp * grow
        if (track != null) {
            Box(Modifier.fillMaxWidth().height(14.dp).clip(CircleShape).background(track))
            Row(Modifier.fillMaxWidth()) {
                if (current > 0f) Box(Modifier.weight(current.coerceAtLeast(.0001f)))
                Box(Modifier.size(24.dp).clip(CircleShape).background(Color.White).border(3.dp, Color.Black.copy(alpha = .35f), CircleShape))
                if (current < 1f) Box(Modifier.weight((1f - current).coerceAtLeast(.0001f)))
            }
        } else Box(Modifier.fillMaxWidth().height(thick).clip(CircleShape).background(Color.White.copy(alpha = .25f))) {
            Box(Modifier.fillMaxWidth(current).fillMaxHeight().background(Color.White.copy(alpha = .85f)))
        }
    }
}

/** A name, its value, and a bar between two limits. */
@Composable
fun Slide(label: String, value: Float, range: ClosedFloatingPointRange<Float>, shown: String, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row { Text(label, fontSize = 15.sp, modifier = Modifier.weight(1f)); Text(shown, color = Palette.Sub, fontSize = 15.sp) }
        val span = range.endInclusive - range.start
        Bar((value - range.start) / span, label) { onChange(range.start + span * it) }
    }
}

@Composable
fun Toggle(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(on, remember { MutableInteractionSource() }, null, role = Role.Switch, onValueChange = onChange), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Switch(on, null, colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF34C759), checkedThumbColor = Color.White))
    }
}

@Composable
fun <T> Chips(items: List<T>, selected: T?, label: (T) -> String, follow: Boolean = false, onSelect: (T) -> Unit) {
    // Moves only as far as needed to see the chosen one, when it was chosen somewhere else.
    val seen = remember { BringIntoViewRequester() }
    if (follow) LaunchedEffect(selected) { seen.bringIntoView() }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (item in items) {
            val on = item == selected
            Text(label(item), color = if (on) Color.Black else Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                modifier = (if (follow && on) Modifier.bringIntoViewRequester(seen) else Modifier).pressable(scale = .92f) { onSelect(item) }.clip(CircleShape).background(if (on) Color.White else Palette.Fill).padding(horizontal = 16.dp, vertical = 9.dp))
        }
    }
}

private val colors = listOf(WHITE, 0xFF8FDCFF.toInt(), 0xFF0A84FF.toInt(), 0xFF30D158.toInt(), 0xFFFFD60A.toInt(), 0xFFFF9F0A.toInt(), 0xFFFA2D48.toInt(), 0xFFFF7EB6.toInt(),
    0xFFBF5AF2.toInt(), 0xFFE2C9A6.toInt(), 0xFFB9B6AD.toInt(), GRAY, 0xFF0A2A5A.toInt(), BLACK)

@Composable
fun Colors(label: String, value: Int, onChange: (Int) -> Unit) {
    var mixing by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Text(label, fontSize = 15.sp)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // The rainbow comes first and wears the ring when the color is none of the others.
            Swatch(Modifier.background(Brush.sweepGradient(rainbow)), value !in colors, tr("Otro color", "Custom color")) { mixing = true }
            for (c in colors) Swatch(Modifier.background(Color(c)), c == value, "Color ${"%06x".format(c and 0xFFFFFF)}") { onChange(c) }
        }
    }
    if (mixing) Mixer(value, onDismiss = { mixing = false }) { mixing = false; onChange(it) }
}

private val rainbow = (0..6).map { Color.hsv(it * 60f % 360f, 1f, 1f) }

@Composable
fun Swatch(fill: Modifier, on: Boolean, label: String, onClick: () -> Unit) {
    Box(Modifier.size(38.dp).pressable(scale = .85f, onClick = onClick).semantics { contentDescription = label }
        .border(if (on) 3.dp else 1.dp, if (on) Color.White else Color.White.copy(alpha = .25f), CircleShape).padding(if (on) 5.dp else 1.dp).clip(CircleShape).then(fill))
}

/** Any color: its hue, how strong and how light it is. */
@Composable
private fun Mixer(value: Int, onDismiss: () -> Unit, onDone: (Int) -> Unit) {
    val start = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(value, it) } }
    var h by remember { mutableFloatStateOf(start[0] / 360f) }
    var s by remember { mutableFloatStateOf(start[1]) }
    var v by remember { mutableFloatStateOf(start[2]) }
    val hue = (h * 360f).coerceIn(0f, 359.9f)
    val mixed = Color.hsv(hue, s, v)
    Sheet(onDismiss) {
        Text(tr("Otro color", "Custom color"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Box(Modifier.padding(vertical = 14.dp).fillMaxWidth().height(56.dp).clip(RoundedCornerShape(12.dp)).background(mixed))
        Text(tr("Tono", "Hue"), fontSize = 15.sp); Bar(h, tr("Tono", "Hue"), track = Brush.horizontalGradient(rainbow)) { h = it }
        Text(tr("Intensidad", "Saturation"), fontSize = 15.sp); Bar(s, tr("Intensidad", "Saturation"), track = Brush.horizontalGradient(listOf(Color.hsv(hue, 0f, v), Color.hsv(hue, 1f, v)))) { s = it }
        Text(tr("Brillo", "Brightness"), fontSize = 15.sp); Bar(v, tr("Brillo", "Brightness"), track = Brush.horizontalGradient(listOf(Color.Black, Color.hsv(hue, s, 1f)))) { v = it }
        Buttons(tr("Usar", "Use"), onDismiss) { onDone(android.graphics.Color.HSVToColor(floatArrayOf(hue, s, v))) }
    }
}

@Composable
private fun Sheet(onDismiss: () -> Unit, content: @Composable () -> Unit) = Dialog(onDismiss) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Palette.Surface).padding(20.dp)) { content() }
}

@Composable
private fun Buttons(ok: String, onDismiss: () -> Unit, onOk: () -> Unit) = Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Pill(tr("Cancelar", "Cancel"), null, Modifier.weight(1f), onClick = onDismiss)
    Pill(ok, null, Modifier.weight(1f), onClick = onOk)
}

@Composable
fun Question(title: String, body: String, ok: String, onDismiss: () -> Unit, onOk: () -> Unit) = Sheet(onDismiss) {
    Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    Text(body, color = Palette.Sub, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 8.dp))
    Buttons(ok, onDismiss, onOk)
}

/** The deleted faces, to bring back one or all of them. */
@Composable
fun RestoreQuestion(gone: List<Face>, onDismiss: () -> Unit, onRestore: (List<Face>) -> Unit) = Sheet(onDismiss) {
    Text(tr("Recuperar carátulas borradas", "Restore deleted faces"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
    Text(tr("Vuelven como venían con la app, al principio de tus carátulas.", "They come back as they came with the app, at the top of your faces."), color = Palette.Sub, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 8.dp, bottom = 12.dp))
    Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (f in gone) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(f.name, fontSize = 16.sp, modifier = Modifier.weight(1f))
            Pill(tr("Recuperar", "Restore"), Icons.Undo) { onRestore(listOf(f)) }
        }
    }
    Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Pill(tr("Cerrar", "Close"), null, Modifier.weight(1f), onClick = onDismiss)
        if (gone.size > 1) Pill(tr("Recuperar todas", "Restore all"), null, Modifier.weight(1f)) { onRestore(gone) }
    }
}

@Composable
fun NameQuestion(name: String, onDismiss: () -> Unit, onOk: (String) -> Unit) = Sheet(onDismiss) {
    var text by remember { mutableStateOf(name) }
    Text(tr("Nombre", "Name"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
    BasicTextField(text, { text = it.take(30) }, singleLine = true, textStyle = TextStyle(Color.White, 17.sp), cursorBrush = SolidColor(Palette.Accent),
        modifier = Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Palette.Fill).padding(14.dp))
    Buttons(tr("Guardar", "Save"), onDismiss) { if (text.isNotBlank()) onOk(text.trim()) }
}

@Composable
fun AddTile(modifier: Modifier, onClick: () -> Unit) = Box(modifier.pressable(scale = .92f, onClick = onClick).clip(RoundedCornerShape(12.dp)).background(Palette.Fill), contentAlignment = Alignment.Center) {
    Icon(Icons.Add, tr("Elegir una foto del teléfono", "Pick a photo from phone"), tint = Palette.Accent, modifier = Modifier.size(28.dp))
}
