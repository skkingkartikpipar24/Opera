package ai.jarvis.app.voice.interruption

import kotlin.math.sqrt

/**
 * VoiceActivityDetector: Evaluates short-term energy and zero-crossing rate
 * to distinguish human vocal tract sound from ambient room noise.
 */
class VoiceActivityDetector(
    private val rmsThreshold: Float = 1400f,
    private val zcrMinRatio: Float = 0.02f,
    private val zcrMaxRatio: Float = 0.45f
) {

    data class VadResult(
        val isSpeech: Boolean,
        val rms: Float,
        val zcr: Float
    )

    fun processFrame(samples: ShortArray): VadResult {
        if (samples.isEmpty()) return VadResult(false, 0f, 0f)

        val n = samples.size
        var sumSquares = 0.0
        var zeroCrossings = 0

        for (i in 0 until n) {
            val s = samples[i].toDouble()
            sumSquares += s * s
            if (i > 0 && ((samples[i] >= 0 && samples[i - 1] < 0) || (samples[i] < 0 && samples[i - 1] >= 0))) {
                zeroCrossings++
            }
        }

        val rms = sqrt(sumSquares / n).toFloat()
        val zcr = zeroCrossings.toFloat() / n

        // Human vocal tract energy is characterized by speech RMS above background
        // and ZCR within human phonetic bounds (not high frequency static hiss).
        val isSpeech = (rms >= rmsThreshold) && (zcr in zcrMinRatio..zcrMaxRatio)

        return VadResult(
            isSpeech = isSpeech,
            rms = rms,
            zcr = zcr
        )
    }
}
