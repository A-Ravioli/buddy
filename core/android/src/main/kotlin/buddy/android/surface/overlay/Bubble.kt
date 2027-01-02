package buddy.android.surface.overlay

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.PixelFormat
import android.graphics.RectF
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import buddy.android.BuddyApp
import buddy.android.surface.SurfaceActivity
import buddy.android.surface.SurfacePrefs
import buddy.android.surface.creature.FacePainter
import buddy.android.surface.creature.rig.Expression
import buddy.android.surface.creature.rig.PoseAnimator
import buddy.android.surface.creature.rig.Skin
import buddy.android.surface.creature.rig.pose
import buddy.android.surface.creature.stage.Blinker
import buddy.android.surface.creature.stage.alive
import buddy.android.surface.theme.Look
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

/**
 * buddy when you are in an app: small, at the edge of the screen, on top of whatever it is. He
 * is how you get back, since the phone has no home button that means anything else. Tap him to
 * go to him; hold him to talk from where you are; drag him out of the way.
 *
 * A plain View on the window manager, drawn with the lock screen's painter. He blinks and looks
 * about now and then, and draws nothing in between.
 *
 * VERIFY on the build host: SYSTEM_ALERT_WINDOW is granted to a platform-signed app.
 */
object Bubble {
    private var view: BubbleView? = null

    /** Main thread. Safe to call when he is already there. */
    fun show(context: Context) {
        if (view != null) return
        val app = context.applicationContext
        val wm = app.getSystemService(WindowManager::class.java)
        val v = BubbleView(app, wm)
        runCatching { wm.addView(v, v.params) }
            .onSuccess { view = v }
            .onFailure { Log.w(BuddyApp.TAG, "could not put buddy over the app", it) }
    }

    fun hide() {
        val v = view ?: return
        view = null
        runCatching { v.context.getSystemService(WindowManager::class.java).removeView(v) }
    }
}

private class BubbleView(context: Context, private val wm: WindowManager) : View(context) {
    private val density = resources.displayMetrics.density
    private val size = (SIZE_DP * density).toInt()
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val bounds = RectF(0f, 0f, size.toFloat(), size.toFloat())
    private val painter = FacePainter()
    private val animator = PoseAnimator(Expression.RESTING.pose)
    private val blinker = Blinker(System.nanoTime())
    private val random = Random(System.nanoTime())
    private var last = 0L
    private var clock = 0L

    private val dark = when (SurfacePrefs(context).look) {
        Look.SYSTEM -> resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        Look.LIGHT -> false
        Look.DARK -> true
    }
    private val skin = if (dark) Skin.WHITE else Skin.ORANGE
    private val eyes = if (dark) 0xFF000000.toInt() else 0xFFF6F4F1.toInt()

    val params = WindowManager.LayoutParams(
        size, size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = resources.displayMetrics.widthPixels - size - margin
        y = (resources.displayMetrics.heightPixels * 0.62f).toInt()
    }
    private val margin get() = (6 * density).toInt()

    init {
        contentDescription = "buddy. Tap to go back to him, hold to talk."
        scaleX = 0f
        scaleY = 0f
        animate().scaleX(1f).scaleY(1f).setDuration(320).setInterpolator(OvershootInterpolator(2f)).start()
    }

    // ---- alive, in moments

    private val moment = object : Runnable {
        override fun run() {
            val away = animator.target == Expression.RESTING.pose && random.nextBoolean()
            val rest = Expression.RESTING.pose
            animator.animateTo(if (away) rest.copy(gazeX = random.nextFloat() * 2 - 1, gazeY = random.nextFloat() - 0.5f) else rest, react = true)
            blinker.now(clock)
            last = 0L
            invalidate()
            postDelayed(this, random.nextLong(1_800L, 5_000L))
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        postDelayed(moment, 900L)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(moment)
        removeCallbacks(hold)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val now = System.currentTimeMillis()
        val dt = if (last == 0L) 0L else now - last
        last = now
        clock += dt
        val pose = animator.step(dt.toFloat()).alive(Expression.RESTING, 0L, blinker.lid(clock))
        painter.draw(canvas, bounds, pose, skin, eyes, eyes)
        if (!animator.settled || blinker.blinking(clock)) postInvalidateOnAnimation()
    }

    // ---- touch

    private var downX = 0f
    private var downY = 0f
    private var fromX = 0
    private var fromY = 0
    private var dragging = false
    private var held = false
    private val hold = Runnable {
        held = true
        goHome(listen = true)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.rawX; downY = e.rawY
                fromX = params.x; fromY = params.y
                dragging = false; held = false
                animate().scaleX(1.12f).scaleY(0.88f).setDuration(90).start()
                postDelayed(hold, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && hypot(e.rawX - downX, e.rawY - downY) > slop) {
                    dragging = true
                    removeCallbacks(hold)
                }
                if (dragging) place(fromX + (e.rawX - downX).toInt(), fromY + (e.rawY - downY).toInt())
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(hold)
                animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(OvershootInterpolator(3f)).start()
                when {
                    dragging -> toEdge()
                    !held && e.actionMasked == MotionEvent.ACTION_UP -> performClick()
                }
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        goHome(listen = false)
        return true
    }

    private fun goHome(listen: Boolean) {
        context.startActivity(
            Intent(context, SurfaceActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(SurfaceActivity.EXTRA_LISTEN, listen),
        )
    }

    private fun place(x: Int, y: Int) {
        params.x = x
        params.y = y.coerceIn(0, resources.displayMetrics.heightPixels - size)
        runCatching { wm.updateViewLayout(this, params) }
    }

    /** Lets go: he slides to whichever side is nearer. */
    private fun toEdge() {
        val right = resources.displayMetrics.widthPixels - size - margin
        val target = if (abs(params.x - margin) < abs(params.x - right)) margin else right
        ValueAnimator.ofInt(params.x, target).apply {
            duration = 260
            interpolator = OvershootInterpolator(1.4f)
            addUpdateListener { place(it.animatedValue as Int, params.y) }
        }.start()
    }

    private companion object {
        const val SIZE_DP = 64
    }
}
