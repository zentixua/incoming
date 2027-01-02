## bench-0

```
code 2718cf2d4 of 2027-01-02
sodium beside the mod, 1920x1080
effects quality MEDIUM
options: -Dmatter.passes=true -XX:+UnlockDiagnosticVMOptions -XX:+DebugNonSafepoints -Dorg.lwjgl.opengl.libname=/root/incoming/mod/build/libglcount.so -Dmatter.calm=0
model name	: AMD Ryzen 9 5950X 16-Core Processor
32
renderer: GPU (on-gpu)
NVIDIA GeForce RTX 5070 Ti, 615.71.09, 16303 MiB
```

### The scenes

|  | raid | far |
|---|---|---|
| frames a second | 375.7 | 339.1 |
| frame, median, ms | 2.6 | 2.6 |
| 95 of 100 under, ms | 5.6 | 5.4 |
| 99 of 100 under, ms | 7.8 | 7.1 |
| longest frame, ms | 61.5 | 44.7 |
| card, ms a frame | 2.4 | 2.8 |
| render thread in the frame, ms | 2.3 | 1.8 |
| card behind at the frame's end, ms | 4.1 | 8.8 |
| client tick, mean, ms | 1.6 | 0.8 |
| of it our tick listeners, ms | 0.42 | 0.26 |
| longest client tick, ms | 48.4 | 5.2 |
| server tick, mean, ms | 3.4 | 2.0 |
| server tick, 95 of 100 under, ms | 6.5 | 3.8 |
| longest server tick, ms | 59.5 | 62.0 |
| garbage of all threads, MB/s | 331.8 | 170.5 |
| of the render thread, MB/s | 79.9 | 58.3 |
| collections | 26.0 | 2.5 |
| in them, ms | 728.0 | 64.0 |
| heap, most, MB | 5569.3 | 4563.3 |
| draw calls a frame | 82.2 | 43.7 |
| compute runs a frame | 32.2 | 22.0 |
| uploads a frame | 29.8 | 40.7 |
| uploaded, KB a frame | 689.0 | 235.0 |
| storage made on the card, KB a frame | 574.7 | 278.1 |
| programs linked in the scene | 0.0 | 0.0 |
| calls that may wait, a frame | 1.1 | 1.2 |
| textures alive, most, MB | 870.5 | 939.8 |
| buffers alive, most, MB | 120.7 | 305.8 |
| card's memory free, least, MB | 14716.0 | 14572.9 |

### Render thread in the frame, processor ms a frame, without the driver

| system | raid | far |
|---|---|---|
| smoke | 0.31 | 0.34 |
| fx-passes | 0.20 | 0.08 |
| nuke-server | 0.00 | 0.18 |
| far | 0.14 | 0.00 |
| scene | 0.06 | 0.06 |
| nuke-air | 0.01 | 0.06 |
| models | 0.06 | 0.00 |
| debris | 0.04 | 0.00 |
| fx-effects | 0.03 | 0.00 |
| nuke-light | 0.02 | 0.03 |
| flight | 0.02 | 0.00 |
| blast | 0.02 | 0.00 |
| the bench itself | 0.02 | 0.01 |
| ui | 0.00 | 0.02 |
| fire | 0.01 | 0.00 |
| game | 0.22 | 0.16 |
| game: light | 0.02 | 0.00 |
| **all** | 1.22 | 0.96 |

### The same inside the driver

| system | raid | far |
|---|---|---|
| smoke | 0.27 | 0.24 |
| fx-passes | 0.24 | 0.20 |
| scene | 0.12 | 0.09 |
| models | 0.09 | 0.00 |
| fire | 0.08 |  |
| the bench itself | 0.04 | 0.04 |
| nuke-light | 0.00 | 0.02 |
| game | 0.48 | 1.32 |
| **all** | 1.33 | 1.92 |

### Client tick, processor ms a tick

| system | raid | far |
|---|---|---|
| sound | 0.34 | 0.03 |
| fx-effects | 0.24 | 0.00 |
| flight | 0.10 | 0.00 |
| nuke-air | 0.00 | 0.08 |
| far | 0.06 | 0.01 |
| blast | 0.04 | 0.00 |
| smoke | 0.03 | 0.01 |
| nuke-sound | 0.01 | 0.02 |
| nuke-light | 0.00 | 0.02 |
| nuke-server | 0.00 | 0.02 |
| scene | 0.01 | 0.00 |
| the bench itself | 0.01 | 0.01 |
| ui | 0.01 | 0.01 |
| game | 0.50 | 0.44 |
| game: entities | 0.15 | 0.05 |
| game: chunks, made and read | 0.02 | 0.01 |
| **all** | 1.55 | 0.74 |

### Server thread, processor ms a second

| system | raid | far |
|---|---|---|
| flight | 9.7 |  |
| ruins | 0.3 | 9.5 |
| debris | 6.7 | 0.2 |
| strike | 6.0 | 6.5 |
| warhead | 5.9 | 0.0 |
| nuke-server | 0.4 | 3.5 |
| scars | 0.0 | 1.8 |
| other of ours | 1.3 | 1.6 |
| fire | 1.5 | 0.3 |
| work | 1.1 | 0.4 |
| base | 1.1 | 0.7 |
| blast | 0.8 | 0.0 |
| game: chunks, made and read | 44.0 | 30.4 |
| game: entities | 13.8 | 22.0 |
| game | 18.9 | 7.4 |
| game: light | 1.3 | 1.4 |
| game: network | 1.0 | 1.1 |
| **all** | 114.6 | 87.2 |

### Background threads, processor ms a second (1000: one core)

| system | raid | far |
|---|---|---|
| smoke | 284 | 33 |
| ruins | 0 | 221 |
| debris | 107 | 2 |
| fire | 7 |  |
| nuke-server |  | 7 |
| blast | 6 |  |
| sound | 2 | 0 |
| game: chunks, made and read | 75 | 77 |
| game: building sections | 71 |  |
| game | 27 | 17 |
| game: light | 5 | 6 |
| game: network | 2 | 1 |
| **all** | 589 | 367 |

### Threads, processor ms a second

|  | raid | far |
|---|---|---|
| the whole game, by the system's own count | 2144.3 | 1974.8 |
| render | 990 | 990 |
| server | 115 | 87 |
| background | 589 | 367 |
| collector | 100 | 66 |
| compiler | 258 | 379 |
| the rest: a processor that draws, the profiler | 94 | 86 |

### Garbage of the render thread, MB/s

| system | raid | far |
|---|---|---|
| smoke | 17.02 | 25.72 |
| the bench itself | 4.79 | 4.65 |
| debris | 4.51 |  |
| fire | 3.15 | 0.08 |
| nuke-server | 0.01 | 2.79 |
| fx-passes | 2.53 | 2.01 |
| fx-effects | 2.37 |  |
| nuke-air | 0.88 | 2.10 |
| flight | 1.59 |  |
| models | 1.50 |  |
| sound | 0.81 |  |
| nuke-light | 0.14 | 0.76 |
| scene | 0.66 | 0.63 |
| blast | 0.65 |  |
| far | 0.23 | 0.16 |
| ruins | 0.04 | 0.16 |
| other of ours | 0.09 | 0.06 |
| nuke-sound | 0.00 | 0.08 |
| warhead | 0.06 |  |
| net-start | 0.05 |  |
| game | 33.09 | 16.13 |
| game: light | 2.42 |  |
| game: network | 1.51 | 1.63 |
| game: entities | 1.54 | 1.15 |
| game: building sections | 0.20 | 0.16 |
| **all** | 79.89 | 58.27 |

### Garbage of all threads, MB/s

| system | raid | far |
|---|---|---|
| smoke | 153.0 | 37.5 |
| ruins | 0.1 | 21.1 |
| debris | 15.1 |  |
| the bench itself | 4.9 | 4.7 |
| flight | 4.0 |  |
| fire | 3.5 | 0.1 |
| nuke-server | 0.1 | 3.3 |
| fx-passes | 2.6 | 2.0 |
| fx-effects | 2.4 |  |
| warhead | 2.4 |  |
| nuke-air | 0.9 | 2.2 |
| sound | 1.7 | 0.0 |
| models | 1.5 |  |
| blast | 1.5 |  |
| strike | 1.2 | 1.3 |
| other of ours | 1.2 | 0.8 |
| nuke-light | 0.1 | 0.8 |
| work | 0.1 | 0.7 |
| scene | 0.7 | 0.6 |
| far | 0.2 | 0.2 |
| net-start | 0.2 |  |
| game: chunks, made and read | 54.9 | 50.8 |
| game | 36.7 | 19.1 |
| game: light | 35.2 | 17.9 |
| game: entities | 5.3 | 5.3 |
| game: network | 1.7 | 1.9 |
| game: building sections | 0.4 | 0.2 |
| **all** | 331.8 | 170.5 |

### The smoke's passes on the card, ms a frame

| system | raid | far |
|---|---|---|
| march | 0.68 | 1.43 |
| front | 0.34 | 0.19 |
| composite | 0.17 | 0.14 |
| adv_m | 0.06 | 0.07 |
| resolve | 0.06 | 0.02 |
| adv_u | 0.04 | 0.05 |
| apron | 0.04 | 0.03 |
| coords | 0.03 | 0.03 |
| smooth | 0.03 | 0.03 |
| rim | 0.02 | 0.03 |
| light | 0.02 | 0.02 |
| wide | 0.02 | 0.01 |
| tiles | 0.02 | 0.02 |
| **all** | 1.65 | 2.22 |

<details><summary>raid: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| game: after_sky | 0.01 | 0.07 | 3.0 | 0.0 | 2.1 | 214.5 | 160.0 | 0.0 | 18.8 |
| game: after_solid_blocks | 0.04 | 0.05 | 13.2 | 0.0 | 0.1 | 11980.7 | 386.4 | 0.0 | 3.7 |
| game: after_entities | 0.05 | 0.31 | 13.4 | 0.0 | 14.1 | 225275.2 | 225275.2 | 0.0 | 27.1 |
| ours: at after_entities | 0.00 | 0.05 | 0.6 | 0.0 | 0.6 | 22050.4 | 22050.4 | 0.0 | 10.4 |
| ours: at after_block_entities | 0.20 | 0.19 | 9.7 | 10.6 | 0.0 | 159.3 | 748.1 | 0.0 | 9.2 |
| game: after_translucent_blocks | 0.02 | 0.02 | 0.3 | 0.0 | 0.3 | 2119.1 | 2119.1 | 0.0 | 2.8 |
| game: after_particles | 0.01 | 0.11 | 0.5 | 0.0 | 0.5 | 92801.4 | 92802.6 | 0.0 | 49.9 |
| layer, gathering | 0.00 | 0.46 | 0.0 | 0.0 | 0.1 | 292.7 | 146.4 | 0.0 | 3.3 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| rest | 0.00 | 0.00 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |
| models | 0.03 | 0.08 | 24.2 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.8 |
| models, depth | 0.04 | 0.04 | 0.9 | 0.0 | 0.9 | 44.3 | 44.3 | 0.0 | 0.7 |
| heat | 0.12 | 0.05 | 1.7 | 0.0 | 1.7 | 96.7 | 96.7 | 0.0 | 1.1 |
| smoke | 1.65 | 0.41 | 0.9 | 21.6 | 0.7 | 9397.0 | 6818.4 | 1.1 | 46.3 |
| probes | 0.01 | 0.03 | 0.7 | 0.0 | 0.7 | 161.3 | 161.3 | 0.0 | 0.5 |
| quads | 0.12 | 0.25 | 3.6 | 0.0 | 7.1 | 340896.8 | 237645.1 | 0.0 | 3.9 |
| bloom | 0.07 | 0.10 | 8.4 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.8 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `BrickCells.join` (smoke) | 74.6 |
| background - `GasBricks$Cells.brick` (smoke) | 61.5 |
| background - `BrickCells.lines` (smoke) | 46.0 |
| render frame `GlKeep.<init>` (smoke) | 44.0 |
| background - `CellPyramid.keep` (smoke) | 26.5 |
| render frame `FxBloom.pass` (fx-passes) | 19.8 |
| background - `BrickCells.border` (smoke) | 19.6 |
| background - `Coarse.solve` (debris) | 16.2 |
| render frame `QuadMesh.draw` (models) | 16.0 |
| render frame `MatterGl.run` (smoke) | 15.6 |
| render frame `FarModels.withAtlasBound` (models) | 14.3 |
| render frame `SceneDepth.update` (scene) | 14.0 |
| render frame `SmokeTubes.square` (smoke) | 14.0 |
| render frame `OwnShader.apply` (scene) | 13.5 |
| render frame `FxQuads.screen` (fx-passes) | 11.7 |
| render frame `Flow.draw` (fire) | 10.8 |
| background - `BrickCells.flat` (smoke) | 10.7 |
| render frame `FarFlightView.way` (far) | 10.4 |

| garbage | MB/s |
|---|---|
| background `BrickCells$Grid.<init>` (smoke): [F | 80.72 |
| background `BrickCells.join` (smoke): [Z | 23.81 |
| background `BrickCells.border` (smoke): [I | 12.95 |
| background `BrickCells.of` (smoke): [B | 12.01 |
| background `GasBricks$Cells.brick` (smoke): [[Lua.zentix.matter.blocks.GasUnit; | 3.65 |
| render `Country.spread` (smoke): [D | 3.11 |
| render `Country.of` (smoke): [D | 2.65 |
| render `FrameChain.read` (the bench itself): [J | 2.43 |
| render `FallsShown.draw` (debris): java.util.ArrayList$Itr | 1.63 |
| render `MatterGl$Program.at` (smoke): ua.zentix.matter.MatterGl$Program$$Lambda+0x0000711a498b7a10 | 1.26 |
| background `Store.doubles` (debris): [D | 1.20 |
| background `CellPyramid.unit` (smoke): [B | 1.06 |

</details>

<details><summary>far: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| game: after_sky | 0.01 | 0.10 | 3.0 | 0.0 | 2.1 | 220.5 | 160.0 | 0.0 | 13.0 |
| game: after_solid_blocks | 0.04 | 0.03 | 10.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 2.6 |
| game: after_entities | 0.03 | 0.30 | 17.7 | 0.0 | 17.7 | 179510.2 | 179510.2 | 0.0 | 31.8 |
| layer, gathering | 0.00 | 0.13 | 0.3 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 6.9 |
| nuclear, gathering | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.4 |
| models | 0.00 | 0.09 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 5.1 |
| models, depth | 0.04 | 0.05 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 0.7 |
| water | 0.05 | 0.06 | 1.0 | 0.0 | 6.1 | 3155.0 | 48.0 | 0.0 | 0.8 |
| ball | 0.05 | 0.03 | 1.0 | 0.0 | 1.0 | 1201.8 | 624.9 | 0.0 | 0.8 |
| composite | 0.11 | 0.06 | 1.0 | 0.0 | 1.1 | 612.9 | 49.3 | 0.1 | 0.8 |
| heat | 0.09 | 0.03 | 1.0 | 0.0 | 1.0 | 2355.6 | 1201.8 | 0.0 | 0.7 |
| smoke | 2.26 | 0.62 | 1.0 | 22.0 | 0.9 | 5475.2 | 70066.6 | 1.1 | 80.6 |
| probes | 0.03 | 0.05 | 1.6 | 0.0 | 2.6 | 4791.7 | 105.2 | 0.0 | 1.3 |
| quads | 0.03 | 0.09 | 2.4 | 0.0 | 4.2 | 41949.9 | 21166.8 | 0.0 | 1.8 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| rest | 0.00 | 0.00 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |
| light: rays | 0.08 | 0.02 | 0.9 | 0.0 | 0.9 | 42.4 | 42.4 | 0.0 | 0.7 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `Collapse.distances` (ruins) | 41.5 |
| render frame `GlKeep.<init>` (smoke) | 27.9 |
| background - `RuinWindow.props` (ruins) | 21.5 |
| render frame `CloudModel.logLine` (nuke-server) | 18.3 |
| background - `ChunkShot.props` (ruins) | 17.1 |
| background - `Blast$Solver.run` (ruins) | 16.0 |
| background - `Blast$Solver.decide` (ruins) | 15.1 |
| background - `ChunkShot$Sec.layers` (ruins) | 14.6 |
| render frame `SceneDepth.update` (scene) | 14.4 |
| render frame `MatterGl.run` (smoke) | 14.3 |
| render frame `OwnShader.apply` (scene) | 11.8 |
| render frame `NukePass.quad` (fx-passes) | 10.4 |
| background - `Collapse.reach` (ruins) | 9.9 |
| background - `Blast$Solver.<init>` (ruins) | 9.4 |
| render frame `NearWater.column` (fx-passes) | 9.3 |
| render frame `Touch.reaches` (smoke) | 9.3 |
| background - `Collapse.support` (ruins) | 9.1 |
| render frame `OpenAir.update` (scene) | 8.7 |

| garbage | MB/s |
|---|---|
| background `BrickCells$Grid.<init>` (smoke): [F | 8.06 |
| render `Country.of` (smoke): [D | 3.21 |
| render `MushroomModel.shape` (nuke-server): ua.zentix.incoming.nuclear.model.MushroomModel$Shape | 2.81 |
| background `RuinWindow.spread` (ruins): [S | 2.78 |
| render `Country.spread` (smoke): [D | 2.48 |
| render `FrameChain.read` (the bench itself): [J | 2.29 |
| render `ClientGas.unread` (smoke): [I | 2.09 |
| render `GasBricks.send` (smoke): ua.zentix.matter.blocks.GasBricks$Sent | 1.98 |
| background `Collapse.land` (ruins): [D | 1.81 |
| background `Collapse.slender` (ruins): [I | 1.72 |
| background `RuinWindow.<init>` (ruins): [I | 1.60 |
| render `MatterGl$Program.at` (smoke): ua.zentix.matter.MatterGl$Program$$Lambda+0x0000711a498b7a10 | 1.43 |

</details>

