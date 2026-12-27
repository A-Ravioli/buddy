package buddy.android.surface.creature.rig

import buddy.android.surface.creature.Mood
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

/**
 * Everything he can say with two eyes and a soft body. The first eight are state moods and
 * mean something real (they mirror [Mood]); the rest are reactions: transient (at most
 * [reactionMs]), and never a replacement for the state, which he decays back to.
 */
enum class Expression {
    RESTING, LISTENING, WORKING, NEEDS_YOU, DONE, HOLDING, UNSURE, ASLEEP,
    WINK, DEADPAN, SKEPTICAL, PROUD, STARTLED, GIGGLE, DIZZY, CURIOUS,
}

val Expression.isReaction: Boolean get() = ordinal >= Expression.WINK.ordinal

/** How long a reaction holds before the face decays back to its state. 0 for states. */
val Expression.reactionMs: Long
    get() = when (this) {
        Expression.WINK -> 700
        Expression.DEADPAN -> 1500
        Expression.SKEPTICAL -> 1500
        Expression.PROUD -> 1600
        Expression.STARTLED -> 600
        Expression.GIGGLE -> 1000
        Expression.DIZZY -> 2000
        Expression.CURIOUS -> 1400
        else -> 0
    }

fun Mood.expression(): Expression = when (this) {
    Mood.RESTING -> Expression.RESTING
    Mood.LISTENING -> Expression.LISTENING
    Mood.WORKING -> Expression.WORKING
    Mood.NEEDS_YOU -> Expression.NEEDS_YOU
    Mood.DONE -> Expression.DONE
    Mood.HOLDING -> Expression.HOLDING
    Mood.UNSURE -> Expression.UNSURE
    Mood.ASLEEP -> Expression.ASLEEP
}

private fun oval(w: Float = 4.9f, h: Float = 8.2f, tilt: Float = 0f, dx: Float = 0f, dy: Float = 0f) =
    Eye(EyeShape.OVAL, w, h, dx, dy, tilt)

private fun smile(w: Float = 6.6f, h: Float = 4f, dy: Float = 0f) = Eye(EyeShape.SMILE, w, h, dy = dy)

private fun pose(
    left: Eye,
    right: Eye = left,
    body: Body = Body(),
    accent: Accent = Accent.NONE,
    gazeX: Float = 0f,
    gazeY: Float = 0f,
) = Pose(
    body = body,
    leftEye = left,
    rightEye = right,
    accent = accent,
    accentAmount = if (accent == Accent.NONE) 0f else 1f,
    gazeX = gazeX,
    gazeY = gazeY,
)

/** The sun with its scallops drawn in, [calm] of the way to a plain circle. */
private fun calm(calm: Float) = ShapeMix.lerp(ShapeMix.of(BodyShape.SUN), ShapeMix.of(BodyShape.CIRCLE), calm)

/** A little smaller, so there is room beside him for an accent. */
private const val WITH_ACCENT = 17f

private val POSES: Map<Expression, Pose> = mapOf(
    // --- states ---
    Expression.RESTING to pose(oval()),
    // Edges soften and the eyes widen: all attention.
    Expression.LISTENING to pose(oval(5.5f, 9.4f), body = Body(radius = 18.5f, squashY = 1.02f, shapes = calm(0.5f)), gazeY = -0.1f),
    // Eyes down on the job, half height, while the body turns (see Spinner).
    Expression.WORKING to pose(oval(5f, 5f), gazeY = 0.45f),
    Expression.NEEDS_YOU to pose(oval(5.8f, 9f), body = Body(radius = WITH_ACCENT), accent = Accent.EXCLAIM, gazeY = -0.45f),
    Expression.DONE to pose(smile(), body = Body(radius = WITH_ACCENT), accent = Accent.SPARKLE),
    Expression.HOLDING to pose(oval(5f, 4.2f), gazeY = 0.75f),
    Expression.UNSURE to pose(
        oval(4.9f, 8.4f), oval(4.6f, 5.2f),
        body = Body(radius = WITH_ACCENT, lean = -7f), accent = Accent.QUESTION, gazeX = 0.35f, gazeY = -0.35f,
    ),
    Expression.ASLEEP to pose(
        Eye(EyeShape.SLEEP, 5.8f, 3f, dy = 1.8f, lid = 1f),
        body = Body(radius = WITH_ACCENT, squashX = 1.03f, squashY = 0.96f, shapes = calm(0.6f)), accent = Accent.ZZZ,
    ),
    // --- reactions ---
    Expression.WINK to pose(smile(6f, 3.4f), oval(5.2f, 8.6f), body = Body(lean = -5f)),
    Expression.DEADPAN to pose(oval(5.2f, 3f)),
    Expression.SKEPTICAL to pose(oval(4.9f, 8.6f), oval(4.8f, 4.8f), gazeX = -0.45f, gazeY = -0.3f),
    Expression.PROUD to pose(
        smile(7f, 4.6f),
        body = Body(radius = WITH_ACCENT, squashX = 0.98f, squashY = 1.03f, lean = 4f), accent = Accent.SPARKLE, gazeY = -0.4f,
    ),
    Expression.STARTLED to pose(
        oval(6.6f, 10f), body = Body(radius = 16.5f, squashX = 0.95f, squashY = 1.05f), accent = Accent.EXCLAIM, gazeY = -0.35f,
    ),
    Expression.GIGGLE to pose(smile(6.8f, 4.4f), body = Body(squashX = 1.03f, squashY = 0.95f, lean = 5f)),
    Expression.DIZZY to pose(
        oval(4.4f, 6.6f, tilt = 16f, dy = 0.8f), oval(5f, 5.6f, tilt = -36f, dy = -0.8f),
        body = Body(radius = 18f, lean = -8f), gazeX = -0.15f, gazeY = 0.3f,
    ),
    Expression.CURIOUS to pose(oval(4.9f, 8.2f), oval(5.5f, 9.6f), body = Body(radius = 18f, lean = 8f), gazeX = 0.45f, gazeY = -0.3f),
)

/** The settled pose for this expression. */
val Expression.pose: Pose get() = POSES.getValue(this)

/**
 * Lowers both lids by [amount] (0 open, 1 shut) without ever opening an eye that is
 * already more closed than that.
 */
fun Pose.blinked(amount: Float): Pose {
    val a = amount.coerceIn(0f, 1f)
    return copy(
        leftEye = leftEye.copy(lid = max(leftEye.lid, a)),
        rightEye = rightEye.copy(lid = max(rightEye.lid, a)),
    )
}

/** How much one breath swells the body, as a fraction of its size. */
const val BREATH_DEPTH = 0.018f

/**
 * One breath, [phase] 0..1 around the cycle: the body rises a little taller and narrower
 * and the face rides it. Phase 0 (and 1) is the pose as given.
 */
fun Pose.breathing(phase: Float): Pose {
    val s = sin(phase * 2f * PI.toFloat())
    return copy(
        body = body.copy(
            squashY = body.squashY * (1f + BREATH_DEPTH * s),
            squashX = body.squashX * (1f - BREATH_DEPTH * 0.6f * s),
        ),
    )
}
