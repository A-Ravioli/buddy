package buddy.android.surface.creature.stage

import buddy.android.surface.creature.Mood
import buddy.android.surface.creature.brain.Behaviour
import buddy.android.surface.creature.brain.CreatureBrain
import buddy.android.surface.creature.brain.CreatureFrame
import buddy.android.surface.creature.brain.Rect
import buddy.android.surface.creature.brain.World
import buddy.android.surface.creature.rig.Expression
import buddy.android.surface.creature.rig.pose
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

/**
 * The stage's rect registry: what the screen's tagged elements tell the creature, kept in
 * step as they move and leave, and handed over in stage coordinates.
 */
class CreatureRegistryTest {
    private val a = Any()
    private val b = Any()

    @Test
    fun `obstacles register, move and leave`() {
        val r = CreatureRegistry()
        r.setObstacle(a, Rect(0f, 0f, 10f, 10f))
        r.setObstacle(b, Rect(20f, 20f, 30f, 30f))
        assertEquals(2, r.obstacles.size)

        r.setObstacle(a, Rect(5f, 5f, 15f, 15f))
        assertEquals(listOf(Rect(5f, 5f, 15f, 15f), Rect(20f, 20f, 30f, 30f)), r.obstacles)

        r.remove(a)
        assertEquals(listOf(Rect(20f, 20f, 30f, 30f)), r.obstacles)
        r.remove(a) // twice is harmless
        assertEquals(1, r.size)
    }

    @Test
    fun `an empty rect removes the element`() {
        val r = CreatureRegistry()
        r.setObstacle(a, Rect(0f, 0f, 10f, 10f))
        r.setObstacle(a, Rect(0f, 0f, 0f, 10f))
        assertTrue(r.obstacles.isEmpty())
    }

    @Test
    fun `anchors are named targets and obstacles too`() {
        val r = CreatureRegistry()
        r.setAnchor(a, "card-1", Rect(0f, 100f, 300f, 200f))
        assertEquals(mapOf("card-1" to Rect(0f, 100f, 300f, 200f)), r.anchors)
        assertEquals(listOf(Rect(0f, 100f, 300f, 200f)), r.obstacles)
        r.remove(a)
        assertTrue(r.anchors.isEmpty())
    }

    @Test
    fun `composer is an anchor for listening and an obstacle`() {
        val r = CreatureRegistry()
        r.setComposer(a, Rect(0f, 900f, 400f, 960f))
        assertEquals(Rect(0f, 900f, 400f, 960f), r.composer)
        assertEquals(1, r.obstacles.size)
        r.remove(b) // someone else leaving does not take the composer
        assertEquals(Rect(0f, 900f, 400f, 960f), r.composer)
        r.remove(a)
        assertNull(r.composer)
    }

    @Test
    fun `rects come out in stage coordinates`() {
        val r = CreatureRegistry()
        r.originX = 10f
        r.originY = 50f
        r.setObstacle(a, Rect(10f, 50f, 20f, 60f))
        r.setAnchor(b, "x", Rect(110f, 150f, 120f, 160f))
        assertEquals(Rect(0f, 0f, 10f, 10f), r.obstacles.first())
        assertEquals(Rect(100f, 100f, 110f, 110f), r.anchors.getValue("x"))
    }

    @Test
    fun `version bumps on change and not on a repeat`() {
        val r = CreatureRegistry()
        r.setObstacle(a, Rect(0f, 0f, 10f, 10f))
        val v = r.version
        r.setObstacle(a, Rect(0f, 0f, 10f, 10f))
        assertEquals(v, r.version)
        r.setObstacle(a, Rect(0f, 0f, 11f, 10f))
        assertTrue(r.version > v)
    }

    @Test
    fun `the brain perches on a registered anchor`() {
        val r = CreatureRegistry()
        r.setAnchor(a, "card", Rect(20f, 300f, 380f, 420f))
        r.setComposer(b, Rect(0f, 700f, 400f, 760f))
        fun world() = World(
            bounds = Rect(0f, 0f, 400f, 800f), radius = 34f,
            obstacles = r.obstacles, anchors = r.anchors, composerAnchor = r.composer,
            mood = Mood.NEEDS_YOU, focusAnchorId = "card",
        )
        val brain = CreatureBrain(world(), seed = 1L)
        var frame = brain.tick(0f)
        repeat(300) { brain.update(world()); frame = brain.tick(16f) }
        assertEquals(Behaviour.PERCH, frame.behaviour)
        assertTrue(frame.y < 300f, "sits on top of the card, not on it")
    }

    @Test
    fun `stage pose layers the frame's squash, lean and gaze on the expression`() {
        val base = Expression.RESTING.pose
        val frame = CreatureFrame(
            x = 0f, y = 0f, vx = 0f, vy = 0f, squashX = 1.2f, squashY = 0.8f, lean = 10f,
            expression = Expression.RESTING, gazeX = 0.5f, gazeY = -2f,
            behaviour = Behaviour.IDLE, isMoving = false,
        )
        val p = stagePose(base, frame, clockMs = 0L, lid = 0f)
        assertEquals(base.body.squashX * 1.2f, p.body.squashX, 1e-4f)
        assertEquals(base.body.squashY * 0.8f, p.body.squashY, 1e-4f)
        assertEquals(base.body.lean + 10f, p.body.lean, 1e-4f)
        assertEquals((base.gazeX + 0.5f).coerceIn(-1f, 1f), p.gazeX, 1e-4f)
        assertEquals(-1f, p.gazeY, 1e-4f)
    }

    @Test
    fun `home and attention are places, not obstacles`() {
        val r = CreatureRegistry()
        r.originX = 10f
        val home = Any()
        val caret = Any()
        r.setHome(home, Rect(110f, 200f, 310f, 400f))
        r.setAttention(caret, Rect(50f, 900f, 52f, 920f))
        assertEquals(Rect(100f, 200f, 300f, 400f), r.home)
        assertEquals(Rect(40f, 900f, 42f, 920f), r.attention)
        assertEquals(emptyList(), r.obstacles)
        r.remove(home)
        r.remove(caret)
        assertEquals(null, r.home)
        assertEquals(null, r.attention)
    }
}
