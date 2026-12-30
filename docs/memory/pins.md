# Закреплённые факты (не удаляются)

## Задача
Автономное восстановление Aether после падения/перезапуска приложения и перезагрузки телефона. Шаги 0–1 выполнены, Шаг 3 (транзакция смены модели) ожидает проверки на устройстве.

## Код
- `aether-source/app/src/main/java/com/aether/app/data/AppRecoveryStore.kt` — атомарное хранилище `app-recovery-state.json` (tmp + rename).
- `aether-source/app/src/main/java/com/aether/app/telegram/TelegramManager.kt` — `restoreIfEnabled()` дожидается готовности `runtimePolicy` асинхронно (таймаут 10 с) с логом `called, enabled=?, canRun=?, decision=?`.
- `aether-source/app/src/main/java/com/aether/app/AetherApp.kt` — `container.recovery`, `saveRecoveryState()`, инкремент `start_count` при старте, цикл обновления `last_alive` каждые 30 с, наблюдатели за `settings.settings` и `telegram.setup.state`.
- `aether-source/.github/workflows/autonomous-recovery-ci.yml` — CI на пуш в `feature/autonomous-recovery`, собирает `:app:assembleDebug`, загружает APK как artifact.

## Факты
- Рабочее приложение на телефоне: Aletheia (com.aether.app). Aletheia-0.1/0.2/0.3.apk и Aether-3.3-fixed.apk лежат у владельца в Download/Favorites Space, копия вне приложения подтверждена 2026-12-28. Текущая ветка feature/0.3-build. 0.2 устанавливалась на телефон, коммит c065b280.
- Ветка `feature/autonomous-recovery` в форке `drive-art/Aether-WishBridge`. Upstream `aether-aiagent/aether` — нет прав на push (403).
- `TelegramConnection.enabled` в `EncryptedSharedPreferences` (`api_keys`) — единственный источник правды для Telegram. Нет дублирующего флага `telegram_bot_enabled`.
- Нативный SIGSEGV в потоке `DefaultDispatch` убивает процесс целиком (подтверждено logcat, 4 случая). try/catch не ловит.
- `canRun = ready && (visible || runInBackground)`. `runInBackground = true` по умолчанию → после перезагрузки телефона `canRun = true` без экрана.
- `onTrimMemory(UI_HIDDEN)` — НЕ признак чистого завершения (сворачивание ≠ закрытие). Удалено.
- PAT без `workflow` scope не может создавать/обновлять `.github/workflows/*.yml` (push отвергнут GitHub).
- `kotlinc` по отдельным файлам даёт ложные unresolved references — не считать pre-existing без полной Gradle-сборки в CI.
- soul recording: nemotron-3.5-super-vl:free форму отчёта не держит: пересказ вместо дословно, выдуманный NOT FOUND, 2026-12-29 проверено владельцем по скриншоту. После смены модели отчёт снова дословный.

## Запреты (не отменяются без отдельного разрешения владельца)

- CI run 51061400212 (commit 08a8ff76) — **success**, APK артефакт ~90.8 МБ, SHA-256 `bb55df5757ae07b60195036cfe327d0e7ff4b30a1dbeb2a4953dd813bec3a9cf`, ссылка: https://github.com/drive-art/Aether-WishBridge/actions/runs/51061400212.
- APK из CI поверх рабочего 3.3 на телефоне не устанавливать, пока не проверены подпись APK и совместимость локального движка (разные версии APK 3.3 vs исходники 3.2).
- Долг: Gboard fullscreen/extract UI не чинится через Compose, PlatformImeOptions в BOM 2026.08.00 принимает только String, флаги EditorInfo недоступны. Зелёная точка 0677c249.
- soul recording: nemotron-3.5-super-vl:free форму отчёта не держит: пересказ вместо дословно, выдуманный NOT FOUND, 2026-12-29 проверено владельцем по скриншоту. После смены модели отчёт снова дословный.
- CI подпись РЕШЕНА 2026-12-27/28: секрет DEBUG_KEYSTORE_BASE64 заведён владельцем, workflow 0.2-build-ci.yml восстанавливает signing-keys/debug.keystore, лог run 52259548932 sha256 3147f2b4, 2636 байт. Артефакт 0.3 подписан настоящей подписью. ЛОВУШКА: install-repair.yml ждёт секрет AETHER_DEBUG_KEYSTORE_B64, такого нет, подписывает случайным ключом, починить имя. ci.yml шага ключа не имеет.
- docs/* игнорируется .gitignore строка 37: новые файлы в docs/ добавляются только через git add -f.

## Состояние на 2026-12-28
- Текущая ветка работы: feature/0.3-build в форке drive-art/Aether-WishBridge.
- Приложение на телефоне владельца называется Aletheia, APK Aletheia-0.1/0.2/0.3 лежат в Download/Favorites Space.
- Болгарская локализация завершена полностью: values-bg 36 файлов, missing 0, check 0 проблем.
- Перевод делался workflow i18n-translate.yml (file=all) через Groq, цепочка из 4 моделей при 429/404, коммит цепочки 6a548b5d.
- CI 52259548932 success, артефакт aether-debug-apk-0.3-build 95471534 байт, подпись настоящая, запрет на установку поверх снят при versionCode не ниже установленного.
- Аля работает на провайдере OpenRouter, модель solar-pro (beam-contributor), кэш около 82%.
- Память docs/memory/ до этого дня не обновлялась с этапа autonomous-recovery, topics.md пуст.

## Таблица интеграций, правило 2026-12-29
Единственная правда: docs/integration-status-48.md на телефоне.
Владелец заметки не ведёт. Сделали пункт: Аля в том же задании отмечает в таблице, дата и доказательство файл:строка.
Каждое задание архитектора начинается с cat этой таблицы.
Фраза "не видел таблицу" запрещена.

- Аля может молча сменить модель при исчерпании квоты, автоматическое резервирование включено. Признак: форма отчёта резко поплыла, бюджет или СТОП нарушены. Архитектор в этом случае пишет владельцу проверить текущую модель, а не ругает Алю как ту же модель. 2026-12-29

## soul recording pin
- nemotron-3.5-super-vl:free форму отчёта не держит: пересказ вместо дословно, выдуманный NOT FOUND, 2026-12-29 проверено владельцем по скриншоту. После смены модели отчёт снова дословный.

## 2026-12-30. OpenRouter free лимит 50 запросов в сутки на аккаунт,
общий на все free-модели. Ошибка free-models-per-day.
Резервная модель того же провайдера не спасает.
Порядок владельца: следующий провайдер, потом локальная модель,
потом стоп с карточкой и временем сброса. Повторы при дневном
лимите запрещены. Исследование docs/night-429-research-2026-12-30.md.

## 2026-12-30. План ночного диспетчера: 8 этапов. Этапы 1+2 — этот коммит (надёжность дневного квота и предпочтительная локальная модель). Дальше этап 3 — счётчик облачных запросов.
