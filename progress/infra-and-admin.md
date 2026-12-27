# Прогресс: Инфраструктура, Рестарт с голосованием, Лимбо-мост и Админ-инструменты

Последнее обновление: **2026-12-27**  
Модули: `ServerTransferModule.java`, `VanishModule.java`, `ActionBarManager.java`, `KolbidjonPlugin.java`  
Тесты: `ServerTransferCheck`, `VanishCheck`, `Wave12UxAndFixesCheck`

---

## Актуальное состояние
- **Безопасный рестарт и голосование игроков (`ServerTransferModule`, 2026-12-12 → 2026-12-16):**
  - Команды `/kolbidjon restart [секунды|3m|now|cancel|status]` и `/limbo` (`/games` — открыто для всех игроков).
  - **Стандартный отсчёт при онлайне — 3 минуты** (`DEFAULT_ONLINE_RESTART_SECONDS = 180`), `BossBar`, `Title`, звуки, сохранение миров и бесшовный переброс (`player.transfer`) на `hi4.qwertyx.host:27696`.
  - **Голосование игроков `/rvote <delay|cancel>` (2026-12-16):** алиасы `/restartvote`, `/перенести`, `/отменарестарта`, `/kolbidjon restart vote <delay|cancel>` + кликабельные кнопки `[⏳ Перенести +5 мин]` и `[✖ Отменить рестарт]` прямо в чате во время отсчёта. Простое большинство `(online / 2) + 1`, до 3 переносов по `+5 мин`.
  - **Авторестарт по расписанию (05:00 МСК):** защита от двойного рестарта (`last-triggered-slot` сохраняется в `config.yml` + минимальный аптайм 2 мин).
  - **CrashGuard:** мониторинг TPS (`< 4.0`) + страховка в `onDisable()`.
  - **Межсерверный чат (`nsk1 ↔ hi4`) и обратный Heartbeat:** асинхронно поверх `PaperServerListPingEvent` (без доп. портов и без нагрузки на ОЗУ).
- **100% стелс-ваниш (`VanishModule`, 2026-12-12):**
  - `/vanish` (`/v`, `/ваниш`, `/sv`): скрытие из мира, Tab-листа, `PaperServerListPingEvent` и Tab-дополнения; фейковый вход/выход, тихие сундуки (read-only), отмена плит/сенсоров/ачивок/смертей, без полёта и неуязвимости.
- **Приоритетный `ActionBarManager`:** уровни `CLIMATE < AMBIENT < EVENT < ALERT` — фоновый климат не перетирает сообщения городов, карты межевания и событий.
- **Инфраструктура `nsk1`:** Paper `26.2-135`, Voxy LOD (`256` чанков, `concurrency: 4`), Simple Voice Chat (`port=-1`), **`CustomDiscs SVC v2.7.1` + `PacketEvents v2.15.1`** (кастомные музыкальные пластинки с 3D-звуком, радиусом `/cd distance`, ссылками YouTube/SoundCloud и 5 предзагруженными MP3-треками в `plugins/CustomDiscs/musicdata/`: `superearth.mp3`, `russia.mp3`, `ukraine.mp3`, `arab.mp3`, `jewish.mp3`), ImageFrame, JEIRecipeFix, Chunky, пиксель-арт `server-icon.png` (64×64).
