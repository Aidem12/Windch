package io.github.aidem12.caratulas

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** The X5i's small pictures: how opaque each point is (4 bits, in runs), then the colors as a JPEG. The hands, which the watch turns, have 8 bits: `fine`. */
object Ajpg {
    fun encode(p: Pixels, quality: Int, fine: Boolean = false): ByteArray {
        val w = (p.w + 15) / 16 * 16; val h = (p.h + 15) / 16 * 16
        val alpha = runs(if (fine) whole(p, w, h) else halves(p, w, h))
        return Bytes().put("AJPG".toByteArray()).le16(w).le16(h).le32(alpha.size).le16(if (fine) 0x101 else 1).put(byteArrayOf((w - p.w).toByte(), (h - p.h).toByte()))
            .put(alpha).put(Jpeg.encode(w, h, filled(p, w, h), quality)).align().done()
    }

    private fun whole(p: Pixels, w: Int, h: Int) = ByteArray(w * h) { i -> val x = i % w; val y = i / w; if (x < p.w && y < p.h) (p.argb[y * p.w + x] ushr 24).toByte() else 0 }

    /** Two points a byte, the first one in the low half. */
    private fun halves(p: Pixels, w: Int, h: Int): ByteArray {
        val raw = ByteArray(w * h / 2)
        for (y in 0 until p.h) for (x in 0 until p.w) {
            val a = ((p.argb[y * p.w + x] ushr 24) + 8) / 17; val i = (y * w + x) / 2
            raw[i] = (raw[i].toInt() or (if (x % 2 == 0) a else a shl 4)).toByte()
        }
        return raw
    }

    /** Each byte with how many times it repeats. */
    private fun runs(raw: ByteArray): ByteArray {
        val out = Bytes()
        var i = 0
        while (i < raw.size) {
            var n = 1
            while (i + n < raw.size && n < 255 && raw[i + n] == raw[i]) n++
            out.put(byteArrayOf(raw[i], n.toByte())); i += n
        }
        return out.done()
    }

    /** Where nothing is seen goes the mean color, so that the JPEG doesn't stain the edges. */
    private fun filled(p: Pixels, w: Int, h: Int): IntArray {
        var all = 0L; var r = 0L; var g = 0L; var b = 0L
        for (c in p.argb) { val a = (c ushr 24).toLong(); all += a; r += a * (c shr 16 and 255); g += a * (c shr 8 and 255); b += a * (c and 255) }
        val mean = if (all == 0L) 0 else ((r / all).toInt() shl 16) or ((g / all).toInt() shl 8) or (b / all).toInt()
        return IntArray(w * h) { i -> val x = i % w; val y = i / w; if (x < p.w && y < p.h) p.argb[y * p.w + x].let { if (it ushr 24 == 0) mean else it and 0xFFFFFF } else mean }
    }
}

/** Plain baseline JPEG with full color for every point (4:4:4), as in the watch's own files. Android's own encoder halves the color. */
object Jpeg {
    private val ZIGZAG = intArrayOf(0, 1, 8, 16, 9, 2, 3, 10, 17, 24, 32, 25, 18, 11, 4, 5, 12, 19, 26, 33, 40, 48, 41, 34, 27, 20, 13, 6, 7, 14, 21, 28,
        35, 42, 49, 56, 57, 50, 43, 36, 29, 22, 15, 23, 30, 37, 44, 51, 58, 59, 52, 45, 38, 31, 39, 46, 53, 60, 61, 54, 47, 55, 62, 63)
    private val LUMA = intArrayOf(16, 11, 10, 16, 24, 40, 51, 61, 12, 12, 14, 19, 26, 58, 60, 55, 14, 13, 16, 24, 40, 57, 69, 56, 14, 17, 22, 29, 51, 87, 80, 62,
        18, 22, 37, 56, 68, 109, 103, 77, 24, 35, 55, 64, 81, 104, 113, 92, 49, 64, 78, 87, 103, 121, 120, 101, 72, 92, 95, 98, 112, 100, 103, 99)
    private val CHROMA = IntArray(64) { 99 }.also { t -> intArrayOf(17, 18, 24, 47, 18, 21, 26, 66, 24, 26, 56, 99, 47, 66, 99, 99).forEachIndexed { i, v -> t[i / 4 * 8 + i % 4] = v } }

    /** One of the standard tables: how many codes there are of each length, and what they stand for. */
    private class Table(counts: String, symbols: String) {
        val counts = Auth.hex(counts); val symbols = Auth.hex(symbols)
        val code = IntArray(256); val size = IntArray(256)
        init {
            var c = 0; var k = 0
            for (l in 0 until 16) { repeat(this.counts[l].toInt()) { val s = this.symbols[k++].toInt() and 255; code[s] = c++; size[s] = l + 1 }; c = c shl 1 }
        }
    }
    private val DC = listOf(Table("00010501010101010100000000000000", "000102030405060708090a0b"), Table("00030101010101010101010000000000", "000102030405060708090a0b"))
    private val AC = listOf(
        Table("0002010303020403050504040000017d", "01020300041105122131410613516107227114328191a1082342b1c11552d1f02433627282090a161718191a25262728292a3435363738393a434445464748494a535455565758595a636465666768696a737475767778797a838485868788898a92939495969798999aa2a3a4a5a6a7a8a9aab2b3b4b5b6b7b8b9bac2c3c4c5c6c7c8c9cad2d3d4d5d6d7d8d9dae1e2e3e4e5e6e7e8e9eaf1f2f3f4f5f6f7f8f9fa"),
        Table("00020102040403040705040400010277", "0001020311040521310612415107617113223281081442 91a1b1c109233352f0156272d10a162434e125f11718191a262728292a35363738393a434445464748494a535455565758595a636465666768696a737475767778797a82838485868788898a92939495969798999aa2a3a4a5a6a7a8a9aab2b3b4b5b6b7b8b9bac2c3c4c5c6c7c8c9cad2d3d4d5d6d7d8d9dae2e3e4e5e6e7e8e9eaf2f3f4f5f6f7f8f9fa".replace(" ", "")))

    private val COS = Array(8) { u -> DoubleArray(8) { x -> cos((2 * x + 1) * u * PI / 16) * (if (u == 0) sqrt(.125) else .5) } }

    /** `rgb`: both measures have to be multiples of 8. */
    fun encode(w: Int, h: Int, rgb: IntArray, quality: Int): ByteArray {
        require(w % 8 == 0 && h % 8 == 0 && rgb.size == w * h)
        val scale = if (quality < 50) 5000 / quality else 200 - 2 * quality
        val quant = listOf(LUMA, CHROMA).map { t -> IntArray(64) { ((t[it] * scale + 50) / 100).coerceIn(1, 255) } }
        val out = Bytes().be16(0xFFD8).be16(0xFFE0).be16(16).put(Auth.hex("4a46494600010100000100010000"))
        for (i in 0..1) out.be16(0xFFDB).be16(67).put(byteArrayOf(i.toByte())).put(ByteArray(64) { quant[i][ZIGZAG[it]].toByte() })
        out.be16(0xFFC0).be16(17).put(byteArrayOf(8)).be16(h).be16(w).put(Auth.hex("03011100021101031101"))
        for (i in 0..1) for ((kind, t) in listOf(0 to DC[i], 16 to AC[i])) out.be16(0xFFC4).be16(19 + t.symbols.size).put(byteArrayOf((kind + i).toByte())).put(t.counts).put(t.symbols)
        out.be16(0xFFDA).be16(12).put(Auth.hex("03010002110311003f00"))

        val bits = Bits(out); val last = IntArray(3); val block = DoubleArray(64)
        for (by in 0 until h step 8) for (bx in 0 until w step 8) for (c in 0..2) {
            for (i in 0..63) {
                val v = rgb[(by + i / 8) * w + bx + i % 8]; val r = v shr 16 and 255; val g = v shr 8 and 255; val b = v and 255
                block[i] = when (c) { 0 -> .299 * r + .587 * g + .114 * b - 128; 1 -> -.168736 * r - .331264 * g + .5 * b; else -> .5 * r - .418688 * g - .081312 * b }
            }
            val t = minOf(c, 1); val q = quant[t]; val f = transform(block)
            val z = IntArray(64) { (f[ZIGZAG[it]] / q[ZIGZAG[it]]).roundToInt() }
            val step = z[0] - last[c]; last[c] = z[0]
            val n = length(step); bits.put(DC[t].code[n], DC[t].size[n]); bits.number(step, n)
            var zeros = 0
            for (i in 1..63) {
                if (z[i] == 0) { zeros++; continue }
                while (zeros > 15) { bits.put(AC[t].code[0xF0], AC[t].size[0xF0]); zeros -= 16 }
                val m = length(z[i]); val s = zeros shl 4 or m
                bits.put(AC[t].code[s], AC[t].size[s]); bits.number(z[i], m); zeros = 0
            }
            if (zeros > 0) bits.put(AC[t].code[0], AC[t].size[0])
        }
        bits.end()
        return out.be16(0xFFD9).done()
    }

    private fun transform(s: DoubleArray): DoubleArray {
        val half = DoubleArray(64); val out = DoubleArray(64)
        for (y in 0..7) for (u in 0..7) { var v = 0.0; for (x in 0..7) v += s[8 * y + x] * COS[u][x]; half[8 * y + u] = v }
        for (v in 0..7) for (u in 0..7) { var n = 0.0; for (y in 0..7) n += half[8 * y + u] * COS[v][y]; out[8 * v + u] = n }
        return out
    }

    private fun length(v: Int) = 32 - Integer.numberOfLeadingZeros(abs(v))

    /** Bits from the highest down; a zero goes after each FF so that it is not taken for a mark. */
    private class Bits(private val out: Bytes) {
        private var acc = 0; private var n = 0
        fun put(v: Int, size: Int) {
            acc = acc shl size or v; n += size
            while (n >= 8) { val b = acc shr (n - 8) and 255; out.put(byteArrayOf(b.toByte())); if (b == 255) out.put(byteArrayOf(0)); n -= 8 }
            acc = acc and ((1 shl n) - 1)
        }
        fun number(v: Int, size: Int) { if (size > 0) put(if (v < 0) v + (1 shl size) - 1 else v, size) }
        fun end() { if (n > 0) put((1 shl (8 - n)) - 1, 8 - n) }
    }
}
