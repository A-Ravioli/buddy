package buddy.android.surface.kit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The interface's icons: one weight of line, round ends, on a 24-unit grid. Drawn from path
 * data so they are the same on the phone and in the rendered screens.
 */
enum class Icon(val path: String, val filled: Boolean = false, val turn: Float = 0f) {
    BACK("M14.5 5.5L8 12l6.5 6.5"),
    SEND("M12 19V5.5M6 11.5l6-6 6 6"),
    MIC("M12 3.5a3 3 0 0 0-3 3V11a3 3 0 0 0 6 0V6.5a3 3 0 0 0-3-3ZM5.5 11.5a6.5 6.5 0 0 0 13 0M12 18v2.5"),
    MIC_OFF("M12 3.5a3 3 0 0 0-3 3V11a3 3 0 0 0 6 0V6.5a3 3 0 0 0-3-3ZM5.5 11.5a6.5 6.5 0 0 0 13 0M12 18v2.5M4.5 4.5l15 15"),
    SPEAKER("M4.5 9.7v4.6h3.2l4.3 3.9V5.8L7.7 9.7ZM15.5 9.3a4 4 0 0 1 0 5.4M18 6.8a7.5 7.5 0 0 1 0 10.4"),
    HISTORY("M12 7.8V12l2.8 1.8M4.5 12a7.5 7.5 0 1 0 2.4-5.5L4.5 8.7M4.5 4.7v4h4"),
    CHECK("M5.5 12.5l4.3 4.3 8.7-9.3"),
    DOWN("M5.5 9.5L12 16l6.5-6.5"),
    WATCH("M2.8 12C5.3 7.8 8.4 5.8 12 5.8C15.6 5.8 18.7 7.8 21.2 12C18.7 16.2 15.6 18.2 12 18.2C8.4 18.2 5.3 16.2 2.8 12ZM12 9.2a2.8 2.8 0 1 0 0 5.6a2.8 2.8 0 1 0 0-5.6"),
    CLOSE("M6.5 6.5l11 11M17.5 6.5l-11 11"),
    UNDO("M8.5 5.5L4.5 9.5l4 4M4.5 9.5H14.5a4.5 4.5 0 0 1 0 9H10.5"),
    PENCIL("M5 19l.9-3.7L15.8 5.4l2.8 2.8L8.7 18.1Z"),
    OPEN("M7.5 16.5l9-9M9.5 7.5h7v7"),
    APPS("M4.5 4.5h5.5v5.5h-5.5ZM14 4.5h5.5v5.5H14ZM4.5 14h5.5v5.5h-5.5ZM14 14h5.5v5.5H14Z"),
    KEYBOARD("M5 6.5h14a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2ZM7 10.5h.01M10.3 10.5h.01M13.7 10.5h.01M17 10.5h.01M9 14h6"),
    CAMERA("M4.5 8h3L9 5.5h6L16.5 8h3a1.5 1.5 0 0 1 1.5 1.5v8a1.5 1.5 0 0 1-1.5 1.5h-15A1.5 1.5 0 0 1 3 17.5v-8A1.5 1.5 0 0 1 4.5 8ZM12 10.2a3.1 3.1 0 1 0 0 6.2a3.1 3.1 0 1 0 0-6.2"),
    SETTINGS("M4 8h9M17 8h3M15 6a2 2 0 1 0 0 4a2 2 0 1 0 0-4M4 16h3M11 16h9M9 14a2 2 0 1 0 0 4a2 2 0 1 0 0-4"),
    MESSAGE("M5.5 5h13A2.5 2.5 0 0 1 21 7.5v6.5a2.5 2.5 0 0 1-2.5 2.5H11.5L7 20v-3.5H5.5A2.5 2.5 0 0 1 3 14V7.5A2.5 2.5 0 0 1 5.5 5Z"),
    SEARCH("M10.5 4.5a6 6 0 1 0 0 12a6 6 0 1 0 0-12M15 15l4.5 4.5"),
    DELETE("M9 6h10.5a1.5 1.5 0 0 1 1.5 1.5v9a1.5 1.5 0 0 1-1.5 1.5H9l-6-6ZM12 9.8l4.4 4.4M16.4 9.8L12 14.2"),
    /** A handset lying down; [ANSWER] is the same one picked up. */
    HANG_UP(HANDSET, filled = true),
    ANSWER(HANDSET, filled = true, turn = -135f),
}

private const val HANDSET =
    "M2.8 14.3C2.8 6.6 21.2 6.6 21.2 14.3V15.7C21.2 16.6 20.5 17.2 19.6 17.1L16.9 16.7" +
        "C16.1 16.6 15.6 16 15.6 15.2V13.3C13.3 12.6 10.7 12.6 8.4 13.3V15.2C8.4 16 7.9 16.6 7.1 16.7" +
        "L4.4 17.1C3.5 17.2 2.8 16.6 2.8 15.7Z"

@Composable
fun IconMark(icon: Icon, color: Color, modifier: Modifier = Modifier, size: Dp = 22.dp, weight: Float = 1.9f) {
    val path = remember(icon) { PathParser().parsePathString(icon.path).toPath() }
    Canvas(modifier.size(size)) {
        val k = this.size.minDimension / 24f
        withTransform({
            scale(k, k, Offset.Zero)
            rotate(icon.turn, Offset(12f, 12f))
        }) {
            drawPath(path, color, style = if (icon.filled) Fill else Stroke(weight, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
