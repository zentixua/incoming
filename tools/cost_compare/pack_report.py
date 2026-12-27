"""pack_report.py run…: windows of pack_run.sh's takes in $COST_OUT/pack-<run>: FPS, 1 % low, long frames, worst tick, the card's memory, hits.
Frames held up by a picture (the frame itself and the one after) are left out; a row holds the length of the frame before it. Ticks: those that ended in
the window; the bench names each over 50 ms. "-": no reading in the window (the card is asked every 5 s). 1 % low: FPS by the mean of the longest 1 % of frames."""
import csv, datetime, json, os, sys
O = os.environ.get("COST_OUT", "mod/run/partscost-out")
def run(d):
    ev = [json.loads(l) for l in open(d + "/stand-out/events.jsonl")]; fr = []; shot = "0"
    for r in csv.DictReader(open(d + "/stand-out/frames.csv")):
        held, shot = shot in ("1", "2"), r["shot"]
        if held: continue
        if r["prev_interval_ms"]: fr.append((float(r["t_ms"]), float(r["prev_interval_ms"]), float(r["cpu_ms"] or 0), float(r["gpu_ms"] or 0)))
    win = {}
    for e in ev:
        if e["type"] == "window": win.setdefault(e["name"], {})[e["edge"]] = e["t_ms"]
    s = next((e for e in ev if e["type"] == "srv"), None); mem = []
    for l in list(open(d + "/gpu.csv"))[1:] if s and os.path.exists(d + "/gpu.csv") else []:
        try:
            c = [x.strip() for x in l.split(",")]; t = datetime.datetime.strptime(c[0], "%Y/%m/%d %H:%M:%S.%f").timestamp() * 1000 - s["epoch_ms"] + s["t_ms"]
            mem.append((t, float(c[5].split()[0]), float(c[2].split()[0])))
        except (ValueError, IndexError): pass
    print("##", os.path.basename(d), "| done" if any(e["type"] == "done" for e in ev) else "| NOT FINISHED", "|", [e["type"] + ":" + str(e.get("name", e.get("salvo", e.get("step", "")))) for e in ev if "timeout" in e["type"] or e["type"] in ("limit", "late")],
          "| await", [(e["salvo"], e["why"], e["impacts"], e["expect"]) for e in ev if e["type"] == "await"], "| failed commands", sum(1 for e in ev if e["type"] == "cmd" and not e["ok"]))
    parts = []
    for n, w in win.items():
        if "end" not in w: continue
        b, e = w["begin"], w["end"]; parts.append((n, b, e))
        if e - b > 12000: parts += [(n + " 0-3 s", b, b + 3000), (n + " 3 s on", b + 3000, e)]
    for n, b, e in parts:
        f = [x for x in fr if b <= x[0] < e]
        if len(f) < 5: print(f"{n:16} no frames"); continue
        t = sorted((x[1] for x in f), reverse=True); k = max(1, len(t) // 100); m = [x for x in mem if b <= x[0] < e]
        ticks = [x["ms"] for x in ev if x["type"] == "tick" and b <= x["t_ms"] < e]; hits = [x for x in ev if x["type"] == "impact" and b - 1 <= x["t_ms"] < e]
        print(f"{n:16} FPS {1000*len(t)/sum(t):6.1f} | 1 % low {1000*k/sum(t[:k]):6.1f} | >33 {sum(x>33.3 for x in t):4} >50 {sum(x>50 for x in t):3} of {len(t):5} | worst {t[0]:5.0f} | cpu {sum(x[2] for x in f)/len(f):5.1f} gpu {sum(x[3] for x in f)/len(f):5.1f} | ticks over 50: {len(ticks)}{f", worst {max(ticks):.0f}" if ticks else ""} | card {f"{max(x[1] for x in m):.0f} MiB {sum(x[2] for x in m)/len(m):.0f} W" if m else "-"} | hits {len(hits)}")
for r in sys.argv[1:]: run(r if os.path.isdir(r + "/stand-out") else f"{O}/pack-{r}")
