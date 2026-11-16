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
    var textured = 0

    private fun pt(x: Float, y: Float) { xs += x; ys += y }
    override fun save() { depth++; maxDepth = maxOf(maxDepth, depth) }
    override fun restore() { depth-- }
    override fun rotate(degrees: Float, px: Float, py: Float) {}
    override fun scale(sx: Float, sy: Float, px: Float, py: Float) {}
    override fun fillEllipse(cx: Float, cy: Float, rx: Float, ry: Float, ink: Ink, alpha: Float) { pt(cx, cy); inks += ink to alpha }
    override fun strokeEllipse(cx: Float, cy: Float, rx: Float, ry: Float, width: Float, ink: Ink, alpha: Float) { pt(cx, cy); inks += ink to alpha }
    override fun fillRoundRect(left: Float, top: Float, right: Float, bottom: Float, radius: Float, ink: Ink, alpha: Float) {
        pt(left, top); pt(right, bottom); inks += ink to alpha
    }
    override fun moveTo(x: Float, y: Float) { pending++; pt(x, y) }
    override fun lineTo(x: Float, y: Float) { pending++; pt(x, y) }
    override fun quadTo(x1: Float, y1: Float, x2: Float, y2: Float) { pending++; pt(x2, y2) }
    override fun cubicTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) { pending++; pt(x3, y3) }
    override fun close() {}
    override fun fillPath(ink: Ink, alpha: Float) { pending = 0; inks += ink to alpha }
    override fun strokePath(width: Float, ink: Ink, alpha: Float) { pending = 0; inks += ink to alpha }
    override fun bodyTexture(body: BodyPlace) { textured++ }
}

class RigDrawTest {
    @Test
    fun everyExpressionDrawsInsideTheFace() {
        for (e in Expression.entries) {
            val r = Recorder()
            RigDraw.draw(r, e.pose)
            assertEquals(0, r.depth, "$e: save/restore balanced")
            assertEquals(0, r.pending, "$e: no path left undrawn")
            assertEquals(1, r.textured, "$e: body texture hook once")
            assertTrue(r.inks.first().first == Ink.BODY, "$e: body first")
            assertTrue(r.inks.count { it.first == Ink.FEATURE } >= 2, "$e: at least two eyes")
            assertTrue(r.inks.all { it.second in 0f..1f }, "$e: alpha in range")
            assertTrue(r.xs.all { it in -0.5f..40.5f } && r.ys.all { it in -0.5f..40.5f }, "$e: inside the face")
        }
    }

    @Test
    fun accentsAndMouthsAppearOnlyWhenPosed() {
        fun bodyInks(e: Expression) = Recorder().also { RigDraw.draw(it, e.pose) }.inks.count { it.first == Ink.BODY }
        assertEquals(1, bodyInks(Expression.RESTING))
        assertEquals(1 + 1 + 3, bodyInks(Expression.DONE)) // body, halo, three sparkles
        assertTrue(bodyInks(Expression.ASLEEP) > 1)
        val deadpan = Recorder().also { RigDraw.draw(it, Expression.DEADPAN.pose) }
        assertEquals(3, deadpan.inks.count { it.first == Ink.FEATURE }) // two dots and a dash
    }

    @Test
    fun withoutBodyOnlyTheFaceIsDrawn() {
        val r = Recorder()
        RigDraw.draw(r, Expression.RESTING.pose, body = false)
        assertEquals(0, r.textured)
        assertTrue(r.inks.none { it.first == Ink.BODY })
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
