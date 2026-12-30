package io.github.aidem12.caratulas

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Two at a time: opening dozens of icons at once leaves nothing for moving the list. */
private val reading = Dispatchers.IO.limitedParallelism(2)

private class Entry(val id: String, val name: String)

/** What most people want on the wrist, for when no app has told anything yet. */
private val COMMON = listOf("com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "com.google.android.apps.messaging", "com.google.android.gm", "com.facebook.orca", "com.instagram.android", "com.google.android.calendar")
private const val FEW = 6

/** The list and the icons are read once: going down it only draws. */
private object AppList {
    var apps by mutableStateOf<List<Entry>>(emptyList())
    val icons = java.util.concurrent.ConcurrentHashMap<String, ImageBitmap>()

    fun few() = (NoticeRules.recent + COMMON).distinct().mapNotNull { id -> apps.firstOrNull { it.id == id } }.let { l -> (l + (apps - l.toSet())).take(FEW) }
}

private suspend fun entries(c: Context): List<Entry> = withContext(Dispatchers.IO) {
    val pm = c.packageManager
    pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).map { it.activityInfo.packageName }.distinct().filter { it != c.packageName }
        .mapNotNull { p -> runCatching { Entry(p, pm.getApplicationLabel(pm.getApplicationInfo(p, 0)).toString()) }.getOrNull() }.sortedWith(compareBy(java.text.Collator.getInstance(if (Language.english) java.util.Locale.ENGLISH else java.util.Locale("es"))) { it.name })
}

@Composable
fun NoticeScreen() {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(NoticeRules.allowed(context)) }
    // The permission is given in the phone's settings: look again on the way back.
    LifecycleResumeEffect(Unit) { allowed = NoticeRules.allowed(context); onPauseOrDispose {} }
    LaunchedEffect(Unit) { AppList.apps = entries(context) }
    var all by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    // Only looked at on coming in: the rows don't jump while they are being read.
    val few = remember(AppList.apps) { AppList.few() }
    val shown = remember(AppList.apps, all, search) { if (!all) few else AppList.apps.filter { search.isBlank() || it.name.contains(search.trim(), true) } }
    val bars = WindowInsets.systemBars.asPaddingValues()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, bars.calculateTopPadding() + 12.dp, 16.dp, bars.calculateBottomPadding() + 96.dp)) {
        item { Text(tr("Avisos", "Notices"), fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 4.dp, bottom = 14.dp).enter(0)) }
        item { TieCard(1) }
        item {
            Column(Modifier.padding(top = 14.dp).fillMaxWidth().enter(2).clip(RoundedCornerShape(18.dp)).background(Palette.Surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Toggle(tr("Mandar los avisos al reloj", "Send notices to watch"), NoticeRules.on) { NoticeRules.turn(it) }
                if (NoticeRules.on) {
                    if (!allowed) {
                        Text(tr("Android te pide permiso para que esta app lea las notificaciones. Solo se mandan al reloj: no se guardan ni salen a internet.", "Android requires permission for this app to read notifications. They are only sent to the watch: not stored or sent to the internet."), color = Palette.Sub, fontSize = 14.sp, lineHeight = 20.sp)
                        SolidButton(tr("Dar permiso", "Grant permission"), null) { context.open(NoticeRules.settings(context)) }
                        if (Build.VERSION.SDK_INT >= 33) {
                            Text(tr("¿Sale «Ajuste restringido» o no se queda activado? Android lo bloquea en las apps que no vienen de Play Store. Después de intentarlo una vez, abre la información de la app, toca los tres puntos de arriba, elige «Permitir ajustes restringidos» y vuelve a «Dar permiso».", "Getting \"Restricted setting\" or it won't stay enabled? Android blocks this for apps not from the Play Store. After trying once, open the app info, tap the three dots at the top, choose \"Allow restricted settings\" and try \"Grant permission\" again."), color = Palette.Sub, fontSize = 14.sp, lineHeight = 20.sp)
                            Pill(tr("Información de la app", "App info"), null, Modifier.fillMaxWidth()) { context.open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }
                        }
                    }
                    if (!Live.enabled) Text(tr("Activa «Mantener la conexión» para que lleguen.", "Enable \"Keep connection\" for them to arrive."), color = Palette.Sub, fontSize = 14.sp)
                    Toggle(tr("Solo con la pantalla apagada", "Only when screen is off"), NoticeRules.onlyAway) { NoticeRules.away(it) }
                    if (Live.enabled) Pill(tr("Mandar un aviso de prueba", "Send a test notice"), null, Modifier.fillMaxWidth()) { Live.test() }
                    Live.said?.let { Text(it, color = Palette.Sub, fontSize = 14.sp) }
                }
            }
        }
        if (NoticeRules.on) {
            item { Text("Apps", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 6.dp)) }
            if (all) item { Box(Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) { Field(search, tr("Buscar app", "Search app")) { search = it.take(40) } } }
            items(shown, key = { it.id }, contentType = { "app" }) { a ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(a.id)
                    Box(Modifier.padding(start = 12.dp)) { Toggle(a.name, a.id !in NoticeRules.silenced) { NoticeRules.silence(a.id, !it) } }
                }
            }
            if (AppList.apps.size > FEW) item { Pill(if (all) tr("Ver menos", "Show less") else tr("Ver todas (${AppList.apps.size})", "Show all (${AppList.apps.size})"), null, Modifier.padding(top = 10.dp).fillMaxWidth()) { all = !all; search = "" } }
        }
    }
}

@Composable
private fun AppIcon(id: String) {
    val context = LocalContext.current
    var icon by remember(id) { mutableStateOf(AppList.icons[id]) }
    if (icon == null) LaunchedEffect(id) { icon = withContext(reading) { runCatching { context.packageManager.getApplicationIcon(id).toBitmap(108, 108).asImageBitmap().also { it.prepareToDraw(); AppList.icons[id] = it } }.getOrNull() } }
    Box(Modifier.size(36.dp)) { icon?.let { Image(it, null, Modifier.fillMaxSize()) } }
}
