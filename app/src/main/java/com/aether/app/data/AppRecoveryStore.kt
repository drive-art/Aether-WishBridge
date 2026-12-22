package com.aether.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.AtomicMoveNotSupportedException

/**
 * Состояние восстановления Aether после падения/перезапуска.
 *
 * Пишется на диск сразу при каждом изменении (атомарно: временный файл +
 * переименование), чтобы падение во время записи не оставило битый JSON.
 * Один источник правды для Telegram — TelegramConnection.enabled; здесь
 * только его копия (нет дублирующего флага telegram_bot_enabled).
 * Состояние текущей задачи живёт в TaskControlStore (файлы task-controls с расширением .json),
 * где статус "running" при потере процесса автоматически становится "interrupted".
 *
 * Определение падения: при старте процесса пишется session_started_at + last_alive.
 * Каждые 30 секунд last_alive обновляется. Если при следующем старте
 * session_started_at старой сессии > 0, а last_alive <= session_started_at,
 * значит процесс умер между стартом и первым обновлением last_alive — это падение.
 */
@Serializable
data class AppRecoveryState(
    /** Время начала текущей сессии процесса (epoch ms). */
    val session_started_at: Long = 0,
    /** Последнее обновление "я живой" (epoch ms), обновляется каждые 30 с. */
    val last_alive: Long = 0,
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
    suspend fun save(state: AppRecoveryState): Unit = withContext(Dispatchers.IO) {
        tmpFile.writeText(json.encodeToString(AppRecoveryState.serializer(), state))
        try {
            Files.move(
                tmpFile.toPath(), file.toPath(),
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (e: AtomicMoveNotSupportedException) {
            // Файловая система не поддерживает атомарный перемещение: Falls back to обычный move.
            file.delete()
            tmpFile.renameTo(file)
        }
    }

    /** Чтение. null, если файла нет или он битый. */
    fun load(): AppRecoveryState? =
        runCatching {
            if (!file.exists()) return@runCatching null
            json.decodeFromString<AppRecoveryState>(file.readText())
        }.getOrNull()
}
