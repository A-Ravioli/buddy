package buddy.android.surface.creature.rig

/*
 * The creature's face as data, in the same 40 x 40 face space the old FaceGeometry used.
 *
 * Pure Kotlin, no Android and no Compose: the app's Compose painter, the lock screen's
 * Canvas view and the boot animation all compile this package and read only [Pose]
 * (resolved to concrete shapes by [RigLayout]), so the three drawings are one face.
 *
 * Shapes never switch outright. Each eye and the mouth carry a [ShapeMix]: a weight per
 * shape, summing to 1. A settled pose has all its weight on one shape; mid-change the
 * weight is shared and the painter cross-fades the shapes it names. Because the weights
 * lerp like any other number, a change can be retargeted half way and still not pop.
 */

enum class EyeShape {
    /** Today's rounded vertical stroke. */
    BAR,
    /** A filled ellipse: tall for proud, round for skeptical. */
    OVAL,
    /** A small round pupil (deadpan, dizzy). */
    DOT,
    /** Lid down: flat top, round bottom (the wink's closed side). */
    HALF_MOON,
    /** A flat line (asleep). */
    CLOSED,
    /** The happy upward arc (giggle). */
    ARC,
}

enum class MouthShape { NONE, DASH, FROWN, SMILE, O }

enum class Accent { NONE, HALO_SPARKLE, SWEAT, ZZZ, QUESTION, EXCLAIM }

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
            if (t <= 0f) return a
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
 * The body: a circle of [radius] standing on the bottom of the face (y = 39 when settled),
 * scaled by [squashX] / [squashY] about that foot so squash reads as weight. [lean] is
 * degrees clockwise, applied to the face parts about the body's centre (a head tilt).
 */
data class Body(
    val radius: Float = RigLayout.BODY_RADIUS,
    val squashX: Float = 1f,
    val squashY: Float = 1f,
    val lean: Float = 0f,
)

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
 * One brow, above its eye. [visible] 0 hides it (most poses), 1 is full ink; [dy] moves it
 * from its seat (negative is up); [tilt] is degrees clockwise; [curve] bows it, positive up.
 */
data class Brow(
    val visible: Float = 0f,
    val dy: Float = 0f,
    val tilt: Float = 0f,
    val length: Float = 8f,
    val curve: Float = 0f,
) {
    companion object {
        val HIDDEN = Brow()
    }
}

/**
 * The mouth, under the eyes. [curve] −1..1 bends it (positive smiles, negative frowns);
 * [open] 0..1 is how round the O is.
 */
data class Mouth(
    val shapes: ShapeMix<MouthShape>,
    val width: Float = 0f,
    val curve: Float = 0f,
    val open: Float = 0f,
) {
    constructor(shape: MouthShape, width: Float = 0f, curve: Float = 0f, open: Float = 0f) :
        this(ShapeMix.of(shape), width, curve, open)

    val shape: MouthShape get() = shapes.dominant

    companion object {
        val NONE = Mouth(MouthShape.NONE)
    }
}

/**
 * Everything the painters need. [gazeX] / [gazeY] are −1..1 (right / down positive) and
 * slide the eyes and brows a little, the mouth less. [accentAmount] fades [accent] in.
 */
data class Pose(
    val body: Body = Body(),
    val leftEye: Eye,
    val rightEye: Eye,
    val leftBrow: Brow = Brow.HIDDEN,
    val rightBrow: Brow = Brow.HIDDEN,
    val mouth: Mouth = Mouth.NONE,
    val accent: Accent = Accent.NONE,
    val accentAmount: Float = 0f,
    val gazeX: Float = 0f,
    val gazeY: Float = 0f,
)
