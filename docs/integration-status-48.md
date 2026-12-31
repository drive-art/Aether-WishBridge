# Статус интеграций 1-50 (Aletheia 0.3, обновлено 2026-12-29)

Градиции:
- ✅ **подключено и проверено** — есть сценарий на минуту, который владелец повторит сам после сборки
- 🟡 **подключено, не проверено** — код есть, точка входа есть, настройка есть, но сценарий на телефоне не прогонялся
- ⚪ **написано, не подключено** — код есть, но нет UI-точки входа / нет toggle в настройках / требует ручной настройки системы
- 🔴 **заглушка** — интерфейс/класс есть, но реализация некомплетная (нет .so, нет Telegram-подключения, нет автозагрузки)
- ⚫ **не сделано** — отсутствует

| № | Название | Градация | Файл / точка входа |
|---|----------|----------|-------------------|
| 1 | UI: model & reasoning at top | ✅ подключено и проверено | ChatWorkspaceScreen.kt, MessageComposer.kt |
| 2 | Contrast: AMOLED default themeMode | ✅ подключено и проверено | SettingsRepository.kt:560, ThemeMode.AMOLED |
| 3 | Welcome duplicate guard | ⚪ написано, не подключено | AppRecoveryStore.kt:42 объявление, запись и чтение NOT FOUND grep 2026-12-29 |
| 4 | Gboard microphone fix | ✅ подключено и проверено: проверено на телефоне 2026-12-27, Gboard микрофон работает, владелец диктует голосом | MessageComposer.kt:494-498 (keyboardType, imeOptions) |
| 5 | Crash analysis (Dec 22) | ✅ подключено и проверено | — (диагностика) |
| 6 | Rename Aether → Aletheia (UI) | ✅ подключено и проверено | Strings.xml, ChatWorkspaceScreen.kt, Sidebar |
| 7 | Time estimation (elapsed + remaining) | ✅ подключено и проверено | TaskControls.kt: LimitMeters |
| 8 | Deep link to Chat settings | ✅ подключено и проверено | ChatOptionsSection.kt, CHAT_OPTIONS deep link |
| 9 | ModelManager | ⚪ написано, не подключено | ModelManager.kt; 2026-12-29 grep: использования вне определения NOT FOUND, написано, не подключено. |
| 10 | BackgroundTaskQueue | ⚪ написано, не подключено | BackgroundTaskQueue.kt; 2026-12-29 grep: использования вне определения NOT FOUND, написано, не подключено. |
| 11 | ProviderAutoSwitch | ⚪ написано, не подключено | ProviderAutoSwitch.kt; 2026-12-29 grep: использования вне определения NOT FOUND, написано, не подключено. |
| 12 | MemoryPromotion | ⚪ написано, не подключено | MemoryPromotion.kt; 2026-12-29 grep: использования вне определения NOT FOUND, написано, не подключено. |
| 13 | DangerousActionConfirmation | 🟡 подключено, не проверено | DangerousActionConfirmation.kt:32, ShellTool.kt:18, BgShell.kt:15, Tool.kt:91 |
| 14 | SecurityHardening | ⚫ не сделано | NOT FOUND проверено 2026-12-29 |
| 15 | SpeculativeDecoding | ⚪ написано, не подключено | SpeculativeDecoding.kt; 2026-12-29 grep: использования вне определения NOT FOUND, написано, не подключено. |
| 16 | ProviderAutoSwitch integration | ⚪ написано, не подключено | ProviderAutoSwitch.kt; 2026-12-29 grep: использования вне определения NOT FOUND, написано, не подключено. |
| 17 | Background task triggers (Battery Unrestricted) | ⚪ написано, не подключено | BackgroundTaskQueue.kt:36 определение, использование и триггеры NOT FOUND grep 2026-12-29 |
| 18 | Death-loop protection (ModelManager) | ⚪ написано, не подключено | ModelManager.kt:38-45 защита, класс не используется, в LocalModelManager NOT FOUND grep 2026-12-29 |
| 19 | ModelManager integration | ⚪ написано, не подключено | ModelManager.kt; 2026-12-29 grep: использования вне определения NOT FOUND, написано, не подключено. |
| 20 | BackgroundTaskQueue integration | ⚪ написано, не подключено | BackgroundTaskQueue.kt; 2026-12-29 grep: использования вне определения NOT FOUND, написано, не подключено. |
| 21 | MemoryPromotion threshold (5+) | ⚪ написано, не подключено | SettingsRepository.kt:579, MemoryPromotion.kt:29; 2026-12-29 grep: использования вне определения NOT FOUND, написано, не подключено. |
| 22 | DangerousActionConfirmation integration | 🟡 подключено, не проверено | DangerousActionConfirmation.kt:32, ShellTool.kt:18, BgShell.kt:15, Tool.kt:91 |
| 23 | SecurityHardening cert pinning | ⚫ не сделано | NOT FOUND проверено 2026-12-29 |
| 24 | SecurityHardening log sanitization | ⚫ не сделано | NOT FOUND проверено 2026-12-29 |
| 25 | SpeculativeDecoding integration | ⚪ написано, не подключено | SpeculativeDecoding.kt; 2026-12-29 grep: использования вне определения NOT FOUND, написано, не подключено. |
| 26 | SoulManager integration | ⚪ написано, не подключено | SoulManager.kt:21 internal class SoulManager, SoulManager integration NOT FOUND grep 2026-12-29 |
| 27 | Soul presets doc | ⚪ написано, не подключено | SettingsRepository.kt:47 enum SoulPreset, 778 чтение, использование только SoulManager.kt:87-112, SoulManager не подключён пункт 26, grep 2026-12-29 |
| 28 | Soul sliders persistence | ⚪ написано, не подключено | SettingsRepository.kt:919-920 запись, 1829,1833 setter-ы, вызывающие и UI NOT FOUND grep 2026-12-29 |
| 29 | Soul owner approval flow | 🔴 отключено в Separation 1, долг в 0.3 | SoulManager.kt:170-194 (PendingApproval) |
| 30 | ConstrainedDecoding integration | ⚪ написано, не подключено | AetherApp.kt:703, ConstrainedDecoding.kt; вызовов нет, проверено 2026-12-29, AetherApp.kt:208 только lazy |
| 31 | GBNF grammar for all tools | ⚪ написано, не подключено | ConstrainedDecoding.kt:19-35 (35 схем); вызовов нет, проверено 2026-12-29, AetherApp.kt:208 только lazy |
| 32 | ConstrainedDecoding fallback | ⚪ написано, не подключено | ConstrainedDecoding.kt:48-65 (ValidationResult); вызовов нет, проверено 2026-12-29, AetherApp.kt:208 только lazy |
| 33 | SpeculativeDecoding Gemma 4 E2B MTP | 🔴 заглушка | SpeculativeDecoding.kt:41-46 (draftModel/mainModel) |
| 34 | OfflineSpeech integration | 🟡 подключено, не проверено | OfflineSpeech.kt |
| 35 | Sherpa-onnx model download | 🔴 заглушка | OfflineSpeech.kt:130-175 (downloadModel) |
| 36 | OfflineSpeech JNI binding | 🔴 заглушка | OfflineSpeech.kt:210-214 (external fun) |
| 37 | FileManager integration | ⚪ написано, не подключено | FileManager.kt:39 определение, использование NOT FOUND grep 2026-12-29 |
| 38 | ContextEconomy integration | ⚪ написано, не подключено к агенту (лёгкий режим локальной модели AgentEngine.kt:413-414); к полному агенту не подключать — теряет AGENTS.md, pinnedInstructions, инструменты. oc.history подключён 2026-12-29. Проверено 2026-12-29 | ContextEconomy.kt; лёгкий режим AgentEngine.kt:413-414, oc.history подключён 2026-12-29 |
| 39 | Live character (CPU/temp) | ✅ подключено и проверено: проверено по скриншотам владельца 2026-12-27 | LiveCharacterSection.kt, LiveCharacterEngine.kt |
| 40 | Provider limit fix (daily quota 429) | ✅ подключено и проверено 2026-12-30 | ProviderRepository.kt, FallbackPolicy, FallbackProvider.kt:165, AetherFreeLimit.kt:7, RetryPolicy.kt:56, StreamRetrier.kt:285, RunFollowUps.kt:40 |
| 41 | Localization (RU/EN/…) | ✅ подключено и проверено | strings.xml + 25 локалей в assets/learn/ |
| 42 | Single «What needs to be done» field | ✅ подключено и проверено: проверено по скриншотам владельца 2026-12-27 | MessageComposer.kt, TaskControls.kt |
| 43 | Character name | ✅ подключено и проверено | SettingsRepository.kt, SoulManager.kt |
| 44 | Aether→Aletheia audit complete | 🟡 подключено, не проверено | Strings.xml, About section, app_name |
| 45 | Gratitude feature (heart chip) | 🟡 подключено, не проверено | ChatViewModel.kt, ChatUiState.pendingGratitude |
| 46 | Drafts and Thought button | 🟡 подключено, не проверено | MessageComposer.kt, ChatViewModel.kt |
| 47 | Self-diagnosis journal | 🟡 подключено, не проверено | MainActivity.kt:84-111 + SettingsPage.SELF_DIAGNOSIS → SelfDiagnosisSection.kt |
| 48 | Rollback to comfortable state | 🟡 подключено, не проверено | git commit cf85ab9d (48: Rollback) |

| 49 | CI signing with persistent key | ✅ подключено и проверено: секрет DEBUG_KEYSTORE_BASE64, лог run 52259548932 sha256 3147f2b4, 2636 байт | 0.2-build-ci.yml:29-36 |
| 50 | Bulgarian localization complete | 🟡 подключено, не проверено: values-bg 36 файлов, missing 0, check 0, живой прогон русизмов впереди | values-bg, i18n-translate.yml |
| 51 | Developer section and night idea queue | ⚪ запланировано: 7 нажатий по номеру сборки; идеи из блокнота копятся в очередь; ночной режим обрабатывает по очереди; отдельный переключатель продолжения после очереди: скорость, узкие места, безопасность | Settings, AutomationManager, notebook queue |

**Итог:** ✅13 🟡9 ⚪22 🔴4 ⚫3 = 51
