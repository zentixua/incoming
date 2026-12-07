# usage: jfr print --events jdk.ObjectAllocationSample --stack-depth 40 X.jfr | python3 jfralloc.py name=HH:MM:SS-HH:MM:SS ...
# Sums sampled allocation weight per window by thread, by object class and by first frame of a mod or vanilla package.
import sys, re, collections
W = []
for a in sys.argv[1:]:
    n, r = a.split("="); s, e = r.split("-"); W.append((n, s, e))
tot = collections.Counter(); byth = collections.defaultdict(collections.Counter); bycls = collections.defaultdict(collections.Counter); bysite = collections.defaultdict(collections.Counter)
cur = th = cls = None; w = 0; stack = []; inst = False
SKIP = ("java.", "jdk.", "sun.", "it.unimi", "com.google", "com.mojang.serialization", "io.netty")
def flush():
    if cur is None: return
    for n, s, e in W:
        if s <= cur < e:
            tot[n] += w; byth[n][th] += w; bycls[n][cls] += w
            site = next((re.sub(r"\(.*", "", f).split("/")[-1] for f in stack if not re.sub(r"^[A-Z \-]+/[^/]*/", "", f).startswith(SKIP)), "?")
            bysite[n][site] += w
for l in sys.stdin:
    l = l.strip()
    if l.startswith("jdk.ObjectAllocationSample"): cur = th = cls = None; w = 0; stack = []; inst = False
    elif l.startswith("startTime ="): cur = l.split("=")[1].strip()[:8]
    elif l.startswith("eventThread ="): m = re.search(r"\"(.*?)\"", l); th = m.group(1) if m else None
    elif l.startswith("objectClass ="): cls = l.split("=", 1)[1].strip().split(" ")[0]
    elif l.startswith("weight ="):
        v = l.split("=")[1].strip(); num = float(re.sub(r"[^0-9.]", "", v) or 0); mul = {"kB": 1e3, "MB": 1e6, "GB": 1e9, "bytes": 1}.get(v.split()[-1], 1); w = num * mul
    elif l.startswith("stackTrace = ["): inst = True
    elif inst and l == "]": inst = False
    elif inst and l and l != "...": stack.append(l)
    elif l == "}": flush(); cur = None
for n, s, e in W:
    secs = max(1, (int(e[:2])*3600+int(e[3:5])*60+int(e[6:8])) - (int(s[:2])*3600+int(s[3:5])*60+int(s[6:8])))
    print(f"== {n} {s}-{e} UTC: sampled allocation {tot[n]/1e9:.1f} GB ({tot[n]/1e6/secs:.0f} MB/s)")
    print("   threads:", "; ".join(f"{t} {v/1e9:.2f} GB" for t, v in byth[n].most_common(6)))
    print("   classes:", "; ".join(f"{c} {v/1e9:.2f}" for c, v in bycls[n].most_common(6)))
    for c, v in bysite[n].most_common(12): print(f"     {v/1e9:6.2f} GB {100*v/max(1,tot[n]):5.1f}% {c[:150]}")
