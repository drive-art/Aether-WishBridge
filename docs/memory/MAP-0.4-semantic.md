# MAP-0.4 смысловой слой
Дата: 2026-12-28. Поверх MAP-0.4 (359 файлов). Только 17 работ 0.4.
Метод: карта показывает где лежит, точный код открывать по паку поиском.

## 1. ПАМЯТЬ (12, 21, 38, 37)
Ядро: data/MemoryPromotion.kt [4927], data/MemoryRepository.kt [32969],
data/MemoryPolicy.kt [5182], data/MemoryGraph.kt [5569],
data/MemoryOrganization.kt [5419], data/MemoryBackup.kt [8719]
Контекст: agent/ContextEconomy.kt [8356] (38, не подключён),
agent/ContextHygiene.kt, agent/ContextOverflow.kt, agent/ChatContextPolicy.kt,
agent/HistoryCompactor.kt, agent/AutoCompaction.kt
Заметки агента: agent/MemoryNotes.kt, agent/MemoryTopics.kt, agent/SideQuestions.kt
Файлы: data/FileManager.kt [10010] (37, не подключён)
UI: ui/settings/MemorySection.kt [57145], MemoryMap.kt [30984], MemoryOrganize.kt
Docs: docs/memory/ pins, topics, lessons, active_days, plan-0.4.md [2529]
Вывод: память написана широко, боль не в отсутствии, а в подключении
ContextEconomy/FileManager и проверке порога продвижения 5+.

## 2. НОЧНАЯ АВТОНОМИЯ (11,16,10,20,17,18,47,48)
Очередь: automation/BackgroundTaskQueue.kt [11313] (10,20),
automation/AutomationManager.kt [23617], AutomationWorker.kt,
AutomationRepository.kt, AutomationRecovery.kt [599], AutomationActionReceiver.kt
Провайдеры: llm/ProviderAutoSwitch.kt [8921] (11,16),
llm/FallbackProvider.kt [11940], llm/FallbackPolicy.kt [2100],
agent/RetryPolicy.kt, agent/StreamRetrier.kt, llm/RotatingKeyProvider.kt
Запуск/восстановление: agent/RunManager.kt [114187], agent/TaskControl.kt
(RecoveryLedger), data/AppRecoveryStore.kt, agent/KeepaliveTracker.kt,
agent/QuestionAutoContinue.kt, agent/NotificationActionReceiver.kt
Триггеры: BackgroundTrigger внутри data/SettingsRepository.kt [100564] (17),
ui/settings/BackgroundSettingsSection.kt [4037]
Диагностика/откат: ui/settings/DiagnosticReport.kt [2748] (47),
data/SettingsBackup.kt [22936], ui/settings/BackupRestoreSheet.kt (48)
Вывод: все кирпичи есть. Ночь = связать очередь+триггер батареи+
autoswitch+recovery в один сценарий и проверить живым ночным прогоном.

## 3. ПОРЯДОК НАСТРОЕК (3,9,19,46)
Монстры: ui/settings/SettingsScreen.kt [167021] самый большой UI,
data/SettingsRepository.kt [100564], ui/settings/AgentSettingsCatalog.kt [49249],
ui/settings/SettingsSearchCatalog.kt [31642], SettingsNavigation.kt,
SettingsHome.kt, CustomSections.kt [43112]
Секций *Section.kt: 35 штук. Это и есть источник дублей в глазах владельца.
Модели: local/ModelManager.kt [9078] (9,19) против llm/ModelCatalog.kt,
data/ProviderRepository.kt, ui/settings/ProvidersScreen.kt, ProviderSheet.kt [42933],
SubagentModelSection.kt, LocalModelsSection.kt [45310]
Дубль приветствия (3): отдельного файла greeting/welcome в карте НЕТ.
Искать внутри AssistantSetupSection.kt / SettingsScreen / чата по паку.
Черновики/Мысль (46): отдельного файла draft/thought в карте НЕТ,
есть ThinkingSpecs/ThinkingLevel. Искать по паку.
Вывод: дубли не в данных, а в навигации: одна настройка видна из
нескольких секций. Лечение: один дом для каждой настройки + поиск,
а не переписывание SettingsRepository.

## 4. ЛОКАЛЬНАЯ МОДЕЛЬ ДЛЯ АЛИ (без номера)
local/ 22 файла: LocalModelManager.kt [49045], LocalModelProvider.kt [3765],
LocalModelCatalog.kt [6733], LocalChatCodec.kt, LocalNative.kt,
LocalModelStore.kt, ModelManager.kt [9078]
UI: LocalModelsSection.kt [45310] + ещё 6 local-экранов в ui/settings
Известно из памяти: localModelAgentContext по умолчанию false,
LocalModelsSection.kt:206, localChat из LocalModelCatalog.isLocal(config.id)
Вывод: модель для чата есть, для агента выключена флагом и тащит
тяжёлый контекст. Работа 0.4: лёгкий агентный контекст для локальной
модели, а не новая модель.

## 5. КОНТРОЛЬ БЕЗОПАСНОСТИ (13,22,14,24)
agent/AgentEngine.kt [188655] PermissionMode, ApprovalRequest,
agent/GrantPersistence.kt, agent/RememberedGrants.kt,
ui/settings/RememberedPermissionsSection.kt
Отдельных файлов Dangerous/SecurityHardening/Sanitization в карте НЕТ:
они внутри AgentEngine/RunManager. Проверять поиском по паку.

## ПЕРЕСЕЧЕНИЯ (где боли касаются друг друга)
- SettingsRepository [100564] держит и триггеры ночи, и настройки, и провайдеров.
- RunManager [114187] + AgentEngine [188655] = сердце ночи и безопасности.
- ModelManager (local) vs ProviderAutoSwitch (llm): два переключателя моделей,
  один для локальной, другой для облака. Ночью должны знать друг о друге.
- ContextEconomy (память) = ключ к локальной модели: лёгкий контекст нужен обеим.

## ПОРЯДОК РАБОТ 0.4
1. ContextEconomy подключить (38) - открывает и память, и локальную модель.
2. Ночной сценарий целиком: 17+10/20+11/16+18, проверка живым прогоном.
3. Контроль безопасности 13/22/14/24 до ночного прогона, не после.
4. Локальная модель для Али на лёгком контексте.
5. Настройки: один дом каждой, дубль приветствия, ModelManager.
6. Диагностика 47 и откат 48 как страховка всего выше.
