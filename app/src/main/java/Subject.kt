package io.github.aidem12.caratulas

import android.graphics.Bitmap
import android.util.Log
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.nio.FloatBuffer
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Finds who or what a photo is about. Google's part of the phone does it, on the phone itself: the photo goes nowhere. */
object Subject {
    /** Its shape, opaque where the subject is, or null when there isn't one. Throws with a reason a person can read. */
    suspend fun find(photo: Bitmap): Bitmap? = withContext(Dispatchers.Default) {
        val k = minOf(1f, 1024f / maxOf(photo.width, photo.height))
        val small = Bitmap.createScaledBitmap(photo, maxOf(1, (photo.width * k).toInt()), maxOf(1, (photo.height * k).toInt()), true).let { if (it.config == Bitmap.Config.ARGB_8888) it else it.copy(Bitmap.Config.ARGB_8888, false) }
        val finder = SubjectSegmentation.getClient(SubjectSegmenterOptions.Builder().enableForegroundConfidenceMask().build())
        try {
            val sure = suspendCancellableCoroutine<FloatBuffer?> { go -> finder.process(InputImage.fromBitmap(small, 0)).addOnSuccessListener { go.resume(it.foregroundConfidenceMask) }.addOnFailureListener { go.resumeWithException(it) } } ?: return@withContext null
            sure.rewind()
            val p = IntArray(small.width * small.height); var n = 0
            for (i in p.indices) { val v = ((sure.get() - .35f) / .3f).coerceIn(0f, 1f); if (v > .5f) n++; p[i] = (v * 255).toInt() shl 24 }
            if (n < p.size / 200) null else Bitmap.createBitmap(p, small.width, small.height, Bitmap.Config.ARGB_8888)
        } catch (e: Exception) {
            Log.w(Watch.TAG, "recortar", e)
            throw IllegalStateException(if ((e as? MlKitException)?.errorCode == MlKitException.UNAVAILABLE) tr("Google está descargando lo necesario para reconocer fotos. Prueba otra vez en un minuto.", "Google is downloading what's needed to recognize photos. Try again in a minute.") else tr("No se pudo reconocer la foto. Usa «Por luz» o «A mano».", "Could not recognize the photo. Use \"By brightness\" or \"By hand\"."))
        } finally { finder.close() }
    }
}
