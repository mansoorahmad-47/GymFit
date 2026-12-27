package com.gymfit.app.ui.settings

import android.app.Activity
import android.text.format.DateUtils
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.data.account.DriveState
import com.gymfit.app.ui.components.ConfirmDialog
import com.gymfit.app.ui.components.GfCard
import com.gymfit.app.ui.components.PrimaryButton
import com.gymfit.app.ui.components.SecondaryButton
import com.gymfit.app.ui.components.TextAction
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/** What went wrong with a Google sign-in, for the user. Null when they closed it themselves. */
internal fun signInProblem(e: Exception): String? = when (val code = (e as? ApiException)?.statusCode) {
    CommonStatusCodes.CANCELED -> null
    CommonStatusCodes.NETWORK_ERROR -> "No internet. Connect and try again."
    CommonStatusCodes.DEVELOPER_ERROR -> "Google doesn’t know this version of GymFit yet, so it can’t sign you in."
    else -> "Google sign-in didn’t work" + (code?.let { " (code $it)" } ?: "") + ". Try again."
}

/** Shows Google's account screen; the result goes to the DriveAccount. */
@Composable
private fun rememberGoogleSignIn(): () -> Unit {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val drive = container.drive
    val client = remember(context) { Identity.getAuthorizationClient(context) }
    // Ends together with this card, so Google's answer never opens a screen for a card that is gone.
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf(false) }
    fun failed(e: Exception) {
        Log.w("GoogleSignIn", "Sign-in failed", e)
        drive.say(signInProblem(e))
    }
    val screen = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { answer ->
        if (answer.resultCode != Activity.RESULT_OK && answer.data == null) return@rememberLauncherForActivityResult
        try {
            val result = client.getAuthorizationResultFromIntent(answer.data)
            container.appScope.launch { drive.signedIn(result) }
        } catch (e: ApiException) {
            failed(e)
        }
    }
    return {
        if (!asking) {
            asking = true
            drive.say(null)
            scope.launch {
                try {
                    val result = client.authorize(drive.signInRequest()).await()
                    val pending = result.pendingIntent
                    if (result.hasResolution() && pending != null) screen.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                    else container.appScope.launch { drive.signedIn(result) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failed(e)
                } finally {
                    asking = false
                }
            }
        }
    }
}

/** Sign in with Google to keep plans, workouts, food, steps and chats in the user's own Google Drive. */
@Composable
internal fun GoogleAccountCard() {
    val container = LocalAppContainer.current
    val c = GymFit.colors
    val drive = container.drive
    val saved by drive.state.collectAsStateWithLifecycle(initialValue = null)
    val progress by drive.progress.collectAsStateWithLifecycle()
    val state = saved ?: DriveState()
    val signIn = rememberGoogleSignIn()
    var leaving by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    // Play services can be updated or turned on while the app is open.
    var available by remember { mutableStateOf(true) }
    LifecycleResumeEffect(drive) {
        available = drive.available()
        onPauseOrDispose {}
    }

    GfCard(Modifier.fillMaxWidth()) {
        if (!state.on) {
            Text("Keep your data in your Google account", style = GymFitType.titleSm, color = c.ink)
            Text(
                "Sign in to save your plans, workouts, food diary, steps, cardio and coach chats in your own Google Drive. Sign in on a new phone and everything comes back.",
                style = GymFitType.body, color = c.inkMuted, modifier = Modifier.padding(top = 4.dp),
            )
        } else {
            Text(state.account ?: "Signed in with Google", style = GymFitType.titleSm, color = c.ink)
            Text(
                when {
                    state.needsSignIn -> "Google wants you to sign in again. Until then nothing new is saved."
                    state.problem != null -> "${state.problem} Until then nothing new is saved."
                    state.savedAt == 0L -> "Nothing saved yet."
                    else -> "Saved ${DateUtils.getRelativeTimeSpanString(state.savedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)}. " +
                        "GymFit saves by itself when you leave the app."
                },
                style = GymFitType.body, color = if (state.needsSignIn || state.problem != null) c.danger else c.inkMuted, modifier = Modifier.padding(top = 4.dp),
            )
        }
        val message = if (progress.busy) "One moment…" else progress.message?.takeIf { it != state.problem || !state.on }
        if (message != null) Text(message, style = GymFitType.body, color = if (progress.failed) c.danger else c.accentText, modifier = Modifier.padding(top = 10.dp))
        when {
            !available -> Text("Google sign-in needs Google Play services. Install it, turn it on or update it, then come back.",
                style = GymFitType.body, color = c.ink, modifier = Modifier.padding(top = 10.dp))
            !state.on || state.needsSignIn -> PrimaryButton(if (state.on) "Sign in again" else "Sign in with Google", onClick = signIn,
                enabled = saved != null && !progress.busy, modifier = Modifier.fillMaxWidth().padding(top = 14.dp))
        }
        if (state.on) FlowRow(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!state.needsSignIn) SecondaryButton("Save now", onClick = { container.appScope.launch { drive.saveNow() } },
                enabled = !progress.busy, modifier = Modifier.weight(1f).width(IntrinsicSize.Max))
            SecondaryButton("Sign out", onClick = { leaving = true }, enabled = !progress.busy, modifier = Modifier.weight(1f).width(IntrinsicSize.Max))
        }
        Text("Only you can open this copy. AI keys, photos and voice notes stay on this phone.",
            style = GymFitType.caption, color = c.inkMuted, modifier = Modifier.padding(top = 12.dp))
        if (state.on && !state.needsSignIn) TextAction("Delete the copy in Google Drive", onClick = { if (!progress.busy) deleting = true }, color = c.danger)
    }
    if (leaving) ConfirmDialog(
        "Sign out?", "GymFit stops saving. Your data stays on this phone, and the copy stays in your Google Drive for when you sign in again.",
        "Sign out", onConfirm = { container.appScope.launch { drive.signOut(deleteCopy = false) } }, onDismiss = { leaving = false }, destructive = false,
    )
    if (deleting) ConfirmDialog(
        "Delete the copy in Google Drive?", "Your data stays on this phone, but a new phone can’t get it back. You are signed out here. If you use GymFit on another phone too, sign out there first: it would save the copy again.",
        "Delete copy", onConfirm = { container.appScope.launch { drive.signOut(deleteCopy = true) } }, onDismiss = { deleting = false },
    )
}
