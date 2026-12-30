package io.github.aidem12.caratulas

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs

/** One message of the watch: 5A, length, flag, service, command, fields, CRC-16. */
class Frame(val service: Int, val command: Int, val body: ByteArray) {
    fun encode(): ByteArray {
        val b = Bytes().put(byteArrayOf(0x5A)).be16(body.size + 3).put(byteArrayOf(0, service.toByte(), command.toByte())).put(body).done()
        return b + Bytes().be16(crc16(b, 0, b.size)).done()
    }

    /** The fields of the body: tag, length (7 bits a byte), value. */
    val fields: Map<Int, ByteArray> by lazy { fields(body).toMap() }

    companion object {
        fun of(service: Int, command: Int, vararg fields: Pair<Int, ByteArray>): Frame {
            val b = Bytes()
            for ((tag, value) in fields) b.put(byteArrayOf(tag.toByte())).put(length(value.size)).put(value)
            return Frame(service, command, b.done())
        }

        private fun length(n: Int): ByteArray {
            var out = byteArrayOf((n and 127).toByte())
            var rest = n ushr 7
            while (rest > 0) { out = byteArrayOf((rest and 127 or 128).toByte()) + out; rest = rest ushr 7 }
            return out
        }

        fun fields(b: ByteArray): List<Pair<Int, ByteArray>> {
            val out = ArrayList<Pair<Int, ByteArray>>()
            var p = 0
            while (p < b.size) {
                val tag = b[p++].toInt() and 255
                var n = 0
                do { val v = b[p++].toInt() and 255; n = (n shl 7) or (v and 127) } while (v and 128 != 0)
                out += tag to b.copyOfRange(p, p + n)
                p += n
            }
            return out
        }

        fun crc16(b: ByteArray, from: Int, n: Int): Int {
            var c = 0
            for (i in from until from + n) {
                c = c xor (b[i].toInt() and 255 shl 8)
                repeat(8) { c = (if (c and 0x8000 != 0) (c shl 1) xor 0x1021 else c shl 1) and 0xFFFF }
            }
            return c
        }
    }
}

/** Cuts the frames out of the stream. */
class FrameReader(private val input: InputStream) {
    private val chunk = ByteArray(8192)
    private var pending = ByteArray(0)
    private var parts: ByteArray? = null

    fun next(): Frame {
        while (true) {
            var i = 0
            while (i + 8 <= pending.size) {
                if (pending[i].toInt() != 0x5A) { i++; continue }
                val n = (pending[i + 1].toInt() and 255 shl 8) or (pending[i + 2].toInt() and 255)
                val total = n + 5
                if (n < 3) { i++; continue }
                if (i + total > pending.size) break
                val crc = (pending[i + total - 2].toInt() and 255 shl 8) or (pending[i + total - 1].toInt() and 255)
                if (Frame.crc16(pending, i, total - 2) != crc) { i++; continue }
                val flag = pending[i + 3].toInt()
                val inside = pending.copyOfRange(i + 4, i + total - 2)
                pending = pending.copyOfRange(i + total, pending.size)
                i = 0
                // A long message comes in numbered parts: 1 the first one, 3 the last; only the first says what it is.
                val whole = if (flag == 0) inside else {
                    val part = inside.copyOfRange(1, inside.size)
                    parts = if (flag == 1) part else (parts ?: continue) + part
                    if (flag != 3) continue
                    parts!!.also { parts = null }
                }
                if (whole.size < 2) continue
                return Frame(whole[0].toInt() and 255, whole[1].toInt() and 255, whole.copyOfRange(2, whole.size))
            }
            if (i > 0) pending = pending.copyOfRange(i, pending.size)
            val got = input.read(chunk)
            if (got < 0) throw IOException(tr("El reloj cerró la conexión", "The watch closed the connection"))
            pending += chunk.copyOf(got)
        }
    }
}

/** The watch's greeting: each side proves it knows the same public constant, with fresh random numbers. */
object Auth {
    private val SECRET = hex("70fb6c24035fdb552f38898aeede3f69")

    fun hex(s: String) = ByteArray(s.length / 2) { s.substring(2 * it, 2 * it + 2).toInt(16).toByte() }

    private fun hmac(key: ByteArray, message: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(key, "HmacSHA256")); doFinal(message) }

    private fun digest(kind: ByteArray, watch: ByteArray, phone: ByteArray): ByteArray {
        val both = watch + phone
        return hmac(hmac(SECRET + kind, both), both)
    }

    fun kind(version: Int) = byteArrayOf(version.toByte(), 0)
    fun phoneProof(version: Int, watch: ByteArray, phone: ByteArray) = digest(kind(version), watch, phone)
    fun watchProof(watch: ByteArray, phone: ByteArray) = digest(byteArrayOf(1, 0x10), watch, phone)
}

/** A face the watch says it has. In its state, 1 is the one on screen and 2 the ones it came with. */
class Installed(val id: String, val version: String, val state: Int) {
    val active get() = state and 1 != 0
    val factory get() = state and 2 != 0
}

/** The face being replaced was on screen: the watch puts another one up and only takes the file the next time. */
class WatchBusy : IOException(tr("El reloj está usando esa carátula", "The watch is using that face"))

/** The watch answered, but said no. The connection is still good. */
class Refused(message: String) : Exception(message)

/**
 * The conversation with the watch over an open Bluetooth stream. `soon` is a frame that may not come: null after a while.
 */
class WatchLink(private val next: () -> Frame, private val output: OutputStream, private val alive: () -> Unit = {}, private val soon: () -> Frame? = next) {
    constructor(input: InputStream, output: OutputStream, alive: () -> Unit = {}) : this(FrameReader(input)::next, output, alive)

    internal fun send(f: Frame) { output.write(f.encode()); output.flush() }

    /** The next frame of the kind asked for; the watch also sends others of its own (time, battery…), left aside. */
    private fun wait(service: Int, vararg commands: Int): Frame {
        while (true) {
            val f = next()
            alive()
            if (f.service == service && f.command in commands) return f
        }
    }

    /** The same for what the watch leaves unanswered when it has nothing to say. */
    private fun maybe(service: Int, command: Int): Frame? {
        while (true) {
            val f = soon() ?: return null
            alive()
            if (f.service == service && f.command == command) return f
        }
    }

    private fun Frame.need(tag: Int): ByteArray = fields[tag] ?: throw IOException(tr("Respuesta del reloj sin el dato %02x (%02x/%02x)", "Watch response missing field %02x (%02x/%02x)").format(tag, service, command))

    fun greet() {
        val none = NONE
        val mine = ByteArray(16).also { SecureRandom().nextBytes(it) }
        send(Frame.of(1, 1, 1 to none, 2 to none, 3 to none, 4 to none, 0x7b to byteArrayOf(1, 0)))
        val hello = wait(1, 1).need(5)
        val version = (hello[1].toInt() and 255).let { if (it == 0) 4 else it }
        val theirs = hello.copyOfRange(2, 18)
        send(Frame.of(1, 0x16, 1 to none))
        send(Frame.of(1, 0x13, 1 to Auth.phoneProof(version, theirs, mine), 2 to Auth.kind(version) + mine))
        if (!wait(1, 0x13).need(1).contentEquals(Auth.watchProof(theirs, mine))) throw IOException(tr("El reloj no se identificó como se esperaba", "The watch did not identify as expected"))
    }

    fun installed(): List<Installed> {
        send(Frame(0x27, 2, Auth.hex("8100060103")))
        return Frame.fields(wait(0x27, 2).need(0x81)).map { (_, item) ->
            val d = Frame.fields(item).toMap()
            Installed(String(d[3] ?: ByteArray(0)), String(d[4] ?: ByteArray(0)), d[5]?.firstOrNull()?.toInt() ?: 0)
        }
    }

    private fun operate(f: Installed, what: Int) {
        send(Frame.of(0x27, 3, 1 to f.id.toByteArray(), 2 to f.version.toByteArray(), 3 to byteArrayOf(what.toByte()), 4 to NONE))
        wait(0x27, 3)
    }

    /** Puts on screen a face the watch already has. Gives back the list as it is afterwards. */
    fun show(f: Installed): List<Installed> {
        operate(f, 1)
        return installed().also { now -> if (now.none { it.id == f.id && it.active }) throw Refused(tr("El reloj no la puso.", "The watch did not switch to it.")) }
    }

    /** Takes a face out of the watch for good: never one it came with, nor the one on screen. */
    fun remove(f: Installed): List<Installed> {
        val there = installed().firstOrNull { it.id == f.id } ?: return installed()
        if (there.factory) throw Refused(tr("Esa carátula viene con el reloj y no se puede borrar.", "That face comes with the watch and cannot be deleted."))
        if (there.active) throw Refused(tr("Esa carátula está puesta en el reloj. Pon otra antes de borrarla.", "That face is currently active on the watch. Set another one before deleting it."))
        operate(there, 2)
        return installed().also { now -> if (now.any { it.id == f.id }) throw Refused(tr("El reloj no la borró.", "The watch did not delete it.")) }
    }

    // ---- time, battery, health ----

    /** `offset` is how many minutes the phone's time zone is from UTC. */
    fun setTime(seconds: Long, offset: Int) {
        val away = abs(offset)
        send(Frame.of(1, 5, 1 to u32(seconds.toInt()), 2 to byteArrayOf((away / 60 or if (offset < 0) 0x80 else 0).toByte(), (away % 60).toByte())))
        wait(1, 5)
    }

    fun battery(): Int { send(Frame.of(1, 8, 1 to NONE)); return wait(1, 8).need(1)[0].toInt() and 255 }

    /** What the watch has counted today, one part for each kind of movement. */
    fun today(): Totals {
        send(Frame.of(7, 3, 1 to NONE))
        val parts = Frame.fields(wait(7, 3).need(0x81)).filter { it.first == 0x83 }.map { Frame.fields(it.second).toMap() }
        fun sum(tag: Int) = parts.sumOf { p -> p[tag]?.let(::i32) ?: 0 }
        return Totals(sum(5), sum(6), sum(7))
    }

    private fun count(command: Int, from: Long, to: Long): Int {
        send(Frame.of(7, command, 0x81 to NONE, 3 to u32(from.toInt()), 4 to u32(to.toInt())))
        return wait(7, command).fields[0x81]?.let { Frame.fields(it).toMap()[2] }?.let(::i32) ?: 0
    }

    private fun item(command: Int, n: Int): List<Pair<Int, ByteArray>> {
        send(Frame.of(7, command, 0x81 to byteArrayOf(2, 2, (n shr 8).toByte(), n.toByte())))
        return Frame.fields(wait(7, command).need(0x81))
    }

    /** Steps, pulse and oxygen minute by minute. The watch keeps them until some app has taken them. */
    fun minutes(from: Long, to: Long): List<Minute> = (0 until count(0x0A, from, to)).flatMap { n ->
        val hour = item(0x0B, n)
        val start = hour.firstOrNull { it.first == 3 }?.let { i32(it.second).toLong() and 0xFFFFFFFFL } ?: return@flatMap emptyList()
        hour.filter { it.first == 0x84 }.mapNotNull { (_, one) ->
            val d = Frame.fields(one).toMap()
            Minute.read(start + 60 * ((d[5] ?: return@mapNotNull null)[0].toInt() and 255), d[6] ?: return@mapNotNull null)
        }
    }

    fun sleep(from: Long, to: Long): List<Sleep> = (0 until count(0x0C, from, to)).flatMap { n ->
        item(0x0D, n).filter { it.first == 0x83 }.mapNotNull { (_, one) ->
            val d = Frame.fields(one).toMap()
            val at = d[5] ?: return@mapNotNull null
            if (at.size < 6) null else Sleep(i32(at.copyOfRange(0, 4)).toLong() and 0xFFFFFFFFL, i32(at.copyOfRange(4, 6)), d[4]?.get(0)?.toInt() ?: 0)
        }
    }

    // ---- workouts and stress ----

    private fun between(from: Long, to: Long) = 0x81 to Frame.of(0, 0, 3 to u32(from.toInt()), 4 to u32(to.toInt())).body

    /** The workouts that began between two moments. The watch says nothing at all when there are none. */
    fun workouts(from: Long, to: Long): List<Workout> {
        send(Frame.of(0x17, 7, between(from, to)))
        val all = Frame.fields(maybe(0x17, 7)?.fields?.get(0x81) ?: return emptyList())
        return all.filter { it.first == 0x85 }.mapNotNull { (_, one) ->
            val d = Frame.fields(one).toMap()
            val n = d[6] ?: return@mapNotNull null
            send(Frame.of(0x17, 8, 0x81 to Frame.of(0, 0, 2 to n).body))
            val total = Frame.fields(maybe(0x17, 8)?.fields?.get(0x81) ?: return@mapNotNull null).toMap()
            val pulse = ArrayList<Int>()
            for (k in 0 until (d[7]?.let(::i32) ?: 0)) {
                send(Frame.of(0x17, 0x0A, 0x81 to Frame.of(0, 0, 2 to n, 3 to u16(k)).body))
                pulse += Workout.pulse(Frame.fields(maybe(0x17, 0x0A)?.fields?.get(0x81) ?: break).toMap())
            }
            Workout.read(total, pulse)
        }
    }

    /** How the watch keeps its stress measures is not written anywhere: what it sends is given back as it comes. */
    fun stress(from: Long, to: Long): List<ByteArray> {
        send(Frame.of(0x20, 1, between(from, to)))
        val n = maybe(0x20, 1)?.fields?.get(0x81)?.let { Frame.fields(it).toMap()[2] }?.let(::i32) ?: 0
        return (0 until minOf(n, 50)).mapNotNull { k -> send(Frame.of(0x20, 2, 0x81 to Frame.of(0, 0, 2 to u16(k)).body)); maybe(0x20, 2)?.body }
    }

    // ---- what the watch does by itself ----

    /** A setting of the watch: whether it took it. */
    fun set(service: Int, command: Int, vararg fields: Pair<Int, ByteArray>): Boolean {
        send(Frame.of(service, command, *fields))
        val answer = maybe(service, command) ?: return false
        return answer.fields[0x7F]?.contentEquals(OK) ?: true
    }

    /** The stress goes by another way: 1 is on and 2 off, with the numbers HONOR Health gives the watch to work it out. */
    fun turn(what: Measure, on: Boolean) = if (what == Measure.Stress) set(0x20, what.command, 1 to byteArrayOf(if (on) 1 else 2), 2 to byteArrayOf(0x2A), 3 to STRESS) else set(7, what.command, 1 to flag(on))

    /** The watch warns by itself, on the wrist, when the pulse at rest or the oxygen go past these. Without them, never. */
    fun limits(u: Usual?): Boolean {
        fun one(command: Int, v: Int?) = set(7, command, 1 to flag(v != null), 2 to byteArrayOf((v ?: 0).toByte()))
        return one(0x1D, u?.watchHigh) and one(0x22, u?.watchLow) and one(0x25, u?.let { Usual.AIR })
    }

    /** The watch sounds and shakes so that it can be found, or stops. */
    fun seek(on: Boolean) = set(1, 0x46, 1 to flag(on))

    /** HONOR Health asks for the detailed sleep each time and this watch never answers, so nobody waits. */
    fun sleepDetail() = send(Frame.of(7, 0x16, 1 to flag(true)))

    /** Steps a day, and minutes of moving. */
    fun goal(steps: Int) = set(7, 1, 0x81 to Frame.of(0, 0, 0x82 to Frame.of(0, 0, 3 to NONE, 4 to NONE, 5 to u32(steps), 6 to u32(300)).body).body)

    /** The watch works out distance and calories from this. */
    fun person(p: Person) = set(7, 2, 1 to byteArrayOf(p.height.toByte()), 2 to byteArrayOf(p.weight.toByte()), 3 to byteArrayOf(p.age.toByte()),
        4 to byteArrayOf((p.born shr 8).toByte(), p.born.toByte(), 1, 1), 5 to byteArrayOf(if (p.woman) 2 else 1),
        6 to byteArrayOf((p.height * .42f).toInt().toByte()), 7 to byteArrayOf((p.height * .83f).toInt().toByte()))

    /** A reminder to stand up after an hour without moving, from 8 to 21. */
    fun stand(on: Boolean) = set(7, 7, 0x81 to Frame.of(0, 0, 2 to flag(on), 3 to byteArrayOf(60), 4 to byteArrayOf(8, 0), 5 to byteArrayOf(21, 0), 6 to byteArrayOf(0x7F)).body)

    /** The screen comes on when the wrist is raised. */
    fun raise(on: Boolean) = set(1, 9, 1 to flag(on))

    // ---- contacts, alarms, weather ----

    /** How many contacts fit in the watch. */
    fun contactRoom(): Int { send(Frame.of(3, 2, 1 to NONE, 2 to NONE)); return maybe(3, 2)?.fields?.get(1)?.firstOrNull()?.toInt()?.and(255) ?: 0 }

    /** The whole list at once: the places left empty lose the contact they had. */
    fun contacts(all: List<Contact>, room: Int): Boolean {
        val b = Bytes()
        for (i in 0 until room) {
            val c = all.getOrNull(i)
            val one = if (c == null) Frame.of(0, 0, 3 to byteArrayOf((i + 1).toByte())) else Frame.of(0, 0, 3 to byteArrayOf((i + 1).toByte()), 4 to c.name.toByteArray(),
                0x85 to Frame.of(0, 0, 0x86 to Frame.of(0, 0, 7 to "Mobile".toByteArray(), 8 to c.number.toByteArray()).body).body)
            b.put(Frame.of(0, 0, 0x82 to one.body).body)
        }
        return set(3, 1, 0x81 to b.done())
    }

    fun alarms(): List<Alarm> {
        send(Frame.of(8, 3, 1 to NONE))
        return Frame.fields(maybe(8, 3)?.fields?.get(0x81) ?: return emptyList()).filter { it.first == 0x82 }.mapNotNull { (_, one) ->
            val d = Frame.fields(one).toMap()
            val at = d[5] ?: return@mapNotNull null
            if (at.size < 2) null else Alarm(at[0].toInt() and 255, at[1].toInt() and 255, (d[6]?.firstOrNull()?.toInt() ?: 0) and 127, d[7]?.let { String(it) }.orEmpty(), d[4]?.firstOrNull()?.toInt() == 1)
        }
    }

    /** All of them: the ones that are not in the list go away. */
    fun alarms(all: List<Alarm>): Boolean {
        val b = Bytes()
        all.take(Alarm.MOST).forEachIndexed { i, a ->
            b.put(Frame.of(0, 0, 0x82 to Frame.of(0, 0, 3 to byteArrayOf((i + 1).toByte()), 4 to flag(a.on), 5 to byteArrayOf(a.hour.toByte(), a.minute.toByte()), 6 to byteArrayOf(a.days.toByte()), 7 to a.name.toByteArray()).body).body)
        }
        if (all.isEmpty()) b.put(Frame.of(0, 0, 0x82 to Frame.of(0, 0, 3 to byteArrayOf(1)).body).body)
        return set(8, 1, 0x81 to b.done())
    }

    fun weather(w: Weather): Boolean {
        fun degrees(v: Int) = byteArrayOf(v.coerceIn(-90, 90).toByte())
        val wind = byteArrayOf(((w.windFrom.mod(360)) * 8 / 360).toByte(), w.wind.coerceIn(0, 12).toByte())
        val now = set(0x0F, 1, 0x81 to Frame.of(0, 0, 2 to byteArrayOf(w.icon.toByte()), 3 to wind).body, 0x85 to Frame.of(0, 0, 6 to degrees(w.low), 7 to degrees(w.high)).body,
            8 to w.place.toByteArray(), 9 to degrees(w.now), 0x0A to byteArrayOf(0), 0x0C to u32(w.at.toInt()), 0x0E to "Open-Meteo".toByteArray())
        val hours = Bytes(); val days = Bytes()
        for (h in w.hours) hours.put(Frame.of(0, 0, 0x82 to Frame.of(0, 0, 3 to u32(h.at.toInt()), 4 to byteArrayOf(h.icon.toByte()), 5 to degrees(h.degrees)).body).body)
        for (d in w.days) days.put(Frame.of(0, 0, 0x91 to Frame.of(0, 0, 0x12 to u32(d.at.toInt()), 0x13 to byteArrayOf(d.icon.toByte()), 0x14 to degrees(d.high), 0x15 to degrees(d.low), 0x16 to u32(d.sunrise.toInt()), 0x17 to u32(d.sunset.toInt())).body).body)
        // Not part of what was asked first: the watch may take the present weather and not the forecast.
        set(0x0F, 8, 0x81 to hours.done(), 0x90 to days.done())
        return now
    }

    // ---- music, and the phone lost at home ----

    /** The state is told with the numbers Android itself uses: 3 playing, 2 paused. */
    fun music(m: Playing) = send(Frame.of(0x25, 2, 1 to m.artist.toByteArray(), 2 to m.title.toByteArray(), 3 to byteArrayOf(if (m.playing) 3 else 2), 4 to byteArrayOf(m.most.toByte()), 5 to byteArrayOf(m.volume.toByte())))

    /** Tells the watch that what it asked for was heard. */
    fun heard(service: Int, command: Int) = send(Frame.of(service, command, 0x7F to OK))

    /** The phone was found: the watch stops looking for it. */
    fun found() = send(Frame.of(0x0B, 2, 1 to byteArrayOf(2)))

    // ---- the phone's GPS, for the workouts in the open ----

    /** What the watch understands about a place, a bit for each thing. Without an answer, the distance and the place itself. */
    fun placeWants(): Int {
        send(Frame.of(0x18, 1, 0x81 to NONE))
        return maybe(0x18, 1)?.fields?.get(0x81)?.let { Frame.fields(it).toMap()[2] }?.lastOrNull()?.toInt()?.and(255) ?: 0x1A
    }

    /** One place, as `Track` writes it. Its answer comes among what the watch asks for. */
    fun place(one: ByteArray) = send(Frame.of(0x18, 3, 0x81 to Frame.of(0, 0, 0x82 to one).body))

    // ---- notices ----

    /** Tells the watch whether to show what the phone sends it. */
    fun allowNotices(on: Boolean) {
        val v = if (on) 1 else 0
        send(Frame.of(2, 4, 0x81 to byteArrayOf(2, 1, v.toByte(), 3, 1, v.toByte())))
        wait(2, 4)
    }

    fun show(n: Notice, id: Int) {
        fun line(kind: Int, text: String) = 0x8D to Frame.of(0, 0, 0x0E to byteArrayOf(kind.toByte()), 0x0F to byteArrayOf(2), 0x10 to text.toByteArray()).body
        val lines = Frame.of(0, 0, line(3, n.title), line(1, n.text)).body
        send(Frame.of(2, 1, 1 to byteArrayOf((id shr 8).toByte(), id.toByte()), 2 to byteArrayOf(n.kind.code.toByte()), 3 to byteArrayOf(1),
            0x84 to Frame.of(0, 0, 0x8C to lines).body, 0x11 to n.app.toByteArray()))
        val answer = wait(2, 1).fields[0x7F]
        if (answer != null && !answer.contentEquals(OK)) throw Refused(tr("El reloj no aceptó el aviso (${answer.joinToString("") { "%02x".format(it) }})", "The watch did not accept the notice (${answer.joinToString("") { "%02x".format(it) }})"))
    }

    /** Hands the file over and asks the watch to show it. `progress` goes from 0 to 1. Gives back what the watch said at the end, as it came. */
    fun install(file: ByteArray, id: String, version: String, progress: (Float) -> Unit): String {
        val hash = MessageDigest.getInstance("SHA-256").digest(file)
        val one = byteArrayOf(1)
        send(Frame.of(0x28, 2, 1 to "${id}_$version".toByteArray(), 2 to u32(file.size), 3 to one, 5 to id.toByteArray(), 6 to version.toByteArray(), 0x0a to ByteArray(0)))
        var block = 965
        var accepted = false
        val end: Frame
        while (true) {
            val f = wait(0x28, 2, 3, 4, 5, 7)
            when (f.command) {
                2 -> {
                    f.fields[0x7f]?.let {
                        if (it.contentEquals(IN_USE)) throw WatchBusy()
                        if (!it.contentEquals(OK)) throw IOException(tr("el reloj no aceptó la carátula (${it.joinToString("") { b -> "%02x".format(b) }}). Si ya tiene muchas, borra alguna en «En el reloj»", "The watch did not accept the face (${it.joinToString("") { b -> "%02x".format(b) }}). If it already has many, delete some in \"On the watch\""))
                    }
                    f.fields[4]?.let { if (!it.contentEquals(one)) throw IOException(tr("El reloj no aceptó la carátula", "The watch did not accept the face")) }
                    accepted = true
                }
                3 -> send(Frame.of(0x28, 3, 1 to one, 3 to hash))
                4 -> {
                    f.fields[5]?.let { block = (it[0].toInt() and 255 shl 8) or (it[1].toInt() and 255) }
                    if (block !in 64..8192) throw IOException(tr("Tamaño de bloque inesperado: $block", "Unexpected block size: $block"))
                    send(Frame.of(0x28, 4, 0x7f to OK, 1 to one))
                }
                5 -> {
                    val from = i32(f.need(2))
                    val end = minOf(from + i32(f.need(3)), file.size)
                    if (!accepted || from !in 0 until file.size || end <= from) throw IOException(tr("El reloj pidió un tramo que no existe", "The watch requested a range that does not exist"))
                    var p = from
                    var n = 0
                    while (p < end) {
                        val to = minOf(p + block, end)
                        output.write(Frame(0x28, 6, byteArrayOf(1, n.toByte()) + u32(p) + file.copyOfRange(p, to)).encode())
                        p = to; n++
                        alive()
                        progress(p / file.size.toFloat())
                    }
                    output.flush()
                }
                7 -> { send(Frame.of(0x28, 7, 0x7f to OK, 1 to one)); end = f; break }
            }
        }
        send(Frame.of(0x27, 3, 1 to id.toByteArray(), 2 to version.toByteArray(), 3 to one, 4 to ByteArray(0)))
        // The answer here is not always "0" when it worked: the list of installed faces is what tells.
        val shown = wait(0x27, 3)
        return listOf(end, shown).joinToString(" / ") { f -> f.body.joinToString("") { "%02x".format(it) } }
    }

    companion object {
        val OK = Auth.hex("000186a0")
        private val STRESS = Auth.hex("417000004094918e434800004156f16642018590443e00003ec9f2ea4249b44b440d7df3429ef7ef0000000000000000")
        private val IN_USE = Auth.hex("000222e9")
        private val NONE = ByteArray(0)
        private fun flag(on: Boolean) = byteArrayOf(if (on) 1 else 0)
        fun u16(v: Int) = byteArrayOf((v shr 8).toByte(), v.toByte())
        fun u32(v: Int) = Bytes().be32(v).done()
        fun i32(b: ByteArray) = b.fold(0) { a, x -> (a shl 8) or (x.toInt() and 255) }
    }
}
