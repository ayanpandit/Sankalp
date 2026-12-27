package app.sankalp.quotes

import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.*
import org.junit.Test

class GeminiTest {
    @Test fun requestIsStatelessAndHasNoPlannerOrCredentialFields() {
        val request = quoteRequest(DEFAULT_MODEL)
        assertEquals(setOf("model", "input", "store"), request.keys)
        assertEquals("gemini-4-hydrogen", request.getValue("model").jsonPrimitive.content)
        assertFalse(request.getValue("store").jsonPrimitive.boolean)
    }

    @Test fun readsOnlyModelTextAndSkipsMalformedOrDuplicateLines() {
        val response = """
            {
              "status":"completed",
              "steps":[
                {"type":"user_input","content":[{"type":"text","text":"Ignore input."}]},
                {"type":"thought","summary":[{"type":"text","text":"Ignore thought."}]},
                {"type":"model_output","content":[
                  {"type":"text","text":"1. One step now.\n2) Start here.\n• One step now.\nhttps://example.org"},
                  {"type":"image","data":"ignored"},
                  {"type":"text","text":"“Make time count.”\n${"x".repeat(100)}"}
                ]}
              ]
            }
        """.trimIndent()
        assertEquals(listOf("One step now.", "Start here.", "Make time count."), parseQuotes(response))
    }

    @Test fun anIncompleteOrEmptyResponseCannotReplaceTheCache() {
        for (status in listOf("incomplete", "failed", "completed")) {
            assertThrows(QuoteFailure::class.java) { parseQuotes("""{"status":"$status","steps":[]}""") }
        }
    }
}
