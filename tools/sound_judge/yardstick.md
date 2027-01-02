# The judge of the wave: what a person hears

`judge.py OUT.json FILE@FRONT@NAME ...` (python 3.11; torch cpu, transformers, soundfile, scipy, mosqito, matplotlib, librosa, audiobox_aesthetics).

`liked_*`: blasts most downloaded and rated 5 of 5 on Freesound, by number (some are not CC0: a yardstick, not material); `engine_*`: engines passing by, mostly motorcycles.
`before_*`: our own wave before `FrontLaw`, the fault it cured (a swell heard as an engine), and the bang alone; not today's sound.
Swell and jump need 4 s of sound before the front; a dash: the recording has too little.

|sound|blow|engine|first labels|P|swell dB|jump dB|tone dB|sone|sharp|enjoy|quality|
|---|---|---|---|---|---|---|---|---|---|---|---|
|liked_35643|0.99|0.00|Explosion, Artillery fire, Burst, pop|13.2|–|–|19 @64|73|1.26|3.4|7.3|
|liked_95078|0.98|0.00|Explosion, Burst, pop, Music|12.5|–|–|15 @513|69|1.46|3.7|7.3|
|liked_259300|1.00|0.00|Explosion, Burst, pop, Eruption|13.2|-29|–|11 @2804|41|1.66|3.3|6.5|
|liked_366088|0.99|0.00|Explosion, Eruption, Burst, pop|11.9|–|–|12 @88|39|0.90|3.0|5.7|
|liked_93846|0.99|0.01|Music, Explosion, Sound effect|11.3|-54|31|13 @135|44|1.25|3.6|7.4|
|liked_149966|0.97|0.01|Explosion, Burst, pop, Bang|14.6|–|–|12 @1005|23|0.29|3.5|7.7|
|liked_100772|0.82|0.17|Explosion, Whoosh, swoosh, swish, Burst, pop|13.1|–|–|21 @85|70|1.58|3.0|5.7|
|liked_448002|0.99|0.00|Artillery fire, Gunshot, gunfire, Explosion|11.5|–|–|10 @67|89|1.45|3.6|7.6|
|liked_86252|0.96|0.01|Explosion, Burst, pop, Eruption|14.1|–|–|11 @91|30|0.80|3.0|5.5|
|engine_484486|0.00|0.99|Motorboat, speedboat, Vehicle, Boat, Water vehicle|10.8|–|–|32 @211|74|1.70|4.0|6.5|
|engine_187592|0.03|0.84|Vehicle, Car, Music|13.0|–|–|26 @431|93|1.64|3.1|6.0|
|engine_187591|0.00|0.70|Vehicle, Car, Motorboat, speedboat|11.6|–|–|33 @360|82|1.67|2.9|6.3|
|engine_9197|0.02|0.95|Vehicle, Bicycle, Car|11.6|–|–|16 @76|48|1.30|3.1|5.9|
|engine_405020|0.00|0.94|Speech, Vehicle, Mechanisms|11.3|–|–|15 @120|54|1.25|3.2|5.7|
|engine_554486|0.01|0.96|Rumble, Vehicle, Car|9.9|–|–|22 @393|54|0.87|3.7|7.7|
|engine_251008|0.05|0.87|Vehicle, Car, Sound effect|11.8|–|–|12 @105|53|1.42|3.0|6.7|
|engine_637719|0.00|0.54|Vehicle, Speech, Car|10.7|–|–|20 @319|39|0.94|3.6|6.1|
|engine_451402|0.03|0.00|Speech, Clip-clop, Chopping (food)|11.2|–|–|15 @674|63|1.37|3.7|6.1|
|before_far-wave|0.17|0.80|Music, Eruption, Rain on surface|5.0|22|-5|22 @1576|58|1.20|3.7|6.3|
|before_near-wave|0.94|0.04|Explosion, Burst, pop, Sine wave|5.2|24|-1|17 @2399|52|1.24|3.9|7.5|
|before_far-bang|0.97|0.02|Explosion, Burst, pop, Eruption|8.4|0|20|19 @2399|52|1.36|4.6|7.5|
