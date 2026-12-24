package io.github.aidem12.caratulas

import org.junit.Assert.*
import org.junit.Test

class GuardTest {
    private val day = 86400L; private val start = 1_798_000_000L / day * day
    /** Rest between 55 and 70, and a walk each day with the pulse at 130. */
    private fun days(n: Int) = (0 until n).flatMap { d -> (0 until 600).map { m -> val walk = m in 300..330; Minute(start + d * day + m * 60, if (walk) 90 else 0, if (walk || m in 331..335) 130 else 55 + m % 16, 0) } }
    private fun last(from: Long, vararg pulse: Int, steps: Int = 0) = pulse.mapIndexed { i, p -> Minute(from + i * 60L, steps, p, 0) }

    @Test fun learns() {
        assertFalse(Usual.of(days(2)).learned); assertFalse(Usual.of(emptyList()).learned)
        // The walk, and getting over it, are not rest.
        val u = Usual.of(days(3))
        assertTrue(u.learned); assertEquals(listOf(62, 47, 100), listOf(u.pulse, u.low, u.high)); assertEquals(listOf(45, 100), listOf(u.watchLow, u.watchHigh))
    }

    @Test fun tellsOnlyWhatIsOdd() {
        val u = Usual.of(days(3)); val t = start + 10 * day; val now = t + 300
        assertNull(u.odd(last(t, 60, 62, 61, 64), now))
        assertEquals(Odd(Odd.What.High, 118), u.odd(last(t, 112, 115, 116, 118), now)); assertEquals(Odd.What.Low, u.odd(last(t, 40, 41, 40), now)?.what)
        // One strange reading, walking, or something from hours ago.
        assertNull(u.odd(last(t, 60, 118, 61), now)); assertNull(u.odd(last(t, 118), now)); assertNull(u.odd(last(t, 112, 115, 116, steps = 80), now)); assertNull(u.odd(last(t, 112, 115, 116), now + 7200))
    }

    @Test fun oxygen() {
        val t = start; fun air(vararg v: Int) = v.mapIndexed { i, o -> Minute(t + i * 1800L, 0, 0, o) }
        assertEquals(Odd(Odd.What.Air, 87), Usual.unknown.odd(air(97, 88, 87), t + 4000)); assertNull(Usual.unknown.odd(air(97, 88), t + 2000)); assertNull(Usual.unknown.odd(air(88, 95), t + 2000)); assertNull(Usual.unknown.odd(emptyList(), t))
    }
}
