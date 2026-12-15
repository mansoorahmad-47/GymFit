package com.gymfit.app.update

import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

/** A published app release (a GitHub Release with an APK attached). */
@Serializable
data class ReleaseInfo(
    val version: String,
    val tag: String,
    val title: String,
    val notes: String,
    val publishedAt: String,
    val pageUrl: String,
    val apkUrl: String,
    val apkName: String,
    val apkSize: Long,
    /** Lower-case hex SHA-256 of the APK when the release provides one. */
    val sha256: String? = null,
)

sealed interface UpdateStatus {
    data object Idle : UpdateStatus
    data object Checking : UpdateStatus
    data class UpToDate(val checkedAt: Long) : UpdateStatus
    data class Available(val release: ReleaseInfo) : UpdateStatus
    data class Downloading(val release: ReleaseInfo, val progress: Float?) : UpdateStatus
    data class ReadyToInstall(val release: ReleaseInfo) : UpdateStatus
    data class Installing(val release: ReleaseInfo) : UpdateStatus
    data class Failed(val message: String, val release: ReleaseInfo? = null) : UpdateStatus
}

/**
 * In-app updates. The "github" flavor checks GitHub Releases, downloads the APK and
 * installs it over the current app; the "play" flavor leaves updates to Google Play.
 */
interface AppUpdater {
    /** False when this build cannot update itself (Play build, or no repository configured). */
    val supported: Boolean

    /** False for debug builds: their package name differs from the released app. */
    val canInstall: Boolean

    /** Shown when [supported] is false. */
    val unsupportedReason: String

    val status: StateFlow<UpdateStatus>

    /** True once the user taps "Later" / dismisses the popup in this cold app session. */
    val promptDismissedInSession: StateFlow<Boolean>

    fun dismissPromptForSession()

    /** Called on a fresh cold launch (savedInstanceState == null) to reset session state and check right away. */
    fun onFreshLaunch() = Unit

    /** Asks the server for the latest release. */
    suspend fun check(userInitiated: Boolean = true): UpdateStatus

    /** Downloads [release]; installs it once verified when [installWhenReady] is set. */
    fun download(release: ReleaseInfo, installWhenReady: Boolean = true)

    /** Installs the downloaded update (the app restarts when done). */
    fun install()

    fun skip(release: ReleaseInfo)

    /** (Re)schedules the periodic background check after a settings change. */
    fun scheduleBackgroundChecks()

    /** Called when the app comes to the foreground. */
    fun onAppForeground()

    /** Called when the app leaves the screen: a good moment to install a downloaded update. */
    fun onAppBackground() = Unit
}

object UpdateIntents {
    const val ACTION_OPEN_UPDATE = "com.gymfit.app.action.OPEN_UPDATE"
    const val ACTION_INSTALL_UPDATE = "com.gymfit.app.action.INSTALL_UPDATE"
}
