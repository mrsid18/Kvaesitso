package de.mm20.launcher2.semantic

import de.mm20.launcher2.preferences.search.SemanticSearchConfig
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

/** Against a server on this machine that answers one request. */
class EmbeddingRequestTest {
    private val answer = """{"data":[{"index":0,"embedding":[1,2]}]}"""

    private class Request(val line: String, val headers: Map<String, String>)

    private fun server(status: String, body: String, header: String = ""): Pair<ServerSocket, () -> Request> {
        val socket = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        var request: Request? = null
        val serving = thread(isDaemon = true) {
            socket.accept().use { client ->
                val input = client.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                val line = input.readLine()
                val headers = generateSequence { input.readLine() }.takeWhile { it.isNotEmpty() }
                    .associate { it.substringBefore(':').lowercase() to it.substringAfter(':').trim() }
                repeat(headers["content-length"]?.toInt() ?: 0) { input.read() }
                request = Request(line, headers)
                client.getOutputStream().write(
                    ("HTTP/1.1 $status\r\nContent-Type: application/json\r\nContent-Length: ${body.length}\r\n" +
                            "Connection: close\r\n$header\r\n$body").toByteArray()
                )
            }
        }
        return socket to {
            serving.join(5_000)
            request!!
        }
    }

    private fun config(socket: ServerSocket, key: String, path: String = "/v1/") =
        SemanticSearchConfig(true, "http://127.0.0.1:${socket.localPort}$path", "m", key)

    private fun embed(config: SemanticSearchConfig) = runBlocking { EmbeddingClient().embed(config, listOf("a")) }

    @Test
    fun sendsTheKeyAsABearerToken() {
        val (socket, request) = server("200 OK", answer)

        socket.use { assertArrayEquals(floatArrayOf(1f, 2f), embed(config(it, "secret"))[0], 0f) }

        assertEquals("POST /v1/embeddings HTTP/1.1", request().line)
        assertEquals("Bearer secret", request().headers["authorization"])
    }

    @Test
    fun sendsNoneWithoutAKey() {
        val (socket, request) = server("200 OK", answer)

        socket.use { embed(config(it, "")) }

        assertNull(request().headers["authorization"])
    }

    @Test
    fun doesNotFollowRedirects() {
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { other ->
            other.soTimeout = 500
            val location = "Location: http://127.0.0.1:${other.localPort}/v1/embeddings\r\n"
            val (socket, _) = server("307 Temporary Redirect", "", location)

            socket.use {
                val failure = assertThrows(EmbeddingException::class.java) { embed(config(it, "secret")) }
                assertEquals(SemanticError.BadResponse, failure.error)
            }
            assertThrows(java.net.SocketTimeoutException::class.java) { other.accept() }
        }
    }

    @Test
    fun tellsThatNothingAnswers() {
        val closed = ServerSocket(0).also { it.close() }

        val failure = assertThrows(EmbeddingException::class.java) { embed(config(closed, "secret")) }

        assertEquals(SemanticError.Unreachable, failure.error)
    }
}
