# PROGRESS.md — Сводка прогресса KolbidjonPlugin (Индекс)

Последнее обновление: **2026-12-22**

> **Модульная структура:** подробные журналы разнесены по категориям внутри `KolbidjonPlugin/progress/` и по отдельным `PROGRESS.md` соседних плагинов, чтобы этот файл оставался быстрым и читался за 15 секунд.

---

## Текущий статус продакшена (`nsk1` + Лимбо `hi4`)
- **Основной сервер (`nsk1.joinserver.xyz:25666`):** Paper `26.2-135` (Java 25), `accepts-transfers=true`, стабильный `resource-pack-id` UUID (`a7c9e410-2b3d-4f6a-9c8e-1d5f7b3a9e01`).
- **Лимбо-сервер (`hi4.qwertyx.host:27696`):** Paper `26.2`, `KolbidjonLimboPlugin v3.4.1` (13 режимов + 4 реальные скачанные карты: Parkour Pyramid, Parkour Spiral 3, Parkour Town, The Drop 2 + Лёгкий Дроппер 10 вертикальных шахт + BedWars + SkyWars + Прятки + Охота за Подарками + Печенька + Хрустальный Мост + Грави-Шторм + TNT Run + Sumo + Mace FFA + Spleef) + `Simple Voice Chat v2.6.27`.
- **Плагины (`nsk1`):** `KolbidjonPlugin v4.0.0`, `FemaleGenderSyncPlugin v1.0.0` (релей под `Female-Gender-Mod 5.1.1` / `female_gender_mod:*` v2), `WinterWorldPlugin v1.0.0` (`25,305` байт), `KolbidjonBeesPlugin v1.0.0`, `JEIRecipeFix v0.4.0`, `Chunky v1.5.66`, `ImageFrame v2026.1.6.0`, `Simple Voice Chat v2.6.27`, `Voxy Server Side v0.24.0 (26.2)`.
- **Ресурспак:** `KolbidjonResourcePack.zip` **v12** (SHA-1 `74587b60090d72fd19704b57627454eed7307fe7`, POSIX-слеши, релиз `haffkiin/kolbidjon-resource-pack@v12`).
- **Справочник игроков (GitHub Pages):** `https://haffkiin.github.io/novi-svet/` (генератор `docs/build_guide.py` → `site/index.html`).
- **Автотесты:** **34/34** в `KolbidjonPlugin` + **1/1** в `FemaleGenderSyncPlugin` + **8/8** в `KolbidjonLimboPlugin` + **1/1** в `WinterWorldPlugin` + **1/1** в `KolbidjonBeesPlugin`.

---

## Карта прогресса по категориям и плагинам

### Категории `KolbidjonPlugin` (`KolbidjonPlugin/progress/`)
| Категория | Файл | Что внутри |
| :--- | :--- | :--- |
| Города 3.0 и Карта | [progress/cities.md](progress/cities.md) | 6 типов государств, GUI `/city`, районы, дипломатия, Карта межевания 2D/3D, отключение телепортов, Тарик |
| Живая экономика | [progress/economy.md](progress/economy.md) | Рабочие смены 13 профессий, Настоящий Фермер, Скупщик, Кремниевая долина (дата-центры, малыши-инженеры, Голда и мемы) |
| Предметы и Новый год | [progress/items-and-newyear.md](progress/items-and-newyear.md) | 36 предметов 16×16, Ресурспак v12, Дед Мороз под ёлкой (`/ny`), Тайный Санта, QoL-крафты |
| Мир, Климат и ИИ | [progress/world-and-climate.md](progress/world-and-climate.md) | 6 структур мира, HUD-термометр и вес брони, Кровавая Луна, 4 пути веры, `/guide`, ИИ-NPC и мобы |
| Инфраструктура | [progress/infra-and-admin.md](progress/infra-and-admin.md) | Рестарт за 3 мин + голосование `/rvote`, Лимбо-мост, межсерверный чат, CrashGuard, стелс-ваниш, `ActionBarManager` |

### Отдельные плагины воркспейса
| Плагин | Файл прогресса | Сервер | Автотесты |
| :--- | :--- | :--- | :--- |
| **FemaleGenderSyncPlugin** | `../FemaleGenderSyncPlugin/` | `nsk1` | `FemaleGenderSyncCheck` (PASS) |
| **WinterWorldPlugin** | [../WinterWorldPlugin/PROGRESS.md](../WinterWorldPlugin/PROGRESS.md) | `nsk1` | `WinterWorldCheck` (PASS) |
| **KolbidjonBeesPlugin** | [../KolbidjonBeesPlugin/PROGRESS.md](../KolbidjonBeesPlugin/PROGRESS.md) | `nsk1` | `BeekeepingCheck` (PASS) |
| **KolbidjonLimboPlugin** | [../KolbidjonLimboPlugin/PROGRESS.md](../KolbidjonLimboPlugin/PROGRESS.md) | `hi4` | **8/8** (`BedWarsCheck`, `DropperCheck`, `ExtraParkourCheck`, `LimboAuditCheck`, `LimboPingCheck`, `LimboUpgradeCheck`, `MinigamesCheck`, `SkyWarsWorldCheck`) |

---

## Последние обновления (кратко)
- **2026-12-22:** **WinterWorldPlugin** — **стайная агрессия снеговиков (как у свинозомби)** (`snowman-pack-aggro.*`): удар по одному снеговику мгновенно поднимает всех снеговиков в радиусе `32` блоков — они резко бросаются на обидчика (`speed-multiplier: 1.35`, частицы `ANGRY_VILLAGER`, звук тревоги), помнят обиду `30` сек (сброс при смерти/выходе/побеге > `48` бл.) и не ранят друг друга в перестрелке. Автотест `WinterWorldCheck` — PASS.
- **2026-12-22:** Выбор **размера новогодней ёлки** (`NewYearModule.TreeSize`): 4 пресета — **Маленькая** (`small`, рад. 3 бл.), **Средняя** (`medium`, рад. 4 бл.), **Большая** (`large`, рад. 6 бл.) и **Гигантская** (`giant`, рад. 9 бл.) с масштабируемыми порогами Ур. 1–3, радиусом сундука/подарка/гирлянд, кнопкой переключения в GUI `/ny`, командой `/ny size <размер>` / `/ny tree <размер>` и подсказкой прогресса до следующего уровня. Автотесты: **34/34**.
- **2026-12-22:** Полностью отключены все приваты для игроков (`sultanate.territory-protection: false` по умолчанию): никаких блокировок ломания/установки блоков, сундуков/воронок, жителей, поводков на заборах, ядер ДЦ и новогодних подарков (города сохраняют районы, баффы, экономику и защиту от спавна монстров; `spawn-protection=0`). Автотесты: **34/34**.
- **2026-12-22:** Крупный фикс **Рыбака и Фермера** (`VillagerWorkModule`, `SultanateModule`) + новая механика **связывания заборов поводками** (`FenceLeadModule`, `fence_leads.yml`): `ПКМ бочкой` по любому жителю делает его Рыбаком (бочка работает и как резервный склад), безопасный подход к воде/кострам (без падений в воду и под лёд), синхронизация тега `[Рыбак]`/`[Фермер]` и `JOB_SITE`, засадка пустой пашни Фермером, защита от ванильного воровства грядок, честный трекинг пути и пауза при полном сундуке; связывание любых двух заборов поводком до `24` бл. (`Shift+ПКМ` — цепочка). Автотесты: **34/34**.
- **2026-12-20:** **WinterWorldPlugin** — разноуровневый снежный покров (`vary-snow-layers: true`): вместо ровных 3 слоёв везде, каждая колонка `(x, z)` теперь детерминированно останавливается на **1, 2 или 3 слоях**. Автотест `WinterWorldCheck` — PASS.
- **2026-12-20:** Переработан **Кокаин** (`CocaineModule`): теперь его нужно **выращивать**! Семена коки (`4%` с травы / `15%` в джунглях/саванне) → куст `0..3` (`coca_plants.yml`, без шипов, ускоряется костной мукой) → сбор `2–4` Листьев коки ПКМ → переработка `3× Лист + 1× Сахар → 2× Кокаин`. Команды `/cocaine [status|recipe|give|seeds|leaves|reload]`. Автотесты: **33/33**.
- **2026-12-19:** Добавлен собственный Paper 26.2 плагин-релей **`FemaleGenderSyncPlugin v1.0.0`** для синхронизации `Female-Gender-Mod-5.1.1+mc26.2-fabric.jar` (`female_gender_mod:*`, протокол v2, Configuration-фаза hello + Play-фаза sync). Залит на `nsk1`, запущен безопасный 3-мин рестарт.
- **2026-12-19:** Ребаланс и фикс всех P0/P1 багов **Кремниевой долины** (`SiliconValleyModule` + тёплая аура в `ClimateArmorModule`): починена формула температуры Tier 1–3, весовой лёд (`BLUE_ICE > PACKED_ICE > ICE`), питание (уголь/редстоун/медь/чипы), курс `20:1` и лимит `16` изумр./сутки, **первый ДЦ платный (`32` изумр., `first-dc-free: false`)**, анти-гриф городов/сундуков, неразрушающий апгрейд, `ownerOrOp` защита малышей, 54-слотовое меню (до 14 карточек), защита от ванильного крафта, автосохранение раз в 2 мин. Автотесты: **32/32**.
- **2026-12-17:** Крупное обновление справочника игроков на GitHub Pages (`docs/build_guide.py` → `site/index.html`): добавлены иллюстрации Nano Banana (главный баннер и арты для Нового года, Городов, Пасеки и Лимбо), раздел «Быстрый старт за 5 шагов», сводная таблица «Ключевые крафты и рецепты», таблицы управления жителями, 6 структур и 10 сортов мёда, актуализация `KolbidjonLimboPlugin v3.1` (8 мини-игр + Прятки `/hs`), scroll-spy и кнопка «Наверх».
- **2026-12-16:** Настоящий Фермер (границы мотыгой до 32×32, сбор/пересадка, Костная мука из сундука), индивидуальный радиус помещения палкой (4–24 бл.), голосование игроков за рестарт (`/rvote delay|cancel`) и 3-минутный стандартный отсчёт. Залито на `nsk1`, сайт обновлён (`053a5ae`).
- **2026-12-16:** Новогодняя обнова (`NewYearModule` — подарки Деда Мороза под ёлкой, 5 новых предметов, Ресурспак `v12`), PDF-гайд по работе жителей (`Гайд_Работа_Жителей.pdf`), единый справочник на GitHub Pages (`docs/build_guide.py`).
- **2026-12-15:** BedWars (`/bw`) и фикс PvP в SkyWars на Лимбо (`hi4`), `/limbo` для всех, фикс POSIX-слешей ресурспака (`v11`).
- **2026-12-14:** Карта межевания (`CitySurveyorModule`), Живая экономика (`VillagerWorkModule`, `CityMerchantModule`), отключение `/city home`/`visit`, задувание снега в открытые двери (`WinterWorldPlugin`), комендантский час для Магистра Тарика, иконки `server-icon.png`.
