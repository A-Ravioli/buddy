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
        addAll(listOf(body.radius, body.squashX, body.squashY, body.lean))
        for (e in listOf(leftEye, rightEye)) {
            addAll(listOf(e.w, e.h, e.dx, e.dy, e.tilt, e.lid))
            EyeShape.entries.forEach { add(e.shapes.weight(it)) }
        }
        for (b in listOf(leftBrow, rightBrow)) addAll(listOf(b.visible, b.dy, b.tilt, b.length, b.curve))
        addAll(listOf(mouth.width, mouth.curve, mouth.open))
        MouthShape.entries.forEach { add(mouth.shapes.weight(it)) }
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
                val w = p.leftEye.shapes.weights.values.sum() + p.rightEye.shapes.weights.values.sum() + p.mouth.shapes.weights.values.sum()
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
        val wink = Expression.WINK.pose
        assertEquals(setOf(EyeShape.HALF_MOON, EyeShape.OVAL), setOf(wink.leftEye.shape, wink.rightEye.shape))

        val deadpan = Expression.DEADPAN.pose
        assertEquals(EyeShape.DOT, deadpan.leftEye.shape)
        assertEquals(EyeShape.DOT, deadpan.rightEye.shape)
        assertEquals(MouthShape.DASH, deadpan.mouth.shape)

        val skeptical = Expression.SKEPTICAL.pose
        assertEquals(EyeShape.OVAL, skeptical.leftEye.shape)
        assertEquals(skeptical.leftEye.w, skeptical.leftEye.h, "round pupils")
        assertEquals(1f, skeptical.leftBrow.visible)
        assertEquals(1f, skeptical.rightBrow.visible)
        assertTrue(abs(skeptical.leftBrow.tilt) <= 5f && abs(skeptical.rightBrow.tilt) <= 5f, "flat brows")
        assertEquals(MouthShape.FROWN, skeptical.mouth.shape)

        for (e in listOf(Expression.PROUD, Expression.DONE)) {
            val p = e.pose
            assertEquals(EyeShape.OVAL, p.leftEye.shape)
            assertTrue(p.leftEye.h > p.leftEye.w, "$e eyes are tall")
            assertEquals(Accent.HALO_SPARKLE, p.accent)
            assertEquals(1f, p.accentAmount)
        }
        assertEquals(Accent.ZZZ, Expression.ASLEEP.pose.accent)
        assertEquals(Accent.QUESTION, Expression.UNSURE.pose.accent)
    }

    @Test
    fun `resting sits where the old face did`() {
        val l = RigLayout.of(Expression.RESTING.pose)
        assertEquals(19f, l.body.rx)
        assertEquals(20f, l.body.cx)
        assertEquals(20f, l.body.cy)
        assertEquals(14.5f, l.leftEye.cx)
        assertEquals(25.5f, l.rightEye.cx)
        assertEquals(19f, l.leftEye.cy)
        assertEquals(5f, l.leftEye.w)
        assertEquals(12f, l.leftEye.h)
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
