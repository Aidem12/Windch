package io.github.aidem12.caratulas

import org.junit.Assert.*
import org.junit.Test

class GpsTest {
    private fun fields(b: ByteArray) = Frame.fields(b).toMap()
    private fun spot(n: Int, lat: Double, error: Float = 6f, speed: Float? = 1.4f) = Spot(1_798_000_000_000 + n * 1000L, lat, -99.13, error, speed, 2240.0, 90f)

    /** Just what the watch says it understands, and the places with their bytes the other way round. */
    @Test fun saysWhatIsAsked() {
        val f = fields(Track(0xFF).next(spot(0, 19.43)))
        assertEquals(setOf(3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14), f.keys)
        assertArrayEquals(Auth.hex("ae47e17a146e3340"), f[9]); assertEquals(2240, WatchLink.i32(f.getValue(5))); assertEquals(1, WatchLink.i32(f.getValue(3)))
        assertEquals(setOf(7, 8, 9, 10), fields(Track(0x10).next(spot(0, 19.43))).keys)
        assertEquals(1_797_999_999, WatchLink.i32(f.getValue(7))); assertEquals(1_798_000_000, WatchLink.i32(f.getValue(8)))
    }

    /** A kilometer in steps of a meter and a half adds up to a kilometer: what is cut off each second is not lost. */
    @Test fun addsUp() {
        val t = Track(0x0A); var sum = 0; var total = 0
        val step = 1.5 / 111_194.93
        for (i in 0..667) { val f = fields(t.next(spot(i, 19.0 + i * step))); sum += WatchLink.i32(f.getValue(4)); total = WatchLink.i32(f.getValue(6)) }
        assertEquals(1000, total, 3); assertEquals(total, sum)
    }

    /** Standing still, or with a place known only roughly, nothing is walked. */
    @Test fun stays() {
        val t = Track(0x08); var last = 0
        for (i in 0..200) last = WatchLink.i32(fields(t.next(spot(i, 19.0 + (i % 2) * .00004, speed = .1f))).getValue(6))
        assertEquals(0, last)
        for (i in 0..50) last = WatchLink.i32(fields(t.next(spot(i, 19.0 + i * .001, error = 80f))).getValue(6))
        assertEquals(0, last)
    }

    private fun assertEquals(want: Int, got: Int, slack: Int) = assertTrue("$got", got in want - slack..want + slack)
}
