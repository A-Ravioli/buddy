import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Density
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import buddy.android.surface.call.CallScreen
import buddy.android.surface.call.CallUi
import buddy.android.surface.call.Phase
import buddy.android.surface.creature.Mood
import buddy.android.surface.home.Affordance
import buddy.android.surface.home.BuddySays
import buddy.android.surface.home.Decision
import buddy.android.surface.home.Handled
import buddy.android.surface.home.HandledRow
import buddy.android.surface.home.HomeScreen
import buddy.android.surface.home.PlaygroundScreen
import buddy.android.surface.home.SuggestedReply
import buddy.android.surface.home.SurfaceState
import buddy.android.surface.home.TimelineEntry
import buddy.android.surface.home.TimelineScreen
import buddy.android.surface.onboarding.FeatureContext
import buddy.android.surface.onboarding.WakeScreen
import buddy.android.surface.onboarding.StepStage
import buddy.android.surface.onboarding.steps
import buddy.android.surface.setup.Network
import buddy.android.surface.setup.WifiState
import buddy.android.surface.theme.BuddyTheme
import buddy.android.surface.theme.Palette
import buddy.android.surface.theme.Palettes
import buddy.android.surface.theme.SurfaceDomain
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Brush
import buddy.android.surface.creature.CreatureCanvas
import buddy.android.surface.creature.rig.InPlace
import buddy.android.surface.creature.rig.RigLayout
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.util.zip.ZipFile
import javax.imageio.ImageIO

/**
 * Renders the app's screens on the JVM, the way the phone would draw them.
 *
 * A second argument of `--frames` also writes the wake-up as a dense frame sequence into
 * `wake-frames/`, which is what the README's animation is made of. It is off by default
 * because it renders in real time and writes a hundred files.
 */
fun main(args: Array<String>) {
    val out = File(args.firstOrNull() ?: "shots").apply { mkdirs() }
    val frames = args.contains("--frames")
    val ctx: Context = object : ContextWrapper(null) {
        override fun getApplicationContext(): Context = this
        override fun getFilesDir(): File = File(out, "files").apply { mkdirs() }
        // No system services on a host: setup's Wi-Fi joiner asks for some as the
        // walk-through starts, and gets none, as on a phone without them.
        override fun getSystemServiceName(serviceClass: Class<*>): String? = null
        override fun getSystemService(name: String): Any? = null
    }
    val morning = SurfaceState(
        status = "brief 7:30",
        handledToday = 31,
        nextUp = "Sam, Sunday around 3",
        items = listOf(
            BuddySays("b1", "Morning. Quiet night. Two things need you, everything else is handled."),
            Decision("d1", SurfaceDomain.CALENDAR, "Calendar · from the dentist", "Move Thursday's dentist to 3:15pm?", "Reception asked to shift it. You're free then, and it clears the 4pm with Priya.", "Move it", "Keep 11am"),
            SuggestedReply("s1", SurfaceDomain.MESSAGES, "Sam · WhatsApp · close contact", "are we still on for sunday? and can you bring the drill", "yep, 2ish. drill's already in the car"),
            Handled("h1", "since last night", listOf(
                HandledRow(SurfaceDomain.EMAIL, "Email", "23 filed, 4 unsubscribed"),
                HandledRow(SurfaceDomain.MESSAGES, "Messages", "6 logistics replies"),
                HandledRow(SurfaceDomain.DELIVERIES, "Parcel", "Needed a signature, so it comes Monday when you're home"),
            )),
        ),
        timeline = listOf(
            TimelineEntry("t1", "8:04", SurfaceDomain.MESSAGES, "Sent a message to Sam: “closer to 3 actually, see you then”", "spoken command", Affordance.UNDO),
            TimelineEntry("t2", "7:52", SurfaceDomain.EMAIL, "Archived an email", "receipts and newsletters you never open", Affordance.UNDO),
            TimelineEntry("t3", "7:51", SurfaceDomain.EMAIL, "Unsubscribed", "10+ emails archived unread", Affordance.UNDO),
            TimelineEntry("t4", "7:40", SurfaceDomain.DELIVERIES, "Holding: Reschedule delivery to Monday", "needs a signature; you're out all day", null),
            TimelineEntry("t5", "7:12", SurfaceDomain.MONEY, "Filed a Monzo login code", "no flow in progress, never forwarded", Affordance.KEPT),
            TimelineEntry("t6", "23:10", SurfaceDomain.CALLS, "Took a message from an unknown caller", "quiet hours, not on the emergency list", null),
        ),
    )
    val quiet = SurfaceState(status = "brief 7:30", handledToday = 31, nextUp = "Sam, Sunday around 3", items = listOf(BuddySays("brief", "Nothing needs you.")))

    fun shot(name: String, palette: Palette, frames: Int = 3, content: @Composable () -> Unit) {
        val scene = ImageComposeScene(width = 780, height = 1688, density = Density(2f)) {
            CompositionLocalProvider(LocalContext provides ctx) { BuddyTheme(palette) { content() } }
        }
        var t = 0L
        repeat(frames) { t += 16_000_000L; scene.render(t) }
        val img = scene.render(t + 16_000_000L)
        File(out, "$name.png").writeBytes(img.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        scene.close()
        println("wrote $name")
    }

    val noop: (String, Boolean) -> Unit = { _, _ -> }
    fun home(state: SurfaceState, mood: Mood) = @Composable {
        HomeScreen(state, mood, prefill = "", onPrefillConsumed = {}, onResolve = noop, onFix = {}, onSend = {}, onTimeline = {}, onPlayground = {})
    }

    // A screen with the roaming creature over it, as SurfaceActivity draws it: the stage on
    // a fixed seed, run on a fixed frame clock for [ms] before the picture is taken.
    fun staged(name: String, palette: Palette, state: SurfaceState?, mood: Mood, ms: Long, seed: Long = SEED, screen: @Composable () -> Unit) {
        Staged(ctx, palette, 780, 1688, 2f, seed, mutableStateOf(mood), state?.focusAnchorId, screen).use { s ->
            s.clocked.advance(ms, stepMs = 33L)
            s.clocked.capture().writePng(File(out, "$name.png"))
        }
    }
    staged("01-home-ink", Palettes.ink, morning, Mood.NEEDS_YOU, 6_000L, screen = home(morning, Mood.NEEDS_YOU))
    staged("02-quiet-ink", Palettes.ink, quiet, Mood.RESTING, 2_500L, screen = home(quiet, Mood.RESTING))
    staged("03-timeline-ink", Palettes.ink, null, Mood.RESTING, 2_500L, seed = SEED + 2) { TimelineScreen(morning.timeline, onBack = {}, onUndo = {}) }
    staged("05-home-colour", Palettes.colour(), morning, Mood.NEEDS_YOU, 6_000L, screen = home(morning, Mood.NEEDS_YOU))
    staged("06-home-green", Palettes.green, morning, Mood.NEEDS_YOU, 6_000L, screen = home(morning, Mood.NEEDS_YOU))
    staged("07-quiet-colour", Palettes.colour(), quiet, Mood.RESTING, 2_500L, screen = home(quiet, Mood.RESTING))
    staged("04-playground", Palettes.ink, null, Mood.RESTING, 1_500L) { PlaygroundScreen(onBack = {}, onRawTimeline = {}) }

    // The call. buddy holds the dialer role and the phone app is not in the image, so this
    // is the only call screen on the device.
    shot("40-call-ringing", Palettes.ink) {
        CallScreen(
            CallUi("Priya", "+44 7700 900123", Phase.RINGING, connectedAt = 0L, muted = false, speaker = false),
            onAnswer = {}, onEnd = {}, onMute = {}, onSpeaker = {},
        )
    }
    shot("41-call-active", Palettes.ink) {
        CallScreen(
            CallUi("Sam", "+44 7700 900456", Phase.ACTIVE, connectedAt = System.currentTimeMillis() - 192_000L, muted = false, speaker = true),
            onAnswer = {}, onEnd = {}, onMute = {}, onSpeaker = {},
        )
    }

    // Every expression, and the creature moving: on a fixed seed and frame clock, with
    // scripted touches, so each run draws the same frames.
    val sheet = expressionSheet(ctx).also { it.writePng(File(out, "50-expressions.png")) }
    val motion = File(out, "motion").apply { mkdirs() }
    // Wander on the quiet home: wait for it to set off on its own, then follow it.
    val roam = Staged(ctx, Palettes.ink, 390, 844, 1f, SEED, mutableStateOf(Mood.RESTING), screen = home(quiet, Mood.RESTING)).use { s ->
        check(s.runUntil(40_000L) { it.wandering }) { "the creature never set off" }
        s.clocked.advance(300L)
        s.clocked.record(7_000L)
    }
    // Something needs you: it is resting, the brief arrives needing you, it walks to the
    // card and perches on its corner.
    val perch = run {
        val mood = mutableStateOf(Mood.RESTING)
        Staged(ctx, Palettes.ink, 390, 844, 1f, SEED + 1, mood, morning.focusAnchorId, home(morning, Mood.NEEDS_YOU)).use { s ->
            s.clocked.advance(1_200L)
            val a = s.clocked.record(800L)
            mood.value = Mood.NEEDS_YOU
            a + s.clocked.record(5_200L)
        }
    }
    // Picked up, thrown hard, bounced about, and dizzy where it lands.
    val toss = Staged(ctx, Palettes.ink, 390, 844, 1f, SEED + 3, mutableStateOf(Mood.RESTING), screen = home(quiet, Mood.RESTING)).use { s ->
        s.clocked.advance(1_500L)
        val a = s.clocked.record(500L)
        s.toss(dx = -30f, dy = -220f, vx = 1500f, vy = -2100f)
        a + s.clocked.record(6_000L)
    }
    val moods = moodCycle(ctx)
    for ((name, frames) in listOf("roam" to roam, "perch" to perch, "toss" to toss, "moods" to moods)) {
        val dir = File(motion, name).apply { mkdirs() }
        frames.forEachIndexed { i, f -> f.writePng(File(dir, "%03d.png".format(i))) }
    }

    // The wake-up, sampled over real time: the effect uses delays, the animations use the frame clock.
    // Just the wake: the walk-through after it starts setup, which needs a phone.
    run {
        val scene = ImageComposeScene(width = 780, height = 1688, density = Density(2f)) {
            CompositionLocalProvider(LocalContext provides ctx) { BuddyTheme(Palettes.mono) { WakeScreen(onDone = {}) } }
        }
        val start = System.nanoTime()
        val wanted = sortedMapOf(400L to "a", 1500L to "b", 2900L to "c", 4400L to "d")
        while (wanted.isNotEmpty()) {
            val ms = (System.nanoTime() - start) / 1_000_000L
            val img = scene.render(System.nanoTime() - start)
            val due = wanted.headMap(ms + 1)
            if (due.isNotEmpty()) {
                val (at, tag) = due.entries.first()
                File(out, "10-wake-$tag-${at}ms.png").writeBytes(img.encodeToData(EncodedImageFormat.PNG)!!.bytes)
                wanted.remove(at)
                println("wrote wake $tag")
            }
            Thread.sleep(16)
        }
        scene.close()
    }

    // The same wake-up as a frame sequence, for the animation in the README. One scene
    // rendered against the wall clock: the sequence uses delays as well as the frame
    // clock, so it cannot be stepped faster than it really runs. A frame costs more than
    // the interval asked for, so each one carries the millisecond it was taken at and
    // whatever assembles them can play them back at the speed they happened.
    val wake = ArrayList<Pair<Long, BufferedImage>>()
    if (frames) {
        val dir = File(out, "wake-frames").apply { mkdirs() }
        // Half the size of a still, and one pixel per dp: a frame then costs about a
        // third of what a still does, which is the difference between a sequence at 9 and
        // at 25 a second. The animation is shown small anyway.
        val scene = ImageComposeScene(width = 390, height = 844, density = Density(1f)) {
            CompositionLocalProvider(LocalContext provides ctx) { BuddyTheme(Palettes.mono) { WakeScreen(onDone = {}) } }
        }
        val start = System.nanoTime()
        var i = 0
        var nextAt = 0L
        while (true) {
            val ms = (System.nanoTime() - start) / 1_000_000L
            val img = scene.render(System.nanoTime() - start)
            if (ms >= nextAt) {
                val bytes = img.encodeToData(EncodedImageFormat.PNG)!!.bytes
                File(dir, "%03d-%dms.png".format(i++, ms)).writeBytes(bytes)
                wake += ms to ImageIO.read(ByteArrayInputStream(bytes))
                nextAt = ms + 60
            }
            if (ms > 5_400) break
            Thread.sleep(8)
        }
        scene.close()
        println("wrote $i wake frames")
    }

    // The lock screen (patch 0015): what a locked phone shows once SystemUI hosts
    // BuddyFaceView. The view draws InPlace.pose(mood) in InPlace.place (where the boot
    // animation ends), with the glow for NEEDS_YOU; this draws the same pose and glow there.
    for ((name, mood) in listOf(
        "30-lock-resting" to Mood.RESTING,
        "31-lock-needs-you" to Mood.NEEDS_YOU,
        "32-lock-quiet-hours" to Mood.ASLEEP,
    )) {
        shot(name, Palettes.ink) { LockFaceShot(mood) }
    }

    // The walk-through, drawn a step at a time through the same StepStage the live flow
    // uses, with sample state where the step would read the phone.
    val flow = steps(includeSetup = true)
    val nearby = listOf(
        Network("Pantry", secured = true, level = -46),
        Network("Pantry 5G", secured = true, level = -58),
        Network("BT-KQ7R9M", secured = true, level = -67),
        Network("The Larch", secured = true, level = -71),
        Network("virginmedia-guest", secured = false, level = -79),
    )
    fun sample(
        voiceCount: Int = 0,
        networks: List<Network> = emptyList(),
        wifiState: WifiState = WifiState.Off,
        pin: String = "",
        pinConfirming: Boolean = false,
    ) = FeatureContext(
        voiceCount = voiceCount,
        people = 412,
        quietHours = "23:00 – 07:00",
        readingDone = false,
        onReadingDone = {},
        networks = networks,
        wifiState = wifiState,
        pin = pin,
        pinConfirming = pinConfirming,
    )
    fun step(name: String, id: String, ctx: FeatureContext = sample()) {
        val s = flow.first { it.id == id }
        // Onboarding runs under the mono palette in SurfaceActivity, so it is drawn in mono.
        shot(name, Palettes.mono, frames = 6) { StepStage(s, ctx, onPrimary = {}, onSecondary = {}) }
    }
    step("200-onboarding-hi", "hi")
    step("203-onboarding-wifi", "wifi", sample(networks = nearby, wifiState = WifiState.Scanning))
    step("204-onboarding-pin", "pin", sample(pin = "123", pinConfirming = true))
    step("205-onboarding-old-phone", "old")
    step("206-onboarding-people", "people")
    step("209-onboarding-voice", "voice", sample(voiceCount = 1))
    step("211-onboarding-trust", "trust")
    step("212-onboarding-quiet-hours", "quiet")
    step("215-onboarding-undo", "wrong")
    step("217-onboarding-pocket", "pocket")

    // The README's images, assembled from the above into docs/.
    val docs = File(out, "docs").apply { mkdirs() }
    fun png(name: String) = ImageIO.read(File(out, "$name.png"))
    panels(listOf(png("01-home-ink"), png("02-quiet-ink"), png("03-timeline-ink")), 360).writePng(File(docs, "home.png"))
    panels(listOf(png("01-home-ink"), png("05-home-colour"), png("06-home-green")), 360).writePng(File(docs, "schemes.png"))
    panels(listOf(png("30-lock-resting"), png("31-lock-needs-you"), png("32-lock-quiet-hours")), 360).writePng(File(docs, "lock.png"))
    panels(listOf(png("40-call-ringing"), png("41-call-active")), 360).writePng(File(docs, "call.png"))
    panels(listOf(png("200-onboarding-hi"), png("203-onboarding-wifi"), png("205-onboarding-old-phone"), png("211-onboarding-trust")), 300)
        .writePng(File(docs, "onboarding.png"))
    sheet.scaledTo(880).writePng(File(docs, "expressions.png"))
    val gifW = 300
    writeGif(File(docs, "roam.gif"), roam.map { it.scaledTo(gifW) }, listOf(GIF_FRAME_MS.toInt()))
    writeGif(File(docs, "perch.gif"), perch.map { it.scaledTo(gifW) }, listOf(GIF_FRAME_MS.toInt()))
    writeGif(File(docs, "toss.gif"), toss.map { it.scaledTo(gifW) }, listOf(GIF_FRAME_MS.toInt()))
    writeGif(File(docs, "moods.gif"), moods.map { it.scaledTo(240) }, listOf(GIF_FRAME_MS.toInt()))
    if (wake.isNotEmpty()) {
        // Played back at the pace the frames were taken, holding the last one a moment.
        val delays = wake.zipWithNext { a, b -> (b.first - a.first).toInt() } + 1_500
        writeGif(File(docs, "wake.gif"), wake.map { it.second.scaledTo(gifW) }, delays)
    }
    bootGif(File(docs, "boot.gif"))
}

/** The fixed seed every staged shot starts from. */
private const val SEED = 7L

@Composable
private fun LockFaceShot(mood: Mood) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        // Where BuddyFaceView puts the face: the boot animation's placement, in dp here.
        val place = InPlace.place(maxWidth.value, maxHeight.value)
        val side = (place.right - place.left).dp
        val glow = InPlace.glow(mood)
        if (glow > 0f) {
            // BuddyFaceView's glow: solid to the body's edge, out to 1.6 times its radius.
            Canvas(Modifier.fillMaxSize()) {
                val c = androidx.compose.ui.geometry.Offset((place.left + place.right) / 2f * density, (place.top + place.bottom) / 2f * density)
                val edge = side.toPx() * RigLayout.BODY_RADIUS / RigLayout.UNITS
                val outer = edge * 1.6f
                drawCircle(
                    Brush.radialGradient(
                        0f to Color.White, edge / outer to Color.White, 1f to Color.White.copy(alpha = 0f),
                        center = c, radius = outer,
                    ),
                    radius = outer,
                    center = c,
                    alpha = glow,
                )
            }
        }
        CreatureCanvas(InPlace.pose(mood), modifier = Modifier.offset(place.left.dp, place.top.dp), size = side)
    }
}

/**
 * The boot animation as a GIF: the frames :platform:bootanimation packs for surfaceflinger
 * (part0 once, then one pass of the part1 loop), cropped to the face and halved.
 */
private fun bootGif(file: File) {
    val zip = System.getProperty("buddy.bootZip")?.let(::File)
    if (zip == null || !zip.exists()) {
        println("no bootanimation.zip, skipping boot.gif")
        return
    }
    val frames = ArrayList<Pair<String, BufferedImage>>()
    var fps = 24
    ZipFile(zip).use { z ->
        z.getInputStream(z.getEntry("desc.txt")).bufferedReader().readLine()?.split(" ")?.getOrNull(2)?.toIntOrNull()?.let { fps = it }
        for (e in z.entries().toList().sortedBy { it.name }) {
            if (!e.name.endsWith(".png")) continue
            frames += e.name to ImageIO.read(z.getInputStream(e))
        }
    }
    val first = frames.first().second
    // The face sits at 0.42 of the height; keep a square-ish window around it.
    val w = first.width
    val h = first.width * 10 / 9
    val y = (first.height * 0.42f - h / 2f).toInt().coerceAtLeast(0)
    val images = frames.map { it.second.cropped(0, y, w, h).scaledTo(w / 2) }
    val delays = List(images.size) { i -> if (i == images.lastIndex) 600 else 1000 / fps }
    writeGif(file, images, delays)
}
