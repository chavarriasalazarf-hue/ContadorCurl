# Contador Curl

Prototipo de un sistema de conteo automático de repeticiones del curl de bíceps con barra
mediante un reloj inteligente (IPN · ESIME Culhuacán).

## Estructura (Figura 3 / Tabla 4 del informe)

| Módulo | Qué contiene |
|---|---|
| `:core` | Kotlin puro, sin Android. `PacketCodec`, `PacketBatcher`, `LowPassFilter`, `CycleDetector`, `RestDetector`, `QualityMonitor`, `RepCounterEngine`, `CsvFormat`. Pruebas JUnit en `core/src/test`. |
| `:wear` | App del reloj (Wear OS 3+). `MainActivity` (Compose for Wear OS), `StreamingViewModel`, `ImuStreamer`, `PhoneLink`. |
| `:mobile` | App del teléfono (Android 8.0+). `MainActivity` con `SessionScreen`, `HistoryScreen` y detalle de serie; `SessionViewModel`, `HistoryStore`, `CsvRecorder`. |

## Abrir y ejecutar

1. En Android Studio: **File → Open** y elige esta carpeta. Espera el *Gradle Sync*.
   - Si pide JDK, usa el que trae Android Studio (*jbr-21*).
2. Pruebas de `:core`: abre la terminal de Android Studio y ejecuta `gradlew :core:test`
   (o clic derecho en `core/src/test` → *Run Tests*).
3. Instala **las dos apps desde la misma computadora**:
   - configuración `mobile` → tu teléfono;
   - configuración `wear` → el reloj (depuración por Wi-Fi).
   La Wearable Data Layer API exige el mismo nombre de paquete (`mx.ipn.esime.contadorcurl`)
   y la misma firma; la firma de depuración cambia entre computadoras.
4. Abre la app en el teléfono, luego en el reloj toca **Iniciar**. Cuando el teléfono
   muestre «Reloj conectado» con la frecuencia real, toca **Iniciar serie**.

## Formato de los paquetes (apartado 3.5.1)

Little-endian. Encabezado de 7 bytes: versión (1), número de secuencia (4, sin signo),
número de muestras (2). Cada muestra, 21 bytes: sensor (1 = giroscopio, 2 = acelerómetro),
marca de tiempo en ns (8), x, y, z (3 × float32). Ruta de MessageClient: `/imu`.
El reloj cierra un paquete cuando sus muestras abarcan 100 ms (≈ 11 muestras, ≈ 250 bytes).

## CSV de datos crudos (RF-04)

Uno por serie, en `Android/data/mx.ipn.esime.contadorcurl/files/series/` del teléfono, y se
comparte desde la app. Columnas: `secuencia,sensor,t_ns,x,y,z` (sensor = `giroscopio` o
`acelerometro`; rad/s y m/s²). Los flotantes se escriben con la representación más corta que
conserva el valor de 32 bits, para que la implementación en Python lea exactamente lo mismo.

## Decisiones que no especifica el informe

Están en `CounterParams` y `RepCounterEngine`; conviene confirmarlas con las series grabadas:

- **Eje del codo y muñeca (RNF-04).** ω_p es el eje *y* del giroscopio (perpendicular al
  antebrazo, en el plano de la pantalla), multiplicado por un signo que se decide con la
  gravedad: con el brazo abajo, la gravedad en el eje *x* del reloj es negativa en la muñeca
  izquierda y positiva en la derecha. Se actualiza solo en `WAIT_A` y cuando |g_x| ≥ 0.7 g.
  Supone el reloj en el dorso de la muñeca.
- **Duración plausible de la subida:** 0.25 s a 4.0 s.
- **Umbral de reposo:** desviación estándar de |a| < 0.20 m/s² en la ventana de 1 s
  (desviación poblacional, como `numpy.std`).
- **Rango físico de los sensores:** ±35 rad/s y ±160 m/s².
- **Δt máximo integrado en θ:** 0.1 s, para que un hueco de datos no infle el recorrido.

## Pendiente

- `tools/` en Python (implementación de referencia, ajuste de umbrales, evaluación V1–V3).
- Ajustar los parámetros con las series grabadas (apartado 3.6.3).
