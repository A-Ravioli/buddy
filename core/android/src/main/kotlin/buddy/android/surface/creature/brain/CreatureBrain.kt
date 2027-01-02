package buddy.android.surface.creature.brain

import buddy.android.surface.creature.Mood
import buddy.android.surface.creature.rig.Expression
import buddy.android.surface.creature.rig.expression
import buddy.android.surface.creature.rig.reactionMs
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * The creature's brain: a state machine over [Behaviour] with steering for walking and a
 * small physics step for being held and thrown. Pure Kotlin and deterministic: the same
 * [seed], the same [World] updates, touches and tick lengths give the same frames.
 *
 * The stage feeds it [update] (screen layout and mood), [touch] (gestures) and [tick]
 * (once per frame), and draws the [CreatureFrame] it returns.
 *
 * Promises the tests pin: outside HELD the body never ends a tick overlapping an obstacle,
 * the body always stays inside the bounds, NEEDS_YOU reaches its card quickly, reactions
 * decay within two seconds, a screen with a home spot gets it back there, it never does the
 * same idle thing twice running, and two minutes with nothing happening puts it to sleep
 * (sooner when it is late).
 */
class CreatureBrain(
    world: World,
    seed: Long = 0L,
    startX: Float = world.bounds.centerX,
    startY: Float = world.bounds.bottom - world.radius,
) {
    private val rng = Random(seed)

    var world: World = world
        private set

    var x: Float = startX
        private set
    var y: Float = startY
        private set
    private var vx = 0f
    private var vy = 0f

    var behaviour: Behaviour = Behaviour.IDLE
        private set
    private var behaviourMs = 0f

    // Idle
    private enum class IdleActivity { LOOK, SIT, PEEK }
    private var activity = IdleActivity.LOOK
    private var dwellMs = 0f
    private var glanceMs = 0f
    private var hopMs = 2500f
    /** The little things he does for no reason but how he feels. */
    private enum class Moment { BOUNCE, STRETCH, WONDER, GIGGLE, WINK, HOP, SWEEP, YAWN }
    private var lastMoment: Moment? = null
    private var sweepMs = 0f
    private var yawnMs = 0f
    /** How long he goes on being pleased with himself after finishing something. */
    private var joyMs = 0f
    private var driftX = 0f
    private var driftY = 0f
    private var driftMs = 0f

    // Walking
    private var tx = 0f
    private var ty = 0f
    private var sideSign = 1f
    private var stuckMs = 0f
    /** On his way through the air to a spot, a card or the composer, over whatever is between. */
    private var leap: Leap? = null
    private var goalX = 0f
    private var goalY = 0f
    private var landings = 0
    private var stomping = false

    // Face
    private var gazeX = 0f
    private var gazeY = 0f
    private var gazeTx = 0f
    private var gazeTy = 0f
    private var lean = 0f
    private var squash = 0f
    private var squashVel = 0f
    private var reaction: Expression? = null
    private var reactionLeftMs = 0f
    /** Something worth a look, ahead of whatever his eyes were doing. */
    private var noticeMs = 0f
    private var noticeX = 0f
    private var noticeY = 0f
    /** How fast the screen is scrolling past him, px/s. */
    private var scroll = 0f

    // Touch
    private enum class Pending { NONE, GRAB, FOLLOW }
    private var pending = Pending.NONE
    private var downX = 0f
    private var downY = 0f
    private var fingerX = 0f
    private var fingerY = 0f
    private var summonedMs = 0f

    // Toss
    private var tossSpeed = 0f
    private var settleMs = 0f
    private var grounded = false

    // Mood bookkeeping
    private var lastMood = world.mood
    private var lastFocus = world.focusAnchorId
    /** Time since anything happened: a touch or a mood change. Two minutes of it is a nap. */
    var quietMs: Float = 0f
        private set

    private val r get() = world.radius
    private val inner get() = world.bounds.inset(world.radius)

    init {
        x = inner.clampX(x)
        y = inner.clampY(y)
        if (world.home == null) ensureFree()
        enterIdle()
    }

    /** New layout or mood. Safe to call every frame. */
    fun update(next: World) {
        // A finger anywhere, or more words, is something happening.
        if (next.attention != world.attention) quietMs = 0f
        world = next
        if (next.mood != lastMood || next.focusAnchorId != lastFocus) {
            if (next.mood == Mood.DONE && lastMood != Mood.DONE) {
                joyMs = JOY_MS
                if (!next.reducedMotion) hop(0.34f)
            }
            // The next card is somewhere else to be.
            if (next.focusAnchorId != lastFocus && behaviour == Behaviour.PERCH) enter(Behaviour.GO_TO)
            lastMood = next.mood
            lastFocus = next.focusAnchorId
            quietMs = 0f
        }
    }

    /** He is somewhere else now: come back from over another app, say, to be where he was there. */
    fun appear(atX: Float, atY: Float) {
        x = atX; y = atY
        vx = 0f; vy = 0f
        enterIdle()
        quietMs = 0f
    }

    /** Something happened. He does something about it, unless he is in someone's hand. */
    fun cue(cue: Cue) {
        quietMs = 0f
        if (world.reducedMotion || touchOwned) return
        when (cue) {
            Cue.PICKED_UP -> {
                if (behaviour == Behaviour.NAP) { react(Expression.STARTLED); enterIdle() } else notice(0f, 0f, 1500f)
                hop(0.2f)
            }
            Cue.INCOMING -> { notice(0f, -1f, 1700f); squashVel -= 2f }
            Cue.STOMP -> stomping = true
            Cue.GULP -> { notice(0f, 0.9f, 260f); squashVel += 3.4f; if (reaction == null) react(Expression.PROUD) }
        }
    }

    /** The screen scrolled [dy] px under him. He sways with it, and watches it go by. */
    fun scrolled(dy: Float) {
        quietMs = 0f
        if (world.reducedMotion || touchOwned || dy == 0f) return
        scroll = (scroll + dy * SCROLL_GAIN).coerceIn(-SCROLL_MAX, SCROLL_MAX)
        if (world.attention == null) notice(if (x > world.bounds.centerX) -0.6f else 0.6f, if (y < world.bounds.centerY) 0.8f else -0.8f, 350f)
    }

    /** The screen ran out of anything to scroll: he feels the stop. */
    fun scrollEnded() {
        if (abs(scroll) < SCROLL_MAX * 0.3f) return
        squashVel += if (world.reducedMotion) 0f else 2.2f * abs(scroll) / SCROLL_MAX
        scroll = -scroll * 0.3f
    }

    private fun notice(gx: Float, gy: Float, ms: Float) {
        noticeX = gx; noticeY = gy; noticeMs = ms
    }

    /** Up on the spot, [height] radii. */
    private fun hop(height: Float) {
        if (leap == null && behaviour == Behaviour.HOME) leap = Leap.hop(x, y, r * height, r).also { goalX = x; goalY = y }
    }

    fun touch(event: Touch) {
        quietMs = 0f
        when (event) {
            is Touch.Down -> {
                downX = event.x; downY = event.y
                fingerX = event.x; fingerY = event.y
                pending = if (onCreature(event.x, event.y)) Pending.GRAB else Pending.FOLLOW
            }
            is Touch.Move -> {
                fingerX = event.x; fingerY = event.y
                val dragged = hypot(event.x - downX, event.y - downY) > TOUCH_SLOP
                if (behaviour != Behaviour.HELD && behaviour != Behaviour.FOLLOW_FINGER && dragged) {
                    when (pending) {
                        Pending.GRAB -> if (!world.reducedMotion) enter(Behaviour.HELD)
                        Pending.FOLLOW -> if (!world.reducedMotion) enter(Behaviour.FOLLOW_FINGER)
                        Pending.NONE -> Unit
                    }
                }
            }
            is Touch.Up -> {
                pending = Pending.NONE
                when (behaviour) {
                    Behaviour.HELD -> {
                        val v = clampSpeed(event.vx, event.vy, MAX_TOSS_SPEED)
                        vx = v.first; vy = v.second
                        tossSpeed = hypot(vx, vy)
                        enter(Behaviour.TOSSED)
                    }
                    Behaviour.FOLLOW_FINGER -> enterIdle()
                    else -> Unit
                }
            }
            is Touch.Tap -> {
                pending = Pending.NONE
                if (onCreature(event.x, event.y)) {
                    if (behaviour == Behaviour.NAP) enterIdle()
                    react(TAP_REACTIONS[rng.nextInt(TAP_REACTIONS.size)])
                    squashVel += 2.5f
                } else {
                    lookAt(event.x, event.y)
                    glanceMs = 1200f
                }
            }
            is Touch.LongPress -> {
                pending = Pending.NONE
                if (onCreature(event.x, event.y) && behaviour != Behaviour.HELD) summonedMs = SUMMON_MS
            }
        }
    }

    fun tick(dtMs: Float): CreatureFrame {
        val dt = dtMs.coerceIn(0f, MAX_DT_MS)
        if (dt > 0f) {
            quietMs += dt
            behaviourMs += dt
            if (reactionLeftMs > 0f) {
                reactionLeftMs -= dt
                if (reactionLeftMs <= 0f) reaction = null
            }
            joyMs = max(0f, joyMs - dt)
            if (world.mood == Mood.LISTENING) summonedMs = 0f else summonedMs = max(0f, summonedMs - dt)

            if (world.reducedMotion) park() else decide()
            // In small steps, however long the frame took: a stiff spring given one big step
            // gains on every swing, and on a stuttering phone that ends with him gone.
            var left = dt
            while (left > 0f) {
                val h = min(left, SUBSTEP_MS)
                if (!world.reducedMotion) step(h / 1000f)
                animateFace(h / 1000f)
                left -= h
            }
        }
        return frame()
    }

    // ---- decisions -------------------------------------------------------------------

    private val touchOwned get() = behaviour == Behaviour.HELD || behaviour == Behaviour.TOSSED ||
        behaviour == Behaviour.FOLLOW_FINGER

    private fun decide() {
        if (touchOwned) return
        if (behaviour == Behaviour.PARKED) enterIdle()
        // Perched is the one place it may touch something: its own card (and see perchPoint).
        // In the air it is over things, and a spot of its own is its own.
        if (leap == null && world.home == null && behaviour != Behaviour.PERCH) ensureFree()
        val mood = world.mood
        val focus = world.focusAnchorId?.let { world.anchors[it] }
        // A screen with a home spot keeps it there: it listens, works and naps in place. A
        // throw still throws it; it comes back once it has got over the landing.
        if (world.home != null) {
            when {
                reaction == Expression.DIZZY || behaviour == Behaviour.HOME -> Unit
                behaviour == Behaviour.NAP && napping && atHome -> Unit
                else -> enter(Behaviour.HOME)
            }
            if (behaviour == Behaviour.HOME && napping && atHome && leap == null) enter(Behaviour.NAP)
            return
        }
        if (behaviour == Behaviour.HOME) enterIdle()
        when {
            mood == Mood.LISTENING || summonedMs > 0f ->
                if (behaviour != Behaviour.COME_TO_COMPOSER) enter(Behaviour.COME_TO_COMPOSER)
            mood == Mood.NEEDS_YOU && focus != null ->
                if (behaviour != Behaviour.GO_TO && behaviour != Behaviour.PERCH) enter(Behaviour.GO_TO)
            mood == Mood.ASLEEP -> if (behaviour != Behaviour.NAP) enter(Behaviour.NAP)
            else -> when (behaviour) {
                Behaviour.GO_TO, Behaviour.PERCH, Behaviour.COME_TO_COMPOSER -> enterIdle()
                Behaviour.NAP -> if (quietMs < NAP_AFTER_MS) enterIdle()
                else -> if (quietMs >= NAP_AFTER_MS && mood == Mood.RESTING) enter(Behaviour.NAP)
            }
        }
    }

    private val napping get() = world.mood == Mood.ASLEEP || (world.mood == Mood.RESTING && quietMs >= NAP_AFTER_MS + (NAP_LATE_MS - NAP_AFTER_MS) * world.drowsy)

    private val atHome get() = world.home?.let { hypot(it.centerX - x, it.centerY - y) < r } ?: false

    private fun enter(b: Behaviour) {
        behaviour = b
        behaviourMs = 0f
        stuckMs = 0f
        leap = null
        when (b) {
            Behaviour.TOSSED -> { settleMs = 0f; grounded = false }
            Behaviour.HELD -> { reaction = null; reactionLeftMs = 0f }
            else -> Unit
        }
    }

    private fun enterIdle() {
        enter(Behaviour.IDLE)
        val working = world.mood == Mood.WORKING
        dwellMs = if (working) rng.range(1500f, 4000f) else rng.range(8000f, 20000f)
        activity = when {
            nearEdge() -> IdleActivity.PEEK
            rng.nextFloat() < 0.35f -> IdleActivity.SIT
            else -> IdleActivity.LOOK
        }
        glanceMs = 0f
    }

    private fun react(e: Expression) {
        reaction = e
        reactionLeftMs = min(e.reactionMs.toFloat(), MAX_REACTION_MS)
    }

    // ---- per-behaviour steps (h in seconds) -------------------------------------------

    private fun step(h: Float) {
        when (behaviour) {
            Behaviour.IDLE -> idle(h)
            Behaviour.WANDER -> wander(h)
            Behaviour.HOME -> home(h)
            Behaviour.NAP -> brake(h)
            Behaviour.GO_TO -> goTo(h)
            Behaviour.PERCH -> perch(h)
            Behaviour.FOLLOW_FINGER -> follow(h)
            Behaviour.HELD -> held(h)
            Behaviour.TOSSED -> tossed(h)
            Behaviour.COME_TO_COMPOSER -> composer(h)
            Behaviour.PARKED -> Unit
        }
    }

    private fun idle(h: Float) {
        brake(h)
        dwellMs -= h * 1000f
        if (world.mood == Mood.WORKING) {
            hopMs -= h * 1000f
            if (hopMs <= 0f) { squashVel += 1.6f; hopMs = rng.range(500f, 1100f) }
        }
        if (dwellMs <= 0f) {
            if (pickWanderTarget()) enter(Behaviour.WANDER) else enterIdle()
        }
    }

    private fun wander(h: Float) {
        val speed = if (world.mood == Mood.WORKING) WORK_SPEED else WANDER_SPEED
        val arrived = walkTo(tx, ty, speed, h, avoid = true)
        if (arrived || stuckMs > STUCK_MS || behaviourMs > WANDER_MAX_MS) enterIdle()
    }

    private fun goTo(h: Float) {
        val anchor = focusRect() ?: return enterIdle()
        val (px, py) = perchPoint(anchor)
        if (travel(px, py, h)) {
            enter(Behaviour.PERCH)
            react(Expression.CURIOUS)
        }
    }

    private fun home(h: Float) {
        val spot = world.home ?: return
        val idle = world.mood == Mood.RESTING && world.attention == null
        if (!idle) { driftX = 0f; driftY = 0f }
        val gx = spot.centerX + driftX * r
        val gy = spot.centerY + driftY * r
        val far = hypot(gx - x, gy - y)
        if (stomping && leap == null && far <= r * STEP) { stomping = false; hop(0.5f) }
        when {
            leap != null || far > r * STEP -> travel(gx, gy, h)
            idle -> {
                // Floating, not walking: he eases towards wherever he is drifting.
                val k = 1f - exp(-h / (DRIFT_TAU_S * (1f + world.drowsy)))
                x = inner.clampX(x + (gx - x) * k); y = inner.clampY(y + (gy - y) * k)
                vx = 0f; vy = 0f
            }
            else -> travel(gx, gy, h)
        }
        if (!idle) return
        driftMs -= h * 1000f
        if (driftMs <= 0f) {
            driftX = rng.range(-DRIFT, DRIFT); driftY = rng.range(-DRIFT, DRIFT)
            driftMs = rng.range(2500f, 6000f) * (1f + world.drowsy)
        }
        // And every so often he does something, for no reason but how he feels.
        hopMs -= h * 1000f
        if (hopMs <= 0f && leap == null) moment()
    }

    /** One small thing, in keeping with how he is, and never the one he did last. */
    private fun moment() {
        val pleased = joyMs > 0f
        val late = world.drowsy > 0.5f
        hopMs = (if (pleased) rng.range(2500f, 5500f) else rng.range(6000f, 15_000f)) * (1f + world.drowsy)
        fun weight(m: Moment): Int = when (m) {
            lastMoment -> 0
            Moment.YAWN -> if (late) 6 else 0
            Moment.STRETCH -> if (late) 3 else 2
            Moment.SWEEP -> if (late) 2 else 4
            Moment.WONDER -> if (late) 0 else 3
            Moment.BOUNCE -> if (late) 0 else if (pleased) 4 else 2
            Moment.HOP -> if (late) 0 else if (pleased) 5 else 1
            Moment.GIGGLE -> if (late) 0 else if (pleased) 4 else 1
            Moment.WINK -> if (late) 0 else if (pleased) 2 else 1
        }
        var pick = rng.nextInt(Moment.entries.sumOf(::weight))
        val m = Moment.entries.first { pick -= weight(it); pick < 0 }
        lastMoment = m
        when (m) {
            Moment.BOUNCE -> squashVel -= 1.6f
            Moment.STRETCH -> squashVel += 2.2f
            Moment.WONDER -> react(Expression.CURIOUS)
            Moment.GIGGLE -> { react(Expression.GIGGLE); squashVel -= 1.2f }
            Moment.WINK -> { notice(0f, 0f, 1200f); react(Expression.WINK) }
            Moment.HOP -> hop(0.24f)
            Moment.SWEEP -> sweepMs = SWEEP_MS
            Moment.YAWN -> yawnMs = YAWN_MS
        }
    }

    private fun perch(h: Float) {
        val anchor = focusRect() ?: return enterIdle()
        val (px, py) = perchPoint(anchor)
        // He is on it, so when it moves he moves; only somewhere else altogether is a journey.
        if (hypot(px - x, py - y) > r * RIDE) return enter(Behaviour.GO_TO)
        x = px; y = py
        vx = 0f; vy = 0f
    }

    private fun composer(h: Float) {
        val c = world.composerAnchor
        val (cx, cy) = if (c != null) c.centerX to c.top - r - CONTACT_GAP else world.bounds.centerX to inner.bottom
        travel(cx, cy, h)
    }

    /**
     * To (gx, gy), and true once there. A step is a shuffle; anything more is a [Leap], over
     * whatever is between. If where he is going changes altogether on the way, he goes there
     * from where he is, without stopping to gather himself again.
     */
    private fun travel(gx: Float, gy: Float, h: Float): Boolean {
        val toX = inner.clampX(gx)
        val toY = inner.clampY(gy)
        var l = leap
        if (l == null) {
            val d = hypot(toX - x, toY - y)
            if (d < ARRIVE_PX) {
                x = toX; y = toY; vx = 0f; vy = 0f
                return true
            }
            if (d <= r * STEP) {
                val k = 1f - exp(-h / STEP_TAU_S)
                vx = (toX - x) * k / h; vy = (toY - y) * k / h
                x += (toX - x) * k; y += (toY - y) * k
                return false
            }
            l = launch(toX, toY, running = false)
        } else if (l.phase != Leap.Phase.LANDED && hypot(toX - goalX, toY - goalY) > r) {
            l = launch(toX, toY, running = l.phase == Leap.Phase.AIR)
        }
        goalX = toX; goalY = toY
        l.step(h * 1000f, toX, toY)
        x = inner.clampX(l.x); y = inner.clampY(l.y)
        vx = l.vx; vy = l.vy
        if (l.phase != Leap.Phase.LANDED) return false
        // Down. He gives in proportion to how hard he came, and a stomp is him meaning it.
        val hard = (hypot(vx, vy) / (world.bounds.height * 2.2f)).coerceIn(0.35f, 1f)
        squash = if (stomping) 0.3f else 0.06f + 0.16f * hard
        squashVel = 0f
        stomping = false
        leap = null
        x = toX; y = toY; vx = 0f; vy = 0f
        landings++
        return true
    }

    private fun launch(toX: Float, toY: Float, running: Boolean): Leap {
        // Straight up or down, he swings out through the middle of the screen rather than along its edge.
        val side = if (x + toX < world.bounds.centerX * 2f) 1f else -1f
        return Leap.to(x, y, toX, toY, r, world.bounds.height, side, running).also { leap = it }
    }

    private fun follow(h: Float) {
        val d = hypot(fingerX - x, fingerY - y)
        if (d > r * 1.5f) walkTo(fingerX, fingerY, FOLLOW_SPEED, h, avoid = false) else brake(h)
    }

    private fun held(h: Float) {
        val targetX = fingerX
        val targetY = fingerY + r * DANGLE
        val ax = HELD_K * (targetX - x) - HELD_C * vx
        val ay = HELD_K * (targetY - y) - HELD_C * vy + GRAVITY * 0.15f
        vx += ax * h; vy += ay * h
        x += vx * h; y += vy * h
        keepInBounds(bounce = false)
    }

    private fun tossed(h: Float) {
        grounded = false
        vy += GRAVITY * h
        val drag = exp(-AIR_DRAG * h)
        vx *= drag; vy *= drag
        x += vx * h; y += vy * h
        keepInBounds(bounce = true)
        for (o in world.obstacles) collide(o)
        keepInBounds(bounce = true)
        // Resting on top of something: collide() leaves a contact gap, so the body only
        // touches every few substeps and gravity builds speed in between. Sit it on the top
        // and count it as on the ground, or a landing on a card or the composer never settles.
        if (abs(vy) < SETTLE_SPEED * 2f) {
            world.obstacles.firstOrNull { restingOn(it) }?.let { o ->
                grounded = true
                y = o.top - r - CONTACT_GAP
                vy = 0f
            }
        }
        if (grounded) vx *= exp(-FLOOR_FRICTION * h)
        val speed = hypot(vx, vy)
        settleMs = if (grounded && speed < SETTLE_SPEED) settleMs + h * 1000f else 0f
        if (settleMs > SETTLE_MS || behaviourMs > TOSS_MAX_MS) {
            vx = 0f; vy = 0f
            if (tossSpeed > HARD_TOSS) react(Expression.DIZZY)
            enterIdle()
            dwellMs = min(dwellMs, 3000f)
        }
    }

    private fun park() {
        if (behaviour != Behaviour.PARKED) enter(Behaviour.PARKED)
        pending = Pending.NONE
        x = inner.clampX(world.home?.centerX ?: world.bounds.centerX)
        y = inner.clampY(world.home?.centerY ?: (world.bounds.bottom - r))
        vx = 0f; vy = 0f
        lean = 0f
        reaction = null
    }

    // ---- steering ----------------------------------------------------------------------

    private fun brake(h: Float) {
        val k = exp(-BRAKE * h)
        vx *= k; vy *= k
        if (abs(vx) < 0.5f && abs(vy) < 0.5f) { vx = 0f; vy = 0f; return }
        tryMove(vx * h, vy * h)
    }

    /**
     * Steers toward (gx, gy) with arrival; returns true once there. Obstacles are walked
     * round by rotating the step until it is free (sticking to one side so it slides along
     * a wall instead of dithering), and [avoid] adds a soft push away from nearby obstacles
     * and edges so a wander keeps its distance.
     */
    private fun walkTo(gx: Float, gy: Float, speed: Float, h: Float, avoid: Boolean): Boolean {
        val goalX = inner.clampX(gx)
        val goalY = inner.clampY(gy)
        val dx = goalX - x
        val dy = goalY - y
        val dist = hypot(dx, dy)
        if (dist < ARRIVE_PX) {
            if (isFree(goalX, goalY)) { x = goalX; y = goalY }
            vx = 0f; vy = 0f
            return true
        }
        val slow = min(1f, dist / max(1f, speed * ARRIVE_S))
        var dvx = dx / dist * speed * slow
        var dvy = dy / dist * speed * slow
        if (avoid) {
            val (ax, ay) = repulsion()
            dvx += ax * speed; dvy += ay * speed
        }
        val blend = 1f - exp(-h / STEER_TAU_S)
        vx += (dvx - vx) * blend
        vy += (dvy - vy) * blend
        val before = hypot(goalX - x, goalY - y)
        // Never overshoot the goal in one step.
        val stepLen = hypot(vx * h, vy * h)
        val scale = if (stepLen > before) before / stepLen else 1f
        tryMove(vx * h * scale, vy * h * scale)
        val after = hypot(goalX - x, goalY - y)
        // Stuck unless it made a quarter of the progress it asked for: pressed against a card
        // it jitters by fractions of a pixel, which must not count as getting anywhere.
        stuckMs = if (before - after < speed * slow * h * 0.25f) stuckMs + h * 1000f else 0f
        return after < ARRIVE_PX
    }

    /** Moves by (sx, sy), or the nearest free rotation of it; stops dead if nothing is free. */
    private fun tryMove(sx: Float, sy: Float) {
        val len = hypot(sx, sy)
        if (len < 1e-4f) return
        for (deg in floatArrayOf(0f, 35f, 70f, 105f, 140f)) {
            for (sign in if (deg == 0f) floatArrayOf(1f) else floatArrayOf(sideSign, -sideSign)) {
                val a = deg * sign * DEG
                val rx = sx * cos(a) - sy * sin(a)
                val ry = sx * sin(a) + sy * cos(a)
                val nx = inner.clampX(x + rx)
                val ny = inner.clampY(y + ry)
                if (isFree(nx, ny)) {
                    if (deg != 0f) {
                        sideSign = sign
                        val f = 1f / max(1e-4f, len)
                        val sp = hypot(vx, vy)
                        vx = rx * f * sp; vy = ry * f * sp
                    }
                    x = nx; y = ny
                    return
                }
            }
        }
        vx = 0f; vy = 0f
    }

    /** A unit-ish push away from obstacles and edges within one radius of clearance. */
    private fun repulsion(): Pair<Float, Float> {
        var ax = 0f
        var ay = 0f
        val reach = r
        for (o in world.obstacles) {
            val cx = o.clampX(x)
            val cy = o.clampY(y)
            val d = hypot(x - cx, y - cy) - r
            if (d in 0f..reach) {
                val n = max(1e-3f, hypot(x - cx, y - cy))
                val w = (1f - d / reach) * 0.6f
                ax += (x - cx) / n * w; ay += (y - cy) / n * w
            }
        }
        val b = inner
        if (x - b.left < reach) ax += (1f - (x - b.left) / reach) * 0.4f
        if (b.right - x < reach) ax -= (1f - (b.right - x) / reach) * 0.4f
        if (y - b.top < reach) ay += (1f - (y - b.top) / reach) * 0.4f
        if (b.bottom - y < reach) ay -= (1f - (b.bottom - y) / reach) * 0.4f
        return ax to ay
    }

    private fun pickWanderTarget(): Boolean {
        val b = inner
        val peek = world.mood != Mood.WORKING && rng.nextFloat() < PEEK_CHANCE
        repeat(TARGET_TRIES) {
            val px = if (peek) (if (rng.nextBoolean()) b.left else b.right) else rng.range(b.left, b.right)
            val py = rng.range(b.top, b.bottom)
            if (isFree(px, py, clearance = r * 0.25f) && hypot(px - x, py - y) > r) {
                tx = px; ty = py
                return true
            }
        }
        return false
    }

    // ---- geometry ----------------------------------------------------------------------

    private fun isFree(px: Float, py: Float, clearance: Float = 0f): Boolean =
        world.obstacles.none { it.overlapsCircle(px, py, r + clearance) }

    /** If the body overlaps something (the layout changed under it), moves it to the nearest free spot. */
    private fun ensureFree() {
        if (isFree(x, y)) return
        val b = inner
        var ring = r * 0.25f
        val far = hypot(world.bounds.width, world.bounds.height)
        while (ring < far) {
            val n = max(12, (2f * PI.toFloat() * ring / (r * 0.25f)).toInt().coerceAtMost(96))
            for (i in 0 until n) {
                val a = i * 2f * PI.toFloat() / n
                val px = b.clampX(x + ring * cos(a))
                val py = b.clampY(y + ring * sin(a))
                if (isFree(px, py)) { x = px; y = py; vx = 0f; vy = 0f; return }
            }
            ring += r * 0.25f
        }
        // A screen full of cards has no free spot. The least bad one is on top of the composer,
        // out at the right: over the end of the list, never over what is being typed.
        world.composerAnchor?.let {
            x = b.clampX(it.right - r * 1.4f)
            y = b.clampY(it.top - r - CONTACT_GAP)
            vx = 0f; vy = 0f
        }
    }

    private fun keepInBounds(bounce: Boolean) {
        val b = inner
        if (x < b.left) { x = b.left; if (vx < 0f) { wall(-vx, bounce); vx = if (bounce) -vx * RESTITUTION else 0f } }
        if (x > b.right) { x = b.right; if (vx > 0f) { wall(vx, bounce); vx = if (bounce) -vx * RESTITUTION else 0f } }
        if (y < b.top) { y = b.top; if (vy < 0f) { wall(-vy, bounce); vy = if (bounce) -vy * RESTITUTION else 0f } }
        if (y > b.bottom) {
            y = b.bottom
            if (vy > 0f) {
                wall(vy, bounce)
                vy = if (bounce && vy > REST_BOUNCE) -vy * RESTITUTION else 0f
            }
            grounded = true
        }
        x = b.clampX(x)
        y = b.clampY(y)
    }

    /** Pushes the body out of [o] and bounces it off the face it hit. */
    private fun collide(o: Rect) {
        if (!o.overlapsCircle(x, y, r)) return
        val cx = o.clampX(x)
        val cy = o.clampY(y)
        var nx: Float
        var ny: Float
        var depth: Float
        val d = hypot(x - cx, y - cy)
        if (d > 1e-4f) {
            nx = (x - cx) / d; ny = (y - cy) / d; depth = r - d
        } else {
            // Centre inside the rect: leave by the nearest side.
            val toL = x - o.left; val toR = o.right - x; val toT = y - o.top; val toB = o.bottom - y
            val m = min(min(toL, toR), min(toT, toB))
            when (m) {
                toT -> { nx = 0f; ny = -1f }
                toL -> { nx = -1f; ny = 0f }
                toR -> { nx = 1f; ny = 0f }
                else -> { nx = 0f; ny = 1f }
            }
            depth = m + r
        }
        x += nx * (depth + CONTACT_GAP); y += ny * (depth + CONTACT_GAP)
        val vn = vx * nx + vy * ny
        if (vn < 0f) {
            wall(-vn, true)
            val e = if (ny < -0.7f && -vn < REST_BOUNCE) 1f else 1f + RESTITUTION
            vx -= e * vn * nx; vy -= e * vn * ny
        }
        if (ny < -0.7f) grounded = true
    }

    /** An impact: squash at once, in proportion to how hard it hit; the spring brings it back. */
    private fun wall(speed: Float, bounce: Boolean) {
        if (!bounce || speed < 200f) return
        squash = max(squash, min(speed / 20_000f, 0.28f))
        squashVel = max(squashVel, 0f)
    }

    /** Sitting on [o]'s top: over it, and its bottom within a couple of pixels of the top edge. */
    private fun restingOn(o: Rect): Boolean =
        x >= o.left && x <= o.right && y < o.top && o.top - (y + r) <= CONTACT_GAP * 4f

    private fun focusRect(): Rect? = world.focusAnchorId?.let { world.anchors[it] }

    /**
     * On the card's top-right corner: sitting on its top edge, a little in from the corner.
     * When something sits right above the card (a list of cards, a headline), there is no
     * room for that, so it settles lower on the corner, as far out to the right as the
     * screen allows and only as far down as it must to stay off everything but its card.
     */
    private fun perchPoint(a: Rect): Pair<Float, Float> {
        val px = inner.clampX(a.right - r * 0.6f)
        val py = inner.clampY(a.top - r - CONTACT_GAP)
        if (clearOfAllBut(a, px, py)) return px to py
        // The whole body over the card, never hanging past it (or off the screen).
        val cx = inner.clampX(a.right - r)
        var cy = py
        val lowest = inner.clampY(a.top + r * PERCH_SINK)
        while (cy < lowest && !clearOfAllBut(a, cx, cy)) cy += 1f
        return cx to min(cy, lowest)
    }

    private fun clearOfAllBut(a: Rect, px: Float, py: Float) =
        world.obstacles.none { it != a && it.overlapsCircle(px, py, r) }

    private fun onCreature(px: Float, py: Float) = hypot(px - x, py - y) <= r * GRAB_REACH

    private fun nearEdge(): Boolean {
        val b = inner
        return x - b.left < 2f || b.right - x < 2f
    }

    private fun lookAt(px: Float, py: Float) {
        val dx = px - x
        val dy = py - y
        val d = max(1f, hypot(dx, dy))
        gazeTx = dx / d; gazeTy = dy / d
    }

    // ---- face --------------------------------------------------------------------------

    private fun animateFace(h: Float) {
        val l = leap
        if (l != null && l.phase == Leap.Phase.CROUCH) {
            // Gathering himself; letting go of this is what throws him.
            squash = CROUCH * l.crouch
            squashVel = -3f
        } else {
            // Squash spring, kicked by impacts, taps and hops.
            val acc = -SQUASH_K * squash - SQUASH_C * squashVel
            squashVel += acc * h
            squash = (squash + squashVel * h).coerceIn(-0.3f, 0.35f)
            if (abs(squash) < 1e-4f && abs(squashVel) < 1e-3f) { squash = 0f; squashVel = 0f }
        }
        scroll *= exp(-h / SCROLL_TAU_S)
        if (abs(scroll) < 1f) scroll = 0f

        var leanT = 0f
        when (behaviour) {
            Behaviour.IDLE -> {
                glanceMs -= h * 1000f
                when (activity) {
                    IdleActivity.PEEK -> {
                        val toward = if (x - inner.left < inner.right - x) 1f else -1f
                        gazeTx = toward * 0.8f; gazeTy = 0f; leanT = toward * 8f
                    }
                    else -> if (glanceMs <= 0f) {
                        gazeTx = rng.range(-1f, 1f); gazeTy = rng.range(-0.6f, 0.6f)
                        if (activity == IdleActivity.SIT) gazeTy = rng.range(-0.2f, 0.4f)
                        glanceMs = rng.range(800f, 2500f)
                    }
                }
            }
            Behaviour.HOME -> {
                glanceMs -= h * 1000f
                if (hypot(vx, vy) > 5f) {
                    leanT = (vx / RUN_SPEED * 12f).coerceIn(-12f, 12f)
                } else if (world.mood != Mood.RESTING) {
                    // The mood's own look; nothing on top of it.
                    gazeTx = 0f; gazeTy = 0f
                } else if (glanceMs <= 0f) {
                    // Mostly at you, and otherwise all over the place, in quick jumps.
                    if (rng.nextFloat() < 0.4f) { gazeTx = 0f; gazeTy = 0f } else {
                        gazeTx = rng.range(-1f, 1f); gazeTy = rng.range(-0.7f, 0.7f)
                    }
                    glanceMs = rng.range(700f, 2600f)
                }
            }
            Behaviour.NAP, Behaviour.PARKED -> { gazeTx = 0f; gazeTy = 0f }
            Behaviour.PERCH -> focusRect()?.let { lookAt(it.centerX, it.centerY) }
            Behaviour.COME_TO_COMPOSER -> { gazeTx = 0f; gazeTy = -0.3f }
            Behaviour.HELD -> { gazeTx = 0f; gazeTy = 1f; leanT = (-vx * 0.02f).coerceIn(-25f, 25f) }
            Behaviour.FOLLOW_FINGER -> if (glanceMs <= 0f) lookAt(fingerX, fingerY)
            Behaviour.TOSSED -> leanT = (vx * 0.01f).coerceIn(-20f, 20f)
            Behaviour.WANDER, Behaviour.GO_TO -> {
                if (glanceMs <= 0f) {
                    val s = hypot(vx, vy)
                    if (s > 5f) { gazeTx = vx / s; gazeTy = vy / s * 0.5f }
                }
                glanceMs -= h * 1000f
            }
        }
        // Someone is typing: that is the thing to look at.
        world.attention?.let { if (behaviour in WATCHES && world.mood == Mood.RESTING) lookAt(it.centerX, it.centerY) }
        if (behaviour == Behaviour.WANDER || behaviour == Behaviour.GO_TO ||
            behaviour == Behaviour.FOLLOW_FINGER || behaviour == Behaviour.COME_TO_COMPOSER
        ) {
            leanT = (vx / RUN_SPEED * 12f).coerceIn(-12f, 12f)
        }
        if (sweepMs > 0f) {
            sweepMs -= h * 1000f
            // One slow look from side to side, taking it all in.
            if (behaviour == Behaviour.HOME) { gazeTx = sin((1f - sweepMs / SWEEP_MS) * 2f * PI.toFloat()); gazeTy = -0.1f }
        }
        if (yawnMs > 0f) yawnMs -= h * 1000f
        if (noticeMs > 0f) {
            noticeMs -= h * 1000f
            gazeTx = noticeX; gazeTy = noticeY
        }
        if (l != null && hypot(goalX - x, goalY - y) > r * 0.5f) {
            // His eyes are there before he is, and he leans into it: back to gather, then forward.
            lookAt(goalX, goalY)
            val way = ((goalX - x) / world.bounds.width * 2f).coerceIn(-1f, 1f)
            leanT = if (l.phase == Leap.Phase.AIR) way * 16f else -way * 10f
        }
        leanT += scroll / SCROLL_MAX * 15f
        val g = 1f - exp(-h / GAZE_TAU_S)
        gazeX += (gazeTx.coerceIn(-1f, 1f) - gazeX) * g
        gazeY += (gazeTy.coerceIn(-1f, 1f) - gazeY) * g
        lean += (leanT - lean) * (1f - exp(-h / LEAN_TAU_S))
    }

    private fun expression(): Expression {
        reaction?.let { return it }
        if (behaviour == Behaviour.NAP) return Expression.ASLEEP
        return world.mood.expression()
    }

    private fun frame(): CreatureFrame {
        var sx = 1f + squash
        var sy = 1f - squash
        when {
            behaviour == Behaviour.NAP -> { sx *= 1.03f; sy *= 0.97f }
            behaviour == Behaviour.IDLE && activity == IdleActivity.SIT -> { sx *= 1.04f; sy *= 0.95f }
        }
        val speed = hypot(vx, vy)
        // Speed stretch gives way to an impact squash while the squash is showing.
        val stretch = 1f - min(1f, abs(squash) * 10f)
        if (leap?.phase == Leap.Phase.AIR && speed > 1f) {
            // Long in the direction he is going, and thinner across it.
            val s = min(speed / (world.bounds.height * 9f), 0.2f)
            val up = abs(vy) / speed
            sx *= 1f + s * (1f - up) - s * 0.6f * up; sy *= 1f + s * up - s * 0.6f * (1f - up)
        } else if (behaviour != Behaviour.HELD) {
            val s = min(speed / 3000f, 0.1f) * stretch
            sx *= 1f - s * 0.5f; sy *= 1f + s
        } else {
            val s = min(abs(vy) / 3000f, 0.15f)
            sx *= 1f - s * 0.5f; sy *= 1f + s
        }
        val yawn = if (yawnMs > 0f) sin((1f - yawnMs / YAWN_MS) * PI.toFloat()) else 0f
        sy *= 1f + 0.1f * yawn; sx *= 1f - 0.04f * yawn
        // Only when nothing is going on: he is awake for anything that needs him to be.
        val heavy = if (world.mood == Mood.RESTING && reaction == null && noticeMs <= 0f) world.drowsy * HEAVY else 0f
        val moving = leap != null || yawnMs > 0f || sweepMs > 0f || scroll != 0f || speed > 1f || abs(squash) > 0.002f || abs(squashVel) > 0.02f ||
            abs(gazeTx - gazeX) > 0.01f || abs(gazeTy - gazeY) > 0.01f || reaction != null ||
            behaviour == Behaviour.HELD || behaviour == Behaviour.TOSSED || behaviour == Behaviour.FOLLOW_FINGER
        return CreatureFrame(
            x = x, y = y, vx = vx, vy = vy,
            squashX = sx, squashY = sy, lean = lean,
            expression = expression(),
            gazeX = gazeX, gazeY = gazeY,
            behaviour = behaviour,
            isMoving = moving,
            leaping = leap != null,
            lid = max(heavy, yawn),
            landings = landings,
        )
    }

    companion object {
        const val NAP_AFTER_MS = 120_000f
        /** And when it is late. */
        const val NAP_LATE_MS = 25_000f
        const val MAX_REACTION_MS = 2000f
        const val WANDER_SPEED = 70f
        const val WORK_SPEED = 170f
        const val RUN_SPEED = 900f
        const val FOLLOW_SPEED = 600f
        const val MAX_TOSS_SPEED = 6000f
        /** A throw harder than this ends in DIZZY. */
        const val HARD_TOSS = 2200f
        const val GRAVITY = 2600f

        private const val MAX_DT_MS = 100f
        private const val SUBSTEP_MS = 8f
        private const val TOUCH_SLOP = 8f
        private const val GRAB_REACH = 1.3f
        private const val SUMMON_MS = 3000f
        private const val ARRIVE_PX = 3f
        private const val ARRIVE_S = 0.25f
        private const val STEER_TAU_S = 0.12f
        private const val BRAKE = 8f
        private const val STUCK_MS = 1500f
        private const val WANDER_MAX_MS = 20_000f
        private const val TARGET_TRIES = 30
        private const val PEEK_CHANCE = 0.25f
        private const val CONTACT_GAP = 0.5f
        /** How far below the card's top edge a crowded perch may sit, in radii. */
        private const val PERCH_SINK = 1f
        private const val DANGLE = 0.6f
        private const val HELD_K = 220f
        private val HELD_C = 2f * sqrt(HELD_K) * 0.35f
        private const val AIR_DRAG = 0.3f
        private const val FLOOR_FRICTION = 6f
        private const val RESTITUTION = 0.55f
        private const val REST_BOUNCE = 150f
        private const val SETTLE_SPEED = 25f
        private const val SETTLE_MS = 120f
        private const val TOSS_MAX_MS = 6000f
        private const val SQUASH_K = 900f
        private const val SQUASH_C = 24f
        private const val GAZE_TAU_S = 0.08f
        private const val LEAN_TAU_S = 0.15f
        private const val DEG = (PI / 180.0).toFloat()
        /** How far from his spot he drifts, in radii, and how lazily. */
        private const val DRIFT = 0.16f
        private const val DRIFT_TAU_S = 1.3f
        /** Nearer than this, in radii, he shuffles over; further, he leaps. */
        private const val STEP = 0.9f
        private const val STEP_TAU_S = 0.07f
        /** How far a card can move in a step with him still on it, in radii. */
        private const val RIDE = 2.5f
        private const val CROUCH = 0.17f
        private const val JOY_MS = 25_000f
        private const val SWEEP_MS = 2600f
        private const val YAWN_MS = 1700f
        private const val HEAVY = 0.42f
        private const val SCROLL_GAIN = 9f
        private const val SCROLL_MAX = 1400f
        private const val SCROLL_TAU_S = 0.14f
        private val WATCHES = setOf(Behaviour.HOME, Behaviour.IDLE)
        private val TAP_REACTIONS = listOf(Expression.STARTLED, Expression.GIGGLE, Expression.WINK)

        private fun clampSpeed(vx: Float, vy: Float, max: Float): Pair<Float, Float> {
            val s = hypot(vx, vy)
            return if (s <= max) vx to vy else vx / s * max to vy / s * max
        }
    }
}

private fun Random.range(a: Float, b: Float): Float = if (b <= a) a else a + nextFloat() * (b - a)
