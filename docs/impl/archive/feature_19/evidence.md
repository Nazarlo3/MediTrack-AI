# Матеріали для уточнення ЛР4–5

Це огляд наявних доказів, не новий запуск. Оригінальні дати збережені в журналах. Локальні `.artifacts` і звіти не публікуються в Git; Назви оригінальних локальних журналів наведено для звірки у робочій копії.

| Що підтверджується | Збережений доказ | Межі |
|---|---|---|
| Живий аналіз, уточнення, дві історичні відповіді, повторне читання диска й деталі за ID | [feature_14](../feature_14/changelog.md), успішний повтор live-тесту (`.artifacts/lab5-phone-results/_liveAnalysisClarificationAndPersistentHistory.txt`), [код](../../../../app/src/androidTest/java/com/example/meditrackai/Lab5PhoneScenarioTest.kt), `liveAnalysisClarificationAndPersistentHistory` | Фізичний Android 15 → локальний FastAPI → справжній Groq. Новий LocalDataStore читає два записи; це не завершення процесу. OK (1 test), 9,299 с після виправлення неоднозначного селектора; попередня спроба збережена. |
| Мережева помилка не створює готового запису; retry отримує живий результат | початковий прогін ЛР5 (`.artifacts/lab5-phone-results/all.txt`), `controlledNetworkErrorAndRealRetry` | Цей метод пройшов у прогоні, де інший live-тест спочатку впав на селекторі. IOException ін’єктована на API-межі, Wi-Fi не вимикали. |
| HTTP 503 і пошкоджений JSON не збільшують історію; після іншого справжнього запиту з’являється другий запис | [мобільний протокол ЛР2](../../../../backend/evaluation/lab2/results/mobile.json), [сирий instrumentation](../../../../backend/evaluation/lab2/results/mobile-instrumentation.txt), `lab2SixRequiredScenariosOnCurrentVersion` | Поточний робочий debug: 1 test OK, 9,705 с. 503/JSON керовані на API-межі. Не відновлення історичного запуску ЛР4. |
| Backend перетворює provider HTTP/timeout/неправильний JSON у 503 | [фактичні API-перевірки](../../../../backend/evaluation/lab2/results/20261020T154040300569Z.json), controlled_api_cases | FastAPI TestClient, зовнішній AI-транспорт mock; не реальна аварія Groq. |
| Порожнє сховище й повідомлення порожньої історії після очищення | [код screenshot-тесту](../../../../app/src/androidTest/java/com/example/meditrackai/HistoryReportScreenshotsTest.kt), `captureDeletionAndEmptyHistory`; сирий прогін (`.artifacts/lab4-before-instrumentation.txt`), [журнал ЛР4](../feature_7/changelog.md) | Перевірка на телефоні з ізольованими підготовленими даними. Не окрема перевірка першого запуску після чистого встановлення. |
| Збереження існуючої історії після завершення процесу | контроль повторного запуску (`.artifacts/history-restart-verified.json`), [журнал](../feature_7/changelog.md) | Окрема давніша перевірка п’яти наявних записів. Не той самий прогін, що live-тест ЛР5. |

Три різні сценарії ЛР5 пройшли, але спільного фінального `OK (3 tests)` не було: error/retry і cancel — у першому прогоні, live — окремим повтором. 96 початкових prefs незмінні (`.artifacts/lab5-phone-results/preservation.json`). Нових AI-запитів, встановлення APK, перевірки Render чи клінічної оцінки для цього оновлення звітів немає.

## Схема ЛР5

Джерело — [архітектурний документ](../../../architecture/architecture.md), звірено з:

- [SymptomDependencies](../../../../app/src/main/java/com/example/meditrackai/di/SymptomDependencies.kt): ручна DI, справжній repository/API/джерело історії.
- [DefaultSymptomRepository](../../../../app/src/main/java/com/example/meditrackai/data/symptoms/DefaultSymptomRepository.kt) та [SymptomHistorySource](../../../../app/src/main/java/com/example/meditrackai/data/symptoms/SymptomHistorySource.kt): відокремлені HTTP та local-гілки.
- [backend/dependencies.py](../../../../backend/dependencies.py): FastAPI Depends, AnalysisService, AIProvider та GroqProvider/FakeProvider. Fake — явний тестовий/demo-вибір, не fallback і не виклик Groq.

Схема описує межі сценарію ЛР5. Пізніші поля тривалості/інтенсивності ЛР6 не видаються за архітектурну зміну ЛР5.
