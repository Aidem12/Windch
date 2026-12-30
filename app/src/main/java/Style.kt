package io.github.aidem12.caratulas

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** The arrangements of the first designs, to put on any face. */
val layouts: List<Face> by lazy { starters().take(6) }

/** This face with the places, sizes and shapes of another; its background, its fonts and its colors stay. */
fun Face.arranged(l: Face): Face {
    // The colors of something inside a disc only work with that disc.
    fun Stat.like(o: Stat) = o.copy(color = if (o.disc || disc) o.color else color, iconColor = if (o.disc || disc) o.iconColor else iconColor, discColor = o.discColor, font = font)
    return copy(
        // The round digits take the shape of each arrangement; the others look right only in their own.
        time = (if (time.font == Font.Round || time.font.natural == 0f) l.time.copy(font = time.font) else l.time.with(time.font).copy(weight = time.lineFor()))
            .copy(show = time.show, ink = time.ink, color = time.color, color2 = time.color2, opacity = time.opacity),
        day = l.day.copy(color = if (l.day.disc || day.disc) l.day.color else day.color, discColor = l.day.discColor),
        battery = battery.like(l.battery), steps = steps.like(l.steps), kcal = kcal.like(l.kcal),
    )
}

/** The Pip-Boy as it was at first: its places, its sizes and its green. */
fun Face.ordered(): Face = starters().first { it.background.fill == Fill.Vault }.copy(id = id, name = name)

/** How thick the line is for digits in their own shape: it goes with their width, as long ones keep the line they had. */
private fun Time.lineFor() = if (width >= font.natural) weight else min(.28f, weight * font.natural / width)

/** One color for everything that is not plain: the day, the icons, and the minutes when they have a color of their own. */
fun Face.tinted(c: Int): Face {
    // That screen has a single color.
    if (background.fill == Fill.Vault) return stats { if (it.disc) it else it.copy(color = c, iconColor = c) }.copy(day = if (day.disc) day else day.copy(color = c), time = time.copy(color = c, color2 = c), hands = hands.copy(secondColor = c), background = background.copy(tint = c))
    return stats { if (it.disc) it else it.copy(iconColor = c) }.copy(day = if (day.disc) day else day.copy(color = c), hands = hands.copy(secondColor = c),
        time = if (time.color2 != time.color) time.copy(color2 = c) else time)
}

/** Up to four lively colors taken from the background, light enough to read on black. */
fun tones(background: Bitmap): List<Int> {
    val weight = FloatArray(12); val sum = Array(12) { FloatArray(3) }
    val hsv = FloatArray(3)
    for (y in 0 until FACE_H step 6) for (x in 0 until FACE_W step 6) {
        Color.colorToHSV(background.getPixel(x, y), hsv)
        val w = hsv[1] * hsv[2]
        if (hsv[1] < .15f || hsv[2] < .12f) continue
        val bin = (hsv[0] / 30f).toInt() % 12
        weight[bin] += w
        sum[bin][0] += hsv[0] * w; sum[bin][1] += hsv[1] * w; sum[bin][2] += hsv[2] * w
    }
    val most = weight.max()
    return weight.indices.filter { weight[it] > 0f && weight[it] > most * .04f }.sortedByDescending { weight[it] }.take(4).map {
        val w = weight[it]
        Color.HSVToColor(floatArrayOf(sum[it][0] / w, min(.75f, sum[it][1] / w), max(.92f, sum[it][2] / w)))
    }
}

private fun light(c: Int): Double {
    fun f(v: Int): Double { val s = v / 255.0; return if (s <= .04045) s / 12.92 else Math.pow((s + .055) / 1.055, 2.4) }
    return .2126 * f(Color.red(c)) + .7152 * f(Color.green(c)) + .0722 * f(Color.blue(c))
}

/**
 * What a part really covers: its box, but for a line around a corner, which is mostly hollow. Of that one, the line in small pieces
 * and, last, more or less where its number or its icon goes.
 */
private fun Painter.Drawn.solid(p: Part, box: Rect): List<Rect> {
    val s = if (p in leveled) face.stat(p) else return listOf(box)
    if (s.look != Look.Corner || s.disc) return listOf(box)
    val (w, h) = Painter.cornerSize(s.size); val thick = Painter.cornerWidth(w); val k = thick / 2; val r = Painter.cornerBend(w)
    val west = s.x < FACE_W / 2; val north = s.y < FACE_H / 2; val left = s.x - w / 2; val top = s.y - h / 2
    fun piece(x: Float, y: Float): Rect {
        val cx = left + if (west) x else w - x; val cy = top + if (north) y else h - y
        // The line has no empty margin, and what is compared takes one of 3 for granted.
        return Rect((cx - k).roundToInt() - 3, (cy - k).roundToInt() - 3, (cx + k).roundToInt() + 3, (cy + k).roundToInt() + 3)
    }
    val out = ArrayList<Rect>()
    var y = h - k; while (y > k + r) { out += piece(k, y); y -= k }
    for (i in 0..12) { val a = Math.PI / 2 * i / 12; out += piece(k + r - r * cos(a).toFloat(), k + r - r * sin(a).toFloat()) }
    var x = k + r; while (x < w - k) { out += piece(x, k); x += k }
    val cx = s.x + (if (west) w else -w) / 12; val cy = s.y + (if (north) h else -h) / 12
    val iw = (s.size * if (s.bare) .95f * s.iconSize else if (p == Part.Steps) 3.2f else 2.2f).roundToInt(); val ih = (s.size * if (s.bare) .95f * s.iconSize else .8f).roundToInt()
    return out + Rect(cx - iw / 2, cy - ih / 2, cx + iw / 2, cy + ih / 2)
}

/** What would look wrong on the watch, the worst first: text that can't be told from the background, parts on top of others or cut by a corner. */
fun Painter.Drawn.problem(): String? {
    fun colors(p: Part) = when (p) { Part.Time -> listOf(face.time.color, face.time.color2); Part.Day -> listOf(face.day.color); else -> face.stat(p).let { listOf(if (it.look == Look.Corner && it.bare && p in leveled) it.iconColor else it.color) } }
    val parts = bounds.entries.sortedBy { it.key }.map { it.key to solid(it.key, it.value) }
    for ((p, all0) in parts) {
        if (p == Part.Time && face.background.inverts) continue
        val r = all0.last()
        var all = 0.0; var n = 0
        for (y in max(0, r.top) until min(FACE_H, r.bottom) step 5) for (x in max(0, r.left) until min(FACE_W, r.right) step 5) { all += light(background.getPixel(x, y)); n++ }
        val behind = if (n == 0) 0.0 else all / n
        if (colors(p).any { val c = light(it); (max(c, behind) + .05) / (min(c, behind) + .05) < 1.9 }) return tr("${p.article} casi no se distingue${if (p.many) "n" else ""} del fondo", "${p.article} ${if (p.many) "are" else "is"} hard to see against the background")
    }
    for (i in parts.indices) for (j in i + 1 until parts.size) {
        val (p, a) = parts[i]; val (q, b) = parts[j]
        // Without a small margin, which the pictures have empty.
        if (a.any { m -> b.any { n -> Rect.intersects(Rect(m).apply { inset(3, 3) }, Rect(n).apply { inset(3, 3) }) } })
            return tr("${q.article} se encima${if (q.many) "n" else ""} con ${p.article.replaceFirstChar { it.lowercase() }}", "${q.article} ${if (q.many) "overlap" else "overlaps"} ${if (p == Part.Half) p.article else p.article.replaceFirstChar { it.lowercase() }}")
    }
    val round = FACE_W * .236f
    for ((p, pieces) in parts) {
        val out = pieces.flatMap { r -> listOf(r.left to r.top, r.right to r.top, r.left to r.bottom, r.right to r.bottom) }.any { (x, y) ->
            val dx = max(round - x, x - (FACE_W - round)); val dy = max(round - y, y - (FACE_H - round))
            dx > 0 && dy > 0 && hypot(dx, dy) > round + 6
        }
        if (out) return tr("${p.article} se corta${if (p.many) "n" else ""} en la esquina", "${p.article} ${if (p.many) "are" else "is"} cut off at the corner")
    }
    return null
}
