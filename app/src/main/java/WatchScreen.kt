package io.github.aidem12.caratulas

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.ContactsContract
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import android.Manifest
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalDate
import kotlin.math.roundToInt

private val DAYS = listOf("L", "M", "X", "J", "V", "S", "D")

private fun Alarm.when_() = when (days) { 0 -> "Una vez"; 127 -> "Todos los días"; 31 -> "De lunes a viernes"; 96 -> "Fines de semana"; else -> DAYS.filterIndexed { i, _ -> days and (1 shl i) != 0 }.joinToString(" ") }

/** Everything about the watch that is not a face nor health: what HONOR Health has under the device. */
@Composable
fun WatchScreen() {
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Reloj", fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 4.dp).enter(0))
        TieCard(1)
        Box2("Buscar mi reloj", Icons.Bell, 2) { SeekBox() }
        Box2("Mediciones", Icons.Heart, 2) {
            for (m in Measure.entries) { Toggle(m.label, m in Setup.measures) { Setup.measure(m, it) }; Small(m.about) }
            Small("El sueño lo mide el reloj por su cuenta mientras lo llevas puesto.")
            Told(Setup.News.Measures)
        }
        Box2("Alarmas", Icons.Clock, 3) { Alarms() }
        Box2("Contactos", Icons.Person, 4) { Contacts() }
        Box2("El tiempo", Icons.Sun, 5) { SkyBox() }
        Box2("Música y llamadas", Icons.Note, 6) {
            Small("Con la conexión activada, la pantalla de música del reloj maneja lo que suene en el teléfono." + if (BuildConfig.NOTICES) " Para que también vea el título hace falta el permiso de notificaciones, en Avisos." else " Esta versión de la app no puede ver el título de la canción.")
            Small("Las llamadas del teléfono suenan en el reloj por la conexión de manos libres que mantiene Android: en Bluetooth, el reloj debe tener activado «Llamadas»." + if (BuildConfig.NOTICES) " Las de WhatsApp y similares llegan como aviso." else "")
            Small("«Buscar teléfono», en el reloj, hace sonar este teléfono aunque esté en silencio.")
        }
        Box2("Deporte al aire libre", Icons.Run, 7) { PlaceBox() }
        Box2("Tus datos y tu meta", Icons.Steps, 7) { Me() }
        Box2("Hábitos", Icons.Watch, 8) {
            Toggle("Encender al levantar la muñeca", Setup.raise) { Setup.raise(it) }
            Toggle("Recordarme que me mueva", Setup.stand) { Setup.stand(it) }
            Small("Avisa después de una hora sin moverte, de 8:00 a 21:00.")
            Told(Setup.News.Habits)
        }
    }
}

@Composable
private fun Box2(title: String, icon: ImageVector, index: Int, content: @Composable ColumnScope.() -> Unit) = Panel(title, icon, Palette.Sub, index) {
    Column(Modifier.padding(top = 12.dp).fillMaxWidth().animateContentSize(tween(250)), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable
private fun Small(text: String) = Text(text, color = Palette.Sub, fontSize = 14.sp, lineHeight = 20.sp)

/** Only when the watch turned it down. */
@Composable
private fun Told(what: Setup.News) { if (Live.refused == what) Text("El reloj no aceptó el cambio.", color = Color(0xFFFFD60A), fontSize = 14.sp) }

@Composable
fun Field(value: String, hint: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) =
    BasicTextField(value, onChange, singleLine = true, textStyle = TextStyle(Color.White, 16.sp), cursorBrush = SolidColor(Palette.Accent), modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Palette.Fill).padding(13.dp),
        decorationBox = { inner -> Box { if (value.isEmpty()) Text(hint, color = Palette.Sub, fontSize = 16.sp); inner() } })

// ---- alarms ----

@Composable
private fun Alarms() {
    val all = Setup.alarms
    var open by remember { mutableStateOf<Int?>(null) }
    if (all == null) { Small("Conecta el reloj para ver las que ya tiene."); return }
    if (all.isEmpty()) Small("Suenan en el reloj aunque el teléfono esté lejos.")
    fun put(i: Int, a: Alarm) = Setup.alarms(all.toMutableList().also { it[i] = a })
    all.forEachIndexed { i, a ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).pressable(scale = .97f) { open = if (open == i) null else i }) {
                Text(a.time, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = if (a.on) Color.White else Palette.Sub)
                Text("${a.name} · ${a.when_()}", color = Palette.Sub, fontSize = 14.sp)
            }
            Switch(a.on, { put(i, a.copy(on = it)) }, colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF34C759), checkedThumbColor = Color.White))
        }
        if (open == i) AlarmEditor(a, onDelete = { open = null; Setup.alarms(all - a) }) { put(i, it) }
    }
    if (all.size < Alarm.MOST) Pill("Añadir alarma", Icons.Add, Modifier.fillMaxWidth()) { open = all.size; Setup.alarms(all + Alarm(7, 0, 31)) }
    Told(Setup.News.Alarms)
}

@Composable
private fun AlarmEditor(a: Alarm, onDelete: () -> Unit, onChange: (Alarm) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    // What is being moved is shown at once and told to the watch when it stops.
    var now by remember { mutableStateOf(a) }
    LaunchedEffect(now) { if (now != a) { delay(600); onChange(now) } }
    Slide("Hora", now.hour.toFloat(), 0f..23f, "${now.hour}") { now = now.copy(hour = it.roundToInt()) }
    Slide("Minutos", now.minute.toFloat(), 0f..59f, "%02d".format(now.minute)) { now = now.copy(minute = it.roundToInt()) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        DAYS.forEachIndexed { i, d ->
            val on = now.days and (1 shl i) != 0
            Box(Modifier.size(38.dp).pressable(scale = .88f) { now = now.copy(days = now.days xor (1 shl i)) }.clip(CircleShape).background(if (on) Color.White else Palette.Fill), contentAlignment = Alignment.Center) {
                Text(d, color = if (on) Color.Black else Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
    Field(now.name, "Nombre") { now = now.copy(name = it.take(20)) }
    Pill("Quitar esta alarma", Icons.Delete, Modifier.fillMaxWidth(), onClick = onDelete)
}

// ---- contacts ----

@Composable
private fun Contacts() {
    val context = LocalContext.current
    // Android's own list hands over only the one that is chosen: the app never sees the rest.
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val uri = r.data?.data
        if (r.resultCode != Activity.RESULT_OK || uri == null) return@rememberLauncherForActivityResult
        val got = try {
            context.contentResolver.query(uri, arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null)?.use {
                if (it.moveToFirst()) Contact(Notice.trim(it.getString(0), 30), it.getString(1).orEmpty().filter { c -> c.isDigit() || c == '+' || c == '*' || c == '#' }) else null
            }
        } catch (e: Exception) { Log.w(Watch.TAG, "contacto", e); null }
        when {
            got == null || got.number.isEmpty() -> Toast.makeText(context, "Ese contacto no tiene un número que se pueda usar", Toast.LENGTH_LONG).show()
            Setup.contacts.any { it.number == got.number } -> Toast.makeText(context, "Ya estaba en la lista", Toast.LENGTH_SHORT).show()
            else -> Setup.contacts(Setup.contacts + got)
        }
    }
    val all = Setup.contacts
    Small(if (all.isEmpty()) "Elige a quién podrás llamar desde el reloj, hasta $CONTACTS." else "${all.size} de $CONTACTS en el reloj.")
    for (c in all) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(c.name.ifEmpty { c.number }, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1); Text(c.number, color = Palette.Sub, fontSize = 14.sp) }
        IconTap(Icons.Clear, "Quitar a ${c.name}", tint = Palette.Sub) { Setup.contacts(all - c) }
    }
    if (all.size < CONTACTS) Pill("Añadir contacto", Icons.Add, Modifier.fillMaxWidth()) {
        try { pick.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)) } catch (_: ActivityNotFoundException) { Toast.makeText(context, "No hay una app de contactos", Toast.LENGTH_LONG).show() }
    }
    Told(Setup.News.Contacts)
}

/** As many as the watch says it holds. */
private const val CONTACTS = 30

// ---- weather ----

@Composable
private fun SkyBox() {
    val place = Sky.place
    if (place != null) {
        val w = Sky.weather
        LaunchedEffect(place) { if (Sky.weather == null) Sky.look() }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(place.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(if (w == null) Sky.trouble ?: "Consultando…" else "${w.says} · de ${w.low}° a ${w.high}°", color = Palette.Sub, fontSize = 14.sp)
            }
            if (w != null) Text("${w.now}°", fontSize = 30.sp, fontWeight = FontWeight.Bold)
        }
        Pill("Cambiar de ciudad", null, Modifier.fillMaxWidth()) { Sky.choose(null) }
        Small("Datos de Open-Meteo.com. Se actualizan cada hora con la conexión activada.")
        Told(Setup.News.Weather)
        return
    }
    var text by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<Place>?>(null) }
    var failed by remember { mutableStateOf(false) }
    Small("Elige tu ciudad y el reloj mostrará el tiempo. Para eso consulta Open-Meteo por internet con el lugar que elijas aquí, sin usar tu ubicación.")
    Field(text, "Buscar ciudad") { text = it.take(40) }
    LaunchedEffect(text) {
        failed = false
        if (text.trim().length < 3) { found = null; return@LaunchedEffect }
        delay(500)
        found = Sky.search(text); failed = found == null
    }
    if (failed) Small("No se pudo buscar. Comprueba que el teléfono tenga internet.")
    if (found?.isEmpty() == true) Small("No encuentro esa ciudad.")
    for (p in found.orEmpty().take(6)) Column(Modifier.fillMaxWidth().pressable(scale = .97f) { Sky.choose(p) }.padding(vertical = 3.dp)) {
        Text(p.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold); Text(p.about, color = Palette.Sub, fontSize = 14.sp)
    }
}

// ---- the person ----

@Composable
private fun Me() {
    val saved = Setup.person
    var goal by remember { mutableStateOf(Setup.goal) }
    LaunchedEffect(goal) { if (goal != Setup.goal) { delay(600); Setup.goal(goal) } }
    Slide("Meta de pasos", goal.toFloat(), 2000f..20000f, "$goal") { goal = (it / 500).roundToInt() * 500 }
    if (saved == null) {
        Small("Con tu estatura y tu peso, el reloj calcula mejor la distancia y las calorías. Solo se mandan al reloj.")
        Pill("Poner mis datos", null, Modifier.fillMaxWidth()) { Setup.person(Person()) }
        return
    }
    var p by remember { mutableStateOf(saved) }
    LaunchedEffect(p) { if (p != Setup.person) { delay(600); Setup.person(p) } }
    Slide("Estatura", p.height.toFloat(), 100f..220f, "${p.height} cm") { p = p.copy(height = it.roundToInt()) }
    Slide("Peso", p.weight.toFloat(), 30f..200f, "${p.weight} kg") { p = p.copy(weight = it.roundToInt()) }
    val year = LocalDate.now().year
    Slide("Año de nacimiento", p.born.toFloat(), (year - 95f)..(year - 8f), "${p.born}") { p = p.copy(born = it.roundToInt()) }
    Chips(listOf(false, true), p.woman, { if (it) "Mujer" else "Hombre" }) { p = p.copy(woman = it) }
    Told(Setup.News.Person)
}

// ---- the watch lost at home ----

@Composable
private fun SeekBox() {
    Small("Hace sonar y vibrar el reloj durante un minuto, o hasta que lo pares.")
    when {
        Live.seeking -> SolidButton("Parar", null) { Live.seek(false) }
        Live.tie == Tie.On -> Pill("Hacer sonar el reloj", null, Modifier.fillMaxWidth()) { Live.seek(true) }
        !Live.enabled -> Small("Activa «Mantener la conexión» para poder usarlo.")
        else -> Small("Ahora no hay conexión: puede estar lejos, apagado o sin batería. Acércate por la casa; en cuanto se conecte podrás hacerlo sonar.")
    }
    if (Live.mute) Text("El reloj no aceptó la orden.", color = Color(0xFFFFD60A), fontSize = 14.sp)
}

// ---- the phone's GPS ----

/** The watch has no GPS: whether it may use the phone's, and what is missing. */
@Composable
private fun PlaceBox() {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(Gps.allowed(context)) }; var always by remember { mutableStateOf(Gps.always(context)) }
    fun look() { allowed = Gps.allowed(context); always = Gps.always(context) }
    LifecycleResumeEffect(Unit) { look(); onPauseOrDispose {} }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { got ->
        look()
        if (allowed) Live.placeAllowed(context)
        // Android doesn't ask a second time: from then on it is only in the settings.
        else if (got.isNotEmpty()) context.open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
    }
    Small("Tu reloj no tiene GPS: al empezar una carrera o una caminata le pide la posición al teléfono. Solo se usa mientras dura el ejercicio y solo se manda al reloj.")
    if (!allowed) { SolidButton("Permitir la ubicación", null) { ask.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }; return }
    if (Gps.lack == Gps.Lack.Off) Text("El reloj pidió la posición y la ubicación del teléfono estaba apagada.", color = Color(0xFFFFD60A), fontSize = 14.sp, lineHeight = 20.sp)
    else Small(if (Gps.working) "Mandando tu posición al reloj ahora mismo." else "Listo: el reloj ya puede usarlo.")
    if (!always && Build.VERSION.SDK_INT >= 29) {
        Small("Si el teléfono se reinicia, abre la app una vez antes del ejercicio. Para que no haga falta, elige «Permitir todo el tiempo».")
        Pill("Permitir todo el tiempo", null, Modifier.fillMaxWidth()) { ask.launch(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION)) }
    }
}

/** Over everything while the phone rings because the watch is looking for it. */
@Composable
fun LostCard(modifier: Modifier) = Column(modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Palette.Surface).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text("Tu reloj está buscando este teléfono", fontSize = 18.sp, fontWeight = FontWeight.Bold)
    SolidButton("Parar el sonido", null) { Live.phoneFound() }
}
