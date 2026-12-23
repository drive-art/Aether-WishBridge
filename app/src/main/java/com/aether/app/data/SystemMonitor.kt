package com.aether.app.data

import android.content.Context
import android.os.Build
import android.os.BatteryManager
import android.os.PowerManager
import android.os.Process
import java.io.BufferedReader
import java.io.FileReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Real-time system metrics: CPU usage, battery temperature, thermal state.
 * Updates every 2 seconds on IO dispatcher.
 */
class SystemMonitor(private val context: Context) {

    private val _cpuUsage = MutableStateFlow(0f)
    val cpuUsage = _cpuUsage.asStateFlow()

    private val _temperature = MutableStateFlow(25)
    val temperature = _temperature.asStateFlow()

    private val _thermalStatus = MutableStateFlow(ThermalStatus.NORMAL)
    val thermalStatus = _thermalStatus.asStateFlow()

    private val _batteryLevel = MutableStateFlow(100)
    val batteryLevel = _batteryLevel.asStateFlow()

    private val _isCharging = MutableStateFlow(false)
    val isCharging = _isCharging.asStateFlow()

    init {
        startMonitoring()
    }

    private fun startMonitoring() {
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            while (true) {
                try {
                    updateMetrics()
                } catch (e: Exception) {
                    // Ignore monitoring errors
                }
                delay(2000)
            }
        }
    }

    private suspend fun updateMetrics() = withContext(Dispatchers.IO) {
        // CPU usage from /proc/stat
        val cpu = readCpuUsage()
        _cpuUsage.value = cpu

        // Battery temperature and level
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val temp = batteryManager.intProperty(BatteryManager.BATTERY_PROPERTY_TEMPERATURE) / 10
            _temperature.value = temp.coerceIn(-20, 80)
            _batteryLevel.value = batteryManager.intProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)

            // Charging state
            val charging = batteryManager.intProperty(BatteryManager.BATTERY_PROPERTY_STATUS) ==
                BatteryManager.BATTERY_STATUS_CHARGING
            _isCharging.value = charging

            // Thermal status (API 31+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                val thermalHeadroom = powerManager.getThermalHeadroom(1000)
                _thermalStatus.value = when {
                    thermalHeadroom < 0 -> ThermalStatus.CRITICAL
                    thermalHeadroom < 500 -> ThermalStatus.SERIOUS
                    thermalHeadroom < 2000 -> ThermalStatus.WARNING
                    else -> ThermalStatus.NORMAL
                }
            }
        }
    }

    /**
     * Reads CPU usage percentage from /proc/stat.
     * Returns 0-100 float.
     */
    private fun readCpuUsage(): Float {
        val statFile = java.io.File("/proc/stat")
        if (!statFile.exists()) return 0f

        var totalTime = 0L
        var idleTime = 0L

        BufferedReader(FileReader(statFile)).use { reader ->
            val line = reader.readLine()
            if (line != null && line.startsWith("cpu ")) {
                val parts = line.trim().split("\\s+")
                if (parts.size >= 8) {
                    // user, nice, system, idle, iowait, irq, softirq, steal
                    for (i in 1 until parts.size) {
                        val time = parts[i].toLongOrNull() ?: 0L
                        totalTime += time
                        if (i == 4) idleTime = time // idle is 4th field (index 4)
                    }
                }
            }
        }

        // Store previous values for delta calculation
        if (prevTotalTime > 0) {
            val deltaTotal = totalTime - prevTotalTime
            val deltaIdle = idleTime - prevIdleTime
            if (deltaTotal > 0) {
                val usage = 100f * (deltaTotal - deltaIdle) / deltaTotal
                prevTotalTime = totalTime
                prevIdleTime = idleTime
                return usage.coerceIn(0f, 100f)
            }
        }

        prevTotalTime = totalTime
        prevIdleTime = idleTime
        return 0f
    }

    companion object {
        var prevTotalTime = 0L
        var prevIdleTime = 0L
    }
}

enum class ThermalStatus {
    NORMAL,     // Cool, normal operation
    WARNING,    // Getting warm
    SERIOUS,    // Hot, throttling likely
    CRITICAL    // Very hot, heavy throttling
}

/**
 * Character state derived from system metrics.
 */
enum class CharacterState {
    SLEEPING,   // Low CPU, screen off/idle
    IDLE,       // Low CPU, app in background
    THINKING,   // High CPU, model generating
    WORKING,    // Medium CPU, tools running
    WARMING,    // Temperature rising
    TIRED,      // High temperature, throttling
    HAPPY,      // Task completed successfully
    ERROR       // Task failed or critical temp
}

/**
 * Derives character state from system metrics and app activity.
 */
fun deriveCharacterState(
    cpuUsage: Float,
    temperature: Int,
    thermalStatus: ThermalStatus,
    isAppActive: Boolean,
    isTaskRunning: Boolean,
    lastTaskResult: TaskResult? = null
): CharacterState {
    // Critical temperature takes priority
    if (thermalStatus == ThermalStatus.CRITICAL || temperature >= 55) return CharacterState.ERROR
    if (thermalStatus == ThermalStatus.SERIOUS || temperature >= 45) return CharacterState.TIRED
    if (thermalStatus == ThermalStatus.WARNING || temperature >= 40) return CharacterState.WARMING

    // App not active -> sleeping
    if (!isAppActive) return CharacterState.SLEEPING

    // Task running -> thinking or working
    if (isTaskRunning) {
        return if (cpuUsage > 50f) CharacterState.THINKING else CharacterState.WORKING
    }

    // Last task result
    return when (lastTaskResult) {
        TaskResult.SUCCESS -> CharacterState.HAPPY
        TaskResult.FAILED -> CharacterState.ERROR
        null -> CharacterState.IDLE
    }
}

enum class TaskResult { SUCCESS, FAILED }
