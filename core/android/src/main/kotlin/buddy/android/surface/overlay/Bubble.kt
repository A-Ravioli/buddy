package buddy.android.surface.overlay

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.PixelFormat
import android.graphics.RectF
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Display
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
import buddy.android.surface.creature.stage.Crossing
import buddy.android.surface.creature.stage.Spot
import buddy.android.surface.creature.stage.alive
import buddy.android.surface.theme.Look
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random
import buddy.android.surface.creature.brain.Rect as BrainRect

/**
 * buddy when you are in an app: small, at the edge of the screen, on top of whatever it is. He
 * is how you get back, since the phone has no home button that means anything else. Tap him to
 * go to him; hold him to talk from where you are; drag him out of the way.
 *
 * He is the same one as in the home, so he doesn't appear: he jumps out of it, from where he was
 * standing to where he was last left ([Flight]), and when you go back he jumps into his place
 * there ([flyTo]).
 *
 * Plain Views on the window manager, drawn with the lock screen's painter. Once he is down he
 * blinks and looks about now and then, and draws nothing in between. Main thread only.
 */
object Bubble {
    private var view: BubbleView? = null
    private var flight: Flight? = null
    /** The [flight] is the one home. */
    private var goingBack = false

    /** Where he was last put, as shares of the screen: he stays where he is left. */
    private var restX = 1f
    private var restY = 0.62f

    /** Where he is now, over an app; null when he isn't. */
    val spot: Spot? get() = flight?.spot ?: view?.spot

    /**
     * Puts him over the app, out of where he [was] when he was somewhere. [out] is called once he is drawn
     * here, so whoever had him can let go. Safe to call when he is already there, or half way home.
     */
    fun show(context: Context, was: Spot? = null, out: () -> Unit = {}) {
        var from = was
        if (view != null) {
            if (!goingBack) return
            // Away again before he had got home: he turns round where he is.
            from = spot
            hide()
        }
        try {
            val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
            val over = context.applicationContext.createDisplayContext(display)
                .createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
            val wm = over.getSystemService(WindowManager::class.java)
            val screen = wm.maximumWindowMetrics.bounds
            val v = BubbleView(over, wm, screen.width(), screen.height(), restX, restY)
            val still = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
            val flies = from != null && !still
            if (flies) v.alpha = 0f
            wm.addView(v, v.params)
            view = v
            if (flies) {
                val f = Flight(over, from!!, v.spot, v.screen, v.skin, v.eyes, out, { null }) { land(wm, it) }
                wm.addView(f, f.params)
                flight = f
            } else {
                v.arrive()
                v.post(out)
            }
        } catch (t: Throwable) {
            Log.w(BuddyApp.TAG, "could not put buddy over the app", t)
            hide()
        }
    }

    /** Down: the small one takes over from the one in the air, which goes once that has been drawn. */
    private fun land(wm: WindowManager, f: Flight) {
        val v = view ?: return
        if (flight !== f) return
        v.alpha = 1f
        v.postOnAnimation { v.postOnAnimation { if (flight === f) { flight = null; runCatching { wm.removeView(f) } } } }
    }

    /** Back into the home, to wherever [place] says his is by the time he gets there. He stays drawn there until [hide]. */
    fun flyTo(place: () -> Spot?, landed: (Spot) -> Unit) {
        val small = view
        val from = spot
        val to = place() ?: from ?: return
        if (small == null || from == null) return landed(to)
        try {
            val wm = small.context.getSystemService(WindowManager::class.java)
            val before = flight
            val f = Flight(small.context, from, to, small.screen, small.skin, small.eyes, {
                small.alpha = 0f
                before?.let { runCatching { wm.removeView(it) } }
            }, place) { if (flight === it) landed(it.spot) }
            wm.addView(f, f.params)
            flight = f
            goingBack = true
        } catch (t: Throwable) {
            Log.w(BuddyApp.TAG, "could not jump back", t)
            landed(to)
        }
    }

    fun hide() {
        for (v in listOfNotNull(flight, view)) runCatching { v.context.getSystemService(WindowManager::class.java).removeViewImmediate(v) }
        view?.let { restX = it.restX; restY = it.restY }
        flight = null
        view = null
        goingBack = false
    }

    /** Something is about to arrive at the top of the screen, and he knows. Any thread. */
    fun glanceUp() {
        Handler(Looper.getMainLooper()).post { view?.glanceUp() }
    }
}

/** A window for him to be in, over everything, in the screen's own pixels from its very corner. */
private fun overlay(width: Int, height: Int, flags: Int) = WindowManager.LayoutParams(
    width, height, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or flags,
    PixelFormat.TRANSLUCENT,
).apply {
    gravity = Gravity.TOP or Gravity.START
    fitInsetsTypes = 0
    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
}

/**
 * Him in the air between the home and his place over an app. The window is the whole screen,
 * because a small one dragged along a curve lags behind itself; it takes no touches, and as a
 * trusted overlay it doesn't stop the app under it taking them. It is there for half a second.
 */
@SuppressLint("ViewConstructor")
private class Flight(
    context: Context, from: Spot, to: Spot, screen: BrainRect,
    private val skin: Skin, private val eyes: Int,
    private var out: (() -> Unit)?, private val place: () -> Spot?, private val landed: (Flight) -> Unit,
) : View(context) {
    private val crossing = Crossing(from, to, screen)
    private val painter = FacePainter()
    private val bounds = RectF()
    private var last = 0L
    private var finished = false
    val spot: Spot get() = crossing.spot

    val params = overlay(
        WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
    ).apply { setTrustedOverlay() }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        if (!finished) place()?.let { crossing.to = it }
        if (!finished) crossing.step(if (last == 0L) 0f else (now - last).toFloat())
        last = now
        val s = crossing.spot
        bounds.set(s.x - s.size / 2f, s.y - s.size / 2f, s.x + s.size / 2f, s.y + s.size / 2f)
        painter.draw(canvas, bounds, crossing.pose, skin, eyes, eyes)
        out?.let { out = null; post(it) }
        when {
            !crossing.done -> postInvalidateOnAnimation()
            !finished -> { finished = true; post { landed(this) } }
        }
    }
}

@SuppressLint("ViewConstructor")
private class BubbleView(
    context: Context, private val wm: WindowManager,
    private val screenWidth: Int, private val screenHeight: Int, atX: Float, atY: Float,
) : View(context) {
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
    val skin = if (dark) Skin.WHITE else Skin.ORANGE
    val eyes = if (dark) 0xFF000000.toInt() else 0xFFF6F4F1.toInt()

    private val margin = (6 * density).toInt()
    val params = overlay(size, size, 0).apply {
        x = if (atX < 0.5f) margin else screenWidth - size - margin
        y = (atY * screenHeight).toInt().coerceIn(0, screenHeight - size)
    }

    val screen = BrainRect(0f, 0f, screenWidth.toFloat(), screenHeight.toFloat())
    val spot: Spot get() = Spot(params.x + size / 2f, params.y + size / 2f, size.toFloat())
    val restX: Float get() = if (params.x + size / 2 < screenWidth / 2) 0f else 1f
    val restY: Float get() = params.y / screenHeight.toFloat()

    init {
        contentDescription = "buddy. Tap to go back to him, hold to talk."
    }

    /** From nowhere, when there is nowhere he was. */
    fun arrive() {
        scaleX = 0f
        scaleY = 0f
        animate().scaleX(1f).scaleY(1f).setDuration(320).setInterpolator(OvershootInterpolator(2f)).start()
    }

    fun glanceUp() {
        removeCallbacks(moment)
        look(0f, -1f)
        postDelayed(moment, 1_800L)
    }

    private fun look(x: Float, y: Float) {
        animator.animateTo(Expression.RESTING.pose.copy(gazeX = x, gazeY = y), react = true)
        blinker.now(clock)
        last = 0L
        invalidate()
    }

    // ---- alive, in moments

    private val moment = object : Runnable {
        override fun run() {
            val away = animator.target == Expression.RESTING.pose && random.nextBoolean()
            if (away) look(random.nextFloat() * 2 - 1, random.nextFloat() - 0.5f) else look(0f, 0f)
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
        params.y = y.coerceIn(0, screenHeight - size)
        runCatching { wm.updateViewLayout(this, params) }
    }

    /** Lets go: he slides to whichever side is nearer. */
    private fun toEdge() {
        val right = screenWidth - size - margin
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
