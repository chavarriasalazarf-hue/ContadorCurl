package mx.ipn.esime.contadorcurl.core

/**
 * Parámetros del algoritmo de conteo (Tabla 9) y de la detección de reposo.
 * Son los mismos para todas las personas; los valores definitivos salen del ajuste del
 * apartado 3.6.3 y se copian aquí sin cambios.
 */
data class CounterParams(
    /** Frecuencia de corte del filtro, f_c (Hz). */
    val cutoffHz: Double = 3.0,
    /** Frecuencia de muestreo nominal para la que se diseña el filtro (Hz). */
    val nominalRateHz: Double = 50.0,
    /** Velocidad mínima de la subida, ω_min (rad/s). */
    val omegaMin: Double = 0.9,
    /** Velocidad que confirma la bajada, ω_conf (rad/s). */
    val omegaConf: Double = 0.35,
    /** Recorrido mínimo de la subida, θ_min (rad). */
    val thetaMin: Double = 1.0,
    /** Separación mínima entre repeticiones, t_sep (s). */
    val minSeparationS: Double = 0.8,
    /** Pausa máxima en la posición superior (s). */
    val maxTopPauseS: Double = 3.0,
    /** Duración plausible de la subida: mínimo (s). No está en la Tabla 9; ajustar con datos. */
    val minAscentS: Double = 0.25,
    /** Duración plausible de la subida: máximo (s). No está en la Tabla 9; ajustar con datos. */
    val maxAscentS: Double = 4.0,
    /** Reposo: magnitud máxima de la velocidad angular filtrada (rad/s). */
    val restGyroMax: Double = 0.35,
    /** Reposo: desviación estándar máxima de |a| en la ventana (m/s²). Ajustar con datos. */
    val restAccStdMax: Double = 0.20,
    /** Reposo: duración de la ventana para la desviación estándar de |a| (s). */
    val restWindowS: Double = 1.0,
    /** Reposo continuo que cierra la serie automáticamente (s). */
    val autoEndRestS: Double = 3.0,
)
