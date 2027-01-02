## after

```
code f8ce422f4 of 2027-01-02
sodium beside the mod, 1920x1080
effects quality MEDIUM
options: -Dmatter.passes=true -Xlog:safepoint,gc*:file=/root/incoming/mod/build/bench-stops.log:utctime:filecount=0 -XX:+UnlockDiagnosticVMOptions -XX:+DebugNonSafepoints -Dorg.lwjgl.opengl.libname=/root/incoming/mod/build/libglcount.so 
model name	: AMD Ryzen 9 5950X 16-Core Processor
32
renderer: GPU (on-gpu)
NVIDIA GeForce RTX 5070 Ti, 615.71.09, 16303 MiB
```

### The scenes

|  | idle | map | salvo | raid | tower | fire | near | far | city | first |
|---|---|---|---|---|---|---|---|---|---|---|
| frames a second | 1655.7 | 550.2 | 318.4 | 366.0 | 347.7 | 282.1 | 319.1 | 341.3 | 237.7 | 287.2 |
| frame, median, ms | 0.6 | 1.8 | 2.7 | 2.8 | 2.4 | 3.3 | 2.4 | 2.6 | 3.8 | 2.2 |
| 95 of 100 under, ms | 0.7 | 1.9 | 7.3 | 5.7 | 5.4 | 5.7 | 6.5 | 5.3 | 7.3 | 7.8 |
| 99 of 100 under, ms | 1.2 | 2.5 | 11.7 | 8.0 | 8.6 | 8.0 | 11.3 | 7.5 | 9.1 | 21.8 |
| longest frame, ms | 17.4 | 19.5 | 53.0 | 49.8 | 45.5 | 48.3 | 70.5 | 45.3 | 67.7 | 99.2 |
| the same without the machine's stops, ms | 3.2 | 4.5 | 44.4 | 27.2 | 18.9 | 19.8 | 51.8 | 12.8 | 20.5 | 79.8 |
| card, ms a frame | 0.1 | 0.8 | 2.9 | 2.5 | 2.8 | 3.5 | 3.0 | 2.8 | 4.1 | 3.2 |
| render thread in the frame, ms | 0.4 | 1.7 | 2.5 | 2.4 | 1.9 | 2.9 | 2.4 | 1.8 | 2.4 | 2.9 |
| card behind at the frame's end, ms | 0.0 | -0.0 | 4.7 | 3.1 | 7.6 | 8.1 | 8.0 | 8.7 | 12.9 | 5.7 |
| client tick, mean, ms | 0.6 | 0.6 | 2.1 | 1.6 | 1.3 | 1.3 | 1.4 | 0.7 | 0.9 | 2.3 |
| of it our tick listeners, ms | 0.07 | 0.08 | 0.66 | 0.41 | 0.24 | 0.26 | 0.59 | 0.18 | 0.29 | 1.17 |
| longest client tick, ms | 0.9 | 1.4 | 27.4 | 26.4 | 7.0 | 5.3 | 28.9 | 3.2 | 5.2 | 25.4 |
| the same without the stops, ms | 0.9 | 1.4 | 18.4 | 7.5 | 7.0 | 5.3 | 8.9 | 3.2 | 4.3 | 25.4 |
| server tick, mean, ms | 1.0 | 1.0 | 4.0 | 3.8 | 2.2 | 1.5 | 4.9 | 2.1 | 3.9 | 7.1 |
| server tick, 95 of 100 under, ms | 1.5 | 1.4 | 8.2 | 7.6 | 4.3 | 2.6 | 21.3 | 6.1 | 12.0 | 23.6 |
| longest server tick, ms | 4.2 | 4.1 | 39.6 | 43.7 | 44.8 | 9.6 | 54.6 | 54.9 | 32.2 | 51.8 |
| the same without the stops, ms | 4.2 | 4.0 | 27.6 | 26.2 | 23.4 | 9.6 | 29.5 | 25.4 | 24.6 | 34.1 |
| garbage of all threads, MB/s | 108.0 | 152.5 | 188.4 | 202.7 | 144.2 | 110.6 | 308.4 | 156.6 | 299.8 | 314.5 |
| of the render thread, MB/s | 101.9 | 146.4 | 90.3 | 79.9 | 81.9 | 69.7 | 72.4 | 57.6 | 52.3 | 67.2 |
| collections | 1.0 | 1.0 | 12.5 | 13.0 | 3.5 | 1.0 | 4.0 | 2.0 | 4.0 | 6.5 |
| in them, ms | 16.0 | 17.0 | 218.0 | 368.5 | 94.0 | 39.5 | 94.0 | 44.5 | 105.0 | 89.0 |
| heap, most, MB | 4056.7 | 4094.3 | 4370.6 | 5001.6 | 5064.5 | 5031.1 | 5209.2 | 5075.7 | 5247.0 | 3537.6 |
| draw calls a frame | 29.2 | 169.8 | 95.3 | 84.5 | 38.1 | 73.3 | 44.8 | 41.7 | 43.1 | 44.2 |
| compute runs a frame | 0.0 | 0.0 | 40.0 | 34.4 | 26.2 | 46.0 | 28.8 | 22.0 | 37.2 | 29.6 |
| uploads a frame | 18.2 | 169.9 | 31.7 | 30.9 | 22.5 | 25.1 | 45.0 | 38.8 | 41.6 | 44.9 |
| uploaded, KB a frame | 153.4 | 230.8 | 642.0 | 664.7 | 450.6 | 732.6 | 373.9 | 221.5 | 304.8 | 381.7 |
| storage made on the card, KB a frame | 153.4 | 230.7 | 506.6 | 555.1 | 370.3 | 562.5 | 466.9 | 262.3 | 354.9 | 488.0 |
| programs linked in the scene | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 |
| calls that may wait, a frame | 0.0 | 0.0 | 1.2 | 1.1 | 1.1 | 1.2 | 1.2 | 1.2 | 1.4 | 1.2 |
| textures alive, most, MB | 415.7 | 419.7 | 871.2 | 869.1 | 860.3 | 880.5 | 940.9 | 940.7 | 941.4 | 939.7 |
| buffers alive, most, MB | 97.1 | 99.6 | 119.1 | 123.2 | 110.5 | 120.6 | 324.6 | 306.5 | 326.6 | 325.3 |
| card's memory free, least, MB | 15285.5 | 15274.8 | 14721.4 | 14715.9 | 14742.2 | 14699.5 | 14455.2 | 14558.8 | 14451.7 | 14478.7 |

### Render thread in the frame, processor ms a frame, without the driver

| system | idle | map | salvo | raid | tower | fire | near | far | city | first |
|---|---|---|---|---|---|---|---|---|---|---|
| smoke | 0.00 | 0.00 | 0.37 | 0.32 | 0.19 | 0.46 | 0.43 | 0.33 | 0.66 | 0.56 |
| fx-passes | 0.01 | 0.01 | 0.20 | 0.21 | 0.09 | 0.28 | 0.08 | 0.07 | 0.08 | 0.12 |
| ui | 0.00 | 0.25 | 0.00 | 0.00 | 0.00 | 0.00 | 0.02 | 0.01 | 0.02 | 0.02 |
| nuke-server | 0.00 | 0.00 | 0.00 | 0.00 | 0.00 | 0.00 | 0.19 | 0.19 | 0.17 | 0.23 |
| debris | 0.00 | 0.00 | 0.14 | 0.04 | 0.18 | 0.08 | 0.02 | 0.00 | 0.01 | 0.03 |
| far | 0.00 | 0.00 | 0.05 | 0.15 | 0.02 | 0.16 | 0.00 | 0.00 | 0.00 | 0.00 |
| nuke-air | 0.00 | 0.00 | 0.01 | 0.01 | 0.01 | 0.01 | 0.09 | 0.06 | 0.08 | 0.09 |
| scene | 0.00 | 0.01 | 0.08 | 0.07 | 0.07 | 0.08 | 0.08 | 0.07 | 0.08 | 0.09 |
| fx-effects | 0.00 | 0.00 | 0.03 | 0.03 | 0.02 | 0.04 | 0.08 | 0.00 | 0.02 | 0.08 |
| blast | 0.00 | 0.00 | 0.04 | 0.02 | 0.02 | 0.07 | 0.00 | 0.00 | 0.00 | 0.00 |
| models | 0.00 | 0.02 | 0.01 | 0.04 | 0.00 | 0.03 | 0.00 | 0.00 | 0.00 | 0.00 |
| nuke-light | 0.00 | 0.00 | 0.02 | 0.02 | 0.01 | 0.02 | 0.03 | 0.03 | 0.03 | 0.04 |
| ruins | 0.00 | 0.00 | 0.00 | 0.00 | 0.00 | 0.00 | 0.02 | 0.00 | 0.02 | 0.03 |
| flight | 0.00 | 0.00 | 0.01 | 0.03 | 0.00 | 0.03 | 0.00 | 0.00 | 0.00 |  |
| fire | 0.00 | 0.00 | 0.02 | 0.01 | 0.01 | 0.03 | 0.00 | 0.00 | 0.00 | 0.00 |
| the bench itself | 0.01 | 0.01 | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 |
| scars | 0.00 | 0.00 | 0.00 | 0.00 | 0.00 | 0.00 | 0.01 | 0.00 | 0.00 | 0.01 |
| game | 0.14 | 0.16 | 0.29 | 0.24 | 0.21 | 0.22 | 0.21 | 0.16 | 0.18 | 0.26 |
| game: light | 0.00 | 0.00 | 0.03 | 0.02 | 0.02 | 0.03 | 0.00 | 0.00 | 0.00 | 0.00 |
| game: entities | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 |
| game: network | 0.00 | 0.00 | 0.01 | 0.00 | 0.00 | 0.00 | 0.00 | 0.00 | 0.00 | 0.01 |
| **all** | 0.19 | 0.49 | 1.36 | 1.26 | 0.92 | 1.59 | 1.31 | 0.97 | 1.40 | 1.65 |

### The same inside the driver

| system | idle | map | salvo | raid | tower | fire | near | far | city | first |
|---|---|---|---|---|---|---|---|---|---|---|
| ui |  | 0.83 |  |  |  |  |  |  |  |  |
| smoke |  |  | 0.34 | 0.29 | 0.35 | 0.37 | 0.25 | 0.25 | 0.29 | 0.29 |
| fx-passes |  |  | 0.23 | 0.26 | 0.14 | 0.30 | 0.21 | 0.21 | 0.26 | 0.25 |
| scene | 0.00 | 0.00 | 0.15 | 0.13 | 0.18 | 0.19 | 0.12 | 0.09 | 0.10 | 0.12 |
| fire | 0.00 | 0.00 | 0.08 | 0.08 | 0.04 | 0.16 |  | 0.00 | 0.00 | 0.00 |
| models |  | 0.07 | 0.08 | 0.09 | 0.00 | 0.05 | 0.00 | 0.00 | 0.00 | 0.00 |
| debris | 0.00 | 0.00 | 0.02 | 0.01 | 0.02 | 0.01 | 0.06 |  | 0.02 | 0.07 |
| the bench itself | 0.03 | 0.03 | 0.05 | 0.04 | 0.05 | 0.05 | 0.05 | 0.04 | 0.05 | 0.05 |
| nuke-light |  |  | 0.00 | 0.00 | 0.00 | 0.00 | 0.02 | 0.02 | 0.03 | 0.02 |
| fx-effects |  |  | 0.00 | 0.00 |  | 0.00 | 0.03 |  | 0.01 | 0.02 |
| game | 0.36 | 0.37 | 0.68 | 0.45 | 1.08 | 0.71 | 0.92 | 1.27 | 1.92 | 0.66 |
| **all** | 0.40 | 1.30 | 1.63 | 1.36 | 1.87 | 1.84 | 1.67 | 1.90 | 2.70 | 1.50 |

### Client tick, processor ms a tick

| system | idle | map | salvo | raid | tower | fire | near | far | city | first |
|---|---|---|---|---|---|---|---|---|---|---|
| sound | 0.03 | 0.01 | 0.37 | 0.38 | 0.12 | 0.12 | 0.05 | 0.03 | 0.05 | 0.12 |
| fx-effects | 0.00 | 0.00 | 0.37 | 0.25 | 0.23 | 0.22 | 0.13 | 0.00 | 0.06 | 0.17 |
| nuke-air | 0.01 | 0.00 | 0.01 | 0.00 | 0.00 | 0.00 | 0.19 | 0.06 | 0.11 | 0.26 |
| far | 0.00 | 0.01 | 0.11 | 0.07 | 0.05 | 0.06 | 0.01 | 0.00 | 0.01 | 0.01 |
| flight | 0.00 | 0.00 | 0.08 | 0.10 | 0.02 | 0.06 | 0.00 |  | 0.00 | 0.00 |
| blast | 0.00 | 0.00 | 0.08 | 0.03 | 0.03 | 0.04 | 0.00 | 0.00 |  | 0.01 |
| nuke-sound | 0.01 | 0.00 | 0.01 | 0.01 | 0.00 | 0.01 | 0.05 | 0.02 | 0.03 | 0.06 |
| smoke | 0.01 | 0.01 | 0.04 | 0.02 | 0.01 | 0.02 | 0.01 | 0.00 | 0.02 | 0.05 |
| nuke-server |  |  | 0.00 | 0.00 | 0.00 |  | 0.03 | 0.02 | 0.03 | 0.04 |
| ui | 0.01 | 0.02 | 0.01 | 0.01 | 0.00 | 0.00 | 0.01 | 0.01 | 0.02 | 0.03 |
| the bench itself | 0.02 | 0.01 | 0.01 | 0.02 | 0.01 | 0.01 | 0.02 | 0.03 | 0.02 | 0.01 |
| nuke-light | 0.00 |  | 0.00 | 0.00 |  | 0.00 | 0.02 | 0.01 | 0.01 | 0.02 |
| scene | 0.00 | 0.00 | 0.02 | 0.01 | 0.01 | 0.01 | 0.00 | 0.00 | 0.00 | 0.01 |
| fire | 0.00 | 0.00 | 0.02 | 0.01 | 0.00 | 0.01 | 0.00 | 0.00 | 0.00 | 0.02 |
| game | 0.44 | 0.46 | 0.59 | 0.51 | 0.51 | 0.52 | 0.49 | 0.43 | 0.42 | 0.54 |
| game: entities | 0.00 | 0.04 | 0.26 | 0.12 | 0.25 | 0.12 | 0.11 | 0.05 | 0.07 | 0.14 |
| game: chunks, made and read | 0.02 | 0.03 | 0.03 | 0.03 | 0.02 | 0.02 | 0.02 | 0.02 | 0.03 | 0.02 |
| game: network | 0.00 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 |
| **all** | 0.56 | 0.61 | 2.03 | 1.60 | 1.29 | 1.25 | 1.19 | 0.72 | 0.90 | 1.54 |

### Server thread, processor ms a second

| system | idle | map | salvo | raid | tower | fire | near | far | city | first |
|---|---|---|---|---|---|---|---|---|---|---|
| ruins | 1.1 | 0.8 | 0.3 | 0.2 | 0.2 | 0.4 | 22.8 | 7.2 | 16.2 | 37.8 |
| mixins | 0.2 | 0.0 | 14.4 | 16.8 | 15.6 | 4.9 | 6.8 | 1.5 | 15.0 | 10.9 |
| strike | 0.6 | 0.4 | 5.8 | 6.0 | 1.9 | 1.5 | 10.6 | 6.2 | 15.6 | 15.2 |
| debris | 0.3 | 0.1 | 13.5 | 6.7 | 8.3 | 9.7 | 0.2 | 0.1 | 0.0 | 0.3 |
| nuke-server | 0.8 | 0.8 | 0.5 | 0.3 | 0.2 | 0.4 | 9.8 | 1.6 | 6.4 | 11.8 |
| scars | 0.2 |  | 0.1 | 0.0 | 0.1 | 0.0 | 7.8 | 1.6 | 5.0 | 11.5 |
| warhead |  | 0.1 | 11.4 | 6.2 | 5.1 | 6.0 |  |  | 0.0 | 0.0 |
| flight |  |  | 9.2 | 9.7 | 1.5 | 3.4 | 0.3 | 0.0 | 0.1 | 0.9 |
| work | 0.1 | 0.1 | 0.3 | 0.2 | 0.3 | 2.1 | 2.1 | 0.3 | 1.9 | 6.1 |
| other of ours | 0.9 | 0.2 | 1.7 | 1.1 | 1.2 | 0.7 | 3.8 | 0.8 | 3.2 | 6.0 |
| base | 1.2 | 0.7 | 1.1 | 0.7 | 0.8 | 2.2 | 0.5 | 0.3 | 0.6 | 3.3 |
| fire | 0.1 | 0.1 | 3.0 | 1.4 | 1.2 | 2.5 | 0.2 | 0.2 | 0.2 | 0.8 |
| blast | 0.2 | 0.1 | 2.1 | 0.7 | 1.1 | 0.8 | 0.0 | 0.0 | 0.0 | 0.0 |
| the bench itself | 0.7 | 0.9 | 0.3 | 0.3 | 0.3 | 0.6 | 0.1 | 0.1 | 0.1 | 0.7 |
| game: chunks, made and read | 15.7 | 5.9 | 27.5 | 36.7 | 20.2 | 9.9 | 66.6 | 29.2 | 55.9 | 71.6 |
| game: entities | 18.0 | 35.8 | 16.9 | 14.7 | 17.3 | 16.7 | 17.1 | 30.2 | 8.7 | 24.1 |
| game | 13.5 | 5.5 | 24.6 | 20.2 | 10.3 | 10.2 | 11.7 | 6.2 | 13.0 | 17.1 |
| game: light | 0.4 | 0.4 | 0.8 | 1.3 | 0.7 | 0.8 | 3.3 | 1.3 | 2.2 | 4.5 |
| game: network | 2.0 | 2.3 | 1.3 | 1.0 | 0.9 | 1.2 | 0.7 | 0.7 | 0.9 | 2.0 |
| **all** | 56.0 | 54.5 | 135.1 | 124.5 | 87.1 | 74.1 | 164.8 | 87.5 | 145.3 | 225.3 |

### Background threads, processor ms a second (1000: one core)

| system | idle | map | salvo | raid | tower | fire | near | far | city | first |
|---|---|---|---|---|---|---|---|---|---|---|
| ruins |  |  | 0 | 0 | 0 | 0 | 490 | 184 | 220 | 2061 |
| smoke |  |  | 399 | 313 | 399 | 363 | 167 | 33 | 73 | 173 |
| debris |  |  | 194 | 99 | 115 | 120 | 14 | 2 | 4 | 16 |
| scars |  |  |  |  |  |  | 27 |  | 2 | 56 |
| nuke-server |  |  |  |  |  |  | 18 | 7 | 13 | 36 |
| blast |  |  | 21 | 6 | 13 | 5 |  |  |  |  |
| fire |  |  | 18 | 8 | 8 | 13 | 3 |  | 1 | 2 |
| other of ours | 0 | 0 | 1 | 1 | 0 |  | 5 |  | 1 | 7 |
| sound |  |  | 3 | 2 | 2 | 2 | 0 | 0 | 0 | 0 |
| nuke-air |  |  |  |  |  |  | 2 | 0 | 1 | 1 |
| game: chunks, made and read | 0 |  | 20 | 79 | 6 | 3 | 164 | 78 | 187 | 201 |
| game: building sections |  |  | 161 | 65 | 98 | 110 | 43 |  | 21 | 95 |
| game | 7 | 5 | 28 | 26 | 18 | 12 | 41 | 17 | 50 | 95 |
| game: light | 0 |  | 3 | 5 | 2 | 1 | 13 | 6 | 28 | 26 |
| game: network | 1 | 1 | 3 | 2 | 2 | 2 | 3 | 1 | 2 | 6 |
| **all** | 8 | 5 | 852 | 606 | 664 | 631 | 994 | 328 | 604 | 2775 |

### Threads, processor ms a second

|  | idle | map | salvo | raid | tower | fire | near | far | city | first |
|---|---|---|---|---|---|---|---|---|---|---|
| the whole game, by the system's own count | 1114.5 | 1133.7 | 3086.1 | 1997.5 | 2019.4 | 1829.5 | 3508.4 | 1644.7 | 2061.3 | 7082.6 |
| render | 985 | 999 | 991 | 991 | 992 | 993 | 975 | 992 | 991 | 935 |
| server | 56 | 55 | 135 | 125 | 87 | 74 | 165 | 87 | 145 | 225 |
| background | 8 | 5 | 852 | 606 | 664 | 631 | 994 | 328 | 604 | 2775 |
| collector | 9 | 11 | 91 | 45 | 47 | 18 | 180 | 52 | 99 | 195 |
| compiler | 33 | 44 | 840 | 148 | 61 | 36 | 926 | 116 | 105 | 2639 |
| the rest: a processor that draws, the profiler | 22 | 20 | 177 | 82 | 168 | 78 | 269 | 69 | 117 | 314 |

### Garbage of the render thread, MB/s

| system | idle | map | salvo | raid | tower | fire | near | far | city | first |
|---|---|---|---|---|---|---|---|---|---|---|
| ui |  | 99.41 | 0.05 |  |  |  |  |  |  |  |
| smoke | 0.13 |  | 17.08 | 15.83 | 13.59 | 13.47 | 24.32 | 25.16 | 25.61 | 24.43 |
| debris | 0.07 |  | 12.94 | 4.35 | 17.80 | 6.14 | 1.17 | 0.10 | 0.26 | 1.84 |
| the bench itself | 9.74 | 3.43 | 2.46 | 2.63 | 2.35 | 2.46 | 2.25 | 2.97 | 1.78 | 1.33 |
| strike |  | 6.38 |  |  |  | 0.04 |  |  |  |  |
| models | 0.07 | 5.71 | 0.42 | 1.20 | 0.11 | 1.00 |  | 0.06 | 0.08 | 0.21 |
| fire | 0.52 | 0.07 | 3.26 | 3.71 | 1.95 | 5.27 |  | 0.16 | 0.08 |  |
| nuke-server |  |  |  |  |  |  | 2.86 | 3.37 | 1.76 | 3.25 |
| fx-effects |  |  | 3.28 | 2.25 | 1.50 | 1.76 | 1.02 |  | 0.48 | 1.32 |
| fx-passes | 2.67 | 0.75 | 2.15 | 2.47 | 1.70 | 1.83 | 2.09 | 3.16 | 2.46 | 2.56 |
| nuke-air | 0.07 | 0.07 | 0.99 | 0.88 | 1.12 | 0.66 | 2.06 | 1.70 | 1.55 | 1.45 |
| scars |  |  |  | 0.01 |  | 0.09 | 1.72 |  | 0.34 | 1.12 |
| sound | 0.07 |  | 1.20 | 0.71 | 0.25 | 0.40 | 0.13 | 0.08 | 0.04 |  |
| flight |  |  | 0.34 | 1.16 | 0.04 | 1.11 |  |  |  |  |
| blast |  |  | 1.12 | 0.64 | 0.70 | 0.71 |  |  |  |  |
| scene | 0.48 | 0.07 | 0.65 | 0.58 | 0.75 | 0.68 | 0.40 | 0.89 | 0.40 | 0.76 |
| ruins |  |  |  | 0.04 | 0.08 |  | 0.72 | 0.16 | 0.84 | 0.57 |
| far | 0.67 | 0.07 | 0.15 | 0.22 | 0.26 | 0.18 | 0.27 | 0.20 | 0.14 |  |
| nuke-light | 0.13 | 0.15 | 0.16 | 0.19 | 0.16 |  | 0.27 | 0.42 | 0.33 | 0.53 |
| mixins | 0.07 |  | 0.13 | 0.01 |  |  | 0.21 |  |  | 0.21 |
| nuke-sound |  |  | 0.05 |  |  |  | 0.13 |  | 0.15 | 0.13 |
| other of ours | 0.09 | 0.13 |  | 0.06 | 0.08 | 0.04 |  | 0.08 |  | 0.13 |
| warhead |  |  | 0.05 | 0.09 | 0.00 | 0.12 |  |  |  |  |
| net-start |  |  | 0.04 | 0.04 | 0.02 | 0.04 |  |  |  |  |
| game | 77.67 | 26.08 | 35.81 | 36.81 | 33.23 | 28.13 | 27.06 | 16.03 | 13.95 | 23.55 |
| game: network | 6.53 | 3.06 | 1.45 | 1.59 | 0.86 | 0.66 | 1.88 | 1.69 | 0.79 | 0.98 |
| game: light |  |  | 4.27 | 2.82 | 3.14 | 3.86 | 2.67 |  | 0.14 | 1.70 |
| game: entities | 2.25 | 0.80 | 2.14 | 1.34 | 2.13 | 0.93 | 1.22 | 1.05 | 0.93 | 0.88 |
| game: building sections | 0.66 | 0.20 | 0.12 | 0.22 | 0.11 | 0.13 |  | 0.33 | 0.24 | 0.27 |
| **all** | 101.86 | 146.38 | 90.29 | 79.87 | 81.93 | 69.72 | 72.45 | 57.59 | 52.35 | 67.24 |

### Garbage of all threads, MB/s

| system | idle | map | salvo | raid | tower | fire | near | far | city | first |
|---|---|---|---|---|---|---|---|---|---|---|
| ui |  | 99.0 | 0.0 |  |  |  | 1.4 |  | 0.1 | 1.1 |
| ruins | 0.1 | 0.1 | 0.1 | 0.1 | 0.2 | 0.1 | 32.9 | 22.1 | 31.9 | 43.5 |
| smoke | 0.1 |  | 31.1 | 25.1 | 27.5 | 24.1 | 30.1 | 27.8 | 28.6 | 28.9 |
| debris | 0.1 |  | 27.9 | 13.8 | 29.3 | 15.8 | 3.1 | 0.1 | 0.6 | 3.9 |
| the bench itself | 9.7 | 3.4 | 2.5 | 2.7 | 2.4 | 2.5 | 2.3 | 3.1 | 1.8 | 1.4 |
| work | 0.0 | 0.0 | 0.2 | 0.1 | 0.3 | 0.1 | 2.2 | 0.5 | 1.3 | 6.6 |
| fire | 0.5 | 0.1 | 4.0 | 4.5 | 2.2 | 6.6 |  | 0.2 | 0.1 |  |
| strike |  | 6.4 | 0.8 | 1.3 | 0.2 | 0.1 | 1.8 | 0.8 | 2.9 | 1.9 |
| nuke-server |  | 0.1 | 0.0 | 0.0 |  | 0.0 | 6.0 | 3.7 | 3.7 | 6.0 |
| models | 0.1 | 5.7 | 0.4 | 1.2 | 0.1 | 1.0 |  | 0.1 | 0.1 | 0.2 |
| scars |  |  |  | 0.0 | 0.0 | 0.1 | 3.9 | 0.2 | 2.4 | 3.8 |
| flight |  |  | 2.5 | 3.5 | 0.4 | 1.4 | 0.7 | 0.2 | 0.2 | 0.6 |
| fx-effects |  |  | 3.3 | 2.3 | 1.5 | 1.8 | 1.0 |  | 0.5 | 1.3 |
| fx-passes | 2.6 | 0.7 | 2.1 | 2.5 | 1.7 | 1.8 | 2.1 | 3.2 | 2.5 | 2.5 |
| blast |  |  | 2.9 | 1.4 | 1.2 | 1.3 |  |  |  |  |
| other of ours | 0.1 | 0.1 | 0.9 | 1.3 | 0.2 | 0.2 | 2.4 | 0.4 | 0.8 | 2.1 |
| warhead |  |  | 1.8 | 2.2 | 0.8 | 1.8 |  |  |  |  |
| nuke-air | 0.1 | 0.1 | 1.0 | 0.9 | 1.1 | 0.7 | 2.2 | 1.8 | 1.6 | 1.5 |
| sound | 0.1 |  | 2.1 | 1.6 | 1.1 | 1.1 | 0.1 | 0.1 | 0.0 | 0.0 |
| scene | 0.5 | 0.1 | 0.6 | 0.6 | 0.8 | 0.7 | 0.4 | 0.9 | 0.4 | 0.8 |
| mixins | 0.1 |  | 0.2 | 0.1 |  |  | 0.4 | 0.3 | 0.1 | 0.7 |
| far | 0.7 | 0.1 | 0.1 | 0.2 | 0.3 | 0.2 | 0.3 | 0.2 | 0.1 |  |
| nuke-light | 0.1 | 0.1 | 0.2 | 0.2 | 0.2 |  | 0.3 | 0.4 | 0.3 | 0.5 |
| net-start |  |  | 0.3 | 0.3 | 0.1 | 0.1 | 0.0 | 0.0 | 0.1 | 0.2 |
| game: chunks, made and read | 0.1 | 0.1 | 32.3 | 54.1 | 20.0 | 6.7 | 143.7 | 46.8 | 131.6 | 142.4 |
| game | 79.4 | 27.8 | 38.3 | 40.2 | 34.8 | 29.7 | 29.2 | 17.6 | 16.7 | 30.1 |
| game: light |  |  | 22.7 | 34.8 | 9.2 | 7.8 | 30.8 | 18.0 | 64.1 | 24.8 |
| game: network | 6.6 | 3.3 | 1.8 | 1.9 | 1.2 | 1.0 | 3.5 | 1.9 | 1.3 | 2.6 |
| game: entities | 6.4 | 5.2 | 6.5 | 5.1 | 6.5 | 2.9 | 6.3 | 5.9 | 5.0 | 4.8 |
| game: building sections | 0.6 | 0.2 | 1.4 | 0.6 | 0.9 | 0.8 | 1.0 | 0.3 | 0.7 | 2.1 |
| **all** | 108.0 | 152.5 | 188.4 | 202.7 | 144.2 | 110.6 | 308.4 | 156.6 | 299.8 | 314.5 |

### The smoke's passes on the card, ms a frame

| system | idle | map | salvo | raid | tower | fire | near | far | city | first |
|---|---|---|---|---|---|---|---|---|---|---|
| march |  |  | 0.74 | 0.69 | 0.87 | 0.95 | 1.06 | 1.43 | 2.10 | 0.86 |
| front |  |  | 0.30 | 0.33 | 0.39 | 0.45 | 0.10 | 0.19 | 0.32 | 0.06 |
| composite |  |  | 0.21 | 0.18 | 0.33 | 0.32 | 0.35 | 0.14 | 0.23 | 0.36 |
| resolve |  |  | 0.08 | 0.06 | 0.11 | 0.11 | 0.14 | 0.02 | 0.04 | 0.15 |
| adv_m |  |  | 0.08 | 0.07 | 0.06 | 0.07 | 0.07 | 0.07 | 0.12 | 0.06 |
| wide |  |  | 0.03 | 0.02 | 0.04 | 0.04 | 0.08 | 0.01 | 0.02 | 0.09 |
| adv_u |  |  | 0.06 | 0.05 | 0.05 | 0.05 | 0.04 | 0.05 | 0.08 | 0.03 |
| apron |  |  | 0.05 | 0.04 | 0.04 | 0.05 | 0.03 | 0.03 | 0.07 | 0.03 |
| rim |  |  | 0.03 | 0.02 | 0.02 | 0.03 | 0.03 | 0.03 | 0.06 | 0.03 |
| smooth |  |  | 0.04 | 0.03 | 0.03 | 0.03 | 0.03 | 0.03 | 0.06 | 0.02 |
| coords |  |  | 0.04 | 0.03 | 0.03 | 0.03 | 0.03 | 0.03 | 0.06 | 0.02 |
| light |  |  | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.04 | 0.02 |
| weigh |  |  | 0.01 | 0.00 | 0.01 | 0.00 | 0.02 |  | 0.03 | 0.01 |
| p_init |  |  | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.03 | 0.01 |
| average |  |  | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.01 | 0.03 | 0.01 |
| shade |  |  | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.01 | 0.03 | 0.01 |
| ends |  |  | 0.03 | 0.02 | 0.02 | 0.02 | 0.01 | 0.01 | 0.02 | 0.01 |
| splat |  |  |  |  |  |  | 0.02 |  | 0.01 | 0.02 |
| p_apron |  |  | 0.02 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.02 | 0.01 |
| tiles |  |  | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 |
| lay |  |  | 0.01 | 0.01 | 0.02 | 0.02 | 0.02 | 0.01 | 0.02 | 0.02 |
| **all** | 0.00 | 0.00 | 1.89 | 1.70 | 2.15 | 2.33 | 2.20 | 2.22 | 3.55 | 1.92 |

<details><summary>idle: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| game: after_sky | 0.01 | 0.07 | 3.0 | 0.0 | 2.0 | 172.4 | 160.0 | 0.0 | 10.4 |
| game: after_solid_blocks | 0.04 | 0.03 | 10.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 2.4 |
| game: after_entities | 0.04 | 0.26 | 15.2 | 0.0 | 15.2 | 156847.3 | 156847.3 | 0.0 | 31.7 |
| layer, gathering | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 2.2 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| rest | 0.00 | 0.00 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |

| method (innermost of ours) | ms a second |
|---|---|
| render frame `FrameQueue.begin` (other of ours) | 10.9 |
| render frame `FxLayer.cpuNanos` (fx-passes) | 3.3 |
| render frame `FxLayer.replaced` (fx-passes) | 2.7 |
| render frame `Flames.draw` (fire) | 2.3 |
| render frame `WaterDecal.begin` (fx-passes) | 1.2 |
| render frame `OwnShader.apply` (scene) | 1.2 |
| render frame `FxLayer.draw` (fx-passes) | 0.9 |
| render frame `ClientNuclear$Active.strikeClock` (nuke-air) | 0.8 |
| render frame `FxLayer.pauses` (fx-passes) | 0.7 |
| render frame `FirstDraws.next` (debris) | 0.6 |
| render frame `IncomingClient.liftMessage` (other of ours) | 0.5 |
| render frame `Sweep.rehearse` (debris) | 0.5 |
| render frame `HeatPass$Frame.begin` (fx-passes) | 0.4 |
| render frame `NukeLight.frame` (nuke-light) | 0.4 |
| render frame `Scene.painted` (scene) | 0.3 |
| server - `NuclearStrikes.tick` (nuke-server) | 0.3 |
| render frame `WaveFalls.frame` (ruins) | 0.3 |
| render frame `RuinsAhead.frame` (ruins) | 0.3 |

| garbage | MB/s |
|---|---|
| render `FrameChain.read` (the bench itself): [J | 7.84 |
| render `FxLayer.replaced` (fx-passes): java.util.HashMap$EntrySpliterator | 0.71 |
| render `DevBench.new` (the bench itself): [B | 0.66 |
| render `FxLayer.replaced` (fx-passes): java.util.stream.ReferencePipeline$Head | 0.60 |
| render `FrameChain.read` (the bench itself): [Ljava.lang.String; | 0.53 |
| render `FxLayer.replaced` (fx-passes): java.util.stream.MatchOps$1MatchSink | 0.46 |
| render `FrameChain.read` (the bench itself): [[J | 0.33 |
| render `FarRenderer.view` (far): ua.zentix.incoming.client.far.FarView | 0.26 |
| render `WaterDecal.begin` (fx-passes): net.minecraft.world.phys.Vec3 | 0.26 |
| render `FxLayer.replaced` (fx-passes): java.util.stream.MatchOps$$Lambda+0x0000757964174ab0 | 0.20 |
| render `Sight$Air.at` (scene): ua.zentix.scene.light.Sight$Air | 0.20 |
| render `FarView.exposed` (far): ua.zentix.incoming.client.far.FarView | 0.20 |

</details>

<details><summary>idle: the longest frames and ticks, and what stood in each</summary>

- round 1, **frame 17.4 ms** at 11.36 s: processor 1.2, all threads stood still 16.1 (G1CollectForAllocation 16.1); before the drawing 16.4; card 0.1
    - 1.2 `game: RenderSectionManager.getRenderSection`
- round 1, **frame 3.2 ms** at 25.17 s: processor 3.1, all threads stood still 0.0; before the drawing 2.7; card 0.1
    - 1.6 `game: Minecraft.handler$zcl000$sodium$postRender > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 0.8 `game: Holder$Reference.is > ImmutableCollections$SetN.contains`
    - 0.8 `game: Level.dimensionType`
- round 1, **frame 3.1 ms** at 8.62 s: processor 3.1, all threads stood still 0.0; before the drawing 2.6; card 0.1
    - 2.1 `FrameQueue.begin < FrameQueue.hold [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `game: ClientChunkCache$Storage.getChunk > AtomicReferenceArray.get`
- round 1, **frame 3.1 ms** at 9.72 s: processor 3.1, all threads stood still 0.0; before the drawing 2.6; card 0.1
    - 2.1 `game: Minecraft.handler$zcl000$sodium$postRender > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `MatterDraw.prepare < Matter.tick < MatterGame.tick`
- round 1, **frame 3.0 ms** at 18.75 s: processor 3.0, all threads stood still 0.0; before the drawing 2.5; card 0.2
    - 1.0 `game: Minecraft.runTick > ./usr/lib/x86_64-linux-gnu/libc.so.6`
    - 1.0 `game: ShaderInstance.apply > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `game: Minecraft.runTick > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
- round 1, **client tick 0.8 ms** at 11.38 s: processor 0.8, all threads stood still 0.0
- round 1, **client tick 0.8 ms** at 9.17 s: processor 0.8, all threads stood still 0.0
    - 0.8 `game: ClientChunkCache$Storage.getIndex > Math.floorMod`
- round 1, **client tick 0.8 ms** at 12.87 s: processor 0.8, all threads stood still 0.0
    - 0.8 `game: BiomeManager.getFiddledDistance`
- round 1, **client tick 0.7 ms** at 9.37 s: processor 0.7, all threads stood still 0.0
    - 0.7 `StyleHint$Wait.begun < StyleHint.tick`
- round 1, **client tick 0.7 ms** at 13.47 s: processor 0.7, all threads stood still 0.0
    - 0.7 `VoiceBudget.select < ClientSounds.budget < ClientSounds.tick [.itable stub]`
- round 1, **server tick 4.4 ms** at 27.91 s: processor 4.4, all threads stood still 0.0
    - 1.1 `game: LevelChunk.getBlockState`
    - 1.1 `game: Level.dimensionType`
    - 1.1 `game: PalettedContainer$Strategy.getIndex`
    - 1.1 `game: Brain.startEachNonRunningBehavior > LinkedHashMap$LinkedHashIterator.nextNode`
- round 1, **server tick 4.2 ms** at 18.21 s: processor 4.2, all threads stood still 0.0
    - 1.0 `game: ChunkPos$1.tryAdvance > .itable stub`
    - 1.0 `game: PathNavigationRegion.getChunk`
    - 1.0 `game: SimpleBitStorage.cellIndex`
    - 1.0 `game: LinearPalette.valueFor`
- round 1, **server tick 3.7 ms** at 5.76 s: processor 3.7, all threads stood still 0.0
    - 1.2 `game: NodeEvaluator.getNode > Int2ObjectOpenHashMap.find`
    - 1.2 `game: BlockBehaviour$BlockStateBase.isPathfindable`
    - 1.2 `game: PalettedContainer.get`
- round 1, **server tick 3.6 ms** at 1.56 s: processor 3.5, all threads stood still 0.0
    - 1.2 `game: WalkNodeEvaluator.getNeighbors`
    - 1.2 `game: PathNavigationRegion.getChunk`
    - 1.2 `game: SimpleBitStorage.cellIndex`
- round 1, **server tick 3.5 ms** at 25.41 s: processor 3.5, all threads stood still 0.0
    - 1.2 `game: LivingEntity.collectEquipmentChanges > .vtable stub`
    - 1.2 `game: SectionPos.blockToSectionCoord`
    - 1.2 `game: FluidState.getType`
- round 2, **frame 17.4 ms** at 19.94 s: processor 0.9, all threads stood still 16.5 (G1CollectForAllocation 16.5); before the drawing 0.2, ours: at after_block_entities 16.6; card 0.1
- round 2, **frame 3.1 ms** at 16.27 s: processor 3.1, all threads stood still 0.0; before the drawing 2.7; card 0.1
    - 1.6 `game: Minecraft.runTick > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 0.8 `game: Minecraft.runTick > ./usr/lib/x86_64-linux-gnu/libc.so.6`
    - 0.8 `game: RenderType.draw > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
- round 2, **frame 3.0 ms** at 29.40 s: processor 3.0, all threads stood still 0.0; before the drawing 2.5; card 0.1
    - 2.0 `game: Minecraft.handler$zcl000$sodium$postRender > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `DevBench.cut < FrameChain.read < FrameChain.begin < DevBench.new [HashMap.hash]`
- round 2, **frame 3.0 ms** at 13.70 s: processor 3.0, all threads stood still 0.0; before the drawing 2.5; card 0.2
    - 2.0 `game: Minecraft.runTick > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `game: BiomeManager.getFiddledDistance`
- round 2, **frame 3.0 ms** at 13.90 s: processor 3.0, all threads stood still 0.0; before the drawing 2.5; card 0.2
    - 2.0 `game: Minecraft.handler$zcl000$sodium$postRender > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `game: Minecraft.runTick > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
- round 2, **client tick 0.9 ms** at 19.96 s: processor 0.9, all threads stood still 0.0
    - 0.9 `game: ClientLevel.tickNonPassenger > .itable stub`
- round 2, **client tick 0.8 ms** at 8.95 s: processor 0.8, all threads stood still 0.0
    - 0.8 `game: BiomeManager.getFiddle > Math.floorMod`
- round 2, **client tick 0.8 ms** at 2.90 s: processor 0.8, all threads stood still 0.0
    - 0.8 `game: BiomeManager.getFiddledDistance`
- round 2, **client tick 0.8 ms** at 2.55 s: processor 0.8, all threads stood still 0.0
- round 2, **client tick 0.7 ms** at 7.95 s: processor 0.7, all threads stood still 0.0
    - 0.7 `VoiceBudget.select < ClientSounds.budget < ClientSounds.tick [SpinedBuffer$OfPrimitive.asPrimitiveArray]`
- round 2, **server tick 3.9 ms** at 0.28 s: processor 3.9, all threads stood still 0.0
    - 1.0 `game: BlockBehaviour$BlockStateBase.getBlock`
    - 1.0 `game: WalkNodeEvaluator.getFloorLevel`
    - 1.0 `game: PathFinder.findPath > HashMap.putVal`
    - 1.0 `game: DistanceManager.shouldForceTicks > Long2ObjectOpenHashMap.get`
- round 2, **server tick 3.8 ms** at 23.23 s: processor 3.8, all threads stood still 0.0
    - 1.0 `game: PathNavigationRegion.getFluidState`
    - 1.0 `game: Level.isDebug`
    - 1.0 `game: ServerChunkCache.tickChunks`
    - 1.0 `game: LinearPalette.valueFor`
- round 2, **server tick 3.7 ms** at 25.58 s: processor 3.6, all threads stood still 0.0
    - 0.9 `game: WalkNodeEvaluator.getCachedPathType > Long2ObjectOpenHashMap.find`
    - 0.9 `game: ChunkMap.saveChunkIfNeeded > .[vdso]`
    - 0.9 `game: WalkNodeEvaluator.getFloorLevel`
    - 0.9 `game: Brain.getRunningBehaviors > HashMap$HashIterator.nextNode`
- round 2, **server tick 3.5 ms** at 1.23 s: processor 3.6, all threads stood still 0.0
    - 0.9 `game: WalkNodeEvaluator.getNeighbors`
    - 0.9 `game: PathTypeCache.get`
    - 0.9 `game: ChunkMap.saveChunkIfNeeded > Long2LongOpenHashMap.getOrDefault`
    - 0.9 `game: Level.dimensionType`
- round 2, **server tick 3.5 ms** at 2.18 s: processor 3.5, all threads stood still 0.0
    - 0.9 `game: Brain.startEachNonRunningBehavior > LinkedHashMap.sequencedKeySet`
    - 0.9 `game: Holder$Reference.is > Math.floorMod`
    - 0.9 `game: PalettedContainer$Strategy.getIndex`
    - 0.9 `game: Util.getNanos > JNI.invokeD`

</details>

<details><summary>map: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| game: after_sky | 0.01 | 0.07 | 3.0 | 0.0 | 2.0 | 197.2 | 160.0 | 0.0 | 10.4 |
| game: after_solid_blocks | 0.05 | 0.03 | 10.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 2.4 |
| game: after_entities | 0.05 | 0.29 | 16.8 | 0.0 | 16.8 | 176744.4 | 176744.4 | 0.0 | 35.1 |
| layer, gathering | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 2.2 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 2.2 |
| screen  | 0.63 | 1.19 | 139.0 | 0.0 | 150.0 | 59386.8 | 59292.0 | 0.0 | 204.4 |

| method (innermost of ours) | ms a second |
|---|---|
| render frame `Ui.panel` (ui) | 139.4 |
| render frame `Ui.slot` (ui) | 101.8 |
| render frame `MapScreen.drawSlot` (ui) | 84.8 |
| render frame `PushButton.renderWidget` (ui) | 61.2 |
| render frame `Ui.labelAt` (ui) | 59.6 |
| render frame `WeaponView$View.draw` (models) | 49.0 |
| render frame `MapScreen.text` (ui) | 47.1 |
| render frame `MapScreen.render` (ui) | 23.9 |
| render frame `MapScreen.sliders` (ui) | 23.4 |
| render frame `MapScreen.saidLines` (ui) | 8.8 |
| render frame `TilePages.flush` (ui) | 7.5 |
| render frame `MapSymbols.cross` (ui) | 5.5 |
| render frame `MapScreen.renderBackground` (ui) | 5.3 |
| render frame `TerrainTiles.render` (ui) | 5.1 |
| render frame `MapSymbols.arrow` (ui) | 4.5 |
| render frame `FrameQueue.begin` (other of ours) | 3.3 |
| render frame `OwnShader.apply` (scene) | 2.8 |
| render frame `Munitions.held` (strike) | 2.7 |

| garbage | MB/s |
|---|---|
| render `Ui.labelAt` (ui): net.minecraft.network.chat.Style | 7.07 |
| render `Ui.panel` (ui): java.lang.String | 6.98 |
| render `Ui.panel` (ui): [B | 6.94 |
| render `Munitions.held` (strike): com.google.common.collect.Iterators$ArrayItr | 6.02 |
| render `Ui.slot` (ui): [B | 4.15 |
| render `Ui.labelAt` (ui): [I | 4.11 |
| render `Ui.slot` (ui): java.lang.String | 3.45 |
| render `Ui.labelAt` (ui): net.minecraft.network.chat.TextColor | 3.25 |
| render `PushButton.renderWidget` (ui): [B | 2.99 |
| render `TerrainTiles.visible` (ui): ua.zentix.incoming.client.map.TerrainTiles$Key | 2.97 |
| render `FrameChain.read` (the bench itself): [J | 2.76 |
| render `WeaponView$View.draw` (models): java.lang.String | 2.64 |

</details>

<details><summary>map: the longest frames and ticks, and what stood in each</summary>

- round 1, **frame 19.1 ms** at 8.18 s: processor 2.2, all threads stood still 16.9 (G1CollectForAllocation 16.9); before the drawing 0.1, screen  18.5; card 0.8
    - 1.1 `game: 0x0000757964e98da0.run`
    - 1.1 `Ui.slot < MapScreen.drawSlot < MapScreen$1.renderWidget < MapScreen.render [RenderType.draw > ./usr/lib/x86_64-linux-gnu/libc.so.6]`
- round 1, **frame 4.2 ms** at 11.39 s: processor 4.2, all threads stood still 0.0; before the drawing 0.8, screen  2.9; card 2.4
    - 2.1 `MapScreen.drawSlot < MapScreen$1.renderWidget < MapScreen.render [RenderType.draw > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `Ui.labelAt < Ui.label < .. < MapScreen.renderBackground < MapScreen.render [ShaderInstance.apply > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `game: BiomeManager.getFiddle`
- round 1, **frame 4.1 ms** at 1.74 s: processor 4.1, all threads stood still 0.0; before the drawing 2.4, screen  1.3; card 0.9
    - 1.0 `FrameQueue.begin < FrameQueue.hold [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `Ui.slot < MapScreen.drawSlot < MapScreen$1.renderWidget < MapScreen.render [RenderType.draw > GL11C.nglDrawElements]`
    - 1.0 `game: ModelCuboid.shouldDrawFace`
    - 1.0 `game: BlockableEventLoop.tell > 6.pthread_cond_signal`
- round 1, **frame 4.1 ms** at 9.54 s: processor 4.1, all threads stood still 0.0; before the drawing 2.4, screen  1.1; card 0.7
    - 1.0 `game: MultiBufferSource$BufferSource.getBuffer > Object2ObjectLinkedOpenHashMap.get`
    - 1.0 `game: Minecraft.handler$zcl000$sodium$postRender > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `game: Minecraft.tick > 0x0000757964000c00.invokeSpecial`
    - 1.0 `Ui.slot < MapScreen.drawSlot < MapScreen$1.renderWidget < MapScreen.render [RenderType.draw > ByteBufferBuilder.isValid]`
- round 1, **frame 4.1 ms** at 15.44 s: processor 4.1, all threads stood still 0.0; before the drawing 2.4, screen  1.2; card 0.7
    - 2.0 `game: Minecraft.runTick > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `game: Style.withInsertion`
    - 1.0 `MapScreen.sliders < PushButton.renderWidget < MapScreen.render [ShaderInstance.apply > GL20C.glUseProgram]`
- round 1, **client tick 1.0 ms** at 8.20 s: processor 1.0, all threads stood still 0.0
    - 1.0 `game: ClientChunkCache.isValidChunk`
- round 1, **client tick 0.9 ms** at 25.09 s: processor 0.9, all threads stood still 0.0
    - 0.9 `TerrainTiles.prefetchInGameThread < TerrainTiles.tick [6.__clock_gettime]`
- round 1, **client tick 0.9 ms** at 26.29 s: processor 0.9, all threads stood still 0.0
    - 0.9 `game: ClientChunkCache$Storage.getIndex > Math.floorMod`
- round 1, **client tick 0.8 ms** at 6.54 s: processor 0.8, all threads stood still 0.0
    - 0.8 `game: BiomeManager.getBiome`
- round 1, **client tick 0.8 ms** at 6.44 s: processor 0.8, all threads stood still 0.0
    - 0.8 `game: BiomeManager.getFiddledDistance`
- round 1, **server tick 4.3 ms** at 6.67 s: processor 4.2, all threads stood still 0.0
    - 1.1 `game: ChunkPos$1.tryAdvance > .itable stub`
    - 1.1 `game: FluidState.getType`
    - 1.1 `game: PalettedContainer.get`
    - 1.1 `game: Util.getNanos > .[vdso]`
- round 1, **server tick 3.2 ms** at 4.77 s: processor 3.2, all threads stood still 0.0
    - 1.1 `game: Brain.startEachNonRunningBehavior`
    - 1.1 `game: Direction.getClockWise`
    - 1.1 `game: WalkNodeEvaluator.findAcceptedNode`
- round 1, **server tick 3.1 ms** at 28.32 s: processor 3.1, all threads stood still 0.0
    - 1.0 `game: PalettedContainer$Strategy.getIndex`
    - 1.0 `game: NonNullList.get`
    - 1.0 `game: PalettedContainer.get`
- round 1, **server tick 3.1 ms** at 21.62 s: processor 3.1, all threads stood still 0.0
    - 1.0 `game: Holder$Reference.is > Math.floorMod`
    - 1.0 `game: OffsetDoubleList.<init>`
    - 1.0 `game: WalkNodeEvaluator.checkNeighbourBlocks`
- round 1, **server tick 3.0 ms** at 14.27 s: processor 3.0, all threads stood still 0.0
    - 1.0 `game: EntitySection.getEntities > Iterators$1.hasNext`
    - 1.0 `game: PalettedContainer.get`
    - 1.0 `game: WalkNodeEvaluator.checkNeighbourBlocks`
- round 2, **frame 19.9 ms** at 14.26 s: processor 2.2, all threads stood still 17.6 (G1CollectForAllocation 17.6); before the drawing 0.1, screen  19.3; card 18.9
    - 1.1 `MapScreen.saidLines < MapScreen.buildOrder < .. < MapScreen.renderBackground < MapScreen.render [TranslatableContents.decompose > ImmutableList.asImmutableList]`
    - 1.1 `PushButton.renderWidget < MapScreen.render [GuiGraphics.innerBlit > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
- round 2, **frame 4.7 ms** at 25.09 s: processor 4.7, all threads stood still 0.0; before the drawing 2.1, screen  2.1; card 0.7
    - 1.2 `Ui.panel < MapScreen.render [GuiGraphics.innerBlit > ./usr/lib/x86_64-linux-gnu/libc.so.6]`
    - 1.2 `TerrainTiles.nextPartial < TerrainTiles.prefetchInGameThread < TerrainTiles.tick [so.RelocIterator::initialize]`
    - 1.2 `TerrainTiles.prefetchInGameThread < TerrainTiles.tick [.[vdso]]`
    - 1.2 `TerrainTiles.shade < TerrainTiles.paint < .. < MapScreen.renderBackground < MapScreen.render`
- round 2, **frame 4.1 ms** at 20.74 s: processor 4.1, all threads stood still 0.0; before the drawing 2.4, screen  1.2; card 0.7
    - 1.0 `game: Minecraft.handler$zcl000$sodium$postRender > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `game: BiomeManager.getFiddledDistance`
    - 1.0 `Ui.panel < MapScreen.render [ShaderInstance.clear > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `game: Minecraft.runTick > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
- round 2, **frame 3.8 ms** at 25.05 s: processor 3.8, all threads stood still 0.0; before the drawing 0.1, screen  3.2; card 0.7
    - 0.9 `MapScreen.render [GuiGraphics.pose]`
    - 0.9 `Ui.labelAt < Ui.label < .. < MapScreen.note < MapScreen.render [RenderType.draw > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 0.9 `LoadedChunksTerrain$1.column < TerrainTiles.build < .. < MapScreen.renderBackground < MapScreen.render`
    - 0.9 `DustTop.top < LoadedChunksTerrain$1.column < .. < MapScreen.renderBackground < MapScreen.render [LinearPalette.valueFor]`
- round 2, **frame 3.6 ms** at 25.04 s: processor 3.6, all threads stood still 0.0; before the drawing 0.1, screen  3.0; card 0.6
    - 1.2 `TerrainTiles$Columns.sameAs < TerrainTiles.apply < .. < MapScreen.renderBackground < MapScreen.render`
    - 1.2 `TerrainTiles.paint < TerrainTiles.upload < .. < MapScreen.renderBackground < MapScreen.render`
    - 1.2 `Ui.panel < MapScreen.render [GuiGraphics.innerBlit > 0.eglGetCurrentContext]`
- round 2, **client tick 1.9 ms** at 25.09 s: processor 1.9, all threads stood still 0.0
    - 1.0 `TerrainTiles.nextPartial < TerrainTiles.prefetchInGameThread < TerrainTiles.tick [so.RelocIterator::initialize]`
    - 1.0 `TerrainTiles.prefetchInGameThread < TerrainTiles.tick [.[vdso]]`
- round 2, **client tick 1.0 ms** at 7.79 s: processor 0.9, all threads stood still 0.0
    - 0.9 `game: Minecraft.tick > .itable stub`
- round 2, **client tick 1.0 ms** at 14.29 s: processor 1.0, all threads stood still 0.0
    - 1.0 `TerrainTiles$Layer.create < TerrainTiles.tick [HashMap.computeIfAbsent]`
- round 2, **client tick 0.8 ms** at 0.39 s: processor 0.8, all threads stood still 0.0
    - 0.8 `game: BiomeManager.getFiddle`
- round 2, **client tick 0.8 ms** at 0.79 s: processor 0.8, all threads stood still 0.0
    - 0.8 `game: BiomeManager.getFiddledDistance`
- round 2, **server tick 3.8 ms** at 23.50 s: processor 3.8, all threads stood still 0.0
    - 1.0 `game: PathNavigationRegion.getBlockState`
    - 1.0 `game: PathfindingContext.getPathTypeFromState`
    - 1.0 `game: Level.dimensionType`
    - 1.0 `game: Holder$Reference.is`
- round 2, **server tick 3.3 ms** at 9.20 s: processor 3.3, all threads stood still 0.0
    - 1.1 `game: PathTypeCache.get`
    - 1.1 `game: GateBehavior.doStop > .itable stub`
    - 1.1 `game: ChunkMap.processUnloads`
- round 2, **server tick 3.0 ms** at 28.10 s: processor 3.0, all threads stood still 0.0
    - 1.0 `game: SectionPos.asLong`
    - 1.0 `game: TagKey.equals > 0x000072eb6c158c00.invoke`
    - 1.0 `game: WalkNodeEvaluator.checkNeighbourBlocks > IBlockStateExtension.getAdjacentBlockPathType`
- round 2, **server tick 3.0 ms** at 2.30 s: processor 3.0, all threads stood still 0.0
    - 1.0 `game: NodeEvaluator.getNode > Int2ObjectOpenHashMap.find`
    - 1.0 `game: TagKey.hashCode > Objects.hashCode`
    - 1.0 `game: ChunkPos$1.tryAdvance > Sink$ChainedReference.end`
- round 2, **server tick 2.9 ms** at 2.35 s: processor 2.9, all threads stood still 0.0
    - 1.0 `game: Holder$Reference.is > Math.floorMod`
    - 1.0 `game: WalkNodeEvaluator.checkNeighbourBlocks > IBlockStateExtension.getAdjacentBlockPathType`
    - 1.0 `game: HurtBySensor.doTick`

</details>

<details><summary>salvo: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| ours: before the frame | 0.00 | 0.02 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.3 |
| game: after_sky | 0.01 | 0.09 | 3.0 | 0.0 | 2.1 | 224.4 | 160.0 | 0.0 | 27.7 |
| game: after_solid_blocks | 0.05 | 0.07 | 12.9 | 0.0 | 0.1 | 30769.2 | 381.7 | 0.0 | 4.7 |
| game: after_entities | 0.04 | 0.28 | 13.6 | 0.0 | 13.6 | 154048.3 | 154048.3 | 0.0 | 29.6 |
| ours: at after_entities | 0.00 | 0.14 | 0.8 | 0.0 | 0.8 | 65763.4 | 65763.4 | 0.0 | 35.7 |
| ours: at after_block_entities | 0.30 | 0.22 | 8.8 | 10.6 | 0.0 | 705.4 | 2190.1 | 0.0 | 9.8 |
| game: after_translucent_blocks | 0.05 | 0.03 | 0.4 | 0.0 | 0.4 | 6106.9 | 6106.9 | 0.0 | 5.7 |
| game: after_particles | 0.03 | 0.15 | 0.8 | 0.0 | 0.8 | 97191.6 | 97198.6 | 0.0 | 58.9 |
| layer, gathering | 0.00 | 0.34 | 0.0 | 0.0 | 0.1 | 864.2 | 432.1 | 0.0 | 3.6 |
| models | 0.03 | 0.09 | 41.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.0 |
| models, depth | 0.04 | 0.05 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 0.8 |
| heat | 0.13 | 0.04 | 1.1 | 0.0 | 1.1 | 53.5 | 53.5 | 0.0 | 0.8 |
| smoke | 1.98 | 0.56 | 1.0 | 29.3 | 1.3 | 20413.8 | 3.6 | 1.2 | 55.9 |
| probes | 0.01 | 0.02 | 0.4 | 0.0 | 0.4 | 70.8 | 70.8 | 0.0 | 0.3 |
| quads | 0.16 | 0.29 | 4.9 | 0.0 | 9.0 | 281145.1 | 192271.7 | 0.0 | 4.9 |
| bloom | 0.04 | 0.06 | 4.6 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.4 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| rest | 0.00 | 0.00 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `BrickCells.join` (smoke) | 94.0 |
| background - `GasBricks$Cells.brick` (smoke) | 65.1 |
| background - `BrickCells.lines` (smoke) | 60.3 |
| render frame `GlKeep.<init>` (smoke) | 44.8 |
| background - `CellPyramid.keep` (smoke) | 44.0 |
| background - `BrickCells.border` (smoke) | 31.5 |
| background - `Coarse.solve` (debris) | 27.0 |
| render frame `FallsShown.put` (debris) | 19.1 |
| render frame `MatterGl.run` (smoke) | 17.7 |
| background - `GasUnit.border` (smoke) | 16.7 |
| background - `Panes.glass` (debris) | 14.8 |
| render frame `SceneDepth.update` (scene) | 14.2 |
| background - `Solids.step` (debris) | 14.2 |
| render frame `FallsShown.draw` (debris) | 13.0 |
| background - `Panes.look` (debris) | 12.7 |
| render frame `FarModels.withAtlasBound` (models) | 12.7 |
| background - `BrickCells.flat` (smoke) | 12.7 |
| background - `Split$Crew.run` (debris) | 12.3 |

| garbage | MB/s |
|---|---|
| background `BrickCells.of` (smoke): [B | 10.02 |
| render `FallsShown.draw` (debris): java.util.ArrayList$Itr | 5.57 |
| render `Country.spread` (smoke): [D | 2.44 |
| render `Country.of` (smoke): [D | 2.38 |
| render `FallsShown.draw` (debris): org.joml.Matrix3f | 2.35 |
| render `FrameChain.read` (the bench itself): [J | 2.09 |
| background `CellPyramid.unit` (smoke): [B | 1.46 |
| background `CellPyramid.border` (smoke): [S | 1.45 |
| background `Store.doubles` (debris): [D | 1.40 |
| render `PieceMesh.face` (debris): [F | 1.14 |
| background `Store.ints` (debris): [I | 1.01 |
| render `FallsShown.draw` (debris): ua.zentix.destruction.client.FallsShown$Placed | 1.00 |

</details>

<details><summary>salvo: the longest frames and ticks, and what stood in each</summary>

- round 1, **frame 52.6 ms** at 44.37 s: processor 12.8, all threads stood still 39.8 (G1TryInitiateConcMark 39.8); before the drawing 0.2, game: after_particles 43.0, layer, gathering 1.9, smoke 2.1; card 52.3
    - 1.0 `FrameQueue.begin < FrameQueue.hold [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `game: LevelRenderer.renderLevel > Matrix4fStack.popMatrix`
    - 1.0 `Puffs.end < Puffs.lines < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `game: so.Method::is_method_handle_intrinsic`
    - 1.0 `FallsShown.draw < DestructionClient.new`
    - 1.0 `GameBlocks.frame < Matter.advance < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `game: SkyLightSectionStorage.getLightValue > Long2IntOpenHashMap.get`
    - 1.0 `FxQuads$FarFirst.sort < FxQuads.order < .. < FxLayer.draw < FxLayer.render`
- round 1, **frame 48.1 ms** at 15.92 s: processor 39.0, all threads stood still 0.0; before the drawing 16.8, game: after_sky 2.2, ours: at after_entities 14.0, layer, gathering 1.6, smoke 9.5; card 14.1
    - 1.9 `PieceMesh.<init> < Making$Looks.mesh < .. < FallsShown.draw < DestructionClient.new`
    - 1.9 `Shown$Ahead.<init> < Shown.read < .. < Events.hear < Running.hear`
    - 1.9 `ClientGas.solid < GameBlocks.open < .. < FxLayer.draw < FxLayer.render`
    - 1.9 `PieceMesh.corner < PieceMesh.face < .. < FallsShown.draw < DestructionClient.new`
    - 1.9 `MatterGrid.loose < MatterGrid.make < .. < FxLayer.draw < FxLayer.render`
    - 1.9 `PieceMesh.face < PieceMesh.<init> < .. < FallsShown.draw < DestructionClient.new`
    - 1.9 `Vacated$Made.stands < Vacated.fit < .. < Events.hear < Running.hear [ArraysSupport.vectorizedMismatch]`
    - 1.9 `Vacated$Made.put < Vacated.go < .. < Events.hear < Running.hear`
- round 1, **frame 47.8 ms** at 16.73 s: processor 8.7, all threads stood still 38.8 (G1TryInitiateConcMark 38.8); before the drawing 0.3, ours: at after_entities 40.0, ours: at after_block_entities 1.6, smoke 1.7; card 7.6
    - 1.9 `game: so.CodeHeap::find_blob`
    - 1.0 `game: .flush_icache_stub`
    - 1.0 `game: Minecraft.runTick > 6.recvmsg`
    - 1.0 `FallsShown.draw < DestructionClient.new [RenderType.draw > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `MatterGl$Watch.mark < MatterGl$Watch.frame < .. < FxLayer.draw < FxLayer.render [ArrayList.add]`
    - 1.0 `Flow.dispatch < Flow.run < .. < Scene.painted < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `game: RenderType.draw > ./usr/lib/x86_64-linux-gnu/libc.so.6`
    - 1.0 `OpenAir.update < OpenAir.around < .. < FxLayer.draw < FxLayer.render [DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get]`
- round 1, **frame 45.3 ms** at 39.50 s: processor 8.4, all threads stood still 36.9 (G1CollectForAllocation 36.9); before the drawing 2.3, ours: at after_entities 38.1, ours: at after_block_entities 1.0; card 45.3
    - 1.2 `Mix.at < Ear.tick < Senses.tick < SceneClient.new`
    - 1.2 `FallsShown.draw < DestructionClient.new`
    - 1.2 `game: SingleQuadParticle.sodium$emitVertices > BufferBuilder.push`
    - 1.2 `SoundFilters.open < Occlusion.open < EngineSound.tick [ClientChunkCache$Storage.getChunk]`
    - 1.2 `MatterGl$Program.at < MatterGl$Program.f3 < .. < FxLayer.draw < FxLayer.render [HashMap.computeIfAbsent]`
    - 1.2 `FarModels.withAtlasBound < FarModels.render < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.2 `Flow.dispatch < Flow.run < .. < Scene.painted < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
- round 1, **frame 43.6 ms** at 54.60 s: processor 9.8, all threads stood still 33.8 (G1CollectForAllocation 33.8); before the drawing 37.0, ours: at after_block_entities 1.6, layer, gathering 1.2; card 7.7
    - 1.1 `SmokeTubes.cut < SmokeTubes.piece < .. < FxLayer.draw < FxLayer.render`
    - 1.1 `FrameChain.read < FrameChain.begin < DevBench.new [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.1 `game: ParticleEngine.render > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.1 `game: BiomeManager.getFiddle`
    - 1.1 `game: RenderType.draw > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.1 `ClientSounds$Tracked.kill < ClientSounds.hear < ClientSounds.tick [0x0000757965a48de0.accept]`
    - 1.1 `FxQuads.screen < HalfPass.draw < FxLayer.draw < FxLayer.render [Unsafe.getFloat]`
    - 1.1 `Flow.read < Flow.run < .. < Scene.painted < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
- round 1, **client tick 36.7 ms** at 54.60 s: processor 2.9, all threads stood still 33.8 (G1CollectForAllocation 33.8)
    - 1.5 `game: BiomeManager.getFiddle`
    - 1.5 `ClientSounds$Tracked.kill < ClientSounds.hear < ClientSounds.tick [0x0000757965a48de0.accept]`
- round 1, **client tick 18.7 ms** at 16.00 s: processor 16.3, all threads stood still 0.0
    - 1.4 `Ear.shot < BlastSound.arrive < .. < Effects.run < Effects.tick [so.CodeCache::make_marked_nmethods_deoptimized]`
    - 1.4 `BlastPulse.render < BlastSound.arrive < .. < Effects.run < Effects.tick`
    - 1.4 `FlightTracks.track < FlightTracks.receive < FlightTracks.play < FlightTracks.tick [UUID.equals]`
    - 1.4 `Envelope.biquad < Envelope.kWeight < .. < Effects.run < Effects.tick`
    - 1.4 `Mix$Blast.power < Mix$Blast.squares < .. < Effects.run < Effects.tick`
    - 1.4 `Envelope.power < Envelope.both < .. < Effects.run < Effects.tick`
    - 1.4 `game: LinearCongruentialGenerator.next`
    - 1.4 `OwnSources.create < OwnSources.effects < .. < Effects.run < Effects.tick [./tmp/lwjgl_root/3.3.3+5/x64/libopenal.so]`
- round 1, **client tick 14.6 ms** at 44.50 s: processor 7.5, all threads stood still 7.1 (G1PauseRemark 7.1)
    - 0.9 `BlastEffects$Clod.move [SimpleBitStorage.cellIndex]`
    - 0.9 `Hearths.tick < FireClient.new [LegacyRandomSource.next]`
    - 0.9 `BlastEffects$Clod.move [OffsetDoubleList.getDouble > .itable stub]`
    - 0.9 `OpenBox.clear < BlastEffects$Clod.move [SimpleBitStorage.get]`
    - 0.9 `game: BiomeManager.getFiddle`
    - 0.9 `BlastEffects$Clod.move [LevelChunk.getBlockState]`
    - 0.9 `game: LivingEntity.aiStep`
    - 0.9 `FarFlightView.blocked < FarBlasts.clear < FarBlasts.tick < FarRenderer.tick [BlockBehaviour$BlockStateBase.getBlock]`
- round 1, **client tick 10.3 ms** at 32.05 s: processor 10.2, all threads stood still 0.0
    - 1.1 `game: ClientChunkCache$Storage.getChunk`
    - 1.1 `BlastEffects$Clod.move`
    - 1.1 `Exposure.shape < Exposure.of < .. < Effects.run < Effects.tick`
    - 1.1 `Fragments.craftNear < BlastEffects$Clod.move [Long2BooleanOpenHashMap.containsKey]`
    - 1.1 `Fragments$Fragment.tick [ChunkAccess.getMinBuildHeight]`
    - 1.1 `FlightTrack.at < Acoustics.distance < .. < ClientSounds.hear < ClientSounds.tick`
    - 1.1 `game: OffsetDoubleList.getDouble > .itable stub`
    - 1.1 `OpenBox.clear < BlastEffects$Clod.move [LevelChunkSection.getBlockState]`
- round 1, **client tick 9.3 ms** at 32.01 s: processor 9.2, all threads stood still 0.0
    - 1.0 `OpenBox.clear < BlastEffects$Clod.move`
    - 1.0 `Fragments.tick < FarthestPool.purge`
    - 1.0 `Exposure.shape < Exposure.of < .. < Effects.run < Effects.tick`
    - 1.0 `SoundFilters.open < Occlusion.open < EngineSound.tick [Level.getChunk]`
    - 1.0 `Ejecta.from < Ejecta.pieces < .. < Effects.run < Effects.tick [FdLibm.__HI]`
    - 1.0 `BlastEffects$Clod.move [PalettedContainer.get]`
    - 1.0 `game: Level.dimensionType`
    - 1.0 `game: BlockCollisions.getChunk > .itable stub`
- round 1, **server tick 30.8 ms** at 15.95 s: processor 26.3, all threads stood still 0.0
    - 7.9 `game: so.CodeHeap::next_used`
    - 2.6 `game: ./usr/lib/x86_64-linux-gnu/libc.so.6`
    - 1.3 `game: PersistentEntitySectionManager.processUnloads > so.Bytecode_invoke::static_target`
    - 1.3 `Aloft$Nbt.write [so.PcDescContainer::find_pc_desc_internal]`
    - 1.3 `game: ChunkMap.anyPlayerCloseEnoughForSpawning`
    - 1.3 `Aloft$Nbt.write [so.nmethod::is_unloading]`
    - 1.3 `ChunkSaves.onSave [ListTag.getCompound]`
    - 1.3 `game: ./root/incoming/mod/run/client/config/spark/tmp-client/spark-14aed59b1a9e5-libasyncProfiler.so.tmp (deleted)`
- round 1, **server tick 26.0 ms** at 16.10 s: processor 25.6, all threads stood still 0.0
    - 5.1 `Craters$Ignition.portion < Craters$Ignition.step < .. < WorkScheduler$1.work < Lanes.beforeWorld`
    - 2.0 `FragmentTrace.trace < FragmentStrike.trace < .. < WorkScheduler$1.work < Lanes.beforeWorld [Vec3i.setX]`
    - 2.0 `FragmentStrike.trace < FragmentStrike.step < .. < WorkScheduler$1.work < Lanes.beforeWorld`
    - 1.0 `BlockLighting$Batch.ready < BlockLighting$Batch.advance < .. < WorkScheduler$1.work < Lanes.beforeWorld [ServerChunkCache.getChunkNow]`
    - 1.0 `game: ChunkPos$1.tryAdvance > Spliterator$OfInt.tryAdvance`
    - 1.0 `Autopilot.overflight < Autopilot$Sightline.masked < .. < VirtualFlights.tick < StrikeWorld.onLevelTick`
    - 1.0 `game: so.vframeStreamCommon::fill_from_frame`
    - 1.0 `FragmentTrace.trace < FragmentStrike.trace < .. < WorkScheduler$1.work < Lanes.beforeWorld [PalettedContainer.get]`
- round 1, **server tick 25.2 ms** at 10.70 s: processor 25.2, all threads stood still 0.0
    - 9.1 `game: PalettedContainer.swapPalette`
    - 2.0 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
    - 2.0 `AreaLoader.drainReleases < AreaLoader.tick < StrikeWorld.onLevelTick [ChunkMap.getUpdatingChunkIfPresent > Long2ObjectLinkedOpenHashMap.get]`
    - 2.0 `game: PalettedContainer.pack`
    - 1.0 `game: ChunkSerializer.write > Encoder$4.encode`
    - 1.0 `game: ResourceLocation.toString > String.getBytes`
    - 1.0 `game: PersistentEntitySectionManager.canPositionTick > Long2ObjectOpenHashMap.get`
    - 1.0 `game: ChunkSerializer.write`
- round 1, **server tick 23.7 ms** at 40.50 s: processor 23.7, all threads stood still 0.0
    - 11.9 `game: PalettedContainer.swapPalette`
    - 2.0 `game: PalettedContainer.pack`
    - 1.0 `game: ChunkPos$1.tryAdvance > ReferencePipeline$7$1.cancellationRequested`
    - 1.0 `game: MappedRegistry.registrationInfo`
    - 1.0 `Heap.tick [ResourceLocation.equals > String.equals]`
    - 1.0 `game: ListTag.<init> > Lists.newArrayList`
    - 1.0 `FlightController.lineDive < MissileAutopilot.fly < .. < VirtualFlights.tick < StrikeWorld.onLevelTick`
    - 1.0 `game: ChunkSerializer.write > Codec$2.encode`
- round 1, **server tick 23.3 ms** at 64.75 s: processor 23.3, all threads stood still 0.0
    - 9.1 `game: PalettedContainer.swapPalette`
    - 2.0 `game: SimpleBitStorage.unpack`
    - 1.0 `game: ResourceLocation.toString > String.getBytes`
    - 1.0 `game: VoxelShape.move`
    - 1.0 `game: SectionStorage.get > Long2ObjectOpenHashMap.get`
    - 1.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.0 `game: ChunkSerializer.write > .vtable stub`
    - 1.0 `game: ChunkSerializer.write`
- round 2, **frame 53.5 ms** at 43.81 s: processor 6.9, all threads stood still 46.5 (G1CollectForAllocation 46.5); before the drawing 0.8, quads 47.7; card 46.0
    - 1.0 `NukePall.sky < NukePall.sun < .. < FxLayer.draw < FxLayer.render [ClientChunkCache$Storage.inRange]`
    - 1.0 `game: Minecraft.runTick > 6.getpid`
    - 1.0 `FxQuads.apply < FxQuads.passBegin < .. < FxLayer.draw < FxLayer.render [ShaderInstance.setSampler > HashMap.putVal]`
    - 1.0 `FallsShown.put < FallsShown.draw < DestructionClient.new`
    - 1.0 `Puffs.inner < Puffs.end < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `game: DataLayerStorageMap.getLayer > HashCommon.mix`
    - 1.0 `game: Particle.getRenderBoundingBox`
- round 2, **frame 52.8 ms** at 52.25 s: processor 10.1, all threads stood still 42.7 (G1TryInitiateConcMark 42.7); before the drawing 0.2, ours: at after_entities 1.1, smoke 3.3, quads 44.0; card 51.6
    - 1.0 `game: TextureAtlasSprite.getV`
    - 1.0 `Givers.aside < MatterEngine.whose < .. < FxLayer.draw < FxLayer.render [ArrayList$Itr.hasNext]`
    - 1.0 `Thermal.between < Thermal.at < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `GameBlocks.full < MatterBlocks.way < .. < FxLayer.draw < FxLayer.render [Level.dimensionType]`
    - 1.0 `FallsShown.stands < FallsShown.hidden < FallsShown.draw < DestructionClient.new`
    - 1.0 `FxBloom.draw < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `GlKeep.<init> < Flames.draw < Scene.painted < FxLayer.render [6.getpid]`
    - 1.0 `FxQuads.screenRect < FxQuads.screen < .. < FxLayer.draw < FxLayer.render`
- round 2, **frame 51.5 ms** at 31.87 s: processor 16.3, all threads stood still 35.1 (G1TryInitiateConcMark 35.1); before the drawing 5.0, smoke 41.2, quads 1.2; card 34.2
    - 1.0 `BlastSound.arrive < BlastEffects$Timeline.arrive < .. < Effects.run < Effects.tick`
    - 1.0 `game: EntityRenderer.renderCuboid > MemoryStack.nmalloc`
    - 1.0 `Emission.highs < Emission.heard < .. < ClientSounds.hear < ClientSounds.tick [.libmPow]`
    - 1.0 `game: so.nmethod::oops_do`
    - 1.0 `NearLitter.scatter < NearLitter.spawn < .. < Effects.run < Effects.tick [HashMap.computeIfAbsent]`
    - 1.0 `MatterPicture.tiles < MatterPicture.draw < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `Costs.read < Costs.begin < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `MatterEngine.act < MatterEngine.listen < .. < FxLayer.draw < FxLayer.render [HashMap.putVal]`
- round 2, **frame 44.8 ms** at 17.34 s: processor 8.6, all threads stood still 35.5 (G1TryInitiateConcMark 35.5); before the drawing 0.2, game: after_sky 36.7, game: after_solid_blocks 1.3, game: after_entities 1.1, smoke 1.5; card 6.7
    - 1.9 `game: so.nmethod::oops_do`
    - 1.0 `game: .flush_icache_stub`
    - 1.0 `game: so.BarrierSetNMethod::supports_entry_barrier`
    - 1.0 `FxQuads.quad < FxQuads.tube < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `game: ShaderInstance.apply > 6.__errno_location`
    - 1.0 `game: OcclusionCuller.initWithinWorld`
    - 1.0 `game: so.BarrierSetNMethod::nmethod_stub_entry_barrier`
    - 1.0 `FxBloom.pass < FxBloom.halo < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
- round 2, **frame 40.7 ms** at 13.55 s: processor 37.9, all threads stood still 0.0; before the drawing 32.8, layer, gathering 3.6, heat 1.5; card 7.6
    - 2.2 `Ear.clock < BlastEffects$Timeline.<init> < .. < Replay.event < IncomingNetwork.register [so.CodeHeap::next_used]`
    - 2.2 `LocalWind.run < LocalWind.filter < .. < Replay.event < IncomingNetwork.register`
    - 1.1 `Particles.burst < BlastEffects.fuelDrops < .. < Replay.event < IncomingNetwork.register [LavaParticle$Provider.createParticle > so.CodeHeap::next_used]`
    - 1.1 `FrontLitter.spawn < BlastEffects$Timeline.litter < .. < Replay.event < IncomingNetwork.register`
    - 1.1 `Room.way < Room.closed < .. < Replay.event < IncomingNetwork.register [so.ClassLoaderData::ChunkedHandleList::oops_do]`
    - 1.1 `BlastLitter.kick < FrontLitter.spawn < .. < Replay.event < IncomingNetwork.register`
    - 1.1 `FragmentHits.show < BlastEffects$FragmentQueue.tick < .. < Replay.event < IncomingNetwork.register`
    - 1.1 `Condensation.lines < CloudModel.fog < .. < FxLayer.draw < FxLayer.render [so.AccessInternal::PostRuntimeDispatch<G1BarrierSet::AccessBarrier<544868ul, G1BarrierSet>, (AccessInternal::BarrierType)2, 544868ul>::oop_access_barrier]`
- round 2, **client tick 18.1 ms** at 13.82 s: processor 16.8, all threads stood still 0.0
    - 1.1 `BlastSound.arrive < BlastEffects$Timeline.arrive < .. < Effects.run < Effects.tick`
    - 1.1 `BlastPulse.render < BlastSound.arrive < .. < Effects.run < Effects.tick`
    - 1.1 `Envelope.biquad < Envelope.kWeight < .. < Effects.run < Effects.tick`
    - 1.1 `Envelopes.energy < Ear.layer < .. < Effects.run < Effects.tick [WeighedSoundEvents.getWeight]`
    - 1.1 `OwnSources.create < OwnSources.effects < .. < Effects.run < Effects.tick [./tmp/lwjgl_root/3.3.3+5/x64/libopenal.so]`
    - 1.1 `Ear.play < BlastSound.arrive < .. < Effects.run < Effects.tick [ChannelAccess.createHandle]`
    - 1.1 `NearLitter.exposed < NearLitter.scatter < .. < Effects.run < Effects.tick [so.MemAllocator::Allocation::notify_allocation_jvmti_sampler]`
    - 1.1 `Fragments$Fragment.tick [SectionPos.blockToSectionCoord]`
- round 2, **client tick 15.5 ms** at 35.52 s: processor 15.5, all threads stood still 0.0
    - 4.1 `BlastEffects$Clod.move [BlockCollisions.computeNext]`
    - 3.1 `game: BlockCollisions.computeNext`
    - 1.0 `game: ParticleEngine.tickParticleList > ArrayDeque.inc`
    - 1.0 `game: BlockBehaviour$BlockStateBase.getBlock`
    - 1.0 `BlastEffects$Clod.move [BlockCollisions.computeNext > .I2C/C2I adapters]`
    - 1.0 `Thermal$Rise.at < Thermal.radius < .. < FxParticle.tick < FxPool.tick`
    - 1.0 `Fragments$Fragment.move < Fragments$Fragment.tick [Shapes.block]`
    - 1.0 `SoundFilters.open < Occlusion.open < EngineSound.tick [Level.getChunk]`
- round 2, **client tick 10.6 ms** at 35.33 s: processor 10.5, all threads stood still 0.0
    - 1.9 `OpenBox.clear < BlastEffects$Clod.move`
    - 1.0 `WeaponSpec$Airframe.noise < EngineSound.noise < .. < ClientSounds.hear < ClientSounds.tick`
    - 1.0 `game: ParticleEngine.tickParticleList > ArrayDeque.inc`
    - 1.0 `Stability.sigmaZ < Thermal.sigmaV < .. < FxParticle.tick < FxPool.tick`
    - 1.0 `game: ClientChunkCache$Storage.inRange`
    - 1.0 `game: Entity.move > .itable stub`
    - 1.0 `OpenBox.clear < Fragments$Fragment.move < Fragments$Fragment.tick [LevelReader.getMinBuildHeight]`
    - 1.0 `OpenBox.clear < FxParticle.open < .. < Shares.take < Shares.run [Heightmap.getFirstAvailable]`
- round 2, **client tick 10.2 ms** at 35.42 s: processor 10.0, all threads stood still 0.0
    - 2.0 `OpenBox.clear < BlastEffects$Clod.move`
    - 2.0 `game: BlockCollisions.computeNext`
    - 1.0 `game: LinearCongruentialGenerator.next`
    - 1.0 `FarFlightView.blocked < FarBlasts.clear < FarBlasts.tick < FarRenderer.tick [BlockGetter.traverseBlocks]`
    - 1.0 `BlastEffects$Clod.move [BlockCollisions.getChunk]`
    - 1.0 `BlastEffects$Clod.move [Particle.getBoundingBox]`
    - 1.0 `game: PalettedContainer.get`
    - 1.0 `game: BlockBehaviour$BlockStateBase.getShape > .vtable stub`
- round 2, **client tick 8.7 ms** at 32.02 s: processor 8.6, all threads stood still 0.0
    - 1.0 `OpenBox.clear < Fragments$Fragment.move < Fragments$Fragment.tick`
    - 1.0 `SoundFilters.open < Occlusion.open < EngineSound.tick [ClientChunkCache.isValidChunk]`
    - 1.0 `game: LinearCongruentialGenerator.next`
    - 1.0 `LocalWind.of < ClientAir.site < .. < Exhaust.shed < Exhaust.debris`
    - 1.0 `FxPool.tick`
    - 1.0 `FlightTrack.ahead < FlightTrack.at < .. < ClientSounds.hear < ClientSounds.tick`
    - 1.0 `Fragments$Fragment.tick [PalettedContainer.get]`
    - 1.0 `game: ClientChunkCache.getChunk`
- round 2, **server tick 48.4 ms** at 13.50 s: processor 24.0, all threads stood still 24.5 (G1TryInitiateConcMark 24.5)
    - 1.9 `Exposure.airDbPerKm < Exposure.shape < .. < CruiseMissileEntity.serverTick < StrikeProjectile.tick`
    - 1.9 `Exposure.shape < Exposure.ofCharge < .. < CruiseMissileEntity.serverTick < StrikeProjectile.tick`
    - 1.0 `CraterFalls.get < BlastArea.hold < .. < CruiseMissileEntity.serverTick < StrikeProjectile.tick [IAttachmentHolder.getData]`
    - 1.0 `MissileForecast$Ahead.step < MissileForecast.of < .. < VirtualFlights.tick < StrikeWorld.onLevelTick [Vec3.multiply]`
    - 1.0 `Warheads$Shot.now < Warheads$Shot.over < .. < StrikeWorld.tick < StrikeWorld.onLevelTick [so.klassVtable::is_miranda]`
    - 1.0 `WeaponSpec$Airframe.popUpRange < WeaponSpec$Airframe.attack < .. < StrikeProjectile.holdTargetArea < StrikeProjectile.tick [.libmCos]`
    - 1.0 `ContactPath.body < ContactPath.burst < .. < CruiseMissileEntity.serverTick < StrikeProjectile.tick [so.methodHandle::~methodHandle]`
    - 1.0 `game: so.nmethod::oops_do`
- round 2, **server tick 42.6 ms** at 9.90 s: processor 9.7, all threads stood still 33.0 (G1CollectForAllocation 33.0)
    - 4.9 `game: PalettedContainer.swapPalette`
    - 1.2 `game: ThreadingDetector.checkAndLock`
    - 1.2 `game: ChunkSerializer.write > ImmutableList.of`
    - 1.2 `game: VoxelShape.<init>`
    - 1.2 `game: ServerChunkCache.tickChunks`
- round 2, **server tick 24.3 ms** at 13.95 s: processor 21.0, all threads stood still 0.0
    - 2.3 `game: so.CodeCache::make_marked_nmethods_deoptimized`
    - 2.3 `game: so.CodeHeap::next_used`
    - 2.3 `game: PalettedContainer.swapPalette`
    - 1.2 `game: SectionStorage.get > Long2ObjectOpenHashMap.get`
    - 1.2 `game: so.nmethod::is_unloading`
    - 1.2 `Fire.pour < Field.pool < .. < StrikeWorld.tick < StrikeWorld.onLevelTick [so.InstanceKlass::find_local_field]`
    - 1.2 `Blasts.tick [.I2C/C2I adapters]`
    - 1.2 `Aloft$Nbt.write [so.Chunk::operator new]`
- round 2, **server tick 24.2 ms** at 45.60 s: processor 24.2, all threads stood still 0.0
    - 12.1 `game: PalettedContainer.swapPalette`
    - 1.0 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
    - 1.0 `Blasts$Going.sweep < Blasts.tick`
    - 1.0 `game: SectionStorage.get > Long2ObjectOpenHashMap.get`
    - 1.0 `game: NbtOps$ListCollector.acceptAll > .itable stub`
    - 1.0 `game: PalettedContainer.pack > ./usr/lib/x86_64-linux-gnu/libc.so.6`
    - 1.0 `game: ChunkSerializer.write > .itable stub`
    - 1.0 `game: ArrayList.removeAll`
- round 2, **server tick 23.8 ms** at 9.60 s: processor 23.8, all threads stood still 0.0
    - 9.9 `game: PalettedContainer.swapPalette`
    - 3.0 `game: PalettedContainer.pack`
    - 2.0 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
    - 1.0 `TerrainSurvey$Known.use < TerrainSurvey.cached < .. < VirtualFlights.tick < StrikeWorld.onLevelTick [Long2ObjectLinkedOpenHashMap.getAndMoveToLast]`
    - 1.0 `game: ThreadingDetector.checkAndUnlock > AbstractQueuedSynchronizer.compareAndSetState`
    - 1.0 `game: SectionStorage.get > Long2ObjectOpenHashMap.get`
    - 1.0 `game: NbtOps.mergeToList > .itable stub`
    - 1.0 `game: Util.shuffle`

</details>

<details><summary>raid: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| game: after_sky | 0.01 | 0.08 | 3.0 | 0.0 | 2.1 | 215.9 | 160.0 | 0.0 | 19.5 |
| game: after_solid_blocks | 0.04 | 0.05 | 13.5 | 0.0 | 0.1 | 11335.3 | 267.1 | 0.0 | 3.5 |
| game: after_entities | 0.05 | 0.32 | 14.6 | 0.0 | 15.2 | 212202.4 | 212202.4 | 0.0 | 31.9 |
| ours: at after_entities | 0.00 | 0.05 | 0.7 | 0.0 | 0.7 | 21068.1 | 21068.1 | 0.0 | 10.7 |
| ours: at after_block_entities | 0.25 | 0.20 | 10.1 | 11.3 | 0.0 | 290.1 | 802.9 | 0.0 | 10.8 |
| game: after_translucent_blocks | 0.02 | 0.02 | 0.3 | 0.0 | 0.3 | 1952.7 | 1952.7 | 0.0 | 2.4 |
| game: after_particles | 0.01 | 0.13 | 0.5 | 0.0 | 0.5 | 98503.4 | 98503.4 | 0.0 | 52.8 |
| layer, gathering | 0.00 | 0.46 | 0.0 | 0.0 | 0.0 | 272.1 | 136.1 | 0.0 | 3.3 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| rest | 0.00 | 0.00 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |
| models | 0.03 | 0.08 | 24.5 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.8 |
| models, depth | 0.05 | 0.05 | 0.9 | 0.0 | 0.9 | 44.2 | 44.2 | 0.0 | 0.7 |
| heat | 0.13 | 0.05 | 1.7 | 0.0 | 1.7 | 94.9 | 94.9 | 0.0 | 1.2 |
| smoke | 1.68 | 0.44 | 0.9 | 23.1 | 0.7 | 9733.1 | 7003.2 | 1.1 | 45.0 |
| probes | 0.01 | 0.03 | 0.7 | 0.0 | 0.7 | 159.4 | 159.4 | 0.0 | 0.5 |
| quads | 0.11 | 0.25 | 3.6 | 0.0 | 7.0 | 324747.2 | 225993.1 | 0.0 | 3.9 |
| bloom | 0.07 | 0.11 | 8.5 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.8 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `BrickCells.join` (smoke) | 84.8 |
| background - `GasBricks$Cells.brick` (smoke) | 66.7 |
| background - `BrickCells.lines` (smoke) | 52.6 |
| render frame `GlKeep.<init>` (smoke) | 45.0 |
| background - `CellPyramid.keep` (smoke) | 32.0 |
| background - `BrickCells.border` (smoke) | 21.3 |
| render frame `FxBloom.pass` (fx-passes) | 20.5 |
| render frame `MatterGl.run` (smoke) | 16.3 |
| render frame `FarModels.withAtlasBound` (models) | 14.8 |
| background - `Coarse.solve` (debris) | 14.7 |
| render frame `SceneDepth.update` (scene) | 14.5 |
| render frame `OwnShader.apply` (scene) | 13.7 |
| render frame `SmokeTubes.square` (smoke) | 13.4 |
| render frame `FxQuads.screen` (fx-passes) | 11.9 |
| render frame `Flow.draw` (fire) | 11.8 |
| background - `BrickCells.flat` (smoke) | 11.5 |
| render frame `QuadMesh.draw` (models) | 11.4 |
| render frame `FrameCopy.depth` (scene) | 10.7 |

| garbage | MB/s |
|---|---|
| background `BrickCells.of` (smoke): [B | 6.72 |
| render `Country.of` (smoke): [D | 2.54 |
| render `Country.spread` (smoke): [D | 2.41 |
| render `FrameChain.read` (the bench itself): [J | 2.23 |
| render `FallsShown.draw` (debris): java.util.ArrayList$Itr | 1.97 |
| render `Flames.part` (fire): org.joml.Vector4f | 0.85 |
| background `GasBricks$Cells.brick` (smoke): [[Lua.zentix.matter.blocks.GasUnit; | 0.74 |
| background `CellPyramid.unit` (smoke): [B | 0.72 |
| render `BlastEffects$Clod.move` (fx-effects): net.minecraft.world.phys.AABB | 0.68 |
| background `Store.doubles` (debris): [D | 0.66 |
| background `Scratch.bits` (debris): [J | 0.65 |
| background `Seen.at` (debris): [C | 0.62 |

</details>

<details><summary>raid: the longest frames and ticks, and what stood in each</summary>

- round 1, **frame 49.5 ms** at 55.45 s: processor 7.7, all threads stood still 41.9 (G1CollectForAllocation 41.9); before the drawing 45.3; card 4.9
    - 1.0 `Fragments$Fragment.render`
    - 1.0 `FxQuads.screen < HalfPass.draw < FxLayer.draw < FxLayer.render [Vector4f.mulGeneric]`
    - 1.0 `FarModels.clear < FarModels.new < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libEGL_nvidia.so.615.71.09]`
    - 1.0 `game: RenderType.draw > 6.getpid`
    - 1.0 `game: ClientChunkCache$Storage.getIndex`
    - 1.0 `game: Level.getChunk`
    - 1.0 `game: Minecraft.runTick > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `OpenBox.clear < Fragments$Fragment.move < Fragments$Fragment.tick [PalettedContainer$Strategy.getIndex]`
- round 1, **frame 48.9 ms** at 71.92 s: processor 5.3, all threads stood still 43.6 (G1CollectForAllocation 43.6); before the drawing 0.2, game: after_block_entities 43.7, layer, gathering 1.1; card 6.5
    - 1.1 `HeatPass.draw < FxLayer.draw < FxLayer.render`
    - 1.1 `FxQuads.order < FxQuads.prepare < FxLayer.draw < FxLayer.render [.jlong_disjoint_arraycopy]`
    - 1.1 `FarFlightView.beside < SmokeTubes.cut < .. < FxLayer.draw < FxLayer.render`
    - 1.1 `FrameCopy.depth < OwnLight.depth < .. < Scene.painted < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.1 `game: Minecraft.runTick > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
- round 1, **frame 41.2 ms** at 46.64 s: processor 4.1, all threads stood still 37.1 (G1CollectForAllocation 37.1); before the drawing 0.2, game: after_particles 38.0; card 3.2
    - 1.0 `TubePass.upload < FxQuads.prepare < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `PieceMesh$Layer.shade < FallsShown.put < FallsShown.draw < DestructionClient.new`
    - 1.0 `FarModels.uniform < FarModels.pass < .. < FxLayer.draw < FxLayer.render [GL20C.nglUniformMatrix4fv]`
    - 1.0 `game: ParticleEngine.render > 6.getpid`
- round 1, **frame 40.7 ms** at 82.88 s: processor 4.5, all threads stood still 36.1 (G1TryInitiateConcMark 36.1); before the drawing 0.2, layer, gathering 1.2, game: gui 36.2; card 37.0
    - 1.1 `HalfPass$Plan.classify < HalfPass.draw < FxLayer.draw < FxLayer.render`
    - 1.1 `SceneDepth.update < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.1 `Puffs.nodes < Puffs.lines < .. < FxLayer.draw < FxLayer.render`
    - 1.1 `FallsShown.put < FallsShown.draw < DestructionClient.new [MultiBufferSource$BufferSource.getBuffer > HashMap.getNode]`
- round 1, **frame 36.9 ms** at 36.50 s: processor 1.9, all threads stood still 35.0 (G1CollectForAllocation 35.0); before the drawing 0.2, quads 35.4; card 36.9
    - 0.9 `FxQuads.part < FxQuads.tube < .. < FxLayer.draw < FxLayer.render`
    - 0.9 `game: LevelRenderer.doEntityOutline > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
- round 1, **client tick 45.0 ms** at 55.45 s: processor 3.1, all threads stood still 41.9 (G1CollectForAllocation 41.9)
    - 1.0 `game: ClientChunkCache$Storage.getIndex`
    - 1.0 `game: Level.getChunk`
    - 1.0 `OpenBox.clear < Fragments$Fragment.move < Fragments$Fragment.tick [PalettedContainer$Strategy.getIndex]`
- round 1, **client tick 31.5 ms** at 115.55 s: processor 1.9, all threads stood still 29.1 (G1CollectForAllocation 29.1)
    - 0.9 `game: SpriteContents.upload > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 0.9 `BlastEffects$Clod.move [BlockBehaviour$BlockStateBase.getCollisionShape > .vtable stub]`
- round 1, **client tick 7.0 ms** at 161.40 s: processor 6.9, all threads stood still 0.0
    - 1.2 `game: Cursor3D.advance`
    - 1.2 `Fragments$Fragment.tick [PalettedContainer$Strategy.getIndex]`
    - 1.2 `NearLitter.scatter < NearLitter.spawn < .. < Effects.run < Effects.tick [ClientChunkCache$Storage.getChunk]`
    - 1.2 `OpenBox.clear < Fragments$Fragment.move < Fragments$Fragment.tick [SimpleBitStorage.cellIndex]`
    - 1.2 `Propagation.level < Emission.heard < .. < ClientSounds.hear < ClientSounds.tick [.libmPow]`
    - 1.2 `BlastPulse.highpass < BlastPulse.render < .. < Effects.run < Effects.tick`
- round 1, **client tick 6.6 ms** at 56.05 s: processor 6.5, all threads stood still 0.0
    - 0.9 `game: Entity.getY`
    - 0.9 `BlastEffects$Clod.move [LevelReader.getMinBuildHeight]`
    - 0.9 `BlastEffects$Clod.move [LevelHeightAccessor.getSectionIndexFromSectionY]`
    - 0.9 `game: LinearCongruentialGenerator.next`
    - 0.9 `BlastEffects$Clod.move [Mth.binarySearch]`
    - 0.9 `VoiceBudget.spread < ClientSounds.budget < ClientSounds.tick [TimSort.binarySort]`
    - 0.9 `BlastEffects$Clod.move [VoxelShape.collideX]`
- round 1, **client tick 6.0 ms** at 164.50 s: processor 5.9, all threads stood still 0.0
    - 1.0 `game: Entity.getSharedFlag`
    - 1.0 `BlastPulse.friedlander < BlastPulse.render < .. < Effects.run < Effects.tick [.libmExp]`
    - 1.0 `game: BiomeManager.getFiddledDistance`
    - 1.0 `OpenBox.clear < BlastEffects$Clod.move [PalettedContainer.get]`
    - 1.0 `FarFlightView.blocked < FarBlasts.clear < FarBlasts.tick < FarRenderer.tick [PalettedContainer.get]`
    - 1.0 `OpenBox.clear < BlastEffects$Clod.move [SimpleBitStorage.get > Validate.inclusiveBetween]`
- round 1, **server tick 46.9 ms** at 129.79 s: processor 20.1, all threads stood still 27.5 (G1CollectForAllocation 27.5)
    - 7.0 `game: PalettedContainer.swapPalette`
    - 3.0 `game: PalettedContainer.pack`
    - 1.0 `Shots.take < BlockWindow.shot < .. < Blasts.salvo < Blasts.tick [SimpleBitStorage.copy > .jlong_disjoint_arraycopy]`
    - 1.0 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
    - 1.0 `game: ChunkPos$1.tryAdvance > .vtable stub`
    - 1.0 `game: ThreadingDetector.checkAndUnlock > AbstractQueuedSynchronizer.compareAndSetState`
    - 1.0 `game: ChunkMap.saveChunkIfNeeded > .[vdso]`
    - 1.0 `game: PalettedContainer.pack > ./root/incoming/mod/run/client/config/spark/tmp-client/spark-14aed59b1a9e5-libasyncProfiler.so.tmp (deleted)`
- round 1, **server tick 46.4 ms** at 36.49 s: processor 11.4, all threads stood still 35.0 (G1CollectForAllocation 35.0)
    - 5.2 `game: PalettedContainer.swapPalette`
    - 1.0 `game: Direction$Axis$2.choose`
    - 1.0 `game: ChunkMap.save > .itable stub`
    - 1.0 `game: ChunkSerializer.write > RecordCodecBuilder$2.encode`
    - 1.0 `game: ChunkSerializer.write > .itable stub`
    - 1.0 `game: PalettedContainer.pack`
    - 1.0 `game: SectionStorage.remove > Long2ObjectOpenHashMap.remove`
- round 1, **server tick 33.1 ms** at 15.79 s: processor 3.0, all threads stood still 30.2 (G1CollectForAllocation 30.2)
    - 1.0 `game: AttributeMap.getInstance > Object2ObjectOpenHashMap.get`
    - 1.0 `game: Util.getNanos > so.glfwGetTime`
    - 1.0 `game: Holder$Reference.key`
- round 1, **server tick 29.3 ms** at 146.44 s: processor 4.2, all threads stood still 25.1 (G1CollectForAllocation 25.1)
    - 1.4 `game: CrudeIncrementalIntIdentityHashBiMap.<init>`
    - 1.4 `game: ChunkHolder.getTickingChunkFuture`
    - 1.4 `game: Util.getNanos > ./tmp/lwjgl_root/3.3.3+5/x64/libglfw.so`
- round 1, **server tick 25.2 ms** at 27.39 s: processor 25.2, all threads stood still 0.0
    - 13.1 `game: PalettedContainer.swapPalette`
    - 2.0 `game: PalettedContainer.pack`
    - 2.0 `StandardAtmosphere.pressure < StandardAtmosphere.density < .. < RocketEntity.serverTick < StrikeProjectile.tick [.libmPow]`
    - 1.0 `game: ChunkSerializer.write > Codec$16.write`
    - 1.0 `AreaLoader.drainReleases < AreaLoader.tick < StrikeWorld.onLevelTick [ChunkPos.asLong]`
    - 1.0 `game: NbtOps$ListCollector.acceptAll > .itable stub`
    - 1.0 `game: DistanceManager.hasPlayersNearby > Long2ByteOpenHashMap.containsKey`
    - 1.0 `AreaLoader.drainReleases < AreaLoader.tick < StrikeWorld.onLevelTick [ChunkMap.getUpdatingChunkIfPresent > Long2ObjectLinkedOpenHashMap.get]`
- round 2, **frame 50.1 ms** at 55.08 s: processor 4.9, all threads stood still 45.2 (G1CollectForAllocation 45.2); before the drawing 0.2, ours: at after_block_entities 45.8, game: after_particles 1.0; card 49.7
    - 1.0 `WeaponModels$Mesh.draw < WeaponModels$Buffers.part < .. < WeaponModels.rocket < StrikeProjectileRenderer.render [ShaderInstance.apply > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `HalfPass$Plan.classify < HalfPass.draw < FxLayer.draw < FxLayer.render`
    - 1.0 `OwnShader.apply < HeatPass.quads < .. < FxLayer.draw < FxLayer.render [ShaderInstance.apply > GL20C.nglUniform3fv]`
    - 1.0 `game: GlProgram.bind > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `game: ParticleEngine.render > ./usr/lib/x86_64-linux-gnu/libc.so.6`
- round 2, **frame 48.1 ms** at 127.08 s: processor 12.1, all threads stood still 35.7 (G1CollectForAllocation 35.7); before the drawing 40.9, ours: at after_block_entities 1.3, layer, gathering 1.2, smoke 1.1; card 9.4
    - 1.0 `Deafness.tell < Deafness.tick < ClientNuclear.tick [Connection.sendPacket > 6.pthread_cond_signal]`
    - 1.0 `Fragments$Fragment.move < Fragments$Fragment.tick [Shapes.joinIsNotEmpty > .itable stub]`
    - 1.0 `FarFlightView.curve < FarFlightView.finishRuns < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `game: OcclusionCuller.visitNode`
    - 1.0 `game: EntityType.fireImmune`
    - 1.0 `Load$1.mark < Load.sent < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `Flow.dispatch < Flow.run < .. < Scene.painted < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-glsi.so.615.71.09]`
    - 1.0 `OwnSources.play < BlastSound.arrive < .. < Effects.run < Effects.tick [so.static_call_Relocation::copy_into]`
- round 2, **frame 44.7 ms** at 137.42 s: processor 8.4, all threads stood still 36.3 (G1CollectForAllocation 36.3); before the drawing 0.2, game: after_particles 36.7, layer, gathering 1.2, smoke 4.4; card 44.2
    - 2.4 `Country.summits < Country.of < .. < FxLayer.draw < FxLayer.render`
    - 1.2 `Country.of < Waves.lay < .. < FxLayer.draw < FxLayer.render`
    - 1.2 `Country.spread < Country.of < .. < FxLayer.draw < FxLayer.render`
    - 1.2 `SmokeTubes.square < SmokeTubes.cut < .. < FxLayer.draw < FxLayer.render [Math.clamp]`
    - 1.2 `Making.go < FallsShown.meshes < FallsShown.draw < DestructionClient.new [so.CgroupSubsystem::active_processor_count]`
    - 1.2 `MatterGl.run < MatterPicture.draw < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
- round 2, **frame 43.9 ms** at 45.23 s: processor 4.3, all threads stood still 39.6 (G1CollectForAllocation 39.6); before the drawing 0.2, game: after_particles 40.7; card 3.1
    - 1.1 `MatterGl$Watch.mark < MatterGl$Watch.frame < .. < FxLayer.draw < FxLayer.render`
    - 1.1 `FxQuads.spots < FxQuads.vertex < .. < FxLayer.draw < FxLayer.render [.libmPow]`
    - 1.1 `game: ShaderInstance.apply > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.1 `OwnShader.apply < FxQuads.apply < .. < FxLayer.draw < FxLayer.render [ShaderInstance.apply > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
- round 2, **frame 43.3 ms** at 64.68 s: processor 5.0, all threads stood still 38.3 (G1TryInitiateConcMark 38.3); before the drawing 0.3, quads 39.8; card 42.7
    - 1.7 `HalfPass.fullScreen < HalfPass.begin < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.7 `game: LevelRenderer.doEntityOutline > RenderTarget._blitToScreen`
    - 1.7 `FrameCopy.depth < OwnLight.depth < .. < Scene.painted < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
- round 2, **client tick 7.9 ms** at 49.24 s: processor 7.9, all threads stood still 0.0
    - 2.2 `BlastEffects$Clod.move [CubePointRange.getDouble]`
    - 1.1 `Room.hit < Room.way < .. < FarBlasts.tick < FarRenderer.tick [ClientChunkCache.isValidChunk]`
    - 1.1 `BlastEffects$Clod.move [Entity.collectColliders > ImmutableCollection$Builder.addAll]`
    - 1.1 `BlastEffects$Clod.move [Mth.binarySearch]`
    - 1.1 `OpenBox.clear < Fragments$Fragment.move < Fragments$Fragment.tick [PalettedContainer.get]`
    - 1.1 `OpenBox.clear < BlastEffects$Clod.move [Level.dimensionType]`
- round 2, **client tick 7.2 ms** at 44.64 s: processor 7.2, all threads stood still 0.0
    - 2.1 `BlastEffects$Clod.move [OffsetDoubleList.getDouble > .itable stub]`
    - 1.0 `BlastEffects$Clod.move [Shapes.collide > AbstractIndexedListIterator.hasNext]`
    - 1.0 `FlightTrack.at < Acoustics.distance < .. < ClientSounds.hear < ClientSounds.tick`
    - 1.0 `BlastEffects$Clod.move [Direction$Axis$2.choose]`
    - 1.0 `BlastEffects$Clod.move [Cursor3D.nextY]`
    - 1.0 `game: BiomeManager.getFiddle > Math.floorMod`
- round 2, **client tick 6.6 ms** at 56.54 s: processor 6.6, all threads stood still 0.0
    - 0.9 `BlastEffects$Clod.move [CubePointRange.getDouble]`
    - 0.9 `SoundFilters.open < Occlusion.open < EngineSound.tick [0x000072eb6d7ee948.apply]`
    - 0.9 `BlastEffects$Clod.move`
    - 0.9 `BlastEffects$Clod.move [Direction$Axis$2.choose]`
    - 0.9 `FxParticle.move < FxParticle.tick < FxPool.tick [OffsetDoubleList.getDouble > .itable stub]`
    - 0.9 `BlastEffects$Clod.move [PalettedContainer.get]`
    - 0.9 `BlastEffects$Clod.move [Direction$Axis$1.choose]`
- round 2, **client tick 5.9 ms** at 44.69 s: processor 5.9, all threads stood still 0.0
    - 2.0 `BlastEffects$Clod.move [BlockBehaviour$BlockStateBase.getBlock]`
    - 1.0 `OpenBox.clear < BlastEffects$Clod.move [ClientChunkCache.isValidChunk]`
    - 1.0 `BlastEffects$Clod.move [PalettedContainer$Strategy.getIndex]`
    - 1.0 `Room.hit < Room.way < .. < FarBlasts.tick < FarRenderer.tick [CubePointRange.getDouble]`
    - 1.0 `game: PalettedContainer.get`
- round 2, **client tick 5.8 ms** at 49.29 s: processor 5.8, all threads stood still 0.0
    - 1.0 `BlastEffects$Clod.move [ChunkAccess.getMinBuildHeight > .itable stub]`
    - 1.0 `Fragments$Fragment.tick [EntitySection.getEntities > Iterators$1.hasNext]`
    - 1.0 `FarFlightView.blocked < FarBlasts.clear < FarBlasts.tick < FarRenderer.tick [BlockGetter.traverseBlocks]`
    - 1.0 `BlastEffects$Clod.move [Mth.binarySearch]`
    - 1.0 `OpenBox.clear < BlastEffects$Clod.move [SimpleBitStorage.get]`
    - 1.0 `game: BiomeManager.getBiome`
- round 2, **server tick 40.5 ms** at 137.42 s: processor 4.2, all threads stood still 36.3 (G1CollectForAllocation 36.3)
    - 1.1 `game: Vec3.multiply > tmp.CodeHeap::findNMethod`
    - 1.1 `game: Vec3.distanceToSqr`
    - 1.1 `Cracks.with < Destruction.cracked < .. < Blasts.salvo < Blasts.tick`
    - 1.1 `game: Util.getNanos > .[vdso]`
- round 2, **server tick 30.4 ms** at 13.17 s: processor 2.7, all threads stood still 26.6 (G1CollectForAllocation 26.6)
    - 1.4 `game: FluidState.getType`
    - 1.4 `game: Util.getNanos > .[vdso]`
- round 2, **server tick 27.2 ms** at 37.12 s: processor 27.2, all threads stood still 0.0
    - 10.1 `game: PalettedContainer.swapPalette`
    - 2.0 `AreaLoader.apply < AreaLoader.hold < .. < StrikeProjectile.holdTargetArea < StrikeProjectile.tick [GenerationChunkHolder.increaseGenerationRefCount > AtomicInteger.incrementAndGet]`
    - 1.0 `game: ChunkSerializer.write > ImmutableList$Builder.<init>`
    - 1.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.0 `game: ChunkMap.scheduleUnload > CommonHooks.onChunkUnload`
    - 1.0 `game: ChunkAccess.isUnsaved`
    - 1.0 `AreaLoader.apply < AreaLoader.hold < .. < StrikeProjectile.holdTargetArea < StrikeProjectile.tick [0x000072eb6d585130.apply]`
    - 1.0 `AreaLoader.apply < AreaLoader.hold < .. < StrikeProjectile.holdTargetArea < StrikeProjectile.tick [ChunkMap.acquireGeneration > HashCommon.mix]`
- round 2, **server tick 24.7 ms** at 50.42 s: processor 24.6, all threads stood still 0.0
    - 7.9 `game: PalettedContainer.swapPalette`
    - 2.0 `game: NbtOps.mergeToList > .itable stub`
    - 2.0 `game: ChunkSerializer.write > .itable stub`
    - 1.0 `Terrain.inMemory < TerrainSurvey.onLevelTick < TerrainSurvey.publish [ChunkMap.getUpdatingChunkIfPresent > Long2ObjectLinkedOpenHashMap.get]`
    - 1.0 `game: WalkNodeEvaluator.getNeighbors`
    - 1.0 `game: ChunkSerializer.write > 0x000072eb6c4636e0.apply`
    - 1.0 `game: HashMapPalette.getEntries > Iterators$5.computeNext`
    - 1.0 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
- round 2, **server tick 23.9 ms** at 50.22 s: processor 23.9, all threads stood still 0.0
    - 10.0 `game: PalettedContainer.swapPalette`
    - 1.0 `game: SimpleBitStorage.<init>`
    - 1.0 `game: ChunkSerializer.write > ImmutableList.of`
    - 1.0 `game: PersistentEntitySectionManager.canPositionTick > Long2ObjectOpenHashMap.get`
    - 1.0 `game: ChunkMap.scheduleUnload > CommonHooks.onChunkUnload`
    - 1.0 `game: ChunkSerializer.write > PrimitiveCodec.encode`
    - 1.0 `game: PalettedContainer.codec > .jbyte_disjoint_arraycopy`
    - 1.0 `Heap.tick [ChunkAccess.getMinBuildHeight > .itable stub]`

</details>

<details><summary>tower: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| ours: before the frame | 0.00 | 0.03 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.2 |
| game: after_sky | 0.01 | 0.08 | 3.0 | 0.0 | 2.1 | 219.0 | 160.0 | 0.0 | 23.3 |
| game: after_solid_blocks | 0.05 | 0.05 | 10.4 | 0.0 | 0.1 | 22974.1 | 523.2 | 0.0 | 3.7 |
| game: after_entities | 0.02 | 0.20 | 8.7 | 0.0 | 8.7 | 96424.6 | 96424.6 | 0.0 | 18.9 |
| ours: at after_entities | 0.00 | 0.17 | 0.5 | 0.0 | 0.5 | 111264.4 | 111264.4 | 0.0 | 47.1 |
| ours: at after_block_entities | 0.25 | 0.25 | 4.5 | 3.3 | 0.0 | 936.0 | 1700.3 | 0.0 | 5.8 |
| game: after_translucent_blocks | 0.03 | 0.03 | 0.3 | 0.0 | 0.3 | 3476.7 | 3476.7 | 0.0 | 3.6 |
| game: after_particles | 0.00 | 0.12 | 0.6 | 0.0 | 0.6 | 84624.3 | 84624.3 | 0.0 | 52.5 |
| layer, gathering | 0.00 | 0.14 | 0.0 | 0.0 | 0.2 | 979.0 | 489.5 | 0.0 | 2.6 |
| models, depth | 0.05 | 0.06 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 0.8 |
| heat | 0.10 | 0.03 | 0.8 | 0.0 | 0.8 | 39.4 | 39.4 | 0.0 | 0.6 |
| smoke | 2.16 | 0.44 | 1.0 | 22.9 | 1.0 | 17808.9 | 1.0 | 1.1 | 39.6 |
| quads | 0.10 | 0.16 | 3.1 | 0.0 | 5.9 | 122497.0 | 80366.8 | 0.0 | 3.2 |
| bloom | 0.02 | 0.04 | 2.8 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.3 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| rest | 0.00 | 0.00 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `BrickCells.join` (smoke) | 98.7 |
| background - `GasBricks$Cells.brick` (smoke) | 83.7 |
| render frame `GlKeep.<init>` (smoke) | 62.4 |
| background - `BrickCells.lines` (smoke) | 62.3 |
| background - `CellPyramid.keep` (smoke) | 45.0 |
| background - `BrickCells.border` (smoke) | 29.1 |
| render frame `FallsShown.put` (debris) | 28.2 |
| background - `Coarse.solve` (debris) | 20.5 |
| render frame `FallsShown.draw` (debris) | 20.2 |
| render frame `SceneDepth.update` (scene) | 20.1 |
| render frame `FrameCopy.depth` (scene) | 19.7 |
| render frame `MatterGl.run` (smoke) | 15.9 |
| background - `Solids.step` (debris) | 15.6 |
| background - `BrickCells.flat` (smoke) | 13.2 |
| render frame `OpenAir.update` (scene) | 10.5 |
| background - `CellPyramid.faces` (smoke) | 10.2 |
| background - `CellPyramid.blocks` (smoke) | 9.5 |
| background - `Frame.times` (debris) | 8.4 |

| garbage | MB/s |
|---|---|
| background `BrickCells.of` (smoke): [B | 9.49 |
| render `FallsShown.draw` (debris): java.util.ArrayList$Itr | 7.20 |
| render `FallsShown.draw` (debris): org.joml.Matrix3f | 4.07 |
| render `FallsShown.draw` (debris): ua.zentix.destruction.client.FallsShown$Placed | 2.15 |
| render `FrameChain.read` (the bench itself): [J | 1.95 |
| background `CellPyramid.unit` (smoke): [B | 1.84 |
| render `Country.spread` (smoke): [D | 1.45 |
| render `FallsShown.draw` (debris): [Ljava.lang.Object; | 1.24 |
| background `CellPyramid.border` (smoke): [S | 1.19 |
| render `Country.of` (smoke): [D | 1.08 |
| background `Collapse.lives` (debris): org.joml.Vector3f | 1.04 |
| render `PieceMesh.face` (debris): [F | 1.01 |

</details>

<details><summary>tower: the longest frames and ticks, and what stood in each</summary>

- round 1, **frame 45.5 ms** at 16.86 s: processor 4.2, all threads stood still 41.3 (G1CollectForAllocation 41.3); before the drawing 0.3, game: after_particles 41.8; card 37.5
    - 1.1 `FxQuads.tube < SmokeTubes.cut < .. < FxLayer.draw < FxLayer.render`
    - 1.1 `FrameChain.mark < DevBench.new [6.pthread_self]`
    - 1.1 `game: LevelRenderer.renderLevel > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.1 `OpenAir.update < OpenAir.around < .. < FxLayer.draw < FxLayer.render [LayerLightSectionStorage.getDataLayerData > Long2ObjectOpenHashMap.get]`
- round 1, **frame 42.9 ms** at 6.58 s: processor 8.4, all threads stood still 34.5 (G1TryInitiateConcMark 34.5); before the drawing 0.2, ours: at after_block_entities 2.1, heat 34.7, smoke 1.8; card 38.7
    - 2.1 `FrameCopy.depth < OwnLight.depth < .. < Scene.painted < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.1 `Flight.go < Shown.go < .. < FallsShown.frame < DestructionClient.new [.libmSin]`
    - 1.1 `GasBricks$Read.section < GasBricks.send < .. < FxLayer.draw < FxLayer.render [0x00007579658cfa60.section]`
    - 1.1 `MatterGl$Program.at < MatterGl$Program.f < .. < FxLayer.draw < FxLayer.render [HashMap.computeIfAbsent]`
    - 1.1 `FallsShown.draw < DestructionClient.new [HashMap.putVal]`
    - 1.1 `OwnShader.clear < FxQuads.passEnd < .. < FxLayer.draw < FxLayer.render [ShaderInstance.clear > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.1 `FarView.partial < FxLayer.draw < FxLayer.render`
- round 1, **frame 38.4 ms** at 3.20 s: processor 4.5, all threads stood still 33.8 (G1CollectForAllocation 33.8); before the drawing 0.2, game: after_particles 34.6; card 37.3
    - 1.5 `FxBloom.spots < FxQuads.spots < .. < FxLayer.draw < FxLayer.render`
    - 1.5 `game: RenderType.draw > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.5 `Flow.step < Flames.draw < Scene.painted < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
- round 1, **frame 21.8 ms** at 11.91 s: processor 21.7, all threads stood still 0.0; before the drawing 12.5, ours: at after_entities 1.6, smoke 3.3; card 9.8
    - 4.1 `game: Minecraft.handler$zcl000$sodium$preRender > .[vdso]`
    - 3.1 `game: Minecraft.handler$zcl000$sodium$preRender > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `FallsShown.light < FallsShown.draw < DestructionClient.new [PalettedContainer.get]`
    - 1.0 `Stability.sigmaZ < Thermal.sigmaV < .. < FxParticle.tick < FxPool.tick`
    - 1.0 `game: TextureAtlasSprite.getU`
    - 1.0 `FallsShown.draw < DestructionClient.new [HashMap.putVal]`
    - 1.0 `Fragments$Fragment.move < Fragments$Fragment.tick [PalettedContainer$Strategy.getIndex]`
    - 1.0 `SoundFilters.open < Occlusion.open < EngineSound.tick [LevelChunk.getBlockState]`
- round 1, **frame 20.6 ms** at 15.96 s: processor 20.6, all threads stood still 0.0; before the drawing 11.9, ours: at after_block_entities 1.0, smoke 4.1; card 10.3
    - 5.9 `game: Minecraft.handler$zcl000$sodium$preRender > .[vdso]`
    - 2.9 `game: Minecraft.handler$zcl000$sodium$preRender > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `FxQuads.vertex < FxQuads.billboard < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `game: Minecraft.runTick > 6.read`
    - 1.0 `Touch.reaches < Touch.take < .. < FxLayer.draw < FxLayer.render [FdLibm$Hypot.compute]`
    - 1.0 `game: ClientChunkCache$Storage.getChunk > VarHandleReferences$Array.getVolatile`
    - 1.0 `FxQuads.screen < HalfPass.draw < FxLayer.draw < FxLayer.render [Vector4f.set]`
    - 1.0 `Costs.read < Costs.begin < .. < FxLayer.draw < FxLayer.render [.[vdso]]`
- round 1, **client tick 7.7 ms** at 9.37 s: processor 7.6, all threads stood still 0.0
    - 1.1 `BlastEffects$Clod.move [so.vframeStream::vframeStream]`
    - 1.1 `OpenBox.clear < BlastEffects$Clod.move`
    - 1.1 `Room.hit < Room.way < .. < FarBlasts.tick < FarRenderer.tick [PalettedContainer.get]`
    - 1.1 `game: BlockBehaviour$BlockStateBase.getBlock`
    - 1.1 `BlastEffects$Clod.move [Particle.move]`
    - 1.1 `OpenBox.clear < FxParticle.open < .. < FxParticle.tick < FxPool.tick`
    - 1.1 `OpenBox.clear < BlastEffects$Clod.move [ChunkAccess.hasPrimedHeightmap]`
- round 1, **client tick 6.8 ms** at 9.22 s: processor 6.8, all threads stood still 0.0
    - 1.0 `game: LevelChunk.getBlockState`
    - 1.0 `game: LegacyRandomSource.next`
    - 1.0 `OwnSources.play < BlastSound.arrive < .. < Effects.run < Effects.tick [so.alBufferData]`
    - 1.0 `game: ChunkAccess.getMinBuildHeight`
    - 1.0 `FarFlightView.blocked < FarBlasts.clear < FarBlasts.tick < FarRenderer.tick [ClientChunkCache$Storage.getIndex > Math.floorMod]`
    - 1.0 `game: Entity.getOnPos > Optional.get`
    - 1.0 `game: Particle.tick`
- round 1, **client tick 6.8 ms** at 6.63 s: processor 6.7, all threads stood still 0.0
    - 1.0 `SoundFilters.open < Occlusion.open < EngineSound.tick [ClientChunkCache$Storage.getIndex > Math.floorMod]`
    - 1.0 `game: ParticleEngine.tickParticleList > so.G1SATBMarkQueueSet::filter`
    - 1.0 `game: so.BarrierSetNMethod::nmethod_stub_entry_barrier`
    - 1.0 `Thermal.<init> < Puffs.thermal < .. < FxParticle.tick < FxPool.tick`
    - 1.0 `FlightTrack.put < FlightTrack.append < .. < FlightTrack.record < FlightTracks.tick`
    - 1.0 `game: so.Relocation::pd_address_in_code`
    - 1.0 `OpenBox.clear < BlastEffects$Clod.move [Level.dimensionType]`
- round 1, **client tick 5.6 ms** at 2.37 s: processor 5.5, all threads stood still 0.0
    - 1.4 `game: LevelChunk.getBlockState`
    - 1.4 `Fragments.craftNear < BlastEffects$Clod.move [Long2BooleanOpenHashMap.containsKey]`
    - 1.4 `FarTerrain.of < BlastEchoes.ground < .. < Effects.run < Effects.tick [ClientChunkCache.getChunk]`
    - 1.4 `FxParticle.lead < FxParticle.tick < FxPool.tick`
- round 1, **client tick 5.6 ms** at 2.27 s: processor 5.5, all threads stood still 0.0
    - 0.9 `BlastEffects$Clod.move [Holder$Reference.value]`
    - 0.9 `OpenBox.clear < BlastEffects$Clod.move [PalettedContainer$Strategy.getIndex]`
    - 0.9 `SoundFilters.open < Occlusion.open < EngineSound.tick [Level.getChunk]`
    - 0.9 `OpenBox.clear < BlastEffects$Clod.move [ChunkAccess.getMinBuildHeight]`
    - 0.9 `BlastEffects$Clod.move [PalettedContainer$Strategy.getIndex]`
    - 0.9 `FarTerrain.of < BlastEchoes.ground < .. < Effects.run < Effects.tick [ChunkAccess.getMinBuildHeight]`
- round 1, **server tick 44.8 ms** at 16.86 s: processor 3.6, all threads stood still 41.3 (G1CollectForAllocation 41.3)
    - 1.2 `game: Shapes.collide > Iterators$ArrayItr.<init>`
    - 1.2 `game: RegistryAccess$ImmutableRegistryAccess.registry > RegularImmutableMap.get`
    - 1.2 `game: Brain.forgetOutdatedMemories > HashMap$HashIterator.nextNode`
- round 1, **server tick 23.8 ms** at 6.71 s: processor 16.4, all threads stood still 7.4 (G1PauseRemark 7.4)
    - 7.2 `game: PalettedContainer.swapPalette`
    - 1.0 `game: so.Assembler::locate_operand`
    - 1.0 `game: ThreadingDetector.checkAndLock`
    - 1.0 `game: ChunkSerializer.write > DataResult.unbox`
    - 1.0 `game: ChunkPos.asLong`
    - 1.0 `Heap.tick [FluidState.getType]`
    - 1.0 `game: ChunkMap.handler$zbf000$incoming$oneAnyway`
    - 1.0 `game: PalettedContainer.pack`
- round 1, **server tick 23.5 ms** at 6.66 s: processor 23.5, all threads stood still 0.0
    - 10.8 `game: PalettedContainer.swapPalette`
    - 2.0 `game: ThreadingDetector.checkAndLock`
    - 1.0 `WeaponSpec$Airframe.popUpRange < WeaponSpec$Airframe.attack < .. < StrikeProjectile.holdTargetArea < StrikeProjectile.tick [.libmSin]`
    - 1.0 `game: ChunkSerializer.write > Codec$16.write`
    - 1.0 `game: SectionStorage.get > Long2ObjectOpenHashMap.get`
    - 1.0 `game: ChunkAccess.getMinBuildHeight > .itable stub`
    - 1.0 `game: ChunkSerializer.write > DataResult$Success.setLifecycle`
    - 1.0 `game: ChunkSerializer.write > .itable stub`
- round 1, **server tick 22.4 ms** at 11.96 s: processor 22.4, all threads stood still 0.0
    - 12.2 `game: PalettedContainer.swapPalette`
    - 1.0 `game: CompoundTag.contains > HashMap.hash`
    - 1.0 `game: 0x00007579646a0910.apply`
    - 1.0 `game: NbtOps$NbtRecordBuilder.<init> > RecordBuilder$AbstractBuilder.<init>`
    - 1.0 `game: ChunkSerializer.write > .itable stub`
    - 1.0 `game: ChunkHolder.broadcastChanges`
    - 1.0 `game: ChunkMap.handler$zbf000$incoming$oneAnyway`
    - 1.0 `game: PalettedContainer.pack`
- round 1, **server tick 21.9 ms** at 16.01 s: processor 21.9, all threads stood still 0.0
    - 12.0 `game: PalettedContainer.swapPalette`
    - 2.0 `game: PalettedContainer.pack`
    - 1.0 `game: Behavior.hasRequiredMemories > ImmutableMap.entrySet`
    - 1.0 `game: ThreadingDetector.checkAndLock`
    - 1.0 `game: ChunkSerializer.write`
    - 1.0 `game: Brain.getRunningBehaviors > LinkedHashMap$LinkedHashIterator.nextNode`
    - 1.0 `game: ChunkSerializer.write > ListCodec.encode`
    - 1.0 `game: ListTag.addTag > ArrayList.add`
- round 2, **frame 45.5 ms** at 13.02 s: processor 4.2, all threads stood still 41.3 (G1CollectForAllocation 41.3); before the drawing 0.2, ours: at after_block_entities 41.8; card 38.3
    - 0.8 `Flight.go < Shown.go < .. < FallsShown.frame < DestructionClient.new [Math.sqrt]`
    - 0.8 `GasBricks.order < GasBricks.read < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.values]`
    - 0.8 `FallsShown.draw < DestructionClient.new [HashMap.putVal]`
    - 0.8 `FxBloom.pass < FxBloom.halo < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 0.8 `game: ParticleRenderType$2.begin > RenderSystem.isOnRenderThread`
- round 2, **frame 36.5 ms** at 37.91 s: processor 6.2, all threads stood still 30.4 (G1CollectForAllocation 30.4); before the drawing 1.1, game: after_block_entities 30.5, smoke 3.5; card 6.3
    - 1.0 `game: Minecraft.handler$zcl000$sodium$preRender > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `MatterGl$Watch.frames < MatterCalls.card < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `MatterGl$Watch.frames < MatterCalls.card < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-glsi.so.615.71.09]`
    - 1.0 `game: RenderType.draw > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `HalfPass.begin < HalfPass.draw < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `MatterGl$Watch.frames < MatterCalls.card < .. < FxLayer.draw < FxLayer.render [2.__tls_get_addr]`
- round 2, **frame 16.0 ms** at 7.92 s: processor 16.0, all threads stood still 0.0; before the drawing 4.6, game: after_particles 1.9, smoke 5.3; card 16.1
    - 2.0 `Country.summits < Country.of < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `MatterGl.run < MatterEngine.pressure < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `Puffs.life < Puffs.add < .. < FxParticle.tick < FxPool.tick`
    - 1.0 `FxQuads.spots < FxQuads.vertex < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `game: LevelRenderer.renderLevel > 6.pthread_mutex_lock`
    - 1.0 `FallsShown.draw < DestructionClient.new [HashMap.putVal]`
    - 1.0 `Country.spread < Country.of < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `game: SingleQuadParticle.sodium$emitVertices > BufferBuilder.push`
- round 2, **frame 15.4 ms** at 6.42 s: processor 15.3, all threads stood still 0.0; before the drawing 8.2, smoke 4.2; card 7.3
    - 1.0 `BlastEchoes.ground < TerrainEcho.normal < .. < Replay.event < IncomingNetwork.register`
    - 1.0 `GlKeep.<init> < Flames.draw < Scene.painted < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `Fragments$Look.of < Fragments$Fragment.<init> < .. < Replay.event < IncomingNetwork.register [BiomeManager.getFiddle > Math.floorMod]`
    - 1.0 `Country.spread < Country.of < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `game: BiomeManager.getFiddle > Math.floorMod`
    - 1.0 `OpenAir.update < OpenAir.around < .. < FxLayer.draw < FxLayer.render [DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get]`
    - 1.0 `Front.lifted < Waves.patch < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `Matter.advance < MatterDraw.draw < .. < FxLayer.draw < FxLayer.render`
- round 2, **frame 15.4 ms** at 13.82 s: processor 15.3, all threads stood still 0.0; before the drawing 6.9, smoke 4.4; card 5.9
    - 1.2 `GasBricks.dependents < GasBricks.outdated < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.get]`
    - 1.2 `Country.settled < Country.summits < .. < FxLayer.draw < FxLayer.render`
    - 1.2 `Fragments$Look.of < Fragments$Fragment.<init> < .. < Replay.event < IncomingNetwork.register [Options.biomeBlendRadius]`
    - 1.2 `Fragments$Look.of < Fragments$Fragment.<init> < .. < Replay.event < IncomingNetwork.register [BiomeManager.getFiddle > Math.floorMod]`
    - 1.2 `Solids.blocks < Solids.read < .. < FxLayer.draw < FxLayer.render`
    - 1.2 `game: Minecraft.handler$zcl000$sodium$preRender > .[vdso]`
    - 1.2 `Country.spread < Country.of < .. < FxLayer.draw < FxLayer.render`
    - 1.2 `game: BiomeManager.getFiddledDistance`
- round 2, **client tick 6.3 ms** at 8.02 s: processor 6.3, all threads stood still 0.0
    - 0.9 `game: ClientChunkCache$Storage.getChunk`
    - 0.9 `BlastEffects$Clod.move [BlockBehaviour$BlockStateBase.getBlock]`
    - 0.9 `game: ChunkAccess.getMinBuildHeight > .itable stub`
    - 0.9 `BlastEffects$Clod.move [OffsetDoubleList.getDouble > .itable stub]`
    - 0.9 `Room.hit < Room.way < .. < FarBlasts.tick < FarRenderer.tick [Mth.sign]`
    - 0.9 `BlastHit.hit < BlastEffects$Timeline.tick < Effects.run < Effects.tick`
    - 0.9 `game: PalettedContainer.get`
- round 2, **client tick 5.9 ms** at 7.97 s: processor 5.9, all threads stood still 0.0
    - 1.0 `BlastEffects$Clod.move [CubePointRange.getDouble]`
    - 1.0 `OpenBox.clear < BlastEffects$Clod.move`
    - 1.0 `game: BlockCollisions.computeNext`
    - 1.0 `game: AxisCycle$3.cycle`
    - 1.0 `BlastEffects$Clod.move [CubePointRange.size]`
    - 1.0 `OpenBox.clear < BlastEffects$Clod.move [LevelReader.getMinBuildHeight]`
- round 2, **client tick 5.3 ms** at 7.87 s: processor 5.2, all threads stood still 0.0
    - 1.0 `game: Cursor3D.nextY`
    - 1.0 `BlastEffects$Clod.move [OffsetDoubleList.getDouble > .itable stub]`
    - 1.0 `game: ClientChunkCache$Storage.getChunk > VarHandleReferences$Array.getVolatile`
    - 1.0 `BlastTarget.spall < BlastEffects$Timeline.slab < .. < Effects.run < Effects.tick [Vec3.add]`
    - 1.0 `Room.hit < Room.way < .. < FarBlasts.tick < FarRenderer.tick [BlockGetter.clip]`
- round 2, **client tick 5.2 ms** at 8.77 s: processor 5.2, all threads stood still 0.0
    - 1.0 `game: ParticleEngine.tickParticleList > ArrayDeque.inc`
    - 1.0 `game: SimpleBitStorage.get`
    - 1.0 `BlastEffects$Clod.move [OffsetDoubleList.getDouble > .itable stub]`
    - 1.0 `BlastEffects$Clod.move [Shapes.findBits]`
    - 1.0 `game: 0x000072eb6d97fd60.apply`
- round 2, **client tick 5.0 ms** at 14.22 s: processor 4.9, all threads stood still 0.0
    - 1.0 `game: Cursor3D.advance`
    - 1.0 `game: BlockBehaviour$BlockStateBase.getBlock`
    - 1.0 `BlastEffects$Clod.move`
    - 1.0 `LocalWind.factor < SiteAir.wind < .. < FxParticle.tick < FxPool.tick [.libmLog]`
    - 1.0 `BlastLitter.kick < LocalLitter.lift < .. < Effects.run < Effects.tick [.libmExp]`
- round 2, **server tick 44.9 ms** at 13.02 s: processor 3.7, all threads stood still 41.3 (G1CollectForAllocation 41.3)
    - 0.9 `game: ChunkPos$1.tryAdvance > .itable stub`
    - 0.9 `Wreck.blows < Wreck.take < .. < Falls.tick < DestructionMod.new [Math.sqrt]`
    - 0.9 `game: SectionStorage.get > Long2ObjectOpenHashMap.get`
    - 0.9 `game: GenerationChunkHolder.getGenerationRefCount > AtomicInteger.get`
- round 2, **server tick 23.2 ms** at 14.07 s: processor 23.2, all threads stood still 0.0
    - 9.1 `game: PalettedContainer.swapPalette`
    - 3.0 `game: ChunkSerializer.write > .itable stub`
    - 2.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 2.0 `game: PalettedContainer.pack`
    - 1.0 `game: SectionStorage.get > Long2ObjectOpenHashMap.get`
    - 1.0 `game: GenerationChunkHolder.getChunkIfPresentUnchecked > CompletableFuture.getNow`
    - 1.0 `game: ChunkSerializer.write`
    - 1.0 `game: SynchedEntityData$DataItem.isSetToDefault > Integer.equals`
- round 2, **server tick 22.5 ms** at 2.17 s: processor 22.5, all threads stood still 0.0
    - 10.7 `game: PalettedContainer.swapPalette`
    - 2.1 `game: PalettedContainer.pack`
    - 1.1 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
    - 1.1 `game: CrudeIncrementalIntIdentityHashBiMap.<init>`
    - 1.1 `game: PalettedContainer.pack > so.G1CardTable::g1_mark_as_young`
    - 1.1 `game: ChunkSerializer.write > DataResult$Instance.ap2`
    - 1.1 `Wreck.doubt < Wreck.remove < .. < Front.tick < Blasts.tick [LongOpenHashSet.contains]`
    - 1.1 `game: Entity.setSharedFlag`
- round 2, **server tick 22.4 ms** at 2.12 s: processor 22.3, all threads stood still 0.0
    - 13.2 `game: PalettedContainer.swapPalette`
    - 1.0 `game: so.CallTraceStorage::put`
    - 1.0 `game: ChunkSerializer.write > KeyDispatchCodec.getCodec`
    - 1.0 `game: PersistentEntitySectionManager.canPositionTick`
    - 1.0 `game: ChunkSerializer.write > .itable stub`
    - 1.0 `game: ChunkSerializer.write > Encoder.encodeStart`
    - 1.0 `Heap.rests < Heap.tick`
    - 1.0 `game: ChunkMap.handler$zbf000$incoming$oneAnyway`
- round 2, **server tick 22.3 ms** at 14.02 s: processor 22.3, all threads stood still 0.0
    - 6.1 `game: PalettedContainer.swapPalette`
    - 2.0 `game: PalettedContainer.pack`
    - 1.0 `game: ThreadingDetector.checkAndLock > AbstractQueuedSynchronizer.compareAndSetState`
    - 1.0 `game: NbtOps$ListCollector.acceptAll > .itable stub`
    - 1.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.0 `game: ChunkSerializer.write > DataResult$Instance.ap2`
    - 1.0 `game: SectionPos.blockToSectionCoord`
    - 1.0 `game: ProcessorMailbox.registerForExecution > 6.pthread_cond_signal`

</details>

<details><summary>fire: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| game: after_sky | 0.01 | 0.09 | 3.0 | 0.0 | 2.1 | 232.6 | 160.0 | 0.0 | 28.1 |
| game: after_solid_blocks | 0.04 | 0.06 | 16.0 | 0.0 | 0.1 | 26799.2 | 0.0 | 0.0 | 4.4 |
| game: after_entities | 0.02 | 0.19 | 4.9 | 0.0 | 5.2 | 109854.1 | 109854.1 | 0.0 | 16.5 |
| ours: at after_entities | 0.00 | 0.08 | 0.9 | 0.0 | 0.9 | 40226.7 | 40226.7 | 0.0 | 18.5 |
| ours: at after_block_entities | 0.48 | 0.38 | 20.2 | 20.2 | 0.1 | 1208.5 | 4231.9 | 0.0 | 20.7 |
| game: after_translucent_blocks | 0.01 | 0.03 | 0.5 | 0.0 | 0.5 | 1768.6 | 1768.6 | 0.0 | 2.5 |
| game: after_particles | 0.03 | 0.17 | 1.8 | 0.0 | 1.8 | 112424.6 | 112424.6 | 0.0 | 62.8 |
| layer, gathering | 0.00 | 0.65 | 0.0 | 0.0 | 0.1 | 595.6 | 297.8 | 0.0 | 2.9 |
| models | 0.01 | 0.03 | 6.3 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.3 |
| models, depth | 0.05 | 0.06 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 0.8 |
| heat | 0.14 | 0.06 | 2.0 | 0.0 | 2.0 | 97.5 | 97.5 | 0.0 | 1.4 |
| smoke | 2.36 | 0.49 | 1.0 | 25.8 | 0.9 | 14931.6 | 0.0 | 1.2 | 49.8 |
| quads | 0.23 | 0.35 | 4.3 | 0.0 | 9.0 | 441888.8 | 306763.7 | 0.0 | 4.5 |
| bloom | 0.09 | 0.13 | 10.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.0 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| rest | 0.00 | 0.00 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `BrickCells.join` (smoke) | 99.7 |
| background - `GasBricks$Cells.brick` (smoke) | 84.7 |
| background - `BrickCells.lines` (smoke) | 59.7 |
| render frame `GlKeep.<init>` (smoke) | 49.1 |
| background - `CellPyramid.keep` (smoke) | 36.7 |
| background - `BrickCells.border` (smoke) | 23.5 |
| background - `Coarse.solve` (debris) | 20.7 |
| render frame `FxBloom.pass` (fx-passes) | 19.1 |
| render frame `Flow.draw` (fire) | 17.7 |
| render frame `SmokeTubes.square` (smoke) | 15.8 |
| render frame `FrameCopy.depth` (scene) | 15.5 |
| render frame `SceneDepth.update` (scene) | 14.8 |
| render frame `MatterGl.run` (smoke) | 14.7 |
| render frame `Flow.dispatch` (fire) | 14.1 |
| render frame `Thermal.at` (blast) | 14.0 |
| background - `BrickCells.flat` (smoke) | 13.1 |
| render frame `FxQuads.screen` (fx-passes) | 11.8 |
| render frame `OwnShader.apply` (scene) | 11.4 |

| garbage | MB/s |
|---|---|
| background `BrickCells.of` (smoke): [B | 8.01 |
| render `FallsShown.draw` (debris): java.util.ArrayList$Itr | 2.32 |
| render `Country.of` (smoke): [D | 1.97 |
| render `FrameChain.read` (the bench itself): [J | 1.88 |
| render `Country.spread` (smoke): [D | 1.73 |
| render `FallsShown.draw` (debris): org.joml.Matrix3f | 1.24 |
| render `Flames.part` (fire): org.joml.Vector4f | 1.23 |
| background `GasBricks$Cells.brick` (smoke): [[Lua.zentix.matter.blocks.GasUnit; | 1.07 |
| render `FallsShown.draw` (debris): ua.zentix.destruction.client.FallsShown$Placed | 0.82 |
| render `MatterEngine.held` (smoke): java.util.ArrayList$Itr | 0.81 |
| render `Thermal.<init>` (blast): [D | 0.66 |
| render `Flow.name` (fire): ua.zentix.fire.client.Flow$$Lambda+0x0000757965857878 | 0.64 |

</details>

<details><summary>fire: the longest frames and ticks, and what stood in each</summary>

- round 1, **frame 35.8 ms** at 16.70 s: processor 6.7, all threads stood still 29.0 (G1CollectForAllocation 29.0); before the drawing 0.2, ours: at after_entities 29.5, ours: at after_block_entities 2.5, layer, gathering 1.0; card 7.4
    - 1.9 `FrameCopy.depth < OwnLight.depth < .. < Scene.painted < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `FrameChain.mark < FrameChain.begin < DevBench.new [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `FxQuads.screen < HalfPass.draw < FxLayer.draw < FxLayer.render`
    - 1.0 `SmokeTubes.cut < SmokeTubes.piece < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `OwnShader.apply < HeatPass.quads < .. < FxLayer.draw < FxLayer.render [ShaderInstance.apply > GL20C.nglUniform4fv]`
    - 1.0 `GlKeep.<init> < Flames.draw < Scene.painted < FxLayer.render [6.getpid]`
- round 1, **frame 18.9 ms** at 0.87 s: processor 18.8, all threads stood still 0.0; before the drawing 6.4, game: after_particles 1.5, layer, gathering 1.4, smoke 6.9; card 19.9
    - 1.0 `ClientGas.solid < GameBlocks.open < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `FxQuads.spots < FxQuads.vertex < .. < FxLayer.draw < FxLayer.render [Unsafe.getFloat]`
    - 1.0 `Country.of < Waves.lay < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `game: BlockBehaviour$BlockStateBase.getBlock`
    - 1.0 `Brick.air < MatterEngine.open < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `Country.spread < Country.of < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `game: LevelRenderer.renderSky > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `FrameCopy.depth < OwnLight.depth < .. < Scene.painted < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
- round 1, **frame 17.5 ms** at 0.77 s: processor 17.4, all threads stood still 0.0; before the drawing 6.0, ours: at after_block_entities 1.2, game: after_particles 1.6, layer, gathering 1.6, smoke 3.4; card 14.0
    - 1.1 `DevHands.tick [6.__close_nocancel]`
    - 1.1 `game: SectionPos.asLong`
    - 1.1 `Fragments$Fragment.move < Fragments$Fragment.tick [LevelReader.getMinBuildHeight]`
    - 1.1 `FallsShown.put < FallsShown.draw < DestructionClient.new [VertexConsumer.setColor]`
    - 1.1 `FrameChain.mark < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.1 `FxQuads.unorm < FxQuads.vertex < .. < FxLayer.draw < FxLayer.render`
    - 1.1 `Flow.dispatch < Flow.run < .. < Scene.painted < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-glsi.so.615.71.09]`
    - 1.1 `OpenAir.update < OpenAir.around < .. < FxLayer.draw < FxLayer.render [DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get]`
- round 1, **frame 17.2 ms** at 12.67 s: processor 17.1, all threads stood still 0.0; before the drawing 11.2, ours: at after_block_entities 1.3; card 6.7
    - 8.1 `game: Minecraft.handler$zcl000$sodium$preRender > .[vdso]`
    - 1.0 `FallsShown.put < FallsShown.draw < DestructionClient.new`
    - 1.0 `OpenAir.fill < OpenAir.load < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `Making.go < FallsShown.solids < .. < Events.hear < Running.hear [so.CgroupV2Subsystem::cpu_controller]`
    - 1.0 `game: Minecraft.handler$zcl000$sodium$preRender > ./usr/lib/x86_64-linux-gnu/libc.so.6`
    - 1.0 `game: ParticleRenderType$3.begin`
    - 1.0 `FarModels.withAtlasBound < FarModels.render < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `Flow.dispatch < Flow.run < .. < Scene.painted < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
- round 1, **frame 16.5 ms** at 0.72 s: processor 16.5, all threads stood still 0.0; before the drawing 5.9, game: after_particles 1.6, layer, gathering 1.5, smoke 3.3; card 13.1
    - 1.0 `HalfPass.runs < LayerPrograms.runs < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `BlastEffects$Clod.move [BlockBehaviour$BlockStateBase.getBlock]`
    - 1.0 `HeatPass.quads < HeatPass.draw < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `game: BiomeManager.getFiddledDistance`
    - 1.0 `Brick.air < MatterEngine.open < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `PieceMesh.<init> < Making$Looks.mesh < .. < Events.hear < Running.hear [0x0000757965855ec8.apply]`
    - 1.0 `FarFlightView.blocked < FarBlasts.clear < FarBlasts.tick < FarRenderer.tick [ClientChunkCache$Storage.getChunk]`
    - 1.0 `game: ParticleEngine.render > ArrayDeque.nonNullElementAt`
- round 1, **client tick 6.7 ms** at 1.12 s: processor 6.7, all threads stood still 0.0
    - 1.0 `game: LevelReader.getMinBuildHeight`
    - 1.0 `BlastEffects$Clod.move [Particle.move]`
    - 1.0 `game: BlockCollisions.<init> > AbstractIterator.<init>`
    - 1.0 `game: BiomeManager.getFiddledDistance`
    - 1.0 `Deafness.gain < ClientSounds$1.gain < .. < SoundFilters.loops < SceneClient.new [Collections$SynchronizedMap.get]`
    - 1.0 `BlastEffects$Clod.move [VoxelShape.get]`
    - 1.0 `BlastEffects$Clod.move [Cursor3D.getNextType]`
- round 1, **client tick 6.2 ms** at 0.87 s: processor 6.1, all threads stood still 0.0
    - 1.0 `OpenBox.clear < Fragments$Fragment.move < Fragments$Fragment.tick [Level.dimensionType]`
    - 1.0 `game: ParticleEngine.tickParticle`
    - 1.0 `OpenBox.clear < BlastEffects$Clod.move`
    - 1.0 `game: BlockBehaviour$BlockStateBase.getBlock`
    - 1.0 `BlastPulse.friedlander < BlastPulse.render < .. < Effects.run < Effects.tick [.libmExp]`
    - 1.0 `LocalWind.run < LocalWind.filter < .. < FarBlasts.air < Exhaust.debris`
- round 1, **client tick 6.0 ms** at 1.17 s: processor 6.0, all threads stood still 0.0
    - 1.0 `BlastEffects$Clod.move [Direction$Axis$2.choose]`
    - 1.0 `game: LevelRenderer.addParticle`
    - 1.0 `OpenBox.clear < BlastEffects$Clod.move [PalettedContainer.get]`
    - 1.0 `Fragments$Fragment.move < Fragments$Fragment.tick [Mth.binarySearch]`
    - 1.0 `Ducking.factor < ClientSounds.duck < EngineSound.tick [.libmPow]`
    - 1.0 `game: Particle.tick`
- round 1, **client tick 5.9 ms** at 19.47 s: processor 5.8, all threads stood still 0.0
    - 1.2 `BlastEffects$Clod.move [Direction$Axis$3.choose]`
    - 1.2 `BlastEffects$Clod.move [BlockBehaviour$BlockStateBase.getBlock]`
    - 1.2 `BlastEffects$Clod.move [Level.dimensionType]`
    - 1.2 `BlastEffects$Clod.move [OffsetDoubleList.getDouble > .itable stub]`
    - 1.2 `Fragments$Fragment.tick [BlockCollisions.computeNext > AbstractIterator.endOfData]`
- round 1, **client tick 5.7 ms** at 0.82 s: processor 5.6, all threads stood still 0.0
    - 1.1 `Fragments.tick < FarthestPool.purge`
    - 1.1 `OpenBox.clear < Fragments$Fragment.move < Fragments$Fragment.tick [LinearPalette.valueFor]`
    - 1.1 `game: PalettedContainer$Strategy.getIndex`
    - 1.1 `OpenBox.clear < BlastEffects$Clod.move [SimpleBitStorage.cellIndex]`
    - 1.1 `game: PalettedContainer.get`
- round 1, **server tick 7.4 ms** at 13.97 s: processor 7.4, all threads stood still 0.0
    - 2.1 `game: PalettedContainer.swapPalette`
    - 1.1 `game: SimpleBitStorage.<init>`
    - 1.1 `game: DataLayerStorageMap.getLayer`
    - 1.1 `DebrisEntity.tick`
    - 1.1 `game: ChunkSerializer.write > .itable stub`
    - 1.1 `Wreck.way < Falls.way < Aloft$Nbt.write [Int2LongOpenHashMap.containsKey]`
- round 1, **server tick 7.0 ms** at 23.97 s: processor 7.0, all threads stood still 0.0
    - 2.3 `game: PalettedContainer.swapPalette`
    - 1.2 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
    - 1.2 `Burnt$Nbt.write [Long2ObjectLinkedOpenHashMap$1.spliterator]`
    - 1.2 `game: PalettedContainer$Strategy.calculateBitsForSerialization`
    - 1.2 `game: PalettedContainer.pack`
- round 1, **server tick 6.7 ms** at 3.97 s: processor 6.7, all threads stood still 0.0
    - 1.1 `game: ChunkAccess.writeAttachmentsToNBT > 0x00007579654bc5a0.apply`
    - 1.1 `game: ListTag.<init>`
    - 1.1 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.1 `game: ListTag.addTag > ArrayList.add`
    - 1.1 `Burnt$Nbt.write [0x0000757964454440.apply]`
    - 1.1 `game: OneShot.getStatus`
- round 1, **server tick 6.0 ms** at 2.77 s: processor 6.0, all threads stood still 0.0
    - 1.2 `game: 0x00007579653e4000.apply`
    - 1.2 `game: PalettedContainer.codec > RecordCodecBuilder$Instance$3.toString`
    - 1.2 `game: PalettedContainer.pack`
    - 1.2 `game: Util.getNanos > .[vdso]`
    - 1.2 `game: PalettedContainer.swapPalette`
- round 1, **server tick 5.9 ms** at 34.02 s: processor 5.9, all threads stood still 0.0
    - 1.0 `game: ChunkHolder.getTickingChunk`
    - 1.0 `game: ChunkAccess.writeAttachmentsToNBT > so.MemAllocator::allocate`
    - 1.0 `game: ChunkAccess.writeAttachmentsToNBT > RecordBuilder.add`
    - 1.0 `Aloft$Nbt.write [Long2ObjectMap.forEach]`
    - 1.0 `game: PalettedContainer.pack`
    - 1.0 `game: CrudeIncrementalIntIdentityHashBiMap.hash`
- round 2, **frame 60.8 ms** at 11.72 s: processor 10.2, all threads stood still 50.5 (G1CollectForAllocation 50.5); before the drawing 1.7, game: after_sky 51.6, ours: at after_block_entities 2.4, layer, gathering 1.2; card 7.1
    - 1.0 `Thermal.between < Thermal.at < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `game: DataLayerStorageMap.getLayer`
    - 1.0 `game: LivingEntity.tick`
    - 1.0 `HalfPass$Plan.oneTrailOnePass < HalfPass$Plan.classify < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `FrameCopy.depth < OwnLight.depth < .. < Scene.painted < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `Flames.write < Flames.read < .. < Scene.painted < FxLayer.render`
    - 1.0 `Flow.read < Flow.volume < .. < Scene.painted < FxLayer.render [./usr/lib/x86_64-linux-gnu/libc.so.6]`
    - 1.0 `QuadMesh.draw < QuadMesh.drawAlone < .. < DebrisRenderer.renderPart < DebrisRenderer.render [BufferBuilder.normalIntValue]`
- round 2, **frame 20.6 ms** at 8.62 s: processor 20.6, all threads stood still 0.0; before the drawing 12.0, layer, gathering 1.0, smoke 5.5; card 6.0
    - 7.2 `game: Minecraft.handler$zcl000$sodium$preRender > .[vdso]`
    - 2.1 `MatterGl.run < MatterPicture.over < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 2.1 `GameBlocks.open < GameBlocks.estimate < .. < FxLayer.draw < FxLayer.render`
    - 2.1 `game: Minecraft.handler$zcl000$sodium$preRender > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `SourceProbes.update < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libc.so.6]`
    - 1.0 `MatterEngine.away < MatterEngine.act < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `FxQuads.tube < SmokeTubes.cut < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `Fragments$Fragment.vertex < Fragments$Fragment.render [ByteBufferBuilder.reserve]`
- round 2, **frame 17.4 ms** at 15.42 s: processor 17.3, all threads stood still 0.0; before the drawing 9.6, layer, gathering 1.1, smoke 3.9; card 5.6
    - 4.8 `game: Minecraft.handler$zcl000$sodium$preRender > .[vdso]`
    - 1.9 `game: Minecraft.handler$zcl000$sodium$preRender > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `FarFlightView.knotAfter < FarFlightView.knots < .. < FxLayer.draw < FxLayer.render [Math.max]`
    - 1.0 `GameBlocks.estimate < GameBlocks.fill < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `FallsShown.put < FallsShown.draw < DestructionClient.new`
    - 1.0 `Mix$Blast.power < Mix$Blast.squares < .. < Effects.run < Effects.tick`
    - 1.0 `FxQuads.elements < FxQuads.drawRange < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `Fragments$Fragment.tick [ChunkAccess.getMinBuildHeight]`
- round 2, **frame 17.0 ms** at 6.06 s: processor 16.9, all threads stood still 0.0; before the drawing 10.2, smoke 3.5; card 9.1
    - 5.0 `game: Minecraft.handler$zcl000$sodium$preRender > .[vdso]`
    - 3.0 `game: Minecraft.handler$zcl000$sodium$preRender > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `OpenAir.update < OpenAir.around < .. < FxLayer.draw < FxLayer.render [DataLayerStorageMap.getLayer]`
    - 1.0 `MatterGl.run < MatterEngine.aprons < .. < FxLayer.draw < FxLayer.render [.[vdso]]`
    - 1.0 `Making.go < FallsShown.solids < .. < Events.hear < Running.hear [6.open]`
    - 1.0 `GameBlocks$Columns.go < GameBlocks.ready < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `Brick.air < MatterEngine.open < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `SmokeTubes.square < SmokeTubes.cut < .. < FxLayer.draw < FxLayer.render`
- round 2, **frame 14.8 ms** at 2.42 s: processor 14.8, all threads stood still 0.0; before the drawing 10.5; card 6.5
    - 5.9 `game: Minecraft.handler$zcl000$sodium$preRender > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 2.0 `game: Minecraft.handler$zcl000$sodium$preRender > ./usr/lib/x86_64-linux-gnu/libc.so.6`
    - 1.0 `game: Minecraft.handler$zcl000$sodium$preRender > .[vdso]`
    - 1.0 `OpenBox.clear < FxParticle.open < .. < FxParticle.tick < FxPool.tick [PalettedContainer$Strategy.getIndex]`
    - 1.0 `game: BiomeManager.getFiddle > Math.floorMod`
    - 1.0 `SmokeTubes.square < SmokeTubes.cut < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `HalfPass.begin < HalfPass.draw < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `Flow.read < Flow.run < .. < Scene.painted < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
- round 2, **client tick 3.9 ms** at 18.52 s: processor 3.8, all threads stood still 0.0
    - 1.0 `Puffs.thermal < Puffs.add < .. < FxParticle.tick < FxPool.tick`
    - 1.0 `Fragments$Fragment.move < Fragments$Fragment.tick [PalettedContainer$Strategy.getIndex]`
    - 1.0 `game: BiomeManager.getFiddledDistance`
    - 1.0 `FarTerrain.of < BlastEchoes.ground < .. < Effects.run < Effects.tick [SimpleBitStorage.cellIndex]`
- round 2, **client tick 3.4 ms** at 14.37 s: processor 3.4, all threads stood still 0.0
    - 0.8 `DebrisEntity.tick [Cursor3D.nextX]`
    - 0.8 `Shares.<init> < Shares.run < FxPool.tick`
    - 0.8 `Fragments$Fragment.tick [BlockBehaviour.getCollisionShape]`
    - 0.8 `Deafness.tell < Deafness.tick < ClientNuclear.tick [ResourceLocation.equals]`
- round 2, **client tick 3.4 ms** at 6.97 s: processor 3.3, all threads stood still 0.0
    - 1.1 `BlastPulse.friedlander < BlastPulse.render < .. < Effects.run < Effects.tick [.libmExp]`
    - 1.1 `Rumble.tick < Ear.rumble < .. < Senses.tick < SceneClient.new [Arrays.fill]`
    - 1.1 `game: BiomeManager.getBiome`
- round 2, **client tick 3.4 ms** at 6.18 s: processor 3.3, all threads stood still 0.0
    - 1.1 `BlastPulse.friedlander < BlastPulse.render < .. < Effects.run < Effects.tick`
    - 1.1 `Fragments.step < Fragments$Fragment.tick`
    - 1.1 `game: Block.defaultBlockState`
- round 2, **client tick 3.1 ms** at 15.52 s: processor 3.1, all threads stood still 0.0
    - 1.0 `OpenBox.clear < Fragments$Fragment.move < Fragments$Fragment.tick`
    - 1.0 `game: LinearCongruentialGenerator.next`
    - 1.0 `game: SimpleBitStorage.get`
- round 2, **server tick 11.7 ms** at 4.46 s: processor 11.7, all threads stood still 0.0
    - 2.9 `game: PalettedContainer.swapPalette`
    - 1.9 `game: PalettedContainer.pack`
    - 1.0 `Burnt$Nbt.write [ArrayList.indexOfRange]`
    - 1.0 `game: ChunkAccess.writeAttachmentsToNBT > DataResult$Success.lifecycle`
    - 1.0 `DevTake.serverTick < DevHands.serverTick < DevHands.new [Class.getName]`
    - 1.0 `game: ChunkAccess.writeAttachmentsToNBT > Function.andThen`
    - 1.0 `Aloft$Nbt.write [CompoundTag.putString > HashMap.newNode]`
    - 1.0 `DebrisEntity.tick [SimpleBitStorage.cellIndex]`
- round 2, **server tick 10.2 ms** at 4.36 s: processor 10.2, all threads stood still 0.0
    - 2.8 `game: PalettedContainer.swapPalette`
    - 0.9 `Aloft$Nbt.write [0x000072eb6da68ae0.apply]`
    - 0.9 `TerrainSurvey$Known.page < TerrainSurvey$Known.get < .. < VirtualFlights.tick < StrikeWorld.onLevelTick [Long2ObjectOpenHashMap.get]`
    - 0.9 `game: ChunkAccess.writeAttachmentsToNBT > .itable stub`
    - 0.9 `WorkScheduler.impactClock < WorkScheduler$1.clock < Lanes.beforeWorld [IdentityHashMap.get]`
    - 0.9 `game: ChunkSerializer.write > RecordCodecBuilder$Instance.ap2`
    - 0.9 `game: Entity.baseTick > .vtable stub`
    - 0.9 `game: CrudeIncrementalIntIdentityHashBiMap.findEmpty`
- round 2, **server tick 7.9 ms** at 14.41 s: processor 7.8, all threads stood still 0.0
    - 2.2 `game: PalettedContainer.swapPalette`
    - 1.1 `game: 0x000072eb6d7b0f10.test`
    - 1.1 `game: 6.syscall`
    - 1.1 `ChunkSaves.onSave [CompoundTag.getTagType]`
    - 1.1 `game: ChunkSerializer.write > .itable stub`
    - 1.1 `Burnt$Nbt.write [Sink$ChainedReference.end]`
- round 2, **server tick 6.8 ms** at 14.51 s: processor 6.8, all threads stood still 0.0
    - 2.3 `game: PalettedContainer.swapPalette`
    - 1.1 `game: ChunkMap.processUnloads > Long2ObjectLinkedOpenHashMap$MapIterator.nextEntry`
    - 1.1 `game: ChunkAccess.writeAttachmentsToNBT > .itable stub`
    - 1.1 `game: LevelReader.getChunk`
    - 1.1 `Aloft$Nbt.write [Long2ObjectOpenHashMap.containsKey]`
- round 2, **server tick 6.4 ms** at 24.51 s: processor 6.4, all threads stood still 0.0
    - 2.1 `game: PalettedContainer.swapPalette`
    - 1.1 `game: CompoundTag.put > HashMap.putVal`
    - 1.1 `game: PalettedContainerRO$PackedData.<init>`
    - 1.1 `game: AcquirePoi.create > DirectMethodHandle.allocateInstance`
    - 1.1 `game: Util.getNanos > .[vdso]`

</details>

<details><summary>near: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| ours: before the frame | 0.00 | 0.03 | 0.0 | 0.0 | 0.2 | 1575.3 | 18752.3 | 0.0 | 2.3 |
| game: after_sky | 0.01 | 0.12 | 3.0 | 0.0 | 2.1 | 224.2 | 160.0 | 0.0 | 19.0 |
| game: after_solid_blocks | 0.05 | 0.07 | 8.2 | 0.0 | 0.1 | 6910.4 | 3956.8 | 0.0 | 10.3 |
| ours: at after_cutout_blocks | 0.08 | 0.08 | 1.7 | 5.9 | 2.5 | 12534.2 | 12483.2 | 0.0 | 4.5 |
| game: after_entities | 0.04 | 0.33 | 17.4 | 0.0 | 17.4 | 172094.5 | 172094.5 | 0.0 | 35.1 |
| ours: at after_block_entities | 0.02 | 0.02 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.5 |
| game: after_translucent_blocks | 0.01 | 0.02 | 0.5 | 0.0 | 0.5 | 1240.3 | 1240.3 | 0.0 | 2.0 |
| game: after_particles | 0.00 | 0.11 | 0.9 | 0.0 | 0.9 | 120701.1 | 120701.1 | 0.0 | 27.1 |
| layer, gathering | 0.00 | 0.15 | 0.4 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 7.1 |
| nuclear, gathering | 0.00 | 0.02 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |
| models | 0.00 | 0.10 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 5.1 |
| models, depth | 0.04 | 0.05 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 0.7 |
| water | 0.05 | 0.07 | 1.0 | 0.0 | 6.1 | 3179.5 | 48.0 | 0.0 | 0.8 |
| ball | 0.06 | 0.03 | 1.0 | 0.0 | 1.0 | 4936.9 | 2492.5 | 0.0 | 0.8 |
| composite | 0.14 | 0.08 | 1.0 | 0.0 | 1.1 | 1274.3 | 50.1 | 0.1 | 0.8 |
| heat | 0.10 | 0.04 | 1.0 | 0.0 | 1.0 | 2492.5 | 1270.2 | 0.0 | 0.8 |
| smoke | 2.03 | 0.74 | 1.0 | 22.9 | 1.3 | 11723.3 | 124105.0 | 1.1 | 82.9 |
| probes | 0.23 | 0.05 | 1.5 | 0.0 | 2.5 | 4943.1 | 99.0 | 0.0 | 1.3 |
| quads | 0.04 | 0.09 | 2.2 | 0.0 | 3.7 | 37163.2 | 19105.0 | 0.0 | 1.7 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| ours: gui concussion | 0.01 | 0.03 | 0.4 | 0.0 | 0.4 | 18.0 | 18.0 | 0.0 | 0.2 |
| rest | 0.00 | 0.00 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |
| light: rays | 0.06 | 0.03 | 0.9 | 0.0 | 0.9 | 45.8 | 45.8 | 0.0 | 0.8 |
| light: filter | 0.02 | 0.01 | 0.4 | 0.0 | 0.4 | 21.2 | 21.2 | 0.0 | 0.3 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `Collapse.support` (ruins) | 238.6 |
| background - `Collapse.alone` (ruins) | 47.5 |
| background - `Collapse.distances` (ruins) | 39.9 |
| background - `BrickCells.join` (smoke) | 35.2 |
| background - `GasBricks$Cells.brick` (smoke) | 34.4 |
| render frame `GlKeep.<init>` (smoke) | 26.9 |
| background - `BrickCells.lines` (smoke) | 19.6 |
| background - `RuinWindow.props` (ruins) | 18.8 |
| background - `CellPyramid.keep` (smoke) | 18.3 |
| render frame `CloudModel.logLine` (nuke-server) | 17.8 |
| render frame `MatterGl.run` (smoke) | 15.8 |
| render frame `SceneDepth.update` (scene) | 15.7 |
| background - `Bare.of` (scars) | 15.5 |
| background - `ChunkShot$Sec.layers` (ruins) | 14.8 |
| render frame `Fragments$Fragment.render` (fx-effects) | 14.1 |
| render frame `ClientGas.solid` (smoke) | 13.4 |
| render frame `GameBlocks.held` (smoke) | 13.2 |
| background - `BrickCells.border` (smoke) | 13.0 |

| garbage | MB/s |
|---|---|
| background `RuinWindow.spread` (ruins): [S | 4.56 |
| render `Country.of` (smoke): [D | 3.50 |
| render `MushroomModel.shape` (nuke-server): ua.zentix.incoming.nuclear.model.MushroomModel$Shape | 2.90 |
| server `RuinContext.shadow` (ruins): [I | 2.44 |
| background `RuinWindow.<init>` (ruins): [I | 2.40 |
| render `GasBricks.send` (smoke): ua.zentix.matter.blocks.GasBricks$Sent | 2.38 |
| render `GasBricks.first` (smoke): ua.zentix.matter.blocks.GasBricks$Read | 2.15 |
| render `FrameChain.read` (the bench itself): [J | 2.14 |
| background `BrickCells.of` (smoke): [B | 2.09 |
| render `ClientGas.unread` (smoke): [I | 1.99 |
| render `Country.spread` (smoke): [D | 1.55 |
| background `Blast$Solver.<init>` (ruins): [I | 1.45 |

</details>

<details><summary>near: the longest frames and ticks, and what stood in each</summary>

- round 1, **frame 77.2 ms** at 0.31 s: processor 16.5, all threads stood still 40.4 (G1TryInitiateConcMark 40.4); before the drawing 2.9, ours: before the frame 3.8, game: after_solid_blocks 44.0, game: after_entities 1.3, light: reading land 5.7, smoke 15.2; card 25.6
    - 2.1 `TerrainTiles$Layer.peek < TerrainTiles.column < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.get]`
    - 2.1 `FarTops.get < GameBlocks.top < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.get]`
    - 1.0 `FrameQueue.begin < FrameQueue.hold [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `ClientGas.solid < GameBlocks.open < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `game: so.CodeHeap::find_blob`
    - 1.0 `game: so.Method::is_method_handle_intrinsic`
    - 1.0 `WaveFalls.taken < WaveFalls.near < WaveFalls.prepare < WaveFalls.frame [./usr/lib/x86_64-linux-gnu/libc.so.6]`
    - 1.0 `game: BiomeManager.getFiddledDistance`
- round 1, **frame 62.0 ms** at 0.39 s: processor 21.4, all threads stood still 0.0; before the drawing 14.5, ours: before the frame 12.7, layer, gathering 3.5, light: reading land 1.8, light: bodies 3.4, smoke 21.9; card 22.8
    - 2.9 `DustTop.canopy < DustTop.top < .. < FxLayer.draw < FxLayer.render [ResourceLocation.equals > String.equals]`
    - 1.4 `FarTops.add < GameBlocks.top < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.rehash]`
    - 1.4 `FrightPose.sits < FrightPose.apply [Int2ObjectOpenHashMap.get]`
    - 1.4 `OwnShader.apply < NukePass.quad < .. < FxLayer.draw < FxLayer.render [ShaderInstance.apply > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.4 `FarTops.get < GameBlocks.top < .. < FxLayer.draw < FxLayer.render`
    - 1.4 `GameBlocks.held < GameBlocks.chunk < .. < FxLayer.draw < FxLayer.render`
    - 1.4 `DustTop.top < OurLand.top < .. < FxLayer.draw < FxLayer.render [Heightmap.getFirstAvailable]`
    - 1.4 `ClientBlocks.nearest < ClientBlocks.ground < .. < FxLayer.draw < FxLayer.render [ClientChunkCache$Storage.getChunk > VarHandleReferences$Array.getVolatile]`
- round 1, **frame 59.8 ms** at 0.50 s: processor 17.2, all threads stood still 8.3 (G1PauseRemark 8.3); before the drawing 5.6, ours: before the frame 10.2, game: after_entities 1.2, layer, gathering 2.1, light: reading land 4.3, composite 1.1, heat 3.8, smoke 17.3, ours: gui nuke_flash 10.9; card 33.5
    - 3.4 `FarTops.get < GameBlocks.top < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.get]`
    - 1.1 `GasBricks.send < GasBricks.first < .. < FxLayer.draw < FxLayer.render`
    - 1.1 `SectionMarks.sameBits < SectionMarks.blocks < .. < WaveFalls.prepare < WaveFalls.frame [SingleValuePalette.getSize]`
    - 1.1 `BallGround.update < BallShadow.prepare < FxLayer.draw < FxLayer.render [.[vdso]]`
    - 1.1 `OpenAir.fill < OpenAir.load < .. < FxLayer.draw < FxLayer.render`
    - 1.1 `FlashAftermath$Smoke.tick < Effects.run < Effects.tick`
    - 1.1 `game: Gui.render > ConsumerEventHandler.invoke`
    - 1.1 `GameBlocks$Columns.go < GameBlocks.ready < .. < FxLayer.draw < FxLayer.render`
- round 1, **frame 48.9 ms** at 0.45 s: processor 20.5, all threads stood still 0.0; before the drawing 9.9, ours: before the frame 3.9, nuclear, gathering 2.8, light: reading land 1.5, composite 3.9, smoke 23.6; card 24.1
    - 4.4 `FarTops.get < GameBlocks.top < .. < FxLayer.draw < FxLayer.render`
    - 2.9 `GameBlocks.held < GameBlocks.chunk < .. < FxLayer.draw < FxLayer.render`
    - 2.9 `TerrainTiles$Layer.peek < TerrainTiles.column < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.get]`
    - 1.5 `Detonation.id < ClientNuclear.detonation < .. < Effects.run < Effects.tick`
    - 1.5 `Detonation.hashCode < Detonation.laws < .. < FxLayer.draw < FxLayer.render [ObjectMethods.hashCombiner]`
    - 1.5 `OpenAir.load < OpenAir.update < .. < FxLayer.draw < FxLayer.render [ClientChunkCache.isValidChunk]`
    - 1.5 `ClientBlocks.nearest < ClientBlocks.ground < .. < FxLayer.draw < FxLayer.render [ClientChunkCache$Storage.getIndex]`
    - 1.5 `FarTops.get < GameBlocks.top < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.get]`
- round 1, **frame 46.7 ms** at 0.26 s: processor 24.4, all threads stood still 0.0; before the drawing 9.9, game: after_solid_blocks 3.9, layer, gathering 4.6, light: reading land 1.3, light: bodies 4.3, heat 4.2, smoke 12.3, ours: at after_level 2.2; card 20.1
    - 2.3 `MatterEngine.clear < MatterEngine.open < .. < FxLayer.draw < FxLayer.render [DirectByteBuffer.ix]`
    - 2.3 `NukeAfter.storm < NukeAfter.measure < .. < NukeSounds$Schedule.tick < ClientNuclear.tick`
    - 1.2 `FarTops.get < GameBlocks.top < .. < FxLayer.draw < FxLayer.render`
    - 1.2 `RuinsAhead.put < RuinsAhead.frame [LongLinkedOpenHashSet.add]`
    - 1.2 `FireStorm.refresh < NukeAfter.storm < .. < NukeSounds$Schedule.tick < ClientNuclear.tick`
    - 1.2 `BallGround.top < BallGround.read < .. < FxLayer.draw < FxLayer.render`
    - 1.2 `GameBlocks.chunk < GameBlocks.lone < .. < FxLayer.draw < FxLayer.render`
    - 1.2 `ClientBlocks.nearest < ClientBlocks.ground < .. < FxLayer.draw < FxLayer.render [ClientChunkCache$Storage.getChunk > VarHandleReferences$Array.getVolatile]`
- round 1, **client tick 8.7 ms** at 0.39 s: processor 2.4, all threads stood still 0.0
    - 2.4 `game: .flush_icache_stub`
- round 1, **client tick 7.6 ms** at 0.19 s: processor 2.3, all threads stood still 0.0
    - 2.3 `ClientNuclear.detonation < FlashAftermath$Smoke.tick < Effects.run < Effects.tick`
- round 1, **client tick 6.1 ms** at 0.27 s: processor 5.0, all threads stood still 0.0
    - 2.0 `NukeAfter.storm < NukeAfter.measure < .. < NukeSounds$Schedule.tick < ClientNuclear.tick`
    - 1.0 `BlastWall.head < NukePall.tick < ClientNuclear.tick`
    - 1.0 `FireStorm.refresh < NukeAfter.storm < .. < NukeSounds$Schedule.tick < ClientNuclear.tick`
    - 1.0 `game: PalettedContainer.get`
- round 1, **client tick 6.1 ms** at 0.01 s: processor 5.7, all threads stood still 0.0
    - 1.9 `FarTerrain.of < BlastEchoes.ground < .. < NukeSounds$Schedule.tick < ClientNuclear.tick [ClientChunkCache$Storage.getChunk]`
    - 1.9 `FlashAftermath$Emp.scan < FlashAftermath$Emp.tick < Effects.run < Effects.tick [LevelChunkSection.getStates]`
    - 1.9 `TremorSounds.rattle < TremorSounds.tick < ClientNuclear.tick`
- round 1, **client tick 6.0 ms** at 0.45 s: processor 1.9, all threads stood still 0.0
    - 1.9 `Detonation.id < ClientNuclear.detonation < .. < Effects.run < Effects.tick`
- round 1, **server tick 54.1 ms** at 0.31 s: processor 5.6, all threads stood still 40.4 (G1TryInitiateConcMark 40.4)
    - 1.9 `game: ./root/incoming/mod/run/client/config/spark/tmp-client/spark-14aed59b1a9e5-libasyncProfiler.so.tmp (deleted)`
    - 1.9 `game: Brain.startEachNonRunningBehavior > LinkedHashMap$LinkedHashIterator.nextNode`
    - 1.9 `TickTiming$1.drops < TickTiming.push < TickTiming.popPush`
- round 1, **server tick 36.4 ms** at 0.51 s: processor 13.7, all threads stood still 8.3 (G1PauseRemark 8.3)
    - 3.4 `game: PalettedContainer.swapPalette`
    - 1.7 `game: Brain.startEachNonRunningBehavior > TreeMap.values`
    - 1.7 `game: so.CodeHeap::findNMethod`
    - 1.7 `game: SimpleBitStorage.get`
    - 1.7 `game: HashMapPalette.getEntries > AbstractIterator.endOfData`
    - 1.7 `game: ./root/incoming/mod/run/client/config/spark/tmp-client/spark-14aed59b1a9e5-libasyncProfiler.so.tmp (deleted)`
    - 1.7 `game: PalettedContainer.pack`
- round 1, **server tick 26.4 ms** at 2.71 s: processor 26.4, all threads stood still 0.0
    - 8.1 `game: PalettedContainer.swapPalette`
    - 2.0 `AreaLoader.drainReleases < AreaLoader.tick < StrikeWorld.onLevelTick [ChunkMap.getUpdatingChunkIfPresent > Long2ObjectLinkedOpenHashMap.get]`
    - 2.0 `game: ChunkSerializer.write > .itable stub`
    - 2.0 `game: PalettedContainer.pack`
    - 1.0 `AreaLoader.drainReleases < AreaLoader.tick < StrikeWorld.onLevelTick [ChunkHolder.updateFutures]`
    - 1.0 `game: CrudeIncrementalIntIdentityHashBiMap.indexOf`
    - 1.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.0 `RegionFiles.written < RegionFiles.onSave [ConcurrentHashMap.tabAt]`
- round 1, **server tick 25.6 ms** at 0.37 s: processor 10.0, all threads stood still 0.0
    - 2.9 `game: ./root/incoming/mod/run/client/config/spark/tmp-client/spark-14aed59b1a9e5-libasyncProfiler.so.tmp (deleted)`
    - 1.4 `game: VoxelShape.collideX > .vtable stub`
    - 1.4 `game: SimpleBitStorage.<init>`
    - 1.4 `game: ChunkAccess.getPos`
    - 1.4 `game: ChunkAccess.writeAttachmentsToNBT > Spliterators$IntArraySpliterator.<init>`
    - 1.4 `game: PalettedContainer.swapPalette`
- round 1, **server tick 25.2 ms** at 0.17 s: processor 12.1, all threads stood still 0.0
    - 6.1 `game: PalettedContainer.swapPalette`
    - 1.5 `game: CompoundTag.put > String.hashCode`
    - 1.5 `BlockLighting.release < BlockLighting$Batch.end < .. < WorkScheduler$1.work < Lanes.beforeWorld [DistanceManager.getTickets]`
    - 1.5 `BlockLighting$Batch.lightChunk < BlockLighting$Batch.ready < .. < WorkScheduler$1.work < Lanes.beforeWorld [ChunkMap.getVisibleChunkIfPresent > HashCommon.mix]`
    - 1.5 `game: Registry.safeCastToReference > DataResult$Success.<init>`
- round 2, **frame 63.8 ms** at 4.00 s: processor 18.0, all threads stood still 45.6 (G1TryInitiateConcMark 45.6); before the drawing 51.7, game: after_solid_blocks 1.3, smoke 5.1; card 15.6
    - 1.1 `FlashLaw.gain < FlashSounds.ears < FlashSounds.tick < ClientNuclear.tick`
    - 1.1 `game: Minecraft.handler$zcl000$sodium$preRender > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.1 `MatterGl$Watch.frames < MatterCalls.card < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libc.so.6]`
    - 1.1 `FxLayer.pauses < FxLayer.draw < FxLayer.render`
    - 1.1 `FxLayer.draw < FxLayer.render`
    - 1.1 `MatterGl$Watch.frames < MatterCalls.card < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.1 `NukePass.draw < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.1 `Hides.make < Sweep.draw < WaveFalls.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
- round 2, **frame 52.5 ms** at 2.19 s: processor 3.9, all threads stood still 48.5 (G1CollectForAllocation 48.5); before the drawing 0.2, light: rays 48.6, smoke 1.9; card 43.0
    - 1.0 `GasBricks$Columns.has < GasBricks$Columns.remove < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `MatterLay.lay < MatterDraw.draw < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `NukePass.draw < FxLayer.draw < FxLayer.render [RenderSystem.setShaderTexture]`
    - 1.0 `game: LinearPalette.valueFor`
- round 2, **frame 41.6 ms** at 0.29 s: processor 19.5, all threads stood still 0.0; before the drawing 3.8, ours: before the frame 5.7, layer, gathering 4.7, light: reading land 1.3, light: reading blocks 4.3, composite 4.1, smoke 14.5; card 19.6
    - 3.0 `GameBlocks.held < GameBlocks.chunk < .. < FxLayer.draw < FxLayer.render`
    - 1.5 `ClientBlocks.nearest < ClientBlocks.ground < .. < FxLayer.draw < FxLayer.render`
    - 1.5 `GameBlocks$Columns.at < GameBlocks$Columns.go < .. < FxLayer.draw < FxLayer.render`
    - 1.5 `DustTop.canopy < DustTop.top < .. < FxLayer.draw < FxLayer.render [BlockBehaviour$BlockStateBase.getBlock]`
    - 1.5 `OpenAir.update < NukePass.draw < FxLayer.draw < FxLayer.render [DataLayerStorageMap.getLayer]`
    - 1.5 `DustTop.top < OurLand.top < .. < FxLayer.draw < FxLayer.render [LevelChunk.getBlockState]`
    - 1.5 `FarTops.get < GameBlocks.top < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.get]`
    - 1.5 `FarTops.add < GameBlocks.top < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.insert]`
- round 2, **frame 34.3 ms** at 0.33 s: processor 20.6, all threads stood still 0.0; before the drawing 3.1, ours: before the frame 5.1, layer, gathering 3.9, light: reading land 1.2, composite 3.6, smoke 13.5; card 14.3
    - 3.7 `FarTops.get < GameBlocks.top < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.get]`
    - 1.9 `WaveFalls.near < WaveFalls.prepare < WaveFalls.frame`
    - 1.9 `game: EntityRenderer.renderCuboid > ThreadLocal.getMap`
    - 1.9 `MatterStream.to < MatterEngine.send < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.9 `MatterGl$Watch.mark < MatterGl.mark < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-glsi.so.615.71.09]`
    - 1.9 `TerrainTiles$Layer.peek < TerrainTiles.column < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.get]`
    - 1.9 `Sweep.put < Sweep.ground < .. < WaveFalls$Event.land < WaveFalls.frame [6.getpid]`
    - 1.9 `ClientGas.ground < GameBlocks.top < .. < FxLayer.draw < FxLayer.render`
- round 2, **frame 31.9 ms** at 0.13 s: processor 17.1, all threads stood still 0.0; before the drawing 0.7, game: after_solid_blocks 2.1, layer, gathering 5.0, light: bodies 10.4, smoke 9.0; card 29.6
    - 1.9 `ClientBlocks.nearest < ClientBlocks.ground < .. < FxLayer.draw < FxLayer.render`
    - 1.9 `GameBlocks.held < GameBlocks.chunk < .. < FxLayer.draw < FxLayer.render`
    - 1.9 `DustTop.top < OurLand.top < .. < FxLayer.draw < FxLayer.render [LevelChunkSection.getBlockState]`
    - 1.9 `ClientGas.land < ClientBlocks.ground < .. < FxLayer.draw < FxLayer.render`
    - 1.9 `GameBlocks$Columns.go < GameBlocks.ready < .. < FxLayer.draw < FxLayer.render`
    - 1.9 `FarTops.get < GameBlocks.top < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.get]`
    - 1.9 `BallGround.top < BallGround.read < .. < FxLayer.draw < FxLayer.render [ChunkAccess.getMinBuildHeight]`
    - 1.9 `FlashUploads.ahead [GlBufferArena.findFree > .jlong_disjoint_arraycopy]`
- round 2, **client tick 49.0 ms** at 4.01 s: processor 3.3, all threads stood still 45.6 (G1TryInitiateConcMark 45.6)
    - 1.1 `FlashLaw.gain < FlashSounds.ears < FlashSounds.tick < ClientNuclear.tick`
    - 1.1 `OpenBox.clear < Fragments$Fragment.move < Fragments$Fragment.tick [SimpleBitStorage.get]`
    - 1.1 `FrightVoices.tick < FrightPose.tick`
- round 2, **client tick 9.1 ms** at 0.01 s: processor 8.3, all threads stood still 0.0
    - 1.4 `FrightPose.tick [so.vframeStream::vframeStream]`
    - 1.4 `NukeAfter.measure < NukeAfter.tick < NukeSounds$Schedule.tick < ClientNuclear.tick [.libmCos]`
    - 1.4 `FlashAftermath$Smoke.tick < Effects.run < Effects.tick`
    - 1.4 `NukeAfter.storm < NukeAfter.measure < .. < NukeSounds$Schedule.tick < ClientNuclear.tick`
    - 1.4 `FireStorm.refresh < NukeAfter.storm < .. < NukeSounds$Schedule.tick < ClientNuclear.tick`
    - 1.4 `FlashMarksClient.shown < FlashMarksClient.tick [so.InstanceKlass::find_method_index]`
- round 2, **client tick 3.6 ms** at 4.16 s: processor 3.6, all threads stood still 0.0
    - 1.2 `game: LevelChunk.getBlockState`
    - 1.2 `Fragments$Fragment.tick`
    - 1.2 `GroundTremor.hop < GroundTremble.shake < GroundTremble.tick < ClientNuclear.tick [6.pthread_cond_broadcast]`
- round 2, **client tick 3.5 ms** at 0.26 s: processor 2.4, all threads stood still 0.0
    - 2.4 `game: LivingEntity.refreshDirtyAttributes > ObjectOpenHashSet$SetIterator.<init>`
- round 2, **client tick 3.4 ms** at 1.50 s: processor 3.4, all threads stood still 0.0
    - 1.7 `FireStorm.nearestFirst < FireStorm.survey < .. < NukePall.tick < ClientNuclear.tick`
    - 0.9 `game: Int2FloatOpenHashMap.getOrDefault`
    - 0.9 `game: LevelChunkSection.getNoiseBiome`
- round 2, **server tick 55.0 ms** at 4.00 s: processor 9.5, all threads stood still 45.6 (G1TryInitiateConcMark 45.6)
    - 0.9 `game: BlockBehaviour$BlockStateBase.getBlock`
    - 0.9 `game: so.BarrierSetNMethod::supports_entry_barrier`
    - 0.9 `game: 0x000072eb6c6a06d8.apply`
    - 0.9 `game: ChunkSerializer.write > DataResult$Success.setLifecycle`
    - 0.9 `game: so.nmethod::oops_do`
    - 0.9 `game: GenerationChunkHolder.getGenerationRefCount > AtomicInteger.get`
    - 0.9 `ScarQueue.drop < NuclearWorld.onChunkUnload < NuclearStrikes.onChunkUnload [./usr/lib/x86_64-linux-gnu/libm.so.6]`
    - 0.9 `game: so.AllocTracer::trapHandler`
- round 2, **server tick 30.9 ms** at 0.31 s: processor 11.8, all threads stood still 0.0
    - 1.7 `MobPanic.stand < MobPanic.awayPlace < .. < MobPanic$Flee.path < MobPanic$Flee.tick [WalkNodeEvaluator.checkNeighbourBlocks]`
    - 1.7 `game: SimpleBitStorage.<init>`
    - 1.7 `AreaLoader.drainReleases < AreaLoader.tick < StrikeWorld.onLevelTick [ChunkMap.getUpdatingChunkIfPresent > Long2ObjectLinkedOpenHashMap.get]`
    - 1.7 `game: ChunkSerializer.write > .itable stub`
    - 1.7 `game: ChunkMap.processUnloads`
    - 1.7 `game: NbtOps$ListCollector.acceptAll > SingletonImmutableList.iterator`
    - 1.7 `game: PalettedContainer.swapPalette`
- round 2, **server tick 25.3 ms** at 0.26 s: processor 9.9, all threads stood still 0.0
    - 3.3 `game: PalettedContainer.swapPalette`
    - 1.7 `game: SimpleBitStorage.<init>`
    - 1.7 `game: tmp.WallClock::signalHandler`
    - 1.7 `game: Brain.startEachNonRunningBehavior > HashMap$HashIterator.nextNode`
    - 1.7 `game: SimpleBitStorage.unpack`
- round 2, **server tick 22.8 ms** at 2.55 s: processor 22.8, all threads stood still 0.0
    - 7.9 `game: PalettedContainer.swapPalette`
    - 4.0 `game: PalettedContainer.pack`
    - 2.0 `game: SectionStorage.get > Long2ObjectOpenHashMap.get`
    - 2.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.0 `game: SectionStorage.remove > Long2ObjectOpenHashMap.removeEntry`
    - 1.0 `game: ChunkSerializer.write > 0x000072eb6d4b8948.apply`
    - 1.0 `AreaLoader.drainReleases < AreaLoader.tick < StrikeWorld.onLevelTick [ChunkMap.promoteChunkMap > ./usr/lib/x86_64-linux-gnu/libc.so.6]`
    - 1.0 `game: ChunkHolder.broadcastChanges`
- round 2, **server tick 22.7 ms** at 4.15 s: processor 22.6, all threads stood still 0.0
    - 5.9 `game: PalettedContainer.swapPalette`
    - 4.9 `game: PalettedContainer.pack`
    - 1.0 `game: LevelChunk.getBlockState`
    - 1.0 `game: LevelChunk.getListenerRegistry`
    - 1.0 `game: Level.getProfiler`
    - 1.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.0 `game: ChunkMap.scheduleUnload > 0x000072eb6ced02e0.accept`
    - 1.0 `game: NbtOps$ListCollector.acceptAll > Iterators$9.hasNext`

</details>

<details><summary>far: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| game: after_sky | 0.01 | 0.11 | 3.0 | 0.0 | 2.1 | 220.0 | 160.0 | 0.0 | 12.8 |
| game: after_solid_blocks | 0.04 | 0.03 | 10.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 2.4 |
| game: after_entities | 0.03 | 0.29 | 15.6 | 0.0 | 15.6 | 162092.5 | 162092.5 | 0.0 | 32.6 |
| layer, gathering | 0.00 | 0.13 | 0.3 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 6.8 |
| nuclear, gathering | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.4 |
| models | 0.00 | 0.09 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 5.0 |
| models, depth | 0.04 | 0.05 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 0.7 |
| water | 0.05 | 0.06 | 1.0 | 0.0 | 6.1 | 3154.3 | 48.0 | 0.0 | 0.8 |
| ball | 0.05 | 0.03 | 1.0 | 0.0 | 1.0 | 4608.5 | 2328.2 | 0.0 | 0.8 |
| composite | 0.11 | 0.06 | 1.0 | 0.0 | 1.1 | 608.4 | 49.2 | 0.1 | 0.8 |
| heat | 0.08 | 0.03 | 1.0 | 0.0 | 1.0 | 2309.8 | 1178.9 | 0.0 | 0.8 |
| smoke | 2.24 | 0.63 | 1.0 | 22.0 | 0.9 | 5383.9 | 69512.4 | 1.1 | 81.2 |
| probes | 0.03 | 0.05 | 1.6 | 0.0 | 2.6 | 4763.9 | 105.3 | 0.0 | 1.3 |
| quads | 0.03 | 0.09 | 2.4 | 0.0 | 4.2 | 42202.5 | 21294.4 | 0.0 | 1.8 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| rest | 0.00 | 0.00 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |
| light: rays | 0.08 | 0.02 | 0.9 | 0.0 | 0.9 | 42.1 | 42.1 | 0.0 | 0.7 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `Blast$Solver.decide` (ruins) | 34.4 |
| render frame `GlKeep.<init>` (smoke) | 33.5 |
| background - `ChunkShot$Sec.layers` (ruins) | 22.7 |
| background - `RuinWindow.props` (ruins) | 22.7 |
| render frame `CloudModel.logLine` (nuke-server) | 19.7 |
| background - `Blast$Solver.run` (ruins) | 16.8 |
| render frame `MatterGl.run` (smoke) | 14.7 |
| render frame `SceneDepth.update` (scene) | 14.4 |
| render frame `OwnShader.apply` (scene) | 11.3 |
| render frame `NukePass.quad` (fx-passes) | 10.8 |
| render frame `Touch.reaches` (smoke) | 10.3 |
| render frame `NearWater.column` (fx-passes) | 9.9 |
| render frame `OpenAir.update` (scene) | 9.8 |
| background - `Blast$Solver.<init>` (ruins) | 9.5 |
| background - `Collapse.land` (ruins) | 9.2 |
| render frame `Waves$Wave.open` (smoke) | 9.2 |
| background - `Collapse.distances` (ruins) | 8.4 |
| render frame `NukePass.draw` (fx-passes) | 8.2 |

| garbage | MB/s |
|---|---|
| render `MushroomModel.shape` (nuke-server): ua.zentix.incoming.nuclear.model.MushroomModel$Shape | 3.44 |
| background `RuinWindow.spread` (ruins): [S | 3.12 |
| render `Country.spread` (smoke): [D | 2.96 |
| render `Country.of` (smoke): [D | 2.75 |
| render `FrameChain.read` (the bench itself): [J | 2.55 |
| background `RuinWindow.<init>` (ruins): [I | 1.87 |
| render `GasBricks.send` (smoke): ua.zentix.matter.blocks.GasBricks$Sent | 1.84 |
| background `Collapse.land` (ruins): [D | 1.59 |
| render `ClientGas.unread` (smoke): [I | 1.56 |
| background `Collapse.slender` (ruins): [I | 1.42 |
| render `ClientBlocks.ground` (smoke): [I | 1.33 |
| background `Blast$Solver.<init>` (ruins): [I | 1.27 |

</details>

<details><summary>far: the longest frames and ticks, and what stood in each</summary>

- round 1, **frame 37.6 ms** at 0.68 s: processor 5.6, all threads stood still 32.0 (G1TryInitiateConcMark 32.0); before the drawing 0.2, composite 32.2, smoke 2.5; card 2.4
    - 0.9 `game: so.PtrQueueSet::try_enqueue`
    - 0.9 `game: so.Method::is_method_handle_intrinsic`
    - 0.9 `NearWater.key < NearWater.read < .. < FxLayer.draw < FxLayer.render [ChunkPos.asLong]`
    - 0.9 `game: so.Relocation::pd_address_in_code`
    - 0.9 `TerrainTiles.column < TerrainTiles.dustGround < .. < FxLayer.draw < FxLayer.render`
    - 0.9 `game: Minecraft.runTick > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
- round 1, **frame 13.3 ms** at 0.81 s: processor 5.1, all threads stood still 8.2 (G1PauseRemark 8.2); before the drawing 0.2, smoke 11.4; card 10.5
    - 1.0 `GameBlocks.held < GameBlocks.chunk < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `SectionBlocks.ground < GasBricks$Read.section < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `NukeRenderer.drawSkyGlow < NukeRenderer.renderView < NukeRenderer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `MatterEngine.buffers < MatterEngine.take < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-glsi.so.615.71.09]`
    - 1.0 `game: so.BarrierSetNMethod::nmethod_stub_entry_barrier`
- round 1, **frame 13.2 ms** at 0.13 s: processor 13.1, all threads stood still 0.1 (Cleanup 0.1); before the drawing 1.3, smoke 9.5; card 9.5
    - 1.0 `MatterGl.buffer < MatterSight.<init> < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `DustTop.top < OurLand.top < .. < FxLayer.draw < FxLayer.render [ChunkAccess.getHeight > EnumMap.get]`
    - 1.0 `OpenAir.update < NukePass.draw < FxLayer.draw < FxLayer.render [DataLayerStorageMap.getLayer]`
    - 1.0 `MatterGl.buffer < MatterSight.<init> < .. < FxLayer.draw < FxLayer.render [.[vdso]]`
    - 1.0 `MatterGl.buffer < MatterSight.<init> < .. < FxLayer.draw < FxLayer.render [6.pthread_equal]`
    - 1.0 `MatterEngine.byBrick < MatterPicture.carry < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `GameBlocks$Columns.<init> < GameBlocks.under < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `game: BiomeManager.getFiddledDistance`
- round 1, **frame 12.6 ms** at 0.07 s: processor 12.5, all threads stood still 0.0; before the drawing 1.5, smoke 8.2; card 8.9
    - 3.1 `FarTops.get < GameBlocks.top < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.get]`
    - 1.0 `GameBlocks.top < GameBlocks.lone < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `NearWater.column < NearWater.read < .. < FxLayer.draw < FxLayer.render [LinearPalette.valueFor]`
    - 1.0 `game: ModelPart.translateAndRotate`
    - 1.0 `FarTops.get < GameBlocks.top < .. < FxLayer.draw < FxLayer.render [HashCommon.mix]`
    - 1.0 `OwnShader.apply < NukePass.quad < .. < FxLayer.draw < FxLayer.render [ShaderInstance.apply]`
    - 1.0 `FlashAftermath$Emp.scan < FlashAftermath$Emp.tick < Effects.run < Effects.tick`
    - 1.0 `DustTop.top < OurLand.top < .. < FxLayer.draw < FxLayer.render [LevelChunk.getBlockState]`
- round 1, **frame 12.0 ms** at 0.09 s: processor 11.9, all threads stood still 0.0; before the drawing 0.2, smoke 8.1; card 8.9
    - 2.2 `GameBlocks.held < GameBlocks.chunk < .. < FxLayer.draw < FxLayer.render`
    - 2.2 `FarTops.get < GameBlocks.top < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.get]`
    - 1.1 `FarTops.add < GameBlocks.top < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.rehash]`
    - 1.1 `TerrainTiles$Layer.peek < TerrainTiles.column < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.get]`
    - 1.1 `ClientBlocks.nearest < ClientBlocks.ground < .. < FxLayer.draw < FxLayer.render [Options.getEffectiveRenderDistance]`
    - 1.1 `MatterStream.image < OpenAir.send < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.1 `game: LevelRenderer.renderLevel > 6.ioctl`
    - 1.1 `Solids.fingerprint < Solids.print < .. < FxLayer.draw < FxLayer.render`
- round 1, **client tick 2.7 ms** at 1.52 s: processor 2.7, all threads stood still 0.0
    - 0.9 `FireStorm.nearestFirst < FireStorm.survey < .. < NukePall.tick < ClientNuclear.tick`
    - 0.9 `FireStorm.nearestFirst < FireStorm.survey < .. < NukePall.tick < ClientNuclear.tick [DualPivotQuicksort.mixedInsertionSort]`
    - 0.9 `game: LinearCongruentialGenerator.next`
- round 1, **client tick 2.5 ms** at 0.02 s: processor 2.5, all threads stood still 0.0
    - 1.3 `TerrainEcho.normal < TerrainEcho.ray < .. < NukeSounds$Schedule.tick < ClientNuclear.tick`
    - 1.3 `FlashAftermath$Emp.scan < FlashAftermath$Emp.tick < Effects.run < Effects.tick`
- round 1, **client tick 2.4 ms** at 0.72 s: processor 2.4, all threads stood still 0.0
    - 1.2 `game: so.CodeHeap::find_blob`
    - 1.2 `game: so.nmethod::oops_do`
- round 1, **client tick 1.7 ms** at 0.83 s: processor 1.7, all threads stood still 0.0
    - 1.7 `game: BiomeManager.getFiddledDistance`
- round 1, **client tick 1.3 ms** at 0.52 s: processor 1.3, all threads stood still 0.0
    - 1.3 `game: BiomeManager.getFiddledDistance`
- round 1, **server tick 38.6 ms** at 0.68 s: processor 6.6, all threads stood still 32.0 (G1TryInitiateConcMark 32.0)
    - 1.1 `game: ChunkMap.getVisibleChunkIfPresent`
    - 1.1 `Grains.leaves [Holder$Reference.is > ImmutableCollections$SetN.contains]`
    - 1.1 `game: ChunkMap.processUnloads`
    - 1.1 `game: ChunkAccess.getPos`
    - 1.1 `game: MemoryCondition$Absent.createAccessor > .nmethod_entry_barrier`
    - 1.1 `game: FallingBlock.wrapMethod$zzm000$zentix_effects$zentix$leaves`
- round 1, **server tick 25.5 ms** at 2.28 s: processor 25.5, all threads stood still 0.0
    - 7.1 `game: PalettedContainer.swapPalette`
    - 2.0 `AreaLoader.drainReleases < AreaLoader.tick < StrikeWorld.onLevelTick [DistanceManager$ChunkTicketTracker.getLevel]`
    - 2.0 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
    - 2.0 `game: PalettedContainer.pack`
    - 1.0 `AreaLoader.drainReleases < AreaLoader.tick < StrikeWorld.onLevelTick [GenerationChunkHolder.failAndClearPendingFuture > VarHandleReferences$FieldInstanceReadWrite.compareAndSet]`
    - 1.0 `game: ChunkPos$1.tryAdvance > .itable stub`
    - 1.0 `AreaLoader.drainReleases < AreaLoader.tick < StrikeWorld.onLevelTick [ChunkMap$DistanceManager.isChunkToRemove > LongOpenHashSet.contains]`
    - 1.0 `game: ZeroBitStorage.unpack > Arrays.fill`
- round 1, **server tick 23.2 ms** at 2.23 s: processor 23.1, all threads stood still 0.0
    - 7.0 `game: PalettedContainer.swapPalette`
    - 2.0 `BlockLighting$Batch.advance < BlockLighting$Batch.step < .. < WorkScheduler$1.work < Lanes.beforeWorld [PalettedContainer.pack]`
    - 2.0 `game: PalettedContainer.pack`
    - 1.0 `game: ChunkSerializer.write > DataResult$Success.<init>`
    - 1.0 `game: ChunkSerializer.write > DataResult$Instance.ap2`
    - 1.0 `game: ChunkMap.getUpdatingChunkIfPresent`
    - 1.0 `game: AttributeMap.getInstance`
    - 1.0 `game: ThreadingDetector.checkAndLock`
- round 1, **server tick 22.5 ms** at 2.48 s: processor 22.5, all threads stood still 0.0
    - 9.2 `game: PalettedContainer.swapPalette`
    - 3.1 `game: PalettedContainer.pack`
    - 1.0 `game: 0x00007579646a0910.apply`
    - 1.0 `RegionFiles.folder < RegionFiles.written < RegionFiles.onSave [UnixPath.normalizeAndCheck]`
    - 1.0 `game: MappedRegistry.getKey`
    - 1.0 `game: ChunkSerializer.write > RecordCodecBuilder$2.encode`
    - 1.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.0 `AreaLoader.drainReleases < AreaLoader.tick < StrikeWorld.onLevelTick [ChunkMap.getUpdatingChunkIfPresent > Long2ObjectLinkedOpenHashMap.get]`
- round 1, **server tick 21.6 ms** at 2.43 s: processor 21.6, all threads stood still 0.0
    - 11.3 `game: PalettedContainer.swapPalette`
    - 2.1 `game: ChunkSerializer.write > .itable stub`
    - 1.0 `game: ThreadingDetector.checkAndLock`
    - 1.0 `game: ExtraCodecs$4.toString > String.length`
    - 1.0 `game: SimpleBitStorage.<init>`
    - 1.0 `game: SectionStorage.get > Long2ObjectOpenHashMap.get`
    - 1.0 `game: ChunkSerializer.write > DataResult$Instance.ap2`
    - 1.0 `game: PalettedContainer.pack`
- round 2, **frame 53.0 ms** at 2.35 s: processor 3.0, all threads stood still 49.5 (G1CollectForAllocation 49.5); before the drawing 0.2, game: after_sky 50.2; card 1.9
    - 1.0 `MatterPicture.image < MatterPicture.draw < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `game: LevelRenderer.renderLevel > 0x000072eb6cfa9dd0.accept`
    - 1.0 `NearWater.column < NearWater.read < .. < FxLayer.draw < FxLayer.render [Holder$Reference.is]`
- round 2, **frame 12.5 ms** at 0.08 s: processor 12.5, all threads stood still 0.0; before the drawing 1.5, smoke 8.1; card 9.0
    - 2.1 `FarTops.get < GameBlocks.top < .. < FxLayer.draw < FxLayer.render`
    - 2.1 `ClientBlocks.nearest < ClientBlocks.ground < .. < FxLayer.draw < FxLayer.render [ClientChunkCache$Storage.getIndex > Math.floorMod]`
    - 1.0 `FarTops.add < GameBlocks.top < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.rehash]`
    - 1.0 `DustTop.top < OurLand.top < .. < FxLayer.draw < FxLayer.render [LevelChunkSection.getBlockState]`
    - 1.0 `game: LegacyRandomSource.next > AtomicLong.compareAndSet`
    - 1.0 `TerrainTiles$Layer.peek < TerrainTiles.column < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.get]`
    - 1.0 `DustTop.top < OpenAir.surface < .. < FxLayer.draw < FxLayer.render [ZeroBitStorage.get > Validate.inclusiveBetween]`
    - 1.0 `TerrainTiles$Layer.peek < TerrainTiles.column < .. < FxLayer.draw < FxLayer.render [HashCommon.mix]`
- round 2, **frame 12.1 ms** at 0.12 s: processor 12.1, all threads stood still 0.0; before the drawing 0.2, smoke 9.5; card 8.3
    - 3.0 `MatterGl.buffer < MatterSight.<init> < .. < FxLayer.draw < FxLayer.render [.[vdso]]`
    - 1.0 `MatterGl.buffer < MatterSight.<init> < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `Country.of < Waves.lay < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `Touch.reaches < Touch.take < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `MatterEngine.under < MatterEngine.open < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `game: LevelRenderer.renderSky > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `MatterPicture.shine < MatterDraw.draw < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `BallGround.read < BallGround.update < .. < FxLayer.draw < FxLayer.render`
- round 2, **frame 12.0 ms** at 0.09 s: processor 11.9, all threads stood still 0.0; before the drawing 0.2, smoke 8.1; card 8.8
    - 2.2 `FarTops.get < GameBlocks.top < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.get]`
    - 1.1 `ClientBlocks.nearest < ClientBlocks.ground < .. < FxLayer.draw < FxLayer.render`
    - 1.1 `GasBricks$Columns.column < GasBricks.send < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.find]`
    - 1.1 `TerrainTiles.pack < TerrainTiles$Layer.peek < .. < FxLayer.draw < FxLayer.render`
    - 1.1 `DustTop.top < OurLand.top < .. < FxLayer.draw < FxLayer.render [LevelChunk.getBlockState]`
    - 1.1 `FarTops.add < GameBlocks.top < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.insert]`
    - 1.1 `TerrainTiles$Layer.peek < TerrainTiles.column < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.get]`
    - 1.1 `MatterStream.image < OpenAir.send < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
- round 2, **frame 11.8 ms** at 0.10 s: processor 11.8, all threads stood still 0.0; before the drawing 0.2, smoke 9.0; card 13.6
    - 3.0 `FarTops.get < GameBlocks.top < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.get]`
    - 1.0 `GasBricks$Columns.column < GasBricks.first < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.find]`
    - 1.0 `MatterGl.run < MatterEngine.transport < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `MatterStream.to < MatterEngine.settle < .. < FxLayer.draw < FxLayer.render [GL31C.glCopyBufferSubData]`
    - 1.0 `DustTop.canopy < DustTop.top < .. < FxLayer.draw < FxLayer.render [Holder$Reference.is]`
    - 1.0 `game: Minecraft.runTick > 6.recvmsg`
    - 1.0 `ClientBlocks.nearest < ClientBlocks.ground < .. < FxLayer.draw < FxLayer.render [ClientChunkCache$Storage.getIndex > Math.floorMod]`
    - 1.0 `Waves.gentle < Waves.aloft < .. < FxLayer.draw < FxLayer.render`
- round 2, **client tick 3.6 ms** at 2.67 s: processor 3.3, all threads stood still 0.0
    - 1.1 `FlashSounds.roar < FlashSounds.tick < ClientNuclear.tick [so.CodeCache::make_marked_nmethods_deoptimized]`
    - 1.1 `FlashSounds.roar < FlashSounds.tick < ClientNuclear.tick [so.CodeHeap::next_used]`
    - 1.1 `FlashSounds.roar < FlashSounds.tick < ClientNuclear.tick [so.nmethod::is_unloading]`
- round 2, **client tick 2.6 ms** at 1.52 s: processor 2.6, all threads stood still 0.0
    - 1.3 `FireStorm.nearestFirst < FireStorm.survey < .. < NukePall.tick < ClientNuclear.tick`
    - 1.3 `FlashLaw.holds < FlashSounds.held < FlashSounds.tick < ClientNuclear.tick`
- round 2, **client tick 2.4 ms** at 0.03 s: processor 2.4, all threads stood still 0.0
    - 1.2 `FireField.<init> < NukeAfter.field < .. < NukeSounds$Schedule.tick < ClientNuclear.tick`
    - 1.2 `FlashAftermath$Emp.scan < FlashAftermath$Emp.tick < Effects.run < Effects.tick [PalettedContainer.maybeHas]`
- round 2, **client tick 1.3 ms** at 0.08 s: processor 1.3, all threads stood still 0.0
    - 1.3 `game: LegacyRandomSource.next > AtomicLong.compareAndSet`
- round 2, **client tick 1.1 ms** at 0.28 s: processor 1.1, all threads stood still 0.0
    - 1.1 `NukeSounds.sirens < NukeSounds.tick < ClientNuclear.tick [LinkedHashMap$LinkedValueIterator.<init>]`
- round 2, **server tick 71.2 ms** at 2.33 s: processor 21.3, all threads stood still 50.0 (G1CollectForAllocation 50.0)
    - 13.2 `game: PalettedContainer.swapPalette`
    - 2.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.0 `game: LevelHeightAccessor.getMinSection`
    - 1.0 `game: HashMapPalette.getSize`
    - 1.0 `game: SectionStorage.get > Long2ObjectOpenHashMap.get`
    - 1.0 `game: NbtOps$NbtRecordBuilder.build`
    - 1.0 `game: ChunkSerializer.write > Codec$2.encode`
    - 1.0 `game: SimpleBitStorage.unpack`
- round 2, **server tick 25.4 ms** at 2.28 s: processor 25.4, all threads stood still 0.0
    - 5.1 `game: PalettedContainer.swapPalette`
    - 3.0 `game: PalettedContainer.pack`
    - 2.0 `game: ProcessorMailbox.registerForExecution > 6.pthread_cond_signal`
    - 2.0 `game: SectionStorage.remove > Long2ObjectOpenHashMap.remove`
    - 1.0 `game: CrudeIncrementalIntIdentityHashBiMap.create`
    - 1.0 `game: BlockBehaviour$BlockStateBase.getBlock`
    - 1.0 `game: NbtOps$ListCollector.acceptAll > .itable stub`
    - 1.0 `AreaLoader.drainReleases < AreaLoader.tick < StrikeWorld.onLevelTick [DistanceManager$ChunkTicketTracker.getLevelFromSource]`
- round 2, **server tick 22.8 ms** at 2.53 s: processor 22.8, all threads stood still 0.0
    - 12.4 `game: PalettedContainer.swapPalette`
    - 2.1 `game: PalettedContainer.pack`
    - 1.0 `game: ChunkSerializer.write > ArrayList$Itr.next`
    - 1.0 `game: Level.getProfiler`
    - 1.0 `game: ChunkSerializer.write > 0x000072eb6c4636e0.apply`
    - 1.0 `game: ChunkSerializer.write > DataResult.getOrThrow`
    - 1.0 `AreaLoader.drainReleases < AreaLoader.tick < StrikeWorld.onLevelTick [ChunkMap$DistanceManager.isChunkToRemove > LongOpenHashSet.contains]`
    - 1.0 `game: ChunkSerializer.write`
- round 2, **server tick 22.7 ms** at 2.23 s: processor 22.7, all threads stood still 0.0
    - 6.2 `game: PalettedContainer.swapPalette`
    - 4.1 `game: PalettedContainer.pack`
    - 2.1 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 2.1 `BlockLighting$Batch.advance < BlockLighting$Batch.step < .. < WorkScheduler$1.work < Lanes.beforeWorld [ZeroBitStorage.unpack > Arrays.fill]`
    - 1.0 `game: LevelChunk.getBlockState`
    - 1.0 `game: ChunkMap.processUnloads > VarHandleReferences$FieldInstanceReadWrite.compareAndSet`
    - 1.0 `BlockLighting$Batch.advance < BlockLighting$Batch.step < .. < WorkScheduler$1.work < Lanes.beforeWorld [0x000072eb6c6a1228.apply]`
    - 1.0 `game: ChunkTracker.getComputedLevel`
- round 2, **server tick 21.4 ms** at 2.43 s: processor 21.4, all threads stood still 0.0
    - 9.2 `game: PalettedContainer.swapPalette`
    - 2.0 `game: ThreadingDetector.checkAndLock`
    - 2.0 `game: PalettedContainer.pack`
    - 1.0 `game: ChunkMap.processUnloads > CompletableFuture$UniRun.tryFire`
    - 1.0 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
    - 1.0 `game: ChunkPos$1.tryAdvance > .itable stub`
    - 1.0 `game: SimpleBitStorage.<init>`
    - 1.0 `game: ChunkAccess.getBlockEntitiesPos > HashMap$KeySet.iterator`

</details>

<details><summary>city: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| ours: before the frame | 0.00 | 0.02 | 0.0 | 0.0 | 0.1 | 551.1 | 15098.6 | 0.0 | 3.8 |
| game: after_sky | 0.01 | 0.11 | 3.0 | 0.0 | 2.1 | 246.2 | 160.0 | 0.0 | 13.5 |
| game: after_solid_blocks | 0.04 | 0.05 | 9.5 | 0.0 | 0.0 | 5698.6 | 3528.0 | 0.0 | 5.4 |
| ours: at after_cutout_blocks | 0.03 | 0.03 | 0.6 | 2.0 | 0.8 | 1886.2 | 1886.5 | 0.0 | 1.7 |
| game: after_entities | 0.02 | 0.30 | 14.6 | 0.0 | 14.6 | 160954.4 | 160954.4 | 0.0 | 32.1 |
| game: after_particles | 0.00 | 0.04 | 0.3 | 0.0 | 0.3 | 36859.7 | 36859.7 | 0.0 | 10.2 |
| layer, gathering | 0.00 | 0.14 | 0.6 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 6.3 |
| nuclear, gathering | 0.00 | 0.02 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| models | 0.00 | 0.09 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 4.2 |
| models, depth | 0.04 | 0.05 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 0.7 |
| water | 0.05 | 0.06 | 1.0 | 0.0 | 6.1 | 3170.0 | 48.0 | 0.0 | 0.8 |
| ball | 0.05 | 0.04 | 1.0 | 0.0 | 1.0 | 21868.6 | 10958.3 | 0.0 | 0.8 |
| composite | 0.15 | 0.08 | 1.1 | 0.0 | 1.1 | 854.5 | 51.1 | 0.2 | 0.8 |
| heat | 0.10 | 0.04 | 1.0 | 0.0 | 1.0 | 10869.9 | 5459.0 | 0.0 | 0.8 |
| smoke | 3.31 | 1.00 | 1.0 | 35.2 | 1.1 | 10197.7 | 99924.6 | 1.2 | 111.1 |
| probes | 0.09 | 0.05 | 1.6 | 0.0 | 2.5 | 5419.3 | 112.1 | 0.0 | 1.3 |
| quads | 0.06 | 0.11 | 3.0 | 0.0 | 5.2 | 51375.2 | 26421.1 | 0.0 | 2.2 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| rest | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |
| light: rays | 0.11 | 0.04 | 1.3 | 0.0 | 1.3 | 61.8 | 61.8 | 0.0 | 1.1 |
| light: filter | 0.03 | 0.01 | 0.6 | 0.0 | 0.6 | 30.9 | 30.9 | 0.0 | 0.5 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `RuinWindow.props` (ruins) | 36.9 |
| background - `Blast$Solver.run` (ruins) | 33.2 |
| background - `ChunkShot$Sec.layers` (ruins) | 23.1 |
| render frame `GlKeep.<init>` (smoke) | 22.8 |
| background - `Blast$Solver.<init>` (ruins) | 17.4 |
| render frame `GasBricks.leave` (smoke) | 16.8 |
| background - `Collapse.land` (ruins) | 16.6 |
| render frame `MatterGl.run` (smoke) | 15.3 |
| background - `GasBricks$Cells.brick` (smoke) | 14.9 |
| render frame `GasBricks.dependents` (smoke) | 13.4 |
| background - `BrickCells.join` (smoke) | 13.4 |
| render frame `GasBricks$Columns.has` (smoke) | 12.9 |
| render frame `CloudModel.logLine` (nuke-server) | 12.5 |
| render frame `SceneDepth.update` (scene) | 10.5 |
| render frame `Touch.reaches` (smoke) | 10.2 |
| render frame `NukePass.quad` (fx-passes) | 9.9 |
| background - `RuinWindow.top` (ruins) | 9.9 |
| background - `Blast$Solver.idx` (ruins) | 9.9 |

| garbage | MB/s |
|---|---|
| render `GasBricks.leave` (smoke): [J | 4.05 |
| background `Collapse.land` (ruins): [D | 2.95 |
| background `RuinWindow.<init>` (ruins): [I | 2.83 |
| render `GasBricks.send` (smoke): ua.zentix.matter.blocks.GasBricks$Sent | 2.69 |
| background `RuinWindow.spread` (ruins): [S | 2.18 |
| background `RuinWrite.checkLight` (ruins): [J | 1.99 |
| background `Blast$Solver.<init>` (ruins): [I | 1.95 |
| server `Districts.chunks` (strike): [D | 1.79 |
| render `MushroomModel.shape` (nuke-server): ua.zentix.incoming.nuclear.model.MushroomModel$Shape | 1.79 |
| background `Collapse.<init>` (ruins): [J | 1.64 |
| render `ClientBlocks.ground` (smoke): [I | 1.61 |
| render `FrameChain.read` (the bench itself): [J | 1.56 |

</details>

<details><summary>city: the longest frames and ticks, and what stood in each</summary>

- round 1, **frame 54.8 ms** at 5.05 s: processor 5.3, all threads stood still 49.5 (G1CollectForAllocation 49.5); before the drawing 1.9, smoke 51.4; card 45.8
    - 0.9 `GameBlocks.frame < Matter.advance < .. < FxLayer.draw < FxLayer.render [ImmutableCollections$ListN.get]`
    - 0.9 `MatterPicture.shadow < MatterPicture.shine < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 0.9 `game: .SafepointBlob`
    - 0.9 `game: GLRenderDevice$ImmediateCommandList.unbindVertexArray > ./usr/lib/x86_64-linux-gnu/libnvidia-glsi.so.615.71.09`
    - 0.9 `game: Minecraft.handler$zcl000$sodium$preRender > .[vdso]`
    - 0.9 `game: Minecraft.runTick > 6.__poll`
- round 1, **frame 46.7 ms** at 19.74 s: processor 9.7, all threads stood still 37.1 (G1CollectForAllocation 37.1); before the drawing 41.3, smoke 2.7; card 11.8
    - 1.0 `BlastModel.positivePhaseSeconds < HobBlast.positivePhaseSeconds < .. < FxLayer.draw < FxLayer.render [.libmPow]`
    - 1.0 `MatterGl$Program.use < MatterEngine.air < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `MatterGl.run < MatterEngine.ends < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `GasBricks.leave < GasBricks.read < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.containsKey]`
    - 1.0 `game: SectionRenderDataUnsafe.getVertexCount > Unsafe.getInt`
    - 1.0 `NukePall.tick < ClientNuclear.tick [.itable stub]`
    - 1.0 `game: PalettedContainer.get`
    - 1.0 `CameraShake.heavy < CameraShake.tremor < .. < NukeSounds$Schedule.tick < ClientNuclear.tick`
- round 1, **frame 40.1 ms** at 0.05 s: processor 11.3, all threads stood still 28.7 (G1CollectForAllocation 28.7); before the drawing 0.2, smoke 36.0; card 39.3
    - 3.8 `Waves$Wave.<init> < Waves.add < .. < FxLayer.draw < FxLayer.render`
    - 1.9 `Waves.read < Waves.room < .. < FxLayer.draw < FxLayer.render [FdLibm$Hypot.compute]`
    - 1.9 `FxQuads.elements < FxQuads.drawRange < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.9 `MatterGl.texture < MatterGl.empty < .. < FxLayer.draw < FxLayer.render [HashMap.putVal]`
    - 1.9 `MatterEngine.constants < MatterEngine.deepen < .. < FxLayer.draw < FxLayer.render [09._glUniform3fv]`
- round 1, **frame 24.8 ms** at 0.09 s: processor 24.8, all threads stood still 0.0; before the drawing 3.0, game: after_solid_blocks 1.9, light: reading land 1.4, smoke 14.3; card 20.2
    - 2.4 `ClientGas.solid < GameBlocks.open < .. < FxLayer.draw < FxLayer.render`
    - 2.4 `GameBlocks.held < GameBlocks.chunk < .. < FxLayer.draw < FxLayer.render`
    - 2.4 `MatterEngine.clear < MatterEngine.open < .. < FxLayer.draw < FxLayer.render [DirectByteBuffer.getInt]`
    - 1.2 `EyeShields.time < EyeShields.answer < EyeShields.tick < ClientNuclear.tick [so.ConstantPool::klass_ref_at]`
    - 1.2 `DustTop.top < OurLand.top < .. < FxLayer.draw < FxLayer.render [PalettedContainer$Strategy.getIndex]`
    - 1.2 `HalfPass.flush < HalfPass.draw < FxLayer.draw < FxLayer.render [6.calloc]`
    - 1.2 `NearWater.column < NearWater.read < .. < FxLayer.draw < FxLayer.render [ScopedMemoryAccess.putByteInternal]`
    - 1.2 `GameBlocks.chunk < GameBlocks.lone < .. < FxLayer.draw < FxLayer.render`
- round 1, **frame 18.2 ms** at 0.12 s: processor 18.0, all threads stood still 0.0; before the drawing 2.6, light: reading land 1.1, smoke 9.3; card 14.8
    - 2.0 `TerrainTiles$Layer.peek < TerrainTiles.column < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.get]`
    - 1.0 `GameBlocks.held < GameBlocks.chunk < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `FxPool.tick`
    - 1.0 `GameBlocks$Columns.go < GameBlocks.ready < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `Solids.fingerprint < Solids.print < .. < FxLayer.draw < FxLayer.render [HashCommon.murmurHash3]`
    - 1.0 `FarTops.add < GameBlocks.top < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.insert]`
    - 1.0 `game: ShaderInstance.apply > ./usr/lib/x86_64-linux-gnu/libGLdispatch.so.0.0.0`
    - 1.0 `GasBricks.flush < GasBricks.read < .. < FxLayer.draw < FxLayer.render [ArrayList.clear]`
- round 1, **client tick 3.5 ms** at 1.51 s: processor 3.5, all threads stood still 0.0
    - 1.2 `FireStorm.nearestFirst < FireStorm.survey < .. < NukePall.tick < ClientNuclear.tick`
    - 1.2 `game: BiomeManager.getFiddledDistance`
    - 1.2 `FireStorm.nearestFirst < FireStorm.survey < .. < NukePall.tick < ClientNuclear.tick [DualPivotQuicksort.sort]`
- round 1, **client tick 3.3 ms** at 19.78 s: processor 3.1, all threads stood still 0.0
    - 0.8 `NukePall.tick < ClientNuclear.tick [.itable stub]`
    - 0.8 `game: PalettedContainer.get`
    - 0.8 `CameraShake.heavy < CameraShake.tremor < .. < NukeSounds$Schedule.tick < ClientNuclear.tick`
    - 0.8 `OpenBox.clear < Fragments$Fragment.move < Fragments$Fragment.tick [PalettedContainer$Strategy.getIndex]`
- round 1, **client tick 2.7 ms** at 0.01 s: processor 2.7, all threads stood still 0.0
    - 0.9 `game: ClientChunkCache$Storage.inRange`
    - 0.9 `FlashAftermath$Emp.scan < FlashAftermath$Emp.tick < Effects.run < Effects.tick`
    - 0.9 `TremorSounds.rattle < TremorSounds.tick < ClientNuclear.tick`
- round 1, **client tick 2.5 ms** at 19.61 s: processor 2.5, all threads stood still 0.0
    - 1.2 `Fragments$Fragment.move < Fragments$Fragment.tick [Cursor3D.getNextType]`
    - 1.2 `FireStorm.refresh < NukeAfter.storm < .. < NukeSounds$Schedule.tick < ClientNuclear.tick`
- round 1, **client tick 2.3 ms** at 0.09 s: processor 2.3, all threads stood still 0.0
    - 1.1 `EyeShields.time < EyeShields.answer < EyeShields.tick < ClientNuclear.tick [so.ConstantPool::klass_ref_at]`
    - 1.1 `game: BiomeManager.getFiddle`
- round 1, **server tick 25.1 ms** at 6.12 s: processor 25.1, all threads stood still 0.0
    - 10.0 `game: PalettedContainer.swapPalette`
    - 4.0 `game: PalettedContainer.pack`
    - 1.0 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
    - 1.0 `AreaLoader.drainReleases < AreaLoader.tick < StrikeWorld.onLevelTick [ChunkTracker.computeLevelFromNeighbor]`
    - 1.0 `game: ChunkMap.saveChunkIfNeeded > Long2LongOpenHashMap.getOrDefault`
    - 1.0 `game: CrudeIncrementalIntIdentityHashBiMap.grow`
    - 1.0 `AreaLoader.drainReleases < AreaLoader.tick < StrikeWorld.onLevelTick [Mth.clamp]`
    - 1.0 `Ways$Steps.getNeighbors < Ways.find < MobPanic$Flee.path < MobPanic$Flee.tick [Mob.isNoAi]`
- round 1, **server tick 24.3 ms** at 6.42 s: processor 24.3, all threads stood still 0.0
    - 4.9 `game: PalettedContainer.pack`
    - 3.9 `game: PalettedContainer.swapPalette`
    - 1.9 `game: SimpleBitStorage.unpack`
    - 1.0 `AreaLoader.tick < StrikeWorld.onLevelTick [HashMap$KeyIterator.next]`
    - 1.0 `LoopbackGuard.firstPublic < LoopbackGuard.publicAddress < LoopbackGuard.onTick`
    - 1.0 `game: CrudeIncrementalIntIdentityHashBiMap.indexOf`
    - 1.0 `game: NbtOps$HomogenousListCollector.result`
    - 1.0 `game: NbtOps$ListCollector.acceptAll > .itable stub`
- round 1, **server tick 22.8 ms** at 6.07 s: processor 22.8, all threads stood still 0.0
    - 6.9 `game: PalettedContainer.swapPalette`
    - 5.0 `game: PalettedContainer.pack`
    - 1.0 `game: ThreadingDetector.checkAndLock`
    - 1.0 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
    - 1.0 `game: ChunkSerializer.write > FieldEncoder.encode`
    - 1.0 `game: CrudeIncrementalIntIdentityHashBiMap.grow`
    - 1.0 `game: Holder$Reference.key`
    - 1.0 `game: ChunkSerializer.write > .itable stub`
- round 1, **server tick 22.4 ms** at 5.87 s: processor 22.4, all threads stood still 0.0
    - 8.7 `game: PalettedContainer.swapPalette`
    - 5.8 `game: PalettedContainer.pack`
    - 1.0 `game: PalettedContainer.acquire`
    - 1.0 `game: HashMapPalette.getSize`
    - 1.0 `game: Vec3.distanceToSqr`
    - 1.0 `game: NbtOps$HomogenousListCollector.result`
    - 1.0 `game: HashMapPalette.getEntries > Iterators$5.computeNext`
    - 1.0 `AreaLoader.drainReleases < AreaLoader.tick < StrikeWorld.onLevelTick [ChunkMap.getUpdatingChunkIfPresent]`
- round 1, **server tick 21.9 ms** at 5.97 s: processor 21.9, all threads stood still 0.0
    - 10.0 `game: PalettedContainer.swapPalette`
    - 3.0 `game: ChunkSerializer.write > .itable stub`
    - 3.0 `game: PalettedContainer.pack`
    - 1.0 `game: PalettedContainer.acquire`
    - 1.0 `game: ChunkMap.saveChunkIfNeeded > .[vdso]`
    - 1.0 `game: so.load_end`
    - 1.0 `game: Mth.murmurHash3Mixer`
    - 1.0 `game: ChunkHolder.broadcastChanges`
- round 2, **frame 80.6 ms** at 1.26 s: processor 8.6, all threads stood still 72.1 (G1TryInitiateConcMark 72.1); before the drawing 0.2, game: after_solid_blocks 37.9, game: after_entities 1.1, models 34.5, smoke 2.8; card 3.7
    - 1.2 `MatterGl.run < MatterEngine.pressure < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.2 `CondensationRings$Mist.extinction < CondensationRings.put < .. < FxLayer.draw < FxLayer.render`
    - 1.2 `GlKeep.<init> < MatterDraw.draw < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.2 `BallShadow.draw < NukePass.draw < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.2 `HalfPass.upload < HalfPass.uploadCut < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libc.so.6]`
    - 1.2 `SceneDepth.update < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.2 `game: RenderType.draw > ./usr/lib/x86_64-linux-gnu/libc.so.6`
- round 2, **frame 20.1 ms** at 6.14 s: processor 2.7, all threads stood still 17.4 (G1CollectForAllocation 17.4); before the drawing 0.2, smoke 18.4; card 11.9
    - 0.9 `OpenAir.update < NukePass.draw < FxLayer.draw < FxLayer.render [DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get]`
    - 0.9 `FrameChain.read < FrameChain.begin < DevBench.new [so.TypeArrayKlass::multi_allocate]`
    - 0.9 `MatterCost.picture < MatterDraw.draw < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
- round 2, **frame 16.1 ms** at 0.18 s: processor 16.0, all threads stood still 0.0; before the drawing 0.4, smoke 12.0; card 10.8
    - 2.5 `MatterGl.buffer < MatterSight.<init> < .. < FxLayer.draw < FxLayer.render [.[vdso]]`
    - 1.2 `MatterGl.buffer < MatterSight.<init> < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.2 `GameBlocks.held < GameBlocks.chunk < .. < FxLayer.draw < FxLayer.render`
    - 1.2 `Country.spread < Country.of < .. < FxLayer.draw < FxLayer.render`
    - 1.2 `MatterWarm$Meadow.fill < MatterEngine.open < .. < FxLayer.draw < FxLayer.render [.jlong_disjoint_arraycopy]`
    - 1.2 `MatterGl$Program.f4 < MatterPicture.bodies < .. < FxLayer.draw < FxLayer.render [GL20C.glUniform4f]`
    - 1.2 `Touch.shut < Touch.take < .. < FxLayer.draw < FxLayer.render`
    - 1.2 `SectionMarks$Coloured.chunk < SectionMarks$Coloured.redrawn < .. < FlashBurn.draw < FlashSections.light [Long2LongOpenHashMap.find]`
- round 2, **frame 13.1 ms** at 0.08 s: processor 13.1, all threads stood still 0.0; before the drawing 2.0, smoke 8.1; card 8.9
    - 5.0 `FarTops.get < GameBlocks.top < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.get]`
    - 1.0 `GameBlocks$Columns.at < GameBlocks$Columns.go < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `DustTop.top < OurLand.top < .. < FxLayer.draw < FxLayer.render [ChunkAccess.getHeight > EnumMap.get]`
    - 1.0 `ClientBlocks.ground < GasBricks$Read.look < .. < FxLayer.draw < FxLayer.render [.jlong_disjoint_arraycopy]`
    - 1.0 `NearWater.column < NearWater.read < .. < FxLayer.draw < FxLayer.render [PalettedContainer.get]`
    - 1.0 `FrameChain.mark < DevBench.new [2.__tls_get_addr]`
    - 1.0 `TremorSounds.rattle < TremorSounds.tick < ClientNuclear.tick`
    - 1.0 `game: BiomeManager.getFiddle`
- round 2, **frame 13.1 ms** at 0.09 s: processor 13.1, all threads stood still 0.0; before the drawing 0.7, smoke 8.2; card 9.1
    - 2.0 `TerrainTiles$Layer.peek < TerrainTiles.column < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.get]`
    - 1.0 `FrameChain.read < FrameChain.begin < DevBench.new`
    - 1.0 `GameBlocks$Columns.go < GameBlocks.ready < .. < FxLayer.draw < FxLayer.render [.itable stub]`
    - 1.0 `game: ChunkBuilder.getTotalRemainingDuration`
    - 1.0 `FarTops.get < GameBlocks.top < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.get]`
    - 1.0 `SectionBlocks.ground < GasBricks$Read.section < .. < FxLayer.draw < FxLayer.render`
    - 1.0 `Load$1.mark < Load.sent < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `ClientBlocks.nearest < ClientBlocks.ground < .. < FxLayer.draw < FxLayer.render [Options.getEffectiveRenderDistance]`
- round 2, **client tick 6.9 ms** at 1.42 s: processor 1.4, all threads stood still 5.1 (G1PauseRemark 5.1)
    - 1.4 `game: WalkAnimationState.update`
- round 2, **client tick 5.1 ms** at 1.52 s: processor 5.1, all threads stood still 0.0
    - 0.8 `EyeShields.tick < ClientNuclear.tick [0x000072eb6d935a18.test]`
    - 0.8 `game: so.CodeHeap::find_blob`
    - 0.8 `FireStorm.nearestFirst < FireStorm.survey < .. < NukePall.tick < ClientNuclear.tick`
    - 0.8 `game: BiomeManager.getFiddledDistance`
    - 0.8 `FireStorm.nearestFirst < FireStorm.survey < .. < NukePall.tick < ClientNuclear.tick [DualPivotQuicksort.sort]`
    - 0.8 `game: Minecraft.tick`
- round 2, **client tick 3.0 ms** at 19.72 s: processor 2.8, all threads stood still 0.0
    - 1.4 `OpenBox.clear < FxParticle.open < .. < FxParticle.tick < FxPool.tick [Level.dimensionType]`
    - 1.4 `game: BiomeManager.getFiddledDistance`
- round 2, **client tick 2.6 ms** at 0.02 s: processor 2.6, all threads stood still 0.0
    - 0.9 `FlashAftermath$Emp.scan < FlashAftermath$Emp.tick < Effects.run < Effects.tick`
    - 0.9 `game: LivingEntity.decreaseAirSupply`
    - 0.9 `FrontTable.arrival < FrontProfile.arrivalTicks < .. < NukeSounds$Schedule.tick < ClientNuclear.tick`
- round 2, **client tick 2.4 ms** at 1.34 s: processor 2.4, all threads stood still 0.0
    - 0.8 `game: so.Assembler::locate_operand`
    - 0.8 `game: so.G1SATBMarkQueueSet::filter`
    - 0.8 `game: so.BarrierSetNMethod::nmethod_stub_entry_barrier`
- round 2, **server tick 39.4 ms** at 1.29 s: processor 4.8, all threads stood still 34.4 (G1TryInitiateConcMark 34.4)
    - 1.0 `game: BehaviorBuilder$1.trigger > .itable stub`
    - 1.0 `game: Util.getNanos > so.glfwGetTime`
    - 1.0 `game: SortedArraySet.iterator`
    - 1.0 `game: Brain.getRunningBehaviors > LinkedHashMap.sequencedKeySet`
    - 1.0 `game: PalettedContainer.swapPalette`
- round 2, **server tick 37.2 ms** at 6.12 s: processor 19.9, all threads stood still 17.4 (G1CollectForAllocation 17.4)
    - 8.9 `game: PalettedContainer.swapPalette`
    - 2.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.0 `game: so.SR_handler`
    - 1.0 `Beside.forget < Field.anew < .. < Field.unloaded < Field.register [Level.dimensionType]`
    - 1.0 `game: ThreadingDetector.checkAndUnlock > AbstractQueuedSynchronizer.compareAndSetState`
    - 1.0 `game: ChunkSerializer.write > DataResult.unbox`
    - 1.0 `game: CompoundTag.<init>`
    - 1.0 `game: ChunkSerializer.write > PrimitiveCodec.encode`
- round 2, **server tick 24.1 ms** at 6.17 s: processor 24.1, all threads stood still 0.0
    - 9.0 `game: PalettedContainer.swapPalette`
    - 2.0 `game: ProcessorMailbox.registerForExecution > 6.pthread_cond_signal`
    - 1.0 `game: LevelChunk.clearAllBlockEntities > Object2ObjectOpenHashMap$1.forEach`
    - 1.0 `game: Holder$Reference.toString > AbstractStringBuilder.ensureCapacityInternal`
    - 1.0 `game: SimpleBitStorage.<init>`
    - 1.0 `Ways$Steps.getNeighbors < Ways.find < MobPanic$Flee.path < MobPanic$Flee.tick [Holder$Reference.is > ImmutableCollections$SetN.probe]`
    - 1.0 `game: ProcessorMailbox.tell`
    - 1.0 `Ways$Steps.getNeighbors < Ways.find < MobPanic$Flee.path < MobPanic$Flee.tick [BitSetDiscreteVoxelShape.isEmpty]`
- round 2, **server tick 23.8 ms** at 6.02 s: processor 23.7, all threads stood still 0.0
    - 8.9 `game: PalettedContainer.swapPalette`
    - 2.0 `game: PalettedContainer.pack`
    - 1.0 `AreaLoader.drainReleases < AreaLoader.tick < StrikeWorld.onLevelTick [GenerationChunkHolder.failAndClearPendingFuture > VarHandleReferences$FieldInstanceReadWrite.compareAndSet]`
    - 1.0 `ScarQueue.drop < NuclearWorld.onChunkUnload < NuclearStrikes.onChunkUnload [PriorityQueue.siftUpUsingComparator]`
    - 1.0 `game: ChunkSerializer.write > ImmutableList$Builder.<init>`
    - 1.0 `game: ExtraCodecs$4.toString > Object.toString`
    - 1.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.0 `game: ChunkSerializer.write`
- round 2, **server tick 23.3 ms** at 5.77 s: processor 23.3, all threads stood still 0.0
    - 10.1 `game: PalettedContainer.swapPalette`
    - 5.1 `game: PalettedContainer.pack`
    - 1.0 `game: LivingEntity.decreaseAirSupply`
    - 1.0 `game: NbtOps$NbtRecordBuilder.append`
    - 1.0 `game: ChunkSerializer.write > RecordBuilder$AbstractStringBuilder.add`
    - 1.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.0 `AreaLoader.drainReleases < AreaLoader.tick < StrikeWorld.onLevelTick [ChunkMap.getUpdatingChunkIfPresent > Long2ObjectLinkedOpenHashMap.get]`
    - 1.0 `game: ChunkMap.handler$zbf000$incoming$oneAnyway`

</details>

<details><summary>first: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| ours: before the frame | 0.00 | 0.07 | 0.0 | 0.0 | 0.2 | 1752.3 | 20859.1 | 0.0 | 2.3 |
| game: after_sky | 0.01 | 0.15 | 3.0 | 0.0 | 2.1 | 230.9 | 160.0 | 0.0 | 19.5 |
| game: after_solid_blocks | 0.08 | 0.12 | 8.1 | 0.0 | 0.1 | 7818.3 | 4297.7 | 0.0 | 11.0 |
| ours: at after_cutout_blocks | 0.09 | 0.10 | 1.8 | 6.2 | 2.6 | 13137.8 | 13086.7 | 0.0 | 4.8 |
| game: after_entities | 0.08 | 0.35 | 17.2 | 0.0 | 17.2 | 169762.6 | 169762.6 | 0.0 | 32.5 |
| ours: at after_block_entities | 0.02 | 0.02 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.5 |
| game: after_translucent_blocks | 0.01 | 0.02 | 0.2 | 0.0 | 0.2 | 774.9 | 774.9 | 0.0 | 1.5 |
| game: after_particles | 0.01 | 0.12 | 0.9 | 0.0 | 0.9 | 125621.1 | 125621.1 | 0.0 | 27.8 |
| layer, gathering | 0.00 | 0.18 | 0.3 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 7.5 |
| nuclear, gathering | 0.00 | 0.03 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| light: reading land | 0.00 | 0.03 | 0.0 | 0.0 | 0.3 | 259.9 | 130.0 | 0.0 | 0.1 |
| light: reading blocks | 0.01 | 0.02 | 0.0 | 0.0 | 0.1 | 1136.0 | 568.0 | 0.0 | 0.1 |
| models | 0.00 | 0.11 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 5.6 |
| models, depth | 0.04 | 0.06 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 0.7 |
| water | 0.06 | 0.08 | 1.0 | 0.0 | 6.1 | 3176.3 | 48.0 | 0.0 | 0.9 |
| ball | 0.07 | 0.04 | 1.0 | 0.0 | 1.0 | 5450.5 | 2749.2 | 0.0 | 0.8 |
| composite | 0.18 | 0.09 | 1.0 | 0.0 | 1.1 | 605.2 | 50.2 | 0.1 | 1.2 |
| heat | 0.10 | 0.05 | 1.0 | 0.0 | 1.0 | 2749.2 | 1398.6 | 0.0 | 0.8 |
| smoke | 2.00 | 0.97 | 1.0 | 23.4 | 1.3 | 11547.2 | 138047.7 | 1.1 | 88.3 |
| probes | 0.23 | 0.06 | 1.6 | 0.0 | 2.6 | 4741.6 | 105.1 | 0.0 | 1.4 |
| quads | 0.05 | 0.11 | 2.4 | 0.0 | 4.1 | 41134.2 | 21079.4 | 0.0 | 1.9 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| ours: gui concussion | 0.01 | 0.03 | 0.3 | 0.0 | 0.3 | 15.4 | 15.4 | 0.0 | 0.2 |
| rest | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |
| light: rays | 0.05 | 0.03 | 0.8 | 0.0 | 0.8 | 36.9 | 36.9 | 0.0 | 0.7 |
| light: filter | 0.02 | 0.01 | 0.4 | 0.0 | 0.4 | 18.5 | 18.5 | 0.0 | 0.3 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `Collapse.land` (ruins) | 366.8 |
| background - `Blast$Solver.<init>` (ruins) | 311.8 |
| background - `Collapse.distances` (ruins) | 147.1 |
| background - `Blast$Solver.decide` (ruins) | 135.4 |
| background - `Collapse.props` (ruins) | 115.3 |
| background - `Collapse.<init>` (ruins) | 113.9 |
| background - `ChunkShot$Sec.layers` (ruins) | 90.2 |
| background - `Blast$Solver.skyAir` (ruins) | 83.8 |
| background - `Blast$Solver.run` (ruins) | 78.1 |
| background - `Collapse.idx` (ruins) | 65.9 |
| background - `ThermalShadow.windowLine` (ruins) | 52.7 |
| background - `ChunkShot.land` (ruins) | 50.0 |
| background - `RuinWindow.props` (ruins) | 46.1 |
| background - `Blast$Solver.topOr` (ruins) | 45.0 |
| background - `Collapse.attachments` (ruins) | 38.6 |
| background - `BrickCells.join` (smoke) | 29.9 |
| background - `Bare.of` (scars) | 29.1 |
| render frame `GlKeep.<init>` (smoke) | 27.3 |

| garbage | MB/s |
|---|---|
| background `RuinWindow.spread` (ruins): [S | 6.10 |
| server `BlockLighting$Batch.advance` (work): [I | 3.96 |
| render `Country.of` (smoke): [D | 3.85 |
| render `MushroomModel.shape` (nuke-server): ua.zentix.incoming.nuclear.model.MushroomModel$Shape | 3.19 |
| server `RuinContext.shadow` (ruins): [I | 2.85 |
| render `GasBricks.send` (smoke): ua.zentix.matter.blocks.GasBricks$Sent | 2.59 |
| render `Country.spread` (smoke): [D | 2.56 |
| background `RuinWindow.<init>` (ruins): [I | 2.06 |
| background `Blast$Solver.<init>` (ruins): [B | 1.92 |
| background `BrickCells.of` (smoke): [B | 1.74 |
| background `Collapse.<init>` (ruins): [J | 1.65 |
| background `RuinPlanner.flash` (ruins): ua.zentix.incoming.nuclear.world.RuinPlanner$Sections | 1.62 |

</details>

<details><summary>first: the longest frames and ticks, and what stood in each</summary>

- round 1, **frame 117.3 ms** at 0.71 s: processor 27.2, all threads stood still 24.2 (G1TryInitiateConcMark 24.2); before the drawing 12.6, ours: before the frame 41.2, game: after_solid_blocks 6.4, game: after_entities 1.0, layer, gathering 13.0, light: reading land 6.9, light: bodies 10.9, heat 11.3, smoke 9.4; card 23.6
    - 2.3 `game: NativeBuffer.reclaim > Reference2ReferenceOpenHashMap.removeEntry`
    - 2.3 `MatterGl.run < MatterPicture.over < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 2.3 `game: GLRenderDevice$ImmediateDrawCommandList.multiDrawElementsBaseVertex > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 2.3 `NuclearHaze.gather < FireStorm.fires < .. < FxLayer.draw < FxLayer.render`
    - 2.3 `NukeFlash.overexposure < NukeFlash.overexposed < NukeFlash.render`
    - 2.3 `Sweep.ground < Sweep.land < WaveFalls$Event.land < WaveFalls.frame [so.InstanceKlass::set_package]`
    - 2.3 `game: Minecraft.runTick > 6.getenv`
    - 2.3 `NukeAfter.storm < NukeAfter.measure < .. < NukeSounds$Schedule.tick < ClientNuclear.tick`
- round 1, **frame 86.9 ms** at 0.83 s: processor 19.4, all threads stood still 21.3 (G1PauseRemark 21.3); before the drawing 10.5, ours: before the frame 18.0, light: reading land 1.8, light: reading blocks 4.2, smoke 47.0; card 58.7
    - 2.2 `game: BubbleColumnAmbientSoundHandler.tick > .itable stub`
    - 2.2 `GameBlocks.top < GameBlocks.lone < .. < FxLayer.draw < FxLayer.render`
    - 2.2 `GasBricks.send < GasBricks.first < .. < FxLayer.draw < FxLayer.render [LongOpenHashSet.remove]`
    - 2.2 `BallGround.top < BallGround.read < .. < FxLayer.draw < FxLayer.render [SimpleBitStorage.get]`
    - 2.2 `game: Gui.render > GuiLayerManager.renderInner`
    - 2.2 `Solids.fill < Solids.update < .. < FxLayer.draw < FxLayer.render`
    - 2.2 `NukePall.light < NukePall.frame < FxLayer.draw < FxLayer.render`
    - 2.2 `game: BiomeManager.getFiddle > Math.floorMod`
- round 1, **frame 75.7 ms** at 0.49 s: processor 38.9, all threads stood still 0.0; before the drawing 10.7, game: after_sky 1.4, layer, gathering 18.0, light: reading land 2.1, heat 1.6, smoke 37.3; card 64.5
    - 11.7 `NuclearHaze.gather < FireStorm.fires < .. < FxLayer.draw < FxLayer.render [Math.min]`
    - 1.9 `FireSmoke.flames < OurSurroundings.lights < .. < FxLayer.draw < FxLayer.render [so.ClassLoaderMetaspace::allocate]`
    - 1.9 `game: BitRandomSource.nextInt`
    - 1.9 `GasBricks.send < GasBricks.first < .. < FxLayer.draw < FxLayer.render [LongOpenHashSet.remove]`
    - 1.9 `MatterEngine.under < MatterEngine.open < .. < FxLayer.draw < FxLayer.render`
    - 1.9 `TremorSounds.rattle < TremorSounds.tick < ClientNuclear.tick`
    - 1.9 `Detonated$Ball.at < Matter.lights < .. < FxLayer.draw < FxLayer.render [so.InstanceKlass::has_nestmate_access_to]`
    - 1.9 `FireStorm.fill < FireStorm.refresh < .. < FxLayer.draw < FxLayer.render`
- round 1, **frame 67.7 ms** at 0.42 s: processor 25.3, all threads stood still 0.6 (ICBufferFull 0.6); before the drawing 14.5, game: after_sky 7.7, game: after_solid_blocks 4.8, light: reading land 1.3, smoke 35.1; card 36.4
    - 3.6 `FarTops.get < GameBlocks.top < .. < FxLayer.draw < FxLayer.render`
    - 3.6 `FarTops.get < GameBlocks.top < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.get]`
    - 1.8 `GasBricks$Columns.column < GasBricks.send < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.find]`
    - 1.8 `game: GameRenderer.renderLevel > 6.pthread_mutex_lock`
    - 1.8 `game: LegacyRandomSource.next > AtomicLong.compareAndSet`
    - 1.8 `MatterStream.image < MatterEngine.pages < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.8 `game: Minecraft.tick > BigInteger.add`
    - 1.8 `MatterEngine.shut < MatterEngine.open < .. < FxLayer.draw < FxLayer.render [Unsafe.getIntUnaligned]`
- round 1, **frame 55.6 ms** at 0.37 s: processor 19.0, all threads stood still 0.0; before the drawing 16.9, game: after_solid_blocks 16.6, layer, gathering 6.6, light: reading land 2.0, composite 1.1, smoke 8.8; card 13.0
    - 2.4 `FarTops.add < GameBlocks.top < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.rehash]`
    - 2.4 `SoundFilters.update < AmbientLoop.tick [so.ClassLoaderData::ChunkedHandleList::oops_do]`
    - 2.4 `SectionBlocks.ground < GasBricks$Read.section < .. < FxLayer.draw < FxLayer.render`
    - 2.4 `game: SectionRenderDataStorage.setVertexData`
    - 2.4 `ClientGas.ground < GameBlocks.top < .. < FxLayer.draw < FxLayer.render`
    - 2.4 `game: Minecraft.runTick > so.faker::setFakerLevel`
    - 2.4 `NukeMoment.frame < NukeFlash.frame < NukeLight.frame`
    - 2.4 `game: RenderSectionManager.processChunkBuildResults`
- round 1, **client tick 24.7 ms** at 3.96 s: processor 13.2, all threads stood still 0.0
    - 3.8 `OpenBox.clear < Fragments$Fragment.move < Fragments$Fragment.tick`
    - 1.9 `game: .flush_icache_stub`
    - 1.9 `PallGround.fillKnown < PallGround.fill < .. < ClientNuclear.survey < ClientNuclear.tick [so.SymbolTable::lookup_only]`
    - 1.9 `BlastEchoes.finish < BlastEchoes.arrive < .. < NukeSounds$Schedule.tick < ClientNuclear.tick [so.CompressedReadStream::read_signed_int]`
    - 1.9 `Fragments$Look.of < Fragments$Fragment.<init> < .. < NukeSounds$Schedule.tick < ClientNuclear.tick [ClientLevel.getBlockTint > Object.equals]`
    - 1.9 `Exposure.<clinit> < Concussion.front < .. < NukeSounds$Schedule.tick < ClientNuclear.tick [so.InstanceKlass::initialize_impl]`
- round 1, **client tick 16.3 ms** at 3.80 s: processor 5.4, all threads stood still 0.0
    - 2.7 `NukeDust.debris < ClientNuclear$Active.deliverPieces < .. < ClientNuclear$Active.tick < ClientNuclear.tick`
    - 2.7 `NukeWater.front < ClientNuclear.tick`
- round 1, **client tick 16.2 ms** at 0.37 s: processor 3.8, all threads stood still 0.0
    - 3.8 `SoundFilters.update < AmbientLoop.tick [so.ClassLoaderData::ChunkedHandleList::oops_do]`
- round 1, **client tick 16.0 ms** at 3.85 s: processor 4.4, all threads stood still 0.0
    - 1.1 `Shielding.density < NukeDust.debris < .. < ClientNuclear$Active.tick < ClientNuclear.tick [so.CompiledMethod::attached_method]`
    - 1.1 `game: BiomeManager.getFiddledDistance`
    - 1.1 `Fragments$Fragment.tick [EntitySectionStorage.forEachAccessibleNonEmptySection > LongAVLTreeSet$SetIterator.nextLong]`
    - 1.1 `FxPool.spawn < Fx$Spec.spawn < NukeDust.front < ClientNuclear.tick`
- round 1, **client tick 13.3 ms** at 0.01 s: processor 11.6, all threads stood still 0.0
    - 2.3 `NukeSounds.ask < NukeSounds.decode < NukeSounds.tick < ClientNuclear.tick [FileToIdConverter.idToFile > Unsafe.allocateUninitializedArray]`
    - 2.3 `Terrain.height < ThermalShadow.sparseLine < .. < Effects.run < Effects.tick [Level.getHeight]`
    - 2.3 `FlashAftermath$Emp.scan < FlashAftermath$Emp.tick < Effects.run < Effects.tick`
    - 2.3 `FlashSounds.tick < ClientNuclear.tick [MethodHandleNatives.linkMethodHandleConstant]`
    - 2.3 `TerrainEcho.ray < BlastEchoes.trace < .. < NukeSounds$Schedule.tick < ClientNuclear.tick`
- round 1, **server tick 38.3 ms** at 0.73 s: processor 9.5, all threads stood still 24.2 (G1TryInitiateConcMark 24.2)
    - 2.4 `game: PalettedContainer.swapPalette`
    - 1.2 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
    - 1.2 `game: PersistentEntitySectionManager.processUnloads > LongCollection.removeIf`
    - 1.2 `game: so.BarrierSetNMethod::supports_entry_barrier`
    - 1.2 `game: GoalSelector.tick > EnumMap$EntryIterator$Entry.getValue`
    - 1.2 `game: so.G1SATBMarkQueueSet::filter`
    - 1.2 `game: CrudeIncrementalIntIdentityHashBiMap.hash`
- round 1, **server tick 29.3 ms** at 4.23 s: processor 28.8, all threads stood still 0.0
    - 9.3 `game: PalettedContainer.swapPalette`
    - 3.1 `game: PalettedContainer.pack`
    - 1.0 `game: Object2BooleanOpenHashMap.computeIfAbsent`
    - 1.0 `game: ChunkSerializer.write > Encoder$4.encode`
    - 1.0 `game: .I2C/C2I adapters`
    - 1.0 `game: CompoundTag.<init>`
    - 1.0 `AreaLoader.drainReleases < AreaLoader.tick < StrikeWorld.onLevelTick [ChunkMap$DistanceManager.isChunkToRemove > LongOpenHashSet.contains]`
    - 1.0 `game: ItemEntity.fireImmune`
- round 1, **server tick 29.1 ms** at 0.44 s: processor 9.6, all threads stood still 0.6 (ICBufferFull 0.6)
    - 1.4 `game: ChunkPos$1.tryAdvance > ReferencePipeline$3$1.accept`
    - 1.4 `game: tmp.WallClock::signalHandler`
    - 1.4 `game: SetWalkTargetAwayFrom.create > so.ClassFileParser::assemble_annotations`
    - 1.4 `game: BehaviorBuilder$Instance$4.tryTrigger > ./usr/lib/x86_64-linux-gnu/libc.so.6`
    - 1.4 `DevTake.serverTick < DevHands.serverTick < DevHands.new [.I2C/C2I adapters]`
    - 1.4 `game: Cursor3D.nextZ`
    - 1.4 `game: Util.getNanos > .[vdso]`
- round 1, **server tick 25.3 ms** at 1.33 s: processor 9.2, all threads stood still 0.0
    - 1.5 `game: ChunkMap.processUnloads > CompletableFuture$UniRun.tryFire`
    - 1.5 `game: ChunkMap.scheduleUnload > so.JvmtiVMObjectAllocEventCollector::JvmtiVMObjectAllocEventCollector`
    - 1.5 `game: MinecraftServer.tickChildren > 0x000072eb6cf896e8.accept`
    - 1.5 `game: ChunkMap.scheduleUnload > so.MemAllocator::allocate`
    - 1.5 `game: ChunkHolder.broadcastChanges`
    - 1.5 `game: Util.getNanos > tmp.WallClock::signalHandler`
- round 1, **server tick 25.2 ms** at 4.78 s: processor 25.1, all threads stood still 0.0
    - 11.1 `game: PalettedContainer.swapPalette`
    - 2.0 `game: DataLayerStorageMap.getLayer`
    - 1.0 `game: so.RelocIterator::reloc`
    - 1.0 `game: IntTag.<init>`
    - 1.0 `game: PathNavigation.doStuckDetection > .I2C/C2I adapters`
    - 1.0 `game: LivingEntity.travel`
    - 1.0 `game: ChunkMap.handler$zbf000$incoming$oneAnyway > LongIterators.unwrap`
    - 1.0 `game: LayerLightSectionStorage.getDataLayerData > Long2ObjectFunctions$SynchronizedFunction.get`
- round 2, **frame 81.1 ms** at 0.78 s: processor 25.8, all threads stood still 29.0 (G1TryInitiateConcMark 29.0); before the drawing 2.8, ours: before the frame 35.6, game: after_sky 1.2, game: after_solid_blocks 1.2, layer, gathering 3.5, light: reading land 9.9, water 13.4, smoke 9.5; card 12.0
    - 4.0 `game: so.nmethod::oops_do`
    - 2.0 `GameBlocks.held < GameBlocks.chunk < .. < FxLayer.draw < FxLayer.render`
    - 2.0 `MatterEngine.walls < MatterEngine.open < .. < FxLayer.draw < FxLayer.render [DirectByteBuffer.getInt]`
    - 2.0 `game: RenderType.format`
    - 2.0 `game: LevelRenderer.renderSky > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 2.0 `MatterStream.image < MatterEngine.cells < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 2.0 `Land.passes < OurLand.passes < .. < FxLayer.draw < FxLayer.render [ResourceLocation.equals > String.equals]`
    - 2.0 `WaveFalls.taken < WaveFalls.near < WaveFalls.prepare < WaveFalls.frame [so.CompLevel CompilationPolicy::common<LoopPredicate>]`
- round 2, **frame 66.6 ms** at 3.41 s: processor 27.4, all threads stood still 0.0; before the drawing 39.4, ours: before the frame 1.8, game: after_solid_blocks 6.0, composite 5.6, smoke 10.3; card 28.4
    - 1.7 `game: so.CodeHeap::find_blob`
    - 1.7 `FxBloom.texel < FxLayer.draw < FxLayer.render`
    - 1.7 `Shielding.material < Fragments$Look.material < .. < ClientNuclear$Active.tick < ClientNuclear.tick [6.pthread_cond_broadcast]`
    - 1.7 `MatterGl.read < MatterPicture.carry < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-glsi.so.615.71.09]`
    - 1.7 `game: LevelRenderer.renderLevel > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.7 `OpenAir.update < NukePass.draw < FxLayer.draw < FxLayer.render [LayerLightSectionStorage.getDataLayerData > Long2ObjectFunctions$SynchronizedFunction.get]`
    - 1.7 `game: 0x000075c33984aa10.test`
    - 1.7 `game: RenderSectionManager.submitSectionTasks`
- round 2, **frame 65.3 ms** at 0.67 s: processor 20.5, all threads stood still 0.0; before the drawing 2.6, game: after_solid_blocks 5.4, game: after_entities 11.2, layer, gathering 11.8, light: reading land 6.7, models 1.6, heat 4.3, smoke 17.6; card 24.6
    - 2.1 `BallShadow.prepare < FxLayer.draw < FxLayer.render [.I2C/C2I adapters]`
    - 2.1 `NukePass.draw < FxLayer.draw < FxLayer.render [ShaderInstance.getUniform > HashMap.hash]`
    - 2.1 `FireStorm.fill < FireStorm.refresh < .. < FxLayer.draw < FxLayer.render`
    - 2.1 `HeatPass.stormMap < HeatPass.draw < FxLayer.draw < FxLayer.render`
    - 2.1 `GasBricks$Columns.column < GasBricks.first < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.rehash]`
    - 2.1 `game: so.SymbolTable::lookup_shared`
    - 2.1 `RuinsAhead.sweep < RuinsAhead.frame [so.SymbolTable::do_lookup]`
    - 2.1 `FireStorm.refresh < NukeHeat.storm < .. < FxLayer.draw < FxLayer.render`
- round 2, **frame 63.3 ms** at 0.86 s: processor 20.6, all threads stood still 0.0; before the drawing 15.6, ours: before the frame 9.6, light: reading land 14.7, smoke 17.4; card 19.9
    - 2.3 `MatterGl$Watch.mark < MatterGl$Watch.frame < .. < FxLayer.draw < FxLayer.render`
    - 2.3 `SeeThrough$Drawn.begin < SeeThrough.capture < FxLayer.render`
    - 2.3 `BallShadow.draw < NukePass.draw < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 2.3 `GameBlocks$Columns.go < GameBlocks.ready < .. < FxLayer.draw < FxLayer.render`
    - 2.3 `BallGround.mips < BallGround.read < .. < FxLayer.draw < FxLayer.render`
    - 2.3 `SceneDepth.update < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 2.3 `MatterGl.run < MatterPicture.draw < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 2.3 `NukeLight.visible < NukeLight.sample < NukeLight.frame [Vec3i.setX]`
- round 2, **frame 59.6 ms** at 0.93 s: processor 21.8, all threads stood still 11.4 (G1PauseRemark 11.4); before the drawing 7.9, ours: before the frame 9.5, game: after_entities 1.9, layer, gathering 7.4, light: reading land 1.5, models 3.5, water 12.4, smoke 10.7; card 14.8
    - 1.7 `GameBlocks$Columns.at < GameBlocks$Columns.go < .. < FxLayer.draw < FxLayer.render`
    - 1.7 `GameBlocks.held < GameBlocks.chunk < .. < FxLayer.draw < FxLayer.render`
    - 1.7 `FarTops.get < GameBlocks.top < .. < FxLayer.draw < FxLayer.render [Long2ObjectOpenHashMap.get]`
    - 1.7 `RuinsAhead.ripeBare < RuinsAhead.frame`
    - 1.7 `Sweep.put < Sweep.ground < .. < WaveFalls$Event.land < WaveFalls.frame [GL11C.glTexSubImage2D]`
    - 1.7 `BallGround.update < BallShadow.prepare < FxLayer.draw < FxLayer.render`
    - 1.7 `RingPass.upload < RingPass.draw < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.7 `WaveFalls.land < WaveFalls.prepare < WaveFalls.down < WaveFalls.frame`
- round 2, **client tick 26.1 ms** at 1.07 s: processor 17.7, all threads stood still 0.0
    - 16.6 `NuclearHaze.gather < NuclearHaze.columns < .. < NukePall.tick < ClientNuclear.tick [Math.min]`
    - 1.1 `game: .I2C/C2I adapters`
- round 2, **client tick 19.2 ms** at 3.42 s: processor 4.4, all threads stood still 0.0
    - 2.2 `Shielding.material < Fragments$Look.material < .. < ClientNuclear$Active.tick < ClientNuclear.tick [6.pthread_cond_broadcast]`
    - 2.2 `Shielding.material < Shielding.density < .. < NukeSounds$Schedule.tick < ClientNuclear.tick [ResourceLocation.hashCode > String.hashCode]`
- round 2, **client tick 16.5 ms** at 3.41 s: processor 5.9, all threads stood still 0.0
    - 2.9 `game: so.CodeHeap::find_blob`
    - 2.9 `game: Gui.tick > .g1_pre_barrier_slow`
- round 2, **client tick 15.1 ms** at 1.23 s: processor 3.9, all threads stood still 0.0
    - 2.0 `game: LevelChunkSection.getNoiseBiome`
    - 2.0 `NukeAfter.storm < NukeAfter.measure < .. < NukeSounds$Schedule.tick < ClientNuclear.tick [ClientChunkCache$Storage.getChunk]`
- round 2, **client tick 13.0 ms** at 3.96 s: processor 10.0, all threads stood still 0.0
    - 1.7 `Fragments$Fragment.tick`
    - 1.7 `Exposure.<clinit> < Concussion.front < .. < NukeSounds$Schedule.tick < ClientNuclear.tick [so.InterpreterRuntime::resolve_get_put]`
    - 1.7 `FrontProfile.arrivalTicks < Detonation.arrivalTicks < .. < NukeSounds$Schedule.tick < ClientNuclear.tick`
    - 1.7 `CameraShake.tremor < NukeSounds$Schedule.hit < NukeSounds$Schedule.tick < ClientNuclear.tick [so.SignatureStream::SignatureStream]`
    - 1.7 `BlastGust.speed < BlastGust.at < Fragments$Fragment.tick`
    - 1.7 `Exposure.<clinit> < Concussion.front < .. < NukeSounds$Schedule.tick < ClientNuclear.tick [so.InstanceKlass::find_local_field]`
- round 2, **server tick 65.2 ms** at 0.78 s: processor 8.7, all threads stood still 29.0 (G1TryInitiateConcMark 29.0)
    - 1.7 `TickTiming.pop [so.Continuation::is_continuation_enterSpecial]`
    - 1.7 `game: tmp.WallClock::signalHandler`
    - 1.7 `game: Entity.getControllingPassenger`
    - 1.7 `game: ChunkMap.scheduleUnload > Type.getArgumentTypes`
    - 1.7 `game: GenerationStep$Carving.values > so.Dictionary::find_class`
- round 2, **server tick 46.6 ms** at 3.54 s: processor 16.2, all threads stood still 7.6 (G1PauseCleanup 5.7, G1PauseRemark 1.8)
    - 1.5 `Ways$Steps.getNeighbors < Ways.find < MobPanic$Flee.path < MobPanic$Flee.tick [PathNavigationRegion.getChunk]`
    - 1.5 `game: so.Assembler::locate_operand`
    - 1.5 `game: so.CodeHeap::find_blob`
    - 1.5 `game: EuclideanGameEventListenerRegistry.visitInRangeListeners`
    - 1.5 `game: Entity.checkFallDamage > so.MethodHandles::ref_kind_to_flags`
    - 1.5 `game: ChunkSerializer.write > Codec$2.encode`
    - 1.5 `game: ClientboundSectionBlocksUpdatePacket.<init> > ShortOpenHashSet$SetIterator.nextShort`
    - 1.5 `Ways.find < MobPanic$Flee.path < MobPanic$Flee.tick`
- round 2, **server tick 32.8 ms** at 3.44 s: processor 8.4, all threads stood still 0.0
    - 1.2 `game: EntitySectionStorage.forEachAccessibleNonEmptySection`
    - 1.2 `game: Util.getNanos > so.glfwGetTime`
    - 1.2 `ChunkDelivery.sendReady < ChunkDelivery.onLevelTickPre [PalettedContainer.getSerializedSize]`
    - 1.2 `game: SynchedEntityData$DataItem.getValue`
    - 1.2 `game: Entity.level`
    - 1.2 `game: Leashable.tickLeash > .itable stub`
    - 1.2 `BlockLighting$Batch.advance < BlockLighting$Batch.step < .. < WorkScheduler$1.work < Lanes.beforeWorld [ServerChunkCache.storeInCache > so.G1SATBMarkQueueSet::filter]`
- round 2, **server tick 31.2 ms** at 3.49 s: processor 9.7, all threads stood still 0.0
    - 3.2 `BlockLighting$Batch.blocked < UnitQueue.availability < .. < WorkScheduler$1.work < Lanes.beforeWorld [tmp.WallClock::signalHandler]`
    - 3.2 `AreaLoader.drainReleases < AreaLoader.tick < StrikeWorld.onLevelTick [ChunkTracker.isSource]`
    - 3.2 `game: Util.getNanos > .[vdso]`
- round 2, **server tick 28.7 ms** at 0.66 s: processor 10.8, all threads stood still 0.0
    - 2.2 `FrightGoal.lookAlong < FrightGoal.cover < FrightGoal.tick`
    - 2.2 `game: tmp.WallClock::signalHandler`
    - 2.2 `game: Level.getProfiler`
    - 2.2 `game: LayerLightSectionStorage.getDataLayerData > Long2ObjectFunctions$SynchronizedFunction.get`
    - 2.2 `game: PalettedContainer.swapPalette`

</details>

