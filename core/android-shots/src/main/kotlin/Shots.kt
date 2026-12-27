import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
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
import buddy.android.surface.home.UserSays
import buddy.android.surface.onboarding.FeatureContext
import buddy.android.surface.onboarding.WakeFilm
import buddy.android.surface.onboarding.WakeScreen
import buddy.android.surface.onboarding.StepStage
import buddy.android.surface.onboarding.steps
import buddy.android.surface.setup.Network
import buddy.android.surface.setup.WifiState
import buddy.android.surface.theme.Look
import buddy.android.surface.theme.Palette
import buddy.android.surface.theme.Palettes
import buddy.android.surface.theme.SurfaceDomain
import java.io.File
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableStateOf
import buddy.android.surface.creature.CreatureCanvas
import buddy.android.surface.creature.rig.InPlace
import java.awt.image.BufferedImage
import java.util.concurrent.CompletableFuture
import java.util.zip.ZipFile
import javax.imageio.ImageIO

/**
 * Renders the app's screens on the JVM, the way the phone would draw them.
 *
 * Everything runs on a fixed seed and a frame clock of its own, so every run draws the same
 * pictures, give or take a frame. `--stills` skips the motion (the GIFs), which is most of the time it takes.
 */
fun main(args: Array<String>) {
    val out = File(args.firstOrNull() ?: "shots").apply { mkdirs() }
    val stills = args.contains("--stills")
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

    fun shot(name: String, palette: Palette, ms: Long = 700L, content: @Composable () -> Unit) {
        Clocked(ctx, palette, 780, 1688, 2f, content).use { c ->
            c.advance(ms, stepMs = 33L)
            c.capture().writePng(File(out, "$name.png"))
        }
    }

    val noop: (String, Boolean) -> Unit = { _, _ -> }
    fun home(state: SurfaceState, mood: Mood, typed: String = "") = @Composable {
        HomeScreen(state, mood, prefill = typed, onPrefillConsumed = {}, onResolve = noop, onFix = {}, onSend = {}, onTimeline = {}, onPlayground = {})
    }

    // A screen with the roaming creature over it, as SurfaceActivity draws it: the stage on
    // a fixed seed, run on a fixed frame clock for [ms] before the picture is taken.
    fun staged(name: String, palette: Palette, state: SurfaceState?, mood: Mood, ms: Long, seed: Long = SEED, screen: @Composable () -> Unit) {
        Staged(ctx, palette, 780, 1688, 2f, seed, mutableStateOf(mood), state?.focusAnchorId, home = state?.quiet == true, screen = screen).use { s ->
            s.clocked.advance(ms, stepMs = 33L)
            s.clocked.capture().writePng(File(out, "$name.png"))
        }
    }
    val looks = listOf("light" to Palettes.light, "dark" to Palettes.dark)
    val talk = morning.copy(
        items = listOf(
            BuddySays("b1", "Morning. Quiet night, everything's handled."),
            UserSays("u1", "Write to Costa that I'm running ten minutes late"),
            BuddySays("b2", "Sent. Costa says no rush, still parking."),
            UserSays("u2", "And read me the renewals"),
        ),
    )
    for ((look, palette) in looks) {
        staged("01-home-$look", palette, morning, Mood.NEEDS_YOU, 6_000L, screen = home(morning, Mood.NEEDS_YOU))
        staged("02-quiet-$look", palette, quiet, Mood.RESTING, 2_500L, screen = home(quiet, Mood.RESTING))
        staged("03-timeline-$look", palette, null, Mood.RESTING, 2_500L, seed = SEED + 2) { TimelineScreen(morning.timeline, onBack = {}, onUndo = {}) }
        shot("04-playground-$look", palette) { PlaygroundScreen(Look.SYSTEM, onLook = {}, onBack = {}, onRawTimeline = {}) }
        staged("05-chat-$look", palette, talk, Mood.WORKING, 3_000L, screen = home(talk, Mood.WORKING))
        // The empty home, through what he does there.
        staged("06-listening-$look", palette, quiet, Mood.LISTENING, 2_100L, screen = home(quiet, Mood.LISTENING))
        staged("07-working-$look", palette, quiet, Mood.WORKING, 1_700L, screen = home(quiet, Mood.WORKING))
        staged("08-typing-$look", palette, quiet, Mood.RESTING, 1_700L, screen = home(quiet, Mood.RESTING, typed = "Write to Costa"))
        staged("09-done-$look", palette, quiet, Mood.DONE, 1_700L, screen = home(quiet, Mood.DONE))

        // The call. buddy holds the dialer role and the phone app is not in the image, so
        // this is the only call screen on the device.
        shot("40-call-ringing-$look", palette, ms = 1_000L) {
            CallScreen(
                CallUi("Priya", "+44 7700 900123", Phase.RINGING, connectedAt = 0L, muted = false, speaker = false),
                onAnswer = {}, onEnd = {}, onMute = {}, onSpeaker = {},
            )
        }
        shot("41-call-active-$look", palette) {
            CallScreen(
                CallUi("Sam", "+44 7700 900456", Phase.ACTIVE, connectedAt = System.currentTimeMillis() - 192_000L, muted = false, speaker = true),
                onAnswer = {}, onEnd = {}, onMute = {}, onSpeaker = {},
            )
        }
    }

    // Every expression, and the creature moving: on a fixed seed and frame clock, with
    // scripted touches, so each run draws the same frames.
    val sheet = expressionSheet(ctx).also { it.writePng(File(out, "50-expressions.png")) }

    // The lock screen (patch 0015): what a locked phone shows once SystemUI hosts
    // BuddyFaceView. The view draws InPlace.pose(mood) in InPlace.place (where the boot
    // animation ends); this draws the same pose there.
    for ((name, mood) in listOf(
        "30-lock-resting" to Mood.RESTING,
        "31-lock-needs-you" to Mood.NEEDS_YOU,
        "32-lock-quiet-hours" to Mood.ASLEEP,
    )) {
        shot(name, Palettes.dark) { LockFaceShot(mood) }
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
        appCount = 64,
        onReadingDone = {},
        networks = networks,
        wifiState = wifiState,
        pin = pin,
        pinConfirming = pinConfirming,
    )
    fun step(name: String, id: String, ctx: FeatureContext = sample()) {
        val s = flow.first { it.id == id }
        for ((look, palette) in looks) shot("$name-$look", palette) { StepStage(s, ctx, onPrimary = {}, onSecondary = {}) }
    }
    step("200-onboarding-hi", "hi")
    step("203-onboarding-wifi", "wifi", sample(networks = nearby, wifiState = WifiState.Scanning))
    step("204-onboarding-pin", "pin", sample(pin = "123", pinConfirming = true))
    step("205-onboarding-old-phone", "old")
    step("206-onboarding-people", "people")
    step("208-onboarding-apps", "apps")
    step("209-onboarding-voice", "voice", sample(voiceCount = 1))
    step("211-onboarding-trust", "trust")
    step("212-onboarding-quiet-hours", "quiet")
    step("215-onboarding-undo", "wrong")
    step("217-onboarding-pocket", "pocket")

    // The README's images, assembled from the above into docs/.
    val docs = File(out, "docs").apply { mkdirs() }
    fun png(name: String) = ImageIO.read(File(out, "$name.png"))
    fun row(name: String, width: Int, vararg shots: String) = panels(shots.map(::png), width).writePng(File(docs, "$name.png"))
    row("home", 360, "02-quiet-light", "01-home-light", "05-chat-light")
    row("talking", 300, "08-typing-light", "06-listening-light", "07-working-light", "09-done-light")
    row("dark", 360, "02-quiet-dark", "01-home-dark", "03-timeline-dark")
    row("timeline", 360, "03-timeline-light", "04-playground-light")
    row("lock", 360, "30-lock-resting", "31-lock-needs-you", "32-lock-quiet-hours")
    row("call", 360, "40-call-ringing-light", "41-call-active-light")
    row("onboarding", 300, "200-onboarding-hi-light", "203-onboarding-wifi-light", "208-onboarding-apps-light", "211-onboarding-trust-light")
    row("onboarding-more", 300, "204-onboarding-pin-light", "206-onboarding-people-light", "209-onboarding-voice-light", "212-onboarding-quiet-hours-light")
    row("dark-more", 300, "05-chat-dark", "07-working-dark", "40-call-ringing-dark", "208-onboarding-apps-dark")
    nameplate(ctx).writePng(File(docs, "wordmark.png"))
    family(ctx).writePng(File(docs, "companions.png"))
    sheet.scaledTo(880).writePng(File(docs, "expressions.png"))
    if (!stills) motion(ctx, docs, home(quiet, Mood.RESTING), home(morning, Mood.NEEDS_YOU), morning.focusAnchorId)
}

/** Everything that moves, as GIFs. */
private fun motion(ctx: Context, docs: File, quiet: @Composable () -> Unit, morning: @Composable () -> Unit, focus: String?) {
    val light = Palettes.light
    // Drawn one after another on this thread, encoded alongside.
    val encoding = ArrayList<CompletableFuture<Void>>()
    fun gif(name: String, width: Int = 300, frames: () -> List<BufferedImage>) {
        val drawn = frames()
        encoding += CompletableFuture.runAsync {
            writeGif(File(docs, "$name.gif"), drawn.map { it.scaledTo(width) }, listOf(GIF_FRAME_MS.toInt()))
        }
    }

    // The first run, start to finish.
    gif("wake") {
        Clocked(ctx, light, 390, 844, 1f) { WakeScreen(onDone = {}) }.use { it.record(WakeFilm.DURATION_MS.toLong() - GIF_FRAME_MS) }
    }
    // At home: looking about, then a job, then done.
    gif("work") {
        val mood = mutableStateOf(Mood.RESTING)
        Staged(ctx, light, 390, 844, 1f, SEED, mood, home = true) { HomeFor(mood.value) }.use { s ->
            s.clocked.advance(800L)
            val a = s.clocked.record(2_600L)
            mood.value = Mood.LISTENING
            val b = s.clocked.record(1_800L)
            mood.value = Mood.WORKING
            val c = s.clocked.record(4_000L)
            mood.value = Mood.DONE
            val d = s.clocked.record(1_600L)
            mood.value = Mood.RESTING
            a + b + c + d + s.clocked.record(1_800L)
        }
    }
    // Something needs you: he is resting, the brief arrives needing you, he walks to the
    // card and perches on its corner.
    gif("perch") {
        val mood = mutableStateOf(Mood.RESTING)
        Staged(ctx, light, 390, 844, 1f, SEED + 1, mood, focus, screen = morning).use { s ->
            s.clocked.advance(1_200L)
            val a = s.clocked.record(800L)
            mood.value = Mood.NEEDS_YOU
            a + s.clocked.record(5_200L)
        }
    }
    // Picked up, thrown hard, bounced about, dizzy where he lands, and home again.
    gif("toss") {
        Staged(ctx, light, 390, 844, 1f, SEED + 3, mutableStateOf(Mood.RESTING), home = true, screen = quiet).use { s ->
            s.clocked.advance(1_500L)
            val a = s.clocked.record(500L)
            s.toss(dx = -30f, dy = -160f, vx = 1500f, vy = -2100f)
            a + s.clocked.record(6_500L)
        }
    }
    gif("moods", width = 240) { moodCycle(ctx) }
    bootGif(File(docs, "boot.gif"))
    encoding.forEach { it.join() }
}

@Composable
private fun HomeFor(mood: Mood) {
    val state = SurfaceState(status = "brief 7:30", handledToday = 31, nextUp = "Sam, Sunday around 3")
    HomeScreen(state, mood, "", {}, { _, _ -> }, {}, {}, {}, {})
}

/** The fixed seed every staged shot starts from. */
private const val SEED = 7L

@Composable
private fun LockFaceShot(mood: Mood) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        // Where BuddyFaceView puts the face: the boot animation's placement, in dp here.
        val place = InPlace.place(maxWidth.value, maxHeight.value)
        val side = (place.right - place.left).dp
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
