package io.github.aidem12.caratulas

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val Green = Color(0xFF34C759)

@Composable
fun FaceScreen(face: Face, onBack: () -> Unit, onShelf: () -> Unit, onEdit: () -> Unit, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    var deleting by remember { mutableStateOf(false) }
    var resetting by remember { mutableStateOf(false) }
    val original = remember(face) { face.original() }
    val sending = Watch.sending.let { if ((it is Sending.Failed || it is Sending.Done) && Watch.about != face.id) null else it }
    val busy = sending != null && sending !is Sending.Failed && sending !is Sending.Done
    val leave = { Watch.clear(); onBack() }
    // The phone's own way back leaves the page just like the arrow does.
    BackHandler { leave() }

    // The phone stays awake while the face travels.
    val view = LocalView.current
    DisposableEffect(busy) { view.keepScreenOn = busy; onDispose { view.keepScreenOn = false } }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { Watch.send(context, face) }
    var asked by remember { mutableStateOf(false) }
    fun send() {
        if (Watch.permitted(context)) Watch.send(context, face)
        else if (asked) context.openDetails(context.packageName)
        else { asked = true; permission.launch(Manifest.permission.BLUETOOTH_CONNECT) }
    }

    // The ones that move by themselves on the watch do it here too, except while the face travels.
    var moving by remember(face) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(face, busy) {
        if (face.background.fill != Fill.Vault || busy) return@LaunchedEffect
        val d = withContext(Studio.drawing) { Studio.painter.draw(face) }; val pace = d.pace ?: return@LaunchedEffect
        var n = 0
        while (true) { moving = withContext(Studio.drawing) { d.paint(Studio.now(), n * pace).asImageBitmap() }; n++; delay(pace.toLong()) }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth()) { BackRow(tr("Carátulas", "Faces"), onBack = leave) }
        Text(face.name, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 20.dp).enter(0))
        WatchPicture(moving ?: Studio.pictures[face.id], Modifier.padding(top = 18.dp, bottom = 22.dp).fillMaxWidth(.66f).enter(1, pop = true), edge = 9f)
        Box(Modifier.padding(horizontal = 20.dp).fillMaxWidth().animateContentSize(tween(300, easing = EaseOut)), contentAlignment = Alignment.Center) {
            AnimatedContent(sending, contentKey = { it?.javaClass }, transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) }, label = "sending") { now ->
                when (now) {
                    null -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SolidButton(tr("Enviar al reloj", "Send to watch"), Icons.Watch) { send() }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Pill(tr("Editar", "Edit"), Icons.Edit, Modifier.weight(1f), onClick = onEdit)
                            Pill(tr("Duplicar", "Duplicate"), Icons.Copy, Modifier.weight(1f)) { val copy = face.copy(id = Studio.newId(), name = tr("${face.name} (copia)", "${face.name} (copy)")); Studio.put(copy); onOpen(copy.id) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (original != null) Pill(tr("Restaurar", "Reset"), Icons.Undo, Modifier.weight(1f)) { resetting = true }
                            Pill(tr("Borrar", "Delete"), Icons.Delete, Modifier.weight(1f)) { deleting = true }
                        }
                    }
                    is Sending.Failed -> Failed(now, onEdit = { Watch.clear(); onEdit() }, onRetry = ::send, onShelf = { Watch.clear(); onShelf() })
                    is Sending.Done -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Check, null, tint = Green, modifier = Modifier.size(44.dp))
                        Text(if (now.shown) tr("Ya está en el reloj", "It's on the watch") else tr("Ya está guardada en el reloj", "Saved on the watch"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(if (now.shown && Live.enabled) tr("La conexión con el reloj sigue activa.", "The connection to the watch is still active.") else if (now.shown) tr("Puedes volver a abrir HONOR Health para que siga sincronizando.", "You can reopen HONOR Health to continue syncing.") else tr("El reloj la guardó, pero sigue mostrando otra. Mantén pulsada la pantalla del reloj y elígela.", "The watch saved it but is still showing another one. Long-press the watch screen and select it."),
                            color = Palette.Sub, fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center)
                        if (!Live.enabled && Watch.healthInstalled(context)) SolidButton(tr("Abrir HONOR Health", "Open HONOR Health"), null) { context.packageManager.getLaunchIntentForPackage(Watch.HEALTH)?.let(context::open) }
                        Pill(tr("Listo", "Done"), null, Modifier.fillMaxWidth()) { Watch.clear() }
                    }
                    else -> Working(sending ?: now)
                }
            }
        }
    }
    if (resetting && original != null) Question(tr("¿Restaurar «${face.name}»?", "Reset \"${face.name}\"?"), tr("Vuelve a como venía con la app y se pierden los cambios que le hiciste. Las demás carátulas y la del reloj se quedan como están.", "It goes back to how it came with the app, and your changes to it are lost. Your other faces and the one on the watch stay as they are."), tr("Restaurar", "Reset"), onDismiss = { resetting = false }) {
        resetting = false; Studio.put(original)
    }
    if (deleting) Question(tr("¿Borrar «${face.name}»?", "Delete \"${face.name}\"?"), tr("Se quita de este teléfono. La que tengas en el reloj no cambia.", "It will be removed from this phone. The one on the watch stays."), tr("Borrar", "Delete"), onDismiss = { deleting = false }) {
        deleting = false; leave(); Studio.remove(face.id)
    }
}

@Composable
private fun Working(now: Sending) {
    val label = when (now) {
        Sending.Making -> tr("Preparando la carátula…", "Preparing the face…")
        is Sending.Connecting -> if (now.again) tr("El reloj está dejando libre su sitio…", "The watch is freeing up its slot…") else tr("Conectando con el reloj…", "Connecting to the watch…")
        is Sending.Copying -> tr("Enviando… ${(now.progress * 100).toInt()} %", "Sending… ${(now.progress * 100).toInt()}%")
        else -> tr("Poniéndola en el reloj…", "Applying to the watch…")
    }
    val part = when (now) { Sending.Making -> .02f; is Sending.Connecting -> .06f; is Sending.Copying -> .1f + .85f * now.progress; else -> .97f }
    val shown by animateFloatAsState(part, tween(350, easing = EaseOut), label = "progress")
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Palette.Fill)) { Box(Modifier.fillMaxWidth(shown).fillMaxHeight().clip(CircleShape).background(Palette.Accent)) }
        Spacer(Modifier.height(12.dp))
        Text(tr("Deja el reloj cerca del teléfono.", "Keep the watch close to the phone."), color = Palette.Sub, fontSize = 14.sp)
    }
}

@Composable
private fun Failed(f: Sending.Failed, onEdit: () -> Unit, onRetry: () -> Unit, onShelf: () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Trouble(f.reason, f.need, onRetry, onEdit, onShelf)
        Pill(tr("Ahora no", "Not now"), null, Modifier.fillMaxWidth()) { Watch.clear() }
    }
}

/** What is in the way of reaching the watch, and the button that puts it right. */
@Composable
fun Trouble(reason: String, need: Need, onRetry: () -> Unit, onEdit: () -> Unit = {}, onShelf: () -> Unit = {}) {
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) onRetry() }
    val bluetooth = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { if (it.resultCode == android.app.Activity.RESULT_OK) onRetry() }
    var asked by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Note(reason + if (need == Need.CloseHealth) tr("\n\n1. Toca «Cerrar HONOR Health» y después «Forzar detención» (abajo).\n2. Vuelve aquí y toca «Reintentar».\n\nTus datos y el vínculo con el reloj no se pierden.", "\n\n1. Tap \"Close HONOR Health\" then \"Force stop\" (at the bottom).\n2. Come back here and tap \"Retry\".\n\nYour data and watch pairing are not lost.") else "")
        when (need) {
            Need.CloseHealth -> { SolidButton(tr("Cerrar HONOR Health", "Close HONOR Health"), null) { context.openDetails(Watch.HEALTH) }; Pill(tr("Reintentar", "Retry"), Icons.Refresh, Modifier.fillMaxWidth(), onClick = onRetry) }
            Need.Bluetooth -> SolidButton(tr("Encender Bluetooth", "Turn on Bluetooth"), null) { try { bluetooth.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) } catch (_: Exception) { context.open(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) } }
            Need.Permission -> SolidButton(tr("Dar permiso", "Grant permission"), null) { if (Watch.permitted(context)) onRetry() else if (asked) context.openDetails(context.packageName) else { asked = true; permission.launch(Manifest.permission.BLUETOOTH_CONNECT) } }
            Need.Pair -> { SolidButton(tr("Abrir Bluetooth", "Open Bluetooth"), null) { context.open(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }; Pill(tr("Reintentar", "Retry"), Icons.Refresh, Modifier.fillMaxWidth(), onClick = onRetry) }
            Need.Room -> SolidButton(tr("Ver las del reloj", "View watch faces"), Icons.Watch, onShelf)
            Need.Edit -> SolidButton(tr("Editar", "Edit"), Icons.Edit, onEdit)
            Need.Retry -> SolidButton(tr("Reintentar", "Retry"), Icons.Refresh, onRetry)
        }
    }
}

/** The main action of a page: red, with white text. */
@Composable
fun SolidButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).pressable(scale = .96f, onClick = onClick).clip(RoundedCornerShape(12.dp)).background(Palette.Accent).padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

fun Context.open(intent: Intent) {
    try { startActivity(intent) } catch (_: ActivityNotFoundException) { Toast.makeText(this, tr("Este teléfono no puede abrir esa pantalla", "This phone cannot open that screen"), Toast.LENGTH_LONG).show() }
}

private fun Context.openDetails(app: String) = open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app, null)))
