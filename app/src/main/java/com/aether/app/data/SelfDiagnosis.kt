package com.aether.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.serialization.Serializable

/**
 * Self-diagnosis journal - tracks app health metrics locally and generates human-readable reports.
 * Nothing leaves the device without explicit owner approval.
 */
@Serializable
data class HealthSnapshot(
    val timestamp: Long = Clock.System.now().epochMilliseconds,
    val screenJankPercent: Float = 0f,        // % frames > 16ms
    val memoryUsagePercent: Float = 0f,       // % of max heap
    val batteryPercent: Int = 100,            // device battery
    val batteryTempCelsius: Float = 0f,       // battery temperature
    val errorCount: Int = 0,                  // errors since last snapshot
    val crashCount: Int = 0,                  // crashes since last snapshot
    val avgResponseTimeMs: Long = 0,          // avg LLM response time
    val slowResponseCount: Int = 0,           // responses > 30s
    val networkErrorCount: Int = 0,           // network failures
    val storageFreePercent: Float = 0f,       // % free storage
    val cpuUsagePercent: Float = 0f,          // app CPU usage
)

@Serializable
data class HealthReport(
    val snapshot: HealthSnapshot,
    val severity: Severity,
    val summary: String,
    val details: List<Detail>,
    val suggestedActions: List<SuggestedAction>,
) {
    @Serializable
    enum class Severity { HEALTHY, WARNING, CRITICAL }
    
    @Serializable
    data class Detail(
        val metric: String,
        val value: String,
        val threshold: String,
        val status: Status,
    ) {
        @Serializable
        enum class Status { OK, WARNING, CRITICAL }
    }
    
    @Serializable
    data class SuggestedAction(
        val id: String,
        val title: String,
        val description: String,
        val autoFixAvailable: Boolean,
        val requiresApproval: Boolean = true,
    )
}

class SelfDiagnosisJournal private constructor(
    private val context: android.content.Context,
) {
    private val prefs = context.getSharedPreferences("self_diagnosis_journal", android.content.Context.MODE_PRIVATE)
    private val maxSnapshots = 100
    
    private val _currentSnapshot = MutableStateFlow(HealthSnapshot())
    val currentSnapshot: StateFlow<HealthSnapshot> = _currentSnapshot.asStateFlow()
    
    private val _reports = MutableStateFlow<List<HealthReport>>(emptyList())
    val reports: StateFlow<List<HealthReport>> = _reports.asStateFlow()
    
    private var collectionJob: kotlinx.coroutines.Job? = null
    
    // Callback for proactive health alerts (WARNING/CRITICAL)
    private var healthAlertListener: ((HealthReport) -> Unit)? = null
    
    fun setHealthAlertListener(listener: (HealthReport) -> Unit) {
        healthAlertListener = listener
    }
    
    private fun notifyHealthAlert(report: HealthReport) {
        healthAlertListener?.invoke(report)
    }
    
    companion object {
        @Volatile private var INSTANCE: SelfDiagnosisJournal? = null
        fun getInstance(context: android.content.Context): SelfDiagnosisJournal {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SelfDiagnosisJournal(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
    
    init {
        loadReports()
    }
    
    fun startPeriodicCollection(intervalMinutes: Int = 30) {
        collectionJob?.cancel()
        collectionJob = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            while (true) {
                collectSnapshot()
                generateReport()
                kotlinx.coroutines.delay(intervalMinutes * 60 * 1000L)
            }
        }
    }
    
    fun stopPeriodicCollection() {
        collectionJob?.cancel()
        collectionJob = null
    }
    
    fun collectSnapshot(): HealthSnapshot {
        val snapshot = HealthSnapshot(
            screenJankPercent = measureScreenJank(),
            memoryUsagePercent = measureMemoryUsage(),
            batteryPercent = measureBatteryPercent(),
            batteryTempCelsius = measureBatteryTemp(),
            errorCount = measureErrorCount(),
            crashCount = measureCrashCount(),
            avgResponseTimeMs = measureAvgResponseTime(),
            slowResponseCount = measureSlowResponses(),
            networkErrorCount = measureNetworkErrors(),
            storageFreePercent = measureStorageFree(),
            cpuUsagePercent = measureCpuUsage(),
        )
        _currentSnapshot.value = snapshot
        saveSnapshot(snapshot)
        return snapshot
    }
    
    fun generateReport(): HealthReport {
        val snapshot = _currentSnapshot.value
        val details = mutableListOf<HealthReport.Detail>()
        val actions = mutableListOf<HealthReport.SuggestedAction>()
        
        // Screen jank
        if (snapshot.screenJankPercent > 15f) {
            details.add(HealthReport.Detail(
                "Screen smoothness", "${snapshot.screenJankPercent.toInt()}% jank",
                "< 5%", HealthReport.Detail.Status.CRITICAL
            ))
            actions.add(HealthReport.SuggestedAction(
                "reduce_animations", "Reduce animations",
                "Lower animation scale in Developer Options or enable 'Reduce motion' in Accessibility",
                autoFixAvailable = false, requiresApproval = true
            ))
        } else if (snapshot.screenJankPercent > 5f) {
            details.add(HealthReport.Detail(
                "Screen smoothness", "${snapshot.screenJankPercent.toInt()}% jank",
                "< 5%", HealthReport.Detail.Status.WARNING
            ))
        } else {
            details.add(HealthReport.Detail(
                "Screen smoothness", "${snapshot.screenJankPercent.toInt()}% jank",
                "< 5%", HealthReport.Detail.Status.OK
            ))
        }
        
        // Memory
        if (snapshot.memoryUsagePercent > 85f) {
            details.add(HealthReport.Detail(
                "Memory usage", "${snapshot.memoryUsagePercent.toInt()}%",
                "< 80%", HealthReport.Detail.Status.CRITICAL
            ))
            actions.add(HealthReport.SuggestedAction(
                "clear_caches", "Clear caches",
                "Clear image cache, conversation history, and temporary files",
                autoFixAvailable = true, requiresApproval = true
            ))
        } else if (snapshot.memoryUsagePercent > 70f) {
            details.add(HealthReport.Detail(
                "Memory usage", "${snapshot.memoryUsagePercent.toInt()}%",
                "< 80%", HealthReport.Detail.Status.WARNING
            ))
        } else {
            details.add(HealthReport.Detail(
                "Memory usage", "${snapshot.memoryUsagePercent.toInt()}%",
                "< 80%", HealthReport.Detail.Status.OK
            ))
        }
        
        // Battery
        if (snapshot.batteryPercent < 15) {
            details.add(HealthReport.Detail(
                "Battery", "${snapshot.batteryPercent}%",
                "> 20%", HealthReport.Detail.Status.WARNING
            ))
        } else {
            details.add(HealthReport.Detail(
                "Battery", "${snapshot.batteryPercent}%",
                "> 20%", HealthReport.Detail.Status.OK
            ))
        }
        
        if (snapshot.batteryTempCelsius > 40f) {
            details.add(HealthReport.Detail(
                "Battery temperature", "${snapshot.batteryTempCelsius.toInt()}°C",
                "< 35°C", HealthReport.Detail.Status.CRITICAL
            ))
            actions.add(HealthReport.SuggestedAction(
                "cool_down", "Let device cool",
                "Pause background tasks and reduce CPU usage until temperature drops",
                autoFixAvailable = true, requiresApproval = true
            ))
        }
        
        // Errors
        if (snapshot.errorCount > 10) {
            details.add(HealthReport.Detail(
                "Errors (session)", snapshot.errorCount.toString(),
                "< 5", HealthReport.Detail.Status.CRITICAL
            ))
            actions.add(HealthReport.SuggestedAction(
                "review_errors", "Review error log",
                "Check diagnostic log for recurring patterns and report if needed",
                autoFixAvailable = false, requiresApproval = true
            ))
        } else if (snapshot.errorCount > 3) {
            details.add(HealthReport.Detail(
                "Errors (session)", snapshot.errorCount.toString(),
                "< 5", HealthReport.Detail.Status.WARNING
            ))
        } else {
            details.add(HealthReport.Detail(
                "Errors (session)", snapshot.errorCount.toString(),
                "< 5", HealthReport.Detail.Status.OK
            ))
        }
        
        // Crashes
        if (snapshot.crashCount > 0) {
            details.add(HealthReport.Detail(
                "Crashes (session)", snapshot.crashCount.toString(),
                "0", HealthReport.Detail.Status.CRITICAL
            ))
            actions.add(HealthReport.SuggestedAction(
                "send_crash_report", "Send crash report",
                "Share crash logs with developer for analysis",
                autoFixAvailable = false, requiresApproval = true
            ))
        } else {
            details.add(HealthReport.Detail(
                "Crashes (session)", "0",
                "0", HealthReport.Detail.Status.OK
            ))
        }
        
        // Response time
        if (snapshot.avgResponseTimeMs > 30000) {
            details.add(HealthReport.Detail(
                "Avg response time", "${(snapshot.avgResponseTimeMs / 1000).toInt()}s",
                "< 10s", HealthReport.Detail.Status.CRITICAL
            ))
            actions.add(HealthReport.SuggestedAction(
                "switch_model", "Try faster model",
                "Switch to a smaller/faster model or enable speculative decoding",
                autoFixAvailable = false, requiresApproval = true
            ))
        } else if (snapshot.avgResponseTimeMs > 15000) {
            details.add(HealthReport.Detail(
                "Avg response time", "${(snapshot.avgResponseTimeMs / 1000).toInt()}s",
                "< 10s", HealthReport.Detail.Status.WARNING
            ))
        } else {
            details.add(HealthReport.Detail(
                "Avg response time", "${(snapshot.avgResponseTimeMs / 1000).toInt()}s",
                "< 10s", HealthReport.Detail.Status.OK
            ))
        }
        
        // Slow responses
        if (snapshot.slowResponseCount > 5) {
            details.add(HealthReport.Detail(
                "Slow responses (>30s)", snapshot.slowResponseCount.toString(),
                "< 2", HealthReport.Detail.Status.WARNING
            ))
        }
        
        // Network errors
        if (snapshot.networkErrorCount > 10) {
            details.add(HealthReport.Detail(
                "Network errors", snapshot.networkErrorCount.toString(),
                "< 5", HealthReport.Detail.Status.WARNING
            ))
            actions.add(HealthReport.SuggestedAction(
                "check_connection", "Check network",
                "Verify internet connection and try different network",
                autoFixAvailable = false, requiresApproval = true
            ))
        }
        
        // Storage
        if (snapshot.storageFreePercent < 10f) {
            details.add(HealthReport.Detail(
                "Free storage", "${snapshot.storageFreePercent.toInt()}%",
                "> 15%", HealthReport.Detail.Status.CRITICAL
            ))
            actions.add(HealthReport.SuggestedAction(
                "free_storage", "Free up space",
                "Delete old conversations, clear caches, or move files to cloud",
                autoFixAvailable = true, requiresApproval = true
            ))
        } else if (snapshot.storageFreePercent < 20f) {
            details.add(HealthReport.Detail(
                "Free storage", "${snapshot.storageFreePercent.toInt()}%",
                "> 15%", HealthReport.Detail.Status.WARNING
            ))
        } else {
            details.add(HealthReport.Detail(
                "Free storage", "${snapshot.storageFreePercent.toInt()}%",
                "> 15%", HealthReport.Detail.Status.OK
            ))
        }
        
        // Determine overall severity
        val severity = when {
            details.any { it.status == HealthReport.Detail.Status.CRITICAL } -> HealthReport.Severity.CRITICAL
            details.any { it.status == HealthReport.Detail.Status.WARNING } -> HealthReport.Severity.WARNING
            else -> HealthReport.Severity.HEALTHY
        }
        
        // Generate human-readable summary
        val summary = generateSummary(severity, details, actions)
        
        val report = HealthReport(
            snapshot = snapshot,
            severity = severity,
            summary = summary,
            details = details,
            suggestedActions = actions,
        )
        
        _reports.update { (it + report).take(maxSnapshots) }
        saveReports()
        
        // Proactive alert: Aletheia speaks to owner at WARNING/CRITICAL
        if (severity != HealthReport.Severity.HEALTHY) {
            notifyHealthAlert(report)
        }
        
        return report
    }
    
    private fun generateSummary(
        severity: HealthReport.Severity,
        details: List<HealthReport.Detail>,
        actions: List<HealthReport.SuggestedAction>
    ): String {
        val criticalCount = details.count { it.status == HealthReport.Detail.Status.CRITICAL }
        val warningCount = details.count { it.status == HealthReport.Detail.Status.WARNING }
        
        return when (severity) {
            HealthReport.Severity.HEALTHY -> "Аля чувствует себя отлично. Все системы в норме."
            HealthReport.Severity.WARNING -> "Аля замечает $warningCount предупреждений. ${actions.firstOrNull()?.title ?: "Рекомендуется внимание"}."
            HealthReport.Severity.CRITICAL -> "Аля не в форме: $criticalCount критических проблем. Нужно: ${actions.joinToString(", ") { it.title }}."
        }
    }
    
    // Measurement implementations
    private fun measureScreenJank(): Float {
        // Use FrameMetrics (API 24+) to measure jank
        // For now, return 0 - needs Window.OnFrameMetricsAvailableListener integration
        // This would be set up in MainActivity and reported via callback
        return prefs.getFloat("last_jank_percent", 0f)
    }
    
    private fun measureMemoryUsage(): Float {
        val runtime = Runtime.getRuntime()
        return ((runtime.totalMemory() - runtime.freeMemory()).toFloat() / runtime.maxMemory() * 100)
    }
    
    private fun measureBatteryPercent(): Int {
        val intent = context.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, -1) ?: -1
        return if (level >= 0 && scale > 0) (level * 100 / scale) else 100
    }
    
    private fun measureBatteryTemp(): Float {
        val intent = context.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
        val temp = intent?.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        return temp / 10f // tenths of degree Celsius
    }
    
    private fun measureErrorCount(): Int = prefs.getInt("error_count", 0)
    
    private fun measureCrashCount(): Int {
        // Crashes are recorded via Thread.setDefaultUncaughtExceptionHandler
        // in MainApplication, which calls recordCrash() before process dies
        return prefs.getInt("crash_count", 0)
    }
    
    private fun measureAvgResponseTime(): Long = prefs.getLong("avg_response_time", 0)
    private fun measureSlowResponses(): Int = prefs.getInt("slow_responses", 0)
    private fun measureNetworkErrors(): Int = prefs.getInt("network_errors", 0)
    private fun measureStorageFree(): Float {
        val stats = android.os.Environment.getDataDirectory().let { dir ->
            val stat = android.os.StatFs(dir.path)
            stat.freeBlocksLong.toFloat() / stat.blockCountLong * 100
        }
        return stats
    }
    
    private fun measureCpuUsage(): Float {
        // Read /proc/self/stat for CPU time delta
        // Returns % of one core; 100% = one full core
        try {
            val lines = java.io.File("/proc/self/stat").readText().trim().split("\\s+")
            if (lines.size >= 17) {
                val utime = lines[13].toLong()
                val stime = lines[14].toLong()
                val totalTime = utime + stime
                val currentTime = System.currentTimeMillis()
                val lastTime = prefs.getLong("cpu_last_time", currentTime)
                val lastTotal = prefs.getLong("cpu_last_total", totalTime)
                val timeDelta = currentTime - lastTime
                if (timeDelta > 0) {
                    val cpuDelta = totalTime - lastTotal
                    // clock ticks per second
                    val clkTck = android.os.SystemClock.currentThreadTimeMillis() // approximation
                    val usage = (cpuDelta * 1000f / timeDelta) / 100f // rough %
                    prefs.edit {
                        putLong("cpu_last_time", currentTime)
                        putLong("cpu_last_total", totalTime)
                    }
                    return usage.coerceIn(0f, 200f)
                }
            }
        } catch (e: Exception) {
            // Ignore
        }
        return 0f
    }
    
    /** Call this from MainActivity with FrameMetrics listener */
    fun reportFrameMetrics(jankPercent: Float) {
        prefs.edit { putFloat("last_jank_percent", jankPercent) }
    }
    
    /** Call this from ViewModel when LLM response completes */
    fun reportResponseTime(ms: Long) {
        val current = prefs.getLong("avg_response_time", 0)
        val count = prefs.getInt("response_count", 0)
        val newAvg = if (count == 0) ms else ((current * count + ms) / (count + 1))
        prefs.edit {
            putLong("avg_response_time", newAvg)
            putInt("response_count", count + 1)
            if (ms > 30000) putInt("slow_responses", prefs.getInt("slow_responses", 0) + 1)
        }
    }
    
    fun recordError() {
        prefs.edit { putInt("error_count", measureErrorCount() + 1) }
    }
    
    fun recordCrash() {
        prefs.edit { putInt("crash_count", measureCrashCount() + 1) }
    }
    
    fun recordResponseTime(ms: Long) {
        val current = prefs.getLong("avg_response_time", 0)
        val count = prefs.getInt("response_count", 0)
        val newAvg = if (count == 0) ms else ((current * count + ms) / (count + 1))
        prefs.edit {
            putLong("avg_response_time", newAvg)
            putInt("response_count", count + 1)
            if (ms > 30000) putInt("slow_responses", prefs.getInt("slow_responses", 0) + 1)
        }
    }
    
    fun recordNetworkError() {
        prefs.edit { putInt("network_errors", measureNetworkErrors() + 1) }
    }
    
    private fun saveSnapshot(snapshot: HealthSnapshot) {
        val json = kotlinx.serialization.json.Json.encodeToString(snapshot)
        val history = prefs.getString("snapshot_history", "[]") ?: "[]"
        val list = kotlinx.serialization.json.Json.decodeFromString<List<HealthSnapshot>>(history)
        val updated = (list + snapshot).takeLast(maxSnapshots)
        prefs.edit { putString("snapshot_history", kotlinx.serialization.json.Json.encodeToString(updated)) }
    }
    
    private fun saveReports() {
        val json = kotlinx.serialization.json.Json.encodeToString(_reports.value)
        prefs.edit { putString("reports", json) }
    }
    
    private fun loadReports() {
        val json = prefs.getString("reports", "[]") ?: "[]"
        try {
            _reports.value = kotlinx.serialization.json.Json.decodeFromString<List<HealthReport>>(json)
        } catch (e: Exception) {
            _reports.value = emptyList()
        }
    }
    
    fun clearHistory() {
        prefs.edit { clear() }
        _reports.value = emptyList()
        _currentSnapshot.value = HealthSnapshot()
    }
}
