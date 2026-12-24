package io.github.aidem12.caratulas

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.Typeface
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The green screen worn on the wrist: a background whose man walks by himself. The numbers over it are the usual ones, and each goes where the person wants. */
object Vault {
    const val LIT = 0xFF2DEB4B.toInt()
    /** The pictures of his walk, in order, from a GIF of the user's, and how many of them he uses: with fewer he goes around sooner. */
    private const val PICTURES = 8
    private const val STEPS = 8
    /** Where he walks. */
    val man = Rect(130, 82, 260, 326)
    /**
     * From which hour each picture of `skies` is shown: the sun from 7 to 18 and the moon the rest. A watch of twelve hours says 9 both in the morning
     * and at night, so until 12 the picture has the two of them, each on its own lines, and `blinds` hides the ones that are not now.
     */
    val hours = listOf(0, 7, 12, 13, 19)

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    private fun text(size: Float, color: Int) = fill(color).apply { textSize = size; typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD) }
    /** The same color with less light. */
    private fun dark(c: Int, k: Float) = Color.rgb((Color.red(c) * k).roundToInt(), (Color.green(c) * k).roundToInt(), (Color.blue(c) * k).roundToInt())
    private fun picture(w: Int, h: Int, draw: (Canvas) -> Unit): Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }

    /**
     * The watch shows nothing more often than once a second, but it has two counts of the seconds: those of the clock and its own, which change at different
     * moments. He moves with both, twice a second. The clock changes first, so while the count of the watch is j the clock says j + 1 or, before that, j.
     * Half of these pictures, the first ones, go with the count of the watch, and the rest over them with the clock. Each point goes by itself: where the two steps
     * of a second are alike the clock hides what is behind, and where they are not, what is behind is seen. Few points can't be right in every step (five of a
     * hundred at most), and those do as the ones around them. How long each step lasts depends on when the screen came up, for then the watch starts its own count again.
     */
    fun men(color: Int, photos: (String) -> Bitmap?): List<Bitmap> {
        val w = man.width(); val h = man.height(); val half = STEPS / 2
        // How much light each point has in each step.
        val light = (0 until STEPS).mapNotNull { i -> photos("asset:pip/${(i + 1) * PICTURES / STEPS - 1}.png")?.let { b -> IntArray(w * h).also { b.getPixels(it, 0, w, 0, 0, w, h) }.also { a -> for (k in a.indices) a[k] = a[k] ushr 24 } } }
        if (light.size < STEPS) return emptyList()
        val sum = IntArray(w * h) { k -> light.sumOf { it[k] } }
        val behind = List(half) { IntArray(w * h) }; val front = List(half) { IntArray(w * h) }
        val v = IntArray(STEPS)
        for (y in 0 until h) for (x in 0 until w) {
            val k = y * w + x
            if (sum[k] == 0) continue
            for (i in 0 until STEPS) v[i] = light[i][k]
            var around = 0; var n = 0
            for (b in max(0, y - 2)..min(h - 1, y + 2)) for (a in max(0, x - 2)..min(w - 1, x + 2)) { around += sum[b * w + a]; n++ }
            val lit = around * 2 > n * 255 * STEPS
            fun pick(a: Int, b: Int) = if (lit) max(a, b) else min(a, b)
            // In second s the watch says s - 1 (step 2s) and then s (step 2s + 1). `hides` has the seconds in which the clock hides what is behind.
            fun wrong(hides: Int) = (0 until half).sumOf { s ->
                val next = (s + 1) % half
                if (hides shr s and 1 == 1) abs(v[2 * s + 1] - v[2 * s]) else if (hides shr next and 1 == 0) abs(v[2 * s + 1] - v[2 * next]) else 0
            }
            val hides = (0 until (1 shl half)).minBy(::wrong)
            for (s in 0 until half) {
                val next = (s + 1) % half; val own = hides shr s and 1 == 0; val others = hides shr next and 1 == 0
                if (!own) front[s][k] = pick(v[2 * s + 1], v[2 * s]).let { Color.rgb(Color.red(color) * it / 255, Color.green(color) * it / 255, Color.blue(color) * it / 255) }
                val l = if (own && others) pick(v[2 * s + 1], v[2 * next]) else if (own) v[2 * s + 1] else if (others) v[2 * next] else 0
                behind[s][k] = l shl 24 or (color and 0xFFFFFF)
            }
        }
        return (behind + front).map { Bitmap.createBitmap(it, w, h, Bitmap.Config.ARGB_8888) }
    }

    fun walking(men: List<Bitmap>): List<Element<Bitmap>> =
        listOf(Element.Choice(man.left, man.top, Source.COUNTED, men.take(men.size / 2)), Element.Choice(man.left, man.top, Source.SECONDS, men.drop(men.size / 2)))

    /** All that never changes: the tabs, the first one open, with the sign of the vault on their line, what the open one has, and the cells at the bottom. */
    fun still(c: Canvas, lit: Int) {
        fun line(vararg p: Float) = c.drawPath(Path().apply { moveTo(p[0], p[1]); for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1]) }, fill(lit).apply { style = Paint.Style.STROKE; strokeWidth = 2f })
        val tab = text(25f, lit); val top = 44f
        val inv = 149 - tab.measureText("INV"); val stat = inv - 21 - tab.measureText("STAT"); val end = stat + tab.measureText("STAT")
        c.drawText("STAT", stat, top, tab); c.drawText("INV", inv, top, tab); c.drawText("DATA", 241f, top, tab); c.drawText("MAP", 241f + tab.measureText("DATA") + 15, top, tab)
        line(16f, 60f, 16f, 53f, stat - 9, 53f, stat - 9, 29f, stat - 3, 29f); line(end + 3, 29f, end + 9, 29f, end + 9, 53f, 374f, 53f, 374f, 60f)
        c.drawRect(195f - 42, 50f, 195f + 42, 56f, fill(BLACK)); sign(c, 195f, 49f, 76f, lit)
        for ((i, one) in listOf("STATUS" to 1f, "SPECIAL" to .61f, "PERKS" to .37f).withIndex()) c.drawText(one.first, 26f, 81f + 23 * i, text(22f, dark(lit, one.second)))
        val cell = fill(dark(lit, .25f))
        c.drawRoundRect(26f, 394f, 144f, 430f, 12f, 12f, cell); c.drawRoundRect(148f, 394f, 364f, 430f, 12f, 12f, cell)
    }

    /** What goes with the temperature, one for each of `hours`. */
    fun skies(size: Int, color: Int): List<Bitmap> {
        val moon = picture(size, size) { moon(it, size / 2f, size / 2f, size * .89f, color) }
        val sun = picture(size, size) { sun(it, size / 2f, size / 2f, size * .97f, color) }
        // The even lines are for the morning and the odd ones for the afternoon.
        fun both(morning: Bitmap, afternoon: Bitmap) = picture(size, size) { c -> for (y in 0 until size) { val r = Rect(0, y, size, y + 1); c.drawBitmap(if (y % 2 == 0) morning else afternoon, r, r, null) } }
        val early = both(moon, sun)
        return listOf(early, both(sun, moon), early, sun, moon)
    }

    /** Over pictures that have two in one: what hides the odd lines, and what hides the even ones. The lines it leaves are those of an old screen. */
    fun blinds(size: Int): List<Bitmap> = listOf(1, 0).map { odd -> picture(size, size) { c -> for (y in odd until size step 2) c.drawRect(0f, y.toFloat(), size.toFloat(), y + 1f, Paint().apply { color = BLACK }) } }

    /** The sign of the vault: a ring with a dot, and three bars that come out of it to each side. */
    private fun sign(c: Canvas, x: Float, y: Float, wide: Float, color: Int) = scaled(c, x, y, wide / 915) {
        val lit = fill(color)
        for ((at, reach) in listOf(-98f to 375f, 0f to 457f, 98f to 375f)) c.drawRoundRect(-reach, at - 27, reach, at + 27, 27f, 27f, lit)
        c.drawCircle(0f, 0f, 185f, lit); c.drawCircle(0f, 0f, 139f, fill(BLACK)); c.drawCircle(0f, 0f, 58f, lit)
    }

    /** Nine rays, a ring and the three blades. Drawn from a picture of the user's, 456 wide. */
    private fun sun(c: Canvas, x: Float, y: Float, wide: Float, color: Int) = scaled(c, x, y, wide / 456) {
        val ray = Path().apply { moveTo(147f, -17f); lineTo(223f, -5f); lineTo(223f, 5f); lineTo(147f, 17f); close() }
        for (i in 0 until 9) { c.save(); c.rotate(180f + 40 * i); c.drawPath(ray, fill(color)); c.restore() }
        c.drawCircle(0f, 0f, 108f, fill(color).apply { style = Paint.Style.STROKE; strokeWidth = 26f })
        blades(c, 78f, 27f, 18f, color)
    }

    /** Within its ring, with the three blades and two stars. Drawn from a picture of the user's, 686 wide; its stars are bigger here, or they would not be seen. */
    private fun moon(c: Canvas, x: Float, y: Float, wide: Float, color: Int) = scaled(c, x, y, wide / 686) {
        c.drawCircle(0f, 0f, 320f, fill(color).apply { style = Paint.Style.STROKE; strokeWidth = 46f })
        c.drawPath(Path().apply { addCircle(1f, 1f, 232f, Path.Direction.CW); op(Path().apply { addCircle(68f, -31f, 196f, Path.Direction.CW) }, Path.Op.DIFFERENCE) }, fill(color))
        c.save(); c.translate(54f, -15f); blades(c, 130f, 45f, 30f, color); c.restore()
        for ((sx, sy, r) in listOf(Triple(112f, -192f, 66f), Triple(222f, 62f, 50f))) c.drawPath(Path().apply {
            moveTo(sx, sy - r); quadTo(sx, sy, sx + r, sy); quadTo(sx, sy, sx, sy + r); quadTo(sx, sy, sx - r, sy); quadTo(sx, sy, sx, sy - r); close()
        }, fill(color))
    }

    /** The hole between the blades and their dot lets what is behind be seen. */
    private fun blades(c: Canvas, r: Float, hole: Float, dot: Float, color: Int) {
        for (from in listOf(60f, 180f, 300f)) c.drawPath(Path().apply { arcTo(-r, -r, r, r, from, 60f, true); arcTo(-hole, -hole, hole, hole, from + 60, -60f, false); close() }, fill(color))
        c.drawCircle(0f, 0f, dot, fill(color))
    }

    private fun scaled(c: Canvas, x: Float, y: Float, k: Float, draw: () -> Unit) { c.save(); c.translate(x, y); c.scale(k, k); draw(); c.restore() }
}
