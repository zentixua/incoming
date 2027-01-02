## off

```
code 5ff630f15 of 2027-01-02
sodium beside the mod, 1920x1080
effects quality OFF
options: -Dmatter.passes=true -XX:+UnlockDiagnosticVMOptions -XX:+DebugNonSafepoints -Dorg.lwjgl.opengl.libname=/root/incoming/mod/build/libglcount.so 
model name	: AMD Ryzen 9 5950X 16-Core Processor
32
renderer: GPU (on-gpu)
NVIDIA GeForce RTX 5070 Ti, 615.71.09, 16303 MiB
```

### The scenes

|  | first |
|---|---|
| frames a second | 315.4 |
| frame, median, ms | 2.4 |
| 95 of 100 under, ms | 5.4 |
| 99 of 100 under, ms | 11.9 |
| longest frame, ms | 152.1 |
| card, ms a frame | 2.9 |
| render thread in the frame, ms | 2.5 |
| card behind at the frame's end, ms | 7.1 |
| client tick, mean, ms | 2.0 |
| of it our tick listeners, ms | 1.05 |
| longest client tick, ms | 15.9 |
| server tick, mean, ms | 6.3 |
| server tick, 95 of 100 under, ms | 22.2 |
| longest server tick, ms | 54.4 |
| garbage of all threads, MB/s | 349.9 |
| of the render thread, MB/s | 65.7 |
| collections | 6.0 |
| in them, ms | 76.0 |
| heap, most, MB | 2960.1 |
| draw calls a frame | 42.9 |
| compute runs a frame | 22.7 |
| uploads a frame | 42.7 |
| uploaded, KB a frame | 382.6 |
| storage made on the card, KB a frame | 437.5 |
| programs linked in the scene | 0.0 |
| calls that may wait, a frame | 1.2 |
| textures alive, most, MB | 765.3 |
| buffers alive, most, MB | 323.5 |
| card's memory free, least, MB | 14765.9 |

### Render thread in the frame, processor ms a frame, without the driver

| system | first |
|---|---|
| smoke | 0.29 |
| nuke-server | 0.20 |
| fx-passes | 0.11 |
| scene | 0.09 |
| nuke-air | 0.09 |
| fx-effects | 0.08 |
| nuke-light | 0.06 |
| ruins | 0.03 |
| debris | 0.03 |
| the bench itself | 0.02 |
| scars | 0.02 |
| ui | 0.01 |
| game | 0.24 |
| game: entities | 0.01 |
| **all** | 1.30 |

### The same inside the driver

| system | first |
|---|---|
| smoke | 0.26 |
| fx-passes | 0.22 |
| scene | 0.11 |
| debris | 0.06 |
| the bench itself | 0.04 |
| fx-effects | 0.03 |
| nuke-light | 0.02 |
| game | 0.84 |
| **all** | 1.61 |

### Client tick, processor ms a tick

| system | first |
|---|---|
| nuke-air | 0.29 |
| fx-effects | 0.14 |
| nuke-sound | 0.11 |
| sound | 0.08 |
| smoke | 0.04 |
| nuke-server | 0.03 |
| ui | 0.03 |
| nuke-light | 0.02 |
| warhead | 0.02 |
| other of ours | 0.01 |
| game | 0.55 |
| game: entities | 0.12 |
| game: chunks, made and read | 0.02 |
| **all** | 1.53 |

### Server thread, processor ms a second

| system | first |
|---|---|
| ruins | 29.1 |
| strike | 15.0 |
| nuke-server | 11.2 |
| scars | 8.7 |
| other of ours | 4.5 |
| work | 3.4 |
| base | 2.4 |
| flight | 0.9 |
| fire | 0.7 |
| game: chunks, made and read | 73.2 |
| game | 24.7 |
| game: entities | 24.6 |
| game: light | 3.6 |
| game: network | 2.1 |
| **all** | 205.3 |

### Background threads, processor ms a second (1000: one core)

| system | first |
|---|---|
| ruins | 1349 |
| smoke | 175 |
| scars | 42 |
| nuke-server | 36 |
| debris | 15 |
| other of ours | 6 |
| fire | 2 |
| game: chunks, made and read | 162 |
| game | 81 |
| game: building sections | 80 |
| game: light | 22 |
| game: network | 5 |
| **all** | 1977 |

### Threads, processor ms a second

|  | first |
|---|---|
| the whole game, by the system's own count | 6114.8 |
| render | 948 |
| server | 205 |
| background | 1977 |
| collector | 166 |
| compiler | 2376 |
| the rest: a processor that draws, the profiler | 444 |

### Garbage of the render thread, MB/s

| system | first |
|---|---|
| smoke | 18.49 |
| nuke-server | 4.26 |
| the bench itself | 4.03 |
| fx-passes | 3.15 |
| nuke-air | 2.51 |
| scene | 1.86 |
| scars | 1.39 |
| debris | 1.13 |
| nuke-light | 0.80 |
| ruins | 0.78 |
| fx-effects | 0.53 |
| far | 0.27 |
| game | 22.64 |
| game: network | 1.42 |
| game: light | 1.14 |
| game: entities | 0.80 |
| game: building sections | 0.53 |
| **all** | 65.73 |

### Garbage of all threads, MB/s

| system | first |
|---|---|
| smoke | 72.5 |
| ruins | 34.5 |
| nuke-server | 6.4 |
| the bench itself | 4.1 |
| scars | 4.0 |
| debris | 3.5 |
| fx-passes | 3.1 |
| other of ours | 2.8 |
| strike | 2.6 |
| nuke-air | 2.5 |
| work | 2.4 |
| scene | 1.9 |
| ui | 1.0 |
| nuke-light | 0.8 |
| fx-effects | 0.5 |
| flight | 0.5 |
| far | 0.3 |
| game: chunks, made and read | 144.6 |
| game | 29.1 |
| game: light | 23.9 |
| game: entities | 3.9 |
| game: network | 3.0 |
| game: building sections | 2.0 |
| **all** | 349.9 |

### The smoke's passes on the card, ms a frame

| system | first |
|---|---|
| march | 1.02 |
| front | 0.26 |
| composite | 0.22 |
| resolve | 0.03 |
| wide | 0.03 |
| adv_m | 0.03 |
| adv_u | 0.02 |
| tiles | 0.02 |
| lay | 0.02 |
| **all** | 1.74 |

<details><summary>first: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| ours: before the frame | 0.00 | 0.04 | 0.0 | 0.0 | 0.2 | 1594.7 | 18983.1 | 0.0 | 3.0 |
| game: after_sky | 0.01 | 0.13 | 3.0 | 0.0 | 2.1 | 223.1 | 160.0 | 0.0 | 19.3 |
| game: after_solid_blocks | 0.07 | 0.10 | 8.2 | 0.0 | 0.1 | 6184.1 | 4758.4 | 0.0 | 10.5 |
| ours: at after_cutout_blocks | 0.11 | 0.09 | 1.7 | 6.1 | 2.6 | 13023.3 | 12969.2 | 0.0 | 5.0 |
| game: after_entities | 0.05 | 0.32 | 15.6 | 0.0 | 15.6 | 172354.3 | 172354.3 | 0.0 | 29.9 |
| game: after_translucent_blocks | 0.00 | 0.02 | 0.3 | 0.0 | 0.3 | 780.8 | 780.8 | 0.0 | 1.7 |
| game: after_particles | 0.01 | 0.11 | 0.9 | 0.0 | 0.9 | 131022.1 | 131022.1 | 0.0 | 29.5 |
| layer, gathering | 0.00 | 0.15 | 0.4 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 7.2 |
| nuclear, gathering | 0.00 | 0.02 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.4 |
| light: reading land | 0.00 | 0.02 | 0.0 | 0.0 | 0.3 | 239.3 | 119.6 | 0.0 | 0.0 |
| models | 0.00 | 0.10 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 5.3 |
| models, depth | 0.04 | 0.06 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 0.8 |
| water | 0.06 | 0.07 | 1.0 | 0.0 | 6.1 | 3174.8 | 48.0 | 0.0 | 0.8 |
| ball | 0.06 | 0.03 | 1.0 | 0.0 | 1.0 | 4964.6 | 2506.3 | 0.0 | 0.8 |
| composite | 0.16 | 0.09 | 1.0 | 0.0 | 1.1 | 1317.0 | 494.3 | 0.1 | 4.9 |
| heat | 0.11 | 0.05 | 1.0 | 0.0 | 1.0 | 2506.3 | 1277.2 | 0.0 | 0.7 |
| smoke | 1.84 | 0.68 | 1.0 | 16.6 | 0.6 | 8285.1 | 80669.0 | 1.1 | 57.6 |
| probes | 0.24 | 0.05 | 1.6 | 0.0 | 2.6 | 5046.3 | 101.6 | 0.0 | 1.2 |
| quads | 0.04 | 0.10 | 2.4 | 0.0 | 3.9 | 38981.2 | 20176.0 | 0.0 | 1.8 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| ours: gui concussion | 0.01 | 0.03 | 0.5 | 0.0 | 0.5 | 21.9 | 21.9 | 0.0 | 0.2 |
| rest | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |
| light: rays | 0.06 | 0.03 | 0.9 | 0.0 | 0.9 | 42.1 | 42.1 | 0.0 | 0.7 |
| light: filter | 0.02 | 0.01 | 0.4 | 0.0 | 0.4 | 21.0 | 21.0 | 0.0 | 0.3 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `Blast$Solver.<init>` (ruins) | 219.4 |
| background - `Blast$Solver.decide` (ruins) | 210.5 |
| background - `Collapse.land` (ruins) | 204.9 |
| background - `Collapse.<init>` (ruins) | 98.4 |
| background - `Blast$Solver.run` (ruins) | 77.3 |
| background - `Collapse.distances` (ruins) | 70.1 |
| background - `Blast$Solver.skyAir` (ruins) | 68.8 |
| background - `Blast$Solver.topOr` (ruins) | 40.1 |
| background - `ChunkShot.land` (ruins) | 37.6 |
| background - `BrickCells.join` (smoke) | 37.0 |
| background - `ChunkShot$Sec.layers` (ruins) | 27.1 |
| render frame `GlKeep.<init>` (smoke) | 26.3 |
| background - `ThermalShadow.windowLine` (ruins) | 25.7 |
| background - `BrickCells.lines` (smoke) | 25.3 |
| background - `GasBricks$Cells.brick` (smoke) | 23.5 |
| background - `Collapse.idx` (ruins) | 23.3 |
| background - `RuinWindow.props` (ruins) | 23.2 |
| background - `Collapse.support` (ruins) | 23.2 |

| garbage | MB/s |
|---|---|
| background `BrickCells$Grid.<init>` (smoke): [F | 29.76 |
| background `Waves$Wave.<init>` (smoke): [F | 6.43 |
| background `RuinWindow.spread` (ruins): [S | 5.51 |
| background `BrickCells.join` (smoke): [Z | 5.34 |
| render `MushroomModel.shape` (nuke-server): ua.zentix.incoming.nuclear.model.MushroomModel$Shape | 4.23 |
| background `GameBlocks$Columns.<init>` (smoke): [I | 3.79 |
| server `RuinContext.shadow` (ruins): [I | 3.19 |
| background `RuinWindow.<init>` (ruins): [I | 2.81 |
| background `GasBricks$Cells.brick` (smoke): [[Lua.zentix.matter.blocks.GasUnit; | 2.48 |
| background `Blast$Solver.<init>` (ruins): [D | 1.84 |
| render `MatterGl$Program.at` (smoke): ua.zentix.matter.MatterGl$Program$$Lambda+0x00007889cd908840 | 1.76 |
| render `FrameChain.read` (the bench itself): [J | 1.67 |

</details>

