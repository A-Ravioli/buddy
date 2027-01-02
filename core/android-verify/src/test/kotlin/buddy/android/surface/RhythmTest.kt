package buddy.android.surface

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

class RhythmTest {
    private fun at(h: Int, m: Int = 0, from: Int = 23, to: Int = 7) = drowsiness(h * 60 + m, from, to)

    @Test
    fun `awake by day, heavier towards bed, and round again in the morning`() {
        assertEquals(0f, at(12))
        assertEquals(0f, at(21, 59))
        assertEquals(0.5f, at(22, 30))
        assertEquals(1f, at(23))
        assertEquals(1f, at(3))
        assertEquals(0.5f, at(7, 15))
        assertEquals(0f, at(7, 30))
        // Hours that don't wrap, and none at all.
        assertEquals(1f, at(14, from = 13, to = 15))
        assertEquals(0f, at(3, from = 13, to = 15))
        assertEquals(0f, at(3, from = 0, to = 0))
    }

    @Test
    fun `he notices being picked up, not being carried or nudged`() {
        val p = PickedUp()
        var t = 0L
        fun lie(ms: Long) { val end = t + ms; while (t < end) { t += 60; assertFalse(p.feel(t, 0.02f, 0.05f, 9.8f)) } }
        lie(6_000)
        assertTrue(p.feel(t + 60, 0.9f, 1.4f, 9.2f))
        // In the hand now.
        for (i in 1..100) assertFalse(p.feel(t + 60 + i * 60L, if (i % 2 == 0) 0.9f else 2f, 3f, 8f))
        t += 7_000
        lie(1_000)
        assertFalse(p.feel(t + 60, 2f, 2f, 8f), "only just put down")
    }
}
