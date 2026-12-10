package mx.ipn.esime.contadorcurl.core

import kotlin.math.PI
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Filtro IIR de segundo orden (biquad), Ecuación (1) del informe:
 *
 *   y[n] = b0·x[n] + b1·x[n−1] + b2·x[n−2] − a1·y[n−1] − a2·y[n−2]
 *
 * El estado interno se inicializa con la primera muestra recibida, de modo que una entrada
 * constante no produce transitorio inicial (la ganancia en CD es 1).
 */
class LowPassFilter(
    val b0: Double,
    val b1: Double,
    val b2: Double,
    val a1: Double,
    val a2: Double,
) {
    private var x1 = 0.0
    private var x2 = 0.0
    private var y1 = 0.0
    private var y2 = 0.0
    private var initialized = false

    fun reset() {
        initialized = false
    }

    fun process(x: Double): Double {
        if (!initialized) {
            x1 = x; x2 = x; y1 = x; y2 = x
            initialized = true
        }
        val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        x2 = x1; x1 = x
        y2 = y1; y1 = y
        return y
    }

    companion object {
        /**
         * Butterworth pasa-bajas de 2.º orden por transformación bilineal, equivalente a
         * scipy.signal.butter(2, fc, fs=fs). Con fc = 3 Hz y fs = 50 Hz da
         * b0 = b2 = 0.027860, b1 = 0.055720, a1 = −1.475480, a2 = 0.586920 (apartado 3.5.3).
         */
        fun butterworth2(cutoffHz: Double, sampleRateHz: Double): LowPassFilter {
            require(cutoffHz > 0 && cutoffHz < sampleRateHz / 2) { "fc debe estar entre 0 y fs/2" }
            val k = tan(PI * cutoffHz / sampleRateHz)
            val k2 = k * k
            val sqrt2 = sqrt(2.0)
            val norm = 1.0 / (1.0 + sqrt2 * k + k2)
            val b0 = k2 * norm
            return LowPassFilter(
                b0 = b0,
                b1 = 2.0 * b0,
                b2 = b0,
                a1 = 2.0 * (k2 - 1.0) * norm,
                a2 = (1.0 - sqrt2 * k + k2) * norm,
            )
        }
    }
}
