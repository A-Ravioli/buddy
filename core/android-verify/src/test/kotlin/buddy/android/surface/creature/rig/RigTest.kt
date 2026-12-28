package buddy.android.surface.creature.rig

import buddy.android.surface.creature.Mood
import java.io.File
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

/**
 * The rig is what every drawing of buddy reads, so its promises are pinned here: lerp is
 * exact at the ends and continuous between, every expression fits the 40 x 40 face, the
 * animator lands, and the references read the way the owner drew them.
 */
class RigTest {

    /** Every number a pose carries, shape weights included, in a fixed order. */
    private fun Pose.numbers(): List<Float> = buildList {
        addAll(listOf(body.radius, body.squashX, body.squashY, body.lean, body.spin))
        BodyShape.entries.forEach { add(body.shapes.weight(it)) }
        for (e in listOf(leftEye, rightEye)) {
            addAll(listOf(e.w, e.h, e.dx, e.dy, e.tilt, e.lid))
            EyeShape.entries.forEach { add(e.shapes.weight(it)) }
        }
        Accent.entries.forEach { add(if (accent == it) accentAmount else 0f) }
        addAll(listOf(gazeX, gazeY))
    }

    /** Where the drawn parts land, so continuity covers the painted geometry too. */
    private fun Pose.placed(): List<Float> = RigLayout.of(this).boxes().flatMap { listOf(it.left, it.top, it.right, it.bottom) }

    private val pairs = Expression.entries.flatMap { a -> Expression.entries.filter { it != a }.map { a to it } }

    @Test
    fun `lerp is exact at both ends`() {
        for ((a, b) in pairs) {
            assertEquals(a.pose, lerp(a.pose, b.pose, 0f), "$a -> $b at 0")
            assertEquals(b.pose, lerp(a.pose, b.pose, 1f), "$a -> $b at 1")
        }
    }

    @Test
    fun `lerp never jumps between any two expressions`() {
        // The largest single field gap is a tilt of 48 degrees; a 1% step moves it ~0.5.
        val epsilon = 0.6f
        for ((a, b) in pairs) {
            var prev = a.pose.numbers()
            for (i in 1..100) {
                val p = lerp(a.pose, b.pose, i / 100f)
                val now = p.numbers()
                assertEquals(prev.size, now.size)
                for (k in now.indices) {
                    assertTrue(abs(now[k] - prev[k]) <= epsilon, "$a -> $b field $k jumped ${prev[k]} -> ${now[k]} at t=${i / 100f}")
                }
                val w = p.leftEye.shapes.weights.values.sum() + p.rightEye.shapes.weights.values.sum() + p.body.shapes.weights.values.sum()
                assertEquals(3f, w, 1e-4f, "$a -> $b shape weights stay normalised")
                prev = now
            }
        }
    }

    @Test
    fun `retargeting mid-change does not pop`() {
        val anim = PoseAnimator(Expression.RESTING.pose)
        anim.animateTo(Expression.WINK.pose, react = true)
        repeat(6) { anim.step(16f) }
        val before = anim.current.numbers()
        anim.animateTo(Expression.GIGGLE.pose, react = true)
        val after = anim.step(1f).numbers()
        for (k in before.indices) assertTrue(abs(after[k] - before[k]) < 0.6f, "field $k popped on retarget")
    }

    @Test
    fun `every expression fits inside the face`() {
        for (e in Expression.entries) {
            val layout = RigLayout.of(e.pose)
            for (box in layout.boxes()) assertTrue(box.inside(RigLayout.FACE, 0.01f), "$e: $box leaves the 40x40 face")
            assertTrue(RigLayout.fits(e.pose.blinked(1f)), "$e blinked")
            for (i in 0..20) assertTrue(RigLayout.fits(e.pose.breathing(i / 20f)), "$e breathing at ${i / 20f}")
        }
    }

    @Test
    fun `the drawn geometry is continuous too`() {
        for ((a, b) in pairs) {
            var prev = a.pose.placed()
            for (i in 1..100) {
                val now = lerp(a.pose, b.pose, i / 100f).placed()
                if (now.size != prev.size) { prev = now; continue } // a part faded in or out
                for (k in now.indices) assertTrue(abs(now[k] - prev[k]) <= 0.6f, "$a -> $b placed $k jumped")
                prev = now
            }
        }
    }

    @Test
    fun `the animator converges on its target`() {
        for (react in listOf(true, false)) {
            val anim = PoseAnimator(Expression.RESTING.pose)
            anim.animateTo(Expression.STARTLED.pose, react = react)
            assertFalse(anim.settled)
            var t = 0f
            while (!anim.settled) { anim.step(16f); t += 16f; assertTrue(t < 2000f, "never settled") }
            assertEquals(Expression.STARTLED.pose, anim.current)
            val limit = if (react) PoseAnimator.REACT_MS else PoseAnimator.SETTLE_MS
            assertTrue(t <= limit + 16f, "took ${t}ms")
        }
    }

    @Test
    fun `the animator eases monotonically toward the target`() {
        val anim = PoseAnimator(Expression.RESTING.pose)
        anim.animateTo(Expression.ASLEEP.pose)
        var last = anim.current.leftEye.lid
        while (!anim.settled) {
            val lid = anim.step(10f).leftEye.lid
            assertTrue(lid >= last - 1e-6f)
            last = lid
        }
        assertEquals(1f, last)
    }

    @Test
    fun `moods map to their state expressions and reactions are flagged`() {
        for (m in Mood.entries) {
            val e = m.expression()
            assertEquals(m.name, e.name)
            assertFalse(e.isReaction)
            assertEquals(0L, e.reactionMs)
        }
        val reactions = Expression.entries.filter { it.isReaction }
        assertEquals(8, reactions.size)
        for (r in reactions) assertTrue(r.reactionMs in 1..2000, "$r holds at most 2s")
    }

    @Test
    fun `the references read as drawn`() {
        val rest = Expression.RESTING.pose
        assertEquals(BodyShape.SUN, rest.body.shape)
        assertEquals(EyeShape.OVAL, rest.leftEye.shape)
        assertTrue(rest.leftEye.h > rest.leftEye.w * 1.5f, "tall ovals")

        val working = Expression.WORKING.pose
        assertTrue(working.leftEye.h < rest.leftEye.h * 0.7f && working.gazeY > 0f, "eyes down on the job")

        assertEquals(Accent.EXCLAIM, Expression.NEEDS_YOU.pose.accent)
        assertTrue(Expression.NEEDS_YOU.pose.leftEye.w > rest.leftEye.w, "wide eyes")

        for (e in listOf(Expression.DONE, Expression.PROUD, Expression.GIGGLE)) assertEquals(EyeShape.SMILE, e.pose.leftEye.shape, "$e")
        assertEquals(EyeShape.SLEEP, Expression.ASLEEP.pose.leftEye.shape)
        assertEquals(Accent.ZZZ, Expression.ASLEEP.pose.accent)
        assertEquals(Accent.QUESTION, Expression.UNSURE.pose.accent)
        val wink = Expression.WINK.pose
        assertEquals(setOf(EyeShape.SMILE, EyeShape.OVAL), setOf(wink.leftEye.shape, wink.rightEye.shape))
    }

    @Test
    fun `resting is level and centred`() {
        val l = RigLayout.of(Expression.RESTING.pose)
        assertEquals(20f, l.body.cx)
        assertEquals(20f, l.body.cy)
        assertEquals(20f, (l.leftEye.cx + l.rightEye.cx) / 2f, 1e-3f)
        assertEquals(l.leftEye.cy, l.rightEye.cy, 1e-3f)
        assertEquals(20f + RigLayout.EYE_DROP, l.leftEye.cy, 1e-3f)
        assertEquals(Expression.RESTING.pose.leftEye.w, l.leftEye.w, 1e-3f)
    }

    @Test
    fun `a look turns the face - both eyes travel and the far one narrows`() {
        val ahead = RigLayout.of(Expression.RESTING.pose)
        val left = RigLayout.of(Expression.RESTING.pose.copy(gazeX = -1f))
        assertTrue(left.leftEye.cx < ahead.leftEye.cx - 3f && left.rightEye.cx < ahead.rightEye.cx - 3f)
        assertTrue(left.leftEye.w < left.rightEye.w, "the eye going round the edge is the narrow one")
        assertTrue(left.leftEye.rotation < 0f, "and the head rolls into it")
        for (x in listOf(-1f, 0f, 1f)) for (y in listOf(-1f, 0f, 1f)) for (e in Expression.entries) {
            val l = RigLayout.of(e.pose.copy(gazeX = x, gazeY = y))
            // Never off the body: inside the sun's valleys, corners and all.
            val r = l.body.rx * 0.98f
            for (eye in listOf(l.leftEye, l.rightEye)) {
                assertTrue(kotlin.math.hypot(eye.cx - l.body.cx, eye.cy - l.body.cy) + minOf(eye.w, eye.h) / 2f < r, "$e looking $x, $y")
            }
        }
    }

    @Test
    fun `every silhouette is closed, fills its circle and stays in the face`() {
        for (shape in BodyShape.entries) {
            val r = Shapes.radii(shape)
            assertEquals(1f, r.max(), 1e-4f, "$shape")
            assertTrue(r.min() > 0.45f, "$shape pinches to ${r.min()}")
            for (i in r.indices) assertTrue(abs(r[i] - r[(i + 1) % r.size]) < 0.06f, "$shape has a step at $i")
            assertTrue(RigLayout.fits(Expression.RESTING.pose.shaped(shape)), "$shape leaves the face")
        }
    }

    @Test
    fun `turning by a shape's own turn leaves it looking the same`() {
        for (shape in BodyShape.entries) {
            fun outline(spin: Float) = RigLayout.of(Expression.RESTING.pose.shaped(shape).let { it.copy(body = it.body.copy(spin = spin)) }).body.box
            val a = outline(0f)
            val b = outline(shape.turn)
            assertEquals(a.left, b.left, 0.05f, "$shape")
            assertEquals(a.top, b.top, 0.05f, "$shape")
            assertEquals(Dither.step(0f), Dither.step(shape.turn), "$shape's light")
        }
    }

    @Test
    fun `the skin is solid in the middle, lit at the rim and only ever its own colours`() {
        for (cells in listOf(24, 40, 60, 88)) {
            val px = Dither.pixels(Skin.ORANGE, cells)
            assertEquals(cells * cells, px.size)
            assertTrue(px.all { it in Skin.ORANGE.ramp })
            assertEquals(Skin.ORANGE.ramp.first(), px[cells / 2 * cells + cells / 2])
            assertTrue(Skin.ORANGE.ramp.last() in px.toList(), "no highlight at $cells cells")
        }
        val black = 0xFF111111.toInt()
        assertTrue(Dither.arriving(Skin.ORANGE, 60, 0f, black).all { it == black })
        // By the end it covers the body. (The image's corners are outside it and never drawn.)
        val nearly = Dither.arriving(Skin.ORANGE, 60, 0.999f, black)
        for (i in nearly.indices) {
            val inBody = kotlin.math.hypot(i % 60 - 29.5f, i / 60 - 29.5f) < 60 * RigLayout.BODY_RADIUS / RigLayout.UNITS
            if (inBody) assertTrue(nearly[i] != black, "a hole at ${i % 60}, ${i / 60}")
        }
    }

    @Test
    fun `he turns while he works and always comes to rest square`() {
        for (worked in listOf(40, 333, 1_000, 2_750, 7_001)) {
            val s = Spinner()
            var last = 0f
            var t = 0
            while (t < worked) { s.step(16f, on = true); t += 16 }
            assertTrue(s.turning)
            last = s.angle
            var settling = 0
            while (s.turning) {
                val now = s.step(16f, on = false)
                assertTrue(!s.turning || now >= last, "went backwards")
                assertTrue(now - last < 5f, "jumped")
                last = if (s.turning) now else last
                settling += 16
                assertTrue(settling < 5_000, "still turning after ${settling}ms")
            }
            assertEquals(0f, s.angle)
            assertEquals(0f, last.mod(180f).let { minOf(it, 180f - it) }, 1.5f, "stopped at $last, not a half turn")
        }
    }

    @Test
    fun `blink and breath helpers`() {
        val p = Expression.RESTING.pose
        assertEquals(0.7f, p.blinked(0.7f).leftEye.lid)
        assertEquals(1f, Expression.ASLEEP.pose.blinked(0.2f).leftEye.lid, "a blink never opens a shut eye")
        assertEquals(p.body.squashY, p.breathing(0f).body.squashY, 1e-6f)
        assertTrue(p.breathing(0.25f).body.squashY > p.body.squashY)
        assertTrue(p.breathing(0.75f).body.squashY < p.body.squashY)
    }

    @Test
    fun `the rig package stays free of Android and Compose`() {
        val dir = generateSequence(File("").absoluteFile) { it.parentFile }
            .map { File(it, "core/android/src/main/kotlin/buddy/android/surface/creature/rig") }
            .first { it.isDirectory }
        val files = dir.listFiles { f -> f.extension == "kt" }!!
        assertTrue(files.isNotEmpty())
        for (f in files) {
            for (line in f.readLines()) {
                assertFalse(line.trim().startsWith("import android") || line.trim().startsWith("import androidx"), "${f.name}: $line")
            }
        }
    }
}
