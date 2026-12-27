package de.mm20.launcher2.semantic

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class EmbeddingClientTest {
    private fun error(status: Int, body: String, count: Int = 1): SemanticError {
        return assertThrows(EmbeddingException::class.java) {
            parseEmbeddings(status, body, "embeddinggemma-2", count)
        }.error
    }

    private fun answer(vararg items: Pair<Int, String>): String {
        val data = items.joinToString { (index, vector) -> """{"index":$index,"embedding":$vector,"object":"embedding"}""" }
        return """{"object":"list","data":[$data],"model":"m"}"""
    }

    @Test
    fun sortsByIndex() {
        val vectors = parseEmbeddings(200, answer(1 to "[3,4]", 0 to "[1,2]"), "m", 2)

        assertArrayEquals(floatArrayOf(1f, 2f), vectors[0], 0f)
        assertArrayEquals(floatArrayOf(3f, 4f), vectors[1], 0f)
    }

    @Test
    fun rejectsAnswersThatAreNotTheVectors() {
        assertEquals(SemanticError.BadResponse, error(200, "<html></html>"))
        assertEquals(SemanticError.BadResponse, error(200, """{"data":{}}"""))
        assertEquals(SemanticError.BadResponse, error(200, answer(0 to "[1]"), count = 2))
        assertEquals(SemanticError.BadResponse, error(200, answer(0 to "[1]", 0 to "[1]"), count = 2))
        assertEquals(SemanticError.BadResponse, error(200, answer(0 to "[1]", 1 to "[1,2]"), count = 2))
        assertEquals(SemanticError.BadResponse, error(200, answer(0 to "[]")))
        assertEquals(SemanticError.BadResponse, error(200, answer(0 to "[1e999]")))
        assertEquals(SemanticError.BadResponse, error(200, answer(0 to """[1,null]""")))
    }

    @Test
    fun tellsAMissingModelFromOtherFailures() {
        assertEquals(SemanticError.ModelNotFound, error(404, ""))
        assertEquals(SemanticError.ModelNotFound, error(400, """{"error":"model 'embeddinggemma-2' not found"}"""))
        assertEquals(SemanticError.BadResponse, error(500, """{"error":"out of memory"}"""))
    }

    @Test
    fun usesThePromptsOfTheModel() {
        assertEquals("task: search result | query: maps", queryPrompt("embeddinggemma-2", "maps"))
        assertEquals("title: Maps | text: Navigate", documentPrompt("embeddinggemma:300m", "Maps", "Navigate"))
        assertEquals(
            "Instruct: Given a phone search query, retrieve the app, file or note the user wants\nQuery: maps",
            queryPrompt("dengcao/qwen3-embedding-0.6b", "maps"),
        )
        assertEquals("Maps: Navigate", documentPrompt("qwen3-embedding", "Maps", "Navigate"))
        assertEquals("maps", queryPrompt("nomic-embed-text", "maps"))
        assertEquals("Maps: Navigate", documentPrompt("nomic-embed-text", "Maps", "Navigate"))
    }
}
