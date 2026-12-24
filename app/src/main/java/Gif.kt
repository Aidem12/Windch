package io.github.aidem12.caratulas

/** The pictures of a GIF, whole and in order, with how long each one is shown. */
class Gif(val w: Int, val h: Int, val frames: List<IntArray>, val millis: List<Int>) {
    /** The watch shows them all for the same time: this keeps the whole turn as long as it was. */
    val pace get() = (millis.sum() / millis.size).coerceIn(20, 2000)

    companion object {
        /** Points in all the pictures together: what a phone can hold without trouble. */
        private const val MOST = 40_000_000

        /** Null if it isn't a GIF or has no picture; one cut short gives the pictures it has. `most`: how many are read. */
        fun read(b: ByteArray, most: Int = 400): Gif? {
            if (b.size < 14 || String(b, 0, 4, Charsets.ISO_8859_1) != "GIF8") return null
            fun u(p: Int) = b[p].toInt() and 255
            fun u16(p: Int) = u(p) or (u(p + 1) shl 8)
            val w = u16(6); val h = u16(8)
            if (w !in 1..4096 || h !in 1..4096) return null
            fun colors(p: Int, n: Int) = IntArray(n) { (255 shl 24) or (u(p + 3 * it) shl 16) or (u(p + 3 * it + 1) shl 8) or u(p + 3 * it + 2) }
            var p = 13
            val frames = ArrayList<IntArray>(); val millis = ArrayList<Int>()
            try {
                var shared = IntArray(0)
                if (u(10) and 0x80 != 0) { val n = 2 shl (u(10) and 7); shared = colors(p, n); p += 3 * n }
                val screen = IntArray(w * h)
                var wait = 0; var clear = -1; var after = 0
                while (frames.size < minOf(most, MOST / (w * h))) when (u(p++)) {
                    0x21 -> {
                        if (u(p) == 0xf9 && u(p + 1) == 4) { val f = u(p + 2); after = f shr 2 and 7; clear = if (f and 1 != 0) u(p + 5) else -1; wait = 10 * u16(p + 3) }
                        p++; while (u(p) != 0) p += u(p) + 1; p++
                    }
                    0x2c -> {
                        val left = u16(p); val top = u16(p + 2); val iw = u16(p + 4); val ih = u16(p + 6); val f = u(p + 8); p += 9
                        var own = shared
                        if (f and 0x80 != 0) { val n = 2 shl (f and 7); own = colors(p, n); p += 3 * n }
                        val first = u(p++)
                        val start = p; var size = 0
                        while (u(p) != 0) { size += u(p); p += u(p) + 1 }
                        val packed = ByteArray(size); var q = start; var at = 0
                        while (u(q) != 0) { b.copyInto(packed, at, q + 1, q + 1 + u(q)); at += u(q); q += u(q) + 1 }
                        p++
                        val dots = unpack(packed, first, iw * ih)
                        val before = if (after == 3) screen.copyOf() else null
                        // Every eighth row first, then the ones in between.
                        val rows = if (f and 0x40 == 0) (0 until ih).toList() else (0 until ih step 8) + (4 until ih step 8) + (2 until ih step 4) + (1 until ih step 2)
                        for ((i, y) in rows.withIndex()) for (x in 0 until iw) {
                            val c = dots[i * iw + x].toInt() and 255
                            if (c != clear && c < own.size && top + y < h && left + x < w) screen[(top + y) * w + left + x] = own[c]
                        }
                        // As browsers do: hardly any wait means that nobody chose one.
                        frames += screen.copyOf(); millis += if (wait <= 10) 100 else wait
                        if (before != null) before.copyInto(screen)
                        else if (after == 2) for (y in top until minOf(h, top + ih)) screen.fill(0, minOf(w, left) + y * w, minOf(w, left + iw) + y * w)
                        wait = 0; clear = -1; after = 0
                    }
                    else -> break
                }
            } catch (_: IndexOutOfBoundsException) { }
            return if (frames.isEmpty()) null else Gif(w, h, frames, millis)
        }

        private fun unpack(b: ByteArray, first: Int, count: Int): ByteArray {
            if (first !in 1..8 || count > MOST) throw IndexOutOfBoundsException()
            val out = ByteArray(count); var n = 0
            val before = IntArray(4096); val last = ByteArray(4096); val row = ByteArray(4097)
            val reset = 1 shl first; val end = reset + 1
            for (i in 0 until reset) last[i] = i.toByte()
            var bits = first + 1; var next = end + 1; var old = -1; var head = 0
            var held = 0; var have = 0; var p = 0
            while (n < count) {
                while (have < bits) { if (p == b.size) return out; held = held or ((b[p++].toInt() and 255) shl have); have += 8 }
                val code = held and (1 shl bits) - 1; held = held ushr bits; have -= bits
                if (code == reset) { bits = first + 1; next = end + 1; old = -1; continue }
                if (code == end || code > next || (old < 0 && code >= reset)) return out
                var c = code; var k = 0
                if (code == next) { row[k++] = head.toByte(); c = old }
                while (c >= reset) { row[k++] = last[c]; c = before[c] }
                head = c; row[k++] = c.toByte()
                while (k > 0 && n < count) out[n++] = row[--k]
                if (old >= 0 && next < 4096) { before[next] = old; last[next] = head.toByte(); next++; if (next == 1 shl bits && bits < 12) bits++ }
                old = code
            }
            return out
        }
    }
}
