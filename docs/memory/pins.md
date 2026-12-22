# Закреплённые факты (не удаляются)

## Задача
Автономное восстановление Aether после падения/перезапуска приложения и перезагрузки телефона. Шаги 0–1 выполнены, Шаг 3 (транзакция смены модели) ожидает проверки на устройстве.

## Код
- `aether-source/app/src/main/java/com/aether/app/data/AppRecoveryStore.kt` — атомарное хранилище `app-recovery-state.json` (tmp + rename).
- `aether-source/app/src/main/java/com/aether/app/telegram/TelegramManager.kt` — `restoreIfEnabled()` дожидается готовности `runtimePolicy` асинхронно (таймаут 10 с) с логом `called, enabled=?, canRun=?, decision=?`.
- `aether-source/app/src/main/java/com/aether/app/AetherApp.kt` — `container.recovery`, `saveRecoveryState()`, инкремент `start_count` при старте, цикл обновления `last_alive` каждые 30 с, наблюдатели за `settings.settings` и `telegram.setup.state`.
- `aether-source/.github/workflows/autonomous-recovery-ci.yml` — CI на пуш в `feature/autonomous-recovery`, собирает `:app:assembleDebug`, загружает APK как artifact.

## Факты
- Рабочее приложение на телефоне: Aether 3.3 fixed. Исходники в репозитории: версия 3.2.
- Ветка `feature/autonomous-recovery` в форке `drive-art/Aether-WishBridge`. Upstream `aether-aiagent/aether` — нет прав на push (403).
- `TelegramConnection.enabled` в `EncryptedSharedPreferences` (`api_keys`) — единственный источник правды для Telegram. Нет дублирующего флага `telegram_bot_enabled`.
- Нативный SIGSEGV в потоке `DefaultDispatch` убивает процесс целиком (подтверждено logcat, 4 случая). try/catch не ловит.
- `canRun = ready && (visible || runInBackground)`. `runInBackground = true` по умолчанию → после перезагрузки телефона `canRun = true` без экрана.
- `onTrimMemory(UI_HIDDEN)` — НЕ признак чистого завершения (сворачивание ≠ закрытие). Удалено.
- PAT без `workflow` scope не может создавать/обновлять `.github/workflows/*.yml` (push отвергнут GitHub).
- `kotlinc` по отдельным файлам даёт ложные unresolved references — не считать pre-existing без полной Gradle-сборки в CI.

## Запреты (не отменяются без отдельного разрешения владельца)

- APK из CI поверх рабочего 3.3 на телефоне не устанавливать, пока не проверены подпись APK и совместимость локального движка (разные версии APK 3.3 vs исходники 3.2).
