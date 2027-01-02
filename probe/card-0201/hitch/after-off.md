## after-off

```
code f8ce422f4 of 2027-01-02
sodium beside the mod, 1920x1080
effects quality OFF
options: -Dmatter.passes=true -Xlog:safepoint,gc*:file=/root/incoming/mod/build/bench-stops.log:utctime:filecount=0 -XX:+UnlockDiagnosticVMOptions -XX:+DebugNonSafepoints -Dorg.lwjgl.opengl.libname=/root/incoming/mod/build/libglcount.so 
model name	: AMD Ryzen 9 5950X 16-Core Processor
32
renderer: GPU (on-gpu)
NVIDIA GeForce RTX 5070 Ti, 615.71.09, 16303 MiB
```

### The scenes

|  | first |
|---|---|
| frames a second | 305.4 |
| frame, median, ms | 2.4 |
| 95 of 100 under, ms | 5.8 |
| 99 of 100 under, ms | 14.4 |
| longest frame, ms | 113.5 |
| the same without the machine's stops, ms | 112.7 |
| card, ms a frame | 3.0 |
| render thread in the frame, ms | 2.6 |
| card behind at the frame's end, ms | 6.9 |
| client tick, mean, ms | 2.3 |
| of it our tick listeners, ms | 1.23 |
| longest client tick, ms | 42.8 |
| the same without the stops, ms | 20.8 |
| server tick, mean, ms | 7.3 |
| server tick, 95 of 100 under, ms | 23.7 |
| longest server tick, ms | 53.1 |
| the same without the stops, ms | 32.6 |
| garbage of all threads, MB/s | 314.1 |
| of the render thread, MB/s | 60.5 |
| collections | 6.0 |
| in them, ms | 79.0 |
| heap, most, MB | 2775.2 |
| draw calls a frame | 41.8 |
| compute runs a frame | 22.9 |
| uploads a frame | 41.7 |
| uploaded, KB a frame | 359.1 |
| storage made on the card, KB a frame | 416.4 |
| programs linked in the scene | 0.0 |
| calls that may wait, a frame | 1.2 |
| textures alive, most, MB | 765.3 |
| buffers alive, most, MB | 321.2 |
| card's memory free, least, MB | 14769.4 |

### Render thread in the frame, processor ms a frame, without the driver

| system | first |
|---|---|
| smoke | 0.32 |
| nuke-server | 0.21 |
| fx-passes | 0.11 |
| scene | 0.10 |
| nuke-air | 0.09 |
| fx-effects | 0.08 |
| nuke-light | 0.06 |
| ruins | 0.04 |
| debris | 0.03 |
| the bench itself | 0.03 |
| scars | 0.02 |
| ui | 0.01 |
| game | 0.26 |
| game: entities | 0.01 |
| **all** | 1.41 |

### The same inside the driver

| system | first |
|---|---|
| smoke | 0.30 |
| fx-passes | 0.24 |
| scene | 0.12 |
| debris | 0.07 |
| the bench itself | 0.05 |
| fx-effects | 0.03 |
| nuke-light | 0.02 |
| game | 0.73 |
| **all** | 1.58 |

### Client tick, processor ms a tick

| system | first |
|---|---|
| nuke-air | 0.35 |
| fx-effects | 0.20 |
| sound | 0.12 |
| nuke-sound | 0.09 |
| smoke | 0.06 |
| nuke-server | 0.06 |
| ui | 0.02 |
| nuke-light | 0.02 |
| other of ours | 0.02 |
| the bench itself | 0.02 |
| far | 0.01 |
| ruins | 0.01 |
| game | 0.52 |
| game: entities | 0.18 |
| game: chunks, made and read | 0.03 |
| game: network | 0.01 |
| **all** | 1.75 |

### Server thread, processor ms a second

| system | first |
|---|---|
| ruins | 38.1 |
| strike | 16.0 |
| mixins | 11.8 |
| nuke-server | 10.2 |
| scars | 9.6 |
| other of ours | 6.2 |
| work | 4.9 |
| base | 2.5 |
| fire | 0.9 |
| game: chunks, made and read | 81.2 |
| game: entities | 22.8 |
| game | 19.1 |
| game: light | 3.4 |
| game: network | 2.1 |
| **all** | 230.1 |

### Background threads, processor ms a second (1000: one core)

| system | first |
|---|---|
| ruins | 1553 |
| smoke | 162 |
| scars | 88 |
| nuke-server | 25 |
| debris | 15 |
| other of ours | 7 |
| game: chunks, made and read | 169 |
| game: building sections | 92 |
| game | 90 |
| game: light | 24 |
| game: network | 6 |
| **all** | 2234 |

### Threads, processor ms a second

|  | first |
|---|---|
| the whole game, by the system's own count | 6721.3 |
| render | 948 |
| server | 230 |
| background | 2234 |
| collector | 171 |
| compiler | 2544 |
| the rest: a processor that draws, the profiler | 595 |

### Garbage of the render thread, MB/s

| system | first |
|---|---|
| smoke | 16.60 |
| fx-passes | 2.87 |
| nuke-server | 2.61 |
| the bench itself | 2.57 |
| nuke-air | 2.26 |
| scars | 1.99 |
| debris | 1.68 |
| fx-effects | 0.93 |
| scene | 0.55 |
| ruins | 0.51 |
| nuke-light | 0.25 |
| far | 0.13 |
| mixins | 0.13 |
| nuke-sound | 0.10 |
| models | 0.06 |
| game | 22.90 |
| game: light | 1.50 |
| game: network | 1.48 |
| game: entities | 0.93 |
| game: building sections | 0.40 |
| **all** | 60.47 |

### Garbage of all threads, MB/s

| system | first |
|---|---|
| ruins | 37.0 |
| smoke | 30.9 |
| nuke-server | 5.5 |
| work | 5.2 |
| scars | 4.3 |
| debris | 3.8 |
| other of ours | 3.2 |
| fx-passes | 2.9 |
| the bench itself | 2.7 |
| nuke-air | 2.3 |
| strike | 1.7 |
| ui | 1.3 |
| fx-effects | 0.9 |
| mixins | 0.8 |
| scene | 0.5 |
| flight | 0.4 |
| nuke-light | 0.2 |
| game: chunks, made and read | 144.8 |
| game | 29.9 |
| game: light | 25.9 |
| game: entities | 4.6 |
| game: network | 2.8 |
| game: building sections | 1.7 |
| **all** | 314.1 |

### The smoke's passes on the card, ms a frame

| system | first |
|---|---|
| march | 1.01 |
| front | 0.25 |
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
| ours: before the frame | 0.00 | 0.05 | 0.0 | 0.0 | 0.2 | 1647.6 | 19612.8 | 0.0 | 2.8 |
| game: after_sky | 0.01 | 0.14 | 3.0 | 0.0 | 2.1 | 225.0 | 160.0 | 0.0 | 20.2 |
| game: after_solid_blocks | 0.07 | 0.11 | 8.1 | 0.0 | 0.1 | 6250.8 | 4783.4 | 0.0 | 10.9 |
| ours: at after_cutout_blocks | 0.11 | 0.10 | 1.8 | 6.2 | 2.6 | 13147.0 | 13093.3 | 0.0 | 4.8 |
| game: after_entities | 0.06 | 0.32 | 14.5 | 0.0 | 14.5 | 145165.2 | 145165.2 | 0.0 | 28.4 |
| ours: at after_block_entities | 0.01 | 0.02 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.5 |
| game: after_translucent_blocks | 0.00 | 0.02 | 0.3 | 0.0 | 0.3 | 1090.8 | 1090.8 | 0.0 | 1.7 |
| game: after_particles | 0.01 | 0.12 | 0.9 | 0.0 | 0.9 | 132207.5 | 132207.5 | 0.0 | 29.3 |
| layer, gathering | 0.00 | 0.17 | 0.4 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 7.4 |
| nuclear, gathering | 0.00 | 0.02 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.4 |
| light: reading land | 0.00 | 0.02 | 0.0 | 0.0 | 0.3 | 248.6 | 124.3 | 0.0 | 0.0 |
| light: reading blocks | 0.01 | 0.02 | 0.0 | 0.0 | 0.1 | 1045.4 | 522.7 | 0.0 | 0.1 |
| models | 0.00 | 0.10 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 5.4 |
| models, depth | 0.04 | 0.06 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 0.8 |
| water | 0.06 | 0.07 | 1.0 | 0.0 | 6.1 | 3177.0 | 48.0 | 0.0 | 0.8 |
| ball | 0.06 | 0.04 | 1.0 | 0.0 | 1.0 | 5161.9 | 2605.0 | 0.0 | 0.8 |
| composite | 0.16 | 0.10 | 1.0 | 0.0 | 1.1 | 1359.1 | 509.1 | 0.1 | 1.2 |
| heat | 0.11 | 0.05 | 1.0 | 0.0 | 1.0 | 2605.0 | 1326.5 | 0.0 | 0.7 |
| smoke | 1.85 | 0.72 | 1.0 | 16.8 | 0.6 | 8452.8 | 83344.8 | 1.1 | 53.7 |
| probes | 0.24 | 0.06 | 1.6 | 0.0 | 2.6 | 4978.3 | 103.0 | 0.0 | 1.2 |
| quads | 0.05 | 0.11 | 2.4 | 0.0 | 4.0 | 39938.6 | 20661.9 | 0.0 | 1.8 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.3 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| ours: gui concussion | 0.01 | 0.03 | 0.4 | 0.0 | 0.4 | 21.0 | 21.0 | 0.0 | 0.2 |
| rest | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |
| light: rays | 0.06 | 0.03 | 0.9 | 0.0 | 0.9 | 41.1 | 41.1 | 0.0 | 0.7 |
| light: filter | 0.02 | 0.01 | 0.4 | 0.0 | 0.4 | 20.5 | 20.5 | 0.0 | 0.3 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `Blast$Solver.decide` (ruins) | 275.8 |
| background - `Collapse.land` (ruins) | 167.2 |
| background - `Blast$Solver.<init>` (ruins) | 139.2 |
| background - `Collapse.props` (ruins) | 105.2 |
| background - `Collapse.<init>` (ruins) | 94.3 |
| background - `Collapse.idx` (ruins) | 92.8 |
| background - `Blast$Solver.aroundBreaks` (ruins) | 79.4 |
| background - `Collapse.support` (ruins) | 71.8 |
| background - `Bare.of` (scars) | 68.4 |
| background - `ChunkShot$Sec.layers` (ruins) | 65.0 |
| background - `Blast$Solver.skyAir` (ruins) | 58.0 |
| background - `Blast$Solver.run` (ruins) | 53.0 |
| background - `RuinWindow.props` (ruins) | 39.0 |
| background - `BrickCells.join` (smoke) | 33.9 |
| render frame `GlKeep.<init>` (smoke) | 29.7 |
| background - `Blast$Solver.topOr` (ruins) | 25.5 |
| background - `ChunkShot.land` (ruins) | 24.7 |
| background - `Collapse.distances` (ruins) | 24.0 |

| garbage | MB/s |
|---|---|
| background `Waves$Wave.<init>` (smoke): [F | 6.72 |
| background `RuinWindow.spread` (ruins): [S | 6.23 |
| background `GameBlocks$Columns.<init>` (smoke): [I | 3.21 |
| server `RuinContext.shadow` (ruins): [I | 3.15 |
| server `BlockLighting$Batch.advance` (work): [I | 3.04 |
| background `RuinWindow.<init>` (ruins): [I | 2.74 |
| render `MushroomModel.shape` (nuke-server): ua.zentix.incoming.nuclear.model.MushroomModel$Shape | 2.60 |
| render `FrameChain.read` (the bench itself): [J | 1.80 |
| render `Country.spread` (smoke): [D | 1.77 |
| background `Blast$Solver.<init>` (ruins): [B | 1.61 |
| render `Country.of` (smoke): [D | 1.51 |
| background `Blast$Solver.<init>` (ruins): [D | 1.50 |

</details>

<details><summary>first: the longest frames and ticks, and what stood in each</summary>

- round 1, **frame 106.7 ms** at 0.61 s: processor 42.1, all threads stood still 1.3 (ICBufferFull 1.3); before the drawing 22.7, ours: before the frame 4.9, game: after_solid_blocks 4.2, ours: at after_cutout_mipped_blocks 3.4, game: after_entities 2.7, layer, gathering 2.6, light: reading land 2.1, light: reading blocks 5.0, composite 3.3, heat 1.6, smoke 51.6; card 70.5
    - 4.4 `Brick.air < MatterEngine.open < .. < FxLayer.draw < FxLayer.render`
    - 4.4 `MatterGl.run < MatterPicture.draw < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 2.2 `OwnShader.apply < NukePass.quad < .. < FxLayer.draw < FxLayer.render [ShaderInstance.apply > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 2.2 `OpenAir.fill < OpenAir.load < .. < FxLayer.draw < FxLayer.render`
    - 2.2 `MatterGl$Program.at < MatterGl$Program.i < .. < FxLayer.draw < FxLayer.render [HashMap.computeIfAbsent]`
    - 2.2 `MatterGl.run < MatterEngine.rouse < .. < FxLayer.draw < FxLayer.render [6.__pthread_mutex_unlock]`
    - 2.2 `MatterStream.to < MatterPicture.shine < .. < FxLayer.draw < FxLayer.render [2.__tls_get_addr]`
    - 2.2 `MatterPicture.draw < MatterWarm.draw < .. < FxLayer.draw < FxLayer.render [GL20C.glUniform4iv]`
- round 1, **frame 103.9 ms** at 0.00 s: processor 88.5, all threads stood still 0.2 (ICBufferFull 0.2); before the drawing 45.5, ours: before the frame 4.4, game: after_solid_blocks 5.7, game: after_entities 1.4, layer, gathering 3.1, light: reading land 2.4, light: reading blocks 2.3, ball 1.2, composite 5.7, heat 3.1, smoke 25.9; card 36.7
    - 8.2 `Country.spread < Country.of < .. < FxLayer.draw < FxLayer.render`
    - 3.3 `DevBench.frame < DevHands.frame [so.CodeHeap::next_used]`
    - 3.3 `TremorSounds.rattle < TremorSounds.tick < ClientNuclear.tick`
    - 3.3 `Waves$Patch.<init> < Waves.patch < .. < FxLayer.draw < FxLayer.render`
    - 3.3 `NukeAfter.storm < NukeAfter.measure < .. < NukeSounds$Schedule.tick < ClientNuclear.tick`
    - 1.6 `FlashMarksClient.parsed < FlashMarksClient.index < FlashMarksClient.section < FlashMarksMesh.onSection [so.SymbolTable::do_lookup]`
    - 1.6 `GlKeep.<init> < MatterWarm.rehearse < .. < FxLayer.draw < FxLayer.render [6.getpid]`
    - 1.6 `Country.settled < Country.summits < .. < FxLayer.draw < FxLayer.render`
- round 1, **frame 101.1 ms** at 0.34 s: processor 37.5, all threads stood still 0.4 (ICBufferFull 0.4); before the drawing 9.6, game: after_sky 13.0, game: after_solid_blocks 6.5, game: after_entities 4.0, layer, gathering 6.9, light: reading land 6.0, light: reading blocks 3.8, composite 1.8, heat 5.0, smoke 41.2; card 72.0
    - 6.3 `MatterGl.run < MatterPicture.draw < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 3.1 `Country.spread < Country.of < .. < FxLayer.draw < FxLayer.render`
    - 3.1 `NuclearHaze.gather < FireStorm.fires < .. < FxLayer.draw < FxLayer.render`
    - 3.1 `HeatPass.stormMap < HeatPass.draw < FxLayer.draw < FxLayer.render`
    - 1.6 `GlKeep.<init> < MatterWarm.rehearse < .. < FxLayer.draw < FxLayer.render`
    - 1.6 `NuclearHaze.gather < FireStorm.fires < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libc.so.6]`
    - 1.6 `game: ClonedChunkSectionCache.acquire > Long2ReferenceLinkedOpenHashMap.getAndMoveToLast`
    - 1.6 `game: RenderSection.isBuilt`
- round 1, **frame 99.8 ms** at 1.27 s: processor 71.8, all threads stood still 26.0 (G1TryInitiateConcMark 25.9, ICBufferFull 0.1); before the drawing 3.9, ours: before the frame 3.8, game: after_solid_blocks 2.0, light: reading land 1.5, smoke 83.3; card 90.1
    - 12.9 `MatterGl.run < MatterEngine.transport < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 4.3 `Country.spread < Country.of < .. < FxLayer.draw < FxLayer.render`
    - 4.3 `MatterGl.run < MatterEngine.ends < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 4.3 `Waves.read < Waves.room < .. < FxLayer.draw < FxLayer.render`
    - 3.2 `MatterGl.run < MatterEngine.ends < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libc.so.6]`
    - 3.2 `MatterGl$Watch.mark < MatterGl.mark < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 2.1 `MatterGl.run < MatterEngine.transport < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libc.so.6]`
    - 2.1 `WaveFalls.near < WaveFalls.prepare < WaveFalls.frame`
- round 1, **frame 97.9 ms** at 0.51 s: processor 34.5, all threads stood still 0.0; before the drawing 7.3, game: after_solid_blocks 31.5, game: after_entities 15.3, light: reading land 1.9, light: reading blocks 2.7, composite 1.5, smoke 32.1, rest 3.1; card 35.8
    - 8.6 `MatterGl.run < MatterPicture.draw < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 2.9 `game: SectionRenderDataStorage.setVertexData`
    - 1.4 `game: GlStateTracker.clear`
    - 1.4 `Country.of < Waves.lay < .. < FxLayer.draw < FxLayer.render`
    - 1.4 `game: LinearCongruentialGenerator.next`
    - 1.4 `game: .I2C/C2I adapters`
    - 1.4 `FarRenderer.view < FxLayer.draw < FxLayer.render [FdLibm.__HI]`
    - 1.4 `Country.spread < Country.of < .. < FxLayer.draw < FxLayer.render`
- round 1, **client tick 43.8 ms** at 3.65 s: processor 7.4, all threads stood still 36.0 (G1TryInitiateConcMark 36.0)
    - 1.1 `BlastGust.speed < BlastGust.at < Fragments$Fragment.tick [so.OopMapStream::find_next]`
    - 1.1 `game: .flush_icache_stub`
    - 1.1 `NukeDust.front < ClientNuclear.tick`
    - 1.1 `FxParticle.move < FxParticle.tick < FxPool.tick`
    - 1.1 `game: so.BarrierSetNMethod::nmethod_stub_entry_barrier`
    - 1.1 `Fragments.torn < NukeDust.debris < .. < ClientNuclear$Active.tick < ClientNuclear.tick [DirectMethodHandle$Holder.newInvokeSpecial]`
    - 1.1 `game: Minecraft.tick > EventBus.post`
- round 1, **client tick 23.3 ms** at 0.01 s: processor 14.3, all threads stood still 0.0
    - 2.9 `NukeAfter.storm < NukeAfter.measure < .. < NukeSounds$Schedule.tick < ClientNuclear.tick`
    - 1.4 `EyeShields.tick < ClientNuclear.tick [6.__pthread_mutex_unlock]`
    - 1.4 `FrightVoices.tick < FrightPose.tick [so.Method::is_not_compilable]`
    - 1.4 `FlashAftermath$Emp.scan < FlashAftermath$Emp.tick < Effects.run < Effects.tick`
    - 1.4 `FireStorm.fill < FireStorm.refresh < .. < NukeSounds$Schedule.tick < ClientNuclear.tick`
    - 1.4 `game: SpriteContents.sodium$isActive`
    - 1.4 `TremorSounds.rattle < TremorSounds.tick < ClientNuclear.tick`
    - 1.4 `NukeAfter.storm < NukeAfter.measure < .. < NukeSounds$Schedule.tick < ClientNuclear.tick [so.Reflection::verify_class_access]`
- round 1, **client tick 16.7 ms** at 0.62 s: processor 4.3, all threads stood still 0.0
- round 1, **client tick 13.0 ms** at 3.90 s: processor 8.6, all threads stood still 0.0
    - 1.1 `Fragments$Look.of < Fragments$Fragment.<init> < .. < NukeSounds$Schedule.tick < ClientNuclear.tick [BiomeManager.getBiome]`
    - 1.1 `HearingModel$Ear.blast < Deafness.hurt < .. < NukeSounds$Schedule.tick < ClientNuclear.tick [so.InstanceKlass::find_method_index]`
    - 1.1 `Exposure.<clinit> < Concussion.front < .. < NukeSounds$Schedule.tick < ClientNuclear.tick [so.InterpreterRuntime::resolve_get_put]`
    - 1.1 `game: LivingEntity.handleOnClimbable`
    - 1.1 `HobBlast.brode < HobBlast.positivePhaseSeconds < .. < NukeSounds$Schedule.tick < ClientNuclear.tick [.libmPow]`
    - 1.1 `game: BiomeManager.getBiome`
    - 1.1 `NearLitter$Gust.<init> < NearLitter.front < .. < NukeSounds$Schedule.tick < ClientNuclear.tick [6.pthread_mutex_trylock]`
    - 1.1 `NukeSounds$Schedule.front < NukeSounds$Schedule.arrive < NukeSounds$Schedule.tick < ClientNuclear.tick [so.ClassLoaderData::ChunkedHandleList::oops_do]`
- round 1, **client tick 12.8 ms** at 0.87 s: processor 6.8, all threads stood still 0.0
    - 1.9 `NukeAfter.storm < NukeAfter.measure < .. < NukeSounds$Schedule.tick < ClientNuclear.tick [Math.min]`
    - 1.0 `FireStorm.fill < FireStorm.refresh < .. < NukeSounds$Schedule.tick < ClientNuclear.tick`
    - 1.0 `NukeAfter.storm < NukeAfter.measure < .. < NukeSounds$Schedule.tick < ClientNuclear.tick`
    - 1.0 `FireStorm.refresh < NukeAfter.storm < .. < NukeSounds$Schedule.tick < ClientNuclear.tick`
    - 1.0 `game: Minecraft.tick > SparkTickStatistics.onTick`
    - 1.0 `game: PalettedContainer$Strategy.getIndex`
- round 1, **server tick 57.1 ms** at 3.64 s: processor 20.7, all threads stood still 36.4 (G1TryInitiateConcMark 36.4)
    - 7.6 `game: PalettedContainer.swapPalette`
    - 1.1 `game: .flush_icache_stub`
    - 1.1 `ChunkDelivery.sendReady < ChunkDelivery.onLevelTickPre [ClientboundLevelChunkPacketData.<init> > EnumMap$EnumMapIterator.hasNext]`
    - 1.1 `game: ChunkMap.getVisibleChunkIfPresent`
    - 1.1 `game: LevelTicks.sortContainersToTick`
    - 1.1 `game: GenerationChunkHolder.getChunkIfPresentUnchecked > AtomicReferenceArray.get`
    - 1.1 `game: PalettedContainer$Strategy.size`
    - 1.1 `game: ChunkSerializer.write > .itable stub`
- round 1, **server tick 35.4 ms** at 1.34 s: processor 9.6, all threads stood still 25.9 (G1TryInitiateConcMark 25.9)
    - 2.4 `game: so.Assembler::locate_operand`
    - 1.2 `game: LevelChunkTicks.poll > 6.__pthread_mutex_unlock`
    - 1.2 `game: SectionStorage.get > Long2ObjectOpenHashMap.get`
    - 1.2 `game: so.nmethod::oops_do`
    - 1.2 `game: ServerEntity.sendChanges`
    - 1.2 `WorkClock.record < WorkClock.end < .. < WorkScheduler$1.work < Lanes.beforeWorld`
    - 1.2 `game: Mth.cos`
- round 1, **server tick 33.0 ms** at 3.19 s: processor 32.5, all threads stood still 0.0
    - 2.0 `game: PalettedContainer.swapPalette`
    - 2.0 `Ways$Steps.getNeighbors < Ways.find < MobPanic$Flee.path < MobPanic$Flee.tick [WalkNodeEvaluator.getNeighbors]`
    - 1.0 `BlockLighting$Batch.advance < BlockLighting$Batch.step < .. < WorkScheduler$1.work < Lanes.beforeWorld [CompoundTag.contains > String.hashCode]`
    - 1.0 `game: SectionStorage.get > Long2ObjectOpenHashMap.get`
    - 1.0 `AreaLoader.drainReleases < AreaLoader.tick < StrikeWorld.onLevelTick [GenerationChunkHolder.failAndClearPendingFuture > .g1_post_barrier_slow]`
    - 1.0 `Ways$Steps.getNeighbors < Ways.find < MobPanic$Flee.path < MobPanic$Flee.tick [StateHolder.hasProperty > Reference2ObjectArrayMap.findKey]`
    - 1.0 `MobPanic$Flee.path < MobPanic$Flee.tick [Path.getNode]`
    - 1.0 `Ways$Steps.getNeighbors < Ways.find < MobPanic$Flee.path < MobPanic$Flee.tick [WalkNodeEvaluator.checkNeighbourBlocks]`
- round 1, **server tick 28.6 ms** at 0.69 s: processor 15.1, all threads stood still 0.0
    - 3.4 `game: PalettedContainer.swapPalette`
    - 1.7 `game: so.SR_handler`
    - 1.7 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
    - 1.7 `game: EntitySectionStorage.forEachAccessibleNonEmptySection > LongAVLTreeSet$Entry.right`
    - 1.7 `TickTiming.pop [./usr/lib/x86_64-linux-gnu/libc.so.6]`
    - 1.7 `game: Registry.holderByNameCodec > MethodHandle.invokeBasic`
    - 1.7 `game: ChunkMap.scheduleUnload > so.ClassLoaderData::ChunkedHandleList::oops_do`
    - 1.7 `game: ServerChunkCache.storeInCache`
- round 1, **server tick 27.5 ms** at 4.14 s: processor 14.6, all threads stood still 0.0
    - 1.2 `game: ChunkMap.processUnloads > Long2ObjectLinkedOpenHashMap$MapIterator.nextEntry`
    - 1.2 `game: tmp.WallClock::signalHandler`
    - 1.2 `game: Activity.hashCode`
    - 1.2 `BlockLighting$Batch.lightChunk < BlockLighting$Batch.ready < .. < WorkScheduler$1.work < Lanes.beforeWorld [GenerationChunkHolder.getChunkIfPresentUnchecked > AtomicReferenceArray.get]`
    - 1.2 `game: ChunkPos$1.tryAdvance > StreamSpliterators$WrappingSpliterator.initPartialTraversalState`
    - 1.2 `DiskStatus.of < NuclearWorld.onChunkSave [CompoundTag.getString > HashMap.get]`
    - 1.2 `game: ChunkMap.saveChunkIfNeeded > .[vdso]`
    - 1.2 `game: ServerLevel$EntityCallbacks.onDestroyed > so.vmClasses::is_loaded`
- round 2, **frame 120.4 ms** at 0.43 s: processor 48.4, all threads stood still 0.5 (ICBufferFull 0.5); before the drawing 22.8, ours: before the frame 9.0, game: after_sky 1.6, game: after_solid_blocks 17.0, game: after_entities 7.7, light: reading land 8.2, light: reading blocks 4.9, water 3.6, ball 3.7, composite 1.6, smoke 33.5; card 49.0
    - 11.1 `MatterGl.run < MatterEngine.transport < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 8.3 `MatterGl.run < MatterEngine.transport < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libc.so.6]`
    - 2.8 `MatterGl.run < MatterEngine.transport < .. < FxLayer.draw < FxLayer.render [6.__mprotect]`
    - 1.4 `OurSurroundings$1.<clinit> < OurSurroundings.settings < .. < FxLayer.draw < FxLayer.render [URI.decode]`
    - 1.4 `GlKeep.restore < MatterWarm.rehearse < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.4 `MatterGl.run < MatterEngine.transport < .. < FxLayer.draw < FxLayer.render [6.calloc]`
    - 1.4 `WaveFalls.cut < WaveFalls.prepare < WaveFalls.frame [so.InstanceKlass::find_method_index]`
    - 1.4 `NukeBall$Now.light < NukeRenderer.fireballs < .. < FxLayer.draw < FxLayer.render`
- round 2, **frame 106.3 ms** at -0.00 s: processor 90.4, all threads stood still 0.2 (ICBufferFull 0.2); before the drawing 39.5, ours: before the frame 6.0, game: after_solid_blocks 9.3, game: after_entities 2.0, layer, gathering 3.3, light: reading land 2.6, light: reading blocks 2.4, ball 2.2, composite 5.5, heat 2.8, smoke 27.8; card 51.5
    - 4.6 `Country.spread < Country.of < .. < FxLayer.draw < FxLayer.render`
    - 2.3 `DevBench.frame < DevHands.frame [so.CodeHeap::next_used]`
    - 2.3 `FlashBurn.sections < FlashBurn.apply < FlashBurn.receive`
    - 2.3 `NukePass$Targets.copied < NukePass.draw < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-gpucomp.so.615.71.09]`
    - 2.3 `OpenAir.plan < OpenAir.update < .. < FxLayer.draw < FxLayer.render`
    - 2.3 `MatterGrid.make_ < MatterGrid.beside < .. < FxLayer.draw < FxLayer.render`
    - 2.3 `FlashAftermath$Emp.scan < FlashAftermath$Emp.tick < Effects.run < Effects.tick`
    - 1.2 `game: LevelChunk.getBlockState`
- round 2, **frame 99.6 ms** at 0.24 s: processor 45.1, all threads stood still 0.0; before the drawing 20.4, game: after_solid_blocks 7.0, layer, gathering 11.2, light: reading land 2.4, light: reading blocks 2.5, water 3.5, composite 1.7, heat 1.4, smoke 46.2; card 76.2
    - 7.1 `MatterGl.run < MatterPicture.over < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.2 `game: GLRenderDevice$ImmediateDrawCommandList.multiDrawElementsBaseVertex > ./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09`
    - 1.2 `OpenAir.fill < OpenAir.load < .. < FxLayer.draw < FxLayer.render`
    - 1.2 `FlashUploads.ahead [GlBufferMapping.write > .jlong_disjoint_arraycopy]`
    - 1.2 `Country.spread < Country.of < .. < FxLayer.draw < FxLayer.render`
    - 1.2 `TremorSounds.rattle < TremorSounds.tick < ClientNuclear.tick`
    - 1.2 `game: so.DependencyContext::mark_dependent_nmethods`
    - 1.2 `MatterGl$Program.at < MatterPicture.draw < .. < FxLayer.draw < FxLayer.render [Unsafe.allocateInstance]`
- round 2, **frame 89.1 ms** at 0.34 s: processor 44.0, all threads stood still 0.0; before the drawing 29.1, game: after_solid_blocks 3.9, game: after_entities 1.2, light: reading land 3.9, light: reading blocks 2.6, composite 1.7, smoke 39.3, probes 3.6; card 55.4
    - 3.0 `Brick.air < MatterEngine.open < .. < FxLayer.draw < FxLayer.render`
    - 3.0 `MatterGl.run < MatterPicture.draw < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 3.0 `MatterGl.run < MatterPicture.over < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.5 `FlashAftermath$Smoke.tick < Effects.run < Effects.tick [LevelChunk.getBlockState]`
    - 1.5 `game: LegacyRandomSource.next`
    - 1.5 `Solids.flush < Solids.fill < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libc.so.6]`
    - 1.5 `MatterGl.read < MatterPicture.prepareLight < .. < FxLayer.draw < FxLayer.render [09._glActiveTexture]`
    - 1.5 `OpenAir.fill < OpenAir.load < .. < FxLayer.draw < FxLayer.render`
- round 2, **frame 86.1 ms** at 0.55 s: processor 40.6, all threads stood still 0.0; before the drawing 20.5, ours: before the frame 8.3, game: after_solid_blocks 2.2, layer, gathering 2.2, light: reading land 1.9, light: reading blocks 2.1, composite 1.6, heat 4.5, smoke 39.2; card 50.6
    - 10.2 `MatterGl.run < MatterPicture.draw < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 2.3 `MatterGl.run < MatterPicture.draw < .. < FxLayer.draw < FxLayer.render [./usr/lib/x86_64-linux-gnu/libc.so.6]`
    - 2.3 `BallGround.mips < BallGround.read < .. < FxLayer.draw < FxLayer.render`
    - 1.1 `OpenAir.fill < OpenAir.load < .. < FxLayer.draw < FxLayer.render`
    - 1.1 `FireStorm.fill < FireStorm.refresh < .. < NukeSounds$Schedule.tick < ClientNuclear.tick`
    - 1.1 `Solids.fingerprint < Solids.print < .. < FxLayer.draw < FxLayer.render [HashCommon.murmurHash3]`
    - 1.1 `MatterGrid.touches < MatterGrid.loose < .. < FxLayer.draw < FxLayer.render [Math.max]`
    - 1.1 `MatterEngine.lobes < MatterPicture.prepareLight < .. < FxLayer.draw < FxLayer.render`
- round 2, **client tick 41.8 ms** at 3.69 s: processor 4.5, all threads stood still 37.3 (G1TryInitiateConcMark 37.3)
    - 1.1 `PallGround.measure < PallGround.survey < ClientNuclear.survey < ClientNuclear.tick [Mth.floor]`
    - 1.1 `game: LevelReader.getChunk`
    - 1.1 `Fragments$Fragment.tick [BlockBehaviour.getCollisionShape]`
    - 1.1 `FireStorm.survey < FireStorms.tick < NukePall.tick < ClientNuclear.tick`
- round 2, **client tick 18.2 ms** at 0.34 s: processor 6.7, all threads stood still 0.0
    - 2.2 `game: LegacyRandomSource.next`
    - 2.2 `NukeAfter.storm < NukeAfter.measure < .. < NukeSounds$Schedule.tick < ClientNuclear.tick`
    - 2.2 `game: 0x000074a15987f198.at`
- round 2, **client tick 17.2 ms** at 0.01 s: processor 14.8, all threads stood still 0.0
    - 2.1 `FlashAftermath$Emp.scan < FlashAftermath$Emp.tick < Effects.run < Effects.tick`
    - 1.1 `NukeSounds.ask < NukeSounds.decode < NukeSounds.tick < ClientNuclear.tick [so.oopFactory::new_byteArray]`
    - 1.1 `PallField.over < NukePall.tick < ClientNuclear.tick [so.InstanceKlass::find_method_index]`
    - 1.1 `game: so.CodeHeap::find_blob`
    - 1.1 `Fires.seen < FireWatch.tick [./usr/lib/x86_64-linux-gnu/libc.so.6]`
    - 1.1 `game: LevelReader.getChunk > so.InstanceKlass::find_method_index`
    - 1.1 `NukeAfter.storm < NukeAfter.measure < .. < NukeSounds$Schedule.tick < ClientNuclear.tick`
    - 1.1 `FireStorm.refresh < NukeAfter.storm < .. < NukeSounds$Schedule.tick < ClientNuclear.tick [./usr/lib/x86_64-linux-gnu/libc.so.6]`
- round 2, **client tick 15.1 ms** at 3.84 s: processor 13.7, all threads stood still 0.0
    - 1.1 `game: so.Assembler::locate_operand`
    - 1.1 `PallField.surge < PallField.extent < .. < ClientNuclear.survey < ClientNuclear.tick`
    - 1.1 `NearLitter.front < NukeDust.tear < .. < NukeSounds$Schedule.tick < ClientNuclear.tick [so.SymbolTable::do_lookup]`
    - 1.1 `Exposure.<clinit> < Concussion.front < .. < NukeSounds$Schedule.tick < ClientNuclear.tick [so.InterpreterRuntime::resolve_get_put]`
    - 1.1 `game: LinearCongruentialGenerator.next`
    - 1.1 `Fragments$Look.of < Fragments$Fragment.<init> < .. < NukeSounds$Schedule.tick < ClientNuclear.tick [LinearCongruentialGenerator.next]`
    - 1.1 `game: so.nmethod::oops_do`
    - 1.1 `game: EntitySectionStorage.forEachAccessibleNonEmptySection > LongAVLTreeSet$Entry.next`
- round 2, **client tick 12.5 ms** at 1.00 s: processor 12.4, all threads stood still 0.0
    - 10.3 `NuclearHaze.gather < NuclearHaze.columns < .. < NukePall.tick < ClientNuclear.tick [Math.min]`
    - 1.0 `GroundTremble.pebbles < GroundTremble.shake < GroundTremble.tick < ClientNuclear.tick [BlockBehaviour$BlockStateBase.isFaceSturdy > so.CompileBroker::compile_method]`
    - 1.0 `game: PalettedContainer.get`
- round 2, **server tick 49.1 ms** at 3.69 s: processor 12.1, all threads stood still 37.3 (G1TryInitiateConcMark 37.3)
    - 2.2 `game: .I2C/C2I adapters`
    - 1.1 `BlockLighting$Batch.lightChunk < BlockLighting$Batch.ready < .. < WorkScheduler$1.work < Lanes.beforeWorld [ChunkMap.getVisibleChunkIfPresent]`
    - 1.1 `game: ServerChunkCache.tickChunks > Long2ObjectLinkedOpenHashMap$MapIterator.nextEntry`
    - 1.1 `game: ChunkPos$1.tryAdvance > 0x000074a1582df210.apply`
    - 1.1 `game: ChunkSerializer.write > RecordCodecBuilder$Instance.ap2`
    - 1.1 `game: ServerChunkCache.tickChunks`
    - 1.1 `game: .nmethod_entry_barrier`
    - 1.1 `RegionFiles.written < RegionFiles.onSave [ConcurrentHashMap.putVal]`
- round 2, **server tick 32.2 ms** at 3.24 s: processor 13.8, all threads stood still 0.0
    - 1.1 `game: Entity.move > AbstractPipeline.evaluate`
    - 1.1 `game: tmp.WallClock::signalHandler`
    - 1.1 `game: 0x000074a1599868a8.getBoolean`
    - 1.1 `Ways$Steps.getNeighbors < Ways.find < MobPanic$Flee.path < MobPanic$Flee.tick [Holder$Reference.is > ImmutableCollections$SetN.probe]`
    - 1.1 `game: Entity.isInLava > so.RelocIterator::initialize`
    - 1.1 `Ways$Steps.getNeighbors < Ways.find < MobPanic$Flee.path < MobPanic$Flee.tick [WalkNodeEvaluator.getCachedPathType]`
    - 1.1 `MobPanic$Flee.path < MobPanic$Flee.tick`
    - 1.1 `WorkClock.fits < WorkClock.canStart < .. < WorkScheduler$1.work < Lanes.beforeWorld`
- round 2, **server tick 31.3 ms** at 3.79 s: processor 25.3, all threads stood still 6.0 (G1PauseRemark 6.0)
    - 9.7 `game: PalettedContainer.swapPalette`
    - 2.9 `game: PalettedContainer.pack`
    - 1.9 `game: .flush_icache_stub`
    - 1.0 `game: Entity.baseTick`
    - 1.0 `game: ServerChunkCache.tickChunks > ArrayList.<init>`
    - 1.0 `game: ProcessorMailbox.tell`
    - 1.0 `game: CollisionGetter.findSupportingBlock`
    - 1.0 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
- round 2, **server tick 26.3 ms** at 0.34 s: processor 13.6, all threads stood still 0.0
    - 2.3 `game: PalettedContainer.swapPalette`
    - 1.1 `game: GoalSelector.tick`
    - 1.1 `game: Direction$Axis$3.choose`
    - 1.1 `game: LegacyRandomSource.next > AtomicLong.compareAndSet`
    - 1.1 `game: tmp.WallClock::signalHandler`
    - 1.1 `game: HashMapPalette.getEntries > Iterators$5.computeNext`
    - 1.1 `game: Connection.tick > DefaultChannelPipeline.flush`
    - 1.1 `game: PalettedContainer$Configuration.<init>`
- round 2, **server tick 24.8 ms** at 4.19 s: processor 24.7, all threads stood still 0.0
    - 6.9 `game: PalettedContainer.swapPalette`
    - 2.0 `game: PalettedContainer.pack`
    - 1.0 `game: PalettedContainer.codec > CompressorHolder.<init>`
    - 1.0 `game: ExtraCodecs$4.toString > Arrays.copyOf`
    - 1.0 `NuclearEvents.clock < NuclearEvents.showEnd < .. < RadiationTicker.tickMob < RadiationSicknessEffect.applyEffectTick`
    - 1.0 `game: ChunkSerializer.write > DataResult$Instance.ap2`
    - 1.0 `game: ProcessorMailbox.registerForExecution > 6.pthread_cond_signal`
    - 1.0 `game: PathNavigationRegion.<init>`

</details>

