## bench-1

```
code 2718cf2d4 of 2027-01-02
sodium beside the mod, 1920x1080
effects quality MEDIUM
options: -Dmatter.passes=true -XX:+UnlockDiagnosticVMOptions -XX:+DebugNonSafepoints -Dorg.lwjgl.opengl.libname=/root/incoming/mod/build/libglcount.so -Dmatter.calm=1
model name	: AMD Ryzen 9 5950X 16-Core Processor
32
renderer: GPU (on-gpu)
NVIDIA GeForce RTX 5070 Ti, 615.71.09, 16303 MiB
```

### The scenes

|  | raid | far |
|---|---|---|
| frames a second | 384.8 | 358.9 |
| frame, median, ms | 2.6 | 2.4 |
| 95 of 100 under, ms | 5.3 | 5.2 |
| 99 of 100 under, ms | 8.1 | 7.2 |
| longest frame, ms | 65.2 | 46.2 |
| card, ms a frame | 2.3 | 2.7 |
| render thread in the frame, ms | 2.3 | 1.7 |
| card behind at the frame's end, ms | 3.0 | 8.2 |
| client tick, mean, ms | 1.6 | 0.8 |
| of it our tick listeners, ms | 0.41 | 0.26 |
| longest client tick, ms | 15.3 | 24.7 |
| server tick, mean, ms | 3.5 | 2.0 |
| server tick, 95 of 100 under, ms | 6.6 | 3.8 |
| longest server tick, ms | 77.0 | 51.9 |
| garbage of all threads, MB/s | 333.8 | 171.3 |
| of the render thread, MB/s | 80.0 | 59.2 |
| collections | 30.5 | 4.0 |
| in them, ms | 753.5 | 76.0 |
| heap, most, MB | 5394.2 | 4664.4 |
| draw calls a frame | 87.8 | 42.5 |
| compute runs a frame | 27.1 | 16.1 |
| uploads a frame | 34.1 | 39.5 |
| uploaded, KB a frame | 684.2 | 222.6 |
| storage made on the card, KB a frame | 572.1 | 261.9 |
| programs linked in the scene | 0.0 | 0.0 |
| calls that may wait, a frame | 1.0 | 1.2 |
| textures alive, most, MB | 896.7 | 940.0 |
| buffers alive, most, MB | 122.5 | 307.8 |
| card's memory free, least, MB | 14681.0 | 14566.1 |

### Render thread in the frame, processor ms a frame, without the driver

| system | raid | far |
|---|---|---|
| smoke | 0.29 | 0.29 |
| fx-passes | 0.20 | 0.07 |
| nuke-server | 0.00 | 0.17 |
| far | 0.14 | 0.00 |
| scene | 0.06 | 0.06 |
| nuke-air | 0.01 | 0.06 |
| debris | 0.04 | 0.00 |
| models | 0.04 | 0.00 |
| fx-effects | 0.03 | 0.00 |
| nuke-light | 0.02 | 0.03 |
| flight | 0.03 | 0.00 |
| blast | 0.02 | 0.00 |
| the bench itself | 0.01 | 0.01 |
| fire | 0.01 | 0.00 |
| ui | 0.00 | 0.01 |
| game | 0.23 | 0.16 |
| game: light | 0.02 | 0.00 |
| **all** | 1.19 | 0.90 |

### The same inside the driver

| system | raid | far |
|---|---|---|
| smoke | 0.26 | 0.22 |
| fx-passes | 0.25 | 0.20 |
| scene | 0.13 | 0.09 |
| models | 0.09 | 0.00 |
| fire | 0.08 | 0.00 |
| the bench itself | 0.04 | 0.04 |
| nuke-light | 0.00 | 0.02 |
| game | 0.45 | 1.23 |
| **all** | 1.31 | 1.81 |

### Client tick, processor ms a tick

| system | raid | far |
|---|---|---|
| sound | 0.38 | 0.03 |
| fx-effects | 0.21 | 0.00 |
| flight | 0.09 | 0.00 |
| nuke-air | 0.00 | 0.09 |
| far | 0.07 | 0.01 |
| blast | 0.03 |  |
| nuke-sound | 0.01 | 0.02 |
| smoke | 0.02 | 0.02 |
| nuke-server | 0.00 | 0.02 |
| nuke-light | 0.00 | 0.02 |
| the bench itself | 0.02 | 0.01 |
| ui | 0.01 | 0.02 |
| fire | 0.01 | 0.00 |
| game | 0.49 | 0.39 |
| game: entities | 0.12 | 0.05 |
| game: chunks, made and read | 0.02 | 0.02 |
| game: network | 0.01 | 0.01 |
| **all** | 1.53 | 0.72 |

### Server thread, processor ms a second

| system | raid | far |
|---|---|---|
| flight | 9.5 | 0.0 |
| ruins | 0.3 | 8.2 |
| debris | 8.1 | 0.1 |
| warhead | 6.6 | 0.0 |
| strike | 6.1 | 6.4 |
| nuke-server | 0.3 | 1.7 |
| fire | 1.6 | 0.3 |
| work | 1.5 | 0.5 |
| base | 1.5 | 0.8 |
| scars | 0.0 | 1.1 |
| other of ours | 1.0 | 1.1 |
| blast | 0.8 |  |
| game: chunks, made and read | 42.5 | 24.0 |
| game | 19.4 | 23.6 |
| game: entities | 14.8 | 18.4 |
| game: light | 1.3 | 1.4 |
| game: network | 1.1 | 0.9 |
| **all** | 117.1 | 88.9 |

### Background threads, processor ms a second (1000: one core)

| system | raid | far |
|---|---|---|
| smoke | 302 | 34 |
| ruins | 0 | 198 |
| debris | 89 | 1 |
| fire | 12 |  |
| nuke-server |  | 6 |
| blast | 5 |  |
| game: building sections | 78 |  |
| game: chunks, made and read | 76 | 78 |
| game | 27 | 17 |
| game: light | 4 | 7 |
| game: network | 3 | 1 |
| **all** | 600 | 345 |

### Threads, processor ms a second

|  | raid | far |
|---|---|---|
| the whole game, by the system's own count | 2180.6 | 1979.5 |
| render | 989 | 990 |
| server | 117 | 89 |
| background | 600 | 345 |
| collector | 116 | 91 |
| compiler | 267 | 374 |
| the rest: a processor that draws, the profiler | 92 | 91 |

### Garbage of the render thread, MB/s

| system | raid | far |
|---|---|---|
| smoke | 15.27 | 24.88 |
| the bench itself | 4.33 | 4.40 |
| debris | 4.16 |  |
| nuke-server |  | 4.03 |
| fire | 3.05 | 0.08 |
| fx-passes | 2.91 | 2.96 |
| fx-effects | 2.10 | 0.08 |
| nuke-air | 0.91 | 1.87 |
| models | 1.67 | 0.16 |
| flight | 1.47 |  |
| scene | 0.82 | 0.72 |
| sound | 0.80 |  |
| blast | 0.71 |  |
| nuke-light | 0.13 | 0.61 |
| far | 0.23 | 0.15 |
| other of ours | 0.14 |  |
| net-start | 0.10 |  |
| warhead | 0.06 |  |
| ruins | 0.05 |  |
| mixins | 0.02 |  |
| game | 35.05 | 16.32 |
| game: light | 2.88 |  |
| game: network | 1.65 | 1.84 |
| game: entities | 1.20 | 0.86 |
| game: building sections | 0.23 | 0.21 |
| **all** | 79.96 | 59.18 |

### Garbage of all threads, MB/s

| system | raid | far |
|---|---|---|
| smoke | 156.7 | 37.2 |
| ruins | 0.1 | 22.5 |
| debris | 14.7 |  |
| the bench itself | 4.4 | 4.5 |
| nuke-server | 0.1 | 4.4 |
| fire | 4.0 | 0.2 |
| flight | 3.9 | 0.0 |
| fx-passes | 3.0 | 3.0 |
| warhead | 2.3 |  |
| fx-effects | 2.1 | 0.1 |
| nuke-air | 0.9 | 1.9 |
| models | 1.7 | 0.2 |
| sound | 1.6 |  |
| blast | 1.4 |  |
| other of ours | 1.2 | 0.1 |
| strike | 1.0 | 1.0 |
| scene | 0.8 | 0.7 |
| nuke-light | 0.1 | 0.6 |
| work | 0.1 | 0.6 |
| net-start | 0.3 |  |
| far | 0.2 | 0.2 |
| game: chunks, made and read | 52.5 | 48.9 |
| game | 38.7 | 19.7 |
| game: light | 34.5 | 18.0 |
| game: entities | 5.0 | 5.2 |
| game: network | 1.8 | 2.0 |
| game: building sections | 0.5 | 0.2 |
| **all** | 333.8 | 171.3 |

### The smoke's passes on the card, ms a frame

| system | raid | far |
|---|---|---|
| march | 0.68 | 1.43 |
| front | 0.34 | 0.19 |
| composite | 0.17 | 0.14 |
| resolve | 0.06 | 0.02 |
| adv_m | 0.04 | 0.04 |
| adv_u | 0.03 | 0.02 |
| apron | 0.03 | 0.02 |
| tiles | 0.02 | 0.02 |
| **all** | 1.53 | 2.01 |

<details><summary>raid: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| game: after_sky | 0.01 | 0.07 | 3.0 | 0.0 | 2.1 | 213.2 | 160.0 | 0.0 | 19.6 |
| game: after_solid_blocks | 0.04 | 0.05 | 13.6 | 0.0 | 0.1 | 12842.2 | 285.7 | 0.0 | 3.8 |
| game: after_entities | 0.06 | 0.33 | 17.5 | 0.0 | 18.2 | 230344.5 | 230344.5 | 0.0 | 31.7 |
| ours: at after_entities | 0.00 | 0.04 | 0.7 | 0.0 | 0.7 | 18433.4 | 18433.4 | 0.0 | 9.2 |
| ours: at after_block_entities | 0.24 | 0.19 | 10.0 | 10.2 | 0.0 | 874.2 | 2297.7 | 0.0 | 8.9 |
| game: after_translucent_blocks | 0.02 | 0.02 | 0.3 | 0.0 | 0.3 | 1965.9 | 1965.9 | 0.0 | 2.6 |
| game: after_particles | 0.01 | 0.11 | 0.7 | 0.0 | 0.7 | 89870.0 | 89871.2 | 0.0 | 47.8 |
| layer, gathering | 0.00 | 0.46 | 0.0 | 0.0 | 0.0 | 227.2 | 113.6 | 0.0 | 3.4 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| rest | 0.00 | 0.00 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |
| models | 0.03 | 0.08 | 24.7 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.8 |
| models, depth | 0.04 | 0.05 | 0.9 | 0.0 | 0.9 | 44.4 | 44.4 | 0.0 | 0.7 |
| heat | 0.12 | 0.05 | 1.7 | 0.0 | 1.7 | 100.5 | 100.5 | 0.0 | 1.2 |
| smoke | 1.55 | 0.37 | 0.9 | 17.0 | 0.6 | 7825.3 | 6659.4 | 1.0 | 40.2 |
| probes | 0.01 | 0.03 | 0.6 | 0.0 | 0.6 | 154.5 | 154.5 | 0.0 | 0.5 |
| quads | 0.12 | 0.25 | 3.6 | 0.0 | 7.2 | 337680.4 | 235309.3 | 0.0 | 3.9 |
| bloom | 0.07 | 0.11 | 8.5 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.8 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `BrickCells.join` (smoke) | 82.5 |
| background - `GasBricks$Cells.brick` (smoke) | 66.8 |
| background - `BrickCells.lines` (smoke) | 48.7 |
| render frame `GlKeep.<init>` (smoke) | 45.6 |
| background - `CellPyramid.keep` (smoke) | 30.1 |
| render frame `FxBloom.pass` (fx-passes) | 21.2 |
| background - `BrickCells.border` (smoke) | 19.6 |
| render frame `FarModels.withAtlasBound` (models) | 15.8 |
| render frame `SmokeTubes.square` (smoke) | 14.4 |
| render frame `SceneDepth.update` (scene) | 14.3 |
| render frame `OwnShader.apply` (scene) | 13.7 |
| render frame `MatterGl.run` (smoke) | 13.4 |
| background - `Coarse.solve` (debris) | 13.1 |
| render frame `FxQuads.screen` (fx-passes) | 12.4 |
| render frame `FrameCopy.depth` (scene) | 11.2 |
| render frame `Flow.draw` (fire) | 11.2 |
| background - `BrickCells.flat` (smoke) | 10.7 |
| render frame `FarFlightView.way` (far) | 10.3 |

| garbage | MB/s |
|---|---|
| background `BrickCells$Grid.<init>` (smoke): [F | 87.16 |
| background `BrickCells.join` (smoke): [Z | 25.65 |
| background `BrickCells.border` (smoke): [I | 11.62 |
| background `BrickCells.of` (smoke): [B | 11.04 |
| background `GasBricks$Cells.brick` (smoke): [[Lua.zentix.matter.blocks.GasUnit; | 3.26 |
| render `Country.spread` (smoke): [D | 2.79 |
| render `FrameChain.read` (the bench itself): [J | 2.55 |
| render `Country.of` (smoke): [D | 2.46 |
| render `FallsShown.draw` (debris): java.util.ArrayList$Itr | 1.64 |
| render `MatterGl$Program.at` (smoke): ua.zentix.matter.MatterGl$Program$$Lambda+0x00007974418a8000 | 1.26 |
| background `Store.doubles` (debris): [D | 1.24 |
| background `CellPyramid.unit` (smoke): [B | 1.11 |

</details>

<details><summary>far: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| game: after_sky | 0.01 | 0.10 | 3.0 | 0.0 | 2.1 | 217.2 | 160.0 | 0.0 | 12.9 |
| game: after_solid_blocks | 0.04 | 0.03 | 10.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 2.6 |
| game: after_entities | 0.02 | 0.28 | 16.5 | 0.0 | 16.5 | 167443.2 | 167443.2 | 0.0 | 29.9 |
| layer, gathering | 0.00 | 0.13 | 0.3 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 7.0 |
| nuclear, gathering | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.4 |
| models | 0.00 | 0.09 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 5.2 |
| models, depth | 0.04 | 0.05 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 0.7 |
| water | 0.05 | 0.06 | 1.0 | 0.0 | 6.1 | 3153.9 | 48.0 | 0.0 | 0.8 |
| ball | 0.05 | 0.03 | 1.0 | 0.0 | 1.0 | 1138.0 | 593.0 | 0.0 | 0.8 |
| composite | 0.11 | 0.06 | 1.0 | 0.0 | 1.1 | 583.5 | 49.2 | 0.1 | 0.8 |
| heat | 0.08 | 0.03 | 1.0 | 0.0 | 1.0 | 2228.1 | 1138.0 | 0.0 | 0.8 |
| smoke | 2.09 | 0.54 | 1.0 | 16.1 | 0.8 | 4930.6 | 66193.0 | 1.1 | 75.7 |
| probes | 0.03 | 0.05 | 1.6 | 0.0 | 2.6 | 4798.1 | 105.4 | 0.0 | 1.3 |
| quads | 0.03 | 0.09 | 2.4 | 0.0 | 4.2 | 41957.3 | 21170.4 | 0.0 | 1.8 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| rest | 0.00 | 0.00 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |
| light: rays | 0.08 | 0.02 | 0.9 | 0.0 | 0.9 | 42.1 | 42.1 | 0.0 | 0.7 |

| method (innermost of ours) | ms a second |
|---|---|
| render frame `GlKeep.<init>` (smoke) | 32.8 |
| background - `Collapse.support` (ruins) | 28.9 |
| background - `RuinWindow.props` (ruins) | 23.3 |
| render frame `CloudModel.logLine` (nuke-server) | 18.1 |
| background - `Blast$Solver.run` (ruins) | 18.0 |
| background - `Blast$Solver.decide` (ruins) | 17.7 |
| render frame `SceneDepth.update` (scene) | 14.1 |
| background - `ChunkShot$Sec.layers` (ruins) | 12.5 |
| background - `Collapse.distances` (ruins) | 12.2 |
| render frame `MatterGl.run` (smoke) | 12.0 |
| render frame `OwnShader.apply` (scene) | 11.0 |
| render frame `NukePass.quad` (fx-passes) | 11.0 |
| render frame `OpenAir.update` (scene) | 9.7 |
| render frame `Waves$Wave.open` (smoke) | 9.3 |
| render frame `NearWater.column` (fx-passes) | 9.2 |
| background - `Blast$Solver.<init>` (ruins) | 9.0 |
| background - `Collapse.land` (ruins) | 8.7 |
| render frame `SourceProbes.update` (fx-passes) | 8.4 |

| garbage | MB/s |
|---|---|
| background `BrickCells$Grid.<init>` (smoke): [F | 8.78 |
| render `MushroomModel.shape` (nuke-server): ua.zentix.incoming.nuclear.model.MushroomModel$Shape | 4.06 |
| render `Country.of` (smoke): [D | 3.44 |
| background `RuinWindow.spread` (ruins): [S | 2.89 |
| render `Country.spread` (smoke): [D | 2.74 |
| render `FrameChain.read` (the bench itself): [J | 2.49 |
| render `GasBricks.send` (smoke): ua.zentix.matter.blocks.GasBricks$Sent | 2.33 |
| background `RuinWindow.<init>` (ruins): [I | 2.10 |
| background `Collapse.land` (ruins): [D | 1.75 |
| background `Collapse.slender` (ruins): [I | 1.60 |
| render `ClientGas.unread` (smoke): [I | 1.58 |
| server `RuinContext.shadow` (ruins): [I | 1.51 |

</details>

