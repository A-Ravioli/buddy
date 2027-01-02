package buddy.cognition

import com.anthropic.client.AnthropicClient
import com.anthropic.models.messages.Base64ImageSource
import com.anthropic.models.messages.ContentBlockParam
import com.anthropic.models.messages.ImageBlockParam
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.TextBlockParam
import com.anthropic.models.messages.ThinkingConfigAdaptive
import com.fasterxml.jackson.annotation.JsonPropertyDescription
import java.util.Base64

/** The model's next move on a screen it is driving. */
class NextAction {
    @JsonPropertyDescription("One of: open, tap, type, scroll_down, scroll_up, back, wait, done, give_up.")
    var kind: String = "give_up"

    @JsonPropertyDescription("For tap and type: x coordinate in pixels.")
    var x: Int = 0

    @JsonPropertyDescription("For tap and type: y coordinate in pixels.")
    var y: Int = 0

    @JsonPropertyDescription("For open: the app's name, exactly as listed. For type: the text to enter.")
    var text: String = ""

    @JsonPropertyDescription("For tap and type: the words written on the thing, exactly as shown. Empty if it has none.")
    var label: String = ""

    @JsonPropertyDescription(
        "True if this tap is the one that makes it real: sends, posts, pays, books, orders, deletes, accepts, or shares something. False for getting there.",
    )
    var commits: Boolean = false

    @JsonPropertyDescription(
        "What you are doing, for the person watching: a few plain words, like \"Looking for Thursday\". " +
            "If commits is true, a short question that says exactly what will happen and what it costs.",
    )
    var say: String = ""
}

/**
 * The eyes of `drive_app` (docs/07, section 8): a picture of the screen in, the next move out,
 * one step at a time. The harness (core/automation, `Pilot`) owns the loop, decides for itself
 * what needs asking, and stops it.
 */
class VisionFallback(
    private val client: AnthropicClient,
    private val model: String = AnthropicCloudModel.DEFAULT_MODEL,
    /** Told why when a look fails (no network, a bad key), which the caller only sees as null. */
    private val onError: (Exception) -> Unit = {},
) {

    /** [screenshotPng] is null before any app is open; [apps] is what there is to open. */
    fun next(goal: String, screenshotPng: ByteArray?, history: List<String>, apps: List<String> = emptyList()): NextAction? {
        val words = TextBlockParam.builder().text(
            buildString {
                append("The person asked for: ").append(goal)
                if (screenshotPng == null) {
                    append("\n\nNo app is open yet. Apps on this phone: ").append(apps.joinToString(", "))
                }
                append("\n\nSo far:\n").append(history.takeLast(30).joinToString("\n").ifBlank { "nothing" })
                append("\n\nDecide the single next move.")
            },
        ).build()
        val content = buildList {
            if (screenshotPng != null) {
                val source = Base64ImageSource.builder().mediaType(Base64ImageSource.MediaType.IMAGE_PNG)
                    .data(Base64.getEncoder().encodeToString(screenshotPng)).build()
                add(ContentBlockParam.ofImage(ImageBlockParam.builder().source(source).build()))
            }
            add(ContentBlockParam.ofText(words))
        }
        val params = MessageCreateParams.builder()
            .model(model)
            .maxTokens(4_000)
            .thinking(ThinkingConfigAdaptive.builder().build())
            .systemOfTextBlockParams(listOf(TextBlockParam.builder().text(Prompts.PILOT).build()))
            .addUserMessageOfBlockParams(content)
            .outputConfig(AnswerShape.config(NextAction::class.java, OutputConfig.Effort.LOW))
            .build()
        return try {
            AnswerShape.read(client.messages().create(params), NextAction::class.java)
        } catch (e: Exception) {
            onError(e)
            null
        }
    }
}
