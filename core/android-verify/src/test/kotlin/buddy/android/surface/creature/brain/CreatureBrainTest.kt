package buddy.android.surface.creature.brain

import buddy.android.surface.creature.Mood
import buddy.android.surface.creature.rig.Expression
import buddy.android.surface.creature.rig.expression
import buddy.android.surface.creature.rig.isReaction
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

/**
 * The brain's promises: deterministic for a seed, never parked on top of an obstacle while
 * wandering, quick to the card that needs you, always inside the screen when thrown, parked
 * under reduced motion, quick to let reactions go, and asleep after two quiet minutes.
 */
class CreatureBrainTest {

    private val bounds = Rect(0f, 0f, 1080f, 2340f)
    private val radius = 60f
    private val frameMs = 16f

    private fun brain(world: World = World(bounds, radius), seed: Long = 7L, x: Float? = null, y: Float? = null) =
        CreatureBrain(world, seed, x ?: world.bounds.centerX, y ?: (world.bounds.bottom - world.radius))

    private fun CreatureBrain.run(ms: Float, each: (CreatureFrame) -> Unit = {}): CreatureFrame {
        var t = 0f
        var last = tick(0f)
        while (t < ms) {
            last = tick(frameMs)
            each(last)
            t += frameMs
        }
        return last
    }

    @Test
    fun `a slow phone slows him down but never blows him up`() {
        for (slow in listOf(40f, 70f, 100f, 2_000f)) {
            val b = brain()
            b.touch(Touch.Tap(b.x, b.y))
            repeat(600) {
                val f = b.tick(slow)
                assertTrue(listOf(f.x, f.y, f.squashX, f.squashY, f.lean, f.gazeX, f.gazeY).all(Float::isFinite), "frame $it at $slow ms: $f")
            }
            // Leave him be: he comes to rest in his own shape, not pinned flat.
            b.update(World(bounds, radius, reducedMotion = true))
            repeat(60) { b.tick(slow) }
            val f = b.tick(slow)
            assertEquals(1f, f.squashX, 0.05f, "at $slow ms")
            assertEquals(1f, f.squashY, 0.05f, "at $slow ms")
        }
    }

    private fun overlapsAny(f: CreatureFrame, obstacles: List<Rect>) =
        obstacles.firstOrNull { it.overlapsCircle(f.x, f.y, radius) }

    private fun randomObstacles(rng: Random): List<Rect> = List(rng.nextInt(4, 9)) {
        val w = rng.nextInt(120, 500).toFloat()
        val h = rng.nextInt(60, 260).toFloat()
        val l = rng.nextInt(0, (bounds.width - w).toInt()).toFloat()
        val t = rng.nextInt(0, (bounds.height - h).toInt()).toFloat()
        Rect(l, t, l + w, t + h)
    }

    /** A scripted session: moods, a drag and throw, taps, a card. */
    private fun scripted(seed: Long): List<CreatureFrame> {
        val card = Rect(100f, 900f, 980f, 1200f)
        val w = World(bounds, radius, obstacles = listOf(card), anchors = mapOf("card" to card))
        val b = brain(w, seed)
        val out = mutableListOf<CreatureFrame>()
        b.run(30_000f) { out += it }
        b.update(w.copy(mood = Mood.WORKING))
        b.run(20_000f) { out += it }
        b.touch(Touch.Tap(b.x, b.y))
        b.run(3_000f) { out += it }
        b.touch(Touch.Down(b.x, b.y))
        b.touch(Touch.Move(b.x + 40f, b.y - 200f))
        b.run(500f) { out += it }
        b.touch(Touch.Up(2500f, -3000f))
        b.run(8_000f) { out += it }
        b.update(w.copy(mood = Mood.NEEDS_YOU, focusAnchorId = "card"))
        b.run(8_000f) { out += it }
        b.update(w.copy(mood = Mood.RESTING))
        b.run(30_000f) { out += it }
        return out
    }

    @Test
    fun `same seed gives the same frames`() {
        val a = scripted(42L)
        val b = scripted(42L)
        assertEquals(a, b)
        assertNotEquals(a, scripted(43L))
    }

    @Test
    fun `wander never ends a tick overlapping an obstacle`() {
        for (seed in 1L..6L) {
            val rng = Random(seed * 31)
            val obstacles = randomObstacles(rng)
            val b = brain(World(bounds, radius, obstacles = obstacles), seed, rng.nextFloat() * bounds.width, rng.nextFloat() * bounds.height)
            var wanderTicks = 0
            var t = 0f
            val tenMinutes = 600_000f
            while (t < tenMinutes) {
                // Alternate rest and work, and tap off to the side now and then so it never naps.
                if (t % 60_000f < frameMs) {
                    val mood = if ((t / 60_000f).toInt() % 2 == 0) Mood.RESTING else Mood.WORKING
                    b.update(b.world.copy(mood = mood))
                    b.touch(Touch.Tap(-500f, -500f))
                }
                val f = b.tick(frameMs)
                if (f.behaviour == Behaviour.WANDER || f.behaviour == Behaviour.IDLE) {
                    if (f.behaviour == Behaviour.WANDER) wanderTicks++
                    val hit = overlapsAny(f, obstacles)
                    assertEquals(null, hit, "seed $seed at ${t}ms: ${f.behaviour} at (${f.x}, ${f.y}) overlaps $hit")
                }
                t += frameMs
            }
            assertTrue(wanderTicks > 1000, "seed $seed only wandered $wanderTicks ticks")
        }
    }

    @Test
    fun `needs you perches on the card within five seconds`() {
        val card = Rect(140f, 1000f, 940f, 1300f)
        val starts = listOf(60f to 2280f, 540f to 2280f, 1020f to 60f, 540f to 1400f, 100f to 1150f)
        for ((sx, sy) in starts) {
            val w = World(bounds, radius, obstacles = listOf(card), anchors = mapOf("card" to card))
            val b = brain(w, 3L, sx, sy)
            b.tick(frameMs)
            b.update(w.copy(mood = Mood.NEEDS_YOU, focusAnchorId = "card"))
            var t = 0f
            var f = b.tick(0f)
            while (t < 5_000f && f.behaviour != Behaviour.PERCH) {
                f = b.tick(frameMs); t += frameMs
            }
            assertEquals(Behaviour.PERCH, f.behaviour, "from ($sx, $sy): still ${f.behaviour} at (${f.x}, ${f.y})")
            assertTrue(abs(f.y - (card.top - radius)) < 2f, "sits on the top edge: y=${f.y}")
            assertTrue(f.x > card.centerX && f.x <= card.right, "on the top-right corner: x=${f.x}")
            assertEquals(Expression.CURIOUS, f.expression)
            val later = b.run(2_100f)
            assertEquals(Behaviour.PERCH, later.behaviour)
            assertEquals(Expression.NEEDS_YOU, later.expression)
        }
    }

    @Test
    fun `a tossed creature always stays in bounds`() {
        val rng = Random(99)
        for (i in 0 until 40) {
            val obstacles = if (i % 2 == 0) randomObstacles(rng) else emptyList()
            val b = brain(World(bounds, radius, obstacles = obstacles), i.toLong())
            b.run(200f)
            b.touch(Touch.Down(b.x, b.y))
            val fx = rng.nextFloat() * bounds.width
            val fy = rng.nextFloat() * bounds.height
            b.touch(Touch.Move(fx, fy))
            b.run(400f) { assertEquals(Behaviour.HELD, it.behaviour) }
            b.touch(Touch.Up(rng.nextFloat() * 16_000f - 8_000f, rng.nextFloat() * 16_000f - 8_000f))
            var landed = false
            b.run(8_000f) { f ->
                val inner = bounds.inset(radius)
                assertTrue(
                    f.x >= inner.left - 0.01f && f.x <= inner.right + 0.01f && f.y >= inner.top - 0.01f && f.y <= inner.bottom + 0.01f,
                    "toss $i left the bounds: (${f.x}, ${f.y})",
                )
                if (f.behaviour != Behaviour.TOSSED) landed = true
            }
            assertTrue(landed, "toss $i never landed")
        }
    }

    @Test
    fun `a hard toss lands dizzy and squashes`() {
        val b = brain()
        b.run(100f)
        b.touch(Touch.Down(b.x, b.y))
        b.touch(Touch.Move(540f, 600f))
        b.run(500f)
        b.touch(Touch.Up(0f, 5000f))
        var squashed = false
        var dizzy = false
        b.run(6_000f) {
            if (it.squashX > 1.05f && it.squashY < 0.95f) squashed = true
            if (it.expression == Expression.DIZZY) dizzy = true
        }
        assertTrue(squashed, "squashes on landing")
        assertTrue(dizzy, "hard toss ends dizzy")
    }

    @Test
    fun `a toss that lands on a card settles there`() {
        val card = Rect(140f, 1600f, 940f, 1900f)
        val b = brain(World(bounds, radius, obstacles = listOf(card)), 7L, 540f, 1200f)
        b.run(100f)
        b.touch(Touch.Down(b.x, b.y))
        b.touch(Touch.Move(b.x, b.y - 100f))
        b.run(300f)
        b.touch(Touch.Up(0f, 2600f))
        var t = 0f
        var f = b.tick(frameMs)
        while (f.behaviour == Behaviour.TOSSED && t < 6_000f) { f = b.tick(frameMs); t += frameMs }
        assertTrue(t < 3_000f, "took ${t}ms to settle")
        assertTrue(abs(f.y + radius - card.top) < 3f, "sits on the card: y=${f.y}")
        assertEquals(Expression.DIZZY, f.expression)
    }

    @Test
    fun `a crowded card still gets perched on, clear of what is above it`() {
        val headline = Rect(40f, 820f, 1040f, 990f)
        val card = Rect(40f, 1010f, 1040f, 1400f)
        val next = Rect(40f, 1424f, 1040f, 1800f)
        val obstacles = listOf(headline, card, next)
        val w = World(bounds, radius, obstacles = obstacles, anchors = mapOf("card" to card))
        val b = brain(w, 3L)
        b.tick(frameMs)
        b.update(w.copy(mood = Mood.NEEDS_YOU, focusAnchorId = "card"))
        var t = 0f
        var f = b.tick(0f)
        while (t < 5_000f && f.behaviour != Behaviour.PERCH) { f = b.tick(frameMs); t += frameMs }
        assertEquals(Behaviour.PERCH, f.behaviour, "still ${f.behaviour} at (${f.x}, ${f.y})")
        val later = b.run(3_000f)
        assertEquals(Behaviour.PERCH, later.behaviour)
        assertEquals(null, overlapsAny(later, listOf(headline, next)), "perched on top of something else")
        assertTrue(later.x > card.centerX && abs(later.y - card.top) < radius, "on the card's top-right corner: (${later.x}, ${later.y})")
        assertTrue(later.x + radius <= card.right + 0.5f, "hangs past the card: ${later.x}")
    }

    @Test
    fun `reduced motion parks bottom centre and follows the mood`() {
        for (mood in Mood.entries) {
            val w = World(bounds, radius, mood = mood, reducedMotion = true, anchors = mapOf("c" to Rect(0f, 0f, 100f, 100f)), focusAnchorId = "c")
            val b = brain(w, 5L, 100f, 100f)
            b.touch(Touch.Down(b.x, b.y))
            b.touch(Touch.Move(b.x + 300f, b.y - 300f))
            b.run(3_000f) { f ->
                assertEquals(Behaviour.PARKED, f.behaviour)
                assertEquals(bounds.centerX, f.x)
                assertEquals(bounds.bottom - radius, f.y)
                assertEquals(mood.expression(), f.expression)
            }
            assertFalse(b.tick(frameMs).isMoving, "parked is still")
        }
    }

    @Test
    fun `reactions decay within two seconds`() {
        for (seed in 0L until 12L) {
            val b = brain(seed = seed)
            b.run(500f)
            b.touch(Touch.Tap(b.x, b.y))
            val f = b.tick(frameMs)
            assertTrue(f.expression.isReaction && f.expression in setOf(Expression.STARTLED, Expression.GIGGLE, Expression.WINK))
            val after = b.run(2_000f)
            assertEquals(Mood.RESTING.expression(), after.expression, "seed $seed")
        }
        // DIZZY too, counted from the landing.
        val b = brain()
        b.touch(Touch.Down(b.x, b.y))
        b.touch(Touch.Move(540f, 400f))
        b.run(500f)
        b.touch(Touch.Up(0f, 6000f))
        var f = b.tick(frameMs)
        while (f.behaviour == Behaviour.TOSSED) f = b.tick(frameMs)
        assertEquals(Expression.DIZZY, f.expression)
        assertEquals(Expression.RESTING, b.run(2_000f).expression)
    }

    @Test
    fun `naps after two quiet minutes and a tap wakes it`() {
        val b = brain()
        b.run(119_000f) { assertNotEquals(Behaviour.NAP, it.behaviour) }
        val f = b.run(1_500f)
        assertEquals(Behaviour.NAP, f.behaviour)
        assertEquals(Expression.ASLEEP, f.expression)
        b.touch(Touch.Tap(f.x, f.y))
        assertNotEquals(Behaviour.NAP, b.tick(frameMs).behaviour)
    }

    @Test
    fun `moods pick behaviours`() {
        val composer = Rect(40f, 2100f, 1040f, 2300f)
        val w = World(bounds, radius, composerAnchor = composer)
        val b = brain(w, x = 540f, y = 300f)
        b.update(w.copy(mood = Mood.LISTENING))
        val f = b.run(4_000f)
        assertEquals(Behaviour.COME_TO_COMPOSER, f.behaviour)
        assertTrue(abs(f.y - (composer.top - radius)) < 2f && abs(f.x - composer.centerX) < 2f)
        b.update(w.copy(mood = Mood.ASLEEP))
        assertEquals(Behaviour.NAP, b.run(100f).behaviour)
        b.update(w.copy(mood = Mood.RESTING))
        assertEquals(Behaviour.IDLE, b.run(100f).behaviour)
        // Settles to a still frame so the stage can drop its rate.
        var still = false
        b.run(5_000f) { if (!it.isMoving) still = true }
        assertTrue(still)
    }

    @Test
    fun `long press brings it to the composer`() {
        val composer = Rect(40f, 2100f, 1040f, 2300f)
        val b = brain(World(bounds, radius, composerAnchor = composer), x = 540f, y = 300f)
        b.touch(Touch.LongPress(540f, 300f))
        assertEquals(Behaviour.COME_TO_COMPOSER, b.run(500f).behaviour)
    }

    @Test
    fun `brain has no android imports`() {
        val dir = generateSequence(File("").absoluteFile) { it.parentFile }
            .map { File(it, "core/android/src/main/kotlin/buddy/android/surface/creature/brain") }
            .first { it.isDirectory }
        val files = dir.listFiles { f -> f.extension == "kt" }!!
        assertTrue(files.isNotEmpty())
        for (f in files) for (line in f.readLines()) {
            val l = line.trim()
            assertFalse(l.startsWith("import android") || l.startsWith("import androidx"), "${f.name}: $l")
        }
    }

    // ---- a screen with a home spot

    private val spot = Rect(380f, 700f, 700f, 1020f)
    private val homeWorld = World(bounds, radius, home = spot, obstacles = listOf(Rect(200f, 1100f, 880f, 1300f)))

    /** Home is a neighbourhood: he drifts about his spot, and stands on it when there is something to do. */
    private fun CreatureFrame.isHome() = abs(x - spot.centerX) < radius * 0.3f && abs(y - spot.centerY) < radius * 0.3f

    @Test
    fun `it goes home and stays there, whatever the mood`() {
        val b = brain(homeWorld, x = 100f, y = 2200f)
        assertTrue(b.run(4_000f).isHome(), "never got home: ${b.x}, ${b.y}")
        for (mood in listOf(Mood.RESTING, Mood.WORKING, Mood.LISTENING, Mood.DONE, Mood.ASLEEP)) {
            b.update(homeWorld.copy(mood = mood, composerAnchor = Rect(0f, 2100f, 1080f, 2300f)))
            // He may jump for joy, but on the spot.
            b.run(5_000f) { assertTrue(it.isHome() || it.leaping && abs(it.x - spot.centerX) < radius * 0.3f && spot.centerY - it.y in 0f..radius * 0.7f, "$mood: left home for ${it.x}, ${it.y}") }
        }
        assertEquals(Behaviour.NAP, b.behaviour)
        b.update(homeWorld)
        b.touch(Touch.Tap(b.x, b.y))
        b.run(1_000f)
        assertEquals(Behaviour.HOME, b.behaviour, "awake again")
    }

    @Test
    fun `thrown from home it bounces, is dizzy, and comes back`() {
        val b = brain(homeWorld, x = spot.centerX, y = spot.centerY)
        b.run(500f)
        b.touch(Touch.Down(b.x, b.y))
        b.touch(Touch.Move(b.x + 40f, b.y - 100f))
        b.run(300f)
        b.touch(Touch.Up(3000f, -2500f))
        var dizzy = false
        var away = false
        val f = b.run(14_000f) { if (it.expression == Expression.DIZZY) dizzy = true; if (!it.isHome()) away = true }
        assertTrue(away && dizzy, "away $away, dizzy $dizzy")
        assertTrue(f.isHome(), "ended at ${f.x}, ${f.y}")
    }

    @Test
    fun `two quiet minutes at home is a nap there`() {
        val b = brain(homeWorld, x = spot.centerX, y = spot.centerY)
        val f = b.run(CreatureBrain.NAP_AFTER_MS + 2_000f)
        assertEquals(Behaviour.NAP, f.behaviour)
        assertTrue(f.isHome())
    }

    @Test
    fun `it leaves home when the screen no longer has one`() {
        val b = brain(homeWorld, x = spot.centerX, y = spot.centerY)
        b.run(1_000f)
        b.update(World(bounds, radius))
        assertNotEquals(Behaviour.HOME, b.run(100f).behaviour)
    }

    @Test
    fun `it watches what is being typed`() {
        val b = brain(homeWorld, x = spot.centerX, y = spot.centerY)
        b.run(500f)
        b.update(homeWorld.copy(attention = Rect(900f, 2200f, 902f, 2240f)))
        b.run(400f)
        b.run(4_000f) { assertTrue(it.gazeY > 0.7f && it.gazeX > 0.1f, "looked away: ${it.gazeX}, ${it.gazeY}") }
    }

    @Test
    fun `with no room anywhere it sits on top of the composer, not on the words in it`() {
        val composer = Rect(40f, 2100f, 1040f, 2280f)
        val list = Rect(0f, 0f, 1080f, 2060f)
        val b = brain(World(bounds, radius, obstacles = listOf(list, composer), composerAnchor = composer))
        b.run(3_000f) { assertFalse(composer.overlapsCircle(it.x, it.y, radius), "on the composer at ${it.x}, ${it.y}") }
        assertTrue(b.x > composer.centerX)
    }

    // ---- getting about, and noticing things

    @Test
    fun `he leaps between spots, and is never just somewhere else`() {
        val seat = Rect(960f, 120f, 1040f, 200f)
        val b = brain(homeWorld, x = spot.centerX, y = spot.centerY)
        b.run(1_000f)
        var last = b.x to b.y
        var highest = 0f
        var left = false
        // There, half way back, and there again: the spot changes under him in mid-air.
        for ((home, ms) in listOf(seat to 2_000f, spot to 330f, seat to 2_000f)) {
            b.update(homeWorld.copy(home = home))
            b.run(ms) { f ->
                val step = hypot(f.x - last.first, f.y - last.second)
                assertTrue(step < bounds.height * 0.09f, "jumped $step px in a frame")
                highest = maxOf(highest, step)
                last = f.x to f.y
                left = left || f.leaping
            }
        }
        assertTrue(left && highest > 20f, "he never leapt")
        assertTrue(hypot(b.x - seat.centerX, b.y - seat.centerY) < radius, "ended at ${b.x}, ${b.y}")
    }

    @Test
    fun `his eyes go first, then he gathers himself, then he goes`() {
        val b = brain(homeWorld, x = spot.centerX, y = spot.centerY)
        b.run(1_000f)
        val from = b.x to b.y
        b.update(homeWorld.copy(home = Rect(960f, 120f, 1040f, 200f)))
        var looked = -1f
        var crouched = -1f
        var gone = -1f
        var t = 0f
        while (gone < 0f && t < 2_000f) {
            val f = b.tick(frameMs)
            t += frameMs
            if (looked < 0f && f.gazeY < -0.3f) looked = t
            if (crouched < 0f && f.squashX > 1.08f) crouched = t
            if (hypot(f.x - from.first, f.y - from.second) > radius) gone = t
        }
        assertTrue(looked in 0f..crouched && crouched < gone, "looked $looked, crouched $crouched, gone $gone")
        assertTrue(gone < 400f, "a wind-up this long ($gone ms) is a wait")
    }

    @Test
    fun `a hop goes up, whichever way he was drifting`() {
        for (seed in 1L..8L) {
            val b = brain(homeWorld, seed, spot.centerX, spot.centerY)
            b.run(700f + seed * 90f)
            val at = b.x to b.y
            b.cue(Cue.PICKED_UP)
            var up = 0f
            b.run(600f) { f ->
                up = maxOf(up, at.second - f.y)
                assertTrue(abs(f.x - at.first) < radius * 0.35f, "went sideways: ${f.x - at.first}")
            }
            assertTrue(up > radius * 0.1f, "only got $up up")
        }
    }

    @Test
    fun `he rides a card that moves under him`() {
        fun at(top: Float) = Rect(140f, top, 940f, top + 300f).let { World(bounds, radius, listOf(it), mapOf("c" to it), Mood.NEEDS_YOU, "c") }
        val b = brain(at(2000f))
        b.run(3_000f)
        assertEquals(Behaviour.PERCH, b.behaviour)
        var top = 2000f
        while (top > 1200f) {
            top -= 30f
            b.update(at(top))
            val f = b.tick(frameMs)
            assertEquals(Behaviour.PERCH, f.behaviour)
            assertTrue(abs(f.y - (top - radius)) < 2f, "came off it at $top: ${f.y}")
        }
    }

    @Test
    fun `a press lands on the thing, wherever he was`() {
        val near = brain(homeWorld, x = spot.centerX, y = spot.centerY).apply { update(homeWorld.copy(mood = Mood.WORKING)); run(500f) }
        near.cue(Cue.STOMP)
        assertEquals(1, near.run(900f).landings - 0)
        val far = brain(homeWorld, x = spot.centerX, y = spot.centerY).apply { update(homeWorld.copy(mood = Mood.WORKING)); run(500f) }
        far.update(homeWorld.copy(mood = Mood.WORKING, home = Rect(100f, 1900f, 120f, 1920f)))
        far.cue(Cue.STOMP)
        assertEquals(1, far.run(900f).landings, "the landing is the press; there is not another after it")
    }

    @Test
    fun `he fidgets now and then, more when he is pleased, and not at all late at night`() {
        /** Leaps and faces in twenty seconds of nothing happening, over a few of him. */
        fun fidgets(w: World, pleased: Boolean): Int = (1L..12L).sumOf { seed ->
            val b = brain(w, seed, spot.centerX, spot.centerY)
            if (pleased) { b.update(w.copy(mood = Mood.DONE)); b.run(1_000f); b.update(w); b.run(200f) }
            var n = 0
            var was = false
            b.run(20_000f) { f ->
                val now = f.leaping || f.expression.isReaction
                if (now && !was) n++
                was = now
            }
            n
        }
        val plain = fidgets(homeWorld, pleased = false)
        val pleased = fidgets(homeWorld, pleased = true)
        assertTrue(plain in 4..24, "$plain: stillness is most of it, but not all")
        assertTrue(pleased > plain * 1.5, "$pleased pleased, $plain plain")
        assertEquals(0, fidgets(homeWorld.copy(drowsy = 1f), pleased = false))
    }

    @Test
    fun `late at night his lids are heavy and he is asleep sooner, but he wakes for you`() {
        val late = homeWorld.copy(drowsy = 1f)
        val b = brain(late, x = spot.centerX, y = spot.centerY)
        assertTrue(b.run(3_000f).lid > 0.3f)
        assertEquals(0f, brain(homeWorld, x = spot.centerX, y = spot.centerY).run(3_000f).lid)
        assertEquals(Behaviour.NAP, b.run(CreatureBrain.NAP_LATE_MS).behaviour)
        b.cue(Cue.PICKED_UP)
        val f = b.run(300f)
        assertEquals(Behaviour.HOME, f.behaviour)
        b.update(late.copy(mood = Mood.LISTENING))
        assertEquals(0f, b.run(200f).lid, "he doesn't nod off while you are talking")
    }

    @Test
    fun `asleep, he still comes along when the screen changes`() {
        val b = brain(homeWorld, x = spot.centerX, y = spot.centerY)
        b.run(CreatureBrain.NAP_AFTER_MS + 2_000f)
        assertEquals(Behaviour.NAP, b.behaviour)
        val seat = Rect(960f, 120f, 1040f, 200f)
        b.update(homeWorld.copy(home = seat))
        b.run(2_000f)
        assertTrue(hypot(b.x - seat.centerX, b.y - seat.centerY) < radius)
    }

    @Test
    fun `he sways with a scroll and settles when it stops`() {
        val b = brain(homeWorld, x = spot.centerX, y = spot.centerY)
        b.run(500f)
        var most = 0f
        repeat(20) { b.scrolled(-25f); most = maxOf(most, abs(b.tick(frameMs).lean)) }
        assertTrue(most > 4f, "hardly moved: $most")
        b.scrollEnded()
        assertTrue(abs(b.run(1_200f).lean) < 1.5f)
    }

    @Test
    fun `nothing startles someone who has turned animations off`() {
        val still = homeWorld.copy(reducedMotion = true)
        val b = brain(still, x = spot.centerX, y = spot.centerY)
        b.run(100f)
        for (c in Cue.entries) b.cue(c)
        b.scrolled(-400f)
        b.scrollEnded()
        b.update(still.copy(mood = Mood.DONE))
        b.run(1_000f) { f ->
            assertEquals(spot.centerX to spot.centerY, f.x to f.y)
            assertFalse(f.leaping)
            assertEquals(1f, f.squashX)
        }
    }
}
