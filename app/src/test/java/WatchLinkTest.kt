package io.github.aidem12.caratulas

import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.security.MessageDigest
import java.util.Random
import kotlin.concurrent.thread

/** The whole conversation against a pretend watch that behaves like the real one in the captures. */
class WatchLinkTest {
    private class FakeWatch(val busy: Boolean = false, val activation: Int = 0, val dropAt: Int = -1) {
        val toWatch = PipedOutputStream(); val fromWatch = PipedInputStream(1 shl 16)
        private val input = PipedInputStream(toWatch, 1 shl 16); private val output = PipedOutputStream(fromWatch)
        var received: ByteArray? = null; var active = "801044369"; var version = "qxzhzn.2.0.2"; var problem: Throwable? = null
        val faces = linkedMapOf("60030001" to 2, "801044369" to 4, "801043357" to 4); var stubborn = false

        private fun say(s: Int, c: Int, vararg f: Pair<Int, ByteArray>) {
            val b = Frame.of(s, c, *f).encode()
            // In two pieces, as Bluetooth may deliver it, with a message nobody asked for in between.
            output.write(Frame.of(1, 8, 1 to byteArrayOf(80)).encode()); output.write(b, 0, b.size / 2); output.flush(); output.write(b, b.size / 2, b.size - b.size / 2); output.flush()
        }

        val said = ArrayList<Frame>(); var clocks = ByteArray(0)
        private fun part(flag: Int, n: Int, p: ByteArray) {
            val b = Bytes().put(byteArrayOf(0x5A)).be16(p.size + 2).put(byteArrayOf(flag.toByte(), n.toByte())).put(p).done()
            output.write(b + Bytes().be16(Frame.crc16(b, 0, b.size)).done()); output.flush()
        }

        val worker = thread(isDaemon = true) {
            try {
                val r = FrameReader(input); val ok = Auth.hex("000186a0"); val mine = ByteArray(16) { it.toByte() }
                var size = 0; var hash = ByteArray(0); var file = ByteArray(0); var at = 0; var id = ""; var v = ""
                fun ask() { val n = minOf(19300, size - at); say(0x28, 5, 1 to byteArrayOf(1), 2 to WatchLink.u32(at), 3 to WatchLink.u32(n)) }
                while (true) {
                    val f = r.next(); val d = if (f.command == 6) emptyMap() else f.fields
                    when (f.service to f.command) {
                        1 to 1 -> say(1, 1, 5 to byteArrayOf(0, 4) + mine)
                        1 to 0x16 -> {}
                        1 to 0x13 -> { val phone = d.getValue(2).copyOfRange(2, 18); check(d.getValue(1).contentEquals(Auth.phoneProof(4, mine, phone))); say(1, 0x13, 1 to Auth.watchProof(mine, phone)) }
                        0x27 to 2 -> { val b = Bytes(); for ((i, s) in faces) b.put(Frame.of(0, 0, 0x82 to Frame.of(0, 0, 3 to i.toByteArray(), 4 to (if (i == "801043357") version else "a.1").toByteArray(), 5 to byteArrayOf((if (i == active) s or 1 else s).toByte())).body).body); say(0x27, 2, 0x81 to b.done()) }
                        0x28 to 2 -> { size = WatchLink.i32(d.getValue(2)); id = String(d.getValue(5)); v = String(d.getValue(6)); check(String(d.getValue(1)) == "${id}_$v")
                            if (busy) { say(0x28, 2, 0x7f to Auth.hex("000222e9")); continue }
                            say(0x28, 2, 0x7f to ok); say(0x28, 3, 1 to byteArrayOf(1)) }
                        0x28 to 3 -> { hash = d.getValue(3); say(0x28, 4, 5 to byteArrayOf(3, 0xC5.toByte())) }
                        0x28 to 4 -> { file = ByteArray(size); ask() }
                        0x28 to 6 -> { val p = WatchLink.i32(f.body.copyOfRange(2, 6)); check(p == at && f.body.size - 6 <= 965); f.body.copyInto(file, p, 6); at += f.body.size - 6
                            if (dropAt in 1..at) { output.close(); return@thread }
                            if (at == size) { check(MessageDigest.getInstance("SHA-256").digest(file).contentEquals(hash)); received = file; say(0x28, 7, 1 to byteArrayOf(1)) } else if (at % 19300 == 0) ask() }
                        0x28 to 7 -> {}
                        0x27 to 3 -> if (d.getValue(3)[0].toInt() == 2) { check(d[4]?.size == 0); if (!stubborn) faces.remove(String(d.getValue(1))); say(0x27, 3, 1 to d.getValue(1), 4 to byteArrayOf(0)) } else { active = String(d.getValue(1)); version = String(d.getValue(2)); say(0x27, 5, 5 to byteArrayOf(1)); say(0x27, 3, 4 to byteArrayOf(activation.toByte())) }
                        1 to 5 -> say(1, 5, 0x7f to ok)
                        2 to 4, 2 to 1 -> { said += f; say(f.service, f.command, 0x7f to ok) }
                        1 to 8 -> { output.write(Frame.of(1, 8, 1 to byteArrayOf(73)).encode()); output.flush() }
                        7 to 3 -> { val none = Frame.of(0, 0, 4 to byteArrayOf(0), 5 to WatchLink.u32(0), 6 to byteArrayOf(0, 0), 7 to WatchLink.u32(0)).body
                            say(7, 3, 0x81 to Frame.of(0, 0, 2 to WatchLink.u32(0), 0x83 to Frame.of(0, 0, 5 to WatchLink.u32(4210), 6 to byteArrayOf(0, 180.toByte()), 7 to WatchLink.u32(2950)).body, 0x83 to none).body) }
                        7 to 0x0A, 7 to 0x0C -> say(7, f.command, 0x81 to byteArrayOf(2, 2, 0, 1))
                        7 to 0x0B -> { // an hour, in the parts the real one comes in
                            val b = Bytes().put(Frame.of(0, 0, 2 to byteArrayOf(0, 0), 3 to WatchLink.u32(1_798_059_600)).body)
                            for (m in 0..59) b.put(Frame.of(0, 0, 0x84 to Frame.of(0, 0, 5 to byteArrayOf(m.toByte()), 6 to Auth.hex(if (m == 7) "fe010015000200100000004361" else "fe0100000000000000000000ff")).body).body)
                            val all = byteArrayOf(7, 0x0B) + Frame.of(0, 0, 0x81 to b.done()).body
                            all.toList().chunked(400).let { c -> c.forEachIndexed { i, p -> part(if (i == 0) 1 else if (i == c.size - 1) 3 else 2, i, p.toByteArray()) } } }
                        7 to 0x0D -> say(7, 0x0D, 0x81 to Frame.of(0, 0, 2 to byteArrayOf(0, 0), 0x83 to Frame.of(0, 0, 4 to byteArrayOf(7), 5 to WatchLink.u32(1_798_030_000) + byteArrayOf(0, 95)).body).body)
                        0x17 to 7 -> say(0x17, 7, 0x81 to Frame.of(0, 0, 2 to byteArrayOf(0, 1), 0x85 to Frame.of(0, 0, 6 to byteArrayOf(0, 9), 7 to byteArrayOf(0, 1)).body).body)
                        0x17 to 8 -> { check(Frame.fields(d.getValue(0x81)).toMap().getValue(2).contentEquals(byteArrayOf(0, 9)))
                            say(0x17, 8, 0x81 to Frame.of(0, 0, 2 to byteArrayOf(0, 9), 4 to WatchLink.u32(1_798_050_000), 5 to WatchLink.u32(1_798_051_800), 6 to WatchLink.u32(310), 7 to WatchLink.u32(5000), 8 to WatchLink.u32(5800), 0x14 to byteArrayOf(1)).body) }
                        0x17 to 0x0A -> say(0x17, 0x0A, 0x81 to Frame.of(0, 0, 2 to byteArrayOf(0, 9), 3 to byteArrayOf(0, 0), 4 to byteArrayOf(0, 9, 0, 0) + WatchLink.u32(1_798_050_000) + byteArrayOf(5, 0, 3, 2, 0, 3), 5 to byteArrayOf(140.toByte(), 1, 150.toByte(), 2, 160.toByte(), 3)).body)
                        0x20 to 1 -> say(0x20, 1, 0x81 to Frame.of(0, 0, 2 to byteArrayOf(0, 1)).body)
                        0x20 to 2 -> say(0x20, 2, 0x81 to byteArrayOf(2, 2, 0, 0))
                        3 to 2 -> say(3, 2, 1 to byteArrayOf(4))
                        8 to 3 -> say(8, 3, 0x81 to clocks)
                        8 to 1 -> { clocks = d.getValue(0x81); say(8, 1, 0x7f to ok) }
                        7 to 0x24 -> say(7, 0x24, 0x7f to Auth.hex("000186a3"))
                        7 to 0x17, 7 to 0x1D, 7 to 0x22, 7 to 0x25, 1 to 0x46, 0x20 to 9, 7 to 1, 7 to 2, 7 to 7, 1 to 9, 3 to 1, 0x0F to 1, 0x0F to 8 -> { said += f; say(f.service, f.command, 0x7f to ok) }
                        0x25 to 2, 0x0B to 2 -> said += f
                        else -> error("trama inesperada ${f.service}/${f.command}")
                    }
                }
            } catch (e: Throwable) { problem = e }
        }
    }

    private val file = ByteArray(231_460).also { Random(3).nextBytes(it) }

    @Test(timeout = 20000) fun sends() {
        for (activation in 0..1) {
            val w = FakeWatch(activation = activation); val link = WatchLink(w.fromWatch, w.toWatch)
            link.greet()
            assertEquals("801044369", link.installed().single { it.active }.id)
            val seen = ArrayList<Float>()
            link.install(file, "801043357", "qxzhzn.2.0.3") { seen += it }
            assertArrayEquals(file, w.received); assertEquals(1f, seen.last(), 0f); assertEquals(seen.sorted(), seen)
            assertEquals("qxzhzn.2.0.3", link.installed().single { it.active }.version)
        }
    }

    @Test(timeout = 20000) fun busy() {
        val w = FakeWatch(busy = true); val link = WatchLink(w.fromWatch, w.toWatch); link.greet()
        assertThrows(WatchBusy::class.java) { link.install(file, "801043357", "qxzhzn.2.0.3") {} }
        assertNull(w.received)
    }

    @Test(timeout = 20000) fun dropped() {
        val w = FakeWatch(dropAt = 60_000); val link = WatchLink(w.fromWatch, w.toWatch); link.greet()
        assertThrows(IOException::class.java) { link.install(file, "801043357", "qxzhzn.2.0.3") {} }
    }

    /** Only a downloaded face that is not on screen can go, and only if the watch really took it away. */
    @Test(timeout = 20000) fun removes() {
        val w = FakeWatch(); val link = WatchLink(w.fromWatch, w.toWatch); link.greet()
        val all = link.installed(); val (factory, worn, ours) = all
        assertTrue(factory.factory && worn.active && !worn.factory && !ours.active)
        assertThrows(Refused::class.java) { link.remove(factory) }; assertThrows(Refused::class.java) { link.remove(worn) }
        assertEquals(3, w.faces.size)
        assertEquals("801043357", link.show(ours).single { it.active }.id)
        // Which one is on screen is asked again: the list may be old.
        assertThrows(Refused::class.java) { link.remove(ours) }
        assertEquals(listOf("60030001", "801043357"), link.remove(worn).map { it.id })
        link.show(factory); w.stubborn = true; assertThrows(Refused::class.java) { link.remove(ours) }
        assertNull(w.problem)
    }

    @Test(timeout = 20000) fun health() {
        val w = FakeWatch(); val link = WatchLink(w.fromWatch, w.toWatch); link.greet()
        link.setTime(1_798_060_000, -360)
        assertEquals(73, link.battery())
        assertEquals(Totals(4210, 180, 2950), link.today())
        val minutes = link.minutes(0, 1_798_063_200)
        assertEquals(60, minutes.size); assertEquals(Minute(1_798_059_600L + 420, 21, 67, 97), Minute(minutes[7].at, minutes[7].steps, minutes[7].pulse, minutes[7].oxygen))
        assertEquals(Minute(1_798_059_600, 0, 0, 0), minutes[0])
        assertEquals(listOf(Sleep(1_798_030_000, 95, 7)), link.sleep(0, 1_798_063_200))
    }

    @Test(timeout = 20000) fun workouts() {
        val w = FakeWatch(); val link = WatchLink(w.fromWatch, w.toWatch); link.greet()
        val one = link.workouts(0, 1_798_063_200).single()
        assertEquals(Workout(1_798_050_000, 1_798_051_800, 1, 1800, 5000, 310, 5800, 150, 160), one)
        assertEquals("Carrera" to 360, one.name to one.pace)
        assertEquals("8102 0202 0000".replace(" ", "").drop(4), link.stress(0, 1).single().joinToString("") { "%02x".format(it) }.drop(4))
        // A watch that says nothing has nothing: it is not a lost connection.
        val mute = WatchLink({ throw IOException("no") }, ByteArrayOutputStream(), soon = { null })
        assertTrue(mute.workouts(0, 1).isEmpty() && mute.stress(0, 1).isEmpty() && mute.alarms().isEmpty()); assertFalse(mute.raise(true))
    }

    /** What the person chooses gets to the watch as HONOR Health writes it. */
    @Test(timeout = 20000) fun settings() {
        val w = FakeWatch(); val link = WatchLink(w.fromWatch, w.toWatch); link.greet()
        assertTrue(link.turn(Measure.Pulse, true)); assertFalse(link.turn(Measure.Oxygen, true))
        assertTrue(link.goal(8000)); assertArrayEquals(Auth.hex("010101"), w.said[0].body)
        assertArrayEquals(Auth.hex("8112821003000400050400001f4006040000012c"), w.said[1].body)
        assertTrue(link.stand(false)); assertArrayEquals(Auth.hex("8111020100" + "03013c" + "04020800" + "05021500" + "06017f"), w.said[2].body)
        val all = listOf(Alarm(7, 5, 31, "Ñandú"), Alarm(23, 59, 0, "Dormir", false))
        assertTrue(link.alarms().isEmpty()); assertTrue(link.alarms(all)); assertEquals(all, link.alarms()); assertTrue(link.alarms(emptyList())); assertTrue(link.alarms().isEmpty())
        // Four places in this watch: one with a contact, three told to be empty.
        assertEquals(4, link.contactRoom()); assertTrue(link.contacts(listOf(Contact("Ana", "+5255")), 4))
        val places = Frame.fields(w.said.last().fields.getValue(0x81)).map { Frame.fields(it.second).toMap() }
        assertEquals(listOf(1, 2, 3, 4), places.map { it.getValue(3)[0].toInt() }); assertEquals("Ana", String(places[0].getValue(4))); assertTrue(places.drop(1).all { it.size == 1 })
        assertTrue(link.turn(Measure.Stress, true)); assertArrayEquals(Auth.hex("01010102012a0330417000004094918e43480000"), w.said.last().body.copyOf(20)); assertTrue(link.turn(Measure.Stress, false)); assertArrayEquals(byteArrayOf(2), w.said.last().fields[1])
        assertTrue(link.seek(true)); assertArrayEquals(Auth.hex("010101"), w.said.last().body); assertEquals(0x46, w.said.last().command)
        assertTrue(link.limits(Usual(60, 47, 108, true))); assertEquals(listOf("01010102016e", "01010102012d", "01010102015a"), w.said.takeLast(3).map { f -> f.body.joinToString("") { "%02x".format(it) } })
        assertTrue(link.limits(null)); assertArrayEquals(Auth.hex("010100020100"), w.said.last().body)
        link.music(Playing("Canción", "Banda", true, 7, 15)); link.found(); link.battery()
        assertArrayEquals(byteArrayOf(3), w.said[w.said.size - 2].fields[3])
        assertEquals("Canción", String(w.said[w.said.size - 2].fields.getValue(2))); assertArrayEquals(byteArrayOf(2), w.said.last().fields[1])
        assertNull(w.problem)
    }

    @Test(timeout = 20000) fun weather() {
        val j = org.json.JSONObject("""{"current":{"time":1798060000,"temperature_2m":-3.6,"weather_code":61,"wind_speed_10m":20.0,"wind_direction_10m":270},
            "hourly":{"time":[1798050000,1798059600,1798063200],"temperature_2m":[1,-3.4,null],"weather_code":[0,2,3]},
            "daily":{"time":[1798005600],"weather_code":[95],"temperature_2m_max":[4.5],"temperature_2m_min":[-7.2],"sunrise":[1798030000],"sunset":[1798068000]}}""")
        val now = Weather.read("Toluca", j)
        assertEquals(listOf(-4, -7, 5, 7, 4), listOf(now.now, now.low, now.high, now.icon, now.wind)); assertEquals(listOf(-3), now.hours.map { it.degrees }); assertEquals("Lluvia ligera", now.says)
        val w = FakeWatch(); val link = WatchLink(w.fromWatch, w.toWatch); link.greet(); assertTrue(link.weather(now)); link.battery()
        val d = w.said[0].fields
        assertArrayEquals(byteArrayOf(-4), d[9]); assertEquals("Toluca", String(d.getValue(8))); assertArrayEquals(byteArrayOf(6, 4), Frame.fields(d.getValue(0x81)).toMap()[3])
        assertNull(w.problem)
    }

    @Test(timeout = 20000) fun notices() {
        val w = FakeWatch(); val link = WatchLink(w.fromWatch, w.toWatch); link.greet()
        link.allowNotices(true); link.show(Notice("com.whatsapp", "Ana", "¿Qué tal, ñandú? 🙂", Kind.Message), 300)
        assertArrayEquals(Auth.hex("8106020101030101"), w.said[0].body)
        val d = w.said[1].fields
        assertArrayEquals(byteArrayOf(1, 44), d[1]); assertEquals("com.whatsapp", String(d.getValue(0x11)))
        val lines = Frame.fields(Frame.fields(d.getValue(0x84)).single().second).map { Frame.fields(it.second).toMap() }
        assertEquals(listOf("Ana", "¿Qué tal, ñandú? 🙂"), lines.map { String(it.getValue(0x10)) })
        // The same bytes the real watch accepted.
        val one = FakeWatch(); val l = WatchLink(one.fromWatch, one.toWatch); l.greet()
        l.show(Notice("com.whatsapp", "Prueba 2", "General: hola desde tu app", Kind.Other), 2)
        assertArrayEquals(Auth.hex("0102000202017f03010184388c368d100e01030f0102100850727565626120328d220e01010f0102101a47656e6572616c3a20686f6c6120646573646520747520617070110c636f6d2e7768617473617070"), one.said[0].body)
    }

    @Test fun trims() {
        assertEquals("hola mundo", Notice.trim("\u200E hola\n\n mundo ", 40)); assertEquals("", Notice.trim(null, 40))
        assertEquals("1234…", Notice.trim("123456", 5)); assertEquals("123…", Notice.trim("123🙂56", 5))
    }
}
