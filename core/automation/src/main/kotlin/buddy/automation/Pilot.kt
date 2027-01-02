package buddy.automation

import buddy.perception.capture.CaptureNode
import buddy.perception.capture.CaptureSnapshot
import buddy.policy.ActionSpec
import buddy.policy.BlastRadius
import buddy.policy.Domain
import buddy.policy.Reversibility

/** What the pilot sees when it looks: a picture, its size, and the text on it where the app gives that up. */
class Look(val png: ByteArray?, val width: Int, val height: Int, val screen: CaptureSnapshot? = null)

enum class MoveKind { OPEN, TAP, TYPE, SCROLL_DOWN, SCROLL_UP, BACK, WAIT, DONE, GIVE_UP }

/** One thing to do next. [x], [y] are pixels in the [Look] it was decided from. */
data class Move(
    val kind: MoveKind,
    val x: Int = 0,
    val y: Int = 0,
    /** OPEN: the app. TYPE: the words. */
    val text: String = "",
    /** What is written on the thing being tapped. */
    val label: String = "",
    /** What he is doing, in a few words, for the person watching. */
    val say: String = "",
    /** The eyes think this is the tap that makes it real. The pilot also decides for itself. */
    val commits: Boolean = false,
)

/** The phone, as something to hold. Everything here acts on the background screen. */
interface Hands {
    fun open(app: String): Boolean
    /** Null until an app is open. */
    fun look(): Look?
    fun tap(x: Int, y: Int): Boolean
    fun type(x: Int, y: Int, text: String): Boolean
    fun scroll(down: Boolean): Boolean
    fun back(): Boolean
    /** Gives the screen time to answer. */
    fun settle()
    /** Brings the app to the person's own screen, as it is. */
    fun handOver(): Boolean
    /** Takes it back to the background. */
    fun takeBack(): Boolean
}

/** Decides the next move. Null when it could not. */
fun interface Eyes {
    fun next(goal: String, look: Look?, history: List<String>): Move?
}

enum class PilotStatus { ACTING, ASKING, HANDED, ENDED }

/** A moment of the work, for whoever is watching. The pointer is a share of the screen, 0..1. */
data class Glimpse(
    val status: PilotStatus,
    val say: String,
    val pointerX: Float? = null,
    val pointerY: Float? = null,
    /** Goes up by one on every tap, so a watcher can show each. */
    val taps: Int = 0,
    /** ASKING: what he wants a yes to. */
    val question: String? = null,
    /**
     * ASKING: what is really written on the thing he would tap, from the app rather than from
     * him. The question is his words, and his words can be talked into things.
     */
    val button: String? = null,
)

data class PilotResult(
    val ok: Boolean,
    /** "done", "stopped", "gave_up", "needs_you", "no_eyes", "out_of_moves", "going_in_circles", "unanswered", "input_failed". */
    val reason: String,
    val say: String,
    val trace: List<String>,
)

/**
 * Uses an app the way a person would (docs/07, section 8, `drive_app`): look, decide one move,
 * make it, look again. It works on a screen of its own, so the person's is never taken from
 * them, and it can be watched, talked to, stopped or relieved at any moment.
 *
 * The eyes are a model and the screen is written by strangers, so what matters is decided here,
 * in code, whatever either of them says:
 *
 * - Nothing that commits the person ([Guard.commits]) happens without a yes to that one tap,
 *   and not if the screen changed while they were deciding.
 * - Nothing secret is ever typed ([Guard.secret]): the person does that part themselves.
 * - Anything the person says or does makes the move being decided out of date; it is dropped.
 * - It ends. There is a limit on moves, on repeating itself, and on waiting for an answer.
 *
 * [run] blocks; [say], [answer], [stop], [takeOver] and [carryOn] come from other threads.
 */
class Pilot(
    private val hands: Hands,
    private val eyes: Eyes,
    private val maxMoves: Int = 40,
    private val patienceMs: Long = 10 * 60_000L,
    private val watch: (Glimpse) -> Unit = {},
) {
    private val lock = Object()
    private val notes = ArrayDeque<String>()
    private var stopped = false
    private var handed = false
    private var answer: Boolean? = null

    private val history = ArrayList<String>()
    private var pointerX: Float? = null
    private var pointerY: Float? = null
    private var taps = 0
    private var lastSay = ""

    // ---- from the person

    /** "No, the other one." He hears it before his next move. */
    fun say(text: String) = signal { notes += text }

    /** Yes or no to the question on the screen. */
    fun answer(yes: Boolean) = signal { answer = yes }

    fun stop() = signal { stopped = true }

    fun takeOver() = signal { handed = true }

    fun carryOn() = signal { handed = false }

    private inline fun signal(change: () -> Unit) = synchronized(lock) {
        change()
        lock.notifyAll()
    }

    /** True when the person has done something since the last look, so a decision made before it is stale. */
    private fun interrupted(): Boolean = synchronized(lock) { stopped || handed || notes.isNotEmpty() }

    /** Waits for [ready], a stop, or the end of its patience. False when nobody came. */
    private fun await(ready: () -> Boolean): Boolean = synchronized(lock) {
        val until = System.nanoTime() + patienceMs * 1_000_000
        while (!ready() && !stopped) {
            val left = (until - System.nanoTime()) / 1_000_000
            if (left <= 0) return false
            lock.wait(left)
        }
        true
    }

    // ---- the work

    fun run(goal: String): PilotResult {
        var blind = 0
        var same = 0
        var previous: Move? = null
        var moves = 0
        var missed = 0
        while (moves < maxMoves) {
            if (synchronized(lock) { stopped }) return end(false, "stopped", "Stopped.")
            if (synchronized(lock) { handed }) {
                handOver()?.let { return it }
                previous = null
                continue
            }
            synchronized(lock) { while (notes.isNotEmpty()) history += "The person says: ${notes.removeFirst()}" }

            val look = hands.look()
            val move = eyes.next(goal, look, history)
            if (interrupted()) continue
            if (move == null) {
                if (++blind >= 3) return end(false, "no_eyes", "I lost sight of it.")
                hands.settle()
                continue
            }
            blind = 0
            moves++
            same = if (move.copy(say = "") == previous?.copy(say = "") && move.kind != MoveKind.WAIT) same + 1 else 0
            if (same >= 3) return end(false, "going_in_circles", "I'm going round in circles.")
            previous = move
            lastSay = move.say.ifBlank { lastSay }

            val worked = when (move.kind) {
                MoveKind.DONE -> return end(true, "done", lastSay.ifBlank { "Done." })
                MoveKind.GIVE_UP -> return end(false, "gave_up", lastSay.ifBlank { "I couldn't do that one." })
                MoveKind.OPEN -> {
                    show(PilotStatus.ACTING)
                    hands.open(move.text).also { if (!it) note("there is no app called ${move.text}") }
                    true
                }
                MoveKind.TAP -> {
                    point(move, look)
                    val label = Guard.labelAt(look, move.x, move.y) ?: move.label
                    if (Guard.commits(move, label)) {
                        when (ask(move, label)) {
                            Reply.YES -> tap(move)
                            Reply.NO -> { hands.settle(); continue }
                            Reply.NOBODY -> return end(false, "unanswered", "I didn't want to do that without you.")
                        }
                    } else {
                        tap(move)
                    }
                }
                MoveKind.TYPE -> {
                    point(move, look)
                    if (Guard.secret(move, look)) {
                        note("stopped before a secret")
                        return end(false, "needs_you", "This bit has to be you: it's asking for something private.")
                    }
                    // A newline would press the field's own send button, which is a commit in disguise.
                    hands.type(move.x, move.y, move.text.replace(Regex("""\s*[\r\n]+\s*"""), " "))
                }
                MoveKind.SCROLL_DOWN -> { show(PilotStatus.ACTING); hands.scroll(true) }
                MoveKind.SCROLL_UP -> { show(PilotStatus.ACTING); hands.scroll(false) }
                MoveKind.BACK -> { show(PilotStatus.ACTING); hands.back() }
                MoveKind.WAIT -> { show(PilotStatus.ACTING); true }
            }
            // Apps swap windows under a finger all the time, so one miss only means look again.
            if (worked) { missed = 0; note(describe(move)) } else {
                if (++missed >= 3) return end(false, "input_failed", "The phone wouldn't let me.")
                note("that didn't land; look again")
            }
            hands.settle()
        }
        return end(false, "out_of_moves", "That took longer than it should have, so I stopped.")
    }

    private enum class Reply { YES, NO, NOBODY }

    private fun ask(move: Move, label: String): Reply {
        synchronized(lock) { answer = null }
        val question = move.say.ifBlank { if (label.isBlank()) "Go ahead?" else "Tap “$label”?" }
        show(PilotStatus.ASKING, question, label.ifBlank { null })
        // Talking to him, or taking the phone off him, is an answer too: not that.
        if (!await { answer != null || handed || notes.isNotEmpty() }) return Reply.NOBODY
        val yes = synchronized(lock) { answer == true && !stopped && !handed && notes.isEmpty() }
        show(PilotStatus.ACTING)
        if (!yes) {
            if (synchronized(lock) { answer == false }) note("the person said no to “$label”; do not try it again")
            return Reply.NO
        }
        // The yes was to what was on the screen when it was asked.
        val now = Guard.labelAt(hands.look(), move.x, move.y)
        if (now != null && label.isNotBlank() && !now.equals(label, ignoreCase = true) && !now.equals(move.label, ignoreCase = true)) {
            note("the screen changed before “$label” could be tapped; look again")
            return Reply.NO
        }
        note("the person said yes to “$label”")
        return Reply.YES
    }

    /** Null once he has it back; a result if they never gave it back. */
    private fun handOver(): PilotResult? {
        if (!hands.handOver()) {
            synchronized(lock) { handed = false }
            note("could not hand the app over")
            return null
        }
        show(PilotStatus.HANDED)
        if (!await { !handed }) return end(false, "needs_you", "I left that one with you.")
        if (synchronized(lock) { stopped }) return end(false, "stopped", "All yours.")
        hands.takeBack()
        note("the person took over for a while and has handed it back; look at where things are now")
        hands.settle()
        return null
    }

    private fun tap(move: Move): Boolean {
        taps++
        show(PilotStatus.ACTING)
        return hands.tap(move.x, move.y)
    }

    private fun point(move: Move, look: Look?) {
        if (look != null && look.width > 0 && look.height > 0) {
            pointerX = (move.x.toFloat() / look.width).coerceIn(0f, 1f)
            pointerY = (move.y.toFloat() / look.height).coerceIn(0f, 1f)
        }
        show(PilotStatus.ACTING)
    }

    private fun show(status: PilotStatus, question: String? = null, button: String? = null) =
        watch(Glimpse(status, lastSay, pointerX, pointerY, taps, question, button))

    private fun note(line: String) { history += line }

    private fun describe(m: Move): String = when (m.kind) {
        MoveKind.OPEN -> "opened ${m.text}"
        MoveKind.TAP -> "tapped ${m.label.ifBlank { "${m.x},${m.y}" }}"
        MoveKind.TYPE -> "typed “${m.text}”"
        else -> m.kind.name.lowercase().replace('_', ' ')
    }

    private fun end(ok: Boolean, reason: String, say: String): PilotResult {
        lastSay = say
        show(PilotStatus.ENDED)
        return PilotResult(ok, reason, say, history.toList())
    }

    companion object {
        /**
         * Using an app on the person's behalf. Classed by the worst it can do before it asks:
         * looking, filling in and moving about, all on a screen of its own. What would commit
         * them is asked about tap by tap, inside.
         */
        val DRIVE_APP = ActionSpec(
            "drive_app", Domain.DEVICE, Reversibility.SOFT, BlastRadius.SELF,
            "Use an app on the phone, in the background, to get something done that no other action covers. Payload: goal (what done looks like, in one sentence).",
        )
    }
}

/** The pilot's two hard rules, as code. Neither takes the model's word for it. */
object Guard {
    private val COMMIT = Regex(
        """\b(send|post|publish|submit|confirm|pay|buy|order|purchase|check ?out|book|reserve|delete|remove|erase|unsubscribe|subscribe|transfer|accept|agree|sign up|share|call|donate|bid|withdraw|apply|request|continue to payment|(?<!don.t )allow|grant|while using the app|only this time|install|uninstall|cancel (?:order|booking|trip|subscription|plan))\b""",
        RegexOption.IGNORE_CASE,
    )

    /** Buttons are short. A paragraph with "order" in it is not one. */
    private const val LONGEST_BUTTON = 32

    private val SECRET = Regex(
        """pass ?(?:word|code|phrase)|\bpin\b|\bcvv\b|\bcvc\b|security code|card number|expiry|one[- ]time|\botp\b|verification code|2fa|sort code|account number|\bssn\b|national insurance|recovery""",
        RegexOption.IGNORE_CASE,
    )

    /** Would this tap do something the person might have to undo? */
    fun commits(move: Move, label: String): Boolean =
        move.commits || listOf(label, move.label).any { it.length <= LONGEST_BUTTON && COMMIT.containsMatchIn(it) }

    /** Is this field, or what is about to go in it, private? */
    fun secret(move: Move, look: Look?): Boolean {
        val node = nodeAt(look, move.x, move.y)
        val field = listOfNotNull(move.label, node?.hint, node?.contentDescription, node?.resourceId?.replace('_', ' '), node?.text, node?.className)
        return field.any(SECRET::containsMatchIn) || CARD.containsMatchIn(move.text)
    }

    private val CARD = Regex("""\b(?:\d[ -]?){13,19}\b""")

    /** What is written on the thing at a point, by the app's own account. */
    fun labelAt(look: Look?, x: Int, y: Int): String? {
        val node = nodeAt(look, x, y) ?: return null
        return text(node)
    }

    private fun text(n: CaptureNode): String? =
        listOf(n.text, n.contentDescription).firstOrNull { !it.isNullOrBlank() }?.trim() ?: n.children.firstNotNullOfOrNull(::text)

    /** The smallest visible thing under a point that says anything about itself. */
    private fun nodeAt(look: Look?, x: Int, y: Int): CaptureNode? {
        var best: CaptureNode? = null
        var area = Long.MAX_VALUE
        fun walk(n: CaptureNode) {
            if (!n.visible) return
            val b = n.bounds
            if (b != null && x in b.left until b.left + b.width && y in b.top until b.top + b.height) {
                val a = b.width.toLong() * b.height
                val speaks = !n.text.isNullOrBlank() || !n.contentDescription.isNullOrBlank() || !n.hint.isNullOrBlank()
                if (speaks && a <= area) { best = n; area = a }
            }
            n.children.forEach(::walk)
        }
        look?.screen?.root?.let(::walk)
        return best
    }
}

/** What the person meant, said to him while he is in the middle of something. */
enum class Interjection {
    STOP, TAKE_OVER, YES, NO, CARRY_ON, NOTE;

    companion object {
        private val stop = Regex("""^(?:stop|stop that|cancel|cancel that|never ?mind|forget it|leave it|enough)$""")
        private val mine = Regex("""^(?:let me|let me do it|i'?ll do it|i'?ve got it|give it (?:to me|here)|my turn)$""")
        private val yes = Regex("""^(?:yes|yeah|yep|yup|ok|okay|sure|go|go ahead|do it|go on|please do|yes please|send it)$""")
        private val no = Regex("""^(?:no|nope|nah|don'?t|no don'?t|not that|wait)$""")
        private val on = Regex("""^(?:carry on|go on|go ahead|keep going|your turn|back to you|continue|ok|okay|yes)$""")

        fun of(text: String, status: PilotStatus): Interjection {
            val t = text.trim().lowercase().trimEnd('.', '!', '?', ',').replace(Regex("""^(?:hey |ok )?buddy,?\s+"""), "")
            return when {
                stop.matches(t) -> STOP
                status == PilotStatus.ASKING && yes.matches(t) -> YES
                status == PilotStatus.ASKING && no.matches(t) -> NO
                status == PilotStatus.HANDED && on.matches(t) -> CARRY_ON
                mine.matches(t) -> TAKE_OVER
                else -> NOTE
            }
        }
    }
}
