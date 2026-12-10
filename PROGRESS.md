# PROGRESS.md — Журнал прогресса KolbidjonPlugin

Последнее обновление: **2026-12-10**

---

## Текущий статус продакшена (`hi4.qwertyx.host:27696`)
- **Ядро:** Paper `26.2-135` (Java 25).
- **Плагины:** `KolbidjonPlugin v4.0.0` (Cities 3.0 + SmartMobAi + Ramadan fix), `Chunky v1.5.66`, `ImageFrame v2026.1.6.0`, `Simple Voice Chat v2.6.27`, `Voxy Server Side v0.24.0 (26.2)`.
- **Ресурспак:** `KolbidjonResourcePack.zip` v3 (SHA-1 `6a4ce90c8572e7857a521f9464ffe63e94833891`), подключён через GitHub Release `v3`.
- **Автотесты:** **16/16** `*Check.java` проходят на JDK 21.

---

## Выполненные этапы

### 2026-12-10 — Cities 3.0 (Разные государства и GUI-меню)
- Создан `CityGovernance.java`: 6 типов государств (`SULTANATE`, `KINGDOM`, `REPUBLIC`, `FREE_CITY`, `CITADEL`, `EMPIRE`), культурные титулы, имена жителей, приветствия, цвета и балансные бонусы.
- Создан `CityMenuModule.java`: интерактивное сундук-меню `/city` (6 экранов).
- Обновлены `SultanateModule`, `CityDistrictModule`, `CityDiplomacyAndEventsModule`, `KolbidjonPlugin`, `plugin.yml`, `config.yml` — добавлена команда `/city` (`/город`), сохранена обратная совместимость `/sultan` и автомиграция старых городов.
- Написан юнит-тест `CityGovernanceCheck.java`, прогнаны все 16 тестов, собран и задеплоен `KolbidjonPlugin.jar` (`379,489` байт).
- Добавлена проектная документация: `AGENTS.md` (с правилом TDD), `SPEC.md`, `PROGRESS.md`, `PLAN.md`.

### 2026-12-10 — Умный ИИ мобов, Voxy и фикс чата религий
- Реализован `SmartMobAiModule.java` + `SmartMobAiCheck.java` (без ломания дверей и без криперов, с `/kolbidjon mobai on|off`).
- Ограничена рассылка Рамадана/Ифтара/Азана только игрокам с `Faith.ISLAM`.
- Установлены `Simple Voice Chat`, `ImageFrame` и `Voxy Server Side` (сборка под Paper 26.2).

### 2026-12-08 — Structures 2.0/2.1, Настраиваемые КД и Ресурспак v3
- Сделаны настраиваемые КД 15 предметов в `config.yml` (`ancient_compass: 1`) + `/kolbidjon reload`.
- Построены и отбалансированы 6 структур (Караван-сарай, Кальцитовый Храм 13×17, Святилище, 4 Оазиса, Обсерватория, Кузница 11×13), убрана защита/грех на ломание построек, добавлены `/kolbidjon locate` и Tab-дополнение.
- Выпущен ресурспак v3 (30 текстур 16×16 + 3D-тюбетейка + 3 комплекта брони).

### 2026-12-07 — Cities 2.0 и восстановление мира
- Починен краш-луп `Overworld settings missing` на `hi4.qwertyx.host`.
- Смягчена религия (убраны молнии и урон).
- Построены чанковая территория 3×3, 6 районов, счастье, карта 9×7, стража-големы, уровни 1–5, казна, союзы и заказы.

---

## Известные мелкие пункты
- `plugins/voicechat/voicechat-server.properties` на `hi4.qwertyx.host` имеет `port=25565` — если иконка войсчата в игре перечёркнута, переключить на `port=-1` (общий порт `27696`) или выделенный UDP-порт.
