package com.gymfit.app.update

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.gymfit.app.MainActivity
import com.gymfit.app.R
import com.gymfit.app.core.Notifications

/** Update notifications (one at a time, replaced as the update progresses). */
class UpdateNotifier(private val context: Context) {

    private fun activityIntent(action: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setAction(action)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context, action.hashCode(), intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun builder(title: String, text: String) =
        NotificationCompat.Builder(context, Notifications.CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)

    @SuppressLint("MissingPermission")
    private fun show(b: NotificationCompat.Builder, id: Int = Notifications.ID_UPDATE) {
        if (!Notifications.canPost(context)) return
        try {
            NotificationManagerCompat.from(context).notify(id, b.build())
        } catch (_: SecurityException) {
            // Permission revoked between the check and the call.
        }
    }

    fun available(release: ReleaseInfo, downloading: Boolean) = show(
        builder(
            "GymFit ${release.version} is available",
            if (downloading) "Downloading in the background. It will install automatically." else "Tap to see what's new and update.",
        ).setContentIntent(activityIntent(UpdateIntents.ACTION_OPEN_UPDATE)),
    )

    fun ready(release: ReleaseInfo, needsConfirmation: Boolean = false) = show(
        builder(
            "Update ready to install",
            if (needsConfirmation) "Tap to finish updating GymFit to ${release.version}." else "Tap to install GymFit ${release.version}. Your plans are kept.",
        )
            .setContentIntent(activityIntent(UpdateIntents.ACTION_INSTALL_UPDATE))
            .addAction(0, "Install", activityIntent(UpdateIntents.ACTION_INSTALL_UPDATE)),
    )

    fun failed(message: String) = show(
        builder("GymFit update failed", message).setContentIntent(activityIntent(UpdateIntents.ACTION_OPEN_UPDATE)),
    )

    fun updated(version: String) {
        cancel()
        show(
            builder("GymFit updated", "You're now on version $version.")
                .setContentIntent(activityIntent(UpdateIntents.ACTION_OPEN_UPDATE)),
            Notifications.ID_UPDATED,
        )
    }

    fun cancel() = NotificationManagerCompat.from(context).cancel(Notifications.ID_UPDATE)
}
