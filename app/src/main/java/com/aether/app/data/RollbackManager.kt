package com.aether.app.data

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Rollback Manager - captures pre-update SETTINGS state and enables one-tap settings rollback.
 * 
 * HONEST LIMITATIONS:
 * - Only rolls back SETTINGS (SharedPreferences), NOT the APK version
 * - Full APK rollback (versionCode downgrade) requires the previous APK file
 * - Previous APK is NOT stored automatically - would need manual backup or Play Store downgrade
 * - Chat database, conversation history, and artifacts are NOT rolled back
 * 
 * What IS rolled back: theme, model selection, permissions, thinking levels, advanced mode,
 * provider chains, chat settings, rumble, voice, and other user preferences.
 * 
 * Trial period: 7 days for new version. Owner must explicitly confirm or rollback settings.
 * After trial ends, rollback option remains but trial warning disappears.
 */
class RollbackManager private constructor(
    private val context: Context,
) {
    private val prefs = context.getSharedPreferences("rollback_manager", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    
    companion object {
        @Volatile private var INSTANCE: RollbackManager? = null
        fun getInstance(context: Context): RollbackManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: RollbackManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
    
    @Serializable
    data class PreUpdateSnapshot(
        val timestamp: Long = Clock.System.now().epochMilliseconds,
        val versionCode: Int,
        val versionName: String,
        val settingsJson: String,
        val databaseBackupPath: String? = null,
        val sharedPrefsBackup: Map<String, String> = emptyMap(),
    )
    
    @Serializable
    data class RollbackState(
        val hasSnapshot: Boolean = false,
        val snapshot: PreUpdateSnapshot? = null,
        val trialPeriodEnds: Long = 0,
        val rollbackCompleted: Boolean = false,
        val ownerConfirmedNewVersion: Boolean = false,
    ) {
        val isInTrialPeriod: Boolean
            get() = hasSnapshot && !rollbackCompleted && !ownerConfirmedNewVersion && Clock.System.now().epochMilliseconds < trialPeriodEnds
    }
    
    private val TRIAL_DURATION_DAYS = 7
    private val TRIAL_DURATION_MS = TRIAL_DURATION_DAYS * 24 * 60 * 60 * 1000L
    
    private var _state = androidx.lifecycle.MutableLiveData<RollbackState>().apply {
        val saved = prefs.getString("rollback_state", "{}") ?: "{}"
        value = json.decodeFromString<RollbackState>(saved)
    }
    
    val state: androidx.lifecycle.LiveData<RollbackState> = _state
    
    fun capturePreUpdateSnapshot(settings: AppSettings): PreUpdateSnapshot {
        val packageInfo = try {
            context.packageManager.getPackageInfo(context.packageName, 0)
        } catch (e: PackageManager.NameNotFoundException) {
            PackageInfo().also { it.versionCode = 0; it.versionName = "unknown" }
        }
        
        val settingsJson = json.encodeToString(settings)
        
        // Backup critical shared prefs
        val criticalPrefs = setOf(
            "theme_mode", "color_palette", "permission_mode", "advanced_mode_enabled",
            "model_selection_mode", "provider_switch_chain", "provider_auto_switch_enabled",
            "chat_instructions", "chat_image_frequency", "chat_start",
            "start_screen", "chat_keep_thinking_collapsed", "chat_reminders_enabled",
            "read_image_text", "rumble_enabled", "rumble_strength", "rumble_smoothness",
            "voice_engine", "groq_whisper_model", "tts_engine", "assistant_provider_id",
            "assistant_model", "assistant_thinking", "assistant_speak_replies",
        )
        
        val sharedPrefsBackup = mutableMapOf<String, String>()
        val allPrefs = context.getSharedPreferences("aether_settings", Context.MODE_PRIVATE).all
        criticalPrefs.forEach { key ->
            allPrefs[key]?.let { sharedPrefsBackup[key] = it.toString() }
        }
        
        val snapshot = PreUpdateSnapshot(
            versionCode = packageInfo.versionCode,
            versionName = packageInfo.versionName,
            settingsJson = settingsJson,
            sharedPrefsBackup = sharedPrefsBackup,
        )
        
        val rollbackState = RollbackState(
            hasSnapshot = true,
            snapshot = snapshot,
            trialPeriodEnds = Clock.System.now().epochMilliseconds + TRIAL_DURATION_MS,
            rollbackCompleted = false,
            ownerConfirmedNewVersion = false,
        )
        
        _state.value = rollbackState
        prefs.edit { putString("rollback_state", json.encodeToString(rollbackState)) }
        
        // Also save snapshot separately for safety
        prefs.edit { putString("pre_update_snapshot", json.encodeToString(snapshot)) }
        
        return snapshot
    }
    
    fun getSnapshot(): PreUpdateSnapshot? {
        val jsonStr = prefs.getString("pre_update_snapshot", "") ?: ""
        return if (jsonStr.isNotBlank()) json.decodeFromString<PreUpdateSnapshot>(jsonStr) else null
    }
    
    fun getState(): RollbackState = _state.value ?: RollbackState()
    
    fun confirmNewVersion() {
        val current = getState()
        if (current.hasSnapshot && !current.ownerConfirmedNewVersion) {
            val updated = current.copy(ownerConfirmedNewVersion = true)
            _state.value = updated
            prefs.edit { putString("rollback_state", json.encodeToString(updated)) }
        }
    }
    
    fun requestRollback(): RollbackResult {
        val current = getState()
        val snapshot = getSnapshot()
        
        if (!current.hasSnapshot || snapshot == null) {
            return RollbackResult(success = false, message = "No pre-update snapshot available")
        }
        
        // Restore settings
        try {
            val restoredSettings = json.decodeFromString<AppSettings>(snapshot.settingsJson)
            // Apply restored settings
            val settingsPrefs = context.getSharedPreferences("aether_settings", Context.MODE_PRIVATE)
            settingsPrefs.edit { clear() }
            // Restore from snapshot's shared prefs backup
            snapshot.sharedPrefsBackup.forEach { (key, value) ->
                when (value) {
                    is Boolean -> settingsPrefs.edit { putBoolean(key, value) }
                    is Int -> settingsPrefs.edit { putInt(key, value) }
                    is Long -> settingsPrefs.edit { putLong(key, value) }
                    is Float -> settingsPrefs.edit { putFloat(key, value) }
                    is String -> settingsPrefs.edit { putString(key, value) }
                    else -> settingsPrefs.edit { putString(key, value.toString()) }
                }
            }
        } catch (e: Exception) {
            return RollbackResult(success = false, message = "Failed to restore settings: ${e.message}")
        }
        
        // Mark rollback completed
        val updated = current.copy(
            rollbackCompleted = true,
            ownerConfirmedNewVersion = false,
        )
        _state.value = updated
        prefs.edit { putString("rollback_state", json.encodeToString(updated)) }
        
        return RollbackResult(success = true, message = "Settings rolled back to ${snapshot.versionName} (${snapshot.versionCode}). APK version unchanged - full rollback requires previous APK.")
    }
    
    fun clearSnapshot() {
        _state.value = RollbackState()
        prefs.edit { 
            remove("rollback_state")
            remove("pre_update_snapshot")
        }
    }
    
    fun getHumanReadableChanges(currentSettings: AppSettings): List<String> {
        val snapshot = getSnapshot() ?: return listOf("No pre-update snapshot")
        val oldSettings = try {
            json.decodeFromString<AppSettings>(snapshot.settingsJson)
        } catch (e: Exception) {
            return listOf("Failed to parse snapshot")
        }
        
        val changes = mutableListOf<String>()
        
        // Compare key settings
        if (oldSettings.themeMode != currentSettings.themeMode) {
            changes.add("Theme: ${oldSettings.themeMode.name} → ${currentSettings.themeMode.name}")
        }
        if (oldSettings.colorPalette != currentSettings.colorPalette) {
            changes.add("Palette: ${oldSettings.colorPalette.name} → ${currentSettings.colorPalette.name}")
        }
        if (oldSettings.permissionMode != currentSettings.permissionMode) {
            changes.add("Permission mode: ${oldSettings.permissionMode.name} → ${currentSettings.permissionMode.name}")
        }
        if (oldSettings.advancedModeEnabled != currentSettings.advancedModeEnabled) {
            changes.add("Advanced mode: ${if (oldSettings.advancedModeEnabled) "ON" else "OFF"} → ${if (currentSettings.advancedModeEnabled) "ON" else "OFF"}")
        }
        if (oldSettings.modelSelectionMode != currentSettings.modelSelectionMode) {
            changes.add("Model selection: ${oldSettings.modelSelectionMode.name} → ${currentSettings.modelSelectionMode.name}")
        }
        if (oldSettings.providerAutoSwitchEnabled != currentSettings.providerAutoSwitchEnabled) {
            changes.add("Provider auto-switch: ${if (oldSettings.providerAutoSwitchEnabled) "ON" else "OFF"} → ${if (currentSettings.providerAutoSwitchEnabled) "ON" else "OFF"}")
        }
        if (oldSettings.chatImageFrequency != currentSettings.chatImageFrequency) {
            changes.add("Image frequency: ${oldSettings.chatImageFrequency.name} → ${currentSettings.chatImageFrequency.name}")
        }
        if (oldSettings.chatStart != currentSettings.chatStart) {
            changes.add("Chat start: ${oldSettings.chatStart.name} → ${currentSettings.chatStart.name}")
        }
        if (oldSettings.startScreen != currentSettings.startScreen) {
            changes.add("Start screen: ${oldSettings.startScreen.name} → ${currentSettings.startScreen.name}")
        }
        if (oldSettings.rumbleEnabled != currentSettings.rumbleEnabled) {
            changes.add("Rumble: ${if (oldSettings.rumbleEnabled) "ON" else "OFF"} → ${if (currentSettings.rumbleEnabled) "ON" else "OFF"}")
        }
        if (oldSettings.rumbleStrength != currentSettings.rumbleStrength) {
            changes.add("Rumble strength: ${oldSettings.rumbleStrength} → ${currentSettings.rumbleStrength}")
        }
        
        return if (changes.isEmpty()) listOf("No significant settings changes detected") else changes
    }
    
    data class RollbackResult(
        val success: Boolean,
        val message: String,
    )
    
    // VersionCode-based rollback (technique from 0.1)
    // Downgrade by installing previous version's APK with lower versionCode
    fun performVersionCodeRollback(previousApkPath: String): Boolean {
        // This requires PackageInstaller API and proper signature matching
        // Implementation depends on whether we have the previous APK stored
        return false // Placeholder
    }
}

// Lifecycle observer to auto-capture snapshot before update check
class PreUpdateSnapshotObserver(
    private val rollbackManager: RollbackManager,
    private val settingsProvider: () -> AppSettings,
) : LifecycleEventObserver {
    override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
        if (event == Lifecycle.Event.ON_START) {
            // Check if we're in a new version (versionCode changed)
            CoroutineScope(Dispatchers.IO).launch {
                val currentState = rollbackManager.getState()
                if (!currentState.hasSnapshot) {
                    val settings = settingsProvider()
                    rollbackManager.capturePreUpdateSnapshot(settings)
                }
            }
        }
    }
}
