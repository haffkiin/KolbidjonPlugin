# AGENTS.md — Инструкции для агентов по работе с KolbidjonPlugin

Этот файл задаёт обязательные правила разработки, тестирования и деплоя для проекта **KolbidjonPlugin** (Paper `26.2`, Java 21).

---

## 1. Контекст между сессиями и ведение документации

> **ЗАЧЕМ ЭТИ ФАЙЛЫ:** Любой новый агент (или новая сессия после `/compact`) должен за 30 секунд полностью понять состояние проекта без повторных объяснений от пользователя.

- **В начале каждой задачи:** сначала прочитай `AGENTS.md`, сводный `PROGRESS.md`, нужный модульный файл прогресса из таблицы ниже, `PLAN.md` и нужный раздел `SPEC.md`:
  - `progress/cities.md` — Города 3.0, районы, дипломатия, Карта межевания.
  - `progress/economy.md` — Рабочие смены 13 профессий, Настоящий Фермер, Скупщик, кровати/поводок.
  - `progress/items-and-newyear.md` — 36 предметов 16×16, Ресурспак v12, Новый год (`/ny`), QoL-крафты.
  - `progress/world-and-climate.md` — Структуры, климат, религии, тайны, ИИ (также см. профильные заметки в `docs/`: `balance.md`, `caravanserai.md`, `lore.md`, `new-year-roadmap.md`, `npc-landmarks.md`, `system-audit.md`, `winter-snow.md`).
  - `progress/infra-and-admin.md` — 3-мин рестарт + `/rvote`, Лимбо-мост, Ваниш, `ActionBarManager`.
  - Соседние плагины воркспейса: `..\WinterWorldPlugin\PROGRESS.md`, `..\KolbidjonBeesPlugin\PROGRESS.md`, `..\KolbidjonLimboPlugin\PROGRESS.md`.
- **После каждой завершённой задачи (СТРОГИЙ ПРИКАЗ — не отвечай «Готово», пока всё не сделано):**
  1. **Переписать нужные `.md`-файлы:** обновить соответствующий файл в `progress/<категория>.md` (или `<Плагин>/PROGRESS.md`), сводку в `KolbidjonPlugin/PROGRESS.md`, а при изменении команд/механик/модулей/баланса — `SPEC.md` и `PLAN.md` (убирать устаревшее).
  2. **Обновить внутриигровой `/guide` и GitHub Pages (`site/`):** если добавляются важные новые механики, предметы или команды — обязательно обнови внутриигровую Энциклопедию `/guide` (`ServerGuideCatalog.java` + `ServerGuideCheck`); затем добавь изменение в `..\docs\build_guide.py` → запусти `python ..\docs\build_guide.py` → закоммить на русском и запушь `git -C ..\site push origin main`.
  3. **Git-коммит и пуш плагина на GitHub:** проверить отсутствие секретов/`.jar`/`build/`, сделать подробный русский коммит (заголовок + развёрнутое тело) и сразу запушить `git push origin main`.
  - **Обнови GitHub Pages справочник (без PDF):** добавь новую фишку / обновление / плагин в `..\docs\build_guide.py` (разделы по каждому плагину, по каждой фишке и журнал обновлений), запусти `python ..\docs\build_guide.py` (обновляет `..\site\index.html`) и опубликуй `..\site\` подробным русским коммитом в `origin main` (`https://haffkiin.github.io/novi-svet/`).

---

## 2. Главный принцип разработки: Вовлечённость, Ноль багов и Строгий TDD (Без обходов!)

> **ИНЖЕНЕРНЫЙ НАСТРОЙ:** Ты строишь живой мир, в котором играют реальные люди. Не делай «тяп-ляп ради галочки» — вникай в суть каждой просьбы, продумывай крайние случаи до первой строчки кода (выгруженные чанки, несколько игроков одновременно, перезапуск сервера, ограничения Paper 26.2, память 2 ГБ RAM) и не оставляй шансов багам.
>
> **ОБЯЗАТЕЛЬНО (НИКАКИХ ОБХОДОВ TDD):** Для любой новой механики, формулы, парсера, балансного изменения или исправления бага **сначала пишутся честные тесты (`src/test/java/com/novisvet/kolbidjon/*Check.java`), и только потом — код реализации.** Запрещено пропускать TDD, писать фиктивные проверки или коммитить код без 100% прохождения всех `*Check.java` тестов.

Рабочий цикл для каждой задачи:
1. **Спецификация и план:** свериться с `SPEC.md`, `PLAN.md` и `PROGRESS.md`.
2. **Сначала тест (Red):** написать или дополнить `*Check.java` тест, который проверяет ожидаемое поведение (чистые статические хелперы, формулы, алиасы, граничные значения, валидацию). Убедиться, что новый тест падает или не компилируется до реализации.
3. **Реализация (Green):** написать минимально чистый, модульный код в `src/main/java/com/novisvet/kolbidjon/`, проходящий новый тест.
4. **Регрессия:** скомпилировать проект под `--release 21` и прогнать **все** `*Check.java` тесты — должны пройти 100%.
5. **Документация:** после завершения задачи обновить `SPEC.md` (если изменилось поведение), `PROGRESS.md` (что сделано и проверено) и `PLAN.md` (следующие шаги).

---

## 3. Сборка и запуск тестов (Windows PowerShell + JDK 21)

- Целевая версия Java: **JDK 21** (`javac --release 21 -encoding UTF-8`).
- Локальные библиотеки для сборки (`Paper API`, `Guava`, `Gson 2.14.0`) лежат в:
  - `$scratch = "C:\Users\haffkin\.gemini\antigravity\brain\c669d2fe-d9fc-460f-993d-9660a3bd4112\scratch"`
  - `$cp = "$scratch\lib\*;$scratch\lib\serverlibs\*;$scratch\server_staging\libraries\com\google\code\gson\gson\2.14.0\gson-2.14.0.jar"`
- **Готовая команда компиляции, прогона всех 31 тестов и сборки JAR** (из корня воркспейса):
  ```powershell
  $scratch = "C:\Users\haffkin\.gemini\antigravity\brain\c669d2fe-d9fc-460f-993d-9660a3bd4112\scratch"
  $cp = "$scratch\lib\*;$scratch\lib\serverlibs\*;$scratch\server_staging\libraries\com\google\code\gson\gson\2.14.0\gson-2.14.0.jar"
  $outMain = "KolbidjonPlugin\build\classes\main"
  $outTest = "KolbidjonPlugin\build\classes\test"
  Remove-Item -Recurse -Force -ErrorAction SilentlyContinue $outMain, $outTest
  New-Item -ItemType Directory -Force $outMain, $outTest | Out-Null
  javac --release 21 -encoding UTF-8 -cp $cp -d $outMain (Get-ChildItem -Recurse -Filter "*.java" "KolbidjonPlugin\src\main\java").FullName
  javac --release 21 -encoding UTF-8 -cp "$outMain;$cp" -d $outTest (Get-ChildItem -Recurse -Filter "*.java" "KolbidjonPlugin\src\test\java").FullName
  foreach ($f in Get-ChildItem -Recurse -Filter "*Check.java" "KolbidjonPlugin\src\test\java") { java -cp "$outTest;$outMain;$cp" ("com.novisvet.kolbidjon." + $f.BaseName); if ($LASTEXITCODE -ne 0) { exit 1 } }
  Copy-Item -Force "KolbidjonPlugin\src\main\resources\*" $outMain
  jar --create --file "KolbidjonPlugin\KolbidjonPlugin.jar" -C $outMain .
  ```
- В Windows PowerShell 5.1 не использовать `&&` — разделять команды через `;` или переносы строк.

### Смежные пути воркспейса
- **Ресурспак:** `..\KolbidjonResourcePack\` и `..\KolbidjonResourcePack.zip` (публикация через GitHub Release `haffkiin/kolbidjon-resource-pack`).
- **Локальные бэкапы:** `..\backups\KolbidjonPlugin_backup_YYYY-MM-DD.zip`.
- **Основная клиентская сборка под серверы (Modrinth):** `C:\Users\haffkin\AppData\Roaming\ModrinthApp\profiles\Fabulously Optimized (1)\` (моды, ресурспаки в `resourcepacks\`, `options.txt`, скриншоты в `screenshots\`).
- **Основной сервер (продакшн):** `nsk1.joinserver.xyz:25666` (Paper 26.2). Старый сервер `hi4.qwertyx.host:27696` и тестовый `x1.qwertyx.host:26923` больше не основные.

---

## 4. Ограничения и особенности Paper 26.2

- **Блоки:** `minecraft:chain` переименован в MC 26.2 — использовать `minecraft:iron_bars` и безопасный фоллбэк `safeBlockData`.
- **Стеклянные панели:** при установке с `applyPhysics=false` явно задавать направления `[north=true,south=true]` / `[east=true,west=true]`, иначе панели рендерятся тонкими столбиками.
- **`server.properties`:** поле `resource-pack-prompt` должно быть валидным JSON-компонентом.
- **Текстуры ресурспака:** все кастомные предметы в `KolbidjonResourcePack` должны быть строго **16×16** пикселей (носимые комплекты брони — **64×32**).
- **GUI-меню:** всегда использовать собственный `InventoryHolder` и перехватывать `InventoryClickEvent` + `InventoryDragEvent`, не полагаться только на строку заголовка.

---

## 5. Продуктовые правила и ограничения

- **Религии:** никаких ударов молнией, жёсткого урона и спама Рамаданом/Ифтаром игрокам, которые не выбрали Ислам.
- **Умный ИИ мобов (`SmartMobAiModule`):** не добавлять выламывание деревянных дверей и усиление криперов; сохранять мгновенное переключение `/kolbidjon mobai on|off`.
- **Постройки мира:** игроки могут свободно ломать блоки в постройках без наказаний и «греха».
- **Обратная совместимость:** старые команды (`/sultan`) и старые города в `config.yml` должны мигрировать автоматически без потери данных.

---

## 6. Безопасность и деплой

- **Секреты:** никогда не хардкодить `ai.api_key`, пароли SFTP/RCON/SSH в `.java` файлах, локальном `config.yml` или git-коммитах.
- **Удалённый конфиг:** при деплое на `nsk1.joinserver.xyz` **никогда не перезаписывать** `plugins/KolbidjonPlugin/config.yml` (там хранятся `ai.api_key` и данные городов игроков).
- **Перезапуск:** перед рестартом проверять онлайн через RCON `list`; если игроки на сервере — **никогда не перезапускать мгновенно**, а запускать обратный отсчёт за **3 минуты с обязательным указанием причины** (`/kolbidjon restart 3m <причина>`, например `/kolbidjon restart 3m Фикс ключей Дворцов испытаний`), с регулярными напоминаниями в чат (`3 мин`, `2 мин`, `1 мин`, `30 сек`, `10 сек`) и кликабельным голосованием игроков (`/rvote delay` — перенести +5 мин, `/rvote cancel` — отменить).
- **Git (обязательно после каждой задачи):** после прохождения тестов и проверки отсутствия секретов делать **подробный коммит строго на русском языке** (русский заголовок + развёрнутое русское описание в теле коммита: что добавилось, что и как сделано, какие тесты пройдены) и **сразу пушить в `origin main`** как репозиторий плагина (`haffkiin/KolbidjonPlugin`, `WinterWorldPlugin`, `KolbidjonBeesPlugin`, `KolbidjonLimboPlugin`), так и `..\site\` (GitHub Pages `haffkiin/novi-svet`). Пуш разрешён и обязателен после каждого обновления.
