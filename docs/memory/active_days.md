# Активные дни (последние 7, день без работы не считается)

## 2025-12-22
- Задача: автономное восстановление Aether (самовосстановление после падения/перезапуска/перезагрузки).
- Шаг 0: отчёт о текущем состоянии — настройки в DataStore (`active_provider_id`, `active_model`, `permission_mode`), Telegram в `EncryptedSharedPreferences` (`api_keys`), `TelegramBootReceiver` + `restoreIfEnabled()` уже есть но не работали.
- Пункт 1: `restoreIfEnabled()` переделан на асинхронное ожидание `runtimePolicy` + лог.
- Шаг 1: `AppRecoveryStore.kt` — атомарная запись `app-recovery-state.json`. `session_started_at` + `last_alive` вместо `shutdown_clean`. Наблюдатели за настройками и Telegram.
- Коммиты: a539074, e90861f, f6c37dc, 079777e8.
- Пункт 2: создан `.github/workflows/autonomous-recovery-ci.yml` для CI сборки APK.
- git push в origin (upstream) отвергнут (403). git push в fork отвергнут GitHub (PAT без workflow scope).
- Bundle создан: `META/feature-autonomous-recovery.bundle`.

## 2025-12-22 (продолжение)
- Диагностика CI ошибки: `AppRecoveryStore.kt:62:1 Unclosed comment` — причина: `task-controls/*.json` внутри блочного комментария содержит `/*` (слэш после `task-controls` + звёздочка), открывающий вложенный комментарий без закрытия. Счёт: 10 `/*` против 9 `*/`.
- Исправления (коммит 80a06f3d, затем 08a8ff76):
  1. AppRecoveryStore.kt: строка 17 `task-controls/*.json` → `task-controls с расширением .json`; добавлен `: Unit` к `save`; `moveTo` заменён на `delete()` + `renameTo()`.
  2. UpdateManager.kt: строка 103 `return@run` → `return@run false`; строка 330 `?.toBooleanOrNull() == true` → `== "true"`.
  3. UpdateDialog.kt: 10 правок — сигнатуры `onDismiss: (String?) -> Unit` в UpdateHeader/UpdateActions, вызовы `onDismiss(null)`, `currentRelease?.tag` → `release?.tag`.
- CI run 51061400212 (commit 08a8ff76): **success**, APK артефакт ~90.8 МБ, SHA-256 `bb55df57...`, ссылка: https://github.com/drive-art/Aether-WishBridge/actions/runs/51061400212
- paths-ignore для docs/** и AGENTS.md добавлен в workflow.
- Следующий шаг: Шаг 3 — транзакция смены модели с откатом при старте и защитой от петли смерти.

## 2026-12-22 (дополнение)
- Сверка библиотек CI artifact vs fixed: DT_NEEDED/SONAME всех 14 arm64 `.so` совпадают, Java_* экспорты совпадают, .so.0 нет -> пересадка не нужна.
- CI run 51108384047 (feature/autonomous-recovery, форк): **success**.
- versionCode = 46, debug-суффикс .debug удалён, package = com.aether.app.
- Озвучка ответов сломана во всех чатах (регрессия 3.3; проверить на 0.1 после установки).

- Голосовой набор Google сломан в 3.3, работал в 3.0; вместе с озвучкой похоже на одну причину.
- Откатный APK (versionCode 47) не собран: патч versionCode невозможен без aapt2/Gradle.
