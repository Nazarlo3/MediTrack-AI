# ЛР3 — новий промпт тестування

Це нова операційна інструкція Codex, складена й виконувана у поточній сесії на прямий запит користувача доповнити ЛР3. Це не реконструкція старого чату й не повідомлення, яке нібито надсилалося Gemini. Облік виконання: 20.10.2026. Перевіряється поточний робочий код, не checkout старого релізу.

## Точний текст інструкції

```text
Перевір нову для ЛР3 функцію urgency та збереження базового запиту з одним description у MediTrack AI.

Прочитай docs/AGENTS.md, docs/guides/ai-instructions.md, backend/main.py, models.py, analysis_service.py, ai_service.py та релевантні наявні тести. Production-код, залежності, API, Gradle й конфігурацію не змінюй. Не викликай Groq чи Render, не запускай Android-збірки й перевірки на телефоні, не виконуй commit/push/deploy. Не показуй секрети.

Додай backend/tests/test_lab3_urgency_regression.py з двома HTTP-регресійними тестами через FastAPI TestClient. Зовнішній requests.post підміни mock, але використовуй справжній маршрут, AnalysisService та GroqProvider із синтетичним тестовим ключем. Після тесту віднови dependency overrides.

1. Для запиту лише з description перевір усі три валідні рівні urgency (звичайне, увага, терміново): HTTP 200, рівень проходить без зміни, є category/explanation/disclaimer, context_used і details_used — false. Це тест передавання контрактних значень, не оцінка медичної правильності моделі.
2. Невідомий або відсутній urgency у відповіді провайдера має дати контрольований HTTP 503 з detail без внутрішніх даних; не можна мовчки перетворювати його на звичайне.

Виконай з кореня тільки:
python -B -m unittest discover -s backend/tests -p test_lab3_urgency_regression.py -v

Збережи фактичні stdout/stderr, exit code та короткий підсумок у docs/impl/archive/feature_18/testing-result.txt. Не називай mock реальною AI-відповіддю чи телефонною перевіркою. Якщо тест не запустився або впав — наведи причину, не вигадуй успіху. Результат і межі перевірки запиши нижче та стисло включи у звіт ЛР3.
```

## Результат

- Додано два тестові методи (п’ять HTTP-підвипадків) у `backend/tests/test_lab3_urgency_regression.py`.
- Перший запуск у системному Python не імпортував TestClient через відсутність `httpx2`; [первісний лог](../impl/archive/feature_18/testing-initial-environment-error.txt) збережено. Код застосунку та залежності не змінювалися.
- У вже наявному `.artifacts/lab5-venv` доступний сумісний `httpx 0.28.1`. Та сама команда з Python цього середовища: **Ran 2 tests in 0.039s — OK**, exit code 0. Залишилося попередження Starlette про deprecated httpx; нових пакетів не встановлювали.
- Три значення urgency пройшли справжній HTTP-маршрут без зміни: три HTTP 200. Невідомий та відсутній urgency дали два HTTP 503 з контрольованим detail. Старий запит лише з description лишається прийнятним.
- [Повний протокол](../impl/archive/feature_18/testing-result.txt), [структурований результат із командою](../impl/archive/feature_18/testing-result.json). Зовнішній Groq транспорт mock; перевірка не підтверджує клінічної якості, UI чи APK 0.3. Повні Android/backend-набори повторно не запускалися.
