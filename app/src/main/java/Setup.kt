package io.github.aidem12.caratulas

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** What the watch measures by itself, all day long. */
enum class Measure(val command: Int, private val name1: Two, private val name2: Two) {
    Pulse(0x17, Two("Pulso continuo", "Continuous heart rate"), Two("Mide el pulso todo el día.", "Measures heart rate all day.")),
    Oxygen(0x24, Two("Oxígeno automático", "Auto blood oxygen"), Two("Mide el oxígeno en sangre cuando estás quieto. Gasta algo más de batería.", "Measures blood oxygen when you are still. Uses a bit more battery.")),
    Stress(0x09, Two("Estrés automático", "Auto stress"), Two("En tu reloj aparece como «presión». Lo calcula con el pulso; no es la presión arterial.", "Shown as \"pressure\" on the watch. Calculated from heart rate; not blood pressure.")),;

    val label get() = name1.now
    val about get() = name2.now
}

data class Person(val height: Int = 170, val weight: Int = 70, val born: Int = 1995, val woman: Boolean = false) { val age get() = (LocalDate.now().year - born).coerceIn(5, 110) }

data class Contact(val name: String, val number: String)

/** Days are bits: 1 Monday, 2 Tuesday… 0 rings only once. */
data class Alarm(val hour: Int, val minute: Int, val days: Int = 0, val name: String = tr("Alarma", "Alarm"), val on: Boolean = true) {
    val time get() = "%d:%02d".format(hour, minute)
    companion object { const val MOST = 5 }
}

/** What the person has chosen for the watch. It is kept here and told to the watch each time it connects. */
object Setup {
    private lateinit var context: Context
    private val prefs get() = context.getSharedPreferences("ajustes", Context.MODE_PRIVATE)

    var measures by mutableStateOf<Set<Measure>>(emptySet()); private set
    var stand by mutableStateOf(false); private set
    var raise by mutableStateOf(true); private set
    var goal by mutableStateOf(8000); private set
    var person by mutableStateOf<Person?>(null); private set
    var contacts by mutableStateOf<List<Contact>>(emptyList()); private set
    /** Null until the watch has told the ones it had. */
    var alarms by mutableStateOf<List<Alarm>?>(null); private set

    /** What the watch has still to be told. */
    enum class News { Measures, Habits, Person, Contacts, Alarms, Weather, Alerts }

    fun open(app: Context) {
        context = app
        measures = prefs.getStringSet("measures", null)?.let { s -> Measure.entries.filter { it.name in s }.toSet() } ?: Measure.entries.toSet()
        // It came later: whoever had already chosen the others has not been asked about it.
        if (!prefs.getBoolean("stressKnown", false)) { measures = measures + Measure.Stress; prefs.edit().putBoolean("stressKnown", true).apply(); if (prefs.contains("measures")) prefs.edit().putStringSet("measures", measures.map { it.name }.toSet()).apply() }
        stand = prefs.getBoolean("stand", false); raise = prefs.getBoolean("raise", true); goal = prefs.getInt("goal", 8000)
        person = prefs.getString("person", null)?.let { JSONObject(it).run { Person(getInt("height"), getInt("weight"), getInt("born"), getBoolean("woman")) } }
        contacts = prefs.getString("contacts", null)?.let { JSONArray(it).run { (0 until length()).map { i -> getJSONObject(i).run { Contact(getString("name"), getString("number")) } } } } ?: emptyList()
        alarms = prefs.getString("alarms", null)?.let { JSONArray(it).run { (0 until length()).map { i -> getJSONObject(i).run { Alarm(getInt("hour"), getInt("minute"), getInt("days"), getString("name"), getBoolean("on")) } } } }
    }

    private fun keep(what: News, key: String, value: String) { prefs.edit().putString(key, value).apply(); Live.tell(what) }

    fun measure(m: Measure, on: Boolean) { measures = if (on) measures + m else measures - m; prefs.edit().putStringSet("measures", measures.map { it.name }.toSet()).apply(); Live.tell(News.Measures) }
    fun stand(on: Boolean) { stand = on; prefs.edit().putBoolean("stand", on).apply(); Live.tell(News.Habits) }
    fun raise(on: Boolean) { raise = on; prefs.edit().putBoolean("raise", on).putBoolean("raiseChosen", true).apply(); Live.tell(News.Habits) }
    /** The watch keeps its own choice until one is made here. */
    val raiseChosen get() = prefs.getBoolean("raiseChosen", false)
    fun goal(v: Int) { goal = v; prefs.edit().putInt("goal", v).apply(); Live.tell(News.Person) }
    fun person(p: Person) { person = p; keep(News.Person, "person", JSONObject().put("height", p.height).put("weight", p.weight).put("born", p.born).put("woman", p.woman).toString()) }
    fun contacts(all: List<Contact>) { contacts = all; keep(News.Contacts, "contacts", JSONArray().apply { all.forEach { put(JSONObject().put("name", it.name).put("number", it.number)) } }.toString()) }
    fun alarms(all: List<Alarm>) { learn(all); Live.tell(News.Alarms) }

    /** The ones the watch already had. */
    fun learn(all: List<Alarm>) {
        alarms = all
        prefs.edit().putString("alarms", JSONArray().apply { all.forEach { put(JSONObject().put("hour", it.hour).put("minute", it.minute).put("days", it.days).put("name", it.name).put("on", it.on)) } }.toString()).apply()
    }
}
