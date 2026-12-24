package io.github.aidem12.caratulas

import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** The digits drawn by the app itself. Every one fills a box of w by h; s is how thick its line is. */
object Numerals {
    fun digit(font: Font, n: Int, w: Float, h: Float, s: Float): Path = when (font) {
        Font.Square -> stroked(lines(n, w, h, s, 0f), s)
        Font.Lines -> {
            // Three lines side by side that turn together.
            val middle = lines(n, w, h, s, .5f)
            stroked(middle, s).apply { op(stroked(middle, s * .62f), Path.Op.DIFFERENCE); op(stroked(middle, s * .22f), Path.Op.UNION) }
        }
        Font.Cut -> stroked(lines(n, w, h, s, .5f), s).apply {
            val k = h * .022f; val slope = w * .16f
            op(Path().apply { moveTo(-1f, h / 2 + slope - k); lineTo(w + 1, h / 2 - slope - k); lineTo(w + 1, h / 2 - slope + k); lineTo(-1f, h / 2 + slope + k); close() }, Path.Op.DIFFERENCE)
        }
        Font.Slanted -> {
            val lean = min(.18f * h, w * .3f)
            stroked(lines(n, w - lean, h, s, .5f), s).apply { transform(Matrix().apply { setSkew(-lean / h, 0f, 0f, h) }) }
        }
        Font.Speed -> {
            // It leans forward and leaves lines behind.
            val lean = min(.18f * h, w * .3f); val k = max(1f, s * .17f)
            stroked(lines(n, w - lean, h, s, .5f), s).apply {
                for ((y, to) in listOf(.24f to .3f, .39f to .42f, .54f to .55f, .69f to .42f, .84f to .3f)) op(Path().apply { addRect(-1f, h * y - k / 2, (w - lean) * to, h * y + k / 2, Path.Direction.CW) }, Path.Op.DIFFERENCE)
                transform(Matrix().apply { setSkew(-lean / h, 0f, 0f, h) })
            }
        }
        Font.Sport -> stroked(lines(n, w, h, s, .42f, chamfer = true), s)
        Font.Tube -> Path().also { Paint().apply { style = Paint.Style.STROKE; strokeWidth = s; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }.getFillPath(lines(n, w, h, s, .85f, inset = true), it); it.op(Path(), Path.Op.UNION) }
        Font.Stencil -> stroked(lines(n, w, h, s, .5f, waist = true), s).apply {
            val k = s * .2f; val gap = Path()
            // Bridges where a real one would have them: through the middle, but never along a stem.
            if (n == 1) gap.addRect(-1f, h * .6f - k, w + 1, h * .6f + k, Path.Direction.CW)
            else if (n == 7) { gap.addRect(w * .42f - k, -1f, w * .42f + k, s * 1.2f, Path.Direction.CW); gap.addRect(-1f, h * .66f - k, w + 1, h * .66f + k, Path.Direction.CW) }
            else gap.addRect(w / 2 - k, -1f, w / 2 + k, h + 1, Path.Direction.CW)
            op(gap, Path.Op.DIFFERENCE)
        }
        Font.Elegant -> uneven(n, w, h, s, max(1.6f, s * .3f), 1f)
        Font.Western -> uneven(n, w, h, max(1.8f, s * .55f), min(s * 1.25f, h * .27f), .5f)
        Font.Shadow -> {
            val d = min(w, h) * .11f; val gap = max(1f, d * .3f); val body = stroked(lines(n, w - d, h - d, s, .35f), s)
            val deep = Path(); val steps = 8
            for (i in 1..steps) deep.op(Path(body).apply { offset(d * i / steps, d * i / steps) }, Path.Op.UNION)
            val room = Path().also { Paint().apply { style = Paint.Style.STROKE; strokeWidth = 2 * gap }.getFillPath(body, it); it.op(body, Path.Op.UNION) }
            deep.op(room, Path.Op.DIFFERENCE); deep.op(body, Path.Op.UNION); deep
        }
        Font.Digital -> segments(n, w, h, s)
        Font.Capsule -> capsules(n, w, h, s)
        Font.Dots, Font.Pixel, Font.Tiles, Font.Gems -> matrix(n, w, h, font)
        else -> stroked(lines(n, w, h, s, .5f), s)
    }

    /** With its upright lines s thick and the flat ones v: what makes a letter look elegant, or from an old poster. */
    private fun uneven(n: Int, w: Float, h: Float, s: Float, v: Float, round: Float): Path {
        val k = s / v
        return stroked(lines(n, w, h, s, round, v, waist = s > v).apply { transform(Matrix().apply { setScale(1f, k) }) }, s).apply { transform(Matrix().apply { setScale(1f, 1 / k) }) }
    }

    private fun stroked(p: Path, s: Float) = Path().also {
        Paint().apply { style = Paint.Style.STROKE; strokeWidth = s; strokeCap = Paint.Cap.BUTT; strokeJoin = Paint.Join.MITER; strokeMiter = 4f }.getFillPath(p, it)
        it.op(Path(), Path.Op.UNION)
    }

    /** The middle of the line of each digit, made of straight runs; round says how much its corners turn (0 none, 1 all they can), v is how thick the flat ones are, `chamfer` cuts the corners straight, `waist` narrows the 3 and the 8 in the middle and `inset` leaves room at the ends for round tips. */
    private fun lines(n: Int, w: Float, h: Float, s: Float, round: Float, v: Float = s, chamfer: Boolean = false, inset: Boolean = false, waist: Boolean = chamfer || inset): Path {
        val a = s / 2; val b = w - s / 2; val t = v / 2; val e = h - v / 2
        val wide = b - a; val tall = e - t; val m = h / 2; val half = v / 2; val cx = w / 2
        val r = min(wide, tall / 2) * round
        // The ends turn in a little when there is room for it.
        val hook = if (round > 0f && m - half - (t + tall * .2f) > v * .45f) tall * .2f else 0f
        val p = Path()
        fun run(vararg points: Triple<Float, Float, Float>) = p.bend(points.toList(), false, chamfer)
        fun loop(top: Float) = p.bend(listOf(Triple(a, top, r), Triple(b, top, r), Triple(b, e, r), Triple(a, e, r)), true, chamfer)
        fun at(x: Float, y: Float, turn: Float = 0f) = if (inset) Triple(x.coerceIn(a, b), y.coerceIn(t, e), turn) else Triple(x, y, turn)
        when (n) {
            0 -> loop(t)
            1 -> { val x = cx + wide * .04f; run(at(x - max(wide * .42f, s), t), at(x, t), at(x, e)); run(at(a + wide * .04f - half, e), at(b + half, e)) }
            2 -> run(*(if (hook > 0) arrayOf(at(a, t + hook), at(a, t, r)) else arrayOf(at(0f, t))), at(b, t, r), at(b, m, r), at(a, m, r), at(a, e), at(w, e))
            3 -> if (waist) {
                run(at(a, t + hook), at(a, t, r), at(b, t, r), at(b, m, r), at(a + wide * .3f, m)); run(at(a + wide * .3f, m), at(b, m, r), at(b, e, r), at(a, e, r), at(a, e - hook))
            } else {
                run(*(if (hook > 0) arrayOf(at(a, t + hook), at(a, t, r)) else arrayOf(at(0f, t))), at(b, t, r), at(b, e, r), *(if (hook > 0) arrayOf(at(a, e, r), at(a, e - hook)) else arrayOf(at(0f, e))))
                run(at(a + wide * .25f, m), at(b, m))
            }
            4 -> { val y = t + tall * .58f; run(at(a, 0f), at(a, y, r), at(b, y)); run(at(b, 0f), at(b, h)) }
            5 -> run(at(w, t), at(a, t), at(a, m), at(b, m, r), at(b, e, r), *(if (hook > 0) arrayOf(at(a, e, r), at(a, e - hook)) else arrayOf(at(0f, e))))
            7 -> run(at(0f, t), at(b, t, r), at(b, t + tall * .3f, r), at(a + wide * .32f, t + tall * .66f, r), at(a + wide * .32f, h))
            8 -> if (waist) { p.bend(listOf(Triple(a, t, r), Triple(b, t, r), Triple(b, m, r), Triple(a, m, r)), true, chamfer); loop(m) } else { loop(t); run(at(a, m), at(b, m)) }
            else -> {
                val top = t + tall * .42f
                run(*(if (hook > 0) arrayOf(at(b, t + hook * .8f), at(b, t, r)) else arrayOf(at(w, t))), at(a, t, r), at(a, e - tall * .29f)); loop(top)
                if (n == 9) p.transform(Matrix().apply { setRotate(180f, w / 2, h / 2) })
            }
        }
        return p
    }

    /** Joins the points with straight lines and rounds each corner by its own amount. */
    private fun Path.bend(points: List<Triple<Float, Float, Float>>, closed: Boolean, chamfer: Boolean) {
        val n = points.size
        if (closed) moveTo((points[n - 1].first + points[0].first) / 2, (points[n - 1].second + points[0].second) / 2) else moveTo(points[0].first, points[0].second)
        for (i in if (closed) 0 until n else 1 until n - 1) {
            val (x, y, r) = points[i]; val from = points[(i + n - 1) % n]; val to = points[(i + 1) % n]
            val l1 = hypot(x - from.first, y - from.second); val l2 = hypot(to.first - x, to.second - y)
            val k = min(r, min(if (!closed && i == 1) l1 else l1 / 2, if (!closed && i == n - 2) l2 else l2 / 2))
            if (k < .5f) { lineTo(x, y); continue }
            val ax = (from.first - x) / l1; val ay = (from.second - y) / l1; val bx = (to.first - x) / l2; val by = (to.second - y) / l2
            lineTo(x + ax * k, y + ay * k)
            if (chamfer) lineTo(x + bx * k, y + by * k) else cubicTo(x + ax * k * .42f, y + ay * k * .42f, x + bx * k * .42f, y + by * k * .42f, x + bx * k, y + by * k)
        }
        if (closed) close() else lineTo(points[n - 1].first, points[n - 1].second)
    }

    // Top, top right, bottom right, bottom, bottom left, top left, middle.
    private val lit = listOf("1111110", "0110000", "1101101", "1111001", "0110011", "1011011", "1011111", "1110000", "1111111", "1111011")

    private fun segments(n: Int, w: Float, h: Float, s: Float) = Path().apply {
        val k = s / 2; val gap = max(1f, s * .09f); val m = h / 2
        fun flat(y: Float) { moveTo(k + gap, y); lineTo(s + gap, y - k); lineTo(w - s - gap, y - k); lineTo(w - k - gap, y); lineTo(w - s - gap, y + k); lineTo(s + gap, y + k); close() }
        fun up(x: Float, y0: Float, y1: Float) { moveTo(x, y0 + gap); lineTo(x + k, y0 + k + gap); lineTo(x + k, y1 - k - gap); lineTo(x, y1 - gap); lineTo(x - k, y1 - k - gap); lineTo(x - k, y0 + k + gap); close() }
        val on = lit[n].map { it == '1' }
        if (on[0]) flat(k); if (on[1]) up(w - k, k, m); if (on[2]) up(w - k, m, h - k); if (on[3]) flat(h - k)
        if (on[4]) up(k, m, h - k); if (on[5]) up(k, k, m); if (on[6]) flat(m)
    }

    /** The same segments with round ends. */
    private fun capsules(n: Int, w: Float, h: Float, s: Float) = Path().apply {
        val k = s / 2; val m = h / 2
        fun flat(y: Float) = addRoundRect(s * .8f, y - k, w - s * .8f, y + k, k, k, Path.Direction.CW)
        fun up(x: Float, y0: Float, y1: Float) = addRoundRect(x - k, y0 + s * .3f, x + k, y1 - s * .3f, k, k, Path.Direction.CW)
        val on = lit[n].map { it == '1' }
        if (on[0]) flat(k); if (on[1]) up(w - k, k, m); if (on[2]) up(w - k, m, h - k); if (on[3]) flat(h - k)
        if (on[4]) up(k, m, h - k); if (on[5]) up(k, k, m); if (on[6]) flat(m)
    }

    private val grid = listOf("01110 10001 10001 10001 10001 10001 01110", "00100 01100 00100 00100 00100 00100 01110", "01110 10001 00001 00110 01000 10000 11111",
        "01110 10001 00001 00110 00001 10001 01110", "00010 00110 01010 10010 11111 00010 00010", "11111 10000 11110 00001 00001 10001 01110", "00110 01000 10000 11110 10001 10001 01110",
        "11111 00001 00010 00100 00100 00100 00100", "01110 10001 10001 01110 10001 10001 01110", "01110 10001 10001 01111 00001 00010 01100").map { it.split(" ") }

    private fun matrix(n: Int, w: Float, h: Float, font: Font) = Path().apply {
        val u = w / 5; val v = h / 7; val r = min(u, v) * .46f
        for (y in 0..6) for (x in 0..4) if (grid[n][y][x] == '1') {
            val cx = u * (x + .5f); val cy = v * (y + .5f)
            if (font == Font.Dots) addCircle(cx, cy, r, Path.Direction.CW)
            else if (font == Font.Tiles) addRoundRect(cx - u * .43f, cy - v * .43f, cx + u * .43f, cy + v * .43f, r * .5f, r * .5f, Path.Direction.CW)
            else if (font == Font.Gems) { moveTo(cx, cy - v * .56f); lineTo(cx + u * .56f, cy); lineTo(cx, cy + v * .56f); lineTo(cx - u * .56f, cy); close() }
            // On whole points, so no thin lines show between the squares.
            else addRect(RectF((w * x / 5).toInt().toFloat(), (h * y / 7).toInt().toFloat(), (w * (x + 1) / 5).toInt().toFloat(), (h * (y + 1) / 7).toInt().toFloat()), Path.Direction.CW)
        }
        if (font == Font.Pixel) op(Path(), Path.Op.UNION)
    }
}
