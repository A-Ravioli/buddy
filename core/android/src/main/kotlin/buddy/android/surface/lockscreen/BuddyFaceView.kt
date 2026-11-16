package buddy.android.surface.lockscreen

import android.content.Context
import android.database.ContentObserver
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.View
import buddy.android.surface.creature.FacePainter
import buddy.android.surface.creature.Mood
import buddy.android.surface.creature.rig.InPlace
import buddy.android.surface.creature.rig.PoseAnimator
import buddy.android.surface.creature.rig.RigLayout
import buddy.android.surface.creature.rig.blinked
import buddy.android.surface.creature.rig.breathing
import java.time.LocalTime
import kotlin.random.Random

/**
 * buddy on the lock screen and the always-on display, as a plain View so SystemUI can
 * host it. This is the file the keyguard patch vendors (see patch 0015); it lives here
 * because this is where it is compiled and rendered, and a copy that drifts from the app
 * is worse than no copy at all.
 *
 * The whole lock screen is this: no clock, no notifications, no shortcuts. What the user
 * learns from a locked phone is whether anything needs them, and that is the eyes. It is
 * the app's creature on the rig, in place (no brain, no wandering): the faces come from
 * [InPlace]. At rest it breathes and blinks; when something is waiting the eyes and brows
 * lift and the glow warms; during quiet hours the eyes are shut under a faint zzz. Every
 * change animates through [PoseAnimator], so nothing pops.
 *
 * The first frame is [InPlace.pose] of RESTING at the start of a breath, at
 * [InPlace.place], which is the frame the boot animation ends on, in the same spot.
 *
 * The face follows what buddy publishes through [LockFace], because SystemUI cannot reach
 * into his process. Quiet hours are evaluated here rather than published as a state, so a
 * phone nobody has touched since yesterday still shuts its eyes at the right hour.
 *
 * [lowPower] is the always-on case: no breathing and a rare blink, because this draws for
 * hours on a dimmed panel.
 */
class BuddyFaceView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val painter = FacePainter()
    private val bounds = RectF()
    private val face = PoseAnimator(InPlace.pose(Mood.RESTING))
    private var lastFrameAt = 0L
    private var breathStartedAt = 0L

    /** The glow behind the body, eased toward [InPlace.glow] of the mood. */
    private var glow = 0f
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var glowShaderKey = 0L

    var mood: Mood = Mood.RESTING
        set(value) {
            if (field != value) {
                field = value
                face.animateTo(InPlace.pose(value))
                invalidate()
            }
        }

    var faceColor: Int = Color.WHITE
        set(value) { field = value; glowShaderKey = 0L; invalidate() }

    var eyeColor: Int = Color.BLACK
        set(value) { field = value; invalidate() }

    var lowPower: Boolean = false
        set(value) { field = value; invalidate() }

    /**
     * Follow what buddy publishes. False pins [mood] where the caller put it, which is
     * what the rendered screens and any preview want.
     */
    var follow: Boolean = true
        set(value) {
            field = value
            if (isAttachedToWindow) {
                if (value) startFollowing() else stopFollowing()
            }
        }

    private var blinkStartedAt = 0L
    private var nextBlinkAt = 0L
    private val random = Random(System.nanoTime())

    private val clock = Handler(Looper.getMainLooper())
    private val recheck = Runnable { sync() }
    private val observer = object : ContentObserver(clock) {
        override fun onChange(selfChange: Boolean) = sync()
    }
    private var observing = false

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (follow) startFollowing()
    }

    override fun onDetachedFromWindow() {
        stopFollowing()
        super.onDetachedFromWindow()
    }

    private fun startFollowing() {
        if (!observing) {
            val resolver = context.contentResolver
            resolver.registerContentObserver(LockFace.faceUri(), false, observer)
            resolver.registerContentObserver(LockFace.quietUri(), false, observer)
            observing = true
        }
        sync()
    }

    private fun stopFollowing() {
        if (observing) {
            context.contentResolver.unregisterContentObserver(observer)
            observing = false
        }
        clock.removeCallbacks(recheck)
    }

    /**
     * Read what buddy published and come back at the next hour, which is the only moment
     * the answer can change without anyone writing anything.
     */
    private fun sync() {
        if (!follow) return
        val now = LocalTime.now()
        mood = LockFace.moodOf(LockFace.read(context.contentResolver, now.hour))
        clock.removeCallbacks(recheck)
        val untilNextHour = (60L - now.minute) * 60_000L - now.second * 1_000L
        clock.postDelayed(recheck, untilNextHour.coerceAtLeast(1_000L))
    }

    override fun onDraw(canvas: Canvas) {
        val now = System.currentTimeMillis()
        if (nextBlinkAt == 0L) nextBlinkAt = now + blinkGap()
        if (breathStartedAt == 0L) breathStartedAt = now

        // The boot animation's placement (InPlace.place), so the hand-off doesn't jump.
        val place = InPlace.place(width.toFloat(), height.toFloat())
        bounds.set(place.left, place.top, place.right, place.bottom)
        val size = bounds.width()

        val dt = if (lastFrameAt == 0L) 0L else now - lastFrameAt
        lastFrameAt = now
        stepGlow(dt)
        drawGlow(canvas, size)

        var pose = face.step(dt.toFloat()).blinked(blink(now))
        if (breathes()) pose = pose.breathing(((now - breathStartedAt) % InPlace.BREATH_MS) / InPlace.BREATH_MS.toFloat())
        painter.draw(canvas = canvas, bounds = bounds, pose = pose, bodyColor = faceColor, eyeColor = eyeColor)

        // Only ask for another frame while something is actually moving.
        if (moving(now)) postInvalidateOnAnimation() else lastFrameAt = 0L
    }

    private fun breathes(): Boolean = !lowPower && InPlace.breathes(mood)

    private fun stepGlow(dt: Long) {
        val target = InPlace.glow(mood)
        val step = dt / GLOW_MS.toFloat()
        glow = if (glow < target) minOf(target, glow + step) else maxOf(target, glow - step)
    }

    /**
     * A soft halo of the body's colour behind it, from the body's edge outwards. The shader
     * is rebuilt only when the size or colour changes; the amount rides the paint's alpha.
     */
    private fun drawGlow(canvas: Canvas, size: Float) {
        if (glow <= 0f) return
        val unit = size / RigLayout.UNITS
        val cx = bounds.centerX()
        val cy = bounds.centerY()
        val edge = RigLayout.BODY_RADIUS * unit
        val outer = edge * GLOW_REACH
        val key = (size.toLong() shl 32) or (faceColor.toLong() and 0xffffffffL)
        if (key != glowShaderKey) {
            val solid = faceColor or (0xff shl 24)
            glowPaint.shader = RadialGradient(
                cx, cy, outer,
                intArrayOf(solid, solid, solid and 0x00ffffff),
                floatArrayOf(0f, edge / outer, 1f),
                Shader.TileMode.CLAMP,
            )
            glowShaderKey = key
        }
        glowPaint.alpha = (255 * glow).toInt().coerceIn(0, 255)
        canvas.drawCircle(cx, cy, outer, glowPaint)
    }

    private fun moving(now: Long): Boolean = when {
        !face.settled -> true
        glow != InPlace.glow(mood) -> true
        mood == Mood.ASLEEP -> false
        blinkStartedAt != 0L -> true
        !lowPower -> true
        else -> now >= nextBlinkAt
    }

    /** The lid, 0 open to 1 shut. A blink is [InPlace.BLINK_MS], at a random gap. */
    private fun blink(now: Long): Float {
        if (!InPlace.blinks(mood)) return 0f
        if (blinkStartedAt == 0L) {
            if (now < nextBlinkAt) return 0f
            blinkStartedAt = now
        }
        val t = (now - blinkStartedAt) / InPlace.BLINK_MS.toFloat()
        if (t >= 1f) {
            blinkStartedAt = 0L
            nextBlinkAt = now + blinkGap()
            return 0f
        }
        return InPlace.blinkLid(t)
    }

    private fun blinkGap(): Long =
        if (lowPower) random.nextLong(7_000L, 12_000L) else random.nextLong(3_000L, 6_000L)

    private companion object {
        /** How long the glow takes to warm fully, or to go out. */
        const val GLOW_MS = 600
        /** How far past the body's edge the glow fades out, as a multiple of its radius. */
        const val GLOW_REACH = 1.6f
    }
}
