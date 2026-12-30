package io.github.aidem12.caratulas

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.pow
import kotlin.math.roundToInt

/** What the watch shows about the weather. Degrees are Celsius, times are seconds since 1970 and the wind is in Beaufort. */
data class Weather(val place: String, val at: Long, val now: Int, val low: Int, val high: Int, val icon: Int, val wind: Int, val windFrom: Int, val hours: List<Hour>, val days: List<Day>) {
    class Hour(val at: Long, val icon: Int, val degrees: Int)
    class Day(val at: Long, val icon: Int, val high: Int, val low: Int, val sunrise: Long, val sunset: Long)

    val says get() = when (icon) { 0 -> tr("Despejado", "Clear"); 1 -> tr("Nubes y claros", "Partly cloudy"); 2 -> tr("Nublado", "Cloudy"); 3 -> tr("Chubascos", "Showers"); 4 -> tr("Tormenta", "Thunderstorm"); 5 -> tr("Tormenta con granizo", "Thunderstorm with hail"); 7 -> tr("Lluvia ligera", "Light rain"); 8 -> tr("Lluvia", "Rain"); 9 -> tr("Lluvia fuerte", "Heavy rain"); 0x0E -> tr("Nieve ligera", "Light snow"); 0x0F -> tr("Nieve", "Snow"); 0x10 -> tr("Nieve fuerte", "Heavy snow"); 0x12 -> tr("Niebla", "Fog"); 0x13 -> tr("Lluvia helada", "Freezing rain"); else -> "" }

    companion object {
        /** From the codes of the World Meteorological Organization to the ones of the watch. */
        fun icon(wmo: Int) = when (wmo) { 0, 1 -> 0; 2 -> 1; 3 -> 2; 45, 48 -> 0x12; 51, 53, 55, 61 -> 7; 63 -> 8; 65 -> 9; 56, 57, 66, 67 -> 0x13; 71, 77 -> 0x0E; 73 -> 0x0F; 75 -> 0x10; 80, 81, 82 -> 3; 85, 86 -> 0x0D; 95 -> 4; 96, 99 -> 5; else -> 2 }

        fun read(place: String, j: JSONObject): Weather {
            val c = j.getJSONObject("current"); val h = j.getJSONObject("hourly"); val d = j.getJSONObject("daily")
            val at = c.getLong("time")
            val hours = h.getJSONArray("time").let { t -> (0 until t.length()).filter { t.getLong(it) > at - 3600 && !h.getJSONArray("temperature_2m").isNull(it) }.take(24).map { Hour(t.getLong(it), icon(h.getJSONArray("weather_code").optInt(it, 3)), h.getJSONArray("temperature_2m").getDouble(it).roundToInt()) } }
            val days = d.getJSONArray("time").let { t -> (0 until t.length()).map { i ->
                fun n(key: String) = d.getJSONArray(key)
                Day(t.getLong(i), icon(n("weather_code").optInt(i, 3)), n("temperature_2m_max").getDouble(i).roundToInt(), n("temperature_2m_min").getDouble(i).roundToInt(), n("sunrise").getLong(i), n("sunset").getLong(i))
            } }
            return Weather(place, at, c.getDouble("temperature_2m").roundToInt(), days[0].low, days[0].high, icon(c.getInt("weather_code")), (c.getDouble("wind_speed_10m") / 3.01).pow(2 / 3.0).roundToInt(), c.optInt("wind_direction_10m"), hours, days)
        }
    }
}

data class Place(val name: String, val about: String, val latitude: Double, val longitude: Double)

/** The only thing this app uses the internet for, and only once a place has been chosen: it asks Open-Meteo for the weather there. */
object Sky {
    private lateinit var context: Context
    private val prefs get() = context.getSharedPreferences("tiempo", Context.MODE_PRIVATE)
    private const val EVERY_MS = 60 * 60_000L

    var place by mutableStateOf<Place?>(null); private set
    var weather by mutableStateOf<Weather?>(null); private set
    var trouble by mutableStateOf<String?>(null); private set
    @Volatile private var asked = 0L

    fun open(app: Context) {
        context = app
        place = prefs.getString("place", null)?.let { JSONObject(it).run { Place(getString("name"), getString("about"), getDouble("latitude"), getDouble("longitude")) } }
    }

    fun choose(p: Place?) {
        place = p; weather = null; trouble = null; asked = 0
        prefs.edit().apply { if (p == null) remove("place") else putString("place", JSONObject().put("name", p.name).put("about", p.about).put("latitude", p.latitude).put("longitude", p.longitude).toString()) }.apply()
        if (p != null) Live.tell(Setup.News.Weather)
    }

    val old get() = place != null && System.currentTimeMillis() - asked > EVERY_MS

    /** The weather now, or null when there is no place or no internet. */
    suspend fun look(): Weather? {
        val p = place ?: return null
        asked = System.currentTimeMillis()
        val got = try {
            // Two decimals are about a kilometer: enough for the weather.
            val at = "latitude=%.2f&longitude=%.2f".format(java.util.Locale.US, p.latitude, p.longitude)
            Weather.read(p.name, get("https://api.open-meteo.com/v1/forecast?$at&current=temperature_2m,weather_code,wind_speed_10m,wind_direction_10m&hourly=temperature_2m,weather_code&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset&timeformat=unixtime&timezone=auto&forecast_days=7"))
        } catch (e: Exception) { Log.w(Watch.TAG, "tiempo", e); asked = System.currentTimeMillis() - EVERY_MS + 5 * 60_000; null }
        withContext(Dispatchers.Main) { if (got != null) { weather = got; trouble = null } else trouble = tr("No se pudo consultar el tiempo. Se volverá a intentar solo.", "Could not check the weather. Will retry automatically.") }
        return got
    }

    suspend fun search(text: String): List<Place>? = try {
        val all = get(tr("https://geocoding-api.open-meteo.com/v1/search?count=8&language=es&name=", "https://geocoding-api.open-meteo.com/v1/search?count=8&language=en&name=") + URLEncoder.encode(text.trim(), "UTF-8")).optJSONArray("results")
        if (all == null) emptyList() else (0 until all.length()).map { all.getJSONObject(it).run { Place(getString("name"), listOf(optString("admin1"), optString("country")).filter { s -> s.isNotEmpty() }.joinToString(", "), getDouble("latitude"), getDouble("longitude")) } }
    } catch (e: Exception) { Log.w(Watch.TAG, "buscar ciudad", e); null }

    private suspend fun get(url: String): JSONObject = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 8000
        try { JSONObject(c.inputStream.bufferedReader().use { it.readText() }) } finally { c.disconnect() }
    }
}
