package buddy.android.automation

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import buddy.actuation.Connector
import buddy.actuation.Outcome
import buddy.android.BuddyApp
import buddy.android.cognition.Brain
import buddy.android.device.Apps
import buddy.android.ledger.LedgerHolder
import buddy.automation.Eyes
import buddy.automation.Glimpse
import buddy.automation.Interjection
import buddy.automation.Move
import buddy.automation.MoveKind
import buddy.automation.Pilot
import buddy.automation.PilotStatus
import buddy.cognition.Envelope
import buddy.cognition.VisionFallback
import buddy.policy.PolicyContext
import buddy.policy.PolicyEngine
import buddy.policy.Proposal
import buddy.policy.Verdict
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.ZonedDateTime
import kotlin.concurrent.thread

/** What he is doing with the phone right now, for the surface. */
data class Using(val goal: String, val app: String?, val now: Glimpse)

/**
 * buddy using the phone: one job at a time, on the [BackgroundScreen], driven by the [Pilot].
 *
 * Two ways in. The person asks for something ([start]), which runs straight away because they
 * asked. Or the agent proposes `drive_app` for a job it owns, which goes through its mandate and
 * the policy engine like every other action and lands here through [PhoneConnector]. Both are
 * recorded by the executor, so both are in the timeline.
 */
object PhoneUse {
    private val _using = MutableStateFlow<Using?>(null)
    val using: StateFlow<Using?> = _using

    private val _frame = MutableStateFlow<Bitmap?>(null)

    /** The background screen, live, while there is one. */
    val frame: StateFlow<Bitmap?> = _frame

    /** Called on every change, and once more with null when it is over. Set by the surface's store. */
    @Volatile
    var onChange: (Using?) -> Unit = {}

    /** Called with how it ended, in his words. */
    @Volatile
    var onEnd: (ok: Boolean, say: String) -> Unit = { _, _ -> }

    @Volatile
    private var pilot: Pilot? = null

    val busy: Boolean get() = pilot != null

    /** The person asked for something only an app can do. Returns what to say back. */
    fun start(goal: String): String {
        if (busy) return "I'm in the middle of something. Say stop if you'd rather I did this."
        val exec = Brain.executor ?: return "Not ready yet."
        if (Brain.eyes == null) return "I can't see well enough to do that yet: I need my connection set up."
        val now = System.currentTimeMillis()
        val p = Proposal("use-$now", Pilot.DRIVE_APP, payload = mapOf("goal" to goal), reason = goal)
        val codes = LedgerHolder.getOrNull()?.recent(200)?.flatMap(Envelope::codes)?.toSet() ?: emptySet()
        // Their own words are the go-ahead, so the autonomy level doesn't hold or escalate it.
        // What policy refuses outright is still refused.
        val v = PolicyEngine(Brain.policyProfile).decide(p, PolicyContext(now, ZonedDateTime.now().hour, knownCodes = codes))
        if (v is Verdict.Deny) return "I won't do that one."
        thread(name = "buddy-pilot") { exec.apply(p, Verdict.Run(listOf("asked_by_user"))) }
        return "On it."
    }

    /** Runs to the end on the calling thread. */
    fun run(context: Context, goal: String): Outcome {
        val seer = Brain.eyes ?: return Outcome(false, "no cloud model configured")
        val screen = try {
            BackgroundScreen(context) { if (busy) _frame.value = it }
        } catch (t: Throwable) {
            Log.e(BuddyApp.TAG, "no background screen", t)
            return Outcome(false, "no background screen: ${t.message}")
        }
        val apps = Apps.launchable(context).map { it.label }
        val p = Pilot(screen, eyes(seer, apps)) { g -> show(context, goal, screen, g) }
        synchronized(this) {
            if (pilot != null) {
                screen.close()
                return Outcome(false, "already using the phone")
            }
            pilot = p
        }
        try {
            // From the moment he starts, not from his first move, which is a look and a think away.
            show(context, goal, screen, Glimpse(PilotStatus.ACTING, "On it"))
            val r = p.run(goal)
            Log.i(BuddyApp.TAG, "pilot: ${r.reason} after ${r.trace.size} step(s)")
            onEnd(r.ok, r.say)
            return Outcome(r.ok, "${r.reason}: ${r.say}", needsUserIn = screen.app.takeIf { r.reason == "needs_you" })
        } catch (t: Throwable) {
            // He said "On it", so he has to say this too.
            Log.e(BuddyApp.TAG, "using the phone broke", t)
            onEnd(false, "Something broke on my side, so I stopped.")
            return Outcome(false, "broke: $t")
        } finally {
            pilot = null
            screen.close()
            _frame.value = null
            _using.value = null
            onChange(null)
        }
    }

    private fun show(context: Context, goal: String, screen: BackgroundScreen, g: Glimpse) {
        val u = Using(goal, screen.app?.let { Apps.labelOf(context, it) }, g)
        _using.value = u
        onChange(u)
    }

    private fun eyes(seer: VisionFallback, apps: List<String>) = Eyes { goal, look, history ->
        seer.next(goal, look?.png, history, apps)?.let { a ->
            val kind = MoveKind.entries.firstOrNull { it.name.equals(a.kind, ignoreCase = true) } ?: MoveKind.GIVE_UP
            Move(kind, a.x, a.y, a.text, a.label, a.say, a.commits)
        }
    }

    // ---- while he is at it

    /** Something said to him mid-job. Returns what he says back, or null to say nothing. */
    fun hear(text: String): String? {
        val p = pilot ?: return null
        when (Interjection.of(text, _using.value?.now?.status ?: PilotStatus.ACTING)) {
            Interjection.STOP -> p.stop()
            Interjection.TAKE_OVER -> p.takeOver()
            Interjection.YES -> p.answer(true)
            Interjection.NO -> p.answer(false)
            Interjection.CARRY_ON -> p.carryOn()
            Interjection.NOTE -> { p.say(text); return "Okay." }
        }
        return null
    }

    fun answer(yes: Boolean) { pilot?.answer(yes) }
    fun stop() { pilot?.stop() }
    fun takeOver() { pilot?.takeOver() }
    fun carryOn() { pilot?.carryOn() }
}

/** `drive_app`, for the executor. */
class PhoneConnector(private val context: Context) : Connector {
    override val actions = setOf(Pilot.DRIVE_APP.name)

    override fun execute(p: Proposal): Outcome {
        val goal = p.payload["goal"]?.ifBlank { null } ?: return Outcome(false, "no goal")
        return PhoneUse.run(context, goal)
    }
}
