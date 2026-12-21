package com.aether.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Состояние восстановления Aether после падения/перезапуска.
 *
 * Пишется на диск сразу при каждом изменении (атомарно: временный файл +
 * переименование), чтобы падение во время записи не оставило битый JSON.
 * Один источник правды для Telegram — TelegramConnection.enabled; здесь
 * только его копия (нет дублирующего флага telegram_bot_enabled).
 * Состояние текущей задачи живёт в TaskControlStore (файлы task-controls/*.json),
 * где статус "running" при потере процесса автоматически становится "interrupted".
 */
@Serializable
data class AppRecoveryState(
    /** true, если прошлый запуск завершился нормально (записывается при уходе в фон). */
    val shutdown_clean: Boolean = false,
    val active_provider_id: String? = null,
    val active_model: String? = null,
    val permission_mode: String? = null,
    /** Копия TelegramConnection.enabled — не дублирующий флаг. */
    val telegram_enabled: Boolean = false,
    /** Счётчик запусков процесса — защита от дублей "я вернулся". */
    val start_count: Long = 0,
    /** Сколько раз уже отправляли "я вернулся" для этого start_count. */
    val welcome_sent_count: Long = 0,
)

/** Атомарное хранилище [AppRecoveryState] в filesDir/app-recovery-state.json. */
class AppRecoveryStore(private val context: Context) {

    private val file = File(context.filesDir, "app-recovery-state.json")
    private val tmpFile = File(context.filesDir, "app-recovery-state.json.tmp")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** Атомарная запись: пишем во временный файл, потом переименовываем. */
    suspend fun save(state: AppRecoveryState) = withContext(Dispatchers.IO) {
        tmpFile.writeText(json.encodeToString(AppRecoveryState.serializer(), state))
        tmpFile.moveTo(file, overwrite = true)
    }

    /** Чтение. null, если файла нет или он битый. */
    fun load(): AppRecoveryState? =
        runCatching {
            if (!file.exists()) return@runCatching null
            json.decodeFromString<AppRecoveryState>(file.readText())
        }.getOrNull()
}
