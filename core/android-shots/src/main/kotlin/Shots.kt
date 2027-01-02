import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import buddy.android.device.PastCall
import buddy.android.device.TextLine
import buddy.android.device.TextThread
import buddy.android.surface.call.CallScreen
import buddy.android.surface.call.CallUi
import buddy.android.surface.call.Phase
import buddy.android.surface.creature.CreatureCanvas
import buddy.android.surface.creature.Mood
import buddy.android.surface.creature.rig.Expression
import buddy.android.surface.creature.rig.InPlace
import buddy.android.surface.creature.stage.CREATURE_ASKING_SIZE
import buddy.android.surface.creature.stage.CREATURE_CURSOR_SIZE
import buddy.android.surface.creature.stage.CREATURE_HOME_SIZE
import buddy.android.surface.creature.stage.CREATURE_POSING_SIZE
import buddy.android.surface.creature.stage.CREATURE_SEAT_SIZE
import buddy.android.surface.home.Affordance
import buddy.android.surface.home.CallsScreen
import buddy.android.surface.home.ConversationScreen
import buddy.android.surface.home.Decision
import buddy.android.surface.home.Exchange
import buddy.android.surface.home.HomeActions
import buddy.android.surface.home.HomeScreen
import buddy.android.surface.home.PhoneScreen
import buddy.android.surface.home.PlaygroundScreen
import buddy.android.surface.home.SuggestedReply
import buddy.android.surface.home.SurfaceState
import buddy.android.surface.home.TextsScreen
import buddy.android.surface.home.TimelineEntry
import buddy.android.surface.home.TimelineScreen
import buddy.android.surface.onboarding.FeatureContext
import buddy.android.surface.onboarding.StepStage
import buddy.android.surface.onboarding.WakeFilm
import buddy.android.surface.onboarding.WakeScreen
import buddy.android.surface.onboarding.steps
import buddy.android.surface.setup.Network
import buddy.android.surface.setup.WifiState
import buddy.android.surface.theme.Look
import buddy.android.surface.theme.Palette
import buddy.android.surface.theme.Palettes
import buddy.android.surface.theme.SurfaceDomain
import java.awt.image.BufferedImage
import java.io.File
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
    val decision = Decision("d1", SurfaceDomain.CALENDAR, "Calendar · from the dentist", "Move Thursday's dentist to 3:15pm?", "Reception asked to shift it. You're free then, and it clears the 4pm with Priya.", "Move it", "Keep 11am")
    val reply = SuggestedReply("s1", SurfaceDomain.MESSAGES, "Sam · WhatsApp · close contact", "are we still on for sunday? and can you bring the drill", "yep, 2ish. drill's already in the car")
    val quiet = SurfaceState(
        handledToday = 31,
        upcoming = listOf("Sam, Sunday around 3", "Parcel on Monday, once you're home"),
        timeline = listOf(
            TimelineEntry("t0", "8:31", SurfaceDomain.HEARD, "Book a table for two on Thursday", "you asked", null),
            TimelineEntry("t1", "8:04", SurfaceDomain.MESSAGES, "Sent a message to Sam: “closer to 3 actually, see you then”", "spoken command", Affordance.UNDO),
            TimelineEntry("t2", "7:52", SurfaceDomain.EMAIL, "Archived an email", "receipts and newsletters you never open", Affordance.UNDO),
            TimelineEntry("t4", "7:40", SurfaceDomain.DELIVERIES, "Holding: Reschedule delivery to Monday", "needs a signature; you're out all day", null),
            TimelineEntry("t5", "7:12", SurfaceDomain.MONEY, "Filed a Monzo login code", "no flow in progress, never forwarded", Affordance.KEPT),
            TimelineEntry("t6", "23:10", SurfaceDomain.CALLS, "Took a message from an unknown caller", "quiet hours, not on the emergency list", null),
        ),
    )
    val morning = quiet.copy(items = listOf(decision, reply), brief = "Morning. Quiet night. Two things need you, everything else is handled.")
    val replying = quiet.copy(items = listOf(reply), brief = "Sam wants to know about Sunday.")

    // Just the screens asked for, by number, while working on them: --just=07,08
    val just = args.firstOrNull { it.startsWith("--just=") }?.substringAfter('=')?.split(',')
    fun wanted(name: String) = just == null || name.substringBefore('-') in just

    fun shot(name: String, palette: Palette, ms: Long = 700L, content: @Composable () -> Unit) {
        if (!wanted(name)) return
        Clocked(ctx, palette, 780, 1688, 2f, content).use { c ->
            c.advance(ms, stepMs = 33L)
            c.capture().writePng(File(out, "$name.png"))
        }
    }

    fun home(state: SurfaceState, mood: Mood, typed: String = "", beat: TablesApp.Beat? = null, watching: Boolean = false, nudge: Int = 0) = @Composable {
        HomeScreen(state, mood, beat?.using, beat?.frame, watching, prefill = typed, nudge = nudge)
    }
    val app = TablesApp(ctx)
    val darkApp = TablesApp(ctx, dark = true)
    val apps = sampleApps(ctx)
    // Just the GIFs asked for, while working on one: --only=trip,perch
    args.firstOrNull { it.startsWith("--only=") }?.let {
        motion(ctx, File(out, "docs").apply { mkdirs() }, app, quiet, morning, it.substringAfter('=').split(','), frames = args.contains("--frames"))
        return
    }

    // A screen with the roaming creature over it, as SurfaceActivity draws it: the stage on
    // a fixed seed, run on a fixed frame clock for [ms] before the picture is taken.
    fun staged(name: String, palette: Palette, state: SurfaceState?, mood: Mood, ms: Long, size: Dp, seed: Long = SEED, face: Expression? = null, screen: @Composable () -> Unit) {
        if (!wanted(name)) return
        Staged(ctx, palette, 780, 1688, 2f, seed, mutableStateOf(mood), state?.asking?.id, size = mutableStateOf(size), face = face, screen = screen).use { s ->
            s.clocked.advance(ms, stepMs = 33L)
            s.clocked.capture().writePng(File(out, "$name.png"))
        }
    }
    val looks = listOf("light" to Palettes.light, "dark" to Palettes.dark)
    for ((look, palette) in looks) {
        staged("01-home-$look", palette, quiet, Mood.RESTING, 2_500L, CREATURE_HOME_SIZE, screen = home(quiet, Mood.RESTING))
        staged("02-standing-$look", palette, quiet, Mood.RESTING, 1_900L, CREATURE_HOME_SIZE, screen = home(quiet, Mood.RESTING, nudge = 1))
        staged("03-asking-$look", palette, morning, Mood.NEEDS_YOU, 6_000L, CREATURE_ASKING_SIZE, screen = home(morning, Mood.NEEDS_YOU))
        staged("04-reply-$look", palette, replying, Mood.NEEDS_YOU, 6_000L, CREATURE_ASKING_SIZE, screen = home(replying, Mood.NEEDS_YOU))
        staged("05-listening-$look", palette, quiet, Mood.LISTENING, 2_100L, CREATURE_HOME_SIZE, screen = home(quiet, Mood.LISTENING))
        staged("06-typing-$look", palette, quiet, Mood.RESTING, 1_700L, CREATURE_HOME_SIZE, screen = home(quiet, Mood.RESTING, typed = "Book a table for"))
        staged("07-using-$look", palette, quiet, Mood.WORKING, 1_700L, CREATURE_HOME_SIZE, screen = home(quiet, Mood.WORKING, beat = (if (palette.dark) darkApp else app).looking))
        staged("08-watching-$look", palette, quiet, Mood.WORKING, 2_400L, CREATURE_CURSOR_SIZE, screen = home(quiet, Mood.WORKING, beat = (if (palette.dark) darkApp else app).picking, watching = true))
        staged("09-may-i-$look", palette, quiet, Mood.NEEDS_YOU, 2_400L, CREATURE_CURSOR_SIZE, screen = home(quiet, Mood.NEEDS_YOU, beat = (if (palette.dark) darkApp else app).asking, watching = true))
        // Where a screen is about something else he is on his seat in the corner of it.
        fun seated(name: String, screen: @Composable () -> Unit) = staged("$name-$look", palette, null, Mood.RESTING, 1_500L, CREATURE_SEAT_SIZE, screen = screen)
        seated("10-phone") { PhoneScreen(apps, onBack = {}, onEssential = {}, onOpen = {}) }
        seated("11-calls") { CallsScreen(sampleCalls, onBack = {}, onCall = {}) }
        seated("12-texts") { TextsScreen(sampleThreads, onBack = {}, onOpen = {}) }
        seated("13-conversation") { ConversationScreen(sampleThreads[0], sampleLines, onBack = {}, onSend = {}) }
        seated("14-timeline") { TimelineScreen(quiet.timeline, quiet.upcoming, onBack = {}, onUndo = {}) }
        staged("15-playground-$look", palette, null, Mood.RESTING, 1_500L, CREATURE_POSING_SIZE, face = Expression.PROUD) { PlaygroundScreen(Expression.PROUD, onFace = {}, look = Look.SYSTEM, onLook = {}, onBack = {}, onRawTimeline = {}) }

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

    // His light in another colour, to choose by.
    val blue = Palettes.light.copy(aura = listOf(Color(0xFF1E5BFF), Color(0xFF17B8FF), Color(0xFF7B5CFF), Color(0xFF2A3DFF), Color(0xFF2FE0FF)))
    staged("08b-watching-blue", blue, quiet, Mood.WORKING, 2_400L, CREATURE_CURSOR_SIZE, screen = home(quiet, Mood.WORKING, beat = app.picking, watching = true))
    staged("08c-watching-blue-dark", Palettes.dark.copy(aura = blue.aura), quiet, Mood.WORKING, 2_400L, CREATURE_CURSOR_SIZE, screen = home(quiet, Mood.WORKING, beat = darkApp.picking, watching = true))
    if (just != null) {
        for (f in out.listFiles { f -> f.extension == "png" }!!) ImageIO.read(f).inPhone().writePng(File(out, "framed/${f.name}"))
        return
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
    fun row(name: String, width: Int, vararg shots: String) = panels(shots.map { png(it).let { s -> if (it.startsWith("08") || it.startsWith("09")) s.inPhone() else s } }, width).writePng(File(docs, "$name.png"))
    row("home", 360, "01-home-light", "03-asking-light", "04-reply-light")
    row("talking", 300, "02-standing-light", "05-listening-light", "06-typing-light", "07-using-light")
    row("using", 360, "07-using-light", "08-watching-light", "09-may-i-light")
    row("phone", 300, "10-phone-light", "11-calls-light", "12-texts-light", "13-conversation-light")
    row("timeline", 360, "14-timeline-light", "15-playground-light")
    row("dark", 300, "01-home-dark", "03-asking-dark", "08-watching-dark", "10-phone-dark")
    row("lock", 360, "30-lock-resting", "31-lock-needs-you", "32-lock-quiet-hours")
    row("call", 360, "40-call-ringing-light", "41-call-active-light")
    row("onboarding", 300, "200-onboarding-hi-light", "203-onboarding-wifi-light", "208-onboarding-apps-light", "211-onboarding-trust-light")
    row("onboarding-more", 300, "204-onboarding-pin-light", "206-onboarding-people-light", "209-onboarding-voice-light", "212-onboarding-quiet-hours-light")
    family(ctx).writePng(File(docs, "companions.png"))
    sheet.scaledTo(880).writePng(File(docs, "expressions.png"))
    if (!stills) motion(ctx, docs, app, quiet, morning)
}

/** Everything that moves, as GIFs. */
private fun motion(ctx: Context, docs: File, app: TablesApp, quiet: SurfaceState, morning: SurfaceState, only: List<String>? = null, frames: Boolean = false) {
    val light = Palettes.light
    // Drawn one after another on this thread, encoded alongside.
    val encoding = ArrayList<CompletableFuture<Void>>()
    fun gif(name: String, width: Int = 300, dither: Boolean = false, draw: () -> List<BufferedImage>) {
        if (only != null && name !in only) return
        val drawn = draw()
        // --frames: every frame as it was drawn, to make a film of something better than a GIF.
        if (frames) return drawn.forEachIndexed { i, f -> ImageIO.write(f, "png", File(docs, "$name-%04d.png".format(i))) }
        val small = drawn.map { it.scaledTo(width) }
        encoding += CompletableFuture.runAsync { writeGif(File(docs, "$name.gif"), small, listOf(GIF_FRAME_MS.toInt()), dither) }
    }

    // The first run, start to finish.
    gif("wake") {
        Clocked(ctx, light, 390, 844, 1f) { WakeScreen(onDone = {}) }.use { it.record(WakeFilm.DURATION_MS.toLong() - GIF_FRAME_MS) }
    }
    // Follow him: home, your apps, out over one of them, and back. One of him, all the way.
    gif("trip") { trip(ctx, light, quiet, app) }
    // Nothing going on: a finger moves about near him, then pokes him.
    gif("alive") {
        val mood = mutableStateOf(Mood.RESTING)
        Staged(ctx, light, 390, 844, 1f, SEED + 4, mood, size = mutableStateOf(CREATURE_HOME_SIZE)) { HomeScreen(quiet, mood.value) }.use { s ->
            s.clocked.advance(700L)
            val a = s.clocked.record(3_500L)
            val b = s.clocked.touching(listOf(330f to 640f, 352f to 420f, 300f to 200f, 120f to 170f, 60f to 300f, 110f to 340f, 150f to 380f), 3_600L)
            a + b + s.clocked.record(2_500L)
        }
    }
    // Asked for something, he goes and does it. Watched from the second beat on.
    gif("use", width = 260, dither = true) {
        val d = if (frames) 1.5f else 1f
        val beat = mutableStateOf<TablesApp.Beat?>(null)
        val watching = mutableStateOf(false)
        val mood = mutableStateOf(Mood.LISTENING)
        val state = mutableStateOf(quiet)
        val size = mutableStateOf(CREATURE_HOME_SIZE)
        Staged(ctx, light, (390 * d).toInt(), (844 * d).toInt(), d, SEED, mood, size = size) {
            HomeScreen(
                state.value, mood.value, beat.value?.using, beat.value?.frame, watching.value,
                actions = HomeActions(onWatch = { watching.value = it; size.value = CREATURE_CURSOR_SIZE }),
            )
        }.use { s ->
            s.clocked.advance(900L)
            val film = ArrayList(s.clocked.record(1_500L))
            fun play(b: TablesApp.Beat) {
                beat.value = b
                mood.value = if (b.using?.now?.question != null) Mood.NEEDS_YOU else Mood.WORKING
                film += s.clocked.record(b.ms)
            }
            state.value = quiet.copy(exchange = Exchange("Book a table for two on Thursday", null))
            mood.value = Mood.WORKING
            film += s.clocked.record(1_200L)
            play(app.looking)
            // The button.
            film += s.clocked.touching(List(2) { 243f * d to 590f * d }, 200L)
            for (b in listOf(app.looking, app.choosing, app.picking, app.picked, app.asking, app.booking, app.done)) play(b)
            beat.value = null
            watching.value = false
            size.value = CREATURE_HOME_SIZE
            mood.value = Mood.DONE
            state.value = quiet.copy(exchange = Exchange("", "Booked. Lina's, Thursday at half seven, for two."))
            film += s.clocked.record(1_500L)
            mood.value = Mood.RESTING
            film += s.clocked.record(2_200L)
            film.map { it.inPhone() }
        }
    }
    // Something needs you: he is at home, and then he has brought it and is sitting on it.
    gif("perch") {
        val mood = mutableStateOf(Mood.RESTING)
        val state = mutableStateOf(quiet)
        val size = mutableStateOf(CREATURE_HOME_SIZE)
        Staged(ctx, light, 390, 844, 1f, SEED + 1, mood, morning.asking?.id, size) { HomeScreen(state.value, mood.value) }.use { s ->
            s.clocked.advance(1_200L)
            val a = s.clocked.record(1_200L)
            state.value = morning
            mood.value = Mood.NEEDS_YOU
            size.value = CREATURE_ASKING_SIZE
            a + s.clocked.record(4_500L)
        }
    }
    // Picked up, thrown hard, bounced about, dizzy where he lands, and home again.
    gif("toss") {
        Staged(ctx, light, 390, 844, 1f, SEED + 3, mutableStateOf(Mood.RESTING), size = mutableStateOf(CREATURE_HOME_SIZE)) { HomeScreen(quiet, Mood.RESTING) }.use { s ->
            s.clocked.advance(1_500L)
            val a = s.clocked.record(500L)
            s.toss(dx = -30f, dy = -120f, vx = 1700f, vy = -2100f)
            a + s.clocked.record(6_500L)
        }
    }
    gif("moods", width = 240) { moodCycle(ctx) }
    if (only == null) bootGif(File(docs, "boot.gif"))
    encoding.forEach { it.join() }
}

private val NOW = System.currentTimeMillis()
private val sampleCalls = listOf(
    PastCall(1, "Priya", "+44 7700 900123", NOW - 3_000_000, missed = true, outgoing = false),
    PastCall(2, "Sam", "+44 7700 900456", NOW - 90_000_000, missed = false, outgoing = true),
    PastCall(3, "Mum", "+44 7700 900789", NOW - 200_000_000, missed = false, outgoing = false),
    PastCall(4, "+44 20 7946 0018", "+44 20 7946 0018", NOW - 320_000_000, missed = false, outgoing = false),
)
private val sampleThreads = listOf(
    TextThread(1, "Sam", "+44 7700 900456", "closer to 3 actually, see you then", NOW - 2_000_000),
    TextThread(2, "Mum", "+44 7700 900789", "Are you eating properly", NOW - 80_000_000),
    TextThread(3, "Priya", "+44 7700 900123", "4pm works, same place?", NOW - 180_000_000),
    TextThread(4, "Dentist", "+44 20 7946 0018", "Reminder: your appointment is on Thursday", NOW - 400_000_000),
)
private val sampleLines = listOf(
    TextLine(1, "are we still on for sunday? and can you bring the drill", mine = false, at = NOW - 5_000_000),
    TextLine(2, "yep, 2ish. drill's already in the car", mine = true, at = NOW - 4_000_000),
    TextLine(3, "legend", mine = false, at = NOW - 3_500_000),
    TextLine(4, "closer to 3 actually, see you then", mine = true, at = NOW - 2_000_000),
)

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
