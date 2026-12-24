package io.github.aidem12.caratulas

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private fun ink(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
private fun line(color: Int, w: Float) = ink(color).apply { style = Paint.Style.STROKE; strokeWidth = w; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }

/** The hands of the clock, each one pointing up in a picture of the size the watch wants. */
object HandArt {
    enum class Kind(val reach: Float, val wide: Float) { Hour(98f, 1f), Minute(150f, .82f), Second(168f, 1f) }

    /** `top`: the last one drawn, which wears the cap of the axis. */
    fun draw(h: Hands, kind: Kind, top: Boolean): Bitmap = Bitmap.createBitmap(HAND_W, HAND_H, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b); c.translate(HAND_X.toFloat(), HAND_Y.toFloat())
        val r = min(HAND_Y - 4f, kind.reach * h.length)
        if (kind == Kind.Second) {
            c.drawLine(0f, 34f, 0f, -r, line(h.secondColor, 2.6f)); c.drawLine(0f, 34f, 0f, 16f, line(h.secondColor, 5.5f))
            c.drawCircle(0f, 0f, 7f, ink(h.secondColor)); c.drawCircle(0f, 0f, 2.6f, ink(BLACK))
            return@also
        }
        // A soft dark edge, so that a hand can be told from the other one and from the background.
        val w = min(30f, 15f * kind.wide * h.width)
        val shade = ink(BLACK).apply { alpha = 120; setShadowLayer(4f, 0f, 0f, BLACK) }
        val (body, detail) = shape(h.style, r, w)
        c.drawPath(body, shade)
        c.drawPath(body, ink(h.color))
        detail?.let { c.drawPath(it, ink(h.color2)) }
        if (h.style == HandStyle.Hollow) c.drawPath(inner(r, w), Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) })
        c.drawCircle(0f, 0f, max(7f, w * .56f), ink(h.color))
        if (top) c.drawCircle(0f, 0f, 3.2f, ink(h.color2))
    }

    private fun pill(p: Path, x: Float, from: Float, to: Float) = p.addRoundRect(-x, -to, x, -from, x, x, Path.Direction.CW)
    private fun inner(r: Float, w: Float) = Path().also { val k = max(2.4f, w * .22f); pill(it, w / 2 - k, 24f + k, r - k) }

    /** The outline of a hand of length r and thickness w, and what goes on it in the second color. */
    private fun shape(style: HandStyle, r: Float, w: Float): Pair<Path, Path?> {
        val x = w / 2; val p = Path(); val d = Path()
        fun stem(to: Float, k: Float = max(2f, w * .17f)) = Path().apply { addRect(-k, -to, k, 0f, Path.Direction.CW) }
        fun join(vararg parts: Path) { for (q in parts) p.op(q, Path.Op.UNION) }
        when (style) {
            HandStyle.Pill, HandStyle.Hollow -> { join(stem(30f), Path().also { pill(it, x, 24f, r) }); return p to null }
            HandStyle.Baton -> { p.addRoundRect(-x * .72f, -r, x * .72f, 18f, 2f, 2f, Path.Direction.CW); d.addRect(-x * .28f, -r + 7, x * .28f, -r * .42f, Path.Direction.CW) }
            HandStyle.Sword -> { p.moveTo(0f, 20f); p.lineTo(x * .95f, -18f); p.lineTo(0f, -r); p.lineTo(-x * .95f, -18f); p.close(); d.moveTo(0f, 20f); d.lineTo(x * .95f, -18f); d.lineTo(0f, -r); d.close() }
            HandStyle.Leaf -> { p.moveTo(-2f, 0f); p.cubicTo(-x * .5f, -r * .25f, -x * 1.35f, -r * .5f, 0f, -r); p.cubicTo(x * 1.35f, -r * .5f, x * .5f, -r * .25f, 2f, 0f); p.close(); return p to null }
            HandStyle.Needle -> { val k = max(2.4f, x * .5f); p.moveTo(-k, 26f); p.lineTo(k, 26f); p.lineTo(1f, -r); p.lineTo(-1f, -r); p.close(); return p to null }
            HandStyle.Arrow -> { val a = w * 1.5f; join(stem(r - a + 2), Path().apply { moveTo(0f, -r); lineTo(x * 1.35f, -r + a); lineTo(-x * 1.35f, -r + a); close() }); return p to null }
            HandStyle.Breguet -> {
                val o = x * 1.05f; val at = r * .72f; val k = max(1.8f, w * .13f)
                val hole = Path().apply { addCircle(0f, -at, o * .58f, Path.Direction.CW) }
                join(stem(at - o * .7f, k), Path().apply { addCircle(0f, -at, o, Path.Direction.CW) }, Path().apply { moveTo(-k, -at - o * .8f); lineTo(0f, -r); lineTo(k, -at - o * .8f); close() })
                p.op(hole, Path.Op.DIFFERENCE); return p to null
            }
        }
        return p to d
    }
}

/** The eighteen pictures of the weather, in the watch's own order. */
object SkyArt {
    const val COUNT = 18
    private val CLOUD = "M13,34A8.500,8.500 0 0 1 12.200,17.100A12,12 0 0 1 35.400,15.200A9.600,9.600 0 0 1 36.500,34Z"

    /** All in one color, like the rest of the icons. */
    fun draw(n: Int, size: Int, color: Int): Bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b); c.scale(size / 48f, size / 48f)
        fun cloud(x: Float, y: Float, k: Float) {
            c.save(); c.translate(x, y); c.scale(k, k)
            val p = androidx.core.graphics.PathParser.createPathFromPathData(CLOUD)
            // What is behind keeps a small distance, so the two shapes can be told apart in any color.
            c.drawPath(p, line(BLACK, 5f).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }); c.drawPath(p, ink(color)); c.restore()
        }
        fun sun(x: Float, y: Float, r: Float) { c.drawCircle(x, y, r, ink(color)); for (i in 0 until 8) { val a = Math.PI * i / 4; val u = cos(a).toFloat(); val v = sin(a).toFloat(); c.drawLine(x + u * r * 1.5f, y + v * r * 1.5f, x + u * r * 1.95f, y + v * r * 1.95f, line(color, r * .34f)) } }
        fun drop(x: Float) = c.drawLine(x + 1.5f, 38f, x - 1.5f, 44f, line(color, 3f))
        fun flake(x: Float, y: Float, r: Float) { for (i in 0 until 3) { val a = Math.PI * i / 3 + Math.PI / 6; val u = cos(a).toFloat() * r; val v = sin(a).toFloat() * r; c.drawLine(x - u, y - v, x + u, y + v, line(color, 1.7f)) } }
        fun dot(x: Float, y: Float) = c.drawCircle(x, y, 1.9f, ink(color))
        fun bolt(x: Float) = c.drawPath(Path().apply { moveTo(x + 2.5f, 35.5f); lineTo(x - 3.5f, 42f); lineTo(x - .3f, 42f); lineTo(x - 2f, 47.5f); lineTo(x + 4f, 40.6f); lineTo(x + .8f, 40.6f); close() }, ink(color))
        fun bar(x: Float, to: Float, y: Float) = c.drawLine(x, y, to, y, line(color, 2.8f))
        when (n) {
            0 -> { cloud(0f, 0f, 1f); drop(14f); bolt(24f); dot(34f, 38f); dot(33f, 44f) }
            1 -> { cloud(0f, 0f, 1f); drop(14f); bolt(24f); drop(34f) }
            2 -> { cloud(0f, 0f, 1f); flake(14f, 41f, 3.6f); drop(25f); drop(34f) }
            3 -> { cloud(0f, 0f, 1f); drop(14f); drop(24f); dot(34f, 38f); dot(33f, 44f) }
            4 -> { cloud(0f, 0f, 1f); flake(13f, 41f, 3.8f); flake(24f, 41f, 3.8f); flake(35f, 41f, 3.8f) }
            5 -> { cloud(0f, 0f, 1f); flake(18f, 41f, 3.8f); flake(31f, 41f, 3.8f) }
            6 -> { cloud(0f, 0f, 1f); flake(24.500f, 41f, 4.2f) }
            7 -> { cloud(0f, 0f, 1f); bar(10f, 38f, 38.5f); bar(15f, 33f, 44f) }
            8 -> { cloud(13f, 2f, .7f); cloud(-1f, 10f, .9f) }
            9 -> { cloud(14f, -3f, .66f); cloud(0f, 3f, .92f); drop(13f); drop(23f); drop(33f) }
            10 -> { cloud(0f, 0f, 1f); drop(14f); drop(24.500f); drop(35f) }
            11 -> { cloud(0f, 0f, 1f); drop(19f); drop(30f) }
            12 -> sun(24f, 24f, 10.500f)
            13 -> { sun(17f, 16f, 7.2f); cloud(6f, 11f, .85f) }
            14 -> { cloud(0f, 6f, 1f); c.drawText("?", 24.500f, 34f, ink(BLACK).apply { textSize = 17f; textAlign = Paint.Align.CENTER; isFakeBoldText = true; xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }) }
            15 -> { cloud(0f, 0f, 1f); for (i in 0..3) dot(12f + i * 8, 38.5f); for (i in 0..2) dot(16f + i * 8, 44f) }
            16 -> { for ((i, y) in listOf(13f, 23f, 33f).withIndex()) c.drawPath(Path().apply { moveTo(6f + 3 * i, y + 3); cubicTo(16f, y + 6, 32f, y + 4, 40f - 3 * i, y - 5) }, line(color, 3.4f)); dot(9f, 10f); dot(17f, 13f); dot(12f, 40f); dot(21f, 42f) }
            else -> { for (i in 0..3) dot(12f + i * 8, 14f); for (i in 0..2) dot(16f + i * 8, 21f); bar(8f, 40f, 29f); bar(8f, 40f, 36f) }
        }
    }
}
