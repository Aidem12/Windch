package io.github.aidem12.caratulas

/** The X5i's big pictures: 256 colors and a byte a point, with the header of LVGL 9 (I8). */
object Indexed {
    /** Points that let something through are only at the preview's corners, and are black there. */
    private const val SHADES = 16

    fun encode(p: Pixels): ByteArray {
        val clear = p.argb.any { it ushr 24 != 255 }
        val first = if (clear) SHADES else 0
        val colors = palette(p.argb, 256 - first)
        val stride = (p.w + 63) / 64 * 64
        val out = ByteArray(stride * p.h)
        val near = HashMap<Int, Int>()
        // What each point's color is off by goes to the ones after it, so that soft changes show no steps.
        var here = Array(3) { FloatArray(p.w + 2) }; var below = Array(3) { FloatArray(p.w + 2) }
        for (y in 0 until p.h) {
            for (x in 0 until p.w) {
                val c = p.argb[y * p.w + x]; val a = c ushr 24
                if (a != 255) { out[y * stride + x] = (a * (SHADES - 1) / 254).toByte(); continue }
                val want = IntArray(3) { k -> val v = c shr (16 - 8 * k) and 255; if (v == 0) 0 else (v + here[k][x + 1]).toInt().coerceIn(0, 255) }
                val rgb = want[0] shl 16 or (want[1] shl 8) or want[2]
                val i = near.getOrPut(rgb) { nearest(colors, rgb) }
                out[y * stride + x] = (first + i).toByte()
                for (k in 0..2) {
                    val e = (want[k] - (colors[i] shr (16 - 8 * k) and 255)).toFloat()
                    here[k][x + 2 - (if (x == p.w - 1) 1 else 0)] += e * 7 / 16
                    below[k][x] += e * 3 / 16; below[k][x + 1] += e * 5 / 16; if (x < p.w - 1) below[k][x + 2] += e / 16
                }
            }
            val done = here; here = below; below = done; below.forEach { it.fill(0f) }
        }
        val b = Bytes().le32(0x0A19).le16(p.w).le16(p.h).le32(stride)
        // Little endian: blue goes first.
        for (i in 0..255) b.le32(when { i < first -> (i * 255 / (SHADES - 1)) shl 24; i - first < colors.size -> 0xFF000000.toInt() or colors[i - first]; else -> 0xFF000000.toInt() })
        return b.put(out).done()
    }

    private fun nearest(colors: IntArray, rgb: Int): Int {
        var best = 0; var off = Int.MAX_VALUE
        for (i in colors.indices) {
            val r = (colors[i] shr 16 and 255) - (rgb shr 16 and 255); val g = (colors[i] shr 8 and 255) - (rgb shr 8 and 255); val b = (colors[i] and 255) - (rgb and 255)
            val d = 2 * r * r + 4 * g * g + b * b
            if (d < off) { off = d; best = i }
        }
        return best
    }

    /** The colors are split in two where they differ the most, again and again, and each group gives its mean. */
    private fun palette(argb: IntArray, most: Int): IntArray {
        val times = HashMap<Int, Int>()
        for (c in argb) if (c ushr 24 == 255) times.merge(c and 0xFFFFFF, 1, Int::plus)
        if (times.isEmpty()) return intArrayOf(0)
        if (times.size <= most) return times.keys.toIntArray()
        class Box(val colors: List<Int>) {
            val shift: Int; val worth: Long
            init {
                var wide = -1; var at = 0
                for (s in listOf(16, 8, 0)) { val w = colors.maxOf { it shr s and 255 } - colors.minOf { it shr s and 255 }; if (w > wide) { wide = w; at = s } }
                shift = at; worth = if (colors.size < 2) -1 else wide.toLong() * wide * colors.sumOf { times.getValue(it).toLong() }
            }
        }
        val boxes = arrayListOf(Box(times.keys.toList()))
        while (boxes.size < most) {
            val box = boxes.maxBy { it.worth }
            if (box.worth < 0) break
            val sorted = box.colors.sortedBy { it shr box.shift and 255 }
            val half = sorted.sumOf { times.getValue(it).toLong() } / 2
            var seen = 0L; var cut = 0
            while (cut < sorted.size - 1 && seen < half) seen += times.getValue(sorted[cut++])
            cut = cut.coerceIn(1, sorted.size - 1)
            boxes.remove(box); boxes += Box(sorted.subList(0, cut)); boxes += Box(sorted.subList(cut, sorted.size))
        }
        return IntArray(boxes.size) { i ->
            val n = boxes[i].colors.sumOf { times.getValue(it).toLong() }
            fun mean(s: Int) = (boxes[i].colors.sumOf { (it shr s and 255).toLong() * times.getValue(it) } / n).toInt()
            mean(16) shl 16 or (mean(8) shl 8) or mean(0)
        }
    }
}
