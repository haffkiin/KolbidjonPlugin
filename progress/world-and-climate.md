# Прогресс: Мир, Структуры, Климат, Религии, Тайны и ИИ

Последнее обновление: **2026-12-16**  
Модули: `StructureModule.java`, `CaravanseraiLayout.java`, `CaravanseraiTrail.java`, `ChapelLayout.java`, `ShrineLayout.java`, `OasisTemplate.java`, `ReligionModule.java`, `PathBalance.java`, `PathAid.java`, `ChapelTemptation.java`, `ClimateArmorModule.java`, `BloodMoonModule.java`, `MysteryModule.java`, `DiscoveryJournal.java`, `RoadChronicle.java`, `NpcAiModule.java`, `NpcDialogueText.java`, `NpcDialogueTransport.java`, `SmartMobAiModule.java`, `WinterSnow.java`, `WinterCalendar.java`, `WorldPoint.java`  
Тесты: `LandmarkCheck`, `CaravanseraiCheck`, `StructureWinterAndCleanCheck`, `PathBalanceCheck`, `ChapelTemptationCheck`, `ArmorWeightHudCheck`, `ClimateLanternAndBloodMoonCheck`, `CoatAndVillagerNightCheck`, `DiscoveryJournalCheck`, `RoadChronicleCheck`, `ShrineLayoutLoreCheck`, `NpcDialogueCheck`, `SmartMobAiCheck`, `WinterCalendarCheck`, `WorldPointCheck`

---

## Актуальное состояние
- **6 структур мира (`StructureModule`):** Караван-сарай, Кальцитовый Храм (13×17), Святилище, 4 варианта Оазиса, Обсерватория (Звёздный алтарь), Кузница Мастера (Закалка на наковальне + замок стойки брони).
  - Совместимы с зимними биомами `WinterWorldPlugin` (`snowy_plains`, `snowy_taiga`, `grove`, `snowy_slopes`).
  - Команды `/kolbidjon structure <тип|clean>` и `/kolbidjon locate <тип|all> [tp]`. Постройки свободно разрушаемы без штрафов.
- **Климат, вес брони и HUD (`ClimateArmorModule`):**
  - Ванильный HUD: 10 мини-наковален веса брони + центральный `9×9` индикатор температуры; `climate.water-drag: false` (броня не топит в воде).
  - Холод под крышей ограничен `40%`; согревают Тёплый тулуп, Тёплый фонарь, Новогодний колпак, костёр, ёлка, горячая еда, районы Парк и Жилой квартал.
- **Кровавая Луна (`BloodMoonModule`):** редкое ночное событие (раз в 6–9 суток) с красным `BossBar`, 25% шансом элитных мобов и бонусным дропом (`/kolbidjon bloodmoon start|stop|status`).
- **4 пути веры (`ReligionModule`):** Ислам, Христианство, Буддизм, Светский путь — мягкие механики без молний и урона; уведомления Рамадана/Ифтара/Азана только для `ISLAM`; чистый вход новичка (`[Путник]`).
- **Тайны и Хаб `/guide` (`MysteryModule`):** интерактивный Главный Хаб с переходами в `/city`, `/ny`, `/religion`, `/discoveries me`, `/guide road`.
- **ИИ-NPC (`NpcAiModule`) и Умный ИИ мобов (`SmartMobAiModule`):**
  - Диалоги с NPC (Колбиджон, Серафим, Тарик, Отступник, жители).
  - `SmartMobAiModule` выключен по умолчанию (`smart-mobs.enabled: false`), мгновенно включается `/kolbidjon mobai on|off|status` (без выламывания дверей и без усиления криперов).
