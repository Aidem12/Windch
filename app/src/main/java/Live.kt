package io.github.aidem12.caratulas

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.Closeable
import java.io.IOException
import java.util.TimeZone
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.coroutineContext

/** How the connection with the watch is. */
sealed interface Tie {
    data object Off : Tie
    data object Connecting : Tie
    data object On : Tie
    data class Waiting(val reason: String, val need: Need) : Tie
}

/** The connection that stays open: it brings the health data and takes the notices. Only one thing at a time talks to the watch. */
object Live {
    private const val EVERY_MS = 10 * 60_000L
    private const val STALE_MS = 5 * 60_000L
    private const val TEST = "Windch"

    private lateinit var app: Context
    private val prefs get() = app.getSharedPreferences("reloj", Context.MODE_PRIVATE)

    var enabled by mutableStateOf(false)
        private set
    var tie by mutableStateOf<Tie>(Tie.Off)
        private set
    var battery by mutableStateOf<Int?>(null)
        private set
    /** When the watch last gave its data, and how many times (so the screens look again). */
    var synced by mutableStateOf(0L)
        private set
    var changes by mutableIntStateOf(0)
        private set
    /** What became of the last test notice. */
    var said by mutableStateOf<String?>(null)
        private set

    /** The watch is sounding because the phone looks for it. */
    var seeking by mutableStateOf(false)
        private set
    /** The watch said no the last time it was asked to sound. */
    var mute by mutableStateOf(false)
        private set
    @Volatile private var seek: Boolean? = null
    private var hush: Job? = null
    /** Test builds: something to ask the watch, whose answer goes to the log. */
    internal val probes = ConcurrentLinkedQueue<Frame>()

    private var job: Job? = null
    private val radio = Mutex()
    private val waiting = AtomicInteger(0)
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val pending = ConcurrentLinkedQueue<Notice>()
    private val asked = ConcurrentLinkedQueue<Frame>()
    private val spots = ConcurrentLinkedQueue<Spot>()
    private var track: Track? = null
    @Volatile private var song = false
    @Volatile private var found = false
    /** What was chosen and the watch has not been told yet: it is kept, as the watch may be far away for days. */
    private var news: Set<Setup.News>
        get() = prefs.getStringSet("news", emptySet()).orEmpty().mapNotNull { n -> Setup.News.entries.firstOrNull { it.name == n } }.toSet()
        set(v) = prefs.edit().putStringSet("news", v.map { it.name }.toSet()).apply()
    /** What the watch didn't take of what it was last told. */
    var refused by mutableStateOf<Setup.News?>(null)
        private set
    @Volatile private var ask = false
    @Volatile private var rules = false
    @Volatile private var open: Closeable? = null
    private var id = 0

    fun open(context: Context) {
        app = context
        enabled = prefs.getBoolean("live", false)
        synced = prefs.getLong("synced", 0)
    }

    /** Keeps the connection from now on, or lets it go. Called with the app on screen. */
    fun turn(on: Boolean) {
        enabled = on
        prefs.edit().putBoolean("live", on).apply()
        halt() // a single visit may be under way
        if (on) start(app) else { app.stopService(Intent(app, LinkService::class.java)); halt() }
    }

    /** Android may refuse to start it with the app in the background: it starts the next time the app is opened. */
    fun start(context: Context) {
        if (!enabled || job?.isActive == true) return
        try { context.startForegroundService(Intent(context, LinkService::class.java)) } catch (e: Exception) { Log.w(Watch.TAG, "servicio", e) }
    }

    /** Tells Android again what the connection is for: it may use the phone's place only from when it was started with the app on screen and with the permission. */
    fun placeAllowed(context: Context) { Gps.again(); if (enabled) try { context.startForegroundService(Intent(context, LinkService::class.java)) } catch (e: Exception) { Log.w(Watch.TAG, "servicio", e) } }

    /** A new try right now, or new data if it is already connected. */
    fun refresh() {
        ask = true
        if (enabled) { start(app); wake.trySend(Unit) }
        else if (job?.isActive != true) job = Studio.scope.launch { once() }
    }

    @Synchronized fun tell(what: Setup.News) { news = news + what; if (enabled) wake.trySend(Unit) else refresh() }
    @Synchronized private fun told(what: Setup.News) { news = news - what }

    @Synchronized private fun again(what: Setup.News) { news = news + what }

    fun phoneFound() { Lost.hush(); found = true; wake.trySend(Unit) }

    /** Makes the watch sound, for a minute at most. */
    fun seek(on: Boolean) {
        seek = on; wake.trySend(Unit)
        hush?.cancel()
        if (on) hush = Studio.scope.launch { delay(60_000); seek(false) }
    }

    internal fun probe(f: Frame) { probes += f; wake.trySend(Unit) }

    fun noticesChanged() { rules = true; wake.trySend(Unit) }

    fun tell(n: Notice) {
        pending += n
        while (pending.size > 12) pending.poll()
        wake.trySend(Unit)
    }

    fun test() {
        said = if (tie == Tie.On) null else tr("Se enviará en cuanto el reloj esté conectado.", "It will be sent as soon as the watch connects.")
        tell(Notice(app.packageName, TEST, tr("¡Funciona! Así llegarán tus avisos.", "It works! This is how your notifications will arrive."), Kind.Message))
    }

    /** Lets something else (sending a face) have the watch for itself; the connection comes back afterwards. */
    suspend fun <T> alone(work: suspend () -> T): T {
        waiting.incrementAndGet()
        wake.trySend(Unit)
        try { return radio.withLock { work() } } finally { waiting.decrementAndGet() }
    }

    internal fun run() {
        if (job?.isActive == true) return
        job = Studio.scope.launch {
            var failed = 0
            while (true) {
                while (waiting.get() > 0) delay(300)
                val began = SystemClock.elapsedRealtime()
                val problem = attempt(false)
                if (problem == null) { failed = 0; continue }
                tie = problem
                if (SystemClock.elapsedRealtime() - began > 60_000) failed = 0
                // Sooner at first, then less often, to save battery. Asking for data tries at once.
                val pause = longArrayOf(5, 15, 30, 60, 120, 300)[minOf(failed++, 5)] * 1000
                withTimeoutOrNull(pause) { do wake.receive() while (!ask) }
            }
        }
    }

    internal fun halt() {
        job?.cancel(); job = null
        runCatching { open?.close() }
        tie = Tie.Off
    }

    private suspend fun once() { tie = attempt(true) ?: Tie.Off }

    /** One connection from beginning to end. Null when it ended on purpose, else what went wrong. */
    private suspend fun attempt(once: Boolean): Tie.Waiting? = try {
        tie = Tie.Connecting
        radio.withLock { withContext(Dispatchers.IO) { talk(once) } }
        null
    } catch (e: Watch.Stop) {
        coroutineContext.ensureActive()
        Tie.Waiting(e.message!!, e.need)
    } catch (e: IOException) {
        coroutineContext.ensureActive()
        Log.w(Watch.TAG, "conexión", e)
        Tie.Waiting(tr("Se perdió la conexión con el reloj.", "Connection to the watch was lost."), Need.Retry)
    } finally { ask = false }

    private suspend fun talk(once: Boolean) {
        val socket = Watch.connect(app)
        open = socket
        val frames = LinkedBlockingQueue<Frame>()
        val lost = AtomicReference<IOException?>()
        try {
            Thread({
                try {
                    val reader = FrameReader(socket.inputStream)
                    while (true) {
                        val f = reader.next()
                        // The watch says it on its own when the battery goes down.
                        if (f.service == 1 && f.command == 0x27) f.fields[1]?.firstOrNull()?.let { v -> Studio.scope.launch { battery = v.toInt() and 255 } }
                        // It was found: someone stopped it on the watch itself.
                        if (f.service == 1 && f.command == 0x45 && f.fields[1]?.lastOrNull()?.toInt() != 1) Studio.scope.launch { seeking = false; hush?.cancel() }
                        // What the watch asks for with its buttons goes apart: nobody is waiting for it.
                        if (f.service == 4 && f.command == 1 || f.service == 0x25 && f.command != 2 || f.service == 0x0B && f.command == 1 || f.service == 0x18 && f.command != 1) { asked += f; wake.trySend(Unit); continue }
                        if (Log.isLoggable(Watch.TAG, Log.VERBOSE)) Log.v(Watch.TAG, "del reloj %02x/%02x %s".format(f.service, f.command, f.body.take(60).joinToString("") { "%02x".format(it) }))
                        while (frames.size > 200) frames.poll()
                        frames += f
                    }
                } catch (e: Exception) { lost.set(e as? IOException ?: IOException(e)); wake.trySend(Unit) }
            }, "reloj").apply { isDaemon = true }.start()
            val link = WatchLink({
                var f = frames.poll(200, TimeUnit.MILLISECONDS)
                val limit = SystemClock.elapsedRealtime() + 10_000
                while (f == null) {
                    lost.get()?.let { throw it }
                    if (SystemClock.elapsedRealtime() > limit) throw IOException(tr("el reloj no responde", "the watch is not responding"))
                    f = frames.poll(200, TimeUnit.MILLISECONDS)
                }
                f
            }, socket.outputStream, soon = { lost.get()?.let { throw it }; frames.poll(2500, TimeUnit.MILLISECONDS) })
            try { link.greet() } catch (_: IOException) { throw Watch.taken(app) }
            link.setTime(System.currentTimeMillis() / 1000, TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000)
            if (!once && BuildConfig.NOTICES) { link.allowNotices(NoticeRules.on); rules = false }
            withContext(Dispatchers.Main) { tie = Tie.On }
            greeted(link)
            if (!once) { Music.changed = { song = true; wake.trySend(Unit) }; song = true; Music.look() }
            var last = 0L
            while (true) {
                coroutineContext.ensureActive()
                lost.get()?.let { throw it }
                if (waiting.get() > 0) return
                while (!once) answer(link, asked.poll() ?: break)
                if (found) { found = false; link.found() }
                seek?.let { on -> seek = null; val ok = link.seek(on); Log.i(Watch.TAG, "buscar el reloj $on: $ok"); withContext(Dispatchers.Main) { seeking = on && ok; mute = on && !ok } }
                while (true) link.send(probes.poll() ?: break)
                if (song && !once) { song = false; link.music(Music.now()) }
                while (!once) link.place(track?.next(spots.poll() ?: break) ?: break)
                tellNews(link)
                if (!once && Sky.old) Sky.look()?.let { link.weather(it) }
                if (rules) { rules = false; link.allowNotices(NoticeRules.on) }
                while (!once) {
                    val n = pending.poll() ?: break
                    if (System.currentTimeMillis() - n.at > STALE_MS) continue
                    id = id % 0xFFFF + 1
                    val result = try { link.show(n, id); "El reloj lo recibió." } catch (e: Refused) { Log.w(Watch.TAG, "aviso", e); e.message!! }
                    if (n.app == app.packageName && n.title == TEST) withContext(Dispatchers.Main) { said = result }
                }
                if (ask || last == 0L || SystemClock.elapsedRealtime() - last > EVERY_MS) {
                    ask = false
                    sync(link)
                    last = SystemClock.elapsedRealtime()
                }
                if (once) return
                withTimeoutOrNull(60_000) { wake.receive() }
            }
        } finally {
            open = null
            Music.changed = {}
            seek = null; Studio.scope.launch { seeking = false }
            track = null; Gps.stop(app); spots.clear()
            runCatching { socket.close() }
        }
    }

    /** What HONOR Health tells the watch when it connects, so that nothing in it asks to be turned on over there. */
    private fun greeted(link: WatchLink) {
        for (m in Measure.entries) if (!link.turn(m, m in Setup.measures)) Log.w(Watch.TAG, "el reloj no aceptó ${m.label}")
        link.sleepDetail()
        link.goal(Setup.goal)
        Setup.person?.let { link.person(it) }
        // Lets the watch look for the phone.
        link.set(0x0B, 3, 1 to byteArrayOf(1))
        if (!link.limits(Guard.usual.takeIf { Guard.on })) Log.w(Watch.TAG, "el reloj no aceptó los límites de las alertas")
    }

    private suspend fun tellNews(link: WatchLink) {
        for (n in news) {
            // Out of the list first: what changes while it is being told is told again.
            told(n)
            val ok = try { when (n) {
                Setup.News.Measures -> Measure.entries.map { link.turn(it, it in Setup.measures) }.all { it }
                Setup.News.Habits -> link.stand(Setup.stand) and (!Setup.raiseChosen || link.raise(Setup.raise))
                Setup.News.Person -> link.goal(Setup.goal) and (Setup.person?.let { link.person(it) } ?: true)
                Setup.News.Contacts -> link.contactRoom().let { it > 0 && link.contacts(Setup.contacts, it) }
                Setup.News.Alarms -> link.alarms(Setup.alarms.orEmpty())
                Setup.News.Alerts -> link.limits(Guard.usual.takeIf { Guard.on })
                Setup.News.Weather -> Sky.look()?.let { link.weather(it) } ?: true
            } } catch (e: IOException) { again(n); throw e } // the connection was lost: it is told the next time
            Log.i(Watch.TAG, "ajuste $n: ${if (ok) "aceptado" else "rechazado"}")
            withContext(Dispatchers.Main) { refused = if (!ok) n else if (refused == n) null else refused }
        }
    }

    /** What the watch asked for with its buttons. */
    private suspend fun answer(link: WatchLink, f: Frame) {
        Log.i(Watch.TAG, "el reloj pide %02x/%02x %s".format(f.service, f.command, f.body.take(40).joinToString("") { "%02x".format(it) }))
        fun last(tag: Int) = f.fields[tag]?.lastOrNull()?.toInt()?.and(255)
        when (f.service) {
            // Its music screen opens (1) or one of its buttons is pressed (3).
            0x25 -> {
                if (f.fields[0x7F]?.contentEquals(WatchLink.OK) == false) return
                val button = last(1)?.let { b -> Button.entries.firstOrNull { it.code == b } }
                if (f.command == 3) { button?.let(Music::press); last(2)?.let(Music::volume) }
                link.heard(0x25, f.command)
                if (f.command == 1) Music.look()
                if (button != null) delay(250) // the player needs a moment
                link.music(Music.now())
            }
            0x0B -> withContext(Dispatchers.Main) { if (last(1) == 1) Lost.ring(app) else Lost.hush() }
            // A workout in the open begins or ends (2); the answer to a place says whether the watch wants more (3).
            0x18 -> {
                val on = if (f.command == 2) last(1) == 1 else if (f.command == 3) f.fields[0x7F]?.contentEquals(WatchLink.OK) != false else return
                if (f.command == 2) link.heard(0x18, 2)
                if (on && f.command == 2) {
                    if (track == null) track = Track(link.placeWants().also { Log.i(Watch.TAG, "el reloj entiende de lugares: %02x".format(it)) })
                    Gps.start(app) { spots += it; while (spots.size > 5) spots.poll(); wake.trySend(Unit) }
                } else if (!on) { Log.i(Watch.TAG, "el reloj ya no quiere la ubicación"); track = null; spots.clear(); Gps.stop(app) }
            }
            // Calls go through the hands-free link that Android itself keeps with the watch.
        }
    }

    private suspend fun sync(link: WatchLink) {
        val level = link.battery()
        val today = link.today()
        val now = System.currentTimeMillis() / 1000
        val from = maxOf(Health.last() - 3600, now - 14 * 86400)
        val minutes = link.minutes(from, now)
        val sleep = link.sleep(now - 3 * 86400, now)
        val workouts = link.workouts(maxOf(Health.lastWorkout() + 1, now - 30 * 86400), now)
        Health.keep(today, minutes, sleep, workouts)
        val known = Health.minutes(now - 14 * 86400)
        withContext(Dispatchers.Main) { Guard.look(known, now) }
        val stress = link.stress(now - 2 * 86400, now)
        for (s in stress) Log.i(Watch.TAG, "estrés sin descifrar: " + s.joinToString("") { "%02x".format(it) })
        if (Setup.News.Alarms !in news) link.alarms().let { if (it != Setup.alarms) withContext(Dispatchers.Main) { Setup.learn(it) } }
        Log.i(Watch.TAG, "datos: ${minutes.size} minutos, ${sleep.size} tramos de sueño, ${workouts.size} ejercicios")
        prefs.edit().putLong("synced", now * 1000).apply()
        withContext(Dispatchers.Main) { battery = level; synced = now * 1000; changes++ }
    }

    /** Test builds: the screens look again. */
    internal fun touched() { changes++ }
}

/** Keeps the app awake while it is connected; Android asks for a notification that says so. */
class LinkService : Service() {
    override fun onBind(intent: Intent?) = null

    @SuppressLint("InlinedApi")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("reloj", tr("Conexión con el reloj", "Watch connection"), NotificationManager.IMPORTANCE_MIN))
        val n = Notification.Builder(this, "reloj").setSmallIcon(R.drawable.ic_reloj).setContentTitle(tr("Unido a tu reloj", "Connected to your watch")).setContentText(if (BuildConfig.NOTICES) tr("Recibe tus datos y le lleva los avisos y la música.", "Receives your data and sends notifications and music.") else tr("Recibe tus datos y le lleva la música.", "Receives your data and sends music."))
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).setOngoing(true).build()
        fun begin(place: Boolean) {
            ServiceCompat.startForeground(this, 1, n, if (Build.VERSION.SDK_INT < 29) 0 else ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or if (place) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0)
        }
        try {
            // From the background Android may not let it use the phone's place: then it goes on without it.
            try { begin(Gps.allowed(this)) } catch (e: SecurityException) { Log.w(Watch.TAG, "servicio sin ubicación", e); begin(false) }
        } catch (e: Exception) { Log.w(Watch.TAG, "servicio", e); stopSelf(); return START_NOT_STICKY }
        if (!Live.enabled) { stopSelf(); return START_NOT_STICKY }
        Live.run()
        return START_STICKY
    }

    override fun onDestroy() { Live.halt(); super.onDestroy() }
}

/** After the phone starts, the connection comes back by itself. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) { if (intent.action == Intent.ACTION_BOOT_COMPLETED) Live.start(context) }
}
