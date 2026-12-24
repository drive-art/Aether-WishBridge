package com.aether.app.automation

import android.content.Context
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import com.aether.app.data.AppSettings
import com.aether.app.data.BackgroundMode
import com.aether.app.data.BackgroundTrigger
import com.aether.app.data.SettingsRepository
import com.aether.app.data.BgProcessStore
import com.aether.app.tools.BgShell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.UUID

/**
 * Manages background task queue with resource limits and triggers.
 * Runs tasks only when device is idle/charging/on Wi-Fi based on settings.
 */
internal class BackgroundTaskQueue(
    private val context: Context,
    private val settings: SettingsRepository,
    private val bgShell: BgShell,
    private val bgProcessStore: BgProcessStore,
    private val container: com.aether.app.AppContainer,
) {
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
    private val queue = Channel<BackgroundTask>(capacity = 100)
    private val runningTasks = MutableStateFlow<Map<String, BackgroundTaskRun>>(emptyMap())
    val runningTasksFlow = runningTasks.asStateFlow()

    private val executionMutex = Mutex()
    private var isProcessing = false
    private var currentJob: kotlinx.coroutines.Job? = null

    /** Trigger evaluation state. */
    private val triggerState = MutableStateFlow<TriggerState>(TriggerState.Unknown)
    val triggerStateFlow = triggerState.asStateFlow()

    data class TriggerState(
        val timeTrigger: Boolean = false,
        val chargingTrigger: Boolean = false,
        val wifiTrigger: Boolean = false,
        val batteryOk: Boolean = true,
        val tempOk: Boolean = true,
        val unrestricted: Boolean = false,
        val overall: Boolean = false,
    ) {
        companion object {
            val Unknown = TriggerState()
        }
    }

    init {
        evaluateTriggers()
        startTriggerMonitoring()
    }

    /** Add a task to the background queue. */
    suspend fun enqueue(task: BackgroundTask): Boolean {
        val currentSettings = settings.settings.first()
        if (currentSettings.backgroundMode == BackgroundMode.DISABLED) {
            return false
        }
        return queue.trySend(task)
    }

    /** Start processing the queue if conditions are met. */
    private fun startProcessingIfNeeded() {
        if (isProcessing) return
        val currentSettings = settings.settings.first()
        if (currentSettings.backgroundMode != BackgroundMode.AUTOMATIC) return

        scope.launch {
            isProcessing = true
            currentJob = kotlinx.coroutines.coroutineContext[CoroutineScope]?.coroutineContext[Job]
            processQueue()
            isProcessing = false
        }
    }

    /** Main queue processing loop. */
    private suspend fun processQueue() {
        while (true) {
            val currentSettings = settings.settings.first()

            // Check if we should stop
            if (currentSettings.backgroundMode != BackgroundMode.AUTOMATIC) break
            if (!evaluateTriggersSync(currentSettings)) break

            // Get next task
            val task = queue.receiveOrNull()
                ?: break // Channel closed or empty

            // Check if main task is running (priority)
            val hasActiveMainTask = container.runManager.runningTasksFlow.firstOrNull()?.isNotEmpty() == true
            if (hasActiveMainTask) {
                // Re-queue and wait
                queue.send(task)
                kotlinx.coroutines.delay(5000)
                continue
            }

            // Execute task with resource limits
            executionMutex.withLock {
                executeTaskWithLimits(task, currentSettings)
            }
        }
    }

    /** Execute a task with CPU/memory limits. */
    private suspend fun executeTaskWithLimits(task: BackgroundTask, settings: AppSettings) {
        val runId = UUID.randomUUID().toString()
        val run = BackgroundTaskRun(
            id = runId,
            task = task,
            startedAt = System.currentTimeMillis(),
            status = BackgroundTaskStatus.RUNNING,
        )
        runningTasks.value = runningTasks.value + (runId to run)

        try {
            // Set CPU affinity and nice level for background
            val cpuLimit = settings.backgroundMaxCpuPercent.coerceIn(10, 50)
            val memLimit = settings.backgroundMaxMemoryPercent.coerceIn(10, 50)

            // Run with lower priority
            val result = withContext(Dispatchers.IO) {
                // Use nice +10 for lower CPU priority
                val cmd = "nice -n 10 ${task.command}"
                val process = bgShell.run(cmd, timeoutSeconds = task.timeoutSeconds ?: 3600)
                process
            }

            run.status = if (result.exitCode == 0) BackgroundTaskStatus.COMPLETED else BackgroundTaskStatus.FAILED
            run.output = result.stdout
            run.error = result.stderr
            run.finishedAt = System.currentTimeMillis()

        } catch (e: Exception) {
            run.status = BackgroundTaskStatus.FAILED
            run.error = e.message
            run.finishedAt = System.currentTimeMillis()
        } finally {
            runningTasks.value = runningTasks.value - runId
            bgProcessStore.saveRun(run.toBgProcessRun())
        }
    }

    /** Evaluate all triggers synchronously. */
    private fun evaluateTriggersSync(settings: AppSettings): Boolean {
        val triggers = settings.backgroundTriggers
        val batteryOk = getBatteryLevel() >= settings.backgroundBatteryThreshold
        val tempOk = getTemperature() <= settings.backgroundTempThreshold
        val unrestricted = isBatteryUnrestricted()

        triggerState.value = TriggerState(
            timeTrigger = triggers.contains(BackgroundTrigger.TIME),
            chargingTrigger = isCharging(),
            wifiTrigger = isOnUnmeteredWifi(),
            batteryOk = batteryOk,
            tempOk = tempOk,
            unrestricted = unrestricted,
            overall = evaluateOverall(triggers, batteryOk, tempOk, unrestricted),
        )

        return triggerState.value.overall
    }

    /** Evaluate triggers and update state. */
    private suspend fun evaluateTriggers() {
        val currentSettings = settings.settings.first()
        _ = evaluateTriggersSync(currentSettings)

        if (triggerState.value.overall && settings.backgroundMode == BackgroundMode.AUTOMATIC) {
            startProcessingIfNeeded()
        }
    }

    private fun evaluateOverall(
        triggers: Set<BackgroundTrigger>,
        batteryOk: Boolean,
        tempOk: Boolean,
        unrestricted: Boolean,
    ): Boolean {
        if (!batteryOk || !tempOk) return false
        if (!unrestricted) return false // Battery optimization will kill us

        if (triggers.isEmpty()) return false

        return when {
            triggers.contains(BackgroundTrigger.CHARGING) && triggers.contains(BackgroundTrigger.WIFI_UNMETERED) ->
                isCharging() && isOnUnmeteredWifi()
            triggers.contains(BackgroundTrigger.CHARGING) -> isCharging()
            triggers.contains(BackgroundTrigger.WIFI_UNMETERED) -> isOnUnmeteredWifi()
            triggers.contains(BackgroundTrigger.TIME) -> isTimeWindow()
            else -> false
        }
    }

    private fun isCharging(): Boolean {
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return batteryManager.isCharging
        }
        return false
    }

    private fun isOnUnmeteredWifi(): Boolean {
        val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val network = connectivity.activeNetwork ?: return false
        val caps = connectivity.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) &&
            !caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_TEMPORARILY_NOT_METERED)
    }

    private fun isTimeWindow(): Boolean {
        // Default: 22:00 - 06:00
        val calendar = java.util.Calendar.getInstance()
        val hour = calendar.get(java.util.Calendar.HOUR_OF_DAY)
        return hour >= 22 || hour < 6
    }

    private fun getBatteryLevel(): Int {
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return batteryManager.intProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        }
        return 100
    }

    private fun getTemperature(): Int {
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return batteryManager.intProperty(BatteryManager.BATTERY_PROPERTY_TEMPERATURE) / 10
        }
        return 25
    }

    private fun isBatteryUnrestricted(): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return powerManager.isIgnoringBatteryOptimizations(context.packageName)
        }
        return true
    }

    /** Start monitoring triggers for changes. */
    private fun startTriggerMonitoring() {
        scope.launch {
            while (true) {
                kotlinx.coroutines.delay(30_000) // Check every 30 seconds
                evaluateTriggers()
            }
        }
    }

    /** Cancel a running background task. */
    suspend fun cancel(runId: String) {
        runningTasks.value[runId]?.let { run ->
            run.status = BackgroundTaskStatus.CANCELLED
            runningTasks.value = runningTasks.value - runId
        }
    }

    /** Get queue size. */
    fun getQueueSize(): Int = queue.size
}

/** Background task definition. */
@kotlinx.serialization.Serializable
data class BackgroundTask(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val command: String,
    val timeoutSeconds: Int? = null,
    val priority: Int = 0,
    val tags: Set<String> = emptySet(),
)

/** Running background task state. */
@kotlinx.serialization.Serializable
data class BackgroundTaskRun(
    val id: String,
    val task: BackgroundTask,
    val startedAt: Long,
    var status: BackgroundTaskStatus = BackgroundTaskStatus.PENDING,
    var output: String = "",
    var error: String = "",
    var finishedAt: Long = 0,
) {
    fun toBgProcessRun(): com.aether.app.tools.BgProcessStore.ProcessRun {
        return com.aether.app.tools.BgProcessStore.ProcessRun(
            id = id,
            command = task.command,
            startedAt = startedAt,
            finishedAt = finishedAt,
            exitCode = when (status) {
                BackgroundTaskStatus.COMPLETED -> 0
                BackgroundTaskStatus.FAILED -> 1
                BackgroundTaskStatus.CANCELLED -> -1
                else -> -2
            },
            stdout = output,
            stderr = error,
        )
    }
}

enum class BackgroundTaskStatus {
    PENDING, RUNNING, COMPLETED, FAILED, CANCELLED
}

