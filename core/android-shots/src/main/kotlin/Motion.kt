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
import buddy.android.surface.creature.CreatureCanvas
import buddy.android.surface.creature.Mood
import buddy.android.surface.creature.brain.Behaviour
import buddy.android.surface.creature.brain.CreatureFrame
import buddy.android.surface.creature.brain.Touch
import buddy.android.surface.creature.rig.Expression
import buddy.android.surface.creature.rig.PoseAnimator
import buddy.android.surface.creature.rig.breathing
import buddy.android.surface.creature.rig.isReaction
import buddy.android.surface.creature.rig.pose
import buddy.android.surface.creature.stage.BREATH_MS
import buddy.android.surface.creature.stage.CreatureStage
import buddy.android.surface.creature.stage.StageScript
import buddy.android.surface.theme.BuddyTheme
import buddy.android.surface.theme.LocalPalette
import buddy.android.surface.theme.Palette
import buddy.android.surface.theme.Palettes
import buddy.android.surface.theme.Type
import java.awt.image.BufferedImage

/**
 * One Compose scene on a frame clock of its own: [advance] steps it forward in fixed
 * slices, so whatever runs on the frame clock (the stage's brain, pose animators) comes
 * out the same on every run, however long a frame takes to draw.
 */
class Clocked(
    ctx: Context,
    palette: Palette,
    width: Int,
    height: Int,
    density: Float,
    content: @Composable () -> Unit,
) : AutoCloseable {
    private val scene = ImageComposeScene(width = width, height = height, density = Density(density)) {
        CompositionLocalProvider(LocalContext provides ctx) { BuddyTheme(palette) { content() } }
    }
    var ms = 0L
        private set

    init {
        scene.render(0L)
    }

    fun advance(ms: Long, stepMs: Long = 16L) {
        var left = ms
        while (left > 0L) {
            val s = minOf(stepMs, left)
            this.ms += s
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
        CreatureStage(mood = mood.value, active = true, focusAnchorId = focusAnchorId, script = script) { screen() }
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

/** Every expression in a grid, named, in Ink. */
fun expressionSheet(ctx: Context): BufferedImage {
    val cols = 4
    val rows = (Expression.entries.size + cols - 1) / cols
    val cellW = 176
    val cellH = 196
    val pad = 32
    val density = 1.5f
    val w = ((cols * cellW + 2 * pad) * density).toInt()
    val h = ((rows * cellH + 2 * pad + 56) * density).toInt()
    return Clocked(ctx, Palettes.ink, w, h, density) {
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
    val pose = mutableStateOf(order.last().pose)
    val label = mutableStateOf(order.last())
    val frames = ArrayList<BufferedImage>()
    Clocked(ctx, Palettes.ink, 300, 300, 1f) {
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
                pose.value = animated.breathing((clock % BREATH_MS) / BREATH_MS.toFloat())
                scene.advance(GIF_FRAME_MS)
                frames += scene.capture()
                held += GIF_FRAME_MS
                clock += GIF_FRAME_MS
            }
        }
    }
    return frames
}

/** True once the creature is out walking about on its own. */
val CreatureFrame.wandering: Boolean get() = behaviour == Behaviour.WANDER
