package io.github.aidem12.caratulas

import java.io.ByteArrayOutputStream
import java.util.PriorityQueue
import java.util.zip.Adler32
import java.util.zip.Inflater
import kotlin.math.abs

/**
 * The watch's image format ("ezip"): PNG-style filtered rows in blocks of 128, each block one deflate stream,
 * with the Huffman tables written once and shared by every block. Android's own Deflater cannot make it (shared
 * tables, an 8 KB window), so the matching and the coding are done here. Every image is read back before use.
 */
object Ezip {
    private const val WINDOW = 8191
    private const val ROWS = 128
    private val LEN_BASE = intArrayOf(3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 15, 17, 19, 23, 27, 31, 35, 43, 51, 59, 67, 83, 99, 115, 131, 163, 195, 227, 258)
    private val LEN_EXTRA = intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 5, 0)
    private val DIST_BASE = intArrayOf(1, 2, 3, 4, 5, 7, 9, 13, 17, 25, 33, 49, 65, 97, 129, 193, 257, 385, 513, 769, 1025, 1537, 2049, 3073, 4097, 6145, 8193, 12289, 16385, 24577)
    private val DIST_EXTRA = IntArray(30) { if (it < 4) 0 else it / 2 - 1 }
    private val ORDER = intArrayOf(16, 17, 18, 0, 8, 7, 9, 6, 10, 5, 11, 4, 12, 3, 13, 2, 14, 1, 15)

    /** A full-color image: 3 bytes a pixel, RGB565 (little endian) and alpha. */
    fun color(w: Int, h: Int, pixels: ByteArray): ByteArray {
        val head = Bytes().be32(0x4c182000).be16(w).be16(h).be32(0)
        return wrap(w, h, 2, encode(head, w * 3, h, 3, pixels), w * 3, 3, pixels)
    }

    /** A white image with 16 steps of transparency (4 bits a pixel), like the watch's own digits. */
    fun white(w: Int, h: Int, alpha: ByteArray): ByteArray {
        val stride = (w * 4 + 7) / 8
        val pixels = ByteArray(stride * h)
        for (y in 0 until h) for (x in 0 until w) {
            val q = ((alpha[y * w + x].toInt() and 255) + 8) / 17
            val i = y * stride + x / 2
            pixels[i] = (pixels[i].toInt() or (if (x % 2 == 0) q shl 4 else q)).toByte()
        }
        val head = Bytes().be32(0x43042000).be16(w).be16(h).be16(16).be16(0)
        for (k in 0..15) if (k == 0) head.be32(0) else head.be32(0xFFFFFF00.toInt() or 17 * k)
        return wrap(w, h, 1, encode(head, stride, h, 1, pixels), stride, 1, pixels)
    }

    private fun wrap(w: Int, h: Int, cf: Int, body: ByteArray, stride: Int, bpp: Int, pixels: ByteArray): ByteArray {
        val headSize = if (cf == 1) 12 + 16 * 4 else 12
        check(decode(body, headSize, stride, h, bpp).contentEquals(pixels)) { tr("imagen $w×$h mal comprimida", "image $w×$h badly compressed") }
        return Bytes().le32(cf or (w shl 10) or (h shl 21)).le32(0).be32(body.size + 4).put(body).align().done()
    }

    // ---- encoding ----

    private fun encode(head: Bytes, stride: Int, h: Int, bpp: Int, pixels: ByteArray): ByteArray {
        val rows = minOf(ROWS, h)
        val count = (h + rows - 1) / rows
        val raw = (0 until count).map { filter(pixels, stride, it * rows, minOf(rows, h - it * rows), bpp) }
        val tokens = raw.map(::match)
        val lit = IntArray(286)
        val dist = IntArray(30)
        for (list in tokens) {
            lit[256]++
            for (t in list) if (t < 256) lit[t]++ else { lit[257 + lenCode(t ushr 16)]++; dist[distCode(t and 0xFFFF)]++ }
        }
        var litLen = lengths(lit, 15)
        var distLen = lengths(dist, 15)
        litLen = litLen.copyOf(maxOf(257, litLen.indexOfLast { it != 0 } + 1))
        distLen = distLen.copyOf(maxOf(1, distLen.indexOfLast { it != 0 } + 1))
        val runs = runs(litLen) + runs(distLen)
        val freq = IntArray(19)
        for (r in runs) freq[r[0]]++
        val clLen = lengths(freq, 7)
        var hc = 19
        while (hc > 4 && clLen[ORDER[hc - 1]] == 0) hc--
        val litCode = codes(litLen)
        val distCode = codes(distLen)
        val clCode = codes(clLen)

        val table = Bits()
        table.put(litLen.size - 257, 5); table.put(distLen.size - 1, 5); table.put(hc - 4, 4)
        for (i in 0 until hc) table.put(clLen[ORDER[i]], 3)
        for ((s, extra, n) in runs) { table.put(clCode[s], clLen[s]); table.put(extra, n) }

        head.be16(rows).be16(count)
        val base = head.size + 4 * count
        val body = Bytes().put(table.done())
        val offsets = IntArray(count)
        for ((k, list) in tokens.withIndex()) {
            while ((base + body.size) % 4 != 0) body.put(ByteArray(1))
            offsets[k] = base + body.size + 4          // the offsets count the size field that comes before the stream
            val out = Bits()
            out.put(if (k == count - 1) 1 else 0, 1); out.put(2, 2)
            for (t in list) {
                if (t < 256) { out.put(litCode[t], litLen[t]); continue }
                val l = t ushr 16
                val d = t and 0xFFFF
                val lc = lenCode(l)
                val dc = distCode(d)
                out.put(litCode[257 + lc], litLen[257 + lc]); out.put(l - LEN_BASE[lc], LEN_EXTRA[lc])
                out.put(distCode[dc], distLen[dc]); out.put(d - DIST_BASE[dc], DIST_EXTRA[dc])
            }
            out.put(litCode[256], litLen[256])
            body.put(out.done())
        }
        val sum = Adler32()
        for (r in raw) sum.update(r)
        body.be32(sum.value.toInt())
        for (o in offsets) head.be32(o)
        return head.put(body.done()).done()
    }

    /** Each row with the PNG filter that leaves the smallest numbers (color only: palettes don't gain from it). */
    private fun filter(px: ByteArray, stride: Int, first: Int, rows: Int, bpp: Int): ByteArray {
        val out = ByteArray(rows * (stride + 1))
        if (bpp == 1) {
            for (y in 0 until rows) System.arraycopy(px, (first + y) * stride, out, y * (stride + 1) + 1, stride)
            return out
        }
        val tries = Array(5) { ByteArray(stride) }
        for (y in 0 until rows) {
            val row = (first + y) * stride
            val sums = IntArray(5)
            for (i in 0 until stride) {
                val x = px[row + i].toInt() and 255
                val a = if (i >= bpp) px[row + i - bpp].toInt() and 255 else 0
                val b = if (y > 0) px[row - stride + i].toInt() and 255 else 0
                val c = if (y > 0 && i >= bpp) px[row - stride + i - bpp].toInt() and 255 else 0
                for (t in 1..4) {
                    val v = (x - predict(t, a, b, c)).toByte()
                    tries[t][i] = v
                    sums[t] += abs(v.toInt())
                }
            }
            val best = (1..4).minBy { sums[it] }
            out[y * (stride + 1)] = best.toByte()
            System.arraycopy(tries[best], 0, out, y * (stride + 1) + 1, stride)
        }
        return out
    }

    private fun predict(type: Int, a: Int, b: Int, c: Int): Int = when (type) {
        1 -> a
        2 -> b
        3 -> (a + b) / 2
        4 -> {
            val p = a + b - c
            val pa = abs(p - a); val pb = abs(p - b); val pc = abs(p - c)
            if (pa <= pb && pa <= pc) a else if (pb <= pc) b else c
        }
        else -> 0
    }

    /** LZ77 with lazy matching. A token is a byte (< 256) or length << 16 | distance. */
    private fun match(data: ByteArray): IntArray {
        val n = data.size
        val out = IntArray(n)
        var size = 0
        val head = IntArray(1 shl 15) { -1 }
        val prev = IntArray(n)
        fun hash(i: Int) = ((data[i].toInt() and 255 shl 10) xor (data[i + 1].toInt() and 255 shl 5) xor (data[i + 2].toInt() and 255)) and 0x7FFF
        fun insert(i: Int) { if (i + 2 < n) { val h = hash(i); prev[i] = head[h]; head[h] = i } }
        fun find(i: Int): Int {
            if (i + 2 >= n) return 0
            var j = head[hash(i)]
            var best = 2
            var at = 0
            var chain = 256
            val limit = minOf(258, n - i)
            while (j >= 0 && i - j <= WINDOW && chain-- > 0) {
                if (best < limit && data[j + best] == data[i + best]) {
                    var l = 0
                    while (l < limit && data[j + l] == data[i + l]) l++
                    if (l > best) { best = l; at = i - j; if (l == limit) break }
                }
                j = prev[j]
            }
            // A match of three far away costs more than three bytes.
            return if (best < 3 || (best == 3 && at > 4096)) 0 else best shl 16 or at
        }
        var i = 0
        var pending = -1
        while (i < n) {
            val now = if (pending >= 0) pending else find(i)
            pending = -1
            if (now == 0) { out[size++] = data[i].toInt() and 255; insert(i); i++; continue }
            insert(i)
            if (now ushr 16 < 64) {
                val next = find(i + 1)
                if (next ushr 16 > now ushr 16) { out[size++] = data[i].toInt() and 255; i++; pending = next; continue }
            }
            out[size++] = now
            for (k in 1 until (now ushr 16)) insert(i + k)
            i += now ushr 16
        }
        return out.copyOf(size)
    }

    private fun lenCode(l: Int): Int { var s = 28; while (LEN_BASE[s] > l) s--; return s }
    private fun distCode(d: Int): Int { var s = 29; while (DIST_BASE[s] > d) s--; return s }

    /** Huffman code lengths, none longer than `max`; at least two symbols, so the table is always complete. */
    private fun lengths(freq: IntArray, max: Int): IntArray {
        val f = freq.copyOf()
        for (i in f.indices) { if (f.count { it > 0 } >= 2) break; if (f[i] == 0) f[i] = 1 }
        class Node(val weight: Long, val order: Int, val symbols: IntArray)
        while (true) {
            val heap = PriorityQueue<Node>(compareBy({ it.weight }, { it.order }))
            for (i in f.indices) if (f[i] > 0) heap.add(Node(f[i].toLong(), i, intArrayOf(i)))
            val len = IntArray(f.size)
            while (heap.size > 1) {
                val a = heap.poll()!!
                val b = heap.poll()!!
                val all = a.symbols + b.symbols
                for (s in all) len[s]++
                heap.add(Node(a.weight + b.weight, minOf(a.order, b.order), all))
            }
            if (len.max() <= max) return len
            for (i in f.indices) if (f[i] > 0) f[i] = f[i] / 2 + 1
        }
    }

    /** Canonical codes, already bit-reversed (deflate writes them that way round). */
    private fun codes(len: IntArray): IntArray {
        val count = IntArray(17)
        for (l in len) if (l > 0) count[l]++
        val next = IntArray(17)
        var code = 0
        for (l in 1..15) { code = (code + count[l - 1]) shl 1; next[l] = code }
        return IntArray(len.size) { if (len[it] == 0) 0 else Integer.reverse(next[len[it]]++) ushr (32 - len[it]) }
    }

    /** The code lengths themselves, with runs shortened: symbol, extra value, extra bits. */
    private fun runs(len: IntArray): List<IntArray> {
        val out = ArrayList<IntArray>()
        var i = 0
        while (i < len.size) {
            var j = i
            while (j < len.size && len[j] == len[i]) j++
            var n = j - i
            val v = len[i]
            if (v == 0) {
                while (n >= 11) { val k = minOf(n, 138); out += intArrayOf(18, k - 11, 7); n -= k }
                if (n >= 3) { out += intArrayOf(17, n - 3, 3); n = 0 }
            } else {
                out += intArrayOf(v, 0, 0); n--
                while (n >= 3) { val k = minOf(n, 6); out += intArrayOf(16, k - 3, 2); n -= k }
            }
            repeat(n) { out += intArrayOf(v, 0, 0) }
            i = j
        }
        return out
    }

    // ---- reading back ----

    /**
     * Unpacks an image with the system's Inflater: the shared table is put back into each block, so this does not
     * lean on the code that wrote it. Throws if anything is off.
     */
    fun decode(b: ByteArray, headSize: Int, stride: Int, h: Int, bpp: Int): ByteArray {
        val rows = be16(b, headSize)
        val count = be16(b, headSize + 2)
        val offsets = IntArray(count) { be32(b, headSize + 4 + 4 * it) - 4 }
        val from = (headSize + 4 + 4 * count) * 8
        val to = tableEnd(b, from)
        val out = ByteArray(stride * h)
        val sum = Adler32()
        for (k in 0 until count) {
            val start = offsets[k]
            val end = if (k + 1 < count) offsets[k + 1] else b.size
            val bits = Bits()
            bits.put(5, 3)                                     // final block, dynamic tables
            bits.copy(b, from, to)
            bits.copy(b, start * 8 + 3, end * 8)
            val r = minOf(rows, h - k * rows)
            val raw = ByteArray(r * (stride + 1))
            val inflater = Inflater(true)
            inflater.setInput(bits.done() + ByteArray(8))
            var got = 0
            while (got < raw.size) { val n = inflater.inflate(raw, got, raw.size - got); if (n <= 0) error(tr("bloque $k incompleto", "block $k is incomplete")); got += n }
            check(inflater.inflate(ByteArray(1)) == 0 && inflater.finished()) { tr("bloque $k sin final", "block $k has no end") }
            inflater.end()
            sum.update(raw)
            unfilter(raw, r, stride, bpp, out, k * rows * stride)
        }
        check(be32(b, b.size - 4) == sum.value.toInt()) { tr("suma de control", "checksum") }
        return out
    }

    private fun unfilter(raw: ByteArray, rows: Int, stride: Int, bpp: Int, out: ByteArray, at: Int) {
        for (y in 0 until rows) {
            val type = raw[y * (stride + 1)].toInt()
            val row = at + y * stride
            for (i in 0 until stride) {
                val a = if (i >= bpp) out[row + i - bpp].toInt() and 255 else 0
                val b = if (y > 0) out[row - stride + i].toInt() and 255 else 0
                val c = if (y > 0 && i >= bpp) out[row - stride + i - bpp].toInt() and 255 else 0
                out[row + i] = (raw[y * (stride + 1) + 1 + i] + predict(type, a, b, c)).toByte()
            }
        }
    }

    /** Where the shared table ends, in bits. */
    private fun tableEnd(b: ByteArray, from: Int): Int {
        var p = from
        fun get(n: Int): Int { var v = 0; for (i in 0 until n) { v = v or ((b[p ushr 3].toInt() ushr (p and 7) and 1) shl i); p++ }; return v }
        val total = get(5) + 257 + get(5) + 1
        val hc = get(4) + 4
        val len = IntArray(19)
        for (i in 0 until hc) len[ORDER[i]] = get(3)
        val code = codes(len)
        var seen = 0
        while (seen < total) {
            var c = 0
            var l = 0
            var s = -1
            while (s < 0) { c = c or (get(1) shl l); l++; check(l <= 7) { tr("tabla", "table") }; s = len.indices.firstOrNull { len[it] == l && code[it] == c } ?: -1 }
            seen += when (s) { 16 -> 3 + get(2); 17 -> 3 + get(3); 18 -> 11 + get(7); else -> 1 }
        }
        check(seen == total) { tr("tabla", "table") }
        return p
    }

    private fun be16(b: ByteArray, p: Int) = (b[p].toInt() and 255 shl 8) or (b[p + 1].toInt() and 255)
    private fun be32(b: ByteArray, p: Int) = (be16(b, p) shl 16) or be16(b, p + 2)

    /** Bits written from the lowest up, as deflate wants them. */
    private class Bits {
        private val out = ByteArrayOutputStream()
        private var acc = 0L
        private var n = 0
        fun put(value: Int, bits: Int) {
            acc = acc or (value.toLong() shl n); n += bits
            while (n >= 8) { out.write(acc.toInt() and 255); acc = acc ushr 8; n -= 8 }
        }
        fun copy(b: ByteArray, from: Int, to: Int) {
            var p = from
            while (p < to && p and 7 != 0) { put(b[p ushr 3].toInt() ushr (p and 7) and 1, 1); p++ }
            while (p + 8 <= to) { put(b[p ushr 3].toInt() and 255, 8); p += 8 }
            while (p < to) { put(b[p ushr 3].toInt() ushr (p and 7) and 1, 1); p++ }
        }
        fun done(): ByteArray { if (n > 0) { out.write(acc.toInt() and 255); acc = 0; n = 0 }; return out.toByteArray() }
    }
}

/** A growing byte array that writes numbers either way round. */
class Bytes {
    private val out = ByteArrayOutputStream()
    val size get() = out.size()
    fun put(b: ByteArray) = apply { out.write(b, 0, b.size) }
    fun be16(v: Int) = apply { out.write(v ushr 8); out.write(v) }
    fun be32(v: Int) = apply { be16(v ushr 16); be16(v) }
    fun le16(v: Int) = apply { out.write(v); out.write(v ushr 8) }
    fun le32(v: Int) = apply { for (i in 0..3) out.write(v ushr (8 * i)) }
    fun align() = apply { while (size % 4 != 0) out.write(0) }
    fun done(): ByteArray = out.toByteArray()
}
