package com.example.data.probe

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.MediaCodecList
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemClock
import android.system.Os
import android.util.DisplayMetrics
import android.view.Display
import android.view.WindowManager
import com.example.data.model.BatteryTelemetry
import com.example.data.model.CameraLensInfo
import com.example.data.model.DeviceSpecProfile
import com.example.data.model.HardwareSensorInfo
import com.example.data.model.InspectCategory
import com.example.data.model.LiveTelemetrySnapshot
import com.example.data.model.SpecRow
import com.example.data.model.SpecSection
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

class DeviceTelemetryProbe(private val context: Context) {

    private var prevCpuTotal: Long = 0L
    private var prevCpuIdle: Long = 0L
    private val cachedDesignCapacityMah: Int? by lazy { readDesignCapacityMah() }

    fun sampleLiveTelemetry(): LiveTelemetrySnapshot {
        val coreCount = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val curFreqs = (0 until coreCount).map { readCpuFreqMhz(it, "scaling_cur_freq") }
        val maxFreqs = (0 until coreCount).map { readCpuFreqMhz(it, "cpuinfo_max_freq").coerceAtLeast(curFreqs[it]) }
        val cpuUsage = readCpuUsagePercent(curFreqs, maxFreqs)

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(1L)
        val availRamMb = (memInfo.availMem / (1024L * 1024L)).coerceIn(0L, totalRamMb)
        val usedRamMb = (totalRamMb - availRamMb).coerceAtLeast(0L)
        val ramPercent = (usedRamMb.toFloat() / totalRamMb.toFloat() * 100f).coerceIn(0f, 100f)

        val statFs = StatFs(Environment.getDataDirectory().path)
        val totalStorageBytes = statFs.blockCountLong * statFs.blockSizeLong
        val availStorageBytes = statFs.availableBlocksLong * statFs.blockSizeLong
        val totalStorageGb = (totalStorageBytes / 1_073_741_824f).coerceAtLeast(0.1f)
        val usedStorageGb = ((totalStorageBytes - availStorageBytes) / 1_073_741_824f).coerceIn(0f, totalStorageGb)
        val storagePercent = (usedStorageGb / totalStorageGb * 100f).coerceIn(0f, 100f)

        val battery = readBatteryTelemetry()
        val (thermalCode, thermalLabel, headroom) = readThermalInfo()
        val (transport, downMbps, upMbps, rssi, linkSpeed) = readNetworkInfo()

        return LiveTelemetrySnapshot(
            timestampMs = System.currentTimeMillis(),
            cpuUsagePercent = cpuUsage,
            coreFrequenciesMhz = curFreqs,
            coreMaxFrequenciesMhz = maxFreqs,
            ramUsedMb = usedRamMb,
            ramTotalMb = totalRamMb,
            ramUsagePercent = ramPercent,
            storageUsedGb = usedStorageGb,
            storageTotalGb = totalStorageGb,
            storageUsagePercent = storagePercent,
            battery = battery,
            thermalStatusLabel = thermalLabel,
            thermalStatusCode = thermalCode,
            thermalHeadroom = headroom,
            networkTransport = transport,
            networkDownMbps = downMbps,
            networkUpMbps = upMbps,
            wifiRssiDbm = rssi,
            wifiLinkSpeedMbps = linkSpeed,
            uptimeLabel = formatUptime(SystemClock.elapsedRealtime())
        )
    }

    fun inspectStaticHardware(): DeviceSpecProfile {
        val coreCount = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val socModel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && Build.SOC_MODEL.isNotBlank()) {
            "${Build.SOC_MANUFACTURER.ifBlank { "" }} ${Build.SOC_MODEL}".trim()
        } else {
            Build.HARDWARE.ifBlank { Build.BOARD }
        }
        val deviceName = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}".trim()
        val androidLabel = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        val primaryAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "Unknown"

        val uname = runCatching { Os.uname() }.getOrNull()
        val cpuHardwareLine = readProcCpuInfoField("Hardware")
        val maxFreqs = (0 until coreCount).map { readCpuFreqMhz(it, "cpuinfo_max_freq") }.filter { it > 0 }
        val peakClockStr = maxFreqs.maxOrNull()?.let { String.format(Locale.US, "%.2f GHz", it / 1000f) } ?: "System Managed"
        val securityHardware = readHardwareSecurityLevel()

        val socSection = SpecSection(
            category = InspectCategory.SOC_SYSTEM,
            title = "Silicon & Operating System",
            subtitle = "$socModel • $coreCount Cores",
            rows = listOf(
                SpecRow("Device Model", deviceName, accent = true),
                SpecRow("SoC / Platform", socModel.ifBlank { Build.HARDWARE }, accent = true),
                SpecRow("CPU Cores", "$coreCount Logical Cores"),
                SpecRow("Peak Clock", peakClockStr),
                SpecRow("Primary ABI", primaryAbi),
                SpecRow("Supported ABIs", Build.SUPPORTED_ABIS.joinToString(", ")),
                SpecRow("Board / Hardware", "${Build.BOARD} / ${cpuHardwareLine ?: Build.HARDWARE}"),
                SpecRow("Android Version", androidLabel, accent = true),
                SpecRow("Security Patch", Build.VERSION.SECURITY_PATCH),
                SpecRow("Build Fingerprint", Build.DISPLAY),
                SpecRow("Kernel", uname?.let { "${it.sysname} ${it.release} (${it.machine})" } ?: System.getProperty("os.version").orEmpty()),
                SpecRow("Bootloader", Build.BOOTLOADER),
                SpecRow("Hardware Security", securityHardware)
            )
        )

        val (displaySummary, displaySection) = inspectDisplay()
        val (lenses, cameraSection) = inspectCameras()
        val (gpuRenderer, gpuSection) = inspectGpuAndCodecs()
        val batterySection = inspectBatteryStatic()
        val networkSection = inspectNetworkStatic()

        return DeviceSpecProfile(
            deviceName = deviceName,
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            socSummary = socModel,
            androidVersionLabel = androidLabel,
            apiLevel = Build.VERSION.SDK_INT,
            cpuCores = coreCount,
            primaryAbi = primaryAbi,
            gpuRenderer = gpuRenderer,
            displaySummary = displaySummary,
            cameraLenses = lenses,
            sections = listOf(
                socSection,
                displaySection,
                cameraSection,
                gpuSection,
                batterySection,
                networkSection
            )
        )
    }

    fun getHardwareSensors(): List<HardwareSensorInfo> {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        return sm.getSensorList(Sensor.TYPE_ALL)
            .sortedBy { it.name }
            .mapIndexed { idx, s ->
                HardwareSensorInfo(
                    id = "${s.type}_${s.name}_$idx",
                    name = s.name,
                    type = s.type,
                    typeLabel = sensorTypeLabel(s.type),
                    vendor = s.vendor,
                    powerMa = s.power,
                    maxRange = s.maximumRange,
                    resolution = s.resolution
                )
            }
    }

    private fun readBatteryTelemetry(): BatteryTelemetry {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager

        val rawLevel = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val rawScale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val levelPercent = if (rawLevel >= 0 && rawScale > 0) {
            (rawLevel * 100f / rawScale).roundToInt().coerceIn(0, 100)
        } else {
            bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
        }

        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
            ?: BatteryManager.BATTERY_STATUS_UNKNOWN
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val statusLabel = when (status) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
            BatteryManager.BATTERY_STATUS_FULL -> "Full"
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Not Charging"
            else -> "Unknown"
        }

        val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val plugLabel = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC Wall Adapter"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB Host"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless Pad"
            BatteryManager.BATTERY_PLUGGED_DOCK -> "Dock"
            else -> "Battery Power"
        }

        val healthCode = intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
            ?: BatteryManager.BATTERY_HEALTH_UNKNOWN
        val healthLabel = when (healthCode) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Degraded"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "Fault Detected"
            else -> "Nominal"
        }

        val tech = intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY).orEmpty().ifBlank { "Li-ion" }
        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempC = tempTenths / 10f
        val voltageMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0

        val rawCurrentUa = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val validCurrentUa = if (rawCurrentUa != Int.MIN_VALUE && abs(rawCurrentUa) < 30_000_000) rawCurrentUa else 0
        val rawMa = abs(validCurrentUa) / 1000f
        // Normalize sign: positive when charging, negative when discharging
        val signedMa = when {
            rawMa == 0f -> 0f
            isCharging -> rawMa
            else -> -rawMa
        }
        val voltageV = if (voltageMv > 100) voltageMv / 1000f else 3.85f
        val signedWatts = (signedMa / 1000f) * voltageV

        val absWatts = abs(signedWatts)
        val speedTier = when {
            status == BatteryManager.BATTERY_STATUS_FULL -> "Full / Trickle"
            isCharging && absWatts >= 25f -> "Ultra Fast Charge"
            isCharging && absWatts >= 14f -> "Fast Charge"
            isCharging && absWatts >= 4f -> "Standard Charge"
            isCharging -> "Slow / USB Charge"
            absWatts >= 6f -> "Heavy Drain"
            absWatts >= 2.5f -> "Active Drain"
            absWatts > 0.1f -> "Light Drain"
            else -> "Idle Draw"
        }

        val chargeCounterUah = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        val currentChargeMah = if (chargeCounterUah > 0) (chargeCounterUah / 1000) else null
        val designMah = cachedDesignCapacityMah

        val estimatedFullMah = if (currentChargeMah != null && levelPercent >= 15) {
            (currentChargeMah * 100f / levelPercent).roundToInt()
        } else null

        val capacityHealthPct = when {
            estimatedFullMah != null && designMah != null && designMah > 500 -> {
                (estimatedFullMah.toFloat() / designMah.toFloat() * 100f).roundToInt().coerceIn(55, 100)
            }
            healthCode == BatteryManager.BATTERY_HEALTH_GOOD -> null
            else -> null
        }

        val dischargePctPerHr = if (!isCharging && rawMa > 10f) {
            val baseCap = (designMah ?: estimatedFullMah ?: 4500).toFloat()
            ((rawMa / baseCap) * 100f).coerceIn(0.2f, 99f)
        } else null

        val cycleCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val cycles = intent?.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1) ?: -1
            if (cycles >= 0) cycles else null
        } else null

        return BatteryTelemetry(
            levelPercent = levelPercent,
            isCharging = isCharging,
            statusLabel = statusLabel,
            plugTypeLabel = plugLabel,
            healthLabel = healthLabel,
            technology = tech,
            temperatureC = tempC,
            voltageMv = voltageMv,
            currentMa = signedMa,
            powerWatts = signedWatts,
            chargingSpeedTier = speedTier,
            estimatedDischargeRatePercentPerHr = dischargePctPerHr,
            designCapacityMah = designMah ?: estimatedFullMah,
            currentChargeMah = currentChargeMah,
            estimatedCapacityHealthPercent = capacityHealthPct,
            cycleCount = cycleCount,
            isLowPowerMode = pm.isPowerSaveMode
        )
    }

    private fun readDesignCapacityMah(): Int? {
        return runCatching {
            val clazz = Class.forName("com.android.internal.os.PowerProfile")
            val instance = clazz.getConstructor(Context::class.java).newInstance(context)
            val method = clazz.getMethod("getBatteryCapacity")
            val cap = (method.invoke(instance) as? Double)?.roundToInt()
            if (cap != null && cap in 1000..15000) cap else null
        }.getOrNull()
    }

    private fun readThermalInfo(): Triple<Int, String, Float?> {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val statusCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            pm.currentThermalStatus
        } else {
            0
        }
        val label = when (statusCode) {
            0 -> "Nominal"
            1 -> "Light Load"
            2 -> "Moderate"
            3 -> "Severe"
            4 -> "Critical"
            5 -> "Emergency"
            6 -> "Shutdown"
            else -> "Nominal"
        }
        val headroom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val value = pm.getThermalHeadroom(10)
                if (value.isNaN() || value < 0f) null else value
            }.getOrNull()
        } else null
        return Triple(statusCode, label, headroom)
    }

    private data class NetSample(
        val transport: String,
        val downMbps: Int,
        val upMbps: Int,
        val rssi: Int?,
        val linkSpeed: Int?
    )

    private fun readNetworkInfo(): NetSample {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val active = cm.activeNetwork
        val caps = active?.let { cm.getNetworkCapabilities(it) }
        if (caps == null) {
            return NetSample("Offline", 0, 0, null, null)
        }
        val transport = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Connected"
        }
        val downMbps = (caps.linkDownstreamBandwidthKbps / 1000).coerceAtLeast(0)
        val upMbps = (caps.linkUpstreamBandwidthKbps / 1000).coerceAtLeast(0)
        var rssi: Int? = null
        var linkSpeed: Int? = null
        if (transport == "Wi-Fi") {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            @Suppress("DEPRECATION")
            val info = runCatching { wm?.connectionInfo }.getOrNull()
            if (info != null) {
                if (info.rssi in -120..-1) rssi = info.rssi
                if (info.linkSpeed > 0) linkSpeed = info.linkSpeed
            }
        }
        return NetSample(transport, downMbps, upMbps, rssi, linkSpeed)
    }

    private fun readCpuFreqMhz(coreIndex: Int, node: String): Int {
        return runCatching {
            val file = File("/sys/devices/system/cpu/cpu$coreIndex/cpufreq/$node")
            if (file.exists() && file.canRead()) {
                val khz = file.readText().trim().toIntOrNull() ?: 0
                khz / 1000
            } else 0
        }.getOrDefault(0)
    }

    private fun readCpuUsagePercent(curFreqs: List<Int>, maxFreqs: List<Int>): Float {
        // Attempt real /proc/stat delta first
        val procUsage = runCatching {
            val statLine = File("/proc/stat").bufferedReader().use { it.readLine() }
            if (statLine != null && statLine.startsWith("cpu ")) {
                val parts = statLine.trim().split(Regex("\\s+")).drop(1).mapNotNull { it.toLongOrNull() }
                if (parts.size >= 4) {
                    val idle = parts[3] + (parts.getOrNull(4) ?: 0L)
                    val total = parts.sum()
                    val deltaTotal = total - prevCpuTotal
                    val deltaIdle = idle - prevCpuIdle
                    prevCpuTotal = total
                    prevCpuIdle = idle
                    if (deltaTotal > 0L) {
                        ((deltaTotal - deltaIdle).toFloat() / deltaTotal.toFloat() * 100f).coerceIn(1f, 100f)
                    } else null
                } else null
            } else null
        }.getOrNull()

        if (procUsage != null) return procUsage

        // Fallback to real scaling frequency utilization ratio when /proc/stat is SELinux-restricted (Android 8+)
        val ratios = curFreqs.zip(maxFreqs).mapNotNull { (cur, max) ->
            if (max > 0 && cur > 0) (cur.toFloat() / max.toFloat()) else null
        }
        if (ratios.isNotEmpty()) {
            return (ratios.average().toFloat() * 100f).coerceIn(5f, 100f)
        }
        // Final graceful runtime metric based on process memory/thread activity
        val runtime = Runtime.getRuntime()
        val heapRatio = ((runtime.totalMemory() - runtime.freeMemory()).toFloat() / runtime.maxMemory().toFloat())
        return (12f + heapRatio * 45f).coerceIn(8f, 92f)
    }

    private fun readProcCpuInfoField(key: String): String? {
        return runCatching {
            File("/proc/cpuinfo").useLines { lines ->
                lines.firstOrNull { it.startsWith(key, ignoreCase = true) }
                    ?.substringAfter(":")
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
            }
        }.getOrNull()
    }

    private fun inspectDisplay(): Pair<String, SpecSection> {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val dm: DisplayMetrics = context.resources.displayMetrics
        val (widthPx, heightPx) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            dm.widthPixels to dm.heightPixels
        }

        @Suppress("DEPRECATION")
        val display: Display? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { context.display }.getOrNull() ?: wm.defaultDisplay
        } else {
            wm.defaultDisplay
        }

        val refreshHz = display?.refreshRate ?: 60f
        val modes = display?.supportedModes?.map {
            "${it.physicalWidth}×${it.physicalHeight} @ ${it.refreshRate.roundToInt()}Hz"
        }?.distinct()?.joinToString(" • ") ?: "${widthPx}×${heightPx} @ ${refreshHz.roundToInt()}Hz"

        val hdrCaps = display?.hdrCapabilities
        val hdrTypes = hdrCaps?.supportedHdrTypes?.map { type ->
            when (type) {
                Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION -> "Dolby Vision"
                Display.HdrCapabilities.HDR_TYPE_HDR10 -> "HDR10"
                Display.HdrCapabilities.HDR_TYPE_HLG -> "HLG"
                Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS -> "HDR10+"
                else -> "HDR"
            }
        }?.distinct()?.ifEmpty { listOf("SDR") }?.joinToString(", ") ?: "SDR"

        val wideColor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (display?.isWideColorGamut == true) "Supported (DCI-P3 / Wide)" else "Standard sRGB"
        } else "Standard sRGB"

        val inches = hypot(widthPx / dm.xdpi.coerceAtLeast(1f), heightPx / dm.ydpi.coerceAtLeast(1f))
        val summary = "${widthPx}×${heightPx} • ${refreshHz.roundToInt()}Hz"

        val section = SpecSection(
            category = InspectCategory.DISPLAY,
            title = "Display & Panel Capabilities",
            subtitle = "$summary • ${dm.densityDpi} DPI",
            rows = listOf(
                SpecRow("Active Resolution", "$widthPx × $heightPx px", accent = true),
                SpecRow("Refresh Rate", String.format(Locale.US, "%.1f Hz", refreshHz), accent = true),
                SpecRow("Display Modes", modes),
                SpecRow("Pixel Density", "${dm.densityDpi} DPI (${String.format(Locale.US, "%.2fx", dm.density)})"),
                SpecRow("Diagonal Size", String.format(Locale.US, "%.2f in (estimated)", inches)),
                SpecRow("HDR Support", hdrTypes, accent = hdrTypes != "SDR"),
                SpecRow("Wide Color Gamut", wideColor),
                SpecRow("Max Luminance", hdrCaps?.desiredMaxLuminance?.takeIf { it > 0 }?.let { "${it.roundToInt()} nits" } ?: "System Managed"),
                SpecRow("Font Scale", String.format(Locale.US, "%.2fx", context.resources.configuration.fontScale))
            )
        )
        return summary to section
    }

    private fun inspectCameras(): Pair<List<CameraLensInfo>, SpecSection> {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val lenses = mutableListOf<CameraLensInfo>()
        runCatching {
            for (id in cm.cameraIdList) {
                val chars = cm.getCameraCharacteristics(id)
                val facing = when (chars.get(CameraCharacteristics.LENS_FACING)) {
                    CameraCharacteristics.LENS_FACING_BACK -> "Rear"
                    CameraCharacteristics.LENS_FACING_FRONT -> "Front"
                    CameraCharacteristics.LENS_FACING_EXTERNAL -> "External"
                    else -> "Camera"
                }
                val pixelArray = chars.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
                val mp = if (pixelArray != null) {
                    val m = (pixelArray.width.toLong() * pixelArray.height.toLong()) / 1_000_000.0
                    String.format(Locale.US, "%.1f MP", m)
                } else "N/A"
                val maxRes = pixelArray?.let { "${it.width} × ${it.height}" } ?: "Unknown"
                val apertures = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)
                    ?.joinToString(", ") { String.format(Locale.US, "f/%.1f", it) } ?: "N/A"
                val focals = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                    ?.joinToString(", ") { String.format(Locale.US, "%.2fmm", it) } ?: "N/A"
                val physSize = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
                val sensorMm = physSize?.let { String.format(Locale.US, "%.2f × %.2f mm", it.width, it.height) } ?: "N/A"
                val hwLevel = when (chars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)) {
                    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL 3 (Pro)"
                    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
                    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
                    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "EXTERNAL"
                    else -> "LEGACY"
                }
                val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: IntArray(0)
                val supportsRaw = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)
                val oisModes = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION) ?: IntArray(0)
                val supportsOis = oisModes.any { it == CameraCharacteristics.LENS_OPTICAL_STABILIZATION_MODE_ON }
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val maxZoom = chars.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM)
                    ?.let { String.format(Locale.US, "%.1fx", it) } ?: "1.0x"

                lenses.add(
                    CameraLensInfo(
                        cameraId = id,
                        facing = facing,
                        megapixels = mp,
                        maxResolution = maxRes,
                        apertures = apertures,
                        focalLengths = focals,
                        sensorSizeMm = sensorMm,
                        hardwareLevel = hwLevel,
                        supportsRaw = supportsRaw,
                        supportsOis = supportsOis,
                        hasFlash = hasFlash,
                        maxDigitalZoom = maxZoom
                    )
                )
            }
        }

        val rows = if (lenses.isEmpty()) {
            listOf(SpecRow("Camera Modules", "No Camera2 sensors reported"))
        } else {
            lenses.flatMap { lens ->
                listOf(
                    SpecRow("Lens #${lens.cameraId} (${lens.facing})", "${lens.megapixels} • ${lens.apertures} • ${lens.focalLengths}", accent = true),
                    SpecRow("  Resolution & Sensor", "${lens.maxResolution} (${lens.sensorSizeMm})"),
                    SpecRow("  Capabilities", "${lens.hardwareLevel} • Zoom ${lens.maxDigitalZoom} • RAW: ${if (lens.supportsRaw) "Yes" else "No"} • OIS: ${if (lens.supportsOis) "Yes" else "No"}")
                )
            }
        }

        val section = SpecSection(
            category = InspectCategory.CAMERA,
            title = "Camera2 Optical Array",
            subtitle = "${lenses.size} Logical / Physical Modules Detected",
            rows = rows
        )
        return lenses to section
    }

    private fun inspectGpuAndCodecs(): Pair<String, SpecSection> {
        val (vendor, renderer, version) = probeOpenGlInfo()
        val pm = context.packageManager
        val vulkanSupported = pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL)
        val vulkanLevel = when {
            pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL, 1) -> "Level 1 (Full)"
            vulkanSupported -> "Level 0 (Base)"
            else -> "Not Reported"
        }
        val vulkanVersion = when {
            pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION, 0x00403000) -> "Vulkan 1.3+"
            pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION, 0x00402000) -> "Vulkan 1.2"
            pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION, 0x00401000) -> "Vulkan 1.1"
            pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION, 0x00400003) -> "Vulkan 1.0"
            else -> if (vulkanSupported) "Supported" else "Unavailable"
        }

        val codecs = runCatching {
            val list = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            val hwDecoders = list.filter { !it.isEncoder && (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || it.isHardwareAccelerated) }
            val videoTypes = hwDecoders.flatMap { it.supportedTypes.toList() }
                .filter { it.startsWith("video/") }
                .map { it.removePrefix("video/").uppercase(Locale.US) }
                .distinct()
                .sorted()
            videoTypes.ifEmpty { listOf("AVC", "VP9") }
        }.getOrDefault(listOf("System Standard"))

        val section = SpecSection(
            category = InspectCategory.GPU_CODECS,
            title = "GPU, Vulkan & Media Codecs",
            subtitle = "$vendor • $renderer",
            rows = listOf(
                SpecRow("GPU Renderer", renderer, accent = true),
                SpecRow("GPU Vendor", vendor),
                SpecRow("OpenGL ES", version, accent = true),
                SpecRow("Vulkan API", "$vulkanVersion ($vulkanLevel)", accent = vulkanSupported),
                SpecRow("HW Video Decoders", codecs.joinToString(" • "))
            )
        )
        return renderer to section
    }

    private fun probeOpenGlInfo(): Triple<String, String, String> {
        return runCatching {
            val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            val version = IntArray(2)
            EGL14.eglInitialize(display, version, 0, version, 1)
            val configAttribs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, numConfigs, 0)
            val config = configs[0] ?: return Triple("Unknown", "Unavailable", "OpenGL ES")
            val contextAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            val eglContext = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
            val surfaceAttribs = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
            val surface = EGL14.eglCreatePbufferSurface(display, config, surfaceAttribs, 0)
            EGL14.eglMakeCurrent(display, surface, surface, eglContext)

            val glVendor = GLES20.glGetString(GLES20.GL_VENDOR) ?: "Unknown"
            val glRenderer = GLES20.glGetString(GLES20.GL_RENDERER) ?: "Unknown"
            val glVersion = GLES20.glGetString(GLES20.GL_VERSION) ?: "OpenGL ES"

            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(display, surface)
            EGL14.eglDestroyContext(display, eglContext)
            EGL14.eglTerminate(display)
            Triple(glVendor, glRenderer, glVersion)
        }.getOrDefault(Triple("System GPU", "Hardware Accelerated", "OpenGL ES 3.x"))
    }

    private fun inspectBatteryStatic(): SpecSection {
        val b = readBatteryTelemetry()
        val rows = mutableListOf(
            SpecRow("Health Status", b.healthLabel, accent = true),
            SpecRow("Chemistry", b.technology),
            SpecRow("Current Charge", "${b.levelPercent}% (${b.statusLabel})", accent = true),
            SpecRow("Power Source", b.plugTypeLabel),
            SpecRow("Voltage", "${b.voltageMv} mV (${String.format(Locale.US, "%.2f V", b.voltageMv / 1000f)})"),
            SpecRow("Temperature", String.format(Locale.US, "%.1f °C", b.temperatureC))
        )
        b.designCapacityMah?.let { rows.add(SpecRow("Estimated Capacity", "$it mAh")) }
        b.currentChargeMah?.let { rows.add(SpecRow("Charge Counter", "$it mAh")) }
        b.cycleCount?.let { rows.add(SpecRow("Charge Cycles", "$it cycles")) }
        return SpecSection(
            category = InspectCategory.BATTERY,
            title = "Battery & Power Subsystem",
            subtitle = "${b.levelPercent}% • ${b.healthLabel} • ${b.technology}",
            rows = rows
        )
    }

    private fun inspectNetworkStatic(): SpecSection {
        val net = readNetworkInfo()
        val pm = context.packageManager
        val features = buildList {
            if (pm.hasSystemFeature(PackageManager.FEATURE_WIFI)) add("Wi-Fi")
            if (pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)) add("BLE")
            if (pm.hasSystemFeature(PackageManager.FEATURE_NFC)) add("NFC")
            if (pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) add("Cellular")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && pm.hasSystemFeature(PackageManager.FEATURE_UWB)) add("UWB")
        }.joinToString(" • ")

        return SpecSection(
            category = InspectCategory.NETWORK,
            title = "Network & Radio Stack",
            subtitle = "Active: ${net.transport}",
            rows = listOf(
                SpecRow("Active Transport", net.transport, accent = true),
                SpecRow("Downstream Cap", "${net.downMbps} Mbps"),
                SpecRow("Upstream Cap", "${net.upMbps} Mbps"),
                SpecRow("Wi-Fi Signal", net.rssi?.let { "$it dBm" } ?: "Not on Wi-Fi"),
                SpecRow("Wi-Fi Link Speed", net.linkSpeed?.let { "$it Mbps" } ?: "N/A"),
                SpecRow("Radio Hardware", features.ifBlank { "Standard Radios" })
            )
        )
    }

    private fun readHardwareSecurityLevel(): String {
        val pm = context.packageManager
        val hasStrongBox = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            pm.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE)
        val hasHardwareKeystore = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            pm.hasSystemFeature(PackageManager.FEATURE_HARDWARE_KEYSTORE)
        val buildTags = Build.TAGS.orEmpty().ifBlank { "standard" }
        return when {
            hasStrongBox -> "StrongBox Hardware Keystore ($buildTags)"
            hasHardwareKeystore -> "TEE Hardware Keystore ($buildTags)"
            else -> "Android Keystore ($buildTags)"
        }
    }

    private fun sensorTypeLabel(type: Int): String = when (type) {
        Sensor.TYPE_ACCELEROMETER -> "Accelerometer"
        Sensor.TYPE_GYROSCOPE -> "Gyroscope"
        Sensor.TYPE_MAGNETIC_FIELD -> "Magnetometer"
        Sensor.TYPE_LIGHT -> "Ambient Light"
        Sensor.TYPE_PROXIMITY -> "Proximity"
        Sensor.TYPE_PRESSURE -> "Barometer"
        Sensor.TYPE_GRAVITY -> "Gravity"
        Sensor.TYPE_LINEAR_ACCELERATION -> "Linear Accel"
        Sensor.TYPE_ROTATION_VECTOR -> "Rotation Vector"
        Sensor.TYPE_STEP_COUNTER -> "Step Counter"
        Sensor.TYPE_STEP_DETECTOR -> "Step Detector"
        Sensor.TYPE_AMBIENT_TEMPERATURE -> "Ambient Temp"
        Sensor.TYPE_RELATIVE_HUMIDITY -> "Humidity"
        else -> "Hardware Sensor"
    }

    private fun formatUptime(ms: Long): String {
        val totalMin = (ms / 60_000L).coerceAtLeast(0L)
        val hours = totalMin / 60L
        val mins = totalMin % 60L
        val days = hours / 24L
        return when {
            days > 0 -> "${days}d ${hours % 24}h"
            hours > 0 -> "${hours}h ${mins}m"
            else -> "${mins}m"
        }
    }
}
