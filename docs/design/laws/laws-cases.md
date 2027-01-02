# Real cases: what stood, what fell, and what the law says

**Пять строк для Артёма**

1. Мы взяли 23 настоящих случая, где известно, что устояло и что упало, перенесли их в блоки и проверили закон: сначала сошлось 32 ответа из 49, после починки закона 36.
2. Починка помогла: кирпичная стена без опоры теперь падает, а каменный настил без средней опоры больше не тянет за собой крайние стены.
3. Землетрясения, упавшие трубы, мосты, арки и газ в одной комнате выходят похоже на жизнь.
4. Ещё плохо: кирпичный дом с бетонными полами, у которого выбили весь низ, кроме четырёх углов, так и висит, а ветер либо не трогает деревянный дом, либо уносит его целиком.
5. Если поправить ещё два числа в таблице, станет 39 из 49, остальное числами не лечится или спрошено нами нечестно.

Everything here is a building of blocks in the game. The cases are code: `probe/laws-cases/java/Real.java`. Plans and bands were committed before the law was run on any of them, and are not changed afterwards; a band that turns out foolish stays out, with the reason beside it. Whoever tunes the table does not write here.

Marks: **S** the number stands in the source, read by me; **Q** quoted from the source by a search, the page itself not opened; **R** reasoned; **G** a guess.

## 1. The cases

**What every one loses.** A wall is one block, whatever it was: brick counts as 0.25 m, stone 0.30, a slab 0.20, boards 0.04, a log 0.25. Posts stand every five blocks, storeys are four high. Joints between plates, ties, nails, cracks from before and bad mortar are not there. A shake is one push that stays, so neither its length nor its beat counts.

| # | What happened | Number taken, source | In blocks | Lost besides | Band |
|---|---|---|---|---|---|
| 1 | Ronan Point, 1968: gas blew out the bearing walls of a corner flat on the 18th of 22 storeys. The whole south-east corner fell, above and below; the rest stood | 22 storeys, 18th floor, the corner **S** [Hansard](https://api.parliament.uk/historic-hansard/commons/1968/nov/06/ronan-point-flats-report), again in [NISTIR 7396](https://nvlpubs.nist.gov/nistpubs/Legacy/IR/nistir7396.pdf), C.2.1 | 25 × 19, concrete walls alone bear; the two outer walls of the flat taken | its plates lay loose on each other; blocks hold whole | corner above the hole 50 to 100 %, the rest 0 to 5 % |
| 2 | Hotel San Diego, 2006: a corner column and the next taken from under six storeys; it sank 6.4 mm | six storeys, two columns, 6.4 mm **S** [Sasani and Sagiroglu 2008](https://avesis.uludag.edu.tr/publication/details/9c580029-ba9a-4884-9769-cac7dcfe04c7/oai) | bare frame, posts every 5 | the real bays; walls that filled the frame, if any | 0 to 3 % |
| 3 | Davenport, 2023: bricks taken from the foot of a bearing outer wall of six storeys; a full-height section fell, the rest stood | six storeys, full height **S** [ENR](https://www.enr.com/articles/56568-engineering-reports-highlight-iowa-buildings-problems-before-partial-collapse); cause: wall and shoring too weak **S** [report's conclusions](https://www.yahoo.com/news/iowa-department-criminal-investigations-report-174123264.html). Kin: Hotel Vendome 1972, one column gone, five floors of 12 × 14 m fell **S** [Wikipedia](https://en.wikipedia.org/wiki/Hotel_Vendome_fire) | 16 × 31, brick round wooden posts; 13 of one wall's foot taken | the length taken is a **G**; the real one had a steel frame inside | wall over the gap 30 to 100 %, all 2 to 50 %, far side 0 to 5 % |
| 4 | Brick cannot hang: what it bears bent along its courses is 0.9 N/mm², across them 0.3 | BS 5628 as given by [Marshalls BTB16](https://media.marshalls.co.uk/image/upload/v1612168706/Characteristic-Flexural-Strength-BTB16.pdf) **S**; second: [Eurocode 6 guide](https://www.brick.org.uk/uploads/downloads/d-eurocode-6-masonry-lateral-resistance.pdf), 0.4 to 2.0 **Q** | the judge's house 13 × 9: a, all its ground floor but the corners; b, 11 of its front; c, a doorway of 3 | arching between firm ends, which helps c and hardly a and b | a 50 to 100 %; b front over it 30 to 100 %, all 0 to 40 %; c 0 to 3 % |
| 5 | Beams by stuff. A bar one metre high breaks of its own weight at √(f / 0.75ρg): brick at 0.3 to 2 N/mm² at 5 to 12 m. Slabs of granite lie free over 4 m at Postbridge, some 9 m in Fujian at 0.75 m thick, 21 m is the longest told of | Postbridge **S** [Clapper bridge](https://en.wikipedia.org/wiki/Clapper_bridge); Fujian **Q** [Bigoni and others 2017](https://misseroni.dicam.unitn.it/paper/JCH_Case_study_bridge.pdf) ("reach the limits of strength") | a row one high left between two ends: brick 3 and 15, stone 4 and 24, log 8, concrete 5 and 24 | a row of blocks is mortared, not one piece; 0.2 m of slab over 24 m is **R** | short ones 0, long ones 60 to 100 % |
| 6 | Heysham, 2021: gas in a terraced house; two houses fell, a third was badly damaged | two and one **Q** [police, by RTÉ](https://www.rte.ie/news/uk/2021/0516/1221887-uk-gas-explosion), again [Yahoo](https://uk.news.yahoo.com/young-child-killed-houses-collapse-074958572.html); gas through several rooms can reach 90 kPa **S** NISTIR 7396 | five houses; 60 kPa for 0.2 s (**G**) in both floors of the middle one | which neighbour fell; the gas finding its way out | that house 60 to 100 %, its neighbours 10 to 90 %, the ends 0 to 10 % |
| 7 | Gas in one room: 13.2 kPa is the mean peak in a flat; 13 kPa the most measured in a single room | **S** NISTIR 7396 (Ellingwood 1981, Ellis and Currie 1998). Brick panels 0.1 m thick and 2.4 m square fell at 13 and 16 kPa **S** [BRE, IChemE 134](https://www.icheme.org/media/12114/xii-paper-15.pdf); ours are 2.5 times as thick | left room of a house, in brick and in boards: a, b as a pressure; c, d as heat that makes the same pressure there | panes that let it out early | brick: its panes 80 to 100 %, the rest 0 to 10 %, upstairs 0 to 5 %; boards: 2 to 50 %, other half 0 to 15 % |
| 8 | Stone house of two storeys on a shaking table, walls 0.32 m, soft floors: no harm seen at 0.315 g, near its end at 0.629 g. Amatrice, 2016, 0.87 g: of 240 houses 44 % fell wholly, 19 % in part | **S** [Kouris, Penna, Magenes 2022](https://www.mdpi.com/2075-5309/12/8/1235), again [Magenes 2012](https://www.iitk.ac.in/nicee/wcee/article/WCEE2012_5320.pdf); **S** [Amatrice](https://link.springer.com/content/pdf/10.1007/s10518-017-0254-z.pdf) | 6 × 5 and 9 × 8, stone, board floors | Amatrice's mortar was worse than most | 0 to 2 %; 0 to 50 %; 20 to 100 % |
| 9 | Christchurch, 2011, 0.57 to 0.80 g in the centre: 74 % of brick buildings not to be entered, gables and walls down | **S** [WCEE 4746](https://www.iitk.ac.in/nicee/wcee/article/WCEE2012_4746.pdf); g **Q** [Wikipedia](https://en.wikipedia.org/wiki/2011_Christchurch_earthquake) | two storeys of brick, board floors, 0.8 g | parapets and gables, which went first | 5 to 100 % |
| 10 | Wooden house of two storeys on a table at 0.84 g: no sign of falling. Six storeys of wood at 1.8 times Northridge: cracks at doors | **S** [MCEER-09-0005](https://www.eng.buffalo.edu/mceer-reports/09/09-0005.pdf); **S** [NEHRP](https://nehrp.gov/pdf/SeismicWavesOct09.pdf) | the judges' wooden house, 0.84 g | nails, which bend and hold | 0 to 5 % |
| 11 | Northridge Meadows, 1994: three storeys of wood over an open parking floor; the floors above came down on it | three storeys **S** [PCAD](https://pcad.lib.washington.edu/building/3255), open floor, sites over 1 g **S** [Wikipedia](https://en.wikipedia.org/wiki/1994_Northridge_earthquake) | posts and a back wall below, 0.8 g (**G**: no record at the place) | | floors above 50 to 100 % |
| 12 | Tadcaster, 2015: pier 3 of the newer of two bridges built side by side went, and with it arches 3 and 4, no other of nine. Avignon: four arches of 22 have stood alone for centuries | **S** [Historic England's record](https://archaeologydataservice.ac.uk/catalogue/adsdata/arch-4637-1/dissemination/pdf/englishh2-263753_1.pdf); **S** [Wikipedia](https://en.wikipedia.org/wiki/Pont_Saint-B%C3%A9n%C3%A9zet). Against: Tours 1978, six of fifteen in a row **S** [Wikipedia](https://en.wikipedia.org/wiki/Wilson_Bridge_(Tours)) | seven arches of 8, two bodies of 4: a, one pier of one body; b, all from the third to the fifth arch taken | the joint between the two bodies: blocks hold across it | a: its two arches 30 to 100 %, other body 0 to 20 %, other arches 0 to 2 %; b 0 to 5 % |
| 13 | An arch without its crown falls and its abutments stay | **R**, from 12 | a bare ring over 11, two thick; three blocks of its crown taken | | ring 50 to 100 %, abutments 0 to 5 % |
| 14 | Webbers Falls, 2002: a pier struck, 580 ft of 1988 fell, the rest stood. Skagit, 2013: one span of four | 580 ft **S** [Wikipedia](https://en.wikipedia.org/wiki/I-40_bridge_disaster), 1988 ft **Q** [NTSB's page and press](https://www.ntsb.gov/investigations/Pages/HWY02MH019.aspx); **S** [Skagit](https://en.wikipedia.org/wiki/I-5_Skagit_River_Bridge_collapse) | a, six spans of 10 lose a pier; b, the judge's stone deck on two end walls loses its post | | a: two spans 30 to 100 %, the rest and all piers 0 to 2 %; b: deck 30 to 100 %, end walls 0 to 10 % |
| 15 | Under Tunguska's burst trees lost their crowns and stood, 8 km across | **S** [Wikipedia](https://en.wikipedia.org/wiki/Tunguska_event); a hut in a tree is **R** | hut on a trunk of 2 × 2, 0.5 kg on its floor | | trunk 0 to 10 %, hut 10 to 95 % |
| 16 | Chelyabinsk, 2013: 3.2 kPa; some 10 % of panes broke, 44 % of blocks of flats had broken ones | 3.2 ± 0.6 **S** [Brown 2013](https://www.uni-muenster.de/imperia/md/content/planetology/lectures/ss14/143326/brown-nature12741-chelyabinsk.pdf); 10 % **Q** [Boslough](https://www.osti.gov/servlets/purl/1115078), 44 % **Q** [Popova 2013](https://www.csu.ru/upload/constructor/4fc/jp2v6gnllogz4rzhac8bh4m8ky71979o.pdf) | nine storeys of flats; 1 s, twice as much on the front | panes of many sizes: ours are all 1 m and 8 mm | front's panes 2 to 100 %, all else 0 to 0.2 % |
| 17 | Houses in a wave: 1 kPa panes, 7 partly broken and not to be lived in, 15 roofs and walls fall in part, 70 nothing unreinforced is left | **S** [IChemE 124, table 1](https://www.icheme.org/media/11988/xi-paper-17.pdf) | brick house, board floors; front reflected, sides and roof not, 0.1 s (**R**) | how far off and how long | all but panes: 0; 0 to 40 % and half the front's panes; 3 to 70 %; 60 to 100 % |
| 18 | Snow: most house roofs bear 20 lb/ft² (0.96 kPa). Bad Reichenhall, 2006, and other halls of that winter: roofs fell under some 155 kg/m² | **S** [PNNL](https://basc.pnnl.gov/resource-guides/managing-snow-loads-roofs-and-decks); **S** [Strasser 2008](https://nhess.copernicus.org/articles/8/1/2008/nhess-8-1-2008.pdf) | a hut's roof of 5; a hall of 23 on logs | a real hall has beams two metres high | 0; roof 30 to 100 %, walls 0 to 30 % |
| 19 | Wind on a wooden house, gust of 3 s: first marks at 65 mph, much of the roof gone and most walls up at 122, all walls down at 170 | **S** [EF scale, FR12](https://www.depts.ttu.edu/nwi/pubs/fscale/efscale.pdf) | the cottage at 29, 54.5, 76 m/s | | 0 to 1 %; 2 to 60 %; 40 to 100 % |
| 20 | Trees: small limbs at 60 mph, trunks snap at 107, 134 at most | **S** the same, TH | a trunk of 8 with a crown, 27 and 60 m/s | roots; the crown bending away | 0; 70 to 100 % |
| 21 | A free garden wall one brick thick (0.215 m) may be 1.08 to 1.45 m high, 0.325 m thick 1.8 to 2.4 m | **S** [GOV.UK](https://www.gov.uk/guidance/your-garden-walls-better-to-be-safe) | 1 thick and 1 high, 1 and 5, 2 and 3, in a gust of 40 m/s (**G**) | | 0; 50 to 100 %; 0 |
| 22 | Mitcham, 1955: half of a chimney's foot cut on props, 125 ft high, 18 ft wide, walls 3½ ft; when the props burnt it went over | **S** [Mitcham History Notes](https://mitchamhistorynotes.com/2016/04/23/dust-destructor-chimney/). That chimneys are felled so: [Wikipedia](https://en.wikipedia.org/wiki/Chimney_felling) **S** | 6 × 6, 38 high, a block thick; three of six columns of its foot taken | its taper | over the cut 70 to 100 % |
| 23 | Thick against thin: bending strength goes with the cube of the width, wind with the width, so the wind it stands grows as the width | **R** (any handbook of beams; for poles the cube of the girth is [the trade's rule](https://www.rd.usda.gov/files/UEP_Bulletin_1724E-150.pdf) **Q**); a block topples at width / height of g **R** | masts of log 20 high, pillars of stone 12 high | | 2 thick 1.5 to 2.8 times, 3 thick 2 to 4.5; pillar 2 to 4.5 |

**Against my own choice.** Cases 4, 5, 13, 15 and 23 are reasoning on sourced strengths and not events. Events are 18. The worst known of a kind is over-told: nobody writes a paper on the house that stood. 2, 8a, 10, 12b, 18a, 20a are there against that.

## 2. The second sitting

A fresh examiner attacked the first and found plans and events that were unfair. The first stands as it was; these are put right and were committed before they were run, but for 6' and 12a', whose numbers the examiner had already told me.

| # | What was unfair | Now |
|---|---|---|
| 6' | the gas stayed in its box when the wall next door had gone | the same pressure's heat by the joined law, which finds its way; bands as before |
| 12a' | the two bodies were one block of stone, so the fallen arches hung on the other body | an empty block between them; other body 0 to 2 % |
| 13a' | half the ring has just weight enough to tip its abutment by hand | abutments 5 thick |
| 5h | spans asked at 3 and 15, where brick breaks at 5 to 12 | 13: 60 to 100 % |
| 19b' | wind from one side only | the other |
| 21' | 40 m/s was a guess; the source's tallest wall tips at some 32 without mortar | 30 m/s |
| 17 | the table gives no length, and mine, 0.1 s, decided the row | also 0.05 and 0.2 s |
| 23' | masts that by hand fall in 5 m/s, and bands from a full metre's width | posts that stand by themselves; hand sums 3.2, 5.2, 7.7 times, a third less to a half more |

## 3. What the law said at first

Run on `f87e491da`; on `bbc113a` every line is the same, for the law did not change between them. The joined law answers 7c, 7d, 15 and 6'; the solid alone the rest, with `Break` asked first where air presses. Output: `probe/laws-cases/results/`.

| | In band |
|---|---|
| The first sitting | **32 of 49** |
| The second | **9 of 15** |
| The twenty of [twenty.md](twenty.md), joined | **27 of 28** (out: the glasshouse, 3 % for at least 5) |
| With four numbers changed (section 4) | 36 of 49, 10 of 15, 27 of 28 |

**In:** 2, 4c, 5a to 5g, 7a, 7c, 7d, 8a, 8c, 9, 10, 11, 12b, 14a, 15, 16, 17a, 17b, 18a, 18b, 19a, 19c, 20a, 20b, 21b, 21c, 22; 12a', 13a', 21a', 21c', 17c and d at 0.2 s, 23a' to 23c'.

Every miss, and its kind. *Law*: no number reaches it, or only one that drops another real case. *Number*: the table can. *Plan*: my question was unfair, or blocks cannot say it.

| # | Got | Kind |
|---|---|---|
| 3 Davenport | wall over the gap 0 %, for 30 and more | **law**: a floor is asked how far it reaches and never what stands on it. Reach at 0.6 brings it in and drops San Diego, which stood |
| 4a four corner columns | 0 of 385 | brick's crushing at a quarter brings it in with nothing lost; the cause is the same as 3 |
| 4b front without its foot | 0 of 55 | **law**, the same; only reach at a quarter, which drops San Diego and all short beams |
| 14b deck on two end walls | 2 of 35; two blocks longer, deck and both walls go | **law**: nothing is asked across an upright cut. By hand the deck breaks in its middle (2.6 MPa, the table has 1.6) |
| 19b, 19b' cottage at 54.5 m/s | 0 % along, 100 % across | **law**: wind is asked of feet, of no roof or wall |
| 5h brick over 13 | stands | **number**: reach of brick at a half |
| 7b boards at 13 kPa | 1.2 % for 2 | **number**: boards' bending at 0.8 |
| 17c, 17d the wave | 0 % and 27 % at 0.1 s; in at 0.2 s, out at 0.05 | open: my length of it decides, and the source gives none |
| 6, 6' Heysham | that house 52 %, and 33 % as heat, for 60; neighbours in as heat | open: the pressure is a **G**. What fell on them there was weight, which the law does not throw sideways |
| 8b the table's house at 0.629 g | 69 % for at most 50 | *plan*: it goes at 0.42 g, between the two that are known, which is right; my band was harsh |
| 1 Ronan Point | 0 % | *plan*: loose plates and poured concrete are one block. What would fell it fells San Diego |
| 12a, 13a | 0 %; abutments go | *plan*: put right, both in |
| 21a, 21b' | falls at 40, and 5 high stands at 30 m/s | *plan* the first; the second is the promise that what stood has stood 20 m/s: by hand it falls |
| 23a to 23c | no thicker, no stronger | *plan*: the same promise lifts thin masts; posts that can stand by themselves scale as they should, 2.7, 4.4, 6.6 times |

## 4. The judge's four, tried on the first law

| The fourth judge | |
|---|---|
| Gaps too easy to span | **so, and worse**: a floor of logs over 7 blocks bears a brick wall 30 high, 40 t, and loses none of 144; by hand 22 MPa where the table has 4. Concrete the same |
| Thickness does not help a mast | **not so**: the proof hides it for what could not stand anyway |
| All or nothing | **so** for the deck: 9 long 2 of 100 fall, 11 long 105 of 110. The tree house no longer: its trunk stays, 32 % of the hut goes |
| Too strong in a shake | **in part**: half goes at 0.59 g in brick with board floors, 0.42 in stone, which fits; brick with concrete floors holds to 1.0 to 1.07 |

**Numbers that help together** and cost nothing in any case, charges included: boards' bending × 0.8, brick's crushing × 0.25, brick's reach × 0.5, stone's reach × 0.6. They were found on these very cases, so they are a hint to `laws-lead` and no proof. With stone's reach shorter 14b goes over to all or nothing, which no number cures. They are of the first law: on the mended one see section 5. The quarter for brick's crushing is a crutch (**R**): 1.25 MPa for a wall is a poor one.

**What one rule would do** (**R**, not tried): ask bending across an upright cut by all that the part beyond it carries. It bears on 3, 4a, 4b and 14b at once.

## 5. After the mend: `1c5d0fa`

`laws-lead` made a floor carry what stands on it, a cut bear by its depth, and an arm break before its foot. The whole run again:

| | `f87e491da` | `1c5d0fa` | there with stone's reach × 1.25 and boards' bending × 0.8 |
|---|---|---|---|
| First sitting | 32 of 49 | **36 of 49** | 39 of 49 |
| Second | 9 of 15 | **10 of 15** | 10 of 15 |
| The twenty | 27 of 28 | **28 of 28** | 28 of 28 |

**Came in:** 3, 4b, 12a, 13a, 14b, 5h and the glasshouse of the twenty. The deck's end walls stay at every length tried, 5 to 15.
**Went out:** 5c, a stone beam over 4 (the slabs of Postbridge lie so): stone's reach × 1.25 brings it back with nothing lost. Brick deep as 8 now spans 7 where a hand sum gives some 21 at 0.9 N/mm², 12 at 0.3: it has gone from too strong to rather weak (**R**). Hotel San Diego loses 84 blocks where it lost 30, 2.2 % of 3 allowed and of none in life.

| Still out | Got | Kind |
|---|---|---|
| 4a four corner columns | 4 of 385 | **law**: the whole depth of a cut counts at the strength of the one block that is stepped on. A brick wall 4 high spans 5; with one row of concrete in it, lowest *or highest*, 32. So a slab makes a house of brick one of concrete. Brick's crushing at a quarter would hide it |
| 19b, 19b' wind | 0 % along, 100 % across | **law**, as before: no roof or wall is asked |
| 7b, 17c | 1.2 %, 0 % | **number**: boards' bending × 0.8 |
| 6, 6' Heysham | that house 70 % (in) and 36 %, neighbours 2 and 4 % | open: my pressure is a **G**; weight that is thrown sideways is not there |
| 17d, 17c at 0.05 s | 36 %, 0 % | open: the wave's length |
| 1, 8b, 21a, 21b', 23a to 23c | as before | *plan*, or the promise that what stood stands |

## 6. What speaks against this page

- A band is my reading of a story. 16 cannot be too much (the source has one pane in ten, the law breaks all in front), 17b cannot be too little, and 2 lets pass that the law drops five blocks of floor on each of six storeys where the real house sank 6.4 mm.
- Three rows hang on a **G** of mine: how long the wave lasts, how hard Heysham's gas pressed, how much of Davenport's wall was gone.
- No plan is a player's house; nothing ran in the game. Pressure in tunnels was left out, as agreed.
- The fresh examiner of section 2 opened some twenty of the sources and found no wrong number. He could not confirm Tours, Skagit, Davenport and the rows marked **Q**.
