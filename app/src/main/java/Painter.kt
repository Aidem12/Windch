package io.github.aidem12.caratulas

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.graphics.PathParser
import java.util.IdentityHashMap
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** What the watch would be showing. The distance is in hundredths of a kilometer and the sky is one of the weather's pictures. */
class Sample(val time: String = "1026", val day: Int = 2, val battery: Int = 80, val steps: Int = 7645, val kcal: Int = 328, val second: Int = 36, val date: Int = 23, val month: Int = 12,
             val pulse: Int = 72, val oxygen: Int = 98, val stress: Int = 34, val meters: Int = 366, val degrees: Int = 24, val sky: Int = 13, /** Since the face came up. */ val millis: Int = 0,
             /** The seconds the watch counts by itself, which change a while after the others. */ val counted: Int = second) {
    fun of(source: Int): Int = when (source) {
        Source.HOURS -> time.take(2).toInt(); Source.HOUR_TENS -> time[0] - '0'; Source.HOUR_ONES -> time[1] - '0'
        Source.MINUTES -> time.drop(2).toInt(); Source.MINUTE_TENS -> time[2] - '0'; Source.MINUTE_ONES -> time[3] - '0'
        Source.SECONDS -> second; Source.COUNTED -> counted; Source.SECOND_ONES -> second % 10; Source.DATE -> date; Source.MONTH -> month; Source.WEEKDAY -> day; Source.HALF -> if (of(Source.HOURS) >= 12) 1 else 0
        Source.BATTERY -> battery; Source.STEPS -> steps; Source.GOAL -> min(100, steps / 100); Source.KCAL -> kcal; Source.BURN -> min(100, kcal / 5); Source.PULSE -> pulse; Source.OXYGEN -> oxygen; Source.STRESS -> stress
        Source.METERS -> meters; Source.DEGREES -> degrees; Source.SKY -> sky
        else -> 0
    }
}

/** The middles that can be lined up between parts: icon with icon, number with number (the day and the time count as numbers). */
enum class Row { Icon, Number }

/**
 * Draws a face as the separate pictures the watch puts together: a background and the digits, days and icons on top.
 * The editor shows these same pictures at these same places, so what is seen here is what the watch gets.
 */
class Painter(private val photos: (String) -> Bitmap?) {

    /** A photo as it is loaded. */
    fun picture(photo: String): Bitmap? = photos(photo)

    /** Width and height of a photo as it is loaded. */
    fun sizeOf(photo: String): Pair<Int, Int>? = photos(photo)?.let { it.width to it.height }

    class Drawn(
        val face: Face, val background: Bitmap,
        /** Everything on the face, the background first and the hands last. */
        val elements: List<Element<Bitmap>>, val bounds: Map<Part, Rect>,
        /** How much of the time is hidden by what is in front, from 0 to 1. */
        val hidden: Float,
        /** The height of the middle of each part's icon and number. */
        val rows: Map<Part, Map<Row, Int>>,
    ) {
        fun paint(s: Sample = Sample(), millis: Int = s.millis): Bitmap {
            val out = Bitmap.createBitmap(FACE_W, FACE_H, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            for (e in elements) when (e) {
                is Element.Still -> c.drawBitmap(e.picture, e.x.toFloat(), e.y.toFloat(), null)
                is Element.Choice -> s.of(e.source).let { v -> c.drawBitmap(e.pictures[e.steps?.indexOfLast { v >= it }?.coerceAtLeast(0) ?: (v % e.pictures.size)], e.x.toFloat(), e.y.toFloat(), null) }
                is Element.Number -> number(c, e, s.of(e.source))
                is Element.Moving -> c.drawBitmap(e.pictures[millis / e.millis % e.pictures.size], e.x.toFloat(), e.y.toFloat(), null)
                is Element.Hand -> {
                    // The hour hand moves on with the minutes, and all of them jump to their next place.
                    val v = if (e.source == Source.HOURS) s.of(Source.HOURS) + s.of(Source.MINUTES) / 60f else s.of(e.source).toFloat()
                    c.drawBitmap(e.picture, Matrix().apply { postRotate(v / e.count * e.turn / 10f, HAND_X.toFloat(), HAND_Y.toFloat()); postTranslate(e.x.toFloat(), e.y.toFloat()) }, Paint(Paint.FILTER_BITMAP_FLAG))
                }
            }
            return out
        }

        private fun number(c: Canvas, e: Element.Number<Bitmap>, value: Int) {
            val text = when { e.point != 0 -> "%d.%02d".format(value / 100, value % 100); e.zeros -> "$value".padStart(e.places, '0'); else -> "$value" }
            val row = text.map { it to e.digits[when (it) { '-' -> 10; '.' -> 11; else -> it - '0' }] } + listOfNotNull(e.after?.let { ' ' to it })
            val wide = row.sumOf { it.second.width } + if (e.point != 0) e.point else 0
            var x = e.x - when (e.align) { Align.Center -> wide / 2; Align.Right -> wide; Align.Left -> 0 }
            for ((ch, b) in row) { if (ch == '.') x += e.point; c.drawBitmap(b, x.toFloat(), e.y.toFloat(), null); x += b.width }
        }

        /** How often to paint it again for what moves by itself to be seen moving; null if nothing does. The man takes a step each half second, and looking twice as often loses none. */
        val pace = elements.firstNotNullOfOrNull { (it as? Element.Moving)?.millis } ?: if (face.background.fill == Fill.Vault) 250 else null

        fun art(preview: Bitmap): FaceArt {
            val m = IdentityHashMap<Bitmap, Pixels>()
            return FaceArt(face.name, preview.pixels(), elements.map { e -> e.with { b -> m.getOrPut(b) { b.pixels() } } })
        }
    }

    fun draw(made: Face): Drawn {
        val face = made.inverted()
        val on = ArrayList<Element<Bitmap>>()
        val at = Array(4) { 0 to 0 }
        val bounds = HashMap<Part, Rect>()
        val rows = HashMap<Part, Map<Row, Int>>()
        if (face.time.show) rows[Part.Time] = mapOf(Row.Number to face.time.y)
        if (face.day.show) rows[Part.Day] = mapOf(Row.Number to face.day.y)

        // The time: four digits that take the same room whatever the hour.
        val t = face.time.fitted()
        val dh = t.height; val dw = max(12, (dh * t.width).roundToInt())
        val dotR = t.dotRadius
        val middle = t.middle
        val dots = ArrayList<Pair<Float, Float>>()
        // The minutes may be smaller than the hours.
        val mh = max(12, (dh * t.small).roundToInt()); val mw = if (t.small == 1f) dw else max(8, (dw * t.small).roundToInt())
        if (t.stacked) {
            val wh = 2 * dw + t.gap; val wm = 2 * mw + t.gap; val between = t.gap + 6; val h = dh + mh + between
            // To the side they go apart from each other, half each.
            val far = ((wh - wm) / 2 + t.shift).coerceIn(min(0, wh - FACE_W), max(0, FACE_W - wm))
            val left = min(0, far); val w = max(wh, far + wm) - left
            val x = (t.x - w / 2).coerceIn(0, max(0, FACE_W - w)) - left; val y = (t.y - h / 2).coerceIn(0, max(0, FACE_H - h))
            for (i in 0..1) { at[i] = inside(x + i * (dw + t.gap), y, dw, dh); at[2 + i] = inside(x + far + i * (mw + t.gap), y + dh + between, mw, mh) }
            bounds[Part.Time] = Rect(x + left, y, x + left + w, y + h)
        } else {
            val w = 2 * dw + 2 * mw + 2 * t.gap + middle
            val x = (t.x - w / 2).coerceIn(0, max(0, FACE_W - w)); val y = (t.y - dh / 2).coerceIn(0, FACE_H - dh)
            val m = x + 2 * dw + t.gap + middle; val my = y + (dh - mh) * t.level / 2
            for (i in 0..1) { at[i] = inside(x + i * (dw + t.gap), y, dw, dh); at[2 + i] = inside(m + i * (mw + t.gap), my, mw, mh) }
            bounds[Part.Time] = Rect(x, y, x + w, y + dh)
            if (t.dots) for (k in listOf(.3f, .7f)) dots += x + 2 * dw + t.gap + middle / 2f to y + dh * k
        }

        if (!t.show) { bounds.remove(Part.Time); dots.clear() }

        val b = face.background
        val inverts = b.inverts
        val front = if (b.deep) front(b) else null
        var covered = 0L; var whole = 0L
        fun digits(color: Int, outline: Boolean, i: Int): List<Bitmap> {
            val (x, y) = at[i]; val minute = i > 1
            val own = if (minute && t.small != 1f) t.copy(height = mh) else t
            val key = listOf("time", t.font, own.height, t.width, t.weight, if (inverts) WHITE else color, outline, t.opacity, if (t.ink == Ink.Fade && !inverts) t.color2 else if (t.ink == Ink.Lines) 1 else 0)
            val plain = cached(key) { finished(timeDigits(own, if (inverts) WHITE else color, outline), t, inverts) }
            val colored = if (inverts) cached(key + listOf(y, b.cut, b.over, b.under)) { split(plain, y, b) } else plain
            if (front == null) return colored
            val (n, all) = front.over(x, y, colored[0].width, colored[0].height); covered += n; whole += all
            return if (n == 0L) colored else cached(key + listOf("front", x, y, front.key)) { front.cut(colored, x, y) }
        }
        val two = if (inverts || t.ink == Ink.Fade) t.color else t.color2
        if (t.show) for (i in 0..3) on += Element.Choice(at[i].first, at[i].second, listOf(Source.HOUR_TENS, Source.HOUR_ONES, Source.MINUTE_TENS, Source.MINUTE_ONES)[i],
            digits(if (i < 2) t.color else two, if (i < 2) t.ink == Ink.Outline else t.ink == Ink.Outline || t.ink == Ink.Mixed, i))

        val d = face.day
        if (d.show) {
            val days = cached(listOf("day", face.font, d.size, d.full, d.spaced, d.color)) { dayImages(face) }
            val (x, y) = inside(d.x - days[0].width / 2, d.y - days[0].height / 2, days[0].width, days[0].height)
            on += Element.Choice(x, y, Source.WEEKDAY, if (front == null || d.disc || front.over(x, y, days[0].width, days[0].height).first == 0L) days else front.cut(days, x, y))
            bounds[Part.Day] = around(x to y, days[0]).also { if (d.disc) it.union(disc(d.x, d.y, discRadius(d))) }
        }
        for (p in stats) if (face.stat(p).show) stat(p, face.stat(p), on, bounds, rows)
        // The more things there are, the more of them never change: those can be part of the background.
        val fixed = if (on.size + (if (face.background.fill == Fill.Vault) 6 else 4) > MOST) on.filterIsInstance<Element.Still<Bitmap>>().filterNot { e -> face.background.fill == Fill.Vault && Rect.intersects(Vault.man, Rect(e.x, e.y, e.x + e.picture.width, e.y + e.picture.height)) } else emptyList()
        on -= fixed.toSet()
        if (face.hands.show) {
            fun hand(kind: HandArt.Kind, source: Int, count: Int, turn: Int, top: Boolean) { on += Element.Hand(FACE_W / 2 - HAND_X, FACE_H / 2 - HAND_Y, source, count, turn, cached(listOf("hand", kind, top, face.hands)) { listOf(HandArt.draw(face.hands, kind, top)) }[0]) }
            hand(HandArt.Kind.Hour, Source.HOURS, 24, 7200, false); hand(HandArt.Kind.Minute, Source.MINUTES, 60, 3600, !face.hands.seconds)
            if (face.hands.seconds) hand(HandArt.Kind.Second, Source.SECONDS, 60, 3600, true)
        }

        // The dots and the discs never change, so they are part of the background.
        val background = Bitmap.createBitmap(cached(listOf("background", face.background)) { listOf(background(face.background)) }[0]).copy(Bitmap.Config.ARGB_8888, true)
        val c = Canvas(background)
        if (d.show && d.disc) c.drawCircle(d.x.toFloat(), d.y.toFloat(), discRadius(d), fill(d.discColor))
        for (p in stats) { val s = face.stat(p); if (s.show && s.disc) c.drawCircle(s.x.toFloat(), s.y.toFloat(), discRadius(s, p), fill(s.discColor)) }
        if (front != null) c.saveLayer(null, null)
        for ((x, y) in dots) {
            fun dot(color: Int) = if (t.font.squared) c.drawRect(x - dotR, y - dotR, x + dotR, y + dotR, fill(color)) else c.drawCircle(x, y, dotR, fill(color))
            if (!inverts) { dot(t.color); continue }
            c.save(); c.clipRect(0, 0, FACE_W, b.cut); dot(b.under); c.restore()
            c.save(); c.clipRect(0, b.cut, FACE_W, FACE_H); dot(b.over); c.restore()
        }
        if (front != null) { c.drawBitmap(front.shape, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }); c.restore() }

        for (e in fixed) c.drawBitmap(e.picture, e.x.toFloat(), e.y.toFloat(), null)

        // Who walks goes behind everything else.
        val men = if (b.fill == Fill.Vault) cached(listOf("men", b.tint)) { Vault.men(b.tint, photos) } else emptyList()
        if (men.isNotEmpty()) on.addAll(0, Vault.walking(men))

        return Drawn(face, background, listOf(Element.Still(0, 0, background, whole = true)) + on, bounds, if (whole == 0L) 0f else covered / whole.toFloat(), rows)
    }

    /** What is in front of the time: a picture of the whole screen, opaque where it hides what is behind. */
    private class Front(val shape: Bitmap, val key: Any) {
        /** How many points of a rectangle it hides, looking at one of each nine, and how many were looked at. */
        fun over(x: Int, y: Int, w: Int, h: Int): Pair<Long, Long> {
            var n = 0L; var all = 0L
            for (j in y until min(FACE_H, y + h) step 3) for (i in x until min(FACE_W, x + w) step 3) { all++; if (shape.getPixel(i, j) ushr 24 > 100) n++ }
            return n to all
        }

        fun cut(images: List<Bitmap>, x: Int, y: Int) = images.map { one ->
            one.copy(Bitmap.Config.ARGB_8888, true).also { Canvas(it).drawBitmap(shape, -x.toFloat(), -y.toFloat(), Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }) }
        }
    }

    private fun front(b: Background): Front? {
        val key = if (b.fill == Fill.Pattern) listOf("front", b.pattern, b.scale) else listOf("front", b.photo, b.front, b.cx, b.cy, b.zoom, b.turn)
        val shape = cached(key) { listOf(picture(FACE_W, FACE_H) { c ->
            if (b.fill == Fill.Pattern) Patterns.front(c, b, true)
            else photos(b.photo)?.let { photo -> shape(b)?.let { s ->
                // The shape may be smaller than its photo.
                c.concat(placing(b, photo)); c.scale(photo.width / s.width.toFloat(), photo.height / s.height.toFloat())
                c.drawBitmap(s, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
            } }
        }) }[0]
        return Front(shape, key)
    }

    /** The part of the photo that is in front, in the photo's own points: from a file, or everything lighter than a level. */
    fun shape(b: Background): Bitmap? {
        val level = b.front.removePrefix("light:").takeIf { it != b.front }?.toFloatOrNull() ?: return photos(b.front)
        val photo = photos(b.photo) ?: return null
        return cached(listOf("light", b.photo, level)) {
            val k = min(1f, 900f / max(photo.width, photo.height)); val s = Bitmap.createScaledBitmap(photo, max(1, (photo.width * k).toInt()), max(1, (photo.height * k).toInt()), true).copy(Bitmap.Config.ARGB_8888, false)
            val p = IntArray(s.width * s.height); s.getPixels(p, 0, s.width, 0, 0, s.width, s.height)
            for (i in p.indices) { val v = (.3f * Color.red(p[i]) + .59f * Color.green(p[i]) + .11f * Color.blue(p[i])) / 255f; p[i] = ((v - level + .03f) / .06f * 255).toInt().coerceIn(0, 255) shl 24 }
            listOf(Bitmap.createBitmap(p, s.width, s.height, Bitmap.Config.ARGB_8888))
        }[0]
    }

    /** Where the photo's points go on the screen. */
    fun placing(b: Background, photo: Bitmap): Matrix {
        val scale = max(FACE_W / photo.width.toFloat(), FACE_H / photo.height.toFloat()) * b.zoom
        return Matrix().apply { postTranslate(-b.cx * photo.width, -b.cy * photo.height); postScale(scale, scale); postRotate(b.turn); postTranslate(FACE_W / 2f, FACE_H / 2f) }
    }

    /** What is done to the digits once drawn: from a color to another, stripes, and letting the background show through. */
    private fun finished(images: List<Bitmap>, t: Time, inverts: Boolean): List<Bitmap> {
        val fade = t.ink == Ink.Fade && !inverts
        if (!fade && t.ink != Ink.Lines && t.opacity >= 1f) return images
        return images.map { one -> one.copy(Bitmap.Config.ARGB_8888, true).also { b ->
            val c = Canvas(b); val w = b.width.toFloat(); val h = b.height.toFloat()
            if (fade) c.drawRect(0f, 0f, w, h, Paint(Paint.DITHER_FLAG).apply { shader = LinearGradient(0f, 0f, 0f, h, t.color, t.color2, Shader.TileMode.CLAMP); xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN) })
            // The stripes get thicker towards the bottom.
            if (t.ink == Ink.Lines) { val n = 9; for (i in 1 until n) { val y = h * i / n; val k = h / n * (.12f + .42f * i / n); c.drawRect(0f, y, w, y + k, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }) } }
            if (t.opacity < 1f) c.drawColor((t.opacity * 255).toInt() shl 24, PorterDuff.Mode.DST_IN)
        } }
    }

    /** On a split background everything takes the color of the other half. The time is not done here: a digit can be on both. */
    private fun Face.inverted(): Face {
        val b = background
        if (!b.inverts) return this
        fun ink(y: Int) = if (y < b.cut) b.under else b.over
        fun Stat.on() = if (disc) this else copy(color = ink(y), iconColor = ink(y))
        return stats { it.on() }.copy(day = if (day.disc) day else day.copy(color = ink(day.y)))
    }

    /** Pictures that start at a height of the screen, in the color of the half they are not on. */
    private fun split(images: List<Bitmap>, y: Int, b: Background) = images.map { one ->
        val w = one.width.toFloat(); val h = one.height.toFloat(); val cut = (b.cut - y).toFloat().coerceIn(0f, h)
        one.copy(Bitmap.Config.ARGB_8888, true).also {
            val c = Canvas(it)
            fun paint(color: Int) = Paint().apply { this.color = color; xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN) }
            c.save(); c.clipRect(0f, 0f, w, cut); c.drawRect(0f, 0f, w, h, paint(b.under)); c.restore()
            c.save(); c.clipRect(0f, cut, w, h); c.drawRect(0f, 0f, w, h, paint(b.over)); c.restore()
        }
    }

    /** The digits of a few kinds, to choose from. */
    fun sample(font: Font): Bitmap {
        val h = 76; val images = timeDigits(Time(height = h, width = font.natural, weight = font.line, font = font), WHITE, false)
        return picture(images[0].width * 2 + 8, h) { c -> c.drawBitmap(images[2], 0f, 0f, null); c.drawBitmap(images[5], images[0].width + 8f, 0f, null) }
    }

    /** The ten digits side by side, as those of the time or (h = 0) as the small ones. */
    fun strip(font: Font, h: Int): Bitmap { val d = if (h > 0) timeDigits(Time(height = h, width = font.natural, weight = font.line, font = font), WHITE, false) else cells(font, 26, WHITE, "0123456789%-")
        return picture(d.sumOf { it.width + if (h > 0) 10 else 0 }, d[0].height) { c -> var x = 0f; for (b in d) { c.drawBitmap(b, x, 0f, null); x += b.width + if (h > 0) 10 else 0 } } }

    /** The width for its height that the digits of a letter of the phone have by themselves. */
    fun shapeOf(font: Font): Float { if (font.drawn) return font.natural
        val paint = textPaint(font, 200f, WHITE); val r = (0..9).map { n -> Rect().also { paint.getTextBounds("$n", 0, 1, it) } }; return r.maxOf { it.width() } / (r.maxOf { it.bottom } - r.minOf { it.top }).toFloat() }

    /** The same for the battery, the steps and the calories, which can also wear the phone's letters. */
    fun numberSample(font: Font): Bitmap = cells(font, 100, WHITE, "25").let { (a, b) -> picture(a.width + b.width, a.height) { c -> c.drawBitmap(a, 0f, 0f, null); c.drawBitmap(b, a.width.toFloat(), 0f, null) } }

    private fun inside(x: Int, y: Int, w: Int, h: Int) = x.coerceIn(0, FACE_W - min(w, FACE_W)) to y.coerceIn(0, FACE_H - min(h, FACE_H))

    /** What the watch calls each number, the most digits it has and how many it usually has. */
    private class About(val source: Int, val places: Int, val usual: Int, val after: String = "")
    private fun about(p: Part) = when (p) {
        Part.Battery -> About(Source.BATTERY, 0, 2, "%"); Part.Steps -> About(Source.STEPS, 5, 4); Part.Kcal -> About(Source.KCAL, 5, 3)
        Part.Weather -> About(Source.DEGREES, 3, 2, "°"); Part.Seconds -> About(Source.SECONDS, 2, 2); Part.Pulse -> About(Source.PULSE, 3, 2)
        Part.Oxygen -> About(Source.OXYGEN, 3, 2, "%"); Part.Stress -> About(Source.STRESS, 3, 2)
        Part.Goal -> About(Source.GOAL, 3, 2, "%"); Part.Burn -> About(Source.BURN, 3, 2, "%")
        else -> About(Source.METERS, 0x25, 3, " km")
    }

    /** The icon and the number of a stat, set in their places. */
    private fun stat(part: Part, s: Stat, on: MutableList<Element<Bitmap>>, bounds: MutableMap<Part, Rect>, rows: MutableMap<Part, Map<Row, Int>>) {
        if (part == Part.Date) return date(s, on, bounds, rows)
        if (part == Part.Half) {
            val images = cached(listOf("half", s.font, s.size, s.color)) { words(s.font, s.size, s.color, listOf("AM", "PM")) }
            val (x, y) = inside(s.x - images[0].width / 2, s.y - images[0].height / 2, images[0].width, images[0].height)
            on += Element.Choice(x, y, Source.HALF, images)
            bounds[part] = around(x to y, images[0]).also { if (s.disc) it.union(disc(s.x, s.y, discRadius(s, part))) }; rows[part] = mapOf(Row.Number to s.y)
            return
        }
        val about = about(part)
        // After the digits: the minus or what is shown when there is no value; the temperature has both.
        val plain = cached(listOf("digits", part == Part.Distance, part == Part.Weather, s.font, s.size, s.color)) { cells(s.font, s.size, s.color, "0123456789-" + when (part) { Part.Distance -> "."; Part.Weather -> "-"; else -> "" }) }
        val dw = plain[0].width; val dh = plain[0].height
        // The watch puts what goes after a number at the middle of its height, so both have to be as tall.
        val images = if (s.tail.isEmpty()) plain else cached(listOf("tall", part == Part.Distance, part == Part.Weather, s.font, s.size, s.color)) { plain.map { b0 -> picture(b0.width, dh + below(s)) { it.drawBitmap(b0, 0f, 0f, null) } } }
        // The words of the person, before and after it. What goes before may have accents, so it starts a little higher.
        val up = if (s.lead.isEmpty()) 0 else (s.size * .3f).roundToInt()
        val lead = if (s.lead.isEmpty()) null else cached(listOf("words", s.lead, s.font, s.size, s.color, dh, up)) { listOf(around(s, s.lead, dh, up)) }[0]
        val after = if (s.tail.isNotEmpty()) cached(listOf("words", s.tail, s.font, s.size, s.color, dh, 0)) { listOf(around(s, s.tail, dh, 0)) }[0] else if (about.after.isEmpty() || !s.percent && part != Part.Weather) null else cached(listOf("after", about.after, s.font, s.size, s.color)) {
            if (about.after.length == 1) cells(s.font, s.size, s.color, about.after) else words(s.font, (s.size * .72f).roundToInt(), s.color, listOf(about.after), images[0].height) }[0]
        val point = if (part == Part.Distance) pointWidth(dw) - dw else 0
        val lw = lead?.width ?: 0
        val typical = lw + about.usual * dw + (if (part == Part.Distance) dw + point else 0) + (after?.width ?: 0)
        val look = when { part == Part.Seconds -> Look.None; s.look == Look.Ring && part != Part.Battery && part != Part.Steps || s.look == Look.Cell && part != Part.Battery || s.look == Look.Night && part != Part.Weather || s.look == Look.Corner && part !in leveled -> Look.Icon; else -> s.look }
        val r = ringRadius(s, part)
        val icons = when (look) {
            Look.None -> emptyList()
            Look.Icon -> if (part == Part.Weather) cached(listOf("sky", s.size, s.iconSize, s.iconColor)) { (0 until SkyArt.COUNT).map { SkyArt.draw(it, (s.size * 2.1f * s.iconSize).roundToInt(), s.iconColor) } }
                else cached(listOf("icon", part, s.size, s.iconSize, s.iconColor)) { listOf(icon(part, (s.size * .95f * s.iconSize).roundToInt(), s.iconColor)) }
            Look.Night -> cached(listOf("night", s.size, s.iconSize, s.iconColor)) { Vault.skies((s.size * 2.1f * s.iconSize).roundToInt(), s.iconColor) }
            Look.Cell -> cached(listOf("cell", s.size, s.iconColor)) { (0..10).map { cell((s.size * 1.35f).roundToInt(), it / 10f, s.iconColor) } }
            Look.Corner -> { val west = s.x < FACE_W / 2; val north = s.y < FACE_H / 2; cached(listOf("corner", west, north, s.size, s.iconColor)) { (0..10).map { corner(s.size, west, north, it / 10f, s.iconColor) } } }
            Look.Ring -> cached(listOf("ring", r, s.iconColor)) { (0..10).map { ring(r, it / 10f, s.iconColor) } }
        }
        val iw = icons.firstOrNull()?.width ?: 0; val ih = icons.firstOrNull()?.height ?: 0
        var night: Element<Bitmap>? = null
        fun icon(x: Int, y: Int) {
            val (ix, iy) = inside(x, y, iw, ih)
            on += if (icons.size == 1) Element.Still(ix, iy, icons[0])
                else if (look == Look.Night) Element.Choice(ix, iy, Source.HOURS, icons, Vault.hours).also { night = Element.Choice(ix, iy, Source.HALF, cached(listOf("blinds", iw)) { Vault.blinds(iw) }) }
                else Element.Choice(ix, iy, if (part == Part.Weather) Source.SKY else if (part == Part.Steps || part == Part.Goal) Source.GOAL else if (part == Part.Kcal || part == Part.Burn) Source.BURN else Source.BATTERY, icons, if (part == Part.Weather) icons.indices.toList() else icons.indices.map { it * 10 })
            night?.let { on += it }
        }
        /** With its middle at x, or starting there. The seconds always have two digits, and the distance is held by its end: that is how the watch is known to take them. */
        fun number(x: Int, y: Int, middle: Boolean) {
            val first = if (middle) x - typical / 2 else x; val start = first + lw
            if (lead != null) inside(first, y - up, lead.width, lead.height).let { (lx, ly) -> on += Element.Still(lx, ly, lead) }
            val (align, from) = when { part == Part.Seconds -> Align.Left to start; part == Part.Distance -> Align.Right to first + typical; middle && lead == null -> Align.Center to x; else -> Align.Left to start }
            val (nx, ny) = inside(from, y, 1, dh)
            on += Element.Number(nx, ny, about.source, about.places, align, part == Part.Seconds, images, after, point)
        }
        val box: Rect
        rows[part] = if (look == Look.None) mapOf(Row.Number to s.y) else mapOf(Row.Icon to s.y, Row.Number to s.y)
        when {
            look == Look.Ring -> { icon(s.x - iw / 2, s.y - ih / 2); number(s.x, s.y - dh / 2, true); box = Rect(s.x - iw / 2, s.y - ih / 2, s.x + iw / 2, s.y + ih / 2) }
            look == Look.Corner -> {
                icon(s.x - iw / 2, s.y - ih / 2)
                // In the hollow of the line, a little away from the corner.
                val cx = s.x + (if (s.x < FACE_W / 2) iw else -iw) / 12; val cy = s.y + (if (s.y < FACE_H / 2) ih else -ih) / 12
                if (s.bare) { val b = cached(listOf("icon", part, s.size, s.iconSize, s.iconColor)) { listOf(icon(part, (s.size * .95f * s.iconSize).roundToInt(), s.iconColor)) }[0]
                    inside(cx - b.width / 2, cy - b.height / 2, b.width, b.height).let { (bx, by) -> on += Element.Still(bx, by, b) } }
                else number(cx, cy - dh / 2, true)
                box = Rect(s.x - iw / 2, s.y - ih / 2, s.x + iw / 2, s.y + ih / 2); rows[part] = mapOf(Row.Number to cy)
            }
            look == Look.None -> { number(s.x, s.y - dh / 2, true); box = Rect(s.x - typical / 2, s.y - dh / 2, s.x + typical / 2, s.y + dh / 2) }
            s.beside -> {
                val x = s.x - iw / 2; val text = x + iw + max(4, s.size / 4)
                icon(x, s.y - ih / 2); number(text, s.y - dh / 2, false)
                box = Rect(x, s.y - max(ih, dh) / 2, text + typical, s.y + max(ih, dh) / 2)
            }
            else -> {
                val gap = if (part == Part.Weather) 0 else max(4, s.size / 5); val top = s.y - (ih + gap + dh) / 2
                icon(s.x - iw / 2, top); number(s.x, top + ih + gap, true)
                rows[part] = mapOf(Row.Icon to top + ih / 2, Row.Number to top + ih + gap + dh / 2)
                box = Rect(s.x - max(iw, typical) / 2, top, s.x + max(iw, typical) / 2, top + ih + gap + dh)
            }
        }
        if (s.disc) box.union(disc(s.x, s.y, discRadius(s, part)))
        bounds[part] = box
    }

    /** What some letters and the brackets have under the line. */
    private fun below(s: Stat) = (s.size * .2f).roundToInt()

    /** What the person wrote around a number, on the same line as it: `h` is the height of the digits' pictures and `up` the room above it. */
    private fun around(s: Stat, text: String, h: Int, up: Int): Bitmap {
        val paint = textPaint(s.font, s.size.toFloat(), s.color); val zero = Rect().also { paint.getTextBounds("0", 0, 1, it) }
        // The line under the digits, and what some letters and the brackets have below it.
        val base = (h + zero.height()) / 2f - zero.bottom
        return picture(max(1, ceil(paint.measureText(text)).toInt()), up + h + below(s)) { it.drawText(text, 0f, up + base, paint) }
    }

    /** The day of the month, and its month before or after it. */
    private fun date(s: Stat, on: MutableList<Element<Bitmap>>, bounds: MutableMap<Part, Rect>, rows: MutableMap<Part, Map<Row, Int>>) {
        val images = cached(listOf("digits", false, false, s.font, s.size, s.color)) { cells(s.font, s.size, s.color, "0123456789-") }
        val dw = images[0].width; val dh = images[0].height
        val months = if (s.percent) cached(listOf("months", s.font, s.size, s.color, dh)) { words(s.font, s.size, s.color, MONTHS, dh) } else null
        val gap = if (months != null) max(4, s.size / 4) else 0; val mw = months?.get(0)?.width ?: 0
        val w = 2 * dw + gap + mw
        val (x, y) = inside(s.x - w / 2, s.y - dh / 2, w, dh)
        on += Element.Number(if (s.beside) x + mw + gap else x, y, Source.DATE, 2, Align.Left, true, images)
        if (months != null) on += Element.Choice(if (s.beside) x else x + 2 * dw + gap, y, Source.MONTH, months, (1..12).toList())
        bounds[Part.Date] = Rect(x, y, x + w, y + dh).also { if (s.disc) it.union(disc(s.x, s.y, discRadius(s, Part.Date))) }
        rows[Part.Date] = mapOf(Row.Number to s.y)
    }

    private fun pointWidth(digit: Int) = max(3, (digit * .43f).roundToInt())
    /** The steps have more digits, so their ring is bigger. */
    private fun ringRadius(s: Stat, p: Part) = ceil(s.size * (if (p == Part.Steps) 2.05f else 1.55f)).toInt()

    // ---- the pieces ----

    private val cache = object : LinkedHashMap<Any, List<Bitmap>>(32, .75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<Any, List<Bitmap>>) = size > 130
    }

    /** What was drawn may have words in another language. */
    fun forget() = cache.clear()

    private fun cached(key: Any, make: () -> List<Bitmap>) = cache.getOrPut(key, make)

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    private fun discRadius(d: Day) = d.size * 1.62f
    private fun discRadius(s: Stat, p: Part) = if (s.look == Look.Ring) ringRadius(s, p) * .94f else s.size * 1.95f
    private fun disc(x: Int, y: Int, r: Float) = Rect((x - r).toInt(), (y - r).toInt(), (x + r).toInt(), (y + r).toInt())
    private fun around(at: Pair<Int, Int>, b: Bitmap) = Rect(at.first, at.second, at.first + b.width, at.second + b.height)

    private fun picture(w: Int, h: Int, draw: (Canvas) -> Unit): Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }

    private fun textPaint(font: Font, size: Float, color: Int) = fill(color).apply {
        val f = if (font.drawn) Font.Medium else font
        typeface = Typeface.create(Typeface.create(f.family, Typeface.NORMAL), if (size < 60f) max(400, f.weight) else f.weight, false) // Thin strokes vanish in small text
        textSize = size
        fontFeatureSettings = "tnum, lnum"
    }

    private fun background(b: Background) = picture(FACE_W, FACE_H) { c ->
        val w = FACE_W.toFloat(); val h = FACE_H.toFloat()
        c.drawColor(when (b.fill) { Fill.Vault -> BLACK; Fill.Photo -> b.behind; Fill.Split -> b.over; else -> b.color })
        if (b.fill == Fill.Split) c.drawRect(0f, b.cut.toFloat(), w, h, Paint().apply { color = b.under })
        if (b.fill == Fill.Pattern) Patterns.draw(c, b)
        if (b.fill == Fill.Vault) Vault.still(c, b.tint)
        if (b.fill == Fill.Gradient) c.drawRect(0f, 0f, w, h, Paint(Paint.DITHER_FLAG).apply { shader = LinearGradient(0f, 0f, 0f, h, b.color, b.color2, Shader.TileMode.CLAMP) })
        val photo = if (b.fill == Fill.Photo) photos(b.photo) else null
        if (photo != null) {
            val scale = max(w / photo.width, h / photo.height) * b.zoom
            val m = placing(b, photo)
            c.saveLayer(null, null)
            c.drawBitmap(photo, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {
                if (b.filter != Filter.None) colorFilter = ColorMatrixColorFilter(ColorMatrix().apply {
                    setSaturation(0f)
                    // A little brighter than the plain gray: the color takes light away.
                    if (b.filter == Filter.Tint) postConcat(ColorMatrix().apply { setScale(Color.red(b.tint) / 220f, Color.green(b.tint) / 220f, Color.blue(b.tint) / 220f, 1f) })
                })
            })
            c.concat(m)
            soften(c, photo.width.toFloat(), photo.height.toFloat(), m, scale)
            c.restore()
        }
        if (b.dim > 0f) c.drawColor((b.dim * 255).toInt() shl 24)
        fun shade(k: Float, from: Float, to: Float) = c.drawRect(0f, 0f, w, h, Paint().apply {
            shader = LinearGradient(0f, from, 0f, to, intArrayOf((k * 255).toInt() shl 24, (k * 210).toInt() shl 24, 0), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP)
        })
        if (b.top > 0f) shade(min(1f, b.top * 1.5f), 0f, h * (.35f + .45f * b.top))
        if (b.bottom > 0f) shade(min(1f, b.bottom * 1.2f), h, h * (1f - .55f * b.bottom))
        if (b.marks) marks(c, b)
    }

    /** Where the photo ends inside the screen, it melts into the color behind instead of showing a hard line. */
    private fun soften(c: Canvas, w: Float, h: Float, m: Matrix, scale: Float) {
        val corners = floatArrayOf(0f, 0f, FACE_W.toFloat(), 0f, FACE_W.toFloat(), FACE_H.toFloat(), 0f, FACE_H.toFloat())
        val back = Matrix().also { m.invert(it) }
        back.mapPoints(corners)
        val xs = listOf(0, 2, 4, 6).map { corners[it] }; val ys = listOf(1, 3, 5, 7).map { corners[it] }
        // How much of the screen each side leaves bare, in photo points; the softer the more there is.
        fun edge(bare: Float, x0: Float, y0: Float, dx: Float, dy: Float) {
            if (bare <= 0f) return
            val soft = min(90f, bare * scale * 1.5f) / scale
            c.drawRect(0f, 0f, w, h, Paint().apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
                shader = LinearGradient(x0, y0, x0 + dx * soft, y0 + dy * soft, intArrayOf(BLACK, 0x90000000.toInt(), 0), floatArrayOf(0f, .4f, 1f), Shader.TileMode.CLAMP)
            })
        }
        edge(-xs.min(), 0f, 0f, 1f, 0f); edge(xs.max() - w, w, 0f, -1f, 0f)
        edge(-ys.min(), 0f, 0f, 0f, 1f); edge(ys.max() - h, 0f, h, 0f, -1f)
    }

    /** What goes around the edge, like a dial that follows the shape of the screen. */
    private fun marks(c: Canvas, b: Background) {
        if (b.dial > Dial.Quarters) return dial(c, b)
        val m = if (b.dial == Dial.Numbers) 27f else 13f; val r = if (b.dial == Dial.Numbers) 68f else 80f
        val path = Path().apply {
            moveTo(FACE_W / 2f, m); lineTo(FACE_W - m - r, m); arcTo(FACE_W - m - 2 * r, m, FACE_W - m, m + 2 * r, -90f, 90f, false)
            lineTo(FACE_W - m, FACE_H - m - r); arcTo(FACE_W - m - 2 * r, FACE_H - m - 2 * r, FACE_W - m, FACE_H - m, 0f, 90f, false)
            lineTo(m + r, FACE_H - m); arcTo(m, FACE_H - m - 2 * r, m + 2 * r, FACE_H - m, 90f, 90f, false)
            lineTo(m, m + r); arcTo(m, m, m + 2 * r, m + 2 * r, 180f, 90f, false); close()
        }
        val measure = PathMeasure(path, false)
        val p = FloatArray(2); val t = FloatArray(2)
        val soft = Patterns.mix(b.dialColor, BLACK, .5f)
        fun mark(l: Float, w: Float, color: Int) = c.drawLine(p[0], p[1], p[0] - t[1] * l, p[1] + t[0] * l, fill(color).apply { strokeWidth = w; strokeCap = Paint.Cap.ROUND })
        // Where the hand of a clock would point to, for the ones that mean something.
        fun toward(i: Int, of: Int) {
            val a = 2 * Math.PI * i / of - Math.PI / 2; var low = 0f; var high = 1f
            val want = ((a + Math.PI / 2) / (2 * Math.PI)).toFloat()
            repeat(18) { val mid = (low + high) / 2; measure.getPosTan(measure.length * mid, p, t)
                val at = (Math.atan2((p[1] - FACE_H / 2f).toDouble(), (p[0] - FACE_W / 2f).toDouble()) + Math.PI / 2).mod(2 * Math.PI) / (2 * Math.PI); if (at < want) low = mid else high = mid }
            measure.getPosTan(measure.length * low, p, t)
        }
        when (b.dial) {
            Dial.Ticks -> for (i in 0 until 100) { measure.getPosTan(measure.length * i / 100, p, t); val long = i % 5 == 0; mark(if (long) 15f else 11f, if (long) 4f else 3f, if (!long) (if (b.dialColor == WHITE) 0xFF77748F.toInt() else soft) else b.dialColor) }
            Dial.Minutes -> for (i in 0 until 60) { toward(i, 60); val long = i % 5 == 0; mark(if (long) 20f else 8f, if (long) 5f else 2.5f, if (long) b.dialColor else soft) }
            Dial.Quarters -> for (i in 0 until 12) { toward(i, 12); if (i % 3 == 0) mark(30f, 9f, b.dialColor) else mark(14f, 4f, soft) }
            Dial.Dots -> for (i in 0 until 60) { toward(i, 60); c.drawCircle(p[0], p[1], if (i % 5 == 0) 5f else 2f, fill(if (i % 5 == 0) b.dialColor else soft)) }
            Dial.Numbers -> { val text = textPaint(Font.Medium, 30f, b.dialColor).apply { textAlign = Paint.Align.CENTER }
                for (i in 1..12) { toward(i, 12); c.drawText("$i", p[0], p[1] + 11f, text) } }
            else -> {}
        }
    }

    /** The face of a clock with hands: round marks or numbers, and with the big numbers, marks that follow the screen. */
    private fun dial(c: Canvas, b: Background) {
        val x = FACE_W / 2f; val y = FACE_H / 2f; val soft = Patterns.mix(b.dialColor, BLACK, .5f)
        fun at(i: Int, of: Int, r: Float): Pair<Float, Float> { val a = 2 * Math.PI * i / of; return x + (r * Math.sin(a)).toFloat() to y - (r * Math.cos(a)).toFloat() }
        fun tick(i: Int, of: Int, from: Float, to: Float, w: Float, color: Int) { val (x0, y0) = at(i, of, from); val (x1, y1) = at(i, of, to); c.drawLine(x0, y0, x1, y1, fill(color).apply { strokeWidth = w; strokeCap = Paint.Cap.ROUND }) }
        fun text(t: String, px: Float, py: Float, size: Float, font: Font) { val p = textPaint(font, size, b.dialColor).apply { textAlign = Paint.Align.CENTER }; val box = Rect(); p.getTextBounds(t, 0, t.length, box); c.drawText(t, px, py - box.exactCenterY(), p) }
        when (b.dial) {
            Dial.Circle -> for (i in 0 until 60) if (i % 5 == 0) tick(i, 60, 164f, 184f, 6f, b.dialColor) else tick(i, 60, 178f, 184f, 2.4f, soft)
            Dial.Round -> { for (i in 0 until 60) tick(i, 60, 184f, 188f, if (i % 5 == 0) 4f else 2f, if (i % 5 == 0) b.dialColor else soft); for (i in 1..12) { val (px, py) = at(i, 12, 158f); text("$i", px, py, 32f, Font.Medium) } }
            Dial.Roman -> { for (i in 0 until 60) tick(i, 60, 184f, 188f, if (i % 5 == 0) 4f else 2f, if (i % 5 == 0) b.dialColor else soft)
                listOf("I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII").forEachIndexed { i, t -> val (px, py) = at(i + 1, 12, 156f); c.save(); c.rotate((i + 1) * 30f, px, py); text(t, px, py, 32f, Font.Serif); c.restore() } }
            else -> { text("12", x, 56f, 78f, Font.Condensed); text("6", x, FACE_H - 56f, 78f, Font.Condensed); text("3", FACE_W - 42f, y, 78f, Font.Condensed); text("9", 42f, y, 78f, Font.Condensed)
                for (i in 0 until 12) if (i % 3 != 0) { val a = 2 * Math.PI * i / 12; val s = Math.sin(a).toFloat(); val k = Math.cos(a).toFloat(); val r = min((x - 16) / kotlin.math.abs(s), (y - 16) / kotlin.math.abs(k)).coerceAtMost(214f)
                    c.drawLine(x + s * r, y - k * r, x + s * (r - 26), y - k * (r - 26), fill(b.dialColor).apply { strokeWidth = 8f; strokeCap = Paint.Cap.ROUND }) } }
        }
    }

    private fun timeDigits(t: Time, color: Int, outline: Boolean): List<Bitmap> {
        val h = t.height
        val w = max(12, (h * t.width).roundToInt())
        val line = max(3f, min(h, 2 * w) * .028f)
        if (t.font.drawn) return drawnDigits(t.font, w, h, max(3f, h * t.weight), color, if (outline) line else 0f)
        // A font: every digit is stretched the same way so that the tallest fills the height and the widest fills the width.
        val paint = textPaint(t.font, 200f, color)
        val paths = (0..9).map { n -> Path().also { paint.getTextPath("$n", 0, 1, 0f, 0f, it)
            // Some fonts build a digit from pieces that overlap; joined, the outline doesn't cut through it.
            if (outline) it.op(Path(), Path.Op.UNION) } }
        val boxes = paths.map { p -> RectF().also { p.computeBounds(it, true) } }
        val top = boxes.minOf { it.top }; val bottom = boxes.maxOf { it.bottom }; val wide = boxes.maxOf { it.width() }
        val sy = (h - 2f) / (bottom - top); val sx = (w - 2f) / wide
        return (0..9).map { n -> picture(w, h) { c ->
            val path = Path(paths[n]).apply { transform(Matrix().apply { postTranslate(-boxes[n].centerX(), -top); postScale(sx, sy); postTranslate(w / 2f, 1f) }) }
            ink(c, path, color, if (outline) line else 0f)
        } }
    }

    /** A digit filled, or only its outline (as thick as `line`). */
    private fun ink(c: Canvas, path: Path, color: Int, line: Float) {
        c.drawPath(path, fill(color).apply { if (line > 0f) { style = Paint.Style.STROKE; strokeWidth = 2 * line } })
        // Only the half of the line that falls inside the digit stays, so it is not bigger than a filled one.
        if (line > 0f) c.drawPath(Path(path).apply { toggleInverseFillType() }, Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) })
    }

    /** The digits the app draws itself, with a line of thickness s. */
    private fun drawnDigits(font: Font, w: Int, h: Int, s: Float, color: Int, outline: Float): List<Bitmap> = (0..9).map { n -> picture(w, h) { c ->
        if (font == Font.Round || font == Font.Bubble) {
            val thick = min(s, min(w, h) * .42f)
            val path = PathParser.createPathFromPathData(roundDigit(n, w.toFloat(), h.toFloat(), thick, font == Font.Bubble))
            val p = fill(color).apply { style = Paint.Style.STROKE; strokeWidth = thick; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
            c.drawPath(path, p)
            if (outline > 0f && thick > 2 * outline) c.drawPath(path, p.apply { strokeWidth = thick - 2 * outline; xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) })
        } else ink(c, Numerals.digit(font, n, w.toFloat(), h.toFloat(), min(s, min(w, h) * .32f)), color, outline)
    } }

    private fun dayImages(face: Face): List<Bitmap> {
        val d = face.day
        val names = if (d.full) DAYS else DAYS.map { it.take(3) }
        val paint = textPaint(face.font, d.size.toFloat(), d.color).apply { letterSpacing = if (d.spaced) .13f else 0f; textAlign = Paint.Align.LEFT }
        val boxes = names.map { n -> Rect().also { paint.getTextBounds(n, 0, n.length, it) } }
        val top = boxes.minOf { it.top }; val h = boxes.maxOf { it.bottom } - top + 4
        val w = min(FACE_W, boxes.maxOf { it.width() } + 4)
        return names.indices.map { i -> picture(w, h) { c -> c.drawText(names[i], w / 2f - boxes[i].exactCenterX(), 2f - top, paint) } }
    }

    private fun cells(font: Font, size: Int, color: Int, characters: String) = if (font.drawn) drawnCells(font, size, color, characters) else textCells(font, size, color, characters)

    /** The app's own digits as small as text, with a minus and a % to match them. */
    private fun drawnCells(font: Font, size: Int, color: Int, characters: String): List<Bitmap> {
        val h = (size * .73f).roundToInt()
        val w = (h * max(.52f, font.natural)).roundToInt()
        val s = max(1.8f, h * max(if (font == Font.Digital) .17f else .11f, font.line)) // Thin segments vanish in small numbers
        val gap = max(2, (h * .16f).roundToInt())
        val digits = drawnDigits(font, w, h, s, color, 0f)
        return characters.map { ch ->
            val wide = when (ch) { '%' -> (h * .95f).roundToInt(); '°' -> (h * .62f).roundToInt(); else -> w }
            picture(wide + gap, h + 4) { c ->
                c.translate((gap / 2).toFloat(), 2f)
                val p = fill(color).apply { style = Paint.Style.STROKE; strokeWidth = min(s, h * .15f); strokeCap = if (font.squared) Paint.Cap.BUTT else Paint.Cap.ROUND }
                val k = p.strokeWidth / 2
                when (ch) {
                    '.' -> c.drawCircle(wide + gap / 2f - pointWidth(wide + gap) / 2f, h - k, max(1.4f, k * 1.1f), fill(color))
                    '°' -> c.drawCircle(h * .2f + k, h * .2f + k, h * .2f, p)
                    '-' -> c.drawLine(w * .2f, h / 2f, w * .8f, h / 2f, p)
                    '%' -> {
                        val d = h * .44f
                        for ((x, y) in listOf(k to k, wide - d + k to h - d + k)) RectF(x, y, x + d - 2 * k, y + d - 2 * k).let { if (font.squared) c.drawRect(it, p) else c.drawOval(it, p) }
                        c.drawLine(wide * .22f, h - k, wide * .78f, k, p)
                    }
                    else -> c.drawBitmap(digits[ch - '0'], 0f, 0f, null)
                }
            }
        }
    }

    /** Each character in a picture of its own: all the same size, so the number doesn't move when it changes. */
    private fun textCells(font: Font, size: Int, color: Int, characters: String): List<Bitmap> {
        val paint = textPaint(font, size.toFloat(), color)
        val zero = Rect().also { paint.getTextBounds("0", 0, 1, it) }
        val advance = characters.filter { it != '-' }.maxOf { paint.measureText("$it") }
        val w = ceil(advance).toInt() + 1; val h = zero.height() + 4
        return characters.map { ch -> picture(w, h) { c ->
            val wide = paint.measureText("$ch")
            // The point goes at the end of its picture: the watch brings it closer to the digit before it.
            c.drawText("$ch", if (ch == '.') w - pointWidth(w) / 2f - wide / 2 else (w - wide) / 2, h - 2f - zero.bottom, paint)
        } }
    }

    /** Whole words, all in pictures of the same size, standing on the same line as the digits. `height`: the one the digits have. */
    private fun words(font: Font, size: Int, color: Int, list: List<String>, height: Int = 0): List<Bitmap> {
        val paint = textPaint(font, size.toFloat(), color)
        val zero = Rect().also { paint.getTextBounds("0", 0, 1, it) }
        val w = ceil(list.maxOf { paint.measureText(it) }).toInt() + 2; val h = max(height, zero.height() + 4)
        return list.map { t -> picture(w, h) { c -> c.drawText(t, (w - paint.measureText(t)) / 2, h - 2f - zero.bottom, paint) } }
    }

    private fun icon(part: Part, size: Int, color: Int) = picture(size, size) { c ->
        c.scale(size / 24f, size / 24f)
        c.drawPath(PathParser.createPathFromPathData(ICONS.getValue(if (part == Part.Burn) Part.Kcal else part)), fill(color))
    }

    private fun cell(w: Int, level: Float, color: Int): Bitmap {
        val h = max(10, (w * .52f).roundToInt())
        return picture(w, h) { c ->
            val s = max(1.6f, h * .11f); val body = RectF(s / 2, s / 2, w - s * 2.4f, h - s / 2)
            c.drawRoundRect(body, h * .28f, h * .28f, fill(color).apply { style = Paint.Style.STROKE; strokeWidth = s })
            c.drawRoundRect(RectF(w - s * 1.5f, h * .32f, w.toFloat(), h * .68f), s, s, fill(color))
            val inner = RectF(body).apply { inset(s * 1.4f, s * 1.4f) }
            if (level > 0f) c.drawRoundRect(inner.left, inner.top, inner.left + max(s, inner.width() * level), inner.bottom, h * .12f, h * .12f, fill(color))
        }
    }

    private fun ring(r: Int, level: Float, color: Int): Bitmap {
        val s = max(4f, r * .2f)
        return picture(2 * r, 2 * r) { c ->
            val box = RectF(s / 2, s / 2, 2 * r - s / 2, 2 * r - s / 2)
            val p = fill(color).apply { style = Paint.Style.STROKE; strokeWidth = s; strokeCap = Paint.Cap.ROUND }
            c.drawOval(box, fill(color).apply { style = Paint.Style.STROKE; strokeWidth = s; alpha = 64 })
            if (level >= 1f) c.drawOval(box, p) else if (level > 0f) c.drawArc(box, -90f, 360f * level, false, p)
        }
    }

    /** A line bent around a corner of the screen, filled from its lower end: with the size of the ones in the watch's own faces when the numbers are of 24. */
    private fun corner(size: Int, west: Boolean, north: Boolean, level: Float, color: Int): Bitmap {
        val (w, h) = cornerSize(size); val s = cornerWidth(w); val k = s / 2; val r = cornerBend(w)
        return picture(w, h) { c ->
            // Drawn for the upper left corner, from the end of the upright part, and turned over for the others.
            if (!west) c.scale(-1f, 1f, w / 2f, 0f)
            if (!north) c.scale(1f, -1f, 0f, h / 2f)
            val line = Path().apply { moveTo(k, h - k); lineTo(k, k + r); arcTo(RectF(k, k, k + 2 * r, k + 2 * r), 180f, 90f); lineTo(w - k, k) }
            val p = fill(color).apply { style = Paint.Style.STROKE; strokeWidth = s; strokeCap = Paint.Cap.ROUND }
            c.drawPath(line, Paint(p).apply { alpha = 64 })
            if (level > 0f) { val m = PathMeasure(line, false); val part = Path()
                if (north) m.getSegment(0f, m.length * level, part, true) else m.getSegment(m.length * (1 - level), m.length, part, true)
                c.drawPath(part, p) }
        }
    }

    companion object {
        fun cornerWidth(w: Int) = max(4f, w * .11f)
        fun cornerBend(w: Int) = w * .6f
        fun cornerSize(size: Int) = (size * 4.25f).roundToInt() to (size * 5.5f).roundToInt()
        /** The watch's own faces have up to 24 things on them. */
        private const val MOST = 24
        val MONTHS get() = listOf(tr("ENE", "JAN"), "FEB", "MAR", tr("ABR", "APR"), "MAY", "JUN", "JUL", tr("AGO", "AUG"), "SEP", "OCT", "NOV", tr("DIC", "DEC"))
        val DAYS get() = listOf(tr("LUNES", "MONDAY"), tr("MARTES", "TUESDAY"), tr("MIÉRCOLES", "WEDNESDAY"), tr("JUEVES", "THURSDAY"), tr("VIERNES", "FRIDAY"), tr("SÁBADO", "SATURDAY"), tr("DOMINGO", "SUNDAY"))

        val ICONS = mapOf(
            Part.Kcal to "M12,2C13,6 18,8.5 18,14A6,6 0 0 1 6,14C6,11.500 7.200,10 8.500,8.800C8.700,11 9.500,12 10.500,12C12.500,9 10.500,6 12,2Z",
            Part.Pulse to "M12,21.350l-1.450,-1.320C5.400,15.360 2,12.280 2,8.500 2,5.420 4.420,3 7.500,3c1.740,0 3.410,0.810 4.500,2.090C13.090,3.810 14.760,3 16.500,3 19.580,3 22,5.420 22,8.500c0,3.780 -3.400,6.860 -8.550,11.540L12,21.350z",
            Part.Oxygen to "M12,2C12,2 5,10 5,15A7,7 0 0 0 19,15C19,10 12,2 12,2Z",
            Part.Stress to "M12,4m-2,0a2,2 0 1 1 4 0a2,2 0 1 1 -4 0M21,16v-2c-2.240,0 -4.160,-0.960 -5.600,-2.680l-1.340,-1.600C13.680,9.260 13.120,9 12.530,9h-1.050c-0.590,0 -1.150,0.260 -1.530,0.720l-1.340,1.600C7.160,13.040 5.240,14 3,14v2c2.770,0 5.190,-1.170 7,-3.250V15l-3.880,1.550C5.450,16.820 5,17.480 5,18.210C5,19.200 5.800,20 6.790,20H17.100c0.850,0 1.650,-0.500 1.860,-1.320c0.200,-0.910 -0.280,-1.760 -1.080,-2.130L14,15v-2.250C15.810,14.830 18.230,16 21,16z",
            Part.Distance to "M12,2C8.130,2 5,5.130 5,9c0,5.250 7,13 7,13s7,-7.750 7,-13C19,5.130 15.870,2 12,2zM12,11.500c-1.380,0 -2.500,-1.120 -2.500,-2.500s1.120,-2.500 2.500,-2.500 2.500,1.120 2.500,2.500 -1.120,2.500 -2.500,2.500z",
            Part.Goal to "M14.400,6L14,4H5v17h2v-7h5.600l0.400,2h7V6z",
            Part.Battery to "M13.500,2L5,13.500H10.500L9.500,22L19,10H13Z",
            Part.Steps to "M7.500,3C5,3 4,5.500 4.300,8C4.500,9.800 5.300,11 5.500,12.500H9.500C9.700,11 10.700,9.500 10.700,7.300C10.700,4.800 9.500,3 7.500,3ZM5.600,14C5.700,16 6.400,17 7.700,17S9.700,16 9.600,14Z" +
                "M16.500,7C14.500,7 13.300,8.800 13.300,11.300C13.300,13.500 14.300,15 14.500,16.500H18.500C18.700,15 19.500,13.800 19.700,12C20,9.500 19,7 16.500,7ZM14.400,18C14.300,20 15,21 16.300,21S18.300,20 18.400,18Z",
        )

        /** The round digits: one line of thickness s inside a w × h box. */
        fun roundDigit(n: Int, w: Float, h: Float, s: Float, thick: Boolean = false): String {
            val a = s / 2; val b = w - s / 2; val t = s / 2; val bt = h - s / 2
            val wide = b - a; val tall = bt - t; val r = wide / 2; val m = t + tall * .48f
            val e = min(r, tall * .235f); val k = t + tall * .38f; val cx = w / 2
            return when (n) {
                0 -> { val q = min(r, tall / 2); "M$a,${t + q}A$r,$q 0 0 1 $b,${t + q}V${bt - q}A$r,$q 0 0 1 $a,${bt - q}Z" }
                1 -> "M${cx - wide * .3f},${t + tall * .13f}L${cx + wide * .08f},${t}V$bt"
                2 -> "M$a,${t + e}A$r,$e 0 0 1 $b,${t + e}C$b,${t + e + tall * .22f} ${a + wide * .35f},${bt - tall * .3f} $a,${bt}H$b"
                3 -> "M$a,${t + e}A$r,$e 0 0 1 $b,${t + e}V${m - e}A$r,$e 0 0 1 $cx,${m}A$r,$e 0 0 1 $b,${m + e}V${bt - e}A$r,$e 0 0 1 $a,${bt - e}"
                4 -> "M${a + wide * .62f},${t}L$a,${t + tall * .72f}H${b}M${a + wide * .72f},${t + tall * .45f}V$bt"
                // With a thick line the corner of the usual one sticks out as a bump.
                5 -> if (thick) "M${b - wide * .04f},${t}H${a + wide * .08f}L${a + wide * .04f},${k + e * .2f}C${a + wide * .2f},${k + e * .02f} ${a + wide * .34f},$k $cx,${k}A$r,$e 0 0 1 $b,${k + e}V${bt - e}A$r,$e 0 0 1 $a,${bt - e}" else "M${b - wide * .05f},${t}H${a + wide * .06f}L$a,${k + e * .75f}A$r,$e 0 0 1 $b,${k + e}V${bt - e}A$r,$e 0 0 1 $a,${bt - e}"
                6 -> "M${a + wide * .78f},${t}C${a + wide * .4f},${t + tall * .17f} $a,${t + tall * .3f} $a,${k + e}V${bt - e}A$r,$e 0 0 0 $b,${bt - e}V${k + e}A$r,$e 0 0 0 $a,${k + e}"
                7 -> "M$a,${t}H${b}L${a + wide * .3f},$bt"
                8 -> { val x = wide * .05f; "M$cx,${t}A${r - x},$e 0 0 1 ${b - x},${t + e}V${m - e}A${r - x},$e 0 0 1 ${a + x},${m - e}V${t + e}A${r - x},$e 0 0 1 $cx,${t}M$cx,${m}" +
                    "A$r,$e 0 0 1 $b,${m + e}V${bt - e}A$r,$e 0 0 1 $a,${bt - e}V${m + e}A$r,$e 0 0 1 $cx,$m" }
                else -> { fun f(x: Float, y: Float) = "${w - x},${h - y}"
                    "M${f(a + wide * .78f, t)}C${f(a + wide * .4f, t + tall * .17f)} ${f(a, t + tall * .3f)} ${f(a, k + e)}V${h - (bt - e)}A$r,$e 0 0 0 ${f(b, bt - e)}V${h - (k + e)}A$r,$e 0 0 0 ${f(a, k + e)}" }
            }
        }
    }
}

fun Bitmap.pixels() = Pixels(width, height, IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) })
