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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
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

@Serializable
data class StepHistory(val days: Map<String, Int> = emptyMap()) {

    fun on(date: LocalDate): Int = days[date.toString()] ?: 0

    /** Google Play services forgets steps after 10 days, or when counting is switched off; what was read before stays. */
    fun merge(read: Map<LocalDate, Int>): StepHistory =
        copy(days = days + read.map { (date, n) -> date.toString() to maxOf(n, on(date)) })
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
    corruptionHandler = ReplaceFileCorruptionHandler { StepHistory() },
)

enum class StepStatus { CHECKING, NEEDS_PERMISSION, COUNTING, NEEDS_PLAY_UPDATE, UNAVAILABLE }

/**
 * Steps from the phone's own sensor, counted by Google Play services in the background
 * (Recording API), also while GymFit is closed. Nothing leaves the phone.
 */
class StepCounter(context: Context) {

    private val app = context.applicationContext
    private val lock = Mutex()
    private val current = MutableStateFlow(StepStatus.CHECKING)

    val status = current.asStateFlow()
    val history: Flow<StepHistory> = app.stepStore.data

    private fun allowed(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
        ContextCompat.checkSelfPermission(app, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    /** Keeps counting switched on and reads the latest steps. */
    suspend fun refresh() = lock.withLock {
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
            app.stepStore.updateData { it.merge(steps.filterValues { n -> n > 0 }) }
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
