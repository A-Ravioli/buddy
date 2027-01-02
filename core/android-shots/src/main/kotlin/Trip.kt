import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import buddy.android.surface.creature.CreatureCanvas
import buddy.android.surface.creature.Mood
import buddy.android.surface.creature.brain.Rect
import buddy.android.surface.creature.stage.CREATURE_HOME_SIZE
import buddy.android.surface.creature.stage.CREATURE_SEAT_SIZE
import buddy.android.surface.creature.stage.CreatureLife
import buddy.android.surface.creature.stage.Crossing
import buddy.android.surface.creature.stage.Spot
import buddy.android.surface.home.HomeActions
import buddy.android.surface.home.HomeScreen
import buddy.android.surface.home.PhoneScreen
import buddy.android.surface.home.SurfaceState
import buddy.android.surface.theme.Palette
import java.awt.image.BufferedImage

private const val W = 390
private const val H = 844

/**
 * The whole way round: home, the phone, over an app, and back. The stage is the app's own, and
 * so is the [Crossing]; what stands in for the bubble's window here is a layer over the stage.
 */
fun trip(ctx: Context, palette: Palette, quiet: SurfaceState, app: TablesApp): List<BufferedImage> {
    val life = CreatureLife()
    val phone = mutableStateOf(false)
    val inApp = mutableStateOf(false)
    val crossing = mutableStateOf<Crossing?>(null)
    val over = mutableStateOf<Spot?>(null)
    val size = mutableStateOf(CREATURE_HOME_SIZE)
    val edge = Spot(W - 6f - 32f, H * 0.62f + 32f, 64f)
    val screen = Rect(0f, 0f, W.toFloat(), H.toFloat())
    var land: (Spot) -> Unit = {}
    var back = false
    fun goTo(toPhone: Boolean) {
        phone.value = toPhone
        size.value = if (toPhone) CREATURE_SEAT_SIZE else CREATURE_HOME_SIZE
    }
    val apps = sampleApps(ctx)
    return Staged(
        ctx, palette, W, H, 1f, 11L, mutableStateOf(Mood.RESTING), size = size, life = life,
        over = {
            val open by animateFloatAsState(if (inApp.value) 1f else 0f, tween(260))
            if (open > 0f) app.looking.frame?.let {
                Image(it, null, Modifier.fillMaxSize().graphicsLayer { alpha = open; scaleX = 0.86f + 0.14f * open; scaleY = scaleX }, contentScale = ContentScale.FillBounds)
            }
            over.value?.let { s ->
                val c = crossing.value
                LaunchedEffect(c) {
                    var last = -1L
                    while (c != null && !c.done) withFrameMillis { now ->
                        if (back) life.place?.let { c.to = it }
                        c.step(if (last < 0L) 0f else (now - last).toFloat())
                        last = now
                        over.value = c.spot
                    }
                    if (c != null) land(c.spot)
                    land = {}
                }
                Box(Modifier.offset((s.x - s.size / 2f).dp, (s.y - s.size / 2f).dp)) {
                    CreatureCanvas(c?.pose ?: return@Box, size = s.size.dp)
                }
            }
        },
    ) {
        if (phone.value) PhoneScreen(apps, onBack = { goTo(false) }, onEssential = {}, onOpen = {})
        else HomeScreen(quiet, Mood.RESTING, actions = HomeActions(onPhone = { goTo(true) }))
    }.use { s ->
        val frames = ArrayList<BufferedImage>()
        fun tap(x: Float, y: Float) { frames += s.clocked.touching(listOf(x to y, x to y), 150L) }
        s.clocked.advance(1_300L)
        frames += s.clocked.record(900L)
        tap(60f, 790f)
        frames += s.clocked.record(1_700L)
        // Out over an app, from his seat.
        tap(60f, 395f)
        crossing.value = Crossing(life.spot!!, edge, screen)
        over.value = life.spot
        life.away = true
        inApp.value = true
        frames += s.clocked.record(2_100L)
        // Back to him.
        tap(edge.x, edge.y)
        goTo(false)
        inApp.value = false
        life.comeBack({ landed -> land = landed; back = true; crossing.value = Crossing(edge, life.place ?: edge, screen) }) { over.value = null }
        frames += s.clocked.record(2_300L)
        frames
    }
}
