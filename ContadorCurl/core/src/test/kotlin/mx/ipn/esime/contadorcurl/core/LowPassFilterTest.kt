package mx.ipn.esime.contadorcurl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class LowPassFilterTest {

    private val filter = LowPassFilter.butterworth2(3.0, 50.0)

    /** |H(e^jω)| de la Ecuación (1). */
    private fun gainDb(f: LowPassFilter, hz: Double, fs: Double = 50.0): Double {
        val w = 2 * PI * hz / fs
        fun re(c0: Double, c1: Double, c2: Double) = c0 + c1 * cos(w) + c2 * cos(2 * w)
        fun im(c1: Double, c2: Double) = -(c1 * sin(w) + c2 * sin(2 * w))
        val nr = re(f.b0, f.b1, f.b2); val ni = im(f.b1, f.b2)
        val dr = re(1.0, f.a1, f.a2); val di = im(f.a1, f.a2)
        return 20 * log10(sqrt(nr * nr + ni * ni) / sqrt(dr * dr + di * di))
    }

    @Test
    fun `coeficientes iguales a los de SciPy reportados en el informe`() {
        assertEquals(0.027860, filter.b0, 5e-7)
        assertEquals(0.055720, filter.b1, 5e-7)
        assertEquals(0.027860, filter.b2, 5e-7)
        assertEquals(-1.475480, filter.a1, 5e-6)
        assertEquals(0.586920, filter.a2, 1e-5)
    }

    @Test
    fun `arranca sin transitorio`() {
        repeat(200) { assertEquals(9.80665, filter.process(9.80665), 1e-12) }
    }

    @Test
    fun `conserva la banda del curl y atenua el temblor`() {
        assertTrue(gainDb(filter, 0.25) > -0.1)
        assertTrue(gainDb(filter, 0.67) > -0.1)
        assertTrue("8 Hz: ${gainDb(filter, 8.0)}", gainDb(filter, 8.0) < -18.0)
        assertTrue("12 Hz: ${gainDb(filter, 12.0)}", gainDb(filter, 12.0) < -23.0)
    }
}
