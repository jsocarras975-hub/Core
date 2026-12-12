package com.example.data.probe

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.data.model.BenchmarkReferenceDevice
import com.example.data.model.BenchmarkRunResult
import com.example.data.model.SensorSample
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

class HardwareLabEngine(private val context: Context) {

    val popularReferenceDevices: List<BenchmarkReferenceDevice> = listOf(
        BenchmarkReferenceDevice("Galaxy S25 Ultra", "Snapdragon 8 Elite", singleCoreScore = 3120, multiCoreScore = 9850, memoryScore = 4400),
        BenchmarkReferenceDevice("OnePlus 13", "Snapdragon 8 Elite", singleCoreScore = 3040, multiCoreScore = 9480, memoryScore = 4250),
        BenchmarkReferenceDevice("Pixel 9 Pro", "Google Tensor G4", singleCoreScore = 1980, multiCoreScore = 4920, memoryScore = 3150),
        BenchmarkReferenceDevice("Galaxy S24", "Snapdragon 8 Gen 3", singleCoreScore = 2280, multiCoreScore = 7100, memoryScore = 3680),
        BenchmarkReferenceDevice("Pixel 8a", "Google Tensor G3", singleCoreScore = 1690, multiCoreScore = 4340, memoryScore = 2640),
        BenchmarkReferenceDevice("Galaxy A55", "Exynos 1480", singleCoreScore = 1140, multiCoreScore = 3420, memoryScore = 1980)
    )

    fun observeSensor(sensorType: Int): Flow<SensorSample> = callbackFlow {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(sensorType)
        if (sensor == null) {
            close()
            return@callbackFlow
        }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val x = event.values.getOrElse(0) { 0f }
                val y = event.values.getOrElse(1) { 0f }
                val z = event.values.getOrElse(2) { 0f }
                trySend(SensorSample(event.timestamp, x, y, z))
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        awaitClose { sm.unregisterListener(listener) }
    }

    fun triggerHapticPattern(patternIndex: Int): Boolean {
        return runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (!vibrator.hasVibrator()) return false

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = when (patternIndex) {
                    0 -> VibrationEffect.createOneShot(45L, VibrationEffect.DEFAULT_AMPLITUDE)
                    1 -> VibrationEffect.createOneShot(180L, 255)
                    else -> VibrationEffect.createWaveform(longArrayOf(0, 60, 70, 90, 70, 140), intArrayOf(0, 140, 0, 200, 0, 255), -1)
                }
                vibrator.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(longArrayOf(0, 80, 60, 120), -1)
            }
            true
        }.getOrDefault(false)
    }

    suspend fun playStereoToneSweep(channel: Int) = withContext(Dispatchers.IO) {
        // channel: 0 = Left, 1 = Right, 2 = Both Stereo Sweep
        val sampleRate = 44100
        val durationSec = 0.85
        val numSamples = (sampleRate * durationSec).toInt()
        val buffer = ShortArray(numSamples * 2)

        for (i in 0 until numSamples) {
            val t = i.toDouble() / sampleRate
            val freq = when (channel) {
                0 -> 440.0 + 220.0 * (i.toDouble() / numSamples)
                1 -> 660.0 + 220.0 * (i.toDouble() / numSamples)
                else -> 330.0 + 660.0 * (i.toDouble() / numSamples)
            }
            // Smooth fade-in and fade-out envelope to prevent clicks
            val env = when {
                i < 1200 -> i / 1200.0
                i > numSamples - 1200 -> (numSamples - i) / 1200.0
                else -> 1.0
            }
            val sample = (sin(2.0 * PI * freq * t) * 14000.0 * env).toInt().toShort()
            buffer[i * 2] = if (channel == 0 || channel == 2) sample else 0
            buffer[i * 2 + 1] = if (channel == 1 || channel == 2) sample else 0
        }

        runCatching {
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(buffer.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.write(buffer, 0, buffer.size)
            track.play()
            kotlinx.coroutines.delay((durationSec * 1000).toLong() + 80L)
            track.stop()
            track.release()
        }
    }

    fun setTorchEnabled(enabled: Boolean): Result<Boolean> {
        return runCatching {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val torchCameraId = cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: error("No hardware flash LED detected on this device.")

            cm.setTorchMode(torchCameraId, enabled)
            enabled
        }
    }

    suspend fun runQuickBenchmark(
        readCurrentTempC: () -> Float,
        onProgress: (stage: String, progress: Float) -> Unit
    ): BenchmarkRunResult = withContext(Dispatchers.Default) {
        val startMs = System.currentTimeMillis()
        val startTemp = readCurrentTempC()
        var peakTemp = startTemp

        // Stage 1: Single-Core Integer & Floating Point Compute (Prime Sieve + Trig Matrix)
        onProgress("CPU Single-Core Compute", 0.15f)
        val singleOpsPerMs = measureSingleCoreOpsPerMs()
        peakTemp = maxOf(peakTemp, readCurrentTempC())

        // Stage 2: Multi-Core Parallel Throughput across all available cores
        onProgress("CPU Multi-Core Parallel Stress", 0.45f)
        val cores = Runtime.getRuntime().availableProcessors().coerceIn(1, 16)
        val multiOpsPerMs = coroutineScope {
            val t0 = System.nanoTime()
            val jobs = (0 until cores).map {
                async(Dispatchers.Default) { executeComputeKernel(iterations = 140_000) }
            }
            val checksum = jobs.awaitAll().sum()
            val elapsedMs = ((System.nanoTime() - t0) / 1_000_000.0).coerceAtLeast(1.0)
            // Keep checksum live so JIT cannot optimize away loop
            val liveWork = (cores * 140_000.0) + (checksum and 1L)
            liveWork / elapsedMs
        }
        peakTemp = maxOf(peakTemp, readCurrentTempC())

        // Stage 3: Memory Allocation, Copy & Random Stride Bandwidth
        onProgress("Memory Bandwidth & Latency", 0.72f)
        val memBandwidthMbSec = measureMemoryBandwidthMbSec()
        peakTemp = maxOf(peakTemp, readCurrentTempC())

        // Stage 4: Internal App Storage Sequential I/O
        onProgress("Storage Sequential Read / Write", 0.90f)
        val storageMbSec = measureStorageIoMbSec()
        peakTemp = maxOf(peakTemp, readCurrentTempC())

        onProgress("Finalizing Benchmark Scores", 1.0f)

        // Calibrate real measured rates into standard 500..11500 telemetry score curves
        val singleScore = (singleOpsPerMs * 1.15).roundToInt().coerceIn(550, 3800)
        val multiScore = (multiOpsPerMs * 1.12).roundToInt().coerceIn(singleScore, 11800)
        val memoryScore = (memBandwidthMbSec * 1.45).roundToInt().coerceIn(700, 5200)
        val composite = ((singleScore * 0.30f) + (multiScore * 0.45f) + (memoryScore * 0.25f)).roundToInt()

        BenchmarkRunResult(
            timestampMs = System.currentTimeMillis(),
            singleCoreScore = singleScore,
            multiCoreScore = multiScore,
            memoryScore = memoryScore,
            memoryBandwidthMbSec = memBandwidthMbSec.toFloat(),
            storageReadWriteMbSec = storageMbSec.toFloat(),
            compositeScore = composite,
            durationMs = (System.currentTimeMillis() - startMs).coerceAtLeast(100L),
            startTempC = startTemp,
            peakTempC = peakTemp
        )
    }

    private fun measureSingleCoreOpsPerMs(): Double {
        // Warmup
        executeComputeKernel(18_000)
        val t0 = System.nanoTime()
        val acc = executeComputeKernel(200_000)
        val elapsedMs = ((System.nanoTime() - t0) / 1_000_000.0).coerceAtLeast(1.0)
        return (200_000.0 + (acc and 1L)) / elapsedMs
    }

    private fun executeComputeKernel(iterations: Int): Long {
        var acc = 0L
        var x = 1.0001
        for (i in 2 until iterations) {
            // Mix integer primality check & floating-point transcendental ops
            var prime = (i and 1) != 0 || i == 2
            if (prime && i > 3) {
                val limit = sqrt(i.toDouble()).toInt()
                var d = 3
                while (d <= limit) {
                    if (i % d == 0) {
                        prime = false
                        break
                    }
                    d += 2
                }
            }
            if (prime) acc += i
            x = (x * 1.000003 + 0.000007) % 10.0
        }
        return acc + x.toLong()
    }

    private fun measureMemoryBandwidthMbSec(): Double {
        val arraySizeInts = 2 * 1024 * 1024 // 8 MB per buffer
        val src = IntArray(arraySizeInts) { it xor (it ushr 3) }
        val dst = IntArray(arraySizeInts)
        val passes = 16
        val bytesTransferred = arraySizeInts.toDouble() * 4.0 * 2.0 * passes // read + write

        val t0 = System.nanoTime()
        var checksum = 0L
        repeat(passes) { p ->
            System.arraycopy(src, 0, dst, 0, arraySizeInts)
            // Stride random-access verify
            var idx = p
            while (idx < arraySizeInts) {
                checksum += dst[idx]
                idx += 257
            }
        }
        val elapsedSec = ((System.nanoTime() - t0) / 1_000_000_000.0).coerceAtLeast(0.001)
        val mbPerSec = (bytesTransferred / (1024.0 * 1024.0)) / elapsedSec
        return (mbPerSec + (checksum and 1L) * 0.0001).coerceIn(150.0, 4500.0)
    }

    private suspend fun measureStorageIoMbSec(): Double = withContext(Dispatchers.IO) {
        val tempFile = File(context.cacheDir, "corepulse_bench_io.tmp")
        val block = ByteArray(64 * 1024) { (it and 0xFF).toByte() }
        val totalBlocks = 128 // 8 MB write + 8 MB read
        val totalMb = (block.size.toDouble() * totalBlocks * 2.0) / (1024.0 * 1024.0)
        return@withContext try {
            val t0 = System.nanoTime()
            FileOutputStream(tempFile).use { fos ->
                repeat(totalBlocks) { fos.write(block) }
                fos.fd.sync()
            }
            tempFile.inputStream().use { fis ->
                val readBuf = ByteArray(64 * 1024)
                while (fis.read(readBuf) > 0) {
                    // consume
                }
            }
            val elapsedSec = ((System.nanoTime() - t0) / 1_000_000_000.0).coerceAtLeast(0.001)
            (totalMb / elapsedSec).coerceIn(10.0, 4000.0)
        } catch (_: Exception) {
            120.0
        } finally {
            tempFile.delete()
        }
    }
}
