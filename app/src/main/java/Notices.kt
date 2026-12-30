package io.github.aidem12.caratulas

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.telecom.TelecomManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** How the watch sorts what it is told. */
enum class Kind(val code: Int) { Message(2), Mail(0x0F), Other(0x7F) }

/** Something to show on the watch. `app` is the package it comes from. */
data class Notice(val app: String, val title: String, val text: String, val kind: Kind, val at: Long = System.currentTimeMillis()) {
    companion object {
        /** One line, without the invisible marks some apps add, and short enough for the watch's screen. */
        fun trim(s: CharSequence?, longest: Int): String {
            val clean = s?.toString().orEmpty().replace(Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u2069\\uFEFF]"), "").replace(Regex("\\s+"), " ").trim()
            if (clean.length <= longest) return clean
            // Never in the middle of an emoji.
            val end = if (Character.isHighSurrogate(clean[longest - 2])) longest - 2 else longest - 1
            return clean.substring(0, end).trimEnd() + "…"
        }
    }
}

/** What the person chose about notices. */
object NoticeRules {
    private lateinit var context: Context
    private val prefs get() = context.getSharedPreferences("avisos", Context.MODE_PRIVATE)
    var on by mutableStateOf(false)
        private set
    var onlyAway by mutableStateOf(false)
        private set
    var silenced by mutableStateOf<Set<String>>(emptySet())
        private set
    /** The apps that have told something, the latest first. */
    var recent by mutableStateOf<List<String>>(emptyList())
        private set

    fun open(app: Context) {
        context = app
        on = prefs.getBoolean("on", BuildConfig.NOTICES); onlyAway = prefs.getBoolean("onlyAway", false)
        silenced = prefs.getStringSet("silenced", emptySet()).orEmpty().toSet()
        recent = prefs.getString("recent", null)?.split(" ").orEmpty()
    }

    fun heard(app: String) { if (recent.firstOrNull() != app) { recent = (listOf(app) + (recent - app)).take(12); prefs.edit().putString("recent", recent.joinToString(" ")).apply() } }

    fun turn(v: Boolean) { on = v; prefs.edit().putBoolean("on", v).apply(); Live.noticesChanged() }
    fun away(v: Boolean) { onlyAway = v; prefs.edit().putBoolean("onlyAway", v).apply() }
    fun silence(app: String, v: Boolean) { silenced = if (v) silenced + app else silenced - app; prefs.edit().putStringSet("silenced", silenced).apply() }

    /** Whether the person let this app read the phone's notifications. */
    fun allowed(c: Context) = c.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(ComponentName(c, NoticeListener::class.java))
    fun settings(c: Context): Intent = Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")
}

/** The phone tells it every notification; the ones that matter go to the watch. Nothing is written down or sent anywhere else. */
class NoticeListener : NotificationListenerService() {
    private val told = LinkedHashMap<String, String>()

    /** The permission was just given: now it can also be known what is playing. */
    override fun onListenerConnected() = Music.look()

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val n = sbn.notification
        if (sbn.packageName == packageName) return
        val call = n.category == Notification.CATEGORY_CALL && incoming(n)
        if (sbn.isClearable || call) NoticeRules.heard(sbn.packageName)
        if (!NoticeRules.on || !Live.enabled || sbn.packageName in NoticeRules.silenced) return
        if (call) { ring(sbn); return }
        // Not news: music, downloads and the like, and the line that sums up a group.
        if (!sbn.isClearable || n.flags and Notification.FLAG_GROUP_SUMMARY != 0 || n.category in listOf(Notification.CATEGORY_TRANSPORT, Notification.CATEGORY_PROGRESS, Notification.CATEGORY_SERVICE)) return
        val rank = Ranking()
        if (currentRanking.getRanking(sbn.key, rank) && (rank.importance < NotificationManager.IMPORTANCE_DEFAULT || !rank.matchesInterruptionFilter())) return
        if (NoticeRules.onlyAway && getSystemService(PowerManager::class.java).isInteractive) return
        val title = Notice.trim(n.extras.getCharSequence(Notification.EXTRA_TITLE), 40)
        val text = Notice.trim(n.extras.getCharSequence(Notification.EXTRA_TEXT) ?: n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT), 160)
        if (title.isEmpty() && text.isEmpty()) return
        // Apps post the same thing again when they change something that isn't the text.
        val said = "$title\n$text"
        if (told.put(sbn.key, said) == said) return
        while (told.size > 60) told.remove(told.keys.first())
        val name = try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString() } catch (_: Exception) { "" }
        val kind = when (n.category) { Notification.CATEGORY_MESSAGE -> Kind.Message; Notification.CATEGORY_EMAIL -> Kind.Mail; else -> Kind.Other }
        Live.tell(Notice(sbn.packageName, title.ifEmpty { name }, text.ifEmpty { name }, kind))
    }

    private fun incoming(n: Notification) = if (Build.VERSION.SDK_INT >= 31 && n.extras.containsKey(Notification.EXTRA_CALL_TYPE)) n.extras.getInt(Notification.EXTRA_CALL_TYPE) == 1 else n.fullScreenIntent != null

    /** WhatsApp and the like: the watch is told who it is. The phone's own calls already ring on it through the hands-free link, unless that is off. */
    @SuppressLint("MissingPermission")
    private fun ring(sbn: StatusBarNotification) {
        val phone = sbn.packageName == getSystemService(TelecomManager::class.java)?.defaultDialerPackage || listOf("incallui", "telecom", "dialer").any { it in sbn.packageName }
        val handsFree = try { getSystemService(BluetoothManager::class.java)?.adapter?.getProfileConnectionState(BluetoothProfile.HEADSET) == BluetoothProfile.STATE_CONNECTED } catch (_: SecurityException) { false }
        if (phone && handsFree) return
        val who = Notice.trim(sbn.notification.extras.getCharSequence(Notification.EXTRA_TITLE), 40)
        if (told.put(sbn.key, who) == who) return
        Live.tell(Notice(sbn.packageName, who.ifEmpty { tr("Llamada", "Call") }, tr("Llamada entrante", "Incoming call"), Kind.Message))
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) { told.remove(sbn.key) }
}
