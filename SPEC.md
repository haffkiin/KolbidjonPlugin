# SPEC.md — Спецификация KolbidjonPlugin (v4.0.0)

Плагин для выживания на сервере **Paper 26.2** (`Java 21`) с акцентом на уникальные города-государства, исследование мира, кастомные ванильные 16×16 предметы, мягкую систему религий и улучшенный ИИ мобов.

---

## 1. Города и государства (Cities 3.0)
Модули: `CityGovernance.java`, `CityMenuModule.java`, `CitySurveyorModule.java`, `SultanateModule.java`, `CityDistrictModule.java`, `CityDiplomacyAndEventsModule.java`.

- **Основная команда:** `/city` (алиасы: `/город`, `/города`, `/держава`) + обратная совместимость `/sultan` (`/султанат`, `/султан`).
- **Интерактивное GUI-меню (`/city`):** 6 экранов (`NO_CITY`, `CREATE_TYPE`, `MAIN`, `DISTRICTS`, `CITIES`, `STYLE`) на базе `InventoryHolder`.
- **6 типов государств:**
  1. **Султанат** (`sultanate`, `§6`): +15% к доходу казны, −25% на район «Базар».
  2. **Королевство** (`kingdom`, `§b`): +25% награда за городские заказы, −25% на район «Ферма».
  3. **Республика** (`republic`, `§a`): +10% к счастью города, +2 к лимиту жителей.
  4. **Вольный город** (`free_city`, `§e`): −20% цена найма жителей, бесплатные визиты в любые города.
  5. **Цитадель** (`citadel`, `§9`): +1 к лимиту стражей-големов, −25% на район «Крепость», урон стражи `6.0` (вместо `4.5`).
  6. **Империя** (`empire`, `§5`): −15% цена покупки чанков, +1 к лимиту данников-деревень.
- **Кастомизация:** `/city type`, `/city title`, `/city color`, `/city motto`, `/city rename`. Старые города мигрируют с `type: SULTANATE` и `free_type_change: true`.
- **Территория и экономика:** 3×3 стартовых чанка (приват блоков, сундуков, жителей), покупка примыкающих чанков (`24 + 8 × доп.`), 6 специализаций районов (`residential`, `farm`, `market`, `workshop`, `fort`, `park`), счастье `0..100%`, уровни `1..5`, 10 профессий жителей, казна и пассивный доход раз в 15 минут, заказы, союзы (+15% дохода, без PvP на союзной земле, бесплатные визиты).

---

## 2. Кастомные предметы и ресурспак (v3)
Модуль: `KolbidjonItemsModule.java` + ресурспак `KolbidjonResourcePack` v3 (GitHub Release `v3`).

- **30 кастомных предметов** со строгими 16×16 ванильными текстурами (`setItemModel`, `ItemRarity`, 7 крафтов в книге рецептов, авто-апгрейд старых предметов, выдача `/kolbidjon item all`).
- **3 носимых комплекта** (64×32 `equipment` модели 1.21.4+/26.2) и 3D-тюбетейка.
- **Настраиваемые кулдауны:** все 15 кулдаунов в `config.yml` (`cooldowns.items.*`, напр. `ancient_compass: 1`), перезагружаются без рестарта через `/kolbidjon reload`.

---

## 3. Постройки мира (Structures 2.1)
Модули: `StructureModule.java`, `ChapelLayout.java`, `CaravanseraiLayout.java`, `ShrineLayout.java`, `OasisTemplate.java`.

- **6 типов структур** в обычных биомах: Караван-сарай, Кальцитовый Храм (13×17), Святилище, 4 варианта Оазиса, Обсерватория, Кузница (11×13).
- Сбалансированный 2-уровневый лут и дистанции генерации в `config.yml` (`structures.*`).
- Команды `/kolbidjon structure <тип>` и `/kolbidjon locate <тип|all> [tp]` с полным Tab-дополнением.
- Блоки построек свободно разрушаемы без штрафов.

---

## 4. Религии, климат, тайны и зима
Модули: `ReligionModule.java`, `ClimateArmorModule.java`, `MysteryModule.java`, `WinterSnow.java`, `NpcAiModule.java`.

- **4 пути:** Ислам, Христианство, Буддизм, Светский путь. Мягкие правила без молний и урона; уведомления Рамадана/Ифтара/Азана приходят только игрокам с верой `ISLAM`.
- **Климат и вес брони:** учёт жары, холода, высоты, крыши и тюбетейки.
- **Тайны и Звездопад:** `/guide`, `/discoveries`, ночные звёздные падения.
- **Сезонный снег и Новогоднее Чудо (`NewYearModule.java`):** `/winter`, `/ny` (`/newyear`, `/ёлка`). Заменяет ночной Звёздный Знак утренними подарками Деда Мороза под построенными игроками ёлками (строгий анти-абуз: ручная хвоя `persistent=true`, фонари, украшения, верхушка, 1 ёлка на игрока, сундук с печенькой и молоком рядом, 3 уровня красоты, справедливая ротация, 5 кастомных предметов, Тайный Санта `/ny gift <ник>`).

---

## 5. Умный ИИ мобов (SmartMobAiModule)
Модуль: `SmartMobAiModule.java`.

- **Мгновенное переключение:** `/kolbidjon mobai on|off|status` и секция `smart-mobs.*` в `config.yml`.
- **Механики:** зов стаи и рывок у зомби, отскок и замедляющая стрела у скелетов, временная паутина у пауков, 5% шанс элитного ночного моба.
- **Запрещено:** выламывание деревянных дверей и любые усиления криперов.

---

## 6. Карта исходников (32 класса) и тестов (24 проверки)

- **Ядро и UX:** `KolbidjonPlugin.java`, `ActionBarManager.java` (`Wave12UxAndFixesCheck.java`), `WorldPoint.java` (`WorldPointCheck.java`), `Wave3PolishCheck.java`, `Wave4GameplayCheck.java`, `BloodMoonModule.java` (`ClimateLanternAndBloodMoonCheck.java`), `ArmorWeightHudCheck.java`, `CraftingQolModule.java` (`CraftingQolCheck.java`), `ServerTransferModule.java` (`ServerTransferCheck.java`)
- **Города (Cities 3.0):** `CityGovernance.java` (`CityGovernanceCheck.java`), `CityMenuModule.java`, `CitySurveyorModule.java` (`CitySurveyorCheck.java`), `SultanateModule.java`, `CityDistrictModule.java` (`CityDistrictCheck.java`), `CityDiplomacyAndEventsModule.java` (`CityDiplomacyCheck.java`), `CouncilLayout.java` (`CouncilLayoutLoreCheck.java`)
- **Предметы и ресурспак:** `KolbidjonItemsModule.java` (`KolbidjonItemsCheck.java`)
- **Религии и баланс путей:** `ReligionModule.java`, `PathBalance.java` (`PathBalanceCheck.java`), `PathAid.java`, `ChapelTemptation.java` (`ChapelTemptationCheck.java`)
- **Постройки мира:** `StructureModule.java` (`LandmarkCheck.java`), `CaravanseraiLayout.java`, `CaravanseraiTrail.java` (`CaravanseraiCheck.java`), `ChapelLayout.java`, `ShrineLayout.java` (`ShrineLayoutLoreCheck.java`), `OasisTemplate.java`
- **ИИ NPC и ИИ мобов:** `NpcAiModule.java`, `NpcDialogueText.java`, `NpcDialogueTransport.java` (`NpcDialogueCheck.java`), `SmartMobAiModule.java` (`SmartMobAiCheck.java`)
- **Тайны, климат, зима:** `MysteryModule.java`, `DiscoveryJournal.java` (`DiscoveryJournalCheck.java`), `RoadChronicle.java` (`RoadChronicleCheck.java`), `ClimateArmorModule.java`, `WinterSnow.java`, `WinterCalendar.java` (`WinterCalendarCheck.java`)
