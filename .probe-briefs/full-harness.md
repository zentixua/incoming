# Executor task: smoke-probe-harness (stage 0 and the gate run of the smoke and dust matter probe, Incoming)

You own the probe's measurement and the videos for Artem, on branch `claude/smoke-probe-harness` with a draft PR to
main that never merges. A second executor (smoke-probe-core) builds the probe renderer in parallel on
`claude/smoke-probe-core`; you run the gates on it when its slice is ready (watch its PR; merge its branch into yours
to test). Do not edit its files.

## Your work, in this order
1. Fixed scenes and cameras for every slice scene in the shared part (devtest scenario + client scenario tooling that
   exists: tools/client_scenario.sh, tools/sandbox.sh, tools/dev_client.sh; skill incoming:client-runs), each with the
   camera classes 2-30 m incl. inside the dust, 90 m, 300 m, 1 km and a 180 deg turn, repeatable by seed.
2. Metrics as scripts (uv run, PEP 723): temporal noise (> 8 levels per second, whole screen and far band, stated),
   convergence after a 180 deg turn, Grad cap width/density at 20 s from 500 m against the exact closed form, handoff
   column optical depth continuity, indoor tau behind closed door/glass and open-door fill time vs the box model,
   seek/late-join equals live (frame difference after 0.5 s), cost vs strike count from the probe stats line, near
   grid share. Fix the share-in-grid threshold with its reason (the 25.10 lesson).
3. The 3.15.2 baseline (origin/main) on the same scenes and cameras: look metrics on cloud llvmpipe; record what needs
   the laptop GPU for cost.
4. Verify the claim "crater dust gone in 15-30 s" with frames and a number.
5. Gas-occupancy reference map for the house and crater scenes (which faces hold gas), so the core's occupancy can
   be checked.
6. When the core's slice is ready: run every gate on it, a table of numbers, pass/fail, against 3.15.2.
7. Videos for Artem: a few Flashback replay clips of the key scenes (raid from inside and 1 km, Shahed-136 at the
   house with doors/glass/broken wall, cruise missile handoff, close range inside the dust, 1 Mt haze far), side by
   side «3.15.2 / проба», same camera, near-source quality, numbered files with a one-page Russian legend in plain
   words. The clips must not contain old defects that could be mistaken for the technique (check jitter by frame
   measure first). One batch. Commit nothing heavy: upload the clips
   and legend as assets of a DRAFT GitHub release named `smoke-probe-clips` (drafts are visible only to the repo
   owner; never publish it) and link it in the PR. A clip that needs the laptop goes under "Needs the laptop".
8. Independent review round (fresh subagent, diff only), then DONE with the gate table, the clips and "Needs the
   laptop" (GPU cost bench, Iris+Voxy frames, AMD check, iGPU LOW).

# Smoke and dust matter probe (Incoming): shared part of both briefs

## Goal (Artem, owner, 13.12.2026, his words)
«хочу вылечить не заплатками, а самим устройством, архитектурой». He agreed the design below as the interim proposal
and asked for the probe: «договорились, фиксируйте… Давайте пробу… Но пусть норм сделают. Пробу мне покажете на паре
видосах с реплея нужных». «Не считай мне сколько это займет… делаем сразу»: no time estimates, no stretching, work
straight through. FPS: no hard minimum; cost must be justified by what is on screen and properly optimized
(«никому не нужен мод где высокий ФПС и плохая картинка, и никому не нужен где низкий ФПС но классная картинка»).

The probe is a technical vertical slice with a go/no-go gate («проба с решением да/нет»): stages 0-2 of the agreed
design, judged against its gates. After it Artem says yes or no and what to adjust.

## The agreed design
Appendix A is the agreed design text (Russian, v3, already through two independent design reviews; review-2's
"Changes, ranked" are all accepted and folded in). Appendix B is review-2, Appendix C the evidence. Read all three in
full before anything. Summary: Lagrangian puffs are the only time-integrated state (motion from observer-independent
inputs only: wind law, time, terrain heights at a fixed resolution; never client-loaded chunks or block collision);
near-eye block-aware 3D clipmap (1/2/4 m, +-64/128/256 m) filled on the GPU (layered rendering into 3D texture slices),
gas occupancy from collision faces + block tags, closed-form box-model rooms at block resolution (indoor concentration
= outdoor at the openings convolved with exp(-t*Q/V), NIST CFAST two-zone precedent), clipmap carries low-frequency
mass and occupancy only, detail from puffs and world-space advected noise, smooth reconstruction (never raw trilinear
cells within 30 m); far: froxel injection with exact per-slice integrals (erf along depth) + closed-form 2.5D haze
(<= 2 ms); young cloud stays shaped/baked and keeps today's wall mask until it hands over by resolvability over 2-5 s,
mass-conserving; puffs split when growing, merge when old, with a size and step budget; one march renderer, no hard
caps that change the look; deterministic for late join / Flashback seek / hidden time (docs/design/time.md).

## History that must not repeat (three failed grid attempts)
- #350 / cc865acc3 (20.10, shipped 3.5.0): 64^3 cascades 2/8/32 m filled from all blobs every frame -> Artem saw
  squares (21.10).
- 987fa4538 (25.10): admitted a clump only where its cascade resolves it -> almost nothing entered, grid empty,
  deleted as dead code in #853 (02.12).
- E0 / 9bd5a1e64 (29.11): tested with that guard OFF; all 27 cases failed at 500 m (Grad cap width x3.4-3.6).
- Voxel cubes rejected 01.12 (a31c12966).
Lesson: cells fine enough AND enough visible matter actually in the grid. The gate measures the share of visible
optical depth carried by the near grid.

## Scope: stages 0-2 only
0. Harness + occupancy: fixed scenes and cameras, metrics, 3.15.2 baseline on the same scenes, verify the claim
   "crater dust gone in 15-30 s", gas-occupancy map.
1. Minimal renderer core the slice needs (one march, light, temporal resolve, closed-form haze). Not polished.
2. End-to-end slice, cost spike FIRST (clipmap fill + froxel injection + march), then the slice scenes.
Slice scenes (each from 2-30 m incl. inside the dust, 90 m, 300 m, 1 km with a camera turn; vanilla, and Iris+Voxy
at the laptop step): cruise missile handoff; Shahed-136 hitting a house: open door, closed door, glass, then a broken
wall; B-2 bunker-buster crater; a town above a lower meadow; long fuel-fire plume; 300-strike raid seen from inside,
500 m and 1 km; 15 kt and 1 Mt haze from 4 and 20 km; Create Aeronautics craft in fast flight (30-60 m/s) through the
smoke; Flashback seek + export; late join.

## Gates (v3 "Ворота пробы"), all numbers measured against 3.15.2 on the same scenes
- Handoff: no jump, column optical depth continuous within +-5 %.
- Far: Grad cap at 20 s from 500 m, width and density within +-10 % of the exact (the test the 29.11 grid failed).
- Share in grid: in the near scenes the near grid carries a stated share of visible optical depth (number fixed at
  stage 0 with its reason).
- Close: from inside the dust and 2-30 m no squares and no grey noise.
- Walls: behind a closed door and glass, indoor tau across the room < 0.02 (visibility drops < 2 %); through an open
  door the room fills to half the outdoor concentration in the box-model time, then airs out; no matter inside
  blocks; the crater fills to the bottom; in fast flight no smoke through walls, no pops.
- Flicker: static camera, < 0.5 % of far-band pixels change by more than 8 levels per second (07.12 baseline: 1.4 %
  whole screen, 3.9-4.8 % far band); after a 180 deg turn clean within 0.25 s.
- One state: seek and late join show the same picture as live within 0.5 s.
- Cost (RTX 4060 laptop 2560x1600): 1 strike <= 2 ms, 300-strike raid inside <= 10 ms, 1 Mt from 20 km <= 6 ms,
  idle <= 0.3 ms, haze <= 2 ms, client CPU <= 1 ms, VRAM <= 200 MB; LOW preset absolute on real low-end hardware
  (raid <= 16 ms, strike <= 4 ms at 1080p); plus CPU worker time and MB uploaded per frame; AMD shader register and
  scratch budget via tools/amd_shader_check.py. Cost is decided only on real GPUs; cloud llvmpipe decides function and
  look metrics, never cost.
- Kill rule: if the cost, far-look or share-in-grid gate fails after one revision, stop and report with the data.

## Shared contract between the two executors (core and harness)
- Branches off origin/main: core `claude/smoke-probe-core`, harness `claude/smoke-probe-harness`. The harness rebases
  or merges the core branch into its own when it needs the probe; the core never edits harness files and the harness
  never edits core files (src/main client smoke code is core's; tools/, src/devtest scenes and metrics are harness's).
- Probe switch: client-side, default OFF, JVM property `-Dincoming.smokeProbe=true` (core may add a live dev toggle and
  documents it in its PR). With it off, the game looks and behaves exactly as main; nothing outside the switch changes.
- Stats line: with the probe on, the core logs once a second
  `[smoke-probe] t=<s> puffs=<n> nearShare=<0..1> clipmapFillMs=<gpu> froxelMs=<gpu> marchMs=<gpu> hazeMs=<gpu>
  cpuMs=<worker> uploadKB=<per frame> vramMB=<n>` (GPU times from timer queries; nearShare = share of visible optical
  depth along screen rays carried by the near clipmap, averaged over the frame). The harness parses it.
- Both post milestones as PR comments; the lead (the project thread) follows the PRs.

## Limits
- Branch and draft PRs only. Nothing merges to main, no release, no pack, server or world change. Old smoke code
  stays (the probe sits beside it) until Artem's yes after the probe.
- Laptop RTX 4060 is down now (firmware Xid 62, needs Artem's reboot). He approved a GPU bench there at the gate once
  it works (laptop_job.sh --gpu --wait). Do every cloud step first; list what needs the laptop under "Needs the
  laptop" in the DONE comment; the lead arranges it.
- Game terms in all text (Minecraft blocks, mobs, player characters). Never change look or behaviour outside the probe
  switch. Open the area rule (.claude/rules/<area>.md, by its paths:) before editing a file in its area.
- Review: one independent review round by a fresh subagent given only the diff, before you report DONE.

# Appendix A: agreed design v3 (Russian)

# Дым и пыль: проблемы, корни и новое устройство
 · 
Статус: принято как промежуточное предложение (Артём, 13.12). Делаем пробу (этапы 0–2) сразу, без растягивания. После проб Артём решает «да / нет» и что поправить. Пробу показываем видео с повтора на нужных сценах.
Почти два десятка твоих жалоб на дым, пыль и мглу с октября по декабрь сводятся к четырём корням в устройстве, а не к отдельным ошибкам. Главный: дым у нас нарисованная фигура при каждом ударе, а не вещество, которое живёт в мире и знает о блоках. Предлагаем одно вещество для всего долгоживущего дыма и пыли, заданную форму только для молодого облака в первые секунды и одну отрисовку. Начинаем не с переезда, а с пробы на самых трудных сценах, с заранее записанными числами «прошло / не прошло» и твоим решением «да / нет» после неё.
Это версия 3. Документ прошёл два независимых ревью в роли очень опытного разработчика игр. Первое поменяло носитель вещества, критерий передачи и порядок работы. Второе (финальное) одобрило направление с правками: исправило историю прошлых попыток с сеткой, уточнило, где живёт «память» дыма, как рисовать дым вдали и что проверять в пробе. Всё внесено, список в конце. Решать тебе.
## Как такое проектируют
Крупную систему в студиях переделывают по одному порядку: сначала проблема, потом решение. Мы прошли шаги 1–4, шаги 5–6 начинаются после твоего решения.

Проблемы глазами игрока. Что не так и почему мешает, на твоих примерах.

Корни. Двадцать симптомов обычно сводятся к трём-четырём причинам в устройстве. Лечат корни, а не симптомы.

Требования. Что новое устройство обязано уметь и сколько оно может стоить, числами.

Варианты. Несколько способов с тем, что каждый закрывает, чего стоит и чем рискует. Рекомендуем один, выбираешь ты. Независимое ревью до выбора.

Проба с решением «да / нет». Кусок на самых трудных сценах, видео и цифры до большой работы. В индустрии это называют «технический вертикальный срез» с воротами «идём / не идём».

Переезд по этапам. Новое заменяет старое целиком, а не живёт рядом с ним.
## Проблемы глазами игрока
Список собран из твоих сообщений, отчётов по играм и разборов с октября. Поправь: что лишнее, что забыто. Корни К1–К4 описаны в следующем разделе.
Когда
Что ты видел
Корень
13.12
Дым не затекает в двери и не заполняет комнаты, его только прячут под крышей. Пыль в воронке сдувает за 15–30 с вместо 1–2 минут (со слов разговора, проверим в пробе)
К1, К2
12.12
Нет ножки, только поднимающееся облако. Облако слишком чёрное. Пыль от фронта должна подниматься постепенно и дольше
К2, К4
10.12
Низкая мгла над лугом исчезает за 3–4 с, на съёмках держится 1–2 минуты (частично исправлено в 3.15.2)
К2
10.12
Зерно в дыму сразу после поворота камеры, через пару секунд гладко
К3
08.12
Пыль висит плитой: плоское дно в двух блоках над лугом, ровный срез сквозь кроны, прямая стена сверху
К1
08.12
В точке удара тёмный зернистый «комок», «как будто забыли обновить один из видов дыма»
К2, К3
08.12
Шлейфы пуска рваные: кольца и бусины
К3
07.12
Дым проходит сквозь дома и холмы
К1
07.12
Ядерная пыль открывает землю «провалами» ровными ступеньками
К1
07.12
Пыль после бетонобойных: внутри серый шум, ниже Y 60 её нет, воронка пустая
К1, К3
07.12
Много ядерок по карте: часть грибов не рисуется, видна только с приближением
К3
07.12
Ядерная пыль мерцает вдали, над водой рваные края
К3
30.11
Сотня «реалистичных» столбов над городом может выглядеть навязчиво
цель
29.11
Клубы дёргаются и переставляются каждые ~0,1 с, непрозрачные, пыль пропадает разом
К3
29.11
Мгла на уровне глаз с ровной линией: ножка гриба обрезана у земли
К1
22.11
Стена пыли ядерки ехала одной массой вместе с фронтом и «кипела»
К1
10.11
Гриб 500 кт скрыт первые 10–20 с: дым пожаров появляется сразу на полную высоту
К1, К4
08.11
Ядерная мгла мерцает ячейками
К3
25.10
Удар по городу чище, чем в жизни: от разрушенного мало пыли
К1
21.10
Дым «сеткой», появляется сразу квадратом
первая сетка (ниже)
окт.–дек.
Время жизни дыма качалось: 34–60 минут, потом 30 с, потом 4–5 минут по съёмкам
К4
Часть из этого уже починена заплатками (стена пыли, мгла у глаз, воронка бетонобойных, грибы, мгла над лугом). Но симптомы возвращались в другом месте, поэтому они в списке: это следы тех же корней. Жалоба 18.10 на факел ракеты убрана: это смена вида полёта на границе прорисовки, а не дым.
## Четыре корня
Каждый корень проверен по нынешнему коду (выпуск 3.15.2) и отчётам разборов, а не выведен на словах. Ссылки на код и отчёты для команды лежат в файлах проекта (reports/smoke-design-1213: evidence.md, review-1.md, review-2.md).
### К1. Дым — нарисованная фигура, а не вещество в мире
Облако каждого удара собрано из готовых фигур: шапка, ножка, «юбка» у земли, слой пыли. Фигура появляется сразу целиком и живёт по своему расписанию, а мир в её жизни почти не участвует.

Стены. С 3.15.2 рядом с игроком (в кубе примерно 96 × 64 × 96 блоков) дым прячут там, где нет неба, и пускают на 3 блока вглубь проёма. Вещество при этом никуда не перетекает: спрятанное просто исчезает. Дальше этого куба дым не обтекает дома и холмы и виден по ту сторону холма. И сама проверка «есть ли небо» не та: для неба стекло и закрытая дверь прозрачны, так что даже идеальная маска по небу не отличит закрытую дверь от открытой.

Земля. Каждая часть видит мир через свою грубую копию: пыль обычного удара — сетка 15 × 15 точек на облако, ядерная пыль — клетки по 4–32 м, материал под ней — клетки по 64 м. Отсюда плиты с плоским дном, ступеньки и «провалы».

Течение. Пыль идёт по рельефу набором отдельных правил: не круче 45°, не выше двух толщин слоя, высоту берут как «третью снизу из 13 точек». Обтекать препятствие она не умеет вовсе.

Причина. Пыль от разбитого материала есть, но только у точки удара (дроблёный материал и обрушения). Блоки, сломанные волной дальше, пыли почти не дают. Дым пожаров ядерки вставал сразу на полную высоту.
Объясняет: дым сквозь дома и холмы, пустые комнаты, плиту над лугом, ступеньки ядерной пыли, пустую воронку, чистый город.
### К2. Одно явление разбито на много отдельных моделей
Дым и пыль рисуют больше десятка отдельных систем: облако удара, прочий дым «строками», запасной режим лентами, мелкие клубы, пыль от волны, юбка у воронки, пыль обрушения, дым горящего топлива, облако пуска, ядерная мгла, гриб, ядерная стена пыли, дым огненного шторма, вода. У каждой свои законы, свои края и свои числа, а между ними швы.
Живой пример: ядерная мгла, ядерная стена пыли и низкая пыль обычного удара — три системы для одного явления «пыль у земли». У каждой своя копия земли и своё сглаживание во времени, поэтому они мерцают и обрываются по-разному.
Есть и обратная сторона. Исчезающую мглу 10.12 давали две несогласованные модели пыли; в 3.15.2 одну убрали, и это помогло. Значит, часть К2 можно лечить и в нынешнем устройстве, по одной склейке за раз. Но склеек больше десятка, и каждая — отдельная работа.
Объясняет: исчезающую мглу, «комок» в точке удара, пропавшую ножку. Каждая жалоба чинится в одной системе, а соседняя остаётся как была.
### К3. Картинку держат переключатели в отрисовке, а их — дорогая точка
Чтобы всё это рисовалось быстро, отрисовка переключается между режимами: точный луч для крупных облаков, экранная сетка для остальных, отдельная «досечка» деталей, упрощение при нехватке времени кадра, запасной режим лентами. В кадре с ядерным веществом всё переходит в другой режим. Есть и жёсткие пределы: готовятся не больше 128 облаков, обновляются 16 за кадр, рисуются не больше 4 грибов и 16 источников ядерной пыли. Каждое переключение и каждый предел — шов, который игрок может поймать: зерно после поворота, мерцание вдали, грибы, которые видно только с приближением, клубы, которые переставляются.
Почему переключатели вообще понадобились: в каждой точке луча видеокарта заново складывает все фигуры облака с шумом. Это очень тяжело. 100 ударов на ноутбуке даже на самом грубом уровне стоят 14,5 / 25 / 28 мс кадра (снаружи / на краю / внутри), а на высоком качестве дыму отведено 8 мс. Режимы, пределы и экономия появились от этой цены, а уже они дают швы. Лекарство — заранее раскладывать вещество в объёмные текстуры: рядом с игроком — в сетку у блоков, вдали — в экранную сетку, где вклад каждого облачка в каждый слой посчитан точно. Тогда точка луча стоит одно чтение, сколько бы ударов ни наложилось.
### К4. Приёмка на глаз на одной сцене
Исправление принимали на глаз, на одной сцене и одной камере. Ничего не мерило зерно, мерцание, время до чистой картинки после поворота, рост цены от числа ударов и то, что все игроки видят одно и то же. Поэтому исправленное в одном месте всплывало в другом, а время жизни дыма качалось 34–60 минут → 30 с → 4–5 минут. Это лечится не устройством, а набором сцен с числами, который мы строим первым.
## Что уже пробовали с сеткой и почему не вышло
Сетку вокруг игрока пробовали трижды. Это главный урок для нового устройства.

21.10 (выпуск 3.5.0). Сетка вокруг игрока, клетки 2, 8 и 32 м, в неё каждый кадр клали все облака. Ты увидел это сразу: «дым сеткой, появляется квадратом».

25.10. В сетку стали пускать только то, что она достаточно мелкая различить. Почти ничего не попадало: с 3.5.0 в неё не вошло ни одного облака, и 02.12 её удалили как пустую.

29.11, проверка. А если пустить всё? С 500 м провалились все 27 сцен: шапка Града на 20-й секунде становилась в 3,4–3,6 раза шире и почти прозрачной (плотность в столбе 3 % от нужной). Кубики на блоках (01.12) тоже отвергли.
Вывод из двух частей. Клетки должны быть достаточно мелкими для того, что в них кладут, и при этом туда должна попадать заметная доля видимого дыма. Первая попытка нарушила первое, вторая второе. Поэтому в новом устройстве сетка есть только у игрока и мелкая, хранит только плавную массу и стены, а детали рисуют сами облачка и шум, который едет вместе с веществом. Сырых клеток ближе 30 м на экране не видно. А в пробе мы меряем, какую долю видимого дыма сетка реально несёт.
## Что не доказано

Пыль в воронке за 15–30 с. Из разговора, не проверено. Проверим в первом шаге пробы на 3.15.2. Если не подтвердится, К1 и К2 не меняются.

Цена. Числа ниже — расчёт и оценки, не замер. Решаются только замером на видеокарте.

Шов передачи и доля дыма в сетке. Покажет только проба, поэтому они в ней первыми.
## Требования к новому устройству
Это твои пункты «цель и рамки». Поправь или скажи «да».
Что видит игрок

Дым и пыль — вещество в мире там, где ты это видишь. Вблизи (примерно до 200–250 м): стена, закрытая дверь и стекло держат; открытая дверь, окно без стекла, забор и листва пропускают. Комната, воронка, улица заполняются и потом проветриваются. Сломал стену — путь открылся. Дальше дым идёт по рельефу и не лезет сквозь холмы, но без поблочного затекания: его оттуда не видно.

Рождается от причины. Появляется там и тогда, где действует причина: фронт прошёл — пыль поднялась, дальше её несёт поток. Исчезает только оседая и рассеиваясь, никогда не готовой фигурой и не разом.

Одни законы везде. Шахед-136, Ланцет, Град, крылатая ракета, бетонобойная бомба, ядерный взрыв, вода; рядом и за километры. Вдали меньше деталей, поведение то же.

Без швов. Нет мерцания, зерна при повороте, плит, ступенек, квадратов, пропадающих облаков. Без шейдеров, с шейдерами и с дальней прорисовкой Voxy.

Как на лучших съёмках. Размеры, время жизни и цвет из реальных данных. Вспышка, огонь и огненный шар обычных ударов остаются запечёнными, как в играх; огненный шар ядерки остаётся своим объёмом.

Одно состояние для всех. Что в воздухе, зависит только от ударов, блоков и времени. Игрок рядом, зашедший позже, повтор Flashback и вернувшийся в окно игры видят одно и то же; пропущенное догоняется за полсекунды.

Цена по тому, что видно. Удары, которых не видно, почти ничего не стоят; налёт не меняет вид дыма, только плавно убавляет детали.

Нынешние победы не теряем. Стены, дно воронки, отсутствие плиты, стекло, вода, шейдеры, Flashback, пропущенное время: всё, что уже починено, становится проверками нового пути.
Рамки (предлагаем)

FPS. Жёсткого минимума нет. Цена должна быть оправдана тем, что на экране, и нормально оптимизирована: не нужен ни мод с высоким FPS и плохой картинкой, ни мод с низким FPS и классной картинкой. Чтобы это можно было проверить, ставим числа.

Ноутбук (RTX 4060, 2560×1600, высокое качество): один удар рядом — до 2 мс видеокарты; налёт 300 ударов изнутри и снаружи — до 10 мс (сейчас 100 ударов — 14,5–28 мс); мгла 1 Мт с 20 км — до 2 мс; дыма не видно — до 0,3 мс; игровой поток — до 1 мс кадра; память видеокарты — до 200 МБ.

Слабая встроенная видеокарта (1080p, низкое качество): налёт — до 16 мс, один удар — до 4 мс. Законы те же, детали мягче. Меряем на настоящем железе, не на программной видеокарте облака.

Числа ставим один раз и потом держим.

Не делаем. Полную симуляцию газа огненного шара; дым от обычного ванильного огня (зона ванили и других модов); отдельные режимы «реализм» и «аркада»; одну сетку клеток на весь район удара (см. историю выше).
## Варианты устройства
### А. Дорабатывать нынешнее, по склейке за раз
Фигуры остаются. Каждую жалобу чиним в своей системе и склеиваем соседние, как сделали с пылью волны в 3.15.2.

Закрывает: отдельные симптомы и часть К2.

Не закрывает: комнаты и двери (К1) и цену точки (К3). Дым всё ещё не течёт в комнату, налёт всё ещё дорогой.

Цена: малая на каждом шаге, но шагов больше десятка. Это путь, которым мы шли с октября.
### Б. Только новая отрисовка
Одно правило для фигур, один луч, одна экранная сетка вместо режимов. Это прошлый черновик объёмного дыма (оценка там была около 46 рабочих дней).

Закрывает: часть швов К3 и часть К2.

Не закрывает: К1 (вещество всё ещё не знает о блоках) и причину цены: фигуры по-прежнему складываются в каждой точке луча.

Цена: средняя. Ядро отрисовки из Б всё равно нужно варианту В, поэтому эта работа не пропадает.
### В. Облачка вещества + сетка у игрока + мгла вдали + форма молодого облака (рекомендуем)

Вещество — облачка, и только у них есть память. Всё, что живёт дольше молодого облака, — множество мягких облачков: у каждого масса сажи и пыли разной крупности, размер и возраст. Ветер несёт, тёплые поднимаются, тяжёлые оседают; растущие делятся, старые сливаются. Движение облачков зависит только от того, что одинаково у всех игроков: ветер, время, высота рельефа. Всё остальное (сетка у игрока, комнаты, мгла вдали) каждый раз заново собирается из облачков, блоков и времени, поэтому второго, «своего» состояния ни у кого нет. Так устроены программы расчёта рассеивания дыма в атмосфере. Облачку не нужна сетка, поэтому вдали оно не размазывается.

Рядом с игроком — сетка в блок. Вокруг игрока (по блоку до ±64 м, дальше по 2 и 4 м до ±256 м) облачка раскладываются видеокартой в объёмную сетку с учётом того, какие грани блоков держат газ. Стена, закрытая дверь, стекло держат; открытая дверь, забор, листва, ковёр — нет; моды уточняют своими тегами. Тяжёлая пыль ложится на дно воронки и улицы. Комнаты находятся по блокам и наполняются по простой формуле проветривания, как в расчётах пожарной безопасности: внутри — то, что было снаружи у проёма, сглаженное по времени с учётом объёма комнаты и площади проёма. Сетка хранит только плавную массу и стены; детали дают облачка и шум, который едет вместе с веществом.

Вдали — экранная сетка и слой мглы. Облачка вдали один раз за кадр раскладываются в экранную сетку, и вклад каждого в каждый слой глубины посчитан точно, поэтому облако не расплывается вдоль взгляда. Так делают туман в Frostbite, Unreal и Assassin's Creed IV. Ядерная пыль, мгла и дым пожаров ядерки на километры — слой над рельефом, который считается формулой без шума, поэтому не мерцает.

Молодое облако и гриб — заданная, лучше запечённая форма, как у IO Interactive. У стен они пока прячутся маской, как сейчас: в комнату молодое облако не затекает. Вещество облачкам отдаёт, когда своё бурление затихло и принимающий слой его различает, а не по возрасту. Передача за 2–5 с, без потери массы, тем же светом и тем же шумом: меняется носитель, а не вид.

Одна отрисовка. Один луч читает сетку у игрока, экранную сетку и мглу; один свет; одно сглаживание во времени. Нехватка времени кадра плавно убавляет шаги и разрешение, вид не переключается. Пределов вроде «4 гриба» нет.
Закрывает: К1 там, где видно; К2 (одна модель для всего долгоживущего); К3 вместе с причиной цены, рядом и вдали; К4 через набор проверок. Риски: шов передачи; доля дыма в сетке; цена на слабых видеокартах; перенос нынешних побед (бюджет шейдеров AMD, стекло, вода, Iris, Voxy, Flashback). Объём всей работы больше прошлого черновика; честную оценку дадим после пробы.
### Как это делают другие

Counter-Strike 2. Дым гранаты заполняет объём клетками у стен, течёт в коридоры и окна. Образец для сетки у игрока, но в масштабе комнаты и на секунды.

Расчёт рассеивания дыма в атмосфере (HYSPLIT и подобные). Вещество — облачка, которые несёт ветер на километры и часы, делятся и сливаются. Образец для облачков.

Туман в Frostbite, Unreal, Assassin's Creed IV. Все источники раскладываются в одну экранную сетку, одна отрисовка её читает; далёкий туман считается формулой. Образец для дали и для одной отрисовки.

Расчёт пожаров по зонам (NIST) и звук по комнатам и проёмам в играх. Комната как объём с проёмами — образец для наполнения комнат.

Hitman и 007 First Light (IO Interactive, 2026). Молодые взрывы — запечённые объёмы своей формы.
## Рекомендация: проба с решением «да / нет»
Проба — это этапы 0–2: отдельная ветка, в игру и на сервер ничего не попадает. Делаем сразу, параллельно, без растягивания. Правило остановки: если после одной доработки не проходят ворота по цене, дали или доле дыма в сетке, останавливаемся и решаем с тобой, а не крутим дальше.

Мерка. Набор постоянных сцен и камер, числа (ниже) и замер нынешнего 3.15.2 на тех же сценах, чтобы «сейчас / проба» что-то значило. Проверка пыли в воронке. Карта «какие блоки держат газ».

Минимальное ядро отрисовки. Только то, что нужно пробе: один луч, свет, сглаживание во времени, мгла формулой.

Проба. Начинается с замера цены (сетка у игрока + экранная сетка + луч) на видеокарте. Потом сцены. Крылатая ракета от молодого облака через передачу до облачков и сетки у стен. Шахед-136 у дома: открытая дверь, закрытая, окно со стеклом, потом сломанная стена. Воронка бетонобойной. Удар по городу над низким лугом. Дым горящего топлива, который идёт минутами. Налёт 300 ударов изнутри, с 500 м и с 1 км. Мгла 15 кт и 1 Мт с 4 и 20 км. Быстрый пролёт на летательном аппарате Create Aeronautics. Перемотка и сохранение в Flashback, вход позже. Каждая сцена с 2–30 м (в том числе изнутри пыли), 90 м, 300 м и 1 км, с поворотом камеры, без шейдеров и с Iris + Voxy. Видео «сейчас / проба» рядом.
Если ты скажешь «да» после пробы: 3) весь обычный дым на новом, старые фигуры, режимы и ленты удаляются; 4) ядерка: слой мглы, грибы отдают вещество облачкам, старые ядерные системы удаляются; 5) доводка по съёмкам. Ни один этап не выходит к игрокам, пока его часть рисуют две системы.
Ворота пробы (числа ставим один раз)

Передача: без скачка, плотность в столбе облака непрерывна в пределах 5 %. Движение оцениваешь ты с 90, 300 и 1000 м рядом с 3.15.2 и съёмками.

Даль: шапка Града на 20-й секунде с 500 м по ширине и плотности в пределах 10 % от точной. Это ровно та проверка, на которой упала сетка 29.11.

Доля в сетке: в ближних сценах сетка у игрока несёт заметную долю видимого дыма (числом, ставим на шаге 0). Иначе повторим 25.10.

Вблизи: изнутри пыли и с 2–30 м нет квадратов и серого шума.

Стены: за закрытой дверью и стеклом видимость в комнате не падает больше чем на 2 %; через открытую дверь комната наполняется до половины уличной плотности за время по формуле проветривания и потом проветривается; в блоках вещества нет; воронка заполнена до дна. В быстром пролёте дым не проходит сквозь стены и не выскакивает.

Мерцание: на неподвижной камере меньше 0,5 % точек вдали заметно меняются за секунду (07.12: 1,4 % всего экрана, 3,9–4,8 % вдали). После поворота на 180° чисто за четверть секунды.

Одно состояние: перемотка и вход позже дают ту же картинку, что живая игра, не позже чем через полсекунды.

Цена: рамки выше, плюс время процессора и объём загрузки в видеокарту за кадр, плюс бюджет шейдеров на AMD. Цену решает только замер на настоящих видеокартах ноутбука; облачная проверка её не решает.
## Что нужно от тебя

Поправить список проблем. Что лишнее, что забыто, что для тебя главное.

Согласиться с требованиями, рамками и воротами или поправить их.

Разрешить пробу (этапы 0–2) на этих условиях: отдельная ветка, правило остановки. После пробы видео и цифры, ты говоришь «да» или «нет».

Один раз заранее: разрешить замер на ноутбуке у ворот, когда он будет исправен, на его основной видеокарте и, если есть, на встроенной.
## Что поменялось после ревью
После первого:

Носитель вещества — облачка, а не одна сетка клеток на процессоре.

Передача молодого облака — когда принимающий слой его различает, а не по возрасту.

Добавлены одно состояние для всех, блоки, которые держат газ, числа ворот. Порядок: сначала мерка и ядро, потом проба с самым рискованным.

Исправлены ошибки первой версии: пыль от разбитого материала у точки удара есть; пример про пыль фронта устарел; факел ракеты не про дым; у К3 названа причина цены; К4 переименован; добавлен честный вариант Б.
После второго (финального):

История сетки исправлена: попыток было три, а не две. Квадраты 21.10 дала первая сетка. Правило «только где сетка различает» уже было у второй и оставило её пустой. Добавлена проверка доли дыма в сетке.

Сказано, где живёт память: только у облачков, их движение зависит только от общего для всех. Сетка, комнаты и мгла собираются заново, комнаты наполняются по формуле.

Вдали дым раскладывается в экранную сетку с точным вкладом каждого облачка, иначе налёт издалека остался бы дорогим. Добавлен налёт с 500 м и 1 км.

В пробу добавлены: вблизи и изнутри пыли, быстрый пролёт, Iris + Voxy, бюджет шейдеров AMD, сломанная стена, долгий дым топлива, Flashback.

Числа: для слабых видеокарт — своя планка вместо «не хуже вдвое»; мгла до 2 мс; мерцание 07.12 — 1,4 % (вдали 3,9–4,8 %), а не 5 %; стены числом; «с 3.15» → «с 3.15.2».

У пробы есть срок и правило остановки; ядро отрисовки минимальное, цена меряется первой.

Название: «проба с решением да / нет».
Полные тексты ревью — в файлах проекта (reports/smoke-design-1213/review-1.md и review-2.md).
## Источники

Твои жалобы: сообщения в проекте и отчёты по играм 07.12, 08.12, 10.12 (файлы проекта, папка reports).

Код мода: выпуск 3.15.2, его правила по дыму, пыли и ядерной мгле, история попыток с сеткой (20.10, 25.10, 29.11, удаление 02.12).

Smolder: Real-Time Volumetric Effect Rendering, SIGGRAPH 2026 — запечённые объёмы взрывов в играх IO Interactive.

Frostbite: Physically Based and Unified Volumetric Rendering, SIGGRAPH 2015 — одна экранная сетка для всех источников.

Wronski, «Volumetric Fog», SIGGRAPH 2014 (Assassin's Creed IV).

Unreal Engine: Volumetric Fog

HYSPLIT (NOAA) — перенос дыма и пыли облачками.

NIST CFAST — расчёт дыма в помещениях по зонам.

Counter-Strike 2: разбор дыма на клетках (повторение сообщества, Valve свой способ не публиковала).

GPU Gems 3, глава 30: дым в объёмной текстуре на видеокарте.
Прошлые обсуждения (дизайн объёмного дыма, лестница принципов 8–12.12) использованы только как источник фактов, не как требования.

# Appendix B: review-2
# Review 2 of "Дым и пыль: проблемы, корни и новое устройство" (proposal v2, 13.12)

Reviewer: independent; did not write v1, v2 or review 1. Read: v2 (Claude Doc rev 13), evidence.md, area rules at
origin/main 49e58a003 (= 3.15.2 + dev bump), commits cc865acc3 (#350), 987fa4538, 9bd5a1e64 (E0), a31c12966, PR #853,
`docs/design/volume-smoke.md` (branch claude/volume-smoke-design), reports game-1207, haze-gone-1210, pall-flat-1208.
Own view formed first, then review-1 checked against it.

## Verdict: approve with changes

The direction is right and is what a strong team would pick here: one long-lived carrier that is resolution-free at
any distance (Lagrangian puffs), block awareness only where it can be seen, closed-form far haze, shaped young clouds
handed over by need not age, one renderer, objective gates before the migration. Review-1's main corrections were
taken correctly. But v2 is not yet a test of what decides success. Its history is incomplete in a way that hides the
single most relevant past failure for the new near grid (players saw the 2 m grid on 21.10). It does not say which
layer owns time-evolving state or where the grid is filled, which decides determinism and cost. Its claim that the
cost root is gone holds only inside the ±256 m clipmap. The gate has no close-range, from-outside, flying, Iris/Voxy or
real low-end camera, so a "go" could still be followed by the same rework. These are fixes to the plan and the gate,
not to the direction. Make them before stage 0 starts; no new round is needed.

## Factual errors and imprecisions in v2

1. **"Дважды дым уже клали в сетку" is wrong. There were three attempts, and the first is the most relevant one.**
   #350 (cc865acc3, 20.10, shipped in v3.5.0 on 21.10) used "three cascades of 64^3 cells (2, 8, 32 m) around the eye,
   filled every frame from the blobs of all sources". Your own table's 21.10 complaint ("дым сеткой, появляется сразу
   квадратом") is that grid. v2 attributes it to K3 (switches). The 2 m cells at ±64 m were visible as squares to the
   player. That is the direct precedent for the proposed 1/2/4 m near clipmap.
2. **What the 29.11 test showed is misstated (review-1 made the same mistake).** E0 (`SmokeGridE0Test`, 9bd5a1e64)
   tested the grid "if they were admitted (the guard `SmokeGrid#RESOLVE` switched off)". The real 25.10 path
   (987fa4538) already admitted a clump only "as far as its cascade resolves it (sigma from one to two cells)". With the
   guard on, almost nothing entered: per #853, "no source has entered it since 3.5.0", and it was deleted on 02.12 as
   dead code. So v2's central lesson ("класть в сетку только там, где сетка достаточно мелкая") is not new. It was the
   25.10 rule, and that rule made the grid empty and useless. The real lesson has two parts: (a) the cells must be fine
   enough, and (b) at that fineness enough matter must actually land in the grid to matter. The gate must measure (b).
3. **"07.12 было около 5 %" (flicker).** game-1207 report, item 2: 1.4 % of all pixels change by more than 8 levels
   in one second; 3.9-4.8 % in the far band. The gate's 0.5 % needs the threshold and region stated. As written, it
   compares a whole-screen limit with a far-band baseline.
4. **The cost numbers are inconsistent.** K3 says 14-28 ms "при отведённых 8 мс"; the frame list says "сейчас 100
   ударов стоят 25-28 мс". `client-smoke-volume.md` gives 14.5/25/28 ms (floor rung, outside/edge/inside), and in the
   same file the grid-only path gives 12.9/19.6/20.0. 8 ms is the HIGH budget only (LOW 3 / MEDIUM 5). Quote one dated
   set with the camera class.
5. **"Если вещество лежит готовым в объёмной текстуре, точка луча стоит одно чтение, сколько бы ударов ни наложилось"
   is true only inside the clipmap.** In option В, puffs beyond ±256 m, and sharp puffs near the eye, are "рисуются
   облачком напрямую". That is per-sample summation over cluster lists, the same cost shape as today (a 300-strike raid
   asks ~270 000 list entries, `client-smoke-volume.md`). A raid seen from 500 m to 1 km keeps K3's cost root.
6. Minor. The 3D wall masking is from 3.15.2 (0d8841a4a/#955, 12.12), not "с 3.15". "Дальше этого куба дым снова идёт
   сквозь дома" is literally true, but past the window walls hide interiors by depth. What players see there is that
   smoke is not deflected and shows on the far side of hills, not smoke inside rooms. "Огненный шар... остаются
   запечёнными" holds for the conventional fireball frames (EmberGen, `client-blast-cloud.md`), not the nuclear
   fireball, which is a physical volume (14533e6e9).
7. Verified correct: OpenAir window, `HERO_OPEN_REACH`, LowGround, DustGround, 128/16, the 4/16 caps, Smolder URL.

## Is the architecture what top teams would pick?

Yes in its parts; it is under-specified at the joints. Concrete weaknesses and better choices:

- **State ownership must be explicit (load-bearing).** The only time-integrated state should be the puff ledger
  (client worker, fixed step, seeded from server events). Puff motion may depend only on what every observer has:
  wind law, time, and terrain heights at a fixed resolution. It must not depend on client-loaded chunks or on
  block-level collision. Otherwise a late joiner, a seek or a player who arrives later gets a different state. Today's
  code already holds this rule: "construction never integrates future wind or walks future terrain"
  (`client-smoke.md`). The clipmap, the room boxes and the 2.5D haze are then pure functions of (puffs, blocks now,
  time), and there is no second truth. v2 says "собираются заново из облачков", but its room filling "за десятки
  секунд" implies history. Write it as: a box model in closed form, where indoor concentration is the outdoor
  concentration at the openings, taken from the puff history, convolved with exp(-t·Q/V). The fire-safety two-zone
  model (NIST CFAST) is the precedent for compartments, and rooms-and-portals (Wwise Spatial Audio, CS2's
  geometry-bounded flood fill) for the topology. Rooms are found at block resolution at every clipmap level, so a
  1-block door inside a 4 m cell still counts.
- **The far renderer: inject, do not sum.** To actually remove the K3 cost root, put puffs into a camera-frustum
  froxel volume once per frame and march only textures. This is Wronski 2014 (AC4) / Frostbite 2015 / UE Volumetric
  Fog, which v2 itself cites. Each puff's slice contribution can be integrated exactly (erf along depth, as `HazeRay`
  in 9bd5a1e64 already does), which avoids the depth blur that killed E0. Keep per-pixel analytic puffs only for the
  few sharp near ones, with a fixed cap that degrades smoothly. The project already has froxel and cluster code
  (`HeroTiles`, `fx_hero_froxel`).
- **Near grid look.** Given 21.10 and the rejected block cubes (a31c12966, 01.12), the clipmap should carry
  low-frequency mass and occupancy only. Detail should come from noise advected in world space (flow-map phase
  crossfade) and from the analytic puffs, and the grid should be reconstructed smoothly (tricubic/B-spline fetch or
  jittered trilinear with history), never shown as raw trilinear cells within 30 m.
- **Where the clipmap is filled.** On the GPU, by layered rendering into 3D texture slices (GL 3.2 `gl_Layer`, GL 3.0
  `glFramebufferTextureLayer`; GPU Gems 3 ch. 30). Not on the CPU with per-frame uploads: `Solids` measured upload
  stalls of 1.6 → 11.7 ms. Splat cost grows as (σ/cell)³. Puffs larger than about 8 cells must go to a coarser level
  or into the haze/froxel path, or a 300-strike raid's old puffs will dominate the fill. Name the sampler packing: the
  pall composite is at 15-16 fragment samplers. `client-pall.md:114` "GL 3.2 has no 3D targets" needs re-checking on
  Mesa, Intel and macOS 4.1 first, since it decides this.
- **Young clouds near walls** stay shapes for seconds to tens of seconds, so they still need the occupancy mask
  (today's approach) during that time. Say so, so nobody expects a young cloud to pour into a room.
- **Puff count.** Growing puffs must split (HYSPLIT does) to follow terrain and shear, and merge when old. Give the
  ledger a size and step budget (for example, 300 strikes → N puffs, re-integration from birth ≤ X s on one core).

## Gates and stage order

- **Order.** 0 harness → 1 renderer core → 2 slice is sound in principle. But stage 1, if polished, is large work
  before any go/no-go. Make stage 1 the minimum renderer the slice needs and put its cost spike (clipmap fill + froxel
  injection + march on the RTX 4060 and a low-end GPU) at the start of stage 2. Stage 0 must also measure the current
  3.15.2 baseline on the same scenes, so "сейчас / проба" pairs mean something, and settle the unverified 15-30 s crater
  dust claim.
- **Missing cameras that leave the biggest risks untested:** (a) inside and close range, 2-30 m and walking through the
  dust (21.10 squares; 07.12 "grey noise inside"); (b) the 300-strike raid from outside at 500 m and 1 km, where all
  matter is beyond the clipmap (point 5 above); (c) fast flight (a Create Aeronautics craft at 30-60 m/s): clipmap
  scroll and occupancy streaming (`Solids` takes about 1.8 s per window) must not let smoke through walls or pop;
  (d) Iris with a shader pack plus Voxy, since Artem hosts with both, and AMD register and scratch use via
  `tools/amd_shader_check.py`, a past blocker; (e) a broken wall opening a path, a fuel fire plume that burns for
  minutes, and one Flashback seek and export.
- **Numbers.** Walls are words where review-1 had numbers. Restore them: indoor τ across the room < 0.02 behind a
  closed door or glass; time to half the outdoor concentration with an open door, from the box model. Add: the share of
  visible optical depth carried by the clipmap in the near scenes (the 25.10 lesson); time to the correct image after a
  seek or join (for example ≤ 0.5 s, with what is shown meanwhile); CPU worker time and MB uploaded per frame.
- **Cost targets.** The RTX 4060 numbers (2 / 10 / 0.3 ms, 200 MB) are realistic for a half-resolution march with
  froxel injection. 6 ms for a closed-form haze contradicts "почти ничего не стоит"; 1.5-2 ms is the right target.
  "Low-end iGPU ≤ 2× without a look switch" is not realistic: an Iris Xe or 680M is about 5-8× slower than a laptop
  4060, so even at 1080p it needs lower march resolution and fewer steps. Set an absolute LOW-preset target (for
  example ≤ 16 ms raid, ≤ 4 ms one strike at 1080p, same laws, softer detail). Measure it on real hardware: the
  laptop's own integrated GPU, if it has one, or a named borrowed device. llvmpipe cannot decide this.
- **Timebox.** Authorising 0-2 needs a size and a kill rule (for example "N weeks; if gates X/Y fail after one
  revision, stop and decide"). Without them the gate becomes another open-ended loop.

## Terminology

"Сквозная проба (ворота)" is close. The industry terms are **technical vertical slice** (or "proof of concept") with a
**go/no-go gate** (stage gate / milestone review). In games, "vertical slice" usually means final-quality content, so
"technical" matters here. Plain Russian for Artem: **«Пробный кусок на трудных сценах, потом решение: идём дальше или
нет»**. Short form: **«проба с решением "да/нет"»**.

## Changes, ranked

Serious (would make the prototype fail or mislead the decision):
1. Fix the history: three grid attempts; 21.10 squares came from the 2 m grid of #350; E0 ran with the resolvability
   guard off; the gated 25.10 grid stayed empty and was deleted (#853). Add the gate metric "share of visible matter
   in the clipmap".
2. State ownership: puffs are the only integrated state; puff motion uses observer-independent inputs only; clipmap,
   rooms (closed-form box model at block resolution) and haze are derived. Otherwise requirement 6 fails silently.
3. Far rendering by froxel injection (or state the cost of summing puffs beyond the clipmap), and correct the K3
   "одно чтение" claim; add the raid-from-outside camera with a cost target.
4. Add close-range/inside, fast-flight, Iris+Voxy and AMD shader-budget checks to the gate.
5. Replace "≤ 2× on iGPU without look change" with an absolute LOW target on named real hardware.
6. Put a timebox and a kill rule on stages 0-2; make the renderer core minimal and do the cost spike first.

Minor:
7. Numeric wall gate; flicker metric with its threshold and the correct 07.12 baseline (1.4 % / 3.9-4.8 % far).
8. One consistent current cost figure; 8 ms is HIGH only.
9. GPU fill path, splat-size cap, sampler packing, re-check "GL 3.2 has no 3D targets".
10. The young cloud keeps the occupancy mask until handover; puff split and merge; seek-time number.
11. Haze target ≤ 2 ms; "с 3.15" → 3.15.2; fireball wording (conventional baked, nuclear physical).

Over-correction vs review-1: v2 copied its unchecked E0 claim and its numbers (6 ms haze, 2× iGPU), and dropped its
numeric wall gate. Nothing important from v1 was lost.

# Appendix C: evidence
# Smoke and dust redesign (13.12): evidence behind the four roots

Code: incoming origin/main 35becde (Release 3.15.2). Player doc (RU): https://claude.ai/artifact/4CdfLQbXZcbUzAsds6Ty6P

## K1. Smoke is a pre-shaped figure per strike, not matter in the world
- Conventional cloud = analytic parts per strike: cap layers, tapered stem, crushed skirt, wave ground dust
  (`client/fx/smoke/HeroShape`, rule `.claude/rules/client-smoke-volume.md` "Slots and shares").
- Walls: `hero.glsl` `heroOpen`/`heroOpenShare`: strike smoke is masked by the eye's `OpenAir` window
  (96x64x96 blocks, skylight), `HERO_OPEN_REACH = 3.0` blocks into an opening, "presentation, est.";
  past the window "the whole" (no masking). Mass is not displaced (mask only).
- Terrain copies: `LowGround` 15x15 nodes per cloud (`client-low-ground.md`); nuclear `DustGround` 128^2 tiles
  4-16 m / 32 m, material tiles at the server's 64 m cells (`dust-wave.md`; game-1207 report item 1: 64-block stairs).
- Flow rules: `GroundDust.under` third lowest of 13 samples, 45 deg limit, rise <= 2 sigma_v, "no flow around
  the obstacle" marked as a limit (`client-ground-dust.md` "Heavy layer path").
- Cause gaps: broken blocks raise no dust (memory real-strike-references 25.10, DOE rubble <1 kg); nuke firestorm
  column smoke at full height at once (memory nuke-smoke-500kt-1110); crater unknown to dust before #904
  (game-1207 item 3).

## K2. One phenomenon, many separate models
- Drawers: HeroShape volume, MatterRows capsules, fallback ribbons (`MatterRows.ribbons`), Wisps, FrontDust,
  GroundDust (wave), crushed skirt, heatless dust, FireSmoke plume rows, LaunchCloud, nuclear PallPass haze,
  MushroomField, DustWallPass, FireStorm, NukeDust litter, WaterBlast/BurstWater.
- Measured disagreement: reports/haze-gone-1210/report.md section 1 (FrontDust one 120 um bin, e-fold 1.74 s,
  gone 4.0-4.8 s; GroundDust over turf tau 0.18-0.91; "two models of one phenomenon disagree").
- Far/near handoff: missile flame vanishing on entering render distance (archive/backlog complaints 18.10).

## K3. Look held by switches in drawing
- Modes: per-pixel ray vs screen grid vs carve vs crowd samples vs fallback ribbons; frames with nuclear matter put
  every volume back in the general ray (`client-smoke-volume.md` "Screen grid", "Cost").
- Limits: `SmokePreparation` 128 selected / 16 refreshed a frame (`client-smoke.md`), `MushroomField.MUSHROOMS = 4`,
  `DustWallPass.MAX_SOURCES = 16`; GPU budget rungs change ray resolution (haze-gone report section 3, grain).
- Player symptoms: grain after turn (10.12), far flicker (07.12, 08.11), mushrooms only with zoom (07.12),
  billboard re-lay jitter (strike-smoke/review/artem-sandbox-1720.md), grid soap (21.10).

## K4. Numbers tuned per scene
- 139 `presentation` marks under `client/` (grep, not all smoke). `HeroShape.SKIRT_FINE` 0.05 of skirt extinction;
  `CloudModel.CAP_SOOT_SEEN`; `GroundDust.TURF_TAU` "est. from field footage".
- Lifetimes: 34-60 min (memory real-strike-references), 30 s·(W/10 kg)^1/3 stopgap (smoke-light-short-cloud),
  75 s·kg^-1/3 from footage (strike-smoke/review/life2-report.md).

## Not verified
- Crater dust gone in 15-30 s (reported in chat 13.12, no frames or probe).
- Any cost of options B/C.
