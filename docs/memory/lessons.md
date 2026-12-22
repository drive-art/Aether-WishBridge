# Ошибки и как исправили (не удаляются)

## Уже исправлено
1. `restoreIfEnabled()` проверял `canRun()` синхронно и выходил молча, если `runtimePolicy` ещё не готов (холодный старт, BOOT_COMPLETED).
   - Исправлено: дожидается `c.runtimePolicy.state.first { it.canRun }` с таймаутом 10 с, пишет лог `called, enabled=?, canRun=?, decision=?`.
2. `onTrimMemory(UI_HIDDEN)` использовалось как признак чистого завершения (`shutdown_clean = true`).
   - Исправлено: убрано. Сворачивание ≠ закрытие. Введено `session_started_at` + `last_alive` (обновляется каждые 30 с). Падение определяется по оборвавшейся сессии.
3. `withTimeoutOrNull { c.runtimePolicy.state.first { it.canRun } }` возвращал `Any?`, использовался вBoolean-контексте.
   - Исправлено: `val readyState = withTimeoutOrNull(...) { ... }; val canRun = readyState?.canRun ?: false`.

## Есть в репозитории, не проверены
- Ошибки `ShizukuManager.kt` (unresolved references `uid`, `spawnDetached`, `isProcessAlive`, `killTrackedProcess`, `killProcess`) — не подтверждены полной Gradle-сборкой в CI. Ручной `kotlinc` даёт ложные unresolved references.
- Полная Gradle-сборка не прошла на устройстве: `aidl` из Google SDK — x86_64 бинарник, устройство arm64. CI в GitHub Actions соберёт после пуша в форк.

## Не проверено
- Защита от дублей "я 돌아왔다" (`start_count` vs `welcome_sent_count`) — не проверена на практике (нет APK).
- Транзакция смены модели с откатом при старте (Шаг 3) — не начата.
