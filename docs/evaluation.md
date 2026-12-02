# Матеріали для оцінювання MediTrack AI

Почати можна з [встановлення та запуску](guides/development.md), [вимог](project/requirements.md), [архітектури](architecture/architecture.md) та [API-контракту](architecture/api-contract.md). [Приклад конфігурації backend](../backend/.env.example) містить заповнювачі, а [інструкції для агента](../AGENTS.md) визначають правила роботи з репозиторієм.

| Робота | Реалізація або матеріали | Докази й обмеження |
|---|---|---|
| ЛР1 | [Початковий коміт](https://github.com/Nazarlo3/MediTrack-AI/commit/7345904) і [опис проєкту](project/project-overview.md) | [Уточнення хронології концепції](impl/archive/feature_20/changelog.md). Датований початковий діалог відсутній. |
| ЛР2 | Android-клієнт і FastAPI з [категоризацією симптомів](ai/ai-component.md) | [Додаткове оцінювання на наступній версії](../backend/evaluation/lab2/README.md). Історичний MVP окремо не перезапускали. |
| ЛР3 | [База знань](README.md), [промпти](Prompts/prompts.md), [порівняння планів](../experiment/comparison.md), [зміни Android](https://github.com/Nazarlo3/MediTrack-AI/commit/9022d6f) | [Окрема пізніша регресійна перевірка API](Prompts/lab3-testing.md). Первинні ітерації збереглися частково. |
| ЛР4 | [Локальна історія](https://github.com/Nazarlo3/MediTrack-AI/commit/13cea78), [видалення окремих записів](https://github.com/Nazarlo3/MediTrack-AI/commit/c675177) | [Докази наскрізних перевірок](impl/archive/feature_19/evidence.md). |
| ЛР5 | [Розділення шарів і залежностей](impl/ЛР5_architecture/plan.md) | [Перевірки на телефоні](impl/archive/feature_14/changelog.md) і [схема та межі перевірок](impl/archive/feature_19/evidence.md). |
| ЛР6 | [Тривалість та інтенсивність симптомів](https://github.com/Nazarlo3/MediTrack-AI/commit/38804bde280fb48e727483074f733594e100c4ee) | [AI-порівняння](../backend/evaluation/details/README.md) та [архів перевірок](impl/archive/feature_21/verification.json). |
| ЛР7 | [Первинна інтеграція 0.4-lab7](impl/archive/feature_22/verification.md) та [опублікована збірка 0.5.1](https://github.com/Nazarlo3/MediTrack-AI/releases/tag/v0.5.1) | [Фінальні прогони Debug і Release](testing/lab7-final.md), [оцінювання AI](../backend/evaluation/lab7/README.md) і [план захисту](impl/archive/feature_22/defense.md). |

У ранніх звітах шляхи `docs/impl/feature_*` відповідають теперішнім `docs/impl/archive/feature_*`. Подальший розвиток застосунку позначено окремо в [карті робіт](impl/README.md).
