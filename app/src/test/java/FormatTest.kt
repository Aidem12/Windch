package io.github.aidem12.caratulas

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.Random
import kotlin.math.hypot

class FormatTest {
    private val template = File("src/main/assets/plantilla.bin").readBytes()

    private fun disc(w: Int, h: Int, k: Int, rgb: Int) = Pixels(w, h, IntArray(w * h) {
        val d = hypot(it % w - w / 2f, it / w - h / 2f)
        val a = ((minOf(w, h) * (.2f + k * .03f) - d) * 90).toInt().coerceIn(0, 255)
        if (a == 0) 0 else (a shl 24) or rgb
    })

    private fun scene(seed: Int) = Pixels(FACE_W, FACE_H, IntArray(FACE_W * FACE_H).also { px ->
        val r = Random(seed.toLong())
        for (i in px.indices) { val x = i % FACE_W; val y = i / FACE_W; val n = if (seed > 0) r.nextInt(seed) else 0
            px[i] = (255 shl 24) or (minOf(255, x / 2 + n) shl 16) or (minOf(255, y / 3 + n) shl 8) or minOf(255, (x + y) / 5 + n) }
    })

    /** One of each kind of thing, as the painter makes them. */
    private fun art(noise: Int): FaceArt {
        fun digits(n: Int, rgb: Int = 0xFFFFFF) = List(n) { disc(14, 24, it, rgb) }
        val hand = Pixels(HAND_W, HAND_H, IntArray(HAND_W * HAND_H) { if (it % HAND_W in 16..24 && it / HAND_W in 40..195) 0xFF8FDCFF.toInt() else 0 })
        return FaceArt("Prueba ñandú", scene(0), listOf(Element.Still(0, 0, scene(noise), true), Element.Still(40, 60, disc(22, 22, 1, 0xFF0000)),
            Element.Choice(10, 20, Source.HOUR_TENS, List(10) { disc(57, 133, it, 0xFFCC22) }), Element.Choice(100, 300, Source.BATTERY, List(11) { disc(80, 80, it, 0x30D158) }, List(11) { it * 10 }),
            Element.Choice(5, 5, Source.HALF, List(2) { disc(40, 20, it, 0xFFFFFF) }), Element.Choice(9, 200, Source.SKY, List(18) { disc(50, 50, it % 10, 0xFFFFFF) }, List(18) { it }),
            Element.Number(195, 390, Source.STEPS, 5, Align.Center, false, digits(11)), Element.Number(120, 390, Source.BATTERY, 0, Align.Center, false, digits(11), disc(14, 24, 0, 0xFFFFFF)),
            Element.Number(300, 390, Source.METERS, 0x25, Align.Right, false, digits(12), null, -8), Element.Number(30, 100, Source.SECONDS, 2, Align.Left, true, digits(11)),
            Element.Hand(175, 30, Source.HOURS, 24, 7200, hand), Element.Hand(175, 30, Source.MINUTES, 60, 3600, hand)))
    }

    /** The X5i's file, written out for tools outside the app to read. */
    @Test fun x5i() {
        val all = art(6); val b = FaceFile(template).buildX5i(all)
        assertTrue(b.size <= Format.X5i.limit)
        System.getenv("X5I_OUT")?.let { File(it).writeBytes(b) }
        // The hands say what those of the watch's own "Flowing Time" do, but for the picture's number and the pivot's height.
        val hex = b.joinToString("") { "%02x".format(it) }
        assertTrue(Regex("081100300000e803......0200000000001800001400c3000000201c00000000").containsMatchIn(hex))
        assertTrue(Regex("101100300000e803......0200000000003c00001400c3000000100e00000000").containsMatchIn(hex))
        // Their pictures, 40 x 390, are the only ones with 8 bits of alpha.
        assertTrue(Regex("414a504730009001........0101080a").containsMatchIn(hex))
        // The battery's pictures are chosen as in the line of that same face.
        assertTrue(Regex("0841002000000000......0300020000000000000a00000014000000").containsMatchIn(hex))
        val moving = FaceArt(all.name, all.preview, all.elements + Element.Moving(20, 30, List(2) { disc(40, 40, it, 0xFFFFFF) }, 125))
        assertThrows(IllegalStateException::class.java) { FaceFile(template).buildX5i(moving) }
    }

    /** Java's own reader gives back the colors that went in. */
    @Test fun jpeg() {
        val w = 64; val h = 80; val rgb = IntArray(w * h) { val x = it % w; val y = it / w; (x * 4 shl 16) or (y * 3 shl 8) or (255 - x * 2) }
        // Android's library doesn't have it, but the Java that runs the tests does.
        val back = Class.forName("javax.imageio.ImageIO").getMethod("read", java.io.InputStream::class.java).invoke(null, Jpeg.encode(w, h, rgb, 92).inputStream())!!
        val kind = Class.forName("java.awt.image.BufferedImage"); val int = Int::class.javaPrimitiveType
        assertEquals(w, kind.getMethod("getWidth").invoke(back)); assertEquals(h, kind.getMethod("getHeight").invoke(back))
        val point = kind.getMethod("getRGB", int, int)
        for (i in rgb.indices) { val c = point.invoke(back, i % w, i / w) as Int; for (s in listOf(16, 8, 0)) assertEquals("$i", (rgb[i] shr s and 255).toFloat(), (c shr s and 255).toFloat(), 12f) }
    }

    /** The definitions are the ones read in the watch's own faces, word by word. */
    @Test fun rules() {
        val b = FaceFile(template).build(art(0))
        fun u(p: Int) = (0..3).fold(0L) { v, i -> v or (b[p + i].toLong() and 255 shl 8 * i) }
        val n = u(0xb0 + 56).toInt(); val at = u(0xb4 + 56).toInt()
        val words = (0 until n).map { i -> val p = u(at + 16 * i + 8).toInt(); (0 until u(at + 16 * i + 12).toInt() step 4).joinToString(" ") { "%08x".format(u(p + it)) } }
        assertEquals("2000110a 03e80000 03000000 00000000", words[0])
        assertEquals("20004108 03e80000 03000001 00000200 00000000 0000000a 00000014 0000001e 00000028 00000032 0000003c 00000046 00000050 0000005a 00000064", words[1])
        assertEquals("20001310 00000002 03000002 00000000", words[2])
        assertEquals("20003130 00000000 03000003 00000200 " + (0..17).joinToString(" ") { "%08x".format(it) }, words[3])
        assertEquals("12052108 03e80000 03000004 00000000 00000000", words[4])
        assertEquals("12004108 03e80000 03000005 00000000 02000003", words[5])
        assertEquals("18252118 03e80000 03000006 000000f8 00000000", words[6])
        assertEquals("15021118 03e80000 03000007 00000000 00000000", words[7])
        assertEquals("30001108 03e80000 02000004 00000000 00001800 00c30014 1c200000 00000000", words[8])
        assertEquals("30001110 03e80000 02000005 00000000 00003c00 00c30014 0e100000 00000000", words[9])
        assertEquals(b.size.toLong(), u(at + 16 * (n - 1) + 8) + u(at + 16 * (n - 1) + 12))
    }

    /** Which pictures, how many, how long each is shown and how many times: as other watches with this kind of file have it. */
    @Test fun moving() {
        val b = FaceFile(template).build(FaceArt("Mueve", scene(0), listOf(Element.Still(0, 0, scene(0), true),
            Element.Moving(20, 30, List(12) { disc(40, 40, it, 0xFFFFFF) }, 125), Element.Moving(90, 300, List(2) { disc(30, 30, it, 0xFF0000) }, 500, 0xffff))))
        fun u(p: Int) = (0..3).fold(0L) { v, i -> v or (b[p + i].toLong() and 255 shl 8 * i) }
        fun words(at: Int, n: Int) = (0 until n).joinToString(" ") { "%08x".format(u(at + 4 * it)) }
        assertEquals(2L, u(0xb0 + 32))
        val at = u(0xb4 + 32).toInt()
        assertEquals("04000000 00000000", words(at, 2)); assertEquals("04000001 00000000", words(at + 16, 2)); assertEquals(12L, u(at + 12))
        assertEquals("03000000 007d000c 00000000", words(u(at + 8).toInt(), 3)); assertEquals("03000001 01f40002 0000ffff", words(u(at + 24).toInt(), 3))
        val elements = u(0xb4).toInt()
        assertEquals("04000000 001e0014 00000000 00000000", words(u(elements + 24).toInt(), 4))
    }

    @Test fun faces() {
        val out = File(System.getProperty("java.io.tmpdir"), "caratulas-test").apply { mkdirs() }
        val plain = FaceFile(template).build(art(0))
        val noisy = FaceFile(template).build(art(12))
        File(out, "lisa.bin").writeBytes(plain); File(out, "ruido.bin").writeBytes(noisy)
        println("lisa ${plain.size} ruido ${noisy.size} en $out")
        assertTrue(noisy.size <= FaceFile.LIMIT + 2 * 46_820)
        assertThrows(IllegalStateException::class.java) { FaceFile(template).build(art(250), 60_000) }
    }

    /** Sizes at the edges: one row, exactly one block, one row more than a block, odd widths. */
    @Test fun images() {
        val r = Random(7)
        for ((w, h) in listOf(1 to 1, 3 to 1, 5 to 127, 8 to 128, 9 to 129, 390 to 257)) {
            Ezip.color(w, h, ByteArray(w * h * 3).also(r::nextBytes))
            Ezip.color(w, h, ByteArray(w * h * 3))
            Ezip.white(w, h, ByteArray(w * h).also(r::nextBytes))
            Ezip.white(w, h, ByteArray(w * h))
        }
    }

    /** The numbers of a real greeting between HONOR Health and the watch. */
    @Test fun greeting() {
        val watch = Auth.hex("596dbb064c16a301c16d8105b318b802")
        val phone = Auth.hex("38ff8bbebf14b7411f2218c358b1edc8")
        assertArrayEquals(Auth.hex("ba3c4be6ec9812b5d93333340b6b7874ac1cf56db22d3bb83812830fe7a82d76"), Auth.phoneProof(4, watch, phone))
        assertArrayEquals(Auth.hex("0bc8bfcc72e978405507e247389f5dd4d4e16d5d9f3f90e64d08ca6bd6651b53"), Auth.watchProof(watch, phone))
    }
}
