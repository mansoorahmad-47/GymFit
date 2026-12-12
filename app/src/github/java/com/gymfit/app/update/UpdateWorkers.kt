package com.gymfit.app.update

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.gymfit.app.GymFitApplication
import com.gymfit.app.core.AppJson
import com.gymfit.app.core.isAppInForeground
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import java.io.IOException
import java.security.MessageDigest

/** Periodic check for a new GitHub release. */
class UpdateCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val updater = (applicationContext as GymFitApplication).container.updater as? GithubUpdater ?: return Result.success()
        updater.backgroundCheck()
        return Result.success()
    }
}

/** Downloads a release APK, verifies it, then installs it (or tells the user it is ready). */
class UpdateDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as GymFitApplication).container
        val updater = container.updater as? GithubUpdater ?: return Result.failure()
        val release = inputData.getString(KEY_RELEASE)
            ?.let { runCatching { AppJson.decodeFromString(ReleaseInfo.serializer(), it) }.getOrNull() }
            ?: return Result.failure()
        val installWhenReady = inputData.getBoolean(KEY_INSTALL, true)
        val userInitiated = inputData.getBoolean(KEY_USER, false)
        val notifier = UpdateNotifier(applicationContext)
        val store = updater.store

        updater.setStatus(UpdateStatus.Downloading(release, 0f))
        return try {
            val file = withContext(Dispatchers.IO) {
                store.clear()
                store.dir.mkdirs()
                val tmp = File(store.dir, "download.tmp")
                val digest = downloadTo(container.http, release, tmp) { p ->
                    updater.setStatus(UpdateStatus.Downloading(release, p))
                }
                if (release.sha256 != null && !release.sha256.equals(digest, ignoreCase = true)) {
                    tmp.delete()
                    throw UpdateVerificationException("The download is corrupted (checksum mismatch). Please try again.")
                }
                val target = File(store.dir, "GymFit-${release.version}.apk")
                if (!tmp.renameTo(target)) throw IOException("Could not save the update")
                ApkVerifier.verify(applicationContext, target)
                store.save(PendingUpdate(release, target.name))
                target
            }
            Log.i(GithubUpdater.TAG, "Update ${release.version} ready: ${file.length()} bytes")
            updater.setStatus(UpdateStatus.ReadyToInstall(release))
            val foreground = isAppInForeground()
            when {
                installWhenReady && (userInitiated || !foreground) -> updater.install()
                !foreground -> notifier.ready(release)
            }
            Result.success()
        } catch (e: CancellationException) {
            updater.setStatus(UpdateStatus.Available(release))
            throw e
        } catch (e: UpdateVerificationException) {
            Log.e(GithubUpdater.TAG, "Update rejected", e)
            store.clear()
            updater.setStatus(UpdateStatus.Failed(e.message ?: "The update could not be verified.", release))
            if (!isAppInForeground()) notifier.failed(e.message ?: "The update could not be verified.")
            Result.failure()
        } catch (e: Exception) {
            Log.w(GithubUpdater.TAG, "Download failed (attempt $runAttemptCount)", e)
            if (isStopped) {
                // WorkManager stopped us (lost Wi-Fi, time limit, replaced): it will run again later.
                updater.setStatus(UpdateStatus.Available(release))
                Result.retry()
            } else if (e is IOException && runAttemptCount < 3) {
                updater.setStatus(UpdateStatus.Available(release))
                Result.retry()
            } else {
                store.clear()
                updater.setStatus(UpdateStatus.Failed("Download failed: ${e.message ?: "network error"}", release))
                Result.failure()
            }
        }
    }

    /** Streams the APK to [target] and returns its SHA-256 (hex). */
    private suspend fun downloadTo(
        http: okhttp3.OkHttpClient,
        release: ReleaseInfo,
        target: File,
        onProgress: (Float?) -> Unit,
    ): String {
        val request = Request.Builder().url(release.apkUrl).header("User-Agent", "GymFit-Android-Updater").build()
        http.newCall(request).execute().use { res ->
            if (!res.isSuccessful) throw IOException("Server returned ${res.code}")
            val total = res.body.contentLength().takeIf { it > 0 } ?: release.apkSize.takeIf { it > 0 }
            val sha = MessageDigest.getInstance("SHA-256")
            var read = 0L
            var lastPercent = -1
            res.body.byteStream().use { input ->
                target.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        if (isStopped) throw IOException("Download cancelled")
                        out.write(buf, 0, n)
                        sha.update(buf, 0, n)
                        read += n
                        if (total != null) {
                            val percent = (read * 100 / total).toInt()
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onProgress((read.toFloat() / total).coerceIn(0f, 1f))
                                setProgress(workDataOf("progress" to percent))
                            }
                        }
                    }
                }
            }
            if (total != null && read != total) throw IOException("Incomplete download")
            return sha.digest().joinToString("") { "%02x".format(it) }
        }
    }

    companion object {
        const val KEY_RELEASE = "release"
        const val KEY_INSTALL = "install"
        const val KEY_USER = "user"
    }
}
