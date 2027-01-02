package buddy.android.surface.creature.brain

import buddy.android.surface.creature.Mood
import buddy.android.surface.creature.rig.Expression
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** An axis-aligned rectangle in stage pixels, y down. Named after the platform one on purpose. */
data class Rect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f

    fun inset(d: Float): Rect = Rect(left + d, top + d, right - d, bottom - d)

    /** Distance from (x, y) to the nearest point of this rectangle; 0 inside. */
    fun distanceTo(x: Float, y: Float): Float {
        val dx = max(max(left - x, 0f), x - right)
        val dy = max(max(top - y, 0f), y - bottom)
        return sqrt(dx * dx + dy * dy)
    }

    /** True when a circle at (x, y) of radius [r] overlaps this rectangle (touching is not overlap). */
    fun overlapsCircle(x: Float, y: Float, r: Float): Boolean =
        x > left - r && x < right + r && y > top - r && y < bottom + r && distanceTo(x, y) < r - OVERLAP_SLOP

    companion object {
        /** Contact within this many px counts as touching, not overlapping. */
        const val OVERLAP_SLOP = 0.01f
    }
}

/** Clamps a point into [r]; a rect narrower than nothing collapses to its centre. */
internal fun Rect.clampX(x: Float): Float = if (left > right) centerX else min(max(x, left), right)
internal fun Rect.clampY(y: Float): Float = if (top > bottom) centerY else min(max(y, top), bottom)

/**
 * A touch the stage forwards. Down/Move/Up are the raw drag stream (Up carries the release
 * velocity in px/s); Tap and LongPress are the recognised gestures, sent instead of (or after)
 * the raw stream, as the stage's detector decides.
 */
sealed interface Touch {
    data class Down(val x: Float, val y: Float) : Touch
    data class Move(val x: Float, val y: Float) : Touch
    data class Up(val vx: Float, val vy: Float) : Touch
    data class Tap(val x: Float, val y: Float) : Touch
    data class LongPress(val x: Float, val y: Float) : Touch
}

/**
 * Everything the brain knows about the screen it lives on. Units are px, y down.
 * [bounds] is the safe area the creature's whole body stays inside; [obstacles] are the
 * things it must never sit on top of (text, buttons, cards); [anchors] are named targets
 * (cards) it may walk to; [focusAnchorId] names the one needing you; [composerAnchor] is
 * where it goes to listen. [home], when the screen has one, is the spot in the middle of it
 * that is the creature's own: it leaps there from wherever it was, and stays. [attention] is something
 * worth watching from wherever it is (the text being typed).
 */
data class World(
    val bounds: Rect,
    val radius: Float,
    val obstacles: List<Rect> = emptyList(),
    val anchors: Map<String, Rect> = emptyMap(),
    val mood: Mood = Mood.RESTING,
    val focusAnchorId: String? = null,
    val composerAnchor: Rect? = null,
    val reducedMotion: Boolean = false,
    val home: Rect? = null,
    val attention: Rect? = null,
    /** How late it is for him, 0 to 1: heavy lids, slower, and asleep sooner. */
    val drowsy: Float = 0f,
)

/** Something that happened to the phone or the screen, which he notices. */
enum class Cue {
    /** Someone has picked the phone up. */
    PICKED_UP,
    /** Something is about to arrive at the top of the screen. */
    INCOMING,
    /** He is to press what he is standing on. If he is on his way somewhere, he presses it by landing. */
    STOMP,
    /** He has been handed some words. */
    GULP,
}

/** What the creature is doing, as a state. */
enum class Behaviour {
    /** Standing about: looks around, sits, peeks from an edge. */
    IDLE,
    /** Walking to a free spot, steering round obstacles and edges. */
    WANDER,
    /** On the screen's own spot for it, front and centre: looks about, looks at you, stays. */
    HOME,
    /** Dozing in place (ASLEEP mood, or two minutes with nothing happening). */
    NAP,
    /** Walking to the card that needs you. */
    GO_TO,
    /** Sitting on that card's top corner, looking at it. */
    PERCH,
    /** Walking after a finger held on empty stage. */
    FOLLOW_FINGER,
    /** Picked up: dangling on a spring under the finger. */
    HELD,
    /** Thrown: ballistic, bouncing, until it lands. */
    TOSSED,
    /** Going to the composer to listen, and staying there. */
    COME_TO_COMPOSER,
    /** Reduced motion: still, on its home spot or bottom-centre. */
    PARKED,
}

/**
 * One tick's output. (x, y) is the body centre in px; squash and lean are multipliers and
 * degrees to apply on top of the expression's pose; gaze is −1..1 like the rig's.
 */
data class CreatureFrame(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val squashX: Float,
    val squashY: Float,
    val lean: Float,
    val expression: Expression,
    val gazeX: Float,
    val gazeY: Float,
    val behaviour: Behaviour,
    /** False when nothing visible is changing, so the stage may drop its frame rate. */
    val isMoving: Boolean,
    /** In the middle of a [Leap]. */
    val leaping: Boolean = false,
    /** How far his lids are down of their own accord, 0 to 1: late at night, or a yawn. */
    val lid: Float = 0f,
    /** Counts the times he has landed, so what he lands on can answer. */
    val landings: Int = 0,
)
