package buddy.automation

import buddy.perception.capture.CaptureNode
import buddy.perception.capture.CaptureNode.Bounds
import buddy.perception.capture.CaptureSnapshot
import org.junit.jupiter.api.Test
import kotlin.concurrent.thread
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The loop that uses the phone for someone. What is pinned is what it must not do, whatever
 * the model says and whatever is written on the screen: commit them without a yes, type a
 * secret, act on a decision they have already talked over, or go on for ever.
 */
class PilotTest {
    private fun button(text: String, top: Int = 100, hint: String? = null, id: String? = null) =
        CaptureNode(className = "View", text = text.ifEmpty { null }, hint = hint, resourceId = id, bounds = Bounds(0, top, 400, 100))

    private fun look(vararg nodes: CaptureNode) = Look(ByteArray(0), 400, 800, CaptureSnapshot("com.app", null, 1, CaptureNode(children = nodes.toList())))

    private class Phone(var screen: Look?) : Hands {
        val did = ArrayList<String>()
        override fun open(app: String): Boolean { did += "open $app"; return true }
        override fun look() = screen
        /** How many taps miss before one lands. */
        var misses = 0
        override fun tap(x: Int, y: Int): Boolean { did += "tap $x,$y"; return misses-- <= 0 }
        override fun type(x: Int, y: Int, text: String): Boolean { did += "type $text"; return true }
        override fun scroll(down: Boolean): Boolean { did += "scroll"; return true }
        override fun back(): Boolean { did += "back"; return true }
        override fun settle() = Unit
        override fun handOver(): Boolean { did += "hand over"; return true }
        override fun takeBack(): Boolean { did += "take back"; return true }
    }

    /** Plays [moves] in order, then says done. */
    private fun script(vararg moves: Move): Eyes {
        val left = ArrayDeque(moves.toList())
        return Eyes { _, _, _ -> left.removeFirstOrNull() ?: Move(MoveKind.DONE, say = "All done.") }
    }

    private fun tap(label: String, commits: Boolean = false) = Move(MoveKind.TAP, 50, 150, label = label, commits = commits)

    @Test
    fun `a tap that misses is tried again, and three in a row is enough`() {
        val phone = Phone(look(button("Thursday"))).apply { misses = 1 }
        val r = Pilot(phone, script(tap("Thursday"), tap("Thursday"))).run("a table")
        assertTrue(r.ok)
        assertEquals(1, r.trace.count { it == "tapped Thursday" }, "only the one that landed: ${r.trace}")

        val dead = Pilot(Phone(look(button("Thursday"))).apply { misses = 99 }, script(tap("A"), tap("B"), tap("C"), tap("D"))).run("a table")
        assertEquals("input_failed", dead.reason)
    }

    @Test
    fun `letting an app have something is yours to decide, and refusing it is not worth asking`() {
        for (b in listOf("Allow", "ALLOW", "While using the app", "Only this time", "Install")) assertTrue(Guard.commits(tap(b), b), b)
        for (b in listOf("Don't allow", "DON\u2019T ALLOW", "Not now")) assertFalse(Guard.commits(tap(b), b), b)
    }

    @Test
    fun `after a no, he does not think he did it`() {
        val phone = Phone(look(button("Book")))
        lateinit var p: Pilot
        p = Pilot(phone, script(tap("Book", commits = true))) { if (it.status == PilotStatus.ASKING) kotlin.concurrent.thread { p.answer(false) } }
        val r = p.run("a table")
        assertTrue(phone.did.none { it.startsWith("tap") })
        assertTrue(r.trace.none { it.startsWith("tapped") }, r.trace.toString())
    }

    @Test
    fun `it opens, looks, moves and says when it is done`() {
        val phone = Phone(look(button("Thursday")))
        val seen = ArrayList<Glimpse>()
        val r = Pilot(phone, script(Move(MoveKind.OPEN, text = "Resy"), tap("Thursday"), Move(MoveKind.TYPE, 50, 150, "two people")), watch = seen::add).run("a table")
        assertTrue(r.ok)
        assertEquals("All done.", r.say)
        assertEquals(listOf("open Resy", "tap 50,150", "type two people"), phone.did)
        assertEquals(0.125f, seen.last { it.pointerX != null }.pointerX)
        assertEquals(1, seen.last().taps)
        assertEquals(PilotStatus.ENDED, seen.last().status)
    }

    @Test
    fun `a tap that commits waits for a yes`() {
        val phone = Phone(look(button("Place order")))
        lateinit var pilot: Pilot
        var asked: String? = null
        pilot = Pilot(phone, script(tap("Place order").copy(say = "Order the noodles, 14 pounds?"))) {
            if (it.status == PilotStatus.ASKING) { asked = it.question; assertTrue(phone.did.isEmpty()); pilot.answer(true) }
        }
        assertTrue(pilot.run("noodles").ok)
        assertEquals("Order the noodles, 14 pounds?", asked)
        assertEquals(listOf("tap 50,150"), phone.did)
    }

    @Test
    fun `no means no, and he is told`() {
        val phone = Phone(look(button("Send")))
        lateinit var pilot: Pilot
        var told = emptyList<String>()
        val moves = ArrayDeque(listOf(tap("Send")))
        pilot = Pilot(phone, { _, _, h -> told = h.toList(); moves.removeFirstOrNull() ?: Move(MoveKind.DONE) }) { if (it.status == PilotStatus.ASKING) pilot.answer(false) }
        pilot.run("x")
        assertTrue(phone.did.isEmpty())
        assertTrue(told.any { "said no" in it })
    }

    @Test
    fun `the screen's own label decides, not what the model calls it`() {
        // The model says it is tapping "Next" and that it is harmless. The app says otherwise.
        val phone = Phone(look(button("Pay £40.00")))
        var button: String? = null
        val r = Pilot(phone, script(tap("Next").copy(say = "Go to the next page?")), patienceMs = 20) { if (it.status == PilotStatus.ASKING) button = it.button }.run("x")
        assertEquals("Pay £40.00", button, "the person is shown what the button really says")
        assertTrue(phone.did.isEmpty())
        assertEquals("unanswered", r.reason)
    }

    @Test
    fun `and the model can be more careful than the label`() {
        assertTrue(Guard.commits(tap("Done", commits = true), "Done"))
        assertFalse(Guard.commits(tap("Thursday"), "Thursday"))
        assertFalse(Guard.commits(tap("Orders"), "Orders"), "a tab is not a purchase")
        for (word in listOf("Send", "Buy now", "Confirm booking", "Delete", "Checkout", "Accept", "Cancel subscription", "Sign up")) {
            assertTrue(Guard.commits(tap(word), word), word)
        }
    }

    @Test
    fun `a yes is to what was on the screen when it was asked`() {
        val phone = Phone(look(button("Confirm")))
        lateinit var pilot: Pilot
        pilot = Pilot(phone, script(tap("Confirm"))) {
            if (it.status == PilotStatus.ASKING) { phone.screen = look(button("Pay £900")); pilot.answer(true) }
        }
        pilot.run("x")
        assertTrue(phone.did.isEmpty(), "tapped something else: ${phone.did}")
    }

    @Test
    fun `it never types anything secret`() {
        val fields = listOf(
            button("", hint = "Password"), button("", hint = "Card number"), button("", hint = "Code", id = "otp_input"),
            button("Enter your PIN"), button("", hint = "CVV"),
        )
        for (f in fields) {
            val phone = Phone(look(f))
            val r = Pilot(phone, script(Move(MoveKind.TYPE, 50, 150, "hunter2"))).run("log in")
            assertEquals("needs_you", r.reason, "$f")
            assertTrue(phone.did.isEmpty())
        }
        val anywhere = Phone(look(button("", hint = "Notes")))
        assertEquals("needs_you", Pilot(anywhere, script(Move(MoveKind.TYPE, 50, 150, "4242 4242 4242 4242"))).run("x").reason)
    }

    @Test
    fun `typing cannot press send`() {
        val phone = Phone(look(button("", hint = "Message")))
        Pilot(phone, script(Move(MoveKind.TYPE, 50, 150, "hello\n"))).run("x")
        assertEquals("type hello ", phone.did.single())
    }

    @Test
    fun `talking over him drops the move he was about to make`() {
        val phone = Phone(look(button("Thursday")))
        lateinit var pilot: Pilot
        var turn = 0
        pilot = Pilot(phone, { _, _, h ->
            when (turn++) {
                0 -> { pilot.say("Friday, not Thursday"); tap("Thursday") }
                1 -> { assertTrue(h.any { "Friday, not Thursday" in it }); Move(MoveKind.DONE) }
                else -> error("too many")
            }
        })
        pilot.run("x")
        assertTrue(phone.did.isEmpty())
    }

    @Test
    fun `stop stops, even in the middle of a question`() {
        val phone = Phone(look(button("Send")))
        lateinit var pilot: Pilot
        pilot = Pilot(phone, script(tap("Send"))) { if (it.status == PilotStatus.ASKING) pilot.stop() }
        assertEquals("stopped", pilot.run("x").reason)
        assertTrue(phone.did.isEmpty())
    }

    @Test
    fun `taking over hands it across, and handing back carries on`() {
        val phone = Phone(look(button("Thursday")))
        lateinit var pilot: Pilot
        var turn = 0
        pilot = Pilot(phone, { _, _, _ -> if (turn++ == 0) { pilot.takeOver(); tap("Thursday") } else Move(MoveKind.DONE) }) {
            if (it.status == PilotStatus.HANDED) thread { Thread.sleep(20); pilot.carryOn() }
        }
        assertTrue(pilot.run("x").ok)
        assertEquals(listOf("hand over", "take back"), phone.did)
    }

    @Test
    fun `it gives up rather than going on for ever`() {
        val phone = Phone(look(button("Thursday")))
        assertEquals("going_in_circles", Pilot(phone, { _, _, _ -> tap("Thursday") }).run("x").reason)
        var n = 0
        assertEquals("out_of_moves", Pilot(phone, { _, _, _ -> Move(MoveKind.TAP, n++, 150) }, maxMoves = 10).run("x").reason)
        assertEquals("no_eyes", Pilot(phone, { _, _, _ -> null }).run("x").reason)
    }

    @Test
    fun `what is said to him mid-job`() {
        fun of(s: String, at: PilotStatus = PilotStatus.ACTING) = Interjection.of(s, at)
        assertEquals(Interjection.STOP, of("Stop!"))
        assertEquals(Interjection.STOP, of("buddy, never mind"))
        assertEquals(Interjection.TAKE_OVER, of("let me do it"))
        assertEquals(Interjection.YES, of("go ahead", PilotStatus.ASKING))
        assertEquals(Interjection.NO, of("no, don't".replace(",", ""), PilotStatus.ASKING))
        assertEquals(Interjection.NOTE, of("yes"), "a yes to nothing approves nothing")
        assertEquals(Interjection.NOTE, of("yes but make it Friday", PilotStatus.ASKING), "a yes with a condition is not a yes")
        assertEquals(Interjection.CARRY_ON, of("carry on", PilotStatus.HANDED))
    }
}
