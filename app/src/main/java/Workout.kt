package io.github.aidem12.caratulas

/** A workout recorded with the watch. Meters, kilocalories and steps are 0 when it didn't count them. */
data class Workout(val start: Long, val end: Long, val type: Int, val seconds: Int, val meters: Int, val kcal: Int, val steps: Int, val pulse: Int = 0, val top: Int = 0) {
    val name get() = NAMES[type] ?: "Ejercicio"
    /** Seconds each kilometer took, for what is done on foot. */
    val pace get() = if (type in ON_FOOT && meters >= 100 && seconds > 0) (seconds * 1000L / meters).toInt() else 0

    companion object {
        private val ON_FOOT = setOf(1, 2, 4, 5, 13, 14)
        private val NAMES = mapOf(1 to "Carrera", 2 to "Caminata", 3 to "Ciclismo", 4 to "Montaña", 5 to "Carrera en interior", 6 to "Natación", 7 to "Bicicleta fija", 8 to "Natación en aguas abiertas", 13 to "Caminata en interior", 14 to "Senderismo",
            21 to "Saltar la cuerda", 128 to "Ping-pong", 129 to "Bádminton", 130 to "Tenis", 131 to "Fútbol", 132 to "Baloncesto", 133 to "Voleibol", 134 to "Elíptica", 135 to "Remo en máquina", 136 to "Escaladora", 137 to "Yoga", 138 to "Pilates",
            139 to "Aeróbic", 140 to "Fuerza", 141 to "Spinning", 143 to "HIIT", 145 to "CrossFit", 146 to "Entrenamiento funcional", 147 to "Acondicionamiento", 148 to "Taekwondo", 149 to "Boxeo", 151 to "Karate", 153 to "Danza del vientre", 155 to "Baile latino", 156 to "Ballet",
            157 to "Abdominales", 162 to "Baile urbano", 163 to "Patinaje", 164 to "Artes marciales", 166 to "Tai chi", 167 to "Baile", 168 to "Hula-hula", 177 to "Subir escaleras", 180 to "Bolos", 182 to "Balonmano", 183 to "Béisbol", 184 to "Softbol", 186 to "Rugby", 187 to "Fútbol playa",
            188 to "Voleibol playa", 190 to "Hockey", 191 to "Squash", 195 to "Surf", 196 to "Pesca", 200 to "Remo", 203 to "Patinaje sobre hielo", 209 to "Skate", 210 to "Escalada", 224 to "Pádel")

        /** The totals the watch gives; without a beginning and an end there is nothing to keep. */
        fun read(d: Map<Int, ByteArray>, pulse: List<Int>): Workout? {
            fun n(tag: Int) = d[tag]?.let(WatchLink::i32) ?: 0
            val start = n(4).toLong() and 0xFFFFFFFFL; val end = n(5).toLong() and 0xFFFFFFFFL
            if (start == 0L || end < start) return null
            // The time moving is in tenths of a second in 9 and in seconds in 0x12, not always there.
            val seconds = n(0x12).takeIf { it in 1..(end - start + 60) } ?: (end - start).toInt()
            return Workout(start, end, n(0x14), seconds, n(7).coerceAtLeast(0), n(6).coerceAtLeast(0), n(8).coerceAtLeast(0), if (pulse.isEmpty()) 0 else pulse.average().toInt(), pulse.maxOrNull() ?: 0)
        }

        /** The pulse is the first byte of every record of a block, when the block has it. */
        fun pulse(d: Map<Int, ByteArray>): List<Int> {
            val head = d[4] ?: return emptyList(); val all = d[5] ?: return emptyList()
            if (head.size != 14) return emptyList()
            val count = WatchLink.i32(head.copyOfRange(9, 11)); val size = head[11].toInt() and 255; val bits = WatchLink.i32(head.copyOfRange(12, 14))
            if (bits and 1 == 0 || size == 0 || count * size != all.size) return emptyList()
            return (0 until count).map { all[it * size].toInt() and 255 }.filter { it in 30..230 }
        }
    }
}
