package buddy.android.surface.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import buddy.android.surface.onboarding.WifiPicker
import buddy.android.surface.setup.WifiJoiner
import buddy.android.surface.creature.stage.creatureAvoid
import buddy.android.surface.kit.ScreenHeader
import buddy.android.surface.theme.LocalPalette

/**
 * Joining a network, asked for by name ("wifi", "get me online") rather than found in a
 * panel. Quick settings is gone with the rest of the viewer's chrome, and this is the one
 * thing it carried that needs a list and a keyboard rather than a sentence.
 *
 * It is the same picker buddy used to get the phone online during the walk-through.
 */
@Composable
fun NetworkScreen(onBack: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val joiner = remember { WifiJoiner(context) }
    val networks by joiner.networks.collectAsState()
    val state by joiner.state.collectAsState()

    // Scanning is not free, so it runs only while this screen is up.
    DisposableEffect(Unit) {
        joiner.start()
        onDispose { joiner.stop() }
    }

    Column(Modifier.fillMaxSize().background(p.background).statusBarsPadding().navigationBarsPadding()) {
        ScreenHeader("Networks", onBack, Modifier.creatureAvoid())
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Box(Modifier.creatureAvoid()) {
                WifiPicker(networks = networks, state = state, onJoin = { ssid, password -> joiner.join(ssid, password) })
            }
        }
    }
}
