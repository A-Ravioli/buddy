package buddy.android.surface.lockscreen

import buddy.android.surface.creature.Mood
import buddy.android.surface.creature.rig.Accent
import buddy.android.surface.creature.rig.Boot
import buddy.android.surface.creature.rig.EyeShape
import buddy.android.surface.creature.rig.Expression
import buddy.android.surface.creature.rig.InPlace
import buddy.android.surface.creature.rig.RigLayout
import buddy.android.surface.creature.rig.pose
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

/**
 * The lock screen draws in SystemUI, a process that cannot ask buddy anything, so what it
 * shows is decided by these few lines. Worth pinning: the night wraps midnight, quiet
 * hours beat a waiting item, and a value that got mangled leaves the face resting rather
 * than throwing inside the keyguard. And the faces themselves: the lock draws the creature
 * rig in place, and a cold boot ends on the exact frame the lock screen starts with.
 */
class LockFaceTest {

    @Test
    fun `quiet hours wrap midnight`() {
        val night = LockFace.Quiet(22, 8)
        assertTrue(night.contains(23))
        assertTrue(night.contains(0))
        assertTrue(night.contains(7))
        assertFalse(night.contains(8))
        assertFalse(night.contains(21))
    }

    @Test
    fun `a window inside one day is the plain reading`() {
        val nap = LockFace.Quiet(13, 15)
        assertTrue(nap.contains(13))
        assertTrue(nap.contains(14))
        assertFalse(nap.contains(15))
        assertFalse(nap.contains(2))
    }

    /** Start equal to end is no quiet hours, not a phone asleep for 24 hours. */
    @Test
    fun `an empty window is never quiet`() {
        val none = LockFace.Quiet(3, 3)
        for (hour in 0..23) assertFalse(none.contains(hour))
    }

    @Test
    fun `quiet hours beat whatever is waiting`() {
        val night = LockFace.Quiet(22, 8)
        assertEquals(LockFace.State.ASLEEP, LockFace.state(waiting = true, quiet = night, hour = 3))
        assertEquals(LockFace.State.NEEDS_YOU, LockFace.state(waiting = true, quiet = night, hour = 9))
        assertEquals(LockFace.State.RESTING, LockFace.state(waiting = false, quiet = night, hour = 9))
    }

    @Test
    fun `no window published means the face just answers`() {
        assertEquals(LockFace.State.NEEDS_YOU, LockFace.state(waiting = true, quiet = null, hour = 3))
        assertEquals(LockFace.State.RESTING, LockFace.state(waiting = false, quiet = null, hour = 3))
    }

    @Test
    fun `the window survives the trip through settings`() {
        assertEquals(LockFace.Quiet(22, 8), LockFace.parseQuiet("22-8"))
        assertEquals(LockFace.Quiet(0, 0), LockFace.parseQuiet("0-0"))
    }

    @Test
    fun `anything else is no window at all`() {
        for (raw in listOf(null, "", "22", "22-", "-8", "late-early", "22-8-9", "24-8", "22-99")) {
            assertNull(LockFace.parseQuiet(raw), "expected no window from ${raw ?: "null"}")
        }
    }

    @Test
    fun `each state is one of the creature's own moods`() {
        assertEquals(Mood.ASLEEP, LockFace.moodOf(LockFace.State.ASLEEP))
        assertEquals(Mood.NEEDS_YOU, LockFace.moodOf(LockFace.State.NEEDS_YOU))
        assertEquals(Mood.RESTING, LockFace.moodOf(LockFace.State.RESTING))
    }

    // ---- the faces, on the rig

    @Test
    fun `every lock face fits the face and is the rig in place`() {
        for (state in LockFace.State.entries) {
            val pose = LockFace.pose(state)
            assertTrue(RigLayout.fits(pose), "$state spills out of the 40 x 40 face")
            assertEquals(InPlace.pose(LockFace.moodOf(state)), pose)
        }
        assertEquals(Expression.RESTING.pose, LockFace.pose(LockFace.State.RESTING))
    }

    @Test
    fun `at rest it breathes and blinks, with no glow`() {
        assertTrue(InPlace.breathes(Mood.RESTING))
        assertTrue(InPlace.blinks(Mood.RESTING))
        assertEquals(0f, LockFace.glow(LockFace.State.RESTING))
    }

    @Test
    fun `something waiting lifts the eyes and brows and warms the glow`() {
        val rest = RigLayout.of(LockFace.pose(LockFace.State.RESTING))
        val waiting = RigLayout.of(LockFace.pose(LockFace.State.NEEDS_YOU))
        assertTrue(waiting.leftEye.box.top < rest.leftEye.box.top, "left eye should lift")
        assertTrue(waiting.rightEye.box.top < rest.rightEye.box.top, "right eye should lift")
        // Full ink on the lock: half ink on a black field reads as a grey smudge.
        assertEquals(1f, waiting.leftBrow.alpha)
        assertEquals(1f, waiting.rightBrow.alpha)
        assertEquals(0f, rest.leftBrow.alpha)
        assertTrue(LockFace.glow(LockFace.State.NEEDS_YOU) > LockFace.glow(LockFace.State.RESTING))
    }

    @Test
    fun `quiet hours shut the eyes under a faint zzz, dark and still`() {
        val asleep = LockFace.pose(LockFace.State.ASLEEP)
        assertEquals(EyeShape.CLOSED, asleep.leftEye.shape)
        assertEquals(EyeShape.CLOSED, asleep.rightEye.shape)
        assertEquals(Accent.ZZZ, asleep.accent)
        assertTrue(asleep.accentAmount > 0f && asleep.accentAmount < 1f, "the zzz should be faint")
        assertEquals(0f, LockFace.glow(LockFace.State.ASLEEP))
        assertFalse(InPlace.blinks(Mood.ASLEEP))
        assertFalse(InPlace.breathes(Mood.ASLEEP))
    }

    @Test
    fun `a blink goes down and comes back up`() {
        assertEquals(0f, InPlace.blinkLid(0f))
        assertEquals(0f, InPlace.blinkLid(1f))
        assertTrue(InPlace.blinkLid(0.5f) > 0.8f)
        assertTrue(InPlace.blinkLid(0.25f) < InPlace.blinkLid(0.5f))
    }

    // ---- the boot animation hands over to the lock screen

    @Test
    fun `the boot starts dark with the eyes shut`() {
        val first = Boot.wake(0f)
        assertEquals(0f, first.featureAlpha)
        assertEquals(0f, first.bodyGrow)
        assertEquals(Boot.SHUT, first.pose)
        assertEquals(EyeShape.CLOSED, first.pose.leftEye.shape)
        assertEquals(Accent.NONE, first.pose.accent)
    }

    @Test
    fun `the boot ends on the frame the lock screen starts with`() {
        val lockStart = LockFace.pose(LockFace.State.RESTING)
        val last = Boot.wake(1f)
        assertEquals(lockStart, last.pose)
        assertEquals(1f, last.featureAlpha)
        assertEquals(1f, last.bodyGrow)
        // And the loop that plays until the system is up starts there too.
        assertEquals(lockStart, Boot.loop(0, 96))
    }

    @Test
    fun `the wake only ever opens the eyes, never closes them again`() {
        var lastBar = 0f
        for (i in 0..40) {
            val w = Boot.wake(i / 40f)
            val bar = w.pose.leftEye.shapes.weight(EyeShape.BAR)
            assertTrue(bar >= lastBar - 1e-6f, "the eyes closed again at t=${i / 40f}")
            assertTrue(RigLayout.fits(w.pose))
            lastBar = bar
        }
    }

    @Test
    fun `the boot loop blinks once, away from the seam`() {
        val frames = 96
        val blinking = (0 until frames).filter { Boot.loop(it, frames).leftEye.lid > 0f }
        assertTrue(blinking.isNotEmpty(), "no blink in the loop")
        assertTrue(blinking.none { it < 4 || it > frames - 4 }, "blink at the seam: $blinking")
        assertEquals(blinking.last() - blinking.first() + 1, blinking.size, "more than one blink")
    }

    @Test
    fun `boot and lock put the face in the same square`() {
        // The boot animation's 720 x 1600 frame: 300 px across, centred at 0.42 of the height.
        val boot = InPlace.place(720f, 1600f)
        assertEquals(300f, boot.right - boot.left, 0.01f)
        assertEquals(boot.right - boot.left, boot.bottom - boot.top, 0.01f)
        assertEquals(360f, (boot.left + boot.right) / 2f, 0.01f)
        assertEquals(1600f * 0.42f, (boot.top + boot.bottom) / 2f, 0.01f)
        // A phone with the same aspect at another density lands in the same spot, scaled.
        val phone = InPlace.place(1080f, 2400f)
        assertEquals(boot.left * 1.5f, phone.left, 0.01f)
        assertEquals(boot.top * 1.5f, phone.top, 0.01f)
        assertEquals(boot.right * 1.5f, phone.right, 0.01f)
        // Sideways (always-on in landscape) the face still fits on screen.
        val wide = InPlace.place(2400f, 1080f)
        assertTrue(wide.top >= 0f && wide.bottom <= 1080f)
    }
}
