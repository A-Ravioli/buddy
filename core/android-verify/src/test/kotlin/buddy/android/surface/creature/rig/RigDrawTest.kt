package buddy.android.surface.creature.rig

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Records what [RigDraw] asks a painter for, so the shared geometry can be checked on the JVM. */
private class Recorder : RigCanvas {
    var depth = 0
    var maxDepth = 0
    var pending = 0
    val inks = mutableListOf<Pair<Ink, Float>>()
    val xs = mutableListOf<Float>()
    val ys = mutableListOf<Float>()
    var bodies = 0
    var inksBeforeBody = 0
    /** One cell to the unit, so the body path is in face units like everything else. */
    override val cells = Dither.SPAN.toInt()
    private var dx = 0f
    private var dy = 0f
    override fun translate(x: Float, y: Float) { dx += x; dy += y }

    private fun pt(x: Float, y: Float) { xs += x + dx; ys += y + dy }
    override fun save() { depth++; maxDepth = maxOf(maxDepth, depth) }
    override fun restore() { depth--; if (depth == 0) { dx = 0f; dy = 0f } }
    override fun rotate(degrees: Float, px: Float, py: Float) {}
    override fun scale(sx: Float, sy: Float, px: Float, py: Float) {}
    override fun fillEllipse(cx: Float, cy: Float, rx: Float, ry: Float, ink: Ink, alpha: Float) { pt(cx, cy); inks += ink to alpha }
    override fun moveTo(x: Float, y: Float) { pending++; pt(x, y) }
    override fun lineTo(x: Float, y: Float) { pending++; pt(x, y) }
    override fun quadTo(x1: Float, y1: Float, x2: Float, y2: Float) { pending++; pt(x2, y2) }
    override fun cubicTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) { pending++; pt(x3, y3) }
    override fun close() {}
    override fun fillPath(ink: Ink, alpha: Float) { pending = 0; inks += ink to alpha }
    override fun strokePath(width: Float, ink: Ink, alpha: Float) { pending = 0; inks += ink to alpha }
    override fun fillBody(step: Int) { pending = 0; bodies++; inksBeforeBody = inks.size }
}

class RigDrawTest {
    @Test
    fun everyExpressionDrawsInsideTheFace() {
        for (e in Expression.entries) {
            val r = Recorder()
            RigDraw.draw(r, e.pose)
            assertEquals(0, r.depth, "$e: save/restore balanced")
            assertEquals(0, r.pending, "$e: no path left undrawn")
            assertEquals(1, r.bodies, "$e: one body")
            assertEquals(0, r.inksBeforeBody, "$e: body first")
            assertTrue(r.inks.count { it.first == Ink.FEATURE } >= 2, "$e: at least two eyes")
            assertTrue(r.inks.all { it.second in 0f..1f }, "$e: alpha in range")
            assertTrue(r.xs.all { it in -0.5f..40.5f } && r.ys.all { it in -0.5f..40.5f }, "$e: inside the face")
        }
    }

    @Test
    fun atRestHeIsABodyAndTwoEyesAndNothingElse() {
        val r = Recorder().also { RigDraw.draw(it, Expression.RESTING.pose) }
        assertEquals(listOf(Ink.FEATURE, Ink.FEATURE), r.inks.map { it.first })
        fun marks(e: Expression) = Recorder().also { RigDraw.draw(it, e.pose) }.inks.count { it.first == Ink.MARK }
        assertEquals(4, marks(Expression.DONE)) // the sparkles
        assertEquals(2, marks(Expression.NEEDS_YOU)) // a stroke and a dot
        assertEquals(2, marks(Expression.ASLEEP)) // two zs
        assertEquals(0, marks(Expression.WORKING))
    }

    @Test
    fun withoutBodyOnlyTheFaceIsDrawn() {
        val r = Recorder()
        RigDraw.draw(r, Expression.RESTING.pose, body = false)
        assertEquals(0, r.bodies)
        assertEquals(2, r.inks.size)
    }

    @Test
    fun midTransitionCrossFadesWithoutLeaks() {
        for (a in Expression.entries) for (b in Expression.entries) {
            val r = Recorder()
            RigDraw.draw(r, lerp(a.pose, b.pose, 0.5f))
            assertEquals(0, r.depth)
            assertEquals(0, r.pending)
            assertTrue(r.inks.all { it.second in 0f..1f }, "$a -> $b")
        }
    }
}
