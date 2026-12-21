package com.gymfit.app.update

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.gymfit.app.BuildConfig
import com.gymfit.app.core.AppJson
import com.gymfit.app.core.SemVer
import com.gymfit.app.core.isAppInForeground
import com.gymfit.app.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

object FlavorModule {
    fun createUpdater(context: Context, settings: SettingsRepository, http: OkHttpClient, scope: CoroutineScope): AppUpdater =
        GithubUpdater(context.applicationContext, settings, http, scope)
}

@Serializable
data class PendingUpdate(val release: ReleaseInfo, val fileName: String)

/** Remembers a downloaded, verified APK between app launches. */
class PendingUpdateStore(context: Context) {
    val dir = File(context.filesDir, "updates")
    private val meta = File(dir, "pending.json")

    fun load(): PendingUpdate? = runCatching {
        if (!meta.exists()) return null
        AppJson.decodeFromString(PendingUpdate.serializer(), meta.readText())
    }.getOrNull()

    fun fileOf(p: PendingUpdate) = File(dir, p.fileName)

    fun save(p: PendingUpdate) {
        dir.mkdirs()
        meta.writeText(AppJson.encodeToString(PendingUpdate.serializer(), p))
    }

    fun clear() {
        dir.listFiles()?.forEach { it.delete() }
    }
}

/**
 * Self-updater for builds distributed through GitHub Releases:
 * periodic check -> notification -> background download -> verification ->
 * PackageInstaller session that replaces the installed app (data is kept).
 */
class GithubUpdater(
    private val context: Context,
    private val settings: SettingsRepository,
    http: OkHttpClient,
    private val scope: CoroutineScope,
) : AppUpdater {

    // The debug application suffix doesn't mean this checkout predates the same release.
    private val installedVersion = if (BuildConfig.DEBUG) BuildConfig.VERSION_NAME.removeSuffix("-debug") else BuildConfig.VERSION_NAME
    private val repo = BuildConfig.UPDATE_REPO
    private val client = GithubReleaseClient(http, repo)
    val store = PendingUpdateStore(context)
    private val notifier = UpdateNotifier(context)
    private val checkLock = Mutex()

    override val supported = GithubReleaseClient.isConfigured(repo)
    override val canInstall = !BuildConfig.DEBUG
    override val unsupportedReason =
        "Update checks are off: no GitHub repository is configured for this build (gymfit.updateRepo)."

    private val _status = MutableStateFlow<UpdateStatus>(UpdateStatus.Idle)
    override val status: StateFlow<UpdateStatus> = _status.asStateFlow()

    private val _promptDismissedInSession = MutableStateFlow(false)
    override val promptDismissedInSession: StateFlow<Boolean> = _promptDismissedInSession.asStateFlow()

    override fun dismissPromptForSession() {
        _promptDismissedInSession.value = true
    }

    override fun onFreshLaunch() {
        _promptDismissedInSession.value = false
        if (!supported) return
        scope.launch {
            val s = settings.current()
            if (!s.autoUpdateCheck) return@launch
            val st = check(userInitiated = false)
            if (st is UpdateStatus.Available && s.autoDownloadUpdates && canInstall && s.skippedVersion != st.release.version) {
                download(st.release, installWhenReady = true, wifiOnly = s.wifiOnlyDownloads, userInitiated = false)
            }
        }
    }

    init {
        scope.launch(Dispatchers.IO) {
            val p = store.load() ?: return@launch
            if (SemVer.isNewer(p.release.version, installedVersion) && store.fileOf(p).exists()) {
                if (_status.value == UpdateStatus.Idle) _status.value = UpdateStatus.ReadyToInstall(p.release)
            } else {
                store.clear()
            }
        }
    }

    internal fun setStatus(s: UpdateStatus) {
        _status.value = s
    }

    override suspend fun check(userInitiated: Boolean): UpdateStatus = checkLock.withLock {
        if (!supported) return UpdateStatus.Failed(unsupportedReason)
        when (val current = _status.value) {
            is UpdateStatus.Downloading, is UpdateStatus.Installing -> return current
            else -> Unit
        }
        if (userInitiated) _status.value = UpdateStatus.Checking
        val result = try {
            val release = client.latest()
            val now = System.currentTimeMillis()
            settings.update { it.copy(lastUpdateCheck = now) }
            val skipped = settings.current().skippedVersion
            if (release == null || !SemVer.isNewer(release.version, installedVersion) || release.version == skipped) {
                if (release == null || release.version != skipped) store.clear()
                UpdateStatus.UpToDate(now)
            } else {
                val pending = store.load()
                if (pending != null && pending.release.version == release.version && store.fileOf(pending).exists()) {
                    UpdateStatus.ReadyToInstall(pending.release)
                } else {
                    UpdateStatus.Available(release)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Update check failed", e)
            if (!userInitiated) return _status.value
            UpdateStatus.Failed(e.message ?: "Could not check for updates.")
        }
        _status.value = result
        result
    }

    /** Periodic/background check: may notify, auto-download and auto-install. */
    suspend fun backgroundCheck() {
        val s = settings.current()
        if (!supported || !s.autoUpdateCheck) return
        when (val st = check(userInitiated = false)) {
            is UpdateStatus.Available -> {
                if (s.skippedVersion == st.release.version) return
                if (s.autoDownloadUpdates && canInstall) {
                    download(st.release, installWhenReady = true, wifiOnly = s.wifiOnlyDownloads, userInitiated = false)
                }
                if (s.notifiedVersion != "available:${st.release.version}") {
                    notifier.available(st.release, downloading = s.autoDownloadUpdates && canInstall)
                    settings.update { it.copy(notifiedVersion = "available:${st.release.version}") }
                }
            }
            is UpdateStatus.ReadyToInstall -> {
                if (s.skippedVersion == st.release.version) return
                if (s.autoDownloadUpdates && canInstall && !isAppInForeground()) install()
                else if (!isAppInForeground()) notifier.ready(st.release)
            }
            else -> Unit
        }
    }

    override fun download(release: ReleaseInfo, installWhenReady: Boolean) =
        download(release, installWhenReady, wifiOnly = false, userInitiated = true)

    private fun download(release: ReleaseInfo, installWhenReady: Boolean, wifiOnly: Boolean, userInitiated: Boolean) {
        if (!canInstall) {
            _status.value = UpdateStatus.Failed("Debug builds can't install release updates. Install the release APK from GitHub instead.", release)
            return
        }
        if (userInitiated) _status.value = UpdateStatus.Downloading(release, null)
        val request = OneTimeWorkRequestBuilder<UpdateDownloadWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                    .setRequiresStorageNotLow(true)
                    .build(),
            )
            .setInputData(
                workDataOf(
                    UpdateDownloadWorker.KEY_RELEASE to AppJson.encodeToString(ReleaseInfo.serializer(), release),
                    UpdateDownloadWorker.KEY_INSTALL to installWhenReady,
                    UpdateDownloadWorker.KEY_USER to userInitiated,
                ),
            )
            .addTag(WORK_DOWNLOAD)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            WORK_DOWNLOAD,
            if (userInitiated) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            request,
        )
    }

    override fun install() {
        if (!canInstall) return
        scope.launch(Dispatchers.IO) {
            val pending = store.load()
            val file = pending?.let { store.fileOf(it) }
            if (pending == null || file == null || !file.exists()) {
                _status.value = UpdateStatus.Failed("The downloaded update is missing. Download it again.")
                return@launch
            }
            _status.value = UpdateStatus.Installing(pending.release)
            try {
                ApkInstaller.install(context, file, pending.release.version)
            } catch (e: Exception) {
                Log.e(TAG, "Install failed", e)
                _status.value = UpdateStatus.Failed("Couldn't start the installation: ${e.message}", pending.release)
            }
        }
    }

    override fun skip(release: ReleaseInfo) {
        scope.launch {
            settings.update { it.copy(skippedVersion = release.version) }
            notifier.cancel()
            _status.value = UpdateStatus.UpToDate(System.currentTimeMillis())
        }
    }

    override fun scheduleBackgroundChecks() {
        scope.launch {
            val wm = WorkManager.getInstance(context)
            if (!supported || !settings.current().autoUpdateCheck) {
                wm.cancelUniqueWork(WORK_CHECK)
                return@launch
            }
            val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(12, TimeUnit.HOURS, 2, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInitialDelay(30, TimeUnit.MINUTES)
                .build()
            wm.enqueueUniquePeriodicWork(WORK_CHECK, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }

    override fun onAppForeground() {
        if (!supported) return
        scope.launch {
            val s = settings.current()
            if (!s.autoUpdateCheck) return@launch
            // Each time the app is opened (at most every 15 minutes), so the update popup appears soon after a release.
            if (System.currentTimeMillis() - s.lastUpdateCheck < TimeUnit.MINUTES.toMillis(15)) return@launch
            val st = check(userInitiated = false)
            if (st is UpdateStatus.Available && s.autoDownloadUpdates && canInstall && s.skippedVersion != st.release.version) {
                // Downloads now; installs later when the app is in the background (or when the user taps Install).
                download(st.release, installWhenReady = true, wifiOnly = s.wifiOnlyDownloads, userInitiated = false)
            }
        }
    }

    override fun onAppBackground() {
        val ready = _status.value as? UpdateStatus.ReadyToInstall ?: return
        // Only where Android can update silently; elsewhere the "ready" notification asks the user.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !canInstall) return
        if (!context.packageManager.canRequestPackageInstalls()) return
        scope.launch {
            val s = settings.current()
            if (s.autoDownloadUpdates && s.skippedVersion != ready.release.version && !isAppInForeground()) install()
        }
    }

    companion object {
        const val TAG = "GymFitUpdater"
        const val WORK_CHECK = "update-check"
        const val WORK_DOWNLOAD = "update-download"
    }
}
