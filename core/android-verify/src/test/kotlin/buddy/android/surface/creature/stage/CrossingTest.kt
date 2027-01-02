package buddy.android.surface.creature.stage

import buddy.android.surface.creature.brain.Rect
import kotlin.math.hypot
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

class CrossingTest {
    private val screen = Rect(0f, 0f, 1080f, 2400f)
    private val home = Spot(540f, 900f, 800f)
    private val edge = Spot(980f, 1560f, 168f)

    @Test
    fun `he leaves from exactly where he was and comes down exactly where he is going`() {
        for (frameMs in listOf(8f, 16f, 45f)) for ((from, to) in listOf(home to edge, edge to home)) {
            val c = Crossing(from, to, screen)
            assertEquals(from, c.spot)
            var last = c.spot
            var ms = 0f
            while (!c.done) {
                c.step(frameMs)
                ms += frameMs
                assertTrue(hypot(c.spot.x - last.x, c.spot.y - last.y) < 7f * frameMs, "jumped at $ms")
                assertTrue(c.spot.size in edge.size - 1f..home.size + 1f)
                last = c.spot
                assertTrue(ms < 2_000f, "still going")
            }
            assertEquals(to, c.spot)
            assertTrue(ms in 400f..1_500f, "took $ms ms at $frameMs")
        }
    }

    @Test
    fun `if his place moves while he is on his way, that is where he goes, without stopping off`() {
        val seat = Spot(1000f, 140f, 137f)
        for (changedAt in listOf(0f, 60f, 400f)) {
            val c = Crossing(edge, seat, screen)
            var ms = 0f
            while (!c.done && ms < 2_400f) {
                if (ms >= changedAt) c.to = home
                c.step(16f)
                ms += 16f
            }
            assertEquals(home, c.spot)
            assertTrue(ms < 1_700f, "took $ms ms, changed at $changedAt")
        }
    }
}
