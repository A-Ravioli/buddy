package buddy.android.automation

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.Display
import android.view.KeyEvent
import android.view.WindowInsets
import android.view.WindowManager
import buddy.android.BuddyApp
import buddy.android.capture.BuddyContentCaptureService
import buddy.android.device.Apps
import buddy.android.surface.home.WATCH_FOOT
import buddy.automation.Hands
import buddy.automation.Look
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/**
 * The phone buddy uses while you use yours: a second display with no glass, where he opens
 * apps, looks at them and touches them. Nothing he does here moves what is on the real screen.
 *
 * Its pixels land in an [ImageReader], which is both what he looks at and what you see when you
 * watch him ([onFrame], at most [FPS] times a second and only when something moves). One app at a time. [close] takes the display away and its apps with it.
 *
 * It needs ADD_TRUSTED_DISPLAY, which the platform-signed app holds; without it apps launch but
 * ignore the touches. An app that marks its window secure comes out black here, and he will say
 * he can't see it.
 */
class BackgroundScreen(private val context: Context, private val onFrame: (Bitmap) -> Unit) : Hands, AutoCloseable {
    private val height = fittingHeight(context)
    private val thread = HandlerThread("buddy-screen").apply { start() }
    private val handler = Handler(thread.looper)
    private val reader = ImageReader.newInstance(WIDTH, height, PixelFormat.RGBA_8888, 3)
    private val display: VirtualDisplay = context.getSystemService(DisplayManager::class.java)
        .createVirtualDisplay("buddy", WIDTH, height, DENSITY, reader.surface, FLAGS)
    private val input = InputInjector(context, display.display.displayId)

    /** What is on it now. */
    @Volatile
    private var frame: Bitmap? = null

    @Volatile
    private var lastFrameAt = 0L

    /** When an app was last put on it, until that app has drawn something. */
    @Volatile
    private var openedAt = 0L

    /** The app that is open, by package. */
    @Volatile
    var app: String? = null
        private set

    init {
        // Left alone, Android puts the keyboard for a screen like this on the real one, so it
        // would come up over whatever you are doing each time he typed. He types without it.
        try {
            context.getSystemService(WindowManager::class.java)
                .setDisplayImePolicy(display.display.displayId, WindowManager.DISPLAY_IME_POLICY_HIDE)
        } catch (t: Throwable) {
            Log.w(BuddyApp.TAG, "his keyboard may show on the real screen", t)
        }
        reader.setOnImageAvailableListener({ grab() }, handler)
    }

    /** Takes the newest frame. Skipped ones come back once the pace allows, so the last is never lost. */
    private fun grab() {
        val wait = lastFrameAt + 1000 / FPS - SystemClock.uptimeMillis()
        if (wait > 0) {
            handler.removeCallbacksAndMessages(LATE)
            handler.postDelayed(::grab, LATE, wait)
            return
        }
        try {
            reader.acquireLatestImage()?.use { image ->
                val plane = image.planes[0]
                // Rows can be padded, so copy at the padded width and crop to the real one.
                val padded = Bitmap.createBitmap(plane.rowStride / plane.pixelStride, height, Bitmap.Config.ARGB_8888)
                padded.copyPixelsFromBuffer(plane.buffer)
                val now = if (padded.width == WIDTH) padded else Bitmap.createBitmap(padded, 0, 0, WIDTH, height)
                frame = now
                onFrame(now)
                lastFrameAt = SystemClock.uptimeMillis()
            }
        } catch (t: Throwable) {
            Log.w(BuddyApp.TAG, "lost a frame", t)
        }
    }

    override fun open(app: String): Boolean {
        val found = Apps.match(app, Apps.launchable(context)) ?: return false
        return launch(found.packageName, display.display.displayId)
    }

    override fun look(): Look? {
        val pkg = app ?: return null
        val frame = frame ?: return null
        val png = ByteArrayOutputStream().also { frame.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        return Look(png, frame.width, frame.height, BuddyContentCaptureService.latest[pkg])
    }

    override fun tap(x: Int, y: Int): Boolean = input.tap(x, y)

    override fun type(x: Int, y: Int, text: String): Boolean {
        if (!input.tap(x, y)) return false
        Thread.sleep(FOCUS_MS)
        return input.type(text)
    }

    override fun scroll(down: Boolean): Boolean {
        val x = WIDTH / 2
        val (from, to) = if (down) height * 3 / 4 to height / 4 else height / 4 to height * 3 / 4
        return input.swipe(x, from, x, to)
    }

    override fun back(): Boolean = input.key(KeyEvent.KEYCODE_BACK)

    /** Until the picture has held still for a moment, or long enough. An app that is only just starting gets longer to appear. */
    override fun settle() {
        val appears = SystemClock.uptimeMillis() + OPEN_MAX_MS
        while (lastFrameAt < openedAt && SystemClock.uptimeMillis() < appears) Thread.sleep(60)
        openedAt = 0L
        val deadline = SystemClock.uptimeMillis() + SETTLE_MAX_MS
        Thread.sleep(SETTLE_MS)
        while (SystemClock.uptimeMillis() < deadline && SystemClock.uptimeMillis() - lastFrameAt < SETTLE_MS) Thread.sleep(60)
    }

    // The same task moves between displays, so what was typed and where it had got to go with it.
    override fun handOver(): Boolean = app?.let { launch(it, Display.DEFAULT_DISPLAY) } ?: false
    override fun takeBack(): Boolean = app?.let { launch(it, display.display.displayId) } ?: false

    private fun launch(pkg: String, displayId: Int): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        // Opening what is already open may change nothing, so there is no new picture to wait for.
        if (displayId == display.display.displayId && (pkg != app || frame == null)) openedAt = SystemClock.uptimeMillis()
        return try {
            context.startActivity(
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                ActivityOptions.makeBasic().setLaunchDisplayId(displayId).toBundle(),
            )
            app = pkg
            true
        } catch (t: Throwable) {
            Log.w(BuddyApp.TAG, "could not open $pkg on display $displayId", t)
            false
        }
    }

    override fun close() {
        display.release()
        handler.post { reader.close() }
        thread.quitSafely()
    }

    private companion object {
        /** Smaller than the real screen: enough to read, and a quarter of the pixels to send and draw. */
        /** When there is no telling what it has to fit. */
        const val HEIGHT = 1380
        const val DENSITY = 280
        const val FPS = 15
        const val FOCUS_MS = 250L
        const val SETTLE_MS = 350L
        const val SETTLE_MAX_MS = 2_500L
        const val OPEN_MAX_MS = 10_000L
        val LATE = Any()

        /** Its own content and focus, real touch, and nothing left behind on the phone when it goes. */
        const val FLAGS = DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC or
            DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY or
            DisplayManager.VIRTUAL_DISPLAY_FLAG_SUPPORTS_TOUCH or
            DisplayManager.VIRTUAL_DISPLAY_FLAG_TRUSTED or
            DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_FOCUS or
            DisplayManager.VIRTUAL_DISPLAY_FLAG_DESTROY_CONTENT_ON_REMOVAL

        /**
         * As tall as will exactly fill the real screen when he is watched: all of it but the clock
         * at the top and the controls at the foot ([WATCH_FOOT]).
         */
        fun fittingHeight(context: Context): Int = runCatching {
            val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
            val window = context.createDisplayContext(display).createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
            val m = window.getSystemService(WindowManager::class.java).maximumWindowMetrics
            val bars = m.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars())
            fitted(m.bounds.width(), m.bounds.height(), bars.top, bars.bottom, (WATCH_FOOT.value * window.resources.displayMetrics.density).roundToInt())
        }.getOrDefault(HEIGHT)
    }
}

/** How wide the background screen is, in pixels. */
internal const val WIDTH = 720

/**
 * The background screen's height, for it to fill a [width] x [height] screen that keeps [top] for
 * the clock, [bottom] for the navigation bar and [foot] for the controls. Even, as encoders and
 * some apps like it, and never so short or tall that an app would lay itself out strangely.
 */
internal fun fitted(width: Int, height: Int, top: Int, bottom: Int, foot: Int): Int {
    val room = (height - top - bottom - foot).coerceAtLeast(0)
    return (WIDTH * room / width.coerceAtLeast(1)).coerceIn(1000, 1600) / 2 * 2
}
