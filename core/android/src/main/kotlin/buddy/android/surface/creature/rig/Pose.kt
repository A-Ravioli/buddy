package buddy.android.surface.creature.rig

/*
 * The creature as data, in a 40 x 40 face space: a soft body and two eyes. He has no mouth
 * and no brows; everything he says, he says with his eyes, his shape and how he moves.
 *
 * Pure Kotlin, no Android and no Compose: the app's Compose painter, the lock screen's
 * Canvas view and the boot animation all compile this package and read only [Pose]
 * (resolved to concrete shapes by [RigLayout]), so the three drawings are one creature.
 *
 * Shapes never switch outright. The body and each eye carry a [ShapeMix]: a weight per
 * shape, summing to 1. A settled part has all its weight on one shape; mid-change the weight
 * is shared. Because the weights lerp like any other number, a change can be retargeted half
 * way and still not pop.
 */

enum class EyeShape {
    /** The open eye: a soft upright oval, any size. Blinks. */
    OVAL,
    /** Happy: an arc bowing up. */
    SMILE,
    /** Asleep: a small arc bowing down. */
    SLEEP,
}

/** A mark beside the head, in the text colour. */
enum class Accent { NONE, SPARKLE, ZZZ, QUESTION, EXCLAIM }

/**
 * Weights over the values of one shape enum. A settled part is [of] a single shape;
 * [lerp] blends two mixes linearly, so the sum stays 1.
 */
data class ShapeMix<S : Enum<S>>(val weights: Map<S, Float>) {

    fun weight(shape: S): Float = weights[shape] ?: 0f

    /** The shape with the most weight: what the part "is" for anything that can't blend. */
    val dominant: S get() = weights.maxBy { it.value }.key

    /** True when the part is not mid-change. */
    val settled: Boolean get() = weights.size == 1

    companion object {
        fun <S : Enum<S>> of(shape: S): ShapeMix<S> = ShapeMix(mapOf(shape to 1f))

        fun <S : Enum<S>> lerp(a: ShapeMix<S>, b: ShapeMix<S>, t: Float): ShapeMix<S> {
            if (t <= 0f || a == b) return a
            if (t >= 1f) return b
            val out = LinkedHashMap<S, Float>()
            for (k in a.weights.keys + b.weights.keys) {
                val w = a.weight(k) * (1f - t) + b.weight(k) * t
                if (w > 0f) out[k] = w
            }
            return ShapeMix(out)
        }
    }
}

/**
 * The body: [shapes] at [radius], standing on the bottom of the face (y = 39 when settled) and
 * scaled by [squashX] / [squashY] about that foot, so squash reads as weight. [lean] is
 * degrees clockwise for body and face together (a head tilt); [spin] turns the body and the
 * light on it but not the face, which is how he works.
 *
 * The outline is never quite still: [wobble] is how far it ripples, as a share of its radius,
 * and [phase] is where in the ripple it is (seconds). [pullX] / [pullY] draw it out towards a
 * point and [dentX] / [dentY] press it in from that side, in the same shares.
 */
data class Body(
    val radius: Float = RigLayout.BODY_RADIUS,
    val squashX: Float = 1f,
    val squashY: Float = 1f,
    val lean: Float = 0f,
    val shapes: ShapeMix<BodyShape> = SUN,
    val spin: Float = 0f,
    val wobble: Float = 0f,
    val phase: Float = 0f,
    val pullX: Float = 0f,
    val pullY: Float = 0f,
    val dentX: Float = 0f,
    val dentY: Float = 0f,
) {
    val shape: BodyShape get() = shapes.dominant

    private companion object {
        val SUN = ShapeMix.of(BodyShape.SUN)
    }
}

/**
 * One eye. [w] x [h] is the shape's box; [dx] / [dy] move it from its rest seat; [tilt] is
 * degrees clockwise about its own centre; [lid] 0 is open, 1 is fully shut (blink).
 */
data class Eye(
    val shapes: ShapeMix<EyeShape>,
    val w: Float,
    val h: Float,
    val dx: Float = 0f,
    val dy: Float = 0f,
    val tilt: Float = 0f,
    val lid: Float = 0f,
) {
    constructor(
        shape: EyeShape,
        w: Float,
        h: Float,
        dx: Float = 0f,
        dy: Float = 0f,
        tilt: Float = 0f,
        lid: Float = 0f,
    ) : this(ShapeMix.of(shape), w, h, dx, dy, tilt, lid)

    val shape: EyeShape get() = shapes.dominant
}

/**
 * Everything the painters need. [gazeX] / [gazeY] are −1..1 (right / down positive) and turn
 * the face as if it were on a ball: the eyes travel, the far one narrows, the head rolls a
 * little into the look. [accentAmount] fades [accent] in.
 */
data class Pose(
    val body: Body = Body(),
    val leftEye: Eye,
    val rightEye: Eye,
    val accent: Accent = Accent.NONE,
    val accentAmount: Float = 0f,
    val gazeX: Float = 0f,
    val gazeY: Float = 0f,
)

/** The same creature in another [shape], with eyes scaled by [eyes] (small creatures need bigger ones to read). */
fun Pose.shaped(shape: BodyShape, eyes: Float = 1f): Pose = copy(
    body = body.copy(shapes = ShapeMix.of(shape)),
    leftEye = leftEye.scaled(eyes),
    rightEye = rightEye.scaled(eyes),
)

private fun Eye.scaled(by: Float) = if (by == 1f) this else copy(w = w * by, h = h * by)
