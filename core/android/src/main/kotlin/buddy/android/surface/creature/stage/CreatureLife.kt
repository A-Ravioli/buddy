package buddy.android.surface.creature.stage

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import buddy.android.surface.creature.brain.Cue
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * There is one of him, and this is the thread of it: where he is on the glass whichever window
 * is drawing him, what he has just landed on, and what has happened that he should notice. The
 * stage writes where he is every frame; whatever takes him next (the bubble over another app)
 * starts from there and hands him back the same way.
 *
 * [cue] may be called from any thread; the rest is for the main one.
 */
class CreatureLife {
    /** Where he last was, in screen pixels. */
    var spot: Spot? = null
        internal set

    /** Where his place on the screen is, whether or not he is in it, in the same pixels. */
    var place: Spot? = null
        internal set

    /** He is over another app, so the stage leaves his place empty. */
    var away by mutableStateOf(false)

    /** The card he is sitting on, so it can come up with him on it. */
    var perched by mutableStateOf<String?>(null)
        internal set

    /** Counts his landings: what he lands on answers when he does, not before. */
    var landings by mutableIntStateOf(0)
        internal set

    /** Animations are off in the phone's settings: nothing waits for him to get anywhere. */
    var still by mutableStateOf(false)
        internal set

    private val cues = ConcurrentLinkedQueue<Cue>()

    fun cue(cue: Cue) {
        // Only the latest few: a phone that was off screen for an hour has nothing to catch up on.
        while (cues.size >= 3) cues.poll()
        cues += cue
    }

    internal fun nextCue(): Cue? = cues.poll()

    internal class Return(val fly: (landed: (Spot) -> Unit) -> Unit, val taken: () -> Unit)

    internal var returning: Return? = null
    internal var landing: Pair<Spot, () -> Unit>? = null

    /**
     * He is coming back from over another app. He makes the jump out there, on top of everything,
     * because the app he was on is still closing over the home underneath: the stage calls [fly]
     * once it knows his [place], leaves it empty until he has landed in it, then draws him itself
     * and calls [taken]. The screen may be changing as he comes, so whoever has him goes by where
     * [place] is now, and says where he came down.
     */
    fun comeBack(fly: (landed: (Spot) -> Unit) -> Unit, taken: () -> Unit) {
        away = true
        returning = Return(fly, taken)
    }

    /** Whatever he was on his way back to, he isn't now. */
    fun leave() {
        returning = null
        landing = null
    }

    /** He is here, and nobody else has him. */
    fun settle() {
        leave()
        away = false
    }
}

/** The life of the creature on the stage around this composable; null where there is no stage. */
val LocalCreatureLife = staticCompositionLocalOf<CreatureLife?> { null }
