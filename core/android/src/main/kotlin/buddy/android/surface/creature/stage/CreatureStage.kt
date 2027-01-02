package buddy.android.surface.creature.stage

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import buddy.android.surface.creature.Mood
import buddy.android.surface.creature.brain.Behaviour
import buddy.android.surface.creature.brain.CreatureBrain
import buddy.android.surface.creature.brain.CreatureFrame
import buddy.android.surface.creature.brain.Touch
import buddy.android.surface.creature.brain.World
import buddy.android.surface.creature.drawPose
import buddy.android.surface.creature.drawRipple
import buddy.android.surface.creature.rig.Expression
import buddy.android.surface.creature.rig.PoseAnimator
import buddy.android.surface.creature.rig.RigLayout
import buddy.android.surface.creature.rig.Spinner
import buddy.android.surface.creature.rig.isReaction
import buddy.android.surface.creature.rig.pose
import buddy.android.surface.theme.LocalPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import buddy.android.surface.creature.brain.Rect as BrainRect
import androidx.compose.ui.geometry.Rect as UiRect

/**
 * Drives a stage from outside, for the shots tool: a fixed [seed] (brain and blinks) and,
 * every frame, [onFrame] with the stage clock and the brain's frame, returning touches to
 * feed it. A scripted stage never idles at a lower frame rate, so a run stepped on a fixed
 * frame clock is the same every time. The app never passes one.
 */
class StageScript(
    val seed: Long,
    val onFrame: (clockMs: Long, frame: CreatureFrame) -> List<Touch> = { _, _ -> emptyList() },
)

/** The registry of the stage around this composable; null outside a stage, where tagging is a no-op. */
val LocalCreatureRegistry = staticCompositionLocalOf<CreatureRegistry?> { null }

/**
 * One creature, free on top of [content]: it wanders, perches on the card that needs you,
 * goes to the composer to listen, and can be tapped, picked up, thrown and held to talk.
 *
 * On a screen with a [creatureHome] it stays there instead, front and centre.
 *
 * The content tells it about itself with [creatureAvoid], [creatureAnchor],
 * [creatureComposer], [creatureHome] and [creatureAttention]. Only the creature's own box takes touches; everything else reaches
 * the content as before.
 *
 * @param active run the frame loop (the activity is resumed). Paused, nothing ticks.
 * @param focusAnchorId the anchor of the card needing you, or null.
 * @param onHoldStart / [onHoldEnd] a long press on the creature, i.e. hold to talk.
 * @param showCreature false keeps the registry (so tagging works) but hides the creature,
 *   for screens that choreograph their own buddy (onboarding).
 * @param senses what he feels from the phone, read every frame.
 * @param onTap he was tapped, as well as whatever he does about it; [tapLabel] says what that
 *   is for, to a screen reader.
 * @param life who he is between screens and windows (see [CreatureLife]).
 * @param face an expression to hold instead of the one he would have, for showing them off.
 * @param drowsy how late it is for him, 0 to 1.
 */
@Composable
fun CreatureStage(
    mood: Mood,
    active: Boolean,
    modifier: Modifier = Modifier,
    focusAnchorId: String? = null,
    onHoldStart: () -> Unit = {},
    onHoldEnd: () -> Unit = {},
    showCreature: Boolean = true,
    size: Dp = CREATURE_SIZE,
    script: StageScript? = null,
    senses: () -> Senses = { Senses.NONE },
    onTap: () -> Unit = {},
    tapLabel: String? = null,
    life: CreatureLife = remember { CreatureLife() },
    face: Expression? = null,
    drowsy: Float = 0f,
    content: @Composable BoxScope.() -> Unit,
) {
    val registry = remember { CreatureRegistry() }
    // He feels whatever scrolls under him, and the end of it.
    val scrolling = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                registry.scrolled += consumed.y
                if (available.y != 0f) registry.ranOut = true
                return Offset.Zero
            }
        }
    }
    var bounds by remember { mutableStateOf<BrainRect?>(null) }

    Box(
        modifier.fillMaxSize().onGloballyPositioned {
            val o = it.positionInRoot()
            registry.originX = o.x
            registry.originY = o.y
        }.nestedScroll(scrolling).pointerInput(registry) {
            // Watches every touch on its way to what it is for, and takes none of them.
            awaitPointerEventScope {
                while (true) {
                    val down = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.pressed }?.position
                    registry.finger = down?.let { BrainRect(it.x + registry.originX, it.y + registry.originY, it.x + registry.originX, it.y + registry.originY) }
                }
            }
        },
    ) {
        CompositionLocalProvider(LocalCreatureRegistry provides registry, LocalCreatureLife provides life) { content() }

        // The safe area: the screen less the system bars, in stage coordinates.
        Box(
            Modifier.fillMaxSize().systemBarsPadding().onGloballyPositioned {
                val r = it.boundsInRoot()
                bounds = BrainRect(r.left - registry.originX, r.top - registry.originY, r.right - registry.originX, r.bottom - registry.originY)
            },
        )

        val b = bounds
        if (showCreature && b != null && b.width > 0f && b.height > 0f) {
            StageCreature(registry, b, mood, active, focusAnchorId, onHoldStart, onHoldEnd, size, script, senses, onTap, tapLabel, life, face, drowsy)
        }
    }
}

@Composable
private fun StageCreature(
    registry: CreatureRegistry,
    bounds: BrainRect,
    mood: Mood,
    active: Boolean,
    focusAnchorId: String?,
    onHoldStart: () -> Unit,
    onHoldEnd: () -> Unit,
    targetSize: Dp,
    script: StageScript?,
    senses: () -> Senses,
    onTap: () -> Unit,
    tapLabel: String?,
    life: CreatureLife,
    face: Expression?,
    drowsy: Float,
) {
    val context = LocalContext.current
    // Big at home, small when there is something else on the screen; the brain is told as it changes.
    val density = LocalDensity.current
    val sizing = remember { Animatable(with(density) { targetSize.toPx() }) }
    val scope = rememberCoroutineScope()
    val sizePx = sizing.value
    val half = sizePx / 2f
    val radius by rememberUpdatedState(sizePx * RigLayout.BODY_RADIUS / RigLayout.UNITS)
    val p = LocalPalette.current

    // Animator duration scale 0 is the system's "remove animations": park and hold still.
    // Re-read on every resume, since it is changed in Settings while we are paused.
    val reducedMotion = remember(active) { reducedMotion(context) }
    LaunchedEffect(reducedMotion) { life.still = reducedMotion }
    suspend fun resize() {
        val to = with(density) { targetSize.toPx() }
        if (reducedMotion) sizing.snapTo(to) else sizing.animateTo(to, spring(dampingRatio = 0.72f, stiffness = 130f))
    }
    LaunchedEffect(targetSize, reducedMotion) { resize() }

    val currentMood by rememberUpdatedState(mood)
    val currentFocus by rememberUpdatedState(focusAnchorId)
    val currentBounds by rememberUpdatedState(bounds)
    val currentReduced by rememberUpdatedState(reducedMotion)
    val holdStart by rememberUpdatedState(onHoldStart)
    val holdEnd by rememberUpdatedState(onHoldEnd)
    val currentFace by rememberUpdatedState(face)
    val currentTarget by rememberUpdatedState(targetSize)
    val currentDrowsy by rememberUpdatedState(drowsy)
    val resizing by rememberUpdatedState(::resize)

    fun world() = World(
        bounds = currentBounds,
        radius = radius,
        obstacles = registry.obstacles,
        anchors = registry.anchors,
        mood = currentMood,
        focusAnchorId = currentFocus,
        composerAnchor = registry.composer,
        reducedMotion = currentReduced,
        home = registry.home,
        attention = registry.fingerHere ?: registry.attention,
        drowsy = currentDrowsy,
    )

    val brain = remember {
        val w = world()
        CreatureBrain(
            w,
            seed = script?.seed ?: System.nanoTime(),
            startX = w.home?.centerX ?: w.bounds.centerX,
            startY = w.home?.centerY ?: (w.bounds.bottom - w.radius),
        )
    }
    val startExpression = remember { brain.tick(0f).expression }
    val animator = remember { PoseAnimator(startExpression.pose) }
    val spinner = remember { Spinner() }
    val soft = remember { SoftBody() }
    val sense by rememberUpdatedState(senses)
    val tapped by rememberUpdatedState(onTap)
    val blinker = remember { Blinker(script?.seed ?: System.nanoTime()) }
    var frame by remember { mutableStateOf(brain.tick(0f)) }
    var pose by remember { mutableStateOf(startExpression.pose) }
    var boxOrigin by remember { mutableStateOf(Offset.Zero) }
    var clock by remember { mutableLongStateOf(0L) }
    val touching = remember { BooleanArray(1) }

    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        var last = -1L
        var shown: Expression = currentFace ?: frame.expression
        while (true) {
            // Back from over another app: he jumps to his place from out there, and is here once he is in it.
            life.returning?.let { r ->
                life.returning = null
                val at = registry.home
                val to = Spot(
                    (at?.centerX ?: currentBounds.centerX) + registry.originX, (at?.centerY ?: currentBounds.centerY) + registry.originY,
                    with(density) { currentTarget.toPx() },
                )
                r.fly(to) { life.landing = to to r.taken }
            }
            life.landing?.let { (at, taken) ->
                life.landing = null
                sizing.snapTo(at.size)
                brain.update(world())
                brain.appear(at.x - registry.originX, at.y - registry.originY)
                frame = brain.tick(0f)
                life.away = false
                scope.launch { resizing() }
                // Two frames, so he is on this window before he is off the other.
                withFrameMillis { }
                withFrameMillis { taken() }
            }
            val busy = withFrameMillis { now ->
                val dt = if (last < 0L) 0L else (now - last)
                last = now
                clock += dt
                brain.update(world())
                while (true) brain.cue(life.nextCue() ?: break)
                brain.scrolled(registry.scrolled)
                if (registry.ranOut) brain.scrollEnded()
                registry.scrolled = 0f
                registry.ranOut = false
                var f = brain.tick(dt.toFloat())
                if (script != null) {
                    val touches = script.onFrame(clock, f)
                    if (touches.isNotEmpty()) {
                        touches.forEach(brain::touch)
                        f = brain.tick(0f)
                    }
                }
                val want = currentFace ?: f.expression
                if (want != shown) {
                    shown = want
                    if (currentReduced) animator.snapTo(shown.pose) else animator.animateTo(shown.pose, react = shown.isReaction)
                }
                val animated = animator.step(dt.toFloat())
                frame = f
                life.spot = Spot(f.x + registry.originX, f.y + registry.originY, sizing.value)
                life.perched = if (f.behaviour == Behaviour.PERCH) currentFocus else null
                life.landings = f.landings
                if (currentReduced) {
                    spinner.stop()
                    pose = stagePose(animated, f, 0L, 0f)
                } else {
                    val spin = spinner.step(dt.toFloat(), on = shown == Expression.WORKING)
                    soft.step(dt.toFloat(), registry.fingerHere.takeIf { f.behaviour !in THROWN }, f.x, f.y, radius)
                    pose = stagePose(animated, f, clock, blinker.lid(clock), spin, soft, sense())
                }
                f.isMoving || !animator.settled || spinner.turning || soft.moving || f.behaviour == Behaviour.HOME || touching[0] || blinker.blinking(clock) || shown == Expression.LISTENING
            }
            // Nothing visible changing: breathe at ~10 fps, but wake in time for the next blink.
            if (!busy && script == null) delay(minOf(IDLE_FRAME_MS, blinker.untilNext(clock).coerceAtLeast(1L)))
        }
    }

    val f = frame
    val moving = f.isMoving && f.behaviour in MOVING
    val listening = (face ?: f.expression) == Expression.LISTENING
    val label = "buddy, ${mood.label}"

    Box(
        Modifier
            .offset { IntOffset((frame.x - half).roundToInt(), (frame.y - half).roundToInt()) }
            .size(with(density) { sizePx.toDp() })
            .onPlaced { boxOrigin = it.positionInParent() }
            .then(if (moving) Modifier.clearAndSetSemantics { } else Modifier.clearAndSetSemantics {
                contentDescription = label
                onClick(tapLabel) { tapped(); true }
            })
            .pointerInput(brain) {
                creatureGestures(
                    brain = brain,
                    toStage = { local -> local + boxOrigin },
                    touching = touching,
                    onHoldStart = { holdStart() },
                    onHoldEnd = { holdEnd() },
                    onTap = { tapped() },
                )
            },
    ) {
        if (!life.away) Canvas(Modifier.fillMaxSize()) {
            if (listening && !reducedMotion) drawRipple(pose, p.ripple, clock)
            drawPose(pose, p.skin, p.eye, p.text)
        }
    }
}

/**
 * Tap, drag/fling and long-press on the creature's box, forwarded to the brain in stage
 * coordinates. A long press is hold-to-talk: [onHoldStart] now, [onHoldEnd] on release
 * (or if the gesture is cancelled, so the mic never stays open).
 */
private suspend fun PointerInputScope.creatureGestures(
    brain: CreatureBrain,
    toStage: (Offset) -> Offset,
    touching: BooleanArray,
    onHoldStart: () -> Unit,
    onHoldEnd: () -> Unit,
    onTap: () -> Unit,
) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false)
    down.consume()
    val start = toStage(down.position)
    val tracker = VelocityTracker()
    tracker.addPosition(down.uptimeMillis, start)
    brain.touch(Touch.Down(start.x, start.y))
    touching[0] = true
    var holding = false
    try {
        // Phase one: until it is a tap, a drag, or (on timeout) a long press.
        var dragged = false
        var last = start
        val ended = withTimeoutOrNull<Boolean>(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull true
                if (!change.pressed) {
                    change.consume()
                    return@withTimeoutOrNull true
                }
                last = toStage(change.position)
                tracker.addPosition(change.uptimeMillis, last)
                change.consume()
                if ((last - start).getDistance() > viewConfiguration.touchSlop) {
                    dragged = true
                    brain.touch(Touch.Move(last.x, last.y))
                    return@withTimeoutOrNull false
                }
            }
            @Suppress("UNREACHABLE_CODE")
            false
        }
        when {
            dragged -> {
                // Picked up: follow the finger until it lets go, then throw with its speed.
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        change.consume()
                        break
                    }
                    last = toStage(change.position)
                    tracker.addPosition(change.uptimeMillis, last)
                    change.consume()
                    brain.touch(Touch.Move(last.x, last.y))
                }
                val v = tracker.calculateVelocity()
                brain.touch(Touch.Up(v.x, v.y))
            }
            ended == true -> {
                brain.touch(Touch.Tap(start.x, start.y))
                brain.touch(Touch.Up(0f, 0f))
                onTap()
            }
            else -> {
                // Held still past the long-press timeout: hold to talk.
                brain.touch(Touch.LongPress(start.x, start.y))
                holding = true
                onHoldStart()
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    change.consume()
                    if (!change.pressed) break
                }
                brain.touch(Touch.Up(0f, 0f))
            }
        }
    } finally {
        touching[0] = false
        if (holding) onHoldEnd()
    }
}

/** Marks this element as something the creature must never sit on (text, buttons, the header). */
fun Modifier.creatureAvoid(): Modifier = composed {
    val registry = LocalCreatureRegistry.current ?: return@composed Modifier
    val key = remember { Any() }
    DisposableEffect(registry, key) { onDispose { registry.remove(key) } }
    Modifier.onGloballyPositioned { registry.setObstacle(key, it.boundsInRoot().toBrain()) }
}

/** Marks this element as a perch target named [id] (a card); it is an obstacle too. */
fun Modifier.creatureAnchor(id: String): Modifier = composed {
    val registry = LocalCreatureRegistry.current ?: return@composed Modifier
    val key = remember { Any() }
    DisposableEffect(registry, key) { onDispose { registry.remove(key) } }
    Modifier.onGloballyPositioned { registry.setAnchor(key, id, it.boundsInRoot().toBrain()) }
}

/** Marks this element as the composer: where the creature goes to listen; an obstacle too. */
fun Modifier.creatureComposer(): Modifier = composed {
    val registry = LocalCreatureRegistry.current ?: return@composed Modifier
    val key = remember { Any() }
    DisposableEffect(registry, key) { onDispose { registry.remove(key) } }
    Modifier.onGloballyPositioned { registry.setComposer(key, it.boundsInRoot().toBrain()) }
}

/** Marks this empty space as the creature's own: it sits here, not wherever it likes. */
fun Modifier.creatureHome(): Modifier = composed {
    val registry = LocalCreatureRegistry.current ?: return@composed Modifier
    val key = remember { Any() }
    DisposableEffect(registry, key) { onDispose { registry.remove(key) } }
    Modifier.onGloballyPositioned { registry.setHome(key, it.boundsInRoot().toBrain()) }
}

/** While [on], this element is what the creature watches (the end of the text being typed). */
fun Modifier.creatureAttention(on: Boolean): Modifier = composed {
    val registry = LocalCreatureRegistry.current ?: return@composed Modifier
    val key = remember { Any() }
    DisposableEffect(registry, key, on) { onDispose { registry.remove(key) } }
    if (on) Modifier.onGloballyPositioned { registry.setAttention(key, it.boundsInRoot().toBrain()) } else Modifier
}

private fun UiRect.toBrain() = BrainRect(left, top, right, bottom)

private fun reducedMotion(context: android.content.Context): Boolean = try {
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
} catch (_: Throwable) {
    false
}

/** What the screen reader hears: the state mood, as words. */
private val Mood.label: String
    get() = when (this) {
        Mood.RESTING -> "resting"
        Mood.LISTENING -> "listening"
        Mood.WORKING -> "working"
        Mood.NEEDS_YOU -> "needs you"
        Mood.DONE -> "done"
        Mood.HOLDING -> "holding"
        Mood.UNSURE -> "unsure"
        Mood.ASLEEP -> "asleep"
    }

/** Behaviours where the creature is travelling, so it drops out of accessibility focus. */
private val MOVING = setOf(Behaviour.WANDER, Behaviour.GO_TO, Behaviour.HELD, Behaviour.TOSSED, Behaviour.FOLLOW_FINGER, Behaviour.COME_TO_COMPOSER)

/** His size out on a screen with things on it, and at home in the middle of an empty one. */
val CREATURE_SIZE = 76.dp
val CREATURE_HOME_SIZE = 300.dp
/** On his seat in the corner of a screen that is about something else, and posing on his own page. */
val CREATURE_SEAT_SIZE = 52.dp
val CREATURE_POSING_SIZE = 190.dp
/** Sitting on the thing he is asking about, and inside an app he is using. */
val CREATURE_ASKING_SIZE = 128.dp
val CREATURE_CURSOR_SIZE = 50.dp
/** Somebody else is moving him. */
private val THROWN = setOf(Behaviour.HELD, Behaviour.TOSSED)
private const val IDLE_FRAME_MS = 100L

