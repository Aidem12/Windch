package io.github.aidem12.caratulas

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar
import java.util.UUID
import kotlin.math.max

class CaratulasApp : Application() {
    override fun onCreate() { super.onCreate(); Language.open(this); Health.open(this); NoticeRules.open(this); Setup.open(this); Guard.open(this); Sky.open(this); Music.open(this); Live.open(this); Studio.open(this) }
}

/** The faces on the phone and how they are drawn. */
object Studio {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    /** The painter keeps pieces between drawings, so it works on one thing at a time. */
    val drawing = Dispatchers.Default.limitedParallelism(1)

    private lateinit var context: Context
    private lateinit var file: File
    private lateinit var folder: File
    val faces = mutableStateListOf<Face>()
    val pictures = mutableStateMapOf<String, ImageBitmap>()
    val painter = Painter(::photo)
    private var saving: Job? = null

    fun open(app: Context) {
        context = app
        file = File(app.filesDir, "caratulas.json")
        folder = File(app.filesDir, "fotos").apply { mkdirs() }
        val kept = if (!file.exists()) null else try { facesFrom(file.readText()) } catch (e: Exception) {
            // Never lose what was there: the unreadable file is set aside and the app starts with its own designs.
            Log.e(Watch.TAG, "caratulas.json", e)
            file.renameTo(File(app.filesDir, "caratulas-ilegible-${System.currentTimeMillis()}.json"))
            null
        }
        // Designs that came with a later version are added once; if they are deleted they don't come back.
        val known = File(app.filesDir, "disenos.txt")
        val seen = if (known.exists()) known.readText().split(" ") else if (kept == null) emptyList() else listOf("a", "b", "c", "d", "e", "f")
        // From the first version with icons in many colors: they take the color of the rest, once.
        // And the Pip-Boy changes what its RADAWAY shows, once too.
        faces += kept?.map { f -> (if (ONE_COLOR in seen) f else f.quiet()).let { if (RADAWAY in seen) it else it.cured() } } ?: starters()
        val new = starters().filter { s -> s.id !in seen && faces.none { it.id == s.id } }
        faces += new
        if (kept == null || new.isNotEmpty() || ONE_COLOR !in seen || RADAWAY !in seen) save()
        known.writeText(starters().joinToString(" ") { it.id } + " $ONE_COLOR $RADAWAY")
        photos += folder.listFiles { f -> f.name.endsWith(".jpg") }.orEmpty().sortedByDescending { it.lastModified() }.map { it.name }
        for (f in faces) redraw(f)
    }

    private fun redraw(f: Face) = scope.launch { pictures[f.id] = withContext(drawing) { painter.draw(f).paint().asImageBitmap() } }

    /** After a change of language: the names of the app's own faces, and the days and months drawn on all of them. */
    fun translated(before: List<Face>) {
        val now = faces.toList().renamed(before)
        for ((i, f) in now.withIndex()) if (faces[i] != f) faces[i] = f
        save()
        scope.launch { withContext(drawing) { painter.forget() }; for (f in now) redraw(f) }
    }

    /** Adds the face or puts it in place of the one with its id. */
    fun put(f: Face) {
        val i = faces.indexOfFirst { it.id == f.id }
        if (i >= 0) { if (faces[i] == f) return; faces[i] = f } else faces.add(0, f)
        redraw(f)
        save()
    }

    private const val ONE_COLOR = "un-color"
    private const val RADAWAY = "radaway"

    fun remove(id: String) {
        val mine = faces.firstOrNull { it.id == id }?.background?.photo
        faces.removeAll { it.id == id }
        pictures.remove(id)
        save()
        // Its photo goes with it if no other face uses it, and so do the shapes that nobody uses.
        val used = faces.flatMap { listOf(it.background.photo, it.background.front) }.toSet()
        folder.listFiles()?.filter { it.name !in used && (it.name == mine || it.name.endsWith(".png")) }?.forEach { it.delete() }
        if (mine !in used) photos.remove(mine)
    }

    /** The app's own faces that were deleted here. */
    fun gone(): List<Face> = starters().filter { s -> faces.none { it.id == s.id } }

    /** Puts deleted ones back as they came, the first one on top. */
    fun restore(back: List<Face>) { for (f in back.reversed()) if (faces.none { it.id == f.id }) put(f) }

    fun newId(): String = UUID.randomUUID().toString()

    private fun save() {
        val before = saving
        saving = scope.launch {
            before?.join()
            val text = facesToJson(faces)
            withContext(Dispatchers.IO) {
                val part = File(file.path + ".nuevo")
                part.writeText(text)
                if (!part.renameTo(file)) Log.e(Watch.TAG, "no se pudo guardar")
            }
        }
    }

    // ---- photos ----

    /** The ones the person brought, the last one first. */
    val photos = mutableStateListOf<String>()

    /** The faces that have a photo behind. */
    fun using(photo: String) = faces.filter { it.background.photo == photo }

    /** Takes a photo out of the app; the gallery keeps its own. The faces that had it are left with their plain color. */
    fun drop(photo: String) {
        if (photo !in photos) return
        for (f in using(photo)) put(f.without(photo))
        photos.remove(photo)
        synchronized(open) { open.remove(photo) }
        File(folder, photo).delete()
    }

    val ownPhotos = listOf("asset:3.jpg", "asset:7.jpg", "asset:6.jpg", "asset:4.jpg")
    private val open = object : LinkedHashMap<String, Bitmap?>(4, .75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, Bitmap?>) = size > 5
    }

    private fun source(name: String) =
        if (name.startsWith("asset:")) ImageDecoder.createSource(context.assets, "fotos/" + name.removePrefix("asset:")) else ImageDecoder.createSource(File(folder, name))

    /** `longest` keeps big photos from filling the memory: the watch has only 390 × 450 points. */
    private fun decode(source: ImageDecoder.Source, longest: Int): Bitmap = ImageDecoder.decodeBitmap(source) { d, info, _ ->
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val k = longest / max(info.size.width, info.size.height).toFloat()
        if (k < 1f) d.setTargetSize(max(1, (info.size.width * k).toInt()), max(1, (info.size.height * k).toInt()))
    }

    private fun photo(name: String): Bitmap? = synchronized(open) {
        if (name.isEmpty()) null
        else open.getOrPut(name) { try { decode(source(name), 2000) } catch (e: Exception) { Log.w(Watch.TAG, "foto $name", e); null } }
    }

    suspend fun thumbnail(name: String): ImageBitmap? = withContext(Dispatchers.IO) { runCatching { decode(source(name), 260).asImageBitmap() }.getOrNull() }

    /** Copies a photo chosen in the gallery into the app, already turned the right way and at a sensible size. */
    suspend fun import(uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val picture = decode(ImageDecoder.createSource(context.contentResolver, uri), 2000)
            val name = "${UUID.randomUUID()}.jpg"
            File(folder, name).outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 93, it) }
            withContext(Dispatchers.Main) { photos.add(0, name) }
            name
        } catch (e: Exception) { Log.w(Watch.TAG, "importar foto", e); null }
    }

    /** Keeps the shape of what is in front in a photo. */
    suspend fun keep(shape: Bitmap): String = withContext(Dispatchers.IO) { "${UUID.randomUUID()}.png".also { n -> File(folder, n).outputStream().use { shape.compress(Bitmap.CompressFormat.PNG, 100, it) } } }

    // ---- for the watch ----

    private val maker by lazy { FaceFile(context.assets.open("plantilla.bin").use { it.readBytes() }) { Log.i(Watch.TAG, it) } }

    suspend fun file(f: Face, format: Format = Format.Choice2i): ByteArray = withContext(drawing) {
        val drawn = painter.draw(f)
        val art = drawn.art(drawn.paint(Sample()))
        if (format == Format.X5i) maker.buildX5i(art) else maker.build(art)
    }

    /** What the watch would show at this moment (the numbers are made up). */
    fun now(): Sample {
        val c = Calendar.getInstance()
        return Sample("%02d%02d".format(c[Calendar.HOUR_OF_DAY], c[Calendar.MINUTE]), (c[Calendar.DAY_OF_WEEK] + 5) % 7, second = c[Calendar.SECOND], date = c[Calendar.DAY_OF_MONTH], month = c[Calendar.MONTH] + 1, degrees = Sky.weather?.now ?: 21,
            counted = (c[Calendar.SECOND] + if (c[Calendar.MILLISECOND] < 500) 59 else 60) % 60)
    }

    /** The longest values there can be, to see that nothing runs into anything else. */
    val longest = Sample("2058", 2, 100, 23456, 1284, 50, 28, 10, 188, 100, 100, 1234, -18, 7)
}
