package buddy.android.surface.home

import buddy.android.surface.theme.SurfaceDomain

/**
 * Something that needs the person: a decision with buddy's recommendation and one tap to
 * resolve. He brings them one at a time. What didn't need them is in the timeline.
 */
sealed interface ChatItem {
    val id: String
}

data class Decision(
    override val id: String,
    val domain: SurfaceDomain,
    val source: String,
    val title: String,
    val why: String,
    /** buddy's recommendation. The filled button. */
    val accept: String,
    val decline: String,
) : ChatItem

/** A message from a close contact with buddy's draft. Never sent without a tap. */
data class SuggestedReply(
    override val id: String,
    val domain: SurfaceDomain,
    val source: String,
    val quote: String,
    val reply: String,
) : ChatItem

/** Level 2: an action that runs after a hold window unless you stop it. */
data class Hold(
    override val id: String,
    val domain: SurfaceDomain,
    val source: String,
    val title: String,
    val why: String,
    val fraction: Float,
    val stop: String = "Stop",
    val now: String,
) : ChatItem

/**
 * Something only the user can do, inside an app: a bank wanting a face, a login that
 * expired, a screen that moved under a recipe. buddy opens the app; the user does the one
 * thing, and comes back.
 */
data class HandOver(
    override val id: String,
    val domain: SurfaceDomain,
    val app: String,
    val title: String,
    val why: String,
    val open: String = "Open it",
    val later: String = "Not now",
) : ChatItem

enum class Affordance { UNDO, FIX, LISTEN, KEPT }

data class TimelineEntry(
    val id: String,
    val time: String,
    val domain: SurfaceDomain,
    val what: String,
    val why: String,
    val affordance: Affordance?,
)

/** The last thing said, and what he said back. [reply] is null while he is thinking about it. */
data class Exchange(val said: String, val reply: String?)

/** Everything the surface draws. Built by SurfaceStore from the ledger and the last plan. */
data class SurfaceState(
    /** What needs the person, most pressing first. */
    val items: List<ChatItem> = emptyList(),
    val timeline: List<TimelineEntry> = emptyList(),
    /** The newest brief, in his words. */
    val brief: String = "",
    val exchange: Exchange? = null,
    val handledToday: Int = 0,
    val upcoming: List<String> = emptyList(),
    /** The ledger opens after the first unlock; until then there is nothing to show. */
    val locked: Boolean = false,
) {
    /** The one he is asking about now. */
    val asking: ChatItem? get() = items.firstOrNull().takeIf { !locked }

    /** How things stand, if you ask him by tapping him. */
    val standing: String
        get() = buildString {
            append(
                when (handledToday) {
                    0 -> "All quiet."
                    1 -> "All quiet. I did one thing for you today."
                    else -> "All quiet. I did $handledToday things for you today."
                },
            )
            upcoming.firstOrNull()?.let { append(" Next up: ").append(it.trimEnd('.')).append('.') }
        }
}
