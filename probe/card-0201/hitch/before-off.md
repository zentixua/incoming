## before-off

```
code fa4b1a5eb of 2027-01-02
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
| frames a second | 302.4 |
| frame, median, ms | 2.4 |
| 95 of 100 under, ms | 5.7 |
| 99 of 100 under, ms | 15.5 |
| longest frame, ms | 130.1 |
| the same without the machine's stops, ms | 129.9 |
| card, ms a frame | 3.0 |
| render thread in the frame, ms | 2.7 |
| card behind at the frame's end, ms | 6.9 |
| client tick, mean, ms | 2.3 |
| of it our tick listeners, ms | 1.16 |
| longest client tick, ms | 19.4 |
| the same without the stops, ms | 19.4 |
| server tick, mean, ms | 7.0 |
| server tick, 95 of 100 under, ms | 25.4 |
| longest server tick, ms | 69.7 |
| the same without the stops, ms | 53.8 |
| garbage of all threads, MB/s | 351.8 |
| of the render thread, MB/s | 62.3 |
| collections | 6.0 |
| in them, ms | 76.5 |
| heap, most, MB | 3076.1 |
| draw calls a frame | 45.4 |
| compute runs a frame | 23.0 |
| uploads a frame | 45.3 |
| uploaded, KB a frame | 391.3 |
| storage made on the card, KB a frame | 472.6 |
| programs linked in the scene | 0.0 |
| calls that may wait, a frame | 1.2 |
| textures alive, most, MB | 765.3 |
| buffers alive, most, MB | 321.9 |
| card's memory free, least, MB | 14768.5 |

### Render thread in the frame, processor ms a frame, without the driver

| system | first |
|---|---|
| smoke | 0.32 |
| nuke-server | 0.20 |
| fx-passes | 0.11 |
| scene | 0.10 |
| nuke-air | 0.09 |
| fx-effects | 0.07 |
| nuke-light | 0.06 |
| ruins | 0.04 |
| debris | 0.03 |
| the bench itself | 0.03 |
| scars | 0.02 |
| ui | 0.01 |
| game | 0.27 |
| game: entities | 0.01 |
| game: network | 0.01 |
| **all** | 1.42 |

### The same inside the driver

| system | first |
|---|---|
| smoke | 0.29 |
| fx-passes | 0.24 |
| scene | 0.11 |
| debris | 0.07 |
| the bench itself | 0.05 |
| fx-effects | 0.03 |
| nuke-light | 0.02 |
| game | 0.75 |
| **all** | 1.58 |

### Client tick, processor ms a tick

| system | first |
|---|---|
| nuke-air | 0.31 |
| fx-effects | 0.22 |
| sound | 0.09 |
| nuke-sound | 0.07 |
| nuke-server | 0.06 |
| smoke | 0.04 |
| the bench itself | 0.03 |
| ui | 0.02 |
| scars | 0.02 |
| far | 0.01 |
| nuke-light | 0.01 |
| game | 0.54 |
| game: entities | 0.16 |
| game: chunks, made and read | 0.03 |
| game: network | 0.02 |
| **all** | 1.65 |

### Server thread, processor ms a second

| system | first |
|---|---|
| ruins | 35.4 |
| strike | 15.9 |
| nuke-server | 13.7 |
| scars | 9.8 |
| other of ours | 6.4 |
| work | 5.7 |
| base | 2.7 |
| flight | 1.0 |
| fire | 0.8 |
| mixins | 0.7 |
| the bench itself | 0.6 |
| game: chunks, made and read | 76.5 |
| game: entities | 25.0 |
| game | 21.9 |
| game: light | 3.9 |
| game: network | 1.7 |
| **all** | 222.3 |

### Background threads, processor ms a second (1000: one core)

| system | first |
|---|---|
| ruins | 1757 |
| smoke | 165 |
| scars | 52 |
| nuke-server | 37 |
| debris | 16 |
| other of ours | 6 |
| fire | 2 |
| game: chunks, made and read | 175 |
| game: building sections | 104 |
| game | 99 |
| game: light | 23 |
| game: network | 6 |
| **all** | 2445 |

### Threads, processor ms a second

|  | first |
|---|---|
| the whole game, by the system's own count | 6982.5 |
| render | 940 |
| server | 222 |
| background | 2445 |
| collector | 175 |
| compiler | 2673 |
| the rest: a processor that draws, the profiler | 528 |

### Garbage of the render thread, MB/s

| system | first |
|---|---|
| smoke | 16.30 |
| the bench itself | 3.09 |
| fx-passes | 2.97 |
| nuke-server | 1.85 |
| debris | 1.74 |
| scene | 1.57 |
| nuke-air | 1.49 |
| scars | 1.37 |
| fx-effects | 1.18 |
| ruins | 0.58 |
| nuke-light | 0.40 |
| mixins | 0.38 |
| game | 24.76 |
| game: light | 1.90 |
| game: network | 1.57 |
| game: entities | 0.65 |
| game: building sections | 0.51 |
| **all** | 62.31 |

### Garbage of all threads, MB/s

| system | first |
|---|---|
| smoke | 63.8 |
| ruins | 42.9 |
| work | 6.4 |
| nuke-server | 5.1 |
| scars | 3.8 |
| debris | 3.8 |
| the bench itself | 3.1 |
| fx-passes | 2.9 |
| other of ours | 2.8 |
| strike | 2.1 |
| scene | 1.6 |
| nuke-air | 1.5 |
| ui | 1.3 |
| fx-effects | 1.2 |
| nuke-light | 0.4 |
| mixins | 0.4 |
| flight | 0.4 |
| game: chunks, made and read | 142.8 |
| game | 31.5 |
| game: light | 24.5 |
| game: entities | 5.1 |
| game: network | 2.9 |
| game: building sections | 1.6 |
| **all** | 351.8 |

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
| **all** | 1.75 |

<details><summary>first: the frame in pieces; the dearest methods; who makes the garbage</summary>

| piece | card, ms | processor, ms | draws | computes | uploads | bytes up | bytes of storage made | waits | garbage, KB |
|---|---|---|---|---|---|---|---|---|---|
| ours: before the frame | 0.00 | 0.05 | 0.0 | 0.0 | 0.2 | 1661.1 | 19773.6 | 0.0 | 3.0 |
| game: after_sky | 0.01 | 0.14 | 3.0 | 0.0 | 2.1 | 225.9 | 160.0 | 0.0 | 19.6 |
| game: after_solid_blocks | 0.07 | 0.11 | 8.1 | 0.0 | 0.1 | 6222.1 | 4593.3 | 0.0 | 10.7 |
| ours: at after_cutout_blocks | 0.11 | 0.10 | 1.8 | 6.1 | 2.6 | 13066.3 | 13013.5 | 0.0 | 4.8 |
| game: after_entities | 0.07 | 0.36 | 18.2 | 0.0 | 18.2 | 180698.0 | 180698.0 | 0.0 | 31.7 |
| game: after_translucent_blocks | 0.00 | 0.02 | 0.3 | 0.0 | 0.3 | 1224.0 | 1224.0 | 0.0 | 1.8 |
| game: after_particles | 0.01 | 0.12 | 0.9 | 0.0 | 0.9 | 129775.0 | 129775.0 | 0.0 | 29.0 |
| layer, gathering | 0.00 | 0.17 | 0.4 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 7.4 |
| nuclear, gathering | 0.00 | 0.02 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.4 |
| light: reading land | 0.00 | 0.03 | 0.0 | 0.0 | 0.3 | 251.7 | 125.8 | 0.0 | 0.0 |
| light: reading blocks | 0.01 | 0.02 | 0.0 | 0.0 | 0.1 | 1062.2 | 531.1 | 0.0 | 0.1 |
| models | 0.00 | 0.10 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 5.4 |
| models, depth | 0.05 | 0.06 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 0.8 |
| water | 0.06 | 0.07 | 1.0 | 0.0 | 6.1 | 3175.9 | 48.0 | 0.0 | 0.8 |
| ball | 0.06 | 0.04 | 1.0 | 0.0 | 1.0 | 5100.2 | 2574.1 | 0.0 | 0.8 |
| composite | 0.17 | 0.10 | 1.0 | 0.0 | 1.1 | 1369.8 | 512.9 | 0.1 | 3.0 |
| heat | 0.11 | 0.05 | 1.0 | 0.0 | 1.0 | 2574.1 | 1311.0 | 0.0 | 0.7 |
| smoke | 1.85 | 0.73 | 1.0 | 16.8 | 0.6 | 8411.1 | 107863.6 | 1.1 | 56.9 |
| probes | 0.24 | 0.06 | 1.6 | 0.0 | 2.6 | 4923.7 | 103.2 | 0.0 | 1.2 |
| quads | 0.05 | 0.10 | 2.4 | 0.0 | 4.0 | 39912.2 | 20566.6 | 0.0 | 1.8 |
| game: hand and end of the world | 0.01 | 0.02 | 1.0 | 0.0 | 1.0 | 48.0 | 48.0 | 0.0 | 2.2 |
| game: gui | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.6 |
| ours: gui concussion | 0.01 | 0.03 | 0.4 | 0.0 | 0.4 | 20.1 | 20.1 | 0.0 | 0.2 |
| rest | 0.00 | 0.01 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 | 1.5 |
| light: rays | 0.06 | 0.03 | 0.8 | 0.0 | 0.8 | 40.0 | 40.0 | 0.0 | 0.7 |
| light: filter | 0.02 | 0.01 | 0.4 | 0.0 | 0.4 | 20.0 | 20.0 | 0.0 | 0.3 |

| method (innermost of ours) | ms a second |
|---|---|
| background - `Collapse.support` (ruins) | 250.4 |
| background - `Collapse.land` (ruins) | 176.3 |
| background - `Collapse.idx` (ruins) | 169.2 |
| background - `Collapse.distances` (ruins) | 122.7 |
| background - `Blast$Solver.<init>` (ruins) | 118.9 |
| background - `ChunkShot$Sec.layers` (ruins) | 106.3 |
| background - `Blast$Solver.decide` (ruins) | 105.1 |
| background - `Collapse.<init>` (ruins) | 81.8 |
| background - `Collapse.props` (ruins) | 80.0 |
| background - `Blast$Solver.run` (ruins) | 79.5 |
| background - `Blast$Solver.skyAir` (ruins) | 55.7 |
| background - `RuinWindow.props` (ruins) | 38.7 |
| background - `Collapse.reach` (ruins) | 36.9 |
| background - `BrickCells.join` (smoke) | 34.7 |
| background - `ChunkShot.props` (ruins) | 30.8 |
| background - `ChunkShot.land` (ruins) | 28.6 |
| render frame `GlKeep.<init>` (smoke) | 28.4 |
| background - `Blast$Solver.topOr` (ruins) | 26.1 |

| garbage | MB/s |
|---|---|
| background `BrickCells$Grid.<init>` (smoke): [F | 23.36 |
| background `Waves$Wave.<init>` (smoke): [F | 6.48 |
| background `RuinWindow.spread` (ruins): [S | 6.22 |
| background `BrickCells.join` (smoke): [Z | 5.08 |
| server `BlockLighting$Batch.advance` (work): [I | 4.72 |
| server `RuinContext.shadow` (ruins): [I | 3.78 |
| background `GameBlocks$Columns.<init>` (smoke): [I | 3.44 |
| background `RuinWindow.<init>` (ruins): [I | 3.08 |
| render `FrameChain.read` (the bench itself): [J | 2.55 |
| background `GasBricks$Cells.brick` (smoke): [[Lua.zentix.matter.blocks.GasUnit; | 2.34 |
| render `MushroomModel.shape` (nuke-server): ua.zentix.incoming.nuclear.model.MushroomModel$Shape | 1.83 |
| render `Country.of` (smoke): [D | 1.83 |

</details>

<details><summary>first: the longest frames and ticks, and what stood in each</summary>

- round 1, **frame 140.1 ms** at 0.00 s: processor 122.2, all threads stood still 0.2 (ICBufferFull 0.2); before the drawing 32.0, ours: before the frame 4.4, game: after_solid_blocks 4.7, game: after_entities 1.0, nuclear, gathering 1.6, light: reading land 2.5, light: reading blocks 2.3, ball 2.9, composite 5.8, heat 1.2, smoke 78.3; card 98.9
    - 26.7 `MatterGl.buffer < Grains.make < Grains.comes [6.ioctl]`
    - 7.6 `MatterGl.buffer < Grains.make < Grains.comes [6.__mmap]`
    - 3.8 `game: 6.fstatat`
    - 3.8 `DevBench.frame < DevHands.frame < 0x00007308d4fb7160.accept [so.CodeHeap::next_used]`
    - 3.8 `OpenAir.plan < OpenAir.update < NukePass.draw`
    - 3.8 `FlashBurn.put < FlashBurn.apply < FlashBurn.receive`
    - 1.9 `game: .resolve_virtual_call`
    - 1.9 `SectionMarks$Coloured.redrawn < FlashBurn.coloured < FlashBurn.draw`
- round 1, **frame 110.1 ms** at 0.73 s: processor 35.4, all threads stood still 0.0; before the drawing 4.9, ours: before the frame 21.1, layer, gathering 27.9, light: reading land 4.1, light: reading blocks 7.8, composite 4.4, heat 1.7, smoke 34.3; card 43.2
    - 9.2 `MatterGl.run < MatterPicture.draw < MatterWarm.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 3.1 `FireStorm.fill < FireStorm.refresh < NukeHeat.storm`
    - 3.1 `HeatPass.stormMap < HeatPass.draw < FxLayer.draw`
    - 1.5 `MatterWarm.lay < MatterWarm.draw < MatterWarm.step [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.5 `Hides.<init> < Sweep.<init> < WaveFalls$Event.card [so.methodHandle::methodHandle]`
    - 1.5 `MatterEngine.clamp < MatterEngine.away < MatterEngine.act`
    - 1.5 `NuclearHaze.gather < FireStorm.fires < FireStorms.lamps`
    - 1.5 `GroundTremble.pebbles < GroundTremble.shake < GroundTremble.tick`
- round 1, **frame 103.7 ms** at 0.63 s: processor 39.1, all threads stood still 2.8 (ICBufferFull 2.8); before the drawing 27.6, ours: before the frame 1.9, game: after_sky 6.7, game: after_entities 5.4, light: reading land 2.0, light: reading blocks 4.7, composite 1.5, heat 6.2, smoke 45.4; card 54.7
    - 11.4 `MatterGl.run < MatterEngine.transport < MatterEngine.matter [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 6.5 `MatterGl.run < MatterEngine.transport < MatterEngine.matter [./usr/lib/x86_64-linux-gnu/libc.so.6]`
    - 1.6 `BallGround.top < BallGround.read < BallGround.update`
    - 1.6 `game: LegacyRandomSource.next`
    - 1.6 `BallGround.top < BallGround.read < BallGround.update [FluidState.getType]`
    - 1.6 `0x00007308d591aa10.accept < Works.go < MatterEngine.work`
    - 1.6 `WaveFalls.land < WaveFalls.prepare < 0x00007308d593e8a0.apply [so.StackMapTable::StackMapTable]`
    - 1.6 `OpenAir.fill < OpenAir.load < OpenAir.update`
- round 1, **frame 93.7 ms** at 0.47 s: processor 30.2, all threads stood still 3.6 (ICBufferFull 3.6); before the drawing 8.2, game: after_solid_blocks 30.8, layer, gathering 9.3, light: reading land 2.0, light: reading blocks 5.1, composite 6.6, heat 1.6, smoke 26.7; card 36.7
    - 3.6 `MatterGl.run < MatterPicture.draw < MatterWarm.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.2 `BallGround.raise < BallGround.update < BallShadow.prepare`
    - 1.2 `PallField$Over.<init> < PallField.over < NukePall.tick`
    - 1.2 `OpenAir.plan < OpenAir.update < NukePass.draw`
    - 1.2 `game: so.load_end`
    - 1.2 `Readback.arrived < BallMeter.ask < NukePass.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.2 `NuclearHaze.gather < FireStorm.fires < FireStorms.lamps`
    - 1.2 `MatterWarm.step < MatterWarm.rehearse < MatterWarm.waits`
- round 1, **frame 81.9 ms** at 0.14 s: processor 76.8, all threads stood still 0.0; before the drawing 21.2, ours: before the frame 4.1, game: after_solid_blocks 16.1, layer, gathering 1.7, light: reading land 2.3, light: reading blocks 2.4, composite 2.5, heat 1.8, smoke 25.8; card 44.1
    - 7.4 `Country.spread < Country.of < Waves.lay`
    - 3.0 `TremorSounds.rattle < TremorSounds.tick < ClientNuclear.tick`
    - 3.0 `FlashMarksClient.rebuilt < FlashMarksClient$Received.drawn < FlashMarksClient$Received.run`
    - 3.0 `Solids.blocks < Solids.read < Solids.fill`
    - 3.0 `FlashUploads.ahead < 0x00007308d5919398.accept [GLRenderDevice$ImmediateCommandList.copyBufferSubData > 6.ioctl]`
    - 1.5 `Waves.read < Waves.room < MatterEngine.front`
    - 1.5 `FlashMarksClient.tick < IncomingClient.tick < 0x00007308d4fa1898.accept [Long2IntOpenHashMap.getOrDefault]`
    - 1.5 `game: TextureManager.getTexture > HashMap$TreeNode.find`
- round 1, **client tick 18.3 ms** at 0.64 s: processor 3.4, all threads stood still 0.0
    - 3.4 `NukeAfter.storm < NukeAfter.measure < NukeAfter.tick`
- round 1, **client tick 13.2 ms** at 3.87 s: processor 10.5, all threads stood still 0.0
    - 1.2 `Exposure.shape < Exposure.of < Concussion.front`
    - 1.2 `FlashSounds.ringing < Deafness.ring < Deafness.tick`
    - 1.2 `OpenBox.clear < Fragments$Fragment.move < Fragments$Fragment.tick [SimpleBitStorage.get > Validate.inclusiveBetween]`
    - 1.2 `FxParticle.after < FxParticle.tick < FxPool.tick`
    - 1.2 `NearLitter.scatter < NearLitter.front < NukeDust.tear [LevelLightEngine.getLayerListener]`
    - 1.2 `NukeDust.tear < NukeSounds$Schedule.hit < NukeSounds$Schedule.tick [.I2C/C2I adapters]`
    - 1.2 `Exposure.<clinit> < Concussion.front < NukeSounds$Schedule.hit [so.LinkResolver::resolve_field_access]`
    - 1.2 `NukeSounds$Schedule.front < NukeSounds$Schedule.arrive < NukeSounds$Schedule.tick [so.PackageEntryTable::locked_lookup_only]`
- round 1, **client tick 12.3 ms** at 3.23 s: processor 3.8, all threads stood still 0.0
    - 1.9 `NukeSounds$Schedule.clatter < NukeSounds$Schedule.clatterTick < NukeSounds$Schedule.tick`
    - 1.9 `BlastGust.at < NukeDust.debris < ClientNuclear$Active.deliverPieces`
- round 1, **client tick 11.8 ms** at 0.01 s: processor 10.6, all threads stood still 0.0
    - 1.2 `game: .resolve_virtual_call`
    - 1.2 `game: BossHealthOverlay.shouldDarkenScreen`
    - 1.2 `TerrainTiles.collect`
    - 1.2 `game: ClientLevel.animateTick`
    - 1.2 `HobBlast.tau < HobBlast.arrivalSeconds < DustModel.trace [so.RelocIterator::initialize]`
    - 1.2 `game: SoundEngine.tickNonPaused > so.JavaCallArguments::parameters`
    - 1.2 `BurnInjury.interpolate < BurnInjury.thinFabric < PulseIgnition.pulseScale [.libmLog]`
    - 1.2 `FrightPose.tick < IncomingClient.tick < 0x00007308d4fa1898.accept [so.InstanceKlass::find_method_index]`
- round 1, **client tick 9.1 ms** at 3.28 s: processor 4.0, all threads stood still 0.0
    - 1.3 `BlastWall.wall < NukeDust.front < ClientNuclear.tick`
    - 1.3 `FlashSounds$Shot.tick [ModConfigSpec$ConfigValue.get]`
    - 1.3 `ClientNuclear$Active.deliverPieces < ClientNuclear$Active.tick < ClientNuclear.tick [.I2C/C2I adapters]`
- round 1, **server tick 80.1 ms** at 3.87 s: processor 41.5, all threads stood still 38.7 (G1TryInitiateConcMark 38.7)
    - 7.3 `game: PalettedContainer.swapPalette`
    - 4.1 `game: PalettedContainer.pack`
    - 2.1 `game: ChunkSerializer.write`
    - 2.1 `game: ProcessorMailbox.registerForExecution > 6.pthread_cond_signal`
    - 2.1 `game: ThreadingDetector.checkAndLock`
    - 1.0 `game: ChunkSerializer.write > DynamicOps.mergeToPrimitive`
    - 1.0 `game: ChunkSerializer.write > 0x00007308d42dc618.apply`
    - 1.0 `game: GenerationStep$Carving.values > so._Copy_conjoint_jlongs_atomic`
- round 1, **server tick 54.3 ms** at 3.71 s: processor 52.1, all threads stood still 0.0
    - 8.0 `game: PalettedContainer.swapPalette`
    - 7.0 `game: PalettedContainer.pack`
    - 3.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 2.0 `game: NbtOps$ListCollector.acceptAll > .itable stub`
    - 2.0 `game: CompoundTag.put > HashMap.resize`
    - 2.0 `game: ChunkSerializer.write > .itable stub`
    - 1.0 `game: GenerationChunkHolder.failAndClearPendingFuturesBetween`
    - 1.0 `game: GameEventDispatcher.post`
- round 1, **server tick 53.4 ms** at 4.46 s: processor 53.3, all threads stood still 0.0
    - 15.8 `game: PalettedContainer.swapPalette`
    - 3.9 `game: PalettedContainer.pack`
    - 2.0 `game: SimpleBitStorage.<init>`
    - 2.0 `TerrainSurvey.onChunkUnload < 0x00007308d4f85308.accept`
    - 2.0 `TerrainSurvey$Heights.<init> < TerrainSurvey.onChunkUnload < 0x00007308d4f85308.accept`
    - 2.0 `game: ThreadingDetector.checkAndLock`
    - 1.0 `game: ExtraCodecs$4.toString > Object.toString`
    - 1.0 `game: ChunkAccess.getMinBuildHeight > so.InstanceKlass::find_method_index`
- round 1, **server tick 48.9 ms** at 1.61 s: processor 22.7, all threads stood still 25.9 (G1TryInitiateConcMark 25.9)
    - 3.2 `BlockLighting$Batch.advance < BlockLighting$Batch.step < UnitQueue.run [PalettedContainer.swapPalette]`
    - 2.2 `game: so.CodeHeap::find_blob`
    - 2.2 `BlockLighting$Batch.advance < BlockLighting$Batch.step < UnitQueue.run [PalettedContainer.pack]`
    - 2.2 `BlockLighting$Batch.lightChunk < BlockLighting$Batch.ready < UnitQueue.availability [ChunkMap.getVisibleChunkIfPresent > Long2ObjectLinkedOpenHashMap.get]`
    - 1.1 `game: SimpleBitStorage.<init>`
    - 1.1 `FrightGoal.halt < FrightGoal.cover < FrightGoal.tick [Brain.checkMemory]`
    - 1.1 `BlockLighting$Batch.advance < BlockLighting$Batch.step < UnitQueue.run [ResourceLocation.toString > DirectMethodHandle$Holder.invokeStatic]`
    - 1.1 `BlockLighting$Batch.advance < BlockLighting$Batch.step < UnitQueue.run [NbtOps.createLongList > Nodes$LongFixedNodeBuilder.accept]`
- round 1, **server tick 47.9 ms** at 3.82 s: processor 47.7, all threads stood still 0.0
    - 16.3 `game: PalettedContainer.swapPalette`
    - 5.8 `game: PalettedContainer.pack`
    - 2.3 `game: ChunkSerializer.write`
    - 1.2 `game: EntityCollisionContext.<init> > DirectMethodHandle.allocateInstance`
    - 1.2 `game: NbtOps$ListCollector.acceptAll > .itable stub`
    - 1.2 `game: ChunkHolder.getTickingChunk > CompletableFuture.getNow`
    - 1.2 `game: ChunkSerializer.write > ListCodec.encode`
    - 1.2 `FarLods.tick < FarLods.onLevelTick < 0x00007308d4f8b288.accept [ArrayDeque.clear]`
- round 2, **frame 120.1 ms** at -0.00 s: processor 88.4, all threads stood still 0.2 (ICBufferFull 0.2); before the drawing 58.5, ours: before the frame 3.6, game: after_sky 1.0, game: after_solid_blocks 5.2, game: after_entities 1.1, layer, gathering 3.1, light: reading land 2.4, light: reading blocks 2.2, ball 1.3, composite 6.2, heat 3.0, smoke 29.9; card 41.2
    - 3.6 `Country.spread < Country.of < Waves.lay`
    - 2.4 `OpenAir.plan < OpenAir.update < NukePass.draw`
    - 2.4 `NukeAfter.storm < NukeAfter.measure < NukeAfter.tick`
    - 2.4 `Waves.read < Waves.room < MatterEngine.front`
    - 2.4 `game: so.nmethod::oops_do`
    - 2.4 `FlashMarksClient.rebuilt < FlashMarksClient$Received.drawn < FlashMarksClient$Received.run`
    - 2.4 `MatterGrid.beside < MatterGrid.make_ < MatterGrid.make`
    - 1.2 `NukePass.fire < NukePass.draw < FxLayer.draw [.jlong_disjoint_arraycopy]`
- round 2, **frame 114.3 ms** at 0.26 s: processor 53.8, all threads stood still 0.0; before the drawing 45.8, ours: before the frame 1.6, game: after_solid_blocks 13.5, layer, gathering 2.2, light: reading land 3.5, light: reading blocks 2.1, composite 3.1, heat 2.8, smoke 34.6; card 55.5
    - 3.0 `NukeAfter.storm < NukeAfter.measure < NukeAfter.tick`
    - 3.0 `MatterGl.run < MatterPicture.over < MatterPicture.inside [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 3.0 `MatterGl.run < MatterPicture.over < MatterPicture.inside [./usr/lib/x86_64-linux-gnu/libc.so.6]`
    - 3.0 `NukePass$Targets.copied < NukePass.draw < FxLayer.draw [./usr/lib/x86_64-linux-gnu/libnvidia-gpucomp.so.615.71.09]`
    - 1.5 `MatterEngine.act < MatterEngine.listen < MatterEngine.begin [so.SymbolTable::lookup_shared]`
    - 1.5 `Detonation.hashCode < Detonation.laws < Detonation.front [ObjectMethods.hashCombiner]`
    - 1.5 `NuclearHaze.gather < FireStorm.fires < FireStorms.lamps`
    - 1.5 `SectionMarks.sameBits < SectionMarks.differ < BurntChunk.put [PalettedContainer$Data.palette]`
- round 2, **frame 105.1 ms** at 0.37 s: processor 57.9, all threads stood still 0.0; before the drawing 18.0, game: after_solid_blocks 10.5, ours: at after_cutout_blocks 1.7, nuclear, gathering 2.7, light: reading land 2.3, light: reading blocks 4.6, composite 1.9, smoke 59.9; card 81.6
    - 7.2 `MatterGl.run < MatterEngine.transport < MatterEngine.matter [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 5.8 `MatterGl.run < MatterPicture.draw < MatterWarm.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 2.9 `MatterGl.run < MatterPicture.over < MatterPicture.inside [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 2.9 `MatterGl.run < MatterEngine.transport < MatterEngine.matter [./usr/lib/x86_64-linux-gnu/libc.so.6]`
    - 1.4 `MatterGl.run < MatterEngine.pressure < 0x00007869d590eb00.run [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.4 `BallGround.raise < BallGround.update < BallShadow.prepare`
    - 1.4 `MatterEngine.walls < MatterEngine.open < MatterEngine.opening`
    - 1.4 `Brick.air < MatterEngine.open < MatterEngine.opening`
- round 2, **frame 102.3 ms** at 0.58 s: processor 43.2, all threads stood still 0.0; before the drawing 16.2, ours: before the frame 4.3, game: after_sky 5.0, game: after_solid_blocks 21.4, game: after_entities 1.6, light: reading land 2.8, light: reading blocks 2.3, ball 3.4, composite 1.6, smoke 41.5; card 54.9
    - 2.9 `Brick.air < MatterEngine.open < MatterEngine.opening`
    - 2.9 `NukeAfter.storm < NukeAfter.measure < NukeAfter.tick`
    - 2.9 `MatterGl.run < MatterPicture.draw < MatterWarm.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.4 `MatterGl.run < MatterEngine.aprons < MatterEngine.matter [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.4 `MatterEngine.walls < MatterEngine.open < MatterEngine.opening`
    - 1.4 `BallGround.read < BallGround.update < BallShadow.prepare`
    - 1.4 `0x00007869d5906dd0.<init> < MatterEngine.work < MatterEngine.begin [Object.<init>]`
    - 1.4 `MatterGl$Program.at < MatterGl$Program.f4 < MatterPicture.draw`
- round 2, **frame 98.1 ms** at 0.48 s: processor 44.5, all threads stood still 5.2 (ICBufferFull 5.2); before the drawing 17.1, game: after_solid_blocks 7.8, layer, gathering 6.6, light: reading land 10.1, light: reading blocks 6.8, composite 7.0, heat 1.6, smoke 36.3; card 72.8
    - 12.1 `MatterGl.run < MatterPicture.draw < MatterWarm.draw [./usr/lib/x86_64-linux-gnu/libnvidia-eglcore.so.615.71.09]`
    - 1.3 `TremorSounds.rattle < TremorSounds.tick < ClientNuclear.tick [so.SymbolTable::do_lookup]`
    - 1.3 `RuinsAhead.sweep < RuinsAhead.frame [so.GlobalCounter::write_synchronize]`
    - 1.3 `GlKeep.<init> < MatterDraw.draw < Matter.draw [09._glGetIntegerv]`
    - 1.3 `BallGround.read < BallGround.update < BallShadow.prepare`
    - 1.3 `Solids.flush < Solids.fill < Solids.update [6.ioctl]`
    - 1.3 `GroundTremor.<init> < GroundTremor.of < GroundTremble.tremor`
    - 1.3 `NuclearHaze.gather < FireStorm.fires < FireStorms.lamps`
- round 2, **client tick 20.4 ms** at 3.39 s: processor 4.9, all threads stood still 0.0
    - 2.5 `BlastGust$TickClock.getAsDouble < BlastGust.at < Fragments$Fragment.tick [so.InstanceKlass::find_method_index]`
    - 2.5 `Detonation.burst < FireStorm.fuelAt < NukeAfter.measure`
- round 2, **client tick 19.0 ms** at 3.47 s: processor 4.2, all threads stood still 5.8 (ICBufferFull 5.8)
    - 4.2 `game: EntitySection.isEmpty`
- round 2, **client tick 18.1 ms** at 0.02 s: processor 11.1, all threads stood still 0.0
    - 2.8 `TerrainEcho.ray < BlastEchoes.trace < BlastEchoes.approach`
    - 2.8 `game: Entity.getSharedFlag`
    - 2.8 `TremorSounds.rattle < TremorSounds.tick < ClientNuclear.tick [PalettedContainer.get]`
    - 2.8 `FlashAftermath$Emp.scan < FlashAftermath$Emp.tick < Effects.run`
- round 2, **client tick 18.1 ms** at 0.29 s: processor 6.2, all threads stood still 0.0
    - 3.1 `NukeAfter.storm < NukeAfter.measure < NukeAfter.tick`
    - 1.6 `Propagation.level < FireRoar.finish < NukeAfter.roar`
    - 1.6 `FireStorm.fill < FireStorm.refresh < NukeAfter.storm`
- round 2, **client tick 16.9 ms** at 0.27 s: processor 3.8, all threads stood still 0.0
    - 1.9 `Detonation.hashCode < Detonation.laws < Detonation.front [ObjectMethods.hashCombiner]`
    - 1.9 `game: BiomeManager.getBiome`
- round 2, **server tick 59.3 ms** at 3.91 s: processor 53.1, all threads stood still 6.1 (G1PauseRemark 6.1)
    - 13.3 `game: PalettedContainer.swapPalette`
    - 4.4 `game: PalettedContainer.pack`
    - 2.2 `game: HashMapPalette.getEntries > AbstractIterator.next`
    - 2.2 `game: SectionStorage.remove > Long2ObjectOpenHashMap.remove`
    - 2.2 `game: ThreadingDetector.checkAndLock`
    - 1.1 `game: ChunkPos.toLong > so.CompiledStaticCall::compute_entry`
    - 1.1 `game: ExtraCodecs$4.toString > so.JVM_IHashCode`
    - 1.1 `game: Entity.move > AbstractPipeline.wrapAndCopyInto`
- round 2, **server tick 49.0 ms** at 4.06 s: processor 48.9, all threads stood still 0.0
    - 10.0 `game: PalettedContainer.swapPalette`
    - 6.0 `game: PalettedContainer.pack`
    - 3.0 `game: ZeroBitStorage.unpack > Arrays.fill`
    - 2.0 `game: SectionStorage.remove > Long2ObjectOpenHashMap.remove`
    - 1.0 `game: ChunkSerializer.write > DataResult$Success.<init>`
    - 1.0 `game: ListTag.size`
    - 1.0 `Field.unloaded < Field.register < 0x00007869d4eba000.accept`
    - 1.0 `game: .flush_icache_stub`
- round 2, **server tick 48.8 ms** at 4.21 s: processor 48.6, all threads stood still 0.0
    - 12.1 `game: PalettedContainer.swapPalette`
    - 5.1 `game: SimpleBitStorage.unpack`
    - 4.0 `game: PalettedContainer.pack`
    - 1.0 `game: ChunkSerializer.write > RecordCodecBuilder$Instance$4.encode`
    - 1.0 `game: ChunkSerializer.write > Codec$16.write`
    - 1.0 `game: Heightmap.getRawData`
    - 1.0 `game: ChunkSerializer.write > RecordCodecBuilder$2.encode`
    - 1.0 `game: NbtOps$NbtRecordBuilder.build`
- round 2, **server tick 48.7 ms** at 4.01 s: processor 48.6, all threads stood still 0.0
    - 14.9 `game: PalettedContainer.swapPalette`
    - 4.0 `game: PalettedContainer.pack`
    - 3.0 `game: DataLayerStorageMap.getLayer > Long2ObjectOpenHashMap.get`
    - 2.0 `game: DataLayerStorageMap.getLayer`
    - 2.0 `game: ChunkSerializer.write`
    - 1.0 `TerrainSurvey$Known.remove < TerrainSurvey.forget < TerrainSurvey.invalidate [so.VMError::is_error_reported]`
    - 1.0 `game: ChunkMap.scheduleUnload > so.ConstantPoolCacheEntry::set_method_handle_common`
    - 1.0 `game: ZeroBitStorage.unpack > Arrays.fill`
- round 2, **server tick 47.1 ms** at 3.46 s: processor 13.3, all threads stood still 5.8 (ICBufferFull 5.8)
    - 2.7 `game: PalettedContainer.swapPalette`
    - 1.3 `game: SynchedEntityData$DataItem.getValue`
    - 1.3 `game: AbstractDoubleList.iterator`
    - 1.3 `game: ServerFunctionManager.executeTagFunctions`
    - 1.3 `ChunkDelivery.sendReady < ChunkDelivery.onLevelTickPre < 0x00007869d4f95498.accept [FriendlyByteBuf.writeLong > AbstractByteBuf.writeLong]`
    - 1.3 `game: so.load_end`
    - 1.3 `game: PalettedContainer.pack`
    - 1.3 `game: ChunkAccess.getPos`

</details>

