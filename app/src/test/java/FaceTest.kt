package io.github.aidem12.caratulas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class FaceTest {
    /** Nothing chosen in the editor is lost when it is kept and read again. */
    @Test fun keeps() {
        val odd = Face("x", "Rara \"ñ\"", Background(Fill.Photo, "foto.jpg", .25f, .75f, 2.5f, -45f, 0x12345678, 0xFF00FF00.toInt(), .25f, .5f, .75f, true, 0xFFABCDEF.toInt(), Filter.Tint, 0xFF123456.toInt(), 0xFF111213.toInt(), 0xFF141516.toInt(), .25f, false, Pattern.City, 0xFF0F0E0D.toInt(), 1.5f, Dial.Quarters, 0xFF0C0B0A.toInt(), true, "light:0.30"),
            Time(1, 2, 60, .5f, .125f, 4, true, Font.Serif, 0xFF010203.toInt(), 0xFF040506.toInt(), false, Ink.Mixed, .75f, .5f, 2, -30),
            Day(false, 3, 4, 30, false, false, 0xFF070809.toInt(), true, 0xFF0A0B0C.toInt()),
            Stat(5, 6, false, 31, Look.Ring, true, false, 0xFF111111.toInt(), 0xFF222222.toInt(), true, 0xFF333333.toInt(), Font.Pixel, bare = true),
            Stat(7, 8, look = Look.None), Stat(9, 10, size = 40), Font.Mono,
            Hands(true, HandStyle.Breguet, 0xFF445566.toInt(), 0xFF667788.toInt(), false, 0xFF99AABB.toInt(), .75f, 1.5f), mapOf(Part.Weather to Stat(11, 12, size = 30), Part.Date to Stat(13, 14, false, percent = false)))
        val all = starters() + odd
        assertEquals(all, facesFrom(facesToJson(all)))
    }

    /** Only a face of the app's own that was changed can go back to how it was. */
    @Test fun resets() {
        for (f in starters()) {
            assertEquals(null, f.original())
            assertEquals(f, f.copy(name = "Other", background = Background(Fill.Split), time = Time(1, 2)).original())
            assertEquals(null, f.copy(id = "copy", name = "Other").original())
        }
        // Nor does one offer it just for having been kept and read again.
        for (f in facesFrom(facesToJson(starters()))) assertEquals(null, f.original())
    }

    /** Something can only be in front when there is something there to be. */
    @Test fun depth() {
        val b = Background(Fill.Photo, "f.jpg", depth = true)
        assertFalse(b.deep); assertTrue(b.copy(front = "light:0.30").deep); assertFalse(b.copy(front = "x.png", depth = false).deep); assertFalse(b.copy(front = "x.png", fill = Fill.Color).deep)
        for (p in Pattern.entries) assertEquals(p.front, b.copy(fill = Fill.Pattern, pattern = p).deep)
        assertEquals(starters().size, starters().map { it.id }.toSet().size)
    }

    /** Putting an arrangement on a face twice changes nothing the second time, and the background is never touched. */
    @Test fun arranges() {
        for (f in starters()) for (l in starters()) {
            val once = f.arranged(l)
            assertEquals(once, once.arranged(l)); assertEquals(f.background, once.background); assertEquals(l.time.y, once.time.y)
        }
    }

    /** Whatever the digits, the time fits in the screen and is not squeezed. */
    @Test fun fits() {
        for (f in timeFonts) for (l in starters()) for (big in listOf(l.time, l.time.copy(height = 210))) {
            val t = big.with(f).fitted(); assertEquals(t, t.fitted()); assertEquals(f.natural, t.width, 0f)
            val w = t.height * t.width
            val wide = if (t.stacked) 2 * w + t.gap else 4 * w + 2 * t.gap + t.middle
            assertTrue("$f ${l.name} $wide", wide <= FACE_W && t.height * (if (t.stacked) 2 else 1) <= FACE_H && t.height >= 40)
        }
    }

    /** The length changes alone, and so does the width; whatever is asked for, it stays on the screen and asking again changes nothing. */
    @Test fun stretches() {
        for (f in timeFonts) for (l in starters()) {
            val t = l.time.with(f)
            for (to in listOf(5, 60, 120, 180, 260, 900)) {
                val long = t.longer(to); val wide = t.wider(to)
                assertEquals("$f ${l.name} $to", t.wide, long.wide, .6f); assertEquals(t.height * t.weight, long.height * long.weight, .1f)
                assertEquals("$f ${l.name} $to", t.height, wide.height)
                for (n in listOf(long, wide, long.wider(to), t.sized(to.toFloat()))) {
                    assertEquals(n, n.fitted()); assertEquals(n.height, n.longer(n.height).height); assertTrue(n.height <= n.longest)
                }
            }
            if (!t.stacked) assertEquals(260, t.longer(260).height)
        }
    }

    /** The one font older faces had for everything is now the one of each number. */
    @Test fun olderFont() {
        val f = facesFrom("""[{"id":"v","name":"Vieja","font":"Serif","battery":{"x":9},"steps":{"font":"Dots"}}]""").single()
        assertEquals(listOf(Font.Serif, Font.Serif, Font.Dots), listOf(f.font, f.battery.font, f.steps.font))
    }

    /** Faces kept by an older version: what they don't say takes its usual value. */
    @Test fun older() = assertEquals(Face("v", "Vieja"), facesFrom("""[{"id":"v","name":"Vieja"}]""").single())

    /** The icons of an earlier version take one color; what was painted by hand stays, and so does the rest. */
    @Test fun oneColor() {
        val f = Face("x", "Mía", steps = Stat(1, 2, iconColor = SAND), more = mapOf(Part.Pulse to Stat(3, 4, iconColor = 0xFFFA2D48.toInt()), Part.Oxygen to Stat(3, 4, iconColor = LIGHT), Part.Date to Stat(5, 6)))
        val q = f.quiet()
        assertEquals(SAND, q.stat(Part.Pulse).iconColor); assertEquals(LIGHT, q.stat(Part.Oxygen).iconColor); assertEquals(f.stat(Part.Date), q.stat(Part.Date)); assertEquals(q, q.quiet())
        assertEquals(SAND, f.stat(Part.Stress).iconColor)
        for (s in starters().filter { it.id == "ac" || it.id == "ad" }) assertEquals(1, stats.map { s.stat(it) }.filter { it.show && it.look != Look.None }.map { it.iconColor }.toSet().size)
    }

    /** The RADAWAY of an earlier Pip-Boy takes the new number where the person had it, and nothing else changes. */
    @Test fun radaway() {
        val now = starters().first { it.background.fill == Fill.Vault }
        val old = now.copy(more = now.more - Part.Burn + (Part.Stress to now.stat(Part.Burn).copy(x = 300)))
        val cured = old.cured()
        assertEquals(300, cured.stat(Part.Burn).x); assertFalse(Part.Stress in cured.more)
        assertEquals(cured, facesFrom(facesToJson(listOf(cured))).single()); assertSame(now, now.cured())
    }

    /** A deleted photo leaves the face with a plain background, and the other faces as they were. */
    @Test fun withoutPhoto() {
        val f = Face("x", "Mía", Background(Fill.Photo, "a.jpg", front = "b.png", depth = true, dim = .3f))
        assertEquals(f, f.without("c.jpg")); val g = f.without("a.jpg").background
        assertEquals(Fill.Color, g.fill); assertEquals("", g.photo + g.front); assertFalse(g.deep); assertEquals(.3f, g.dim, 0f)
    }

    private companion object { const val LIGHT = 0xFF123456.toInt() }
}
