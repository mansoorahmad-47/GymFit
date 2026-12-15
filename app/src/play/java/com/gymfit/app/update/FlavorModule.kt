package com.gymfit.app.update

import android.content.Context
import com.gymfit.app.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import okhttp3.OkHttpClient

/** Google Play build: updates are delivered by the Play Store, never by the app itself. */
object FlavorModule {
    @Suppress("UNUSED_PARAMETER")
    fun createUpdater(context: Context, settings: SettingsRepository, http: OkHttpClient, scope: CoroutineScope): AppUpdater = PlayStoreUpdater
}

private object PlayStoreUpdater : AppUpdater {
    override val supported = false
    override val canInstall = false
    override val unsupportedReason = "This version is updated automatically by Google Play."
    override val status: StateFlow<UpdateStatus> = MutableStateFlow(UpdateStatus.Idle)
    override val promptDismissedInSession: StateFlow<Boolean> = MutableStateFlow(false)
    override fun dismissPromptForSession() = Unit
    override suspend fun check(userInitiated: Boolean): UpdateStatus = UpdateStatus.Idle
    override fun download(release: ReleaseInfo, installWhenReady: Boolean) = Unit
    override fun install() = Unit
    override fun skip(release: ReleaseInfo) = Unit
    override fun scheduleBackgroundChecks() = Unit
    override fun onAppForeground() = Unit
}
