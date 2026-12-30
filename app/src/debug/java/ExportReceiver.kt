package io.github.aidem12.caratulas

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.util.Log
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Test builds only: writes the watch file of every face, to check them on a computer. Nothing is sent to the watch. */
class ExportReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.getStringExtra("reloj") == "prueba") { Studio.scope.launch { withWatch() }; return }
        // The same as the buttons of the screens, for when the phone is locked: sends a face by its id, or says which ones the watch has.
        // Asks the watch something ("service command body", in hexadecimal); the answer goes to the log.
        intent.getStringExtra("pregunta")?.let { t -> val b = Auth.hex(t); Live.probe(Frame(b[0].toInt() and 255, b[1].toInt() and 255, b.copyOfRange(2, b.size))); return }
        intent.getStringExtra("envia")?.let { id -> Studio.scope.launch {
            val f = Studio.faces.firstOrNull { it.id == id } ?: return@launch Unit.also { Log.i(Watch.TAG, "PRUEBA no existe $id") }
            Watch.send(context.applicationContext, f)
            var last = ""
            repeat(600) { val now = Watch.sending; val t = if (now is Sending.Copying) "Copying ${(now.progress * 10).toInt()}0" else "$now"; if (t != last) { last = t; Log.i(Watch.TAG, "PRUEBA $t") }
                if (now is Sending.Done || now is Sending.Failed) { Watch.clear(); Log.i(Watch.TAG, "PRUEBA FIN"); return@launch }; delay(200) }
        }; return }
        if (intent.hasExtra("lista")) { Studio.scope.launch { try { Watch.visit(context.applicationContext) { it.installed() }.forEach { Log.i(Watch.TAG, "PRUEBA tiene $it") } } catch (e: Exception) { Log.i(Watch.TAG, "PRUEBA lista: $e") }; Log.i(Watch.TAG, "PRUEBA FIN") }; return }
        // Made-up health data to look at the screens; "limpia" takes it all away again.
        intent.getStringExtra("salud")?.let { if (it == "limpia") Health.forget() else example(); Live.touched(); return }
        val out = context.getExternalFilesDir(null) ?: return
        // The moving pictures: "archivo" only writes it, "envia" puts it on the watch.
        intent.getStringExtra("anima")?.let { Studio.scope.launch { if (it == "envia") Motion.send(context) else if (it == "fichero") Motion.send(context, File(out, "anima.bin")) else Motion.export(context, out) }; return }
        // Only the pictures, to look at the designs on a computer.
        // Every kind of digit in a row, big and small, and the weather's icons.
        if (intent.hasExtra("letras")) { Studio.scope.launch { withContext(Studio.drawing) {
            for (f in Font.entries) {
                val t = Time(height = 120).with(f).copy(height = 120); val d = Studio.painter.strip(f, 120); val m = Studio.painter.strip(f, 0)
                File(out, "l-$f.png").outputStream().use { d.compress(Bitmap.CompressFormat.PNG, 100, it) }; File(out, "s-$f.png").outputStream().use { m.compress(Bitmap.CompressFormat.PNG, 100, it) }
                Log.i(Watch.TAG, "letra $f natural ${t.width} propia ${"%.2f".format(Studio.painter.shapeOf(f))}")
            }
            File(out, "s-cielo.png").outputStream().use { o -> Bitmap.createBitmap(18 * 60, 60, Bitmap.Config.ARGB_8888).also { b -> val c = android.graphics.Canvas(b); for (i in 0 until 18) c.drawBitmap(SkyArt.draw(i, 50, WHITE), i * 60f, 5f, null) }.compress(Bitmap.CompressFormat.PNG, 100, o) }
        }; Log.i(Watch.TAG, "EXPORTADAS") }; return }
        if (intent.getBooleanExtra("dibujos", false)) {
            Studio.scope.launch {
                val patterns = Pattern.entries.map { Face("p-$it", it.label, Background(Fill.Pattern, pattern = it, color = 0xFF101426.toInt(), color2 = 0xFF17A3C2.toInt(), color3 = 0xFFFF8E6E.toInt(), depth = true)) }
                val dials = Dial.entries.map { Face("d-$it", it.label, Background(marks = true, dial = it), time = Time(show = false), hands = Hands(true, HandStyle.entries[it.ordinal % HandStyle.entries.size], color2 = 0xFF6FF3FF.toInt())) }
                val inks = Ink.entries.map { Face("i-$it", it.label, Background(), Time(ink = it, font = Font.Bubble, small = .6f, level = it.ordinal % 3, opacity = .8f)) }
                val corners = listOf(false, true).map { bare -> Face("c-$bare", "Corners", Background(color = 0xFF1B2140.toInt()), Time(195, 225, 90),
                    battery = Stat(85, 105, look = Look.Corner, bare = bare), steps = Stat(305, 345, look = Look.Corner, bare = bare, iconColor = 0xFF30D158.toInt()), kcal = Stat(305, 105, look = Look.Corner, bare = bare, iconColor = 0xFFFF9F0A.toInt()), more = mapOf(Part.Goal to Stat(85, 345, look = Look.Corner, bare = bare))) }
                val hollow = Face("c-hollow", "Hollow", Background(color = 0xFF1B2140.toInt()), Time(195, 225, 90), Day(false), battery = Stat(85, 150, look = Look.Corner, bare = true, size = 40), steps = Stat(0, 0, false), kcal = Stat(0, 0, false), more = mapOf(Part.Date to Stat(170, 170, size = 14, look = Look.None)))
                for (f in listOf(hollow) + corners + starters() + patterns + dials + inks) withContext(Studio.drawing) {
                    val d = Studio.painter.draw(f)
                    File(out, "${f.id}.png").outputStream().use { o -> d.paint(if (intent.getBooleanExtra("largos", false)) Studio.longest else Sample()).compress(Bitmap.CompressFormat.PNG, 100, o) }
                    Log.i(Watch.TAG, "dibujada ${f.id} ${f.name}: tapado ${(d.hidden * 100).toInt()} %, ${d.problem()}")
                }
                Log.i(Watch.TAG, "EXPORTADAS")
            }
            return
        }
        Studio.scope.launch {
            for (f in Studio.faces.toList() + if (intent.getBooleanExtra("extremas", false)) extremes() else emptyList()) try {
                val t = System.currentTimeMillis()
                val b = Studio.file(f)
                File(out, "${f.id}.bin").writeBytes(b)
                Log.i(Watch.TAG, "exportada ${f.id} ${f.name}: ${b.size} bytes en ${System.currentTimeMillis() - t} ms")
            } catch (e: Throwable) { Log.e(Watch.TAG, "exportar ${f.id} ${f.name}", e) }
            Log.i(Watch.TAG, "EXPORTADAS")
        }
    }

    /** Changes each setting by the way the screens do, sees that the watch keeps it, and leaves everything as it was. */
    private suspend fun withWatch() {
        fun say(t: String) { Log.i(Watch.TAG, "PRUEBA $t") }
        val alarms = Setup.alarms; val contacts = Setup.contacts; val stand = Setup.stand; val place = Sky.place
        if (Live.tie != Tie.On || alarms == null) return say("sin conexión")
        try {
            val more = alarms.take(Alarm.MOST - 1) + Alarm(3, 33, 5, "Prueba", false)
            Setup.alarms(more); delay(5000)
            Setup.learn(emptyList()); Live.refresh(); delay(15000)
            say("alarmas: el reloj ${if (Setup.alarms == more) "las guardó igual" else "devolvió ${Setup.alarms}"}")
            Setup.contacts(contacts + Contact("Prueba", "5550100")); delay(5000)
            Setup.stand(!stand); delay(5000)
            if (place == null) { Sky.search("Ciudad de México")?.firstOrNull()?.let { Sky.choose(it) }; delay(8000); say("tiempo: ${Sky.weather?.now} ${Sky.weather?.says}") }
        } finally {
            Setup.alarms(alarms); Setup.contacts(contacts); Setup.stand(stand); if (place == null) Sky.choose(null)
            delay(8000); say("rechazado: ${Live.refused}"); say("FIN")
        }
    }

    private fun example() {
        val now = System.currentTimeMillis() / 60_000 * 60
        val today = java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toEpochSecond()
        val minutes = (0 until 6 * 1440 step 5).map { m ->
            val at = now - m * 60L; val h = ((at - today).mod(86400L) / 3600).toInt()
            Minute(at, if (h in 7..21 && (at / 300 * 7919) % 10 > 5) 30 + (at / 300 % 90).toInt() else 0, if (h in 13..14) 0 else 62 + (at / 300 * 31 % 17).toInt() + if (h in 17..18) 45 else 0, if (m % 240 == 0) 96 + (m / 240) % 3 else 0)
        }
        var at = today - 3000
        val night = listOf(40 to 6, 55 to 7, 80 to 6, 35 to 7, 90 to 6, 20 to 7, 75 to 6).map { (n, t) -> Sleep(at, n, t).also { at = it.end } }
        Health.keep(Totals(5230, 214, 3710), minutes, night, listOf(Workout(today - 80_000, today - 78_000, 1, 1980, 5120, 342, 6010, 148, 171), Workout(today - 170_000, today - 166_500, 140, 3500, 0, 210, 0, 112, 139),
            Workout(today - 260_000, today - 257_000, 3, 3000, 14200, 295, 0, 0, 0), Workout(today - 350_000, today - 348_000, 2, 2000, 2300, 98, 2900, 96, 110)))
    }

    /** Every font, everything hidden, everything as big or as small as it goes, and all of it pushed into the corners. */
    private fun extremes(): List<Face> {
        val all = Font.entries.mapIndexed { i, font -> Face("x-letra-$font", "Letra ${font.label}", Background(Fill.Gradient, color = 0xFF7A1040.toInt()),
            (Time(stacked = i % 2 == 1).with(font)).copy(ink = Ink.entries[i % 3], color = 0xFFFFD60A.toInt(), color2 = 0xFF30D158.toInt()), font = font, battery = Stat(60, 390, look = Look.entries[i % 4], beside = i % 2 == 0, font = font), steps = Stat(195, 390, font = font), kcal = Stat(320, 390, size = 34, font = font)) }
        val long = timeFonts.mapIndexed { i, font -> Face("x-larga-$font", "Larga", Background(), Time(y = 215, stacked = i % 2 == 1).with(font).let { if (i % 3 == 0) it.wider(200) else it.longer(330) }) }
        fun corner(x: Int, y: Int, size: Int) = Face("x-esquina-$x-$y", "Esquina con un nombre larguísimo ñandú", Background(Fill.Photo, "no-existe.jpg"),
            Time(x, y, if (size > 20) 210 else 40, if (size > 20) 1f else .25f, .2f, 30), Day(true, x, y, size, disc = true),
            Stat(x, y, size = size, look = Look.Ring, disc = true), Stat(x, y, size = size, beside = true), Stat(x, y, size = size, look = Look.None))
        val filters = Filter.entries.map { Face("x-filtro-$it", "Filtro", Background(Fill.Photo, "asset:3.jpg", filter = it, tint = 0xFFFF9F0A.toInt()), Time(ink = Ink.Mixed)) }
        val split = listOf(.3f, .5f, .52f, 0f).mapIndexed { i, k -> Face("x-partida-$i", "Partida", Background(Fill.Split, split = k, over = if (i == 2) 0xFF7A1040.toInt() else BLACK, under = if (i == 2) SAND else WHITE), Time(y = 215, stacked = i < 2).with(listOf(Font.Soft, Font.Block, Font.Digital, Font.Bubble)[i])) }
        val deep = Pattern.entries.map { Face("x-dibujo-$it", it.label, Background(Fill.Pattern, pattern = it, depth = true, marks = true, dial = Dial.entries[it.ordinal % Dial.entries.size]), Time(ink = Ink.entries[it.ordinal % Ink.entries.size], font = timeFonts[it.ordinal % timeFonts.size], small = .35f + .05f * it.ordinal, level = it.ordinal % 3, shift = 150 - 25 * it.ordinal, stacked = it.ordinal % 2 == 0, opacity = .5f)) }
        val hidden = Face("x-oculta", "Solo la hora", day = Day(show = false), battery = Stat(0, 0, false), steps = Stat(390, 450, false), kcal = Stat(195, 450, false))
        // Everything at once, in each font; every kind of hand with it; and each thing alone in the corners.
        val full = Font.entries.mapIndexed { i, font -> stats.foldIndexed(Face("x-todo-$font", "Todo", Background(marks = true, dial = Dial.entries[i % Dial.entries.size]), font = font,
            hands = Hands(i % 2 == 0, HandStyle.entries[i % HandStyle.entries.size], seconds = i % 4 == 0, length = .5f + i * .04f, width = .4f + i * .1f))) { n, f, p ->
            f.with(p, f.stat(p).copy(show = true, font = font, x = 60 + n % 3 * 130, y = 60 + n / 3 * 110, size = 12 + (i * 7 + n * 5) % 37, look = Look.entries[(i + n) % 4], beside = (i + n) % 3 == 0, percent = (i + n) % 2 == 0, disc = n == i % 11)) } }
        val edges = stats.flatMap { p -> listOf(0 to 0, FACE_W to FACE_H).map { (x, y) -> Face("x-borde-$p-$x", "Borde", Background(Fill.Split), battery = Stat(0, 0, false), steps = Stat(0, 0, false), kcal = Stat(0, 0, false)).let { f -> f.with(p, f.stat(p).copy(show = true, x = x, y = y, size = 48)) } } }
        return all + long + split + filters + deep + hidden + full + edges + corner(0, 0, 48) + corner(FACE_W, FACE_H, 48) + corner(0, FACE_H, 12) + corner(FACE_W, 0, 12)
    }
}
