import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import buddy.android.surface.creature.CreatureCanvas
import buddy.android.surface.creature.Mood
import buddy.android.surface.creature.brain.CreatureFrame
import buddy.android.surface.creature.brain.Touch
import buddy.android.surface.creature.rig.Expression
import buddy.android.surface.creature.rig.PoseAnimator
import buddy.android.surface.creature.rig.Spinner
import buddy.android.surface.creature.rig.isReaction
import buddy.android.surface.creature.rig.pose
import buddy.android.surface.creature.stage.CREATURE_HOME_SIZE
import buddy.android.surface.creature.stage.CREATURE_SIZE
import buddy.android.surface.creature.stage.CreatureStage
import buddy.android.surface.creature.stage.StageScript
import buddy.android.surface.creature.stage.alive
import buddy.android.surface.kit.DomainMark
import buddy.android.surface.kit.Wordmark
import buddy.android.surface.theme.BuddyTheme
import buddy.android.surface.theme.LocalPalette
import buddy.android.surface.theme.Palette
import buddy.android.surface.theme.Palettes
import buddy.android.surface.theme.SurfaceDomain
import buddy.android.surface.theme.Type
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Delay
import kotlinx.coroutines.InternalCoroutinesApi
import java.awt.image.BufferedImage
import java.util.PriorityQueue
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.resume

/**
 * The scene's own time. Everything its coroutines do, delays included, runs on the thread
 * that draws, when [advanceTo] says it is due: nothing waits on the wall clock, and nothing
 * changes state from another thread while a frame is being drawn. Compose's desktop runtime
 * does queue work from its own thread, so the queue is locked; the work runs outside the lock.
 */
@OptIn(InternalCoroutinesApi::class)
private class SceneTime : CoroutineDispatcher(), Delay {
    private class Task(val at: Long, val order: Long, val run: Runnable)

    private val tasks = PriorityQueue<Task>(compareBy({ it.at }, { it.order }))
    private var now = 0L
    private var count = 0L

    private fun schedule(delay: Long, run: Runnable): Task = synchronized(tasks) { Task(now + delay, count++, run).also { tasks += it } }

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        schedule(0L, block)
    }

    override fun scheduleResumeAfterDelay(timeMillis: Long, continuation: CancellableContinuation<Unit>) {
        val task = schedule(timeMillis, Runnable { continuation.resume(Unit) })
        continuation.invokeOnCancellation { synchronized(tasks) { tasks -= task } }
    }

    fun advanceTo(ms: Long) {
        while (true) {
            val next = synchronized(tasks) {
                tasks.peek()?.takeIf { it.at <= ms }?.also {
                    tasks.poll()
                    now = maxOf(now, it.at)
                }
            } ?: break
            next.run.run()
        }
        synchronized(tasks) { now = ms }
    }
}

/**
 * One Compose scene on a frame clock of its own: [advance] steps it forward in fixed
 * slices, so whatever runs in it (the stage's brain, pose animators, delays) moves at the
 * same pace on every run, however long a frame takes to draw.
 */
class Clocked(
    ctx: Context,
    palette: Palette,
    width: Int,
    height: Int,
    density: Float,
    content: @Composable () -> Unit,
) : AutoCloseable {
    private val time = SceneTime()
    private val scene = ImageComposeScene(width = width, height = height, density = Density(density), coroutineContext = time) {
        CompositionLocalProvider(LocalContext provides ctx) { BuddyTheme(palette) { content() } }
    }
    var ms = 0L
        private set

    init {
        time.advanceTo(0L)
        scene.render(0L)
    }

    fun advance(ms: Long, stepMs: Long = 16L) {
        var left = ms
        while (left > 0L) {
            val s = minOf(stepMs, left)
            this.ms += s
            time.advanceTo(this.ms)
            scene.render(this.ms * 1_000_000L)
            left -= s
        }
    }

    fun capture(): BufferedImage = scene.render(ms * 1_000_000L).toBuffered()

    /** [durationMs] of frames, one every [frameMs]. */
    fun record(durationMs: Long, frameMs: Long = GIF_FRAME_MS): List<BufferedImage> {
        val frames = ArrayList<BufferedImage>()
        val end = ms + durationMs
        while (ms < end) {
            frames += capture()
            advance(frameMs)
        }
        return frames
    }

    override fun close() = scene.close()
}

const val GIF_FRAME_MS = 50L

/**
 * A screen with the stage creature over it, on a fixed seed, with what the brain last did
 * readable from outside ([frame]) and touches fed from [touches] each frame.
 */
class Staged(
    ctx: Context,
    palette: Palette,
    width: Int,
    height: Int,
    density: Float,
    seed: Long,
    val mood: MutableState<Mood>,
    focusAnchorId: String? = null,
    home: Boolean = false,
    screen: @Composable () -> Unit,
) : AutoCloseable {
    var frame: CreatureFrame? = null
        private set
    /** Touches waiting for the next frame, each with the stage clock it was asked at. */
    private val queue = ArrayDeque<(CreatureFrame) -> Touch>()
    /** Called every frame; may [send] touches. */
    var onFrame: (clockMs: Long, frame: CreatureFrame) -> Unit = { _, _ -> }

    fun send(touch: (CreatureFrame) -> Touch) { queue += touch }

    private val script = StageScript(seed) { clock, f ->
        frame = f
        onFrame(clock, f)
        val out = queue.map { it(f) }
        queue.clear()
        out
    }

    val clocked = Clocked(ctx, palette, width, height, density) {
        CreatureStage(mood = mood.value, active = true, focusAnchorId = focusAnchorId, size = if (home) CREATURE_HOME_SIZE else CREATURE_SIZE, script = script) { screen() }
    }

    /** Steps on until [until] holds or [maxMs] passes; returns whether it held. */
    fun runUntil(maxMs: Long, stepMs: Long = 33L, until: (CreatureFrame) -> Boolean): Boolean {
        val end = clocked.ms + maxMs
        while (clocked.ms < end) {
            frame?.let { if (until(it)) return true }
            clocked.advance(stepMs)
        }
        return false
    }

    override fun close() = clocked.close()
}

/** A finger picks the creature up, lifts it over [liftMs] and lets go with a fling of [vx], [vy] px/s. */
fun Staged.toss(dx: Float, dy: Float, vx: Float, vy: Float, liftMs: Long = 360L) {
    var start = -1L
    var x0 = 0f
    var y0 = 0f
    var released = false
    val before = onFrame
    onFrame = { clock, f ->
        before(clock, f)
        if (start < 0L) {
            start = clock
            x0 = f.x
            y0 = f.y
            send { Touch.Down(x0, y0) }
        } else if (!released) {
            val t = ((clock - start) / liftMs.toFloat()).coerceAtMost(1f)
            // Ease out, so the hand slows as it lifts, then throws.
            val e = 1f - (1f - t) * (1f - t)
            send { Touch.Move(x0 + dx * e, y0 + dy * e) }
            if (t >= 1f) {
                released = true
                send { Touch.Up(vx, vy) }
            }
        }
    }
}

/** Every expression in a grid, named. */
fun expressionSheet(ctx: Context): BufferedImage {
    val cols = 4
    val rows = (Expression.entries.size + cols - 1) / cols
    val cellW = 176
    val cellH = 196
    val pad = 32
    val density = 1.5f
    val w = ((cols * cellW + 2 * pad) * density).toInt()
    val h = ((rows * cellH + 2 * pad + 56) * density).toInt()
    return Clocked(ctx, Palettes.light, w, h, density) {
        val p = LocalPalette.current
        Column(Modifier.fillMaxSize().background(p.background).padding(pad.dp)) {
            BasicText("buddy's sixteen faces", style = Type.voice.copy(color = p.text))
            BasicText("eight moods that mean something, then eight reactions", style = Type.small.copy(color = p.muted))
            Spacer(Modifier.height(12.dp))
            for (r in 0 until rows) {
                Row {
                    for (c in 0 until cols) {
                        val e = Expression.entries.getOrNull(r * cols + c) ?: continue
                        Column(Modifier.width(cellW.dp).height(cellH.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            CreatureCanvas(e.pose, size = 128.dp)
                            Spacer(Modifier.height(10.dp))
                            BasicText(e.name.lowercase().replace('_', ' '), style = Type.small.copy(color = if (e.isReaction) p.muted else p.text))
                        }
                    }
                }
            }
        }
    }.use { it.capture() }
}

/** The name and the line under it, as the first run ends on them. */
fun nameplate(ctx: Context): BufferedImage = Clocked(ctx, Palettes.light, 1760, 560, 2f) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Wordmark(120.sp)
        Spacer(Modifier.height(12.dp))
        BasicText("Someone’s on it.", style = Type.voice.copy(color = p.muted, fontSize = 24.sp))
    }
}.use { it.capture() }

/** Every companion with what it stands for. */
fun family(ctx: Context): BufferedImage = Clocked(ctx, Palettes.light, 1760, 960, 2f) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize().padding(horizontal = 60.dp), verticalArrangement = Arrangement.spacedBy(44.dp, Alignment.CenterVertically)) {
        SurfaceDomain.entries.chunked(4).forEach { row ->
            Row {
                row.forEach { d ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        DomainMark(d, size = 124.dp)
                        Spacer(Modifier.height(14.dp))
                        BasicText(d.name.lowercase().replaceFirstChar(Char::uppercase), style = Type.cardTitle.copy(color = p.text))
                    }
                }
            }
        }
    }
}.use { it.capture() }

/**
 * The face up close, moving through every expression the way the app animates between
 * them (PoseAnimator, reactions on the quick curve), breathing all the while.
 */
fun moodCycle(ctx: Context, holdMs: Long = 1300L): List<BufferedImage> {
    val order = listOf(
        Expression.RESTING, Expression.CURIOUS, Expression.LISTENING, Expression.WORKING, Expression.DONE,
        Expression.PROUD, Expression.RESTING, Expression.NEEDS_YOU, Expression.SKEPTICAL, Expression.UNSURE,
        Expression.HOLDING, Expression.STARTLED, Expression.GIGGLE, Expression.WINK, Expression.DEADPAN,
        Expression.DIZZY, Expression.ASLEEP,
    )
    // Starts from the last face, so the loop's seam is a transition like every other.
    val animator = PoseAnimator(order.last().pose)
    val spinner = Spinner()
    val pose = mutableStateOf(order.last().pose)
    val label = mutableStateOf(order.last())
    val frames = ArrayList<BufferedImage>()
    Clocked(ctx, Palettes.light, 300, 300, 1f) {
        val p = LocalPalette.current
        Box(Modifier.fillMaxSize().background(p.background), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CreatureCanvas(pose.value, size = 200.dp)
                Spacer(Modifier.height(14.dp))
                BasicText(label.value.name.lowercase().replace('_', ' '), style = Type.small.copy(color = p.muted, textAlign = TextAlign.Center))
            }
        }
    }.use { scene ->
        var clock = 0L
        for (e in order) {
            if (e != label.value) {
                label.value = e
                animator.animateTo(e.pose, react = e.isReaction)
            }
            var held = 0L
            while (held < holdMs) {
                val animated = animator.step(GIF_FRAME_MS.toFloat())
                pose.value = animated.alive(e, clock, 0f, spinner.step(GIF_FRAME_MS.toFloat(), on = e == Expression.WORKING))
                scene.advance(GIF_FRAME_MS)
                frames += scene.capture()
                held += GIF_FRAME_MS
                clock += GIF_FRAME_MS
            }
        }
    }
    return frames
}
