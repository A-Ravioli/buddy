package buddy.android.surface.creature

/**
 * What buddy is doing. Each mood has a face in the rig (`rig/Expression.kt`).
 * Each mood maps to something the product actually does, never to a decorative emotion.
 */
enum class Mood {
    /** Nothing needs you. Breathes and blinks. */
    RESTING,
    /** Hotword or held. Edges soften, eyes open wider, ripples spread. */
    LISTENING,
    /** Reading an app, planning, acting. The body turns, the eyes scan. */
    WORKING,
    /** A decision is waiting. Eyes wide and up, an exclamation mark. */
    NEEDS_YOU,
    /** Right after an action you asked for. A smile, then rest. */
    DONE,
    /** A hold window is running. Eyes lowered, watching it. */
    HOLDING,
    /** It stopped short and is asking. Failing toward silence, visibly. */
    UNSURE,
    /** Quiet hours. Eyes closed. */
    ASLEEP,
}

/** Where buddy is looking. Only applied on moods that leave the eyes free. */
enum class Gaze { AHEAD, UP, DOWN, LEFT, RIGHT }
