package io.github.aidem12.caratulas

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max

private val Local get() = if (Language.english) Locale.ENGLISH else Locale("es", "MX")
private val Move = Color(0xFF30D158)
private val Pulse = Palette.Accent
private val Air = Color(0xFF64D2FF)
private val Deep = Color(0xFF5E5CE6)
private val Light = Color(0xFF9E9BFF)

private fun number(n: Int) = NumberFormat.getIntegerInstance(Local).format(n)
private fun clock(minute: Int) = "%d:%02d".format(minute / 60 % 24, minute % 60)
private fun span(minutes: Int) = if (minutes < 60) "$minutes min" else "${minutes / 60} h ${minutes % 60} min"
private fun title(d: LocalDate) = when (d) {
    LocalDate.now() -> tr("Hoy", "Today")
    LocalDate.now().minusDays(1) -> tr("Ayer", "Yesterday")
    else -> d.format(DateTimeFormatter.ofPattern(tr("EEEE d 'de' MMMM", "EEEE, MMMM d"), Local)).replaceFirstChar { it.uppercase() }
}

/** A gray box with a title; the page is made of these. */
@Composable
fun Panel(title: String, icon: ImageVector? = null, tint: Color = Color.White, index: Int = 0, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().enter(index).clip(RoundedCornerShape(18.dp)).background(Palette.Surface).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            if (icon != null) Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
            Text(title, color = tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
        content()
    }
}

/** How the connection is, whether to keep it, and what to do when there is something in the way. */
@Composable
fun TieCard(index: Int) {
    val tie = Live.tie
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(15_000); now = System.currentTimeMillis() } }
    val ago = ((max(now, Live.synced) - Live.synced) / 60_000).toInt()
    Column(Modifier.fillMaxWidth().enter(index).clip(RoundedCornerShape(18.dp)).background(Palette.Surface).padding(16.dp).animateContentSize(tween(300, easing = EaseOut)), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Watch, null, tint = if (tie == Tie.On) Move else Palette.Sub, modifier = Modifier.size(30.dp))
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(when (tie) { Tie.On -> tr("Conectado", "Connected"); Tie.Connecting -> tr("Conectando…", "Connecting…"); is Tie.Waiting -> tr("Sin conexión", "No connection"); Tie.Off -> tr("Desconectado", "Disconnected") }, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(when {
                    Live.synced == 0L -> tr("Todavía sin datos del reloj", "No watch data yet")
                    ago < 1 -> tr("Datos de ahora mismo", "Data is current")
                    ago < 60 -> tr("Datos de hace $ago min", "Data from $ago min ago")
                    ago < 1440 -> tr("Datos de hace ${ago / 60} h", "Data from ${ago / 60} h ago")
                    else -> tr("Datos de hace ${ago / 1440} ${if (ago < 2880) "día" else "días"}", "Data from ${ago / 1440} ${if (ago < 2880) "day" else "days"} ago")
                }, color = Palette.Sub, fontSize = 14.sp)
            }
            Live.battery?.let { Text("$it %", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = if (it <= 15) Pulse else Color.White) }
        }
        Toggle(tr("Mantener la conexión", "Keep connection"), Live.enabled) { Live.turn(it) }
        if (!Live.enabled && tie !is Tie.Waiting) Text((if (BuildConfig.NOTICES) tr("Para recibir tus datos y mandar avisos sin abrir la app.", "To receive your data and send notices without opening the app.") else tr("Para recibir tus datos sin abrir la app.", "To receive your data without opening the app.")) + tr(" El reloj solo habla con una app a la vez, así que mientras esté activo HONOR Health no podrá sincronizar.", " The watch only talks to one app at a time, so while this is active HONOR Health won't be able to sync."), color = Palette.Sub, fontSize = 14.sp, lineHeight = 20.sp)
        Gps.lack?.let { Text(tr("El reloj pidió tu posición para un ejercicio y ", "The watch requested your location for a workout and ") + (if (it == Gps.Lack.Off) tr("la ubicación del teléfono está apagada.", "the phone's location is turned off.") else tr("la app no tiene permiso. Dáselo en Reloj › Deporte al aire libre.", "the app doesn't have permission. Grant it in Watch > Outdoor sport.")), color = Color(0xFFFFD60A), fontSize = 14.sp, lineHeight = 20.sp) }
        if (tie is Tie.Waiting) Trouble(tie.reason, tie.need, onRetry = Live::refresh)
    }
}

@Composable
fun HealthScreen() {
    var date by remember { mutableStateOf(LocalDate.now()) }
    var day by remember { mutableStateOf<DayLog?>(null) }
    var workouts by remember { mutableStateOf<List<Workout>>(emptyList()) }
    LaunchedEffect(Live.changes) { workouts = Health.workouts() }
    var week by remember { mutableStateOf<List<Pair<LocalDate, Int>>>(emptyList()) }
    LaunchedEffect(date, Live.changes) { day = Health.day(date); week = Health.week(maxOf(date, LocalDate.now().minusDays(3)).let { if (it > LocalDate.now().minusDays(7)) LocalDate.now() else date }) }
    val busy = Live.tie == Tie.Connecting

    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp).enter(0), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Salud", "Health"), fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            Pill(tr("Actualizar", "Refresh"), Icons.Refresh, busy = busy) { Live.refresh() }
        }
        TieCard(1)
        Row(Modifier.fillMaxWidth().enter(2), verticalAlignment = Alignment.CenterVertically) {
            IconTap(Icons.ChevronLeft, tr("Día anterior", "Previous day"), tint = Palette.Accent) { date = date.minusDays(1) }
            Text(title(date), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f))
            val today = date >= LocalDate.now()
            IconTap(Icons.ChevronRight, tr("Día siguiente", "Next day"), tint = if (today) Palette.Dim else Palette.Accent) { if (!today) date = date.plusDays(1) }
        }
        day?.let { d ->
            Steps(d)
            if (d.pulse.isNotEmpty()) PulsePanel(d)
            if (d.sleep.isNotEmpty()) SleepPanel(d)
            if (d.oxygen.isNotEmpty()) Panel(tr("Oxígeno en sangre", "Blood oxygen"), Icons.Drop, Air, 6) {
                val v = d.oxygen.map { it.second }
                Big("${d.oxygen.last().second}", "%"); Text(tr("Última medida a las ${clock(d.oxygen.last().first)} · entre ${v.min()} y ${v.max()} %", "Last reading at ${clock(d.oxygen.last().first)} · between ${v.min()} and ${v.max()} %"), color = Palette.Sub, fontSize = 14.sp)
            }
            if (d.pulse.isEmpty() && d.sleep.isEmpty() && d.totals.steps == 0) Note(if (Live.synced == 0L) tr("Toca «Actualizar» para traer los datos del reloj.", "Tap \"Refresh\" to get watch data.") else tr("No hay nada guardado de este día. El pulso, el oxígeno y el sueño aparecen cuando el reloj los mide en tu muñeca.", "Nothing recorded for this day. Heart rate, oxygen, and sleep appear when the watch measures them on your wrist."))
        }
        Watchful()
        Sports(workouts)
        if (week.any { it.second > 0 }) Panel(tr("Últimos 7 días", "Last 7 days"), null, Palette.Sub, 7) {
            Row(Modifier.padding(top = 12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val top = max(Setup.goal, week.maxOf { it.second }).toFloat()
                for ((d, n) in week) Column(Modifier.weight(1f).pressable(scale = .94f) { date = d }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.height(90.dp).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.fillMaxWidth().height(90.dp).clip(RoundedCornerShape(7.dp)).background(Palette.Fill))
                        Box(Modifier.fillMaxWidth().height((90 * n / top).dp).clip(RoundedCornerShape(7.dp)).background(if (d == date) Move else Move.copy(alpha = .5f)))
                    }
                    Text(d.format(DateTimeFormatter.ofPattern("EEEEE", Local)).uppercase(), fontSize = 13.sp, color = if (d == date) Color.White else Palette.Sub, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }
}

/** Says when the pulse or the oxygen are not what they use to be. */
@Composable
private fun Watchful() = Panel(tr("Alertas", "Alerts"), Icons.Bell, Color(0xFFFFD60A), 6) {
    val context = LocalContext.current
    var may by remember { mutableStateOf(Guard.mayTell(context)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { may = it }
    val u = Guard.usual
    Column(Modifier.padding(top = 12.dp).animateContentSize(tween(250)), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Toggle(tr("Avisarme si algo se sale de lo normal", "Alert me if something is out of the ordinary"), Guard.on) { Guard.turn(it); if (it && !may && Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
        val text = @Composable { t: String -> Text(t, color = Palette.Sub, fontSize = 14.sp, lineHeight = 20.sp) }
        if (u.learned) text(tr("Tu pulso en reposo suele ser de ${u.pulse} ppm. Avisa si pasa varios minutos por encima de ${u.high} o por debajo de ${u.low} sin que te muevas, o si el oxígeno baja de ${Usual.AIR} %.", "Your resting heart rate is usually ${u.pulse} bpm. Alerts if it stays above ${u.high} or below ${u.low} for several minutes without movement, or if oxygen drops below ${Usual.AIR}%."))
        else text(tr("Aprendiendo lo que es normal en ti: ${Guard.days.coerceAtMost(Usual.DAYS)} de ${Usual.DAYS} días con pulso en reposo. Mientras tanto usa límites generales: ${u.low} y ${u.high} ppm, y ${Usual.AIR} % de oxígeno.", "Learning your baseline: ${Guard.days.coerceAtMost(Usual.DAYS)} of ${Usual.DAYS} days of resting heart rate. Meanwhile using general limits: ${u.low} and ${u.high} bpm, and ${Usual.AIR}% oxygen."))
        if (Guard.on) {
            if (Live.refused == Setup.News.Alerts) text(tr("El reloj no aceptó los límites: avisará solo el teléfono, cada vez que reciba datos.", "The watch didn't accept the limits: only the phone will alert, each time it receives data."))
            else text(tr("El reloj vigila por su cuenta (pulso de ${u.watchLow} a ${u.watchHigh}) y el teléfono lo repasa cada 10 minutos con la conexión activada.", "The watch monitors on its own (heart rate ${u.watchLow} to ${u.watchHigh}) and the phone rechecks every 10 minutes with the connection enabled."))
            if (!may) text(tr("El teléfono no tiene permiso para mostrar notificaciones: las alertas solo saldrán en el reloj.", "The phone doesn't have notification permission: alerts will only appear on the watch."))
            Pill(tr("Probar una alerta", "Test an alert"), null, Modifier.fillMaxWidth()) { Guard.test() }
        }
        text(tr("No es un aparato médico: puede fallar o no avisar. Ante una urgencia, llama al 911.", "This is not a medical device: it may fail or not alert. In an emergency, call your local emergency number."))
    }
}

/** The latest workouts; the rest, when asked for. */
@Composable
private fun Sports(all: List<Workout>) = Panel(tr("Deportes", "Sports"), Icons.Run, Move, 7) {
    if (all.isEmpty()) { Text(tr("Los ejercicios que grabes con el reloj aparecerán aquí.", "Workouts recorded with the watch will appear here."), color = Palette.Sub, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp)); return@Panel }
    var more by remember { mutableStateOf(false) }
    for (w in if (more) all else all.take(3)) Column(Modifier.fillMaxWidth().padding(top = 14.dp)) {
        val at = java.time.Instant.ofEpochSecond(w.start).atZone(java.time.ZoneId.systemDefault())
        Row { Text(w.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)); Text("${title(at.toLocalDate())}, ${clock(at.hour * 60 + at.minute)}", color = Palette.Sub, fontSize = 14.sp) }
        Text(listOfNotNull(if (w.seconds < 60) "${w.seconds} s" else span(w.seconds / 60), if (w.meters > 0) distance(w.meters) else null, if (w.kcal > 0) "${number(w.kcal)} kcal" else null,
            if (w.steps > 0) tr("${number(w.steps)} pasos", "${number(w.steps)} steps") else null, if (w.pace > 0) "%d:%02d min/km".format(w.pace / 60, w.pace % 60) else null, if (w.pulse > 0) tr("pulso ${w.pulse}, máximo ${w.top}", "heart rate ${w.pulse}, max ${w.top}") else null).joinToString(" · "),
            fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 3.dp))
    }
    if (all.size > 3) Pill(if (more) tr("Ver menos", "Show less") else tr("Ver los ${all.size}", "Show all ${all.size}"), null, Modifier.padding(top = 14.dp).fillMaxWidth()) { more = !more }
}

private fun distance(meters: Int) = if (meters < 1000) "$meters m" else String.format(Local, "%.2f km", meters / 1000f)

@Composable
private fun Big(value: String, unit: String) = Row(Modifier.padding(top = 6.dp)) {
    Text(value, fontSize = 32.sp, fontWeight = FontWeight.Bold, modifier = Modifier.alignByBaseline())
    Text(" $unit", fontSize = 16.sp, color = Palette.Sub, fontWeight = FontWeight.SemiBold, modifier = Modifier.alignByBaseline())
}

@Composable
private fun Steps(d: DayLog) = Panel(tr("Actividad", "Activity"), Icons.Steps, Move, 3) {
    val t = d.totals
    val done by animateFloatAsState((t.steps / Setup.goal.toFloat()).coerceAtMost(1f), tween(900, easing = EaseOut), label = "goal")
    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(96.dp)) {
            val w = 11.dp.toPx(); val o = Offset(w / 2, w / 2); val s = Size(size.width - w, size.height - w)
            drawArc(Move.copy(alpha = .18f), 0f, 360f, false, o, s, style = Stroke(w))
            if (done > 0f) drawArc(Move, -90f, 360f * done, false, o, s, style = Stroke(w, cap = StrokeCap.Round))
        }
        Column(Modifier.padding(start = 18.dp)) {
            AnimatedContent(t.steps, transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) }, label = "steps") { Text(number(it), fontSize = 38.sp, fontWeight = FontWeight.ExtraBold) }
            Text(tr("pasos de ${number(Setup.goal)}", "steps of ${number(Setup.goal)}"), color = Palette.Sub, fontSize = 14.sp)
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Text(distance(t.meters), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text("${number(t.kcal)} kcal", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
    if (d.hours.any { it > 0 }) {
        Canvas(Modifier.padding(top = 16.dp).fillMaxWidth().height(64.dp)) {
            val top = d.hours.max().toFloat(); val each = size.width / 24; val w = each * .62f
            d.hours.forEachIndexed { i, n ->
                val h = if (n == 0) 3.dp.toPx() else max(5.dp.toPx(), size.height * n / top)
                drawRoundRect(if (n == 0) Palette.Fill else Move, Offset(i * each + (each - w) / 2, size.height - h), Size(w, h), CornerRadius(w / 2.5f))
            }
        }
        Hours()
    }
}

@Composable
private fun Hours() = Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) { for (h in listOf("0:00", "6:00", "12:00", "18:00", "24:00")) Text(h, color = Palette.Dim, fontSize = 12.sp) }

@Composable
private fun PulsePanel(d: DayLog) = Panel(tr("Pulso", "Heart rate"), Icons.Heart, Pulse, 4) {
    val v = d.pulse.map { it.second }
    Big("${v.last()}", tr("ppm", "bpm")); Text(tr("A las ${clock(d.pulse.last().first)} · entre ${v.min()} y ${v.max()}", "At ${clock(d.pulse.last().first)} · between ${v.min()} and ${v.max()}"), color = Palette.Sub, fontSize = 14.sp)
    Canvas(Modifier.padding(top = 14.dp).fillMaxWidth().height(90.dp)) {
        val low = v.min() - 5f; val high = max(v.max() + 5f, low + 30f)
        fun x(m: Int) = size.width * m / 1440f
        fun y(b: Int) = size.height * (1 - (b - low) / (high - low))
        for (k in 0..2) drawLine(Palette.Line, Offset(0f, size.height * k / 2), Offset(size.width, size.height * k / 2), 1.dp.toPx())
        val line = Path(); var before = -1000
        for ((m, b) in d.pulse) {
            // Where the watch was not measuring there is no line.
            if (m - before > 30) { line.moveTo(x(m), y(b)); drawCircle(Pulse, 1.5.dp.toPx(), Offset(x(m), y(b))) } else line.lineTo(x(m), y(b))
            before = m
        }
        drawPath(line, Pulse, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(Pulse, 4.dp.toPx(), Offset(x(d.pulse.last().first), y(v.last())))
    }
    Hours()
}

@Composable
private fun SleepPanel(d: DayLog) = Panel(tr("Sueño", "Sleep"), Icons.Moon, Light, 5) {
    val from = d.sleep.first().start; val to = d.sleep.maxOf { it.end }
    val deep = d.sleep.filter { it.type == 7 }.sumOf { it.minutes }; val light = d.sleep.filter { it.type == 6 }.sumOf { it.minutes }
    fun at(s: Long) = java.time.Instant.ofEpochSecond(s).atZone(java.time.ZoneId.systemDefault()).let { clock(it.hour * 60 + it.minute) }
    Text(span(deep + light), fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
    Text(tr("De ${at(from)} a ${at(to)}", "From ${at(from)} to ${at(to)}"), color = Palette.Sub, fontSize = 14.sp)
    Canvas(Modifier.padding(top = 14.dp).fillMaxWidth().height(56.dp)) {
        val all = max(1f, (to - from).toFloat())
        for (s in d.sleep) {
            val h = if (s.type == 7) size.height else size.height * .6f
            drawRoundRect(if (s.type == 7) Deep else Light, Offset(size.width * (s.start - from) / all, size.height - h), Size(max(1.5.dp.toPx(), size.width * s.minutes * 60 / all - 1.dp.toPx()), h), CornerRadius(3.dp.toPx()))
        }
    }
    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        for ((c, t) in listOf(Deep to tr("Profundo ${span(deep)}", "Deep ${span(deep)}"), Light to tr("Ligero ${span(light)}", "Light ${span(light)}"))) Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(c)); Text(t, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp))
        }
    }
}
