package com.gymfit.app.data.account

import android.accounts.Account
import android.content.Context
import android.util.Log
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStore
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.Scope
import com.gymfit.app.GymFitApplication
import com.gymfit.app.core.AppJson
import com.gymfit.app.core.phoneId
import com.gymfit.app.data.chat.ChatRepository
import com.gymfit.app.data.food.FoodRepository
import com.gymfit.app.data.food.StepCounter
import com.gymfit.app.data.log.WorkoutLogRepository
import com.gymfit.app.data.plans.PlanRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import okhttp3.OkHttpClient
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.TimeUnit

@Serializable
data class DriveState(
    val on: Boolean = false,
    val account: String? = null,
    val savedAt: Long = 0,
    /** Google wants the user to sign in again before anything can be saved. */
    val needsSignIn: Boolean = false,
    /** Why saving in the background does not work, for the user. */
    val problem: String? = null,
    /** What phone and Drive had in common the last time, to see which side changed or deleted something since. */
    val base: Backup? = null,
    /** What was in Drive before this phone's last save, in case that save was overwritten. */
    val previous: Backup? = null,
    /** [base] was sent to Drive, but nothing says that it arrived. */
    val unsaved: Boolean = false,
)

private object DriveStateSerializer : Serializer<DriveState> {
    override val defaultValue = DriveState()

    override suspend fun readFrom(input: InputStream): DriveState = try {
        AppJson.decodeFromString(DriveState.serializer(), input.readBytes().decodeToString())
    } catch (e: SerializationException) {
        throw CorruptionException("Cannot read the Google Drive state", e)
    }

    override suspend fun writeTo(t: DriveState, output: OutputStream) {
        output.write(AppJson.encodeToString(DriveState.serializer(), t).encodeToByteArray())
    }
}

private val Context.driveStore: DataStore<DriveState> by dataStore(
    fileName = "drive.json",
    serializer = DriveStateSerializer,
    corruptionHandler = ReplaceFileCorruptionHandler { DriveState() },
)

/** What the user sees while and after GymFit talks to Google. */
data class DriveProgress(val busy: Boolean = false, val message: String? = null, val failed: Boolean = false)

/**
 * Optional: keeps the user's data in the hidden app folder of their own Google Drive. There is no GymFit server.
 * Google knows the app by its package name and signing key, so no key or client id is in the code (see README).
 */
class DriveAccount(
    context: Context,
    http: OkHttpClient,
    private val plans: PlanRepository,
    private val log: WorkoutLogRepository,
    private val food: FoodRepository,
    private val steps: StepCounter,
    private val chats: ChatRepository,
) {
    private val app = context.applicationContext
    private val drive = DriveFile(http)
    private val lock = Mutex()
    private val shown = MutableStateFlow(DriveProgress())
    private var lastFetch = 0L

    private val phone = phoneId(app)

    val state: Flow<DriveState> = app.driveStore.data
    val progress = shown.asStateFlow()

    /** Phones without Google Play services can't sign in with Google. */
    fun available(): Boolean = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(app) == ConnectionResult.SUCCESS

    /** For the sign-in button: always asks which account to use. */
    fun signInRequest(): AuthorizationRequest = request().setPrompt(AuthorizationRequest.Prompt.SELECT_ACCOUNT).build()

    private fun request() = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE)))

    fun say(message: String?, failed: Boolean = true) {
        shown.value = DriveProgress(message = message, failed = failed && message != null)
    }

    /** Finishes a sign-in the user went through on Google's screen. */
    suspend fun signedIn(result: AuthorizationResult) {
        val token = result.accessToken
        when {
            token == null -> say("Google did not finish the sign-in. Try again.")
            SCOPE !in result.grantedScopes -> say("Allow GymFit to store its own data in your Google Drive, then sign in again.")
            else -> visibly {
                val account = drive.account(token)
                // Another account has nothing in common with this phone yet.
                app.driveStore.updateData { if (it.account == account) it.copy(on = true) else DriveState(on = true, account = account) }
                try {
                    sync(token, account)
                } catch (e: Exception) {
                    // Without a first copy there is nothing to keep up to date. What the phone already got is remembered.
                    app.driveStore.updateData { if (it.savedAt == 0L) it.copy(on = false) else it }
                    throw e
                }
            }
        }
    }

    suspend fun saveNow() = visibly { syncSilently() }

    /**
     * Stops saving. The copy in Google Drive stays, unless [deleteCopy].
     * Access is not taken back at Google: that would also sign out other apps of the same Google Cloud project.
     */
    suspend fun signOut(deleteCopy: Boolean) = visibly {
        WorkManager.getInstance(app).cancelUniqueWork(WORK)
        if (deleteCopy) {
            // A sync that waits for the lock finds the user signed out, and does not save the file again.
            lock.withLock {
                withToken { token, _ -> drive.deleteAll(token) }
                app.driveStore.updateData { DriveState() }
            }
            "Signed out. The copy in your Google Drive is deleted."
        } else {
            // Remembers what this account had, so that what is deleted until the next sign-in stays deleted.
            app.driveStore.updateData { it.copy(on = false, needsSignIn = false, problem = null) }
            "Signed out. Your data is still on this phone."
        }
    }

    /** Fetches what another phone saved. */
    suspend fun onAppForeground() {
        val now = System.currentTimeMillis()
        if (!state.first().on || now - lastFetch < 60_000) return
        lastFetch = now
        quietly()
    }

    /** Saves in the background after something changed, as soon as there is internet. */
    suspend fun onAppBackground() {
        val s = state.first()
        // The file also has the step counts of the user's other phones; the snapshot only has this one's.
        val base = s.base?.let { b -> b.copy(steps = b.steps.copy(counted = b.steps.counted.filterKeys { it == phone })) }
        if (!s.on || s.needsSignIn || (!s.unsaved && base?.sameAs(snapshot().first) == true)) return
        WorkManager.getInstance(app).enqueueUniqueWork(
            WORK, ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<DriveWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES).build(),
        )
    }

    /** False when trying again later can help. */
    internal suspend fun quietly(): Boolean = try {
        if (state.first().on) {
            syncSilently()
            shown.update { if (it.failed && !it.busy) DriveProgress() else it }
        }
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Cannot save to Google Drive", e)
        // Without internet it works later by itself; the rest the user has to know.
        if (e is DriveException) {
            app.driveStore.updateData { if (it.on && !it.needsSignIn) it.copy(problem = e.message) else it }
            // An older "Saved" is no longer true.
            shown.update { if (it.busy || it.failed) it else DriveProgress() }
        }
        e is DriveException
    }

    private suspend fun visibly(action: suspend () -> String) {
        if (shown.value.busy) return
        shown.value = DriveProgress(busy = true)
        shown.value = try {
            DriveProgress(message = action())
        } catch (e: CancellationException) {
            shown.value = DriveProgress()
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Google Drive", e)
            DriveProgress(message = (e as? DriveException)?.message ?: "Couldn’t reach Google Drive. Check your internet and try again.", failed = true)
        }
    }

    private suspend fun syncSilently(): String = withToken { token, account -> sync(token, account) }

    /** Runs [action] with an access token for the signed-in account, without showing a screen. */
    private suspend fun <T> withToken(action: suspend (token: String, account: String?) -> T): T {
        val client = Identity.getAuthorizationClient(app)
        val account = state.first().account
        suspend fun token(): String {
            val request = request().apply { if (account != null) setAccount(Account(account, "com.google")) }.build()
            val result = client.authorize(request).await()
            return result.accessToken.takeUnless { result.hasResolution() } ?: run {
                app.driveStore.updateData { it.copy(needsSignIn = true) }
                throw DriveException("Google wants you to sign in again.")
            }
        }
        val first = token()
        return try {
            action(first, account)
        } catch (e: DriveTokenException) {
            client.clearToken(ClearTokenRequest.builder().setToken(first).build()).await()
            action(token(), account)
        }
    }

    private suspend fun snapshot(): Pair<Backup, Lost> {
        val p = plans.state.first()
        val l = log.state.first()
        val f = food.state.first()
        val s = steps.history.first()
        val c = chats.state.first()
        return Backup.of(p, l, f, SavedSteps.of(s, phone), c.conversations) to Lost(p.lost, l.lost, f.lost, s.lost, c.lost)
    }

    /** Brings phone and the Drive of [account] to the same state. Returns what happened, for the user. */
    private suspend fun sync(token: String, account: String?): String = lock.withLock {
        val before = state.first()
        // The user signed out, or in with another account, while this waited.
        if (!before.on || before.account != account) return@withLock "Signed out."
        // Steps that are not read yet would come on top of what another phone counted on the same walk.
        steps.refreshIfCounting()
        val id = drive.find(token)
        // A copy that exists but can't be read stops here: saving over it would lose what is in it.
        val theirs = id?.let { Backup.decode(drive.read(token, it)) }
        val (mine, lost) = snapshot()
        val (merged, write) = planSync(phone, before.base, before.previous, mine, theirs, lost)
        // First the phone, then Drive. If the upload is interrupted, nobody knows whether it arrived: the save counters
        // in the file then tell which of the two versions phone and Drive have in common.
        withContext(NonCancellable) {
            restore(mine, merged)
            app.driveStore.updateData {
                // Also after a sign-out in the meantime: the phone has this version now.
                if (it.account != account) it
                else it.copy(base = merged, previous = if (write) theirs else it.previous, unsaved = write)
            }
        }
        if (write) drive.write(token, id, merged.encode())
        app.driveStore.updateData {
            if (it.account != account) it
            else it.copy(needsSignIn = false, problem = null, savedAt = System.currentTimeMillis(), unsaved = false)
        }
        // Names what a new phone got back.
        val back = listOfNotNull(
            (merged.plans.plans.size - mine.plans.plans.size).takeIf { it > 0 }?.let { if (it == 1) "1 plan" else "$it plans" },
            (merged.log.days.size - mine.log.days.size).takeIf { it > 0 }?.let { if (it == 1) "1 workout" else "$it workouts" },
            (merged.food.cardio.size - mine.food.cardio.size).takeIf { it > 0 }?.let { if (it == 1) "1 activity" else "$it activities" },
            (merged.food.entries.size - mine.food.entries.size).takeIf { it > 0 }?.let { if (it == 1) "1 meal" else "$it meals" },
            (merged.chats.size - mine.chats.size).takeIf { it > 0 }?.let { if (it == 1) "1 chat" else "$it chats" },
        )
        if (back.isEmpty()) "Saved to your Google Drive." else "Brought back from your Google Drive: ${back.joinToString(", ")}."
    }

    /** Puts [merged] on the phone. What the user changed since [mine] was read stays. */
    private suspend fun restore(mine: Backup, merged: Backup) {
        plans.restore { now -> now.copy(lost = false).let { if (it == mine.plans) merged.plans else merge(mine, mine.copy(plans = it), merged).plans } }
        log.restore { now -> now.copy(lost = false).let { if (it == mine.log) merged.log else merge(mine, mine.copy(log = it), merged).log } }
        food.restore { now -> now.copy(lost = false).let { if (it == mine.food) merged.food else merge(mine, mine.copy(food = it), merged).food } }
        steps.restore { now ->
            val own = SavedSteps.of(now, phone)
            now.restored(if (own == mine.steps) merged.steps else mergeSteps(mine.steps, own, merged.steps), phone)
        }
        chats.restore { now ->
            val own = now.map { it.withoutFiles() }
            (if (own == mine.chats) merged.chats else merge(mine, mine.copy(chats = own), merged).chats).withFilesOf(now)
        }
    }

    internal companion object {
        const val TAG = "DriveAccount"
        const val WORK = "drive-save"

        /** Reaches GymFit's own hidden folder and nothing else in the user's Drive. */
        const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    }
}

/** Saves to Google Drive after the app was closed. */
class DriveWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        if ((applicationContext as GymFitApplication).container.drive.quietly()) Result.success()
        else if (runAttemptCount < 5) Result.retry() else Result.failure()
}
