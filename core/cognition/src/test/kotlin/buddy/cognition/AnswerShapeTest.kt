package buddy.cognition

import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.StructuredOutputConfig
import com.sun.net.httpserver.HttpServer
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import org.junit.jupiter.api.Test
import java.net.InetSocketAddress
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AnswerShapeTest {
    /** The SDK's own schema is the reference; it can't run on the phone, but it can here. */
    private fun <T : Any> sdk(shape: Class<T>) =
        StructuredOutputConfig.builder<T>().format(shape).effort(OutputConfig.Effort.LOW).build().rawOutputConfig
            .format().get().schema()._additionalProperties().mapValues { AnthropicCloudAgent.toKotlin(it.value) }

    private fun plain(v: Any?): Any? = when (v) {
        is Map<*, *> -> v.entries.associate { it.key to if (it.key == "required") (it.value as List<*>).toSet() else plain(it.value) }
        is List<*> -> v.map(::plain)
        else -> v
    }

    /** Puts `$ref`s back where they point, so only the meaning is compared. */
    private fun inline(v: Any?, defs: Map<*, *>): Any? = when (v) {
        is Map<*, *> -> v["\$ref"]?.let { r -> inline(defs[r.toString().substringAfterLast('/')], defs) }
            ?: v.filterKeys { it != "\$defs" && it != "\$schema" }.mapValues { inline(it.value, defs) }
        is List<*> -> v.map { inline(it, defs) }
        else -> v
    }

    @Test
    fun `it asks for what the SDK would have`() {
        for (shape in listOf(NextAction::class.java, Brief::class.java, Notes::class.java, InjectionCheck::class.java)) {
            val theirs = sdk(shape)
            assertEquals(plain(inline(theirs, theirs["\$defs"] as? Map<*, *> ?: emptyMap<Any, Any>())), plain(AnswerShape.schema(shape)), shape.simpleName)
        }
    }

    @Test
    fun `a move comes back from the API as a move`() {
        val answers = ArrayDeque(listOf("""{\"kind\":\"tap\",\"x\":12,\"y\":34,\"label\":\"Book\",\"commits\":true,\"say\":\"Book it?\",\"text\":\"\"}""", """{\"kind\":\"ta"""))
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/v1/messages") { ex ->
            val body = """{"id":"m","type":"message","role":"assistant","model":"m","content":[{"type":"text","text":"${answers.removeFirst()}"}],"stop_reason":"end_turn","stop_sequence":null,"usage":{"input_tokens":1,"output_tokens":1}}""".toByteArray()
            ex.requestBody.readBytes()
            ex.responseHeaders.add("content-type", "application/json")
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val why = ArrayList<Exception>()
            val eyes = VisionFallback(AnthropicOkHttpClient.builder().apiKey("x").baseUrl("http://127.0.0.1:${server.address.port}").maxRetries(0).build()) { why += it }
            val a = eyes.next("book a table", null, emptyList())!!
            assertEquals(listOf("tap", 12, 34, "Book", true, "Book it?"), listOf(a.kind, a.x, a.y, a.label, a.commits, a.say))
            assertTrue(why.isEmpty())
            // Cut off half way: no move, and the reason is passed on.
            assertNull(eyes.next("book a table", null, emptyList()))
            assertEquals(1, why.size)
        } finally {
            server.stop(0)
        }
    }
}
