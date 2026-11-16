package buddy.android.surface.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import buddy.android.surface.creature.Mood
import buddy.android.surface.creature.stage.creatureComposer
import buddy.android.surface.theme.LocalPalette
import buddy.android.surface.theme.Type

/**
 * The chin. The face is the mic: hold buddy (wherever it is on the stage) to talk, and it
 * comes here to listen. The creature itself lives on the stage, not in this row.
 */
@Composable
fun Composer(
    mood: Mood,
    prefill: String,
    onPrefillConsumed: () -> Unit,
    onSend: (String) -> Unit,
) {
    val p = LocalPalette.current
    var text by remember { mutableStateOf("") }
    val listening = mood == Mood.LISTENING
    LaunchedEffect(prefill) {
        if (prefill.isNotEmpty()) {
            text = prefill
            onPrefillConsumed()
        }
    }

    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .weight(1f)
                .creatureComposer()
                .height(48.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(p.card)
                .border(1.dp, p.line, RoundedCornerShape(24.dp))
                .padding(horizontal = 18.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (listening) {
                BasicText("Listening…", style = Type.body.copy(color = p.text))
            } else {
                if (text.isEmpty()) {
                    BasicText(
                        "Hold buddy to talk, or type",
                        style = Type.body.copy(color = p.dim),
                    )
                }
                BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    textStyle = Type.body.copy(color = p.text),
                    cursorBrush = SolidColor(p.bot),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        if (text.isNotBlank()) {
                            onSend(text.trim())
                            text = ""
                        }
                    }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
