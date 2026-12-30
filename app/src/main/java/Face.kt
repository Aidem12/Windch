package io.github.aidem12.caratulas

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import org.json.JSONArray
import org.json.JSONObject

/** How a face is drawn: what the editor changes and what is kept on the phone. Positions are the centers, in watch pixels. */
data class Face(
    val id: String,
    val name: String,
    val background: Background = Background(),
    val time: Time = Time(),
    val day: Day = Day(),
    val battery: Stat = Stat(95, 376),
    val steps: Stat = Stat(195, 392),
    val kcal: Stat = Stat(295, 376),
    /** The font of the day; each number has its own. */
    val font: Font = Font.Medium,
    val hands: Hands = Hands(),
    /** The rest of what the watch knows; the ones that are not here are not shown. */
    val more: Map<Part, Stat> = emptyMap(),
) {
    /** Any of the parts that are an icon and a number. */
    fun stat(p: Part): Stat = when (p) { Part.Battery -> battery; Part.Steps -> steps; Part.Kcal -> kcal; else -> more[p] ?: usual(p).like(this) }
    fun with(p: Part, s: Stat): Face = when (p) { Part.Battery -> copy(battery = s); Part.Steps -> copy(steps = s); Part.Kcal -> copy(kcal = s); else -> copy(more = more + (p to s)) }
    /** The same change to every one of them. */
    fun stats(change: (Stat) -> Stat) = copy(battery = change(battery), steps = change(steps), kcal = change(kcal), more = more.mapValues { change(it.value) })
}

/** Without a photo that is gone. */
fun Face.without(photo: String) = if (background.photo != photo) this else copy(background = background.copy(fill = if (background.fill == Fill.Photo) Fill.Color else background.fill, photo = "", front = "", depth = false))

/** The parts of a face that can be touched in the editor. */
enum class Part(private val name1: Two, private val name2: Two = Two(""), val many: Boolean = false) {
    Background(Two("Fondo", "Background"), Two("El fondo", "The background")), Time(Two("Hora", "Time"), Two("La hora", "The time")), Day(Two("Día", "Day"), Two("El día", "The day")),
    Battery(Two("Batería", "Battery"), Two("La batería", "The battery")), Steps(Two("Pasos", "Steps"), Two("Los pasos", "Steps"), true), Kcal(Two("Calorías", "Calories"), Two("Las calorías", "Calories"), true),
    Weather(Two("Temperatura", "Temperature"), Two("La temperatura", "The temperature")), Date(Two("Fecha", "Date"), Two("La fecha", "The date")), Seconds(Two("Segundos", "Seconds"), Two("Los segundos", "Seconds"), true), Half(Two("AM/PM"), Two("El AM/PM", "AM/PM")),
    Pulse(Two("Pulso", "Heart rate"), Two("El pulso", "Heart rate")), Oxygen(Two("Oxígeno", "Oxygen"), Two("El oxígeno", "Oxygen")), Stress(Two("Estrés", "Stress"), Two("El estrés", "Stress")), Distance(Two("Distancia", "Distance"), Two("La distancia", "Distance")),
    Goal(Two("Meta de pasos", "Step goal"), Two("La meta de pasos", "The step goal")), Burn(Two("Meta de calorías", "Calorie goal"), Two("La meta de calorías", "The calorie goal")),;

    val label get() = name1.now
    /** With its article, to begin a sentence. */
    val article get() = name2.now
}

/** The ones that are an icon and a number, or something as simple. */
val stats = Part.entries.filter { it > Part.Day }

/** With the colors and the letter this face already has, so that what is added looks like the rest of it. */
private fun Stat.like(f: Face): Stat {
    val there = (listOf(f.steps, f.kcal, f.battery) + f.more.values).filter { it.show && !it.disc }
    val one = there.firstOrNull { it.look != Look.None } ?: there.firstOrNull()
    val accent = there.firstOrNull { it.look != Look.None }?.iconColor ?: if (f.day.show && !f.day.disc) f.day.color else if (f.hands.show) f.hands.color else f.time.color2
    return copy(iconColor = accent, color = one?.color ?: if (f.hands.show) f.hands.color else f.time.color, font = one?.font ?: font)
}

/** The colors that the pulse, the oxygen, the stress and the distance had at first, each its own. */
private val loud = mapOf(Part.Pulse to 0xFFFA2D48.toInt(), Part.Oxygen to 0xFFFF453A.toInt(), Part.Stress to 0xFFBF5AF2.toInt(), Part.Distance to 0xFF30D158.toInt())

/** A face of an earlier version with all its icons in one color. What the person painted by hand stays. */
fun Face.quiet(): Face {
    val own = starters().firstOrNull { it.id == id }
    if (id == "ac" || id == "ad") return stats { s -> if (s.iconColor in loud.values || s.iconColor == 0xFFFF9F0A.toInt()) s.copy(iconColor = own!!.steps.iconColor) else s }
    val accent = usual(Part.Pulse).like(copy(more = more - loud.keys)).iconColor
    return copy(more = more.mapValues { (p, s) -> if (s.iconColor == loud[p]) s.copy(iconColor = accent) else s })
}

/** The Pip-Boy of an earlier version had the stress beside its RADAWAY, which most of the time has no value. */
fun Face.cured(): Face {
    val s = more[Part.Stress]
    return if (background.fill == Fill.Vault && s?.lead == "RADAWAY (" && Part.Burn !in more) copy(more = more - Part.Stress + (Part.Burn to s)) else this
}

/** As the app brought it, if it is one of its own and has been changed. */
fun Face.original(): Face? = starters().firstOrNull { it.id == id }?.takeIf { it != this }

/** Where each one appears the first time it is shown. */
private fun usual(p: Part) = when (p) {
    Part.Weather -> Stat(195, 330, false, 26)
    Part.Date -> Stat(195, 90, false, 24, Look.None)
    Part.Seconds -> Stat(330, 130, false, 34, Look.None)
    Part.Half -> Stat(60, 130, false, 24, Look.None)
    Part.Pulse -> Stat(75, 320, false)
    Part.Oxygen -> Stat(315, 320, false)
    Part.Stress -> Stat(75, 120, false)
    else -> Stat(315, 120, false)
}

enum class Fill { Photo, Color, Gradient, Split, Pattern, Vault }

enum class Filter(private val words: Two) { None(Two("Original")), Gray(Two("Blanco y negro", "Black & white")), Tint(Two("De un color", "Tinted")); val label get() = words.now }

/** How the digits of the time are filled. Mixed: the hours filled and the minutes only their outline. */
enum class Ink(private val words: Two) { Full(Two("Rellenos", "Filled")), Outline(Two("Contorno", "Outline")), Mixed(Two("Mixtos", "Mixed")), Fade(Two("Degradado", "Gradient")), Lines(Two("Rayados", "Lined")); val label get() = words.now }

/** What goes around the face. */
enum class Dial(private val words: Two) { Ticks(Two("Rayas", "Ticks")), Minutes(Two("Minutos", "Minutes")), Dots(Two("Puntos", "Dots")), Numbers(Two("Números", "Numbers")), Quarters(Two("Cuartos", "Quarters")), Circle(Two("Círculo", "Circle")), Big(Two("Grandes", "Large")), Roman(Two("Romanos", "Roman")), Round(Two("Redondos", "Round")); val label get() = words.now }

data class Background(
    val fill: Fill = Fill.Color,
    /** "asset:3.jpg" for the ones that come with the app, else a file of the app's photos folder. */
    val photo: String = "",
    /** The point of the photo (0 to 1) that is at the center of the watch, how big it is (1 just covers it), and its turn. */
    val cx: Float = .5f, val cy: Float = .5f, val zoom: Float = 1f, val turn: Float = 0f,
    val color: Int = BLACK, val color2: Int = 0xFF0A2A5A.toInt(),
    val dim: Float = 0f, val top: Float = 0f, val bottom: Float = 0f,
    val marks: Boolean = false,
    /** What shows where the photo doesn't reach. Its own color: the ones of the other backgrounds never show through a photo. */
    val behind: Int = BLACK,
    /** The color of a photo in one color, and that of the Pip-Boy. */
    val filter: Filter = Filter.None, val tint: Int = 0xFF8FDCFF.toInt(),
    /** Split: a color over another, where one ends, and whether everything on them takes the opposite color. */
    val over: Int = BLACK, val under: Int = WHITE, val split: Float = .5f, val invert: Boolean = true,
    val pattern: Pattern = Pattern.Hills, val color3: Int = 0xFFFF9F0A.toInt(), val scale: Float = 1f,
    val dial: Dial = Dial.Ticks, val dialColor: Int = WHITE,
    /** Whether the time and the day go behind what is in front, and what that is: "light:0.30" (all that is lighter than that) or a file with its shape. */
    val depth: Boolean = false, val front: String = "",
) {
    /** Whether something can be in front of the time. */
    val deep get() = depth && (fill == Fill.Photo && photo.isNotEmpty() && front.isNotEmpty() || fill == Fill.Pattern && pattern.front)
    val inverts get() = fill == Fill.Split && invert
    val cut get() = (FACE_H * split).roundToInt()
}

/**
 * Natural and line: the width and the thickness (for its height) a digit of the time looks best with. The ones with a family are letters of the phone;
 * the ones without it are drawn by the app and have only numbers. `own`: only the phones of one brand have it.
 */
enum class Font(private val words: Two, val family: String, val weight: Int, val natural: Float, val line: Float = 0f, val own: Boolean = false) {
    Round(Two("Redonda", "Round"), "", 0, .43f, .104f),
    Soft(Two("Suave", "Soft"), "", 0, .8f, .17f),
    Square(Two("Cuadrada", "Square"), "", 0, .78f, .17f),
    Bubble(Two("Globo", "Bubble"), "", 0, .72f, .19f),
    Block(Two("Bloque", "Block"), "", 0, .84f, .255f),
    Sport(Two("Deportiva", "Sport"), "", 0, .76f, .2f),
    Tube(Two("Tubo", "Tube"), "", 0, .8f, .15f),
    Capsule(Two("Cápsulas", "Capsule"), "", 0, .68f, .15f),
    Stencil(Two("Plantilla", "Stencil"), "", 0, .82f, .21f),
    Elegant(Two("Elegante", "Elegant"), "", 0, .78f, .2f),
    Western(Two("Retro"), "", 0, .84f, .2f),
    Shadow(Two("Sombra", "Shadow"), "", 0, .86f, .19f),
    Speed(Two("Veloz", "Speed"), "", 0, .98f, .18f),
    Lines(Two("Líneas", "Lines"), "", 0, .84f, .22f),
    Cut(Two("Cortada", "Cut"), "", 0, .8f, .19f),
    Slanted(Two("Inclinada", "Slanted"), "", 0, .9f, .16f),
    Digital(Two("Digital"), "", 0, .6f, .13f),
    Dots(Two("Puntos", "Dots"), "", 0, .72f),
    Pixel(Two("Píxel", "Pixel"), "", 0, .72f),
    Tiles(Two("Mosaico", "Tiles"), "", 0, .72f),
    Gems(Two("Rombos", "Gems"), "", 0, .76f),
    Medium(Two("Media", "Medium"), "sans-serif", 600, .72f),
    Thin(Two("Fina", "Thin"), "sans-serif", 200, .72f),
    Black(Two("Gruesa", "Bold"), "sans-serif", 900, .73f),
    Condensed(Two("Estrecha", "Condensed"), "sans-serif-condensed", 700, .62f),
    Serif(Two("Clásica", "Serif"), "serif", 700, .74f),
    Mono(Two("Máquina", "Mono"), "monospace", 700, .72f),
    Typewriter(Two("Teletipo", "Typewriter"), "serif-monospace", 400, .66f),
    Casual(Two("A mano", "Casual"), "casual", 400, .74f),
    Script(Two("Cursiva", "Script"), "cursive", 700, .74f),
    MiRound(Two("Curva", "Curve"), "miclock-misansround-medium", 400, .74f, own = true),
    MiWide(Two("Expandida", "Expanded"), "miclock-gulfs-display-extra-expanded-italic", 400, 1.1f, own = true),
    MiFine(Two("Boutique"), "miclock-chamberi-display-semibold", 400, .74f, own = true),
    MiSlope(Two("Boutique cursiva", "Boutique Italic"), "miclock-chamberi-display-semibold-italic", 400, .8f, own = true),
    MiQing(Two("Moderna", "Modern"), "miclock-qinghe-75w", 400, .74f, own = true),
    MiBrush(Two("Cartel", "Poster"), "miclock-beihaibei-sc-regular", 400, .74f, own = true),
    MiInter(Two("Neutra", "Neutral"), "miclock-inter-scaled-medium", 400, .74f, own = true);

    /** Drawn by the app. */
    val label get() = words.now
    val drawn get() = family.isEmpty()

    /** Its two dots are squares. */
    val squared get() = this in listOf(Square, Block, Cut, Slanted, Digital, Pixel, Sport, Stencil, Tiles, Speed)

    /** Too fine to be small: its lines would blur into one. */
    val big get() = this in listOf(Lines, Shadow, Speed, Western)
}

val timeFonts = Font.entries.toList()
val textFonts = Font.entries.filter { !it.drawn }

data class Time(
    val x: Int = 195, val y: Int = 200,
    val height: Int = 134,
    /** The width of a digit for its height, and (round font only) how thick its line is. */
    val width: Float = .43f, val weight: Float = .104f,
    val gap: Int = 9,
    val stacked: Boolean = false,
    val font: Font = Font.Round,
    val color: Int = WHITE, val color2: Int = WHITE,
    val dots: Boolean = true,
    val ink: Ink = Ink.Full,
    val opacity: Float = 1f,
    /** The size of the minutes for that of the hours; where they are beside them (0 top, 1 middle, 2 bottom), and how far to a side under them. */
    val small: Float = 1f, val level: Int = 0, val shift: Int = 0,
    /** Off when only the hands tell the time. */
    val show: Boolean = true,
) {
    /** As thick as the digits' line: making them only longer doesn't make the dots bigger. */
    val dotRadius get() = max(3f, when {
        font == Font.Round || font == Font.Bubble -> height * weight * .62f
        font.line > 0f -> height * weight * .07f / font.line
        font.drawn -> min(height.toFloat(), wide / font.natural) * (if (font == Font.Dots) .06f else .07f)
        else -> height * .07f
    })
    /** The width of a digit in watch pixels, and how big it is whatever its shape. */
    val wide get() = height * width
    val size get() = sqrt(height * wide)
    /** The longest a digit can be. */
    val longest get() = if (stacked) (FACE_H - gap - 6) / 2 else 330
    /** The room between the hour and the minutes. */
    val middle get() = if (dots) (dotRadius * 2 + gap * 1.8f).roundToInt() else gap * 2

    /** No bigger than the screen, and never squeezed: what doesn't fit gets smaller with its shape. */
    fun fitted(margin: Int = 0): Time {
        val h = min(height, longest - if (stacked) margin else 0)
        val f = copy(height = h)
        val room = FACE_W - 2 * margin
        val each = if (stacked) (room - gap) / 2f else (room - 2 * gap - f.middle) / 4f
        return if (h * width > each) f.copy(height = max(20, ((each - .5f) / width).toInt())) else f
    }

    /** Bigger or smaller with the same shape. */
    fun sized(to: Float): Time = copy(height = (to / sqrt(width)).roundToInt().coerceIn(30, longest)).fitted()

    /** Only longer or shorter: as wide as it is, and its line as thick. */
    fun longer(to: Int): Time = biggest(to.coerceIn(30, longest), 30) { copy(height = it, width = wide / it, weight = height * weight / it) }

    /** Only wider or narrower. */
    fun wider(to: Int): Time = copy(height = min(height, longest)).run { biggest(to.coerceAtLeast(14), 14) { copy(width = it / height.toFloat()) } }

    /** What doesn't fit stops there, instead of changing the other measure. */
    private fun biggest(most: Int, least: Int, make: (Int) -> Time): Time {
        var n = most
        while (n > least && make(n).let { it.fitted() != it }) n--
        return make(n).fitted()
    }

    /** With another kind of digit in its own shape, about as big as this one. */
    fun with(f: Font): Time = copy(font = f, width = f.natural, weight = if (f.line > 0f) f.line else weight,
        height = (height * sqrt(width / f.natural)).roundToInt().coerceIn(40, 210)).fitted(22)
}

enum class HandStyle(private val words: Two) { Pill(Two("Cápsula", "Pill")), Baton(Two("Barra", "Baton")), Sword(Two("Espada", "Sword")), Leaf(Two("Hoja", "Leaf")), Needle(Two("Aguja", "Needle")), Arrow(Two("Flecha", "Arrow")), Hollow(Two("Hueca", "Hollow")), Breguet(Two("Breguet")); val label get() = words.now }

/** The hands of a clock, always around the center of the screen: that is how the watch turns them. */
data class Hands(
    val show: Boolean = false, val style: HandStyle = HandStyle.Pill,
    val color: Int = WHITE, val color2: Int = GRAY,
    val seconds: Boolean = true, val secondColor: Int = 0xFFFF9F0A.toInt(),
    val length: Float = 1f, val width: Float = 1f,
)

data class Day(
    val show: Boolean = true, val x: Int = 195, val y: Int = 58, val size: Int = 23,
    val full: Boolean = true, val spaced: Boolean = true,
    val color: Int = 0xFF8FDCFF.toInt(),
    val disc: Boolean = false, val discColor: Int = GRAY,
)

enum class Look(private val words: Two) { Icon(Two("Icono", "Icon")), Cell(Two("Pila", "Bar")), Ring(Two("Anillo", "Ring")), None(Two("Nada", "None")), Night(Two("Sol y luna", "Sun & moon")), Corner(Two("Línea de esquina", "Corner line")); val label get() = words.now }

/** The ones with a level from 0 to 100, which a line can follow. */
val leveled = listOf(Part.Battery, Part.Steps, Part.Goal, Part.Kcal, Part.Burn)

/**
 * A number with something above it (or beside it). Cell and Ring follow the battery's level.
 * Night is only for the temperature: a sun by day and a moon by night.
 * Corner is a line that bends around the nearest corner of the screen; with `bare` it has the icon inside instead of the number.
 * `percent`: whether what goes after the number is shown (%, km, or the month of the date); in the date, `beside` puts the month first.
 */
data class Stat(
    val x: Int, val y: Int, val show: Boolean = true, val size: Int = 24,
    val look: Look = Look.Icon, val beside: Boolean = false, val percent: Boolean = true,
    val color: Int = WHITE, val iconColor: Int = 0xFF8FDCFF.toInt(),
    val disc: Boolean = false, val discColor: Int = GRAY,
    val font: Font = Font.Medium,
    /** How big the icon is for its usual size, and the words that go right before and right after the number. */
    val iconSize: Float = 1f, val lead: String = "", val tail: String = "",
    val bare: Boolean = false,
)

const val WHITE = -1
const val BLACK = 0xFF000000.toInt()
const val GRAY = 0xFF3B394A.toInt()

// ---- kept as JSON ----

private fun hex(c: Int) = "%08x".format(c)
private fun JSONObject.color(key: String, or: Int) = if (has(key)) getString(key).toLong(16).toInt() else or
private inline fun <reified T : Enum<T>> JSONObject.pick(key: String, or: T): T = enumValues<T>().firstOrNull { it.name == optString(key) } ?: or
private fun JSONObject.float(key: String, or: Float) = optDouble(key, or.toDouble()).toFloat()

fun Face.toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("font", font.name)
    .put("background", background.run {
        JSONObject().put("fill", fill.name).put("photo", photo).put("cx", cx.toDouble()).put("cy", cy.toDouble()).put("zoom", zoom.toDouble()).put("turn", turn.toDouble())
            .put("color", hex(color)).put("color2", hex(color2)).put("dim", dim.toDouble()).put("top", top.toDouble()).put("bottom", bottom.toDouble()).put("marks", marks).put("behind", hex(behind)).put("filter", filter.name).put("tint", hex(tint))
            .put("over", hex(over)).put("under", hex(under)).put("split", split).put("invert", invert).put("pattern", pattern.name).put("color3", hex(color3)).put("scale", scale.toDouble())
            .put("dial", dial.name).put("dialColor", hex(dialColor)).put("depth", depth).put("front", front)
    })
    .put("time", time.run {
        JSONObject().put("x", x).put("y", y).put("height", height).put("width", width.toDouble()).put("weight", weight.toDouble()).put("gap", gap)
            .put("stacked", stacked).put("font", font.name).put("color", hex(color)).put("color2", hex(color2)).put("dots", dots).put("ink", ink.name)
            .put("opacity", opacity.toDouble()).put("small", small.toDouble()).put("level", level).put("shift", shift).put("show", show)
    })
    .put("day", day.run {
        JSONObject().put("show", show).put("x", x).put("y", y).put("size", size).put("full", full).put("spaced", spaced)
            .put("color", hex(color)).put("disc", disc).put("discColor", hex(discColor))
    })
    .put("battery", battery.toJson()).put("steps", steps.toJson()).put("kcal", kcal.toJson())
    .put("hands", hands.run { JSONObject().put("show", show).put("style", style.name).put("color", hex(color)).put("color2", hex(color2)).put("seconds", seconds).put("secondColor", hex(secondColor)).put("length", length.toDouble()).put("width", width.toDouble()) })
    .put("more", JSONObject().also { j -> more.forEach { (p, s) -> j.put(p.name, s.toJson()) } })

private fun Stat.toJson() = JSONObject().put("show", show).put("x", x).put("y", y).put("size", size).put("look", look.name).put("beside", beside)
    .put("percent", percent).put("color", hex(color)).put("iconColor", hex(iconColor)).put("disc", disc).put("discColor", hex(discColor)).put("font", font.name)
    .put("iconSize", iconSize.toDouble()).put("lead", lead).put("tail", tail).put("bare", bare)

/** `font` is the one of the whole face: older versions had only that one. */
private fun stat(j: JSONObject?, d: Stat, font: Font) = if (j == null) d else Stat(
    j.optInt("x", d.x), j.optInt("y", d.y), j.optBoolean("show", d.show), j.optInt("size", d.size), j.pick("look", d.look), j.optBoolean("beside", d.beside),
    j.optBoolean("percent", d.percent), j.color("color", d.color), j.color("iconColor", d.iconColor), j.optBoolean("disc", d.disc), j.color("discColor", d.discColor), j.pick("font", font),
    j.float("iconSize", d.iconSize), j.optString("lead", d.lead), j.optString("tail", d.tail), j.optBoolean("bare", d.bare))

fun faceFrom(j: JSONObject): Face {
    val d = Face(j.getString("id"), j.optString("name", tr("Sin nombre", "Untitled")))
    val letters = j.pick("font", d.font)
    val b = j.optJSONObject("background") ?: JSONObject()
    val t = j.optJSONObject("time") ?: JSONObject()
    val y = j.optJSONObject("day") ?: JSONObject()
    return d.copy(
        font = letters,
        background = d.background.run {
            Background(b.pick("fill", fill), b.optString("photo", photo), b.float("cx", cx), b.float("cy", cy), b.float("zoom", zoom), b.float("turn", turn),
                b.color("color", color), b.color("color2", color2), b.float("dim", dim), b.float("top", top), b.float("bottom", bottom), b.optBoolean("marks", marks), b.color("behind", behind),
                b.pick("filter", filter), b.color("tint", tint),
                b.color("over", over), b.color("under", under), b.float("split", split), b.optBoolean("invert", invert),
                b.pick("pattern", pattern), b.color("color3", color3), b.float("scale", scale), b.pick("dial", dial), b.color("dialColor", dialColor), b.optBoolean("depth", depth), b.optString("front", front))
        },
        time = d.time.run {
            Time(t.optInt("x", x), t.optInt("y", this.y), t.optInt("height", height), t.float("width", width), t.float("weight", weight), t.optInt("gap", gap),
                t.optBoolean("stacked", stacked), t.pick("font", font), t.color("color", color), t.color("color2", color2), t.optBoolean("dots", dots), t.pick("ink", ink),
                t.float("opacity", opacity), t.float("small", small), t.optInt("level", level), t.optInt("shift", shift), t.optBoolean("show", show))
        },
        day = d.day.run {
            Day(y.optBoolean("show", show), y.optInt("x", x), y.optInt("y", this.y), y.optInt("size", size), y.optBoolean("full", full), y.optBoolean("spaced", spaced),
                y.color("color", color), y.optBoolean("disc", disc), y.color("discColor", discColor))
        },
        battery = stat(j.optJSONObject("battery"), d.battery, letters), steps = stat(j.optJSONObject("steps"), d.steps, letters), kcal = stat(j.optJSONObject("kcal"), d.kcal, letters),
        hands = (j.optJSONObject("hands") ?: JSONObject()).let { h -> d.hands.run {
            Hands(h.optBoolean("show", show), h.pick("style", style), h.color("color", color), h.color("color2", color2), h.optBoolean("seconds", seconds), h.color("secondColor", secondColor), h.float("length", length), h.float("width", width))
        } },
        more = j.optJSONObject("more")?.let { m -> stats.filter { m.has(it.name) }.associateWith { stat(m.getJSONObject(it.name), usual(it), letters) } } ?: emptyMap(),
    )
}

fun facesToJson(faces: List<Face>): String = JSONArray().apply { faces.forEach { put(it.toJson()) } }.toString()
fun facesFrom(text: String): List<Face> = JSONArray(text).let { a -> (0 until a.length()).map { faceFrom(a.getJSONObject(it)) } }

// ---- the designs the app starts with ----

const val SKY = 0xFF8FDCFF.toInt()
const val SAND = 0xFFE2C9A6.toInt()
private const val LIME = 0xFF7DF37B.toInt()
private const val STONE = 0xFFB9B6AD.toInt()

/** The six designs already chosen; Amanecer azul is the one the watch wears. The photo points are the center of the planet or the moon. */
fun starters(): List<Face> = listOf(
    Face("b", tr("Amanecer azul", "Blue sunrise"),
        Background(Fill.Photo, "asset:3.jpg", 0.5000f, 0.0879f, 1.267f, bottom = .75f, top = .5f),
        Time(y = 151), Day(y = 57), Stat(95, 370, iconColor = SKY), Stat(195, 388, iconColor = SKY), Stat(295, 370, iconColor = SKY)),
    Face("a", tr("Negra clásica", "Classic black"), Background(marks = true),
        Time(y = 225, height = 146, width = .384f, weight = .089f), Day(x = 290, y = 102, size = 24, full = false, spaced = false, color = WHITE, disc = true),
        Stat(100, 102, look = Look.Ring, percent = false, iconColor = WHITE), Stat(100, 346, size = 20, iconColor = WHITE, disc = true),
        Stat(290, 346, size = 20, color = 0xFF111111.toInt(), iconColor = 0xFF111111.toInt(), disc = true, discColor = WHITE)),
    Face("c", tr("Órbita", "Orbit"), Background(Fill.Photo, "asset:3.jpg", 0.4109f, 0.3014f, 1.182f, -128f, bottom = .9f),
        Time(222, 128, 92, .52f, .163f, 8), Day(x = 268, y = 60, size = 24, color = WHITE),
        Stat(294, 372, look = Look.Ring, percent = false, iconColor = SKY), Stat(100, 366, size = 34, iconColor = SKY), Stat(195, 376, show = false)),
    Face("d", tr("Luna creciente", "Crescent moon"), Background(Fill.Photo, "asset:7.jpg", 0.3895f, 0.4164f, 1.659f, behind = 0xFF01010E.toInt()),
        Time(111, 220, 126, .492f, .111f, 12, stacked = true, color2 = SAND, dots = false), Day(x = 110, y = 58, size = 24, full = false, spaced = false, color = SAND),
        Stat(95, 376, show = false), Stat(88, 392, beside = true, iconColor = SAND), Stat(295, 376, show = false)),
    Face("e", tr("Luna y batería", "Moon & battery"), Background(Fill.Photo, "asset:6.jpg", 0.5015f, 0.6304f, 2.000f),
        Time(y = 263, height = 134, width = .448f, weight = .097f, gap = 10), Day(y = 368, size = 25, full = false, color = STONE),
        Stat(195, 106, look = Look.Ring, show = false, iconColor = WHITE), Stat(95, 370, iconColor = STONE), Stat(295, 370, iconColor = STONE)),
    Face("f", tr("Lluvia", "Rain"), Background(Fill.Photo, "asset:4.jpg", 0.5000f, 0.4999f, 1.179f, dim = .45f),
        Time(195, 221, 150, .627f, .127f, 14, stacked = true, dots = false), Day(x = 52, y = 225, size = 23, full = false, spaced = false, color = WHITE),
        Stat(343, 225, look = Look.None, size = 23), Stat(195, 412, look = Look.None), Stat(295, 376, show = false)),
    Face("g", tr("Partida", "Split"), Background(Fill.Split, split = .47f),
        Time(195, 225, 170, .86f, .19f, 14, stacked = true, font = Font.Soft, dots = false), Day(show = false),
        Stat(95, 370, show = false), Stat(195, 388, show = false), Stat(295, 370, show = false)),
    Face("h", "Digital", Background(),
        Time(195, 215, 116, .6f, .13f, 10, font = Font.Digital, color = LIME, color2 = LIME), Day(y = 100, size = 26, color = LIME),
        Stat(88, 345, look = Look.Cell, iconColor = LIME, font = Font.Digital), Stat(195, 345, iconColor = LIME, font = Font.Digital), Stat(302, 345, iconColor = LIME, font = Font.Digital)),
    Face("i", tr("Líneas", "Lines"), Background(Fill.Gradient, color = 0xFF2B0A3D.toInt(), color2 = BLACK),
        Time(195, 205, 136, .84f, .22f, 12, stacked = true, font = Font.Lines, color = 0xFFFF9F0A.toInt(), color2 = 0xFFFF7EB6.toInt(), dots = false), Day(show = false),
        Stat(120, 400, beside = true, iconColor = 0xFFFF9F0A.toInt()), Stat(235, 400, beside = true, iconColor = 0xFFFF7EB6.toInt()), Stat(295, 370, show = false)),
    // ---- the ones drawn by the app ----
    Face("j", tr("Cordillera", "Mountain range"), Background(Fill.Pattern, pattern = Pattern.Hills, color = 0xFF1B2A6B.toInt(), color2 = 0xFF4B2E83.toInt(), color3 = 0xFFFF8E6E.toInt(), depth = true),
        Time(195, 188, 200, .47f, .15f, 8, font = Font.Bubble, dots = false).wider(82), Day(y = 48, size = 22, color = 0xFFFFD9C7.toInt()), Stat(195, 412, show = false), Stat(120, 416, beside = true, iconColor = 0xFFFF8E6E.toInt()), Stat(262, 416, beside = true, iconColor = 0xFFFF8E6E.toInt())),
    Face("k", "Retro 84", Background(Fill.Pattern, pattern = Pattern.Grid, color = 0xFF14062E.toInt(), color2 = 0xFFFF2E97.toInt(), color3 = 0xFFFFD23F.toInt(), depth = true),
        Time(195, 216, 150, .5f, .13f, 8, font = Font.Slanted, color = WHITE, color2 = 0xFF6FF3FF.toInt(), ink = Ink.Fade).wider(76), Day(y = 60, size = 24, color = 0xFF6FF3FF.toInt()),
        Stat(95, 388, iconColor = 0xFF6FF3FF.toInt()), Stat(195, 404, iconColor = 0xFF6FF3FF.toInt()), Stat(295, 388, iconColor = 0xFF6FF3FF.toInt())),
    Face("l", "Aurora", Background(Fill.Pattern, pattern = Pattern.Aurora, color = 0xFF050B1E.toInt(), color2 = 0xFF17C3A2.toInt(), color3 = 0xFF7A3FF2.toInt()),
        Time(195, 224, 158, .5f, .1f, 10, stacked = true, dots = false, opacity = .92f).wider(104), Day(y = 34, size = 21, color = 0xFFC9F7EC.toInt()), Stat(50, 225, look = Look.None, size = 22), Stat(195, 424, look = Look.None, size = 22), Stat(295, 376, show = false)),
    Face("m", tr("Hora grande", "Big time"), Background(),
        Time(195, 206, 262, .47f, .13f, 10, font = Font.Bubble, color = 0xFFFF9F0A.toInt(), color2 = WHITE, dots = false, small = .42f, level = 0).wider(112), Day(x = 316, y = 222, size = 22, full = false, color = 0xFFFF9F0A.toInt()),
        Stat(317, 292, look = Look.Cell, iconColor = 0xFFFF9F0A.toInt()), Stat(130, 398, beside = true, iconColor = 0xFFFF9F0A.toInt()), Stat(262, 398, beside = true, iconColor = 0xFFFF9F0A.toInt())),
    Face("n", "Diagonal", Background(Fill.Pattern, pattern = Pattern.Stripes, color = 0xFF101114.toInt(), color2 = 0xFF1C1F26.toInt(), color3 = 0xFF23272F.toInt()),
        Time(195, 214, 160, .84f, .2f, 10, stacked = true, font = Font.Soft, color = WHITE, color2 = LIME, dots = false, shift = 92).wider(96), Day(x = 306, y = 104, size = 24, full = false, color = LIME), Stat(82, 330, iconColor = LIME), Stat(195, 420, beside = true, iconColor = LIME), Stat(295, 376, show = false)),
    Face("o", tr("Olas", "Waves"), Background(Fill.Pattern, pattern = Pattern.Waves, color = 0xFFFFE3C2.toInt(), color2 = 0xFF2FA4C7.toInt(), color3 = 0xFF0B3C6F.toInt(), depth = true),
        Time(195, 196, 196, .5f, .16f, 8, font = Font.Bubble, color = 0xFF0B3C6F.toInt(), color2 = 0xFF0B3C6F.toInt(), dots = false).wider(82), Day(y = 58, size = 23, color = 0xFF0B3C6F.toInt()), Stat(195, 398, show = false), Stat(125, 410, beside = true), Stat(262, 410, beside = true)),
    Face("p", "Bauhaus", Background(Fill.Pattern, pattern = Pattern.Arcs, color = 0xFFF1E7D3.toInt(), color2 = 0xFFD8402F.toInt(), color3 = 0xFF1F4E8C.toInt(), dim = .12f),
        Time(195, 225, 188, .84f, .255f, 12, stacked = true, font = Font.Block, color = 0xFF15130F.toInt(), color2 = 0xFF15130F.toInt(), dots = false).wider(140), Day(show = false), Stat(95, 370, show = false), Stat(195, 388, show = false), Stat(295, 370, show = false)),
    Face("q", tr("Relieve", "Relief"), Background(Fill.Pattern, pattern = Pattern.Topo, color = 0xFF0F1A14.toInt(), color2 = 0xFF254B37.toInt(), color3 = 0xFF3E7A58.toInt()),
        Time(195, 205, 128, .78f, .17f, 9, font = Font.Square, color = 0xFFF2EAD0.toInt(), color2 = 0xFFF2EAD0.toInt()).wider(74), Day(y = 98, size = 24, color = 0xFFE8A84C.toInt()), Stat(95, 338, iconColor = 0xFFE8A84C.toInt()), Stat(195, 338, iconColor = 0xFFE8A84C.toInt()), Stat(295, 338, iconColor = 0xFFE8A84C.toInt())),
    Face("r", tr("Constelación", "Constellation"), Background(Fill.Pattern, pattern = Pattern.Stars, color = 0xFF05060F.toInt(), color2 = WHITE, color3 = 0xFF33307A.toInt(), marks = true, dial = Dial.Dots, dialColor = 0xFFB7B4FF.toInt()),
        Time(195, 222, 118, .43f, .075f, 9, color2 = 0xFFB7B4FF.toInt()), Day(y = 128, size = 21, color = 0xFFB7B4FF.toInt()), Stat(195, 340, look = Look.Ring, percent = false, iconColor = 0xFFB7B4FF.toInt()), Stat(102, 330, iconColor = 0xFFB7B4FF.toInt()), Stat(288, 330, iconColor = 0xFFB7B4FF.toInt())),
    Face("s", tr("Tablero", "Dashboard"), Background(marks = true, dial = Dial.Numbers, dialColor = 0xFFB9B6AD.toInt()),
        Time(195, 203, 104, .6f, .13f, 7, font = Font.Digital, color = 0xFFFF453A.toInt(), color2 = 0xFFFF453A.toInt()), Day(y = 120, size = 22, color = WHITE), Stat(186, 336, look = Look.Cell, iconColor = LIME, beside = true), Stat(120, 294, beside = true, size = 20, iconColor = 0xFFFF9F0A.toInt()), Stat(254, 294, beside = true, size = 20, iconColor = 0xFFFF453A.toInt())),
    Face("t", tr("Ciudad de noche", "Night city"), Background(Fill.Pattern, pattern = Pattern.City, color = 0xFF0B1038.toInt(), color2 = 0xFF6A3FA0.toInt(), color3 = 0xFFFFD27A.toInt(), depth = true),
        Time(195, 176, 184, .5f, .12f, 9, color2 = 0xFFFFD27A.toInt(), dots = false).wider(80), Day(y = 52, size = 22, color = 0xFFFFD27A.toInt()), Stat(195, 398, show = false), Stat(195, 388, show = false), Stat(295, 370, show = false)),
    Face("u", tr("Mosaico", "Mosaic"), Background(Fill.Pattern, pattern = Pattern.Blocks, color = 0xFF0D0D10.toInt(), color2 = 0xFFFF6B4A.toInt(), color3 = 0xFF3D5AFE.toInt()),
        Time(126, 70, 92, .72f, .19f, 6, font = Font.Bubble, dots = false).wider(48), Day(x = 316, y = 118, size = 34, full = false, spaced = false, color = WHITE), Stat(88, 385, size = 30, iconColor = WHITE), Stat(253, 274, size = 34, iconColor = WHITE, beside = true), Stat(282, 385, size = 30, iconColor = WHITE)),
    Face("v", tr("Tras el planeta", "Behind the planet"), Background(Fill.Photo, "asset:3.jpg", 0.5000f, 0.0879f, 1.267f, bottom = .55f, depth = true, front = "light:0.36"),
        Time(195, 186, 204, .5f, .12f, 9, dots = false).wider(80), Day(y = 52, size = 21), Stat(95, 370, iconColor = SKY), Stat(195, 388, iconColor = SKY), Stat(295, 370, iconColor = SKY)),
    // ---- with hands, the weather and the rest of what the watch knows ----
    Face("w", tr("Clásico", "Classic"), Background(marks = true, dial = Dial.Circle), time = Time(show = false), day = Day(show = false), battery = Stat(195, 312, look = Look.Ring, percent = false, iconColor = 0xFF30D158.toInt(), size = 20),
        steps = Stat(195, 388, false), kcal = Stat(295, 376, false), hands = Hands(true), more = mapOf(Part.Date to Stat(292, 225, size = 22, look = Look.None, color = 0xFFFF9F0A.toInt()), Part.Weather to Stat(195, 128, size = 22, iconColor = WHITE))),
    Face("x", tr("Doce grandes", "Twelve big"), Background(marks = true, dial = Dial.Big), time = Time(show = false), day = Day(y = 140, size = 20, color = 0xFFB9B6AD.toInt()), battery = Stat(95, 376, false), steps = Stat(195, 318, beside = false, size = 20, iconColor = 0xFF30D158.toInt()), kcal = Stat(295, 376, false),
        hands = Hands(true, HandStyle.Hollow, secondColor = 0xFFFA2D48.toInt())),
    Face("y", tr("Romano", "Roman"), Background(Fill.Gradient, color = 0xFF0E2A22.toInt(), color2 = 0xFF04110D.toInt(), marks = true, dial = Dial.Roman, dialColor = 0xFFE8C987.toInt()), time = Time(show = false), day = Day(show = false), battery = Stat(95, 376, false), steps = Stat(195, 388, false), kcal = Stat(295, 376, false),
        hands = Hands(true, HandStyle.Breguet, color = 0xFFE8C987.toInt(), color2 = 0xFF0E2A22.toInt(), secondColor = 0xFFF6EBD2.toInt()), more = mapOf(Part.Date to Stat(195, 300, look = Look.None, size = 22, color = 0xFFE8C987.toInt(), font = Font.Serif))),
    Face("z", tr("Aviador", "Aviator"), Background(color = 0xFF101418.toInt(), marks = true, dial = Dial.Round, dialColor = 0xFFF2EAD0.toInt()), time = Time(show = false), day = Day(y = 150, size = 18, color = 0xFFF2EAD0.toInt()), battery = Stat(135, 268, size = 18, iconColor = 0xFFFF9F0A.toInt()), steps = Stat(195, 312, look = Look.None, size = 20), kcal = Stat(255, 268, size = 18, iconColor = 0xFFFF9F0A.toInt()),
        hands = Hands(true, HandStyle.Sword, color = 0xFFF2EAD0.toInt(), color2 = 0xFFC9BE98.toInt(), secondColor = 0xFFFF9F0A.toInt(), width = 1.25f)),
    Face("aa", tr("Híbrida", "Hybrid"), Background(marks = true, dial = Dial.Minutes, dialColor = 0xFF6FF3FF.toInt()), time = Time(195, 132, 62, .8f, .17f, 6, font = Font.Soft, color2 = 0xFF6FF3FF.toInt()), day = Day(show = false), battery = Stat(100, 225, size = 20, iconColor = 0xFF6FF3FF.toInt()), steps = Stat(195, 330, look = Look.Ring, size = 21, iconColor = 0xFF6FF3FF.toInt()), kcal = Stat(290, 225, size = 20, iconColor = 0xFF6FF3FF.toInt()),
        hands = Hands(true, HandStyle.Baton, color2 = 0xFF6FF3FF.toInt(), secondColor = 0xFFFF2E97.toInt())),
    Face("ab", tr("El tiempo", "Weather"), Background(Fill.Gradient, color = 0xFF2F7FD6.toInt(), color2 = 0xFF0B2F66.toInt()), time = Time(195, 118, 112, .43f, .1f, 8, dots = true), day = Day(true, 150, 206, 22, full = false, spaced = false, color = WHITE), battery = Stat(80, 392, beside = true, size = 20, iconColor = WHITE), steps = Stat(255, 392, beside = true, size = 20, iconColor = WHITE), kcal = Stat(295, 376, false),
        more = mapOf(Part.Weather to Stat(195, 292, size = 44, iconColor = WHITE), Part.Date to Stat(232, 206, size = 22, look = Look.None))),
    Face("ac", tr("Salud completa", "Full health"), Background(), time = Time(195, 92, 96, .8f, .17f, 7, font = Font.Soft), day = Day(true, 110, 168, 20, full = false, color = 0xFF8FDCFF.toInt()), battery = Stat(290, 168, look = Look.Cell, beside = true, size = 20, iconColor = SKY), steps = Stat(195, 246, look = Look.Ring, size = 23, iconColor = SKY), kcal = Stat(70, 246, iconColor = SKY),
        more = mapOf(Part.Date to Stat(193, 168, size = 20, look = Look.None), Part.Distance to Stat(320, 246, size = 22, iconColor = SKY), Part.Pulse to Stat(82, 356, size = 26, iconColor = SKY), Part.Oxygen to Stat(195, 370, size = 26, iconColor = SKY), Part.Stress to Stat(308, 356, size = 26, iconColor = SKY))),
    Face("ad", tr("Deportiva", "Sport"), Background(Fill.Pattern, pattern = Pattern.Stripes, color = 0xFF0C0D10.toInt(), color2 = 0xFF15181D.toInt(), color3 = 0xFF1B1F26.toInt()), time = Time(152, 118, 128, .84f, .255f, 7, font = Font.Block, color2 = LIME, dots = false).wider(58), day = Day(show = false), battery = Stat(334, 84, look = Look.Ring, percent = false, size = 18, iconColor = LIME), steps = Stat(112, 300, look = Look.Ring, size = 30, iconColor = LIME, font = Font.Slanted), kcal = Stat(290, 330, beside = true, size = 26, iconColor = LIME, font = Font.Slanted),
        more = mapOf(Part.Seconds to Stat(334, 158, size = 34, look = Look.None, color = LIME, font = Font.Block), Part.Pulse to Stat(290, 270, beside = true, size = 26, iconColor = LIME, font = Font.Slanted), Part.Date to Stat(195, 412, size = 22, look = Look.None))),
    Face("ae", tr("Noche estrellada", "Starry night"), Background(Fill.Pattern, pattern = Pattern.Stars, color = 0xFF05060F.toInt(), color2 = WHITE, color3 = 0xFF33307A.toInt(), marks = true, dial = Dial.Dots, dialColor = 0xFFB7B4FF.toInt()), time = Time(show = false), day = Day(y = 140, size = 20, color = 0xFFB7B4FF.toInt()), battery = Stat(95, 376, false), steps = Stat(195, 388, false), kcal = Stat(295, 376, false),
        hands = Hands(true, HandStyle.Leaf, color = 0xFFE9E8FF.toInt(), color2 = 0xFF33307A.toInt(), secondColor = 0xFFFFD27A.toInt()), more = mapOf(Part.Weather to Stat(195, 322, size = 22, iconColor = 0xFFE9E8FF.toInt()))),
    Face("af", tr("Mínima", "Minimal"), Background(Fill.Gradient, color = 0xFFF3EFE6.toInt(), color2 = 0xFFD9D2C3.toInt()), time = Time(show = false), day = Day(show = false), battery = Stat(95, 376, false), steps = Stat(195, 388, false), kcal = Stat(295, 376, false),
        hands = Hands(true, HandStyle.Needle, color = 0xFF1A1A1A.toInt(), color2 = 0xFFF3EFE6.toInt(), secondColor = 0xFFD8402F.toInt(), length = 1.08f, width = 1.3f), more = mapOf(Part.Date to Stat(195, 330, size = 22, look = Look.None, color = 0xFF1A1A1A.toInt()))),
    vault(),
)

/** The Pip-Boy: only its background stays still; each number is one of the usual parts. */
private fun vault(): Face {
    val c = Vault.LIT; val font = Font.Condensed
    fun icon(x: Int, y: Int) = Stat(x, y, size = 22, color = c, iconColor = c, font = font, percent = false, iconSize = 1.5f)
    fun plain(x: Int, y: Int, size: Int, lead: String = "", tail: String = "") = Stat(x, y, size = size, look = Look.None, color = c, iconColor = c, font = font, lead = lead, tail = tail)
    return Face("pip", "Pip-Boy", Background(Fill.Vault, tint = c), time = Time(303, 365, 41, .66f, font = font, gap = 3, color = c, color2 = c), font = font,
        day = Day(true, 204, 408, 20, spaced = false, color = c), battery = plain(78, 412, 20, "HP ", "/100"), steps = icon(318, 257), kcal = icon(72, 180),
        more = mapOf(Part.Pulse to icon(318, 180), Part.Distance to icon(72, 257), Part.Goal to plain(323, 73, 17, "STIMPAK (", ")"), Part.Burn to plain(320, 93, 17, "RADAWAY (", ")"),
            Part.Weather to Stat(50, 362, size = 26, look = Look.Night, beside = true, color = c, iconColor = c, font = font), Part.Date to plain(325, 412, 20), Part.Seconds to plain(348, 326, 28)))
}
