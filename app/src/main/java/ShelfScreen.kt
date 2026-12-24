package io.github.aidem12.caratulas

import android.content.Context
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** The faces the watch has inside, as it last told. */
object Shelf {
    var faces by mutableStateOf<List<Installed>?>(null)
        private set
    /** What is being done, and to which face (none: only reading the list). */
    var doing by mutableStateOf<Pair<String, String?>?>(null)
        private set
    var trouble by mutableStateOf<Pair<String, Need>?>(null)
        private set
    private var job: Job? = null

    fun stale() { faces = null }
    fun load(c: Context) = run(c, "Leyendo las carátulas del reloj…", null) { it.installed() }
    fun show(c: Context, f: Installed) = run(c, "Poniéndola en el reloj…", f.id) { it.show(f) }
    fun remove(c: Context, f: Installed) = run(c, "Borrándola del reloj…", f.id) { it.remove(f) }

    private fun run(c: Context, what: String, id: String?, work: (WatchLink) -> List<Installed>) {
        if (job?.isActive == true) return
        val app = c.applicationContext
        job = Studio.scope.launch {
            doing = what to id; trouble = null
            try { faces = Watch.visit(app, work) }
            catch (e: CancellationException) { throw e }
            catch (e: Watch.Stop) { trouble = e.message!! to e.need }
            catch (e: Refused) { trouble = e.message!! to Need.Retry }
            catch (e: Exception) { Log.w(Watch.TAG, "carátulas del reloj", e); trouble = "Se cortó la conexión con el reloj." to Need.Retry }
            finally { doing = null }
        }
    }
}

/** What is inside the watch: to put another one on or to make room. */
@Composable
fun ShelfScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var deleting by remember { mutableStateOf<Installed?>(null) }
    LaunchedEffect(Unit) { Shelf.load(context) }
    val doing = Shelf.doing
    val all = Shelf.faces
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
        BackRow("Carátulas", onBack = onBack)
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp).enter(0), verticalAlignment = Alignment.CenterVertically) {
                Text("En el reloj", fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                Pill("Actualizar", Icons.Refresh, busy = doing != null) { Shelf.load(context) }
            }
            Shelf.trouble?.let { (reason, need) -> Trouble(reason, need, onRetry = { Shelf.load(context) }) }
            if (all == null) { if (doing != null) Text(doing.first, color = Palette.Sub, fontSize = 15.sp, modifier = Modifier.padding(start = 4.dp)); return@Column }
            val (own, others) = all.partition { it.factory }.let { (a, b) -> b to a }
            Title("Descargadas (${own.size} de ${Watch.ROOM})")
            if (own.size >= Watch.ROOM) Note("El reloj está lleno: no admite más descargadas hasta que borres una." + if (own.any { it.id == Watch.ID }) " Las que envías desde esta app no ocupan más, siempre cambian la misma." else "")
            if (own.isEmpty()) Note("El reloj solo tiene las carátulas con las que vino.")
            own.forEachIndexed { i, f -> Line(f, label(context, f, i), doing, true) { deleting = f } }
            if (own.size > 1) Text("El reloj no dice cómo se llaman las descargadas con HONOR Health. Para reconocer una, tócale «Poner» y mírala en el reloj.", color = Palette.Sub, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(horizontal = 4.dp))
            Title("De fábrica (${others.size})")
            others.forEachIndexed { i, f -> Line(f, "De fábrica ${i + 1}", doing, false) {} }
            Text("Vienen con el reloj y no se pueden borrar.", color = Palette.Sub, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp))
        }
    }
    deleting?.let { f ->
        val name = label(context, f, all.orEmpty().filter { !it.factory }.indexOfFirst { it.id == f.id })
        Question("¿Borrar «$name» del reloj?", if (f.id == Watch.ID) "Se quita del reloj. El diseño sigue guardado en esta app y puedes volver a enviarlo." else "Se quita del reloj y no se puede deshacer. Para recuperarla tendrías que descargarla otra vez desde HONOR Health.",
            "Borrar", onDismiss = { deleting = null }) { deleting = null; Shelf.remove(context, f) }
    }
}

/** The one this app sends has a name; of the others the watch only tells a number. */
private fun label(c: Context, f: Installed, i: Int) =
    if (f.id == Watch.ID) c.getSharedPreferences("reloj", Context.MODE_PRIVATE).getString("nombre", null) ?: "La de esta app" else "Descargada ${i + 1}"

@Composable
private fun Title(text: String) = Text(text, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, top = 10.dp))

@Composable
private fun Line(f: Installed, name: String, doing: Pair<String, String?>?, removable: Boolean, onDelete: () -> Unit) {
    val context = LocalContext.current
    val mine = doing?.second == f.id
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Palette.Surface).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        val face = if (f.id == Watch.ID) remember { context.getSharedPreferences("reloj", Context.MODE_PRIVATE).getString("cara", null) } else null
        val picture = face?.let { Studio.pictures[it] }
        if (picture != null) WatchPicture(picture, Modifier.size(48.dp, 55.dp), edge = 2f)
        else Box(Modifier.size(48.dp, 55.dp).clip(WatchShape).background(Palette.Fill), contentAlignment = Alignment.Center) { Icon(Icons.Watch, null, tint = Palette.Sub, modifier = Modifier.size(22.dp)) }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text(if (mine) doing!!.first else if (f.active) "Puesta ahora" else "N.º ${f.id}", color = if (f.active && !mine) Color(0xFF34C759) else Palette.Sub, fontSize = 14.sp)
        }
        if (!f.active) {
            Pill("Poner", null, busy = mine) { if (doing == null) Shelf.show(context, f) }
            if (removable) IconTap(Icons.Delete, "Borrar $name", tint = if (doing == null) Palette.Accent else Palette.Dim) { if (doing == null) onDelete() }
        }
    }
}
