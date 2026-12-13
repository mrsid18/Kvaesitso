package de.mm20.launcher2.preferences

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

internal class LauncherSettingsDataSerializer(private val context: Context) : Serializer<LauncherSettingsData> {

    override val defaultValue: LauncherSettingsData
        get() = LauncherSettingsData(context)

    @OptIn(ExperimentalSerializationApi::class)
    override suspend fun readFrom(input: InputStream): LauncherSettingsData {
        try {
            return decodeLauncherSettings(input)
        } catch (e: IllegalArgumentException) {
            throw (CorruptionException("Cannot read json.", e))
        } catch (e: SerializationException) {
            throw (CorruptionException("Cannot read json.", e))
        } catch (e: IOException) {
            throw (CorruptionException("Cannot read json.", e))
        }
    }

    override suspend fun writeTo(t: LauncherSettingsData, output: OutputStream) {
        settingsJson.encodeToStream(t, output)
    }
}

private val settingsJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    coerceInputValues = true
}

@OptIn(ExperimentalSerializationApi::class)
internal fun decodeLauncherSettings(input: InputStream): LauncherSettingsData {
    val settings = settingsJson.decodeFromStream<JsonObject>(input).toMutableMap()
    // Unknown enum values inside a JSON array cannot be coerced to a default.
    (settings["searchFilterBarItems"] as? JsonArray)?.let { filters ->
        settings["searchFilterBarItems"] = JsonArray(
            filters.filterNot { it == JsonPrimitive("articles") || it == JsonPrimitive("places") }
        )
    }
    (settings["fileSearchProviders"] as? JsonArray)?.let { providers ->
        settings["fileSearchProviders"] = JsonArray(
            providers.filterNot { it == JsonPrimitive("nextcloud") || it == JsonPrimitive("owncloud") }
        )
    }
    return settingsJson.decodeFromJsonElement(JsonObject(settings))
}
