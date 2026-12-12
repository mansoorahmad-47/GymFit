package com.gymfit.app.update

import com.gymfit.app.core.SemVer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

@Serializable
private data class GhRelease(
    @SerialName("tag_name") val tagName: String,
    val name: String? = null,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("published_at") val publishedAt: String? = null,
    val assets: List<GhAsset> = emptyList(),
)

@Serializable
private data class GhAsset(
    val name: String,
    val size: Long = 0,
    val digest: String? = null,
    @SerialName("browser_download_url") val downloadUrl: String,
)

/** Reads the latest published release of [repo] ("owner/name") from the GitHub REST API. */
class GithubReleaseClient(private val http: OkHttpClient, private val repo: String) {

    private val json = Json { ignoreUnknownKeys = true }

    /** The latest non-draft, non-prerelease release with an APK, or null when there is none. */
    suspend fun latest(): ReleaseInfo? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://api.github.com/repos/$repo/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "GymFit-Android-Updater")
            .build()
        http.newCall(request).execute().use { res ->
            when {
                res.code == 404 -> return@withContext null
                res.code == 403 || res.code == 429 -> throw IOException("GitHub is rate limiting update checks. Try again in a while.")
                !res.isSuccessful -> throw IOException("GitHub returned error ${res.code}.")
            }
            toReleaseInfo(json.decodeFromString(GhRelease.serializer(), res.body.string()))
        }
    }

    private fun toReleaseInfo(r: GhRelease): ReleaseInfo? {
        if (r.draft || r.prerelease) return null
        val version = SemVer.parse(r.tagName)?.toString() ?: return null
        val apk = r.assets
            .filter { it.name.endsWith(".apk", ignoreCase = true) && !it.name.contains("debug", ignoreCase = true) }
            .sortedByDescending { it.name.contains("github", ignoreCase = true) }
            .firstOrNull() ?: return null
        return ReleaseInfo(
            version = version,
            tag = r.tagName,
            title = r.name?.takeIf { it.isNotBlank() } ?: "GymFit $version",
            notes = r.body.orEmpty().trim(),
            publishedAt = r.publishedAt.orEmpty(),
            pageUrl = r.htmlUrl,
            apkUrl = apk.downloadUrl,
            apkName = apk.name,
            apkSize = apk.size,
            sha256 = apk.digest?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")?.lowercase(),
        )
    }

    companion object {
        private val REPO_PATTERN = Regex("^[A-Za-z0-9-]+/[A-Za-z0-9._-]+$")
        fun isConfigured(repo: String) = REPO_PATTERN.matches(repo) && !repo.startsWith("your-github-username/")
    }
}
