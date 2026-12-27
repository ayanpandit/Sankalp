package app.sankalp.quotes

import java.net.SocketTimeoutException
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.serialization.json.*

internal const val DEFAULT_MODEL = "gemini-4-hydrogen"
private const val ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/interactions"
private const val BATCH_SIZE = 16

internal class QuoteFailure(message: String) : Exception(message)

internal fun quoteRequest(model: String) = buildJsonObject {
    put("model", model)
    put("store", false)
    put("input", "Write $BATCH_SIZE distinct original one-line reminders to finish an unfinished task. " +
        "Speak as a cheeky panda friend. Playfully roast procrastination, scrolling or endless planning. " +
        "Use witty English and a nudge to start. Never shame the person or assume personal details. " +
        "Make each line under 70 characters. " +
        "One per line, no headings, numbering, quotes, authors, links or formatting.")
}

internal fun generateQuotes(key: String, model: String): List<String> {
    val payload = quoteRequest(model).toString().encodeToByteArray()
    val request = URL(ENDPOINT).openConnection() as HttpsURLConnection
    try {
        request.instanceFollowRedirects = false
        request.useCaches = false
        request.connectTimeout = 8_000
        request.readTimeout = 35_000
        request.requestMethod = "POST"
        request.setRequestProperty("Content-Type", "application/json")
        request.setRequestProperty("x-goog-api-key", key)
        request.doOutput = true
        request.setFixedLengthStreamingMode(payload.size)
        request.outputStream.use { it.write(payload) }
        when (request.responseCode) {
            200 -> return parseQuotes(request.inputStream.bufferedReader().use { it.readText() })
            400, 401, 403 -> throw QuoteFailure("Check the key, its permissions and the model name.")
            404 -> throw QuoteFailure("This model is unavailable. Check the model name.")
            429 -> throw QuoteFailure("Gemini quota reached. Try again later.")
            else -> throw QuoteFailure("Gemini is unavailable. Try again later.")
        }
    } catch (_: SocketTimeoutException) {
        throw QuoteFailure("Gemini timed out. Your current quotes still work. Try again later.")
    } finally {
        request.disconnect()
    }
}

private val bullet = Regex("""^(?:[-•*]|\d+[.)])\s+""")

internal fun parseQuotes(response: String): List<String> {
    val data = Json.parseToJsonElement(response).jsonObject
    if (data["status"]?.jsonPrimitive?.content != "completed") {
        throw QuoteFailure("Gemini didn’t finish. Try again.")
    }
    val blocks = data["steps"]?.jsonArray.orEmpty()
        .map { it.jsonObject }
        .filter { it["type"]?.jsonPrimitive?.content == "model_output" }
        .flatMap { it["content"]?.jsonArray.orEmpty() }
    return blocks.asSequence()
        .map { it.jsonObject }
        .filter { it["type"]?.jsonPrimitive?.content == "text" }
        .flatMap { it.getValue("text").jsonPrimitive.content.lineSequence() }
        .map { it.trim().replaceFirst(bullet, "").trim(' ', '"', '“', '”') }
        .filter { it.length in 5..88 && it.none(Char::isISOControl) && "://" !in it && !it.endsWith(':') }
        .distinct()
        .take(BATCH_SIZE)
        .toList()
        .ifEmpty { throw QuoteFailure("Gemini returned no usable lines. Try again.") }
}
