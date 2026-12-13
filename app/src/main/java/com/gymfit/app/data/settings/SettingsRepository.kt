package com.gymfit.app.data.settings

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStore
import com.gymfit.app.ai.AiProvider
import com.gymfit.app.core.AppJson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import java.io.InputStream
import java.io.OutputStream

@Serializable
enum class ThemeMode { SYSTEM, LIGHT, DARK }

@Serializable
data class AppSettings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val aiProvider: String? = null,
    /** provider id -> chosen model */
    val aiModels: Map<String, String> = emptyMap(),
    /** provider id -> models the key can use, as last fetched (on Azure: the deployments found) */
    val aiModelOptions: Map<String, List<String>> = emptyMap(),
    /** provider id -> model names the user typed in (kept even when not in the fetched list) */
    val aiUserModels: Map<String, List<String>> = emptyMap(),
    /** provider id -> API key encrypted with [SecretCipher] */
    val aiKeys: Map<String, String> = emptyMap(),
    val customBaseUrl: String = "",
    val autoUpdateCheck: Boolean = true,
    val autoDownloadUpdates: Boolean = true,
    val wifiOnlyDownloads: Boolean = true,
    val lastUpdateCheck: Long = 0,
    val notifiedVersion: String? = null,
    val skippedVersion: String? = null,
    val notificationPermissionAsked: Boolean = false,
) {
    val provider: AiProvider? get() = AiProvider.fromId(aiProvider)
    fun modelFor(p: AiProvider): String = aiModels[p.id]?.takeIf { it.isNotBlank() } ?: p.defaultModel
    fun hasKey(p: AiProvider): Boolean = !aiKeys[p.id].isNullOrBlank()

    /**
     * Models to offer in pickers: the user's own names, then the fetched list (or the
     * built-in suggestions before anything was fetched), with the current choice first.
     */
    fun modelChoices(p: AiProvider): List<String> {
        val known = (aiUserModels[p.id].orEmpty() + (aiModelOptions[p.id] ?: p.suggestedModels)).distinct()
        val current = modelFor(p)
        return if (current.isNotBlank() && current !in known) listOf(current) + known else known
    }

    fun isUserModel(p: AiProvider, model: String): Boolean = model in aiUserModels[p.id].orEmpty()
}

object SettingsSerializer : Serializer<AppSettings> {
    override val defaultValue = AppSettings()

    override suspend fun readFrom(input: InputStream): AppSettings = try {
        AppJson.decodeFromString(AppSettings.serializer(), input.readBytes().decodeToString())
    } catch (e: SerializationException) {
        throw CorruptionException("Cannot read settings", e)
    }

    override suspend fun writeTo(t: AppSettings, output: OutputStream) {
        output.write(AppJson.encodeToString(AppSettings.serializer(), t).encodeToByteArray())
    }
}

private val Context.settingsStore: DataStore<AppSettings> by dataStore(
    fileName = "settings.json",
    serializer = SettingsSerializer,
    corruptionHandler = ReplaceFileCorruptionHandler { AppSettings() },
)

class SettingsRepository(context: Context) {
    private val store = context.applicationContext.settingsStore

    val settings: Flow<AppSettings> = store.data

    suspend fun current(): AppSettings = store.data.first()

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        store.updateData(transform)
    }

    suspend fun setApiKey(provider: AiProvider, key: String) = update { s ->
        val keys = if (key.isBlank()) s.aiKeys - provider.id else s.aiKeys + (provider.id to SecretCipher.encrypt(key.trim()))
        s.copy(aiKeys = keys)
    }

    suspend fun apiKey(provider: AiProvider): String? = SecretCipher.decrypt(current().aiKeys[provider.id])

    suspend fun setModel(provider: AiProvider, model: String) = update { it.copy(aiModels = it.aiModels + (provider.id to model.trim())) }
}
