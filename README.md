# KolbidjonPlugin

Плагин для Purpur 26.2: Султанат, четыре пути персонажа, ИИ-НПС, климат/броня, тайны мира.

## Сборка

Нужны JDK 25 и API Purpur 26.2 (`purpur-api-26.2.jar` + его зависимости: Guava, Gson и JetBrains annotations). API 26.2 скомпилирован под class version 69, поэтому JDK 21 его уже не читает.

```powershell
$env:PURPUR_API = "C:\path\to\purpur-api-26.2.jar"
$root = $PSScriptRoot
Remove-Item "$root\target\classes" -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory "$root\target\classes" -Force | Out-Null
$files = Get-ChildItem "$root\src\main\java" -Recurse -Filter *.java | ForEach-Object { $_.FullName }
javac -encoding UTF-8 --release 21 -proc:none -cp "$env:PURPUR_API" -d "$root\target\classes" $files
Copy-Item "$root\src\main\resources\*" "$root\target\classes\" -Recurse -Force
Push-Location "$root\target\classes"
jar --create --file "$root\KolbidjonPlugin.jar" .
Pop-Location
```

Без API и его зависимостей сборка не воспроизводится: в репозитории нет бинарных зависимостей.

## Локальные проверки

Из корня репозитория запусти (укажи свои пути к JDK 25, API и зависимостям Purpur):

```powershell
.\scripts\check-local.ps1 -JavaHome 'C:\path\to\jdk-25' -Dependencies @('C:\local-purpur\libraries', 'C:\path\to\extra-libs')
```

Скрипт собирает плагин, запускает все `*Check.java` и пишет JAR в отдельный каталог `target/local-qa/`. Он не запускает Minecraft, не удаляет старые сборки и ничего не выкладывает. Проверка в игре проводится отдельно на копии мира. Сценарии и границы текущего прогона: [отчёт о проверке](docs/system-audit.md). Для проверки отказов ИИ добавь -NpcLoopback: скрипт поднимет только локальную заглушку, без реального ключа.

Игровые роли: [баланс путей](docs/balance.md). Истории NPC и новые маршруты: [лор мира](docs/lore.md).

## Деплой

1. Сделать бэкап `plugins/KolbidjonPlugin/` и мира.
2. Собрать jar и проверить его на локальном Purpur 26.2 (загрузка без `ERROR`).
3. Загрузить `KolbidjonPlugin.jar` в `plugins/` на сервере.
4. Перезапускать только при 0 игроков (или в согласованное окно).
5. После рестарта проверить `latest.log`, `/plugins`, `/sultan info`, `config-version: 2`.

## Права

- `kolbidjon.admin` — административные команды (по умолчанию OP).
- `kolbidjon.city.admin` — управление любым Султанатом в обход ролей.
- `kolbidjon.moderator` — модераторские действия.

## Конфиг

- `config.yml` — настройки (не состояние): `config-version`, `sultanate.*`, `religion.*`, `mystery.starfall.*`, `ai.*`.
- Новые ключи добавляются при старте через `registerConfigDefaults()`.
- Запись конфига атомарная (`config.yml.tmp` → `config.yml`).
- `ai.api_key` можно не хранить в файле: используйте переменную окружения `KOLBIDJON_AI_KEY`.

## Что дальше

- Вынести состояние (`cities`, `scores`, `discoveries*`) из `config.yml` в `data.yml`.
- Инкрементальный учёт кроватей и кэш `findCityNear`.
- Ежедневные/недельные контракты, кодекс первооткрывателя, сезонный слой Нового года.
