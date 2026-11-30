# KolbidjonPlugin

Плагин для Purpur 26.2: Султанат, три пути веры, ИИ-НПС, климат/броня, тайны мира.

## Сборка

Нужны JDK 21+ и API Purpur/Paper 26.2 (`paper-api`).

```powershell
$env:PAPER_API = "C:\path\to\paper-api.jar"
$root = $PSScriptRoot
Remove-Item "$root\target\classes" -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory "$root\target\classes" -Force | Out-Null
$files = Get-ChildItem "$root\src\main\java" -Recurse -Filter *.java | ForEach-Object { $_.FullName }
javac -encoding UTF-8 --release 21 -proc:none -cp $env:PAPER_API -d "$root\target\classes" $files
Copy-Item "$root\src\main\resources\*" "$root\target\classes\" -Recurse -Force
Push-Location "$root\target\classes"
jar --create --file "$root\KolbidjonPlugin.jar" .
Pop-Location
```

Без `$env:PAPER_API` сборка не воспроизводится: в репозитории нет бинарной зависимости.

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
- Полноценный нейтральный старт веры вместо 30-минутного grace-периода.
- Инкрементальный учёт кроватей и кэш `findCityNear`.
- Ежедневные/недельные контракты, кодекс первооткрывателя, сезонный слой Нового года.
