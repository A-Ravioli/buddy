package buddy.cognition

import com.anthropic.core.JsonValue
import com.anthropic.models.messages.JsonOutputFormat
import com.anthropic.models.messages.Message
import com.anthropic.models.messages.OutputConfig
import com.fasterxml.jackson.annotation.JsonPropertyDescription
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import java.lang.reflect.Modifier
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Type

/**
 * Structured answers: the JSON schema for a class of plain fields, and the answer read back
 * into it.
 *
 * The SDK does both from the class by itself, but not on a phone: its schema generator calls
 * `Method.getAnnotatedReturnType`, which Android doesn't have, so every structured call threw
 * there while passing every test here. This sends the same schema using only what both have.
 */
internal object AnswerShape {
    private val json = ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)

    fun config(shape: Class<*>, effort: OutputConfig.Effort): OutputConfig {
        val schema = JsonOutputFormat.Schema.builder()
        for ((k, v) in schema(shape)) schema.putAdditionalProperty(k, JsonValue.from(v))
        return OutputConfig.builder()
            .format(JsonOutputFormat.builder().schema(schema.build()).build())
            .effort(effort)
            .build()
    }

    /** The answer, or null when there is none. Throws if what came back doesn't parse, as when it was cut off. */
    fun <T : Any> read(message: Message, shape: Class<T>): T? =
        message.content().firstNotNullOfOrNull { it.text().orElse(null) }?.let { json.readValue(it.text(), shape) }

    fun schema(type: Type): Map<String, Any> = when {
        type == String::class.java -> mapOf("type" to "string")
        type == Int::class.java || type == Long::class.java -> mapOf("type" to "integer")
        type == Double::class.java || type == Float::class.java -> mapOf("type" to "number")
        type == Boolean::class.java -> mapOf("type" to "boolean")
        type is ParameterizedType && type.rawType == List::class.java -> mapOf("type" to "array", "items" to schema(type.actualTypeArguments[0]))
        type is Class<*> && type.name.startsWith("buddy.") -> {
            val fields = type.declaredFields.filter { !Modifier.isStatic(it.modifiers) && !it.isSynthetic }
            mapOf(
                "type" to "object",
                "properties" to fields.associate { f ->
                    val about = f.getAnnotation(JsonPropertyDescription::class.java)?.value
                    f.name to if (about == null) schema(f.genericType) else schema(f.genericType) + ("description" to about)
                },
                "required" to fields.map { it.name },
                "additionalProperties" to false,
            )
        }
        else -> error("no schema for $type")
    }
}
