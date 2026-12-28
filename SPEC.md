# SPEC.md — Спецификация KolbidjonPlugin (v4.0.0)

Плагин для выживания на сервере **Paper 26.2** (`Java 21`) с акцентом на уникальные города-государства, живую экономику жителей, новогодние и сезонные события, кастомные ванильные 16×16 предметы, мягкую систему религий, климат и бесшовный Лимбо.

---

## 1. Города и государства (Cities 3.0 + Живые города 4.0)
Модули: `CityGovernance.java`, `CityMenuModule.java`, `CitySurveyorModule.java`, `CityAnthemModule.java`, `CityGuardModule.java`, `CityMigrationModule.java`, `SultanateModule.java`, `CityDistrictModule.java`, `CityDiplomacyAndEventsModule.java`, `CouncilLayout.java`.

- **Основная команда:** `/city` (алиасы: `/город`, `/города`, `/держава`) + обратная совместимость `/sultan`.
- **Интерактивное GUI-меню (`/city`):** 7 экранов (`NO_CITY`, `CREATE_TYPE`, `MAIN`, `DISTRICTS`, `CITIES`, `STYLE`, `DIPLOMACY`) на базе `InventoryHolder`, включая кнопку **Счастья города** (слот 13 `SUNFLOWER` с 8-факторной разбивкой), кнопку **Паспортов и Миграции** (слот 30 `PAPER`), **Стражей города** (слот 24) и **Гимнов** (слот 40).
- **Телепорты отключены:** `/city home` и `/city visit` не телепортируют, а выводят координаты `X, Y, Z` и расстояние до города.
- **6 типов государств (`CityGovernance`):** Султанат (`§6`), Королевство (`§b`), Республика (`§a`), Вольный город (`§e`), Цитадель (`§9`), Империя (`§5`) — культурные имена + общий пул весёлых серверных имён (`SHARED_FUNNY_CITIZEN_NAMES`).
- **Карта межевания (`CitySurveyorModule`):** крафт `Бумага + Компас` или `/city surveyor` — живая 2D-карта `15×15` чанков прямо в руке, 3D-подсветка текущего чанка и периметра городов рядом, интерактивная GUI-карта `9×5` (`/city map`) с покупкой чанков в 1 клик.
- **Точный подсчёт, Счастье 2.0, Голод и Амбар, Паспорта и Миграция:**
  - Жители и кровати считаются строго по **купленным чанкам города** с почанковым кэшем выгруженных чанков (`cities.<id>.chunk_cache`) и строгой фильтрацией `isEligibleCityVillager` (без утечек малышей-инженеров ДЦ и чужих городов). Естественный рост привязан к счастью (≥55%, кд `25→18→12` мин, шанс `0.20→0.30→0.40`, лимит `12`).
  - **Счастье города 2.0 (`/city happiness`, `CityDistrictModule`):** 8-факторная прозрачная формула (`base 40 + housing -10..+15 + food -15..+10 + diversity 0..25 + parks 0..15 + treasury 0..10 + civic 0..5 + governance`) с активными бонусами (скорость роста населения, ускорение мастерских −15%/−25% + шанс +1 бонус-предмета, +10% наград заказов, `Удача I` в Золотой век ≥85%).
  - **Голод и Амбар (`/city setbarn`, `SultanateModule`):** сытость `0–100%` (`villager_satiety`), жители сами ходят к Амбару (сундук/бочка) или сундукам Фермера/Мясника/Рыбака за обычной едой (не трогают золотые яблоки и кастомные вещи), кормление с рук `Shift+ПКМ`.
  - **Паспорта и Миграция (`/city passport [issue]`, `/city migrants`, `CityMigrationModule`):** паспорта `SRB-0042`, статусы `CITIZEN`/`MIGRANT`/`ILLEGAL`, лояльность `0–100%`; `ПКМ Бумагой` — осмотр, `Shift+ПКМ Бумагой` — выдача гражданства; побег в более счастливый/сытый город из-за побоев, голода, отсутствия работы/кровати или низкого счастья (защита малых городов ≤2 жит., очередь `pending_migrants` для выгруженных чанков).
  - **Стражи города 2.0 (`CityGuardModule`):** посты по координатам, патруль границ, запас железа до 64 слитков с автопочинкой и фикс прохода/ближнего боя в 1–3 слоях снега.
- **Территория, районы и перки (без приватов для игроков):** `sultanate.territory-protection: false` по умолчанию — никаких приватов блоков, сундуков, воронок, поводков на заборах, жителей, ядер ДЦ и подарков. Стартовые `3×3` чанка, покупка примыкающих (`24 + 8 × доп.`), 6 районов (`residential`, `farm`, `market`, `workshop`, `fort`, `park`), перки уровней 1–5, защита городов от спавна монстров (+ буфер 1 чанка и `blockLight >= 8`), цветные теги в Tab/чате, `BossBar` на штурмы, ночной комендантский час для жителей и Магистра Тарика.

---

## 2. Живая экономика: Рабочие смены и Городской Скупщик
Модули: `VillagerWorkModule.java`, `CityMerchantModule.java`.

- **Без «денег из воздуха»:** `cities.passive-income-enabled: false` по умолчанию.
- **Рабочие смены 13 профессий (`VillagerWorkModule`):**
  - Привязка личного станка (`1 станок = 1 житель`): `ПКМ` станком по жителю → `ПКМ` по станку (профессия, ванильный `JOB_SITE` и тег над головой обновляются мгновенно; `ПКМ бочкой` без Shift на любом жителе всегда назначает Рыбака, `Shift + ПКМ бочкой` — склад; бочка Рыбака работает и как резервный склад).
  - Привязка рабочего сундука/бочки: `ПКМ` сундуком по жителю → `ПКМ` по складу (или `Shift + ПКМ бочкой`).
  - Уровни мастерской 1–3 (крыша + 4–9 / 10+ блоков интерьера): ускоряют цикл `42с → 34с → 26с` и открывают редкий лут; безопасный сухой подход (Рыбак не прыгает в воду и не тонет подо льдом, Мясник/Бронник не ходят в костёр/лаву), работает по всем купленным чанкам города.
  - Индивидуальный радиус помещения: `ПКМ палкой` по жителю переключает радиус (`4..24` бл., сброс `Shift + ПКМ палкой`).
  - **Настоящий Фермер:** `ПКМ мотыгой` по Фермеру → 1-й угол → 2-й угол (до `32×32` бл.) задаёт границы поля; собирает и пересаживает грядки (`Пшеница, Морковь, Картофель, Свёкла`), засаживает пустую пашню семенами из сундука, берёт **Костную муку** из сундука для удобрения, защищён от ванильного воровства грядок (`EntityChangeBlockEvent`) и складывает урожай в сундук (с паузой при заполнении и сохранением корзины на ночь/рестарт).
  - Осмотр: `Shift + ПКМ` пустой рукой (Рабочая карточка + подсветка границ).
- **Городской Скупщик (`/city merchant`, `CityMerchantModule`):** неуязвимый NPC, GUI на 9 категорий товаров, продажа в казну или себе, динамическое падение курса до `25%` при переизбытке (восстановление раз в 20 мин), бонусы специализации (`+20%`), союза (`+10%`) и пошлина гостя (`10%`).
- **Кремниевая долина, дата-центры и мемы (`SiliconValleyModule`, `/silicon`, `/meme`):**
  - Постройка 3-уровневых дата-центров (`/silicon build <имя>`, **платно — `32` изумруда** с 1-го ДЦ, `first-dc-free: false`; анти-гриф чужих городов и сундуков; неразрушающий апгрейд).
  - Реальный скан стоек (`rackBlocks / 3.0`) и весового льда (`ICE 1.0`, `PACKED_ICE 1.25`, `BLUE_ICE 1.75`), буфер питания до `2ч` (уголь/редстоун/медь/чипы; без топлива `0.15×`), **тёплая аура в зиму** (`ClimateArmorModule`, 10 бл.), курс **`20:1`**, лимит **`16` изумр./сутки**, защита от ванильного крафта из слитков/чипов, автосохранение раз в 2 мин.
  - Работающие маленькие жители (`setBaby()` + `setAgeLock(true)`, `ownerOrOp` защита, 14 слотов в GUI на 54 слота, чистое освобождение при сносе ядра): 4 роли (`SYSADMIN`, `CRYO_TECH`, `CRYPTO_MINER`, `MEME_DEV`), уровни 1–5 по XP, кофе-брейк едой.
  - 5 новых предметов (`silicon_chip`, `silicon_golda`, `badge_67`, `panther_charm`, `kolbidjon_chip`) и мем-реакции (`67 SIX SEVEEEN`, `Голда`, `Коч братан`, `Пантера`, `Колбиджон`).

---

## 3. Кастомные предметы, Ресурспак v12, Новый год и QoL-крафты
Модули: `KolbidjonItemsModule.java`, `NewYearModule.java`, `CraftingQolModule.java` + `KolbidjonResourcePack` **v12**.

- **36 кастомных предметов** (`16×16` текстуры, POSIX ZIP, 4 носимых 3D-комплекта `64×32`: Тёплый тулуп, Тюбетейка, Плавки, Новогодний колпак) + 20 текстур пчеловодства (`KolbidjonBeesPlugin`).
- **Новогоднее чудо (`NewYearModule`, `/ny`, `/ёлка`):** вместо ночных падений Звёздного Знака каждое утро (`0..2000`) Дед Мороз приносит подарок-шалкер под построенную игроком ёлку (строгий анти-абуз, **4 выбираемых размера** `small|medium|large|giant` через `/ny size` или кнопку в `/ny`, 3 уровня красоты, сундук с Печенькой и Молоком, справедливая ротация, Тайный Санта `/ny gift <ник>`, 5 новогодних предметов).
- **QoL-крафты (`CraftingQolModule`):** 8 брёвен → 4 сундука, 2 бревна → 16 палок, Камнерез для всех 12 пород дерева, стакание `HONEY_BOTTLE` до 64 (до 67 с `StackSizeModule`).
- **Увеличенный размер стака до 67 (`StackSizeModule`):** все обычные 64-предметы (и бутылочки мёда) стакаются до **67** через нативный Paper 26.2 `DataComponentTypes.MAX_STACK_SIZE` (`1..99`, работает на ванильном клиенте без модов). Не трогает 1-стак/16-стак предметы (`only-default-64: true`), кастомные предметы с заниженным стаком и виртуальные GUI. Управление: `/kolbidjon stacksize <on|off|status|1..99>` и `stack-size.*` в `config.yml`.
- **Связывание заборов поводками (`FenceLeadModule`, `fence_leads.yml`):** `ПКМ поводком` по 1-му забору → `ПКМ` по 2-му забору (до `24` бл., `fence-leads.max-distance`; `Shift+ПКМ` по 2-му продолжает цепочку). Снятие: сломать забор, ударить узел, `ПКМ ножницами` или `Shift+ПКМ` пустой рукой. Не мешает привязывать реальных мобов, без приватов, восстанавливается после рестарта и загрузки чанков.
- **Кулдауны:** все 15 кулдаунов настраиваются в `config.yml` (`cooldowns.items.*`) и перезагружаются через `/kolbidjon reload`.
- **Кокаин и выращивание коки (`CocaineModule`, `/cocaine`, `/coke`, `/кокаин`, `/порошок`):** цикл выращивания без пересборки ресурспака. Семена коки (`MELON_SEEDS` + свечение, `4%` с травы/папоротников/кустов, `15%` в джунглях/саванне/бесплодных землях) сажаются на землю/траву/подзол/мох/пашню как куст `0..3` (`coca_plants.yml`, без урона от шипов, авто-рост + костная мука). Сбор ПКМ со стадии `3/3`: `2–4` Листа коки (`GREEN_DYE` + свечение) + `50%` шанс на семя, откат на стадию `1/3`. Переработка: `3× Лист коки + 1× Сахар` → `2× Кокаин`. Защита от ванильного крафта из семян, листьев и порошка. 3 уровня дозы в окне `45` сек (`BOOST` / `OVERDRIVE` / `OVERDOSE` не ниже `1` HP), отложенный отходняк (снимается молоком), мягкий `-1` Иман только для пути `ISLAM`. Подкоманды: `status`, `recipe`, `give`, `seeds`, `leaves`, `reload`. Настройки `cocaine.*` в `config.yml`.

---

## 4. Постройки мира, Климат, Религии, Тайны и ИИ
Модули: `StructureModule.java`, `CaravanseraiLayout.java`, `CaravanseraiTrail.java`, `ChapelLayout.java`, `ShrineLayout.java`, `OasisTemplate.java`, `ClimateArmorModule.java`, `BloodMoonModule.java`, `ReligionModule.java`, `PathBalance.java`, `PathAid.java`, `ChapelTemptation.java`, `MysteryModule.java`, `DiscoveryJournal.java`, `RoadChronicle.java`, `NpcAiModule.java`, `NpcDialogueText.java`, `NpcDialogueTransport.java`, `SmartMobAiModule.java`, `WinterSnow.java`, `WinterCalendar.java`.

- **6 структур мира:** Караван-сарай, Кальцитовый Храм, Святилище, 4 Оазиса, Обсерватория (Звёздный алтарь), Кузница (Закалка); совместимы с зимними биомами, `/kolbidjon structure <тип|clean>`, `/kolbidjon locate`.
- **Климат и HUD (`ClimateArmorModule`, `BloodMoonModule`):** 10 мини-наковален веса брони + центральный `9×9` HUD-термометр, `climate.water-drag: false`, холод под крышей ≤ 40%, Кровавая Луна (`/kolbidjon bloodmoon`).
- **4 пути веры (`ReligionModule`):** Ислам, Христианство, Буддизм, Светский путь — мягкие правила, уведомления Ислама только для `ISLAM`.
- **Хаб `/guide` и ИИ:** интерактивный Хаб `/guide`, диалоги с NPC (`NpcAiModule`), `SmartMobAiModule` (выключен по умолчанию, `/kolbidjon mobai on|off`, без ломания дверей и криперов).

---

## 5. Инфраструктура: Безопасный рестарт, `/rvote`, Лимбо и Ваниш
Модули: `ServerTransferModule.java`, `VanishModule.java`, `ActionBarManager.java`.

- **Безопасный рестарт и голосование (`ServerTransferModule`):** `/kolbidjon restart [3m|now|cancel|status]`, `/limbo` (для всех), **голосование игроков `/rvote <delay|cancel>`** с кликабельными кнопками в чате (перенос +5 мин до 3 раз или отмена по простому большинству), бесшовный переброс на `hi4`, авторестарт 05:00 МСК с защитой слота, CrashGuard, межсерверный чат `nsk1 ↔ hi4`.
- **100% стелс-ваниш (`VanishModule`):** `/vanish` (`/v`, `/ваниш`, `/sv`) — полное скрытие (мир, Tab, SLP-пинг, тихие сундуки) без полёта и неуязвимости.

---

## 6. Карта исходников (47 классов) и автотестов (44 проверки)

- **Ядро и инфраструктура (9):** `KolbidjonPlugin`, `ActionBarManager` (`Wave12UxAndFixesCheck`), `WorldPoint` (`WorldPointCheck`), `ServerTransferModule` (`ServerTransferCheck`), `VanishModule` (`VanishCheck`), `CraftingQolModule` (`CraftingQolCheck`), `StackSizeModule` (`StackSizeCheck`), `FenceLeadModule` (`FenceLeadCheck`), `ServerGuideCatalog` (`ServerGuideCheck`)
- **Города и экономика (13):** `CityGovernance` (`CityGovernanceCheck`), `CityMenuModule`, `CitySurveyorModule` (`CitySurveyorCheck`), `CityAnthemModule` (`CityAnthemCheck`), `CityGuardModule` (`CityGuardCheck`), `CityMigrationModule` (`CityMigrationCheck`), `SultanateModule` (`VillagerBedAndLeadCheck`, `CityPopulationGrowthCheck`, `CityRaidAndDoorsCheck`, `Wave3PolishCheck`, `Wave4GameplayCheck`), `CityDistrictModule` (`CityDistrictCheck`, `CityHappinessCheck`), `CityDiplomacyAndEventsModule` (`CityDiplomacyCheck`), `CouncilLayout` (`CouncilLayoutLoreCheck`), `VillagerWorkModule` (`VillagerWorkCheck`), `CityMerchantModule` (`CityMerchantCheck`), `SiliconValleyModule` (`SiliconValleyCheck`)
- **Предметы и Новый год (4):** `KolbidjonItemsModule` (`KolbidjonItemsCheck`), `NewYearModule` (`NewYearCheck`), `DedMorozModule` (`DedMorozCheck`), `CocaineModule` (`CocaineCheck`)
- **Религии (4):** `ReligionModule`, `PathBalance` (`PathBalanceCheck`), `PathAid`, `ChapelTemptation` (`ChapelTemptationCheck`)
- **Постройки мира (6):** `StructureModule` (`LandmarkCheck`, `StructureWinterAndCleanCheck`), `CaravanseraiLayout`, `CaravanseraiTrail` (`CaravanseraiCheck`), `ChapelLayout`, `ShrineLayout` (`ShrineLayoutLoreCheck`), `OasisTemplate`
- **ИИ NPC и мобов (4):** `NpcAiModule`, `NpcDialogueText`, `NpcDialogueTransport` (`NpcDialogueCheck`), `SmartMobAiModule` (`SmartMobAiCheck`)
- **Тайны, климат, зима и Кровавая Луна (7):** `MysteryModule`, `DiscoveryJournal` (`DiscoveryJournalCheck`), `RoadChronicle` (`RoadChronicleCheck`), `ClimateArmorModule` (`ArmorWeightHudCheck`, `CoatAndVillagerNightCheck`), `BloodMoonModule` (`ClimateLanternAndBloodMoonCheck`), `WinterSnow`, `WinterCalendar` (`WinterCalendarCheck`)
