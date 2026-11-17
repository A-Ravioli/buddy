package buddy.android.surface.creature.rig

import buddy.android.surface.creature.Mood
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

/**
 * Everything the face can say. The first eight are state moods and mean something real
 * (they mirror [Mood]); the rest are reactions: transient (at most [reactionMs]), and never
 * a replacement for the state, which the face decays back to.
 *
 * The reactions follow the owner's references: WINK is a half-moon and a round eye, DEADPAN
 * two dots and a dash, SKEPTICAL round pupils under flat heavy brows and a small frown,
 * PROUD (and DONE) tall ovals under a halo with sparkles.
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

private fun bar(h: Float = 12f, tilt: Float = 0f, dx: Float = 0f, dy: Float = 0f) =
    Eye(EyeShape.BAR, 5f, h, dx, dy, tilt)

private fun pair(left: Eye, right: Eye = left) = left to right

private fun pose(
    eyes: Pair<Eye, Eye>,
    body: Body = Body(),
    brows: Pair<Brow, Brow> = Brow.HIDDEN to Brow.HIDDEN,
    mouth: Mouth = Mouth.NONE,
    accent: Accent = Accent.NONE,
    gazeX: Float = 0f,
    gazeY: Float = 0f,
) = Pose(
    body = body,
    leftEye = eyes.first,
    rightEye = eyes.second,
    leftBrow = brows.first,
    rightBrow = brows.second,
    mouth = mouth,
    accent = accent,
    accentAmount = if (accent == Accent.NONE) 0f else 1f,
    gazeX = gazeX,
    gazeY = gazeY,
)

private val POSES: Map<Expression, Pose> = mapOf(
    // --- states: today's eight moods, evolved ---
    Expression.RESTING to pose(pair(bar())),
    Expression.LISTENING to pose(
        bar(15f, 18f) to bar(15f, -18f),
        body = Body(radius = 18.5f, squashY = 1.02f),
    ),
    Expression.WORKING to pose(pair(bar(tilt = -16f)), gazeX = 1f),
    Expression.NEEDS_YOU to pose(
        bar(14f, 24f) to bar(14f, -24f),
        brows = Brow(0.6f, -1f, -8f, 7f) to Brow(0.6f, -1f, 8f, 7f),
        gazeY = -0.4f,
    ),
    Expression.DONE to pose(
        pair(Eye(EyeShape.OVAL, 6f, 11f)),
        body = Body(radius = 17f),
        accent = Accent.HALO_SPARKLE,
    ),
    Expression.HOLDING to pose(pair(bar(10f, dy = 2.5f)), gazeY = 1f),
    Expression.UNSURE to pose(
        bar(tilt = -14f) to bar(tilt = 14f),
        brows = Brow(0.5f, 0f, 10f, 6f) to Brow(0.5f, 0f, -10f, 6f),
        accent = Accent.QUESTION,
    ),
    Expression.ASLEEP to pose(
        pair(Eye(EyeShape.CLOSED, 9f, 2f, dy = 1f, lid = 1f)),
        body = Body(squashX = 1.03f, squashY = 0.96f),
        accent = Accent.ZZZ,
    ),
    // --- reactions ---
    Expression.WINK to pose(
        Eye(EyeShape.HALF_MOON, 7f, 4f, dy = 1.5f) to Eye(EyeShape.OVAL, 7f, 8f),
    ),
    Expression.DEADPAN to pose(
        pair(Eye(EyeShape.DOT, 4f, 4f)),
        mouth = Mouth(MouthShape.DASH, width = 7f),
    ),
    Expression.SKEPTICAL to pose(
        pair(Eye(EyeShape.OVAL, 6f, 6f, dy = 1.5f)),
        brows = Brow(1f, 2f, 4f, 9f) to Brow(1f, 2f, -4f, 9f),
        mouth = Mouth(MouthShape.FROWN, width = 6f, curve = -0.5f),
    ),
    Expression.PROUD to pose(
        pair(Eye(EyeShape.OVAL, 6f, 12f)),
        body = Body(radius = 17f, squashX = 0.98f, squashY = 1.03f),
        accent = Accent.HALO_SPARKLE,
    ),
    Expression.STARTLED to pose(
        pair(Eye(EyeShape.OVAL, 7f, 9f, dy = -1f)),
        body = Body(radius = 18f, squashX = 0.95f, squashY = 1.06f),
        brows = Brow(1f, -2.5f, -6f, 7f, 0.5f) to Brow(1f, -2.5f, 6f, 7f, 0.5f),
        mouth = Mouth(MouthShape.O, width = 4f, open = 1f),
        accent = Accent.EXCLAIM,
    ),
    Expression.GIGGLE to pose(
        pair(Eye(EyeShape.ARC, 8f, 4.5f)),
        body = Body(squashX = 1.04f, squashY = 0.96f),
        mouth = Mouth(MouthShape.SMILE, width = 7f, curve = 0.8f),
    ),
    Expression.DIZZY to pose(
        Eye(EyeShape.DOT, 4.5f, 4.5f, dx = -0.5f, dy = -1f) to Eye(EyeShape.DOT, 4.5f, 4.5f, dx = 0.5f, dy = 1f),
        body = Body(radius = 18f, lean = -5f),
        mouth = Mouth(MouthShape.DASH, width = 5f, curve = -0.2f),
        accent = Accent.SWEAT,
    ),
    Expression.CURIOUS to pose(
        bar(12f) to bar(13.5f),
        body = Body(radius = 18f, lean = 7f),
        brows = Brow(0.4f, 1f, 0f, 6f) to Brow(1f, -2.5f, -10f, 4.5f, 0.4f),
        gazeX = 0.6f,
        gazeY = -0.3f,
    ),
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
