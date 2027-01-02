## bench

```
code 5ff630f15 of 2027-01-02
sodium beside the mod, 1920x1080
effects quality MEDIUM
options: -Dmatter.passes=true -XX:+UnlockDiagnosticVMOptions -XX:+DebugNonSafepoints -Dorg.lwjgl.opengl.libname=/root/incoming/mod/build/libglcount.so 
model name	: AMD Ryzen 9 5950X 16-Core Processor
32
renderer: GPU (on-gpu)
NVIDIA GeForce RTX 5070 Ti, 615.71.09, 16303 MiB
```

### The scenes

|  | idle | map | salvo | raid | tower | fire | near | far | city | first |
|---|---|---|---|---|---|---|---|---|---|---|
| frames a second | 1499.3 | 544.7 | 332.0 | 363.8 | 345.1 | 279.0 | 330.3 | 345.8 | 257.9 | 311.6 |
| frame, median, ms | 0.6 | 1.8 | 2.8 | 2.7 | 2.5 | 3.2 | 2.2 | 2.6 | 3.3 | 2.2 |
| 95 of 100 under, ms | 0.7 | 1.9 | 6.5 | 5.7 | 5.3 | 6.0 | 6.5 | 5.2 | 6.9 | 6.7 |
| 99 of 100 under, ms | 1.3 | 2.5 | 10.5 | 8.3 | 7.8 | 8.0 | 10.7 | 7.0 | 8.6 | 19.4 |
| longest frame, ms | 29.6 | 20.3 | 45.9 | 63.3 | 50.5 | 40.4 | 64.3 | 42.0 | 46.8 | 79.8 |
| card, ms a frame | 0.1 | 0.7 | 2.7 | 2.5 | 2.8 | 3.5 | 2.9 | 2.8 | 3.8 | 3.0 |
| render thread in the frame, ms | 0.5 | 1.7 | 2.4 | 2.4 | 1.9 | 2.8 | 2.4 | 1.8 | 2.3 | 2.7 |
| card behind at the frame's end, ms | 0.1 | 0.0 | 4.9 | 4.0 | 8.2 | 8.1 | 7.4 | 8.2 | 11.4 | 5.4 |
| client tick, mean, ms | 0.6 | 0.6 | 2.0 | 1.6 | 1.2 | 1.2 | 1.4 | 0.7 | 0.9 | 2.0 |
| of it our tick listeners, ms | 0.06 | 0.07 | 0.63 | 0.39 | 0.21 | 0.24 | 0.59 | 0.20 | 0.30 | 1.02 |
| longest client tick, ms | 0.9 | 1.5 | 20.6 | 46.3 | 6.2 | 6.7 | 19.3 | 3.1 | 4.3 | 16.6 |
| server tick, mean, ms | 1.0 | 1.0 | 3.7 | 3.3 | 1.7 | 1.3 | 4.3 | 1.9 | 3.3 | 7.3 |
| server tick, 95 of 100 under, ms | 1.9 | 1.6 | 6.8 | 6.2 | 3.1 | 2.2 | 11.7 | 3.1 | 7.1 | 26.6 |
| longest server tick, ms | 4.4 | 3.7 | 61.4 | 54.1 | 51.7 | 8.1 | 52.1 | 51.6 | 53.5 | 60.6 |
| garbage of all threads, MB/s | 110.3 | 154.8 | 340.1 | 320.6 | 270.1 | 247.4 | 362.0 | 168.8 | 329.1 | 362.6 |
| of the render thread, MB/s | 104.1 | 148.5 | 86.7 | 82.8 | 85.7 | 80.9 | 77.2 | 62.2 | 60.8 | 71.8 |
| collections | 1.0 | 1.0 | 15.0 | 24.0 | 4.0 | 3.0 | 5.0 | 4.0 | 8.0 | 7.0 |
| in them, ms | 28.0 | 17.0 | 312.0 | 694.0 | 131.0 | 86.0 | 124.0 | 73.0 | 126.0 | 118.0 |
| heap, most, MB | 4070.5 | 4517.4 | 4684.5 | 5510.2 | 5600.5 | 5034.8 | 5247.9 | 5512.7 | 4870.5 | 3991.3 |
| draw calls a frame | 34.2 | 175.5 | 93.8 | 82.8 | 48.1 | 66.1 | 43.5 | 42.6 | 45.3 | 43.7 |
| compute runs a frame | 0.0 | 0.0 | 33.8 | 30.6 | 25.8 | 45.0 | 28.5 | 21.7 | 28.1 | 27.8 |
| uploads a frame | 23.2 | 175.5 | 34.6 | 34.3 | 29.4 | 25.1 | 43.6 | 39.6 | 43.7 | 44.1 |
| uploaded, KB a frame | 196.4 | 269.1 | 643.4 | 704.2 | 474.7 | 790.0 | 356.4 | 238.8 | 323.2 | 378.5 |
| storage made on the card, KB a frame | 196.4 | 269.0 | 511.9 | 589.2 | 392.3 | 613.1 | 445.1 | 278.7 | 365.5 | 473.8 |
| programs linked in the scene | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 |
| calls that may wait, a frame | 0.0 | 0.0 | 1.2 | 1.1 | 1.1 | 1.2 | 1.2 | 1.2 | 1.4 | 1.2 |
| textures alive, most, MB | 415.6 | 419.6 | 877.5 | 878.1 | 856.3 | 865.5 | 940.9 | 940.7 | 941.4 | 939.7 |
| buffers alive, most, MB | 100.9 | 97.8 | 112.8 | 123.4 | 112.9 | 115.0 | 324.6 | 304.6 | 323.5 | 324.7 |
| card's memory free, least, MB | 15281.8 | 15279.4 | 14714.5 | 14710.7 | 14751.1 | 14728.0 | 14461.0 | 14563.5 | 14457.1 | 14477.9 |

### Render thread in the frame, processor ms a frame, without the driver

| system | idle | map | salvo | raid | tower | fire | near | far | city | first |
|---|---|---|---|---|---|---|---|---|---|---|
| smoke | 0.00 | 0.00 | 0.35 | 0.30 | 0.20 | 0.44 | 0.46 | 0.30 | 0.60 | 0.47 |
| fx-passes | 0.01 | 0.01 | 0.20 | 0.20 | 0.09 | 0.27 | 0.08 | 0.07 | 0.08 | 0.10 |
| ui | 0.00 | 0.24 | 0.00 | 0.00 | 0.00 | 0.00 | 0.02 | 0.01 | 0.02 | 0.02 |
| nuke-server |  | 0.00 | 0.00 | 0.00 | 0.00 | 0.00 | 0.18 | 0.17 | 0.15 | 0.21 |
| far | 0.00 | 0.00 | 0.04 | 0.14 | 0.02 | 0.15 | 0.00 | 0.00 | 0.00 | 0.00 |
| debris | 0.00 | 0.00 | 0.10 | 0.03 | 0.11 | 0.13 | 0.02 | 0.00 | 0.01 | 0.02 |
| nuke-air | 0.00 | 0.00 | 0.01 | 0.01 | 0.01 | 0.01 | 0.07 | 0.07 | 0.08 | 0.09 |
| scene | 0.00 | 0.00 | 0.07 | 0.07 | 0.07 | 0.07 | 0.08 | 0.06 | 0.07 | 0.08 |
| fx-effects | 0.00 | 0.00 | 0.03 | 0.03 | 0.02 | 0.03 | 0.07 | 0.00 | 0.02 | 0.08 |
| blast | 0.00 | 0.00 | 0.04 | 0.02 | 0.02 | 0.05 |  | 0.00 | 0.00 | 0.00 |
| nuke-light | 0.00 | 0.00 | 0.02 | 0.02 | 0.01 | 0.03 | 0.03 | 0.03 | 0.03 | 0.05 |
| models | 0.00 | 0.02 | 0.01 | 0.05 | 0.00 | 0.03 | 0.00 | 0.00 | 0.00 | 0.00 |
| ruins | 0.00 | 0.00 | 0.00 | 0.00 | 0.00 | 0.00 | 0.03 | 0.00 | 0.02 | 0.04 |
| fire | 0.00 | 0.00 | 0.02 | 0.01 | 0.01 | 0.03 | 0.00 | 0.00 | 0.00 | 0.00 |
| flight | 0.00 | 0.00 | 0.01 | 0.02 | 0.00 | 0.03 | 0.00 | 0.00 | 0.00 |  |
| the bench itself | 0.01 | 0.01 | 0.02 | 0.01 | 0.01 | 0.02 | 0.02 | 0.01 | 0.02 | 0.02 |
| scars | 0.00 | 0.00 | 0.00 | 0.00 | 0.00 | 0.00 | 0.01 | 0.00 | 0.00 | 0.01 |
| game | 0.17 | 0.17 | 0.25 | 0.24 | 0.25 | 0.22 | 0.20 | 0.16 | 0.19 | 0.26 |
| game: light | 0.00 | 0.00 | 0.03 | 0.02 | 0.02 | 0.03 | 0.01 | 0.00 | 0.00 | 0.00 |
| game: entities | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 |
| **all** | 0.22 | 0.49 | 1.25 | 1.22 | 0.88 | 1.56 | 1.31 | 0.92 | 1.32 | 1.50 |

### The same inside the driver

| system | idle | map | salvo | raid | tower | fire | near | far | city | first |
|---|---|---|---|---|---|---|---|---|---|---|
| ui |  | 0.82 |  |  |  |  |  |  |  |  |
| smoke |  |  | 0.32 | 0.28 | 0.34 | 0.35 | 0.26 | 0.24 | 0.25 | 0.26 |
| fx-passes |  |  | 0.22 | 0.26 | 0.16 | 0.30 | 0.22 | 0.21 | 0.26 | 0.24 |
| scene | 0.00 |  | 0.15 | 0.14 | 0.17 | 0.20 | 0.11 | 0.09 | 0.10 | 0.11 |
| fire | 0.00 | 0.00 | 0.08 | 0.07 | 0.05 | 0.16 |  |  | 0.00 |  |
| models |  | 0.06 | 0.07 | 0.09 | 0.00 | 0.04 | 0.00 | 0.00 | 0.00 | 0.00 |
| debris | 0.00 |  | 0.01 | 0.01 | 0.01 | 0.01 | 0.06 | 0.00 | 0.02 | 0.07 |
| the bench itself | 0.03 | 0.03 | 0.04 | 0.04 | 0.04 | 0.05 | 0.05 | 0.05 | 0.04 | 0.06 |
| nuke-light |  |  | 0.00 | 0.00 | 0.00 | 0.00 | 0.02 | 0.02 | 0.03 | 0.02 |
| fx-effects |  |  |  | 0.00 |  |  | 0.03 |  | 0.01 | 0.03 |
| other of ours | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 |
| game | 0.40 | 0.40 | 0.72 | 0.53 | 1.13 | 0.80 | 0.81 | 1.29 | 1.72 | 0.65 |
| **all** | 0.43 | 1.32 | 1.62 | 1.42 | 1.92 | 1.91 | 1.56 | 1.91 | 2.45 | 1.45 |

### Client tick, processor ms a tick

| system | idle | map | salvo | raid | tower | fire | near | far | city | first |
|---|---|---|---|---|---|---|---|---|---|---|
| sound | 0.02 | 0.01 | 0.39 | 0.37 | 0.09 | 0.09 | 0.05 | 0.02 | 0.05 | 0.12 |
| nuke-air | 0.01 | 0.01 | 0.01 | 0.00 |  | 0.00 | 0.22 | 0.07 | 0.12 | 0.30 |
| fx-effects | 0.00 |  | 0.29 | 0.24 | 0.23 | 0.20 | 0.15 | 0.00 | 0.05 | 0.18 |
| far | 0.01 | 0.01 | 0.10 | 0.06 | 0.04 | 0.05 | 0.00 |  | 0.00 | 0.02 |
| flight | 0.00 |  | 0.08 | 0.09 | 0.02 | 0.05 | 0.00 | 0.00 |  | 0.00 |
| blast |  |  | 0.07 | 0.04 | 0.03 | 0.03 |  |  |  |  |
| nuke-server | 0.00 | 0.00 | 0.00 | 0.00 | 0.00 | 0.00 | 0.05 | 0.01 | 0.03 | 0.06 |
| nuke-sound | 0.00 | 0.00 | 0.00 | 0.01 | 0.01 | 0.01 | 0.04 | 0.01 | 0.02 | 0.05 |
| smoke | 0.01 | 0.01 | 0.03 | 0.02 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.04 |
| ui | 0.00 | 0.03 | 0.01 | 0.01 | 0.00 | 0.00 | 0.02 | 0.01 | 0.02 | 0.02 |
| nuke-light |  | 0.00 | 0.00 | 0.00 |  | 0.00 | 0.03 | 0.01 | 0.01 | 0.02 |
| scene | 0.01 | 0.01 | 0.03 | 0.01 | 0.01 | 0.02 |  |  |  | 0.00 |
| fire | 0.01 | 0.00 | 0.02 | 0.01 | 0.00 | 0.01 |  |  | 0.01 | 0.01 |
| the bench itself | 0.01 | 0.01 | 0.02 | 0.01 | 0.02 | 0.01 | 0.00 | 0.01 | 0.01 | 0.01 |
| game | 0.38 | 0.45 | 0.56 | 0.50 | 0.44 | 0.48 | 0.45 | 0.37 | 0.42 | 0.51 |
| game: entities |  | 0.04 | 0.24 | 0.13 | 0.18 | 0.16 | 0.09 | 0.05 | 0.06 | 0.17 |
| game: chunks, made and read | 0.02 | 0.03 | 0.03 | 0.02 | 0.03 | 0.02 | 0.03 | 0.02 | 0.03 | 0.03 |
| game: network |  | 0.00 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.01 | 0.02 |
| **all** | 0.48 | 0.61 | 1.91 | 1.55 | 1.12 | 1.16 | 1.17 | 0.62 | 0.85 | 1.58 |

### Server thread, processor ms a second

| system | idle | map | salvo | raid | tower | fire | near | far | city | first |
|---|---|---|---|---|---|---|---|---|---|---|
| ruins | 0.6 | 0.1 | 0.4 | 0.3 | 0.4 | 0.7 | 24.8 | 8.2 | 13.8 | 35.3 |
| nuke-server | 0.5 | 0.1 | 0.5 | 0.3 | 0.2 | 0.4 | 11.2 | 3.7 | 8.0 | 14.3 |
| strike | 0.6 | 0.4 | 5.0 | 6.0 | 1.2 | 1.6 | 10.5 | 6.3 | 13.4 | 13.4 |
| debris | 0.3 | 0.1 | 12.3 | 8.4 | 6.3 | 12.7 | 0.1 | 0.3 |  | 0.2 |
| flight |  |  | 8.4 | 9.9 | 1.0 | 1.7 | 0.3 | 0.2 | 0.3 | 0.7 |
| warhead |  | 0.1 | 9.9 | 6.7 | 5.3 | 6.6 |  |  | 0.1 | 0.1 |
| scars | 0.1 |  | 0.0 | 0.0 |  | 0.2 | 6.9 | 2.5 | 4.6 | 9.1 |
| other of ours | 0.7 | 0.2 | 1.2 | 0.9 | 0.4 | 0.9 | 2.2 | 1.5 | 2.8 | 6.6 |
| work | 0.2 |  | 0.7 | 0.1 | 0.1 | 0.3 | 1.7 | 0.5 | 1.1 | 4.6 |
| base | 0.7 | 0.4 | 1.2 | 0.6 | 0.4 | 1.2 | 0.4 | 1.0 | 0.7 | 3.8 |
| fire | 0.2 |  | 2.6 | 1.6 | 1.0 | 3.3 | 0.4 | 0.2 | 0.2 | 0.6 |
| blast |  |  | 2.0 | 0.7 | 0.7 | 0.7 | 0.1 |  |  |  |
| game: chunks, made and read | 3.3 | 39.6 | 31.6 | 42.4 | 17.5 | 9.4 | 63.9 | 28.6 | 49.8 | 82.2 |
| game | 29.9 | 6.8 | 27.8 | 13.3 | 14.3 | 6.1 | 11.7 | 8.2 | 14.3 | 27.4 |
| game: entities | 15.0 | 4.1 | 18.0 | 18.7 | 24.6 | 18.3 | 15.9 | 18.6 | 18.7 | 25.3 |
| game: light | 0.2 | 0.1 | 0.8 | 1.2 | 0.6 | 0.4 | 3.2 | 1.8 | 2.1 | 2.7 |
| game: network | 1.4 | 0.8 | 1.1 | 1.2 | 0.8 | 1.2 | 1.8 | 0.9 | 0.5 | 2.2 |
| **all** | 53.7 | 52.8 | 124.1 | 113.2 | 75.1 | 66.3 | 155.2 | 82.5 | 130.8 | 229.2 |

### Background threads, processor ms a second (1000: one core)

| system | idle | map | salvo | raid | tower | fire | near | far | city | first |
|---|---|---|---|---|---|---|---|---|---|---|
| ruins |  |  | 0 |  |  |  | 420 | 238 | 213 | 1598 |
| smoke |  |  | 393 | 269 | 312 | 292 | 175 | 33 | 71 | 195 |
| debris |  |  | 190 | 72 | 67 | 135 | 14 | 2 | 4 | 16 |
| scars |  |  |  |  |  |  | 37 |  | 3 | 95 |
| nuke-server |  |  |  |  |  |  | 16 | 7 | 13 | 33 |
| blast |  |  | 21 | 6 | 9 | 3 |  |  |  |  |
| fire |  |  | 19 | 11 | 10 | 14 | 4 |  | 2 | 2 |
| other of ours |  |  | 0 | 1 | 0 | 0 | 6 |  | 1 | 8 |
| sound |  |  | 4 | 2 | 2 | 2 |  | 0 | 0 | 1 |
| game: chunks, made and read |  |  | 11 | 72 | 4 | 3 | 153 | 77 | 176 | 192 |
| game: building sections |  |  | 139 | 66 | 80 | 110 | 50 |  | 19 | 90 |
| game | 6 | 4 | 25 | 24 | 13 | 15 | 41 | 15 | 47 | 94 |
| game: light |  |  | 3 | 4 | 2 | 1 | 11 | 6 | 26 | 24 |
| game: network | 1 | 1 | 3 | 3 | 2 | 2 | 4 | 1 | 1 | 7 |
| **all** | 7 | 5 | 808 | 531 | 501 | 578 | 932 | 378 | 578 | 2357 |

### Threads, processor ms a second

|  | idle | map | salvo | raid | tower | fire | near | far | city | first |
|---|---|---|---|---|---|---|---|---|---|---|
| the whole game, by the system's own count | 1116.3 | 1133.7 | 2966.7 | 1951.4 | 1813.6 | 1847.6 | 3427.9 | 1723.7 | 2066.2 | 6691.3 |
| render | 987 | 999 | 990 | 990 | 990 | 992 | 972 | 991 | 990 | 951 |
| server | 54 | 53 | 124 | 113 | 75 | 66 | 155 | 82 | 131 | 229 |
| background | 7 | 5 | 808 | 531 | 501 | 578 | 932 | 378 | 578 | 2357 |
| collector | 18 | 12 | 111 | 92 | 52 | 39 | 228 | 94 | 159 | 244 |
| compiler | 29 | 46 | 776 | 142 | 64 | 40 | 897 | 106 | 96 | 2752 |
| the rest: a processor that draws, the profiler | 22 | 20 | 157 | 83 | 131 | 133 | 243 | 72 | 114 | 158 |

### Garbage of the render thread, MB/s

| system | idle | map | salvo | raid | tower | fire | near | far | city | first |
|---|---|---|---|---|---|---|---|---|---|---|
| ui |  | 93.88 |  |  |  |  |  |  |  |  |
| smoke |  |  | 16.57 | 15.59 | 11.19 | 12.74 | 24.09 | 25.89 | 29.14 | 23.56 |
| the bench itself | 15.76 | 6.13 | 4.13 | 4.01 | 3.98 | 2.58 | 4.57 | 3.64 | 1.79 | 3.14 |
| debris | 0.13 |  | 9.72 | 3.22 | 13.66 | 12.77 | 1.24 |  | 0.63 | 0.80 |
| strike |  | 9.94 |  |  |  |  |  |  |  |  |
| models |  | 5.86 | 0.56 | 1.07 | 0.08 | 0.89 |  | 0.16 | 0.03 | 0.27 |
| scene | 0.13 | 0.13 | 3.03 | 4.17 | 3.64 | 3.26 | 5.77 | 3.56 | 2.72 | 0.53 |
| fire | 0.72 | 0.13 | 3.27 | 2.40 | 1.95 | 4.45 |  |  |  | 0.27 |
| nuke-server |  |  | 0.02 |  |  |  | 3.18 | 3.59 | 2.50 | 2.50 |
| fx-passes | 1.91 | 0.80 | 2.60 | 2.37 | 1.64 | 2.38 | 1.86 | 2.56 | 1.06 | 3.16 |
| nuke-air |  |  | 1.01 | 0.80 | 1.11 | 0.41 | 1.33 | 1.29 | 1.99 | 3.01 |
| fx-effects |  |  | 2.51 | 2.25 | 2.02 | 1.99 | 0.80 |  | 0.32 | 0.97 |
| scars |  |  |  |  |  |  | 1.49 |  | 0.79 | 2.49 |
| ruins | 0.11 | 0.13 |  | 0.05 |  | 0.09 | 0.57 |  | 1.29 | 0.91 |
| flight |  |  | 0.52 | 1.11 |  | 0.60 |  |  |  |  |
| blast |  |  | 0.86 | 0.48 | 0.73 | 0.84 |  |  |  |  |
| nuke-light | 0.39 |  | 0.02 | 0.13 | 0.10 | 0.32 | 0.73 | 0.63 | 0.40 | 0.79 |
| mixins |  |  | 0.05 |  |  |  | 0.78 |  |  | 0.08 |
| sound |  | 0.13 | 0.62 | 0.74 | 0.32 | 0.28 | 0.27 |  |  |  |
| far | 0.40 | 0.13 | 0.13 | 0.25 | 0.09 |  |  | 0.16 | 0.12 |  |
| nuke-sound |  |  |  |  |  |  |  |  | 0.16 |  |
| warhead |  |  | 0.13 | 0.06 | 0.16 |  |  |  |  |  |
| net-start |  |  | 0.10 | 0.13 |  |  |  |  |  |  |
| other of ours |  |  | 0.04 | 0.04 |  | 0.09 |  |  |  |  |
| game | 71.85 | 25.85 | 31.78 | 38.01 | 38.53 | 29.23 | 25.39 | 16.48 | 16.80 | 25.30 |
| game: network | 10.04 | 4.26 | 1.73 | 1.82 | 1.20 | 1.38 | 2.59 | 3.25 | 0.55 | 2.07 |
| game: light |  |  | 4.35 | 2.83 | 3.23 | 4.40 | 0.92 |  | 0.16 | 0.73 |
| game: entities | 1.51 | 1.07 | 2.39 | 1.11 | 2.07 | 1.79 | 1.63 | 0.64 | 0.36 | 0.99 |
| game: building sections | 1.15 |  | 0.46 | 0.12 |  | 0.40 |  | 0.37 |  | 0.27 |
| game: chunks, made and read |  |  | 0.05 |  |  |  |  |  |  |  |
| **all** | 104.11 | 148.45 | 86.66 | 82.78 | 85.68 | 80.90 | 77.21 | 62.22 | 60.80 | 71.83 |

### Garbage of all threads, MB/s

| system | idle | map | salvo | raid | tower | fire | near | far | city | first |
|---|---|---|---|---|---|---|---|---|---|---|
| smoke |  |  | 191.1 | 141.7 | 160.1 | 148.5 | 85.0 | 37.7 | 52.2 | 68.5 |
| ui |  | 93.5 |  |  |  |  | 1.2 |  | 0.2 | 1.3 |
| ruins | 0.1 | 0.1 | 0.2 | 0.1 | 0.2 | 0.1 | 32.0 | 19.6 | 33.8 | 44.5 |
| debris | 0.1 |  | 24.5 | 13.4 | 20.3 | 23.5 | 3.2 |  | 1.0 | 2.9 |
| the bench itself | 15.6 | 6.1 | 4.2 | 4.1 | 4.0 | 2.6 | 4.7 | 3.7 | 1.9 | 3.2 |
| strike |  | 9.9 | 0.2 | 1.2 | 0.2 |  | 1.4 | 0.8 | 2.9 | 3.0 |
| nuke-server | 0.0 |  | 0.0 | 0.1 |  | 0.1 | 6.3 | 4.2 | 4.9 | 5.2 |
| scene | 0.1 | 0.1 | 3.1 | 4.3 | 3.7 | 3.3 | 5.9 | 3.6 | 2.7 | 0.5 |
| models |  | 5.8 | 0.6 | 1.1 | 0.1 | 0.9 |  | 0.2 | 0.0 | 0.3 |
| scars |  |  |  | 0.0 |  |  | 3.5 | 0.2 | 1.9 | 5.7 |
| fire | 0.7 | 0.1 | 3.7 | 3.5 | 2.0 | 5.2 | 0.1 |  | 0.0 | 0.3 |
| work | 0.0 | 0.0 | 0.2 | 0.2 | 0.1 | 0.2 | 2.0 | 0.5 | 1.6 | 4.2 |
| blast |  |  | 3.2 | 1.1 | 1.3 | 1.4 |  |  |  |  |
| fx-passes | 1.9 | 0.8 | 2.6 | 2.4 | 1.7 | 2.4 | 1.9 | 2.6 | 1.1 | 3.1 |
| flight |  |  | 2.4 | 3.1 | 0.1 | 1.0 | 0.7 | 0.3 | 0.3 | 0.5 |
| nuke-air |  |  | 1.0 | 0.8 | 1.1 | 0.4 | 1.4 | 1.4 | 2.1 | 2.9 |
| fx-effects |  |  | 2.6 | 2.3 | 2.1 | 2.0 | 0.8 |  | 0.3 | 0.9 |
| other of ours | 0.2 |  | 0.9 | 1.1 | 0.2 | 0.1 | 1.8 | 1.1 | 2.4 | 2.3 |
| sound |  | 0.1 | 1.8 | 1.7 | 1.2 | 0.9 | 0.3 |  |  | 0.0 |
| warhead |  |  | 1.8 | 1.8 | 1.0 | 1.2 |  |  |  |  |
| mixins |  |  | 0.1 | 0.0 |  |  | 0.8 | 0.2 |  | 0.3 |
| nuke-light | 0.4 |  | 0.0 | 0.1 | 0.1 | 0.3 | 0.7 | 0.6 | 0.4 | 0.8 |
| far | 0.4 | 0.1 | 0.1 | 0.3 | 0.1 |  |  | 0.2 | 0.1 |  |
| net-start |  |  | 0.3 | 0.3 | 0.0 | 0.1 |  |  | 0.2 |  |
| game: chunks, made and read | 0.1 | 0.1 | 29.8 | 53.2 | 13.4 | 6.5 | 142.7 | 45.7 | 128.2 | 146.1 |
| game | 73.0 | 27.6 | 35.1 | 41.5 | 39.8 | 31.2 | 28.6 | 18.3 | 19.4 | 32.2 |
| game: light |  |  | 20.5 | 33.5 | 7.8 | 8.5 | 26.4 | 17.9 | 65.0 | 23.9 |
| game: network | 10.2 | 4.5 | 2.0 | 2.1 | 1.4 | 1.5 | 4.2 | 3.6 | 1.0 | 3.9 |
| game: entities | 6.2 | 5.8 | 6.9 | 5.2 | 7.4 | 4.6 | 4.7 | 6.1 | 4.5 | 4.0 |
| game: building sections | 1.1 |  | 1.2 | 0.5 | 0.7 | 0.7 | 1.5 | 0.4 | 0.8 | 2.1 |
| **all** | 110.3 | 154.8 | 340.1 | 320.6 | 270.1 | 247.4 | 362.0 | 168.8 | 329.1 | 362.6 |

### The smoke's passes on the card, ms a frame

| system | idle | map | salvo | raid | tower | fire | near | far | city | first |
|---|---|---|---|---|---|---|---|---|---|---|
| march |  |  | 0.66 | 0.70 | 0.90 | 1.01 | 0.92 | 1.41 | 1.97 | 0.68 |
| front |  |  | 0.32 | 0.34 | 0.40 | 0.47 | 0.10 | 0.19 | 0.27 | 0.05 |
| composite |  |  | 0.21 | 0.17 | 0.32 | 0.28 | 0.35 | 0.14 | 0.22 | 0.36 |
| resolve |  |  | 0.08 | 0.06 | 0.11 | 0.09 | 0.14 | 0.02 | 0.04 | 0.15 |
| adv_m |  |  | 0.07 | 0.06 | 0.06 | 0.07 | 0.06 | 0.07 | 0.10 | 0.05 |
| wide |  |  | 0.03 | 0.02 | 0.04 | 0.03 | 0.08 | 0.01 | 0.02 | 0.09 |
| adv_u |  |  | 0.05 | 0.04 | 0.04 | 0.05 | 0.04 | 0.05 | 0.07 | 0.03 |
| coords |  |  | 0.03 | 0.03 | 0.03 | 0.03 | 0.03 | 0.03 | 0.05 | 0.02 |
| apron |  |  | 0.04 | 0.04 | 0.04 | 0.04 | 0.03 | 0.03 | 0.05 | 0.02 |
| smooth |  |  | 0.03 | 0.03 | 0.02 | 0.03 | 0.03 | 0.03 | 0.04 | 0.02 |
| rim |  |  | 0.02 | 0.02 | 0.02 | 0.03 | 0.03 | 0.03 | 0.04 | 0.02 |
| light |  |  | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.04 | 0.02 |
| ends |  |  | 0.03 | 0.01 | 0.02 | 0.03 | 0.01 | 0.01 | 0.02 | 0.01 |
| shade |  |  | 0.02 | 0.02 | 0.02 | 0.02 | 0.01 | 0.01 | 0.02 | 0.01 |
| p_init |  |  | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.01 |
| average |  |  | 0.02 | 0.01 | 0.02 | 0.02 | 0.01 | 0.01 | 0.02 | 0.01 |
| splat |  |  |  |  |  |  | 0.02 |  | 0.01 | 0.02 |
| tiles |  |  | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 | 0.02 |
| lay |  |  | 0.01 | 0.02 | 0.02 | 0.02 | 0.02 | 0.01 | 0.02 | 0.02 |
| **all** | 0.00 | 0.00 | 1.75 | 1.66 | 2.16 | 2.32 | 2.03 | 2.18 | 3.18 | 1.68 |

<details><summary>idle: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| game: after_sky | 0.01 | 0.07 | 3.0 | 0.0 | 2.0 | 173.7 | 160.0 | 0.0 | 10.6 |
| game: after_solid_blocks | 0.04 | 0.03 | 10.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 2.6 |
| game: after_entities | 0.07 | 0.33 | 20.2 | 0.0 | 20.2 | 200859.7 | 200859.7 | 0.0 | 35.4 |
| layer, gathering | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 2.2 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| rest | 0.00 | 0.00 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |

| method (innermost of ours) | ms a second |
|---|---|
| render frame `FrameQueue.begin` (other of ours) | 10.1 |
| render frame `FxLayer.cpuNanos` (fx-passes) | 3.1 |
| render frame `FxLayer.replaced` (fx-passes) | 2.8 |
| render frame `Flames.draw` (fire) | 2.6 |
| render frame `FxLayer.draw` (fx-passes) | 1.6 |
| render frame `WaterDecal.begin` (fx-passes) | 1.3 |
| render frame `FxLayer.pauses` (fx-passes) | 0.8 |
| render frame `OwnShader.apply` (scene) | 0.7 |
| render frame `IncomingClient.liftMessage` (other of ours) | 0.7 |
| render frame `0x00007e80dcfb26c0.accept` (other of ours) | 0.5 |
| render frame `BurntAhead.frame` (scars) | 0.4 |
| render frame `Scene.painted` (scene) | 0.4 |
| render frame `HeatPass$Frame.begin` (fx-passes) | 0.4 |
| render frame `FirstDraws.next` (debris) | 0.4 |
| render frame `NukeLight.frame` (nuke-light) | 0.3 |
| render frame `Sweep.rehearse` (debris) | 0.3 |
| render frame `TrueEye.offset` (scene) | 0.3 |
| render frame `Sight.exposure` (scene) | 0.3 |

| garbage | MB/s |
|---|---|
| render `FrameChain.read` (the bench itself): [J | 6.49 |
| render `DevBench.stage` (the bench itself): [I | 2.33 |
| render `DevBench.new` (the bench itself): [B | 2.06 |
| render `DevBench.new` (the bench itself): java.lang.String | 1.95 |
| render `DevBench.stage` (the bench itself): [B | 1.40 |
| render `DevBench.stage` (the bench itself): java.lang.String | 0.66 |
| render `FxLayer.replaced` (fx-passes): java.util.stream.ReferencePipeline$Head | 0.49 |
| render `FxLayer.replaced` (fx-passes): java.util.HashMap$EntrySpliterator | 0.49 |
| render `FrameChain.read` (the bench itself): [[J | 0.39 |
| render `FxLayer.replaced` (fx-passes): java.util.stream.MatchOps$$Lambda+0x00007e80dc174ab0 | 0.38 |
| render `FarView.exposed` (far): ua.zentix.incoming.client.far.FarView | 0.26 |
| render `FxLayer.replaced` (fx-passes): java.util.stream.MatchOps$MatchOp | 0.26 |

</details>

<details><summary>map: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| game: after_sky | 0.01 | 0.07 | 3.0 | 0.0 | 2.0 | 197.6 | 160.0 | 0.0 | 10.6 |
| game: after_solid_blocks | 0.05 | 0.03 | 10.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 2.6 |
| game: after_entities | 0.04 | 0.35 | 22.5 | 0.0 | 22.5 | 215936.0 | 215936.0 | 0.0 | 38.4 |
| layer, gathering | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 2.2 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 2.2 |
| screen  | 0.62 | 1.15 | 139.0 | 0.0 | 150.0 | 59392.3 | 59292.0 | 0.0 | 203.5 |

| method (innermost of ours) | ms a second |
|---|---|
| render frame `Ui.panel` (ui) | 136.1 |
| render frame `Ui.slot` (ui) | 95.6 |
| render frame `MapScreen.drawSlot` (ui) | 84.6 |
| render frame `PushButton.renderWidget` (ui) | 60.1 |
| render frame `Ui.labelAt` (ui) | 58.2 |
| render frame `MapScreen.text` (ui) | 46.1 |
| render frame `WeaponView$View.draw` (models) | 43.3 |
| render frame `MapScreen.render` (ui) | 27.8 |
| render frame `MapScreen.sliders` (ui) | 21.3 |
| render frame `MapScreen.saidLines` (ui) | 8.3 |
| render frame `TilePages.flush` (ui) | 6.9 |
| render frame `MapScreen.renderBackground` (ui) | 5.5 |
| render frame `MapSymbols.cross` (ui) | 5.3 |
| render frame `MapSymbols.arrow` (ui) | 4.6 |
| render frame `TerrainTiles.render` (ui) | 4.1 |
| render frame `FrameQueue.begin` (other of ours) | 3.3 |
| render frame `Munitions.held` (strike) | 2.1 |
| render frame `MapScreen.say` (ui) | 2.1 |

| garbage | MB/s |
|---|---|
| render `Munitions.held` (strike): com.google.common.collect.Iterators$ArrayItr | 9.50 |
| render `Ui.panel` (ui): [B | 7.64 |
| render `Ui.labelAt` (ui): [I | 7.01 |
| render `Ui.labelAt` (ui): net.minecraft.network.chat.Style | 6.77 |
| render `Ui.panel` (ui): java.lang.String | 5.39 |
| render `Ui.slot` (ui): java.lang.String | 3.95 |
| render `MapScreen.drawSlot` (ui): [B | 3.44 |
| render `Ui.labelAt` (ui): net.minecraft.network.chat.TextColor | 3.15 |
| render `Ui.slot` (ui): [B | 3.05 |
| render `FrameChain.read` (the bench itself): [J | 2.92 |
| render `WeaponView$View.draw` (models): [B | 2.52 |
| render `MapScreen.drawSlot` (ui): java.lang.String | 2.39 |

</details>

<details><summary>salvo: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| game: after_sky | 0.01 | 0.08 | 3.0 | 0.0 | 2.1 | 221.7 | 160.0 | 0.0 | 25.2 |
| game: after_solid_blocks | 0.04 | 0.07 | 12.6 | 0.0 | 0.1 | 22627.8 | 31.1 | 0.0 | 4.6 |
| game: after_entities | 0.05 | 0.31 | 16.6 | 0.0 | 16.6 | 163415.2 | 163415.2 | 0.0 | 28.5 |
| ours: at after_entities | 0.00 | 0.11 | 0.9 | 0.0 | 0.9 | 51884.6 | 51884.6 | 0.0 | 26.7 |
| ours: at after_block_entities | 0.29 | 0.22 | 8.8 | 9.8 | 0.0 | 802.9 | 3034.4 | 0.0 | 8.9 |
| game: after_translucent_blocks | 0.03 | 0.04 | 0.5 | 0.0 | 0.5 | 6899.0 | 6899.0 | 0.0 | 6.6 |
| game: after_particles | 0.01 | 0.12 | 0.9 | 0.0 | 0.9 | 85907.4 | 85907.4 | 0.0 | 45.9 |
| layer, gathering | 0.00 | 0.36 | 0.0 | 0.0 | 0.1 | 753.1 | 376.6 | 0.0 | 3.6 |
| models | 0.02 | 0.09 | 37.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.1 |
| models, depth | 0.04 | 0.05 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 0.7 |
| heat | 0.14 | 0.04 | 1.0 | 0.0 | 1.0 | 49.6 | 49.6 | 0.0 | 0.7 |
| smoke | 1.85 | 0.49 | 1.0 | 24.1 | 1.1 | 18277.2 | 4.3 | 1.2 | 60.7 |
| quads | 0.17 | 0.29 | 4.7 | 0.0 | 8.8 | 307834.1 | 212242.0 | 0.0 | 4.8 |
| bloom | 0.04 | 0.06 | 4.4 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.4 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| rest | 0.00 | 0.00 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `BrickCells.join` (smoke) | 98.7 |
| background - `GasBricks$Cells.brick` (smoke) | 72.2 |
| background - `BrickCells.lines` (smoke) | 57.9 |
| render frame `GlKeep.<init>` (smoke) | 43.9 |
| background - `CellPyramid.keep` (smoke) | 39.4 |
| background - `BrickCells.border` (smoke) | 32.3 |
| background - `Coarse.solve` (debris) | 23.9 |
| background - `Panes.glass` (debris) | 18.5 |
| render frame `MatterGl.run` (smoke) | 16.7 |
| render frame `FallsShown.put` (debris) | 15.6 |
| render frame `SceneDepth.update` (scene) | 15.2 |
| background - `Panes.look` (debris) | 14.3 |
| background - `BrickCells.flat` (smoke) | 13.5 |
| render frame `FarModels.withAtlasBound` (models) | 12.6 |
| render frame `FrameCopy.depth` (scene) | 11.6 |
| background - `Split$Crew.run` (debris) | 11.5 |
| render frame `HalfPass.begin` (fx-passes) | 11.5 |
| render frame `OwnShader.apply` (scene) | 11.3 |

| garbage | MB/s |
|---|---|
| background `BrickCells$Grid.<init>` (smoke): [F | 102.52 |
| background `BrickCells.join` (smoke): [Z | 25.61 |
| background `BrickCells.border` (smoke): [I | 20.56 |
| background `BrickCells.of` (smoke): [B | 17.74 |
| render `FallsShown.draw` (debris): java.util.ArrayList$Itr | 4.67 |
| background `GasBricks$Cells.brick` (smoke): [[Lua.zentix.matter.blocks.GasUnit; | 3.17 |
| background `CellPyramid.unit` (smoke): [B | 2.91 |
| render `Country.of` (smoke): [D | 2.85 |
| render `OpenAir.update` (scene): net.minecraft.core.SectionPos | 2.73 |
| render `Country.spread` (smoke): [D | 2.04 |
| render `FrameChain.read` (the bench itself): [J | 1.89 |
| background `Store.doubles` (debris): [D | 1.89 |

</details>

<details><summary>raid: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| game: after_sky | 0.01 | 0.08 | 3.0 | 0.0 | 2.1 | 216.2 | 160.0 | 0.0 | 19.5 |
| game: after_solid_blocks | 0.04 | 0.05 | 13.7 | 0.0 | 0.1 | 12900.7 | 141.9 | 0.0 | 3.8 |
| game: after_entities | 0.06 | 0.36 | 17.7 | 0.0 | 18.5 | 242587.7 | 242587.7 | 0.0 | 32.7 |
| ours: at after_entities | 0.00 | 0.04 | 0.6 | 0.0 | 0.6 | 15584.6 | 15584.6 | 0.0 | 8.2 |
| ours: at after_block_entities | 0.26 | 0.19 | 8.2 | 9.1 | 0.0 | 615.1 | 1477.4 | 0.0 | 8.2 |
| game: after_translucent_blocks | 0.04 | 0.02 | 0.3 | 0.0 | 0.3 | 1796.5 | 1796.5 | 0.0 | 2.5 |
| game: after_particles | 0.01 | 0.12 | 0.5 | 0.0 | 0.5 | 95964.0 | 95966.4 | 0.0 | 53.4 |
| layer, gathering | 0.00 | 0.46 | 0.0 | 0.0 | 0.0 | 233.7 | 116.8 | 0.0 | 3.5 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| rest | 0.00 | 0.00 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |
| models | 0.03 | 0.08 | 21.6 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.8 |
| models, depth | 0.05 | 0.05 | 0.9 | 0.0 | 0.9 | 44.5 | 44.5 | 0.0 | 0.7 |
| heat | 0.11 | 0.05 | 1.6 | 0.0 | 1.6 | 101.8 | 101.8 | 0.0 | 1.1 |
| smoke | 1.66 | 0.41 | 0.9 | 21.5 | 0.6 | 8273.5 | 7072.2 | 1.1 | 54.0 |
| probes | 0.01 | 0.03 | 0.6 | 0.0 | 0.6 | 158.8 | 158.8 | 0.0 | 0.5 |
| quads | 0.12 | 0.26 | 3.9 | 0.0 | 7.4 | 342595.5 | 238126.8 | 0.0 | 4.0 |
| bloom | 0.06 | 0.11 | 8.2 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.8 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `BrickCells.join` (smoke) | 76.5 |
| background - `GasBricks$Cells.brick` (smoke) | 61.7 |
| render frame `GlKeep.<init>` (smoke) | 43.3 |
| background - `BrickCells.lines` (smoke) | 42.6 |
| background - `CellPyramid.keep` (smoke) | 25.0 |
| render frame `FxBloom.pass` (fx-passes) | 20.2 |
| background - `BrickCells.border` (smoke) | 16.9 |
| render frame `MatterGl.run` (smoke) | 15.7 |
| render frame `SceneDepth.update` (scene) | 14.8 |
| render frame `FarModels.withAtlasBound` (models) | 14.7 |
| render frame `SmokeTubes.square` (smoke) | 14.2 |
| render frame `OwnShader.apply` (scene) | 13.4 |
| render frame `QuadMesh.draw` (models) | 11.4 |
| render frame `FxQuads.screen` (fx-passes) | 10.9 |
| render frame `FrameCopy.depth` (scene) | 10.7 |
| background - `BrickCells.flat` (smoke) | 10.4 |
| render frame `HalfPass.begin` (fx-passes) | 9.8 |
| render frame `FarFlightView.way` (far) | 9.8 |

| garbage | MB/s |
|---|---|
| background `BrickCells$Grid.<init>` (smoke): [F | 78.33 |
| background `BrickCells.join` (smoke): [Z | 22.52 |
| background `BrickCells.of` (smoke): [B | 9.70 |
| background `BrickCells.border` (smoke): [I | 9.68 |
| render `OpenAir.update` (scene): net.minecraft.core.SectionPos | 3.53 |
| background `GasBricks$Cells.brick` (smoke): [[Lua.zentix.matter.blocks.GasUnit; | 3.32 |
| render `Country.of` (smoke): [D | 2.96 |
| render `Country.spread` (smoke): [D | 2.59 |
| render `FrameChain.read` (the bench itself): [J | 1.98 |
| background `Store.doubles` (debris): [D | 1.50 |
| render `FallsShown.draw` (debris): java.util.ArrayList$Itr | 1.43 |
| render `MatterGl$Program.at` (smoke): ua.zentix.matter.MatterGl$Program$$Lambda+0x00007e80dd8a5e08 | 1.16 |

</details>

<details><summary>tower: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| game: after_sky | 0.01 | 0.08 | 3.0 | 0.0 | 2.1 | 219.3 | 160.0 | 0.0 | 22.3 |
| game: after_solid_blocks | 0.04 | 0.05 | 13.0 | 0.0 | 0.1 | 19471.0 | 246.8 | 0.0 | 3.7 |
| game: after_entities | 0.02 | 0.27 | 14.3 | 0.0 | 14.3 | 146871.8 | 146871.8 | 0.0 | 25.6 |
| ours: at after_entities | 0.00 | 0.11 | 0.5 | 0.0 | 0.5 | 64783.1 | 64783.1 | 0.0 | 36.7 |
| ours: at after_block_entities | 0.25 | 0.26 | 5.7 | 3.9 | 0.0 | 630.2 | 1348.4 | 0.0 | 6.5 |
| game: after_translucent_blocks | 0.03 | 0.03 | 0.3 | 0.0 | 0.3 | 3359.0 | 3359.0 | 0.0 | 3.7 |
| game: after_particles | 0.00 | 0.13 | 0.9 | 0.0 | 0.9 | 95017.9 | 95017.9 | 0.0 | 61.3 |
| layer, gathering | 0.00 | 0.14 | 0.0 | 0.0 | 0.1 | 830.6 | 415.3 | 0.0 | 2.6 |
| models, depth | 0.05 | 0.06 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 0.8 |
| heat | 0.10 | 0.02 | 0.7 | 0.0 | 0.7 | 34.5 | 34.5 | 0.0 | 0.5 |
| smoke | 2.17 | 0.42 | 1.0 | 21.9 | 0.9 | 15987.5 | 0.0 | 1.1 | 45.9 |
| quads | 0.11 | 0.18 | 3.6 | 0.0 | 7.1 | 138739.0 | 89296.0 | 0.0 | 3.7 |
| bloom | 0.03 | 0.04 | 2.7 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.2 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| rest | 0.00 | 0.00 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `BrickCells.join` (smoke) | 80.7 |
| background - `GasBricks$Cells.brick` (smoke) | 62.4 |
| render frame `GlKeep.<init>` (smoke) | 58.8 |
| background - `BrickCells.lines` (smoke) | 46.0 |
| background - `CellPyramid.keep` (smoke) | 31.7 |
| background - `BrickCells.border` (smoke) | 25.4 |
| render frame `FrameCopy.depth` (scene) | 18.7 |
| render frame `SceneDepth.update` (scene) | 17.8 |
| render frame `FallsShown.put` (debris) | 16.0 |
| render frame `MatterGl.run` (smoke) | 15.8 |
| background - `Solids.step` (debris) | 13.0 |
| render frame `FallsShown.draw` (debris) | 12.4 |
| background - `Coarse.solve` (debris) | 11.4 |
| background - `BrickCells.flat` (smoke) | 11.0 |
| render frame `OpenAir.update` (scene) | 9.9 |
| render frame `HalfPass.begin` (fx-passes) | 9.9 |
| render frame `OwnShader.apply` (scene) | 8.8 |
| render frame `Flow.draw` (fire) | 7.6 |

| garbage | MB/s |
|---|---|
| background `BrickCells$Grid.<init>` (smoke): [F | 81.47 |
| background `BrickCells.join` (smoke): [Z | 25.99 |
| background `BrickCells.border` (smoke): [I | 17.93 |
| background `BrickCells.of` (smoke): [B | 14.87 |
| render `FallsShown.draw` (debris): java.util.ArrayList$Itr | 6.50 |
| background `GasBricks$Cells.brick` (smoke): [[Lua.zentix.matter.blocks.GasUnit; | 3.47 |
| background `CellPyramid.unit` (smoke): [B | 3.12 |
| render `OpenAir.update` (scene): net.minecraft.core.SectionPos | 3.12 |
| render `FrameChain.read` (the bench itself): [J | 2.29 |
| render `FallsShown.draw` (debris): org.joml.Matrix3f | 2.27 |
| render `FallsShown.draw` (debris): ua.zentix.destruction.client.FallsShown$Placed | 1.81 |
| background `CellPyramid.border` (smoke): [S | 1.81 |

</details>

<details><summary>fire: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| game: after_sky | 0.01 | 0.08 | 3.0 | 0.0 | 2.1 | 233.4 | 160.0 | 0.0 | 28.0 |
| game: after_solid_blocks | 0.04 | 0.06 | 12.0 | 0.0 | 0.1 | 30619.6 | 0.0 | 0.0 | 4.5 |
| game: after_entities | 0.02 | 0.20 | 6.3 | 0.0 | 6.5 | 128723.8 | 128723.8 | 0.0 | 19.0 |
| ours: at after_entities | 0.00 | 0.13 | 0.6 | 0.0 | 0.6 | 75754.0 | 75754.0 | 0.0 | 43.0 |
| ours: at after_block_entities | 0.47 | 0.38 | 19.9 | 20.0 | 0.1 | 809.2 | 3294.5 | 0.0 | 18.3 |
| game: after_translucent_blocks | 0.06 | 0.02 | 0.4 | 0.0 | 0.4 | 1536.2 | 1536.2 | 0.0 | 2.4 |
| game: after_particles | 0.00 | 0.15 | 1.0 | 0.0 | 1.0 | 110164.9 | 110164.9 | 0.0 | 67.5 |
| layer, gathering | 0.00 | 0.61 | 0.0 | 0.0 | 0.1 | 703.0 | 351.5 | 0.0 | 2.8 |
| models | 0.01 | 0.03 | 3.5 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.2 |
| models, depth | 0.05 | 0.06 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 0.8 |
| heat | 0.13 | 0.06 | 2.0 | 0.0 | 2.0 | 97.5 | 97.5 | 0.0 | 1.4 |
| smoke | 2.36 | 0.49 | 1.0 | 25.0 | 1.0 | 17415.2 | 0.0 | 1.2 | 58.6 |
| quads | 0.25 | 0.34 | 4.2 | 0.0 | 9.0 | 442775.0 | 307584.6 | 0.0 | 4.4 |
| bloom | 0.09 | 0.13 | 10.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.9 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| rest | 0.00 | 0.00 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `BrickCells.join` (smoke) | 75.2 |
| background - `GasBricks$Cells.brick` (smoke) | 60.0 |
| render frame `GlKeep.<init>` (smoke) | 45.5 |
| background - `BrickCells.lines` (smoke) | 44.7 |
| background - `CellPyramid.keep` (smoke) | 30.3 |
| background - `Coarse.solve` (debris) | 24.8 |
| background - `BrickCells.border` (smoke) | 22.6 |
| render frame `FxBloom.pass` (fx-passes) | 18.3 |
| render frame `Flow.draw` (fire) | 18.1 |
| render frame `FrameCopy.depth` (scene) | 17.1 |
| render frame `FallsShown.put` (debris) | 16.4 |
| render frame `SmokeTubes.square` (smoke) | 15.4 |
| render frame `SceneDepth.update` (scene) | 14.6 |
| render frame `MatterGl.run` (smoke) | 14.4 |
| render frame `Flow.dispatch` (fire) | 13.8 |
| background - `Solids.step` (debris) | 12.4 |
| background - `Split$Crew.run` (debris) | 11.5 |
| render frame `FallsShown.draw` (debris) | 11.1 |

| garbage | MB/s |
|---|---|
| background `BrickCells$Grid.<init>` (smoke): [F | 78.98 |
| background `BrickCells.join` (smoke): [Z | 21.93 |
| background `BrickCells.of` (smoke): [B | 14.16 |
| background `BrickCells.border` (smoke): [I | 13.48 |
| render `FallsShown.draw` (debris): java.util.ArrayList$Itr | 6.10 |
| background `CellPyramid.unit` (smoke): [B | 3.46 |
| render `OpenAir.update` (scene): net.minecraft.core.SectionPos | 2.70 |
| render `FallsShown.draw` (debris): org.joml.Matrix3f | 2.07 |
| background `GasBricks$Cells.brick` (smoke): [[Lua.zentix.matter.blocks.GasUnit; | 1.93 |
| render `Country.spread` (smoke): [D | 1.93 |
| render `Country.of` (smoke): [D | 1.64 |
| render `FrameChain.read` (the bench itself): [J | 1.55 |

</details>

<details><summary>near: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| ours: before the frame | 0.00 | 0.03 | 0.0 | 0.0 | 0.2 | 1520.9 | 18104.7 | 0.0 | 2.3 |
| game: after_sky | 0.01 | 0.13 | 3.0 | 0.0 | 2.1 | 222.1 | 160.0 | 0.0 | 18.9 |
| game: after_solid_blocks | 0.04 | 0.06 | 8.2 | 0.0 | 0.1 | 6852.3 | 3795.2 | 0.0 | 10.2 |
| ours: at after_cutout_blocks | 0.08 | 0.08 | 1.7 | 5.9 | 2.5 | 12624.0 | 12571.3 | 0.0 | 4.8 |
| game: after_entities | 0.04 | 0.31 | 16.4 | 0.0 | 16.4 | 152597.2 | 152597.2 | 0.0 | 29.3 |
| game: after_translucent_blocks | 0.01 | 0.02 | 0.2 | 0.0 | 0.2 | 1181.1 | 1181.1 | 0.0 | 2.0 |
| game: after_particles | 0.01 | 0.11 | 0.9 | 0.0 | 0.9 | 122159.4 | 122159.4 | 0.0 | 27.1 |
| layer, gathering | 0.00 | 0.14 | 0.4 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 7.1 |
| nuclear, gathering | 0.00 | 0.02 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |
| models | 0.00 | 0.09 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 5.2 |
| models, depth | 0.04 | 0.05 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 0.7 |
| water | 0.05 | 0.07 | 1.0 | 0.0 | 6.1 | 3178.9 | 48.0 | 0.0 | 0.8 |
| ball | 0.06 | 0.03 | 1.0 | 0.0 | 1.0 | 4737.1 | 2392.6 | 0.0 | 0.8 |
| composite | 0.14 | 0.08 | 1.0 | 0.0 | 1.1 | 1231.9 | 50.1 | 0.1 | 4.9 |
| heat | 0.10 | 0.03 | 1.0 | 0.0 | 1.0 | 2392.6 | 1220.3 | 0.0 | 0.8 |
| smoke | 1.94 | 0.78 | 1.0 | 22.6 | 1.2 | 11329.3 | 120242.7 | 1.1 | 88.1 |
| probes | 0.23 | 0.05 | 1.5 | 0.0 | 2.5 | 4881.5 | 100.3 | 0.0 | 1.3 |
| quads | 0.04 | 0.09 | 2.3 | 0.0 | 3.9 | 38396.5 | 19779.3 | 0.0 | 1.8 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| ours: gui concussion | 0.01 | 0.03 | 0.4 | 0.0 | 0.4 | 17.4 | 17.4 | 0.0 | 0.2 |
| rest | 0.00 | 0.00 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |
| light: rays | 0.06 | 0.03 | 0.9 | 0.0 | 0.9 | 45.5 | 45.5 | 0.0 | 0.8 |
| light: filter | 0.02 | 0.01 | 0.4 | 0.0 | 0.4 | 21.1 | 21.1 | 0.0 | 0.3 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `Collapse.distances` (ruins) | 103.5 |
| background - `Collapse.support` (ruins) | 86.9 |
| background - `Collapse.alone` (ruins) | 40.1 |
| background - `BrickCells.join` (smoke) | 38.3 |
| background - `GasBricks$Cells.brick` (smoke) | 37.2 |
| background - `Collapse.<init>` (ruins) | 34.8 |
| render frame `GlKeep.<init>` (smoke) | 29.4 |
| background - `Bare.of` (scars) | 26.0 |
| background - `BrickCells.lines` (smoke) | 21.1 |
| background - `CellPyramid.keep` (smoke) | 18.0 |
| render frame `CloudModel.logLine` (nuke-server) | 17.3 |
| render frame `GameBlocks.held` (smoke) | 16.7 |
| background - `RuinWindow.props` (ruins) | 16.5 |
| render frame `MatterGl.run` (smoke) | 16.1 |
| render frame `SceneDepth.update` (scene) | 15.2 |
| render frame `Fragments$Fragment.render` (fx-effects) | 14.4 |
| background - `ChunkShot$Sec.layers` (ruins) | 13.4 |
| render frame `NukePass.quad` (fx-passes) | 13.3 |

| garbage | MB/s |
|---|---|
| background `BrickCells$Grid.<init>` (smoke): [F | 42.29 |
| background `BrickCells.join` (smoke): [Z | 5.75 |
| background `RuinWindow.spread` (ruins): [S | 4.55 |
| render `OpenAir.update` (scene): net.minecraft.core.SectionPos | 4.26 |
| background `BrickCells.border` (smoke): [I | 4.22 |
| background `BrickCells.of` (smoke): [B | 3.25 |
| render `MushroomModel.shape` (nuke-server): ua.zentix.incoming.nuclear.model.MushroomModel$Shape | 3.23 |
| server `RuinContext.shadow` (ruins): [I | 3.07 |
| background `RuinWindow.<init>` (ruins): [I | 2.80 |
| render `GasBricks.send` (smoke): ua.zentix.matter.blocks.GasBricks$Sent | 2.49 |
| render `FrameChain.read` (the bench itself): [J | 2.43 |
| background `GasBricks$Cells.brick` (smoke): [[Lua.zentix.matter.blocks.GasUnit; | 2.28 |

</details>

<details><summary>far: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| game: after_sky | 0.01 | 0.10 | 3.0 | 0.0 | 2.1 | 219.4 | 160.0 | 0.0 | 12.9 |
| game: after_solid_blocks | 0.04 | 0.03 | 10.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 2.6 |
| game: after_entities | 0.03 | 0.30 | 16.5 | 0.0 | 16.5 | 179791.3 | 179791.3 | 0.0 | 31.8 |
| layer, gathering | 0.00 | 0.13 | 0.3 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 6.8 |
| nuclear, gathering | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.4 |
| models | 0.00 | 0.09 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 5.0 |
| models, depth | 0.04 | 0.05 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 0.7 |
| water | 0.05 | 0.06 | 1.0 | 0.0 | 6.1 | 3153.8 | 48.0 | 0.0 | 0.8 |
| ball | 0.05 | 0.03 | 1.0 | 0.0 | 1.0 | 4520.7 | 2284.4 | 0.0 | 0.8 |
| composite | 0.12 | 0.06 | 1.0 | 0.0 | 1.1 | 602.1 | 49.2 | 0.1 | 4.9 |
| heat | 0.08 | 0.03 | 1.0 | 0.0 | 1.0 | 2284.4 | 1166.2 | 0.0 | 0.8 |
| smoke | 2.21 | 0.60 | 1.0 | 21.7 | 0.9 | 5355.0 | 68729.4 | 1.1 | 85.3 |
| probes | 0.03 | 0.05 | 1.6 | 0.0 | 2.6 | 4799.1 | 105.6 | 0.0 | 1.3 |
| quads | 0.03 | 0.09 | 2.4 | 0.0 | 4.2 | 42364.2 | 21376.0 | 0.0 | 1.8 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| rest | 0.00 | 0.00 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |
| light: rays | 0.08 | 0.02 | 0.9 | 0.0 | 0.9 | 42.3 | 42.3 | 0.0 | 0.8 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `Blast$Solver.skyAir` (ruins) | 64.6 |
| render frame `GlKeep.<init>` (smoke) | 31.6 |
| background - `Blast$Solver.decide` (ruins) | 29.8 |
| background - `RuinWindow.props` (ruins) | 21.7 |
| background - `Blast$Solver.run` (ruins) | 21.0 |
| render frame `CloudModel.logLine` (nuke-server) | 18.9 |
| render frame `MatterGl.run` (smoke) | 15.1 |
| render frame `SceneDepth.update` (scene) | 14.6 |
| background - `ChunkShot$Sec.layers` (ruins) | 12.9 |
| render frame `OwnShader.apply` (scene) | 11.2 |
| background - `ChunkShot.land` (ruins) | 11.0 |
| render frame `OpenAir.update` (scene) | 10.2 |
| render frame `Touch.reaches` (smoke) | 9.9 |
| background - `Blast$Solver.<init>` (ruins) | 9.7 |
| render frame `NukePass.quad` (fx-passes) | 9.4 |
| render frame `NearWater.column` (fx-passes) | 9.3 |
| background - `Collapse.land` (ruins) | 8.7 |
| render frame `NukePass.draw` (fx-passes) | 8.6 |

| garbage | MB/s |
|---|---|
| background `BrickCells$Grid.<init>` (smoke): [F | 8.33 |
| render `MushroomModel.shape` (nuke-server): ua.zentix.incoming.nuclear.model.MushroomModel$Shape | 3.64 |
| render `Country.of` (smoke): [D | 3.36 |
| render `OpenAir.update` (scene): net.minecraft.core.SectionPos | 3.03 |
| background `RuinWindow.spread` (ruins): [S | 2.55 |
| render `Country.spread` (smoke): [D | 2.10 |
| background `RuinWindow.<init>` (ruins): [I | 1.80 |
| background `Blast$Solver.<init>` (ruins): [I | 1.71 |
| render `FrameChain.read` (the bench itself): [J | 1.62 |
| render `ClientBlocks.ground` (smoke): [I | 1.52 |
| render `GasBricks.send` (smoke): ua.zentix.matter.blocks.GasBricks$Sent | 1.45 |
| render `GasBricks$Columns.column` (smoke): [J | 1.36 |

</details>

<details><summary>city: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| ours: before the frame | 0.00 | 0.02 | 0.0 | 0.0 | 0.1 | 507.5 | 13904.4 | 0.0 | 3.8 |
| game: after_sky | 0.01 | 0.10 | 3.0 | 0.0 | 2.1 | 239.5 | 160.0 | 0.0 | 13.5 |
| game: after_solid_blocks | 0.04 | 0.04 | 9.5 | 0.0 | 0.0 | 5034.0 | 3020.2 | 0.0 | 5.3 |
| ours: at after_cutout_blocks | 0.02 | 0.03 | 0.5 | 1.9 | 0.8 | 1792.4 | 1791.8 | 0.0 | 1.8 |
| game: after_entities | 0.02 | 0.32 | 16.7 | 0.0 | 16.7 | 183317.8 | 183317.8 | 0.0 | 33.2 |
| game: after_particles | 0.00 | 0.03 | 0.3 | 0.0 | 0.3 | 35882.0 | 35882.0 | 0.0 | 9.8 |
| layer, gathering | 0.00 | 0.13 | 0.6 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 6.2 |
| nuclear, gathering | 0.00 | 0.02 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| models | 0.00 | 0.08 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 4.1 |
| models, depth | 0.04 | 0.05 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 0.7 |
| water | 0.05 | 0.06 | 1.0 | 0.0 | 6.1 | 3165.0 | 48.0 | 0.0 | 0.8 |
| ball | 0.05 | 0.04 | 1.0 | 0.0 | 1.0 | 20225.4 | 10136.7 | 0.0 | 0.8 |
| composite | 0.16 | 0.08 | 1.1 | 0.0 | 1.1 | 790.7 | 50.8 | 0.2 | 7.0 |
| heat | 0.10 | 0.04 | 1.0 | 0.0 | 1.0 | 10055.4 | 5051.7 | 0.0 | 0.8 |
| smoke | 2.98 | 0.92 | 1.0 | 26.2 | 1.0 | 10140.6 | 92021.1 | 1.2 | 117.0 |
| probes | 0.09 | 0.05 | 1.6 | 0.0 | 2.5 | 5418.9 | 112.9 | 0.0 | 1.3 |
| quads | 0.06 | 0.11 | 3.1 | 0.0 | 5.3 | 52321.1 | 26879.5 | 0.0 | 2.3 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| rest | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |
| light: rays | 0.11 | 0.04 | 1.3 | 0.0 | 1.3 | 63.2 | 63.2 | 0.0 | 1.1 |
| light: filter | 0.03 | 0.01 | 0.7 | 0.0 | 0.7 | 31.6 | 31.6 | 0.0 | 0.5 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `RuinWindow.props` (ruins) | 36.3 |
| background - `Blast$Solver.run` (ruins) | 33.2 |
| render frame `GlKeep.<init>` (smoke) | 23.4 |
| background - `ChunkShot$Sec.layers` (ruins) | 20.9 |
| background - `Blast$Solver.<init>` (ruins) | 18.3 |
| render frame `GasBricks.leave` (smoke) | 16.7 |
| background - `Collapse.land` (ruins) | 16.2 |
| background - `BrickCells.join` (smoke) | 14.8 |
| background - `GasBricks$Cells.brick` (smoke) | 14.5 |
| render frame `CloudModel.logLine` (nuke-server) | 14.0 |
| render frame `GasBricks$Columns.has` (smoke) | 13.2 |
| render frame `MatterGl.run` (smoke) | 12.6 |
| render frame `GasBricks.dependents` (smoke) | 11.4 |
| render frame `Touch.reaches` (smoke) | 11.2 |
| render frame `NukePass.quad` (fx-passes) | 11.0 |
| render frame `OwnShader.apply` (scene) | 10.9 |
| render frame `SceneDepth.update` (scene) | 10.5 |
| background - `Blast$Solver.idx` (ruins) | 8.4 |

| garbage | MB/s |
|---|---|
| background `BrickCells$Grid.<init>` (smoke): [F | 15.87 |
| render `GasBricks.leave` (smoke): [J | 4.34 |
| background `RuinWindow.<init>` (ruins): [I | 3.18 |
| background `RuinWindow.spread` (ruins): [S | 2.54 |
| render `MushroomModel.shape` (nuke-server): ua.zentix.incoming.nuclear.model.MushroomModel$Shape | 2.52 |
| render `GasBricks.leave` (smoke): it.unimi.dsi.fastutil.longs.LongArrayList | 2.45 |
| render `OpenAir.update` (scene): net.minecraft.core.SectionPos | 2.38 |
| render `GasBricks.first` (smoke): ua.zentix.matter.blocks.GasBricks$Read | 2.28 |
| background `Collapse.land` (ruins): [D | 2.26 |
| background `BrickCells.join` (smoke): [Z | 2.06 |
| server `RuinContext.shadow` (ruins): [I | 2.02 |
| render `GasBricks.send` (smoke): ua.zentix.matter.blocks.GasBricks$Sent | 1.97 |

</details>

<details><summary>first: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| ours: before the frame | 0.00 | 0.05 | 0.0 | 0.0 | 0.2 | 1615.3 | 19227.5 | 0.0 | 2.3 |
| game: after_sky | 0.01 | 0.14 | 3.0 | 0.0 | 2.1 | 225.5 | 160.0 | 0.0 | 19.9 |
| game: after_solid_blocks | 0.06 | 0.11 | 8.2 | 0.0 | 0.1 | 7224.7 | 3847.1 | 0.0 | 11.1 |
| ours: at after_cutout_blocks | 0.09 | 0.09 | 1.8 | 6.2 | 2.6 | 13146.1 | 13091.9 | 0.0 | 5.0 |
| game: after_entities | 0.08 | 0.35 | 16.4 | 0.0 | 16.4 | 162478.5 | 162478.5 | 0.0 | 29.9 |
| game: after_translucent_blocks | 0.01 | 0.02 | 0.3 | 0.0 | 0.3 | 1005.0 | 1005.0 | 0.0 | 1.9 |
| game: after_particles | 0.01 | 0.12 | 0.9 | 0.0 | 0.9 | 131286.6 | 131286.6 | 0.0 | 29.5 |
| layer, gathering | 0.00 | 0.16 | 0.4 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 7.4 |
| nuclear, gathering | 0.00 | 0.02 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| light: reading land | 0.00 | 0.02 | 0.0 | 0.0 | 0.2 | 235.9 | 118.0 | 0.0 | 0.0 |
| models | 0.00 | 0.10 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 5.4 |
| models, depth | 0.04 | 0.06 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 0.7 |
| water | 0.06 | 0.07 | 1.0 | 0.0 | 6.1 | 3173.0 | 48.0 | 0.0 | 0.9 |
| ball | 0.06 | 0.03 | 1.0 | 0.0 | 1.0 | 5027.9 | 2538.0 | 0.0 | 0.8 |
| composite | 0.17 | 0.08 | 1.0 | 0.0 | 1.1 | 556.4 | 50.1 | 0.1 | 1.2 |
| heat | 0.11 | 0.04 | 1.0 | 0.0 | 1.0 | 2538.0 | 1293.0 | 0.0 | 0.8 |
| smoke | 1.85 | 0.84 | 1.0 | 21.6 | 1.2 | 11151.7 | 127242.1 | 1.1 | 81.9 |
| probes | 0.24 | 0.06 | 1.6 | 0.0 | 2.6 | 4909.2 | 104.0 | 0.0 | 1.4 |
| quads | 0.05 | 0.10 | 2.4 | 0.0 | 4.1 | 40783.9 | 21034.5 | 0.0 | 1.9 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.3 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| ours: gui concussion | 0.01 | 0.03 | 0.4 | 0.0 | 0.4 | 19.1 | 19.1 | 0.0 | 0.2 |
| rest | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |
| light: rays | 0.06 | 0.03 | 0.9 | 0.0 | 0.9 | 40.8 | 40.8 | 0.0 | 0.8 |
| light: filter | 0.03 | 0.01 | 0.4 | 0.0 | 0.4 | 20.4 | 20.4 | 0.0 | 0.3 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `Collapse.distances` (ruins) | 345.6 |
| background - `Blast$Solver.<init>` (ruins) | 248.3 |
| background - `Blast$Solver.decide` (ruins) | 180.0 |
| background - `Blast$Solver.run` (ruins) | 105.7 |
| background - `Collapse.land` (ruins) | 90.4 |
| background - `Bare.of` (scars) | 73.1 |
| background - `Blast$Solver.skyAir` (ruins) | 56.7 |
| background - `Collapse.<init>` (ruins) | 54.1 |
| background - `Blast$Solver.topOr` (ruins) | 47.7 |
| background - `ThermalShadow.windowLine` (ruins) | 46.8 |
| background - `ChunkShot.normalPrint` (ruins) | 37.6 |
| background - `Collapse.props` (ruins) | 35.5 |
| background - `Collapse.idx` (ruins) | 34.8 |
| background - `Collapse.support` (ruins) | 34.1 |
| background - `RuinWindow.props` (ruins) | 33.3 |
| background - `BrickCells.join` (smoke) | 33.0 |
| background - `GasBricks$Cells.brick` (smoke) | 29.7 |
| render frame `GlKeep.<init>` (smoke) | 27.9 |

| garbage | MB/s |
|---|---|
| background `BrickCells$Grid.<init>` (smoke): [F | 28.82 |
| background `RuinWindow.spread` (ruins): [S | 5.53 |
| background `BrickCells.join` (smoke): [Z | 4.47 |
| background `BrickCells.border` (smoke): [I | 3.82 |
| background `BrickCells.of` (smoke): [B | 3.53 |
| render `Country.of` (smoke): [D | 3.47 |
| background `RuinPlanner.flash` (ruins): ua.zentix.incoming.nuclear.world.RuinPlanner$Sections | 2.93 |
| background `RuinWindow.<init>` (ruins): [I | 2.77 |
| render `MushroomModel.shape` (nuke-server): ua.zentix.incoming.nuclear.model.MushroomModel$Shape | 2.43 |
| background `Collapse.reach` (ruins): [I | 2.36 |
| server `BlockLighting$Batch.advance` (work): [I | 2.35 |
| server `RuinContext.shadow` (ruins): [I | 2.27 |

</details>

