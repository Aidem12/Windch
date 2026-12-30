package io.github.aidem12.caratulas

/** A workout recorded with the watch. Meters, kilocalories and steps are 0 when it didn't count them. */
data class Workout(val start: Long, val end: Long, val type: Int, val seconds: Int, val meters: Int, val kcal: Int, val steps: Int, val pulse: Int = 0, val top: Int = 0) {
    val name get() = NAMES[type] ?: tr("Ejercicio", "Exercise")
    /** Seconds each kilometer took, for what is done on foot. */
    val pace get() = if (type in ON_FOOT && meters >= 100 && seconds > 0) (seconds * 1000L / meters).toInt() else 0

    companion object {
        private val ON_FOOT = setOf(1, 2, 4, 5, 13, 14)
        private val NAMES get() = mapOf(1 to tr("Carrera", "Running"), 2 to tr("Caminata", "Walking"), 3 to tr("Ciclismo", "Cycling"), 4 to tr("Montaña", "Mountain"), 5 to tr("Carrera en interior", "Indoor running"), 6 to tr("Natación", "Swimming"), 7 to tr("Bicicleta fija", "Stationary bike"), 8 to tr("Natación en aguas abiertas", "Open water swimming"), 13 to tr("Caminata en interior", "Indoor walking"), 14 to tr("Senderismo", "Hiking"),
            21 to tr("Saltar la cuerda", "Jump rope"), 128 to tr("Ping-pong", "Table tennis"), 129 to tr("Bádminton", "Badminton"), 130 to tr("Tenis", "Tennis"), 131 to tr("Fútbol", "Football"), 132 to tr("Baloncesto", "Basketball"), 133 to tr("Voleibol", "Volleyball"), 134 to tr("Elíptica", "Elliptical"), 135 to tr("Remo en máquina", "Rowing machine"), 136 to tr("Escaladora", "Stair climber"), 137 to "Yoga", 138 to "Pilates",
            139 to tr("Aeróbic", "Aerobics"), 140 to tr("Fuerza", "Strength"), 141 to "Spinning", 143 to "HIIT", 145 to "CrossFit", 146 to tr("Entrenamiento funcional", "Functional training"), 147 to tr("Acondicionamiento", "Conditioning"), 148 to "Taekwondo", 149 to tr("Boxeo", "Boxing"), 151 to "Karate", 153 to tr("Danza del vientre", "Belly dance"), 155 to tr("Baile latino", "Latin dance"), 156 to "Ballet",
            157 to tr("Abdominales", "Ab workout"), 162 to tr("Baile urbano", "Street dance"), 163 to tr("Patinaje", "Skating"), 164 to tr("Artes marciales", "Martial arts"), 166 to "Tai chi", 167 to tr("Baile", "Dance"), 168 to tr("Hula-hula", "Hula hoop"), 177 to tr("Subir escaleras", "Stair climbing"), 180 to tr("Bolos", "Bowling"), 182 to tr("Balonmano", "Handball"), 183 to tr("Béisbol", "Baseball"), 184 to tr("Softbol", "Softball"), 186 to "Rugby", 187 to tr("Fútbol playa", "Beach football"),
            188 to tr("Voleibol playa", "Beach volleyball"), 190 to "Hockey", 191 to "Squash", 195 to tr("Surf", "Surfing"), 196 to tr("Pesca", "Fishing"), 200 to tr("Remo", "Rowing"), 203 to tr("Patinaje sobre hielo", "Ice skating"), 209 to tr("Skate", "Skateboarding"), 210 to tr("Escalada", "Climbing"), 224 to tr("Pádel", "Padel"))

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
