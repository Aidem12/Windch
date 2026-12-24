package io.github.aidem12.caratulas

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Where the phone is. Speed in meters a second; what isn't known is null. */
class Spot(val at: Long, val lat: Double, val lon: Double, val error: Float?, val speed: Float? = null, val height: Double? = null, val toward: Float? = null) {
    fun away(o: Spot): Double {
        val a = Math.toRadians(lat); val b = Math.toRadians(o.lat)
        val h = sin((b - a) / 2).let { it * it } + cos(a) * cos(b) * sin(Math.toRadians(o.lon - lon) / 2).let { it * it }
        return 2 * 6_371_000 * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }
}

/** A workout in the open: the watch has no GPS of its own, so the phone tells it where it is and how far it went. `wants`: what the watch said it understands, a bit for each thing. */
class Track(private val wants: Int) {
    private var last: Spot? = null
    private var sent: Spot? = null
    private var meters = 0.0
    private var told = 0

    fun next(s: Spot): ByteArray {
        // A place known only roughly, or standing still, would add meters that nobody walked.
        val sure = (s.error ?: 100f) <= 30f
        val from = last
        if (sure) {
            if (from == null) last = s
            else { val d = from.away(s); if (s.speed?.let { it >= .4f } ?: (d > 5)) { if (d > 1) { meters += d; last = s } } else last = s }
        }
        val total = meters.toInt(); val step = total - told; told = total
        val f = ArrayList<Pair<Int, ByteArray>>()
        if (wants and 1 != 0 && s.speed != null) f += 3 to WatchLink.u16(s.speed.toInt())
        if (wants and 2 != 0) f += 4 to WatchLink.u32(step)
        if (wants and 4 != 0 && s.height != null) f += 5 to WatchLink.u16(s.height.toInt())
        if (wants and 8 != 0) f += 6 to WatchLink.u32(total)
        f += 7 to WatchLink.u32(((sent?.at ?: (s.at - 1000)) / 1000).toInt()); f += 8 to WatchLink.u32((s.at / 1000).toInt())
        if (wants and 0x10 != 0) { f += 9 to real(s.lat); f += 0x0A to real(s.lon) }
        // The way China moves its maps: out of there both are the same.
        if (wants and 0x20 != 0) { f += 0x0B to real(s.lat); f += 0x0C to real(s.lon) }
        if (wants and 0x40 != 0 && s.toward != null) f += 0x0D to real(s.toward.toDouble())
        if (wants and 0x80 != 0 && s.error != null) f += 0x0E to real(s.error.toDouble())
        sent = s
        return Frame.of(0, 0, *f.toTypedArray()).body
    }

    companion object {
        /** The only numbers of the watch that go with their last byte first. */
        fun real(v: Double): ByteArray = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putDouble(v).array()
    }
}

/** The phone's own GPS, only while the watch asks for it. Nothing is written down nor sent anywhere but to the watch. */
object Gps {
    /** Why the watch is waiting for a place it won't get. */
    enum class Lack { Permission, Off }

    var lack by mutableStateOf<Lack?>(null)
        private set
    var working by mutableStateOf(false)
        private set
    private var listener: LocationListener? = null

    private fun has(c: Context, p: String) = c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    fun allowed(c: Context) = has(c, Manifest.permission.ACCESS_FINE_LOCATION)
    /** Also when the app was started by the phone and not by the person. */
    fun always(c: Context) = allowed(c) && (Build.VERSION.SDK_INT < 29 || has(c, Manifest.permission.ACCESS_BACKGROUND_LOCATION))

    @SuppressLint("MissingPermission")
    fun start(c: Context, found: (Spot) -> Unit) {
        stop(c)
        val manager = c.getSystemService(LocationManager::class.java)
        val why = if (!allowed(c)) Lack.Permission else if (!manager.isLocationEnabled) Lack.Off else null
        Studio.scope.launch { lack = why; working = why == null }
        if (why != null) return
        val one = object : LocationListener {
            override fun onLocationChanged(l: Location) = found(Spot(System.currentTimeMillis(), l.latitude, l.longitude, if (l.hasAccuracy()) l.accuracy else null, if (l.hasSpeed()) l.speed else null, if (l.hasAltitude()) l.altitude else null, if (l.hasBearing()) l.bearing else null))
            // Older versions of Android call these, and break when they aren't here.
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
            @Deprecated("Deprecated in Java") override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }
        try {
            // Android's own mix gives a first place before the satellites do.
            if (Build.VERSION.SDK_INT >= 31 && manager.hasProvider(LocationManager.FUSED_PROVIDER))
                manager.requestLocationUpdates(LocationManager.FUSED_PROVIDER, LocationRequest.Builder(1000).setQuality(LocationRequest.QUALITY_HIGH_ACCURACY).build(), c.mainExecutor, one)
            else manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, one, Looper.getMainLooper())
            listener = one
        } catch (e: RuntimeException) { Log.w(Watch.TAG, "ubicación", e); Studio.scope.launch { working = false } }
    }

    fun stop(c: Context) {
        listener?.let { c.getSystemService(LocationManager::class.java).removeUpdates(it) }
        listener = null
        Studio.scope.launch { working = false }
    }

    /** What was missing may be there now. */
    fun again() { lack = null }
}
