package buddy.android.surface.creature.rig

import buddy.android.surface.creature.Mood
import buddy.android.surface.creature.glow

/**
 * The creature where it cannot move: the lock screen, the always-on display and the boot
 * animation. No brain and no stage, just a face in one spot that breathes, blinks and changes
 * expression in place.
 *
 * Pure Kotlin, so the boot animation (plain JVM, before the framework exists) compiles it
 * alongside the rest of the rig, and the face a cold boot ends on is exactly the face the
 * lock screen starts with ([Boot.wake] at 1 == [pose] of [Mood.RESTING]).
 */
object InPlace {
    /** One breath, in milliseconds. The boot loop is one breath long. */
    const val BREATH_MS = 4_000L

    /** One blink, in milliseconds. */
    const val BLINK_MS = 160L

    /** How far the asleep zzz inks in: a hint in a dark room, not a sign. */
    const val ZZZ_FAINT = 0.45f

    /**
     * How wide the face square is, as a share of the screen's shorter side: 300 px on the
     * boot animation's 720 px frame. Big enough to read across a room, small enough that the
     * glow and the zzz stay on screen.
     */
    const val FACE_ACROSS = 5f / 12f

    /** Where the face's centre sits, as a share of the screen's height from the top. */
    const val CENTRE_Y = 0.42f

    /**
     * The face's square on a [width] x [height] screen, in pixels: the one placement the boot
     * animation and the lock screen share, so a cold boot hands over to the lock screen
     * without the face jumping in size or place.
     */
    fun place(width: Float, height: Float): Box {
        val size = minOf(width, height) * FACE_ACROSS
        val cx = width / 2f
        val cy = height * CENTRE_Y
        return Box(cx - size / 2f, cy - size / 2f, cx + size / 2f, cy + size / 2f)
    }

    /**
     * The face for [mood] on a locked phone. Only three moods reach it (see
     * `LockFace.State`), but any mood gets a sensible face.
     *
     * - RESTING: the resting pose; the caller adds breath and blinks.
     * - NEEDS_YOU: the eyes lift and the brows come up in full ink (on the app they are
     *   half ink, which on a black field reads as grey smudges).
     * - ASLEEP: eyes shut, with a faint zzz.
     */
    fun pose(mood: Mood): Pose {
        val p = mood.expression().pose
        return when (mood) {
            Mood.NEEDS_YOU -> p.copy(
                leftBrow = p.leftBrow.copy(visible = 1f),
                rightBrow = p.rightBrow.copy(visible = 1f),
            )
            Mood.ASLEEP -> p.copy(accentAmount = ZZZ_FAINT)
            else -> p
        }
    }

    /**
     * How much glow shows behind the face, 0 to 1. Only something waiting warms it: a glow
     * at rest would be a summons, and one at night doubly so.
     */
    fun glow(mood: Mood): Float = if (mood == Mood.NEEDS_YOU) mood.glow else 0f

    /** Whether [mood] breathes in place. */
    fun breathes(mood: Mood): Boolean = mood == Mood.RESTING

    /** Whether [mood] blinks. Shut eyes and the halo pose don't. */
    fun blinks(mood: Mood): Boolean = mood != Mood.ASLEEP && mood != Mood.DONE

    /**
     * The lid over one blink, [t] 0..1 through it: 0 open, down to almost shut at the
     * middle, back to 0. Feed it to [Pose.blinked].
     */
    fun blinkLid(t: Float): Float {
        if (t <= 0f || t >= 1f) return 0f
        return if (t < 0.5f) t * 2f * 0.92f else (1f - t) * 2f * 0.92f
    }
}

/**
 * The boot animation's two parts, as poses. The renderer in `platform/bootanimation` only
 * draws what these return.
 */
object Boot {
    /** The eyes before they open: shut lines on an unsquashed body, no zzz. */
    val SHUT: Pose = Expression.ASLEEP.pose.copy(body = Body(), accent = Accent.NONE, accentAmount = 0f)

    /** The resting face the wake ends on, and the lock screen starts with. */
    val AWAKE: Pose get() = InPlace.pose(Mood.RESTING)

    /**
     * One frame of the wake.
     *
     * @param pose the face, shut lines opening into resting bars.
     * @param featureAlpha how far the strokes have faded up on black, 0..1.
     * @param bodyGrow how big the body is, 0 (nothing) to 1 (the resting body).
     */
    data class Frame(val pose: Pose, val featureAlpha: Float, val bodyGrow: Float)

    /**
     * The wake, [t] 0..1: the shut strokes fade up on black, the body grows out from behind
     * them, and the eyes open as it arrives. At 1 the frame is exactly [AWAKE] at full size.
     */
    fun wake(t: Float): Frame {
        val appear = ((t / 0.3f).coerceIn(0f, 1f))
        val grow = ((t - 0.25f) / 0.45f).coerceIn(0f, 1f)
        val opening = ((t - 0.6f) / 0.4f).coerceIn(0f, 1f)
        return Frame(
            pose = lerp(SHUT, AWAKE, Easing.outCubic(opening)),
            featureAlpha = appear,
            bodyGrow = Easing.outCubic(grow),
        )
    }

    /**
     * Frame [frame] of a breathing loop [frames] long, seamless end to start, with one blink
     * away from the seam. Frame 0 is [AWAKE] exactly.
     */
    fun loop(frame: Int, frames: Int, blinkFrames: Int = 4): Pose {
        val start = frames / 2
        val lid = if (frame in start until start + blinkFrames) {
            InPlace.blinkLid((frame - start + 0.5f) / blinkFrames)
        } else {
            0f
        }
        return AWAKE.breathing(frame / frames.toFloat()).blinked(lid)
    }
}
