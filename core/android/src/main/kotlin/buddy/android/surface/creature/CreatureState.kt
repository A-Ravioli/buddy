package buddy.android.surface.creature

/**
 * What buddy is doing. Each mood has a face in the rig (`rig/Expression.kt`).
 * Each mood maps to something the product actually does, never to a decorative emotion.
 */
enum class Mood {
    /** Nothing needs you. Breathes and blinks. */
    RESTING,
    /** Hotword or held. Leans in, eyes open wider, a ring pulses. */
    LISTENING,
    /** Reading an app, planning, acting. Glances aside and drifts. */
    WORKING,
    /** A decision is waiting. Eyes lift and it bobs. */
    NEEDS_YOU,
    /** Right after an action you asked for. Half a second, then rest. */
    DONE,
    /** A hold window is running. Eyes lowered, watching the card. */
    HOLDING,
    /** It stopped short and is asking. Failing toward silence, visibly. */
    UNSURE,
    /** Quiet hours. Eyes closed. */
    ASLEEP,
}

/** Where buddy is looking. Only applied on moods that leave the eyes free. */
enum class Gaze { AHEAD, UP, DOWN, LEFT, RIGHT }

/** How much the glow behind the face should show, 0 to 1. Read by the app creature and, for NEEDS_YOU only, the lock screen. */
val Mood.glow: Float
    get() = when (this) {
        Mood.RESTING -> 0.18f
        Mood.LISTENING -> 0.5f
        Mood.WORKING -> 0.22f
        Mood.NEEDS_YOU -> 0.6f
        Mood.DONE -> 0.4f
        Mood.HOLDING -> 0.18f
        Mood.UNSURE -> 0.14f
        Mood.ASLEEP -> 0f
    }
