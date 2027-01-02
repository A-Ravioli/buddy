package buddy.android.surface

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import android.view.RoundedCorner
import android.view.WindowInsetsController
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import buddy.android.BuddyApp
import buddy.android.automation.PhoneUse
import buddy.android.cognition.Brain
import buddy.android.device.Apps
import buddy.android.device.CorePhone
import buddy.android.device.PastCall
import buddy.android.device.TextLine
import buddy.android.device.TextThread
import buddy.android.surface.creature.Mood
import buddy.android.surface.creature.brain.Cue
import buddy.android.surface.creature.rig.Expression
import buddy.android.surface.creature.stage.CREATURE_ASKING_SIZE
import buddy.android.surface.creature.stage.CREATURE_CURSOR_SIZE
import buddy.android.surface.creature.stage.CREATURE_HOME_SIZE
import buddy.android.surface.creature.stage.CREATURE_POSING_SIZE
import buddy.android.surface.creature.stage.CREATURE_SEAT_SIZE
import buddy.android.surface.creature.stage.CreatureStage
import buddy.android.surface.creature.stage.Senses
import buddy.android.surface.home.AppTile
import buddy.android.surface.home.CallsScreen
import buddy.android.surface.home.ConversationScreen
import buddy.android.surface.home.Essential
import buddy.android.surface.home.HomeActions
import buddy.android.surface.home.HomeScreen
import buddy.android.surface.home.NetworkScreen
import buddy.android.surface.home.PhoneScreen
import buddy.android.surface.home.PlaygroundScreen
import buddy.android.surface.home.TextsScreen
import buddy.android.surface.home.TimelineScreen
import buddy.android.surface.home.topColor
import buddy.android.surface.onboarding.Onboarding
import buddy.android.surface.overlay.Bubble
import buddy.android.surface.setup.Provisioning
import buddy.android.surface.theme.BuddyTheme
import buddy.android.surface.theme.LocalPalette
import buddy.android.surface.theme.Look
import buddy.android.surface.theme.Palette
import buddy.android.surface.theme.Palettes
import buddy.android.ui.TimelineActivity
import buddy.automation.PilotStatus
import java.time.LocalTime
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * The home screen of the phone, which is buddy.
 *
 * First run: he wakes up and walks the user through moving in. After that: him, on a
 * [CreatureStage] over every screen. Hold him to talk, or the microphone; the phone he stands
 * in front of is behind the mark at the lower left. Leaving for an app puts a small him over it
 * ([Bubble]), which is the way back.
 */
class SurfaceActivity : ComponentActivity() {
    private lateinit var prefs: SurfacePrefs
    private var recognizer: SpeechRecognizer? = null

    /** The stage's frame loop runs only while this is true (resumed, on screen). */
    private val resumed = mutableStateOf(false)

    /** Counts the times the home was asked for while it was already open. */
    private val returns = mutableIntStateOf(0)
    private val balance by lazy { Balance(this) { SurfaceStore.life.cue(Cue.PICKED_UP) } }
    private var pausedAt = 0L
    private var leaving = false
    private val rescue = Runnable {
        if (SurfaceStore.life.away) {
            Bubble.hide()
            SurfaceStore.life.settle()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setDecorFitsSystemWindows(false)
        prefs = SurfacePrefs(this)
        setContent {
            var look by remember { mutableStateOf(prefs.look) }
            val palette = Palettes.of(look, isSystemInDarkTheme())
            LaunchedEffect(palette) { wear(palette) }
            var onboarded by remember { mutableStateOf(prefs.onboarded) }
            if (!onboarded) {
                // On a phone that has never been set up buddy is also the setup wizard, so
                // the walk-through carries the Wi-Fi and lock steps (see SetupController).
                val needsSetup = remember { Provisioning.needsSetup(this) }
                BuddyTheme(palette) {
                    // Onboarding choreographs its own buddy step by step, so the stage is
                    // there (its obstacles register) but keeps its creature hidden: one face.
                    CreatureStage(mood = Mood.RESTING, active = resumed.value, showCreature = false) {
                        Onboarding(
                            onFinished = {
                                prefs.onboarded = true
                                onboarded = true
                                SurfaceStore.refresh()
                            },
                            includeSetup = needsSetup,
                        )
                    }
                }
            } else {
                BuddyTheme(palette) { Surface(look) { look = it; prefs.look = it } }
            }
        }
    }

    /** The window behind the surface, and the system bars over it, in the same look. */
    private fun wear(palette: Palette) {
        window.setBackgroundDrawable(ColorDrawable(palette.background.toArgb()))
        val lightBars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (palette.dark) 0 else lightBars, lightBars)
    }

    private fun clock(onDark: Boolean) {
        val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
        window.insetsController?.setSystemBarsAppearance(if (onDark) 0 else light, light)
    }

    /** The glass's own corners, for his light to follow. A square screen still gets a little roundness. */
    private fun cornerRadius(): Dp {
        val px = window.decorView.rootWindowInsets?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius ?: 0
        return (px / resources.displayMetrics.density).coerceAtLeast(20f).dp
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        returns.value++
    }

    override fun onResume() {
        super.onResume()
        comeBack()
        balance.start()
        if (intent?.getBooleanExtra(EXTRA_LISTEN, false) == true) {
            intent.removeExtra(EXTRA_LISTEN)
            holdStart()
        }
        resumed.value = true
        SurfaceStore.onScreen = true
        SurfaceStore.refresh()
    }

    override fun onPause() {
        SurfaceStore.onScreen = false
        resumed.value = false
        balance.stop()
        pausedAt = SystemClock.elapsedRealtime()
        // Somewhere else on the phone: he comes too, from where he is standing. Not before he has
        // been introduced, and not when it is only the screen going off.
        val life = SurfaceStore.life
        life.leave()
        if (prefs.onboarded && getSystemService(PowerManager::class.java)?.isInteractive != false) {
            goOut()
        }
        super.onPause()
    }

    /** He jumps out over whatever is next, from where he is standing. */
    private fun goOut() {
        val life = SurfaceStore.life
        leaving = true
        window.decorView.removeCallbacks(rescue)
        Bubble.show(this, life.spot) { if (leaving) life.away = true }
    }

    /**
     * Opens something from here. He goes first: by the time Android says this window is being
     * left, the other app's is already over it, and he would be missing until he caught up.
     */
    private fun leaveFor(open: () -> Boolean) {
        goOut()
        if (!open()) comeBack()
    }

    /** Off the other app and back into the home, from wherever on the screen he was. */
    private fun comeBack() {
        val life = SurfaceStore.life
        leaving = false
        if (Bubble.spot != null && prefs.onboarded && !life.still) {
            life.comeBack({ landed -> Bubble.flyTo({ life.place }, landed) }) { Bubble.hide() }
            // Should that come to nothing, there must still be one of him, and only one.
            window.decorView.postDelayed(rescue, TAKEN_BY_MS)
        } else {
            Bubble.hide()
            life.settle()
        }
        if (pausedAt > 0L && SystemClock.elapsedRealtime() - pausedAt > MISSED_YOU_MS) life.cue(Cue.PICKED_UP)
    }

    override fun onDestroy() {
        recognizer?.destroy()
        recognizer = null
        super.onDestroy()
    }

    private enum class Screen { HOME, PHONE, CALLS, TEXTS, CONVERSATION, TIMELINE, PLAYGROUND, NETWORK }

    @Composable
    private fun Surface(look: Look, onLook: (Look) -> Unit) {
        val state by SurfaceStore.state.collectAsState()
        val mood by SurfaceStore.mood.collectAsState()
        val prefill by SurfaceStore.prefill.collectAsState()
        val using by PhoneUse.using.collectAsState()
        var screen by remember { mutableStateOf(Screen.HOME) }
        var thread by remember { mutableStateOf<TextThread?>(null) }
        var nudge by remember { mutableIntStateOf(0) }
        val asked by SurfaceStore.asked.collectAsState()

        // You watch when you choose to, and when he has a question: seeing it is the answer to it.
        var watching by remember { mutableStateOf(false) }
        LaunchedEffect(using == null) { if (using == null) watching = false }
        LaunchedEffect(using?.now?.status) { if (using?.now?.status.let { it == PilotStatus.ASKING || it == PilotStatus.HANDED }) watching = true }

        val back = {
            screen = when (screen) {
                Screen.CALLS, Screen.TEXTS, Screen.TIMELINE, Screen.PLAYGROUND -> Screen.PHONE
                Screen.CONVERSATION -> Screen.TEXTS
                else -> Screen.HOME
            }
        }
        BackHandler(enabled = screen != Screen.HOME) { back() }
        BackHandler(enabled = screen == Screen.HOME && watching) { watching = false }

        // "wifi", said or typed, is how the network list is reached now that quick
        // settings is gone. The request waits in the store until the surface is up.
        LaunchedEffect(asked) {
            when (asked) {
                SurfaceStore.Ask.NETWORK -> screen = Screen.NETWORK
                null -> Unit
            }
            if (asked != null) SurfaceStore.asked.value = null
        }
        // Brought back from an app by his bubble, or by the home gesture: he is what comes up.
        val returned by returns
        LaunchedEffect(returned) { if (returned > 0) screen = Screen.HOME }

        // One creature for every screen, so he keeps his mood across them. How big he is says
        // what he is doing: all of the home, on a card he has brought, or inside an app.
        val home = screen == Screen.HOME
        var face by remember { mutableStateOf(Expression.RESTING) }
        val drowsy by produceState(howLate()) {
            while (true) {
                value = howLate()
                delay(60_000L)
            }
        }
        val brought = home && using == null && state.asking != null && mood != Mood.LISTENING
        CreatureStage(
            mood = if (state.locked) Mood.ASLEEP else mood,
            active = resumed.value,
            focusAnchorId = if (brought) state.asking?.id else null,
            onHoldStart = ::holdStart,
            onHoldEnd = ::holdEnd,
            // He is on every screen. Where one is about something else he has a seat in its corner.
            size = when {
                screen == Screen.PLAYGROUND -> CREATURE_POSING_SIZE
                !home -> CREATURE_SEAT_SIZE
                using != null && watching -> CREATURE_CURSOR_SIZE
                brought -> CREATURE_ASKING_SIZE
                else -> CREATURE_HOME_SIZE
            },
            senses = { Senses(voice = SurfaceStore.voice, tilt = balance.lean) },
            onTap = {
                when (screen) {
                    Screen.HOME -> nudge++
                    Screen.PHONE -> screen = Screen.PLAYGROUND
                    Screen.PLAYGROUND -> face = Expression.entries[(face.ordinal + 1) % Expression.entries.size]
                    else -> screen = Screen.HOME
                }
            },
            tapLabel = when (screen) {
                Screen.HOME -> "ask how things are"
                Screen.PHONE -> "about buddy"
                Screen.PLAYGROUND -> "next face"
                else -> "go to buddy"
            },
            life = SurfaceStore.life,
            face = face.takeIf { screen == Screen.PLAYGROUND },
            drowsy = drowsy,
        ) {
            when (screen) {
                Screen.HOME -> {
                    val frame by PhoneUse.frame.collectAsState()
                    val image = remember(frame) { frame?.asImageBitmap() }
                    val actions = remember {
                        HomeActions(
                            onResolve = SurfaceStore::resolve,
                            onSend = SurfaceStore::say,
                            onHoldStart = ::holdStart,
                            onHoldEnd = ::holdEnd,
                            onPhone = { screen = Screen.PHONE },
                            onWatch = { watching = it },
                            onAnswer = PhoneUse::answer,
                            onStop = PhoneUse::stop,
                            onTakeOver = PhoneUse::takeOver,
                            onCarryOn = PhoneUse::carryOn,
                            onPrefillConsumed = { SurfaceStore.prefill.value = "" },
                        )
                    }
                    HomeScreen(state, mood, using, image, watching, prefill, nudge, actions, corner = cornerRadius())
                    // The clock sits on the app he is in, so it goes by the app's colour.
                    val over = if (using != null && watching) image?.let(::topColor) else null
                    val dark = over?.let { it.luminance() < 0.5f } ?: LocalPalette.current.dark
                    DisposableEffect(dark) {
                        clock(onDark = dark)
                        onDispose { clock(onDark = Palettes.of(look, resources.configuration.isNightModeActive).dark) }
                    }
                }
                Screen.PHONE -> {
                    val apps by produceState(emptyList<AppTile>()) { value = withContext(Dispatchers.IO) { tiles() } }
                    PhoneScreen(
                        apps, onBack = back,
                        onEssential = {
                            when (it) {
                                Essential.CALLS -> screen = Screen.CALLS
                                Essential.TEXTS -> screen = Screen.TEXTS
                                Essential.CAMERA -> leaveFor { CorePhone.camera(this@SurfaceActivity) }
                                Essential.SETTINGS -> leaveFor { CorePhone.settings(this@SurfaceActivity) }
                                Essential.DONE -> screen = Screen.TIMELINE
                            }
                        },
                        onOpen = { leaveFor { Apps.open(this@SurfaceActivity, it) } },
                    )
                }
                Screen.CALLS -> {
                    val recent by produceState(emptyList<PastCall>()) { value = withContext(Dispatchers.IO) { CorePhone.recentCalls(this@SurfaceActivity) } }
                    CallsScreen(recent, onBack = back) { CorePhone.call(this@SurfaceActivity, it) }
                }
                Screen.TEXTS -> {
                    val threads by produceState(emptyList<TextThread>()) { value = withContext(Dispatchers.IO) { CorePhone.threads(this@SurfaceActivity) } }
                    TextsScreen(threads, onBack = back) { thread = it; screen = Screen.CONVERSATION }
                }
                Screen.CONVERSATION -> thread?.let { t ->
                    // Re-read every few seconds while it is open: a reply should just appear.
                    var sent by remember { mutableIntStateOf(0) }
                    val lines by produceState(emptyList<TextLine>(), t.id, sent) {
                        while (true) {
                            value = withContext(Dispatchers.IO) { CorePhone.texts(this@SurfaceActivity, t.id) }
                            delay(3_000L)
                        }
                    }
                    ConversationScreen(t, lines, onBack = back) { text ->
                        CorePhone.text(this@SurfaceActivity, t.number, text)
                        sent++
                    }
                }
                Screen.TIMELINE -> TimelineScreen(state.timeline, state.upcoming, onBack = back, onUndo = SurfaceStore::undo)
                Screen.NETWORK -> NetworkScreen(onBack = back)
                Screen.PLAYGROUND -> PlaygroundScreen(
                    face = face,
                    onFace = { face = it },
                    look = look,
                    onLook = onLook,
                    onBack = back,
                    onRawTimeline = { startActivity(Intent(this@SurfaceActivity, TimelineActivity::class.java)) },
                )
            }
        }
    }

    private fun howLate(): Float {
        val limits = Brain.policyProfile.limits
        val now = LocalTime.now()
        return drowsiness(now.hour * 60 + now.minute, limits.quietStartHour, limits.quietEndHour)
    }

    private fun tiles(): List<AppTile> = Apps.launchable(this).sortedBy { it.label.lowercase() }.map { AppTile(it.packageName, it.label, icon(it.packageName)) }

    private fun icon(packageName: String): ImageBitmap? = runCatching {
        val drawable = packageManager.getApplicationIcon(packageName)
        val size = (62 * resources.displayMetrics.density).toInt()
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(Canvas(bitmap))
        bitmap.asImageBitmap()
    }.getOrNull()

    // ---- hold to talk: the same on-device recogniser and the same command path as the earbuds

    private fun holdStart() {
        SurfaceStore.holdStart()
        startListening()
    }

    private fun holdEnd() {
        stopListening()
        SurfaceStore.holdEnd()
    }

    private fun startListening() {
        if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) return SurfaceStore.heardNothing()
        val r = recognizer ?: SpeechRecognizer.createOnDeviceSpeechRecognizer(this).also { recognizer = it }
        r.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle) {
                val text = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                Log.i(BuddyApp.TAG, "surface heard: $text")
                if (text.isNotBlank()) SurfaceStore.say(text) else SurfaceStore.heardNothing()
            }
            override fun onError(error: Int) = SurfaceStore.heardNothing()
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) {
                // The recogniser reports about -2 for silence and 10 for a raised voice.
                SurfaceStore.voice += (((rmsdB + 2f) / 12f).coerceIn(0f, 1f) - SurfaceStore.voice) * 0.5f
            }
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        r.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag()),
        )
    }

    private fun stopListening() {
        recognizer?.stopListening()
        SurfaceStore.voice = 0f
    }

    companion object {
        /** Come up already listening: he was held from inside an app. */
        const val EXTRA_LISTEN = "app.buddy.extra.LISTEN"

        /** By when the stage has surely taken him over from the bubble. */
        private const val TAKEN_BY_MS = 3_500L
        /** Away longer than this and he is glad to see you. */
        private const val MISSED_YOU_MS = 10 * 60_000L
    }
}
