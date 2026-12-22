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
