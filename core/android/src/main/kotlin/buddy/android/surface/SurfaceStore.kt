package buddy.android.surface

import android.content.Context
import android.util.Log
import buddy.actuation.Actions
import buddy.android.BuddyApp
import buddy.android.automation.PhoneUse
import buddy.android.automation.Using
import buddy.android.cognition.Brain
import buddy.android.cognition.Wakes
import buddy.android.device.Apps
import buddy.android.ledger.LedgerHolder
import buddy.android.surface.creature.Mood
import buddy.android.surface.creature.brain.Cue
import buddy.android.surface.creature.stage.CreatureLife
import buddy.android.surface.home.ChatItem
import buddy.android.surface.home.Exchange
import buddy.android.surface.home.Decision
import buddy.android.surface.home.HandOver
import buddy.android.surface.home.Hold
import buddy.android.surface.home.SuggestedReply
import buddy.android.surface.home.SurfaceState
import buddy.android.surface.home.TimelineEntry
import buddy.android.surface.home.Affordance
import buddy.android.surface.lockscreen.LockFace
import buddy.android.surface.overlay.Bubble
import buddy.android.surface.theme.SurfaceDomain
import buddy.android.voice.CommandHandler
import buddy.cognition.Planned
import buddy.cognition.TriageRecorder
import buddy.automation.Pilot
import buddy.automation.PilotStatus
import buddy.ledger.Event
import buddy.ledger.EventId
import buddy.ledger.EventKind
import buddy.ledger.Ledger
import buddy.ledger.Trust
import buddy.policy.Domain
import buddy.tasks.TaskState
import buddy.policy.Verdict
import buddy.triage.TriageClass
import buddy.voice.CommandParser
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * What the surface shows, built from the ledger and the last planning cycle. The
 * screen only draws this and sends decisions back; every consequence is an event the
 * executor or the next cycle records. Reads run on one background thread.
 *
 * No logic about what things mean lives here (core/android's rule). Cards are a
 * rendering of ACTION, TRIAGE and BRIEF events plus the planner's decisions.
 */
object SurfaceStore {
    private val _state = MutableStateFlow(SurfaceState())
    val state: StateFlow<SurfaceState> = _state

    private val _mood = MutableStateFlow(Mood.RESTING)
    val mood: StateFlow<Mood> = _mood

    /** Text the composer should show, set by "Change it" and "Reply". */
    val prefill = MutableStateFlow("")

    /**
     * True while the surface is in front of the user. buddy does not chime at someone who
     * is already looking at him (see [buddy.android.device.Arrival]).
     */
    @Volatile
    var onScreen: Boolean = false

    /** A screen the user asked for in words rather than found in a panel. */
    enum class Ask { NETWORK }

    /** Set by [CommandHandler]; the surface opens it and clears it. */
    val asked = MutableStateFlow<Ask?>(null)

    /** How loud the person is while he listens, 0 to 1. He moves with it. */
    @Volatile
    var voice: Float = 0f

    /** The one of him, which outlives any window he is in. */
    val life = CreatureLife()

    /**
     * A notification that will be shown to the person is on its way, and he has seen it first:
     * he looks up before it lands. Called from the assistant, off the main thread.
     */
    fun incoming() {
        if (onScreen) life.cue(Cue.INCOMING) else Bubble.glanceUp()
    }

    fun ask(a: Ask) {
        asked.value = a
    }

    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "buddy-surface") }
    private val fmt = SimpleDateFormat("H:mm", Locale.ROOT)

    @Volatile
    private var lastPlanned: Planned? = null
    @Volatile
    private var exchange: Exchange? = null
    private val dismissed = HashSet<String>()
    private var forced: Mood? = null
    private var settle: java.util.concurrent.Future<*>? = null

    /** Held for the lock screen channel, which is written from the background thread. */
    @Volatile
    private var app: Context? = null

    /** The application context, for the paths that reach the phone rather than the ledger. */
    val appContext: Context? get() = app

    @Volatile
    private var published: Boolean? = null

    @Volatile
    private var publishedQuiet: LockFace.Quiet? = null

    fun init(context: Context) {
        app = context.applicationContext
        PhoneUse.onChange = ::onUsing
        PhoneUse.onEnd = { ok, say ->
            exchange = Exchange(exchange?.said.orEmpty(), say)
            if (ok) flashDone(after = 0)
        }
        LedgerHolder.whenAvailable { refresh() }
    }

    /** The scheduler ran a cycle. The BRIEF event keeps only counts, so the plan lives here. */
    fun onPlanned(p: Planned) {
        lastPlanned = p
        exchange = null
        refresh()
    }

    fun refresh() {
        io.execute {
            try {
                _state.value = build()
                settleMood()
            } catch (t: Throwable) {
                Log.e(BuddyApp.TAG, "surface build failed", t)
            }
        }
    }

    // ---- what the user does

    fun holdStart() {
        settle?.cancel(false)
        forced = Mood.LISTENING
        _mood.value = Mood.LISTENING
    }

    fun holdEnd() {
        if (_mood.value != Mood.LISTENING) return
        forced = Mood.WORKING
        _mood.value = Mood.WORKING
        flashDone(after = 900)
    }

    /** He was listening and there was nothing to hear: back to how things were, and no tick for it. */
    fun heardNothing() {
        if (_mood.value != Mood.LISTENING) return
        forced = null
        settleMood()
    }

    /** The user said or typed something. Same path as the earbuds. */
    fun say(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        // In the middle of using an app, it is about that.
        if (PhoneUse.busy) {
            settle?.cancel(true)
            forced = null
            settleMood()
            PhoneUse.hear(t)?.let { talk(t, it) }
            return
        }
        talk(t, null)
        forced = Mood.WORKING
        _mood.value = Mood.WORKING
        io.execute {
            val reply = try {
                CommandHandler.handle(CommandParser.parse(t))
            } catch (e: Throwable) {
                Log.e(BuddyApp.TAG, "command failed", e)
                "Something went wrong with that."
            }
            talk(t, reply)
            _state.value = build()
            if (PhoneUse.busy) { forced = null; settleMood() } else flashDone(after = 0)
        }
    }

    private fun talk(said: String, reply: String?) {
        exchange = Exchange(said, reply)
        _state.value = _state.value.copy(exchange = exchange)
    }

    /** He started, moved on, asked something, or finished with the phone. */
    private fun onUsing(u: Using?) {
        // Over: how it ended has already been said, and smiled about if it went well.
        if (u == null) return refresh()
        settle?.cancel(true)
        forced = null
        settleMood()
    }

    /**
     * A card's option was tapped. `accepted` is buddy's recommendation: send, do it now,
     * move it. The other option is stop, later, keep as is.
     */
    fun resolve(itemId: String, accepted: Boolean) {
        io.execute {
            try {
                val ledger = LedgerHolder.getOrNull() ?: return@execute
                val exec = Brain.executor
                when {
                    itemId.startsWith("hold-") -> {
                        val e = ledger.get(itemId.removePrefix("hold-")) ?: return@execute
                        if (exec != null) { if (accepted) offload(e) { exec.release(e) } else exec.veto(e) }
                    }
                    itemId.startsWith("esc-") -> {
                        val e = ledger.get(itemId.removePrefix("esc-")) ?: return@execute
                        val p = exec?.proposalOf(e)
                        if (accepted && exec != null && p != null) {
                            offload(e) { exec.apply(p, Verdict.Run(listOf("approved_by_user"))) }
                        } else {
                            if (p != null) prefill.value = p.payload["text"] ?: ""
                            note(ledger, "dismissed_proposal", e.id, mapOf("proposal_id" to (p?.id ?: "")))
                        }
                    }
                    itemId.startsWith("open-") -> {
                        val e = ledger.get(itemId.removePrefix("open-")) ?: return@execute
                        val pkg = e.structured["needs_you_in"]
                        val context = app
                        if (accepted && pkg != null && context != null) {
                            val opened = Apps.open(context, pkg)
                            note(ledger, if (opened) "handed_over" else "hand_over_failed", e.id, mapOf("package" to pkg))
                            exchange = Exchange("", if (opened) "It's open. Tell me when you're done." else "I can't open that one.")
                        } else {
                            note(ledger, "dismissed_item", e.id, emptyMap())
                        }
                    }
                    itemId.startsWith("tri-") -> {
                        val e = ledger.get(itemId.removePrefix("tri-")) ?: return@execute
                        if (accepted) prefill.value = "reply to ${e.actor ?: e.sourceApp} " else note(ledger, "dismissed_item", e.id, emptyMap())
                    }
                    itemId.startsWith("task-") -> {
                        val tasks = Brain.tasks ?: return@execute
                        val t = tasks.get(itemId.removePrefix("task-")) ?: return@execute
                        val chosen = if (accepted) t.options.firstOrNull() ?: "yes" else t.options.getOrNull(1) ?: "no"
                        tasks.answer(t, chosen)
                        // The answer is the next thing the agent should read, so wake it
                        // rather than leaving the job until the next cycle.
                        Wakes.onUserTurn("About \"${t.goal}\": $chosen")
                    }
                    itemId.startsWith("dec-") -> {
                        val i = itemId.removePrefix("dec-").toIntOrNull() ?: return@execute
                        val d = lastPlanned?.brief?.decisions?.getOrNull(i) ?: return@execute
                        val chosen = if (accepted) recommended(d.options, d.recommendation) else other(d.options, d.recommendation)
                        note(ledger, "decision", d.eventIds.firstOrNull() ?: "", mapOf("question" to d.question, "chosen" to chosen))
                    }
                }
                dismissed.add(itemId)
                _state.value = build()
                flashDone(after = 0)
            } catch (t: Throwable) {
                Log.e(BuddyApp.TAG, "resolve failed", t)
            }
        }
    }

    /** Using an app takes minutes; everything else is a moment. Only the first needs a thread of its own. */
    private fun offload(e: Event, run: () -> Unit) {
        if (e.structured["action"] == Pilot.DRIVE_APP.name) thread(name = "buddy-pilot", block = run) else run()
    }

    fun undo(entryId: String) {
        io.execute {
            val ledger = LedgerHolder.getOrNull() ?: return@execute
            val e = ledger.get(entryId) ?: return@execute
            val exec = Brain.executor ?: return@execute
            try {
                exec.undo(e)
            } catch (t: Throwable) {
                Log.w(BuddyApp.TAG, "undo failed", t)
            }
            _state.value = build()
            flashDone(after = 0)
        }
    }

    // ---- building the view

    private fun build(): SurfaceState {
        val ledger = LedgerHolder.getOrNull() ?: return SurfaceState(locked = true)
        val exec = Brain.executor
        val recent = ledger.recent(2000)
        val brief = recent.firstOrNull { it.kind == EventKind.BRIEF }
        val since = brief?.ts ?: 0L
        val planned = lastPlanned
        val byId = recent.associateBy { it.id }
        val items = ArrayList<ChatItem>()

        // Since the last brief: the planner's decisions, escalated proposals, held actions,
        // and escalated items nothing was proposed for.
        val noted = recent.filter { it.kind == EventKind.MEMORY_NOTE && it.ts > since && it.structured["kind"]?.startsWith("dismissed") == true }
            .mapNotNull { it.structured["about"] }.toSet()
        val decided = recent.filter { it.kind == EventKind.MEMORY_NOTE && it.ts > since && it.structured["kind"] == "decision" }
            .mapNotNull { it.structured["question"] }.toSet()

        val urgent = planned?.brief?.urgent?.map { "Urgent: ${it.summary}" }.orEmpty()
        planned?.brief?.decisions?.forEachIndexed { i, d ->
            val id = "dec-$i"
            if (id in dismissed || d.question in decided) return@forEachIndexed
            val about = d.eventIds.firstOrNull()?.let { byId[it] }
            items.add(
                Decision(
                    id, domainOf(about), about?.let { "${it.actor ?: it.sourceApp} · ${it.sourceApp}" } ?: "buddy",
                    d.question, d.recommendation,
                    accept = recommended(d.options, d.recommendation), decline = other(d.options, d.recommendation),
                ),
            )
        }

        // A blocked task is a job that needs the person. It is the same shape as a
        // brief decision — a question, the options, buddy's pick — so it renders as
        // one, and answering it puts the job back to work (docs/07, section 3).
        for (t in Brain.tasks?.open().orEmpty()) {
            if (t.state != TaskState.BLOCKED || "task-${t.id}" in dismissed) continue
            val question = t.question ?: continue
            items.add(
                Decision(
                    "task-${t.id}",
                    t.mandate.domains.firstOrNull()?.let(::map) ?: SurfaceDomain.HEARD,
                    "buddy · ${t.goal}",
                    question,
                    t.recommendation.orEmpty(),
                    accept = t.options.firstOrNull() ?: "Yes",
                    decline = t.options.getOrNull(1) ?: "Not now",
                ),
            )
        }

        val actions = recent.filter { it.kind == EventKind.ACTION }
        val superseded = actions.mapNotNull { it.supersedes }.toSet() + recent.filter { it.kind == EventKind.CORRECTION }.mapNotNull { it.supersedes }
        val covered = HashSet<String>()
        for (e in actions) {
            if (e.id in superseded || e.ts <= since && e.structured["state"] != "held") continue
            val state = e.structured["state"]
            val p = exec?.proposalOf(e)
            val sources = e.structured["source_events"]?.split('|')?.filter { it.isNotEmpty() } ?: emptyList()
            when (state) {
                "held" -> {
                    if (ledger.corrections(e.id).isNotEmpty() || "hold-${e.id}" in dismissed) continue
                    covered.addAll(sources)
                    val until = e.structured["until"]?.toLongOrNull() ?: 0L
                    val total = (Brain.policyProfile.holdMinutes * 60_000L).coerceAtLeast(1L)
                    val fraction = (1f - ((until - System.currentTimeMillis()).toFloat() / total)).coerceIn(0f, 1f)
                    items.add(Hold("hold-${e.id}", domainOf(e), source(e, byId), describe(e), e.text ?: reasons(e), fraction, now = "Now"))
                }
                "failed" -> {
                    // buddy got as far as the app and could not finish. The one thing left
                    // is a person doing it there, so he offers to open it (see Apps).
                    val pkg = e.structured["needs_you_in"] ?: continue
                    if (e.id in noted || "open-${e.id}" in dismissed) continue
                    covered.addAll(sources)
                    val label = app?.let { Apps.labelOf(it, pkg) } ?: pkg
                    items.add(
                        HandOver(
                            "open-${e.id}", domainOf(e), label,
                            describe(e) + ": I got stuck.",
                            "This one needs you in ${label}. I'll be here when you're back.",
                        ),
                    )
                }
                "escalated" -> {
                    if (e.id in noted || "esc-${e.id}" in dismissed) continue
                    covered.addAll(sources)
                    val about = sources.firstOrNull()?.let { byId[it] }
                    val draft = e.structured["p_text"]
                    if (draft != null && about != null) {
                        items.add(SuggestedReply("esc-${e.id}", domainOf(e), source(about, byId), about.text?.take(240) ?: "", draft))
                    } else {
                        items.add(Decision("esc-${e.id}", domainOf(e), source(e, byId), describe(e) + "?", e.text ?: reasons(e), accept = "Do it", decline = "Skip"))
                    }
                }
            }
        }
        recent.asSequence()
            .filter { it.kind == EventKind.TRIAGE && it.ts > since }
            .mapNotNull { TriageRecorder.fromEvent(it) }
            .filter { it.klass == TriageClass.ESCALATE && it.eventId !in covered && it.eventId !in noted && "tri-${it.eventId}" !in dismissed }
            .forEach { d ->
                val e = byId[d.eventId] ?: return@forEach
                items.add(
                    Decision(
                        "tri-${e.id}", domainOf(e), source(e, byId),
                        (e.text ?: e.structured.entries.joinToString(" ") { "${it.key}=${it.value}" }).take(160),
                        if (d.urgent) "Marked urgent." else "Needs you; I didn't want to guess.",
                        accept = "Reply", decline = "Later",
                    ),
                )
            }

        val dayStart = java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val handledToday = actions.count { it.structured["state"] == "done" && it.ts >= dayStart }
        val timeline = (actions + recent.filter { it.kind == EventKind.CORRECTION })
            .sortedByDescending { it.ts }
            .take(80)
            .map { e ->
                val state = e.structured["state"]
                // What he did inside an app is done in that app; there is nothing here to undo it with.
                val undoable = e.kind == EventKind.ACTION && state == "done" && e.structured["action"] != Pilot.DRIVE_APP.name && e.id !in superseded && ledger.corrections(e.id).isEmpty()
                TimelineEntry(
                    e.id, fmt.format(Date(e.ts)), domainOf(e), describe(e), e.text ?: reasons(e),
                    when {
                        undoable -> Affordance.UNDO
                        state == "kept" -> Affordance.KEPT
                        else -> null
                    },
                )
            }

        return SurfaceState(
            items = items,
            timeline = timeline,
            brief = (urgent + listOfNotNull(planned?.brief?.spoken ?: brief?.text)).joinToString(" "),
            exchange = exchange,
            handledToday = handledToday,
            upcoming = planned?.brief?.upcoming?.map { it.summary }.orEmpty(),
        )
    }

    private fun note(ledger: Ledger, kind: String, about: String, extra: Map<String, String>) {
        val ts = System.currentTimeMillis()
        ledger.append(
            Event(
                EventId.of(ts, "buddy", "surface", kind, about), ts, "buddy", "surface", EventKind.MEMORY_NOTE, "me", null,
                null, mapOf("kind" to kind, "about" to about, "confidence" to "1.00") + extra, Trust.USER,
            ),
        )
    }

    private fun recommended(options: List<String>, rec: String): String =
        options.firstOrNull { rec.contains(it, ignoreCase = true) } ?: options.firstOrNull() ?: "Yes"

    private fun other(options: List<String>, rec: String): String {
        val r = recommended(options, rec)
        return options.firstOrNull { it != r } ?: "Later"
    }

    private fun reasons(e: Event) = e.structured["reasons"]?.replace('|', ' ')?.replace('_', ' ') ?: ""

    private fun source(e: Event, byId: Map<String, Event>): String {
        val who = e.actor ?: e.structured["target"]
        return listOfNotNull(who, e.sourceApp.takeIf { it != "buddy" }).joinToString(" · ").ifEmpty { "buddy" }
    }

    /** One line for an ACTION event, in the words the timeline uses. */
    private fun describe(e: Event): String {
        val s = e.structured
        val what = when (s["action"]) {
            Actions.SEND_MESSAGE.name -> "Sent a message"
            Actions.NOTIFICATION_REPLY.name -> "Replied"
            Actions.NOTIFICATION_MARK_READ.name -> "Marked as read"
            Actions.NOTIFICATION_DISMISS.name -> "Cleared a notification"
            Actions.ARCHIVE_EMAIL.name -> "Archived an email"
            Actions.LABEL_EMAIL.name -> "Filed an email"
            Actions.REPLY_EMAIL.name -> "Replied to an email"
            Actions.UNSUBSCRIBE_EMAIL.name -> "Unsubscribed"
            Actions.RESPOND_INVITE.name -> "Answered an invite"
            Actions.CREATE_EVENT.name -> "Added to the calendar"
            Actions.SNOOZE.name -> "Snoozed"
            Pilot.DRIVE_APP.name -> s["p_goal"]?.replaceFirstChar { it.uppercase() } ?: "Used an app"
            else -> (s["action"] ?: "did something").replace('_', ' ').replaceFirstChar { it.uppercase() }
        }
        val to = s["target"]?.let { " to $it" } ?: ""
        val text = s["p_text"]?.let { ": “${it.take(80)}”" } ?: ""
        val prefix = when (s["state"]) {
            "held" -> "Holding: "
            "vetoed" -> "Stopped: "
            "escalated" -> "Asked you: "
            // Stopping him is not him failing.
            "failed", "unverified" -> if (s["detail"]?.startsWith("stopped") == true) "You stopped: " else "Couldn't: "
            "undone" -> "Undone: "
            "undo_failed" -> "Couldn't undo: "
            "denied" -> "Refused: "
            else -> ""
        }
        return prefix + what + to + text
    }

    private fun domainOf(e: Event?): SurfaceDomain {
        if (e == null) return SurfaceDomain.HEARD
        e.structured["domain"]?.let { runCatching { Domain.valueOf(it) }.getOrNull() }?.let { return map(it) }
        return when (e.kind) {
            EventKind.MESSAGE -> if (e.channel.contains("mail")) SurfaceDomain.EMAIL else SurfaceDomain.MESSAGES
            EventKind.CALENDAR_CHANGE -> SurfaceDomain.CALENDAR
            EventKind.CALL -> SurfaceDomain.CALLS
            EventKind.UTTERANCE -> SurfaceDomain.HEARD
            EventKind.NOTIFICATION -> guessDomain(e.sourceApp + " " + (e.text ?: ""))
            else -> SurfaceDomain.HEARD
        }
    }

    private fun map(d: Domain): SurfaceDomain = when (d) {
        Domain.MESSAGING, Domain.SOCIAL -> SurfaceDomain.MESSAGES
        Domain.EMAIL -> SurfaceDomain.EMAIL
        Domain.CALENDAR -> SurfaceDomain.CALENDAR
        Domain.MONEY, Domain.SHOPPING -> SurfaceDomain.MONEY
        Domain.TRAVEL -> SurfaceDomain.DELIVERIES
        Domain.CALLS -> SurfaceDomain.CALLS
        Domain.ACCOUNTS, Domain.DEVICE -> SurfaceDomain.HEARD
    }

    private fun guessDomain(text: String): SurfaceDomain {
        val t = text.lowercase()
        return when {
            listOf("mail", "email", "inbox", "unsubscribe").any { it in t } -> SurfaceDomain.EMAIL
            listOf("calendar", "meeting", "invite", "appointment").any { it in t } -> SurfaceDomain.CALENDAR
            listOf("paid", "bill", "bank", "£", "$", "payment", "monzo").any { it in t } -> SurfaceDomain.MONEY
            listOf("parcel", "deliver", "package", "order", "flight", "train").any { it in t } -> SurfaceDomain.DELIVERIES
            listOf("call", "voicemail", "rang").any { it in t } -> SurfaceDomain.CALLS
            listOf("message", "replied", "text", "whatsapp", "sms").any { it in t } -> SurfaceDomain.MESSAGES
            else -> SurfaceDomain.HEARD
        }
    }

    // ---- the creature's mood

    private fun settleMood() {
        val waiting = _state.value.items.isNotEmpty()
        val using = PhoneUse.using.value?.now?.status
        if (forced == null) {
            _mood.value = when {
                using == PilotStatus.ACTING -> Mood.WORKING
                using == PilotStatus.ASKING || waiting && using == null -> Mood.NEEDS_YOU
                else -> Mood.RESTING
            }
        }
        publishLockFace(waiting)
    }

    /**
     * The same answer for the lock screen, which is drawn by SystemUI and so reads it
     * from settings rather than from here (see [LockFace]). Only the settled mood goes
     * out: listening, working and done are what buddy does while someone is looking at
     * him, and nobody is looking at a locked phone.
     *
     * Quiet hours go out only once the ledger is open, because the profile they come from
     * is in credential-encrypted storage. Until then the window from before the reboot
     * stands, which is the right answer on a phone that has not been unlocked since.
     */
    private fun publishLockFace(waiting: Boolean) {
        val context = app ?: return
        if (published != waiting) {
            LockFace.publish(context, waiting)
            published = waiting
        }
        if (_state.value.locked) return
        val limits = Brain.policyProfile.limits
        val quiet = LockFace.Quiet(limits.quietStartHour, limits.quietEndHour)
        if (publishedQuiet != quiet) {
            LockFace.publishQuiet(context, quiet)
            publishedQuiet = quiet
        }
    }

    /** Listened, worked, a short "done", then back to whatever the queue says. */
    private fun flashDone(after: Long) {
        settle?.cancel(false)
        settle = scheduler.submit {
            try {
                if (after > 0) Thread.sleep(after)
                forced = Mood.DONE
                _mood.value = Mood.DONE
                Thread.sleep(DONE_MS)
                forced = null
                settleMood()
            } catch (_: InterruptedException) {
            }
        }
    }

    /** Long enough to see the smile and the tick. */
    private const val DONE_MS = 1_100L

    private val scheduler = Executors.newSingleThreadExecutor { r -> Thread(r, "buddy-surface-mood") }
}
