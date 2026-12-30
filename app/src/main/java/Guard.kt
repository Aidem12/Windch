package io.github.aidem12.caratulas

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt

/** A pulse at rest that is usual in someone, and where it stops being so. `learned` is false until there is enough to know. */
data class Usual(val pulse: Int, val low: Int, val high: Int, val learned: Boolean) {
    /** The steps the watch works in: always a little farther than what the phone looks at. */
    val watchHigh get() = ((high + 9) / 10 * 10).coerceIn(100, 150)
    val watchLow get() = (low / 5 * 5).coerceIn(40, 50)

    companion object {
        const val AIR = 90
        const val DAYS = 3
        private const val ENOUGH = 200
        val unknown = Usual(0, 40, 120, false)

        /** The minutes with pulse and without a step in the ten before: walking, and catching one's breath, are not rest. */
        fun rest(all: List<Minute>): List<Minute> {
            var moved = Long.MIN_VALUE / 2
            return all.sortedBy { it.at }.filter { m -> if (m.steps > 0) moved = m.at; m.pulse > 0 && m.at - moved > 600 }
        }

        fun days(all: List<Minute>) = rest(all).map { it.at / 86400 }.distinct().size

        fun of(all: List<Minute>): Usual {
            val rest = rest(all)
            if (rest.size < ENOUGH || days(all) < DAYS) return unknown
            val v = rest.map { it.pulse }.sorted()
            fun at(part: Float) = v[((v.size - 1) * part).roundToInt()]
            val middle = at(.5f)
            return Usual(middle, minOf(at(.01f) - 5, middle - 15).coerceIn(35, 50), maxOf(at(.99f) + 10, middle + 30).coerceIn(100, 150), true)
        }
    }

    /** What is out of the usual in the latest minutes, or null. One strange reading alone is most often the watch moving on the wrist. */
    fun odd(all: List<Minute>, now: Long): Odd? {
        val air = all.filter { it.oxygen > 0 && now - it.at < 6 * 3600 }.sortedBy { it.at }.takeLast(2)
        if (air.size == 2 && now - air.last().at < 3600 && air.all { it.oxygen < AIR }) return Odd(Odd.What.Air, air.last().oxygen)
        val last = rest(all).filter { now - it.at < 1200 }.takeLast(5)
        if (last.size < 3 || last.last().at - last.first().at < 120) return null
        return when { last.all { it.pulse > high } -> Odd(Odd.What.High, last.last().pulse); last.all { it.pulse < low } -> Odd(Odd.What.Low, last.last().pulse); else -> null }
    }
}

data class Odd(val what: What, val value: Int) {
    enum class What { High, Low, Air }
    val title get() = when (what) { What.High -> tr("Pulso alto en reposo", "High resting heart rate"); What.Low -> tr("Pulso bajo en reposo", "Low resting heart rate"); What.Air -> tr("Oxígeno bajo", "Low oxygen") }
    fun says(u: Usual) = when (what) {
        What.Air -> tr("Dos medidas seguidas por debajo de ${Usual.AIR} %; la última, $value %.", "Two consecutive readings below ${Usual.AIR}%; the latest, $value%.")
        else -> tr("Llevas varios minutos en $value ppm sin moverte", "You've been at $value bpm for several minutes without moving") + if (u.learned) tr("; lo tuyo son unas ${u.pulse}.", "; your usual is around ${u.pulse}.") else "."
    } + tr(" Repite la medida con el reloj bien ajustado. Si te sientes mal, pide ayuda.", " Retake the measurement with the watch properly adjusted. If you feel unwell, seek help.")
}

/** Looks after the numbers of the watch: learns what is usual in the person and says when something is not. It is no medical device. */
object Guard {
    private const val AGAIN_MS = 2 * 3600_000L
    private lateinit var app: Context
    private val prefs get() = app.getSharedPreferences("alertas", Context.MODE_PRIVATE)

    var on by mutableStateOf(false); private set
    var usual by mutableStateOf(Usual.unknown); private set
    /** How many days there are to learn from, while they are not enough. */
    var days by mutableStateOf(0); private set

    fun open(context: Context) {
        app = context
        on = prefs.getBoolean("on", false)
        if (prefs.getBoolean("learned", false)) usual = Usual(prefs.getInt("pulse", 0), prefs.getInt("low", 40), prefs.getInt("high", 120), true)
    }

    fun turn(v: Boolean) { on = v; prefs.edit().putBoolean("on", v).apply(); Live.tell(Setup.News.Alerts) }

    fun mayTell(c: Context) = Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Called on the main thread with the minutes of the last two weeks, each time the watch gives its data. */
    fun look(all: List<Minute>, now: Long) {
        val before = usual
        days = Usual.days(all)
        Usual.of(all).let { if (it.learned) { usual = it; prefs.edit().putBoolean("learned", true).putInt("pulse", it.pulse).putInt("low", it.low).putInt("high", it.high).apply() } }
        if (!on) return
        if (usual.watchHigh != before.watchHigh || usual.watchLow != before.watchLow) Live.tell(Setup.News.Alerts)
        val odd = usual.odd(all, now) ?: return
        val key = "said-${odd.what}"
        if (System.currentTimeMillis() - prefs.getLong(key, 0) < AGAIN_MS) return
        prefs.edit().putLong(key, System.currentTimeMillis()).apply()
        tell(odd)
    }

    @SuppressLint("MissingPermission")
    private fun tell(odd: Odd) {
        Live.tell(Notice(app.packageName, odd.title, odd.says(usual), Kind.Message))
        if (!mayTell(app)) return
        val m = app.getSystemService(NotificationManager::class.java)
        m.createNotificationChannel(NotificationChannel("alertas", tr("Alertas de salud", "Health alerts"), NotificationManager.IMPORTANCE_HIGH))
        m.notify(10 + odd.what.ordinal, Notification.Builder(app, "alertas").setSmallIcon(R.drawable.ic_reloj).setContentTitle(odd.title).setContentText(odd.says(usual)).setStyle(Notification.BigTextStyle().bigText(odd.says(usual)))
            .setCategory(Notification.CATEGORY_ALARM).setAutoCancel(true).setContentIntent(PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).build())
    }

    /** To see and feel how one arrives. */
    fun test() = tell(Odd(Odd.What.High, usual.high + 5))
}
