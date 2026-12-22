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

- CI run 51061400212 (commit 08a8ff76) — **success**, APK артефакт ~90.8 МБ, SHA-256 `bb55df5757ae07b60195036cfe327d0e7ff4b30a1dbeb2a4953dd813bec3a9cf`, ссылка: https://github.com/drive-art/Aether-WishBridge/actions/runs/51061400212.
- APK из CI поверх рабочего 3.3 на телефоне не устанавливать, пока не проверены подпись APK и совместимость локального движка (разные версии APK 3.3 vs исходники 3.2).

## Факты задачи (2026-12-22)
- `aether-source/app/build.gradle.kts`: удалён `applicationIdSuffix = ".debug"` из debug-блока; package debug-сборки теперь `com.aether.app`; `versionCode = 46` (fixed = 45); versionName `0.1`; app_name Aletheia.
- CI run 51108384047 (branch `feature/autonomous-recovery`, форк `drive-art/Aether-WishBridge`): **success**.
- Сравнение CI artifact (`apk_artifact_new.zip` -> app-debug.apk) vs fixed `Aether-3.3-fixed.apk`: DT_NEEDED и SONAME всех 14 arm64-v8a `.so` совпадают; экспортируемые JNI-символы (`Java_*`) совпадают для всех 14; `.so.0` нет; хеши различаются у 11 библиотек - это не сломанные, пересадка не нужна, кандидат собирается с родными CI библиотеками.
- Пароль keystore не найден ни в файлах, ни в истории коммитов ветки `feature/autonomous-recovery`.
- Регрессия: озвучка ответов сломана во всех чатах, раньше работала. Записать как регрессию 3.3; проверить на 0.1 после установки кандидата.

- Голосовой набор Google сломан в 3.3, работал в 3.0; вместе с озвучкой похоже на одну причину.
- Откатный APK (versionCode 47, имя Aletheia-3.3-rollback.apk) НЕ собран: патч versionCode=47 в бинарном AndroidManifest.xml требует build toolchain (aapt2/Gradle), локально недоступен.

- Откатный APK Aether-3.3-rollback.apk собран: versionCode 47, versionName 3.3, package com.aether.app, cert SHA-256 07b227a8..., v2/v3 verified, размер 122896770 б, SHA-256 19c4f8b16327d1b5bdbad9514c202ab9a8d8e2f11cc5296c4188ea8df2926b06, .so.0 нет, .so выровнены 16КБ, библиотеки идентичны fixed.
