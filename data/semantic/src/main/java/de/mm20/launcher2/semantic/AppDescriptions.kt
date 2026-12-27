package de.mm20.launcher2.semantic

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

private const val MAX_BYTES = 2 * 1024 * 1024
private const val MAX_DESCRIPTION = 300

/** Package names and a line for each. Throws [IllegalArgumentException] if [json] is something else. */
internal fun parseDescriptions(json: String): Map<String, String> {
    val root = Json.parseToJsonElement(json) as? JsonObject
    require(root != null) { "Not a JSON object" }
    return root.mapValues { (_, value) ->
        require(value is JsonPrimitive && value.isString) { "A description is not a text" }
        value.content.replace(Regex("\\s+"), " ").trim().take(MAX_DESCRIPTION)
    }.filterValues { it.isNotEmpty() }
}

/**
 * What each app is for, one line per package name, in a file the user made, for example with
 * `tools/describe_apps.py`. It makes apps findable by what they do.
 */
class AppDescriptions(context: Context) {
    private val file = AtomicFile(File(context.filesDir, "app_descriptions.json"))

    /**
     * Replaces the descriptions with those in [stream] and returns how many there are. Throws
     * [IllegalArgumentException] if it isn't a JSON object of package names and descriptions.
     */
    suspend fun import(stream: InputStream): Int = withContext(Dispatchers.IO) {
        val bytes = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val read = stream.read(buffer)
            if (read < 0) break
            bytes.write(buffer, 0, read)
            require(bytes.size() <= MAX_BYTES) { "The file is too large" }
        }
        val text = bytes.toString("UTF-8").removePrefix("\uFEFF")
        val count = parseDescriptions(text).size

        val out = file.startWrite()
        try {
            out.write(text.toByteArray())
            file.finishWrite(out)
        } catch (e: IOException) {
            file.failWrite(out)
            throw e
        }
        count
    }

    internal suspend fun load(): Map<String, String> = withContext(Dispatchers.IO) {
        try {
            parseDescriptions(file.readFully().decodeToString().removePrefix("\uFEFF"))
        } catch (e: IOException) {
            emptyMap()
        } catch (e: IllegalArgumentException) {
            emptyMap()
        }
    }
}
