package com.gymfit.app.data.account

import com.gymfit.app.core.AppJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/** Google no longer accepts the access token; a new one may work. */
class DriveTokenException : IOException("Google Drive did not accept the access token")

/**
 * The one GymFit file in the hidden app folder of the user's Google Drive. Only GymFit can see that folder.
 * The folder belongs to the Google Cloud project, which other apps can share, so the file name says GymFit.
 */
class DriveFile(private val http: OkHttpClient, base: String = "https://www.googleapis.com") {

    private val files = "$base/drive/v3/files".toHttpUrl()
    private val uploads = "$base/upload/drive/v3/files".toHttpUrl()
    private val about = "$base/drive/v3/about".toHttpUrl()

    /** The id of the newest file, or null when nothing was saved yet. */
    suspend fun find(token: String): String? = ids(token).firstOrNull()

    /** More than one only when two phones made the first copy at the same moment. */
    private suspend fun ids(token: String): List<String> {
        val url = files.newBuilder().addQueryParameter("spaces", "appDataFolder").addQueryParameter("q", "name = '$NAME'")
            .addQueryParameter("orderBy", "modifiedTime desc").addQueryParameter("fields", "files(id)").build()
        return json(call(token, Request.Builder().url(url)))["files"]?.jsonArray.orEmpty().mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.content }
    }

    suspend fun read(token: String, id: String): String =
        call(token, Request.Builder().url(files.newBuilder().addPathSegment(id).addQueryParameter("alt", "media").build()))

    /** Replaces the file [id], or makes it when null. */
    suspend fun write(token: String, id: String?, content: String) {
        val body = content.toRequestBody(JSON)
        call(token, if (id != null) {
            Request.Builder().url(uploads.newBuilder().addPathSegment(id).addQueryParameter("uploadType", "media").build()).patch(body)
        } else {
            val details = buildJsonObject {
                put("name", NAME)
                put("parents", buildJsonArray { add(JsonPrimitive("appDataFolder")) })
            }
            Request.Builder().url(uploads.newBuilder().addQueryParameter("uploadType", "multipart").build())
                .post(MultipartBody.Builder().setType("multipart/related".toMediaType()).addPart(details.toString().toRequestBody(JSON)).addPart(body).build())
        })
    }

    suspend fun deleteAll(token: String) = ids(token).forEach { id ->
        call(token, Request.Builder().url(files.newBuilder().addPathSegment(id).build()).delete())
    }

    /** The email address of the account, to show which one is used. */
    suspend fun account(token: String): String? {
        val url = about.newBuilder().addQueryParameter("fields", "user(emailAddress)").build()
        return json(call(token, Request.Builder().url(url)))["user"]?.jsonObject?.get("emailAddress")?.jsonPrimitive?.content
    }

    private fun json(text: String): JsonObject = AppJson.parseToJsonElement(text).jsonObject

    private suspend fun call(token: String, request: Request.Builder): String = withContext(Dispatchers.IO) {
        http.newCall(request.header("Authorization", "Bearer $token").build()).execute().use { response ->
            when {
                response.isSuccessful -> response.body.string()
                response.code == 401 -> throw DriveTokenException()
                response.code == 403 -> response.body.string().let { reason ->
                    throw when {
                        "storageQuotaExceeded" in reason -> DriveException("Your Google Drive is full.")
                        "domainPolicy" in reason -> DriveException("The administrator of this Google account doesn’t let apps use Google Drive. Try another account.")
                        else -> IOException("Google Drive answered 403")
                    }
                }
                else -> throw IOException("Google Drive answered ${response.code}")
            }
        }
    }

    private companion object {
        const val NAME = "gymfit.json"
        val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
