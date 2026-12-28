package buddy.android.surface.kit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import buddy.android.surface.creature.drawPose
import buddy.android.surface.creature.rig.BodyShape
import buddy.android.surface.creature.rig.Expression
import buddy.android.surface.creature.rig.Pose
import buddy.android.surface.creature.rig.pose
import buddy.android.surface.creature.rig.shaped
import buddy.android.surface.theme.LocalPalette
import buddy.android.surface.theme.Type

/**
 * The name, with buddy standing in it as the vowel.
 *
 * @param pose how he stands there, or null to leave his place empty (the wake-up flies him in).
 * @param onPlace told where his 40-unit square is in root pixels, for that flight.
 */
@Composable
fun Wordmark(size: TextUnit, modifier: Modifier = Modifier, pose: Pose? = Expression.RESTING.pose, onPlace: ((Rect) -> Unit)? = null) {
    val p = LocalPalette.current
    val style = Type.wordmark.copy(color = p.text, fontSize = size, lineHeight = size, letterSpacing = (-0.045).em)
    val unit = with(LocalDensity.current) { size.toDp() }
    val face = unit * FACE
    Row(modifier.clearAndSetSemantics { contentDescription = "buddy" }) {
        BasicText("B", style = style, modifier = Modifier.alignByBaseline())
        Canvas(
            Modifier
                // His feet a hair under the line, the way a round letter sits.
                .alignBy { (it.measuredHeight * 0.955f).toInt() }
                .padding(start = unit * 0.015f, end = unit * 0.045f)
                .size(face)
                .onGloballyPositioned { onPlace?.invoke(it.boundsInRoot()) },
        ) {
            if (pose != null) drawPose(if (face < TINY) pose.shaped(BodyShape.SUN, eyes = 1.4f) else pose, p.skin, p.eye, p.text)
        }
        BasicText("ddy", style = style, modifier = Modifier.alignByBaseline())
    }
}

/** His square, in ems: a little taller than the letters beside him. */
private const val FACE = 0.72f

/** Below this his eyes need to be bigger to be seen. */
private val TINY = 40.dp
