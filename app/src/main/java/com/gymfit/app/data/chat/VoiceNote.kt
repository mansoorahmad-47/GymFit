package com.gymfit.app.data.chat

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal object VoiceNote {
    private const val RATE = 16000
    private const val BYTES_PER_SECOND = RATE * 2
    const val LIMIT = 120

    fun wav(pcm: ByteArray): ByteArray = ByteBuffer.allocate(44 + pcm.size).order(ByteOrder.LITTLE_ENDIAN)
        .put("RIFF".toByteArray()).putInt(36 + pcm.size).put("WAVEfmt ".toByteArray())
        .putInt(16).putShort(1).putShort(1).putInt(RATE).putInt(BYTES_PER_SECOND)
        .putShort(2).putShort(16).put("data".toByteArray()).putInt(pcm.size).put(pcm).array()

    // Permission is requested by the composer immediately before starting.
    @SuppressLint("MissingPermission")
    suspend fun capture(stop: Deferred<Unit>, tick: (Int, Float) -> Unit): ByteArray = withContext(Dispatchers.IO) {
        val mono = AudioFormat.CHANNEL_IN_MONO
        val format = AudioFormat.ENCODING_PCM_16BIT
        val min = AudioRecord.getMinBufferSize(RATE, mono, format)
        check(min > 0)
        val recorder = AudioRecord(MediaRecorder.AudioSource.MIC, RATE, mono, format, maxOf(min, 8192))
        try {
            recorder.startRecording()
            check(recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING)
            val samples = ByteArrayOutputStream()
            val block = ByteArray(BYTES_PER_SECOND / 10)
            while (!stop.isCompleted && samples.size() < BYTES_PER_SECOND * LIMIT) {
                currentCoroutineContext().ensureActive()
                val n = recorder.read(block, 0, minOf(block.size, BYTES_PER_SECOND * LIMIT - samples.size()))
                check(n > 0)
                samples.write(block, 0, n)
                val peak = (1 until n step 2).maxOfOrNull { kotlin.math.abs(block[it].toInt()) } ?: 0
                withContext(Dispatchers.Main) { tick(samples.size() / BYTES_PER_SECOND, peak / 128f) }
            }
            check(samples.size() >= BYTES_PER_SECOND / 4)
            wav(samples.toByteArray())
        } finally {
            recorder.release()
        }
    }
}
