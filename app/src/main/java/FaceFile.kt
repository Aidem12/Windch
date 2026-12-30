package io.github.aidem12.caratulas

import java.io.ByteArrayOutputStream
import java.util.IdentityHashMap
import java.util.zip.InflaterInputStream

const val FACE_W = 390
const val FACE_H = 450

/** Straight (not premultiplied) ARGB pixels. */
class Pixels(val w: Int, val h: Int, val argb: IntArray)

/** What a number, a choice of pictures or a hand shows: the watch's own code for each thing it knows. */
object Source {
    const val HOURS = 0x1108; const val HOUR_ONES = 0x1109; const val HOUR_TENS = 0x110a
    const val MINUTES = 0x1110; const val MINUTE_ONES = 0x1111; const val MINUTE_TENS = 0x1112
    const val SECONDS = 0x1118; const val SECOND_ONES = 0x1119
    /** The seconds that the watch counts by itself since the screen came up. They change at another moment than those of the clock. */
    const val COUNTED = 0x1138
    const val MONTH = 0x1210; const val DATE = 0x1218; const val WEEKDAY = 0x1220
    const val HALF = 0x1310
    const val STEPS = 0x2108; /* Of the goal, from 0 to 100. */ const val GOAL = 0x2110; const val METERS = 0x2118; const val PULSE = 0x2208; const val KCAL = 0x2308; /* Of the goal, too. */ const val BURN = 0x2310; const val OXYGEN = 0x2508; const val STRESS = 0x2608
    const val DEGREES = 0x3120; const val SKY = 0x3130
    const val BATTERY = 0x4108
}

/** Which way a number grows from its position. */
enum class Align(val code: Int) { Right(0x10), Left(0x11), Center(0x12) }

/** One thing on the face, with its pictures. The first ones of a face go under the others. */
sealed class Element<I>(val x: Int, val y: Int) {
    abstract fun <O> with(make: (I) -> O): Element<O>

    /** A picture that never changes; `whole` for the background, which fills the screen. */
    class Still<I>(x: Int, y: Int, val picture: I, val whole: Boolean = false) : Element<I>(x, y) {
        override fun <O> with(make: (I) -> O) = Still(x, y, make(picture), whole)
    }

    /**
     * A number: ten digits, then the minus or what is shown when there is no value, then (for the distance) the point.
     * `after` follows the number. `point` is how much closer the point is to the digit before it.
     */
    class Number<I>(x: Int, y: Int, val source: Int, val places: Int, val align: Align, val zeros: Boolean, val digits: List<I>, val after: I? = null, val point: Int = 0) : Element<I>(x, y) {
        override fun <O> with(make: (I) -> O) = Number(x, y, source, places, align, zeros, digits.map(make), after?.let(make), point)
    }

    /** One picture of several. `steps`: from which value each one is shown; without them, the value is the picture's place, and it goes around if there are fewer. */
    class Choice<I>(x: Int, y: Int, val source: Int, val pictures: List<I>, val steps: List<Int>? = null) : Element<I>(x, y) {
        override fun <O> with(make: (I) -> O) = Choice(x, y, source, pictures.map(make), steps)
    }

    /** A hand pointing up, of HAND_W × HAND_H, that turns around (HAND_X, HAND_Y): `turn` tenths of a degree in `count` steps. */
    class Hand<I>(x: Int, y: Int, val source: Int, val count: Int, val turn: Int, val picture: I) : Element<I>(x, y) {
        override fun <O> with(make: (I) -> O) = Hand(x, y, source, count, turn, make(picture))
    }

    /** Pictures that the watch shows one after the other by itself, each for `millis`: `times` in all, or without end with 0. */
    class Moving<I>(x: Int, y: Int, val pictures: List<I>, val millis: Int, val times: Int = 0) : Element<I>(x, y) {
        override fun <O> with(make: (I) -> O) = Moving(x, y, pictures.map(make), millis, times)
    }
}

const val HAND_W = 40
const val HAND_H = 390
const val HAND_X = 20
const val HAND_Y = 195

/** The kinds of file: what the name of a face's version starts with, and the most a file has been seen to take without hands. */
enum class Format(val series: String, val limit: Int) {
    Choice2i("qxzhzn.2.0.", 330_000), X5i("qxzhzn.4.0.", 504_900);
    companion object { fun of(watch: String) = if (watch.contains("X5i", true)) X5i else Choice2i }
}

/** Everything a watch face file needs, already drawn. The preview is what the watch shows in its own list of faces. */
class FaceArt(val name: String, val preview: Pixels, val elements: List<Element<Pixels>>)

/**
 * Puts a face together the way the watch's own ones are: a header, a table for each kind of thing (single pictures, sets
 * of pictures, definitions of what changes), the elements in order, and then everything they point to.
 * `template` holds the start of the header of a face the watch accepts, and the shape of the preview's corners.
 */
class FaceFile(template: ByteArray, private val report: (String) -> Unit = {}) {
    private val start = template.copyOf(TABLES)
    private val corners = InflaterInputStream(template.inputStream(CORNERS, template.size - CORNERS)).readBytes().also { check(it.size == FACE_W * FACE_H) }

    /** Tries the best quality first and gives some up while the file is over `limit`. The hands can't be made smaller: they go on top of it. */
    fun build(art: FaceArt, limit: Int = LIMIT + art.elements.count { it is Element.Hand } * (HAND_W * HAND_H * 3 + 20)): ByteArray {
        val packed = IdentityHashMap<Pixels, ByteArray>()
        var best: ByteArray? = null
        for (quality in Quality.entries) {
            val file = assemble(art, packed, quality)
            report("$quality: ${file.size} bytes")
            if (file.size <= limit) return file
            best = file
        }
        error(tr("La carátula ocupa ${best!!.size / 1024} KB y el máximo es ${limit / 1024} KB. Prueba con un fondo más sencillo.", "The face is ${best!!.size / 1024} KB and the limit is ${limit / 1024} KB. Try a simpler background."))
    }

    private fun assemble(art: FaceArt, packed: IdentityHashMap<Pixels, ByteArray>, quality: Quality): ByteArray {
        val single = ArrayList<ByteArray>(); val sets = ArrayList<ByteArray>(); val moves = ArrayList<ByteArray>(); val rules = ArrayList<ByteArray>()
        // The first single picture is number 1, as in the watch's own faces.
        fun single(data: ByteArray) = (SINGLE or 1) + single.also { it += data }.lastIndex
        fun still(p: Pixels) = single(section(1, p.w, p.h, listOf(packed.getOrPut(p) { small(p) })))
        fun set(list: List<Pixels>): Int {
            check(list.size in 2..255 && list.all { it.w == list[0].w && it.h == list[0].h }) { tr("imágenes de distinto tamaño", "images of different sizes") }
            return SET + sets.also { it += section(list.size, list[0].w, list[0].h, list.map { p -> packed.getOrPut(p) { small(p) } }) }.lastIndex
        }
        fun rule(kind: Int, vararg words: Int) = RULE + rules.also { it += Bytes().le32(kind).apply { words.forEach(::le32) }.done() }.lastIndex

        val ids = art.elements.map { e -> when (e) {
            is Element.Still -> if (e.whole) single(section(1, FACE_W, FACE_H, listOf(photo(e.picture, quality.background, null)))) else still(e.picture)
            is Element.Number -> {
                val images = set(e.digits); val after = e.after?.let(::still) ?: 0
                val kind = e.align.code or (if (e.point != 0) 8 else 0) or (if (e.zeros) 4 else 0)
                rule(kind shl 24 or (e.places shl 16) or e.source, ANY, images, e.point and 255, after)
            }
            is Element.Choice -> {
                val images = set(e.pictures)
                if (e.steps == null) rule(0x20000000 or e.source, if (e.source == Source.HALF) 2 else ANY, images, 0)
                else { check(e.steps.size == e.pictures.size); rule(0x20000000 or e.source, if (e.source == Source.SKY || e.source == Source.MONTH) 0 else ANY, images, 0x200, *e.steps.toIntArray()) }
            }
            is Element.Hand -> rule(0x30000000 or e.source, ANY, single(hand(e.picture)), 0, e.count shl 8, HAND_Y shl 16 or HAND_X, e.turn shl 16, 0)
            is Element.Moving -> {
                check(e.millis in 1..0xffff && e.times in 0..0xffff)
                MOVE + moves.also { it += Bytes().le32(set(e.pictures)).le32(e.millis shl 16 or e.pictures.size).le32(e.times).done() }.lastIndex
            }
        } }

        val count = ids.size
        val headSize = TABLES + 16 * (count + single.size + sets.size + moves.size + rules.size + count)
        val body = ByteArrayOutputStream()
        body.write(section(1, FACE_W, FACE_H, listOf(photo(art.preview, quality.preview, corners))))
        val head = Bytes().put(start.copyOf(KINDS))
        val name = clipUtf8(art.name, 31)
        // Where the table of each kind starts and how many things it has; the kinds this app doesn't use are empty.
        var at = TABLES
        for (kind in 0..9) {
            val n = when (kind) { 0 -> count; 2 -> single.size; 3 -> sets.size; 4 -> moves.size; 7 -> rules.size; else -> 0 }
            head.le32(n).le32(at); at += 16 * n
        }
        for (i in 0 until count) head.le32(i).le32(0).le32(at + 16 * i).le32(16)
        fun table(first: Int, list: List<ByteArray>) = list.forEachIndexed { i, d -> head.le32(first + i).le32(0).le32(headSize + body.size()).le32(d.size); body.write(d) }
        table(SINGLE or 1, single); table(SET, sets); table(MOVE, moves); table(RULE, rules)
        art.elements.forEachIndexed { i, e ->
            check(e.x in 0 until FACE_W && e.y in 0 until FACE_H) { tr("elemento fuera de la pantalla", "element outside the screen") }
            head.le32(ids[i]).le32(e.y shl 16 or e.x).le32(0).le32(0)
        }
        val h = head.done()
        check(h.size == headSize)
        h.fill(0, 0x68, 0x88); name.copyInto(h, 0x68)
        putLe32(h, 0x20, headSize); putLe32(h, 0xac, headSize)
        return h + body.toByteArray()
    }

    /**
     * The same for the X5i, as its own faces are: big pictures with 256 colors, small ones as JPEG, a smaller preview
     * and the background in six pieces that a group puts together.
     */
    fun buildX5i(art: FaceArt): ByteArray {
        if (art.elements.any { it is Element.Moving }) error(tr("Las animaciones todavía no funcionan en el X5i. Prueba con otra carátula.", "Animations are not supported on the X5i yet. Try another face."))
        var size = 0
        for (quality in listOf(92, 80, 65, 45)) {
            val file = assembleX5i(art, quality)
            report("X5i $quality: ${file.size} bytes")
            if (file.size <= Format.X5i.limit) return file
            size = file.size
        }
        error(tr("La carátula ocupa ${size / 1024} KB y el límite son ${Format.X5i.limit / 1024} KB. Prueba con una más sencilla.", "The face is ${size / 1024} KB and the limit is ${Format.X5i.limit / 1024} KB. Try a simpler one."))
    }

    private fun assembleX5i(art: FaceArt, quality: Int): ByteArray {
        val single = ArrayList<ByteArray>(); val sets = ArrayList<ByteArray>(); val rules = ArrayList<ByteArray>(); val groups = ArrayList<ByteArray>()
        val packed = IdentityHashMap<Pixels, ByteArray>(); val made = HashMap<List<Int>, ByteArray>()
        fun one(w: Int, h: Int, data: ByteArray) = Bytes().le32(0x28).le32(h shl 16 or w).le32(data.size).put(data).done()
        fun small(p: Pixels) = packed.getOrPut(p) { Ajpg.encode(p, quality) }
        fun fine(p: Pixels) = packed.getOrPut(p) { Ajpg.encode(p, quality, true) }
        fun single(data: ByteArray) = SINGLE + single.also { it += data }.lastIndex
        fun set(list: List<Pixels>): Int {
            check(list.size in 2..255 && list.all { it.w == list[0].w && it.h == list[0].h }) { tr("imágenes de distinto tamaño", "images of different sizes") }
            val images = list.map(::small)
            // The four digits of the time often share their pictures: they go in the file only once.
            val data = made.getOrPut(images.map { System.identityHashCode(it) }) {
                Bytes().le32(0x020028 or (images.size shl 8)).le32(list[0].h shl 16 or list[0].w).le32(images.sumOf { it.size } + 4 * images.size)
                    .apply { images.forEach { le32(it.size) }; images.forEach { put(it) } }.done()
            }
            return SET + sets.also { it += data }.lastIndex
        }
        fun rule(vararg words: Int) = RULE + rules.also { it += Bytes().apply { words.forEach(::le32) }.done() }.lastIndex
        fun size(p: Pixels) = p.h shl 16 or p.w

        // What each element is, and its size: the numbers go without it.
        val ids = art.elements.map { e -> when (e) {
            is Element.Still -> if (e.whole) {
                val group = Bytes().put(ByteArray(0x28).also { "fondo1".toByteArray().copyInto(it) }).le32(TILES.size).put(ByteArray(16))
                for (t in TILES) {
                    val piece = Pixels(t[2], t[3], IntArray(t[2] * t[3]) { e.picture.argb[(t[1] + it / t[2]) * FACE_W + t[0] + it % t[2]] or 0xFF000000.toInt() })
                    group.le32(t[1] shl 16 or t[0]).le32(size(piece)).le32(0).le32(0).le32(single(one(piece.w, piece.h, Indexed.encode(piece)))).le32(0).le32(0)
                }
                GROUP + groups.also { it += group.done() }.lastIndex to size(e.picture)
            } else single(one(e.picture.w, e.picture.h, small(e.picture))) to size(e.picture)
            is Element.Number -> {
                val images = set(e.digits); val after = e.after?.let { single(one(it.w, it.h, small(it))) } ?: 0
                val kind = e.align.code or (if (e.point != 0) 8 else 0) or (if (e.zeros) 4 else 0)
                rule(kind shl 24 or (e.places shl 16) or e.source, ANY, images, e.point and 255, after) to 0
            }
            is Element.Choice -> {
                val images = set(e.pictures)
                if (e.steps == null) rule(0x20000000 or e.source, if (e.source == Source.HALF) 2 else 0, images, 0) to size(e.pictures[0])
                else { check(e.steps.size == e.pictures.size); rule(0x20000000 or e.source, 0, images, 0x200, *e.steps.toIntArray()) to size(e.pictures[0]) }
            }
            // The same words as on the 2i, but the picture is a small one, with finer edges.
            is Element.Hand -> rule(0x30000000 or e.source, ANY, single(one(e.picture.w, e.picture.h, fine(e.picture))), 0, e.count shl 8, HAND_Y shl 16 or HAND_X, e.turn shl 16, 0) to size(e.picture)
            is Element.Moving -> error(tr("no en el X5i", "not on the X5i"))
        } }

        val count = ids.size
        val headSize = TABLES + 16 * (count + single.size + sets.size + rules.size + groups.size + count)
        val body = ByteArrayOutputStream()
        val preview = shrunk(art.preview)
        body.write(one(preview.w, preview.h, Indexed.encode(preview)))
        val head = Bytes().put(start.copyOf(KINDS))
        var at = TABLES
        for (kind in 0..9) {
            val n = when (kind) { 0 -> count; 2 -> single.size; 3 -> sets.size; 7 -> rules.size; 9 -> groups.size; else -> 0 }
            head.le32(n).le32(at); at += 16 * n
        }
        for (i in 0 until count) head.le32(i).le32(0).le32(at + 16 * i).le32(16)
        val written = IdentityHashMap<ByteArray, Int>()
        fun table(first: Int, list: List<ByteArray>) = list.forEachIndexed { i, d ->
            val from = written.getOrPut(d) { (headSize + body.size()).also { body.write(d) } }
            head.le32(first + i).le32(0).le32(from).le32(d.size)
        }
        table(SINGLE, single); table(SET, sets); table(RULE, rules); table(GROUP, groups)
        art.elements.forEachIndexed { i, e ->
            check(e.x in 0 until FACE_W && e.y in 0 until FACE_H) { tr("elemento fuera de la pantalla", "element outside the screen") }
            head.le32(ids[i].first).le32(e.y shl 16 or e.x).le32(0).le32(ids[i].second)
        }
        val h = head.done()
        check(h.size == headSize)
        h.fill(0, 0x68, 0x88); clipUtf8(art.name, 31).copyInto(h, 0x68)
        putLe32(h, 0x20, headSize); putLe32(h, 0xac, headSize)
        return h + body.toByteArray()
    }

    /** The preview as small as the X5i has it: each point is the mean of the ones it covers, and its corners let the list show through. */
    private fun shrunk(p: Pixels): Pixels = Pixels(PREVIEW_W, PREVIEW_H, IntArray(PREVIEW_W * PREVIEW_H) { i ->
        val x = i % PREVIEW_W; val y = i / PREVIEW_W
        var n = 0; var a = 0; var r = 0; var g = 0; var b = 0
        for (v in y * p.h / PREVIEW_H until maxOf(y * p.h / PREVIEW_H + 1, (y + 1) * p.h / PREVIEW_H)) for (u in x * p.w / PREVIEW_W until maxOf(x * p.w / PREVIEW_W + 1, (x + 1) * p.w / PREVIEW_W)) {
            val c = p.argb[v * p.w + u]; n++; a += corners[v * p.w + u].toInt() and 255; r += c shr 16 and 255; g += c shr 8 and 255; b += c and 255
        }
        (a / n shl 24) or (r / n shl 16) or (g / n shl 8) or (b / n)
    })

    /** One picture, or a set of them with the size of each. */
    private fun section(n: Int, w: Int, h: Int, list: List<ByteArray>): ByteArray {
        val out = Bytes().le32(if (n == 1) 0x0c28 else 0x0c0028 or (n shl 8)).le32(h shl 16 or w).le32(list.sumOf { it.size })
        if (n > 1) for (b in list) out.le32(b.size)
        for (b in list) out.put(b)
        return out.done()
    }

    /** A hand is not compressed: the watch turns it as it is. */
    private fun hand(p: Pixels): ByteArray {
        check(p.w == HAND_W && p.h == HAND_H)
        return Bytes().le32(4).le32(HAND_H shl 16 or HAND_W).le32(HAND_W * HAND_H * 3 + 8).le32(1).le32(0).put(points(p)).done()
    }

    private fun small(p: Pixels): ByteArray {
        if (p.argb.all { it ushr 24 == 0 || it and 0xFFFFFF == 0xFFFFFF })
            return Ezip.white(p.w, p.h, ByteArray(p.argb.size) { (p.argb[it] ushr 24).toByte() })
        return Ezip.color(p.w, p.h, points(p))
    }

    /** 3 bytes a point: RGB565 and how opaque it is. */
    private fun points(p: Pixels): ByteArray {
        val out = ByteArray(p.argb.size * 3)
        for ((i, c) in p.argb.withIndex()) {
            if (c ushr 24 == 0) continue
            val v = (c shr 19 and 31 shl 11) or (c shr 10 and 63 shl 5) or (c shr 3 and 31)
            out[3 * i] = v.toByte(); out[3 * i + 1] = (v shr 8).toByte(); out[3 * i + 2] = (c ushr 24).toByte()
        }
        return out
    }

    /** How a picture is made lighter. */
    private class Look(val dither: Boolean = false, val blur: Int = 0, val drop: Int = 0)

    /** What is given up, step by step, so that a very detailed photo fits. The small picture of the watch's list goes first: it takes half the file. */
    private enum class Quality(val background: Look, val preview: Look) {
        Best(Look(dither = true), Look(dither = true)),
        PlainPreview(Look(dither = true), Look()),
        LightPreview(Look(dither = true), Look(blur = 1, drop = 1)),
        LighterPreview(Look(dither = true), Look(blur = 3, drop = 1)),
        Plain(Look(), Look(blur = 1, drop = 1)),
        Soft(Look(blur = 1), Look(blur = 3, drop = 1)),
        Softer(Look(blur = 1, drop = 1), Look(blur = 3, drop = 1)),
        Low(Look(blur = 2, drop = 1), Look(blur = 4, drop = 1)),
        Lowest(Look(blur = 4, drop = 1), Look(blur = 4, drop = 1)),
    }

    /** The background in RGB565, with a fine pattern that hides the steps between colors. */
    private fun photo(p: Pixels, q: Look, alpha: ByteArray?): ByteArray {
        check(p.w == FACE_W && p.h == FACE_H)
        val argb = if (q.blur > 0) blur(p, q.blur) else p.argb
        val out = ByteArray(p.w * p.h * 3)
        fun level(v: Int, max: Int, d: Float): Int = when (v) { 0 -> 0; 255 -> max; else -> minOf(max, (v * max / 255f + d).toInt()) }
        for (y in 0 until p.h) for (x in 0 until p.w) {
            val i = y * p.w + x
            val c = argb[i]
            val d = if (q.dither) (BAYER[(y and 3) * 4 + (x and 3)] + .5f) / 16f else .5f
            var r = level(c shr 16 and 255, 31, d); var g = level(c shr 8 and 255, 63, d); var b = level(c and 255, 31, d)
            if (q.drop > 0) { r = r shr 1 shl 1; g = g shr 2 shl 2; b = b shr 1 shl 1 }
            val v = (r shl 11) or (g shl 5) or b
            out[3 * i] = v.toByte(); out[3 * i + 1] = (v shr 8).toByte()
            out[3 * i + 2] = alpha?.get(i) ?: -1
        }
        return Ezip.color(p.w, p.h, out)
    }

    private fun blur(p: Pixels, r: Int): IntArray {
        var src = p.argb
        for (across in listOf(true, false)) {
            val out = IntArray(src.size)
            for (y in 0 until p.h) for (x in 0 until p.w) {
                var a = 0; var b = 0; var c = 0
                for (k in -r..r) {
                    val v = if (across) src[y * p.w + (x + k).coerceIn(0, p.w - 1)] else src[(y + k).coerceIn(0, p.h - 1) * p.w + x]
                    a += v shr 16 and 255; b += v shr 8 and 255; c += v and 255
                }
                val n = 2 * r + 1
                out[y * p.w + x] = (255 shl 24) or (a / n shl 16) or (b / n shl 8) or (c / n)
            }
            src = out
        }
        return src
    }

    companion object {
        /** Without counting hands: with the three of them it stays under the 476,296 bytes the watch has been seen to take. */
        const val LIMIT = 330_000
        private const val KINDS = 0xb0
        private const val TABLES = 0x100
        /** Where the preview's corners are in the template. */
        private const val CORNERS = 1360
        private const val SINGLE = 0x02000000
        private const val SET = 0x03000000
        private const val MOVE = 0x04000000
        private const val RULE = 0x07000000
        private const val GROUP = 0x09000000
        const val PREVIEW_W = 242
        const val PREVIEW_H = 280
        /** Where the pieces of the background go and their size, in the X5i's own order; they overlap by two points. */
        private val TILES = listOf(intArrayOf(252, 223, 138, 227), intArrayOf(126, 223, 128, 227), intArrayOf(0, 223, 128, 227), intArrayOf(252, 0, 138, 225), intArrayOf(126, 0, 128, 225), intArrayOf(0, 0, 128, 225))
        private const val ANY = 0x03e80000
        private val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)
        private fun putLe16(b: ByteArray, p: Int, v: Int) { b[p] = v.toByte(); b[p + 1] = (v shr 8).toByte() }
        private fun putLe32(b: ByteArray, p: Int, v: Int) { putLe16(b, p, v); putLe16(b, p + 2, v shr 16) }
        private fun clipUtf8(s: String, max: Int): ByteArray { var t = s; while (t.toByteArray().size > max) t = t.dropLast(1); return t.toByteArray() }
    }
}
