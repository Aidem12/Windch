package io.github.aidem12.caratulas

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The app is in Spanish, and in English for whoever asks for it. Everything written on screen follows at once. */
object Language {
    var english by mutableStateOf(false)
        internal set

    private fun prefs(c: Context) = c.getSharedPreferences("idioma", Context.MODE_PRIVATE)

    fun open(c: Context) { english = prefs(c).getBoolean("english", false) }

    fun switch(c: Context) {
        val before = starters()
        english = !english
        prefs(c).edit().putBoolean("english", english).apply()
        Studio.translated(before)
    }
}

/** A text in the language of the app. */
fun tr(es: String, en: String) = if (Language.english) en else es

/** A text in both, for what is made only once. */
class Two(private val es: String, private val en: String = es) { val now get() = tr(es, en) }

/** The app's own faces, whose names were `before`, with their names in the language of now. The ones the person named stay. */
fun List<Face>.renamed(before: List<Face>): List<Face> {
    val now = starters()
    return map { f -> if (before.any { it.id == f.id && it.name == f.name }) f.copy(name = now.first { it.id == f.id }.name) else f }
}
