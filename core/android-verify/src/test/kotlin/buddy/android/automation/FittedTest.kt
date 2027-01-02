package buddy.android.automation

import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

class FittedTest {
    @Test
    fun `what he sees fills the screen above the controls, on the phones this is for`() {
        // Pixel 7 and Pixel 10 Pro XL: size, clock, navigation bar, and 148dp of controls.
        for ((w, h, density) in listOf(Triple(1080, 2400, 2.625f), Triple(1344, 2992, 3.5f))) {
            val top = (38 * density).toInt()
            val bottom = (24 * density).toInt()
            val foot = (148 * density).toInt()
            val got = fitted(w, h, top, bottom, foot)
            val shown = got * w / WIDTH.toFloat()
            assertTrue(abs(shown - (h - top - bottom - foot)) < 4f, "$w x $h: $shown")
            assertEquals(0, got % 2)
        }
    }

    @Test
    fun `it stays a shape apps can live with, whatever it is told`() {
        assertEquals(1000, fitted(2000, 1200, 50, 50, 400))
        assertEquals(1600, fitted(400, 4000, 0, 0, 0))
        assertEquals(1000, fitted(0, 0, 0, 0, 400))
    }
}
