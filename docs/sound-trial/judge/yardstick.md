# The judge of the wave: what a person hears

`judge.py OUT.json FILE@FRONT@NAME ...` (python 3.11; torch cpu, transformers, soundfile, scipy, mosqito, matplotlib, librosa, audiobox_aesthetics).

`liked_*`: blasts most downloaded and rated 5 of 5 on Freesound (some are not CC0: a yardstick, not material); `plane_*`: engines passing by.

|sound|title|blow|engine|first labels|P|swell dB|jump dB|tone dB|sone|sharp|enjoy|quality|
|---|---|---|---|---|---|---|---|---|---|---|---|---|
|liked_35643|USAT BOMB.wav|0.99|0.00|Explosion, Artillery fire, Burst, pop|13.2|0|0|19 @64|73|1.26|3.4|7.3|
|liked_95078|THE CRASH.wav|0.98|0.00|Explosion, Burst, pop, Music|12.5|0|0|15 @513|69|1.46|3.7|7.3|
|liked_259300|Huge Explosion|1.00|0.00|Explosion, Burst, pop, Eruption|13.2|-29|0|11 @2804|41|1.66|3.3|6.5|
|liked_366088|Huge Explosion Part 2 - Impact|0.99|0.00|Explosion, Eruption, Burst, pop|11.9|0|0|12 @88|39|0.90|3.0|5.7|
|liked_93846|Huge Explosion6.flac|0.99|0.01|Music, Explosion, Sound effect|11.3|-54|31|13 @135|44|1.25|3.6|7.4|
|liked_149966|Muffled Distant Explosion|0.97|0.01|Explosion, Burst, pop, Bang|14.6|0|0|12 @1005|23|0.29|3.5|7.7|
|liked_100772|Huge rocket launcher.wav|0.82|0.17|Explosion, Whoosh, swoosh, swish, Burst, pop|13.1|0|0|21 @85|70|1.58|3.0|5.7|
|liked_448002|cannon.mp3|0.99|0.00|Artillery fire, Gunshot, gunfire, Explosion|11.5|0|0|10 @67|89|1.45|3.6|7.6|
|liked_86252|Huge bomb.wav|0.96|0.01|Explosion, Burst, pop, Eruption|14.1|0|0|11 @91|30|0.80|3.0|5.5|
|plane_484486|Motorbike Passing By|0.00|0.99|Motorboat, speedboat, Vehicle, Boat, Water vehicle|10.8|0|0|32 @211|74|1.70|4.0|6.5|
|plane_187592|Motorcycle passing-by 2|0.03|0.84|Vehicle, Car, Music|13.0|0|0|26 @431|93|1.64|3.1|6.0|
|plane_187591|Motorcycle passing-by|0.00|0.70|Vehicle, Car, Motorboat, speedboat|11.6|0|0|33 @360|82|1.67|2.9|6.3|
|plane_9197|parking1.aif|0.02|0.95|Vehicle, Bicycle, Car|11.6|0|0|16 @76|48|1.30|3.1|5.9|
|plane_405020|motorcycle real pass by slow Saravena, Colombia 2016.flac|0.00|0.94|Speech, Vehicle, Mechanisms|11.3|0|0|15 @120|54|1.25|3.2|5.7|
|plane_554486|motorcycles two  pass 40 km 001 150809_01.wav|0.01|0.96|Rumble, Vehicle, Car|9.9|0|0|22 @393|54|0.87|3.7|7.7|
|plane_251008|motor.wav|0.05|0.87|Vehicle, Car, Sound effect|11.8|0|0|12 @105|53|1.42|3.0|6.7|
|plane_637719|motorcycle drag racer muscle car dune buggy pass by medium speed bumpy ground nice.flac|0.00|0.54|Vehicle, Speech, Car|10.7|0|0|20 @319|39|0.94|3.6|6.1|
|plane_451402|fishing boat throaty engine pass by fast farty great or motorcycle India.flac|0.03|0.00|Speech, Clip-clop, Chopping (food)|11.2|0|0|15 @674|63|1.37|3.7|6.1|
|far-wave-now||0.17|0.80|Music, Eruption, Rain on surface|5.0|22|-5|22 @1576|58|1.20|3.7|6.3|
|near-wave-now||0.94|0.04|Explosion, Burst, pop, Sine wave|5.2|24|-1|17 @2399|52|1.24|3.9|7.5|
|far-bang||0.97|0.02|Explosion, Burst, pop, Eruption|8.4|0|20|19 @2399|52|1.36|4.6|7.5|
