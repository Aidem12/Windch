package io.github.aidem12.caratulas

import android.content.ComponentName
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.MediaMetadata
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What is playing on the phone, for the watch's screen. */
data class Playing(val title: String, val artist: String, val playing: Boolean, val volume: Int, val most: Int)

/** What the watch asks for with its buttons. */
enum class Button(val code: Int) { Play(1), Pause(2), Previous(3), Next(4), Louder(5), Quieter(6) }

/** The phone's music as the watch sees and handles it. */
object Music {
    private lateinit var app: Context
    private val audio get() = app.getSystemService(AudioManager::class.java)
    private var controller: MediaController? = null
    private var players: List<MediaController> = emptyList()
    private var listening = false
    private var hearing = false
    /** Called when the song, its state or the volume change. */
    @Volatile var changed: () -> Unit = {}

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(m: MediaMetadata?) = changed()
        /** Another player may have taken over from the one the watch was showing. */
        override fun onPlaybackStateChanged(s: PlaybackState?) { choose(); changed() }
        override fun onSessionDestroyed() = look()
    }
    /** Something begins or stops sounding: this Android tells to anyone. */
    private val sound = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(all: MutableList<AudioPlaybackConfiguration>?) = changed()
    }
    private val sessions = MediaSessionManager.OnActiveSessionsChangedListener { pick(it) }

    fun open(context: Context) { app = context }

    /** Android tells what is playing only to an app that may read the notifications. Without that the buttons still work. */
    fun look() {
        if (!hearing) { hearing = true; audio.registerAudioPlaybackCallback(sound, Handler(Looper.getMainLooper())) }
        if (!BuildConfig.NOTICES || !NoticeRules.allowed(app)) return
        Handler(Looper.getMainLooper()).post {
            try {
                val manager = app.getSystemService(MediaSessionManager::class.java)
                val me = ComponentName(app, NoticeListener::class.java)
                if (!listening) { manager.addOnActiveSessionsChangedListener(sessions, me); listening = true }
                pick(manager.getActiveSessions(me))
            } catch (e: SecurityException) { Log.w(Watch.TAG, "música", e) }
        }
    }

    private fun pick(all: List<MediaController>?) {
        players.forEach { it.unregisterCallback(callback) }
        players = all.orEmpty()
        players.forEach { it.registerCallback(callback, Handler(Looper.getMainLooper())) }
        choose(); changed()
    }

    /** The one that sounds; if none does, the one that was there, or the last used. */
    private fun choose() {
        controller = players.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: players.firstOrNull { it.sessionToken == controller?.sessionToken } ?: players.firstOrNull()
    }

    fun now(): Playing {
        val volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC); val most = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val c = controller
        val m = c?.metadata
        if (c == null) return Playing(tr("Música del teléfono", "Phone music"), "", audio.isMusicActive, volume, most)
        return Playing(Notice.trim(m?.getText(MediaMetadata.METADATA_KEY_TITLE) ?: m?.getText(MediaMetadata.METADATA_KEY_DISPLAY_TITLE), 60).ifEmpty { tr("Música del teléfono", "Phone music") },
            Notice.trim(m?.getText(MediaMetadata.METADATA_KEY_ARTIST) ?: m?.getText(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE), 40),
            c.playbackState?.state == PlaybackState.STATE_PLAYING, volume, most)
    }

    fun press(b: Button) {
        val c = controller?.transportControls
        when (b) {
            Button.Louder -> audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0)
            Button.Quieter -> audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0)
            Button.Play -> c?.play() ?: key(KeyEvent.KEYCODE_MEDIA_PLAY)
            Button.Pause -> c?.pause() ?: key(KeyEvent.KEYCODE_MEDIA_PAUSE)
            Button.Previous -> c?.skipToPrevious() ?: key(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            Button.Next -> c?.skipToNext() ?: key(KeyEvent.KEYCODE_MEDIA_NEXT)
        }
    }

    fun volume(v: Int) { if (v in 0..audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)) audio.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0) }

    private fun key(code: Int) { for (a in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) audio.dispatchMediaKeyEvent(KeyEvent(a, code)) }
}

/** The watch looks for the phone: it rings, even in silence, until it is found or a minute goes by. */
object Lost {
    var ringing by mutableStateOf(false)
        private set
    private var tone: Ringtone? = null
    private var limit: Job? = null

    fun ring(app: Context) {
        if (ringing) return
        tone = RingtoneManager.getRingtone(app, RingtoneManager.getActualDefaultRingtoneUri(app, RingtoneManager.TYPE_RINGTONE) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))?.apply {
            audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            play()
        }
        ringing = true
        limit = Studio.scope.launch { delay(60_000); Live.phoneFound() }
    }

    fun hush() { limit?.cancel(); tone?.stop(); tone = null; ringing = false }
}
