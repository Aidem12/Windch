package io.github.aidem12.caratulas

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/** Backgrounds the app draws. The ones with a front have something the time can hide behind. */
enum class Pattern(private val words: Two, val front: Boolean = false) {
    Hills(Two("Montañas", "Hills"), true), Waves(Two("Olas", "Waves"), true), Grid(Two("Retro"), true), City(Two("Ciudad", "City"), true),
    Aurora(Two("Aurora")), Rays(Two("Rayos", "Rays")), Rings(Two("Aros", "Rings")), Arcs(Two("Arcos", "Arcs")), Blocks(Two("Bloques", "Blocks")), Stars(Two("Estrellas", "Stars")), Topo(Two("Relieve", "Topo")), Halftone(Two("Trama", "Halftone")), Stripes(Two("Franjas", "Stripes")),;

    val label get() = words.now
}

/** Color is the back, color2 what is drawn on it and color3 its other tone. `scale` makes the drawing bigger or smaller. */
object Patterns {
    private const val W = FACE_W.toFloat()
    private const val H = FACE_H.toFloat()

    fun mix(a: Int, b: Int, k: Float): Int {
        fun f(s: Int) = ((a ushr s and 255) + ((b ushr s and 255) - (a ushr s and 255)) * k).toInt().coerceIn(0, 255) shl s
        return BLACK or f(16) or f(8) or f(0)
    }

    private fun flat(c: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c }
    private fun line(c: Int, w: Float) = flat(c).apply { style = Paint.Style.STROKE; strokeWidth = w; strokeCap = Paint.Cap.ROUND }
    private fun down(c: Canvas, from: Int, to: Int, y0: Float = 0f, y1: Float = H) = c.drawRect(0f, 0f, W, H, Paint(Paint.DITHER_FLAG).apply { shader = LinearGradient(0f, y0, 0f, y1, from, to, Shader.TileMode.CLAMP) })

    /** What is in front, in one color when it is only wanted to know where it is. */
    fun front(c: Canvas, b: Background, mask: Boolean) {
        val k = b.scale
        fun p(color: Int) = flat(if (mask) WHITE else color)
        when (b.pattern) {
            Pattern.Hills -> {
                hill(c, H * .60f, 74f * k, 1.7f / k, .9f, p(mix(b.color3, b.color2, .45f)))
                hill(c, H * .74f, 52f * k, 2.4f / k, 3.1f, p(mix(b.color2, BLACK, .30f)))
                hill(c, H * .87f, 34f * k, 3.1f / k, 5.2f, p(mix(b.color2, BLACK, .68f)))
            }
            Pattern.Waves -> for (i in 0..3) {
                val path = Path().apply { moveTo(0f, H); for (x in 0..FACE_W step 5) lineTo(x.toFloat(), H * (.56f + .12f * i) + sin(x / (54f * k) + i * 1.9f) * 17f * k + sin(x / (23f * k) + i) * 4f); lineTo(W, H); close() }
                c.drawPath(path, p(mix(b.color2, b.color3, i / 3f)))
            }
            Pattern.Grid -> {
                val y = H * .62f
                c.drawRect(0f, y, W, H, p(mix(b.color, BLACK, .45f)))
                if (!mask) {
                    val l = line(b.color2, 2f)
                    c.save(); c.clipRect(0f, y, W, H)
                    for (i in -12..12) c.drawLine(W / 2 + i * 13f * k, y, W / 2 + i * 92f * k, H, l)
                    var d = 0f; var step = 7f * k; while (d < H - y) { c.drawLine(0f, y + d, W, y + d, l); d += step; step *= 1.38f }
                    c.restore()
                }
            }
            Pattern.City -> for (row in 0..1) {
                val r = Random(11L + row); var x = -10f
                while (x < W) {
                    val w = (26 + r.nextInt(34)) * k; val h = (if (row == 0) 120 + r.nextInt(95) else 55 + r.nextInt(75)) * k; val top = H - h
                    c.drawRect(x, top, x + w, H, p(if (row == 0) mix(b.color2, BLACK, .45f) else mix(b.color2, BLACK, .78f)))
                    if (r.nextInt(3) == 0) c.drawRect(x + w / 2 - 1.5f, top - 18 * k, x + w / 2 + 1.5f, top, p(mix(b.color2, BLACK, if (row == 0) .45f else .78f)))
                    if (!mask) { var wy = top + 9; while (wy < H - 8) { var wx = x + 6; while (wx < x + w - 8) { if (r.nextInt(5) < 2) c.drawRect(wx, wy, wx + 4, wy + 6, flat(mix(b.color3, BLACK, if (row == 0) .35f else .1f))); wx += 10 }; wy += 14 } }
                    x += w + if (r.nextInt(4) == 0) 5 else 0
                }
            }
            else -> {}
        }
    }

    private fun hill(c: Canvas, base: Float, tall: Float, often: Float, from: Float, p: Paint) = c.drawPath(Path().apply {
        moveTo(0f, H)
        for (x in 0..FACE_W step 4) {
            val a = x / W * 2 * PI.toFloat() * often + from
            // Pointed tops with smaller ones on them.
            fun peak(v: Float) = 1f - kotlin.math.abs(sin(v / 2)) * 2f
            lineTo(x.toFloat(), base - tall * (peak(a) * .62f + peak(a * 2.3f + 1f) * .26f + peak(a * 5.1f) * .1f))
        }
        lineTo(W, H); close()
    }, p)

    fun draw(c: Canvas, b: Background) {
        val k = b.scale; val cx = W / 2; val cy = H / 2
        c.drawColor(b.color)
        when (b.pattern) {
            Pattern.Hills -> { down(c, b.color, b.color3, 0f, H * .75f); c.drawCircle(W * .7f, H * .26f, 34f * k, flat(mix(b.color3, WHITE, .55f))); front(c, b, false) }
            Pattern.Waves -> { down(c, b.color, mix(b.color, b.color3, .5f), 0f, H * .7f); front(c, b, false) }
            Pattern.Grid -> {
                down(c, b.color, mix(b.color, b.color2, .45f), 0f, H * .62f)
                val r = 118f * k; val y = H * .5f
                c.drawCircle(cx, y, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(0f, y - r, 0f, y + r * .6f, b.color3, b.color2, Shader.TileMode.CLAMP) })
                front(c, b, false)
            }
            Pattern.City -> { down(c, b.color, mix(b.color, b.color2, .75f)); c.drawCircle(W * .72f, H * .22f, 30f * k, flat(mix(b.color3, WHITE, .3f))); front(c, b, false) }
            Pattern.Aurora -> {
                fun glow(x: Float, y: Float, r: Float, color: Int, a: Int) = c.drawRect(0f, 0f, W, H, Paint(Paint.DITHER_FLAG).apply { shader = RadialGradient(x, y, r * k, intArrayOf(color and 0xFFFFFF or (a shl 24), color and 0xFFFFFF or (a * 2 / 5 shl 24), color and 0xFFFFFF), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP) })
                glow(W * .1f, H * .12f, 330f, b.color2, 235); glow(W * .98f, H * .4f, 300f, b.color3, 215); glow(W * .15f, H * .95f, 290f, mix(b.color2, b.color3, .5f), 200); glow(W * .8f, H, 210f, b.color2, 130)
            }
            Pattern.Rays -> { val n = max(6, (18 / k).toInt()); for (i in 0 until n) c.drawPath(Path().apply { val a = 2 * PI * i / n; val s = PI / n; moveTo(cx, cy); lineTo(cx + 700 * cos(a).toFloat(), cy + 700 * sin(a).toFloat()); lineTo(cx + 700 * cos(a + s).toFloat(), cy + 700 * sin(a + s).toFloat()); close() }, flat(if (i % 2 == 0) b.color2 else b.color3)) }
            Pattern.Rings -> { var r = 440f; var i = 0; while (r > 6) { c.drawCircle(cx, cy, r, flat(when (i % 3) { 0 -> b.color2; 1 -> b.color; else -> b.color3 })); r -= 34f * k; i++ } }
            Pattern.Arcs -> { val s = 97.5f * k; var y = 0f; var i = 0; while (y < H) { var x = 0f; while (x < W) {
                val turn = (i * 7 + (y / s).toInt() * 3) % 4; val ox = if (turn == 0 || turn == 3) x else x + s; val oy = if (turn < 2) y else y + s
                c.save(); c.clipRect(x, y, x + s, y + s)
                if (i % 5 == 2) c.drawColor(mix(b.color, b.color3, .35f))
                c.drawCircle(ox, oy, s, flat(if (i % 2 == 0) b.color2 else b.color3)); c.drawCircle(ox, oy, s * .5f, flat(b.color)); c.restore(); x += s; i++ }; y += s } }
            Pattern.Blocks -> {
                val g = 7f
                fun box(x0: Float, y0: Float, x1: Float, y1: Float, color: Int) = c.drawRoundRect(RectF(x0 * W + g / 2, y0 * H + g / 2, x1 * W - g / 2, y1 * H - g / 2), 22f * k, 22f * k, flat(color))
                box(0f, 0f, .62f, .3f, b.color2); box(.62f, 0f, 1f, .52f, b.color3); box(0f, .3f, .3f, .7f, mix(b.color3, b.color, .55f)); box(.3f, .3f, .62f, .52f, mix(b.color2, WHITE, .3f))
                box(.3f, .52f, 1f, .7f, mix(b.color2, b.color, .5f)); box(0f, .7f, .45f, 1f, b.color3); box(.45f, .7f, 1f, 1f, b.color2)
            }
            Pattern.Stars -> {
                c.drawRect(0f, 0f, W, H, Paint(Paint.DITHER_FLAG).apply { shader = LinearGradient(0f, H, W, 0f, intArrayOf(b.color, mix(b.color, b.color3, .5f), b.color), null, Shader.TileMode.CLAMP) })
                val r = Random(5)
                repeat((230 / k).toInt()) { val x = r.nextFloat() * W; val y = r.nextFloat() * H; val s = .5f + r.nextFloat().pow(5) * 2.6f * k; c.drawCircle(x, y, s, flat(b.color2).apply { alpha = 90 + r.nextInt(165) }) }
            }
            Pattern.Topo -> topo(c, b)
            Pattern.Halftone -> { val s = 17f * k; var y = s / 2; var row = 0; while (y < H + s) { var x = if (row % 2 == 0) s / 2 else 0f; while (x < W + s) { val d = (y / H + .35f * x / W).coerceIn(0f, 1.2f); c.drawCircle(x, y, s * .54f * d, flat(mix(b.color2, b.color3, (x / W).coerceIn(0f, 1f)))); x += s }; y += s * .86f; row++ } }
            Pattern.Stripes -> { c.save(); c.rotate(-32f, cx, cy); val s = 46f * k; var y = -340f; var i = 0; while (y < 800f) { if (i % 4 == 0) c.drawRect(-300f, y, 700f, y + s, flat(b.color2)) else if (i % 4 == 1) c.drawRect(-300f, y, 700f, y + s * .5f, flat(b.color3)); y += s; i++ }; c.restore() }
        }
    }

    /** Lines of the same height of a made-up land: where each small square is crossed by a level, a stretch of line. */
    private fun topo(c: Canvas, b: Background) {
        val k = b.scale; val step = 6; val r = Random(3)
        val hills = List(9) { floatArrayOf(r.nextFloat() * W, r.nextFloat() * H, (60 + r.nextFloat() * 90) * k, .4f + r.nextFloat()) }
        fun z(x: Float, y: Float): Float { var s = 0f; for (h in hills) { val d = hypot(x - h[0], y - h[1]) / h[2]; s += h[3] * Math.exp((-d * d).toDouble()).toFloat() }; return s * 11f }
        val cols = FACE_W / step + 1; val rows = FACE_H / step + 1
        val v = Array(rows + 1) { y -> FloatArray(cols + 1) { x -> z(x * step.toFloat(), y * step.toFloat()) } }
        for (level in 1..18) {
            val p = line(if (level % 4 == 0) b.color3 else b.color2, if (level % 4 == 0) 2.6f else 1.7f)
            for (y in 0 until rows) for (x in 0 until cols) {
                val corners = floatArrayOf(v[y][x], v[y][x + 1], v[y + 1][x + 1], v[y + 1][x]); val at = ArrayList<Float>()
                for (e in 0..3) { val a = corners[e]; val o = corners[(e + 1) % 4]; if ((a < level) == (o < level)) continue; val t = (level - a) / (o - a)
                    at += (when (e) { 0 -> x + t; 1 -> x + 1f; 2 -> x + 1 - t; else -> x.toFloat() }) * step; at += (when (e) { 0 -> y.toFloat(); 1 -> y + t; 2 -> y + 1f; else -> y + 1 - t }) * step }
                for (i in 0 until at.size / 4) c.drawLine(at[4 * i], at[4 * i + 1], at[4 * i + 2], at[4 * i + 3], p)
            }
        }
    }
}
