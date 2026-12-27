"""The questions of tools/renderdoc.sh, inside RenderDoc's Python 3.8 (its API: https://renderdoc.org/docs/python_api)."""
import json
import os
import re
import shutil
import struct
import sys
import time

import renderdoc as rd

WHOLE = rd.Subresource(0, 0, 0)
RAW = rd.CompType.Typeless


def take(out):
    """The next frame of the client started under `renderdoc.sh wrap`."""
    idents, i = [], rd.EnumerateRemoteTargets("localhost", 0)
    while i:
        idents.append(i)
        i = rd.EnumerateRemoteTargets("localhost", i)
    for ident in idents:
        game = rd.CreateTargetControl("localhost", ident, "incoming", True)
        if game is None:
            continue
        # which API it draws with comes as a message soon after; a program that draws nothing never says
        until = time.time() + 10
        while not game.GetAPI() and game.Connected() and time.time() < until:
            game.ReceiveMessage(None)
        if game.GetAPI():
            break
        game.Shutdown()
    else:
        sys.exit("no client under RenderDoc: export INCOMING_JAVA_WRAP before its start")
    game.TriggerCapture(1)
    end = time.time() + 300
    while time.time() < end and game.Connected():
        m = game.ReceiveMessage(None)
        if m.type == rd.TargetControlMessageType.NewCapture:
            shutil.move(m.newCapture.path, out)
            game.Shutdown()
            print(f"{out}: frame {m.newCapture.frameNumber}, {os.path.getsize(out) >> 20} MB")
            return
    sys.exit("no frame in 300 s")


class Capture:
    def __init__(self, path):
        rd.InitialiseReplay(rd.GlobalEnvironment(), [])
        self.file = rd.OpenCaptureFile()
        r = self.file.OpenFile(path, "", None)
        if r != rd.ResultCode.Succeeded:
            sys.exit(f"{path}: {r}")
        r, self.c = self.file.OpenCapture(rd.ReplayOptions(), None)
        if r != rd.ResultCode.Succeeded:
            sys.exit(f"{path}: {r}")
        self.textures = {t.resourceId: t for t in self.c.GetTextures()}
        self.actions = []
        self._walk(self.c.GetRootActions())
        self.at = None

    def _walk(self, actions):
        for a in actions:
            self.actions.append(a)
            self._walk(a.children)

    def go(self, event):
        if self.at != event:
            self.c.SetFrameEvent(event, False)
            self.at = event

    def frame(self):
        """The picture of the frame: the largest target that most draws go to."""
        votes = {}
        for a in self.actions:
            t = self.textures.get(a.outputs[0]) if a.flags & rd.ActionFlags.Drawcall else None
            if t:
                votes[t.resourceId] = votes.get(t.resourceId, 0) + 1
        if not votes:
            sys.exit("no draws in this frame")
        return max(votes, key=lambda i: (self.textures[i].width * self.textures[i].height, votes[i]))

    def pick(self, texture, x, y):
        return tuple(self.c.PickPixel(texture, x, y, WHOLE, RAW).floatValue)

    def shader(self, event):
        """Pipeline state, stage and reflection of the event's last stage."""
        dispatch = bool(self.action(event).flags & rd.ActionFlags.Dispatch)
        self.go(event)
        p = self.c.GetPipelineState()
        for stage in (rd.ShaderStage.Compute, rd.ShaderStage.Pixel):
            r = p.GetShaderReflection(stage)
            # a program for the other kind of work stays bound
            if r and (stage == rd.ShaderStage.Compute) == dispatch:
                return p, stage, r
        sys.exit(f"event {event}: no shader")

    def action(self, event):
        for a in self.actions:
            if a.eventId == event:
                return a
        sys.exit(f"no draw or dispatch {event}")

    def bound(self, p, stage, r):
        """(name in the shader, texture, written) of what the event has bound."""
        out = []
        for used, blocks, written in ((p.GetReadOnlyResources(stage), r.readOnlyResources, False), (p.GetReadWriteResources(stage), r.readWriteResources, True)):
            for u in used:
                t = self.textures.get(u.descriptor.resource)
                if t:
                    out.append((blocks[u.access.index].name, t, written))
        return out


def title(r):
    source = r.debugInfo.files[0].contents if r.debugInfo.files else ""
    m = re.search(r"^\s*//\s*(\S.*)$", source, re.M)
    return m.group(1)[:150] if m else source[:80].replace("\n", " ")


def show(v):
    return "(" + " ".join(f"{f:.4g}" for f in v) + ")"


def layers(cap, x, y):
    x, y = int(x), int(y)
    target = cap.frame()
    t = cap.textures[target]
    if not (0 <= x < t.width and 0 <= y < t.height):
        sys.exit(f"the frame is {t.width}x{t.height}")
    draws = [a.eventId for a in cap.actions if target in list(a.outputs) and a.flags & (rd.ActionFlags.Drawcall | rd.ActionFlags.Clear)]
    print(f"frame {t.width}x{t.height}, {len(draws)} draws into it; a change undone between two looks is not seen")
    known = {}

    def value(i):
        if i not in known:
            cap.go(draws[i])
            known[i] = cap.pick(target, x, y)
        return known[i]

    def split(a, b):
        if value(a) == value(b):
            return
        if b - a > 1:
            m = (a + b) // 2
            split(a, m)
            split(m, b)
            return
        clear = cap.action(draws[b]).flags & rd.ActionFlags.Clear
        # shared code stands first in many shaders, so the names of what is read tell them apart
        what = "clear"
        if not clear:
            r = cap.shader(draws[b])[2]
            what = f"{title(r)} [{', '.join(x.name for x in r.readOnlyResources)}]"
        print(f"{draws[b]}\t{show(value(a))} -> {show(value(b))}\t{what}")

    print(f"{draws[0]}\t{show(value(0))}\tthe first")
    split(0, len(draws) - 1)


def at(cap, event, x, y):
    event, x, y = int(event), int(x), int(y)
    p, stage, r = cap.shader(event)
    full = cap.textures[cap.frame()]
    print(title(r))
    pipe = p.GetComputePipelineObject() if stage == rd.ShaderStage.Compute else p.GetGraphicsPipelineObject()
    for i, block in enumerate(r.constantBlocks):
        b = p.GetConstantBlock(stage, i, 0).descriptor
        for v in cap.c.GetCBufferVariableContents(pipe, r.resourceId, stage, p.GetShaderEntryPoint(stage), i, b.resource, b.byteOffset, b.byteSize):
            tell(v, "  ")
    for name, t, written in cap.bound(p, stage, r):
        line = f"  {'writes' if written else 'reads'} {name}: {about(t)}"
        # a texture that lies over the view, at any size; an atlas or a volume has no such place
        if t.depth == 1 and t.arraysize == 1 and abs(t.width * full.height - t.height * full.width) <= full.width + full.height:
            line += " there " + show(cap.pick(t.resourceId, x * t.width // full.width, y * t.height // full.height))
        print(line)


def tell(v, indent):
    if v.members:
        print(f"{indent}{v.name}")
        for m in v.members:
            tell(m, indent + "  ")
        return
    n = v.rows * v.columns
    data = v.value.f32v if v.type == rd.VarType.Float else v.value.s32v if v.type == rd.VarType.SInt else v.value.u32v
    print(f"{indent}{v.name} = {show(data[:n])}")


def about(t):
    return f"texture {int(t.resourceId)}, {t.width}x{t.height}" + (f"x{t.depth}" if t.depth > 1 else "") + (f", {t.arraysize} layers" if t.arraysize > 1 else "") + f", {t.format.Name()}"


def textures(cap, event):
    p, stage, r = cap.shader(int(event))
    print(title(r))
    for name, t, written in cap.bound(p, stage, r):
        print(f"  {'writes' if written else 'reads'} {name}: {about(t)}")
    if stage == rd.ShaderStage.Pixel:
        for o in p.GetOutputTargets():
            if o.resource in cap.textures:
                print(f"  draws into {about(cap.textures[o.resource])}")


def save(cap, event, texture, out):
    cap.go(int(event))
    t = next((t for t in cap.textures.values() if int(t.resourceId) == int(texture)), None)
    if t is None:
        sys.exit(f"no texture {texture}")
    if out.endswith(".png"):
        if t.depth > 1:
            sys.exit("a volume goes to .npy")
        s = rd.TextureSave()
        s.resourceId, s.destType, s.alpha = t.resourceId, rd.FileType.PNG, rd.AlphaMapping.Discard
        r = cap.c.SaveTexture(s, out)
        if r != rd.ResultCode.Succeeded:
            sys.exit(str(r))
    elif out.endswith(".npy"):
        f = t.format
        kind = {rd.CompType.Float: "f", rd.CompType.UInt: "u", rd.CompType.SInt: "i", rd.CompType.UNorm: "u", rd.CompType.SNorm: "i"}.get(f.compType)
        if f.type != rd.ResourceFormatType.Regular or kind is None:
            sys.exit(f"{f.Name()} is packed: .png, or `at` for one place")
        data = cap.c.GetTextureData(t.resourceId, WHOLE)
        shape = (t.depth, t.height, t.width, f.compCount)
        order = "|" if f.compByteWidth == 1 else "<"
        head = f"{{'descr': '{order}{kind}{f.compByteWidth}', 'fortran_order': False, 'shape': {shape}, }}"
        head += " " * (-(len(head) + 11) % 64) + "\n"
        if len(data) != t.depth * t.height * t.width * f.compCount * f.compByteWidth:
            sys.exit(f"{about(t)}: {len(data)} bytes, not the whole texture")
        with open(out, "wb") as o:
            o.write(b"\x93NUMPY\x01\x00" + struct.pack("<H", len(head)) + head.encode() + data)
    else:
        sys.exit("save to .png or .npy")
    print(f"{out}: {about(t)}" + (", [z, y, x, channel]" if out.endswith(".npy") else ""))


QUESTIONS = {"layers": (layers, 2), "at": (at, 3), "textures": (textures, 1), "save": (save, 3)}

if __name__ == "__main__":
    what, *args = json.loads(os.environ["RD_ARGS"])
    if what == "take":
        take(*args)
    elif what not in QUESTIONS or len(args) != QUESTIONS[what][1] + 1:
        sys.exit("layers <x> <y> | at <event> <x> <y> | textures <event> | save <event> <texture> <out>")
    else:
        QUESTIONS[what][0](Capture(args[0]), *args[1:])
