package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.model.BenchmarkRunResult
import com.example.data.model.DeviceSpecProfile
import com.example.data.model.HardwareTestId
import com.example.data.model.HardwareTestItem
import com.example.data.model.HardwareTestStatus
import com.example.data.model.LiveTelemetrySnapshot
import com.example.data.model.SavedSnapshotSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Entity(tableName = "device_snapshots")
data class DeviceSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val timestampMs: Long,
    val healthScore: Int,
    val cpuUsagePercent: Float,
    val ramUsagePercent: Float,
    val batteryLevel: Int,
    val batteryTempC: Float,
    val payloadJson: String
)

@Entity(tableName = "benchmark_runs")
data class BenchmarkRunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampMs: Long,
    val singleCoreScore: Int,
    val multiCoreScore: Int,
    val memoryScore: Int,
    val memoryBandwidthMbSec: Float,
    val storageReadWriteMbSec: Float,
    val compositeScore: Int,
    val durationMs: Long,
    val startTempC: Float,
    val peakTempC: Float
)

@Entity(tableName = "hardware_test_results")
data class HardwareTestEntity(
    @PrimaryKey val testId: String,
    val status: String,
    val updatedAtMs: Long
)

@Dao
interface CorePulseDao {
    @Query("SELECT * FROM device_snapshots ORDER BY timestampMs DESC")
    fun observeSnapshots(): Flow<List<DeviceSnapshotEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshot(entity: DeviceSnapshotEntity): Long

    @Query("DELETE FROM device_snapshots WHERE id = :id")
    suspend fun deleteSnapshot(id: Long)

    @Query("SELECT * FROM benchmark_runs ORDER BY timestampMs DESC")
    fun observeBenchmarks(): Flow<List<BenchmarkRunEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBenchmark(entity: BenchmarkRunEntity): Long

    @Query("DELETE FROM benchmark_runs WHERE id = :id")
    suspend fun deleteBenchmark(id: Long)

    @Query("SELECT * FROM hardware_test_results")
    fun observeHardwareTests(): Flow<List<HardwareTestEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHardwareTest(entity: HardwareTestEntity)
}

@Database(
    entities = [DeviceSnapshotEntity::class, BenchmarkRunEntity::class, HardwareTestEntity::class],
    version = 1,
    exportSchema = false
)
abstract class CorePulseDatabase : RoomDatabase() {
    abstract fun dao(): CorePulseDao

    companion object {
        @Volatile
        private var INSTANCE: CorePulseDatabase? = null

        fun getInstance(context: Context): CorePulseDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CorePulseDatabase::class.java,
                    "corepulse_vault.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class VaultRepository(private val dao: CorePulseDao) {

    val snapshots: Flow<List<SavedSnapshotSummary>> = dao.observeSnapshots().map { list ->
        list.map {
            SavedSnapshotSummary(
                id = it.id,
                title = it.title,
                timestampMs = it.timestampMs,
                healthScore = it.healthScore,
                cpuUsagePercent = it.cpuUsagePercent,
                ramUsagePercent = it.ramUsagePercent,
                batteryLevel = it.batteryLevel,
                batteryTempC = it.batteryTempC,
                payloadJson = it.payloadJson
            )
        }
    }

    val benchmarks: Flow<List<BenchmarkRunResult>> = dao.observeBenchmarks().map { list ->
        list.map {
            BenchmarkRunResult(
                id = it.id,
                timestampMs = it.timestampMs,
                singleCoreScore = it.singleCoreScore,
                multiCoreScore = it.multiCoreScore,
                memoryScore = it.memoryScore,
                memoryBandwidthMbSec = it.memoryBandwidthMbSec,
                storageReadWriteMbSec = it.storageReadWriteMbSec,
                compositeScore = it.compositeScore,
                durationMs = it.durationMs,
                startTempC = it.startTempC,
                peakTempC = it.peakTempC
            )
        }
    }

    val hardwareTests: Flow<List<HardwareTestItem>> = dao.observeHardwareTests().map { stored ->
        val map = stored.associateBy { it.testId }
        HardwareTestId.entries.map { id ->
            val entity = map[id.name]
            val status = entity?.let {
                runCatching { HardwareTestStatus.valueOf(it.status) }.getOrDefault(HardwareTestStatus.UNTESTED)
            } ?: HardwareTestStatus.UNTESTED
            HardwareTestItem(id = id, status = status, updatedAtMs = entity?.updatedAtMs)
        }
    }

    suspend fun saveSnapshot(
        profile: DeviceSpecProfile,
        live: LiveTelemetrySnapshot,
        healthScore: Int
    ): Long {
        val formatter = SimpleDateFormat("MMM d • HH:mm", Locale.US)
        val payload = SpecExporter.buildJsonReport(profile, live, healthScore)
        val entity = DeviceSnapshotEntity(
            title = "${profile.model.ifBlank { "Device" }} • ${formatter.format(Date(live.timestampMs))}",
            timestampMs = live.timestampMs,
            healthScore = healthScore,
            cpuUsagePercent = live.cpuUsagePercent,
            ramUsagePercent = live.ramUsagePercent,
            batteryLevel = live.battery.levelPercent,
            batteryTempC = live.battery.temperatureC,
            payloadJson = payload
        )
        return dao.insertSnapshot(entity)
    }

    suspend fun deleteSnapshot(id: Long) = dao.deleteSnapshot(id)

    suspend fun saveBenchmark(result: BenchmarkRunResult): Long {
        return dao.insertBenchmark(
            BenchmarkRunEntity(
                timestampMs = result.timestampMs,
                singleCoreScore = result.singleCoreScore,
                multiCoreScore = result.multiCoreScore,
                memoryScore = result.memoryScore,
                memoryBandwidthMbSec = result.memoryBandwidthMbSec,
                storageReadWriteMbSec = result.storageReadWriteMbSec,
                compositeScore = result.compositeScore,
                durationMs = result.durationMs,
                startTempC = result.startTempC,
                peakTempC = result.peakTempC
            )
        )
    }

    suspend fun deleteBenchmark(id: Long) = dao.deleteBenchmark(id)

    suspend fun recordTestResult(testId: HardwareTestId, status: HardwareTestStatus) {
        dao.upsertHardwareTest(
            HardwareTestEntity(
                testId = testId.name,
                status = status.name,
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }
}

object SpecExporter {
    fun buildJsonReport(
        profile: DeviceSpecProfile,
        live: LiveTelemetrySnapshot,
        healthScore: Int
    ): String {
        val root = JSONObject().apply {
            put("app", "CorePulse")
            put("generatedAt", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).format(Date(live.timestampMs)))
            put("healthScore", healthScore)
            put("device", JSONObject().apply {
                put("name", profile.deviceName)
                put("soc", profile.socSummary)
                put("android", profile.androidVersionLabel)
                put("cpuCores", profile.cpuCores)
                put("gpu", profile.gpuRenderer)
                put("display", profile.displaySummary)
            })
            put("liveTelemetry", JSONObject().apply {
                put("cpuUsagePercent", live.cpuUsagePercent)
                put("ramUsedMb", live.ramUsedMb)
                put("ramTotalMb", live.ramTotalMb)
                put("storageUsedGb", live.storageUsedGb)
                put("storageTotalGb", live.storageTotalGb)
                put("thermalStatus", live.thermalStatusLabel)
                put("network", live.networkTransport)
            })
            put("battery", JSONObject().apply {
                put("levelPercent", live.battery.levelPercent)
                put("status", live.battery.statusLabel)
                put("health", live.battery.healthLabel)
                put("temperatureC", live.battery.temperatureC)
                put("voltageMv", live.battery.voltageMv)
                put("currentMa", live.battery.currentMa)
                put("powerWatts", live.battery.powerWatts)
                put("speedTier", live.battery.chargingSpeedTier)
            })
            val sectionsArray = JSONArray()
            profile.sections.forEach { sec ->
                val secObj = JSONObject()
                secObj.put("section", sec.title)
                val rowsObj = JSONObject()
                sec.rows.forEach { rowsObj.put(it.label.trim(), it.value) }
                secObj.put("specs", rowsObj)
                sectionsArray.put(secObj)
            }
            put("hardwareSections", sectionsArray)
        }
        return root.toString(2)
    }

    fun buildMarkdownReport(
        profile: DeviceSpecProfile,
        live: LiveTelemetrySnapshot,
        healthScore: Int,
        latestBenchmark: BenchmarkRunResult?
    ): String = buildString {
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(live.timestampMs))
        appendLine("# CorePulse Hardware & Telemetry Report")
        appendLine()
        appendLine("- **Device**: ${profile.deviceName}")
        appendLine("- **Generated**: $dateStr")
        appendLine("- **System Health Score**: $healthScore / 100")
        appendLine()
        appendLine("## Live Telemetry")
        appendLine("- **CPU Load**: ${live.cpuUsagePercent.toInt()}% (${profile.cpuCores} cores)")
        appendLine("- **Memory**: ${live.ramUsedMb} MB / ${live.ramTotalMb} MB (${live.ramUsagePercent.toInt()}%)")
        appendLine("- **Storage**: ${String.format(Locale.US, "%.1f / %.1f GB", live.storageUsedGb, live.storageTotalGb)}")
        appendLine("- **Battery**: ${live.battery.levelPercent}% • ${live.battery.statusLabel} • ${String.format(Locale.US, "%.1f°C", live.battery.temperatureC)} • ${String.format(Locale.US, "%.1fW", live.battery.powerWatts)}")
        appendLine("- **Thermal Status**: ${live.thermalStatusLabel}")
        appendLine("- **Network**: ${live.networkTransport}")
        if (latestBenchmark != null) {
            appendLine()
            appendLine("## Latest Benchmark")
            appendLine("- **Composite Score**: ${latestBenchmark.compositeScore}")
            appendLine("- **CPU Single / Multi**: ${latestBenchmark.singleCoreScore} / ${latestBenchmark.multiCoreScore}")
            appendLine("- **Memory Score**: ${latestBenchmark.memoryScore} (${String.format(Locale.US, "%.0f MB/s", latestBenchmark.memoryBandwidthMbSec)})")
            appendLine("- **Storage I/O**: ${String.format(Locale.US, "%.0f MB/s", latestBenchmark.storageReadWriteMbSec)}")
        }
        profile.sections.forEach { section ->
            appendLine()
            appendLine("## ${section.title}")
            section.rows.forEach { row ->
                appendLine("- **${row.label.trim()}**: ${row.value}")
            }
        }
    }
}
