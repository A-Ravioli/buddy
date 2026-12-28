package buddy.android.surface.onboarding

import buddy.android.surface.creature.rig.Boot
import buddy.android.surface.creature.rig.Easing
import buddy.android.surface.creature.rig.Expression
import buddy.android.surface.creature.rig.Pose
import buddy.android.surface.creature.rig.ShapeMix
import buddy.android.surface.creature.rig.blinked
import buddy.android.surface.creature.rig.lerp
import buddy.android.surface.creature.rig.pose

/**
 * The first few seconds of the phone, as a function of time: a black rounded square melts
 * into a scalloped blob, fills with colour dot by dot, opens two eyes, looks about, meets the
 * others, takes his place in the name, and comes back to the middle to say hi.
 *
 * Pure, so the sequence is the same on every run and can be tested; [WakeScreen] draws it.
 */
object WakeFilm {
    const val DURATION_MS = 9_400f

    /**
     * One moment of it.
     *
     * @param skin how much of his colour has arrived, 0..1.
     * @param appear his scale as the square pops in, 0..1.
     * @param family how far out the companions are, 0 (none) to 1 (all standing round him).
     * @param name how far he is into his place in the wordmark, 0 (centre) to 1.
     * @param words how visible the rest of the name is, and [tagline] the line under it.
     */
    data class Frame(
        val pose: Pose,
        val skin: Float,
        val appear: Float,
        val eyes: Float,
        val family: Float,
        val name: Float,
        val words: Float,
        val tagline: Float,
    )

    fun at(ms: Float): Frame {
        fun part(from: Float, to: Float) = ((ms - from) / (to - from)).coerceIn(0f, 1f)
        fun swell(inAt: Float, outAt: Float, time: Float) = Easing.inOutCubic(part(inAt, inAt + time)) * (1f - Easing.inOutCubic(part(outAt, outAt + time)))

        val melt = Easing.inOutCubic(part(500f, 1_150f))
        val open = Easing.outCubic(part(2_150f, 2_450f))
        val base = lerp(Boot.SHUT, Boot.AWAKE, open)

        // He looks one way, then the other, then down at the others arriving, then at you.
        var gazeX = 0f
        var gazeY = 0f
        for ((at, x, y) in LOOKS) {
            val t = Easing.outCubic(part(at, at + 180f))
            gazeX = lerp(gazeX, x, t)
            gazeY = lerp(gazeY, y, t)
        }
        val squash = pulse(part(1_000f, 1_500f)) * 0.06f
        // Pleased to be introduced: his eyes smile while the name is up.
        val pleased = swell(6_300f, 8_100f, 260f)
        val open2 = base.copy(
            body = base.body.copy(
                shapes = ShapeMix.lerp(Boot.SHUT.body.shapes, Boot.AWAKE.body.shapes, melt),
                squashX = 1f + squash,
                squashY = 1f - squash,
                spin = 0f,
            ),
            gazeX = gazeX,
            gazeY = gazeY,
        )
        val face = lerp(open2, open2.copy(leftEye = SMILE.leftEye, rightEye = SMILE.rightEye), pleased)
        val lid = BLINKS.maxOf { at -> 1f - kotlin.math.abs(part(at, at + 170f) * 2f - 1f) }
        return Frame(
            pose = face.blinked(lid),
            skin = part(1_150f, 1_950f),
            appear = Easing.outCubic(part(0f, 380f)),
            eyes = part(1_900f, 2_050f),
            family = swell(3_500f, 5_050f, 520f),
            name = swell(5_250f, 8_350f, 800f),
            words = part(5_650f, 6_050f) * (1f - part(8_250f, 8_450f)),
            tagline = part(6_300f, 6_700f) * (1f - part(8_250f, 8_450f)),
        )
    }

    /** Up and back over 0..1, with a little overshoot, as a landing. */
    private fun pulse(t: Float): Float = if (t <= 0f || t >= 1f) 0f else kotlin.math.sin(t * 2f * Math.PI.toFloat()) * (1f - t)

    private val SMILE = Expression.DONE.pose

    /** When, and where he looks from then on. */
    private val LOOKS = listOf(
        Triple(2_600f, -0.9f, 0.15f),
        Triple(3_000f, 0.9f, -0.25f),
        Triple(3_500f, 0f, 0.7f),
        Triple(4_100f, -0.8f, -0.4f),
        Triple(4_500f, 0.8f, 0.4f),
        Triple(5_000f, 0f, 0f),
    )
    private val BLINKS = listOf(2_960f, 4_960f, 8_900f)
}
