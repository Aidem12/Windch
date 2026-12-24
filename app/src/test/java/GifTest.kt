package io.github.aidem12.caratulas

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class GifTest {
    private val bytes = File("src/debug/assets/prueba.gif").readBytes()

    /** Every picture, point by point, is the one that Windows reads in the same file. */
    @Test fun same() {
        val g = Gif.read(bytes)!!
        assertEquals(144, g.w); assertEquals(200, g.h); assertEquals(16, g.frames.size)
        assertEquals(listOf(100, 200, 100, 100, 200, 100, 100, 200, 100, 100, 100, 200, 100, 200, 100, 100), g.millis); assertEquals(131, g.pace)
        val sums = g.frames.map { f ->
            val b = ByteArray(f.size * 4) { i -> (f[i / 4] shr 8 * (i % 4)).toByte() }
            MessageDigest.getInstance("MD5").digest(b).take(4).joinToString("") { "%02x".format(it) }
        }
        assertEquals("15ba4374 4ce22b80 14ce942c e61b31f2 8654d6e6 0d4374c4 5d7c8160 b2c5580a 21ee7e09 c0cd7601 09bdf2c3 e520f55f f10436fc d6247ac8 bf79f288 696599ca", sums.joinToString(" "))
    }

    /** Broken files don't stop the app. */
    @Test fun broken() {
        assertNull(Gif.read(ByteArray(0))); assertNull(Gif.read(ByteArray(100))); assertNull(Gif.read(bytes.copyOf(500)))
        assertTrue(Gif.read(bytes.copyOf(bytes.size / 2))!!.frames.size in 5..10)
        val r = java.util.Random(3)
        repeat(300) { Gif.read(bytes.copyOf().also { b -> repeat(20) { b[13 + r.nextInt(b.size - 13)] = r.nextInt().toByte() } }) }
    }
}
