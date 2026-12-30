package io.github.aidem12.caratulas

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/** Where a sending is. */
sealed interface Sending {
    data object Making : Sending
    data class Connecting(val again: Boolean = false) : Sending
    data class Copying(val progress: Float) : Sending
    data object Checking : Sending
    data class Done(val shown: Boolean) : Sending
    data class Failed(val reason: String, val need: Need = Need.Retry) : Sending
}

/** What the person has to do before trying again. */
enum class Need { Retry, Permission, Bluetooth, Pair, CloseHealth, Edit, Room }

/** The watch: finding it among the paired devices and sending it a face. */
@SuppressLint("MissingPermission")
object Watch {
    const val TAG = "Caratulas"
    const val HEALTH = "com.hihonor.health"

    /**
     * The place on the watch every face of this app goes to (the one of the free face its layout comes from), so a new
     * one takes the place of the one before and never touches the others.
     */
    const val ID = "801043357"
    /** How many downloaded faces the watch keeps (seen on the real one: with these it turns down any other). */
    const val ROOM = 5
    private const val CHANNEL = 2
    private const val SILENCE_MS = 15_000L

    var sending by mutableStateOf<Sending?>(null)
        private set
    /** The face that `sending` is about: how it ended is only told on that one's page. */
    var about by mutableStateOf<String?>(null)
        private set
    private var job: Job? = null
    val busy get() = job?.isActive == true

    fun permitted(context: Context) = Build.VERSION.SDK_INT < 31 || context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    private fun adapter(context: Context) = context.getSystemService(BluetoothManager::class.java)?.adapter

    /** Models with the same screen size (390×450) and protocol. */
    fun find(context: Context): BluetoothDevice? = if (!permitted(context)) null else
        adapter(context)?.bondedDevices.orEmpty().firstOrNull { val n = it.name.orEmpty(); n.contains("HONOR", true) && (n.contains("2i", true) || n.contains("X5i", true)) }

    fun healthInstalled(context: Context) = context.packageManager.getLaunchIntentForPackage(HEALTH) != null

    fun clear() { if (!busy) sending = null }

    fun send(context: Context, face: Face) {
        if (busy) return
        about = face.id
        val app = context.applicationContext
        job = Studio.scope.launch {
            sending = try {
                deliver(app, face)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Stop) {
                Sending.Failed(e.message!!, e.need)
            } catch (e: Throwable) {
                Log.w(TAG, "envío", e)
                Sending.Failed(tr("Se cortó el envío: ${e.message ?: e.javaClass.simpleName}", "Transfer interrupted: ${e.message ?: e.javaClass.simpleName}"))
            }
        }
    }

    internal class Stop(message: String, val need: Need) : Exception(message)

    /** The paired watch, or what is missing to reach it. */
    private fun ready(app: Context): BluetoothDevice {
        if (!permitted(app)) throw Stop(tr("Hace falta tu permiso para hablar con el reloj por Bluetooth.", "Bluetooth permission is needed to talk to the watch."), Need.Permission)
        if (adapter(app)?.isEnabled != true) throw Stop(tr("El Bluetooth del teléfono está apagado.", "Bluetooth is turned off."), Need.Bluetooth)
        return find(app) ?: throw Stop(tr("No encuentro un HONOR Choice Watch 2i vinculado con este teléfono.", "No paired HONOR watch found on this phone."), Need.Pair)
    }

    internal fun connect(app: Context): BluetoothSocket { val d = ready(app); return try { open(d) } catch (_: IOException) { throw taken(app) } }

    private suspend fun deliver(app: Context, face: Face): Sending {
        val device = ready(app)
        sending = Sending.Making
        val file = try { Studio.file(face, Format.of(device.name.orEmpty())) } catch (e: IllegalStateException) { throw Stop(e.message ?: tr("No se pudo preparar la carátula.", "Could not prepare the face."), Need.Edit) }
        Log.i(TAG, "«${face.name}»: ${file.size} bytes")
        return Live.alone { put(app, device, file) }.also {
            app.getSharedPreferences("reloj", Context.MODE_PRIVATE).edit().putString("cara", face.id).putString("nombre", face.name).apply()
            Shelf.stale()
        }
    }

    /** A short talk with the watch, on its own connection. */
    internal suspend fun <T> visit(app: Context, work: (WatchLink) -> T): T {
        val device = ready(app)
        return Live.alone { withContext(Dispatchers.IO) { session(app, device, work) } }
    }

    internal suspend fun put(app: Context, device: BluetoothDevice, file: ByteArray): Sending {
        // Taking the place of the face on screen needs a second go: in the first, the watch only puts another one up.
        repeat(3) { attempt ->
            sending = Sending.Connecting(attempt > 0)
            if (attempt > 0) delay(2500)
            try {
                return withContext(Dispatchers.IO) { session(app, device) { link -> transfer(app, link, file, Format.of(device.name.orEmpty()).series) } }
            } catch (_: WatchBusy) {
                Log.i(TAG, "la carátula estaba en uso; otro intento")
            }
        }
        throw Stop(tr("El reloj sigue usando la carátula anterior. Pon otra en el reloj y vuelve a enviar.", "The watch is still using the previous face. Switch to another one on the watch and try again."), Need.Retry)
    }

    private fun transfer(app: Context, link: WatchLink, file: ByteArray, series: String): Sending {
        val prefs = app.getSharedPreferences("reloj", Context.MODE_PRIVATE)
        val before = link.installed()
        val there = before.firstOrNull { it.id == ID }?.version?.substringAfterLast('.')?.toIntOrNull() ?: 0
        val number = maxOf(there, prefs.getInt("version", 0)) + 1
        val version = series + number
        prefs.edit().putInt("version", number).apply()
        sending = Sending.Copying(0f)
        val answer = try { link.install(file, ID, version) { sending = Sending.Copying(it) } } catch (e: WatchBusy) {
            // It says the same when a face is in use and when there is no room for a new one.
            if (before.none { it.id == ID } && before.count { !it.factory } >= ROOM) throw Stop(tr("El reloj está lleno: ya tiene $ROOM carátulas descargadas. Borra una para hacer sitio.", "The watch is full: it already has $ROOM downloaded faces. Delete one to make room."), Need.Room)
            throw e
        }
        sending = Sending.Checking
        val now = link.installed()
        Log.i(TAG, "sent $ID $version, answer: $answer")
        Log.i(TAG, "en el reloj: " + now.joinToString { "${it.id} ${it.version} ${it.state}" })
        val mine = now.firstOrNull { it.id == ID && it.version == version } ?: throw IOException(tr("el reloj no guardó la carátula", "the watch did not save the face ($answer)"))
        return Sending.Done(mine.active)
    }

    /** Opens the watch's channel, says hello and runs `work`; if the watch goes quiet, the connection is closed. */
    private suspend fun <T> session(app: Context, device: BluetoothDevice, work: (WatchLink) -> T): T {
        val socket = try { open(device) } catch (e: IOException) { throw taken(app) }
        val last = AtomicLong(SystemClock.elapsedRealtime())
        val quiet = AtomicBoolean(false)
        val guard = Studio.scope.launch(Dispatchers.IO) {
            while (SystemClock.elapsedRealtime() - last.get() < SILENCE_MS) delay(500)
            quiet.set(true)
            runCatching { socket.close() }
        }
        var greeted = false
        try {
            val link = WatchLink(socket.inputStream, socket.outputStream) { last.set(SystemClock.elapsedRealtime()) }
            link.greet()
            greeted = true
            return work(link)
        } catch (e: WatchBusy) {
            throw e
        } catch (e: IOException) {
            Log.w(TAG, "sesión", e)
            if (!greeted) throw taken(app)
            throw if (quiet.get()) IOException(tr("el reloj dejó de responder", "the watch stopped responding")) else e
        } finally {
            guard.cancel()
            runCatching { socket.close() }
        }
    }

    internal fun taken(app: Context) =
        if (healthInstalled(app)) Stop(tr("No pude hablar con el reloj: HONOR Health suele tener ocupada la conexión.", "Could not reach the watch: HONOR Health is usually holding the connection."), Need.CloseHealth)
        else Stop(tr("No pude conectar. Acerca el reloj, comprueba que esté encendido y prueba otra vez.", "Could not connect. Bring the watch closer, make sure it is on, and try again."), Need.Retry)

    /** The watch's service has no public name for every phone to look up, so its channel number is tried too. */
    private fun open(device: BluetoothDevice): BluetoothSocket {
        val named = device.uuids.orEmpty().map { it.uuid }.distinct().filter { !it.toString().endsWith("-0000-1000-8000-00805f9b34fb") }
            .map { u -> "$u" to { device.createInsecureRfcommSocketToServiceRecord(u) } }
        val numbered = listOf("createInsecureRfcommSocket", "createRfcommSocket").map { name ->
            name to { BluetoothDevice::class.java.getMethod(name, Int::class.javaPrimitiveType).invoke(device, CHANNEL) as BluetoothSocket }
        }
        for ((name, make) in numbered + named) {
            var socket: BluetoothSocket? = null
            try {
                socket = make()
                socket.connect()
                Log.i(TAG, "conectado por $name")
                return socket
            } catch (e: Exception) {
                Log.w(TAG, "$name: ${e.cause ?: e}")
                runCatching { socket?.close() }
            }
        }
        throw IOException(tr("no se pudo abrir el canal del reloj", "could not open the watch's channel"))
    }
}
