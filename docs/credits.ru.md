# Авторы и источники

[English](credits.md) · Русский

Что в Incoming сделано другими и под какой лицензией. Автор самого мода — ZentixUA, [GPL-3.0-only](../LICENSE).

## В jar

| Файл | Источник | Автор | Лицензия |
|---|---|---|---|
| Звуки: `sounds/*.ogg` | записи из [списка авторов звуков](../SOUND-CREDITS.md) и собственный синтез | указаны там | CC0 1.0, CC BY 4.0 или общественное достояние, указано у каждой записи |
| Огненный шар: `textures/fx/particle/fireball_*.png`, `fireballv_*.png` | отрисован из симуляции [Gasoline Explosion](https://jangafx.com/software/embergen/download/free-vdb-animations/) | JangaFX | CC0 |
| Пламя: `textures/fx/particle/flame_*.png`, `flamev_*.png` | отрисовано из симуляции [Small Campfire](https://jangafx.com/software/embergen/download/free-vdb-animations/) | JangaFX | CC0 |
| Поверхность ядерного шара: `textures/fx/nukeball.png` | собственная симуляция газа в Blender, скрипт [`bake.py`](../tools/bake_fx/bake.py) | ZentixUA | GPL-3.0-only |
| Остальные текстуры, модели оружия и блоков | собственные, сделаны скриптами `tools/gen_*.py` | ZentixUA | GPL-3.0-only |
| Погасшие лампы: `models/block/unlit_*.json`, `blockstates/unlit_*.json` | получены из моделей и состояний блоков Minecraft; текстуры не скопированы | Mojang Studios | условия Minecraft ([примечание](../mod/src/main/resources/META-INF/ASSET-NOTICES.txt)) |
| FastNoiseLite, в коде | [FastNoiseLite](https://github.com/Auburn/FastNoiseLite) | Джордан Пек и участники | MIT |
| sable-companion, вложенный jar | [sable-companion](https://github.com/ryanhcode/sable-companion) | RyanHCode и Ocelot | MIT |

Как по шагам сделаны огненный шар и пламя: [заметки об источниках](../tools/bake_fx/SOURCES.md) (на английском).

## На картинках

Картинок со страниц магазинов, из README и руководства в jar нет. На них видны эти карты:

| Карта | Автор | Где видна |
|---|---|---|
| [Project Zearth](https://project-zearth.com) | команда Project Zearth | удар по заводу и его последствия, пуски с полосы, ПВО, карта наведения |
| [City of Newisle](https://www.planetminecraft.com/project/city-of-newisle-v-07032015-solo-modern-build/) | Blip Noir | ядерный удар в сумерках |

Подпись на баннере набрана шрифтом Barlow Condensed (SIL Open Font License 1.1).
