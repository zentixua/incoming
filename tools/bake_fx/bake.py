"""Bake fireball and flame images for the effects layer and the nuclear fireball surface: Blender (Mantaflow, Cycles), free.

  blender --background --factory-startup --python tools/bake_fx/bake.py -- <folder> [fireball|all|nukeball] [--res N] [--draft] [--cpu]
  blender … bake.py -- <folder> fireball-vdb --vdb <.vdb frame folder> [--frames 1,2,…] [--tile N] [--samples N] [--draft] [--cpu]
  blender … bake.py -- <folder> flame-vdb --vdb <.vdb frame folder> [--first N] [--tile N] [--samples N] [--cpu]

Next: tools/bake_fx/pack.py packs frames onto the layer atlas (fx/particle/*.png and fx/particle/flipbooks.json).

Numbers use the mod cloud model units (CloudModel), not visual guesses: one atlas serves any charge; the model
supplies size and time, and a frame is a fraction of lifetime.
- fireball — fuel fireball per CCPS (1994): D = 5.8·M^⅓ m, burns for 0.45·M^⅓ s. Simulates a ball of M = {FUEL_KG} kg
  in real meters and seconds (gravity 9.81): in CCPS, t ≈ √(D/g) is the ball rise time (Froude number ~1), so frames
  at fractions of burn time work for any M. Combustion is Mantaflow gas with fire; one EXR render per frame: soot absorbs
  (σ = κ·(smoke + {FLAME_SOOT}·flame): soot emits, and the reaction zone has more soot than the smoke field carries — ⚠ estimate),
  and emits by Kirchhoff's law at the same σ × blackbody brightness at its temperature (Wien at 555 nm for brightness,
  Blackbody node for color). Temperature is the Mantaflow field (ΔT in its units) mapped linearly to kelvins: from air
  at {T_AIR} K to {T_PEAK} K at the hottest point (hydrocarbon diffusion-flame core, ⚠ estimate; pack.py checks surface
  emission during burning is of the order of CCPS 275 kW/m²). Frames run from flash to cooling below the Draper point.
- fireball-vdb — the same ball from a ready-made combustion simulation (fireball_vdb): JangaFX "Gasoline Explosion"
  OpenVDB frames (EmberGen, CC0: https://jangafx.com/software/embergen/download/free-vdb-animations/ — download and unpack;
  not stored in the repository). Our Mantaflow produces a smooth ball without billows (incompressible gas, ~70 pixels
  across the ball); EmberGen has billows, tongues and soot of real combustion. Light follows the same emission law;
  time is in burn-time fractions.
- flame-vdb — flame tongues for fire particles (flame_vdb): JangaFX "Small Campfire" OpenVDB frames (EmberGen, CC0, same
  page), {FLAME_FRAMES} consecutive frames of its steady looping fire, the same emission law as the fireball.
Orthographic side camera (along +Y): right is +X, up is +Z, toward camera is −Y. Cycles renders on the GPU (OptiX):
run only when Artem's game is closed (tools/laptop_job.sh).
- nukeball — nuclear fireball surface (below, at nukeball()): Mantaflow only, no render, on the CPU
  (~1 h on the laptop); ball gas-fraction fields by frame, pattern computed by pack.py.
"""
import json
import math
import os
import sys

import bpy
import numpy as np

argv = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else []
OUT = os.path.abspath(argv[0] if argv else "bake-out")
# Mantaflow puts his noise tile (waveletNoiseTile.bin, 24 MB) in the current folder - let it be in the baking folder, not in the tree
os.makedirs(OUT, exist_ok=True)
os.chdir(OUT)
WHAT = argv[1] if len(argv) > 1 and not argv[1].startswith("--") else "all"
DRAFT = "--draft" in argv
# --cpu: Cycles on the processor (video card is busy with another session; slower)
CPU = "--cpu" in argv
RES = int(argv[argv.index("--res") + 1]) if "--res" in argv else (48 if DRAFT else 96)
TILE = int(argv[argv.index("--tile") + 1]) if "--tile" in argv else (128 if DRAFT else 384)
SAMPLES = int(argv[argv.index("--samples") + 1]) if "--samples" in argv else (16 if DRAFT else 64)
FPS = 24

# fuel ball: mass, diameter and burning time according to CCPS
FUEL_KG = 20.0
D_BALL = 5.8 * FUEL_KG ** (1 / 3)
T_BURN = 0.45 * FUEL_KG ** (1 / 3)
T_AIR, T_PEAK = 288.0, 1800.0
FLAME_SOOT = 3.0
# soot weakening per unit smoke field, 1/m: ball thickness ~10 thick (opaque, like CCPS - ε ≈ 1)
SOOT_PER_M = 10.0 / D_BALL
C2 = 1.4388e-2
LAMBDA = 555e-9
# Mantaflow: buoyancy of heat, combustion rate and combustion fraction while there is an influx of vapors (⚠ selection of the shape for CCPS:
# , the ball grows to D for the first fifth of combustion, t burns, floats up; pack.py writes what happened)
BETA, BURN_RATE, INFLOW = 5.0, 0.5, 0.4
# finished simulation (fireball-vdb): thickness of soot per diameter of a burning ball - like ours (SOOT_PER_M · D_BALL)
VDB_TAU = 10.0
VDB_SMOKE = float(argv[argv.index("--smoke") + 1]) if "--smoke" in argv else 0.3
VDB_HOT = float(argv[argv.index("--hot") + 1]) if "--hot" in argv else 90.0
# flame flipbook (flame-vdb): consecutive simulation frames, flame optical depth across the fire's width (est.)
FLAME_FRAMES = 32
# simulation frames per second of Small Campfire: its own preview video plays the 200 VDB frames at 29.97 fps
FLAME_FPS = 30
FLAME_TAU = float(argv[argv.index("--tau") + 1]) if "--tau" in argv else 1.0


def reset(tile):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    sc = bpy.context.scene
    sc.render.engine = "CYCLES"
    if CPU:
        sc.cycles.device = "CPU"
    else:
        prefs = bpy.context.preferences.addons["cycles"].preferences
        prefs.compute_device_type = "OPTIX"
        prefs.get_devices()
        for d in prefs.devices:
            d.use = d.type == "OPTIX"
        sc.cycles.device = "GPU"
    sc.cycles.samples = SAMPLES
    sc.cycles.use_denoising = True
    if WHAT in ("fireball-vdb", "flame-vdb"):
        # Cycles' denoiser filters radiance, not transparent-volume alpha. Every pixel needs the
        # full sample count before downsampling; adaptive RGB convergence leaves speckled soot.
        sc.cycles.use_adaptive_sampling = False
    sc.cycles.volume_bounces = 6
    sc.cycles.max_bounces = 8
    sc.cycles.transparent_max_bounces = 8
    sc.cycles.volume_step_rate = 0.5
    sc.render.film_transparent = True
    sc.render.resolution_x = sc.render.resolution_y = tile
    sc.render.fps = FPS
    sc.render.image_settings.file_format = "OPEN_EXR"
    sc.render.image_settings.color_mode = "RGBA"
    sc.render.image_settings.color_depth = "32"
    sc.view_settings.view_transform = "Standard"
    world = bpy.data.worlds.new("black")
    world.use_nodes = True
    world.node_tree.nodes["Background"].inputs[1].default_value = 0.0
    sc.world = world
    return sc


def domain(size, z0, kind, frames):
    """Area cube size (bottom - z0) with gas Mantaflow."""
    bpy.ops.mesh.primitive_cube_add(size=size, location=(0, 0, z0 + size / 2))
    dom = bpy.context.active_object
    dom.name = "domain"
    m = dom.modifiers.new("fluid", "FLUID")
    m.fluid_type = "DOMAIN"
    ds = m.domain_settings
    ds.domain_type = "GAS"
    ds.resolution_max = RES
    ds.cache_type = "ALL"
    ds.cache_directory = os.path.join(OUT, "cache-" + kind)
    ds.cache_frame_start = 1
    ds.cache_frame_end = frames
    ds.cache_data_format = "OPENVDB"
    ds.use_adaptive_domain = False
    ds.use_noise = not DRAFT
    ds.noise_scale = 2
    ds.noise_strength = 1.0
    ds.time_scale = 1.0
    ds.dissolve_speed = 0
    ds.use_dissolve_smoke = False
    for side in ("top", "front", "back", "left", "right", "bottom"):
        setattr(ds, "use_collision_border_" + side, False)
    return dom, ds


def flow_sphere(r, z, kind):
    bpy.ops.mesh.primitive_uv_sphere_add(radius=r, location=(0, 0, z), segments=32, ring_count=16)
    flow = bpy.context.active_object
    flow.name = "flow-" + kind
    fm = flow.modifiers.new("fluid", "FLUID")
    fm.fluid_type = "FLOW"
    fs = fm.flow_settings
    fs.flow_behavior = "INFLOW"
    fs.flow_source = "MESH"
    fs.surface_distance = 1.0
    fs.volume_density = 1.0
    fs.use_initial_velocity = True
    flow.hide_render = True
    return flow, fs


def pulse(fs, last):
    """The source works frames 1...last and turns off: an explosion is a release, not a jet."""
    fs.use_inflow = True
    fs.keyframe_insert("use_inflow", frame=1)
    fs.keyframe_insert("use_inflow", frame=last)
    fs.use_inflow = False
    fs.keyframe_insert("use_inflow", frame=last + 1)


def bake(dom):
    with bpy.context.temp_override(object=dom, active_object=dom, selected_objects=[dom]):
        bpy.ops.fluid.free_all()
        bpy.ops.fluid.bake_all()


def camera(size, z):
    bpy.ops.object.camera_add(location=(0, -3 * size, z), rotation=(math.pi / 2, 0, 0))
    cam = bpy.context.active_object
    cam.data.type = "ORTHO"
    cam.data.ortho_scale = size
    cam.data.clip_end = 10 * size
    bpy.context.scene.camera = cam
    return cam


def grid_max(cache, name, frames):
    """The largest field value across all cache frames (OpenVDB)."""
    import openvdb
    top = 0.0
    for f in range(1, frames + 1):
        p = os.path.join(cache, "data", f"fluid_data_{f:04d}.vdb")
        if not os.path.exists(p):
            continue
        try:
            top = max(top, openvdb.read(p, name).evalMinMax()[1])
        except Exception:
            pass
    return top


def save_npy(path_exr, path_npy):
    """EXR render (color multiplied by alpha, linear) → float32 h×w×4 in .npy: pack.py without OpenEXR."""
    img = bpy.data.images.load(path_exr, check_existing=False)
    w, h = img.size
    a = np.array(img.pixels[:], np.float32).reshape(h, w, 4)[::-1]
    bpy.data.images.remove(img)
    np.save(path_npy, a)
    os.remove(path_exr)


def node(nt, kind, **inputs):
    n = nt.nodes.new(kind)
    for k, v in inputs.items():
        n.inputs[k].default_value = v
    return n


def math_node(nt, op, a=None, b=None):
    n = nt.nodes.new("ShaderNodeMath")
    n.operation = op
    for i, v in enumerate((a, b)):
        if v is None:
            continue
        if isinstance(v, (int, float)):
            n.inputs[i].default_value = v
        else:
            nt.links.new(v, n.inputs[i])
    return n.outputs[0]


def attr(nt, name):
    n = nt.nodes.new("ShaderNodeAttribute")
    n.attribute_name = name
    return n.outputs["Fac"]


def fire_material(tmax, soot, flame, smoke=1.0, temperature="temperature"):
    """Soot absorbs (σ = soot·(smoke + FLAME_SOOT·flame), per unit length of the scene) and according to Kirchhoff emits the same σ × brightness
     of a black body of its temperature (the field temperature is linear in kelvins: 0 - air, tmax and higher - T_PEAK); flame is the name of the flame field
    , smoke is the weight of the smoke field against the flame in soot e; temperature names the field read as temperature."""
    mat = bpy.data.materials.new("fireball")
    mat.use_nodes = True
    nt = mat.node_tree
    for n in list(nt.nodes):
        nt.nodes.remove(n)
    out = nt.nodes.new("ShaderNodeOutputMaterial")
    absorb = nt.nodes.new("ShaderNodeVolumeAbsorption")
    absorb.inputs["Color"].default_value = (0, 0, 0, 1)
    emit = nt.nodes.new("ShaderNodeEmission")
    add = nt.nodes.new("ShaderNodeAddShader")
    sigma = math_node(nt, "MULTIPLY", math_node(nt, "ADD", math_node(nt, "MULTIPLY", attr(nt, "density"), smoke),
                                                math_node(nt, "MULTIPLY", attr(nt, flame), FLAME_SOOT)), soot)
    nt.links.new(sigma, absorb.inputs["Density"])
    kelvin = math_node(nt, "ADD", math_node(nt, "MULTIPLY", math_node(nt, "MINIMUM", attr(nt, temperature), tmax), (T_PEAK - T_AIR) / tmax), T_AIR)
    kelvin = math_node(nt, "MAXIMUM", kelvin, T_AIR)
    bb = nt.nodes.new("ShaderNodeBlackbody")
    nt.links.new(kelvin, bb.inputs["Temperature"])
    nt.links.new(bb.outputs[0], emit.inputs["Color"])
    # wien brightness at 555 nm against black body 1490 K (fuel ball CCPS): exp(c2/λ·(1/1490 − 1/T))
    wien = math_node(nt, "EXPONENT", math_node(nt, "MULTIPLY", math_node(nt, "SUBTRACT", 1 / 1490.0, math_node(nt, "DIVIDE", 1.0, kelvin)), C2 / LAMBDA))
    nt.links.new(math_node(nt, "MULTIPLY", sigma, wien), emit.inputs["Strength"])
    nt.links.new(absorb.outputs[0], add.inputs[0])
    nt.links.new(emit.outputs[0], add.inputs[1])
    nt.links.new(add.outputs[0], out.inputs["Volume"])
    return mat


def fireball():
    frames = int(math.ceil(3.0 * T_BURN * FPS)) + 4
    sc = reset(TILE)
    sc.frame_start, sc.frame_end = 1, frames
    size = 2.0 * D_BALL
    dom, ds = domain(size, 0, "fireball", frames)
    ds.use_collision_border_bottom = True
    # buoyancy: for gas at T g' = g·(1 − T_a/T); for a ball ~1500 K - 0,8 g with field ~ flame_max_temp (⚠ evaluation of field units)
    ds.flame_max_temp = 3.0
    ds.beta = BETA
    ds.alpha = 0.0
    ds.burning_rate = BURN_RATE
    ds.flame_smoke = 3.0
    ds.flame_vorticity = 0.5
    ds.vorticity = 0.15
    ds.flame_ignition = 1.5
    # fuel vapors leave the cloud near the ground for the first {INFLOW} combustion: Mantaflow is incompressible and does not expand the gas from heat
    #  reaction, therefore the growth of the ball to D (combustion products are ~7 times more voluminous than vapors) gives an influx, not heating
    #  center of the cloud vapors - at the height where CCPS places the ball (0,5 · D at the ground and above, FuelFireball): at the ground, the gas would spread
    #  over it, and the ball would come out as a flat dome-“box”
    flow, fs = flow_sphere(0.15 * D_BALL, 0.35 * D_BALL, "fuel")
    fs.flow_type = "BOTH"
    fs.fuel_amount = 2.0
    fs.temperature = 1.0
    fs.density = 0.1
    fs.velocity_normal = 1.0 * D_BALL / T_BURN
    fs.velocity_coord = (0, 0, 0.15 * D_BALL / T_BURN)
    fs.velocity_random = 0.4
    pulse(fs, max(2, int(round(INFLOW * T_BURN * FPS))))
    bake(dom)
    cache = ds.cache_directory
    tmax = grid_max(cache, "temperature", frames) or 3.0
    mat = fire_material(tmax, SOOT_PER_M, "flame")
    dom.data.materials.clear()
    dom.data.materials.append(mat)
    camera(size, size * 0.5)
    os.makedirs(os.path.join(OUT, "fireball"), exist_ok=True)
    for frame in range(1, frames + 1):
        sc.frame_set(frame)
        exr = os.path.join(OUT, "fireball", f"f_{frame:03d}.exr")
        sc.render.filepath = exr
        bpy.ops.render.render(write_still=True)
        save_npy(exr, exr[:-4] + ".npy")
    meta = {"fuel_kg": FUEL_KG, "diameter_m": D_BALL, "burn_s": T_BURN, "fps": FPS, "frames": frames, "view_m": size,
            "t_peak": T_PEAK, "t_air": T_AIR, "temperature_max": tmax, "soot_per_m": SOOT_PER_M, "reference_k": 1490.0}
    with open(os.path.join(OUT, "fireball", "meta.json"), "w") as f:
        json.dump(meta, f)


def fireball_vdb(src):
    """fireball from a finished combustion simulation (frames OpenVDB with fields density, flames, temperature - free CC0
     simulations JangaFX EmberGen, "Gasoline Explosion": the fuel burns near the ground and floats up like a ball of impact fuel): the same
     render of soot radiation as in its simulation (fire_material), the soot is {VDB_TAU} thick across the diameter of the burning ball
     (in CCPS the ball is opaque, ε ≈ 1), combustion ends when the flame is less than half of its maximum after the peak.
     Frame time is in fractions of combustion (the mod takes the frame according to the state of the ball of its model), and not in seconds EmberGen."""
    import glob
    import re

    import openvdb
    files = sorted(glob.glob(os.path.join(src, "*.vdb")), key=lambda f: int(re.findall(r"(\d+)\.vdb$", f)[0]))
    flames, hot, width, lo, hi = [], [], 0.0, [1 << 30] * 3, [-(1 << 30)] * 3
    for f in files:
        g = openvdb.read(f, "flames")
        if g.activeVoxelCount() == 0:
            flames.append(0.0)
            continue
        a, b = g.evalActiveVoxelBoundingBox()
        arr = np.zeros((b[0] - a[0] + 1, b[1] - a[1] + 1, b[2] - a[2] + 1), np.float32)
        g.copyToArray(arr, ijk=a)
        flames.append(float(arr.sum()))
        if (len(flames) - 1) % 5 == 0:
            t = np.zeros_like(arr)
            openvdb.read(f, "temperature").copyToArray(t, ijk=a)
            hot.append((len(flames) - 1, t[arr > 0.05]))
        d = openvdb.read(f, "density")
        if d.activeVoxelCount():
            da, db = d.evalActiveVoxelBoundingBox()
            lo = [min(lo[i], da[i]) for i in range(3)]
            hi = [max(hi[i], db[i]) for i in range(3)]
    peak = int(np.argmax(flames))
    end = next((i for i in range(peak, len(flames)) if flames[i] < 0.5 * flames[peak]), len(flames) - 1)
    # field temperature EmberGen - without units, and its largest - rare emissions (the median where it burns is 5–10 times
    #  lower): T_PEAK receives the {VDB_HOT}-th share of the field where it burns (flame > 0,05), in frames of complete combustion (the flame is at least
    #  half the maximum, every fifth); what is hot - T_PEAK.
    # The measure is the radiation of the surface in combustion (pack.py writes it against CCPS 200–350 kW/m²)
    burning = [h for i, h in hot if flames[i] >= 0.5 * flames[peak] and i <= end] or [h for _, h in hot]
    tmax = float(np.percentile(np.concatenate(burning), VDB_HOT))
    # diameter of the burning ball - along the flame in its largest frame (voxels)
    g = openvdb.read(files[peak], "flames")
    a, b = g.evalActiveVoxelBoundingBox()
    width = float(max(b[0] - a[0], b[1] - a[1]) + 1)
    soot = VDB_TAU / width
    frames = len(files)
    sc = reset(TILE)
    sc.frame_start, sc.frame_end = 1, frames
    vol = bpy.data.volumes.new("fire")
    vol.filepath = files[0]
    obj = bpy.data.objects.new("fire", vol)
    sc.collection.objects.link(obj)
    vol.materials.append(fire_material(tmax, soot, "flames", VDB_SMOKE))
    # orthographic camera on the side (along +Y), frame - everything that is occupied by smoke for all frames, square
    size = 1.04 * max(hi[0] - lo[0], hi[2] - lo[2])
    cx, cz = (lo[0] + hi[0]) / 2, (lo[2] + hi[2]) / 2
    bpy.ops.object.camera_add(location=(cx, lo[1] - 3 * size, cz), rotation=(math.pi / 2, 0, 0))
    cam = bpy.context.active_object
    cam.data.type = "ORTHO"
    cam.data.ortho_scale = size
    cam.data.clip_end = 10 * size
    sc.camera = cam
    # grid VDB - in indices (voxel - 1); shift the file into the object so that the indices coincide with the camera frame
    vol.grids.load()
    obj.matrix_world = vol.grids[0].matrix_object.inverted() if len(vol.grids) else obj.matrix_world
    os.makedirs(os.path.join(OUT, "fireball"), exist_ok=True)
    only = {int(x) for x in argv[argv.index("--frames") + 1].split(",")} if "--frames" in argv else None
    for i, f in enumerate(files):
        if only is not None and i + 1 not in only:
            continue
        # interrupted baking continues: finished frames are not rendered again
        if os.path.exists(os.path.join(OUT, "fireball", f"f_{i + 1:03d}.npy")):
            continue
        vol.filepath = f
        vol.grids.load()
        exr = os.path.join(OUT, "fireball", f"f_{i + 1:03d}.exr")
        sc.render.filepath = exr
        bpy.ops.render.render(write_still=True)
        save_npy(exr, exr[:-4] + ".npy")
        print("vdb frame", i + 1, "/", frames, flush=True)
    meta = {"source": src, "fps": FPS, "frames": frames, "burn_s": end / FPS, "burn_end_frame": end, "flames_peak_frame": peak,
            "width_voxels": width, "view_voxels": size, "t_peak": T_PEAK, "t_air": T_AIR, "temperature_max": tmax,
            "soot_per_voxel": soot, "reference_k": 1490.0, "render_size": TILE, "samples": SAMPLES,
            "adaptive_sampling": False}
    with open(os.path.join(OUT, "fireball", "meta.json"), "w") as fo:
        json.dump(meta, fo)


def flame_stats(files):
    """Flame bounding box and burning field values over frames (vdb_stats.py): in Blender's process when its build has the openvdb
    module (official builds), otherwise in its own Python process (VDB_PYTHON, default python3, with openvdb or pyopenvdb)."""
    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
    try:
        import openvdb  # noqa: F401
        import vdb_stats
        return vdb_stats.stats(files)
    except ImportError:
        import subprocess
        script = os.path.join(os.path.dirname(os.path.abspath(__file__)), "vdb_stats.py")
        out = subprocess.run([os.environ.get("VDB_PYTHON", "python3"), script, *files], check=True, capture_output=True, text=True)
        return json.loads(out.stdout)


def flame_vdb(src):
    """Flame tongues for fire particles from a ready-made fire simulation (JangaFX "Small Campfire": OpenVDB frames with the
     fields density and flames, a steady fire looping over its frames): the fireball's soot emission law (fire_material), with the
     flame field read as temperature (the simulation carries no temperature field: its flame is where the fuel burns, ⚠ estimate:
     linear in kelvins, the {VDB_HOT}-th share of the burning flame field at T_PEAK). Flame optical depth across the fire's width
     is {FLAME_TAU} (est.: a small luminous flame, emissivity 1 − e^(−κL) ≈ 0.3–0.6 for flames under a metre, SFPE). {FLAME_FRAMES}
     consecutive frames from --first (default the middle of the sequence), at the simulation's own time step; one orthographic side
     view framing the flame of all of them (the frame does not move from frame to frame)."""
    import glob
    import re

    files = sorted(glob.glob(os.path.join(src, "*.vdb")), key=lambda f: int(re.findall(r"(\d+)\.vdb$", f)[0]))
    first = int(argv[argv.index("--first") + 1]) if "--first" in argv else len(files) // 2
    files = files[first:first + FLAME_FRAMES]
    st = flame_stats(files)
    lo, hi = st["lo"], st["hi"]
    tmax = st["percentiles"][str(int(VDB_HOT))]
    width = float(max(hi[0] - lo[0], hi[1] - lo[1]) + 1)
    soot = FLAME_TAU / width
    sc = reset(TILE)
    sc.frame_start, sc.frame_end = 1, len(files)
    vol = bpy.data.volumes.new("flame")
    vol.filepath = files[0]
    obj = bpy.data.objects.new("flame", vol)
    sc.collection.objects.link(obj)
    # flame only: the smoke above a fire is the mod's own smoke model (FireSmoke, trails), not part of the flame frames
    vol.materials.append(fire_material(tmax, soot, "flames", 0.0, "flames"))
    size = 1.1 * max(hi[0] - lo[0], hi[2] - lo[2])
    cx, cz = (lo[0] + hi[0]) / 2, (lo[2] + hi[2]) / 2
    bpy.ops.object.camera_add(location=(cx, lo[1] - 3 * size, cz), rotation=(math.pi / 2, 0, 0))
    cam = bpy.context.active_object
    cam.data.type = "ORTHO"
    cam.data.ortho_scale = size
    cam.data.clip_end = 10 * size
    sc.camera = cam
    vol.grids.load()
    obj.matrix_world = vol.grids[0].matrix_object.inverted() if len(vol.grids) else obj.matrix_world
    os.makedirs(os.path.join(OUT, "flame"), exist_ok=True)
    for i, f in enumerate(files):
        if os.path.exists(os.path.join(OUT, "flame", f"f_{i + 1:03d}.npy")):
            continue
        vol.filepath = f
        vol.grids.load()
        exr = os.path.join(OUT, "flame", f"f_{i + 1:03d}.exr")
        sc.render.filepath = exr
        bpy.ops.render.render(write_still=True)
        save_npy(exr, exr[:-4] + ".npy")
        print("flame frame", i + 1, "/", len(files), flush=True)
    meta = {"source": src, "first": first, "frames": len(files), "fps": FLAME_FPS, "temperature_max": tmax, "soot_per_voxel": soot,
            "width_voxels": width, "view_voxels": size, "t_peak": T_PEAK, "t_air": T_AIR, "reference_k": 1490.0,
            "render_size": TILE, "samples": SAMPLES, "source_frames": [int(re.findall(r"(\d+)\.vdb$", f)[0]) for f in files]}
    with open(os.path.join(OUT, "flame", "meta.json"), "w") as fo:
        json.dump(meta, fo)


# fireball the nuke (surface for passage pall: MushroomField, mushroom.glsl): not combustion, but a bubble of hot air
# after the second maximum - the mod has a ball 15 kt (R = 70·15^0,4 m, Glasstone and Dolan 2.12) no longer grows as a shock wave and
#  floats up Mantaflow is an incompressible gas (Boussinesq), so it is only considered. what it can do: ascent and
#  mixing with air. One field is the gas fraction of the ball c (density Mantaflow): it also has buoyancy (alpha, no heat),
#  and temperature (mixing of two gases: T = T_air + c·ΔT, ⚠ constant heat capacity. The heterogeneity at the beginning is clumps of charge vapors hitting the underside of the front (Brode 1963, RAND RM-3622, fig. 2: “blistered appearance caused by blobs of
# debris”; G&D 2.119): clots with correlation length NUKE_CLUMP·R, gas fraction difference NUKE_CONTRAST and volume fraction
# NUKE_FILL — ⚠ assessment from the image Trinity 25 ms (brightness correlation ½ on 0,15 R, print spread ~10 %; film response
#  unknown: with print ∝ L^(1/2,2) or ∝ L surface temperature spread 3–6,5 %, taken ~4,5 %). Time is not seconds:
#  frame takes the path of the center ascent in the radii of the ball, the mod has the same path according to its law of ascent (FireballModel.centreHeight),
# , therefore neither the time Mantaflow nor the size are important: the Boussinesq flow is similar to itself, and the ball is considered to have a radius NUKE_SIM m
#  (buoyancy Mantaflow - in cells, on the ball in 200 m it is thousands of times weaker, and it does not float up), ⚠ the Reynolds number is
#  of the grid, not the ball. The fields of the ball are written c by frame - float16 .npy.
NUKE_SIM = 1.0
NUKE_CLUMP, NUKE_CONTRAST, NUKE_FILL = 0.15, 0.2, 0.3
# uneven movement of clumps: random ejection speed, fraction of ascent speed (⚠ estimate; without it, the flow on the cubic
#  grid remains axisymmetric with its four axes - a cross on the top of the ball)
NUKE_STIR = 0.3
NUKE_RISE = 5.0
NUKE_ALPHA = 2.0


def nukeball():
    import openvdb
    r = NUKE_SIM
    width, height = 6 * r, 10 * r
    sc = reset(16)
    frames = 120 if DRAFT else 320
    sc.frame_start, sc.frame_end = 1, frames
    dom, ds = domain(height, 0, "nukeball", frames)
    dom.scale = (width / height, width / height, 1.0)
    bpy.ops.object.transform_apply(scale=True)
    ds.resolution_max = RES if "--res" in argv else (80 if DRAFT else 200)
    ds.alpha = NUKE_ALPHA
    ds.beta = 0.0
    ds.use_collision_border_bottom = True
    ds.vorticity = 0.1
    ds.use_noise = not DRAFT
    ds.noise_scale = 2
    flow, fs = flow_sphere(r, 2.0 * r, "nukeball")
    fs.flow_type = "SMOKE"
    fs.density = 1.0
    fs.temperature = 0.0
    fs.use_initial_velocity = True
    fs.velocity_normal = 0.0
    fs.velocity_random = NUKE_STIR
    fs.density = 1.0 - NUKE_CONTRAST
    # clumps: balls of gas fraction 1 inside the ball 1 − NUKE_CONTRAST (emission Mantaflow is the largest of the sources, not the sum);
    #  radii - equal to 0,6 to 1,4 NUKE_CLUMP·R (for balls of radius b the correlation is ½ - at ~0,8 b), volume fraction - NUKE_FILL
    rng = np.random.default_rng(15)
    left = NUKE_FILL * r ** 3
    while left > 0:
        b = NUKE_CLUMP / 0.8 * r * rng.uniform(0.6, 1.4)
        while True:
            q = rng.uniform(-1, 1, 3)
            if q @ q <= 1:
                break
        q *= r - b
        _, cs = flow_sphere(b, 0, "clump")
        bpy.context.active_object.location = (q[0], q[1], 2.0 * r + q[2])
        cs.flow_type = "SMOKE"
        cs.density = 1.0
        cs.temperature = 0.0
        cs.use_initial_velocity = False
        pulse(cs, 1)
        left -= b ** 3
    pulse(fs, 1)
    bake(dom)
    nukeball_frames(ds.cache_directory, ds.use_noise, frames)


def nukeball_frames(cache, use_noise, frames):
    """Frames from the calculated cache. Separate from the scene: a new scene with an area on the same cache folder erases it."""
    import openvdb
    r = NUKE_SIM
    out = os.path.join(OUT, "nukeball")
    os.makedirs(out, exist_ok=True)

    def grid(kind, f):
        p = os.path.join(cache, kind, f"fluid_{kind}_{f:04d}.vdb")
        return openvdb.read(p, "density_noise" if kind == "noise" else "density") if os.path.exists(p) else None

    # path of the gas center of the ball in frames - along a grid without noise (center of mass of the gas fraction)
    path = []
    for f in range(1, frames + 1):
        g = grid("data", f)
        if g is None:
            continue
        lo, hi = g.evalActiveVoxelBoundingBox()
        if hi[0] < lo[0]:
            continue
        a = np.zeros((hi[0] - lo[0] + 1, hi[1] - lo[1] + 1, hi[2] - lo[2] + 1), np.float32)
        g.copyToArray(a, ijk=lo)
        m = float(a.sum())
        if m <= 0:
            continue
        z = float((np.arange(a.shape[2]) * a.sum(axis=(0, 1))).sum() / m) + lo[2]
        path.append((f, g.transform.indexToWorld((0, 0, z))[2]))
    z0 = path[0][1]
    # frames: 64 - equally along the ascent path in the radius of the ball from 0 to NUKE_RISE (or until the end of the count)
    rise = [(f, (z - z0) / r) for f, z in path]
    top = min(NUKE_RISE, rise[-1][1])
    picks, k = [], 0
    for i in range(64):
        want = top * i / 63
        while k + 1 < len(rise) and rise[k + 1][1] <= want:
            k += 1
        picks.append(rise[k] if k + 1 >= len(rise) or want - rise[k][1] <= rise[k + 1][1] - want else rise[k + 1])
    kind = "noise" if use_noise else "data"
    rows = []
    for f, s in picks:
        g = grid(kind, f)
        xf = g.transform
        voxel = xf.voxelSize()[0]
        lo, hi = g.evalActiveVoxelBoundingBox()
        a = np.zeros((hi[0] - lo[0] + 1, hi[1] - lo[1] + 1, hi[2] - lo[2] + 1), np.float32)
        g.copyToArray(a, ijk=lo)
        m = float(a.sum())
        idx = [np.arange(n, dtype=np.float64) for n in a.shape]
        c = [float((idx[i] * a.sum(axis=tuple(j for j in range(3) if j != i))).sum() / m) for i in range(3)]
        # cut around the center: ±3 radius (the ball grows, taking in air)
        half = int(math.ceil(3 * r / voxel))
        box = [(max(0, int(c[i]) - half), min(a.shape[i], int(c[i]) + half + 1)) for i in range(3)]
        crop = a[box[0][0]:box[0][1], box[1][0]:box[1][1], box[2][0]:box[2][1]]
        np.save(os.path.join(out, f"c_{f:04d}.npy"), crop.astype(np.float16))
        rows.append({"frame": f, "rise_radii": s, "voxel_m": voxel, "centre": [c[i] - box[i][0] for i in range(3)]})
        print("nukeball pick", f, "rise", round(s, 3), "R, crop", crop.shape, flush=True)
    with open(os.path.join(out, "meta.json"), "w") as fo:
        json.dump({"radius": r, "clump": NUKE_CLUMP, "contrast": NUKE_CONTRAST, "frames": frames, "path": path,
                   "picks": rows}, fo)


if WHAT in ("fireball", "all"):
    fireball()
if WHAT == "fireball-vdb":
    fireball_vdb(os.path.abspath(argv[argv.index("--vdb") + 1]))
if WHAT == "flame-vdb":
    flame_vdb(os.path.abspath(argv[argv.index("--vdb") + 1]))
if WHAT == "nukeball":
    # --reuse: cache in OUT has already been calculated - just shoot frames (do not build a scene)
    if "--reuse" in argv:
        nukeball_frames(os.path.join(OUT, "cache-nukeball"), not DRAFT, 120 if DRAFT else 320)
    else:
        nukeball()
print("BAKE DONE", OUT)
