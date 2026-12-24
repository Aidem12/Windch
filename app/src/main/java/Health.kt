package io.github.aidem12.caratulas

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/** A day's count: steps, kilocalories and meters. */
data class Totals(val steps: Int, val kcal: Int, val meters: Int)

/** One minute of the watch (seconds since 1970). What it didn't measure is 0. */
data class Minute(val at: Long, val steps: Int, val pulse: Int, val oxygen: Int) {
    companion object {
        /** Bits that say which values follow, then the values: the first five take 2 bytes, the rest 1; a second set of bits may come after the first. */
        fun read(at: Long, b: ByteArray): Minute? {
            if (b.isEmpty()) return null
            val first = b[0].toInt() and 255
            var p = 1
            val second = if (first and 128 != 0) (b.getOrNull(p++) ?: return null).toInt() and 255 else 0
            var steps = 0; var pulse = 0; var oxygen = 0
            for (bit in 0..6) if (first and (1 shl bit) != 0) {
                val size = if (bit < 5) 2 else 1
                if (p + size > b.size) return null
                val v = b.copyOfRange(p, p + size).fold(0) { a, x -> (a shl 8) or (x.toInt() and 255) }
                p += size
                if (bit == 1) steps = v
                if (bit == 6) pulse = v
            }
            if (second and 1 != 0 && p < b.size) oxygen = b[p].toInt() and 255
            return Minute(at, steps, if (pulse in 30..230) pulse else 0, if (oxygen in 50..100) oxygen else 0)
        }
    }
}

/** A stretch of sleep. Type 6 is light and 7 deep. */
data class Sleep(val start: Long, val minutes: Int, val type: Int) { val end get() = start + minutes * 60L }

/** Everything known about one day. The pulse and the oxygen go by the minute of the day. */
class DayLog(val date: LocalDate, val totals: Totals, val hours: List<Int>, val pulse: List<Pair<Int, Int>>, val oxygen: List<Pair<Int, Int>>, val sleep: List<Sleep>)

/** What the watch has told, kept only on this phone. */
object Health {
    private lateinit var db: SQLiteDatabase
    private val zone get() = ZoneId.systemDefault()

    fun open(app: Context) {
        db = object : SQLiteOpenHelper(app, "salud.db", null, 2) {
            override fun onCreate(d: SQLiteDatabase) {
                d.execSQL("CREATE TABLE minute(at INTEGER PRIMARY KEY, steps INTEGER, pulse INTEGER, oxygen INTEGER)")
                d.execSQL("CREATE TABLE sleep(start INTEGER PRIMARY KEY, minutes INTEGER, type INTEGER)")
                d.execSQL("CREATE TABLE day(date TEXT PRIMARY KEY, steps INTEGER, kcal INTEGER, meters INTEGER)")
                onUpgrade(d, 1, 2)
            }
            override fun onUpgrade(d: SQLiteDatabase, old: Int, new: Int) {
                if (old < 2) d.execSQL("CREATE TABLE workout(start INTEGER PRIMARY KEY, finish INTEGER, type INTEGER, seconds INTEGER, meters INTEGER, kcal INTEGER, steps INTEGER, pulse INTEGER, top INTEGER)")
            }
        }.writableDatabase
    }

    private fun put(table: String, vararg values: Pair<String, Any>) = db.insertWithOnConflict(table, null, ContentValues().apply {
        for ((k, v) in values) when (v) { is Long -> put(k, v); is Int -> put(k, v); else -> put(k, "$v") }
    }, SQLiteDatabase.CONFLICT_REPLACE)

    fun keep(today: Totals, minutes: List<Minute>, sleep: List<Sleep>, workouts: List<Workout> = emptyList()) {
        db.beginTransaction()
        try {
            // Right after midnight, or when the watch starts again, it counts from 0: that is no reason to lose what the day had.
            val date = LocalDate.now().toString()
            val before = totals(date)
            if (today.steps >= before.steps) put("day", "date" to date, "steps" to today.steps, "kcal" to today.kcal, "meters" to today.meters)
            for (m in minutes) if (m.steps + m.pulse + m.oxygen > 0) put("minute", "at" to m.at, "steps" to m.steps, "pulse" to m.pulse, "oxygen" to m.oxygen)
            for (s in sleep) put("sleep", "start" to s.start, "minutes" to s.minutes, "type" to s.type)
            for (w in workouts) put("workout", "start" to w.start, "finish" to w.end, "type" to w.type, "seconds" to w.seconds, "meters" to w.meters, "kcal" to w.kcal, "steps" to w.steps, "pulse" to w.pulse, "top" to w.top)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    /** When the last kept minute was, or 0. */
    fun last(): Long = db.rawQuery("SELECT MAX(at) FROM minute", null).use { if (it.moveToFirst()) it.getLong(0) else 0 }

    fun minutes(from: Long): List<Minute> = db.rawQuery("SELECT at, steps, pulse, oxygen FROM minute WHERE at >= ? ORDER BY at", arrayOf("$from")).use {
        buildList { while (it.moveToNext()) add(Minute(it.getLong(0), it.getInt(1), it.getInt(2), it.getInt(3))) }
    }

    fun lastWorkout(): Long = db.rawQuery("SELECT MAX(start) FROM workout", null).use { if (it.moveToFirst()) it.getLong(0) else 0 }

    /** The newest first. */
    suspend fun workouts(): List<Workout> = withContext(Dispatchers.IO) {
        db.rawQuery("SELECT start, finish, type, seconds, meters, kcal, steps, pulse, top FROM workout ORDER BY start DESC LIMIT 200", null).use {
            buildList { while (it.moveToNext()) add(Workout(it.getLong(0), it.getLong(1), it.getInt(2), it.getInt(3), it.getInt(4), it.getInt(5), it.getInt(6), it.getInt(7), it.getInt(8))) }
        }
    }

    private fun totals(date: String) = db.rawQuery("SELECT steps, kcal, meters FROM day WHERE date = ?", arrayOf(date)).use {
        if (it.moveToFirst()) Totals(it.getInt(0), it.getInt(1), it.getInt(2)) else Totals(0, 0, 0)
    }

    suspend fun day(date: LocalDate): DayLog = withContext(Dispatchers.IO) {
        val from = date.atStartOfDay(zone).toEpochSecond(); val to = date.plusDays(1).atStartOfDay(zone).toEpochSecond()
        val hours = IntArray(24); val pulse = ArrayList<Pair<Int, Int>>(); val oxygen = ArrayList<Pair<Int, Int>>()
        db.rawQuery("SELECT at, steps, pulse, oxygen FROM minute WHERE at >= ? AND at < ? ORDER BY at", arrayOf("$from", "$to")).use {
            while (it.moveToNext()) {
                val m = ((it.getLong(0) - from) / 60).toInt()
                hours[(m / 60).coerceAtMost(23)] += it.getInt(1)
                if (it.getInt(2) > 0) pulse += m to it.getInt(2)
                if (it.getInt(3) > 0) oxygen += m to it.getInt(3)
            }
        }
        // The night belongs to the day one wakes up in.
        val sleep = db.rawQuery("SELECT start, minutes, type FROM sleep WHERE start >= ? AND start < ? ORDER BY start", arrayOf("${from - 6 * 3600}", "${to - 6 * 3600}")).use {
            buildList { while (it.moveToNext()) add(Sleep(it.getLong(0), it.getInt(1), it.getInt(2))) }
        }.filter { it.type == 6 || it.type == 7 }
        val counted = totals(date.toString())
        DayLog(date, if (hours.sum() > counted.steps) counted.copy(steps = hours.sum()) else counted, hours.toList(), pulse, oxygen, sleep)
    }

    /** The steps of the seven days that end in this one. */
    suspend fun week(until: LocalDate): List<Pair<LocalDate, Int>> = withContext(Dispatchers.IO) { (6L downTo 0L).map { until.minusDays(it) }.map { d ->
        // A day the app was not connected may have only its minutes.
        val minutes = db.rawQuery("SELECT SUM(steps) FROM minute WHERE at >= ? AND at < ?", arrayOf("${d.atStartOfDay(zone).toEpochSecond()}", "${d.plusDays(1).atStartOfDay(zone).toEpochSecond()}")).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        d to maxOf(totals("$d").steps, minutes)
    } }

    fun forget() { for (t in listOf("minute", "sleep", "day", "workout")) db.delete(t, null, null) }
}
