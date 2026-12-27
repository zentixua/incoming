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


def take(out, count=1):
    """The next frame, or so many in a row, of the client started under `renderdoc.sh wrap`."""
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
    count = int(count)
    game.TriggerCapture(count)
    base, end = os.path.splitext(out)
    got, until = 0, time.time() + 300 * count
    while got < count and time.time() < until and game.Connected():
        m = game.ReceiveMessage(None)
        if m.type == rd.TargetControlMessageType.NewCapture:
            got += 1
            to = out if count == 1 else f"{base}-{got}{end}"
            shutil.move(m.newCapture.path, to)
            print(f"{to}: process {game.GetPID()}, frame {m.newCapture.frameNumber}, {os.path.getsize(to) >> 20} MB")
    game.Shutdown()
    if got < count:
        sys.exit(f"{got} of {count} frames came")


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

    def window(self):
        return {t.resourceId: t for t in self.textures.values() if t.creationFlags & rd.TextureCategory.SwapBuffer}

    def frame(self):
        """The picture of the frame: what the game puts on the window at the end, by a draw that reads it or by a copy."""
        window = self.window()
        for a in reversed(self.actions):
            if a.copyDestination in window and a.copySource in self.textures and a.copySource not in window:
                return a.copySource
            if a.flags & rd.ActionFlags.Drawcall and a.outputs[0] in window:
                for _, t, _ in self.bound(*self.shader(a.eventId)):
                    if (t.width, t.height) == (window[a.outputs[0]].width, window[a.outputs[0]].height):
                        return t.resourceId
        sys.exit("nothing as large as the window is put on it: name the texture")

    def texture(self, number):
        for t in self.textures.values():
            if int(t.resourceId) == int(number):
                return t
        sys.exit(f"no texture {number}")

    def pick(self, texture, x, y):
        v = self.c.PickPixel(texture, x, y, WHOLE, RAW)
        kind = self.textures[texture].format.compType
        return tuple(v.uintValue if kind == rd.CompType.UInt else v.intValue if kind == rd.CompType.SInt else v.floatValue)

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
    return "(" + " ".join(str(f) if isinstance(f, int) else f"{f:.4g}" for f in v) + ")"


def layers(cap, x, y, texture=None):
    x, y = int(x), int(y)
    target = cap.texture(texture).resourceId if texture else cap.frame()
    t = cap.textures[target]
    if not (0 <= x < t.width and 0 <= y < t.height):
        sys.exit(f"it is {about(t)}")
    draws = [a.eventId for a in cap.actions if target == a.copyDestination or target in list(a.outputs) and a.flags & (rd.ActionFlags.Drawcall | rd.ActionFlags.Clear)]
    if not draws:
        sys.exit(f"nothing draws into {about(t)}")
    print(f"{about(t)}: {len(draws)} draws, clears and copies into it; not seen: a change undone between two looks; a compute shader's write stands at the next draw")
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
        what = "clear" if clear else "copy"
        if cap.action(draws[b]).flags & rd.ActionFlags.Drawcall:
            r = cap.shader(draws[b])[2]
            what = f"{title(r)} [{', '.join(x.name for x in r.readOnlyResources)}]"
        print(f"{draws[b]}\t{show(value(a))} -> {show(value(b))}\t{what}")

    print(f"{draws[0]}\t{show(value(0))}\tthe first")
    split(0, len(draws) - 1)


def at(cap, event, x, y):
    x, y = int(x), int(y)
    p, stage, r = cap.shader(int(event))
    full = next(iter(cap.window().values()))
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
    if stage == rd.ShaderStage.Pixel:
        for o in p.GetOutputTargets():
            if o.resource in cap.textures:
                print(f"  draws into {about(cap.textures[o.resource])}")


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


def save(cap, event, texture, out):
    cap.go(int(event))
    t = cap.texture(texture)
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
            sys.exit(f"{f.Name()} has no plain numbers: .png, or `at` for one place")
        data = cap.c.GetTextureData(t.resourceId, WHOLE)
        shape = (t.depth, t.height, t.width, f.compCount)
        order = "|" if f.compByteWidth == 1 else "<"
        head = f"{{'descr': '{order}{kind}{f.compByteWidth}', 'fortran_order': False, 'shape': {shape}, }}"
        head += " " * (-(len(head) + 11) % 64) + "\n"
        if len(data) != t.depth * t.height * t.width * f.compCount * f.compByteWidth:
            sys.exit(f"{about(t)}: {len(data)} bytes, not the whole texture")
        if t.depth == 1:  # OpenGL keeps a picture from its lowest row
            row = len(data) // t.height
            data = b"".join(data[i:i + row] for i in range(len(data) - row, -1, -row))
        with open(out, "wb") as o:
            o.write(b"\x93NUMPY\x01\x00" + struct.pack("<H", len(head)) + head.encode() + data)
    else:
        sys.exit("save to .png or .npy")
    print(f"{out}: {about(t)}" + (", [z, y, x, channel]" if out.endswith(".npy") else "") + (", its first layer" if t.arraysize > 1 else ""))


QUESTIONS = {"layers": (layers, (2, 3)), "at": (at, (3,)), "save": (save, (3,))}

if __name__ == "__main__":
    what, *args = json.loads(os.environ["RD_ARGS"])
    if what == "take":
        take(*args)
    elif what not in QUESTIONS or len(args) - 1 not in QUESTIONS[what][1]:
        sys.exit("layers <x> <y> [texture] | at <event> <x> <y> | save <event> <texture> <out>")
    else:
        QUESTIONS[what][0](Capture(args[0]), *args[1:])
