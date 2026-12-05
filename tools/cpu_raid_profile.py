#!/usr/bin/env python3
"""Cut an async-profiler JFR (threads split) into scenario phase windows and summarise CPU per thread and per cause.

Usage: cpu_raid_profile.py <async.jfr> <client log> <out dir> [--jfrconv PATH] [--end EPOCH_MS]

Phases come from `SCENARIO cpuraid phase <name> epoch=<ms>` lines (CpuRaid). For each window the script writes
`<phase>.collapsed` (jfrconv --cpu --threads) and prints: CPU ms per second of wall time per thread group, and for the
render thread (`Render thread`) and the server thread (`Server thread`) the inclusive share of the mod's code by its
outermost and innermost mod frame, vanilla subsystems by marker frames, and the top self frames.
"""
import collections
import os
import re
import subprocess
import sys

PHASE = re.compile(r"SCENARIO cpuraid phase (\w+) epoch=(\d+)")


def phases(log):
    out = []
    for line in open(log, errors="replace"):
        m = PHASE.search(line)
        if m:
            out.append((m.group(1), int(m.group(2))))
    return out


def convert(jfrconv, jfr, start, end, path, kind="--cpu"):
    if not os.path.exists(path):
        subprocess.run([jfrconv, kind, "--threads", "--dot", "--from", str(start), "--to", str(end), "-o", "collapsed", jfr, path],
                       check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    stacks = []
    for line in open(path, errors="replace"):
        line = line.rstrip("\n")
        if not line:
            continue
        frames, _, n = line.rpartition(" ")
        stacks.append((frames.split(";"), int(n)))
    return stacks


def group(thread):
    t = thread.strip("[]")
    t = re.sub(r" tid=\d+", "", t)
    for key, name in [("Render thread", "render"), ("Server thread", "server"), ("main", "render"), ("llvmpipe", "llvmpipe"),
                      ("Worker-Main", "worker-main"), ("C2 Compiler", "jit-c2"), ("C1 Compiler", "jit-c1"), ("ZWorker", "gc"),
                      ("ZDirector", "gc"), ("GC Thread", "gc"), ("G1", "gc"), ("Chunk", "chunk"), ("IO-Worker", "io"),
                      ("Netty", "netty"), ("Sound", "sound"), ("OpenAL", "sound"), ("Incoming", "incoming-threads"),
                      ("Sable", "sable"), ("Rapier", "sable")]:
        if key in t:
            return name
    return "other:" + re.sub(r"[-#]?\d+$", "", t)


SUBSYS = [
    ("mod", re.compile(r"^ua\.zentix\.incoming\.")),
]
MARKERS = [
    ("section compile (meshing)", r"SectionRenderDispatcher\$RenderSection\$(Compile|Rebuild)Task|SectionCompiler"),
    ("section upload/schedule", r"SectionRenderDispatcher\.(uploadAllPendingUploads|runTask|schedule)|compileSections|setupRender|applyFrustum"),
    ("particles tick", r"ParticleEngine\.tick"),
    ("particles render", r"ParticleEngine\.render"),
    ("entities render", r"LevelRenderer\.renderEntity|EntityRenderDispatcher\.render"),
    ("block entities render", r"BlockEntityRenderDispatcher"),
    ("chunk layers draw", r"LevelRenderer\.renderSectionLayer"),
    ("light engine", r"lighting\.|LightEngine"),
    ("client level tick (entities)", r"ClientLevel\.tickEntities|ClientLevel\.tickNonPassenger"),
    ("client packets", r"PacketUtils|ClientPacketListener\.handle"),
    ("server: entity tick", r"ServerLevel\.tickNonPassenger|EntityTickList"),
    ("server: block ticks", r"LevelTicks\.tick|ServerLevel\.tickBlock|ServerLevel\.tickFluid"),
    ("server: chunk tick (random/fire)", r"ServerLevel\.tickChunk|randomTick"),
    ("server: chunk map/IO", r"ChunkMap\.|ServerChunkCache\.(tick|getChunk)|DistanceManager"),
    ("server: block updates/neighbors", r"neighborChanged|updateNeighbo|NeighborUpdater"),
    ("server: send/broadcast", r"ChunkHolder\.broadcast|ServerEntity\.sendChanges|ChunkMap\$TrackedEntity|Connection\.send"),
    ("server: explosion vanilla", r"world\.level\.Explosion\."),
    ("gl driver (native)", r"^(lp_|llvmpipe|st_|_mesa|mesa|glthread|util_|draw_|u_|gallivm|libgallium|libGL)"),
    ("gc barrier/alloc", r"ZBarrier|ZHeap|ZPage|ObjectAllocator|MemAllocator"),
]
MARKERS = [(n, re.compile(p)) for n, p in MARKERS]


def frame_class(f):
    f = re.sub(r"_\[[a-z0-9]\]$", "", f)
    return f.rsplit(".", 1)[0] if "." in f else f


def summarize(stacks, seconds, out):
    per_group = collections.Counter()
    per_thread = collections.Counter()
    for frames, n in stacks:
        per_group[group(frames[0])] += n
        per_thread[frames[0]] += n
    total = sum(per_group.values())
    out.write(f"  total samples {total}; CPU ms per wall second by thread group (2 ms interval):\n")
    for g, n in per_group.most_common(25):
        out.write(f"    {g:32s} {n * 2 / seconds:8.1f} ms/s  ({100 * n / total:5.1f} %)\n")
    for thread_group in ("render", "server"):
        sel = [(f, n) for f, n in stacks if group(f[0]) == thread_group]
        tn = sum(n for _, n in sel)
        if not tn:
            continue
        out.write(f"\n  == {thread_group} thread: {tn} samples, {tn * 2 / seconds:.1f} ms/s\n")
        outer = collections.Counter()
        inner = collections.Counter()
        mod = 0
        for frames, n in sel:
            ours = [f for f in frames[1:] if f.startswith("ua.zentix.incoming.")]
            if ours:
                mod += n
                outer[re.sub(r"_\[.\]$", "", ours[0])] += n
                inner[frame_class(ours[-1])] += n
        out.write(f"  mod code inclusive: {mod} samples = {100 * mod / tn:.1f} % = {mod * 2 / seconds:.2f} ms/s\n")
        out.write("  by outermost mod frame (entry):\n")
        for k, n in outer.most_common(25):
            out.write(f"    {100 * n / tn:5.1f} %  {n * 2 / seconds:7.2f} ms/s  {k}\n")
        out.write("  by innermost mod class:\n")
        for k, n in inner.most_common(30):
            out.write(f"    {100 * n / tn:5.1f} %  {n * 2 / seconds:7.2f} ms/s  {k}\n")
        cat = collections.Counter()
        for frames, n in sel:
            hit = [name for name, rx in MARKERS if any(rx.search(f) for f in frames[1:])]
            for h in hit:
                cat[h] += n
        out.write("  marker subsystems (inclusive, overlapping):\n")
        for k, n in cat.most_common():
            out.write(f"    {100 * n / tn:5.1f} %  {n * 2 / seconds:7.2f} ms/s  {k}\n")
        selfc = collections.Counter()
        for frames, n in sel:
            selfc[re.sub(r"_\[.\]$", "", frames[-1])] += n
        out.write("  top self frames:\n")
        for k, n in selfc.most_common(30):
            out.write(f"    {100 * n / tn:5.1f} %  {k}\n")
    out.write("\n")


def main():
    jfr, log, outdir = sys.argv[1:4]
    jfrconv = sys.argv[sys.argv.index("--jfrconv") + 1] if "--jfrconv" in sys.argv else "jfrconv"
    ph = phases(log)
    os.makedirs(outdir, exist_ok=True)
    summary = open(os.path.join(outdir, "summary.txt"), "w")
    for i in range(len(ph)):
        name, start = ph[i]
        end = ph[i + 1][1] if i + 1 < len(ph) else int(sys.argv[sys.argv.index("--end") + 1]) if "--end" in sys.argv else start + 60000
        if name in ("site",):
            continue
        seconds = (end - start) / 1000
        stacks = convert(jfrconv, jfr, start, end, os.path.join(outdir, f"{name}.collapsed"))
        summary.write(f"### phase {name}: {seconds:.0f} s wall\n")
        summarize(stacks, seconds, summary)
    summary.close()
    print(open(os.path.join(outdir, "summary.txt")).read())


if __name__ == "__main__":
    main()
