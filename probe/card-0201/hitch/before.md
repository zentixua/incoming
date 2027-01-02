## before

```
code fa4b1a5eb of 2027-01-02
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
| frames a second | 1675.2 | 550.7 | 307.9 | 356.4 | 354.2 | 277.4 | 322.7 | 342.0 | 244.4 | 298.3 |
| frame, median, ms | 0.6 | 1.8 | 2.8 | 2.8 | 2.4 | 3.3 | 2.4 | 2.6 | 3.6 | 2.2 |
| 95 of 100 under, ms | 0.6 | 1.9 | 7.4 | 5.8 | 5.1 | 6.1 | 6.4 | 5.3 | 7.2 | 7.2 |
| 99 of 100 under, ms | 1.2 | 2.6 | 11.7 | 8.2 | 8.0 | 8.6 | 10.6 | 7.2 | 9.0 | 19.3 |
| longest frame, ms | 17.6 | 19.3 | 53.4 | 45.0 | 37.7 | 33.9 | 63.1 | 43.4 | 54.1 | 92.0 |
| the same without the machine's stops, ms | 3.0 | 4.7 | 52.8 | 18.2 | 19.1 | 21.8 | 58.4 | 12.6 | 15.9 | 62.4 |
| card, ms a frame | 0.1 | 0.7 | 3.0 | 2.5 | 2.8 | 3.5 | 3.0 | 2.8 | 4.0 | 3.1 |
| render thread in the frame, ms | 0.4 | 1.7 | 2.6 | 2.5 | 1.8 | 3.0 | 2.4 | 1.9 | 2.4 | 2.8 |
| card behind at the frame's end, ms | 0.1 | 0.0 | 5.6 | 3.0 | 8.2 | 6.9 | 7.7 | 8.6 | 12.6 | 5.8 |
| client tick, mean, ms | 0.6 | 0.6 | 2.1 | 1.6 | 1.2 | 1.5 | 1.3 | 0.7 | 0.9 | 2.2 |
| of it our tick listeners, ms | 0.07 | 0.08 | 0.64 | 0.40 | 0.23 | 0.27 | 0.52 | 0.19 | 0.31 | 1.13 |
| longest client tick, ms | 0.8 | 1.3 | 20.5 | 18.7 | 17.4 | 10.6 | 14.2 | 3.5 | 5.1 | 21.2 |
| the same without the stops, ms | 0.9 | 1.3 | 20.4 | 7.4 | 7.1 | 10.6 | 14.2 | 3.5 | 5.1 | 21.2 |
| server tick, mean, ms | 1.1 | 1.1 | 3.7 | 3.5 | 1.8 | 1.5 | 4.3 | 1.8 | 3.6 | 8.0 |
| server tick, 95 of 100 under, ms | 1.7 | 1.7 | 7.1 | 6.6 | 3.4 | 2.5 | 12.9 | 3.4 | 8.1 | 31.8 |
| longest server tick, ms | 4.4 | 4.4 | 66.8 | 66.2 | 51.9 | 24.7 | 51.9 | 55.2 | 75.6 | 71.1 |
| the same without the stops, ms | 4.4 | 4.4 | 53.0 | 54.2 | 52.0 | 9.8 | 51.9 | 51.7 | 53.3 | 58.5 |
| garbage of all threads, MB/s | 103.8 | 152.7 | 327.5 | 326.9 | 237.5 | 258.2 | 357.4 | 167.8 | 321.5 | 401.3 |
| of the render thread, MB/s | 97.3 | 145.9 | 82.4 | 80.5 | 66.5 | 87.8 | 72.6 | 59.0 | 54.6 | 68.1 |
| collections | 1.0 | 1.0 | 16.0 | 20.5 | 3.5 | 3.5 | 4.0 | 1.0 | 5.0 | 6.5 |
| in them, ms | 16.5 | 17.0 | 302.0 | 485.5 | 79.5 | 83.5 | 92.0 | 39.0 | 102.5 | 96.0 |
| heap, most, MB | 4086.7 | 4069.0 | 4566.1 | 5020.1 | 5150.8 | 5139.7 | 5162.8 | 4997.1 | 5073.0 | 3866.0 |
| draw calls a frame | 27.8 | 167.5 | 95.6 | 88.0 | 41.3 | 80.1 | 40.6 | 42.0 | 44.3 | 44.6 |
| compute runs a frame | 0.0 | 0.0 | 40.6 | 33.9 | 23.7 | 46.1 | 28.9 | 22.0 | 33.0 | 27.2 |
| uploads a frame | 16.9 | 167.6 | 32.7 | 34.7 | 25.2 | 28.9 | 40.8 | 39.0 | 42.7 | 45.1 |
| uploaded, KB a frame | 147.7 | 209.2 | 630.2 | 692.0 | 412.5 | 819.5 | 347.4 | 231.4 | 305.1 | 379.0 |
| storage made on the card, KB a frame | 147.7 | 209.0 | 498.5 | 581.7 | 330.1 | 654.4 | 438.7 | 272.1 | 351.7 | 479.9 |
| programs linked in the scene | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 |
| calls that may wait, a frame | 0.0 | 0.0 | 1.2 | 1.1 | 1.1 | 1.2 | 1.2 | 1.2 | 1.4 | 1.2 |
| textures alive, most, MB | 415.7 | 419.7 | 872.8 | 886.9 | 853.8 | 879.6 | 940.7 | 940.5 | 941.2 | 939.7 |
| buffers alive, most, MB | 97.1 | 99.6 | 115.1 | 122.2 | 113.8 | 120.8 | 325.3 | 304.7 | 325.6 | 321.2 |
| card's memory free, least, MB | 15285.5 | 15273.8 | 14715.6 | 14695.7 | 14751.3 | 14698.6 | 14460.1 | 14566.3 | 14456.1 | 14481.8 |

### Render thread in the frame, processor ms a frame, without the driver

| system | idle | map | salvo | raid | tower | fire | near | far | city | first |
|---|---|---|---|---|---|---|---|---|---|---|
| smoke | 0.00 | 0.00 | 0.37 | 0.33 | 0.21 | 0.45 | 0.48 | 0.32 | 0.65 | 0.51 |
| fx-passes | 0.01 | 0.01 | 0.20 | 0.21 | 0.11 | 0.28 | 0.09 | 0.09 | 0.08 | 0.11 |
| ui | 0.00 | 0.26 | 0.00 | 0.00 | 0.00 | 0.00 | 0.02 | 0.01 | 0.02 | 0.02 |
| nuke-server | 0.00 |  | 0.00 | 0.00 | 0.00 | 0.00 | 0.18 | 0.18 | 0.18 | 0.21 |
| far | 0.00 | 0.00 | 0.05 | 0.15 | 0.02 | 0.16 | 0.00 | 0.00 | 0.00 | 0.00 |
| debris | 0.00 | 0.00 | 0.13 | 0.04 | 0.09 | 0.07 | 0.02 | 0.00 | 0.01 | 0.03 |
| scene | 0.00 | 0.00 | 0.09 | 0.07 | 0.07 | 0.09 | 0.07 | 0.07 | 0.08 | 0.10 |
| nuke-air | 0.00 | 0.00 | 0.01 | 0.01 | 0.01 | 0.01 | 0.08 | 0.07 | 0.07 | 0.09 |
| fx-effects | 0.00 | 0.00 | 0.03 | 0.03 | 0.02 | 0.04 | 0.08 | 0.00 | 0.02 | 0.08 |
| blast | 0.00 | 0.00 | 0.04 | 0.02 | 0.02 | 0.06 | 0.00 | 0.00 | 0.00 | 0.00 |
| nuke-light | 0.00 | 0.00 | 0.02 | 0.02 | 0.01 | 0.02 | 0.04 | 0.02 | 0.03 | 0.06 |
| models | 0.00 | 0.02 | 0.01 | 0.05 | 0.00 | 0.03 | 0.00 | 0.00 | 0.00 | 0.00 |
| ruins | 0.00 | 0.00 | 0.00 | 0.00 | 0.00 | 0.00 | 0.02 | 0.00 | 0.01 | 0.04 |
| flight | 0.00 | 0.00 | 0.01 | 0.02 | 0.00 | 0.03 | 0.00 | 0.00 | 0.00 | 0.00 |
| the bench itself | 0.01 | 0.01 | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.03 |
| fire | 0.00 | 0.00 | 0.02 | 0.02 | 0.01 | 0.03 | 0.00 | 0.00 | 0.00 | 0.00 |
| scars | 0.00 | 0.00 | 0.00 | 0.00 | 0.00 | 0.00 | 0.01 | 0.00 | 0.00 | 0.02 |
| game | 0.14 | 0.15 | 0.28 | 0.25 | 0.20 | 0.33 | 0.20 | 0.16 | 0.19 | 0.26 |
| game: light | 0.00 | 0.00 | 0.03 | 0.02 | 0.02 | 0.06 | 0.00 | 0.00 | 0.00 | 0.01 |
| game: entities | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 |
| game: network | 0.00 | 0.00 | 0.00 | 0.00 | 0.00 | 0.00 | 0.00 | 0.00 | 0.01 | 0.01 |
| **all** | 0.19 | 0.49 | 1.35 | 1.29 | 0.86 | 1.69 | 1.34 | 0.98 | 1.39 | 1.61 |

### The same inside the driver

| system | idle | map | salvo | raid | tower | fire | near | far | city | first |
|---|---|---|---|---|---|---|---|---|---|---|
| ui |  | 0.84 |  |  |  |  |  |  |  |  |
| smoke |  |  | 0.35 | 0.29 | 0.34 | 0.36 | 0.24 | 0.25 | 0.27 | 0.27 |
| fx-passes |  |  | 0.22 | 0.25 | 0.16 | 0.30 | 0.22 | 0.21 | 0.26 | 0.24 |
| scene | 0.00 |  | 0.16 | 0.13 | 0.18 | 0.19 | 0.11 | 0.09 | 0.10 | 0.11 |
| fire | 0.00 | 0.00 | 0.08 | 0.08 | 0.04 | 0.16 | 0.00 | 0.00 | 0.00 |  |
| models |  | 0.07 | 0.08 | 0.09 | 0.00 | 0.05 | 0.00 | 0.00 | 0.00 | 0.00 |
| debris | 0.00 | 0.00 | 0.02 | 0.01 | 0.01 | 0.01 | 0.06 |  | 0.02 | 0.08 |
| the bench itself | 0.03 | 0.03 | 0.05 | 0.04 | 0.04 | 0.05 | 0.05 | 0.05 | 0.05 | 0.05 |
| nuke-light |  |  | 0.00 | 0.00 | 0.00 | 0.00 | 0.02 | 0.02 | 0.03 | 0.03 |
| fx-effects |  |  | 0.00 | 0.00 |  |  | 0.02 |  | 0.01 | 0.03 |
| game | 0.36 | 0.35 | 0.77 | 0.49 | 1.11 | 0.67 | 0.87 | 1.25 | 1.83 | 0.64 |
| **all** | 0.39 | 1.30 | 1.74 | 1.40 | 1.89 | 1.79 | 1.61 | 1.88 | 2.58 | 1.44 |

### Client tick, processor ms a tick

| system | idle | map | salvo | raid | tower | fire | near | far | city | first |
|---|---|---|---|---|---|---|---|---|---|---|
| sound | 0.02 | 0.01 | 0.40 | 0.40 | 0.10 | 0.13 | 0.05 | 0.03 | 0.05 | 0.13 |
| fx-effects | 0.00 | 0.00 | 0.33 | 0.24 | 0.18 | 0.40 | 0.12 | 0.00 | 0.06 | 0.15 |
| nuke-air | 0.01 | 0.00 | 0.01 | 0.00 | 0.00 | 0.00 | 0.18 | 0.07 | 0.11 | 0.32 |
| far | 0.01 | 0.00 | 0.12 | 0.06 | 0.04 | 0.04 | 0.00 | 0.00 | 0.00 | 0.02 |
| nuke-sound | 0.01 | 0.00 | 0.01 | 0.01 | 0.00 | 0.01 | 0.04 | 0.02 | 0.02 | 0.10 |
| flight | 0.00 | 0.00 | 0.07 | 0.10 | 0.02 | 0.06 | 0.00 |  | 0.00 | 0.01 |
| blast | 0.00 | 0.00 | 0.07 | 0.03 | 0.04 | 0.05 |  |  | 0.00 | 0.00 |
| nuke-server |  | 0.00 | 0.00 | 0.00 | 0.00 | 0.00 | 0.04 | 0.02 | 0.03 | 0.06 |
| smoke | 0.01 | 0.00 | 0.03 | 0.02 | 0.01 | 0.02 | 0.01 | 0.01 | 0.02 | 0.04 |
| nuke-light |  |  | 0.00 |  | 0.00 |  | 0.02 | 0.01 | 0.01 | 0.03 |
| the bench itself | 0.01 | 0.01 | 0.03 | 0.01 | 0.02 | 0.01 | 0.02 | 0.02 | 0.02 | 0.02 |
| scene | 0.01 |  | 0.02 | 0.01 | 0.01 | 0.01 |  | 0.00 | 0.00 | 0.00 |
| ui | 0.01 | 0.02 | 0.01 | 0.01 | 0.00 | 0.00 | 0.02 | 0.01 | 0.01 | 0.02 |
| fire | 0.00 | 0.01 | 0.02 | 0.01 | 0.01 | 0.01 | 0.01 | 0.00 | 0.00 | 0.01 |
| game | 0.74 | 0.51 | 0.57 | 0.51 | 0.49 | 0.51 | 0.49 | 0.45 | 0.47 | 0.60 |
| game: entities | 0.07 | 0.07 | 0.26 | 0.16 | 0.22 | 0.15 | 0.10 | 0.06 | 0.09 | 0.16 |
| game: chunks, made and read | 0.05 | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.03 | 0.02 |
| game: network | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.00 | 0.01 | 0.01 | 0.01 |
| **all** | 0.96 | 0.68 | 2.00 | 1.63 | 1.18 | 1.44 | 1.14 | 0.74 | 0.93 | 1.72 |

### Server thread, processor ms a second

| system | idle | map | salvo | raid | tower | fire | near | far | city | first |
|---|---|---|---|---|---|---|---|---|---|---|
| ruins | 1.1 | 0.1 | 0.5 | 0.2 | 0.1 | 0.5 | 26.3 | 7.4 | 16.6 | 36.7 |
| strike | 1.1 | 0.4 | 5.3 | 6.1 | 1.8 | 1.3 | 11.1 | 6.6 | 15.5 | 14.9 |
| debris | 0.1 | 0.0 | 14.0 | 7.2 | 7.5 | 7.8 | 0.0 |  | 0.1 | 0.2 |
| nuke-server | 1.3 | 0.0 | 0.5 | 0.2 | 0.3 | 0.4 | 9.7 | 2.4 | 6.8 | 12.1 |
| warhead | 0.1 |  | 11.3 | 6.9 | 6.0 | 6.6 |  | 0.0 | 0.0 |  |
| scars | 0.2 |  | 0.0 | 0.0 | 0.0 | 0.0 | 6.8 | 1.7 | 5.1 | 10.2 |
| flight |  |  | 10.0 | 10.1 | 1.6 | 2.2 | 0.1 | 0.0 | 0.1 | 0.7 |
| other of ours | 1.2 | 0.3 | 1.3 | 1.0 | 0.8 | 0.5 | 4.1 | 1.5 | 3.9 | 6.2 |
| work | 0.3 | 0.0 | 2.0 | 0.2 | 0.3 | 2.3 | 2.7 | 1.0 | 2.3 | 5.1 |
| base | 2.6 | 0.4 | 2.1 | 0.7 | 0.6 | 1.6 | 1.0 | 0.7 | 1.0 | 3.4 |
| fire | 0.2 | 0.2 | 2.6 | 1.5 | 1.2 | 2.2 | 0.1 | 0.1 | 0.2 | 0.5 |
| blast | 0.2 | 0.0 | 2.2 | 0.8 | 1.3 | 0.6 |  |  |  | 0.0 |
| the bench itself | 0.7 | 0.1 | 0.6 | 0.2 | 0.3 | 0.2 | 0.3 | 0.1 | 0.1 | 2.0 |
| mixins | 0.1 | 0.1 | 0.2 | 0.2 | 0.1 | 0.1 | 0.3 | 0.4 | 0.5 | 1.2 |
| game: chunks, made and read | 21.7 | 25.5 | 32.5 | 40.6 | 22.7 | 11.2 | 64.6 | 39.7 | 61.7 | 101.8 |
| game | 7.3 | 3.7 | 19.1 | 24.2 | 8.3 | 17.5 | 11.9 | 12.2 | 15.4 | 27.9 |
| game: entities | 17.3 | 24.3 | 19.6 | 16.7 | 22.1 | 16.9 | 14.5 | 6.9 | 8.2 | 23.5 |
| game: light | 0.8 | 0.5 | 0.8 | 1.5 | 0.9 | 0.8 | 3.3 | 1.6 | 2.5 | 3.7 |
| game: network | 3.2 | 1.0 | 1.5 | 1.0 | 1.1 | 0.9 | 0.7 | 0.5 | 0.5 | 2.4 |
| **all** | 59.6 | 56.9 | 126.5 | 119.8 | 77.2 | 73.7 | 157.7 | 82.9 | 140.7 | 252.7 |

### Background threads, processor ms a second (1000: one core)

| system | idle | map | salvo | raid | tower | fire | near | far | city | first |
|---|---|---|---|---|---|---|---|---|---|---|
| ruins |  |  | 0 | 0 |  |  | 470 | 174 | 224 | 1527 |
| smoke |  |  | 423 | 304 | 304 | 320 | 181 | 33 | 73 | 172 |
| debris |  |  | 194 | 87 | 91 | 124 | 15 | 2 | 5 | 15 |
| scars |  |  |  | 0 |  |  | 22 |  | 2 | 57 |
| nuke-server |  |  |  |  |  |  | 21 | 6 | 14 | 28 |
| blast |  |  | 22 | 5 | 12 | 5 |  |  |  |  |
| fire |  |  | 16 | 9 | 5 | 11 | 3 |  | 2 | 3 |
| other of ours |  | 0 | 1 | 1 | 0 | 0 | 5 |  | 0 | 7 |
| sound |  |  | 4 | 2 | 1 | 2 | 0 | 0 | 0 | 0 |
| game: chunks, made and read |  |  | 13 | 78 | 5 | 3 | 161 | 79 | 187 | 179 |
| game: building sections |  |  | 145 | 74 | 70 | 94 | 45 |  | 22 | 146 |
| game | 7 | 4 | 26 | 26 | 15 | 14 | 41 | 17 | 48 | 93 |
| game: light |  |  | 3 | 5 | 1 | 1 | 14 | 7 | 29 | 26 |
| game: network | 1 | 1 | 3 | 2 | 2 | 2 | 3 | 1 | 2 | 5 |
| **all** | 8 | 5 | 852 | 595 | 508 | 574 | 983 | 320 | 610 | 2261 |

### Threads, processor ms a second

|  | idle | map | salvo | raid | tower | fire | near | far | city | first |
|---|---|---|---|---|---|---|---|---|---|---|
| the whole game, by the system's own count | 1111.3 | 1137.5 | 3065.7 | 2001.5 | 1787.1 | 1776.3 | 3401.9 | 1590.5 | 2079.5 | 6878.8 |
| render | 985 | 999 | 989 | 991 | 992 | 992 | 975 | 992 | 991 | 946 |
| server | 60 | 57 | 126 | 120 | 77 | 74 | 158 | 83 | 141 | 253 |
| background | 8 | 5 | 852 | 595 | 508 | 574 | 983 | 320 | 610 | 2261 |
| collector | 10 | 11 | 111 | 60 | 31 | 37 | 180 | 31 | 122 | 184 |
| compiler | 27 | 46 | 811 | 148 | 68 | 21 | 879 | 101 | 106 | 2638 |
| the rest: a processor that draws, the profiler | 21 | 20 | 175 | 87 | 111 | 77 | 228 | 64 | 111 | 597 |

### Garbage of the render thread, MB/s

| system | idle | map | salvo | raid | tower | fire | near | far | city | first |
|---|---|---|---|---|---|---|---|---|---|---|
| ui |  | 100.92 | 0.03 | 0.01 |  |  |  |  |  |  |
| smoke |  | 0.07 | 17.04 | 17.14 | 13.10 | 12.82 | 25.80 | 26.79 | 26.27 | 23.05 |
| debris |  | 0.07 | 10.76 | 3.62 | 8.89 | 4.40 | 1.15 | 0.08 | 0.65 | 1.08 |
| the bench itself | 9.48 | 3.37 | 2.65 | 2.33 | 2.45 | 1.95 | 2.34 | 2.12 | 2.00 | 2.35 |
| models | 0.13 | 6.07 | 0.59 | 1.56 | 0.08 | 0.60 |  | 0.15 | 0.08 |  |
| strike |  | 5.64 |  |  |  |  |  |  |  |  |
| nuke-server |  |  |  |  |  |  | 2.15 | 2.87 | 1.92 | 4.32 |
| fire | 0.46 | 0.13 | 2.19 | 2.85 | 1.26 | 4.20 |  |  | 0.08 |  |
| fx-passes | 2.73 | 1.00 | 1.82 | 2.43 | 1.77 | 1.95 | 3.05 | 2.06 | 2.08 | 3.42 |
| fx-effects |  |  | 2.63 | 2.30 | 1.40 | 3.41 | 1.12 | 0.08 | 0.40 | 0.82 |
| scene | 0.47 | 0.20 | 1.69 | 2.15 | 2.20 | 2.23 | 2.71 | 2.41 | 1.01 | 0.58 |
| nuke-air | 0.33 | 0.07 | 0.65 | 0.65 | 0.64 | 0.73 | 1.73 | 2.09 | 1.47 | 2.15 |
| scars |  |  | 0.03 |  |  | 0.04 | 0.90 |  | 0.65 | 1.87 |
| ruins | 0.07 |  | 0.03 | 0.05 |  | 0.04 | 0.68 | 0.08 | 1.57 | 1.31 |
| blast |  |  | 1.13 | 0.59 | 0.68 | 0.96 |  |  |  |  |
| flight | 0.07 |  | 0.45 | 1.10 | 0.10 | 0.91 |  |  |  |  |
| sound |  | 0.07 | 0.98 | 0.83 | 0.23 | 0.25 |  |  | 0.15 |  |
| nuke-light | 0.18 |  | 0.20 | 0.13 | 0.23 | 0.17 | 0.37 | 0.62 | 0.45 | 0.41 |
| other of ours | 0.47 |  |  | 0.05 | 0.07 | 0.08 | 0.13 |  |  |  |
| mixins |  |  | 0.06 | 0.02 |  |  | 0.42 |  |  | 0.03 |
| far | 0.33 | 0.20 | 0.12 | 0.17 |  | 0.12 | 0.13 |  |  | 0.23 |
| warhead |  |  |  | 0.02 | 0.04 | 0.07 |  |  |  |  |
| net-start |  |  |  | 0.06 |  |  |  |  |  |  |
| game | 73.00 | 24.49 | 30.74 | 36.11 | 26.16 | 47.04 | 25.28 | 16.50 | 13.43 | 22.51 |
| game: network | 6.30 | 2.51 | 1.64 | 1.55 | 1.32 | 1.00 | 2.18 | 2.14 | 1.12 | 1.67 |
| game: light |  |  | 4.53 | 2.83 | 2.56 | 3.33 | 1.68 |  | 0.38 | 1.61 |
| game: entities | 2.25 | 0.93 | 2.17 | 1.67 | 2.87 | 1.19 | 0.65 | 0.96 | 0.63 | 0.35 |
| game: building sections | 0.97 | 0.20 | 0.31 | 0.27 | 0.46 | 0.27 | 0.13 | 0.08 | 0.21 | 0.27 |
| game: chunks, made and read |  |  |  |  |  |  |  |  |  | 0.13 |
| **all** | 97.26 | 145.93 | 82.43 | 80.50 | 66.53 | 87.77 | 72.62 | 59.03 | 54.56 | 68.15 |

### Garbage of all threads, MB/s

| system | idle | map | salvo | raid | tower | fire | near | far | city | first |
|---|---|---|---|---|---|---|---|---|---|---|
| smoke |  | 0.1 | 182.8 | 151.5 | 145.0 | 154.1 | 83.9 | 39.0 | 48.1 | 65.7 |
| ui |  | 100.7 | 0.0 | 0.0 |  |  | 1.3 |  | 0.1 | 1.3 |
| ruins | 0.1 | 0.1 | 0.1 | 0.1 | 0.2 | 0.1 | 32.2 | 21.5 | 33.7 | 46.7 |
| debris |  | 0.1 | 27.4 | 11.9 | 16.1 | 13.3 | 3.0 | 0.1 | 1.0 | 3.0 |
| the bench itself | 9.4 | 3.5 | 2.7 | 2.4 | 2.5 | 2.0 | 2.4 | 2.3 | 2.1 | 2.6 |
| nuke-server | 0.0 | 0.0 | 0.1 | 0.0 |  | 0.1 | 5.0 | 3.5 | 3.7 | 7.7 |
| models | 0.1 | 6.1 | 0.6 | 1.6 | 0.1 | 0.6 |  | 0.2 | 0.1 |  |
| strike | 0.1 | 5.7 | 1.0 | 1.1 | 0.0 | 0.0 | 1.8 | 0.7 | 2.1 | 2.2 |
| fire | 0.5 | 0.1 | 2.8 | 3.5 | 1.4 | 4.8 | 0.1 |  | 0.1 | 0.0 |
| work | 0.0 | 0.0 | 0.3 | 0.1 | 0.2 | 0.3 | 2.4 | 1.0 | 2.2 | 4.6 |
| scars |  |  | 0.0 | 0.0 |  | 0.0 | 4.1 | 0.1 | 1.9 | 4.4 |
| flight | 0.1 |  | 2.1 | 3.6 | 0.3 | 1.7 | 0.6 | 0.1 | 1.0 | 0.3 |
| fx-effects |  |  | 2.7 | 2.4 | 1.4 | 3.5 | 1.1 | 0.1 | 0.4 | 0.8 |
| fx-passes | 2.7 | 1.0 | 1.8 | 2.5 | 1.8 | 2.0 | 3.1 | 2.1 | 2.1 | 3.4 |
| blast |  |  | 3.1 | 1.2 | 1.4 | 1.5 |  |  |  |  |
| scene | 0.5 | 0.2 | 1.7 | 2.2 | 2.2 | 2.3 | 2.8 | 2.5 | 1.0 | 0.6 |
| other of ours | 0.5 |  | 0.8 | 1.0 | 0.2 | 0.1 | 2.7 | 0.7 | 1.8 | 2.1 |
| warhead |  |  | 1.7 | 2.2 | 0.8 | 1.9 |  |  |  |  |
| nuke-air | 0.3 | 0.1 | 0.7 | 0.7 | 0.6 | 0.7 | 1.8 | 2.2 | 1.6 | 2.2 |
| sound |  | 0.1 | 2.0 | 1.7 | 0.8 | 0.9 | 0.0 | 0.0 | 0.2 | 0.1 |
| nuke-light | 0.2 |  | 0.2 | 0.1 | 0.2 | 0.2 | 0.4 | 0.6 | 0.5 | 0.4 |
| mixins |  |  | 0.1 | 0.1 | 0.0 |  | 0.4 | 0.2 |  | 0.4 |
| net-start |  |  | 0.2 | 0.2 | 0.0 | 0.1 |  |  | 0.1 | 0.4 |
| far | 0.3 | 0.2 | 0.1 | 0.2 |  | 0.1 | 0.1 |  |  | 0.2 |
| game: chunks, made and read | 0.1 | 0.1 | 28.0 | 53.8 | 18.5 | 5.7 | 141.1 | 46.5 | 127.9 | 187.5 |
| game | 74.8 | 25.9 | 33.9 | 39.5 | 27.7 | 49.4 | 28.0 | 18.4 | 16.6 | 29.4 |
| game: light |  |  | 21.4 | 34.8 | 6.6 | 7.2 | 29.1 | 18.3 | 66.3 | 26.0 |
| game: entities | 6.9 | 5.9 | 5.9 | 6.0 | 7.1 | 3.8 | 4.8 | 5.3 | 4.5 | 4.3 |
| game: network | 6.4 | 2.7 | 2.0 | 1.8 | 1.5 | 1.2 | 3.7 | 2.6 | 1.8 | 3.1 |
| game: building sections | 1.0 | 0.2 | 1.1 | 0.5 | 0.9 | 0.6 | 1.2 | 0.1 | 0.7 | 1.8 |
| **all** | 103.8 | 152.7 | 327.5 | 326.9 | 237.5 | 258.2 | 357.4 | 167.8 | 321.5 | 401.3 |

### The smoke's passes on the card, ms a frame

| system | idle | map | salvo | raid | tower | fire | near | far | city | first |
|---|---|---|---|---|---|---|---|---|---|---|
| march |  |  | 0.84 | 0.69 | 0.87 | 0.94 | 1.00 | 1.43 | 2.07 | 0.82 |
| front |  |  | 0.32 | 0.33 | 0.37 | 0.46 | 0.10 | 0.19 | 0.30 | 0.07 |
| composite |  |  | 0.23 | 0.19 | 0.33 | 0.31 | 0.35 | 0.14 | 0.22 | 0.36 |
| resolve |  |  | 0.09 | 0.06 | 0.11 | 0.10 | 0.14 | 0.02 | 0.04 | 0.15 |
| adv_m |  |  | 0.09 | 0.07 | 0.06 | 0.07 | 0.07 | 0.07 | 0.11 | 0.05 |
| wide |  |  | 0.04 | 0.02 | 0.04 | 0.03 | 0.08 | 0.01 | 0.02 | 0.09 |
| adv_u |  |  | 0.06 | 0.04 | 0.04 | 0.05 | 0.04 | 0.05 | 0.08 | 0.03 |
| apron |  |  | 0.06 | 0.04 | 0.04 | 0.05 | 0.03 | 0.03 | 0.06 | 0.02 |
| coords |  |  | 0.04 | 0.03 | 0.02 | 0.03 | 0.03 | 0.03 | 0.05 | 0.02 |
| smooth |  |  | 0.04 | 0.03 | 0.02 | 0.04 | 0.03 | 0.03 | 0.05 | 0.02 |
| rim |  |  | 0.03 | 0.03 | 0.02 | 0.03 | 0.03 | 0.03 | 0.05 | 0.02 |
| light |  |  | 0.03 | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.04 | 0.02 |
| p_init |  |  | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.03 | 0.01 |
| weigh |  |  | 0.01 | 0.00 | 0.01 | 0.00 | 0.02 |  | 0.03 | 0.01 |
| ends |  |  | 0.03 | 0.02 | 0.02 | 0.02 | 0.01 | 0.01 | 0.02 | 0.01 |
| average |  |  | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.01 | 0.03 | 0.01 |
| shade |  |  | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.01 | 0.03 | 0.01 |
| splat |  |  |  |  |  |  | 0.02 |  | 0.01 | 0.02 |
| tiles |  |  | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 |
| lay |  |  | 0.01 | 0.01 | 0.02 | 0.02 | 0.02 | 0.01 | 0.02 | 0.02 |
| **all** | 0.00 | 0.00 | 2.06 | 1.70 | 2.10 | 2.31 | 2.13 | 2.22 | 3.42 | 1.85 |

<details><summary>idle: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| game: after_sky | 0.01 | 0.07 | 3.0 | 0.0 | 2.0 | 172.2 | 160.0 | 0.0 | 10.4 |
| game: after_solid_blocks | 0.04 | 0.03 | 10.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 2.4 |
| game: after_entities | 0.04 | 0.26 | 13.8 | 0.0 | 13.8 | 151050.0 | 151050.0 | 0.0 | 28.2 |
| layer, gathering | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 2.1 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| rest | 0.00 | 0.00 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |

| method (innermost of ours) | ms a second |
|---|---|
| render frame `FrameQueue.begin` (other of ours) | 10.7 |
| render frame `Flames.draw` (fire) | 2.9 |
| render frame `FxLayer.replaced` (fx-passes) | 2.9 |
| render frame `FxLayer.cpuNanos` (fx-passes) | 2.6 |
| render frame `FxLayer.draw` (fx-passes) | 1.2 |
| render frame `WaterDecal.begin` (fx-passes) | 1.1 |
| render frame `FxLayer.pauses` (fx-passes) | 0.9 |
| render frame `IncomingClient.liftMessage` (other of ours) | 0.6 |
| render frame `FirstDraws.next` (debris) | 0.5 |
| render frame `Scene.painted` (scene) | 0.5 |
| render frame `NukeLight.frame` (nuke-light) | 0.5 |
| render frame `WaveFalls.frame` (ruins) | 0.5 |
| server - `NuclearWorld.tick` (ruins) | 0.4 |
| render frame `OwnShader.apply` (scene) | 0.4 |
| render frame `Sweep.rehearse` (debris) | 0.4 |
| render frame `HeatPass$Frame.begin` (fx-passes) | 0.4 |
| server - `Lanes.begin` (base) | 0.4 |
| render frame `RuinsAhead.frame` (ruins) | 0.3 |

| garbage | MB/s |
|---|---|
| render `FrameChain.read` (the bench itself): [J | 7.98 |
| render `FxLayer.replaced` (fx-passes): java.util.stream.ReferencePipeline$Head | 0.78 |
| render `FxLayer.replaced` (fx-passes): java.util.HashMap$EntrySpliterator | 0.64 |
| render `FxLayer.replaced` (fx-passes): java.util.stream.MatchOps$MatchOp | 0.39 |
| render `DevBench.new` (the bench itself): java.lang.String | 0.38 |
| render `FrameChain.read` (the bench itself): [Ljava.lang.String; | 0.38 |
| render `DevBench.new` (the bench itself): [B | 0.33 |
| render `IncomingClient.liftMessage` (other of ours): org.joml.Matrix4f | 0.33 |
| render `FrameChain.read` (the bench itself): [[J | 0.26 |
| render `WaterDecal.begin` (fx-passes): net.minecraft.world.phys.Vec3 | 0.26 |
| render `FxLayer.replaced` (fx-passes): java.util.stream.MatchOps$1MatchSink | 0.26 |
| render `NukeHeat.heat` (nuke-air): java.util.ImmutableCollections$ListItr | 0.20 |

</details>

<details><summary>idle: the longest frames and ticks, and what stood in each</summary>

- round 1, **frame 18.9 ms** at 9.49 s: processor 1.3, all threads stood still 17.4 (G1CollectForAllocation 17.4); before the drawing 0.2, game: after_entities 18.4; card 0.1
    - 1.3 `game: WalkAnimationState.position`
- round 1, **frame 3.1 ms** at 5.89 s: processor 3.1, all threads stood still 0.0; before the drawing 2.5; card 0.1
    - 2.0 `game: Minecraft.runTick > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `game: LevelChunkSection.getNoiseBiome`
- round 1, **frame 3.1 ms** at 18.97 s: processor 3.1, all threads stood still 0.0; before the drawing 2.7; card 0.1
    - 1.5 `game: Minecraft.runTick > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 0.8 `game: Minecraft.runTick > ./usr/lib/x86_64-linux-gnu/libc.so.6`
    - 0.8 `game: GameRenderer.renderLevel > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
- round 1, **frame 3.0 ms** at 26.49 s: processor 3.0, all threads stood still 0.0; before the drawing 2.5; card 0.1
    - 1.0 `game: GLRenderDevice$ImmediateDrawCommandList.multiDrawElementsBaseVertex > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `FrameQueue.begin < FrameQueue.hold < 0x00007f112ce1c638.accept [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `MatterGl.stocked < Matter.tick < MatterGame.tick [.itable stub]`
- round 1, **frame 3.0 ms** at 29.54 s: processor 3.0, all threads stood still 0.0; before the drawing 2.5; card 0.1
    - 2.0 `FrameQueue.begin < FrameQueue.hold < 0x00007f112ce1c638.accept [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `game: LivingEntity.tick`
- round 1, **client tick 0.8 ms** at 19.19 s: processor 0.8, all threads stood still 0.0
    - 0.8 `game: ResourceLocation.hashCode > String.hashCode`
- round 1, **client tick 0.8 ms** at 9.54 s: processor 0.8, all threads stood still 0.0
    - 0.8 `game: LinearCongruentialGenerator.next`
- round 1, **client tick 0.8 ms** at 19.14 s: processor 0.8, all threads stood still 0.0
    - 0.8 `game: 0x00007f112d7fd7f0.accept`
- round 1, **client tick 0.8 ms** at 19.79 s: processor 0.8, all threads stood still 0.0
    - 0.8 `game: BiomeManager.getFiddledDistance`
- round 1, **client tick 0.8 ms** at 19.74 s: processor 0.8, all threads stood still 0.0
    - 0.8 `game: Entity.level`
- round 1, **server tick 4.0 ms** at 8.82 s: processor 4.0, all threads stood still 0.0
    - 1.0 `game: PathNavigationRegion.getBlockState`
    - 1.0 `game: GenerationChunkHolder.getChunkIfPresentUnchecked > CompletableFuture.getNow`
    - 1.0 `game: BitSetDiscreteVoxelShape.isEmpty`
    - 1.0 `game: WalkNodeEvaluator.checkNeighbourBlocks`
- round 1, **server tick 3.9 ms** at 6.27 s: processor 3.9, all threads stood still 0.0
    - 1.0 `game: Util.getNanos > so.glfwGetTime`
    - 1.0 `game: WalkNodeEvaluator.getPathTypeWithinMobBB`
    - 1.0 `game: ChunkAccess.getMinBuildHeight`
    - 1.0 `game: LevelChunkSection.getFluidState`
- round 1, **server tick 3.5 ms** at 7.67 s: processor 3.5, all threads stood still 0.0
    - 0.9 `game: LevelChunk.getBlockState`
    - 0.9 `game: GenerationChunkHolder.getLatestChunk`
    - 0.9 `game: Entity.collectColliders > Enum.ordinal`
    - 0.9 `game: Holder$Reference.is > Math.floorMod`
- round 1, **server tick 3.4 ms** at 17.97 s: processor 3.4, all threads stood still 0.0
    - 0.9 `game: Entity.move > .itable stub`
    - 0.9 `game: ZeroBitStorage.get > Validate.inclusiveBetween`
    - 0.9 `game: Level.dimensionType`
    - 0.9 `game: Util.getNanos > .[vdso]`
- round 1, **server tick 3.4 ms** at 13.27 s: processor 3.4, all threads stood still 0.0
    - 0.9 `game: ChunkPos$1.tryAdvance > .itable stub`
    - 0.9 `game: ResourceLocation.equals > String.equals`
    - 0.9 `game: Holder$Reference.is > ImmutableCollections$SetN.probe`
    - 0.9 `game: Util.getNanos > .[vdso]`
- round 2, **frame 16.4 ms** at 20.71 s: processor 1.1, all threads stood still 15.2 (G1CollectForAllocation 15.2); before the drawing 0.2, game: after_solid_blocks 15.4; card 0.1
    - 1.1 `FrameChain.read < FrameChain.begin < DevBench.new`
- round 2, **frame 3.0 ms** at 29.98 s: processor 3.0, all threads stood still 0.0; before the drawing 2.5; card 0.1
    - 1.0 `game: LocalPlayer.aiStep > IEntityExtension.canStartSwimming`
    - 1.0 `game: Minecraft.handler$zcl000$sodium$postRender > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `game: RenderType.draw > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
- round 2, **frame 3.0 ms** at 16.97 s: processor 3.0, all threads stood still 0.0; before the drawing 2.6; card 0.1
    - 3.0 `game: Minecraft.handler$zcl000$sodium$postRender > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
- round 2, **frame 3.0 ms** at 9.58 s: processor 3.0, all threads stood still 0.0; before the drawing 2.5; card 0.2
    - 2.0 `game: Minecraft.runTick > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `game: BiomeManager.getFiddledDistance`
- round 2, **frame 3.0 ms** at 1.18 s: processor 3.0, all threads stood still 0.0; before the drawing 2.5; card 0.2
    - 2.0 `FrameQueue.begin < FrameQueue.hold < 0x000079a7d0e1c000.accept [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `game: BiomeManager.getBiome`
- round 2, **client tick 0.9 ms** at 5.23 s: processor 0.8, all threads stood still 0.0
    - 0.8 `game: LinearCongruentialGenerator.next`
- round 2, **client tick 0.8 ms** at 20.78 s: processor 0.7, all threads stood still 0.0
    - 0.7 `game: LevelReader.getChunk`
- round 2, **client tick 0.8 ms** at 19.93 s: processor 0.8, all threads stood still 0.0
    - 0.8 `game: PalettedContainer.get`
- round 2, **client tick 0.8 ms** at 19.98 s: processor 0.8, all threads stood still 0.0
    - 0.8 `game: BiomeManager.getFiddle > Math.floorMod`
- round 2, **client tick 0.8 ms** at 20.73 s: processor 0.8, all threads stood still 0.0
    - 0.8 `game: ClientChunkCache.isValidChunk`
- round 2, **server tick 4.8 ms** at 25.71 s: processor 4.8, all threads stood still 0.0
    - 1.2 `game: Brain.setMemoryInternal > HashMap.put`
    - 1.2 `game: SectionPos.blockToSectionCoord`
    - 1.2 `game: NodeEvaluator.getNode > Int2ObjectOpenHashMap.rehash`
    - 1.2 `game: LevelChunkSection.getBlockState`
- round 2, **server tick 4.5 ms** at 20.56 s: processor 4.5, all threads stood still 0.0
    - 1.1 `game: BlockBehaviour$BlockStateBase.getBlock`
    - 1.1 `game: PathTypeCache.index > HashCommon.mix`
    - 1.1 `game: ChunkPos$1.tryAdvance > Sink$ChainedReference.cancellationRequested`
    - 1.1 `game: PathFinder.findPath > HashMap.putVal`
- round 2, **server tick 4.3 ms** at 26.41 s: processor 4.3, all threads stood still 0.0
    - 1.1 `game: LivingEntity.baseTick > IdentityHashMap.get`
    - 1.1 `game: ZeroBitStorage.get > Validate.inclusiveBetween`
    - 1.1 `game: ResourceLocation.equals > String.equals`
    - 1.1 `game: Holder$Reference.is > ImmutableCollections$SetN.probe`
- round 2, **server tick 4.2 ms** at 20.26 s: processor 4.2, all threads stood still 0.0
    - 1.1 `game: PathNavigationRegion.getBlockState`
    - 1.1 `game: ResourceLocation.equals > String.equals`
    - 1.1 `game: PathfindingContext.getPathTypeFromState`
    - 1.1 `game: GateBehavior.tickOrStop > .itable stub`
- round 2, **server tick 4.0 ms** at 26.81 s: processor 4.0, all threads stood still 0.0
    - 1.0 `game: WalkNodeEvaluator.getCachedPathType > Long2ObjectOpenHashMap.find`
    - 1.0 `game: Connection.tick > 6.__write`
    - 1.0 `game: LinearPalette.valueFor`
    - 1.0 `game: PathFinder.findPath > HashMap.putVal`

</details>

<details><summary>map: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| game: after_sky | 0.01 | 0.07 | 3.0 | 0.0 | 2.0 | 197.2 | 160.0 | 0.0 | 10.4 |
| game: after_solid_blocks | 0.05 | 0.03 | 10.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 2.4 |
| game: after_entities | 0.04 | 0.27 | 14.5 | 0.0 | 14.5 | 154560.0 | 154560.0 | 0.0 | 29.3 |
| layer, gathering | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 2.1 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 2.2 |
| screen  | 0.63 | 1.20 | 139.0 | 0.0 | 150.0 | 59389.7 | 59292.0 | 0.0 | 209.1 |

| method (innermost of ours) | ms a second |
|---|---|
| render frame `Ui.panel` (ui) | 145.4 |
| render frame `Ui.slot` (ui) | 103.4 |
| render frame `MapScreen.drawSlot` (ui) | 87.7 |
| render frame `PushButton.renderWidget` (ui) | 61.9 |
| render frame `Ui.labelAt` (ui) | 59.6 |
| render frame `MapScreen.text` (ui) | 48.7 |
| render frame `WeaponView$View.draw` (models) | 48.1 |
| render frame `MapScreen.render` (ui) | 26.1 |
| render frame `MapScreen.sliders` (ui) | 21.0 |
| render frame `MapScreen.saidLines` (ui) | 9.8 |
| render frame `TilePages.flush` (ui) | 7.4 |
| render frame `MapSymbols.cross` (ui) | 5.8 |
| render frame `MapScreen.renderBackground` (ui) | 5.8 |
| render frame `TerrainTiles.render` (ui) | 5.5 |
| render frame `MapSymbols.arrow` (ui) | 4.7 |
| render frame `FrameQueue.begin` (other of ours) | 3.2 |
| render frame `Munitions.held` (strike) | 2.9 |
| render frame `MapScreen.say` (ui) | 2.1 |

| garbage | MB/s |
|---|---|
| render `Ui.labelAt` (ui): net.minecraft.network.chat.Style | 7.78 |
| render `Ui.panel` (ui): java.lang.String | 6.66 |
| render `Ui.panel` (ui): [B | 6.37 |
| render `Munitions.held` (strike): com.google.common.collect.Iterators$ArrayItr | 5.34 |
| render `Ui.labelAt` (ui): [I | 4.99 |
| render `Ui.slot` (ui): [B | 4.06 |
| render `Ui.slot` (ui): java.lang.String | 3.88 |
| render `Ui.labelAt` (ui): net.minecraft.network.chat.TextColor | 3.06 |
| render `MapScreen.drawSlot` (ui): java.lang.String | 2.77 |
| render `FrameChain.read` (the bench itself): [J | 2.74 |
| render `PushButton.renderWidget` (ui): java.lang.String | 2.73 |
| render `TerrainTiles.visible` (ui): ua.zentix.incoming.client.map.TerrainTiles$Key | 2.70 |

</details>

<details><summary>map: the longest frames and ticks, and what stood in each</summary>

- round 1, **frame 19.3 ms** at 18.64 s: processor 2.1, all threads stood still 17.1 (G1CollectForAllocation 17.1); before the drawing 0.1, screen  18.6; card 18.2
    - 2.1 `Ui.panel < MapScreen.render [GuiGraphics.innerBlit > 6.getpid]`
- round 1, **frame 4.5 ms** at 0.52 s: processor 4.5, all threads stood still 0.0; before the drawing 2.7, screen  1.3; card 0.8
    - 0.9 `game: Minecraft.handler$zcl000$sodium$postRender > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 0.9 `game: Minecraft.tick > .itable stub`
    - 0.9 `MapScreen.drawSlot < MapScreen$1.renderWidget < MapScreen.render [RenderType.draw > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 0.9 `DevBench.frame < DevHands.frame < 0x00007f112cfb3fa0.accept [.[vdso]]`
    - 0.9 `game: RenderType.draw > 6.pthread_self`
- round 1, **frame 4.2 ms** at 4.32 s: processor 4.2, all threads stood still 0.0; before the drawing 0.7, screen  3.0; card 2.8
    - 2.1 `Ui.panel < MapScreen.render [GuiGraphics.innerBlit > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `game: BiomeManager.getFiddledDistance`
    - 1.0 `MapScreen.drawSlot < MapScreen$1.renderWidget < MapScreen.render [RenderType.draw > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
- round 1, **frame 4.1 ms** at 21.07 s: processor 4.1, all threads stood still 0.0; before the drawing 2.4, screen  1.2; card 0.7
    - 2.1 `game: Minecraft.runTick > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `MapScreen.drawSlot < MapScreen$1.renderWidget < MapScreen.render [RenderType.draw > ./usr/lib/x86_64-linux-gnu/libc.so.6]`
    - 1.0 `game: AbstractTexture.bind > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
- round 1, **frame 4.1 ms** at 22.22 s: processor 4.1, all threads stood still 0.0; before the drawing 2.4, screen  1.2; card 0.7
    - 2.1 `game: Minecraft.runTick > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `game: LegacyRandomSource.next`
    - 1.0 `Ui.panel < MapScreen.render [GuiGraphics.innerBlit > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
- round 1, **client tick 0.9 ms** at 29.52 s: processor 0.9, all threads stood still 0.0
    - 0.9 `game: BiomeManager.getFiddle > Math.floorMod`
- round 1, **client tick 0.9 ms** at 0.42 s: processor 0.9, all threads stood still 0.0
    - 0.9 `game: SynchedEntityData$DataItem.getValue`
- round 1, **client tick 0.9 ms** at 0.37 s: processor 0.9, all threads stood still 0.0
- round 1, **client tick 0.8 ms** at 0.52 s: processor 0.8, all threads stood still 0.0
    - 0.8 `game: Minecraft.tick > .itable stub`
- round 1, **client tick 0.8 ms** at 0.47 s: processor 0.8, all threads stood still 0.0
    - 0.8 `game: LevelChunk.getBlockState`
- round 1, **server tick 4.9 ms** at 4.86 s: processor 4.9, all threads stood still 0.0
    - 1.0 `game: NodeEvaluator.getNode > Int2ObjectOpenHashMap.find`
    - 1.0 `game: ChunkMap.processUnloads > Long2ObjectLinkedOpenHashMap$ValueIterator.next`
    - 1.0 `game: GateBehavior.tickOrStop > Sink$ChainedReference.<init>`
    - 1.0 `game: Holder$Reference.is > ImmutableCollections$SetN.probe`
    - 1.0 `game: WalkNodeEvaluator.checkNeighbourBlocks`
- round 1, **server tick 4.8 ms** at 1.46 s: processor 4.8, all threads stood still 0.0
    - 1.0 `game: PathNavigationRegion.getBlockState`
    - 1.0 `game: SynchedEntityData$DataItem.getValue`
    - 1.0 `game: SimpleBitStorage.get`
    - 1.0 `game: WalkNodeEvaluator.findAcceptedNode`
    - 1.0 `game: GenerationChunkHolder.getGenerationRefCount > AtomicInteger.get`
- round 1, **server tick 4.0 ms** at 9.26 s: processor 4.0, all threads stood still 0.0
    - 1.0 `game: WalkNodeEvaluator.getPathTypeWithinMobBB`
    - 1.0 `game: PersistentEntitySectionManager.canPositionTick > Long2ObjectOpenHashMap.get`
    - 1.0 `game: ResourceLocation.equals > String.equals`
    - 1.0 `game: Entity.getOnPos > IBlockExtension.self`
- round 1, **server tick 4.0 ms** at 0.16 s: processor 4.0, all threads stood still 0.0
    - 1.0 `game: Holder$Reference.is > Math.floorMod`
    - 1.0 `game: ServerChunkCache.tickChunks`
    - 1.0 `game: PalettedContainer$Strategy.getIndex`
    - 1.0 `game: LevelChunk.getFluidState`
- round 1, **server tick 3.9 ms** at 14.91 s: processor 3.9, all threads stood still 0.0
    - 1.0 `game: SimpleBitStorage.get`
    - 1.0 `game: SectionPos.blockToSectionCoord`
    - 1.0 `game: Level.dimensionType`
    - 1.0 `game: Util.getNanos > ./tmp/lwjgl_root/3.3.3+5/x64/libglfw.so`
- round 2, **frame 19.3 ms** at 15.46 s: processor 2.1, all threads stood still 17.2 (G1CollectForAllocation 17.2); before the drawing 0.1, screen  18.7; card 18.2
    - 2.1 `game: VillagerProfessionLayer.getResourceLocation > .jbyte_disjoint_arraycopy`
- round 2, **frame 4.8 ms** at 25.11 s: processor 4.8, all threads stood still 0.0; before the drawing 1.8, screen  2.6; card 1.1
    - 1.9 `game: Minecraft.handler$zcl000$sodium$postRender > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `LoadedChunksTerrain$1.column < TerrainTiles.build < TerrainTiles.request [LevelChunkSection.getBlockState]`
    - 1.0 `game: Gui.render > 0x000079a7d10dd8a0.render`
    - 1.0 `WeaponView$View.draw < 0x000079a7d19eef08.accept < WeaponView.draw [ShaderInstance.setDefaultUniforms]`
- round 2, **frame 4.4 ms** at 0.20 s: processor 4.4, all threads stood still 0.0; before the drawing 0.9, screen  3.0; card 2.4
    - 2.2 `MapScreen.drawSlot < MapScreen$1.renderWidget < MapScreen.render [RenderType.draw > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.1 `Ui.panel < MapScreen.render [GuiGraphics.innerBlit > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.1 `game: LegacyRandomSource.next > AtomicLong.compareAndSet`
- round 2, **frame 4.3 ms** at 9.90 s: processor 4.3, all threads stood still 0.0; before the drawing 0.9, screen  2.9; card 2.4
    - 2.2 `MapScreen.text < MapScreen.render [RenderType.draw > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.1 `game: BiomeManager.getBiome`
    - 1.1 `Ui.panel < MapScreen.render [GuiGraphics.innerBlit > 6.getpid]`
- round 2, **frame 4.2 ms** at 25.10 s: processor 4.2, all threads stood still 0.0; before the drawing 1.8, screen  2.0; card 0.7
    - 1.1 `game: DynamicTexture.upload > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.1 `PushButton.renderWidget < MapScreen.render [GuiGraphics.innerBlit > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.1 `DustTop.canopy < DustTop.top < LoadedChunksTerrain$1.column [Holder$Reference.is > ImmutableCollections$SetN.probe]`
    - 1.1 `TerrainTiles.nextPartial < TerrainTiles.prefetchInGameThread < TerrainTiles.tick [so.SymbolTable::do_lookup]`
- round 2, **client tick 1.7 ms** at 25.10 s: processor 1.7, all threads stood still 0.0
    - 1.7 `TerrainTiles.nextPartial < TerrainTiles.prefetchInGameThread < TerrainTiles.tick [so.SymbolTable::do_lookup]`
- round 2, **client tick 0.8 ms** at 15.50 s: processor 0.8, all threads stood still 0.0
    - 0.8 `game: BiomeManager.getFiddledDistance`
- round 2, **client tick 0.8 ms** at 1.40 s: processor 0.8, all threads stood still 0.0
    - 0.8 `game: MultiPlayerGameMode.isAlwaysFlying`
- round 2, **client tick 0.8 ms** at 19.85 s: processor 0.8, all threads stood still 0.0
    - 0.8 `game: BiomeManager.getFiddledDistance`
- round 2, **client tick 0.8 ms** at 15.05 s: processor 0.8, all threads stood still 0.0
    - 0.8 `game: LinearCongruentialGenerator.next`
- round 2, **server tick 3.9 ms** at 29.29 s: processor 3.9, all threads stood still 0.0
    - 1.0 `game: PathNavigationRegion.getBlockState`
    - 1.0 `game: SectionStorage.get > Long2ObjectOpenHashMap.get`
    - 1.0 `game: WalkNodeEvaluator.getNeighbors > AbstractIndexedListIterator.hasNext`
    - 1.0 `Rooms$Smoke.at < Rooms.at < Fire.smoke [Long2ObjectOpenHashMap.get]`
- round 2, **server tick 3.8 ms** at 22.29 s: processor 3.7, all threads stood still 0.0
    - 0.9 `game: WalkNodeEvaluator.getNeighbors`
    - 0.9 `game: Connection.tick > 6.__write`
    - 0.9 `game: WalkNodeEvaluator.checkNeighbourBlocks > IBlockStateExtension.getAdjacentBlockPathType`
    - 0.9 `game: LinearPalette.valueFor`
- round 2, **server tick 3.7 ms** at 5.79 s: processor 3.7, all threads stood still 0.0
    - 2.5 `game: PalettedContainer.get`
    - 1.2 `game: WalkNodeEvaluator.getCachedPathType > Long2ObjectOpenHashMap.find`
- round 2, **server tick 3.7 ms** at 8.84 s: processor 3.7, all threads stood still 0.0
    - 1.2 `game: ChunkPos$1.tryAdvance > ReferencePipeline$3$1.accept`
    - 1.2 `game: Holder$Reference.is > ImmutableCollections$SetN.probe`
    - 1.2 `game: Holder$Reference.is`
- round 2, **server tick 3.6 ms** at 19.89 s: processor 3.6, all threads stood still 0.0
    - 1.2 `game: PathFinder.findPath`
    - 1.2 `game: ChunkAccess.getMinBuildHeight`
    - 1.2 `game: PalettedContainer.get`

</details>

<details><summary>salvo: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| game: after_sky | 0.01 | 0.09 | 3.0 | 0.0 | 2.1 | 226.6 | 160.0 | 0.0 | 27.1 |
| game: after_solid_blocks | 0.05 | 0.07 | 12.6 | 0.0 | 0.1 | 27909.0 | 298.9 | 0.0 | 4.6 |
| game: after_entities | 0.04 | 0.29 | 14.8 | 0.0 | 14.8 | 152451.5 | 152451.5 | 0.0 | 28.6 |
| ours: at after_entities | 0.00 | 0.14 | 0.8 | 0.0 | 0.8 | 65235.1 | 65235.1 | 0.0 | 29.5 |
| ours: at after_block_entities | 0.33 | 0.24 | 9.1 | 10.8 | 0.0 | 729.3 | 2671.7 | 0.0 | 8.6 |
| game: after_translucent_blocks | 0.05 | 0.03 | 0.4 | 0.0 | 0.4 | 6353.9 | 6353.9 | 0.0 | 5.9 |
| game: after_particles | 0.01 | 0.13 | 0.7 | 0.0 | 0.7 | 87308.0 | 87312.4 | 0.0 | 49.2 |
| layer, gathering | 0.00 | 0.35 | 0.0 | 0.0 | 0.1 | 843.6 | 421.8 | 0.0 | 3.5 |
| models | 0.02 | 0.09 | 40.7 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.0 |
| models, depth | 0.05 | 0.05 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 0.8 |
| heat | 0.13 | 0.04 | 1.1 | 0.0 | 1.1 | 50.8 | 50.8 | 0.0 | 0.8 |
| smoke | 2.13 | 0.56 | 1.0 | 29.8 | 1.2 | 18767.5 | 3.7 | 1.2 | 59.9 |
| probes | 0.00 | 0.02 | 0.4 | 0.0 | 0.4 | 68.8 | 68.8 | 0.0 | 0.3 |
| quads | 0.16 | 0.30 | 4.8 | 0.0 | 8.9 | 285282.6 | 195357.7 | 0.0 | 5.0 |
| bloom | 0.04 | 0.06 | 4.2 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.4 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| rest | 0.00 | 0.00 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `BrickCells.join` (smoke) | 101.8 |
| background - `GasBricks$Cells.brick` (smoke) | 72.5 |
| background - `BrickCells.lines` (smoke) | 62.2 |
| background - `CellPyramid.keep` (smoke) | 48.6 |
| render frame `GlKeep.<init>` (smoke) | 45.2 |
| background - `BrickCells.border` (smoke) | 30.4 |
| background - `Coarse.solve` (debris) | 22.3 |
| render frame `FallsShown.put` (debris) | 18.4 |
| background - `Panes.glass` (debris) | 18.1 |
| render frame `MatterGl.run` (smoke) | 17.9 |
| background - `Panes.look` (debris) | 17.7 |
| render frame `SceneDepth.update` (scene) | 15.2 |
| background - `CellPyramid.blocks` (smoke) | 14.2 |
| background - `GasUnit.border` (smoke) | 13.7 |
| background - `BrickCells.flat` (smoke) | 13.0 |
| render frame `FarModels.withAtlasBound` (models) | 13.0 |
| background - `Solids.step` (debris) | 12.7 |
| render frame `FrameCopy.depth` (scene) | 12.6 |

| garbage | MB/s |
|---|---|
| background `BrickCells$Grid.<init>` (smoke): [F | 102.78 |
| background `BrickCells.join` (smoke): [Z | 24.74 |
| background `BrickCells.border` (smoke): [I | 15.84 |
| background `BrickCells.of` (smoke): [B | 13.91 |
| render `FallsShown.draw` (debris): java.util.ArrayList$Itr | 4.14 |
| background `GasBricks$Cells.brick` (smoke): [[Lua.zentix.matter.blocks.GasUnit; | 3.52 |
| background `CellPyramid.unit` (smoke): [B | 2.38 |
| render `Country.spread` (smoke): [D | 2.35 |
| render `FrameChain.read` (the bench itself): [J | 2.26 |
| render `Country.of` (smoke): [D | 2.22 |
| render `FallsShown.draw` (debris): org.joml.Matrix3f | 1.95 |
| background `Store.doubles` (debris): [D | 1.89 |

</details>

<details><summary>salvo: the longest frames and ticks, and what stood in each</summary>

- round 1, **frame 57.0 ms** at 28.72 s: processor 16.3, all threads stood still 40.7 (G1CollectForAllocation 40.7); before the drawing 1.6, ours: at after_entities 42.8, game: after_particles 1.6, layer, gathering 1.6, smoke 5.0; card 15.6
    - 2.2 `game: ParticleEngine.render > ArrayDeque.inc`
    - 1.1 `game: GLRenderDevice$ImmediateDrawCommandList.multiDrawElementsBaseVertex > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.1 `FxQuads.tube < SmokeTubes.cut < SmokeTubes.piece`
    - 1.1 `FrameQueue.begin < FrameQueue.hold < 0x00007f112ce1c638.accept [./usr/lib/x86_64-linux-gnu/libnvidia-glsi.so.615.71.09]`
    - 1.1 `PieceMesh.face < PieceMesh.<init> < Making$Looks.mesh`
    - 1.1 `FallsShown.put < FallsShown.draw < DestructionClient.new`
    - 1.1 `Givers.aside < MatterEngine.whose < MatterEngine.act`
    - 1.1 `GameBlocks.fill < MatterWarm$Meadow.fill < MatterEngine.open [.jlong_disjoint_arraycopy]`
- round 1, **frame 56.1 ms** at 10.80 s: processor 46.5, all threads stood still 0.0; before the drawing 22.4, game: after_sky 2.4, ours: at after_entities 15.3, layer, gathering 1.1, smoke 10.1; card 20.7
    - 2.7 `Vacated$Made.heights < Vacated$Made.stands < Vacated.fit [ChunkSkyLightSources.getLowestSourceY]`
    - 2.7 `SoundFilters.open < Occlusion.open < 0x00007f112da01aa8.open [BlockGetter.traverseBlocks > so.Deoptimization::create_vframeArray]`
    - 2.7 `DustTop.canopy < DustTop.top < OurLand.top [TagKey.equals > 0x00007f112c004800.invokeSpecial]`
    - 2.7 `FrameChain.read < FrameChain.begin < DevBench.new [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 2.7 `Before.ask < Before.<init> < FallsShown.leave`
    - 2.7 `Vacated$Made.heights < Vacated$Made.make < Vacated$Made.tried [SimpleBitStorage.cellIndex]`
    - 2.7 `PieceMesh.face < PieceMesh.<init> < Making$Looks.mesh`
    - 2.7 `AnimalSilence.onPlay < 0x00007f112cfad710.accept < ClientSounds$Voice.start`
- round 1, **frame 44.2 ms** at 33.54 s: processor 11.5, all threads stood still 32.6 (G1TryInitiateConcMark 32.6); before the drawing 1.2, ours: at after_entities 1.2, layer, gathering 34.1, smoke 2.3, quads 1.1; card 42.7
    - 1.0 `MatterGl$Program.f2 < MatterPicture.draw < MatterDraw.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `GlKeep.<init> < MatterDraw.draw < Matter.draw [so.glGetIntegerv]`
    - 1.0 `FallsShown.put < FallsShown.draw < DestructionClient.new`
    - 1.0 `game: so.BarrierSetNMethod::supports_entry_barrier`
    - 1.0 `FxQuads.vertex < FxQuads.tube < SmokeTubes.cut [Unsafe.putShort]`
    - 1.0 `game: RenderType.draw > 6.getpid`
    - 1.0 `HalfPass.begin < HalfPass.draw < FxLayer.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `game: ClientLevel.addEntity`
- round 1, **frame 41.1 ms** at 40.23 s: processor 7.5, all threads stood still 33.6 (G1CollectForAllocation 33.6); before the drawing 0.2, ours: at after_entities 1.2, ours: at after_block_entities 34.2, layer, gathering 1.2; card 41.8
    - 0.9 `game: TerrainParticle.getV1`
    - 0.9 `Puffs.head < Puffs.lines < SmokeTubes.collect`
    - 0.9 `game: LevelRenderer.renderLevel > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 0.9 `Costs.end < MatterEngine.take < 0x00007f112d8a4a90.accept [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 0.9 `FallsShown.draw < DestructionClient.new < 0x00007f112cf26f18.accept [HashMap.putVal]`
    - 0.9 `HalfPass$Plan.oneTrailOnePass < HalfPass$Plan.classify < HalfPass.draw`
    - 0.9 `Flames.paint < Flames.draw < 0x00007f112cf0f5e8.accept [Arrays.sort]`
    - 0.9 `FrameCopy.depth < OwnLight.depth < OwnLight.end [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
- round 1, **frame 40.2 ms** at 11.23 s: processor 7.9, all threads stood still 32.2 (G1TryInitiateConcMark 32.2); before the drawing 0.2, layer, gathering 33.7, smoke 2.0; card 39.8
    - 1.6 `game: so.Assembler::locate_operand`
    - 1.6 `game: so.BarrierSetNMethod::supports_entry_barrier`
    - 1.6 `TubePass.upload < FxQuads.prepare < FxLayer.draw`
    - 1.6 `FallsShown.draw < DestructionClient.new < 0x00007f112cf26f18.accept`
    - 1.6 `FlightTrack.at < FlightTrack.predict < FarFlightView.collect`
- round 1, **client tick 18.0 ms** at 10.70 s: processor 16.6, all threads stood still 0.0
    - 3.3 `Ear.shot < BlastSound.arrive < BlastEffects$Timeline.arrive [so.CodeHeap::next_used]`
    - 1.1 `Envelope.biquad < Envelope.kWeight < Envelope.power`
    - 1.1 `Ear.shot < BlastSound.arrive < BlastEffects$Timeline.arrive [so.CodeHeap::search_freelist]`
    - 1.1 `FarTerrain.of < 0x00007f112d815888.at < BlastEchoes.ground [ClientChunkCache$Storage.getChunk]`
    - 1.1 `Fragments$Fragment.tick [EntitySection.getEntities > Iterators$1.hasNext]`
    - 1.1 `BlastPulse.render < BlastSound.arrive < BlastEffects$Timeline.arrive`
    - 1.1 `BlastHit.hit < BlastEffects$Timeline.tick < Effects.run [2.__tls_get_addr]`
    - 1.1 `OwnSources.create < OwnSources.effects < OwnSources.play [./tmp/lwjgl_root/3.3.3+5/x64/libopenal.so]`
- round 1, **client tick 9.7 ms** at 10.86 s: processor 7.8, all threads stood still 0.0
    - 2.6 `Mix$Blast.squares < Mix.top < Mix.settle`
    - 2.6 `EngineSound.tick`
    - 2.6 `SoundFilters.open < Occlusion.open < 0x00007f112da01aa8.open [Level.dimensionType]`
- round 1, **client tick 9.7 ms** at 10.94 s: processor 8.7, all threads stood still 0.2 (ICBufferFull 0.2)
    - 8.7 `Mix.at < 0x00007f112d805470.test < Ear.tick`
- round 1, **client tick 8.7 ms** at 28.65 s: processor 8.7, all threads stood still 0.0
    - 1.0 `game: LevelChunk.getBlockState`
    - 1.0 `game: ParticleEngine.tickParticleList > ArrayDeque.inc`
    - 1.0 `game: ParticleEngine.tickParticle`
    - 1.0 `game: Entity.getSharedFlag`
    - 1.0 `TerrainTiles$Layer.peek < TerrainTiles.column < TerrainTiles.height [Long2ObjectOpenHashMap.get]`
    - 1.0 `OpenBox.clear < BlastEffects$Clod.move [PalettedContainer.get]`
    - 1.0 `SoundFilters.open < Occlusion.open < 0x00007f112da01aa8.open [Level.getChunk]`
    - 1.0 `game: Cursor3D.<init>`
- round 1, **client tick 8.7 ms** at 10.74 s: processor 8.5, all threads stood still 0.0
    - 1.1 `Thermal$Rise.follow < Thermal$Rise.to < Thermal$Rise.at [Double.isFinite]`
    - 1.1 `Blasts.tick < 0x00007f112cea0428.accept`
    - 1.1 `Mix$Blast.power < Mix$Blast.squares < Mix.top`
    - 1.1 `Thermal$Rise.follow < Thermal$Rise.to < Thermal$Rise.at`
    - 1.1 `Puffs.tau < Puffs.life < Puffs.add`
    - 1.1 `Fragments$Fragment.move < Fragments$Fragment.tick [OffsetDoubleList.getDouble > .itable stub]`
    - 1.1 `SiteAir.wind < Thermal.after < Thermal.sigmaH`
    - 1.1 `LocalWind.factor`
- round 1, **server tick 80.9 ms** at 9.64 s: processor 50.8, all threads stood still 30.0 (G1CollectForAllocation 30.0)
    - 18.9 `game: PalettedContainer.swapPalette`
    - 6.0 `game: PalettedContainer.pack`
    - 2.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 2.0 `game: NbtOps$ListCollector.acceptAll > SingletonImmutableList.iterator`
    - 1.0 `Field.unloaded < Field.register < 0x00007f112cec7928.accept [DeferredHolder.bind]`
    - 1.0 `game: ChunkPos$1.tryAdvance > .itable stub`
    - 1.0 `game: ResourceLocation.toString > .jbyte_arraycopy`
    - 1.0 `game: PalettedContainer.codec`
- round 1, **server tick 53.3 ms** at 9.58 s: processor 53.3, all threads stood still 0.0
    - 18.1 `game: PalettedContainer.swapPalette`
    - 8.0 `game: PalettedContainer.pack`
    - 3.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 2.0 `game: ChunkSerializer.write > 0x00007f112d4bf228.apply`
    - 1.0 `game: ChunkMap.saveChunkIfNeeded > Long2LongOpenHashMap.getOrDefault`
    - 1.0 `game: PalettedContainer.codec`
    - 1.0 `game: NbtOps$ListCollector.acceptAll > .itable stub`
    - 1.0 `game: NbtOps$NbtRecordBuilder.build`
- round 1, **server tick 52.6 ms** at 45.28 s: processor 52.6, all threads stood still 0.0
    - 13.9 `game: PalettedContainer.swapPalette`
    - 8.9 `game: PalettedContainer.pack`
    - 2.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 2.0 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
    - 2.0 `game: ChunkSerializer.write > .itable stub`
    - 2.0 `game: ChunkSerializer.write > RecordBuilder$AbstractBuilder.build`
    - 1.0 `game: SimpleBitStorage.<init>`
    - 1.0 `game: HashMapPalette.getEntries > Iterators$5.computeNext`
- round 1, **server tick 49.9 ms** at 9.74 s: processor 49.8, all threads stood still 0.0
    - 15.3 `game: PalettedContainer.swapPalette`
    - 7.1 `game: PalettedContainer.pack`
    - 2.0 `game: StateHolder.codec > CompressorHolder.<init>`
    - 1.0 `TerrainSurvey$Known.remove < TerrainSurvey.forget < TerrainSurvey.invalidate [Long2ObjectLinkedOpenHashMap.remove]`
    - 1.0 `game: PalettedContainer.codec`
    - 1.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.0 `game: Mob.isPersistenceRequired`
    - 1.0 `game: CompoundTag.put > HashMap.resize`
- round 1, **server tick 47.5 ms** at 11.24 s: processor 15.4, all threads stood still 32.2 (G1TryInitiateConcMark 32.2)
    - 3.1 `game: so.CodeHeap::find_blob`
    - 1.5 `game: ChunkMap.processUnloads > Long2ObjectLinkedOpenHashMap$MapIterator.nextEntry`
    - 1.5 `game: SectionStorage.get > Long2ObjectOpenHashMap.get`
    - 1.5 `game: ZeroBitStorage.get > Validate.inclusiveBetween`
    - 1.5 `game: Holder$Reference.is > Math.floorMod`
    - 1.5 `game: PathTypeCache.compute`
    - 1.5 `game: so.BarrierSetNMethod::nmethod_stub_entry_barrier`
    - 1.5 `game: BlockCollisions.computeNext > .nmethod_entry_barrier`
- round 2, **frame 49.8 ms** at 14.29 s: processor 43.8, all threads stood still 0.2 (ICBufferFull 0.2); before the drawing 15.4, game: after_sky 5.8, game: after_solid_blocks 1.3, ours: at after_entities 13.6, game: after_particles 1.2, layer, gathering 1.2, smoke 7.6; card 32.3
    - 2.9 `PieceMesh.corner < PieceMesh.face < PieceMesh.<init>`
    - 2.9 `Vacated$Made.heights < Vacated$Made.make < Vacated$Made.tried`
    - 2.9 `FallsShown.put < FallsShown.draw < DestructionClient.new`
    - 1.5 `MatterStream.image < OpenAir.send < OpenAir.load [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.5 `game: SkyLightEngine.propagateDecrease`
    - 1.5 `MatterGl$Watch.mark < MatterGl.mark < MatterEngine.agree`
    - 1.5 `FallsShown.meshes < FallsShown.draw < DestructionClient.new`
    - 1.5 `FallsShown.place < FallsShown.draw < DestructionClient.new`
- round 2, **frame 44.8 ms** at 38.55 s: processor 5.6, all threads stood still 39.2 (G1CollectForAllocation 39.2); before the drawing 0.4, ours: at after_entities 39.8, layer, gathering 1.0; card 5.8
    - 1.1 `game: MultiBufferSource$BufferSource.endBatch > HashMap.hash`
    - 1.1 `game: BlockLightEngine.getEmission`
    - 1.1 `HalfPass.flush < HalfPass.draw < FxLayer.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.1 `Puffs.head < Puffs.lines < SmokeTubes.collect [.libmLog]`
    - 1.1 `OpenAir.update < OpenAir.around < WorldLight.near [DataLayerStorageMap.getLayer]`
- round 2, **frame 41.8 ms** at 45.46 s: processor 4.9, all threads stood still 36.9 (G1CollectForAllocation 36.9); before the drawing 0.2, ours: at after_entities 37.8; card 5.3
    - 1.0 `FxQuads.screen < HalfPass.draw < FxLayer.draw [Math.fma]`
    - 1.0 `SceneDepth.update < FxLayer.draw < FxLayer.render [VertexBuffer.uploadVertexBuffer]`
    - 1.0 `game: LevelRenderer.renderLevel > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `FallsShown.draw < DestructionClient.new < 0x000079a7d0f233b0.accept [ShaderInstance.apply > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `Thermal$Rise.at < Thermal.height < Fireball.height`
- round 2, **frame 39.8 ms** at 51.12 s: processor 4.8, all threads stood still 34.9 (G1TryInitiateConcMark 34.9); before the drawing 0.2, quads 35.8; card 38.4
    - 1.0 `FxQuads.quad < FxQuads.tube < SmokeTubes.cut`
    - 1.0 `MatterLay.lay < MatterDraw.draw < Matter.draw [so.glGetIntegerv]`
    - 1.0 `FrameQueue.begin < FrameQueue.hold < 0x000079a7d0e1c000.accept [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `game: so.nmethod::oops_do`
    - 1.0 `Flow.draw < Flames.paint < Flames.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
- round 2, **frame 38.8 ms** at 31.62 s: processor 10.4, all threads stood still 28.4 (G1TryInitiateConcMark 28.4); before the drawing 0.2, game: after_entities 29.6, ours: at after_entities 1.2, game: after_particles 1.3, layer, gathering 1.2, smoke 1.7; card 9.2
    - 0.9 `game: .flush_icache_stub`
    - 0.9 `FallsShown.put < FallsShown.draw < DestructionClient.new`
    - 0.9 `OpenAir.update < OpenAir.around < WorldLight.near`
    - 0.9 `game: ModelPart.compile > Iterators$ArrayItr.<init>`
    - 0.9 `0x000079a7d18d0000.accept`
    - 0.9 `game: Villager.getTypeName`
    - 0.9 `HeatPass.quads < HeatPass.draw < FxLayer.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 0.9 `game: so.G1SATBMarkQueueSet::filter`
- round 2, **client tick 22.9 ms** at 14.25 s: processor 19.6, all threads stood still 0.0
    - 2.8 `Ear.shot < BlastSound.arrive < BlastEffects$Timeline.arrive [so.CodeHeap::next_used]`
    - 2.8 `BlastPulse.render < BlastSound.arrive < BlastEffects$Timeline.arrive`
    - 1.4 `Envelope.biquad < Envelope.kWeight < Envelope.power`
    - 1.4 `OwnSources.play < BlastSound.arrive < BlastEffects$Timeline.arrive [6.pthread_cond_broadcast]`
    - 1.4 `Mix$Blast.power < Mix$Blast.squares < Mix.top`
    - 1.4 `BlastVoices.admit < Ear.play < BlastSound.arrive [so.HandleMark::~HandleMark]`
    - 1.4 `FarTerrain.of < 0x000079a7d186d800.at < BlastEchoes.ground [ChunkAccess.getHeight]`
    - 1.4 `OwnSources.create < OwnSources.effects < OwnSources.play [./tmp/lwjgl_root/3.3.3+5/x64/libopenal.so]`
- round 2, **client tick 13.7 ms** at 14.10 s: processor 13.4, all threads stood still 0.0
    - 5.6 `OpenBox.clear < BlastEffects$Clod.move`
    - 1.1 `Propagation.level < Emission.heard < EngineSound$Layer.tone [.libmPow]`
    - 1.1 `BlastEffects$Clod.move [.I2C/C2I adapters]`
    - 1.1 `game: FluidState.getType`
    - 1.1 `Fragments.craftNear < BlastEffects$Clod.move`
    - 1.1 `OpenBox.clear < FxParticle.open < FxParticle.ahead`
    - 1.1 `Fragments.craftNear < BlastEffects$Clod.move [so.vframeStream::vframeStream]`
    - 1.1 `game: Particle.tick`
- round 2, **client tick 8.4 ms** at 14.36 s: processor 8.0, all threads stood still 0.0
    - 1.3 `BlastEffects$Clod.move [Particle.setLocationFromBoundingbox]`
    - 1.3 `FarthestPool.purge < Fragments.tick < IncomingClient.tick [.itable stub]`
    - 1.3 `game: ClientLevel.animateTick`
    - 1.3 `Mix$Layer.at < Mix$Layer.played < Mix$Blast.power [Math.floor]`
    - 1.3 `FlightTracks.tick < IncomingClient.tick < 0x000079a7d0fa8fb8.accept [Iterators$1.hasNext]`
    - 1.3 `OwnSources.play < BlastEchoes.tick < 0x000079a7d1a426b0.play [so.Copy::fill_to_memory_atomic]`
- round 2, **client tick 8.4 ms** at 41.99 s: processor 8.3, all threads stood still 0.0
    - 0.9 `BlastEffects$Clod.move [LevelReader.getMinBuildHeight]`
    - 0.9 `FarFlightView.blocked < FarBlasts.clear < FarBlasts.tick [LevelChunk.getFluidState]`
    - 0.9 `OpenBox.clear < BlastEffects$Clod.move [PalettedContainer$Strategy.getIndex]`
    - 0.9 `game: BiomeManager.getFiddledDistance`
    - 0.9 `NukeAsh.leaves < NukeAsh.tick < NukePall.tick`
    - 0.9 `Fragments$Fragment.move < Fragments$Fragment.tick [OffsetDoubleList.size > .itable stub]`
    - 0.9 `game: BubbleColumnAmbientSoundHandler.tick > AbstractPipeline.wrapAndCopyInto`
    - 0.9 `game: OffsetDoubleList.getDouble`
- round 2, **client tick 8.3 ms** at 42.30 s: processor 8.2, all threads stood still 0.0
    - 1.0 `Fragments$Fragment.move < Fragments$Fragment.tick [Direction$Axis$3.choose]`
    - 1.0 `Fragments$Fragment.move < Fragments$Fragment.tick [BitSetDiscreteVoxelShape.isEmpty > BitSet.isEmpty]`
    - 1.0 `OpenBox.clear < BlastEffects$Clod.move [PalettedContainer.get]`
    - 1.0 `game: ParticleEngine.makeParticle > HashMap$TreeNode.find`
    - 1.0 `SoundFilters.open < Occlusion.open < 0x000079a7d1a16420.open [Level.getChunk]`
    - 1.0 `game: Shapes.create`
    - 1.0 `BlastEffects$Clod.move [ClientChunkCache$Storage.inRange]`
    - 1.0 `FarTerrain.of < 0x000079a7d186d800.at < Sightline.trace [ChunkAccess.getHeight]`
- round 2, **server tick 52.7 ms** at 9.94 s: processor 52.7, all threads stood still 0.0
    - 30.0 `game: PalettedContainer.swapPalette`
    - 9.3 `game: PalettedContainer.pack`
    - 1.0 `game: ListTag.addTag > ArrayList.grow`
    - 1.0 `game: RegistryAccess$ImmutableRegistryAccess.registry > Optional.isEmpty`
    - 1.0 `game: Mob.isPersistenceRequired`
    - 1.0 `game: ChunkSerializer.write > DataResult$Instance.ap2`
    - 1.0 `game: ProcessorMailbox.registerForExecution > 6.pthread_cond_signal`
    - 1.0 `game: StringTag.getId`
- round 2, **server tick 52.4 ms** at 10.04 s: processor 18.6, all threads stood still 33.9 (G1CollectForAllocation 33.9)
    - 6.8 `game: PalettedContainer.swapPalette`
    - 2.9 `game: ChunkSerializer.write > .itable stub`
    - 1.0 `game: ServerChunkCache.tickChunks > ArrayList.<init>`
    - 1.0 `game: ChunkSerializer.write > DataResult.unbox`
    - 1.0 `game: so.VMMethod::id`
    - 1.0 `game: ChunkHolder.getTicketLevel`
    - 1.0 `game: GenerationChunkHolder.getGenerationRefCount > AtomicInteger.get`
    - 1.0 `game: PalettedContainer.pack`
- round 2, **server tick 51.9 ms** at 69.94 s: processor 51.9, all threads stood still 0.0
    - 26.9 `game: PalettedContainer.swapPalette`
    - 3.0 `game: SimpleBitStorage.<init>`
    - 3.0 `game: PalettedContainer.pack`
    - 2.0 `game: NbtOps$ListCollector.acceptAll > Iterators$9.hasNext`
    - 2.0 `game: SimpleBitStorage.unpack`
    - 1.0 `game: ProcessorMailbox.canBeScheduled`
    - 1.0 `Field.unloaded < Field.register < 0x000079a7d0ec0630.accept`
    - 1.0 `game: StrictQueue$FixedPriorityQueue.push > ConcurrentLinkedQueue.offer`
- round 2, **server tick 50.0 ms** at 10.09 s: processor 50.0, all threads stood still 0.0
    - 23.0 `game: PalettedContainer.swapPalette`
    - 7.0 `game: PalettedContainer.pack`
    - 1.0 `game: ThreadingDetector.checkAndLock > AbstractQueuedSynchronizer.compareAndSetState`
    - 1.0 `game: ByteTag.valueOf`
    - 1.0 `game: CompoundTag.<init>`
    - 1.0 `game: CrudeIncrementalIntIdentityHashBiMap.<init>`
    - 1.0 `game: ChunkSerializer.write`
    - 1.0 `FlightController.trackYaw < FlightController.steerYaw < Autopilot.steer`
- round 2, **server tick 47.5 ms** at 9.99 s: processor 47.5, all threads stood still 0.0
    - 19.2 `game: PalettedContainer.swapPalette`
    - 5.1 `game: PalettedContainer.pack`
    - 3.0 `game: ChunkSerializer.write`
    - 2.0 `AreaLoader.drainReleases < AreaLoader.tick < StrikeWorld.onLevelTick [ChunkMap$DistanceManager.isChunkToRemove > LongOpenHashSet.contains]`
    - 1.0 `game: ExtraCodecs$4.toString > Object.toString`
    - 1.0 `game: SimpleBitStorage.<init>`
    - 1.0 `game: EntitySection.getEntities`
    - 1.0 `game: MappedRegistry.wrapAsHolder > IdentityHashMap.get`

</details>

<details><summary>raid: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| game: after_sky | 0.01 | 0.08 | 3.0 | 0.0 | 2.1 | 217.4 | 160.0 | 0.0 | 19.8 |
| game: after_solid_blocks | 0.04 | 0.05 | 13.2 | 0.0 | 0.1 | 12624.0 | 238.3 | 0.0 | 3.5 |
| game: after_entities | 0.06 | 0.38 | 18.2 | 0.0 | 19.0 | 245302.8 | 245302.8 | 0.0 | 35.7 |
| ours: at after_entities | 0.00 | 0.05 | 0.6 | 0.0 | 0.6 | 19379.8 | 19379.8 | 0.0 | 9.1 |
| ours: at after_block_entities | 0.27 | 0.20 | 9.6 | 10.7 | 0.0 | 752.1 | 1956.6 | 0.0 | 8.8 |
| game: after_translucent_blocks | 0.03 | 0.02 | 0.3 | 0.0 | 0.3 | 1795.5 | 1795.5 | 0.0 | 2.3 |
| game: after_particles | 0.01 | 0.12 | 0.6 | 0.0 | 0.6 | 92218.3 | 92219.5 | 0.0 | 49.2 |
| layer, gathering | 0.00 | 0.46 | 0.0 | 0.0 | 0.1 | 292.6 | 146.3 | 0.0 | 3.4 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| rest | 0.00 | 0.00 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |
| models | 0.03 | 0.08 | 25.3 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.8 |
| models, depth | 0.04 | 0.05 | 0.9 | 0.0 | 0.9 | 44.3 | 44.3 | 0.0 | 0.7 |
| heat | 0.11 | 0.05 | 1.7 | 0.0 | 1.7 | 106.1 | 106.1 | 0.0 | 1.2 |
| smoke | 1.70 | 0.45 | 0.9 | 23.2 | 0.7 | 9918.5 | 7204.7 | 1.1 | 54.7 |
| probes | 0.01 | 0.03 | 0.6 | 0.0 | 0.6 | 156.2 | 156.2 | 0.0 | 0.5 |
| quads | 0.11 | 0.26 | 3.5 | 0.0 | 6.9 | 325760.3 | 226944.5 | 0.0 | 3.9 |
| bloom | 0.07 | 0.11 | 8.4 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.9 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `BrickCells.join` (smoke) | 82.4 |
| background - `GasBricks$Cells.brick` (smoke) | 66.8 |
| background - `BrickCells.lines` (smoke) | 46.8 |
| render frame `GlKeep.<init>` (smoke) | 45.6 |
| background - `CellPyramid.keep` (smoke) | 32.6 |
| background - `BrickCells.border` (smoke) | 20.3 |
| render frame `FxBloom.pass` (fx-passes) | 20.0 |
| render frame `MatterGl.run` (smoke) | 16.5 |
| render frame `FarModels.withAtlasBound` (models) | 14.7 |
| render frame `SceneDepth.update` (scene) | 14.1 |
| background - `Coarse.solve` (debris) | 13.6 |
| render frame `OwnShader.apply` (scene) | 13.3 |
| render frame `SmokeTubes.square` (smoke) | 13.2 |
| render frame `QuadMesh.draw` (models) | 12.8 |
| render frame `FxQuads.screen` (fx-passes) | 12.0 |
| render frame `FrameCopy.depth` (scene) | 11.1 |
| render frame `Flow.draw` (fire) | 10.9 |
| background - `BrickCells.flat` (smoke) | 10.8 |

| garbage | MB/s |
|---|---|
| background `BrickCells$Grid.<init>` (smoke): [F | 81.90 |
| background `BrickCells.join` (smoke): [Z | 23.32 |
| background `BrickCells.border` (smoke): [I | 11.51 |
| background `BrickCells.of` (smoke): [B | 11.29 |
| background `GasBricks$Cells.brick` (smoke): [[Lua.zentix.matter.blocks.GasUnit; | 3.21 |
| render `Country.of` (smoke): [D | 3.21 |
| render `Country.spread` (smoke): [D | 3.10 |
| render `FrameChain.read` (the bench itself): [J | 1.89 |
| render `OpenAir.update` (scene): net.minecraft.core.SectionPos | 1.40 |
| background `CellPyramid.unit` (smoke): [B | 1.38 |
| render `FallsShown.draw` (debris): java.util.ArrayList$Itr | 1.21 |
| background `CellPyramid.border` (smoke): [S | 0.84 |

</details>

<details><summary>raid: the longest frames and ticks, and what stood in each</summary>

- round 1, **frame 41.5 ms** at 55.06 s: processor 4.8, all threads stood still 36.7 (G1CollectForAllocation 36.7); before the drawing 0.2, game: after_particles 38.2; card 41.3
    - 1.0 `FxBloom.draw < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `game: ClientChunkCache$Storage.getIndex > Math.floorMod`
    - 1.0 `game: ShaderInstance.apply > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `GlKeep.<init> < MatterDraw.draw < Matter.draw [6.getpid]`
    - 1.0 `FrameChain.mark < DevBench.new < 0x00007f112d8d0800.accept [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
- round 1, **frame 40.2 ms** at 81.89 s: processor 6.7, all threads stood still 33.4 (G1CollectForAllocation 33.4); before the drawing 1.7, layer, gathering 34.8; card 39.6
    - 1.1 `OpenAir.load < OpenAir.update < OpenAir.around [.vectorizedMismatch]`
    - 1.1 `OwnShader.clear < HalfPass.flush < HalfPass.draw [ShaderInstance.clear > ./usr/lib/x86_64-linux-gnu/libGLdispatch.so.0.0.0]`
    - 1.1 `FarFlightView.collect < FarRenderer.collect < FxLayer.draw`
    - 1.1 `game: SkyLightSectionStorage.getLightValue > Long2IntOpenHashMap.get`
    - 1.1 `game: PalettedContainer.get`
    - 1.1 `OpenBox.clear < BlastEffects$Clod.move [SimpleBitStorage.cellIndex]`
- round 1, **frame 38.4 ms** at 44.06 s: processor 5.3, all threads stood still 33.0 (G1TryInitiateConcMark 33.0); before the drawing 0.4, layer, gathering 33.8, smoke 1.6; card 3.1
    - 1.1 `FxBloom.pass < FxBloom.halo < FxBloom.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.1 `FarFlightView.mass < FarFlightView.law < FarFlightView.collectTrails`
    - 1.1 `MatterEngine.buffers < MatterEngine.take < 0x00007f112d8a4a90.accept [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.1 `game: so.G1SATBMarkQueueSet::filter`
    - 1.1 `OwnShader.apply < FarModels.draw < FarModels.new [ShaderInstance.apply > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
- round 1, **frame 38.1 ms** at 49.33 s: processor 4.7, all threads stood still 33.4 (G1CollectForAllocation 33.4); before the drawing 0.2, game: after_particles 1.0, smoke 34.5; card 37.2
    - 0.9 `Fragments$Fragment.vertex < Fragments$Fragment.render [ByteBufferBuilder.reserve]`
    - 0.9 `FarFlightView.way < FarFlightView.curve < FarFlightView.finishRuns`
    - 0.9 `game: RenderType.draw > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 0.9 `FxQuads.prepare < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 0.9 `game: so.StackWalker::walkVM`
- round 1, **frame 34.9 ms** at 65.32 s: processor 9.3, all threads stood still 25.6 (G1CollectForAllocation 25.6); before the drawing 0.5, layer, gathering 26.6, smoke 5.0; card 34.6
    - 2.3 `Country.spread < Country.of < Waves.lay`
    - 1.2 `Country.lifted < Country.of < Waves.lay`
    - 1.2 `MatterPicture.over < MatterPicture.tiles < MatterPicture.draw [./usr/lib/x86_64-linux-gnu/libnvidia-glsi.so.615.71.09]`
    - 1.2 `SceneDepth.update < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.2 `game: SingleQuadParticle.sodium$emitVertices`
    - 1.2 `game: RenderType.draw > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.2 `Front.mix < Front.lifted < Waves.patch`
- round 1, **client tick 8.6 ms** at 48.74 s: processor 8.6, all threads stood still 0.0
    - 1.1 `BlastEffects$Clod.move [BlockCollisions.computeNext]`
    - 1.1 `Fragments$Fragment.tick [Cursor3D.advance]`
    - 1.1 `Fragments.craftNear < BlastEffects$Clod.move [HashCommon.mix]`
    - 1.1 `BlastEffects$Clod.move [DiscreteVoxelShape.getSize]`
    - 1.1 `Room.hit < Room.way < 0x00007f112da1ea98.to [0x00007f112d7f5000.apply]`
    - 1.1 `BlastEffects$Clod.move [BitSetDiscreteVoxelShape.isEmpty > BitSet.isEmpty]`
    - 1.1 `game: ClientChunkCache$Storage.getIndex > Math.floorMod`
    - 1.1 `BlastEffects$Clod.move [PalettedContainer.get]`
- round 1, **client tick 7.0 ms** at 48.79 s: processor 7.0, all threads stood still 0.0
    - 1.0 `Envelope.biquad < Envelope.kWeight < Envelope.power`
    - 1.0 `BlastEffects$Clod.move [SimpleBitStorage.cellIndex]`
    - 1.0 `BlastEffects$Clod.move [Direction$Axis$3.choose]`
    - 1.0 `OpenBox.clear < BlastEffects$Clod.move [LinearPalette.valueFor]`
    - 1.0 `game: OffsetDoubleList.getDouble > .itable stub`
    - 1.0 `Fragments$Fragment.move < Fragments$Fragment.tick [Cursor3D.advance]`
    - 1.0 `game: Minecraft.tick > EventBus.post`
- round 1, **client tick 6.5 ms** at 51.89 s: processor 6.5, all threads stood still 0.0
    - 0.9 `VoiceBudget.select < ClientSounds.budget < ClientSounds.tick`
    - 0.9 `SoundFilters.open < Occlusion.open < 0x00007f112da01aa8.open [LevelReader.getChunk]`
    - 0.9 `BlastEffects$Clod.move [LevelReader.getMinBuildHeight]`
    - 0.9 `BlastEffects$Clod.move`
    - 0.9 `BlastEffects$Clod.move [Mth.binarySearch]`
    - 0.9 `BlastEffects$Clod.move [OffsetDoubleList.getDouble > .itable stub]`
    - 0.9 `BlastEffects$Clod.move [AABB.<init>]`
- round 1, **client tick 6.3 ms** at 51.84 s: processor 6.3, all threads stood still 0.0
    - 2.1 `BlastEffects$Clod.move [OffsetDoubleList.getDouble > .itable stub]`
    - 1.1 `game: Biome.getModifiedSpecialEffects > ModifiableBiomeInfo$BiomeInfo.effects`
    - 1.1 `Fragments$Fragment.move < Fragments$Fragment.tick [ChunkAccess.getMinBuildHeight > .itable stub]`
    - 1.1 `OpenBox.clear < BlastEffects$Clod.move [SimpleBitStorage.get]`
    - 1.1 `BlastEffects$Clod.move [OffsetDoubleList.size > .itable stub]`
- round 1, **client tick 6.2 ms** at 50.74 s: processor 6.2, all threads stood still 0.0
    - 1.0 `BlastEffects$Clod.move [CubePointRange.getDouble]`
    - 1.0 `game: Cursor3D.getNextType`
    - 1.0 `game: SoundEngine.tickNonPaused > HashMap.getNode`
    - 1.0 `OpenBox.clear < BlastEffects$Clod.move [ChunkAccess.getOrCreateHeightmapUnprimed]`
    - 1.0 `OpenBox.clear < BlastEffects$Clod.move [LevelChunkSection.getBlockState]`
    - 1.0 `BlastEffects$Clod.move [OffsetDoubleList.size > .itable stub]`
- round 1, **server tick 54.5 ms** at 49.01 s: processor 54.5, all threads stood still 0.0
    - 19.8 `game: PalettedContainer.swapPalette`
    - 4.0 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
    - 4.0 `game: PalettedContainer.pack`
    - 2.0 `game: Mth.ceillog2`
    - 1.0 `game: ChunkMap.isExistingChunkFull > Long2ByteOpenHashMap.get`
    - 1.0 `game: SimpleBitStorage.<init>`
    - 1.0 `game: ChunkMap.handler$zbf000$incoming$oneAnyway > AbstractLongCollection.toLongArray`
    - 1.0 `game: ChunkSerializer.write > PrimitiveCodec.encode`
- round 1, **server tick 54.1 ms** at 49.21 s: processor 54.0, all threads stood still 0.1 (Cleanup 0.1)
    - 23.3 `game: PalettedContainer.swapPalette`
    - 5.3 `game: PalettedContainer.pack`
    - 2.1 `game: SimpleBitStorage.unpack`
    - 1.1 `game: SimpleBitStorage.<init>`
    - 1.1 `game: ServerChunkCache.tickChunks > ArrayList.<init>`
    - 1.1 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.1 `TerrainSurvey.get < TerrainSurvey.onChunkUnload < 0x00007f112cf82200.accept [DeferredHolder.value]`
    - 1.1 `game: ChunkSerializer.write > MapCodec$MapCodecCodec.encode`
- round 1, **server tick 53.1 ms** at 92.36 s: processor 53.1, all threads stood still 0.0
    - 23.0 `game: PalettedContainer.swapPalette`
    - 5.0 `game: PalettedContainer.pack`
    - 3.0 `game: ProcessorMailbox.registerForExecution > 6.pthread_cond_signal`
    - 3.0 `game: ChunkSerializer.write > .itable stub`
    - 2.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.0 `game: ThreadingDetector.checkAndLock > AbstractQueuedSynchronizer.compareAndSetState`
    - 1.0 `game: LightEngine.getDataLayerData`
    - 1.0 `FlightController.lineDive < MissileAutopilot.fly < MissileForecast.of [.libmCos]`
- round 1, **server tick 53.0 ms** at 159.41 s: processor 52.9, all threads stood still 0.1 (Cleanup 0.1)
    - 25.9 `game: PalettedContainer.swapPalette`
    - 2.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 2.0 `game: ProcessorMailbox.registerForExecution > 6.pthread_cond_signal`
    - 2.0 `game: ./root/incoming/mod/run/client/config/spark/tmp-client/spark-14928b4673d7f-libasyncProfiler.so.tmp (deleted)`
    - 1.0 `game: PalettedContainer.codec`
    - 1.0 `Terrain.inMemory < TerrainSurvey.view < Terrain$LevelColumn.surveyed [GenerationChunkHolder.getChunkIfPresentUnchecked]`
    - 1.0 `game: ChunkSerializer.write > PrimitiveCodec.encode`
    - 1.0 `game: GenerationChunkHolder.getGenerationRefCount`
- round 1, **server tick 52.6 ms** at 36.81 s: processor 52.6, all threads stood still 0.0
    - 19.8 `game: PalettedContainer.swapPalette`
    - 6.9 `game: PalettedContainer.pack`
    - 2.0 `game: ChunkSerializer.write > .itable stub`
    - 2.0 `game: ListTag.updateType > .itable stub`
    - 1.0 `game: BitRandomSource.nextInt`
    - 1.0 `game: SectionStorage.get > Long2ObjectOpenHashMap.get`
    - 1.0 `game: NbtOps$ListCollector.acceptAll > .itable stub`
    - 1.0 `game: LevelLightEngine.getLayerListener`
- round 2, **frame 48.5 ms** at 50.69 s: processor 9.0, all threads stood still 39.6 (G1CollectForAllocation 39.6); before the drawing 3.6, game: after_particles 40.9; card 46.4
    - 1.1 `SoundFilters.open < Occlusion.open < 0x000079a7d1a16420.open [SectionPos.blockToSectionCoord]`
    - 1.1 `MatterGl.run < MatterPicture.over < MatterPicture.shine [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.1 `OpenBox.clear < BlastEffects$Clod.move`
    - 1.1 `game: DataLayer.get`
    - 1.1 `FrameCopy.depth < OwnLight.depth < OwnLight.begin [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.1 `FarModels.withAtlasBound < FarModels.render < FarRenderer.renderModels [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.1 `OpenBox.clear < BlastEffects$Clod.move [ChunkAccess.getMinBuildHeight]`
    - 1.1 `game: Minecraft.runTick > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
- round 2, **frame 43.1 ms** at 46.03 s: processor 4.6, all threads stood still 38.5 (G1CollectForAllocation 38.5); before the drawing 0.2, game: after_entities 39.2; card 5.1
    - 1.1 `HalfPass.flush < HalfPass.draw < FxLayer.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.1 `FxParticle.reach < FxPool.collect < FxLayer.draw`
    - 1.1 `GlKeep.<init> < Flames.draw < 0x000079a7d0f074e0.accept [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.1 `GlKeep.<init> < MatterDraw.draw < Matter.draw [6.getpid]`
- round 2, **frame 42.0 ms** at 55.79 s: processor 8.7, all threads stood still 33.3 (G1CollectForAllocation 33.3); before the drawing 0.1, game: after_particles 1.0, heat 33.4, smoke 5.0; card 41.3
    - 1.0 `MatterGl$Watch.frames < MatterCalls.card < MatterDraw.draw [MemoryUtil.memSet]`
    - 1.0 `game: MatrixHelper.rotateZYX > Matrix4f.rotateZYX`
    - 1.0 `MatterCalls.card < 0x000079a7d1987318.accept < MatterDraw.draw [.itable stub]`
    - 1.0 `game: SimpleBitStorage.get`
    - 1.0 `Touch.reaches < Touch.take < Touch.reach [FdLibm$Hypot.compute]`
    - 1.0 `FarFlightView.way < FarFlightView.curve < FarFlightView.finishRuns [FdLibm$Acos.compute]`
    - 1.0 `FxQuads.screen < HalfPass.draw < FxLayer.draw [Unsafe.getFloat]`
    - 1.0 `MatterGl$Watch.frames < MatterCalls.card < MatterDraw.draw [String.equals]`
- round 2, **frame 40.4 ms** at 134.30 s: processor 9.4, all threads stood still 31.1 (G1CollectForAllocation 31.1); before the drawing 0.3, ours: at after_block_entities 32.7, layer, gathering 1.2, smoke 4.3; card 40.2
    - 1.0 `Country.settled < Country.summits < Country.of`
    - 1.0 `MatterPicture.draw < MatterDraw.draw < Matter.draw [./usr/lib/x86_64-linux-gnu/libEGL_nvidia.so.615.71.09]`
    - 1.0 `Flow.read < Flow.apart < Flow.draw [09.__tls_get_addr@plt]`
    - 1.0 `FarFlightView.collectTrails < FarFlightView.collect < FarRenderer.collect`
    - 1.0 `game: ChunkJobQueue.add > 6.pthread_cond_signal`
    - 1.0 `Country.spread < Country.of < Waves.lay`
    - 1.0 `GameBlocks.frame < Matter.advance < MatterDraw.draw [.itable stub]`
    - 1.0 `Flow.dispatch < Flow.run < Flow.step [./usr/lib/x86_64-linux-gnu/libnvidia-glsi.so.615.71.09]`
- round 2, **frame 37.1 ms** at 82.67 s: processor 5.4, all threads stood still 31.7 (G1CollectForAllocation 31.7); before the drawing 0.2, game: after_translucent_blocks 32.1, layer, gathering 1.2; card 36.1
    - 0.9 `HeatPass.draw < FxLayer.draw < FxLayer.render`
    - 0.9 `Flight.go < Shown.go < FallsShown.go [Math.invsqrt]`
    - 0.9 `FrameCopy.depth < OwnLight.depth < OwnLight.begin [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 0.9 `game: ParticleEngine.render > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 0.9 `FxQuads.prepare < FxLayer.draw < FxLayer.render [.jlong_disjoint_arraycopy]`
    - 0.9 `SmokeTubes.cut < SmokeTubes.piece < SmokeTubes$Thin.line`
- round 2, **client tick 28.9 ms** at 76.48 s: processor 1.8, all threads stood still 27.1 (G1CollectForAllocation 27.1)
    - 1.8 `game: 0x000079a7d1869168.accept`
- round 2, **client tick 6.4 ms** at 66.28 s: processor 2.1, all threads stood still 4.0 (Cleanup 4.0)
    - 0.7 `game: LegacyRandomSource.next > AtomicLong.compareAndSet`
    - 0.7 `game: SpriteContents$InterpolationData.uploadInterpolatedFrame > Unsafe.getInt`
    - 0.7 `Propagation.ground < Propagation.level < Emission.heard [.libmExp]`
- round 2, **client tick 6.2 ms** at 124.69 s: processor 6.1, all threads stood still 0.0
    - 1.2 `BlastPulse.render < BlastSound.arrive < BlastEffects$Timeline.arrive`
    - 1.2 `SoundFilters.open < Occlusion.open < 0x000079a7d1a16420.open [Vec3i.getX]`
    - 1.2 `BlastEffects$Clod.move`
    - 1.2 `OpenBox.clear < Fragments$Fragment.move < Fragments$Fragment.tick [SimpleBitStorage.get]`
    - 1.2 `OpenBox.clear < BlastEffects$Clod.move [ChunkAccess.getMinBuildHeight]`
- round 2, **client tick 6.0 ms** at 52.83 s: processor 6.0, all threads stood still 0.0
    - 1.0 `BlastEffects$Clod.move [OffsetDoubleList.getDouble]`
    - 1.0 `FarFlightView.blocked < FarBlasts.clear < FarBlasts.tick [BlockGetter.clip]`
    - 1.0 `OpenBox.clear < BlastEffects$Clod.move [LinearPalette.valueFor]`
    - 1.0 `game: ParticleEngine.tickParticleList > .oop_disjoint_arraycopy`
    - 1.0 `game: BiomeManager.getBiome`
    - 1.0 `HearingModel$Ear.save < Deafness.save < Deafness.tell`
- round 2, **client tick 5.4 ms** at 52.63 s: processor 5.4, all threads stood still 0.0
    - 0.9 `DevBench.new < 0x000079a7d18d08c0.accept [so.jmm_GetThreadCpuTimeWithKind]`
    - 0.9 `game: BiomeManager.getFiddledDistance`
    - 0.9 `Fragments$Fragment.move < Fragments$Fragment.tick [AABB.min]`
    - 0.9 `Ejecta.pieces < BlastEffects$Timeline.pieces < BlastEffects$Timeline.slab`
    - 0.9 `BlastEffects$Clod.move [PalettedContainer.get]`
    - 0.9 `Fragments$Fragment.move < Fragments$Fragment.tick [Direction$Axis$1.choose]`
- round 2, **server tick 77.9 ms** at 50.66 s: processor 38.4, all threads stood still 39.6 (G1CollectForAllocation 39.6)
    - 21.7 `game: PalettedContainer.swapPalette`
    - 3.0 `game: PalettedContainer.pack`
    - 2.0 `game: ProcessorMailbox.registerForExecution > 6.pthread_cond_signal`
    - 2.0 `game: ThreadingDetector.checkAndLock`
    - 1.0 `Bearing.of < Autopilot.track < Autopilot.measure`
    - 1.0 `game: CrudeIncrementalIntIdentityHashBiMap.indexOf`
    - 1.0 `game: NbtOps.mergeToList > .itable stub`
    - 1.0 `game: NbtOps$NbtRecordBuilder.build`
- round 2, **server tick 58.9 ms** at 104.95 s: processor 36.0, all threads stood still 23.5 (G1CollectForAllocation 23.5)
    - 19.0 `game: PalettedContainer.swapPalette`
    - 2.0 `game: PalettedContainer.pack`
    - 1.0 `game: ChunkSerializer.write > SingletonImmutableList.<init>`
    - 1.0 `game: CrudeIncrementalIntIdentityHashBiMap.indexOf`
    - 1.0 `FarFlights.onServerTick < 0x000079a7d0f8a7c8.accept [ArrayList.size]`
    - 1.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.0 `game: ChunkSerializer.write`
    - 1.0 `game: NbtOps$NbtRecordBuilder.build`
- round 2, **server tick 57.4 ms** at 36.40 s: processor 23.3, all threads stood still 34.1 (G1CollectForAllocation 34.1)
    - 7.4 `game: PalettedContainer.swapPalette`
    - 4.2 `game: PalettedContainer.pack`
    - 1.1 `game: GenerationChunkHolder.getLatestChunk`
    - 1.1 `game: CompoundTag.putBoolean > HashMap.newNode`
    - 1.1 `game: StrictQueue$FixedPriorityQueue.push`
    - 1.1 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.1 `game: LevelLightEngine.getMinLightSection`
    - 1.1 `TerrainSurvey.onChunkUnload < 0x000079a7d0f86ca8.accept [Heightmap.getFirstAvailable]`
- round 2, **server tick 54.0 ms** at 99.50 s: processor 54.0, all threads stood still 0.0
    - 26.0 `game: PalettedContainer.swapPalette`
    - 2.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 2.0 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
    - 2.0 `game: PalettedContainer.pack`
    - 2.0 `game: SimpleBitStorage.unpack`
    - 1.0 `AreaLoader.removeTickets < AreaLoader.release < ChunkTickets.hold [ChunkTracker.isSource]`
    - 1.0 `game: PalettedContainer.pack > so.TypeArrayKlass::allocate_common`
    - 1.0 `game: PalettedContainer.pack > so.G1NUMA::index_of_current_thread`
- round 2, **server tick 53.4 ms** at 130.40 s: processor 53.4, all threads stood still 0.0
    - 22.2 `game: PalettedContainer.swapPalette`
    - 8.1 `game: PalettedContainer.pack`
    - 2.0 `game: ThreadingDetector.checkAndUnlock > AbstractQueuedSynchronizer.compareAndSetState`
    - 2.0 `game: ChunkSerializer.write > .itable stub`
    - 1.0 `Field.unloaded < Field.register < 0x000079a7d0ec0630.accept`
    - 1.0 `Warheads$SurfaceBlast.<init> < Warheads.detonate < StrikeProjectile.impact [.I2C/C2I adapters]`
    - 1.0 `game: MappedRegistry.wrapAsHolder > IdentityHashMap.get`
    - 1.0 `game: ChunkSerializer.write > DataResult.unbox`

</details>

<details><summary>tower: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| game: after_sky | 0.01 | 0.08 | 3.0 | 0.0 | 2.1 | 218.1 | 160.0 | 0.0 | 19.1 |
| game: after_solid_blocks | 0.04 | 0.05 | 12.4 | 0.0 | 0.1 | 16690.0 | 23.6 | 0.0 | 3.4 |
| game: after_entities | 0.02 | 0.23 | 10.5 | 0.0 | 10.5 | 108606.4 | 108606.4 | 0.0 | 20.5 |
| ours: at after_entities | 0.00 | 0.10 | 0.4 | 0.0 | 0.4 | 56545.2 | 56545.2 | 0.0 | 24.7 |
| ours: at after_block_entities | 0.24 | 0.24 | 3.4 | 2.2 | 0.0 | 468.3 | 1111.0 | 0.0 | 4.4 |
| game: after_translucent_blocks | 0.02 | 0.03 | 0.3 | 0.0 | 0.3 | 3562.4 | 3562.4 | 0.0 | 3.7 |
| game: after_particles | 0.00 | 0.09 | 0.7 | 0.0 | 0.7 | 63323.6 | 63323.6 | 0.0 | 34.8 |
| layer, gathering | 0.00 | 0.18 | 0.0 | 0.0 | 0.1 | 772.4 | 386.2 | 0.0 | 2.6 |
| models, depth | 0.05 | 0.06 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 0.8 |
| heat | 0.10 | 0.03 | 0.8 | 0.0 | 0.8 | 39.2 | 39.2 | 0.0 | 0.6 |
| smoke | 2.13 | 0.43 | 1.0 | 21.5 | 0.8 | 13677.0 | 0.0 | 1.1 | 40.9 |
| quads | 0.13 | 0.19 | 3.5 | 0.0 | 7.0 | 158356.9 | 104158.4 | 0.0 | 3.8 |
| bloom | 0.03 | 0.04 | 2.8 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.3 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| rest | 0.00 | 0.00 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `BrickCells.join` (smoke) | 74.3 |
| render frame `GlKeep.<init>` (smoke) | 62.3 |
| background - `GasBricks$Cells.brick` (smoke) | 61.8 |
| background - `BrickCells.lines` (smoke) | 43.9 |
| background - `CellPyramid.keep` (smoke) | 33.9 |
| background - `BrickCells.border` (smoke) | 23.3 |
| render frame `SceneDepth.update` (scene) | 19.7 |
| render frame `FrameCopy.depth` (scene) | 19.6 |
| render frame `MatterGl.run` (smoke) | 15.9 |
| render frame `FallsShown.put` (debris) | 15.2 |
| background - `Coarse.solve` (debris) | 14.8 |
| render frame `OpenAir.update` (scene) | 10.8 |
| render frame `FallsShown.draw` (debris) | 10.4 |
| background - `Solids.step` (debris) | 9.7 |
| background - `BrickCells.flat` (smoke) | 9.7 |
| background - `CellPyramid.blocks` (smoke) | 9.3 |
| render frame `HalfPass.begin` (fx-passes) | 9.3 |
| render frame `OwnShader.apply` (scene) | 8.6 |

| garbage | MB/s |
|---|---|
| background `BrickCells$Grid.<init>` (smoke): [F | 73.45 |
| background `BrickCells.join` (smoke): [Z | 21.48 |
| background `BrickCells.border` (smoke): [I | 17.06 |
| background `BrickCells.of` (smoke): [B | 12.85 |
| render `FallsShown.draw` (debris): java.util.ArrayList$Itr | 4.02 |
| background `GasBricks$Cells.brick` (smoke): [[Lua.zentix.matter.blocks.GasUnit; | 2.71 |
| background `CellPyramid.unit` (smoke): [B | 2.32 |
| render `FrameChain.read` (the bench itself): [J | 2.14 |
| render `OpenAir.update` (scene): net.minecraft.core.SectionPos | 1.57 |
| render `FallsShown.draw` (debris): org.joml.Matrix3f | 1.56 |
| background `CellPyramid.border` (smoke): [S | 1.48 |
| render `Country.spread` (smoke): [D | 1.43 |

</details>

<details><summary>tower: the longest frames and ticks, and what stood in each</summary>

- round 1, **frame 39.7 ms** at 3.89 s: processor 9.9, all threads stood still 30.3 (G1CollectForAllocation 30.3); before the drawing 33.7, smoke 2.1; card 9.5
    - 2.0 `game: Minecraft.handler$zcl000$sodium$preRender > .[vdso]`
    - 1.0 `OpenAir.fill < OpenAir.load < OpenAir.update`
    - 1.0 `Flow.dispatch < Flow.run < Flow.step [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `MatterGl.run < MatterEngine.pressure < 0x00007f112d8a79e0.run [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `Puffs.nodes < Puffs.lines < SmokeTubes.collect`
    - 1.0 `FxBloom.pass < FxBloom.halo < FxBloom.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `game: LevelRenderer.renderLevel > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `game: BiomeManager.getBiome`
- round 1, **frame 32.6 ms** at 9.99 s: processor 7.9, all threads stood still 24.6 (G1CollectForAllocation 24.6); before the drawing 27.8; card 5.9
    - 1.0 `FallsShown.put < FallsShown.draw < DestructionClient.new`
    - 1.0 `game: ClientChunkCache.isValidChunk`
    - 1.0 `MatterGl.run < MatterEngine.over < MatterEngine.velocity [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `game: OcclusionCuller.visitNode`
    - 1.0 `game: Minecraft.handler$zcl000$sodium$preRender > .[vdso]`
    - 1.0 `SoundFilters.open < Occlusion.open < 0x00007f112da01aa8.open [ChunkAccess.getMinBuildHeight]`
    - 1.0 `FxBloom.draw < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `FarFlightView.blocked < FarBlasts.clear < FarBlasts.tick [BlockGetter.traverseBlocks]`
- round 1, **frame 31.6 ms** at 16.29 s: processor 4.5, all threads stood still 27.1 (G1CollectForAllocation 27.1); before the drawing 1.2, smoke 28.2; card 20.8
    - 1.1 `NukePall.sky < NukePall.sun < TubePass.light [LevelChunkSection.getNoiseBiome]`
    - 1.1 `game: Minecraft.handler$zcl000$sodium$preRender > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.1 `GlKeep.<init> < MatterDraw.draw < Matter.draw [6.getpid]`
    - 1.1 `Fragments$Fragment.vertex < Fragments$Fragment.render [Unsafe.putFloat]`
- round 1, **frame 18.5 ms** at 11.89 s: processor 18.4, all threads stood still 0.0; before the drawing 6.5, layer, gathering 1.2, smoke 5.6; card 8.7
    - 1.0 `MatterGl$Watch.frames < MatterCalls.card < MatterDraw.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `MatterLay.lay < MatterDraw.draw < Matter.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `DevBench.ticked < DevBench.new < 0x00007f112d8d9198.accept [.[vdso]]`
    - 1.0 `game: SynchedEntityData$DataItem.getValue`
    - 1.0 `MatterGl$Watch.frames < MatterCalls.card < MatterDraw.draw [6.pthread_self]`
    - 1.0 `game: AABB.expandTowards`
    - 1.0 `OwnShader.apply < FxBloom.begin < FxBloom.halo [ShaderInstance.apply > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `game: ShaderInstance.apply > ./usr/lib/x86_64-linux-gnu/libc.so.6`
- round 1, **frame 16.7 ms** at 10.34 s: processor 16.7, all threads stood still 0.0; before the drawing 10.0, smoke 3.0; card 9.1
    - 2.9 `game: Minecraft.handler$zcl000$sodium$preRender > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 2.9 `game: Minecraft.handler$zcl000$sodium$preRender > .[vdso]`
    - 2.0 `game: Minecraft.handler$zcl000$sodium$preRender > ./usr/lib/x86_64-linux-gnu/libc.so.6`
    - 1.0 `MatterGl.run < MatterEngine.aprons < MatterEngine.velocity [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `Touch.reach < Touch.sort < MatterEngine.upload`
    - 1.0 `Flow.look < Flames.draw < 0x00007f112cf0f5e8.accept [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `MatterEngine.away < MatterEngine.act < MatterEngine.listen`
    - 1.0 `game: OffsetDoubleList.getDouble > .itable stub`
- round 1, **client tick 26.6 ms** at 10.00 s: processor 2.0, all threads stood still 24.6 (G1CollectForAllocation 24.6)
    - 1.0 `SoundFilters.open < Occlusion.open < 0x00007f112da01aa8.open [ChunkAccess.getMinBuildHeight]`
    - 1.0 `FarFlightView.blocked < FarBlasts.clear < FarBlasts.tick [BlockGetter.traverseBlocks]`
- round 1, **client tick 6.1 ms** at 11.89 s: processor 6.0, all threads stood still 0.0
    - 1.0 `game: ClientChunkCache$Storage.getChunk`
    - 1.0 `BlastPulse.render < BlastSound.arrive < BlastEffects$Timeline.arrive`
    - 1.0 `game: SynchedEntityData$DataItem.getValue`
    - 1.0 `game: AABB.expandTowards`
    - 1.0 `Fragments$Fragment.move < Fragments$Fragment.tick [LevelChunk.getBlockState]`
    - 1.0 `FarFlightView.blocked < FarBlasts.clear < FarBlasts.tick [Level.getChunk]`
- round 1, **client tick 5.9 ms** at 5.79 s: processor 5.8, all threads stood still 0.0
    - 1.0 `OpenBox.clear < BlastEffects$Clod.move [LinearPalette.valueFor]`
    - 1.0 `BlastEffects$Clod.move [DiscreteVoxelShape.getSize]`
    - 1.0 `Mix$Layer.at < Mix$Layer.power < Mix$Blast.power`
    - 1.0 `game: .I2C/C2I adapters`
    - 1.0 `game: HashMapPalette.valueFor`
    - 1.0 `Fragments$Fragment.move < Fragments$Fragment.tick [OffsetDoubleList.getDouble > .itable stub]`
- round 1, **client tick 5.7 ms** at 6.70 s: processor 5.7, all threads stood still 0.0
    - 1.1 `game: Cursor3D.advance`
    - 1.1 `BlastEffects$Clod.move [OffsetDoubleList.getDouble]`
    - 1.1 `FxParticle.move < FxParticle.tick < FxPool.tick [AxisCycle$3.cycle]`
    - 1.1 `game: BlockCollisions.computeNext`
    - 1.1 `game: BiomeManager.getFiddledDistance`
- round 1, **client tick 4.9 ms** at 11.94 s: processor 4.9, all threads stood still 0.0
    - 1.0 `Fragments$Fragment.tick [Cursor3D.advance]`
    - 1.0 `Propagation.region < Propagation.ground < Propagation.level [.libmExp]`
    - 1.0 `SoundFilters.open < Occlusion.open < 0x00007f112da01aa8.open [LevelChunk.getBlockState]`
    - 1.0 `Thermal$Rise.at < Thermal.radius < Thermal.sigmaV`
    - 1.0 `Fragments$Fragment.move < Fragments$Fragment.tick [LevelChunk.getBlockState]`
- round 1, **server tick 51.7 ms** at 33.24 s: processor 51.7, all threads stood still 0.0
    - 20.3 `game: PalettedContainer.swapPalette`
    - 7.1 `game: PalettedContainer.pack`
    - 2.0 `game: PalettedContainer.codec`
    - 2.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 2.0 `game: ChunkSerializer.write > .itable stub`
    - 1.0 `game: ThreadingDetector.checkAndLock > AbstractQueuedSynchronizer.compareAndSetState`
    - 1.0 `game: CompoundTag.putByte > HashMap.putVal`
    - 1.0 `game: LevelTicks.removeContainer`
- round 1, **server tick 39.2 ms** at 3.89 s: processor 9.0, all threads stood still 30.3 (G1CollectForAllocation 30.3)
    - 1.0 `game: GenerationChunkHolder.getChunkIfPresentUnchecked`
    - 1.0 `game: SimpleBitStorage.<init>`
    - 1.0 `game: ListTag.addTag > ArrayList.grow`
    - 1.0 `Terrain.ready < AreaLoader.ready < AreaLoader.hold [GenerationChunkHolder.getChunkIfPresentUnchecked]`
    - 1.0 `game: SectionStorage.get > Long2ObjectOpenHashMap.get`
    - 1.0 `Aloft$Nbt.write [Long2ObjectOpenHashMap.isEmpty]`
    - 1.0 `game: ChunkSerializer.write > 2.__tls_get_addr`
    - 1.0 `game: Registry.holderByNameCodec > Codec$2.toString`
- round 1, **server tick 39.0 ms** at 14.34 s: processor 39.0, all threads stood still 0.0
    - 15.0 `game: PalettedContainer.swapPalette`
    - 3.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 3.0 `game: ChunkSerializer.write > .itable stub`
    - 2.0 `game: ProcessorMailbox.registerForExecution > 6.pthread_cond_signal`
    - 2.0 `game: PalettedContainer.pack`
    - 1.0 `game: ChunkMap.processUnloads > Long2ObjectLinkedOpenHashMap$MapIterator.nextEntry`
    - 1.0 `game: Holder$Reference.toString > Object.toString`
    - 1.0 `game: SectionPos.y`
- round 1, **server tick 22.4 ms** at 5.99 s: processor 21.8, all threads stood still 0.0
    - 2.1 `FragmentTrace.trace < FragmentStrike.trace < FragmentStrike.step`
    - 2.1 `Craters$Ignition.portion < Craters$Ignition.step < UnitQueue.run`
    - 2.1 `Craters$Ignition.portion < Craters$Ignition.step < UnitQueue.run [LevelReader.getMinBuildHeight]`
    - 1.0 `FragmentStrike.applyBlocks < 0x00007f112da48000.getAsBoolean < BlockWriter.logged [BlockPos$MutableBlockPos.immutable]`
    - 1.0 `Craters$Ignition.ceiling < Craters$Ignition.portion < Craters$Ignition.step [Long2IntOpenHashMap.getOrDefault]`
    - 1.0 `Terrain.ready < Claims.offer < StrikeClaims.filter [ChunkMap.getVisibleChunkIfPresent]`
    - 1.0 `Craters$Cells.add < Craters$Ignition.portion < Craters$Ignition.step [Long2ObjectOpenHashMap.find]`
    - 1.0 `Craters$Ignition.portion < Craters$Ignition.step < UnitQueue.run [Level.dimensionType]`
- round 1, **server tick 20.9 ms** at 17.99 s: processor 20.9, all threads stood still 0.0
    - 10.0 `game: PalettedContainer.swapPalette`
    - 3.0 `game: ChunkSerializer.write > .itable stub`
    - 1.0 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
    - 1.0 `game: ThreadingDetector.checkAndLock > AbstractQueuedSynchronizer.compareAndSetState`
    - 1.0 `ArrivalTickets.generates < ArrivalTickets.onLevelTick < 0x00007f112cf8a000.accept [ServerPlayer.serverLevel]`
    - 1.0 `game: ChunkMap.scheduleUnload > Long2LongOpenHashMap.remove`
    - 1.0 `game: ChunkAccess.getPos`
    - 1.0 `game: SimpleBitStorage.unpack`
- round 2, **frame 35.7 ms** at 5.47 s: processor 8.6, all threads stood still 27.1 (G1CollectForAllocation 27.1); before the drawing 2.2, ours: at after_entities 1.1, game: after_particles 28.2; card 34.4
    - 1.1 `OpenBox.clear < BlastEffects$Clod.move [ChunkAccess.hasPrimedHeightmap > EnumMap.isValidKey]`
    - 1.1 `Puffs.head < Puffs.lines < SmokeTubes.collect`
    - 1.1 `game: LivingEntity.baseTick > IdentityHashMap.get`
    - 1.1 `FallsShown.put < FallsShown.draw < DestructionClient.new [VertexConsumer.setColor]`
    - 1.1 `OpenAir.update < OpenAir.around < WorldLight.near [DataLayerStorageMap.getLayer]`
    - 1.1 `FrameCopy.depth < OwnLight.depth < OwnLight.begin [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.1 `HalfPass$Plan.oneTrailOnePass < HalfPass$Plan.classify < HalfPass.draw`
    - 1.1 `game: Minecraft.runTick > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
- round 2, **frame 32.7 ms** at 12.00 s: processor 5.0, all threads stood still 27.4 (G1CollectForAllocation 27.4); before the drawing 0.2, game: after_entities 28.4; card 5.4
    - 0.8 `OpenAir.fill < OpenAir.load < OpenAir.update`
    - 0.8 `FxBloom.pass < FxBloom.halo < FxBloom.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 0.8 `game: LevelRenderer.renderLevel > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 0.8 `game: RenderType.draw > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 0.8 `SmokeTubes.polygonFill < SmokeTubes.square < SmokeTubes.cut`
    - 0.8 `Flow.draw < Flames.paint < Flames.draw [so.Java_org_lwjgl_system_JNI_callPV__IIZ_3FJ]`
- round 2, **frame 19.6 ms** at 1.27 s: processor 19.5, all threads stood still 0.0; before the drawing 8.5, ours: at after_entities 1.6, game: after_particles 1.9, smoke 3.5; card 15.2
    - 1.0 `SourceProbes.update < FxLayer.draw < FxLayer.render [6.getpid]`
    - 1.0 `Flight.kept < Flight.go < Shown.go [Vector3f.length]`
    - 1.0 `OpenBox.clear < Fragments$Fragment.move < Fragments$Fragment.tick [ChunkAccess.getMinBuildHeight]`
    - 1.0 `SoundFilters.open < Occlusion.open < 0x000079a7d1a16420.open [ClientChunkCache$Storage.getChunk > VarHandleReferences$Array.getVolatile]`
    - 1.0 `Thermal$Rise.at < Thermal.height < Thermal.after`
    - 1.0 `Room.way < 0x000079a7d1a25aa8.to < Room.of [ResourceLocation.equals]`
    - 1.0 `game: ArrayVoxelShape.getCoords`
    - 1.0 `OpenBox.clear < BlastEffects$Clod.move [ClientChunkCache$Storage.getChunk]`
- round 2, **frame 18.5 ms** at 2.87 s: processor 18.4, all threads stood still 0.0; before the drawing 5.1, ours: at after_entities 1.3, game: after_particles 2.3, layer, gathering 1.8, smoke 5.0; card 12.6
    - 2.0 `Country.spread < Country.of < Waves.lay`
    - 1.0 `Flow.dispatch < Flow.run < Flow.step [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `BlastEffects$Clod.move [ChunkAccess.getMinBuildHeight > .itable stub]`
    - 1.0 `Puffs.trailFade < Puffs.nodes < Puffs.lines [Math.clamp]`
    - 1.0 `Matter.advance < MatterDraw.draw < Matter.draw`
    - 1.0 `FxQuads.unorm < FxQuads.vertex < FxQuads.billboard [Mth.clamp]`
    - 1.0 `FxQuads.order < FxQuads.prepare < FxLayer.draw [.jlong_disjoint_arraycopy]`
    - 1.0 `SoundFilters.open < Occlusion.open < 0x000079a7d1a16420.open [ChunkAccess.getMinBuildHeight > .itable stub]`
- round 2, **frame 16.9 ms** at 4.07 s: processor 16.8, all threads stood still 0.0; before the drawing 5.1, ours: at after_entities 1.8, game: after_particles 1.1, layer, gathering 1.2, smoke 4.7; card 10.7
    - 2.0 `Country.spread < Country.of < Waves.lay`
    - 1.0 `FallsShown.draw < DestructionClient.new < 0x000079a7d0f233b0.accept [ArrayList$Itr.next]`
    - 1.0 `Fragments$Fragment.render`
    - 1.0 `FrameCopy.format < OwnLight.depth < OwnLight.end [so.util::CriticalSection::lock]`
    - 1.0 `BlastEffects$Clod.move`
    - 1.0 `HalfPass.begin < HalfPass.draw < FxLayer.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `game: Entity.collectColliders > AbstractIterator.hasNext`
    - 1.0 `OpenAir.fill < OpenAir.load < OpenAir.update`
- round 2, **client tick 8.2 ms** at 1.27 s: processor 8.1, all threads stood still 0.0
    - 1.0 `OpenBox.clear < Fragments$Fragment.move < Fragments$Fragment.tick [ChunkAccess.getMinBuildHeight]`
    - 1.0 `SoundFilters.open < Occlusion.open < 0x000079a7d1a16420.open [ClientChunkCache$Storage.getChunk > VarHandleReferences$Array.getVolatile]`
    - 1.0 `Thermal$Rise.at < Thermal.height < Thermal.after`
    - 1.0 `Room.way < 0x000079a7d1a25aa8.to < Room.of [ResourceLocation.equals]`
    - 1.0 `game: ArrayVoxelShape.getCoords`
    - 1.0 `OpenBox.clear < BlastEffects$Clod.move [ClientChunkCache$Storage.getChunk]`
    - 1.0 `BlastEffects$Clod.move [SectionPos.blockToSectionCoord]`
    - 1.0 `BlastEffects$Clod.move [BlockBehaviour$BlockStateBase.hasLargeCollisionShape]`
- round 2, **client tick 6.3 ms** at 1.22 s: processor 6.2, all threads stood still 0.0
    - 1.0 `game: .I2C/C2I adapters(0xbbbbebb7e)`
    - 1.0 `FxParticle.ahead < FxPool.tick < 0x000079a7d1a2dc60.accept`
    - 1.0 `game: ParticleEngine.tickParticleList > ArrayDeque.inc`
    - 1.0 `game: Player.tick > .itable stub`
    - 1.0 `BlastEffects$Clod.move [Mth.binarySearch]`
    - 1.0 `OpenBox.clear < BlastEffects$Clod.move [PalettedContainer.get]`
- round 2, **client tick 5.3 ms** at 4.02 s: processor 5.2, all threads stood still 0.0
    - 1.0 `LocalWind.factor < SiteAir.wind < Thermal.after`
    - 1.0 `game: BiomeManager.getFiddledDistance`
    - 1.0 `OpenBox.clear < Fragments$Fragment.move < Fragments$Fragment.tick [LevelReader.getMinBuildHeight]`
    - 1.0 `game: PalettedContainer$Strategy.getIndex`
    - 1.0 `HearingModel$Ear.blast < Deafness.hurt < Deafness.blast`
- round 2, **client tick 4.8 ms** at 1.47 s: processor 4.8, all threads stood still 0.0
    - 1.0 `game: Mth.floor`
    - 1.0 `OpenBox.clear < BlastEffects$Clod.move [ChunkAccess.getOrCreateHeightmapUnprimed > DirectMethodHandle$Holder.newInvokeSpecial]`
    - 1.0 `game: Mth.atan2`
    - 1.0 `FxParticle.lead < FxParticle.ahead < FxPool.tick`
    - 1.0 `OpenBox.clear < BlastEffects$Clod.move [LevelChunkSection.getBlockState]`
- round 2, **client tick 4.7 ms** at 2.87 s: processor 4.6, all threads stood still 0.0
    - 0.9 `BlastEffects$Clod.move [ChunkAccess.getMinBuildHeight > .itable stub]`
    - 0.9 `OpenBox.clear < BlastEffects$Clod.move`
    - 0.9 `Thermal.<init> < Puffs.thermal < 0x000079a7d188ed80.apply`
    - 0.9 `SoundFilters.open < Occlusion.open < 0x000079a7d1a16420.open [ChunkAccess.getMinBuildHeight > .itable stub]`
    - 0.9 `HearingModel$Ear.blast < Deafness.hurt < Deafness.blast [ArrayList$Itr.checkForComodification]`
- round 2, **server tick 52.2 ms** at 15.62 s: processor 52.2, all threads stood still 0.0
    - 18.1 `game: PalettedContainer.swapPalette`
    - 3.0 `game: ChunkSerializer.write > .itable stub`
    - 3.0 `game: PalettedContainer.pack`
    - 3.0 `game: SimpleBitStorage.unpack`
    - 1.0 `game: NbtOps.createLongList > Spliterator.getExactSizeIfKnown`
    - 1.0 `game: ChunkSerializer.write > DynamicOps.mergeToPrimitive`
    - 1.0 `RegionFiles.known < RegionFiles.written < RegionFiles.onSave [UnixPath.hashCode]`
    - 1.0 `game: 0x000079a7d163f850.applyAsInt`
- round 2, **server tick 46.0 ms** at 1.27 s: processor 46.0, all threads stood still 0.0
    - 15.3 `game: PalettedContainer.swapPalette`
    - 6.1 `game: PalettedContainer.pack`
    - 3.1 `game: ChunkSerializer.write > .itable stub`
    - 2.0 `game: HashMapPalette.getEntries > Iterators$5.computeNext`
    - 2.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 2.0 `game: ThreadingDetector.checkAndLock`
    - 1.0 `game: LevelChunk.getBlockState`
    - 1.0 `game: ListTag.addTag > ArrayList.grow`
- round 2, **server tick 41.4 ms** at 5.52 s: processor 41.3, all threads stood still 0.0
    - 21.2 `game: PalettedContainer.swapPalette`
    - 7.1 `game: PalettedContainer.pack`
    - 1.0 `RegionFiles.written < RegionFiles.onSave < 0x000079a7d0f9a4c0.accept [ConcurrentHashMap$TreeBin.putTreeVal]`
    - 1.0 `game: MappedRegistry.getHolder > HashMap.getNode`
    - 1.0 `game: SectionStorage.get > Long2ObjectOpenHashMap.get`
    - 1.0 `game: CompoundTag.<init>`
    - 1.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.0 `game: ChunkSerializer.write`
- round 2, **server tick 29.4 ms** at 2.82 s: processor 29.4, all threads stood still 0.0
    - 14.2 `game: PalettedContainer.swapPalette`
    - 2.0 `game: PalettedContainer.pack`
    - 1.0 `game: ChunkSerializer.write > ArrayList$Itr.next`
    - 1.0 `game: ChunkSerializer.write > KeyDispatchCodec.getCodec`
    - 1.0 `game: NbtOps$NbtRecordBuilder.build`
    - 1.0 `game: IndirectMerger.<init> > DoubleArrayList.getDouble`
    - 1.0 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
    - 1.0 `game: ThreadingDetector.checkAndUnlock > AbstractQueuedSynchronizer.compareAndSetState`
- round 2, **server tick 24.5 ms** at 4.02 s: processor 24.5, all threads stood still 0.0
    - 5.1 `game: PalettedContainer.swapPalette`
    - 2.0 `game: ChunkSerializer.write > .itable stub`
    - 2.0 `game: PalettedContainer.pack`
    - 1.0 `game: CrudeIncrementalIntIdentityHashBiMap.indexOf`
    - 1.0 `game: ChunkSerializer.write > DataResult.unbox`
    - 1.0 `game: SectionStorage.get > Long2ObjectOpenHashMap.get`
    - 1.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.0 `game: PersistentEntitySectionManager.canPositionTick > Long2ObjectOpenHashMap.get`

</details>

<details><summary>fire: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| game: after_sky | 0.01 | 0.08 | 3.0 | 0.0 | 2.1 | 233.8 | 160.0 | 0.0 | 26.9 |
| game: after_solid_blocks | 0.05 | 0.07 | 16.7 | 0.0 | 0.1 | 23621.2 | 0.0 | 0.0 | 4.2 |
| game: after_entities | 0.02 | 0.24 | 9.6 | 0.0 | 9.9 | 136311.1 | 136311.1 | 0.0 | 22.1 |
| ours: at after_entities | 0.00 | 0.07 | 0.7 | 0.0 | 0.7 | 32555.8 | 32555.8 | 0.0 | 16.3 |
| ours: at after_block_entities | 0.47 | 0.38 | 20.1 | 20.2 | 0.1 | 1443.1 | 6510.3 | 0.0 | 17.6 |
| game: after_translucent_blocks | 0.04 | 0.03 | 0.5 | 0.0 | 0.5 | 1852.9 | 1852.9 | 0.0 | 2.6 |
| game: after_particles | 0.03 | 0.28 | 1.8 | 0.0 | 1.8 | 183657.4 | 183657.4 | 0.0 | 123.3 |
| layer, gathering | 0.00 | 0.64 | 0.0 | 0.0 | 0.1 | 373.8 | 186.9 | 0.0 | 2.8 |
| models | 0.01 | 0.04 | 8.6 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.4 |
| models, depth | 0.05 | 0.06 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 0.8 |
| heat | 0.15 | 0.05 | 1.6 | 0.0 | 1.6 | 78.3 | 78.3 | 0.0 | 1.1 |
| smoke | 2.33 | 0.50 | 1.0 | 25.8 | 0.9 | 13594.1 | 0.0 | 1.2 | 54.7 |
| quads | 0.26 | 0.36 | 4.2 | 0.0 | 9.0 | 445367.6 | 308666.5 | 0.0 | 4.6 |
| bloom | 0.10 | 0.13 | 10.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.0 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| rest | 0.00 | 0.00 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `BrickCells.join` (smoke) | 85.1 |
| background - `GasBricks$Cells.brick` (smoke) | 71.5 |
| background - `BrickCells.lines` (smoke) | 49.7 |
| render frame `GlKeep.<init>` (smoke) | 47.4 |
| background - `CellPyramid.keep` (smoke) | 35.2 |
| background - `Coarse.solve` (debris) | 23.5 |
| background - `BrickCells.border` (smoke) | 22.4 |
| render frame `FxBloom.pass` (fx-passes) | 19.1 |
| render frame `Flow.draw` (fire) | 17.4 |
| render frame `FrameCopy.depth` (scene) | 15.8 |
| render frame `SceneDepth.update` (scene) | 15.3 |
| render frame `SmokeTubes.square` (smoke) | 14.9 |
| render frame `MatterGl.run` (smoke) | 14.3 |
| render frame `Flow.dispatch` (fire) | 13.6 |
| background - `Split$Crew.run` (debris) | 13.6 |
| render frame `FxQuads.screen` (fx-passes) | 12.6 |
| render frame `Thermal.at` (blast) | 11.4 |
| background - `BrickCells.flat` (smoke) | 11.2 |

| garbage | MB/s |
|---|---|
| background `BrickCells$Grid.<init>` (smoke): [F | 87.44 |
| background `BrickCells.join` (smoke): [Z | 24.71 |
| background `BrickCells.of` (smoke): [B | 12.41 |
| background `BrickCells.border` (smoke): [I | 10.94 |
| background `GasBricks$Cells.brick` (smoke): [[Lua.zentix.matter.blocks.GasUnit; | 3.26 |
| render `Country.spread` (smoke): [D | 1.82 |
| render `Country.of` (smoke): [D | 1.75 |
| render `FrameChain.read` (the bench itself): [J | 1.72 |
| render `FallsShown.draw` (debris): java.util.ArrayList$Itr | 1.62 |
| render `Flames.part` (fire): org.joml.Vector4f | 1.56 |
| render `OpenAir.update` (scene): net.minecraft.core.SectionPos | 1.53 |
| render `BlastEffects$Clod.move` (fx-effects): net.minecraft.world.phys.AABB | 1.36 |

</details>

<details><summary>fire: the longest frames and ticks, and what stood in each</summary>

- round 1, **frame 34.5 ms** at 29.94 s: processor 7.4, all threads stood still 26.7 (G1CollectForAllocation 26.7); before the drawing 29.0, ours: at after_block_entities 1.1, smoke 1.2; card 9.6
    - 1.1 `Flow.dispatch < Flow.run < Flow.step [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.1 `MatterPicture.tiles < MatterPicture.draw < MatterDraw.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.1 `game: ParticleEngine.render > 6.getpid`
    - 1.1 `GlKeep.<init> < MatterDraw.draw < Matter.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.1 `game: ShaderInstance.apply > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.1 `DebrisEntity.tick [BlockBehaviour$BlockStateBase.getBlock]`
    - 1.1 `FarFlightView.blocked < FarBlasts.clear < FarBlasts.tick [LevelReader.getMinBuildHeight]`
- round 1, **frame 34.1 ms** at 17.69 s: processor 10.7, all threads stood still 23.4 (G1CollectForAllocation 23.4); before the drawing 2.3, ours: at after_block_entities 1.6, game: after_particles 24.8, layer, gathering 1.2, smoke 1.3; card 32.6
    - 1.1 `game: SpriteContents.upload > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.1 `Matter.advance < MatterDraw.draw < Matter.draw [.I2C/C2I adapters]`
    - 1.1 `Flow.dispatch < Flow.look < Flames.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.1 `BlastEffects$Clod.move`
    - 1.1 `FxParticle.move < FxParticle.tick < FxPool.tick [LinearPalette.valueFor]`
    - 1.1 `game: PalettedContainer$Data.copy`
    - 1.1 `MatterGl.run < MatterPicture.draw < MatterDraw.draw [GL43C.glDispatchCompute]`
    - 1.1 `SmokeTubes.look < FarFlightView.node < FarFlightView.collectTrails`
- round 1, **frame 30.1 ms** at 8.75 s: processor 4.0, all threads stood still 25.6 (G1CollectForAllocation 25.6); before the drawing 0.2, game: after_solid_blocks 26.4; card 4.8
    - 1.0 `game: ClientChunkCache$Storage.getChunk`
    - 1.0 `SceneDepth.update < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `game: NeoForgeLevelRenderHooks.runChunkLayerEvents > ClientHooks.dispatchRenderStage`
    - 1.0 `FxQuads.screen < HalfPass.draw < FxLayer.draw [Matrix4f.m32]`
- round 1, **frame 24.4 ms** at 2.00 s: processor 24.3, all threads stood still 0.0; before the drawing 15.8, game: after_particles 1.1, smoke 4.1; card 9.9
    - 3.0 `BlastEffects$Clod.move [OffsetDoubleList.getDouble > .itable stub]`
    - 2.0 `OpenBox.clear < BlastEffects$Clod.move`
    - 1.0 `Flow.dispatch < Flow.run < Flow.step [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `BlastEffects$Clod.move [ChunkAccess.getMinBuildHeight > .itable stub]`
    - 1.0 `BlastEffects$Clod.move [CubePointRange.getDouble]`
    - 1.0 `BlastEffects$Clod.move [OffsetDoubleList.getDouble]`
    - 1.0 `Clock.frame < FallsShown.frame < DestructionClient.new`
    - 1.0 `BlastEffects$Clod.move [DiscreteVoxelShape.getSize]`
- round 1, **frame 17.3 ms** at 2.05 s: processor 17.2, all threads stood still 0.0; before the drawing 8.7, game: after_particles 1.2, smoke 4.4; card 10.6
    - 1.0 `SourceProbes.update < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `game: SingleQuadParticle.sodium$emitVertices > .vtable stub`
    - 1.0 `game: ParticleEngine.tickParticleList > ArrayDeque.inc`
    - 1.0 `BlastEffects$Clod.move [Particle.move]`
    - 1.0 `MatterGl$Program.use < MatterEngine.seams < MatterEngine.settle [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `BlastEffects$Clod.move [OffsetDoubleList.getDouble > .itable stub]`
    - 1.0 `Deafness.tell < Deafness.tick < ClientNuclear.tick [ClientCommonPacketListenerImpl.send > DefaultAttributeMap.searchAttributeByKey]`
    - 1.0 `OpenBox.clear < BlastEffects$Clod.move`
- round 1, **client tick 15.0 ms** at 2.00 s: processor 15.0, all threads stood still 0.0
    - 3.0 `BlastEffects$Clod.move [OffsetDoubleList.getDouble > .itable stub]`
    - 2.0 `OpenBox.clear < BlastEffects$Clod.move`
    - 1.0 `BlastEffects$Clod.move [ChunkAccess.getMinBuildHeight > .itable stub]`
    - 1.0 `BlastEffects$Clod.move [CubePointRange.getDouble]`
    - 1.0 `BlastEffects$Clod.move [OffsetDoubleList.getDouble]`
    - 1.0 `BlastEffects$Clod.move [BlockCollisions.computeNext]`
    - 1.0 `BlastEffects$Clod.move [Particle.setLocationFromBoundingbox]`
    - 1.0 `BlastEffects$Clod.move [DiscreteVoxelShape.getSize]`
- round 1, **client tick 8.5 ms** at 2.05 s: processor 8.4, all threads stood still 0.0
    - 0.9 `Deafness.tell < Deafness.tick < ClientNuclear.tick [ClientCommonPacketListenerImpl.send > DefaultAttributeMap.searchAttributeByKey]`
    - 0.9 `game: ParticleEngine.tickParticleList > ArrayDeque.inc`
    - 0.9 `OpenBox.clear < BlastEffects$Clod.move`
    - 0.9 `MixedShot.most`
    - 0.9 `BlastEffects$Clod.move [Particle.move]`
    - 0.9 `BlastEffects$Clod.move [OffsetDoubleList.getDouble > .itable stub]`
    - 0.9 `BlastEffects$Clod.move [VoxelShape.get > .itable stub]`
    - 0.9 `VoiceBudget.spread < ClientSounds.budget < ClientSounds.tick [.itable stub]`
- round 1, **client tick 7.4 ms** at 10.94 s: processor 7.4, all threads stood still 0.0
    - 0.9 `BlastEffects$Clod.move [ChunkAccess.getMinBuildHeight > .itable stub]`
    - 0.9 `BlastEffects$Clod.move`
    - 0.9 `Exhaust.debris < IncomingClient.entityTick < 0x00007f112cfa40b8.accept [Holder$Reference.is]`
    - 0.9 `VoiceBudget.spread < ClientSounds.budget < ClientSounds.tick [Collections$ReverseComparator2.compare]`
    - 0.9 `BlastEffects$Clod.move [Mth.binarySearch]`
    - 0.9 `BlastEffects$Clod.move [OffsetDoubleList.getDouble > .itable stub]`
    - 0.9 `BlastEffects$Clod.move [PalettedContainer.get]`
    - 0.9 `OpenBox.clear < BlastEffects$Clod.move [PalettedContainer.get > .itable stub]`
- round 1, **client tick 6.6 ms** at 2.09 s: processor 6.6, all threads stood still 0.0
    - 0.9 `LocalWind.factor < SiteAir.wind < Thermal.after [.libmLog]`
    - 0.9 `BlastEffects$Clod.move`
    - 0.9 `BlastEffects$Clod.move [VoxelShape.get]`
    - 0.9 `BlastEffects$Clod.move [Cursor3D.getNextType]`
    - 0.9 `Fragments$Fragment.tick [SimpleBitStorage.get]`
    - 0.9 `MixedShot.getVolume [AbstractSoundInstance.getVolume]`
    - 0.9 `OpenBox.clear < BlastEffects$Clod.move [LevelReader.getMinBuildHeight]`
- round 1, **client tick 5.2 ms** at 2.14 s: processor 5.1, all threads stood still 0.0
    - 1.7 `game: ClientChunkCache$Storage.getChunk`
    - 1.7 `BlastEffects$Clod.move [LinearPalette.valueFor]`
    - 1.7 `OpenBox.clear < Fragments$Fragment.move < Fragments$Fragment.tick [SimpleBitStorage.get]`
- round 1, **server tick 29.3 ms** at 8.75 s: processor 3.6, all threads stood still 25.8 (G1CollectForAllocation 25.8)
    - 1.2 `game: VoxelShape.collideX > .vtable stub`
    - 1.2 `game: RegistryAccess$ImmutableRegistryAccess.registry`
    - 1.2 `game: Util.getNanos > .[vdso]`
- round 1, **server tick 9.5 ms** at 14.40 s: processor 9.5, all threads stood still 0.0
    - 1.1 `game: ChunkSerializer.write > ImmutableList.of`
    - 1.1 `game: ChunkAccess.writeAttachmentsToNBT > .itable stub`
    - 1.1 `game: CompoundTag.put > HashMap.putVal`
    - 1.1 `Burnt$Nbt.write [Nodes$SpinedNodeBuilder.build]`
    - 1.1 `game: ChunkAccess.getMinBuildHeight > .itable stub`
    - 1.1 `game: ThreadingDetector.checkAndLock > ReentrantLock$NonfairSync.initialTryLock`
    - 1.1 `Burnt$Nbt.write [ArrayList.add]`
    - 1.1 `game: CompoundTag.getId`
- round 1, **server tick 6.6 ms** at 24.45 s: processor 6.6, all threads stood still 0.0
    - 1.1 `ChunkSaves.onSave < 0x00007f112cf95490.accept [CompoundTag.getTagType > HashMap$TreeNode.find]`
    - 1.1 `game: ClassInstanceMultiMap.find > .itable stub`
    - 1.1 `game: ChunkSerializer.write > .itable stub`
    - 1.1 `ChunkSaves.onSave < 0x00007f112cf95490.accept [ByteTag.getId]`
    - 1.1 `game: PalettedContainer.swapPalette`
    - 1.1 `game: ChunkMap.save`
- round 1, **server tick 6.6 ms** at 4.40 s: processor 6.5, all threads stood still 0.0
    - 2.2 `game: PalettedContainer.swapPalette`
    - 1.1 `Burnt$Nbt.write [ObjectSpliterators$SpliteratorFromIterator.estimateSize]`
    - 1.1 `game: ChunkMap.processUnloads > Long2ObjectLinkedOpenHashMap$ValueIterator.next`
    - 1.1 `ChunkSaves.onSave < 0x00007f112cf95490.accept [CompoundTag.getTagType > HashMap$TreeNode.find]`
    - 1.1 `0x00007f112da45720.accept < Aloft$Nbt.write [Long2ObjectOpenHashMap.containsKey]`
- round 1, **server tick 4.5 ms** at 14.30 s: processor 4.5, all threads stood still 0.0
    - 1.1 `game: ChunkMap.saveChunkIfNeeded`
    - 1.1 `Aloft$Nbt.write [Long2ObjectMap.forEach]`
    - 1.1 `game: ChunkSerializer.write > so.JavaThread::pd_last_frame`
    - 1.1 `game: Entity.setSharedFlag`
- round 2, **frame 33.4 ms** at 5.13 s: processor 5.6, all threads stood still 27.7 (G1CollectForAllocation 27.7); before the drawing 0.2, game: after_particles 1.1, heat 28.0; card 32.9
    - 1.1 `Fragments$Fragment.render`
    - 1.1 `game: EntityRenderDispatcher.getRenderer`
    - 1.1 `TubePass.upload < FxQuads.prepare < FxLayer.draw [GlStateManager._glBindBuffer]`
    - 1.1 `MatterCost.begin < MatterDraw.draw < Matter.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.1 `Puffs.keepNodes < Puffs.nodes < Puffs.lines`
- round 2, **frame 31.2 ms** at 12.39 s: processor 9.2, all threads stood still 21.9 (G1CollectForAllocation 21.9); before the drawing 3.4, ours: at after_block_entities 22.5, layer, gathering 1.3; card 30.3
    - 1.0 `game: so.RelocIterator::advance_over_prefix`
    - 1.0 `FxQuads.elements < FxQuads.drawRange < 0x000079a7d1864000.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `OpenBox.clear < BlastEffects$Clod.move [LinearPalette.valueFor]`
    - 1.0 `FxQuads.vertex < FxQuads.tube < SmokeTubes.cut`
    - 1.0 `NukePall.sky < NukePall.sun < OurSurroundings.sky [LevelChunkSection.getNoiseBiome]`
    - 1.0 `game: BiomeManager.getBiome`
    - 1.0 `FrameCopy.depth < OwnLight.depth < OwnLight.end [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `game: NativeBuffer.deallocate > ./tmp/lwjgl_root/3.3.3+5/x64/libjemalloc.so`
- round 2, **frame 29.6 ms** at 20.15 s: processor 5.5, all threads stood still 24.1 (G1CollectForAllocation 24.1); before the drawing 0.2, game: after_entities 24.6; card 6.8
    - 0.9 `Stability.sigmaY < Thermal.at < Puffs.nodes`
    - 0.9 `Matter.advance < MatterDraw.draw < Matter.draw`
    - 0.9 `FallsShown.put < FallsShown.draw < DestructionClient.new [MultiBufferSource$BufferSource.getBuffer > HashMap.getNode]`
    - 0.9 `HalfPass$Plan.oneTrailOnePass < HalfPass$Plan.classify < HalfPass.draw`
    - 0.9 `game: SkyLightSectionStorage.getLightValue > Long2IntOpenHashMap.get`
    - 0.9 `game: Minecraft.runTick > ./usr/lib/x86_64-linux-gnu/libX11.so.6.4.0`
- round 2, **frame 24.9 ms** at 43.24 s: processor 6.6, all threads stood still 18.1 (G1CollectForAllocation 18.1); before the drawing 20.1, ours: at after_block_entities 1.9; card 5.8
    - 0.9 `Flow.dispatch < Flow.run < Flow.step [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 0.9 `FxAtlas.means < FxQuads.spots < FxQuads.vertex`
    - 0.9 `game: Minecraft.runTick > 6.getenv`
    - 0.9 `game: SynchedEntityData$DataItem.getValue`
    - 0.9 `OpenAir.nibble < OpenAir.fill < OpenAir.load`
    - 0.9 `FrameChain.read < FrameChain.begin < DevBench.new [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 0.9 `GlKeep.<init> < Flames.draw < 0x000079a7d0f074e0.accept [ThreadLocal$ThreadLocalMap.getEntry]`
- round 2, **frame 19.2 ms** at 14.60 s: processor 19.1, all threads stood still 0.0; before the drawing 6.4, layer, gathering 1.6, smoke 6.5; card 19.3
    - 1.0 `FallsShown.put < FallsShown.draw < DestructionClient.new [ShaderInstance.clear > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `OpenBox.clear < BlastEffects$Clod.move [Heightmap.getFirstAvailable]`
    - 1.0 `FxQuads.spots < FxQuads.vertex < FxParticle.streak [.libmPow]`
    - 1.0 `MatterGrid.get < MatterEngine.act < MatterEngine.listen`
    - 1.0 `Solids.fill < Solids.update < HeatPass.solids`
    - 1.0 `GameBlocks.full < MatterBlocks.way < MatterBlocks.rises [SimpleBitStorage.get]`
    - 1.0 `FxQuads.order < FxQuads.prepare < FxLayer.draw [.jlong_disjoint_arraycopy]`
    - 1.0 `Brick.air < MatterEngine.open < MatterEngine.opening`
- round 2, **client tick 6.1 ms** at 14.70 s: processor 6.1, all threads stood still 0.0
    - 1.0 `FxParticle.open < FxParticle.move < FxParticle.tick`
    - 1.0 `OpenBox.clear < Fragments$Fragment.move < Fragments$Fragment.tick [SimpleBitStorage.get]`
    - 1.0 `game: BiomeManager.getFiddledDistance`
    - 1.0 `Fragments$Fragment.move < Fragments$Fragment.tick [PalettedContainer.get]`
    - 1.0 `DebrisEntity.tick [VoxelShape.collideX]`
    - 1.0 `game: BitSetDiscreteVoxelShape.isEmpty`
- round 2, **client tick 5.8 ms** at 14.61 s: processor 5.8, all threads stood still 0.0
    - 1.2 `OpenBox.clear < BlastEffects$Clod.move [Heightmap.getFirstAvailable]`
    - 1.2 `Fragments$Fragment.move < Fragments$Fragment.tick [Particle.setBoundingBox]`
    - 1.2 `Fragments$Fragment.move < Fragments$Fragment.tick [PalettedContainer.get]`
    - 1.2 `SoundFilters.open < Occlusion.open < 0x000079a7d1a16420.open [Level.getChunk]`
    - 1.2 `Acoustics.distance < Acoustics.f < Acoustics.refine`
- round 2, **client tick 5.3 ms** at 4.19 s: processor 5.3, all threads stood still 0.0
    - 1.1 `OpenBox.clear < BlastEffects$Clod.move`
    - 1.1 `BlastEffects$Clod.move [ChunkPos.asLong]`
    - 1.1 `BlastEffects$Clod.move [SimpleBitStorage.get > Validate.inclusiveBetween]`
    - 1.1 `BlastEffects$Clod.move [VoxelShape.get]`
    - 1.1 `game: BiomeManager.getFiddle > Math.floorMod`
- round 2, **client tick 4.7 ms** at 4.55 s: processor 4.6, all threads stood still 0.0
    - 1.2 `BlastEffects$Clod.move [LevelReader.getMinBuildHeight]`
    - 1.2 `Fragments$Fragment.move < Fragments$Fragment.tick [Shapes.collide]`
    - 1.2 `FarFlightView.blocked < FarBlasts.clear < FarBlasts.tick [LevelChunk.getBlockState]`
    - 1.2 `game: Particle.tick`
- round 2, **client tick 4.5 ms** at 5.10 s: processor 4.5, all threads stood still 0.0
    - 2.3 `BlastEffects$Clod.move [Entity.collectColliders > AbstractIterator.hasNext]`
    - 1.1 `BlastEffects$Clod.move`
    - 1.1 `game: BiomeManager.getFiddle`
- round 2, **server tick 20.1 ms** at 43.24 s: processor 1.7, all threads stood still 18.1 (G1CollectForAllocation 18.1)
    - 0.5 `game: LivingEntity.collectEquipmentChanges`
    - 0.5 `game: Util.getNanos > so.glfwGetTime`
    - 0.5 `game: ChunkHolder.getTickingChunk > CompletableFuture.getNow`
- round 2, **server tick 10.0 ms** at 14.69 s: processor 10.0, all threads stood still 0.0
    - 1.0 `ChunkSaves.relightPalette < ChunkSaves.onSave < 0x000079a7d0f9a088.accept [CompoundTag.getTagType > HashMap.getNode]`
    - 1.0 `game: ListTag.addTag > ArrayList.grow`
    - 1.0 `game: DataLayerStorageMap.getLayer`
    - 1.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.0 `Wreck.way < Falls.way < Aloft$Nbt.write [Int2ObjectOpenHashMap.tryCapacity]`
    - 1.0 `game: PalettedContainer.pack`
    - 1.0 `game: so.AllocTracer::trapHandler`
    - 1.0 `Heap.rests < Heap.tick [SimpleBitStorage.get]`
- round 2, **server tick 7.4 ms** at 14.64 s: processor 7.3, all threads stood still 0.0
    - 1.8 `game: PalettedContainer.swapPalette`
    - 0.9 `game: ChunkPos$1.tryAdvance > .itable stub`
    - 0.9 `game: ChunkSerializer.write > DynamicOps.mergeToPrimitive`
    - 0.9 `game: GenerationChunkHolder.getGenerationRefCount > AtomicInteger.get`
    - 0.9 `BlockLighting$Batch.lightChunk < BlockLighting$Batch.ready < UnitQueue.availability [ChunkMap.getVisibleChunkIfPresent > Long2ObjectLinkedOpenHashMap.get]`
    - 0.9 `game: ServerLevel.tickNonPassenger > .itable stub`
    - 0.9 `game: SimpleBitStorage.unpack`
- round 2, **server tick 7.0 ms** at 14.59 s: processor 7.0, all threads stood still 0.0
    - 1.0 `BlockLighting$Batch.advance < BlockLighting$Batch.step < UnitQueue.run [CompletableFuture.uniRunStage]`
    - 1.0 `game: ChunkSerializer.write > FieldEncoder.encode`
    - 1.0 `game: GateBehavior$RunningPolicy$1.apply > ArrayList$ArrayListSpliterator.tryAdvance`
    - 1.0 `game: GenerationChunkHolder.getGenerationRefCount > AtomicInteger.get`
    - 1.0 `game: ChunkSerializer.write > Encoder.encodeStart`
    - 1.0 `game: OneShot.getStatus`
    - 1.0 `game: PalettedContainer.swapPalette`
- round 2, **server tick 6.6 ms** at 4.44 s: processor 6.6, all threads stood still 0.0
    - 1.9 `game: PalettedContainer.swapPalette`
    - 0.9 `DebrisEntity.tick [GenerationChunkHolder.getOrCreateFuture > VarHandleReferences$Array.getVolatile]`
    - 0.9 `game: DelegatingOps.compressMaps`
    - 0.9 `game: ChunkSerializer.write > .itable stub`
    - 0.9 `0x000079a7d1a65638.apply < Aloft$Nbt.write`
    - 0.9 `game: DistanceManager.purgeStaleTickets`

</details>

<details><summary>near: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| ours: before the frame | 0.00 | 0.03 | 0.0 | 0.0 | 0.2 | 1561.2 | 18584.0 | 0.0 | 2.4 |
| game: after_sky | 0.01 | 0.12 | 3.0 | 0.0 | 2.1 | 223.6 | 160.0 | 0.0 | 18.8 |
| game: after_solid_blocks | 0.04 | 0.06 | 8.2 | 0.0 | 0.1 | 7218.2 | 3868.8 | 0.0 | 10.2 |
| ours: at after_cutout_blocks | 0.08 | 0.08 | 1.7 | 5.9 | 2.5 | 12619.2 | 12567.3 | 0.0 | 4.6 |
| game: after_entities | 0.04 | 0.29 | 13.5 | 0.0 | 13.5 | 143731.2 | 143731.2 | 0.0 | 27.5 |
| ours: at after_block_entities | 0.02 | 0.02 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.5 |
| game: after_translucent_blocks | 0.01 | 0.02 | 0.3 | 0.0 | 0.3 | 1292.8 | 1292.8 | 0.0 | 1.9 |
| game: after_particles | 0.01 | 0.11 | 0.9 | 0.0 | 0.9 | 121038.2 | 121038.2 | 0.0 | 26.9 |
| layer, gathering | 0.00 | 0.15 | 0.4 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 7.0 |
| nuclear, gathering | 0.00 | 0.02 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |
| models | 0.00 | 0.10 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 5.1 |
| models, depth | 0.04 | 0.05 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 0.7 |
| water | 0.05 | 0.07 | 1.0 | 0.0 | 6.1 | 3180.8 | 48.0 | 0.0 | 0.8 |
| ball | 0.05 | 0.03 | 1.0 | 0.0 | 1.0 | 4861.3 | 2454.6 | 0.0 | 0.8 |
| composite | 0.14 | 0.08 | 1.0 | 0.0 | 1.1 | 1263.3 | 50.1 | 0.1 | 2.9 |
| heat | 0.10 | 0.04 | 1.0 | 0.0 | 1.0 | 2454.6 | 1251.3 | 0.0 | 0.8 |
| smoke | 2.00 | 0.78 | 1.0 | 23.0 | 1.3 | 11792.5 | 123209.9 | 1.1 | 87.0 |
| probes | 0.23 | 0.05 | 1.5 | 0.0 | 2.5 | 4927.5 | 99.8 | 0.0 | 1.3 |
| quads | 0.04 | 0.09 | 2.3 | 0.0 | 3.8 | 37861.6 | 19477.6 | 0.0 | 1.7 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| ours: gui concussion | 0.01 | 0.03 | 0.4 | 0.0 | 0.4 | 17.8 | 17.8 | 0.0 | 0.2 |
| rest | 0.00 | 0.00 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |
| light: rays | 0.06 | 0.03 | 0.9 | 0.0 | 0.9 | 45.5 | 45.5 | 0.0 | 0.8 |
| light: filter | 0.02 | 0.01 | 0.4 | 0.0 | 0.4 | 21.0 | 21.0 | 0.0 | 0.3 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `Collapse.support` (ruins) | 180.5 |
| background - `Collapse.distances` (ruins) | 98.0 |
| background - `BrickCells.join` (smoke) | 37.7 |
| background - `GasBricks$Cells.brick` (smoke) | 37.0 |
| render frame `GlKeep.<init>` (smoke) | 27.4 |
| background - `Collapse.alone` (ruins) | 22.1 |
| background - `CellPyramid.keep` (smoke) | 21.0 |
| background - `BrickCells.lines` (smoke) | 20.2 |
| render frame `CloudModel.logLine` (nuke-server) | 18.1 |
| background - `RuinWindow.props` (ruins) | 17.3 |
| render frame `SceneDepth.update` (scene) | 17.0 |
| background - `Collapse.<init>` (ruins) | 16.7 |
| render frame `ClientGas.solid` (smoke) | 15.5 |
| render frame `Fragments$Fragment.render` (fx-effects) | 14.2 |
| render frame `MatterGl.run` (smoke) | 14.0 |
| render frame `GameBlocks.held` (smoke) | 14.0 |
| background - `ChunkShot$Sec.layers` (ruins) | 12.7 |
| background - `BrickCells.border` (smoke) | 12.6 |

| garbage | MB/s |
|---|---|
| background `BrickCells$Grid.<init>` (smoke): [F | 40.06 |
| background `RuinWindow.spread` (ruins): [S | 4.69 |
| background `BrickCells.of` (smoke): [B | 4.39 |
| background `BrickCells.join` (smoke): [Z | 4.30 |
| background `BrickCells.border` (smoke): [I | 3.67 |
| server `RuinContext.shadow` (ruins): [I | 3.33 |
| render `ClientGas.unread` (smoke): [I | 2.65 |
| render `Country.of` (smoke): [D | 2.33 |
| render `MushroomModel.shape` (nuke-server): ua.zentix.incoming.nuclear.model.MushroomModel$Shape | 2.19 |
| background `RuinWindow.<init>` (ruins): [I | 2.12 |
| render `FrameChain.read` (the bench itself): [J | 2.09 |
| render `OpenAir.update` (scene): net.minecraft.core.SectionPos | 1.95 |

</details>

<details><summary>near: the longest frames and ticks, and what stood in each</summary>

- round 1, **frame 67.9 ms** at 0.21 s: processor 20.5, all threads stood still 0.0; before the drawing 29.1, game: after_sky 3.8, game: after_entities 1.0, layer, gathering 3.1, light: reading land 1.9, water 5.2, smoke 19.5; card 22.1
    - 1.6 `GameBlocks.held < GameBlocks.chunk < GameBlocks.lone`
    - 1.6 `BallGround.top < BallGround.read < BallGround.update [LevelChunk.getBlockState]`
    - 1.6 `game: EntitySection.getEntities > Iterators$1.hasNext`
    - 1.6 `TerrainTiles$Layer.peek < TerrainTiles.column < TerrainTiles.height [Long2ObjectOpenHashMap.get]`
    - 1.6 `FlashMarksClient.tick < IncomingClient.tick < 0x00007f112cfa3e88.accept [ConcurrentHashMap$Traverser.advance]`
    - 1.6 `NukeAfter.storm < NukeAfter.measure < NukeAfter.tick`
    - 1.6 `SolidShapes.code < SolidShapes.top < BallGround.top [Integer.intValue]`
    - 1.6 `0x00007f112d895ea0.getAsLong < MatterEngine.new < 0x00007f112d895a70.getAsLong [.[vdso]]`
- round 1, **frame 60.8 ms** at 0.38 s: processor 26.2, all threads stood still 0.0; before the drawing 8.1, ours: before the frame 11.7, game: after_sky 6.3, game: after_entities 4.8, light: reading land 1.8, models 4.2, composite 5.2, smoke 15.8; card 34.4
    - 2.0 `game: so.SR_handler`
    - 2.0 `GameBlocks.held < GameBlocks.chunk < GameBlocks.lone`
    - 2.0 `DustTop.canopy < DustTop.top < OurLand.top [ResourceLocation.equals > String.equals]`
    - 2.0 `TerrainTiles$Layer.peek < TerrainTiles.column < TerrainTiles.dustGround [Long2ObjectOpenHashMap.get]`
    - 2.0 `TerrainTiles$Layer.peek < TerrainTiles.column < TerrainTiles.height [Long2ObjectOpenHashMap.get]`
    - 2.0 `WaveFalls.land < WaveFalls.prepare < 0x00007f112d967898.apply`
    - 2.0 `BallGround.read < BallGround.update < BallShadow.prepare`
    - 2.0 `DustTop.top < OurLand.top < ClientBlocks.nearest`
- round 1, **frame 52.5 ms** at 0.28 s: processor 32.0, all threads stood still 0.0; before the drawing 10.4, ours: before the frame 4.5, game: after_solid_blocks 4.3, light: reading land 1.9, water 1.6, ball 3.5, composite 1.7, smoke 21.3; card 33.4
    - 5.6 `FarTops.get < GameBlocks.top < GameBlocks.lone [Long2ObjectOpenHashMap.get]`
    - 2.8 `TerrainTiles.pack < TerrainTiles$Layer.peek < TerrainTiles.column`
    - 1.4 `ClientBlocks.nearest < ClientBlocks.ground < ClientGas.ground`
    - 1.4 `GroundTremble.edges < GroundTremble.seek < GroundTremble.shake`
    - 1.4 `BallGround.send < BallGround.update < BallShadow.prepare [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.4 `GameBlocks.under < 0x00007f112d8cc4d8.applyAsInt < GameBlocks$Columns.go`
    - 1.4 `BallGround.top < BallGround.read < BallGround.update [Level.dimensionType]`
    - 1.4 `FlashBurn.coloured < FlashBurn.draw < FlashSections.light [LongOpenHashSet.add]`
- round 1, **frame 48.9 ms** at 0.96 s: processor 8.8, all threads stood still 40.1 (G1TryInitiateConcMark 40.1); before the drawing 3.1, light: bodies 40.2, smoke 2.2; card 38.9
    - 1.0 `GasBricks$Read.look < GasBricks$Read.absent < GasBricks.send [Long2ObjectOpenHashMap.find]`
    - 1.0 `game: so.RelocIterator::initialize`
    - 1.0 `game: so.RelocIterator::advance_over_prefix`
    - 1.0 `NukeMoment.alone < FlashSounds.ears < FlashSounds.tick`
    - 1.0 `game: Minecraft.handler$zcl000$sodium$preRender > .[vdso]`
    - 1.0 `NukePass$Targets.copied < NukePass.draw < FxLayer.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `game: EntityRenderer.prepareVertices`
    - 1.0 `game: so.nmethod::oops_do`
- round 1, **frame 45.8 ms** at 0.33 s: processor 23.4, all threads stood still 0.0; before the drawing 7.6, ours: before the frame 5.9, light: reading land 4.0, composite 4.6, smoke 18.3; card 19.5
    - 2.9 `GameBlocks$Columns.at < GameBlocks$Columns.go < GameBlocks.ready`
    - 2.9 `GameBlocks$Columns.go < GameBlocks.ready < MatterEngine.open [.itable stub]`
    - 1.5 `ClientBlocks.column < GasBricks$Read.look < GasBricks$Read.absent [ClientChunkCache$Storage.inRange]`
    - 1.5 `BallGround.held < BallGround.read < BallGround.update`
    - 1.5 `WaveFalls.land < WaveFalls.prepare < 0x00007f112d967898.apply`
    - 1.5 `game: LevelRenderer.renderSky > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.5 `FarTops.get < GameBlocks.top < GameBlocks.lone [Long2ObjectOpenHashMap.get]`
    - 1.5 `BallShadow.bodies < BallShadow.draw < NukePass.draw [Arrays.fill]`
- round 1, **client tick 22.2 ms** at 0.22 s: processor 3.8, all threads stood still 0.0
    - 1.3 `FlashMarksClient.tick < IncomingClient.tick < 0x00007f112cfa3e88.accept [ConcurrentHashMap$Traverser.advance]`
    - 1.3 `NukeAfter.storm < NukeAfter.measure < NukeAfter.tick`
    - 1.3 `HobBlast.brodePhase < HobBlast.positivePhaseSeconds < BlastWall.at [.libmPow]`
- round 1, **client tick 12.1 ms** at 0.17 s: processor 1.9, all threads stood still 0.0
    - 1.9 `game: BiomeManager.getFiddledDistance`
- round 1, **client tick 7.7 ms** at 0.38 s: processor 2.0, all threads stood still 0.0
    - 2.0 `FlashAftermath$Smoke.tick < Effects.run < Effects.tick [ChunkAccess.getHeight]`
- round 1, **client tick 7.6 ms** at 0.44 s: processor 1.9, all threads stood still 0.0
    - 1.0 `game: LevelChunk.getBlockState`
    - 1.0 `GroundTremble.shake < GroundTremble.tick < ClientNuclear.tick`
- round 1, **client tick 7.0 ms** at 0.33 s: processor 2.2, all threads stood still 0.0
- round 1, **server tick 52.2 ms** at 4.40 s: processor 52.2, all threads stood still 0.0
    - 16.7 `game: PalettedContainer.swapPalette`
    - 6.9 `game: PalettedContainer.pack`
    - 3.0 `game: PalettedContainer.codec`
    - 1.0 `game: SimpleBitStorage.<init>`
    - 1.0 `TerrainSurvey$Known.remove < TerrainSurvey.forget < TerrainSurvey.invalidate [Long2ObjectLinkedOpenHashMap.remove]`
    - 1.0 `game: NbtOps$ListCollector.acceptAll > .itable stub`
    - 1.0 `game: ChunkSerializer.write > DirectMethodHandle.allocateInstance`
    - 1.0 `game: ThreadingDetector.checkAndUnlock > Semaphore$Sync.tryReleaseShared`
- round 1, **server tick 52.1 ms** at 2.65 s: processor 52.0, all threads stood still 0.0
    - 26.0 `game: PalettedContainer.swapPalette`
    - 8.0 `game: PalettedContainer.pack`
    - 1.0 `game: ChunkMap.scheduleUnload`
    - 1.0 `game: ThreadingDetector.checkAndLock > AbstractQueuedSynchronizer.compareAndSetState`
    - 1.0 `game: ChunkPos$1.tryAdvance > .itable stub`
    - 1.0 `game: LevelLightEngine.getLayerListener`
    - 1.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.0 `game: Level.dimensionType`
- round 1, **server tick 50.6 ms** at 2.71 s: processor 50.6, all threads stood still 0.0
    - 24.8 `game: PalettedContainer.swapPalette`
    - 5.0 `game: PalettedContainer.pack`
    - 2.0 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
    - 2.0 `game: ChunkSerializer.write > .itable stub`
    - 1.0 `game: CrudeIncrementalIntIdentityHashBiMap.indexOf`
    - 1.0 `game: HashMapPalette.getEntries > Iterators$5.computeNext`
    - 1.0 `Ways$Steps.getNeighbors < Ways.find < MobPanic$Flee.path [LinearPalette.valueFor]`
    - 1.0 `game: ChunkSerializer.write > ArrayList$Itr.hasNext`
- round 1, **server tick 47.4 ms** at 4.46 s: processor 47.3, all threads stood still 0.0
    - 15.1 `game: PalettedContainer.swapPalette`
    - 7.0 `game: SimpleBitStorage.unpack`
    - 6.0 `game: PalettedContainer.pack`
    - 2.0 `game: ProcessorMailbox.registerForExecution > 6.pthread_cond_signal`
    - 1.0 `game: 0x00007f112d1175d0.apply`
    - 1.0 `game: SimpleBitStorage.<init>`
    - 1.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.0 `game: ChunkMap.scheduleUnload > CommonHooks.onChunkUnload`
- round 1, **server tick 39.7 ms** at 2.55 s: processor 39.7, all threads stood still 0.0
    - 10.9 `game: PalettedContainer.swapPalette`
    - 3.0 `game: PalettedContainer.pack`
    - 2.0 `game: NbtOps.mergeToList > .itable stub`
    - 1.0 `game: PalettedContainer.codec > StringConcatHelper.prepend`
    - 1.0 `game: PalettedContainer.codec`
    - 1.0 `game: ChunkMap$DistanceManager.isChunkToRemove`
    - 1.0 `game: ChunkSerializer.write > DirectMethodHandle$Holder.newInvokeSpecial`
    - 1.0 `game: ZeroBitStorage.unpack > Arrays.rangeCheck`
- round 2, **frame 58.3 ms** at 2.10 s: processor 12.4, all threads stood still 49.4 (G1CollectForAllocation 49.4); before the drawing 51.5, smoke 4.7; card 16.8
    - 1.1 `game: Minecraft.handler$zcl000$sodium$preRender > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.1 `game: Minecraft.handler$zcl000$sodium$preRender > .[vdso]`
    - 1.1 `MatterGl.barrier < MatterEngine.aprons < MatterEngine.velocity [GL42C.glMemoryBarrier]`
    - 1.1 `FrameChain.read < FrameChain.begin < DevBench.new [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.1 `Brick.lids < MatterEngine.open < MatterEngine.sources [ScopedMemoryAccess.getByteInternal]`
    - 1.1 `FarTops.get < GameBlocks.top < GameBlocks.under`
    - 1.1 `BallMeter.draw < BallMeter.ask < NukePass.draw`
    - 1.1 `game: Minecraft.handler$zcl000$sodium$preRender > ./usr/lib/x86_64-linux-gnu/libc.so.6`
- round 2, **frame 49.0 ms** at 4.33 s: processor 8.0, all threads stood still 41.0 (G1TryInitiateConcMark 41.0); before the drawing 0.2, composite 41.7, smoke 4.4; card 45.4
    - 1.0 `ClientGas.solid < GameBlocks.closed < 0x000079a7d1993698.test`
    - 1.0 `HeatPass.copyFrame < HeatPass.draw < FxLayer.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `GameBlocks.held < GameBlocks.chunk < GameBlocks.closed [ClientChunkCache$Storage.getChunk]`
    - 1.0 `GasBricks$Columns.has < GasBricks.leave < GasBricks.read [Long2ObjectOpenHashMap.get]`
    - 1.0 `Sweep.run < Sweep.draw < WaveFalls.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `NearWater.chunk < NearWater.key < NearWater.read`
    - 1.0 `game: so.G1SATBMarkQueueSet::filter`
    - 1.0 `GameBlocks.held < GameBlocks.chunk < GameBlocks.closed`
- round 2, **frame 48.8 ms** at 0.39 s: processor 21.7, all threads stood still 0.0; before the drawing 2.4, ours: before the frame 3.7, game: after_solid_blocks 8.0, game: after_entities 3.6, nuclear, gathering 4.3, light: reading land 3.0, light: reading blocks 1.3, composite 3.4, smoke 15.4, ours: gui nuke_flash 1.9; card 21.1
    - 5.9 `FarTops.get < GameBlocks.top < GameBlocks.lone [Long2ObjectOpenHashMap.get]`
    - 3.9 `Sweep.ground < 0x000079a7d1956a78.at < Sweep.put`
    - 2.0 `game: ModelPart.translateAndRotate`
    - 2.0 `game: LinearCongruentialGenerator.next`
    - 2.0 `BallShadow.draw < NukePass.draw < FxLayer.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 2.0 `NukePass$Targets.copied < NukePass.draw < FxLayer.draw [./usr/lib/x86_64-linux-gnu/libnvidia-gpucomp.so.615.71.09]`
    - 2.0 `DustTop.top < OurLand.top < ClientBlocks.nearest [ChunkAccess.getHeight > EnumMap.get]`
    - 2.0 `DustTop.top < OurLand.top < ClientBlocks.nearest [ChunkAccess.getHeight]`
- round 2, **frame 48.0 ms** at 0.34 s: processor 21.9, all threads stood still 0.0; before the drawing 10.4, ours: before the frame 11.1, layer, gathering 1.1, light: reading land 1.4, composite 8.5, smoke 11.8; card 8.3
    - 2.7 `GameBlocks$Columns.at < GameBlocks$Columns.go < GameBlocks.ready`
    - 2.7 `TerrainTiles$Layer.peek < TerrainTiles.column < TerrainTiles.height [Long2ObjectOpenHashMap.get]`
    - 1.4 `GasBricks.send < GasBricks.first < GasBricks.read [LongOpenHashSet.remove]`
    - 1.4 `game: LevelHeightAccessor.isOutsideBuildHeight > .itable stub`
    - 1.4 `ClientBlocks.nearest < ClientBlocks.ground < ClientGas.ground`
    - 1.4 `OpenAir.nibble < OpenAir.fill < OpenAir.load`
    - 1.4 `MatterEngine.under < MatterEngine.open < MatterEngine.opening`
    - 1.4 `0x000079a7d18c6918.applyAsInt < GameBlocks$Columns.go < GameBlocks.ready`
- round 2, **frame 40.3 ms** at 0.27 s: processor 14.6, all threads stood still 0.0; before the drawing 5.9, game: after_entities 3.8, nuclear, gathering 4.3, light: reading land 1.2, light: filter 8.7, smoke 12.8; card 23.4
    - 1.0 `HeatArea.pixels < HeatPass.copyFrame < HeatPass.draw`
    - 1.0 `GasBricks.send < GasBricks.first < GasBricks.read [LongOpenHashSet.remove]`
    - 1.0 `TerrainTiles.pack < TerrainTiles$Layer.peek < TerrainTiles.column`
    - 1.0 `FarTops.get < GameBlocks.top < GameBlocks.lone [Long2ObjectOpenHashMap.get]`
    - 1.0 `NukePall.sky < NukePall.light < NukePall.frame [PalettedContainer.get]`
    - 1.0 `NearWater.column < NearWater.read < WaterDecal.draw [SimpleBitStorage.get]`
    - 1.0 `WorldLight.lightmap < FxLayer.draw < FxLayer.render [Unsafe.getInt]`
    - 1.0 `GameBlocks$Columns.go < GameBlocks.ready < MatterEngine.open [.itable stub]`
- round 2, **client tick 6.3 ms** at 0.34 s: processor 2.0, all threads stood still 0.0
- round 2, **client tick 4.5 ms** at 0.00 s: processor 4.2, all threads stood still 0.0
    - 1.4 `FarTerrain.of < 0x000079a7d186d800.at < BlastEchoes.ground [ClientChunkCache$Storage.getIndex > Math.floorMod]`
    - 1.4 `Effects.run < Effects.tick < 0x000079a7d1871590.test [so.JfrEvent<EventDeoptimization>::write_sized_event]`
    - 1.4 `FlashAftermath$Emp.scan < FlashAftermath$Emp.tick < Effects.run [ChunkAccess.getSection]`
- round 2, **client tick 4.4 ms** at 3.71 s: processor 3.1, all threads stood still 0.0
    - 1.6 `game: BiomeManager.getFiddle > Math.floorMod`
    - 1.6 `MatterGame.add < MatterGame.breach < NukeDust.debris [.g1_post_barrier_slow]`
- round 2, **client tick 4.3 ms** at 0.21 s: processor 4.1, all threads stood still 0.0
    - 2.0 `game: BiomeManager.getFiddle`
    - 2.0 `NukeAfter.storm < 0x000079a7d1944978.is < NukeAfter.measure`
- round 2, **client tick 3.3 ms** at 4.01 s: processor 3.1, all threads stood still 0.0
    - 1.0 `Fragments$Look.of < Fragments$Fragment.<init> < Fragments.torn [ClientLevel.getBlockTint > Object2ObjectArrayMap.get]`
    - 1.0 `Fragments$Fragment.move < Fragments$Fragment.tick [Direction$Axis$1.choose]`
    - 1.0 `Detonation.equals < Detonation.laws < Detonation.front [Objects.equals]`
- round 2, **server tick 51.6 ms** at 4.01 s: processor 51.6, all threads stood still 0.0
    - 19.5 `game: PalettedContainer.swapPalette`
    - 6.9 `game: PalettedContainer.pack`
    - 2.3 `game: SimpleBitStorage.unpack`
    - 2.3 `game: SectionStorage.remove > Long2ObjectOpenHashMap.remove`
    - 1.1 `game: CrudeIncrementalIntIdentityHashBiMap.create`
    - 1.1 `game: SimpleBitStorage.<init>`
    - 1.1 `game: PalettedContainer.pack > ./usr/lib/x86_64-linux-gnu/libc.so.6`
    - 1.1 `game: ZeroBitStorage.unpack > Arrays.fill`
- round 2, **server tick 51.6 ms** at 2.71 s: processor 51.5, all threads stood still 0.0
    - 23.2 `game: PalettedContainer.swapPalette`
    - 5.1 `game: PalettedContainer.pack`
    - 3.0 `game: ProcessorMailbox.registerForExecution > 6.pthread_cond_signal`
    - 2.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 2.0 `game: ThreadingDetector.checkAndLock`
    - 2.0 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
    - 2.0 `game: ListTag.updateType > .itable stub`
    - 1.0 `game: HashMapPalette.getEntries > Iterators$5.computeNext`
- round 2, **server tick 48.1 ms** at 2.76 s: processor 48.1, all threads stood still 0.0
    - 16.0 `game: PalettedContainer.swapPalette`
    - 8.0 `game: PalettedContainer.pack`
    - 3.0 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
    - 2.0 `game: ChunkSerializer.write`
    - 2.0 `game: 0x000079a7d048a5b0.apply`
    - 2.0 `game: ChunkSerializer.write > .itable stub`
    - 1.0 `game: Entity.canSpawnSprintParticle`
    - 1.0 `game: Level.getProfiler`
- round 2, **server tick 46.9 ms** at 4.06 s: processor 46.9, all threads stood still 0.0
    - 14.0 `game: PalettedContainer.swapPalette`
    - 3.0 `game: ChunkSerializer.write > .itable stub`
    - 3.0 `game: PalettedContainer.pack`
    - 3.0 `game: SimpleBitStorage.unpack`
    - 2.0 `game: SimpleBitStorage.<init>`
    - 2.0 `game: SectionStorage.remove > Long2ObjectOpenHashMap.remove`
    - 1.0 `game: ChunkSerializer.write > ArrayList$Itr.<init>`
    - 1.0 `game: NbtOps.empty`
- round 2, **server tick 25.6 ms** at 2.61 s: processor 25.5, all threads stood still 0.0
    - 12.3 `game: PalettedContainer.swapPalette`
    - 3.1 `game: PalettedContainer.pack`
    - 1.0 `game: ChunkSerializer.write > ImmutableList$Builder.<init>`
    - 1.0 `game: StrictQueue$QueueStrictQueue.push > VarHandleReferences$FieldInstanceReadWrite.compareAndSet`
    - 1.0 `AreaLoader.drainReleases < AreaLoader.tick < StrikeWorld.onLevelTick [ChunkMap.getUpdatingChunkIfPresent]`
    - 1.0 `game: SectionStorage.get > Long2ObjectOpenHashMap.get`
    - 1.0 `game: ChunkSerializer.write > DataResult$Success.<init>`
    - 1.0 `game: NbtOps$HeterogenousListCollector.result`

</details>

<details><summary>far: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| game: after_sky | 0.01 | 0.10 | 3.0 | 0.0 | 2.1 | 220.0 | 160.0 | 0.0 | 12.8 |
| game: after_solid_blocks | 0.04 | 0.03 | 10.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 2.4 |
| game: after_entities | 0.02 | 0.30 | 15.9 | 0.0 | 15.9 | 172201.9 | 172201.9 | 0.0 | 32.4 |
| layer, gathering | 0.00 | 0.13 | 0.3 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 6.8 |
| nuclear, gathering | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.4 |
| models | 0.00 | 0.09 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 5.0 |
| models, depth | 0.04 | 0.05 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 0.7 |
| water | 0.05 | 0.08 | 1.0 | 0.0 | 6.1 | 3154.3 | 48.0 | 0.0 | 0.8 |
| ball | 0.05 | 0.03 | 1.0 | 0.0 | 1.0 | 4603.1 | 2325.5 | 0.0 | 0.8 |
| composite | 0.11 | 0.06 | 1.0 | 0.0 | 1.1 | 607.7 | 49.2 | 0.1 | 2.8 |
| heat | 0.08 | 0.03 | 1.0 | 0.0 | 1.0 | 2316.4 | 1182.2 | 0.0 | 0.8 |
| smoke | 2.24 | 0.62 | 1.0 | 22.0 | 0.9 | 5385.7 | 69430.4 | 1.1 | 83.4 |
| probes | 0.03 | 0.05 | 1.6 | 0.0 | 2.6 | 4754.3 | 105.3 | 0.0 | 1.3 |
| quads | 0.03 | 0.09 | 2.4 | 0.0 | 4.2 | 42277.2 | 21332.1 | 0.0 | 1.8 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| rest | 0.00 | 0.00 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |
| light: rays | 0.08 | 0.02 | 0.9 | 0.0 | 0.9 | 42.2 | 42.2 | 0.0 | 0.8 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `Blast$Solver.decide` (ruins) | 34.8 |
| render frame `GlKeep.<init>` (smoke) | 29.9 |
| background - `RuinWindow.props` (ruins) | 22.2 |
| render frame `CloudModel.logLine` (nuke-server) | 20.5 |
| background - `Blast$Solver.run` (ruins) | 17.5 |
| render frame `MatterGl.run` (smoke) | 15.5 |
| render frame `NearWater.column` (fx-passes) | 15.5 |
| render frame `SceneDepth.update` (scene) | 15.0 |
| background - `ChunkShot$Sec.layers` (ruins) | 13.4 |
| render frame `OwnShader.apply` (scene) | 10.8 |
| render frame `NukePass.quad` (fx-passes) | 10.2 |
| render frame `Touch.reaches` (smoke) | 9.9 |
| background - `Blast$Solver.<init>` (ruins) | 9.5 |
| render frame `NukePass.draw` (fx-passes) | 9.5 |
| render frame `OpenAir.update` (scene) | 9.4 |
| background - `Collapse.land` (ruins) | 9.3 |
| render frame `Waves$Wave.open` (smoke) | 8.8 |
| background - `GasBricks$Cells.brick` (smoke) | 7.2 |

| garbage | MB/s |
|---|---|
| background `BrickCells$Grid.<init>` (smoke): [F | 8.05 |
| render `Country.of` (smoke): [D | 4.51 |
| background `RuinWindow.spread` (ruins): [S | 3.11 |
| render `MushroomModel.shape` (nuke-server): ua.zentix.incoming.nuclear.model.MushroomModel$Shape | 2.94 |
| render `Country.spread` (smoke): [D | 2.30 |
| background `RuinWindow.<init>` (ruins): [I | 1.94 |
| render `FrameChain.read` (the bench itself): [J | 1.76 |
| background `Collapse.land` (ruins): [D | 1.69 |
| render `ClientBlocks.ground` (smoke): [I | 1.68 |
| background `Collapse.slender` (ruins): [I | 1.57 |
| render `ClientGas.unread` (smoke): [I | 1.51 |
| render `OpenAir.update` (scene): net.minecraft.core.SectionPos | 1.51 |

</details>

<details><summary>far: the longest frames and ticks, and what stood in each</summary>

- round 1, **frame 39.0 ms** at 3.35 s: processor 5.9, all threads stood still 32.9 (G1CollectForAllocation 32.9); before the drawing 0.2, game: after_entities 33.7, smoke 3.6; card 3.9
    - 1.0 `Touch.reaches < Touch.take < Touch.reach [FdLibm$Hypot.compute]`
    - 1.0 `OpenAir.load < OpenAir.update < NukePass.draw [.vectorizedMismatch]`
    - 1.0 `Waves.room < MatterEngine.front < MatterEngine.begin`
    - 1.0 `Country.spread < Country.of < Waves.lay`
    - 1.0 `game: RenderType.draw > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `FrameChain.mark < LayerTimes.mark < FxLayer.draw [./usr/lib/x86_64-linux-gnu/libc.so.6]`
- round 1, **frame 13.4 ms** at 0.13 s: processor 13.4, all threads stood still 0.0; before the drawing 1.3, smoke 9.6; card 9.6
    - 1.9 `MatterGl.buffer < MatterSight.<init> < MatterDraw.tell [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `MatterGl.run < MatterEngine.pressure < 0x00007f112d8a79e0.run [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `TerrainTiles$Layer.peek < TerrainTiles.column < TerrainTiles.height [Long2ObjectOpenHashMap.get]`
    - 1.0 `game: Minecraft.handler$zcl000$sodium$postRender > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `NukeMoment.alone < FlashSounds.ears < FlashSounds.tick`
    - 1.0 `Matter.showed < Matter.advance < MatterDraw.draw [PatternFormatter.format]`
    - 1.0 `MatterEngine.under < MatterEngine.open < MatterEngine.opening`
    - 1.0 `MatterStream.image < MatterEngine.cells < MatterEngine.open [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
- round 1, **frame 12.9 ms** at 24.67 s: processor 12.8, all threads stood still 0.0; before the drawing 5.3, smoke 6.4; card 4.7
    - 3.9 `FarTops.add < GameBlocks.top < GameBlocks.ground [Long2ObjectOpenHashMap.rehash]`
    - 3.0 `game: Minecraft.handler$zcl000$sodium$preRender > .[vdso]`
    - 2.0 `game: Minecraft.handler$zcl000$sodium$preRender > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `game: GLRenderDevice$ImmediateDrawCommandList.multiDrawElementsBaseVertex > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `Country.settled < Country.summits < Country.of`
    - 1.0 `FarTops.add < GameBlocks.top < GameBlocks.ground [./usr/lib/x86_64-linux-gnu/libc.so.6]`
    - 1.0 `GlKeep.<init> < MatterDraw.draw < Matter.draw [6.getpid]`
- round 1, **frame 12.6 ms** at 0.07 s: processor 12.6, all threads stood still 0.0; before the drawing 1.6, smoke 8.2; card 10.8
    - 1.0 `ClientBlocks.nearest < ClientBlocks.ground < ClientGas.ground`
    - 1.0 `ClientBlocks.nearest < ClientBlocks.ground < ClientGas.ground [ClientChunkCache$Storage.getIndex > Math.floorMod]`
    - 1.0 `Works.enough < MatterEngine.enough < 0x00007f112d8b2d50.getAsBoolean`
    - 1.0 `FarTops.add < GameBlocks.top < GameBlocks.lone [Long2ObjectOpenHashMap.rehash]`
    - 1.0 `GameBlocks.chunk < GameBlocks.lone < GameBlocks.under`
    - 1.0 `GameBlocks.held < GameBlocks.chunk < GameBlocks.lone [ChunkSource.getChunk]`
    - 1.0 `Matter.advance`
    - 1.0 `NearWater.column < NearWater.read < WaterDecal.draw [LinearPalette.valueFor]`
- round 1, **frame 12.2 ms** at 0.05 s: processor 12.1, all threads stood still 0.0; before the drawing 0.3, light: reading land 1.2, smoke 8.1; card 8.9
    - 1.0 `DustTop.canopy < DustTop.top < OurLand.top [Holder$Reference.is > Math.floorMod]`
    - 1.0 `GameBlocks.estimate < GameBlocks.fill < MatterEngine.open`
    - 1.0 `GameBlocks.held < GameBlocks.chunk < GameBlocks.lone`
    - 1.0 `BallGround.send < BallGround.update < BallShadow.prepare [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `MatterEngine.cells < MatterEngine.open < MatterEngine.opening [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `TerrainTiles$Layer.peek < TerrainTiles.column < TerrainTiles.dustGround [HashCommon.mix]`
    - 1.0 `BallGround.keep < BallGround.update < BallShadow.prepare`
    - 1.0 `FarTops.get < GameBlocks.top < GameBlocks.lone [Long2ObjectOpenHashMap.get]`
- round 1, **client tick 2.7 ms** at 1.52 s: processor 2.7, all threads stood still 0.0
    - 0.9 `FireWatch.tick < IncomingClient.tick < 0x00007f112cfa3e88.accept`
    - 0.9 `FireStorm.survey < FireStorms.tick < NukePall.tick`
    - 0.9 `FireStorm.nearestFirst < FireStorm.survey < FireStorms.tick`
- round 1, **client tick 2.7 ms** at 0.02 s: processor 2.7, all threads stood still 0.0
    - 0.9 `TerrainEcho.ray < BlastEchoes.trace < BlastEchoes.approach`
    - 0.9 `game: Tutorial.tick`
    - 0.9 `FlashAftermath$Emp.scan < FlashAftermath$Emp.tick < Effects.run`
- round 1, **client tick 1.4 ms** at 0.07 s: processor 1.4, all threads stood still 0.0
    - 0.7 `Detonation.laws < Detonation.front < Detonation.arrivalTicks [Collections$SynchronizedMap.computeIfAbsent]`
    - 0.7 `game: Connection.tick > 6.pthread_cond_signal`
- round 1, **client tick 1.2 ms** at 3.67 s: processor 1.0, all threads stood still 0.0
    - 0.5 `NuclearHaze.gather < NuclearHaze.columns < FireStorms.give`
    - 0.5 `game: BiomeManager.getFiddledDistance`
- round 1, **client tick 1.2 ms** at 1.78 s: processor 1.1, all threads stood still 0.0
    - 1.1 `game: LinearCongruentialGenerator.next`
- round 1, **server tick 52.2 ms** at 2.28 s: processor 52.1, all threads stood still 0.0
    - 20.0 `game: PalettedContainer.swapPalette`
    - 7.0 `game: PalettedContainer.pack`
    - 2.0 `game: ChunkSerializer.write > RecordBuilder$AbstractStringBuilder.add`
    - 1.0 `AreaLoader.drainReleases < AreaLoader.tick < StrikeWorld.onLevelTick [GenerationChunkHolder.failAndClearPendingFuture > VarHandleReferences$FieldInstanceReadWrite.compareAndSet]`
    - 1.0 `game: SimpleBitStorage.<init>`
    - 1.0 `game: PathTypeCache.get`
    - 1.0 `game: GateBehavior$RunningPolicy$1.apply > .itable stub`
    - 1.0 `game: NbtOps$ListCollector.acceptAll > .itable stub`
- round 1, **server tick 51.8 ms** at 2.22 s: processor 51.7, all threads stood still 0.0
    - 16.9 `game: PalettedContainer.swapPalette`
    - 4.0 `game: PalettedContainer.pack`
    - 3.0 `game: SimpleBitStorage.unpack`
    - 2.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.0 `game: ExtraCodecs$4.toString > Object.toString`
    - 1.0 `ChunkSaves.relightPalette < ChunkSaves.onSave < 0x00007f112cf95490.accept [CompoundTag.getTagType > HashMap.getNode]`
    - 1.0 `game: ChunkPos$1.tryAdvance > StreamSpliterators$WrappingSpliterator.initPartialTraversalState`
    - 1.0 `game: ChunkSerializer.write > DataResult.unbox`
- round 1, **server tick 49.6 ms** at 2.38 s: processor 49.5, all threads stood still 0.0
    - 20.2 `game: PalettedContainer.swapPalette`
    - 3.0 `game: SimpleBitStorage.<init>`
    - 3.0 `game: SimpleBitStorage.unpack`
    - 2.0 `game: PalettedContainer.pack`
    - 1.0 `game: ChunkMap.scheduleUnload`
    - 1.0 `game: ChunkSerializer.write > 0x00007f112c2dc5e0.apply`
    - 1.0 `game: PalettedContainer.codec`
    - 1.0 `game: ChunkSerializer.write > DataResult.unbox`
- round 1, **server tick 48.6 ms** at 2.43 s: processor 48.6, all threads stood still 0.0
    - 12.9 `game: PalettedContainer.swapPalette`
    - 4.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 3.0 `game: PalettedContainer.pack`
    - 3.0 `game: ProcessorMailbox.registerForExecution > 6.pthread_cond_signal`
    - 2.0 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
    - 2.0 `game: SimpleBitStorage.unpack`
    - 2.0 `game: ChunkSerializer.write`
    - 1.0 `ChunkSaves.relightPalette < ChunkSaves.onSave < 0x00007f112cf95490.accept [CompoundTag.getTagType > HashMap.getNode]`
- round 1, **server tick 46.4 ms** at 2.33 s: processor 46.4, all threads stood still 0.0
    - 12.8 `game: PalettedContainer.swapPalette`
    - 8.9 `game: PalettedContainer.pack`
    - 3.0 `game: SimpleBitStorage.unpack`
    - 2.0 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
    - 1.0 `game: SimpleBitStorage.<init>`
    - 1.0 `game: LevelChunkTicks.peek > PriorityQueue.peek`
    - 1.0 `game: NbtOps.createLongList > Nodes$LongFixedNodeBuilder.accept`
    - 1.0 `game: ChunkSerializer.write > so.Symbol::as_klass_external_name`
- round 2, **frame 47.8 ms** at 2.44 s: processor 3.0, all threads stood still 44.7 (G1CollectForAllocation 44.7); before the drawing 0.2, layer, gathering 45.0; card 2.2
    - 1.0 `NukePass.quad < NukePass.draw < FxLayer.draw [6.getpid]`
    - 1.0 `FrameChain.mark < DevBench.new < 0x000079a7d18cda30.accept [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `FrameChain.mark < DevBench.new < 0x000079a7d18cfdc8.accept [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
- round 2, **frame 11.8 ms** at 0.11 s: processor 11.8, all threads stood still 0.0; before the drawing 0.2, smoke 9.0; card 15.4
    - 2.9 `DustTop.top < OurLand.top < ClientBlocks.nearest [SimpleBitStorage.get]`
    - 1.0 `MatterEngine.clear < MatterEngine.open < MatterEngine.sources`
    - 1.0 `MatterStream.image < MatterEngine.pages < MatterEngine.settle [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `game: SimpleBitStorage.get`
    - 1.0 `MatterGl$Watch.mark < MatterGl.mark < MatterEngine.take [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `FarTops.get < GameBlocks.top < GameBlocks.lone [Long2ObjectOpenHashMap.get]`
    - 1.0 `game: GlProgram.bind > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.0 `GasBricks.read < ClientGas.read < GameBlocks.read [.[vdso]]`
- round 2, **frame 11.8 ms** at 0.12 s: processor 11.7, all threads stood still 0.0; before the drawing 0.2, smoke 9.4; card 7.9
    - 3.2 `MatterGl.buffer < MatterSight.<init> < MatterDraw.tell [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.1 `OpenAir.fill < OpenAir.load < OpenAir.update`
    - 1.1 `GameBlocks.estimate < GameBlocks.fill < MatterEngine.open`
    - 1.1 `FarTops.get < GameBlocks.top < GameBlocks.ground [Long2ObjectOpenHashMap.get]`
    - 1.1 `ClientBlocks.column < GasBricks$Read.look < GasBricks$Read.absent [ClientChunkCache$Storage.inRange]`
    - 1.1 `MatterGl.barrier < MatterPicture.over < MatterPicture.inside [./usr/lib/x86_64-linux-gnu/libnvidia-glsi.so.615.71.09]`
    - 1.1 `TerrainTiles$Layer.peek < TerrainTiles.column < TerrainTiles.height [Long2ObjectOpenHashMap.get]`
    - 1.1 `Matter.showed < Matter.advance < MatterDraw.draw [MutableLogEvent.formatTo]`
- round 2, **frame 11.7 ms** at 0.09 s: processor 11.7, all threads stood still 0.0; before the drawing 1.3, smoke 8.1; card 8.8
    - 1.0 `TremorSounds.rattle < TremorSounds.tick < ClientNuclear.tick [Level.dimensionType]`
    - 1.0 `FarTops.add < GameBlocks.top < GameBlocks.lone [Long2ObjectOpenHashMap.rehash]`
    - 1.0 `DustTop.top < OurLand.top < ClientBlocks.nearest [Heightmap.getFirstAvailable]`
    - 1.0 `DustTop.top < OurLand.top < ClientBlocks.nearest [LevelChunkSection.getBlockState]`
    - 1.0 `TerrainTiles$Layer.peek < TerrainTiles.column < TerrainTiles.height [Long2ObjectOpenHashMap.get]`
    - 1.0 `TerrainTiles.column < TerrainTiles.height < OurLand.floor`
    - 1.0 `TerrainTiles$Layer.peek < TerrainTiles.column < TerrainTiles.dustGround`
    - 1.0 `MatterStream.image < OpenAir.send < OpenAir.load [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
- round 2, **frame 11.5 ms** at 0.08 s: processor 11.4, all threads stood still 0.0; before the drawing 0.2, smoke 8.1; card 8.9
    - 1.1 `OpenAir.fill < OpenAir.load < OpenAir.update`
    - 1.1 `GasBricks$Sent.<init> < GasBricks.send < GasBricks.first`
    - 1.1 `TerrainTiles$Layer.peek < TerrainTiles.column < TerrainTiles.dustGround [Long2ObjectOpenHashMap.get]`
    - 1.1 `DustTop.top < OurLand.top < ClientBlocks.nearest [PalettedContainer.get]`
    - 1.1 `FarTops.add < GameBlocks.top < GameBlocks.lone [Long2ObjectOpenHashMap.insert]`
    - 1.1 `DustTop.top < OurLand.top < ClientBlocks.nearest [SimpleBitStorage.get]`
    - 1.1 `FarTops.get < GameBlocks.top < GameBlocks.lone [Long2ObjectOpenHashMap.get]`
    - 1.1 `game: LevelRenderer.renderLevel > 6.ioctl`
- round 2, **client tick 4.3 ms** at 1.23 s: processor 1.5, all threads stood still 0.0
    - 1.5 `game: Entity.updateFluidOnEyes`
- round 2, **client tick 3.6 ms** at 2.68 s: processor 3.2, all threads stood still 0.0
    - 1.1 `FlashSounds.roar < FlashSounds.tick < ClientNuclear.tick [so.CodeCache::make_marked_nmethods_deoptimized]`
    - 1.1 `game: BiomeManager.getFiddle > Math.floorMod`
    - 1.1 `FlashSounds.roar < FlashSounds.tick < ClientNuclear.tick [so.CodeHeap::next_used]`
- round 2, **client tick 2.6 ms** at 1.48 s: processor 2.6, all threads stood still 0.0
    - 0.9 `GroundChanges.since < FireStorm.survey < FireStorms.tick [so.frame::sender]`
    - 0.9 `FireStorm.nearestFirst < FireStorm.survey < FireStorms.tick`
    - 0.9 `game: PalettedContainer.get`
- round 2, **client tick 2.3 ms** at 0.00 s: processor 2.3, all threads stood still 0.0
    - 0.8 `TremorSounds.rattle < TremorSounds.tick < ClientNuclear.tick [Vec3i.getY]`
    - 0.8 `game: LevelChunk.getBlockState`
    - 0.8 `FlashAftermath$Emp.scan < FlashAftermath$Emp.tick < Effects.run`
- round 2, **client tick 1.5 ms** at 0.68 s: processor 1.1, all threads stood still 0.0
- round 2, **server tick 58.3 ms** at 2.43 s: processor 13.7, all threads stood still 44.8 (G1CollectForAllocation 44.8)
    - 4.2 `game: PalettedContainer.swapPalette`
    - 3.2 `game: ChunkSerializer.write > .itable stub`
    - 2.1 `game: PalettedContainer.pack`
    - 1.1 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.1 `game: HashMapPalette.getEntries > Iterators$ArrayItr.get`
    - 1.1 `game: ChunkSerializer.write > Encoder.encodeStart`
    - 1.1 `game: ServerLevel.tickNonPassenger > .itable stub`
- round 2, **server tick 51.2 ms** at 2.33 s: processor 51.2, all threads stood still 0.0
    - 21.7 `game: PalettedContainer.swapPalette`
    - 7.9 `game: PalettedContainer.pack`
    - 2.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 2.0 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
    - 2.0 `game: SimpleBitStorage.unpack`
    - 1.0 `game: CrudeIncrementalIntIdentityHashBiMap.<init>`
    - 1.0 `game: ServerChunkCache.tickChunks`
    - 1.0 `game: Level.dimensionType`
- round 2, **server tick 50.9 ms** at 2.38 s: processor 50.9, all threads stood still 0.0
    - 21.9 `game: PalettedContainer.swapPalette`
    - 8.0 `game: PalettedContainer.pack`
    - 2.0 `game: ChunkSerializer.write > .itable stub`
    - 1.0 `game: SimpleBitStorage.<init>`
    - 1.0 `AreaLoader.drainReleases < AreaLoader.tick < StrikeWorld.onLevelTick [ChunkMap.getUpdatingChunkIfPresent]`
    - 1.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.0 `DiskStatus.of < NuclearWorld.onChunkSave < 0x000079a7d0f9a900.accept [ResourceLocation.equals]`
    - 1.0 `game: ProcessorMailbox.registerForExecution > SynchronousQueue$Transferer.xferLifo`
- round 2, **server tick 47.5 ms** at 2.53 s: processor 47.5, all threads stood still 0.0
    - 15.1 `game: PalettedContainer.swapPalette`
    - 4.0 `game: ChunkSerializer.write > .itable stub`
    - 4.0 `game: PalettedContainer.pack`
    - 3.0 `game: ChunkSerializer.write`
    - 3.0 `game: SimpleBitStorage.unpack`
    - 2.0 `game: ChunkSerializer.write > DataResult$Instance.ap2`
    - 1.0 `game: ChunkSerializer.write > RecordCodecBuilder$Instance$4.encode`
    - 1.0 `game: SimpleBitStorage.<init>`
- round 2, **server tick 40.3 ms** at 2.49 s: processor 40.2, all threads stood still 0.0
    - 13.1 `game: PalettedContainer.swapPalette`
    - 3.0 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
    - 3.0 `game: ChunkSerializer.write > .itable stub`
    - 3.0 `game: SimpleBitStorage.unpack`
    - 2.0 `game: PalettedContainer.pack`
    - 1.0 `game: Brain.getRunningBehaviors`
    - 1.0 `game: SimpleBitStorage.<init>`
    - 1.0 `game: ZeroBitStorage.unpack > Arrays.fill`

</details>

<details><summary>city: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| ours: before the frame | 0.00 | 0.02 | 0.0 | 0.0 | 0.1 | 536.6 | 14702.2 | 0.0 | 3.9 |
| game: after_sky | 0.01 | 0.11 | 3.0 | 0.0 | 2.1 | 244.0 | 160.0 | 0.0 | 13.4 |
| game: after_solid_blocks | 0.04 | 0.05 | 9.5 | 0.0 | 0.0 | 5546.5 | 3286.2 | 0.0 | 5.3 |
| ours: at after_cutout_blocks | 0.03 | 0.03 | 0.5 | 1.9 | 0.8 | 1801.9 | 1802.6 | 0.0 | 1.6 |
| game: after_entities | 0.02 | 0.31 | 15.5 | 0.0 | 15.5 | 163207.0 | 163207.0 | 0.0 | 31.4 |
| game: after_particles | 0.00 | 0.03 | 0.3 | 0.0 | 0.3 | 34842.0 | 34842.0 | 0.0 | 9.5 |
| layer, gathering | 0.00 | 0.14 | 0.6 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 6.2 |
| nuclear, gathering | 0.00 | 0.02 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| models | 0.00 | 0.09 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 4.2 |
| models, depth | 0.04 | 0.05 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 0.7 |
| water | 0.05 | 0.07 | 1.0 | 0.0 | 6.1 | 3168.3 | 48.0 | 0.0 | 0.8 |
| ball | 0.05 | 0.04 | 1.0 | 0.0 | 1.0 | 21211.0 | 10629.5 | 0.0 | 0.8 |
| composite | 0.16 | 0.08 | 1.1 | 0.0 | 1.1 | 833.3 | 51.0 | 0.2 | 4.0 |
| heat | 0.10 | 0.04 | 1.0 | 0.0 | 1.0 | 10629.5 | 5338.8 | 0.0 | 0.8 |
| smoke | 3.19 | 0.98 | 1.0 | 31.2 | 1.1 | 10658.2 | 97300.7 | 1.2 | 112.6 |
| probes | 0.09 | 0.05 | 1.6 | 0.0 | 2.5 | 5441.0 | 113.1 | 0.0 | 1.3 |
| quads | 0.06 | 0.11 | 3.1 | 0.0 | 5.2 | 52058.6 | 26679.1 | 0.0 | 2.3 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| rest | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |
| light: rays | 0.11 | 0.04 | 1.3 | 0.0 | 1.3 | 62.8 | 62.8 | 0.0 | 1.1 |
| light: filter | 0.03 | 0.01 | 0.7 | 0.0 | 0.7 | 31.4 | 31.4 | 0.0 | 0.5 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `RuinWindow.props` (ruins) | 40.3 |
| background - `Blast$Solver.run` (ruins) | 32.0 |
| background - `ChunkShot$Sec.layers` (ruins) | 22.7 |
| render frame `GlKeep.<init>` (smoke) | 22.1 |
| background - `Blast$Solver.<init>` (ruins) | 16.9 |
| render frame `GasBricks.leave` (smoke) | 16.3 |
| background - `Collapse.land` (ruins) | 16.1 |
| render frame `MatterGl.run` (smoke) | 15.1 |
| background - `GasBricks$Cells.brick` (smoke) | 15.0 |
| render frame `CloudModel.logLine` (nuke-server) | 14.0 |
| render frame `GasBricks$Columns.has` (smoke) | 14.0 |
| background - `BrickCells.join` (smoke) | 13.4 |
| render frame `GasBricks.dependents` (smoke) | 11.9 |
| render frame `Touch.reaches` (smoke) | 11.1 |
| render frame `NukePass.quad` (fx-passes) | 10.4 |
| render frame `OwnShader.apply` (scene) | 10.1 |
| render frame `SceneDepth.update` (scene) | 10.0 |
| background - `RuinWindow.top` (ruins) | 9.5 |

| garbage | MB/s |
|---|---|
| background `BrickCells$Grid.<init>` (smoke): [F | 14.58 |
| render `GasBricks.leave` (smoke): [J | 3.43 |
| background `RuinWindow.<init>` (ruins): [I | 3.17 |
| background `Collapse.land` (ruins): [D | 2.82 |
| background `RuinWindow.spread` (ruins): [S | 2.47 |
| render `GasBricks.leave` (smoke): it.unimi.dsi.fastutil.longs.LongArrayList | 2.44 |
| background `RuinWrite.checkLight` (ruins): [J | 2.08 |
| background `Blast$Solver.<init>` (ruins): [I | 1.99 |
| render `MushroomModel.shape` (nuke-server): ua.zentix.incoming.nuclear.model.MushroomModel$Shape | 1.95 |
| server `RuinContext.shadow` (ruins): [I | 1.90 |
| render `GasBricks.send` (smoke): ua.zentix.matter.blocks.GasBricks$Sent | 1.90 |
| render `FrameChain.read` (the bench itself): [J | 1.70 |

</details>

<details><summary>city: the longest frames and ticks, and what stood in each</summary>

- round 1, **frame 55.7 ms** at 4.31 s: processor 13.7, all threads stood still 43.1 (G1TryInitiateConcMark 43.1); before the drawing 46.8, ball 1.1, smoke 1.7; card 11.3
    - 1.0 `BlackBody.xyz < BlackBody.light < NukeRings.frame [FdLibm$Expm1.compute]`
    - 1.0 `CloudModel.logLine < CloudModel.riseTau < CloudModel.way`
    - 1.0 `game: so.Method::is_method_handle_intrinsic`
    - 1.0 `game: so.BarrierSetNMethod::nmethod_entry_barrier(nmethod*)::OopKeepAliveClosure::do_oop`
    - 1.0 `FireRoar.add < NukeAfter.storm < NukeAfter.measure`
    - 1.0 `HalfPass$Plan.oneTrailOnePass < HalfPass$Plan.classify < HalfPass.draw`
    - 1.0 `NukePass.fire < NukePass.draw < FxLayer.draw [./memfd:/.glXXXXXX (deleted)]`
    - 1.0 `game: LevelHeightAccessor.isOutsideBuildHeight`
- round 1, **frame 42.6 ms** at 2.32 s: processor 4.9, all threads stood still 37.7 (G1CollectForAllocation 37.7); before the drawing 0.9, smoke 40.3; card 35.0
    - 1.2 `NukePass.quad < NukePass.draw < FxLayer.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.2 `game: Minecraft.handler$zcl000$sodium$preRender > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.2 `MatterPicture.tiles < MatterPicture.draw < MatterDraw.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.2 `Country.spread < Country.of < Waves.lay`
- round 1, **frame 16.9 ms** at 18.44 s: processor 2.6, all threads stood still 14.3 (G1CollectForAllocation 14.3); before the drawing 0.9, game: gui 14.3; card 5.7
    - 0.9 `NukePall.sky < NukePall.sun < OurSurroundings.sky [FastCubicSampler.sampleColor]`
    - 0.9 `game: LevelRenderer.renderSky > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 0.9 `game: Minecraft.runTick > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
- round 1, **frame 15.3 ms** at 0.21 s: processor 15.2, all threads stood still 0.0; before the drawing 0.2, smoke 12.5; card 11.7
    - 3.0 `MatterGl.buffer < MatterSight.<init> < MatterDraw.tell [.[vdso]]`
    - 2.0 `MatterGl.buffer < MatterSight.<init> < MatterDraw.tell [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `BallGround.keep < BallGround.update < BallShadow.prepare [.vectorizedMismatch]`
    - 1.0 `TerrainTiles$Layer.peek < TerrainTiles.column < TerrainTiles.dustGround [Long2ObjectOpenHashMap.get]`
    - 1.0 `MatterEngine.walls < MatterEngine.open < MatterEngine.opening`
    - 1.0 `BallMeter.pixels < 0x00007f112d930000.run < Readback.rehearse [./usr/lib/x86_64-linux-gnu/libc.so.6]`
    - 1.0 `game: LevelRenderer.renderSky > ./usr/lib/x86_64-linux-gnu/libc.so.6`
    - 1.0 `MatterEngine.walls < MatterEngine.open < MatterEngine.opening [Unsafe.getIntUnaligned]`
- round 1, **frame 15.1 ms** at 0.19 s: processor 13.3, all threads stood still 0.0; before the drawing 2.2, game: after_sky 2.0, smoke 8.1; card 10.6
    - 2.0 `TerrainTiles.pack < TerrainTiles$Layer.peek < TerrainTiles.column`
    - 1.0 `ClientBlocks.nearest < ClientBlocks.ground < ClientGas.ground [ClientChunkCache$Storage.getIndex > Math.floorMod]`
    - 1.0 `DustTop.canopy < DustTop.top < OurLand.top [ResourceLocation.equals > String.equals]`
    - 1.0 `GasBricks.read < ClientGas.read < GameBlocks.read [6.__clock_gettime]`
    - 1.0 `DustTop.top < OpenAir.surface < OpenAir.fill [Heightmap.getFirstAvailable]`
    - 1.0 `game: ClientChunkCache$Storage.getChunk`
    - 1.0 `DustTop.canopy < DustTop.top < OurLand.top [BlockBehaviour$BlockStateBase.getBlock]`
    - 1.0 `DustTop.canopy < DustTop.top < OurLand.top [Holder$Reference.is > ImmutableCollections$SetN.probe]`
- round 1, **client tick 5.7 ms** at 1.48 s: processor 5.7, all threads stood still 0.0
    - 3.8 `FireStorm.nearestFirst < FireStorm.survey < FireStorms.tick`
    - 1.0 `FireStorm.nearestFirst < FireStorm.survey < FireStorms.tick [DualPivotQuicksort.mixedInsertionSort]`
    - 1.0 `game: PalettedContainer.get`
- round 1, **client tick 4.3 ms** at 21.03 s: processor 4.1, all threads stood still 0.0
    - 1.0 `game: Biome.getModifiedSpecialEffects > ModifiableBiomeInfo$BiomeInfo.effects`
    - 1.0 `FrightVoices.tick < FrightPose.tick < IncomingClient.tick [so.Dictionary::find_class]`
    - 1.0 `FrightVoices.speak < FrightVoices.tick < FrightPose.tick [so.CodeCache::make_marked_nmethods_deoptimized]`
    - 1.0 `FrightVoices.speak < FrightVoices.tick < FrightPose.tick [so.CodeHeap::next_used]`
- round 1, **client tick 3.2 ms** at 0.00 s: processor 3.2, all threads stood still 0.0
    - 1.6 `game: LinearCongruentialGenerator.next`
    - 1.6 `Detonation.hashCode < Detonation.laws < Detonation.front [Vec3.hashCode]`
- round 1, **client tick 3.2 ms** at 19.44 s: processor 3.0, all threads stood still 0.0
    - 1.0 `Fragments$Fragment.tick [LevelChunk.getBlockState]`
    - 1.0 `SoundFilters.air < AmbientLoop.set < NukeAfter.loop [.libmPow]`
    - 1.0 `game: PalettedContainer.get`
- round 1, **client tick 3.1 ms** at 4.36 s: processor 3.1, all threads stood still 0.0
    - 1.0 `game: so.Method::is_method_handle_intrinsic`
    - 1.0 `FireRoar.add < NukeAfter.storm < NukeAfter.measure`
    - 1.0 `game: Scoreboard.getPlayersTeam > String.hashCode`
- round 1, **server tick 53.3 ms** at 5.78 s: processor 53.3, all threads stood still 0.0
    - 23.1 `game: PalettedContainer.swapPalette`
    - 5.0 `game: PalettedContainer.pack`
    - 3.0 `game: ChunkSerializer.write > .itable stub`
    - 1.0 `game: ChunkMap.scheduleUnload`
    - 1.0 `game: ThreadingDetector.checkAndLock > AbstractQueuedSynchronizer.compareAndSetState`
    - 1.0 `game: so.CodeHeap::findNMethod`
    - 1.0 `game: CompoundTag.put > HashMap.newNode`
    - 1.0 `AreaLoader.drainReleases < AreaLoader.tick < StrikeWorld.onLevelTick [ChunkMap$DistanceManager.isChunkToRemove > LongOpenHashSet.contains]`
- round 1, **server tick 51.9 ms** at 5.88 s: processor 51.8, all threads stood still 0.0
    - 20.9 `game: PalettedContainer.swapPalette`
    - 4.0 `game: PalettedContainer.pack`
    - 2.0 `game: SimpleBitStorage.<init>`
    - 2.0 `game: ThreadingDetector.checkAndUnlock > AbstractQueuedSynchronizer.compareAndSetState`
    - 2.0 `game: ChunkSerializer.write > .itable stub`
    - 2.0 `game: ListTag.updateType > .itable stub`
    - 1.0 `AreaLoader.drainReleases < AreaLoader.tick < StrikeWorld.onLevelTick [ChunkPos.asLong]`
    - 1.0 `game: ChunkPos$1.tryAdvance > .itable stub`
- round 1, **server tick 49.8 ms** at 5.98 s: processor 49.8, all threads stood still 0.0
    - 20.9 `game: PalettedContainer.swapPalette`
    - 3.0 `game: PalettedContainer.pack`
    - 3.0 `game: SimpleBitStorage.unpack`
    - 2.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 2.0 `game: ChunkSerializer.write > DataResult$Instance.ap2`
    - 1.0 `game: CrudeIncrementalIntIdentityHashBiMap.iterator > Iterators.filter`
    - 1.0 `game: ChunkSerializer.write > EnumMap$EnumMapIterator.hasNext`
    - 1.0 `game: ChunkSerializer.write > PairMapCodec.encode`
- round 1, **server tick 48.9 ms** at 6.03 s: processor 48.9, all threads stood still 0.0
    - 12.0 `game: PalettedContainer.swapPalette`
    - 7.0 `game: SimpleBitStorage.unpack`
    - 5.0 `game: PalettedContainer.pack`
    - 2.0 `game: ChunkSerializer.write > PrimitiveCodec.encode`
    - 1.0 `game: SimpleBitStorage.<init>`
    - 1.0 `game: NbtOps$ListCollector.acceptAll > .itable stub`
    - 1.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.0 `game: ChunkSerializer.write > ./usr/lib/x86_64-linux-gnu/libc.so.6`
- round 1, **server tick 48.4 ms** at 6.18 s: processor 48.4, all threads stood still 0.0
    - 17.8 `game: PalettedContainer.swapPalette`
    - 5.9 `game: PalettedContainer.pack`
    - 3.0 `game: PalettedContainer.codec`
    - 2.0 `game: SimpleBitStorage.<init>`
    - 2.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 2.0 `game: ThreadingDetector.checkAndLock`
    - 2.0 `game: SimpleBitStorage.unpack`
    - 1.0 `ChunkSaves.relightPalette < ChunkSaves.onSave < 0x00007f112cf95490.accept [CompoundTag.getTagType > HashMap$TreeNode.find]`
- round 2, **frame 52.5 ms** at 5.92 s: processor 3.9, all threads stood still 48.6 (G1CollectForAllocation 48.6); before the drawing 0.1, water 48.9, smoke 1.5; card 45.0
    - 1.0 `OpenAir.fill < OpenAir.load < OpenAir.update`
    - 1.0 `HalfPass.uploadRects < HalfPass.draw < FxLayer.draw [ScopedMemoryAccess.putFloatInternal]`
    - 1.0 `game: LevelRenderer.renderSky > GL15C.glBindBuffer`
    - 1.0 `GasBricks$Columns.column < GasBricks.first < GasBricks.read`
- round 2, **frame 43.6 ms** at 1.46 s: processor 4.6, all threads stood still 39.0 (G1TryInitiateConcMark 39.0); before the drawing 1.5, smoke 40.2; card 36.3
    - 1.1 `game: Minecraft.handler$zcl000$sodium$preRender > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.1 `game: so.BarrierSetNMethod::supports_entry_barrier`
    - 1.1 `game: EntityRenderer.prepareVertices`
    - 1.1 `MatterGl.run < MatterPicture.shadow < MatterPicture.shine [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
- round 2, **frame 22.7 ms** at 19.59 s: processor 9.4, all threads stood still 13.2 (G1TryInitiateConcMark 13.2); before the drawing 2.2, smoke 18.3; card 20.4
    - 0.9 `GameBlocks.estimate < GameBlocks.fill < MatterEngine.open`
    - 0.9 `GasBricks.leave < GasBricks.read < ClientGas.read [Long2ObjectOpenHashMap.containsKey]`
    - 0.9 `CloudModel.logLine < CloudModel.power < CloudModel.way`
    - 0.9 `game: ParticleEngine.tick`
    - 0.9 `EyeShieldHand.late < 0x000079a7d0fb6190.accept`
    - 0.9 `FarTops.get < GameBlocks.top < GameBlocks.lone`
    - 0.9 `game: so.nmethod::oops_do`
    - 0.9 `FarTops.lent < GameBlocks.top < GameBlocks.lone [.jlong_disjoint_arraycopy]`
- round 2, **frame 16.5 ms** at 0.10 s: processor 16.4, all threads stood still 0.0; before the drawing 2.6, smoke 8.2; card 9.7
    - 1.0 `ClientBlocks.nearest < ClientBlocks.ground < ClientGas.ground`
    - 1.0 `GameBlocks.held < GameBlocks.chunk < GameBlocks.lone`
    - 1.0 `DustTop.top < OurLand.top < ClientBlocks.nearest [SimpleBitStorage.cellIndex]`
    - 1.0 `BallGround.pieces < BallGround.send < BallGround.update`
    - 1.0 `FlashMarksClient.rebuilt < FlashMarksClient$Received.drawn < FlashMarksClient$Received.run`
    - 1.0 `FarTops.add < GameBlocks.top < GameBlocks.lone [Long2ObjectOpenHashMap.insert]`
    - 1.0 `ClientSounds.tick < IncomingClient.tick < 0x000079a7d0fa8fb8.accept [HashMap.putVal]`
    - 1.0 `GameBlocks$Columns.at < GameBlocks$Columns.go < GameBlocks.ready`
- round 2, **frame 14.7 ms** at 0.21 s: processor 14.7, all threads stood still 0.0; before the drawing 0.2, smoke 12.1; card 11.1
    - 2.9 `MatterGl.buffer < MatterSight.<init> < MatterDraw.tell [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 2.0 `FarTops.get < GameBlocks.top < GameBlocks.lone [Long2ObjectOpenHashMap.get]`
    - 2.0 `MatterGl.buffer < MatterSight.<init> < MatterDraw.tell [.[vdso]]`
    - 1.0 `Matter.showed < Matter.advance < MatterDraw.draw [DoubleToDecimal.append8Digits]`
    - 1.0 `Brick.lids < MatterEngine.open < MatterEngine.opening [ScopedMemoryAccess.getByteInternal]`
    - 1.0 `HeatPass.copyFrame < HeatPass.draw < FxLayer.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.0 `MatterEngine.seams < MatterEngine.settle < 0x000079a7d18a4450.run [Spliterators$IteratorSpliterator.estimateSize]`
    - 1.0 `BallGround.read < BallGround.update < BallShadow.prepare`
- round 2, **client tick 4.5 ms** at 20.99 s: processor 4.3, all threads stood still 0.0
    - 1.1 `OpenBox.clear < Fragments$Fragment.move < Fragments$Fragment.tick [ClientChunkCache.isValidChunk]`
    - 1.1 `FrightVoices.speak < FrightVoices.tick < FrightPose.tick [6.__pthread_mutex_unlock]`
    - 1.1 `FrightVoices.speak < FrightVoices.tick < FrightPose.tick [so.nmethod::is_unloading]`
    - 1.1 `FrightVoices.speak < FrightVoices.tick < FrightPose.tick [so.CodeHeap::next_used]`
- round 2, **client tick 4.4 ms** at 1.50 s: processor 4.4, all threads stood still 0.0
    - 0.9 `game: .flush_icache_stub`
    - 0.9 `game: so.Assembler::locate_operand`
    - 0.9 `FireStorm.nearestFirst < FireStorm.survey < FireStorms.tick [DualPivotQuicksort.mixedInsertionSort]`
    - 0.9 `FireStorm.nearestFirst < FireStorm.survey < FireStorms.tick [DualPivotQuicksort.sort]`
    - 0.9 `FireStorm.nearestFirst < FireStorm.survey < FireStorms.tick`
- round 2, **client tick 4.1 ms** at 19.74 s: processor 3.8, all threads stood still 0.0
    - 0.9 `SoundFilters.update < FlashSounds$Sky.tick [BlockableEventLoop.tell > 6.pthread_cond_signal]`
    - 0.9 `ShockAtBody.<init> < ShockAtBody.arriving < NearLitter.front`
    - 0.9 `Fragments$Fragment.move < Fragments$Fragment.tick [AxisCycle$2.cycle]`
    - 0.9 `SoundFilters.openRays < SoundFilters.openToward < WaveVoice.lead [LevelReader.getChunk]`
- round 2, **client tick 2.9 ms** at 0.00 s: processor 2.9, all threads stood still 0.0
    - 1.0 `Detonation.laws < Detonation.front < Detonation.arrivalTicks [Collections$SynchronizedMap.computeIfAbsent]`
    - 1.0 `FlashAftermath$Emp.scan < FlashAftermath$Emp.tick < Effects.run`
    - 1.0 `game: CollisionGetter.noCollision > AbstractIterator.hasNext`
- round 2, **client tick 2.4 ms** at 19.69 s: processor 2.3, all threads stood still 0.0
    - 0.8 `NuclearHaze.gather < NuclearHaze.columns < FireStorms.give`
    - 0.8 `Fragments$Fragment.move < Fragments$Fragment.tick [PalettedContainer.get]`
    - 0.8 `game: UnderwaterAmbientSoundHandler.tick`
- round 2, **server tick 97.8 ms** at 5.88 s: processor 49.3, all threads stood still 48.6 (G1CollectForAllocation 48.6)
    - 19.1 `game: PalettedContainer.swapPalette`
    - 5.0 `game: SimpleBitStorage.unpack`
    - 3.0 `game: ChunkSerializer.write > .itable stub`
    - 2.0 `game: LayerLightSectionStorage.getDataLayerData > Long2ObjectFunctions$SynchronizedFunction.get`
    - 1.0 `TerrainSurvey.onChunkUnload < 0x000079a7d0f86ca8.accept [SimpleBitStorage.get]`
    - 1.0 `game: so.CodeHeap::findNMethod`
    - 1.0 `game: SectionStorage.get > Long2ObjectOpenHashMap.get`
    - 1.0 `game: ChunkSerializer.write > DataResult.unbox`
- round 2, **server tick 53.4 ms** at 5.78 s: processor 53.4, all threads stood still 0.0
    - 23.7 `game: PalettedContainer.swapPalette`
    - 6.9 `game: PalettedContainer.pack`
    - 2.0 `game: ChunkSerializer.write > .itable stub`
    - 2.0 `game: HashMapPalette.getEntries > AbstractIndexedListIterator.hasNext`
    - 1.0 `game: ChunkSerializer.write > ImmutableList$Builder.<init>`
    - 1.0 `game: SectionStorage.get > Long2ObjectOpenHashMap.get`
    - 1.0 `game: ChunkMap.save > .itable stub`
    - 1.0 `game: ChunkSerializer.write > RecordCodecBuilder$2.encode`
- round 2, **server tick 49.3 ms** at 6.08 s: processor 49.2, all threads stood still 0.0
    - 14.1 `game: PalettedContainer.swapPalette`
    - 6.0 `game: PalettedContainer.pack`
    - 4.0 `game: ChunkSerializer.write > .itable stub`
    - 3.0 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
    - 1.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.0 `game: PalettedContainer.pack > so.TypeArrayKlass::allocate_common`
    - 1.0 `game: HashMapPalette.getEntries > Iterators$ArrayItr.get`
    - 1.0 `game: ThreadingDetector.checkAndLock > ReentrantLock$NonfairSync.initialTryLock`
- round 2, **server tick 49.0 ms** at 6.03 s: processor 48.9, all threads stood still 0.0
    - 18.0 `game: PalettedContainer.swapPalette`
    - 5.0 `game: PalettedContainer.pack`
    - 2.0 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
    - 2.0 `game: ChunkSerializer.write > .itable stub`
    - 1.0 `game: ByteTag.valueOf`
    - 1.0 `game: SimpleBitStorage.<init>`
    - 1.0 `game: SectionStorage.get > Long2ObjectOpenHashMap.get`
    - 1.0 `game: so.StackWalker::walkVM`
- round 2, **server tick 48.0 ms** at 6.18 s: processor 48.0, all threads stood still 0.0
    - 22.0 `game: PalettedContainer.swapPalette`
    - 6.0 `game: PalettedContainer.pack`
    - 2.0 `game: ChunkSerializer.write > Codec$16.write`
    - 2.0 `game: SimpleBitStorage.unpack`
    - 1.0 `game: SimpleBitStorage.<init>`
    - 1.0 `game: HashMapPalette.getEntries > Iterators$5.computeNext`
    - 1.0 `game: SectionStorage.remove > HashCommon.mix`
    - 1.0 `TerrainSurvey.onChunkUnload < 0x000079a7d0f86ca8.accept [LevelReader.getMinBuildHeight]`

</details>

<details><summary>first: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| ours: before the frame | 0.00 | 0.06 | 0.0 | 0.0 | 0.2 | 1591.2 | 20073.6 | 0.0 | 2.2 |
| game: after_sky | 0.01 | 0.14 | 3.0 | 0.0 | 2.1 | 228.6 | 160.0 | 0.0 | 20.0 |
| game: after_solid_blocks | 0.07 | 0.11 | 8.2 | 0.0 | 0.1 | 7816.1 | 4052.9 | 0.0 | 11.1 |
| ours: at after_cutout_blocks | 0.09 | 0.10 | 1.7 | 6.1 | 2.6 | 12230.4 | 12179.0 | 0.0 | 4.6 |
| game: after_entities | 0.07 | 0.36 | 17.5 | 0.0 | 17.5 | 168007.7 | 168007.7 | 0.0 | 30.5 |
| ours: at after_block_entities | 0.01 | 0.02 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.5 |
| game: after_translucent_blocks | 0.01 | 0.02 | 0.3 | 0.0 | 0.3 | 663.0 | 663.0 | 0.0 | 1.4 |
| game: after_particles | 0.02 | 0.12 | 0.9 | 0.0 | 0.9 | 126673.3 | 126673.3 | 0.0 | 28.0 |
| layer, gathering | 0.00 | 0.17 | 0.4 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 7.5 |
| nuclear, gathering | 0.00 | 0.03 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| light: reading land | 0.00 | 0.03 | 0.0 | 0.0 | 0.3 | 245.8 | 122.9 | 0.0 | 0.0 |
| models | 0.00 | 0.11 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 5.4 |
| models, depth | 0.05 | 0.06 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 0.7 |
| water | 0.06 | 0.08 | 1.0 | 0.0 | 6.1 | 3173.2 | 48.0 | 0.0 | 0.9 |
| ball | 0.06 | 0.04 | 1.0 | 0.0 | 1.0 | 5247.1 | 2647.5 | 0.0 | 0.8 |
| composite | 0.17 | 0.09 | 1.0 | 0.0 | 1.1 | 580.6 | 50.2 | 0.1 | 1.2 |
| heat | 0.11 | 0.05 | 1.0 | 0.0 | 1.0 | 2647.5 | 1347.8 | 0.0 | 0.8 |
| smoke | 1.93 | 0.88 | 1.0 | 21.1 | 1.3 | 11502.8 | 132845.7 | 1.1 | 84.2 |
| probes | 0.24 | 0.06 | 1.6 | 0.0 | 2.6 | 4867.2 | 103.8 | 0.0 | 1.4 |
| quads | 0.05 | 0.10 | 2.4 | 0.0 | 4.1 | 40529.0 | 20876.2 | 0.0 | 1.9 |
| game: hand and end of the world | 0.01 | 0.03 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.3 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| ours: gui concussion | 0.01 | 0.03 | 0.4 | 0.0 | 0.4 | 17.8 | 17.8 | 0.0 | 0.2 |
| rest | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |
| light: rays | 0.05 | 0.03 | 0.8 | 0.0 | 0.8 | 39.7 | 39.7 | 0.0 | 0.8 |
| light: filter | 0.02 | 0.01 | 0.4 | 0.0 | 0.4 | 19.9 | 19.9 | 0.0 | 0.3 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `Blast$Solver.<init>` (ruins) | 139.0 |
| background - `Blast$Solver.decide` (ruins) | 128.5 |
| background - `Collapse.land` (ruins) | 118.2 |
| background - `Blast$Solver.skyAir` (ruins) | 117.1 |
| background - `Collapse.distances` (ruins) | 109.3 |
| background - `Collapse.props` (ruins) | 96.0 |
| background - `ChunkShot$Sec.layers` (ruins) | 73.6 |
| background - `Collapse.idx` (ruins) | 68.4 |
| background - `Blast$Solver.run` (ruins) | 66.8 |
| background - `Collapse.<init>` (ruins) | 62.7 |
| background - `ChunkShot.land` (ruins) | 59.1 |
| background - `ThermalShadow.windowLine` (ruins) | 54.9 |
| background - `Collapse.support` (ruins) | 46.6 |
| background - `RuinWindow.props` (ruins) | 37.1 |
| background - `Blast$Solver.topOr` (ruins) | 35.7 |
| background - `Collapse.alone` (ruins) | 33.9 |
| background - `Bare.of` (scars) | 32.1 |
| background - `BrickCells.join` (smoke) | 29.9 |

| garbage | MB/s |
|---|---|
| background `BrickCells$Grid.<init>` (smoke): [F | 27.29 |
| background `BrickCells.join` (smoke): [Z | 6.03 |
| background `RuinWindow.spread` (ruins): [S | 5.81 |
| render `MushroomModel.shape` (nuke-server): ua.zentix.incoming.nuclear.model.MushroomModel$Shape | 4.25 |
| server `RuinContext.shadow` (ruins): [I | 3.54 |
| background `BrickCells.of` (smoke): [B | 3.23 |
| background `RuinWindow.<init>` (ruins): [I | 2.98 |
| server `BlockLighting$Batch.advance` (work): [I | 2.72 |
| background `RuinPlanner.flash` (ruins): ua.zentix.incoming.nuclear.world.RuinPlanner$Sections | 2.52 |
| render `GasBricks.send` (smoke): ua.zentix.matter.blocks.GasBricks$Sent | 2.45 |
| render `Country.of` (smoke): [D | 2.20 |
| background `Blast$Solver.<init>` (ruins): [D | 2.07 |

</details>

<details><summary>first: the longest frames and ticks, and what stood in each</summary>

- round 1, **frame 92.5 ms** at 3.33 s: processor 27.1, all threads stood still 36.5 (G1TryInitiateConcMark 36.5); before the drawing 29.8, ours: before the frame 10.6, game: after_sky 1.2, game: after_solid_blocks 2.9, light: reading land 1.8, smoke 40.5; card 51.6
    - 1.7 `NukeSounds$Schedule.clatter < NukeSounds$Schedule.clatterTick < NukeSounds$Schedule.tick [ArrayList$Itr.checkForComodification]`
    - 1.7 `game: ChunkSkyLightSources.index`
    - 1.7 `Sweep.paint < Sweep.draw < WaveFalls.draw [so.InterpreterRuntime::frequency_counter_overflow]`
    - 1.7 `game: 0x000079a7d17f72f8.get`
    - 1.7 `PallField.haze < PallField.over < NukePall.tick`
    - 1.7 `NukePass.quad < BallShadow.draw < NukePass.draw [so.geti]`
    - 1.7 `GlKeep.<init> < MatterDraw.draw < Matter.draw [6.getpid]`
    - 1.7 `BallGround.again < BallGround.update < BallShadow.prepare`
- round 1, **frame 81.3 ms** at 0.85 s: processor 18.0, all threads stood still 29.0 (G1TryInitiateConcMark 28.8, ICBufferFull 0.3); before the drawing 12.4, ours: before the frame 5.3, game: after_solid_blocks 3.5, light: reading land 4.3, light: rays 4.3, composite 32.0, smoke 15.2; card 60.9
    - 2.8 `FarTops.get < GameBlocks.top < GameBlocks.lone [Long2ObjectOpenHashMap.get]`
    - 1.4 `DustTop.canopy < DustTop.top < OpenAir.surface [BlockBehaviour$BlockStateBase.getBlock]`
    - 1.4 `TerrainTiles$Layer.peek < TerrainTiles.column < TerrainTiles.height [HashCommon.mix]`
    - 1.4 `RuinsAhead.frame [LongLinkedOpenHashSet$SetIterator.nextLong]`
    - 1.4 `S2C$RuinAhead.z < WaveFalls$Due.of < WaveFalls.frame`
    - 1.4 `GasBricks$Read.look < GasBricks$Read.absent < GasBricks.send`
    - 1.4 `TerrainTiles.pack < TerrainTiles$Layer.peek < TerrainTiles.column`
    - 1.4 `ClientStrikeClouds$Ledger.tick < ClientStrikeClouds.tick < FarRenderer.tick`
- round 1, **frame 64.6 ms** at 1.05 s: processor 24.3, all threads stood still 10.8 (G1PauseRemark 10.8); before the drawing 9.7, ours: before the frame 4.4, game: after_solid_blocks 30.4, game: after_entities 2.1, light: reading land 1.5, models 1.2, smoke 8.2, probes 2.6; card 13.2
    - 1.7 `SectionsAhead.copies < RuinsAhead.start < RuinsAhead.frame [so.klassVtable::update_inherited_vtable]`
    - 1.7 `BallGround.keep < BallGround.update < BallShadow.prepare [.vectorizedMismatch]`
    - 1.7 `GasBricks.flush < GasBricks.read < ClientGas.read [Arrays.copyOf]`
    - 1.7 `SectionsAhead.light < SectionsAhead$Copies.acquire < RuinsAhead.start [./usr/lib/x86_64-linux-gnu/libc.so.6]`
    - 1.7 `FarTops.add < GameBlocks.top < GameBlocks.lone [Long2ObjectOpenHashMap.insert]`
    - 1.7 `DustTop.top < OurLand.top < ClientBlocks.nearest`
    - 1.7 `Solids.read < BallShadow.draw < NukePass.draw`
    - 1.7 `Waves$Wave.open < Waves.sprays < MatterEngine.sprays [Math.min]`
- round 1, **frame 57.9 ms** at 0.93 s: processor 22.4, all threads stood still 0.0; before the drawing 12.7, ours: before the frame 2.3, game: after_sky 6.8, game: after_solid_blocks 8.1, game: after_entities 1.1, layer, gathering 2.4, light: reading land 1.5, models 9.8, heat 2.5, smoke 7.2; card 15.9
    - 1.9 `GameBlocks.held < GameBlocks.chunk < GameBlocks.lone`
    - 1.9 `Matter.failed`
    - 1.9 `OwnShader.apply < WaterDecal.draw < FxLayer.draw [ShaderInstance.apply > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.9 `FireStorm.fill < FireStorm.refresh < NukeHeat.storm`
    - 1.9 `BallGround.mips < BallGround.read < BallGround.update [HeapFloatBuffer.put]`
    - 1.9 `WaveFalls.near < WaveFalls.prepare < WaveFalls.frame`
    - 1.9 `FireballModel.maxRadius < CloudModel.start < MushroomModel.shape`
    - 1.9 `FarTops.get < GameBlocks.top < GameBlocks.lone [Long2ObjectOpenHashMap.get]`
- round 1, **frame 57.8 ms** at 0.36 s: processor 34.6, all threads stood still 0.0; before the drawing 14.6, game: after_solid_blocks 7.8, light: reading land 9.4, composite 1.1, smoke 20.5; card 41.9
    - 2.5 `TerrainTiles$Layer.peek < TerrainTiles.column < TerrainTiles.height [HashCommon.mix]`
    - 1.2 `TremorSounds.loose < TremorSounds.rattle < TremorSounds.tick`
    - 1.2 `FarTops.add < GameBlocks.top < GameBlocks.lone [Long2ObjectOpenHashMap.insert]`
    - 1.2 `HeatArea.sides < HeatArea.sphere < HeatArea.of [.I2C/C2I adapters]`
    - 1.2 `OpenAir.fill < OpenAir.load < OpenAir.update`
    - 1.2 `FarTops.add < GameBlocks.top < GameBlocks.lone [Long2ObjectOpenHashMap.rehash]`
    - 1.2 `Load.sent`
    - 1.2 `ClientBlocks.nearest < ClientBlocks.ground < ClientGas.ground [ClientChunkCache.isValidChunk]`
- round 1, **client tick 18.9 ms** at 1.16 s: processor 15.8, all threads stood still 0.0
    - 12.7 `NuclearHaze.gather < NuclearHaze.columns < FireStorms.give [Math.min]`
    - 1.6 `Effects.tick < IncomingClient.tick < 0x000079a7d0fa8fb8.accept [so.InstanceKlass::allocate_instance]`
    - 1.6 `game: Level.getEntities > ArrayList.<init>`
- round 1, **client tick 11.2 ms** at 3.26 s: processor 5.1, all threads stood still 0.0
    - 1.3 `game: LevelChunk.getBlockState`
    - 1.3 `WaveEvents.drain < ClientNuclear$Active.deliverPieces < ClientNuclear$Active.tick [0x000079a7d0e7d908.compare]`
    - 1.3 `NukeDust.ground < NukeDust.debris < ClientNuclear$Active.deliverPieces [ResourceLocation.hashCode > String.hashCode]`
    - 1.3 `NukeDust.debris < ClientNuclear$Active.deliverPieces < 0x000079a7d198b078.accept [so.Dictionary::find]`
- round 1, **client tick 10.7 ms** at 0.37 s: processor 4.3, all threads stood still 0.0
    - 2.2 `TremorSounds.loose < TremorSounds.rattle < TremorSounds.tick`
    - 2.2 `SoundFilters.update < AmbientLoop.tick [so.JVM_Clone]`
- round 1, **client tick 10.2 ms** at 4.00 s: processor 9.2, all threads stood still 0.0
    - 1.0 `game: SoundManager.play`
    - 1.0 `NukeSounds$Schedule.arrive < NukeSounds$Schedule.tick < ClientNuclear.tick [so.ClassVerifier::verify_method]`
    - 1.0 `Concussion.front < NukeSounds$Schedule.hit < NukeSounds$Schedule.tick [./usr/lib/x86_64-linux-gnu/libc.so.6]`
    - 1.0 `OpenBox.clear < Fragments$Fragment.move < Fragments$Fragment.tick`
    - 1.0 `game: ChunkAccess.getMinBuildHeight`
    - 1.0 `Deafness.ring < Deafness.tick < ClientNuclear.tick`
    - 1.0 `CameraShake.tremor < NukeSounds$Schedule.hit < NukeSounds$Schedule.tick [so.RuntimeBlob::RuntimeBlob]`
    - 1.0 `Fragments$Look.of < Fragments$Fragment.<init> < Fragments.torn [BlockRenderDispatcher.getBlockModelShaper]`
- round 1, **client tick 8.7 ms** at 0.01 s: processor 8.0, all threads stood still 0.0
    - 1.3 `FlashAftermath$Emp.scan < FlashAftermath$Emp.tick < Effects.run [.I2C/C2I adapters]`
    - 1.3 `game: .resolve_opt_virtual_call`
    - 1.3 `FireRoar.volume < NukeAfter.roar < NukeAfter.measure [so.InstanceKlass::module]`
    - 1.3 `FireField.<init> < NukeAfter.field < NukeAfter.tick`
    - 1.3 `game: SoundEngine.tickNonPaused > so.ClassFileParser::parse_classfile_attributes`
    - 1.3 `Air.sun < Air.of < SoundWeather.of`
- round 1, **server tick 61.4 ms** at 0.88 s: processor 7.3, all threads stood still 28.8 (G1TryInitiateConcMark 28.8)
    - 1.0 `game: ThreadingDetector.checkAndLock > AbstractQueuedSynchronizer.compareAndSetState`
    - 1.0 `game: tmp.WallClock::signalHandler`
    - 1.0 `game: ChunkMap.wrapOperation$zbf000$incoming$leaveTime > so.CodeHeap::find_blob`
    - 1.0 `game: Entity.level`
    - 1.0 `Ways$Steps.getNeighbors < Ways.find < MobPanic$Flee.path [FluidState.getType]`
    - 1.0 `PickHints.onPlayerTick < 0x000079a7d0f8da40.accept`
    - 1.0 `BlockLighting$Batch.advance < BlockLighting$Batch.step < UnitQueue.run [ProcessorMailbox.registerForExecution > 6.pthread_cond_signal]`
- round 1, **server tick 54.5 ms** at 4.58 s: processor 54.2, all threads stood still 0.0
    - 22.1 `game: PalettedContainer.swapPalette`
    - 8.0 `game: PalettedContainer.pack`
    - 1.0 `game: ChunkSerializer.write > Codec$16.write`
    - 1.0 `game: ChunkAccess.getBlockEntitiesPos > AbstractCollection.addAll`
    - 1.0 `game: SectionStorage.get > Long2ObjectOpenHashMap.get`
    - 1.0 `game: ChunkSerializer.write > DataResult.unbox`
    - 1.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.0 `game: so.InstanceKlass::jmethod_id_or_null`
- round 1, **server tick 47.7 ms** at 4.73 s: processor 47.7, all threads stood still 0.0
    - 12.9 `game: PalettedContainer.swapPalette`
    - 5.0 `game: PalettedContainer.pack`
    - 1.0 `game: SimpleBitStorage.<init>`
    - 1.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.0 `NuclearWorld.get < NuclearStrikes.onChunkUnload < 0x000079a7d0f94700.accept [MappedRegistry.containsValue > IdentityHashMap.containsKey]`
    - 1.0 `game: ChunkMap.scheduleUnload > CapabilityHooks.invalidateCapsOnChunkUnload`
    - 1.0 `game: PalettedContainer.codec > .itable stub`
    - 1.0 `game: Holder$Reference.toString > String.coder`
- round 1, **server tick 47.5 ms** at 1.88 s: processor 47.5, all threads stood still 0.0
    - 12.2 `game: Util.getNanos > .[vdso]`
    - 4.9 `game: Util.getNanos > JNI.invokeD`
    - 3.7 `game: Util.getNanos > so.glfwGetTime`
    - 1.2 `game: ChunkMap.scheduleUnload > CompletableFuture.uniWhenCompleteStage`
    - 1.2 `game: ListTag.<init> > ArrayList.<init>`
    - 1.2 `game: ChunkMap.processUnloads > ForkJoinTask.compareAndSetForkJoinTaskTag`
    - 1.2 `game: GenerationChunkHolder.getGenerationRefCount`
    - 1.2 `game: ChunkMap.scheduleUnload > CompletableFuture$UniCompletion.<init>`
- round 1, **server tick 47.4 ms** at 4.64 s: processor 47.2, all threads stood still 0.2 (ICBufferFull 0.2)
    - 15.7 `game: PalettedContainer.swapPalette`
    - 8.8 `game: PalettedContainer.pack`
    - 2.0 `game: tmp.CallTraceStorage::put`
    - 2.0 `game: ChunkSerializer.write > .itable stub`
    - 1.0 `game: ChunkSerializer.write > ImmutableList$Builder.<init>`
    - 1.0 `game: CompoundTag.putByte > HashMap.putVal`
    - 1.0 `game: DistanceManager.purgeStaleTickets > Long2ObjectOpenHashMap$MapEntry.getValue`
    - 1.0 `game: so.forte_fill_call_trace_given_top`
- round 2, **frame 91.5 ms** at 0.74 s: processor 20.1, all threads stood still 38.0 (G1TryInitiateConcMark 38.0); before the drawing 16.2, ours: before the frame 45.1, game: after_sky 3.2, game: after_solid_blocks 6.4, game: after_entities 1.1, light: reading land 6.2, smoke 9.4; card 11.3
    - 2.5 `game: .flush_icache_stub`
    - 2.5 `TerrainTiles$Layer.peek < TerrainTiles.column < TerrainTiles.height [Long2ObjectOpenHashMap.get]`
    - 2.5 `WaveFalls.own < RuinsAhead.make < RuinsAhead.falls [so.InstanceKlass::find_method_index]`
    - 2.5 `ClientBlocks.section < ClientBlocks.column < 0x000072e4718ce258.section [SimpleBitStorage.copy > .jlong_disjoint_arraycopy]`
    - 2.5 `TerrainTiles.pack < TerrainTiles$Layer.peek < TerrainTiles.column`
    - 2.5 `WaveFalls.prepare < WaveFalls.frame < IncomingClient.new [so.SymbolTable::lookup_shared]`
    - 2.5 `MatterStream.image < Waves.upload < Waves.read [6.malloc]`
    - 2.5 `game: LevelRenderer.renderSky > BufferBuilder.<init>`
- round 2, **frame 66.9 ms** at 0.83 s: processor 20.5, all threads stood still 0.0; before the drawing 20.7, ours: before the frame 18.2, game: after_solid_blocks 2.9, nuclear, gathering 1.9, light: reading land 1.8, light: filter 1.1, smoke 13.1, game: gui 2.6; card 18.1
    - 1.5 `game: 0x000072e47151f548.accept`
    - 1.5 `RuinsAhead.live < RuinsAhead.changed < WaveFalls.prepare [ChunkAccess.getPos]`
    - 1.5 `SectionMarks.both < SectionMarks.blocks < RuinsAhead.changed [SimpleBitStorage.unpack]`
    - 1.5 `Detonation.hashCode < Detonation.laws < Detonation.front [DirectMethodHandle$Holder.getFloat]`
    - 1.5 `Waves$Wave.cross < Waves.read < Waves.room [.libmCos]`
    - 1.5 `RingPass.upload < RingPass.draw < FxLayer.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.5 `Sweep.ground < Sweep.land < WaveFalls$Event.land [so.AccessInternal::PostRuntimeDispatch<G1BarrierSet::AccessBarrier<544868ul, G1BarrierSet>, (AccessInternal::BarrierType)2, 544868ul>::oop_access_barrier]`
    - 1.5 `BallShadow.draw < NukePass.draw < FxLayer.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
- round 2, **frame 65.2 ms** at 1.12 s: processor 31.5, all threads stood still 0.0; before the drawing 23.4, ours: before the frame 2.2, game: after_solid_blocks 4.8, layer, gathering 13.5, light: reading land 1.5, light: reading blocks 3.4, heat 1.2, smoke 10.7; card 14.9
    - 6.7 `NuclearHaze.gather < NuclearHaze.columns < FireStorms.give [Math.min]`
    - 5.6 `NuclearHaze.gather < FireStorm.fires < FireStorms.lamps [Math.min]`
    - 1.1 `HeatArea.sphere < HeatArea.of < HeatPass.needed`
    - 1.1 `game: .I2C/C2I adapters`
    - 1.1 `FireStorm.refresh < FireStorms.smoke < FireStorms.tick`
    - 1.1 `OwnShader.clear < NukePass.quad < BallShadow.draw [ShaderInstance.clear > GlStateManager._bindTexture]`
    - 1.1 `TerrainTiles.column < TerrainTiles.height < BallGround.relief`
    - 1.1 `Waves$Wave.open < Waves.sprays < MatterEngine.sprays [Math.min]`
- round 2, **frame 59.7 ms** at 0.90 s: processor 17.3, all threads stood still 13.2 (G1PauseRemark 13.2); before the drawing 11.0, ours: before the frame 3.7, layer, gathering 5.4, light: reading land 3.5, heat 3.6, smoke 26.3; card 33.1
    - 2.2 `FrameChain.read < FrameChain.begin < DevBench.new`
    - 2.2 `WaveFalls.down < WaveFalls.prepare < WaveFalls.frame [ConcurrentHashMap$TreeBin.<init>]`
    - 2.2 `TerrainTiles$Layer.peek < TerrainTiles.column < TerrainTiles.height [Long2ObjectOpenHashMap.get]`
    - 2.2 `0x000072e4718c0868.getAsLong < GasBricks.read < ClientGas.read [.[vdso]]`
    - 2.2 `WaveFalls.own < RuinsAhead.make < RuinsAhead.falls [LinearPalette.<init>]`
    - 2.2 `Country.spread < Country.of < Waves.lay`
    - 2.2 `game: RenderType.draw > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 2.2 `FireStorm.refresh < NukeHeat.storm < NukeHeat.heat`
- round 2, **frame 54.5 ms** at 0.96 s: processor 16.6, all threads stood still 6.2 (G1PauseCleanup 6.2); before the drawing 16.2, ours: before the frame 8.8, game: after_entities 3.4, layer, gathering 1.5, light: reading land 1.5, models 1.4, smoke 10.2, rest 7.2; card 19.6
    - 1.5 `NearWater.column < NearWater.read < WaterDecal.draw [PalettedContainer.get]`
    - 1.5 `game: .flush_icache_stub`
    - 1.5 `game: Gui.render > IdentityHashMap.get`
    - 1.5 `NukePall.sky < NukePall.sun < OurSurroundings.sky`
    - 1.5 `MatterStream.image < Waves.upload < Waves.lay [./usr/lib/x86_64-linux-gnu/libnvidia-gpucomp.so.615.71.09]`
    - 1.5 `GasBricks$Read.look < GasBricks$Read.absent < GasBricks.send`
    - 1.5 `game: so.CodeCache::find_blob`
    - 1.5 `Sweep.draw`
- round 2, **client tick 23.5 ms** at 3.53 s: processor 4.1, all threads stood still 0.0
    - 2.0 `Fragments$Fragment.tick`
    - 2.0 `Fragments.cap < Fragments.torn < NukeDust.debris [./usr/lib/x86_64-linux-gnu/libc.so.6]`
- round 2, **client tick 17.7 ms** at 1.13 s: processor 9.6, all threads stood still 0.0
    - 6.4 `NuclearHaze.gather < NuclearHaze.columns < FireStorms.give [Math.min]`
    - 1.1 `FireStorm.fill < FireStorm.refresh < FireStorms.smoke`
    - 1.1 `FireStorm.refresh < FireStorms.smoke < FireStorms.tick`
    - 1.1 `game: BiomeManager.getBiome`
- round 2, **client tick 14.8 ms** at 3.98 s: processor 10.1, all threads stood still 0.0
    - 1.1 `NukeSounds$Schedule.front < NukeSounds$Schedule.arrive < NukeSounds$Schedule.tick [so.ClassLoaderData::ChunkedHandleList::oops_do]`
    - 1.1 `PallGround.fillKnown < PallGround.fill < PallGround.survey [so.vframeStream::vframeStream]`
    - 1.1 `Fragments$Look.of < Fragments$Fragment.<init> < Fragments.torn [BiomeManager.getBiome]`
    - 1.1 `NearLitter$Cover.<init> < NearLitter.cover < NearLitter.scatter`
    - 1.1 `game: BlockAndTintGetter.getBrightness`
    - 1.1 `ClientSounds.start < NukeSounds$Schedule.arrive < NukeSounds$Schedule.tick [SoundEngine.play > ./usr/lib/x86_64-linux-gnu/libc.so.6]`
    - 1.1 `PallGround.fillKnown < PallGround.fill < PallGround.survey [so.ClassLoaderData::ChunkedHandleList::oops_do]`
    - 1.1 `Fragments$Fragment.move < Fragments$Fragment.tick [so.vframeStream::vframeStream]`
- round 2, **client tick 14.4 ms** at 0.96 s: processor 3.1, all threads stood still 0.0
    - 3.1 `game: .flush_icache_stub`
- round 2, **client tick 14.2 ms** at 0.01 s: processor 12.7, all threads stood still 0.0
    - 2.1 `Detonation.equals < Detonation.laws < Detonation.front [MethodHandle.invokeBasic]`
    - 1.1 `Ear.free < Ear.tick < Senses.tick [so.OopMapStream::find_next]`
    - 1.1 `NukeSounds.ask < NukeSounds.decode < NukeSounds.tick [so.InstanceKlass::find_method_index]`
    - 1.1 `NukeAfter.measure < NukeAfter.tick < NukeSounds$Schedule.tick [so.AccessInternal::PostRuntimeDispatch<G1BarrierSet::AccessBarrier<544868ul, G1BarrierSet>, (AccessInternal::BarrierType)2, 544868ul>::oop_access_barrier]`
    - 1.1 `FrightVoices.tick < FrightPose.tick < IncomingClient.tick [so.ClassFileParser::parse_constant_pool]`
    - 1.1 `FlashSounds.tick < ClientNuclear.tick < IncomingClient.tick`
    - 1.1 `TremorSounds.rattle < TremorSounds.tick < ClientNuclear.tick`
    - 1.1 `game: SoundEngine.tickNonPaused > so.ClassLoaderData::ChunkedHandleList::oops_do`
- round 2, **server tick 80.7 ms** at 3.23 s: processor 38.0, all threads stood still 42.5 (G1TryInitiateConcMark 42.5)
    - 13.4 `game: PalettedContainer.swapPalette`
    - 2.2 `game: so.BarrierSetNMethod::nmethod_stub_entry_barrier`
    - 1.1 `game: Registry.referenceHolderWithLifecycle > so.InstanceKlass::allocate_instance`
    - 1.1 `game: LightEngine.getDataLayerData`
    - 1.1 `game: PalettedContainer.codec > String.isEmpty`
    - 1.1 `game: ChunkMap.processUnloads > so.Mutex::unlock`
    - 1.1 `game: SectionStorage.get > Long2ObjectOpenHashMap.get`
    - 1.1 `game: PalettedContainer.codec > Codec.list`
- round 2, **server tick 62.8 ms** at 3.59 s: processor 25.8, all threads stood still 0.3 (ICBufferFull 0.3)
    - 11.3 `game: PalettedContainer.swapPalette`
    - 1.6 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
    - 1.6 `game: tmp.WallClock::signalHandler`
    - 1.6 `game: Mth.floor`
    - 1.6 `StrikeWorld.get < StrikeWorld.onLevelTick < 0x000072e470f82278.accept`
    - 1.6 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 1.6 `game: ThreadingDetector.checkAndLock > ReentrantLock$Sync.lock`
    - 1.6 `game: Brain.getRunningBehaviors > LinkedHashMap$LinkedHashIterator.nextNode`
- round 2, **server tick 53.2 ms** at 4.08 s: processor 53.1, all threads stood still 0.0
    - 16.0 `game: PalettedContainer.swapPalette`
    - 3.0 `TerrainSurvey.onChunkUnload < 0x000072e470f86468.accept`
    - 3.0 `game: SimpleBitStorage.unpack`
    - 2.0 `game: SimpleBitStorage.<init>`
    - 2.0 `game: PalettedContainer.pack`
    - 1.0 `game: ChunkMap.scheduleUnload > FarmlandWaterManager.removeTickets`
    - 1.0 `game: ChunkMap.scheduleUnload > 0x000072e470088800.invoke`
    - 1.0 `game: ZeroBitStorage.unpack > Arrays.fill`
- round 2, **server tick 50.6 ms** at 3.53 s: processor 25.5, all threads stood still 0.0
    - 13.6 `game: PalettedContainer.swapPalette`
    - 1.7 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
    - 1.7 `game: VillagerPanicTrigger.canStillUse`
    - 1.7 `game: CollisionGetter.noCollision > so.InstanceKlass::find_method_index`
    - 1.7 `game: LevelLightEngine.getMaxLightSection`
    - 1.7 `game: PalettedContainer.pack`
    - 1.7 `CameraLink.current`
    - 1.7 `game: PalettedContainer.pack > so.MutatorAllocRegion::retire_region`
- round 2, **server tick 48.7 ms** at 4.18 s: processor 47.9, all threads stood still 0.0
    - 16.3 `game: PalettedContainer.swapPalette`
    - 6.1 `game: PalettedContainer.pack`
    - 3.1 `game: SimpleBitStorage.unpack`
    - 2.0 `game: LayerLightSectionStorage.getDataLayerData > Long2ObjectFunctions$SynchronizedFunction.get`
    - 2.0 `game: NbtUtils.addCurrentDataVersion`
    - 1.0 `game: ProcessorMailbox.tell`
    - 1.0 `game: ChunkSerializer.write > DataResult$Success.<init>`
    - 1.0 `ScarQueue.drop < NuclearWorld.onChunkUnload < NuclearStrikes.onChunkUnload [ChunkPos.toLong]`

</details>

