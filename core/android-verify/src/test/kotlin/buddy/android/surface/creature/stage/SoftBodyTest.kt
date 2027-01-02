package buddy.android.surface.creature.stage

import buddy.android.surface.creature.brain.Rect
import buddy.android.surface.creature.rig.Expression
import buddy.android.surface.creature.rig.RigLayout
import buddy.android.surface.creature.rig.Shapes
import buddy.android.surface.creature.rig.pose
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

/** The give in him: reaches for a finger nearby, dents under one on him, and always comes back. */
class SoftBodyTest {
    private fun at(x: Float, y: Float) = Rect(x, y, x, y)
    private fun SoftBody.hold(finger: Rect?, ms: Int = 1_000) = repeat(ms / 16) { step(16f, finger, 0f, 0f, 100f) }

    @Test
    fun `reaches towards a finger near him and away from one on him`() {
        val near = SoftBody().apply { hold(at(150f, 0f)) }
        assertTrue(near.reach.x > 0.05f && abs(near.reach.y) < 1e-3f)
        val on = SoftBody().apply { hold(at(0f, 60f)) }
        assertTrue(on.dent.y > 0.05f && abs(on.reach.y) < 1e-3f, "a poke from below goes in from below")
        val far = SoftBody().apply { hold(at(900f, 0f)) }
        assertEquals(0f, far.reach.x, 1e-3f)
    }

    @Test
    fun `however he is poked, his eyes stay on him`() {
        for (a in 0 until 360 step 15) {
            val dx = kotlin.math.cos(Math.toRadians(a.toDouble())).toFloat()
            val dy = kotlin.math.sin(Math.toRadians(a.toDouble())).toFloat()
            // As hard as it gets, overshoot and all, and looking straight at the finger.
            val p = Expression.RESTING.pose.let { it.copy(body = it.body.copy(dentX = dx * 0.22f, dentY = dy * 0.22f), gazeX = dx, gazeY = dy) }
            val l = RigLayout.of(p)
            for (eye in listOf(l.leftEye, l.rightEye)) {
                var nearest = Float.MAX_VALUE
                for (i in 0 until Shapes.N) l.body.outline(i) { x, y -> nearest = minOf(nearest, kotlin.math.hypot(x - eye.cx, y - eye.cy)) }
                assertTrue(nearest > minOf(eye.w, eye.h) / 2f, "poked at $a degrees")
            }
        }
    }

    @Test
    fun `comes back to rest and stays there`() {
        val s = SoftBody().apply { hold(at(140f, 20f)) }
        assertTrue(s.moving)
        s.hold(null, 3_000)
        assertFalse(s.moving)
        assertEquals(0f, s.reach.x)
    }

    @Test
    fun `the outline bulges that way and only that way, and is still one line`() {
        val p = Expression.RESTING.pose
        val rest = RigLayout.of(p).body.box
        val pulled = RigLayout.of(p.copy(body = p.body.copy(pullX = 0.17f))).body
        assertTrue(pulled.box.right > rest.right + 2f)
        assertEquals(rest.top, pulled.box.top, 0.2f)
        val dented = RigLayout.of(p.copy(body = p.body.copy(dentX = 0.24f))).body.box
        assertTrue(dented.right < rest.right - 3f, "in, where the finger is")
        assertTrue(dented.left < rest.left - 0.5f, "and a little out, where it isn't")
        for (phase in 0..40) {
            val b = RigLayout.of(p.copy(body = p.body.copy(wobble = 0.06f, phase = phase / 3f, pullY = -0.2f))).body
            var px = 0f; var py = 0f
            b.outline(0) { x, y -> px = x; py = y }
            for (i in 1..Shapes.N) b.outline(i) { x, y ->
                assertTrue(abs(x - px) < 2.5f && abs(y - py) < 2.5f, "a tear at $i")
                px = x; py = y
            }
        }
    }
}
