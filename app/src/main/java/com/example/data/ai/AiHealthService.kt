package com.example.data.ai

import android.util.Log
import com.example.data.model.AiChatMessage
import com.example.data.model.AiHealthReport
import com.example.data.model.AiOptimizationTip
import com.example.data.model.BenchmarkRunResult
import com.example.data.model.DeviceSpecProfile
import com.example.data.model.HardwareTestItem
import com.example.data.model.HealthScoreBreakdown
import com.example.data.model.LiveTelemetrySnapshot
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.Locale

private const val TAG = "AiHealthService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

class AiHealthService {

    private val healthReportSchema = Schema.obj(
        properties = mapOf(
            "headlineGrade" to Schema.string(description = "Short grade like A+, A, B+, B, C, or Optimal"),
            "overallVerdict" to Schema.string(description = "2 concise sentences summarizing overall device health and capability"),
            "batteryAnalysis" to Schema.string(description = "Concise assessment of battery health, charging/discharge rate, and longevity"),
            "thermalAnalysis" to Schema.string(description = "Concise assessment of thermal headroom and temperature behavior"),
            "performanceBottlenecks" to Schema.string(description = "Concise note on CPU, RAM, storage, or benchmark bottlenecks"),
            "tips" to Schema.array(
                description = "4 to 5 actionable optimization tips grounded in the device's real telemetry",
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Short actionable tip headline"),
                        "detail" to Schema.string(description = "1-2 sentences explaining exactly what to do and why"),
                        "category" to Schema.enumeration(
                            values = listOf("Battery", "Thermal", "Performance", "Storage", "Display"),
                            description = "Subsystem category"
                        ),
                        "impact" to Schema.enumeration(
                            values = listOf("High", "Medium", "Low"),
                            description = "Expected impact level"
                        )
                    )
                )
            )
        )
    )

    private fun buildStructuredModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content {
                text(
                    "You are CorePulse Hardware Diagnostics AI, an expert Android silicon, battery, thermal, and performance engineer. " +
                        "Analyze the user's real device telemetry accurately, concisely, and without fluff. Never invent metrics that were not provided."
                )
            },
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = healthReportSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun buildChatModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content {
                text(
                    "You are CorePulse Hardware Diagnostics AI inside an Android telemetry cockpit app. " +
                        "Answer questions directly, technically, and concisely using the real device telemetry context supplied with the user's message. " +
                        "Keep responses crisp (under 140 words) with clear actionable recommendations."
                )
            },
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryStructuredModel by lazy { buildStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW) }
    private val fallbackStructuredModel by lazy { buildStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL) }

    private val primaryChatModel by lazy { buildChatModel(PRIMARY_MODEL, ThinkingLevel.LOW) }
    private val fallbackChatModel by lazy { buildChatModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL) }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase(Locale.US)
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel, String) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary, PRIMARY_MODEL) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback, FALLBACK_MODEL) }
    }

    suspend fun generateHealthAudit(
        profile: DeviceSpecProfile,
        live: LiveTelemetrySnapshot,
        health: HealthScoreBreakdown,
        tests: List<HardwareTestItem>,
        latestBenchmark: BenchmarkRunResult?
    ): AiHealthReport {
        val telemetryBrief = formatTelemetryPromptContext(profile, live, health, tests, latestBenchmark)
        val prompt = """
            Analyze this Android device's live hardware telemetry and produce a structured diagnostic health report with prioritized optimization tips:

            $telemetryBrief
        """.trimIndent()

        val (rawJson, usedModel) = runWithFallback(primaryStructuredModel, fallbackStructuredModel) { model, name ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString() to name
        }

        if (rawJson.isBlank()) {
            error("Gemini returned an empty diagnostic response.")
        }

        val json = JSONObject(rawJson)
        val tipsArray = json.optJSONArray("tips")
        val tips = buildList {
            if (tipsArray != null) {
                for (i in 0 until tipsArray.length()) {
                    val item = tipsArray.optJSONObject(i) ?: continue
                    add(
                        AiOptimizationTip(
                            title = item.optString("title", "Optimize Subsystem"),
                            detail = item.optString("detail", ""),
                            category = item.optString("category", "Performance"),
                            impact = item.optString("impact", "Medium")
                        )
                    )
                }
            }
        }

        return AiHealthReport(
            overallVerdict = json.optString("overallVerdict", "Device telemetry analyzed."),
            headlineGrade = json.optString("headlineGrade", "A"),
            batteryAnalysis = json.optString("batteryAnalysis", "Battery operating normally."),
            thermalAnalysis = json.optString("thermalAnalysis", "Thermal state nominal."),
            performanceBottlenecks = json.optString("performanceBottlenecks", "No severe bottlenecks detected."),
            tips = tips,
            generatedAtMs = System.currentTimeMillis(),
            modelUsed = usedModel
        )
    }

    suspend fun streamHardwareQuestion(
        question: String,
        history: List<AiChatMessage>,
        profile: DeviceSpecProfile,
        live: LiveTelemetrySnapshot,
        health: HealthScoreBreakdown,
        tests: List<HardwareTestItem>,
        latestBenchmark: BenchmarkRunResult?,
        onChunk: (accumulatedText: String) -> Unit
    ): String {
        val telemetryContext = formatTelemetryPromptContext(profile, live, health, tests, latestBenchmark)
        val sdkHistory = history.takeLast(8).map { msg ->
            content(if (msg.isUser) "user" else "model") { text(msg.text) }
        }
        val contextualPrompt = """
            [LIVE DEVICE TELEMETRY]
            $telemetryContext

            [USER QUESTION]
            $question
        """.trimIndent()

        return runWithFallback(primaryChatModel, fallbackChatModel) { model, _ ->
            val chat = model.startChat(history = sdkHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(contextualPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString()
        }
    }

    private fun formatTelemetryPromptContext(
        profile: DeviceSpecProfile,
        live: LiveTelemetrySnapshot,
        health: HealthScoreBreakdown,
        tests: List<HardwareTestItem>,
        latestBenchmark: BenchmarkRunResult?
    ): String = buildString {
        appendLine("Device: ${profile.deviceName} | SoC: ${profile.socSummary} | OS: ${profile.androidVersionLabel}")
        appendLine("GPU: ${profile.gpuRenderer} | Display: ${profile.displaySummary} | Cores: ${profile.cpuCores}")
        appendLine("Computed Health Score: ${health.overallScore}/100 (Memory ${health.memoryScore}, Thermal ${health.thermalScore}, Battery ${health.batteryScore}, Storage ${health.storageScore})")
        appendLine("Live CPU Load: ${live.cpuUsagePercent.toInt()}% | RAM: ${live.ramUsedMb}/${live.ramTotalMb} MB (${live.ramUsagePercent.toInt()}%)")
        appendLine("Storage: ${String.format(Locale.US, "%.1f / %.1f GB (%.0f%% used)", live.storageUsedGb, live.storageTotalGb, live.storageUsagePercent)}")
        appendLine(
            "Battery: ${live.battery.levelPercent}% (${live.battery.statusLabel}, ${live.battery.plugTypeLabel}), " +
                "Health=${live.battery.healthLabel}, Temp=${String.format(Locale.US, "%.1fC", live.battery.temperatureC)}, " +
                "Voltage=${live.battery.voltageMv}mV, Current=${String.format(Locale.US, "%.0fmA", live.battery.currentMa)}, " +
                "Power=${String.format(Locale.US, "%.2fW", live.battery.powerWatts)} (${live.battery.chargingSpeedTier})"
        )
        appendLine("Thermal Status: ${live.thermalStatusLabel} | Headroom: ${live.thermalHeadroom?.let { String.format(Locale.US, "%.2f", it) } ?: "N/A"}")
        appendLine("Network: ${live.networkTransport} | Cameras: ${profile.cameraLenses.size} lenses")
        val testSummary = tests.joinToString(", ") { "${it.id.title}=${it.status.name}" }
        appendLine("Lab Tests: $testSummary")
        if (latestBenchmark != null) {
            appendLine(
                "Latest Benchmark: Composite=${latestBenchmark.compositeScore}, " +
                    "SingleCore=${latestBenchmark.singleCoreScore}, MultiCore=${latestBenchmark.multiCoreScore}, " +
                    "Memory=${latestBenchmark.memoryScore} (${String.format(Locale.US, "%.0f MB/s", latestBenchmark.memoryBandwidthMbSec)}), " +
                    "TempDelta=${String.format(Locale.US, "+%.1fC", (latestBenchmark.peakTempC - latestBenchmark.startTempC).coerceAtLeast(0f))}"
            )
        }
    }
}
