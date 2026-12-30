package io.github.aidem12.caratulas

import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.key
import android.graphics.Bitmap
import android.graphics.Typeface
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

private val tabs get() = listOf(tr("Estilo", "Style"), tr("Fondo", "Background"), tr("Hora", "Time"), tr("Día", "Day"), tr("Datos", "Data"))

/** What is being edited and the way back from each change. */
private class Edit(start: Face) {
    var face by mutableStateOf(start)
        private set
    val before = mutableStateListOf<Face>()
    private var last by mutableLongStateOf(0L)

    /** Changes in a row (a drag, a bar being moved) are undone as one. */
    fun change(next: Face) {
        if (next == face) return
        val now = System.currentTimeMillis()
        if (now - last > 700) { before += face; if (before.size > 60) before.removeAt(0) }
        last = now
        face = next
    }

    /** A photo that was deleted doesn't come back by undoing. */
    fun forget(photo: String) { face = face.without(photo); before.replaceAll { it.without(photo) } }

    fun undo() { if (before.isNotEmpty()) { face = before.removeAt(before.lastIndex); last = 0 } }
}

/** All the data share one place, so that going from one to another leaves their row still. */
private fun spot(p: Part?) = when (p) { null -> "Style"; in stats -> "Data"; else -> p.name }

@Composable
fun EditorScreen(start: Face, onBack: () -> Unit) {
    val edit = remember { Edit(start) }
    var part by remember { mutableStateOf(Part.Background) }
    var styling by remember { mutableStateOf(true) }
    var stat by remember { mutableStateOf(Part.Battery) }
    // The ones already on the face come first. Set once: a name never moves from under the finger.
    val order = remember { stats.sortedBy { !start.stat(it).show } }
    // Each tab keeps its rows where they were left.
    val spots = rememberSaveableStateHolder()
    var long by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    var drawn by remember { mutableStateOf<Painter.Drawn?>(null) }
    var picture by remember { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(Unit) {
        snapshotFlow { edit.face to long }.conflate().collect { (face, wide) ->
            val (d, p) = withContext(Studio.drawing) { Studio.painter.draw(face).let { it to it.paint(if (wide) Studio.longest else Studio.now()).asImageBitmap() } }
            drawn = d; picture = p
        }
    }
    // What the watch will move by itself moves here too, but not while something is being changed.
    LaunchedEffect(drawn, long) {
        val d = drawn ?: return@LaunchedEffect; val pace = d.pace ?: return@LaunchedEffect
        delay(300)
        var n = 0
        while (true) { delay(pace.toLong()); n++; picture = withContext(Studio.drawing) { d.paint(if (long) Studio.longest else Studio.now(), n * pace).asImageBitmap() } }
    }
    // Everything is kept as it is changed: leaving the editor never loses work.
    LaunchedEffect(edit.face) { delay(350); Studio.put(edit.face) }
    val leave = { Studio.put(edit.face); onBack() }
    BackHandler { leave() }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { BackRow(tr("Listo", "Done"), onBack = leave) }
            Text(edit.face.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1.3f, fill = false).pressable { naming = true }.padding(8.dp))
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                IconTap(Icons.Numbers, tr("Probar con los números más largos", "Test with longest numbers"), tint = if (long) Palette.Accent else Color.White) { long = !long }
                IconTap(Icons.Undo, tr("Deshacer", "Undo"), tint = if (edit.before.isEmpty()) Palette.Dim else Color.White, flow = -1) { edit.undo() }
            }
        }
        Box(Modifier.weight(.52f).padding(top = 6.dp, bottom = 12.dp), contentAlignment = Alignment.Center) {
            WatchPicture(picture, Modifier.fillMaxHeight(), edge = 7f) { Touch(edit, drawn, part) { part = it; styling = false; if (it in stats) stat = it } }
        }
        val problem = remember(drawn) { drawn?.problem() }
        AnimatedVisibility(problem != null) {
            // The last one stays written while it goes away.
            var text by remember { mutableStateOf("") }
            if (problem != null) text = problem
            Text("⚠ $text", color = Color(0xFFFFD60A), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 10.dp))
        }
        val tab = if (styling) 0 else when (part) { Part.Background -> 1; Part.Time -> 2; Part.Day -> 3; else -> 4 }
        Segmented(tabs, tab, Modifier.padding(horizontal = 12.dp)) {
            styling = it == 0
            part = when (it) { 2 -> Part.Time; 3 -> Part.Day; 4 -> stat; else -> Part.Background }
        }
        AnimatedContent(if (styling) null else part, Modifier.weight(.48f), transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(100)) }, contentKey = { spot(it) }, label = "part") { shown ->
            spots.SaveableStateProvider(spot(shown)) { Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                val f = edit.face
                if (shown != null && shown in stats) {
                    Chips(order, shown, { it.label + if (f.stat(it).show) " ✓" else "" }, follow = true) { part = it; stat = it }
                }
                when (shown) {
                    null -> StyleControls(f, drawn) { edit.change(it) }
                    Part.Background -> BackgroundControls(f, drawn?.hidden ?: 0f, onDrop = { edit.forget(it); Studio.drop(it) }) { edit.change(f.copy(background = it)) }
                    Part.Time -> ClockControls(f) { edit.change(it) }
                    Part.Day -> DayControls(f) { edit.change(it) }
                    else -> key(shown) { StatControls(shown, f, f.stat(shown), { edit.change(it) }) { edit.change(f.with(shown, it)) } }
                }
            } }
        }
    }
    if (naming) NameQuestion(edit.face.name, onDismiss = { naming = false }) { naming = false; edit.change(edit.face.copy(name = it)) }
}

/** Touching the face: tap to choose a part, drag to move it, pinch to make it bigger. */
@Composable
private fun Touch(edit: Edit, drawn: Painter.Drawn?, part: Part, onPart: (Part) -> Unit) {
    val haptics = LocalHapticFeedback.current
    var guides by remember { mutableStateOf(Guides()) }
    val now by rememberUpdatedState(drawn)
    val chosen by rememberUpdatedState(part)
    val choose by rememberUpdatedState(onPart)
    Box(Modifier.fillMaxSize().drawWithContent {
        drawContent()
        val k = size.width / FACE_W
        drawn?.bounds?.get(part)?.let { b ->
            val m = 5f
            drawRoundRect(Color.White.copy(alpha = .7f), Offset((b.left - m) * k, (b.top - m) * k), Size((b.width() + 2 * m) * k, (b.height() + 2 * m) * k), CornerRadius(8.dp.toPx()), Stroke(1.5.dp.toPx()))
        }
        for (x in guides.down) drawLine(Palette.Accent, Offset(x * k, 0f), Offset(x * k, size.height), 1.5.dp.toPx())
        for (y in guides.across) drawLine(Palette.Accent, Offset(0f, y * k), Offset(size.width, y * k), 1.5.dp.toPx())
    }.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val k = FACE_W / size.width.toFloat()
            val px = down.position.x * k; val py = down.position.y * k
            fun hit(p: Part, slack: Int) = now?.bounds?.get(p)?.let { px >= it.left - slack && px <= it.right + slack && py >= it.top - slack && py <= it.bottom + slack } == true
            // The part already chosen wins where two of them touch; then the smallest.
            val found = if (chosen != Part.Background && hit(chosen, 14)) chosen
                else now?.bounds?.keys?.filter { hit(it, 12) }?.minByOrNull { val b = now!!.bounds.getValue(it); b.width() * b.height() } ?: Part.Background
            var at: Face? = null
            var dx = 0f; var dy = 0f; var zoom = 1f
            var moved = 0f
            while (true) {
                val event = awaitPointerEvent()
                if (event.changes.none { it.pressed }) break
                val pan = if (event.changes.any { it.positionChanged() }) event.calculatePan() else Offset.Zero
                val z = event.calculateZoom()
                if (event.calculateCentroid() == Offset.Unspecified) continue
                dx += pan.x * k; dy += pan.y * k; zoom *= z
                moved = max(moved, hypot(dx, dy) / k)
                if (at == null) {
                    if (moved < viewConfiguration.touchSlop && abs(zoom - 1f) < .03f) continue
                    at = edit.face; choose(found)
                }
                val next = at.moved(found, dx, dy, zoom)
                val (face, lines) = now?.let { next.aligned(found, it) } ?: (next to Guides())
                if (lines != guides && (lines.across.size > guides.across.size || lines.down.size > guides.down.size)) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                guides = lines
                edit.change(face)
                event.changes.forEach { it.consume() }
            }
            guides = Guides()
            if (at == null) choose(found)
        }
    })
}

/** The face with a part moved and resized. */
private fun Face.moved(p: Part, dx: Float, dy: Float, zoom: Float): Face {
    if (p == Part.Background) {
        val b = background
        if (b.fill != Fill.Photo) return this
        val z = (b.zoom * zoom).coerceIn(.3f, 8f)
        // The photo follows the finger, whatever its size and turn.
        val (w, h) = Studio.painter.sizeOf(b.photo) ?: return this
        val scale = max(FACE_W / w.toFloat(), FACE_H / h.toFloat()) * z
        val a = Math.toRadians(-b.turn.toDouble())
        val ux = (dx * cos(a) - dy * sin(a)) / scale; val uy = (dx * sin(a) + dy * cos(a)) / scale
        return copy(background = b.copy(cx = (b.cx - ux.toFloat() / w).coerceIn(-.5f, 1.5f), cy = (b.cy - uy.toFloat() / h).coerceIn(-.5f, 1.5f), zoom = z))
    }
    fun size(v: Int) = (v * zoom).roundToInt().coerceIn(12, 48)
    val (x, y) = at(p)
    return when (p) {
        Part.Time -> if (zoom == 1f) this else copy(time = time.sized(time.size * zoom))
        Part.Day -> copy(day = day.copy(size = size(day.size)))
        else -> stat(p).let { with(p, it.copy(size = size(it.size))) }
    }.placed(p, (x + dx).roundToInt(), (y + dy).roundToInt())
}

private fun Face.at(p: Part): Pair<Int, Int> = when (p) {
    Part.Background -> 0 to 0
    Part.Time -> time.x to time.y
    Part.Day -> day.x to day.y
    else -> stat(p).let { it.x to it.y }
}

private fun Face.placed(p: Part, toX: Int, toY: Int): Face {
    val x = toX.coerceIn(0, FACE_W); val y = toY.coerceIn(0, FACE_H)
    return when (p) {
        Part.Background -> this
        Part.Time -> copy(time = time.copy(x = x, y = y))
        Part.Day -> copy(day = day.copy(x = x, y = y))
        else -> with(p, stat(p).copy(x = x, y = y))
    }
}

/** The red lines shown while a part is dragged: where it is lined up with the screen's middle or with another part. */
private data class Guides(val across: Set<Int> = emptySet(), val down: Set<Int> = emptySet())

private const val PULL = 5

/** Pulls the part a little towards the middle of the screen and towards the parts it is nearly level with. */
private fun Face.aligned(p: Part, drawn: Painter.Drawn): Pair<Face, Guides> {
    if (p == Part.Background) return this to Guides()
    val (x, y) = at(p)
    val others = drawn.rows.filterKeys { it != p }

    val columns = listOf(FACE_W / 2) + others.keys.map { at(it).first }
    val column = columns.filter { abs(it - x) <= PULL }.minByOrNull { abs(it - x) }

    // How far the part's icon and number are from its center, as last drawn; those distances don't change by moving it.
    val mine = drawn.rows[p].orEmpty().mapValues { it.value - drawn.face.at(p).second }
    val shifts = mine.flatMap { (row, off) -> others.values.mapNotNull { it[row] }.map { it - (y + off) } } + (FACE_H / 2 - y)
    val shift = shifts.filter { abs(it) <= PULL }.minByOrNull { abs(it) }

    val face = placed(p, column ?: x, y + (shift ?: 0))
    val (fx, fy) = face.at(p)
    val level = if (shift == null) emptySet() else
        mine.flatMap { (row, off) -> others.values.mapNotNull { it[row] }.filter { it == fy + off } }.toSet() + (if (fy == FACE_H / 2) setOf(fy) else emptySet())
    return face to Guides(level, if (column == fx) setOf(fx) else emptySet())
}

private fun percent(v: Float) = "${(v * 100).roundToInt()} %"

/** The whole face at once: where everything goes and its color. */
@Composable
private fun StyleControls(f: Face, drawn: Painter.Drawn?, set: (Face) -> Unit) {
    // The usual arrangements would put the time on top of the man.
    if (f.background.fill == Fill.Vault) {
        Text(tr("Arrastra cada dato con el dedo para ponerlo donde quieras, y pellízcalo para cambiar su tamaño. El fondo no se mueve.", "Drag each element to position it and pinch to resize. The background stays in place."), color = Palette.Sub, fontSize = 14.sp)
        Colors(tr("Color general", "Main color"), f.background.tint) { set(f.tinted(it)) }
        if (f != f.ordered()) Pill(tr("Volver al diseño original", "Reset to original layout"), Icons.Undo, Modifier.fillMaxWidth()) { set(f.ordered()) }
        return
    }
    Text(tr("Disposición", "Layout"), fontSize = 15.sp)
    // Each arrangement is shown on this very face, so there is nothing to imagine.
    var small by remember { mutableStateOf<List<ImageBitmap>>(emptyList()) }
    LaunchedEffect(f) {
        delay(250)
        small = layouts.map { l -> withContext(Studio.drawing) { Studio.painter.draw(f.arranged(l)).paint(Studio.now()) }.let { Bitmap.createScaledBitmap(it, FACE_W / 2, FACE_H / 2, true).asImageBitmap() } }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        layouts.forEachIndexed { i, l ->
            val on = f.arranged(l) == f
            Box(Modifier.pressable(scale = .92f) { set(f.arranged(l)) }.border(if (on) 2.dp else 0.dp, if (on) Color.White else Color.Transparent, WatchShape).padding(3.dp)) {
                WatchPicture(small.getOrNull(i), Modifier.size(84.dp, 97.dp), edge = 2f)
            }
        }
    }
    val own = remember(drawn?.face?.background) { drawn?.let { tones(it.background) }.orEmpty() }
    if (own.isNotEmpty()) Column {
        Text(tr("Colores del fondo", "Background colors"), fontSize = 15.sp)
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { for (c in own) Swatch(Modifier.background(Color(c)), c == f.day.color, tr("Color del fondo", "Background color")) { set(f.tinted(c)) } }
    }
    if (f.background.inverts) return Inverted()
    Colors(tr("Color general", "Main color"), f.day.color) { set(f.tinted(it)) }
    Text(tr("Cambia de una vez el día, los iconos y los minutos si tienen color propio.", "Changes the day, icons and minutes at once if they have their own color."), color = Palette.Sub, fontSize = 14.sp)
}

@Composable
private fun BackgroundControls(f: Face, hidden: Float, onDrop: (String) -> Unit, set: (Background) -> Unit) {
    val b = f.background
    var dropping by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(b)
    val update by rememberUpdatedState(set)
    fun use(name: String) = update(latest.copy(fill = Fill.Photo, photo = name, cx = .5f, cy = .5f, zoom = 1f, turn = 0f, front = "", depth = false))
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val name = Studio.import(uri)
            if (name != null) use(name) else Toast.makeText(context, tr("No se pudo abrir esa foto", "Could not open that photo"), Toast.LENGTH_LONG).show()
        }
    }
    val choose = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    Chips(Fill.entries, b.fill, { when (it) { Fill.Photo -> tr("Foto", "Photo"); Fill.Color -> "Color"; Fill.Gradient -> tr("Degradado", "Gradient"); Fill.Split -> tr("Partido", "Split"); Fill.Pattern -> tr("Dibujo", "Drawing"); Fill.Vault -> "Pip-Boy" } }) {
        if (it == Fill.Vault && b.fill != Fill.Vault) set(b.copy(fill = it, tint = Vault.LIT, marks = false)) else if (it == Fill.Photo && b.photo.isEmpty()) use(Studio.ownPhotos[0]) else set(b.copy(fill = it))
    }
    if (b.fill == Fill.Photo) {
        val tile = Modifier.size(76.dp, 88.dp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AddTile(tile) { choose() }
            for (name in Studio.photos + Studio.ownPhotos) {
                var small by remember(name) { mutableStateOf<ImageBitmap?>(null) }
                LaunchedEffect(name) { small = Studio.thumbnail(name) }
                Box(tile.pressable(scale = .92f) { if (name != b.photo) use(name) }.clip(RoundedCornerShape(12.dp)).background(Palette.Fill)
                    .border(if (name == b.photo) 3.dp else 0.dp, if (name == b.photo) Color.White else Color.Transparent, RoundedCornerShape(12.dp))) {
                    small?.let { Image(it, tr("Foto de fondo", "Background photo"), Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    if (name in Studio.photos) Box(Modifier.align(Alignment.TopEnd).pressable(scale = .85f) { dropping = name }.padding(4.dp).size(24.dp).background(Color.Black.copy(alpha = .65f), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Clear, tr("Borrar esta foto", "Delete this photo"), tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
        dropping?.let { name ->
            val others = Studio.using(name).filter { it.id != f.id }.map { "«${it.name}»" }
            Question(tr("¿Borrar esta foto?", "Delete this photo?"), tr("Se quita de la app; la de tu galería no se toca.", "It will be removed from the app; your gallery photo is not affected.") + when (others.size) { 0 -> ""; 1 -> tr(" También la usa ${others[0]}, que se quedará con un fondo liso.", " ${others[0]} also uses it and will get a solid background."); else -> tr(" También la usan ${others.joinToString(", ")}, que se quedarán con un fondo liso.", " ${others.joinToString(", ")} also use it and will get a solid background.") }, tr("Borrar", "Delete"), onDismiss = { dropping = null }) { dropping = null; onDrop(name) }
        }
        Chips(Filter.entries, b.filter, { it.label }) { set(b.copy(filter = it)) }
        if (b.filter == Filter.Tint) Colors(tr("Color de la foto", "Photo color"), b.tint) { set(b.copy(tint = it)) }
        DepthControls(b, hidden, set)
        Text(tr("Arrastra la foto para colocarla y pellizca para ampliarla.", "Drag the photo to position it and pinch to zoom."), color = Palette.Sub, fontSize = 14.sp)
        Slide(tr("Tamaño", "Size"), b.zoom, .3f..5f, "%.1f×".format(b.zoom)) { set(b.copy(zoom = it)) }
        Slide(tr("Giro", "Rotation"), b.turn, -180f..180f, "${b.turn.roundToInt()}°") { set(b.copy(turn = if (abs(it) < 4f) 0f else it)) }
        Slide(tr("Oscurecer", "Darken"), b.dim, 0f..1f, percent(b.dim)) { set(b.copy(dim = it)) }
        Slide(tr("Negro arriba", "Black top"), b.top, 0f..1f, percent(b.top)) { set(b.copy(top = it)) }
        Slide(tr("Negro abajo", "Black bottom"), b.bottom, 0f..1f, percent(b.bottom)) { set(b.copy(bottom = it)) }
        Colors(tr("Color detrás de la foto", "Color behind the photo"), b.behind) { set(b.copy(behind = it)) }
    } else if (b.fill == Fill.Pattern) {
        PatternTiles(b) { set(b.copy(pattern = it)) }
        if (b.pattern.front) DepthControls(b, hidden, set)
        Slide(tr("Tamaño del dibujo", "Drawing size"), b.scale, .5f..2f, "%.1f×".format(b.scale)) { set(b.copy(scale = it)) }
        Slide(tr("Oscurecer", "Darken"), b.dim, 0f..1f, percent(b.dim)) { set(b.copy(dim = it)) }
        Colors(tr("Color del fondo", "Background color"), b.color) { set(b.copy(color = it)) }
        Colors(tr("Color del dibujo", "Drawing color"), b.color2) { set(b.copy(color2 = it)) }
        Colors(tr("Segundo color", "Second color"), b.color3) { set(b.copy(color3 = it)) }
    } else if (b.fill == Fill.Split) {
        Slide(tr("Altura del corte", "Split height"), b.split, 0f..1f, percent(b.split)) { set(b.copy(split = it)) }
        Toggle(tr("Invertir los números", "Invert numbers"), b.invert) { set(b.copy(invert = it)) }
        Colors(tr("Color de arriba", "Top color"), b.over) { set(b.copy(over = it)) }
        Colors(tr("Color de abajo", "Bottom color"), b.under) { set(b.copy(under = it)) }
    } else if (b.fill == Fill.Vault) {
        Text(tr("Las pestañas y el muñeco no se mueven de su sitio. Los datos sí: arrástralos con el dedo.", "The tabs and character stay in place. Data elements can be dragged."), color = Palette.Sub, fontSize = 14.sp)
        Colors(tr("Color de la pantalla", "Screen color"), b.tint) { set(b.copy(tint = it)) }
    } else {
        Colors(if (b.fill == Fill.Gradient) tr("Color de arriba", "Top color") else "Color", b.color) { set(b.copy(color = it)) }
        if (b.fill == Fill.Gradient) Colors(tr("Color de abajo", "Bottom color"), b.color2) { set(b.copy(color2 = it)) }
    }
    Toggle(tr("Marcas alrededor", "Dial marks"), b.marks) { set(b.copy(marks = it)) }
    if (b.marks) { Chips(Dial.entries, b.dial, { it.label }) { set(b.copy(dial = it)) }; Colors(tr("Color de las marcas", "Marks color"), b.dialColor) { set(b.copy(dialColor = it)) } }
}

/** The drawings, each one with the colors chosen. */
@Composable
private fun PatternTiles(b: Background, set: (Pattern) -> Unit) {
    var images by remember { mutableStateOf<List<ImageBitmap>>(emptyList()) }
    LaunchedEffect(b.color, b.color2, b.color3) {
        delay(200)
        images = withContext(Studio.drawing) { Pattern.entries.map { p -> Bitmap.createBitmap(FACE_W / 3, FACE_H / 3, Bitmap.Config.ARGB_8888).also { val c = android.graphics.Canvas(it); c.scale(1 / 3f, 1 / 3f); Patterns.draw(c, b.copy(pattern = p, scale = 1f)) }.asImageBitmap() } }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Pattern.entries.forEachIndexed { i, p ->
            val on = p == b.pattern
            Column(Modifier.pressable(scale = .92f) { set(p) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(64.dp, 74.dp).clip(RoundedCornerShape(12.dp)).background(Palette.Fill).border(if (on) 3.dp else 0.dp, if (on) Color.White else Color.Transparent, RoundedCornerShape(12.dp))) { images.getOrNull(i)?.let { Image(it, null, Modifier.fillMaxSize()) } }
                Text(p.label, fontSize = 13.sp, color = if (on) Color.White else Palette.Sub, modifier = Modifier.padding(top = 5.dp))
            }
        }
    }
}

/** The time in numbers, with hands, or both. */
@Composable
private fun ClockControls(f: Face, set: (Face) -> Unit) {
    val h = f.hands
    val how = if (!h.show) 0 else if (f.time.show) 2 else 1
    Chips(listOf(0, 1, 2), how, { listOf(tr("Números", "Digits"), tr("Manecillas", "Hands"), tr("Los dos", "Both"))[it] }) { set(f.copy(time = f.time.copy(show = it != 1), hands = h.copy(show = it != 0))) }
    if (h.show) {
        HandTiles(h) { set(f.copy(hands = h.copy(style = it))) }
        Slide(tr("Largo de las manecillas", "Hand length"), h.length, .5f..1.12f, percent(h.length)) { set(f.copy(hands = h.copy(length = it))) }
        Slide(tr("Grosor de las manecillas", "Hand width"), h.width, .4f..2f, percent(h.width)) { set(f.copy(hands = h.copy(width = it))) }
        Colors(tr("Color de las manecillas", "Hand color"), h.color) { set(f.copy(hands = h.copy(color = it))) }
        Colors(tr("Color del detalle", "Detail color"), h.color2) { set(f.copy(hands = h.copy(color2 = it))) }
        Toggle(tr("Segundero", "Second hand"), h.seconds) { set(f.copy(hands = h.copy(seconds = it))) }
        if (h.seconds) Colors(tr("Color del segundero", "Second hand color"), h.secondColor) { set(f.copy(hands = h.copy(secondColor = it))) }
        if (!f.background.marks) Pill(tr("Poner marcas de reloj", "Add dial marks"), null, Modifier.fillMaxWidth()) { set(f.copy(background = f.background.copy(marks = true, dial = Dial.Circle))) }
    }
    if (f.time.show) TimeControls(f.time, f.background.inverts) { set(f.copy(time = it)) }
}

/** The kinds of hands, each one drawn with the colors chosen. */
@Composable
private fun HandTiles(h: Hands, set: (HandStyle) -> Unit) {
    var images by remember { mutableStateOf<List<ImageBitmap>>(emptyList()) }
    LaunchedEffect(h.color, h.color2) {
        images = withContext(Studio.drawing) { HandStyle.entries.map { HandArt.draw(Hands(style = it, color = h.color, color2 = h.color2), HandArt.Kind.Minute, true).let { b -> Bitmap.createBitmap(b, 0, 40, HAND_W, 184) }.asImageBitmap() } }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HandStyle.entries.forEachIndexed { i, one ->
            val on = one == h.style
            Column(Modifier.pressable(scale = .92f) { set(one) }.clip(RoundedCornerShape(14.dp)).background(Palette.Fill)
                .border(if (on) 2.dp else 0.dp, if (on) Color.White else Color.Transparent, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(44.dp, 84.dp), contentAlignment = Alignment.Center) { images.getOrNull(i)?.let { Image(it, null, Modifier.height(84.dp)) } }
                Text(one.label, fontSize = 13.sp, color = if (on) Color.White else Palette.Sub, modifier = Modifier.padding(top = 5.dp))
            }
        }
    }
}

@Composable
private fun TimeControls(t: Time, inverts: Boolean, set: (Time) -> Unit) {
    FontTiles(timeFonts.filter(::here), t.font, Studio.painter::sample) { if (it != t.font) set(t.with(it)) }
    Chips(Ink.entries, t.ink, { it.label }) { set(t.copy(ink = it)) }
    Toggle(tr("En dos filas", "Stacked"), t.stacked) { on -> set(t.copy(stacked = on).fitted(if (on) 0 else 22)) }
    if (!t.stacked) Toggle(tr("Dos puntos", "Colon"), t.dots) { set(t.copy(dots = it)) }
    Slide(tr("Tamaño", "Size"), t.size, 26f..200f, "${t.size.roundToInt()}") { set(t.sized(it)) }
    Slide(tr("Ancho", "Width"), t.wide, 14f..180f, "${t.wide.roundToInt()}") { set(t.wider(it.roundToInt())) }
    Slide(tr("Largo", "Length"), t.height.toFloat(), 30f..t.longest.toFloat(), "${t.height}") { set(t.longer(it.roundToInt())) }
    Slide(tr("Tamaño de los minutos", "Minutes size"), t.small, .35f..1f, percent(t.small)) { set(t.copy(small = if (it > .97f) 1f else it)) }
    if (t.small < 1f && !t.stacked) Chips(listOf(0, 1, 2), t.level, { listOf(tr("Minutos arriba", "Minutes top"), tr("En medio", "Middle"), tr("Abajo", "Bottom"))[it] }) { set(t.copy(level = it)) }
    if (t.stacked) Slide(tr("Minutos a un lado", "Minutes offset"), t.shift.toFloat(), -150f..150f, "${t.shift}") { set(t.copy(shift = it.roundToInt().let { v -> if (abs(v) < 6) 0 else v })) }
    if (t.font.line > 0f) Slide(tr("Grosor", "Thickness"), t.weight, .03f..0.28f, percent(t.weight)) { set(t.copy(weight = it)) }
    Slide(tr("Separación", "Spacing"), t.gap.toFloat(), 0f..30f, "${t.gap}") { set(t.copy(gap = it.roundToInt())) }
    Slide(tr("Opacidad", "Opacity"), t.opacity, .2f..1f, percent(t.opacity)) { set(t.copy(opacity = it)) }
    if (inverts) return Inverted()
    if (t.ink == Ink.Fade) { Colors(tr("Color de arriba", "Top color"), t.color) { set(t.copy(color = it)) }; Colors(tr("Color de abajo", "Bottom color"), t.color2) { set(t.copy(color2 = it)) }; return }
    Colors(tr("Color de las horas", "Hours color"), t.color) { set(t.copy(color = it, color2 = if (t.color2 == t.color) it else t.color2)) }
    Colors(tr("Color de los minutos", "Minutes color"), t.color2) { set(t.copy(color2 = it)) }
}

/** Whether this phone has that letter: the ones that come only with some phones are offered only there. */
private val there = HashMap<Font, Boolean>()
private fun here(f: Font) = !f.own || there.getOrPut(f) { Typeface.create(f.family, Typeface.NORMAL) != Typeface.create("no-existe", Typeface.NORMAL) }

/** Said in place of the colors of what a split background paints by itself. */
@Composable
private fun Inverted() = Text(tr("Con el fondo partido, el color se pone solo: siempre el contrario al de detrás. Se puede quitar en Fondo.", "With a split background, the color is set automatically: always the opposite of what's behind. It can be changed in Background."), color = Palette.Sub, fontSize = 14.sp)

/** The kinds of digits, each one drawn as it is. */
@Composable
private fun FontTiles(fonts: List<Font>, selected: Font, sample: (Font) -> Bitmap, set: (Font) -> Unit) {
    var images by remember { mutableStateOf<Map<Font, ImageBitmap>>(emptyMap()) }
    LaunchedEffect(Unit) { images = withContext(Studio.drawing) { fonts.associateWith { sample(it).asImageBitmap() } } }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (f in fonts) {
            val on = f == selected
            Column(Modifier.pressable(scale = .92f) { set(f) }.clip(RoundedCornerShape(14.dp)).background(Palette.Fill)
                .border(if (on) 2.dp else 0.dp, if (on) Color.White else Color.Transparent, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 11.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.height(32.dp).widthIn(min = 40.dp), contentAlignment = Alignment.Center) { images[f]?.let { Image(it, null, Modifier.height(32.dp)) } }
                Text(f.label, fontSize = 13.sp, color = if (on) Color.White else Palette.Sub, modifier = Modifier.padding(top = 7.dp))
            }
        }
    }
}

@Composable
private fun DayControls(f: Face, set: (Face) -> Unit) {
    val d = f.day
    Toggle(tr("Mostrar el día", "Show the day"), d.show) { set(f.copy(day = d.copy(show = it))) }
    if (!d.show) return
    Chips(listOf(true, false), d.full, { if (it) tr("MIÉRCOLES", "WEDNESDAY") else tr("MIÉ", "WED") }) { set(f.copy(day = d.copy(full = it))) }
    Slide(tr("Tamaño", "Size"), d.size.toFloat(), 12f..48f, "${d.size}") { set(f.copy(day = d.copy(size = it.roundToInt()))) }
    Toggle(tr("Letras separadas", "Spaced letters"), d.spaced) { set(f.copy(day = d.copy(spaced = it))) }
    if (f.background.inverts && !d.disc) Inverted() else Colors("Color", d.color) { set(f.copy(day = d.copy(color = it))) }
    Toggle(tr("Círculo detrás", "Circle behind"), d.disc) { set(f.copy(day = d.copy(disc = it))) }
    if (d.disc) Colors(tr("Color del círculo", "Circle color"), d.discColor) { set(f.copy(day = d.copy(discColor = it))) }
    Text(tr("Letra", "Font"), fontSize = 15.sp)
    Chips(textFonts.filter(::here), f.font, { it.label }) { set(f.copy(font = it)) }
}

@Composable
private fun StatControls(p: Part, f: Face, s: Stat, setAll: (Face) -> Unit, set: (Stat) -> Unit) {
    Toggle(tr("Mostrar " + p.article.replaceFirstChar { it.lowercase() }, "Show " + p.label.replaceFirstChar { it.lowercase() }), s.show) { set(s.copy(show = it)) }
    if (!s.show) return
    if (p == Part.Weather && Sky.place == null) Text(tr("Para que el reloj sepa la temperatura, elige tu ciudad en Reloj › Tiempo.", "For the watch to show temperature, choose your city in Watch > Weather."), color = Color(0xFFFFD60A), fontSize = 14.sp)
    val words = p == Part.Half
    // Without the one made of lines: this small, they blur into one.
    if (words) Chips(textFonts.filter(::here), if (s.font in textFonts) s.font else Font.Medium, { it.label }) { set(s.copy(font = it)) }
    else FontTiles(Font.entries.filter { !it.big && here(it) }, s.font, Studio.painter::numberSample) { set(s.copy(font = it)) }
    // The app's own designs have only numbers, so the day takes the letter only when there is one.
    val letters = s.font in textFonts
    if (stats.any { f.stat(it).show && f.stat(it).font != s.font } || letters && f.day.show && f.font != s.font) Pill(if (letters) tr("Usar esta letra en todos y en el día", "Use this font for all and the day") else tr("Usar estos números en todos los datos", "Use these digits for all data"), null, Modifier.fillMaxWidth()) {
        setAll(f.stats { it.copy(font = s.font) }.copy(font = if (letters) s.font else f.font))
    }
    val looks = when (p) { Part.Battery -> listOf(Look.Icon, Look.Cell, Look.Ring, Look.Corner, Look.None); Part.Weather -> listOf(Look.Icon, Look.Night, Look.None); Part.Steps -> listOf(Look.Icon, Look.Ring, Look.Corner, Look.None); Part.Goal, Part.Kcal, Part.Burn -> listOf(Look.Icon, Look.Corner, Look.None); Part.Date, Part.Seconds, Part.Half -> emptyList(); else -> listOf(Look.Icon, Look.None) }
    if (looks.isNotEmpty()) Chips(looks, s.look, { it.label }) {
        // The line goes to the nearest corner, where it is made to be; it can be moved from there.
        val (w, h) = Painter.cornerSize(s.size)
        set(if (it == Look.Corner && s.look != Look.Corner) s.copy(look = it, x = if (s.x < FACE_W / 2) 34 + w / 2 else FACE_W - 34 - w / 2, y = if (s.y < FACE_H / 2) 39 + h / 2 else FACE_H - 39 - h / 2) else s.copy(look = it))
    }
    if (s.look == Look.Corner && p in leveled) {
        Text(when (p) { Part.Battery -> tr("La línea sigue la batería.", "The line follows the battery."); Part.Steps, Part.Goal -> tr("La línea se llena al acercarte a la meta de pasos.", "The line fills up as you approach the step goal."); else -> tr("La línea se llena al acercarte a la meta de calorías.", "The line fills up as you approach the calorie goal.") } + tr(" Rodea la esquina que le queda más cerca.", " It bends around the corner it is closest to."), color = Palette.Sub, fontSize = 14.sp)
        Toggle(tr("Icono en vez del número", "Icon instead of the number"), s.bare) { set(s.copy(bare = it)) }
    }
    if (p == Part.Steps && s.look == Look.Ring) Text(tr("El anillo se llena al acercarse a la meta de pasos.", "The ring fills up as you approach the step goal."), color = Palette.Sub, fontSize = 14.sp)
    if (looks.isNotEmpty() && (s.look == Look.Icon || s.look == Look.Cell || s.look == Look.Night)) Toggle(tr("Icono al lado del número", "Icon beside the number"), s.beside) { set(s.copy(beside = it)) }
    when (p) {
        Part.Battery, Part.Oxygen, Part.Goal, Part.Burn -> if (s.tail.isEmpty()) Toggle(tr("Signo %", "% sign"), s.percent) { set(s.copy(percent = it)) }
        Part.Distance -> if (s.tail.isEmpty()) Toggle(tr("Poner «km»", "Show \"km\""), s.percent) { set(s.copy(percent = it)) }
        Part.Date -> { Toggle(tr("Con el mes", "With month"), s.percent) { set(s.copy(percent = it)) }; if (s.percent) Chips(listOf(false, true), s.beside, { if (it) tr("DIC 23", "DEC 23") else tr("23 DIC", "23 DEC") }) { set(s.copy(beside = it)) } }
        else -> {}
    }
    if (looks.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Field(s.lead, tr("Texto antes", "Text before"), Modifier.weight(1f)) { set(s.copy(lead = it.take(14))) }
        Field(s.tail, tr("Texto después", "Text after"), Modifier.weight(1f)) { set(s.copy(tail = it.take(14))) }
    }
    if (looks.isNotEmpty() && (s.look == Look.Icon || s.look == Look.Night)) Slide(tr("Tamaño del icono", "Icon size"), s.iconSize, .5f..2f, percent(s.iconSize)) { set(s.copy(iconSize = it)) }
    Slide(tr("Tamaño", "Size"), s.size.toFloat(), 12f..48f, "${s.size}") { set(s.copy(size = it.roundToInt())) }
    val alone = f.background.inverts && !s.disc
    if (alone) Inverted() else Colors(if (words) "Color" else tr("Color del número", "Number color"), s.color) { set(s.copy(color = it)) }
    if (!alone && looks.isNotEmpty() && s.look != Look.None) Colors(if (s.look == Look.Ring) tr("Color del anillo", "Ring color") else if (s.look == Look.Corner) tr("Color de la línea", "Line color") else tr("Color del icono", "Icon color"), s.iconColor) { set(s.copy(iconColor = it)) }
    Toggle(tr("Círculo detrás", "Circle behind"), s.disc) { set(s.copy(disc = it)) }
    if (s.disc) Colors(tr("Color del círculo", "Circle color"), s.discColor) { set(s.copy(discColor = it)) }
}
