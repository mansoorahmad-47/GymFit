package com.gymfit.app.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log
import androidx.core.content.IntentCompat
import com.gymfit.app.BuildConfig
import com.gymfit.app.GymFitApplication
import com.gymfit.app.core.isAppInForeground

/** Receives the outcome of an [ApkInstaller] session. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ApkInstaller.ACTION_INSTALL_RESULT) return
        val app = context.applicationContext as GymFitApplication
        val updater = app.container.updater as? GithubUpdater ?: return
        val notifier = UpdateNotifier(context)
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        val pending = updater.store.load()
        Log.i(GithubUpdater.TAG, "Install status $status: $message")

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                if (confirm != null && isAppInForeground()) {
                    context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } else {
                    pending?.let { notifier.ready(it.release, needsConfirmation = true) }
                }
                pending?.let { updater.setStatus(UpdateStatus.ReadyToInstall(it.release)) }
            }
            // The process is normally replaced first; PackageReplacedReceiver cleans up and notifies.
            PackageInstaller.STATUS_SUCCESS -> Unit
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                // The user dismissed the confirmation dialog: keep the update ready.
                pending?.let { updater.setStatus(UpdateStatus.ReadyToInstall(it.release)) }
            }
            else -> {
                val text = when (status) {
                    PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                        "This update can't replace the installed app (it may be signed with a different key)."
                    PackageInstaller.STATUS_FAILURE_STORAGE -> "Not enough storage space to install the update."
                    PackageInstaller.STATUS_FAILURE_BLOCKED -> "Installation was blocked by the device."
                    PackageInstaller.STATUS_FAILURE_INVALID -> "The update file is invalid."
                    else -> "The update could not be installed."
                } + (message?.let { "\n($it)" } ?: "")
                updater.setStatus(UpdateStatus.Failed(text, pending?.release))
                if (!isAppInForeground()) notifier.failed(text)
            }
        }
    }
}

/** Runs once in the new version right after an update was installed. */
class PackageReplacedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        PendingUpdateStore(context).clear()
        val updater = (context.applicationContext as GymFitApplication).container.updater
        updater.scheduleBackgroundChecks()
        if (!BuildConfig.DEBUG) UpdateNotifier(context).updated(BuildConfig.VERSION_NAME)
    }
}
