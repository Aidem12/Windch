package io.github.aidem12.caratulas

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import kotlinx.coroutines.withContext
import java.io.File

/** Test builds only: makes the green screen and sends it, with no hands on the phone. */
internal object Motion {
    /** What the watch has been seen to take. */
    private const val MOST = 470_000

    /** The user's own green screen, as it is in the app. */
    private fun drawn() = Studio.painter.draw(Studio.faces.firstOrNull { it.id == "pip" } ?: starters().first { it.id == "pip" })

    private suspend fun file(context: Context, d: Painter.Drawn) = withContext(Studio.drawing) { FaceFile(context.assets.open("plantilla.bin").use { it.readBytes() }).build(d.art(d.paint()), MOST) }

    /** The file and what the watch should show, to look at them on a computer. Nothing is sent. */
    suspend fun export(context: Context, out: File) {
        try {
            val d = withContext(Studio.drawing) { drawn() }
            for ((name, s) in listOf("dia" to Sample(), "noche" to Sample(time = "2147"), "madrugada" to Sample(time = "0530"), "tarde" to Sample(time = "1405"))) File(out, "anima-$name.png").outputStream().use { d.paint(s).compress(Bitmap.CompressFormat.PNG, 100, it) }
            for (s in 0..15) File(out, "anima-%02d.png".format(s)).outputStream().use { d.paint(Sample(second = 4 + (s + 1) / 2, counted = 4 + s / 2)).compress(Bitmap.CompressFormat.PNG, 100, it) }
            val b = file(context, d); File(out, "anima.bin").writeBytes(b)
            Log.i(Watch.TAG, "anima: ${b.size} bytes, ${d.elements.size} elementos")
        } catch (e: Exception) { Log.i(Watch.TAG, "anima: $e") }
        Log.i(Watch.TAG, "EXPORTADAS")
    }

    /** With `ready`, the file that a computer left in the folder of the app. */
    suspend fun send(context: Context, ready: File? = null) {
        val app = context.applicationContext
        val result = try { val b = ready?.readBytes() ?: file(app, withContext(Studio.drawing) { drawn() }); Live.alone { Watch.put(app, Watch.find(app) ?: error("sin reloj"), b) } } catch (e: Exception) { e }
        Watch.clear()
        Log.i(Watch.TAG, "PRUEBA anima: $result"); Log.i(Watch.TAG, "PRUEBA FIN")
    }
}
