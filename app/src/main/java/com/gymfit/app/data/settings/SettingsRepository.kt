package com.gymfit.app.data.settings

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStore
import com.gymfit.app.ai.AiClient
import com.gymfit.app.ai.AiProvider
import com.gymfit.app.ai.FREE_ROUTER
import com.gymfit.app.ai.FreeModel
import com.gymfit.app.core.AppJson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

@Serializable
enum class ThemeMode { SYSTEM, LIGHT, DARK }

@Serializable
data class CustomApiEndpoint(
    val id: String = "api_" + UUID.randomUUID().toString().take(8),
    val name: String = "",
    val providerType: String = AiProvider.CUSTOM.id,
    val baseUrl: String = "",
)

@Serializable
data class FavoriteModel(
    val endpointId: String,
    val modelId: String,
)

/** Runtime view of either a built-in provider slot or a user-added API connection. */
data class AiEndpoint(
    val id: String,
    val provider: AiProvider,
    val label: String,
    val shortLabel: String,
    val baseUrl: String = "",
    val isCustomEntry: Boolean = false,
)

@Serializable
data class AppSettings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val aiProvider: String? = null,
    /** endpoint id -> chosen model */
    val aiModels: Map<String, String> = emptyMap(),
    val modelInputs: Map<String, Map<String, ModelInputs>> = emptyMap(),
    val inputOverrides: Map<String, ModelInputs> = emptyMap(),
    /** endpoint id -> models the key can use, as last fetched (on Azure: the deployments found) */
    val aiModelOptions: Map<String, List<String>> = emptyMap(),
    /** Last successful public OpenRouter catalog, ordered with recommended vision models first. */
    val freeModels: List<FreeModel> = emptyList(),
    /** Explicit opt-in for this OpenRouter connection; defaults to private. */
    val allowFreeModelDataCollection: Boolean = false,
    /** endpoint id -> model names the user typed in (kept even when not in the fetched list) */
    val aiUserModels: Map<String, List<String>> = emptyMap(),
    /** endpoint id -> API key encrypted with [SecretCipher] */
    val aiKeys: Map<String, String> = emptyMap(),
    val customBaseUrl: String = "",
    /** User-added API connections (multiple OpenAI-compatible servers or extra provider keys). */
    val customApis: List<CustomApiEndpoint> = emptyList(),
    /** Ordered list of user-starred models for one-tap switching in AI Coach. */
    val favoriteModels: List<FavoriteModel> = emptyList(),
    /** "$endpointId/$modelId" -> custom user-chosen display nickname. */
    val aiModelAliases: Map<String, String> = emptyMap(),
    val autoUpdateCheck: Boolean = true,
    val autoDownloadUpdates: Boolean = true,
    val wifiOnlyDownloads: Boolean = true,
    val lastUpdateCheck: Long = 0,
    val notifiedVersion: String? = null,
    val skippedVersion: String? = null,
    val notificationPermissionAsked: Boolean = false,
) {
    val provider: AiProvider? get() = endpointById(aiProvider)?.provider ?: AiProvider.fromId(aiProvider)

    fun modelFor(p: AiProvider): String = modelForId(p.id, p)
    fun hasKey(p: AiProvider): Boolean = hasKey(p.id)
    fun hasKey(slotId: String): Boolean = !aiKeys[slotId].isNullOrBlank()

    fun modelFor(endpoint: AiEndpoint): String = modelForId(endpoint.id, endpoint.provider)

    fun freeModel(id: String?): FreeModel? =
        if (id == FREE_ROUTER) FreeModel.automatic.copy(images = visibleFreeModels().any { it.images }, audio = visibleFreeModels().any { it.audio })
        else visibleFreeModels().firstOrNull { it.id == id }

    internal fun visibleFreeModels(): List<FreeModel> = freeModels.filter {
        it.supportsChat && (allowFreeModelDataCollection || it.hasVerifiedPrivateEndpoint)
    }

    fun recommendedFreeModel(): FreeModel {
        val eligible = visibleFreeModels()
        return eligible.firstOrNull { it.images } ?: eligible.firstOrNull() ?: FreeModel.automatic.copy(images = false)
    }

    internal fun checkFreeModelConsent(previous: AppSettings): AppSettings {
        val id = AiProvider.OPENROUTER_FREE.id
        return if (hasKey(id) && previous.aiKeys[id] == aiKeys[id]) this
        else copy(allowFreeModelDataCollection = false)
    }

    fun withFreeModels(models: List<FreeModel>): AppSettings {
        val slot = AiProvider.OPENROUTER_FREE.id
        val selected = aiModels[slot]
        // Version 1.6.30 could only select the router. An explicit choice in the new
        // picker must survive a refresh, unless that model has left the free catalog.
        val keep = freeModels.isNotEmpty() && (selected == FREE_ROUTER || models.any { it.id == selected })
        return copy(freeModels = models, aiModels = if (keep) aiModels else aiModels - slot)
    }

    private fun modelForId(slotId: String, p: AiProvider): String =
        if (p == AiProvider.OPENROUTER_FREE) (freeModel(aiModels[slotId]) ?: recommendedFreeModel()).id
        else aiModels[slotId]?.takeIf { it.isNotBlank() } ?: p.defaultModel

    /**
     * Migrates a pre-multi-key `"custom"` setup seamlessly into [customApis] without losing its key, URL, or model.
     */
    fun effectiveCustomApis(): List<CustomApiEndpoint> {
        val hasLegacy = !aiKeys[AiProvider.CUSTOM.id].isNullOrBlank() || customBaseUrl.isNotBlank()
        if (!hasLegacy || customApis.any { it.id == AiProvider.CUSTOM.id }) return customApis
        val defaultName = if (AiClient.isAzure(customBaseUrl)) "Azure OpenAI" else "OpenAI-compatible"
        return listOf(
            CustomApiEndpoint(
                id = AiProvider.CUSTOM.id,
                name = defaultName,
                providerType = AiProvider.CUSTOM.id,
                baseUrl = customBaseUrl,
            ),
        ) + customApis
    }

    /** Built-in providers followed by all user-added/migrated endpoints. */
    fun allEndpoints(): List<AiEndpoint> {
        val builtIn = AiProvider.entries.filter { it != AiProvider.CUSTOM }.map { p ->
            AiEndpoint(id = p.id, provider = p, label = p.label, shortLabel = p.shortLabel)
        }
        val extra = effectiveCustomApis().map { c ->
            val p = AiProvider.fromId(c.providerType) ?: AiProvider.CUSTOM
            val fallbackName = when {
                p == AiProvider.CUSTOM && AiClient.isAzure(c.baseUrl) -> "Azure OpenAI"
                p == AiProvider.CUSTOM -> "OpenAI-compatible"
                else -> p.shortLabel
            }
            val cleanName = c.name.trim().ifBlank { fallbackName }
            AiEndpoint(
                id = c.id,
                provider = p,
                label = cleanName,
                shortLabel = cleanName,
                baseUrl = if (p == AiProvider.CUSTOM) c.baseUrl else "",
                isCustomEntry = true,
            )
        }
        return builtIn + extra
    }

    /** Endpoints displayed in Settings: always shows at least one Custom/OpenAI-compatible starter slot. */
    fun settingsEndpoints(): List<AiEndpoint> {
        // The sign-in connection has its own card, separate from editable API keys.
        val all = allEndpoints().filterNot { it.provider == AiProvider.OPENROUTER_FREE }
        if (all.any { it.isCustomEntry }) return all
        return all + AiEndpoint(
            id = AiProvider.CUSTOM.id,
            provider = AiProvider.CUSTOM,
            label = "Azure / OpenAI-compatible",
            shortLabel = "Custom",
            baseUrl = customBaseUrl,
            isCustomEntry = true,
        )
    }

    fun endpointById(id: String?): AiEndpoint? = id?.let { target -> allEndpoints().firstOrNull { it.id == target } }

    fun configuredEndpoints(): List<AiEndpoint> = allEndpoints().filter { hasKey(it.id) }

    fun activeEndpoint(): AiEndpoint? {
        val selected = endpointById(aiProvider)?.takeIf { hasKey(it.id) }
        // After disconnecting Free AI, wait for an explicit choice before using a paid key.
        if (aiProvider == AiProvider.OPENROUTER_FREE.id) return selected
        return selected ?: configuredEndpoints().firstOrNull()
    }

    fun withoutFreeCoach(): AppSettings {
        val id = AiProvider.OPENROUTER_FREE.id
        return copy(
            aiKeys = aiKeys - id,
            allowFreeModelDataCollection = false,
            aiProvider = if (activeEndpoint()?.id == id) id else aiProvider,
        )
    }

    /**
     * Models to offer in pickers: the user's own names, then the fetched list (or the
     * built-in suggestions before anything was fetched), with the current choice first.
     */
    fun modelChoices(p: AiProvider): List<String> = modelChoicesForId(p.id, p)

    fun modelChoices(endpoint: AiEndpoint): List<String> = modelChoicesForId(endpoint.id, endpoint.provider)

    private fun modelChoicesForId(slotId: String, p: AiProvider): List<String> {
        if (p == AiProvider.OPENROUTER_FREE) {
            return (listOf(recommendedFreeModel().id, FREE_ROUTER) + visibleFreeModels().map { it.id }).distinct()
        }
        val known = (aiUserModels[slotId].orEmpty() + (aiModelOptions[slotId] ?: p.suggestedModels)).distinct()
        val current = modelForId(slotId, p)
        return if (current.isNotBlank() && current !in known) listOf(current) + known else known
    }

    fun isUserModel(p: AiProvider, model: String): Boolean = isUserModel(p.id, model)

    fun isUserModel(slotId: String, model: String): Boolean = model in aiUserModels[slotId].orEmpty()

    fun modelKey(endpointId: String, modelId: String): String = "$endpointId/$modelId"

    fun modelAlias(endpointId: String, modelId: String): String =
        aiModelAliases[modelKey(endpointId, modelId)]?.trim().orEmpty()

    fun modelDisplayName(endpointId: String, modelId: String): String =
        modelAlias(endpointId, modelId).ifBlank {
            if (endpointId == AiProvider.OPENROUTER_FREE.id) freeModel(modelId)?.name ?: modelId else modelId
        }

    fun isFavorite(endpointId: String, modelId: String): Boolean =
        favoriteModels.any { it.endpointId == endpointId && it.modelId == modelId }

    fun activeFavorites(): List<Pair<AiEndpoint, String>> {
        val byId = configuredEndpoints().associateBy { it.id }
        return favoriteModels.mapNotNull { fav ->
            val ep = byId[fav.endpointId] ?: return@mapNotNull null
            val cleanModel = fav.modelId.trim()
            if (ep.provider == AiProvider.OPENROUTER_FREE && freeModel(cleanModel) == null) return@mapNotNull null
            if (cleanModel.isBlank()) null else ep to cleanModel
        }
    }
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
        store.updateData { previous -> transform(previous).checkFreeModelConsent(previous) }
    }

    suspend fun setApiKey(provider: AiProvider, key: String) = setApiKey(provider.id, key)

    /** Publish the connection and select it in a single DataStore transaction. */
    suspend fun connectFreeCoach(key: String) {
        require(key.isNotBlank())
        val id = AiProvider.OPENROUTER_FREE.id
        update { s -> s.copy(aiKeys = s.aiKeys + (id to SecretCipher.encrypt(key)), aiProvider = id) }
    }

    suspend fun setApiKey(slotId: String, key: String) = update { s ->
        val keys = if (key.isBlank()) s.aiKeys - slotId else s.aiKeys + (slotId to SecretCipher.encrypt(key.trim()))
        s.copy(aiKeys = keys)
    }

    suspend fun apiKey(provider: AiProvider): String? = apiKey(provider.id)

    suspend fun apiKey(slotId: String): String? = SecretCipher.decrypt(current().aiKeys[slotId])

    suspend fun setModel(provider: AiProvider, model: String) = setModel(provider.id, model)

    suspend fun setModel(slotId: String, model: String) = update { it.copy(aiModels = it.aiModels + (slotId to model.trim())) }

    suspend fun selectModel(
        endpointId: String,
        modelId: String,
        switchProvider: Boolean = true,
        typed: Boolean = false,
        alias: String? = null,
        favorite: Boolean? = null,
    ) = update { cur ->
        val name = modelId.trim()
        if (name.isBlank()) return@update cur
        if (endpointId == AiProvider.OPENROUTER_FREE.id && (typed || cur.freeModel(name) == null)) return@update cur
        val mine = cur.aiUserModels[endpointId].orEmpty()
        val key = cur.modelKey(endpointId, name)
        val nextAliases = if (alias != null) {
            val cleanAlias = alias.trim()
            if (cleanAlias.isBlank()) cur.aiModelAliases - key else cur.aiModelAliases + (key to cleanAlias)
        } else {
            cur.aiModelAliases
        }
        val entry = FavoriteModel(endpointId, name)
        val nextFavs = when (favorite) {
            true -> if (cur.favoriteModels.contains(entry)) cur.favoriteModels else cur.favoriteModels + entry
            false -> cur.favoriteModels.filterNot { it == entry }
            null -> cur.favoriteModels
        }
        cur.copy(
            aiModels = cur.aiModels + (endpointId to name),
            aiProvider = if (switchProvider) endpointId else cur.aiProvider,
            aiUserModels = if (typed && name !in mine) cur.aiUserModels + (endpointId to mine + name) else cur.aiUserModels,
            aiModelAliases = nextAliases,
            favoriteModels = nextFavs,
        )
    }

    suspend fun toggleFavorite(endpointId: String, modelId: String) = update { cur ->
        val name = modelId.trim()
        if (name.isBlank()) return@update cur
        val entry = FavoriteModel(endpointId, name)
        val nextFavs = if (cur.favoriteModels.contains(entry)) {
            cur.favoriteModels.filterNot { it == entry }
        } else {
            cur.favoriteModels + entry
        }
        cur.copy(favoriteModels = nextFavs)
    }

    suspend fun setModelDetails(endpointId: String, modelId: String, alias: String, inputs: ModelInputs?) = update { cur ->
        val name = modelId.trim()
        if (name.isBlank()) return@update cur
        val key = cur.modelKey(endpointId, name)
        val clean = alias.trim()
        cur.copy(
            aiModelAliases = if (clean.isBlank()) cur.aiModelAliases - key else cur.aiModelAliases + (key to clean),
            inputOverrides = if (inputs == null) cur.inputOverrides - key else cur.inputOverrides + (key to inputs),
        )
    }

    suspend fun saveCustomEndpoint(endpoint: CustomApiEndpoint, rawKey: String? = null, makeActive: Boolean = false) = update { s ->
        val existing = s.effectiveCustomApis()
        val updatedList = if (existing.any { it.id == endpoint.id }) {
            existing.map { if (it.id == endpoint.id) endpoint else it }
        } else {
            existing + endpoint
        }
        val cleanKey = rawKey?.trim()
        val updatedKeys = if (!cleanKey.isNullOrBlank()) {
            s.aiKeys + (endpoint.id to SecretCipher.encrypt(cleanKey))
        } else {
            s.aiKeys
        }
        s.copy(
            customApis = updatedList,
            aiKeys = updatedKeys,
            customBaseUrl = if (endpoint.id == AiProvider.CUSTOM.id) endpoint.baseUrl else s.customBaseUrl,
            aiProvider = if (makeActive) endpoint.id else s.aiProvider,
        )
    }

    suspend fun deleteCustomEndpoint(slotId: String) = update { s ->
        s.copy(
            customApis = s.effectiveCustomApis().filterNot { it.id == slotId },
            aiKeys = s.aiKeys - slotId,
            aiModels = s.aiModels - slotId,
            aiModelOptions = s.aiModelOptions - slotId,
            modelInputs = s.modelInputs - slotId,
            aiUserModels = s.aiUserModels - slotId,
            favoriteModels = s.favoriteModels.filterNot { it.endpointId == slotId },
            inputOverrides = s.inputOverrides.filterKeys { !it.startsWith("$slotId/") },
            aiModelAliases = s.aiModelAliases.filterKeys { !it.startsWith("$slotId/") },
            customBaseUrl = if (slotId == AiProvider.CUSTOM.id) "" else s.customBaseUrl,
            aiProvider = if (s.aiProvider == slotId) null else s.aiProvider,
        )
    }
}
