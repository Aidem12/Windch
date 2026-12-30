package io.github.aidem12.caratulas

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class LanguageTest {
    @After fun back() { Language.english = false }

    /** The names of the app's own faces go with the language, there and back; the ones the person gave don't. */
    @Test fun names() {
        val spanish = starters(); val mine = spanish[0].copy(name = "Mía"); val other = spanish[1].copy(id = "copia")
        Language.english = true
        val english = (listOf(mine, other) + spanish.drop(2)).renamed(spanish)
        assertEquals("Mía", english[0].name); assertEquals(spanish[1].name, english[1].name)
        assertEquals(starters().drop(2), english.drop(2))
        for (f in english.drop(2)) assertEquals(null, f.original())
        Language.english = false
        assertEquals(listOf(mine, other) + spanish.drop(2), english.renamed(starters().map { s -> s.copy(name = english.firstOrNull { it.id == s.id && s.id != mine.id }?.name ?: s.name) }))
    }

    /** What is made only once changes its language too. */
    @Test fun labels() {
        assertEquals("Batería", Part.Battery.label); assertEquals("La batería", Part.Battery.article); assertEquals("Anillo", Look.Ring.label); assertEquals("LUNES", Painter.DAYS[0])
        Language.english = true
        assertEquals("Battery", Part.Battery.label); assertEquals("The battery", Part.Battery.article); assertEquals("Ring", Look.Ring.label); assertEquals("MONDAY", Painter.DAYS[0])
        assertNotEquals("", Font.Round.label); assertEquals("Heart rate", Part.Pulse.label)
    }
}
