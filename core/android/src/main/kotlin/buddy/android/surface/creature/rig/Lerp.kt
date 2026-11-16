package buddy.android.surface.creature.rig

/** Linear interpolation for a single number. */
fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

fun lerp(a: Body, b: Body, t: Float): Body = Body(
    radius = lerp(a.radius, b.radius, t),
    squashX = lerp(a.squashX, b.squashX, t),
    squashY = lerp(a.squashY, b.squashY, t),
    lean = lerp(a.lean, b.lean, t),
)

fun lerp(a: Eye, b: Eye, t: Float): Eye = Eye(
    shapes = ShapeMix.lerp(a.shapes, b.shapes, t),
    w = lerp(a.w, b.w, t),
    h = lerp(a.h, b.h, t),
    dx = lerp(a.dx, b.dx, t),
    dy = lerp(a.dy, b.dy, t),
    tilt = lerp(a.tilt, b.tilt, t),
    lid = lerp(a.lid, b.lid, t),
)

fun lerp(a: Brow, b: Brow, t: Float): Brow = Brow(
    visible = lerp(a.visible, b.visible, t),
    dy = lerp(a.dy, b.dy, t),
    tilt = lerp(a.tilt, b.tilt, t),
    length = lerp(a.length, b.length, t),
    curve = lerp(a.curve, b.curve, t),
)

fun lerp(a: Mouth, b: Mouth, t: Float): Mouth = Mouth(
    shapes = ShapeMix.lerp(a.shapes, b.shapes, t),
    width = lerp(a.width, b.width, t),
    curve = lerp(a.curve, b.curve, t),
    open = lerp(a.open, b.open, t),
)

/**
 * Every numeric field interpolated, shapes cross-faded through their [ShapeMix]. The accent
 * is categorical: when it differs the old one fades out over the first half and the new one
 * in over the second, so its amount never jumps. `lerp(a, b, 0) == a`, `lerp(a, b, 1) == b`.
 */
fun lerp(a: Pose, b: Pose, t: Float): Pose {
    if (t <= 0f) return a
    if (t >= 1f) return b
    val (accent, amount) = if (a.accent == b.accent) {
        a.accent to lerp(a.accentAmount, b.accentAmount, t)
    } else if (t < 0.5f) {
        a.accent to a.accentAmount * (1f - t * 2f)
    } else {
        b.accent to b.accentAmount * (t * 2f - 1f)
    }
    return Pose(
        body = lerp(a.body, b.body, t),
        leftEye = lerp(a.leftEye, b.leftEye, t),
        rightEye = lerp(a.rightEye, b.rightEye, t),
        leftBrow = lerp(a.leftBrow, b.leftBrow, t),
        rightBrow = lerp(a.rightBrow, b.rightBrow, t),
        mouth = lerp(a.mouth, b.mouth, t),
        accent = accent,
        accentAmount = amount,
        gazeX = lerp(a.gazeX, b.gazeX, t),
        gazeY = lerp(a.gazeY, b.gazeY, t),
    )
}

/** Easing curves, t in 0..1. */
object Easing {
    /** Fast out, soft landing: reactions. */
    fun outCubic(t: Float): Float {
        val u = 1f - t.coerceIn(0f, 1f)
        return 1f - u * u * u
    }

    /** Slow in and out: settling back to a state. */
    fun inOutCubic(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).let { it * it * it } / 2f
    }
}

/**
 * Moves a pose toward a target over time. Pure and time-stepped: the caller owns the clock
 * and calls [step] with the elapsed milliseconds, so it runs the same in the app, the boot
 * frame renderer and the tests.
 *
 * A *react* change ([REACT_MS], ease-out) is for reactions and touch; a *settle* change
 * ([SETTLE_MS], ease-in-out) is for drifting back to a state mood. Retargeting mid-way starts
 * from wherever the face is now, so nothing jumps.
 */
class PoseAnimator(initial: Pose) {
    var current: Pose = initial
        private set
    var target: Pose = initial
        private set

    private var from: Pose = initial
    private var elapsed = 0f
    private var duration = 0f
    private var react = false

    /** True once [current] has reached [target]. */
    val settled: Boolean get() = elapsed >= duration

    fun animateTo(pose: Pose, react: Boolean = false, durationMs: Float = if (react) REACT_MS else SETTLE_MS) {
        if (pose == target && settled) return
        from = current
        target = pose
        elapsed = 0f
        duration = durationMs.coerceAtLeast(0f)
        this.react = react
        if (duration == 0f) current = pose
    }

    /** Jump straight to [pose] (first frame, reduced motion). */
    fun snapTo(pose: Pose) {
        from = pose
        target = pose
        current = pose
        elapsed = 0f
        duration = 0f
    }

    fun step(dtMs: Float): Pose {
        if (settled) return current
        elapsed = (elapsed + dtMs.coerceAtLeast(0f)).coerceAtMost(duration)
        val t = elapsed / duration
        current = if (t >= 1f) target else lerp(from, target, if (react) Easing.outCubic(t) else Easing.inOutCubic(t))
        return current
    }

    companion object {
        const val REACT_MS = 250f
        const val SETTLE_MS = 500f
    }
}
