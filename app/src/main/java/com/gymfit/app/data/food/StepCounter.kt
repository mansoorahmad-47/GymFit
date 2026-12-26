package com.gymfit.app.data.food

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStore
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.fitness.FitnessLocal
import com.google.android.gms.fitness.LocalRecordingClient
import com.google.android.gms.fitness.data.LocalDataType
import com.google.android.gms.fitness.data.LocalField
import com.google.android.gms.fitness.request.LocalDataReadRequest
import com.gymfit.app.core.AppJson
import com.gymfit.app.core.phoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * [days] is what this phone counted. [changes] is added to that: steps typed in by hand, a reset, steps of the
 * user's other phones, or (taken off) steps walked while counting was [stopped].
 */
@Serializable
data class StepHistory(
    val days: Map<String, Int> = emptyMap(),
    val changes: Map<String, Int> = emptyMap(),
    val stopped: Boolean = false,
    /** Days typed in while the phone could not be read: its first number is part of what was typed. */
    val unread: Set<String> = emptySet(),
    /** The phone that counted [days]. */
    val phone: String? = null,
    /** The file was damaged and started again empty; the copy in Google Drive can fill it. */
    val lost: Boolean = false,
) {
    /** What the phone counted on [date], whatever was changed later. */
    fun counted(date: LocalDate): Int = days[date.toString()] ?: 0

    fun on(date: LocalDate): Int = on(date.toString())

    internal fun on(date: String): Int = ((days[date] ?: 0) + (changes[date] ?: 0)).coerceAtLeast(0)

    /** Google Play services forgets steps after 10 days, or when counting is switched off; what was read before stays. */
    fun merge(read: Map<LocalDate, Int>): StepHistory = read.entries.fold(this) { history, (date, n) ->
        val before = history.counted(date)
        if (n <= before) return@fold history
        val counted = history.copy(days = history.days + (date.toString() to n))
        // Steps walked while counting is stopped do not show.
        if (stopped || date.toString() in unread) counted.changed(date, history.on(date)) else counted
    }.copy(unread = emptySet())

    /** Shows [steps] on [date]. What the phone counts after this comes on top. */
    fun changed(date: LocalDate, steps: Int): StepHistory =
        copy(changes = changes + (date.toString() to steps - counted(date)))

    /**
     * Android can copy this file to the user's next phone. What the old phone counted is then no longer this phone's
     * own count, but the numbers stay. A file from before phones were noted belongs to this one.
     */
    fun ownedBy(id: String): StepHistory = if (phone == null || phone == id) copy(phone = id) else StepHistory(
        changes = (days.keys + changes.keys).associateWith { on(it) }, stopped = stopped, phone = id, lost = lost,
    )

    /** Goes back to what the phone counted on [date]. */
    fun unchanged(date: LocalDate): StepHistory = copy(changes = changes - date.toString())
}

private object StepSerializer : Serializer<StepHistory> {
    override val defaultValue = StepHistory()

    override suspend fun readFrom(input: InputStream): StepHistory = try {
        AppJson.decodeFromString(StepHistory.serializer(), input.readBytes().decodeToString())
    } catch (e: SerializationException) {
        throw CorruptionException("Cannot read the steps", e)
    }

    override suspend fun writeTo(t: StepHistory, output: OutputStream) {
        output.write(AppJson.encodeToString(StepHistory.serializer(), t).encodeToByteArray())
    }
}

private val Context.stepStore: DataStore<StepHistory> by dataStore(
    fileName = "steps.json",
    serializer = StepSerializer,
    corruptionHandler = ReplaceFileCorruptionHandler { StepHistory(lost = true) },
)

enum class StepStatus { CHECKING, NEEDS_PERMISSION, COUNTING, NEEDS_PLAY_UPDATE, UNAVAILABLE }

/**
 * Steps from the phone's own sensor, counted by Google Play services in the background
 * (Recording API), also while GymFit is closed.
 */
class StepCounter(context: Context) {

    private val app = context.applicationContext
    private val lock = Mutex()
    private val current = MutableStateFlow(StepStatus.CHECKING)

    val status = current.asStateFlow()
    private val phone = phoneId(app)
    val history: Flow<StepHistory> = app.stepStore.data.map { it.ownedBy(phone) }

    private suspend fun edit(change: (StepHistory) -> StepHistory) = app.stepStore.updateData { change(it.ownedBy(phone)) }

    private fun allowed(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
        ContextCompat.checkSelfPermission(app, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    /** Keeps counting switched on and reads the latest steps. */
    suspend fun refresh() = lock.withLock { update() }

    /** Like [refresh], but does not wait again for a phone that is known not to count. */
    suspend fun refreshIfCounting() = lock.withLock {
        if (current.value == StepStatus.CHECKING || current.value == StepStatus.COUNTING) update()
    }

    /**
     * Stops or starts counting. The phone itself keeps counting, so the steps up to this moment are read first:
     * they belong to the time before the change.
     */
    suspend fun setStopped(stopped: Boolean) = lock.withLock {
        update()
        if (current.value == StepStatus.COUNTING) edit { it.copy(stopped = stopped) }
    }

    /** Shows [steps] on [date], or what the phone counted when null. */
    suspend fun change(date: LocalDate, steps: Int?) {
        // Steps not read yet would be added to the new number. Phones that can't count have none, and answer slowly.
        if (current.value == StepStatus.COUNTING) refresh()
        val blind = steps != null && current.value != StepStatus.COUNTING
        edit {
            (if (steps == null) it.unchanged(date) else it.changed(date, steps))
                .copy(unread = if (blind) it.unread + date.toString() else it.unread - date.toString())
        }
    }

    /** For data that comes back from the user's Google Drive. */
    suspend fun restore(change: (StepHistory) -> StepHistory) {
        edit(change)
    }

    private suspend fun update() {
        // The answer to the permission question should show at once.
        if (current.value == StepStatus.NEEDS_PERMISSION && allowed()) current.value = StepStatus.CHECKING
        // Google Play services never answers on some devices without a step sensor.
        current.value = withTimeoutOrNull(15_000) { read() } ?: StepStatus.UNAVAILABLE
    }

    private suspend fun read(): StepStatus {
        if (!allowed()) return StepStatus.NEEDS_PERMISSION
        when (GoogleApiAvailability.getInstance()
            .isGooglePlayServicesAvailable(app, LocalRecordingClient.LOCAL_RECORDING_CLIENT_STEPS_MIN_VERSION_CODE)) {
            ConnectionResult.SUCCESS -> Unit
            ConnectionResult.SERVICE_VERSION_UPDATE_REQUIRED -> return StepStatus.NEEDS_PLAY_UPDATE
            else -> return StepStatus.UNAVAILABLE
        }
        return try {
            val client = FitnessLocal.getLocalRecordingClient(app)
            // Does nothing when already subscribed.
            client.subscribe(LocalDataType.TYPE_STEP_COUNT_DELTA).await()
            val zone = ZoneId.systemDefault()
            val start = LocalDate.now(zone).minusDays(9).atStartOfDay(zone).toEpochSecond()
            val request = LocalDataReadRequest.Builder()
                .aggregate(LocalDataType.TYPE_STEP_COUNT_DELTA)
                .bucketByTime(1, TimeUnit.HOURS)
                .setTimeRange(start, Instant.now().epochSecond, TimeUnit.SECONDS)
                .build()
            val steps = client.readData(request).await().buckets.groupingBy {
                Instant.ofEpochSecond(it.getStartTime(TimeUnit.SECONDS)).atZone(zone).toLocalDate()
            }.fold(0) { sum, bucket ->
                sum + bucket.dataSets.flatMap { it.dataPoints }.sumOf { it.getValue(LocalField.FIELD_STEPS).asInt() }
            }
            edit { it.merge(steps.filterValues { n -> n > 0 }) }
            StepStatus.COUNTING
        } catch (e: SecurityException) {
            Log.w("StepCounter", "Not allowed to count steps", e)
            StepStatus.NEEDS_PERMISSION
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("StepCounter", "Cannot count steps", e)
            if ((e as? ApiException)?.statusCode == ConnectionResult.SERVICE_VERSION_UPDATE_REQUIRED) StepStatus.NEEDS_PLAY_UPDATE
            else StepStatus.UNAVAILABLE
        }
    }
}
