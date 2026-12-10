package mx.ipn.esime.contadorcurl.core

import kotlin.math.max

/** Repetición aceptada, con los datos que reporta la Tabla 7. */
data class Repetition(
    /** Número de la repetición dentro de la serie (1, 2, 3…). */
    val number: Int,
    /** Instante en que la subida superó ω_min (ns, reloj del dispositivo). */
    val ascentStartNs: Long,
    /** Instante en que ω_p cambió de signo: la barra llegó arriba (ns). */
    val topNs: Long,
    /** Instante en que se confirmó la bajada y se contó (ns). */
    val countedAtNs: Long,
    /** Velocidad angular pico de la subida (rad/s). */
    val peakOmega: Double,
    /** Recorrido angular de la subida (rad). */
    val theta: Double,
) {
    val ascentDurationS: Double get() = (topNs - ascentStartNs) / 1e9
}

/**
 * Máquina de cuatro estados de la Figura 7 y la Tabla 8, aplicada muestra por muestra
 * sobre ω_p, la velocidad angular filtrada y proyectada en el eje del codo
 * (positiva al subir, negativa al bajar). Sigue el pseudocódigo de la Figura 8.
 */
class CycleDetector(private val params: CounterParams) {

    enum class State { WAIT_A, IN_A, WAIT_B, IN_B }

    companion object {
        /** Δt máximo que se integra; evita que un hueco de datos infle el recorrido θ. */
        const val MAX_DT_S = 0.1
    }

    var state: State = State.WAIT_A
        private set
    var count: Int = 0
        private set

    private var tIni = 0L
    private var tTop = 0L
    private var theta = 0.0
    private var peak = 0.0
    private var lastIni: Long? = null
    private var prevT: Long? = null

    fun reset() {
        state = State.WAIT_A
        count = 0
        tIni = 0L
        tTop = 0L
        theta = 0.0
        peak = 0.0
        lastIni = null
        prevT = null
    }

    /** Procesa una muestra; devuelve la repetición si en esta muestra se contó una. */
    fun process(tNs: Long, omegaP: Double): Repetition? {
        val dt = prevT?.let { ((tNs - it) / 1e9).coerceIn(0.0, MAX_DT_S) } ?: 0.0
        prevT = tNs

        when (state) {
            State.WAIT_A -> {
                if (omegaP >= params.omegaMin) {          // inicia la subida
                    tIni = tNs
                    theta = 0.0
                    peak = 0.0
                    state = State.IN_A
                }
            }

            State.IN_A -> {
                theta += omegaP * dt
                peak = max(peak, omegaP)
                if (omegaP < 0) {                          // la barra llegó arriba
                    tTop = tNs
                    state = State.WAIT_B
                }
            }

            State.WAIT_B -> {
                if ((tNs - tTop) / 1e9 > params.maxTopPauseS) {
                    state = State.WAIT_A                   // pausa larga: no se cuenta
                } else if (-omegaP >= params.omegaConf) {  // inicia la bajada
                    val duration = (tTop - tIni) / 1e9
                    val separated = lastIni?.let { (tIni - it) / 1e9 >= params.minSeparationS } ?: true
                    val plausible = duration >= params.minAscentS && duration <= params.maxAscentS
                    if (theta >= params.thetaMin && plausible && separated) {
                        count++
                        lastIni = tIni
                        state = State.IN_B
                        return Repetition(count, tIni, tTop, tNs, peak, theta)
                    }
                    state = State.WAIT_A                   // reevaluar como subida nueva
                }
            }

            State.IN_B -> {
                if (omegaP >= 0) state = State.WAIT_A      // la barra llegó abajo
            }
        }
        return null
    }
}
