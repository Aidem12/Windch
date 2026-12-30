package io.github.aidem12.caratulas

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Way(private val words: Two) { Auto(Two("Automático", "Automatic")), Light(Two("Por luz", "By brightness")), Hand(Two("A mano", "By hand")); val label get() = words.now }

/** The time behind what is in the photo: whether, and how that is told apart. */
@Composable
fun DepthControls(b: Background, hidden: Float, set: (Background) -> Unit) {
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(b); val update by rememberUpdatedState(set)
    var busy by remember { mutableStateOf(false) }
    var trouble by remember { mutableStateOf<String?>(null) }
    var painting by remember { mutableStateOf(false) }
    val level = b.front.removePrefix("light:").toFloatOrNull()
    fun auto() {
        if (busy) return
        busy = true; trouble = null
        scope.launch {
            val photo = latest.photo
            try {
                val shape = withContext(Studio.drawing) { Studio.painter.picture(photo) }?.let { Subject.find(it) }
                if (shape == null) trouble = tr("No distingo a nadie ni nada en primer plano. Prueba «Por luz» o «A mano».", "Can't distinguish anyone or anything in the foreground. Try \"By brightness\" or \"By hand\".")
                else { val name = Studio.keep(shape); if (latest.photo == photo) update(latest.copy(front = name, depth = true)) }
            } catch (e: IllegalStateException) { trouble = e.message } finally { busy = false }
        }
    }
    Toggle(tr("La hora detrás de la imagen", "Time behind the image"), b.depth) { on -> set(b.copy(depth = on)); if (on && b.fill == Fill.Photo && b.front.isEmpty()) auto() }
    if (!b.depth) return
    if (b.fill == Fill.Photo) {
        Chips(Way.entries, if (busy || b.front.isEmpty()) Way.Auto else if (level != null) Way.Light else null, { it.label }) {
            trouble = null
            when (it) { Way.Auto -> auto(); Way.Light -> set(b.copy(front = "light:0.35")); Way.Hand -> painting = true }
        }
        if (level == null) Text(tr("«Automático» lo hace un componente de Google dentro del teléfono: la foto no se envía, aunque Google puede recibir estadísticas de uso.", "\"Automatic\" is handled by a Google component on the phone: the photo is not sent, though Google may receive usage statistics."), color = Palette.Sub, fontSize = 13.sp, lineHeight = 18.sp)
        if (busy) Text(tr("Buscando qué hay en primer plano…", "Looking for what's in the foreground…"), color = Palette.Sub, fontSize = 14.sp)
        trouble?.let { Text(it, color = Color(0xFFFFD60A), fontSize = 14.sp, lineHeight = 20.sp) }
        if (level != null) {
            Slide(tr("Lo más claro que", "Brighter than"), level, .03f..0.97f, "${(level * 100).toInt()} %") { set(b.copy(front = "light:%.2f".format(java.util.Locale.US, it))) }
            Text(tr("Todo lo más claro que este punto tapa la hora. Va bien con planetas, lunas y objetos sobre fondo oscuro.", "Everything brighter than this point covers the time. Works well with planets, moons, and objects on dark backgrounds."), color = Palette.Sub, fontSize = 14.sp, lineHeight = 20.sp)
        }
    }
    if (hidden > .45f) Text(tr("La imagen tapa más o menos el ${(hidden * 100).toInt()} % de la hora: puede costar leerla.", "The image covers about ${(hidden * 100).toInt()}% of the time: it may be hard to read."), color = Color(0xFFFFD60A), fontSize = 14.sp, lineHeight = 20.sp)
    if (painting) ShapePainter(b, onDismiss = { painting = false }) { name -> painting = false; update(latest.copy(front = name, depth = true)) }
}

/** The finger paints what is in front; two fingers bring the photo closer. The strokes are kept in the photo's own points, so they follow it when it is moved. */
@Composable
private fun ShapePainter(b: Background, onDismiss: () -> Unit, onDone: (String) -> Unit) = Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
    val scope = rememberCoroutineScope()
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var shape by remember { mutableStateOf<Bitmap?>(null) }
    var adding by remember { mutableStateOf(true) }
    var brush by remember { mutableFloatStateOf(30f) }
    var strokes by remember { mutableIntStateOf(0) }
    // How close it is seen, and where the corner of the screen of the watch falls, in its own points.
    var near by remember { mutableFloatStateOf(1f) }
    var at by remember { mutableStateOf(Offset.Zero) }
    val before = remember { mutableStateListOf<Bitmap>() }
    /** Closer or farther with the point c still under the finger, moved by d. */
    fun look(c: Offset, d: Offset, k: Float) {
        val z = (near * k).coerceIn(1f, CLOSEST)
        val o = c - (c - d - at) * (z / near)
        near = z; at = Offset(o.x.coerceIn(FACE_W * (1 - z), 0f), o.y.coerceIn(FACE_H * (1 - z), 0f))
    }
    fun back() { val old = before.removeLastOrNull() ?: return; Canvas(shape ?: return).apply { drawColor(0, PorterDuff.Mode.CLEAR); drawBitmap(old, 0f, 0f, Paint().apply { color = BLACK }) }; strokes++ }
    LaunchedEffect(Unit) {
        withContext(Studio.drawing) {
            val p = Studio.painter.picture(b.photo) ?: return@withContext
            val k = minOf(1f, 1400f / maxOf(p.width, p.height))
            val s = Bitmap.createBitmap(maxOf(1, (p.width * k).toInt()), maxOf(1, (p.height * k).toInt()), Bitmap.Config.ARGB_8888)
            // It starts from what there was.
            if (b.front.isNotEmpty()) Studio.painter.shape(b)?.let { Canvas(s).drawBitmap(it, null, android.graphics.Rect(0, 0, s.width, s.height), Paint(Paint.FILTER_BITMAP_FLAG)) }
            photo = p; shape = s
        }
    }
    Column(Modifier.fillMaxSize().background(Palette.Background).statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(tr("Pinta lo que va delante", "Paint what goes in front"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        val p = photo; val s = shape
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            if (p != null && s != null) Canvas(Modifier.aspectRatio(FACE_W / FACE_H.toFloat()).clip(WatchShape).background(Color.Black).pointerInput(Unit) {
                awaitEachGesture {
                    val u = FACE_W / size.width.toFloat()
                    val down = awaitFirstDown(); down.consume()
                    val place = Studio.painter.placing(b, p).apply { preScale(p.width / s.width.toFloat(), p.height / s.height.toFloat()); postScale(near, near); postTranslate(at.x, at.y) }
                    val back = Matrix().also { place.invert(it) }
                    // As thick under the finger whatever the zoom: closer, it paints finer.
                    val thin = back.mapRadius(brush)
                    fun point(o: Offset) = floatArrayOf(o.x * u, o.y * u).also { back.mapPoints(it) }
                    val c = Canvas(s); val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BLACK; strokeWidth = thin; strokeCap = Paint.Cap.ROUND; if (!adding) xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
                    before += s.extractAlpha(); if (before.size > 12) before.removeAt(0)
                    var last = point(down.position)
                    c.drawCircle(last[0], last[1], thin / 2, paint); strokes++
                    var pinching = false
                    while (true) {
                        val e = awaitPointerEvent()
                        if (e.changes.none { it.pressed }) break
                        // The second finger comes a moment after the first: what that one had painted goes away.
                        if (!pinching && e.changes.count { it.pressed } > 1) { pinching = true; back() }
                        if (pinching) {
                            val middle = e.calculateCentroid()
                            if (middle != Offset.Unspecified) look(middle * u, e.calculatePan() * u, e.calculateZoom())
                        } else e.changes.firstOrNull { it.id == down.id && it.pressed }?.let { val now = point(it.position); c.drawLine(last[0], last[1], now[0], now[1], paint); last = now; strokes++ }
                        e.changes.forEach { it.consume() }
                    }
                }
            }) {
                strokes // drawn again with each stroke
                drawIntoCanvas {
                    val c = it.nativeCanvas; c.save(); c.scale(size.width / FACE_W, size.height / FACE_H)
                    c.translate(at.x, at.y); c.scale(near, near)
                    c.concat(Studio.painter.placing(b, p)); c.drawBitmap(p, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
                    c.scale(p.width / s.width.toFloat(), p.height / s.height.toFloat())
                    c.drawBitmap(s, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = PorterDuffColorFilter(0x80FA2D48.toInt(), PorterDuff.Mode.SRC_IN) }); c.restore()
                }
            }
        }
        Text(tr("Lo rojo tapará la hora. Con un dedo pintas; con dos, acercas y mueves la foto.", "The red area will cover the time. One finger paints; two fingers zoom and move the photo."), color = Palette.Sub, fontSize = 14.sp, lineHeight = 19.sp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Chips(listOf(true, false), adding, { if (it) tr("Pintar", "Paint") else tr("Borrar", "Erase") }) { adding = it } }
            IconTap(Icons.Undo, tr("Deshacer el último trazo", "Undo last stroke"), tint = if (before.isEmpty()) Palette.Dim else Color.White, flow = -1) { back() }
        }
        Slide("Zoom", near, 1f..CLOSEST, "%.1f×".format(near)) { look(Offset(FACE_W / 2f, FACE_H / 2f), Offset.Zero, it / near) }
        Slide(tr("Grosor", "Thickness"), brush, 6f..90f, "${brush.toInt()}") { brush = it }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill(tr("Cancelar", "Cancel"), null, Modifier.weight(1f), onClick = onDismiss)
            Pill(tr("Usar", "Use"), null, Modifier.weight(1f), enabled = s != null) { scope.launch { onDone(Studio.keep(s!!)) } }
        }
    }
}

private const val CLOSEST = 10f
