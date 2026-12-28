package buddy.android.surface.onboarding

import buddy.android.surface.creature.rig.BodyShape
import buddy.android.surface.creature.rig.Boot
import buddy.android.surface.creature.rig.EyeShape
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

/** The first run plays once on a phone nobody has a debugger on, so its beats are pinned here. */
class WakeFilmTest {
    private val frames = (0..(WakeFilm.DURATION_MS / 16f).toInt()).map { WakeFilm.at(it * 16f) }

    @Test
    fun `it opens on a black square with no eyes and no colour`() {
        val f = WakeFilm.at(400f)
        assertEquals(BodyShape.SQUARE, f.pose.body.shape)
        assertEquals(0f, f.skin)
        assertEquals(0f, f.eyes)
        assertEquals(0f, WakeFilm.at(0f).appear)
    }

    @Test
    fun `it ends as the resting buddy in the middle, which is where the walk-through starts`() {
        val f = WakeFilm.at(WakeFilm.DURATION_MS)
        assertEquals(Boot.AWAKE, f.pose)
        assertEquals(listOf(1f, 1f, 1f, 0f, 0f, 0f, 0f), listOf(f.skin, f.appear, f.eyes, f.family, f.name, f.words, f.tagline))
    }

    @Test
    fun `the beats come in order and don't overlap`() {
        fun first(what: (WakeFilm.Frame) -> Boolean) = frames.indexOfFirst(what)
        val beats = listOf(
            first { it.pose.body.shape == BodyShape.SUN },
            first { it.skin > 0.5f },
            first { it.eyes > 0.5f },
            first { it.pose.leftEye.lid < 0.5f },
            first { it.family == 1f },
            first { it.name == 1f },
            first { it.tagline == 1f },
            first { it.pose.leftEye.shape == EyeShape.SMILE },
        )
        assertTrue(beats.none { it < 0 }, "a beat never happened: $beats")
        assertEquals(beats.dropLast(2).sorted(), beats.dropLast(2))
        // The name needs the room the family stood in.
        assertTrue(frames.none { it.family > 0.2f && it.words > 0f })
    }

    @Test
    fun `nothing in it jumps`() {
        for ((a, b) in frames.zipWithNext()) {
            for ((x, y) in listOf(a.skin to b.skin, a.appear to b.appear, a.family to b.family, a.name to b.name, a.words to b.words, a.tagline to b.tagline)) {
                assertTrue(abs(x - y) < 0.13f, "$x to $y in one frame")
            }
            assertTrue(abs(a.pose.gazeX - b.pose.gazeX) < 0.5f)
        }
    }
}
