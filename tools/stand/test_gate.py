"""Scene bench look gate, parsing and planning without the game: python3 -m unittest discover -s tools/stand -p 'test_*.py' (CI "Стенд сцен")."""
import json
import math
import os
import tempfile
import time
import unittest
from argparse import Namespace
from pathlib import Path
from unittest import mock

import client
import facing
import gate
import plan
import results
import stand
import target


def window(gpu50, thread95, fps=60.0, mspt=6.5):
    return {"fps": fps, "frames": 600, "gpu": {"p50": gpu50, "p95": gpu50 * 1.2}, "thread": {"p50": thread95 * 0.6, "p95": thread95},
            "cpu": {"p50": thread95, "p95": thread95 * 1.8}, "interval": {"p50": gpu50 * 1.1, "p95": gpu50 * 1.4}, "stages": {},
            "mspt": {"mean": mspt}}


def run(scale=1.0, first=40.0, growth=1.10, packs=("none", "complementary"), name="x", mspt=6.5):
    """Run: 16/40/100 windows × cameras, first strike, accumulation; scale is the frame-cost multiplier."""
    p = {}
    for pack in packs:
        ws = {}
        for n, base in (("16", 5.0), ("40", 8.0), ("100", 12.0)):
            for cam in ("outside", "edge", "inside"):
                ws[f"{n}/{cam}"] = window(base * scale, base * 0.5 * scale, mspt=mspt)
        p[pack] = {"windows": ws, "first": {"worst_ms": first}, "acc": {"growth": {"ratio": growth, "first_ms": 10, "last_ms": 10 * growth}},
                   "checks": [], "meta": {"gl": {"renderer": "RTX 4060", "version": "4.6 NVIDIA 615.78.08", "width": 2560, "height": 1600}}}
    return {"name": name, "label": "x", "context": {"driver": "615"}, "packs": p}


def pair(a1=1.0, a2=1.0, **kw):
    """Accepted pair: A1 and A2 (scale is the frame-cost multiplier)."""
    return [run(scale=a1, name="A1", **kw), run(scale=a2, name="A2", **kw)]


def set_gpu(r, v, pack="none", win="100/edge"):
    r["packs"][pack]["windows"][win]["gpu"]["p50"] = v
    return r


class Pair(unittest.TestCase):
    def test_same_version_passes(self):
        v = gate.compare(run(scale=1.03), pair(1.0, 0.98))
        self.assertTrue(v["pass"], v["fails"])
        self.assertEqual(v["state"], gate.PASS)

    def test_base_is_the_worse_accepted_run(self):
        a1, a2 = pair()
        set_gpu(a1, 10.0), set_gpu(a2, 11.0)                 # Baseline is the worse value, 11; 25 % tolerance allows up to 13,75
        row = next(r for r in gate.compare(set_gpu(run(), 13.7), [a1, a2])["rows"]
                   if r["window"] == "100/edge" and r["metric"] == "gpu.p50")
        self.assertAlmostEqual(row["base"], 11.0)
        self.assertEqual(row["tol"], gate.TOL)
        self.assertFalse(row["fail"])
        self.assertTrue(gate.compare(set_gpu(run(), 13.8), [a1, a2])["fails"])

    def test_tolerance(self):
        self.assertTrue(gate.compare(run(scale=1.24), pair())["pass"])
        self.assertFalse(gate.compare(run(scale=1.27), pair())["pass"])

    def test_same_jar_in_one_session_passes(self):
        # Acceptance 25.10, v3.7.0 against itself on the laptop: A1 / B / A2, GPU p50 and thread CPU p95, ms
        acc = {"none": {"100/outside": ((29.98, 31.89, 18.66), (20.91, 25.51, 23.12)),
                        "100/edge": ((26.73, 28.97, 33.25), (16.29, 18.40, 21.01)),
                        "100/inside": ((65.62, 63.59, 74.03), (18.76, 18.63, 19.08))},
               "none-2": {"100/outside": ((31.45, 19.09, 30.65), (23.13, 21.11, 21.58)),
                          "100/edge": ((28.16, 32.54, 25.06), (16.77, 18.49, 16.04)),
                          "100/inside": ((64.59, 65.99, 62.28), (19.76, 19.23, 21.08))},
               "complementary": {"100/outside": ((24.95, 25.33, 38.85), (20.86, 25.66, 24.70)),
                                 "100/edge": ((38.04, 37.91, 34.56), (19.10, 18.60, 22.44)),
                                 "100/inside": ((78.14, 82.47, 75.27), (18.72, 22.70, 20.59))},
               "photon": {"100/outside": ((45.95, 45.82, 29.42), (23.75, 24.65, 24.39)),
                          "100/edge": ((41.94, 38.13, 44.00), (20.94, 21.02, 23.32)),
                          "100/inside": ((83.48, 82.46, 88.21), (19.76, 23.08, 22.01))}}
        for pack, wins in acc.items():
            runs = [run(packs=("none",)) for _ in range(3)]
            for win, (gpu, thread) in wins.items():
                for r, g, t in zip(runs, gpu, thread):
                    r["packs"]["none"]["windows"][win]["gpu"]["p50"] = g
                    r["packs"]["none"]["windows"][win]["thread"]["p95"] = t
            v = gate.compare(runs[1], [runs[0], runs[2]])
            self.assertTrue(v["pass"], (pack, v["fails"]))
            # A several-fold regression (3.5.0, 3.7.0 against 3.4.1: from 2,6 times) on the same data fails
            for win in wins:
                runs[1]["packs"]["none"]["windows"][win]["gpu"]["p50"] *= 2.6
            self.assertFalse(gate.compare(runs[1], [runs[0], runs[2]])["pass"], pack)

    def test_drift_between_a1_and_a2_cancels(self):
        # GPU warmed throughout the session: A1 faster, A2 slower, candidate between them passes
        v = gate.compare(run(scale=1.08), pair(1.0, 1.09))
        self.assertTrue(v["pass"], v["fails"])

    def test_slower_at_100_fails(self):
        v = gate.compare(run(scale=1.3), pair())
        self.assertEqual(v["state"], gate.FAIL)
        self.assertTrue(any("100/" in f and "gpu.p50" in f for f in v["fails"]))
        self.assertTrue(any("100/" in f and "thread.p95" in f for f in v["fails"]))
        # Wall-clock Pre→Post and frame interval are reported but do not gate: they include driver waits and preemption by other jobs
        self.assertFalse(any("cpu.p95" in f or "interval.p95" in f for f in v["fails"]))
        self.assertTrue(any(r["metric"] == "cpu.p95" and not r["gated"] for r in v["rows"]))

    def test_regressions_like_3_7_0_fail(self):
        # 3.7.0 against 3.4.1: GPU p50 is 2,6–9,3 times higher (scene bench, 25.10)
        self.assertFalse(gate.compare(run(scale=2.6), pair(1.0, 1.08))["pass"])

    def test_exactly_at_tolerance_passes(self):
        # A1 = 8, A2 = 10 ms, candidate 12,5: exactly +25 % over the worse value passes (binary division may be slightly higher)
        (a1, a2), b = pair(), run()
        for win in ("100/outside", "100/edge", "100/inside"):
            for r, val in ((a1, 8.0), (a2, 10.0), (b, 12.5)):
                set_gpu(r, val, win=win)
        v = gate.compare(b, [a1, a2])
        self.assertEqual(v["state"], gate.PASS, v["fails"])
        set_gpu(b, 12.51, win="100/edge")
        self.assertEqual(gate.compare(b, [a1, a2])["state"], gate.FAIL)

    def test_wide_pair_judges_by_the_worse_run(self):
        # A1 1,0 and A2 1,4 (outside smoke alternately in/out of frame): up to 1,75 passes, above fails
        self.assertTrue(gate.compare(run(scale=1.7), pair(1.0, 1.4))["pass"])
        self.assertFalse(gate.compare(run(scale=1.8), pair(1.0, 1.4))["pass"])
        # A wide pair does not explain an invalid candidate run
        c = run()
        c["packs"]["none"]["checks"] = ["no done event"]
        self.assertEqual(gate.compare(c, pair(1.0, 1.4))["state"], gate.FAIL)
        c = run()
        del c["packs"]["none"]["windows"]["100/edge"]
        self.assertEqual(gate.compare(c, pair(1.0, 1.4))["state"], gate.FAIL)

    def test_wall_cpu_and_frame_interval_alone_do_not_fail(self):
        c = run()
        c["packs"]["none"]["windows"]["100/edge"]["interval"]["p95"] *= 1.5
        c["packs"]["none"]["windows"]["100/edge"]["cpu"]["p95"] *= 1.5
        self.assertTrue(gate.compare(c, pair())["pass"])

    def test_render_thread_cpu_regression_fails(self):
        c = run()
        c["packs"]["none"]["windows"]["100/edge"]["thread"]["p95"] *= 1.5     # GPU-bound frame, interval unchanged
        v = gate.compare(c, pair())
        self.assertEqual(len(v["fails"]), 1, v["fails"])
        self.assertIn("thread.p95", v["fails"][0])

    def test_slower_only_below_100_passes(self):
        c = run()
        for cam in ("outside", "edge", "inside"):
            c["packs"]["none"]["windows"][f"16/{cam}"] = window(50, 80)
        v = gate.compare(c, pair())
        self.assertTrue(v["pass"], v["fails"])
        self.assertTrue(any(r["window"] == "16/edge" and not r["gated"] for r in v["rows"]))

    def test_one_camera_one_pack_is_enough(self):
        c = run()
        c["packs"]["complementary"]["windows"]["100/inside"]["gpu"]["p50"] *= 1.3
        v = gate.compare(c, pair())
        self.assertEqual(len(v["fails"]), 1)
        self.assertIn("complementary 100/inside gpu.p50", v["fails"][0])
        self.assertEqual(v["packs"]["none"]["state"], gate.PASS)
        self.assertEqual(v["packs"]["complementary"]["state"], gate.FAIL)

    def test_candidate_without_gpu_numbers_fails(self):
        c = run()
        c["packs"]["none"]["windows"]["100/inside"]["gpu"] = None
        v = gate.compare(c, pair())
        self.assertFalse(v["pass"])
        self.assertIn("no number for candidate", v["fails"][0])

    def test_other_gpu_or_frame_size_fails(self):
        c = run()
        c["packs"]["none"]["meta"]["gl"]["height"] = 1572
        v = gate.compare(c, pair())
        self.assertFalse(v["pass"])
        self.assertIn("A1 captured differently from candidate: height 1572 versus 1600", v["fails"][0])

    def test_faster_passes(self):
        self.assertTrue(gate.compare(run(scale=0.5), pair())["pass"])

    def test_missing_gated_window_fails(self):
        c = run()
        del c["packs"]["none"]["windows"]["100/outside"]
        v = gate.compare(c, pair())
        self.assertFalse(v["pass"])
        self.assertIn("no window for candidate", v["fails"][0])
        a1, a2 = pair()
        del a2["packs"]["none"]["windows"]["100/outside"]
        self.assertIn("no window for accepted", gate.compare(run(), [a1, a2])["fails"][0])

    def test_missing_gated_number_at_the_accepted_fails(self):
        a1, a2 = pair()
        a1["packs"]["none"]["windows"]["100/edge"]["thread"] = None
        v = gate.compare(run(), [a1, a2])
        self.assertFalse(v["pass"])
        self.assertIn("no number for accepted", v["fails"][0])

    def test_first_strike_without_a_number_fails(self):
        c = run()
        c["packs"]["none"]["first"] = {"worst_ms": None}
        v = gate.compare(c, pair())
        self.assertFalse(v["pass"])
        self.assertIn("first strike: no number for candidate", v["fails"][0])

    def test_accumulation_without_a_number_fails(self):
        c = run()
        c["packs"]["none"]["acc"]["growth"] = None
        v = gate.compare(c, pair())
        self.assertFalse(v["pass"])
        self.assertIn("accumulation: no growth number for candidate", v["fails"][0])

    def test_scenes_outside_the_selection_are_not_judged(self):
        c, bs = run(), pair()
        for r in [c] + bs:
            del r["packs"]["none"]["first"], r["packs"]["none"]["acc"]
        self.assertTrue(gate.compare(c, bs)["pass"])

    def test_pack_without_baseline_is_noted(self):
        v = gate.compare(run(packs=("none", "photon")), pair())
        self.assertTrue(v["pass"])
        self.assertTrue(any("photon" in n for n in v["notes"]))

    def test_invalid_run_of_the_pair_fails(self):
        c = run()
        c["packs"]["none"]["checks"] = ["salvo 100: 40 hits out of 60 (timeout)"]
        self.assertFalse(gate.compare(c, pair())["pass"])
        a1, a2 = pair()
        a2["packs"]["none"]["checks"] = ["no done event"]
        v = gate.compare(run(), [a1, a2])
        self.assertIn("accepted run A2 is invalid", v["fails"][0])

    def test_one_accepted_run_is_noted(self):
        v = gate.compare(run(scale=1.05), [run()])
        self.assertTrue(v["pass"])
        self.assertTrue(any("once" in n for n in v["notes"]))

    def test_first_strike_needs_double_and_100_ms(self):
        self.assertTrue(gate.compare(run(first=90), pair(first=40))["pass"])     # Twice as high but under 100 ms
        self.assertTrue(gate.compare(run(first=150), pair(first=90))["pass"])    # Over 100 ms but less than twice as high
        v = gate.compare(run(first=250), pair(first=90))
        self.assertFalse(v["pass"])
        self.assertIn("first strike", v["fails"][0])

    def test_accumulation_growth_beyond_accepted_fails(self):
        self.assertTrue(gate.compare(run(growth=1.60), pair(growth=1.58))["pass"])  # Growing, but like the accepted version
        v = gate.compare(run(growth=1.80), pair(growth=1.10))
        self.assertFalse(v["pass"])
        self.assertIn("accumulation", v["fails"][0])


class Decide(unittest.TestCase):
    def test_second_pair_decides(self):
        bad, ok = gate.compare_pack("none", run(scale=1.3)["packs"]["none"], [x["packs"]["none"] for x in pair()]), \
            gate.compare_pack("none", run()["packs"]["none"], [x["packs"]["none"] for x in pair()])
        self.assertEqual(gate.decide([ok])["state"], gate.PASS)
        # Failure did not recur: pass; the first attempt stays in the report
        d = gate.decide([bad, ok])
        self.assertEqual(d["state"], gate.PASS)
        self.assertEqual(d["tries"], 2)
        self.assertEqual(d["earlier"][0]["state"], gate.FAIL)
        self.assertEqual(gate.decide([ok, bad])["state"], gate.FAIL)
        self.assertEqual(gate.decide([bad, bad])["state"], gate.FAIL)

    def test_summary(self):
        p, f = {"state": gate.PASS}, {"state": gate.FAIL}
        for x in (p, f):
            x.update(fails=[], rows=[], notes=[])
        self.assertEqual(gate.summary({"a": p, "b": f})["state"], gate.FAIL)
        self.assertTrue(gate.summary({"a": p})["pass"])


class Look(unittest.TestCase):
    def test_flags(self):
        c = {"none": {"100_edge": {"smoke": 0.40, "luma": 0.50}, "16_edge": {"smoke": 0.20, "luma": 0.50}}}
        b = {"none": {"100_edge": {"smoke": 0.20, "luma": 0.50}, "16_edge": {"smoke": 0.22, "luma": 0.40}}}
        f = gate.look_flags(c, [b])
        self.assertEqual(len(f), 2)
        self.assertIn("100_edge", f[0])
        self.assertIn("brightness", f[1])

    def test_flag_needs_both_base_runs(self):
        # 468, Photon 100-hit 0.2 s: A1 0,53, A2 0,83 smoky pixels, PR 0,82; accepted-run noise, not a PR change
        c = {"photon": {"100-hit_0.2s": {"smoke": 0.821, "luma": 0.683}}}
        a1 = {"photon": {"100-hit_0.2s": {"smoke": 0.531, "luma": 0.639}}}
        a2 = {"photon": {"100-hit_0.2s": {"smoke": 0.826, "luma": 0.677}}}
        self.assertEqual(gate.look_flags(c, [a1, a2]), [])
        # none: PR brighter than both (0,78 versus 0,61 / 0,61), a PR change
        c = {"none": {"100-hit_0.2s": {"smoke": 0.033, "luma": 0.780}}}
        a1 = {"none": {"100-hit_0.2s": {"smoke": 0.020, "luma": 0.608}}}
        a2 = {"none": {"100-hit_0.2s": {"smoke": 0.022, "luma": 0.607}}}
        f = gate.look_flags(c, [a1, a2])
        self.assertEqual(f, ["none 100-hit_0.2s: brightness 0.78 versus 0.61 / 0.61"])


# Window load without other jobs (results.host_in)
QUIET = {"samples": 4, "covered": 1.0, "gpu_covered": 1.0, "cpu_foreign_max": 0.3, "cpu_foreign": 0.2, "gpu_foreign": 0, "units": {}}


def host_sample(epoch, cpu_foreign=0.2, gpu_foreign=0, dt=5.0, profile="performance", units=None):
    """CPU sample (client.Host); gpu is only a summary for waiting for quiet, ignored by parsing."""
    return {"kind": "cpu", "epoch": epoch, "dt": dt, "phase": "run", "load1": 1.0, "cpu_total": cpu_foreign + 4, "cpu_own": 4.0,
            "cpu_foreign": cpu_foreign, "units": units or {}, "gpu": {"foreign_sm": gpu_foreign, "who": [], "temp": 70, "clock": 2500},
            "profile": profile}


def gpu_cycles(t0, t1, foreign_sm=0, own_sm=30):
    """Consecutive 1 s GPU cycles ending at t0 + 1 … t1 (client.PmonCycles): own_sm None means no measurement for our client."""
    return [{"kind": "gpu", "epoch": float(t), "dt": 1.0, "foreign_sm": foreign_sm, "who": [], "own_sm": own_sm}
            for t in range(int(t0) + 1, int(t1) + 1)]


class Results(unittest.TestCase):
    def test_percentile_like_numpy(self):
        self.assertEqual(results.percentile([1, 2, 3, 4], 50), 2.5)
        self.assertAlmostEqual(results.percentile(list(range(1, 101)), 95), 95.05)
        self.assertIsNone(results.percentile([], 50))

    def test_growth(self):
        bks = [{"t_s": 10 * i, "interval_mean": 10.0 if i < 6 else 15.0} for i in range(24)]
        g = results.growth(bks)
        self.assertAlmostEqual(g["ratio"], 1.5)
        self.assertIsNone(results.growth(bks[:6]))

    def analyze(self, host):
        with tempfile.TemporaryDirectory() as d:
            d = Path(d)
            rows = ["frame,t_ms,prev_interval_ms,cpu_ms,cpu_thread_ms,gpu_ms,prev_gpu_period_ms,shot,stages"]
            for i in range(200):          # 10 ms frames over 2 s; frame 50 takes a screenshot (it lasts 500 ms), 51 follows it
                shot = 1 if i == 50 else 2 if i == 51 else 0
                prev = 500.0 if i == 51 else 30.0 if i == 100 else 10.0    # Frame 99 lasts 30 ms, the worst in window 100/edge
                rows.append(f"{i},{1000 + 10 * i},{prev},4.0,3.0,8.0,10.0,{shot},after_level=1.5;after_level+=3.0;tail=0.5")
            (d / "frames.csv").write_text("\n".join(rows) + "\n")
            # Bench clock: 0 ms = wall-clock 1 000 000 s
            ev = [{"type": "gl", "t_ms": 900, "renderer": "x", "version": "4.6", "vendor": "n", "width": 2560, "height": 1600},
                  {"type": "window", "t_ms": 1000, "name": "100/edge", "edge": "begin"},
                  {"type": "window", "t_ms": 2000, "name": "100/edge", "edge": "end"},
                  {"type": "window", "t_ms": 2000, "name": "first", "edge": "begin"},
                  {"type": "window", "t_ms": 3000, "name": "first", "edge": "end"},
                  {"type": "srv", "t_ms": 1500, "mspt": 12.0, "game_time": 100, "projectiles": 0, "entities": 5, "epoch_ms": 1_000_001_500},
                  {"type": "probe", "t_ms": 1500, "name": "ua.zentix.incoming.client.fx.layer.FxLayer#describeTiming", "value": "layer 3 ms"},
                  {"type": "await", "t_ms": 900, "salvo": "100", "why": "all", "impacts": 100, "expect": 100, "took_s": 60},
                  {"type": "done", "t_ms": 3100, "frames": 200}]
            (d / "events.jsonl").write_text("\n".join(json.dumps(e) for e in ev) + "\n")
            if host is not None:
                (d / "host.jsonl").write_text("\n".join(json.dumps(s) for s in host) + "\n")
            return results.analyze(d, plan.load(), ["first", "100"])

    def test_analyze_cuts_windows_and_drops_shot_frames(self):
        r = self.analyze([host_sample(1_000_002.0, dt=2.0), host_sample(1_000_004.0, dt=2.0)] + gpu_cycles(1_000_000, 1_000_004))
        w = r["windows"]["100/edge"]
        self.assertEqual(w["frames"], 98)            # Frames 0–99 excluding screenshot and following frame
        # Frame 99 starts inside the window; its duration comes from frame 100 after the window; screenshot (500 ms) excluded
        self.assertEqual(w["interval"]["max"], 30.0)
        self.assertEqual(w["gpu"]["p50"], 8.0)
        self.assertEqual(w["thread"]["p95"], 3.0)
        self.assertEqual(w["cpu"]["p95"], 4.0)
        self.assertEqual(w["bound"], "cpu")          # GPU 8 ms of a 10 ms frame is less than 85 %
        self.assertEqual(w["stages"]["after_level+"]["mean"], 3.0)
        self.assertEqual(w["mspt"]["mean"], 12.0)
        self.assertEqual(w["probes"]["FxLayer.describeTiming"], "layer 3 ms")
        self.assertEqual(w["host"]["samples"], 1)    # Sample 1 000 000–1 000 002 s equals bench 0–2000 ms
        self.assertEqual(w["host"]["gpu_covered"], 1.0)
        # First strike: frame 99 started before impact (1990 ms) and spans it (to 2020 ms); its 30 ms is the worst frame
        self.assertEqual(r["first"]["worst_ms"], 30.0)
        # Plan windows are required: 100-hit, 100/outside and 100/inside were not captured
        self.assertEqual(r["checks"], ["window 100-hit: not captured", "window 100/outside: not captured", "window 100/inside: not captured"])

    def test_foreign_load_in_a_gated_window_is_reported_not_invalid(self):
        r = self.analyze([host_sample(1_000_002.0, cpu_foreign=3.1, dt=2.0, units={"incoming-job-gametest": 2.9}),
                          host_sample(1_000_004.0, dt=2.0)] + gpu_cycles(1_000_000, 1_000_004))
        # Load does not determine validity (the same-session pair protects against it); it is reported
        self.assertFalse(any("cores" in c for c in r["checks"]), r["checks"])
        load = [c for c in r["load"] if "100/edge" in c]
        self.assertEqual(len(load), 1, r["load"])
        self.assertIn("3.1 cores", load[0])
        self.assertIn("incoming-job-gametest", load[0])
        # Foreign GPU job: one cycle inside the window (between CPU samples), exposed by that cycle
        cycles = gpu_cycles(1_000_000, 1_000_004)
        cycles[1]["foreign_sm"] = 37
        r = self.analyze([host_sample(1_000_002.0, dt=2.0), host_sample(1_000_004.0, dt=2.0)] + cycles)
        self.assertTrue(any("100/edge" in c and "GPU used by foreign processes — 37" in c for c in r["load"]), r["load"])

    def test_desktop_background_on_the_gpu_passes_but_a_foreign_job_does_not(self):
        # Window 1–2 s, 0,2 s cycles: host desktop uses 11 % in every fifth cycle (run 25.10: up to 12 % while the
        # client renders), valid; a foreign job at 15 % throughout fails (mean), one cycle at 37 % fails (worst)
        def cycles(values):
            return [{"kind": "gpu", "epoch": 1_000_001.0 + 0.2 * (k + 1), "dt": 0.2, "foreign_sm": v, "who": [], "own_sm": 80}
                    for k, v in enumerate(values)]
        cpu = [host_sample(1_000_002.0, dt=2.0), host_sample(1_000_004.0, dt=2.0)] + gpu_cycles(1_000_000, 1_000_001) + gpu_cycles(1_000_002, 1_000_004)
        for values, bad in (([11, 0, 0, 0, 0], False), ([15] * 5, True), ([37, 0, 0, 0, 0], True)):
            r = self.analyze(cpu + cycles(values))
            load = [c for c in r["load"] if "100/edge" in c]
            self.assertEqual(bool(load), bad, (values, r["load"]))
            self.assertEqual(r["windows"]["100/edge"]["host"]["gpu_covered"], 1.0)

    def test_load_is_reported_in_the_first_strike_window_too(self):
        r = self.analyze([host_sample(1_000_002.0, dt=2.0), host_sample(1_000_004.0, cpu_foreign=7.0, dt=2.0)] + gpu_cycles(1_000_000, 1_000_004))
        self.assertTrue(any("window first" in c for c in r["load"]), r["load"])

    def test_first_strike_frame_longer_than_its_window_still_reports_the_load(self):
        # Frame 995–6995 ms covers the full first-strike window 1000–6000: no frame starts inside, but load is 7 cores
        with tempfile.TemporaryDirectory() as d:
            d = Path(d)
            rows = ["frame,t_ms,prev_interval_ms,cpu_ms,cpu_thread_ms,gpu_ms,prev_gpu_period_ms,shot,stages",
                    "0,985,10,4,3,8,10,0,", "1,995,10,4,3,8,10,0,", "2,6995,6000,4,3,8,10,0,"]
            (d / "frames.csv").write_text("\n".join(rows) + "\n")
            ev = [{"type": "window", "t_ms": 1000, "name": "first", "edge": "begin"}, {"type": "window", "t_ms": 6000, "name": "first", "edge": "end"},
                  {"type": "srv", "t_ms": 0, "mspt": 6.0, "game_time": 1, "projectiles": 0, "entities": 1, "epoch_ms": 0}]
            (d / "events.jsonl").write_text("\n".join(json.dumps(e) for e in ev) + "\n")
            host = [host_sample(7.0, cpu_foreign=7.0, dt=7.0)] + gpu_cycles(0, 7, foreign_sm=37)
            (d / "host.jsonl").write_text("\n".join(json.dumps(x) for x in host) + "\n")
            r = results.analyze(d, plan.load(), ["first"])
            self.assertEqual(r["first"]["worst_ms"], 6000.0)
            self.assertTrue(any("window first" in c and "cores" in c for c in r["load"]), r["load"])
            self.assertTrue(any("window first" in c and "37 % SM" in c for c in r["load"]), r["load"])

    def test_window_tail_without_samples_is_reported(self):
        # Last sample ends at 1,1 s of window 1–2 s: tail not recorded
        r = self.analyze([host_sample(1_000_001.1, dt=1.1)])
        self.assertTrue(any("100/edge: machine load coverage is 10%" in c for c in r["load"]), r["load"])

    def test_missing_gpu_telemetry_is_not_zero(self):
        # No cycles at all (nvidia-smi missing or failed): GPU summary in a CPU sample does not count as measurement
        r = self.analyze([host_sample(1_000_004.0, dt=4.0)])
        self.assertTrue(any("100/edge: foreign-process GPU coverage is 0%" in c for c in r["load"]), r["load"])
        # Cycles exist, but our rendering client has no number; the driver did not measure per process: foreign "-" is not zero
        r = self.analyze([host_sample(1_000_004.0, dt=4.0)] + gpu_cycles(1_000_000, 1_000_004, own_sm=None))
        self.assertTrue(any("100/edge: foreign-process GPU coverage is 0%" in c for c in r["load"]), r["load"])

    def test_cycles_after_the_client_exits_do_not_cover_its_window(self):
        # Window 1–2 s; client and foreign job exit at 1,5 s, final CPU sample at 4 s: its interval
        # covers the window tail (correct for accumulated CPU counters), but GPU cycles after exit have no
        # client number and do not measure the tail
        cycles = [{"kind": "gpu", "epoch": 1_000_001.5, "dt": 0.5, "foreign_sm": 40, "who": ["blender:40"], "own_sm": 30}]
        cycles += gpu_cycles(1_000_001.5, 1_000_004, own_sm=None)
        r = self.analyze([host_sample(1_000_001.0, dt=1.0), host_sample(1_000_004.0, dt=3.0)] + cycles)
        bad = [c for c in r["load"] if "100/edge" in c]
        self.assertTrue(any("foreign-process GPU coverage is 50%" in c for c in bad), bad)
        self.assertTrue(any("GPU used by foreign processes — 40" in c for c in bad), bad)

    def test_no_load_record_is_reported(self):
        r = self.analyze(None)
        self.assertEqual([c for c in r["load"] if "100/edge" in c], ["window 100/edge: no machine load record (host.jsonl)"])
        self.assertFalse(any("100/edge" in c for c in r["checks"]))

    def test_checks_catch_a_bad_run(self):
        ev = [{"type": "cmd", "t_ms": 1, "cmd": "incoming salvo drone 1 0 at 1000 0 from 800 346 via 1000 0", "tag": "100", "ok": False, "result": 0},
              {"type": "limit", "t_ms": 2, "step": 3},
              {"type": "salvo", "t_ms": 3, "id": "100", "expect": 100, "commands": 4},
              {"type": "salvo", "t_ms": 4, "id": "acc", "expect": 120, "commands": 12}]
        res = {"meta": {"done": None, "impacts": {"100": {"got": 40, "expect": 100, "why": "timeout", "took_s": 300}}},
               "windows": {"100/edge": {"frames": 5, "gpu": None, "thread": None, "host": QUIET}}}
        bad = results.checks(ev, res)
        # No done, timeout, command, salvo 100 incomplete, acc has no end, no GPU line, unmarked window, no
        # thread CPU and no frames
        self.assertEqual(len(bad), 9, bad)
        self.assertTrue(any("acc" in b for b in bad))


class Host(unittest.TestCase):
    def test_heavy_by_cpu_or_gpu(self):
        self.assertFalse(client.heavy(host_sample(0, cpu_foreign=0.4)))
        self.assertTrue(client.heavy(host_sample(0, cpu_foreign=1.6)))
        self.assertTrue(client.heavy(host_sample(0, gpu_foreign=37)))

    def test_alignment_by_wall_clock(self):
        ev = [{"type": "srv", "t_ms": 10_000.0, "epoch_ms": 5_010_000.0}]       # Bench 0 ms = wall-clock 5000 s
        h = results.host_in([host_sample(5015.0, cpu_foreign=2.0), host_sample(5025.0, cpu_foreign=0.0)], ev, 10_000, 20_000)
        self.assertEqual(h["samples"], 1)
        self.assertEqual(h["cpu_foreign"], 2.0)
        self.assertEqual(h["covered"], 0.5)                                 # Window 10–15 s is before the first sample
        h = results.host_in([host_sample(5015.0, cpu_foreign=2.0), host_sample(5020.0, cpu_foreign=0.0)], ev, 12_500, 17_500)
        self.assertEqual(h["samples"], 2)
        self.assertAlmostEqual(h["cpu_foreign"], 1.0)                       # Report overlap-weighted mean
        self.assertEqual(h["cpu_foreign_max"], 2.0)                         # Judge the worst sample
        self.assertEqual(h["covered"], 1.0)
        self.assertIsNone(results.host_in([], ev, 0, 1))

    def test_a_short_heavy_burst_is_not_averaged_away(self):
        # 5 s of foreign load on 3 cores and 15 s at 0,2: mean 0,9 is below threshold, but a job ran in the window
        ev = [{"type": "srv", "t_ms": 0.0, "epoch_ms": 0.0}]
        h = results.host_in([host_sample(5.0, cpu_foreign=3.0)] + [host_sample(5.0 * k, cpu_foreign=0.2) for k in (2, 3, 4)], ev, 0, 20_000)
        self.assertAlmostEqual(h["cpu_foreign"], 0.9)
        self.assertTrue(results.foreign(h))

    PMON = """#Date        Time         gpu         pid   type     sm    mem    enc    dec    jpg    ofa    command
#YYYYMMDD    HH:MM:SS     Idx           #    C/G      %      %      %      %      %      %    name
 20261025    09:09:20       0       2778   C+G      4      1      -      -      -      -    kwin_wayland
 20261025    09:09:20       0       2789   C+G      -      -      -      -      -      -    plasmashell
 20261025    09:09:20       0    1593256   C+G      -      -      0      0      -      -    kwin_wayland
 20261025    09:09:20       0    1593313   C+G     16      6      -      -      -      -    java
 20261025    09:09:21       0       2778   C+G      -      -      -      -      -      -    kwin_wayland
 20261025    09:09:21       0       2789   C+G      -      -      -      -      -      -    plasmashell
 20261025    09:09:21       0    1503885     G     37     11      -      -      -      -    java
 20261025    09:09:21       0    1593313   C+G      -      -      -      -      -      -    java
#Date        Time         gpu         pid   type     sm    mem    enc    dec    jpg    ofa    command
 20261025    09:09:23       0       2778   C+G      -      -      -      -      -      -    kwin_wayland
 20261025    09:09:23       0    1593313   C+G     30      7      -      -      -      -    java
 20261025    09:09:23       0       2778   C+G      2      1      -      -      -      -    kwin_wayland
 20261025    09:09:23       0    1593313   C+G     31      7      -      -      -      -    java
 20261025    09:09:25       0       2778   C+G      -      -      -      -      -      -    kwin_wayland
"""
    @staticmethod
    def mine(pid, name):
        """Our cgroup: client 1593313 (java) and its KWin 1593256 (client.Host.classify with a fake cgroup)."""
        h = client.Host.__new__(client.Host)
        h.own_pid = lambda p: p in ("1593313", "1593256")
        return h.classify(pid, name)

    def cycles(self, text, classify=None):
        p = client.PmonCycles(classify or self.mine)
        return [c for c in (p.feed(line) for line in text.splitlines()) if c is not None]

    def test_pmon_cycles(self):
        cs = self.cycles(self.PMON)
        # 4 complete cycles; the last (09:09:25) is incomplete, not a cycle
        self.assertEqual(len(cs), 4)
        t20 = time.mktime(time.strptime("20261025 09:09:20", "%Y%m%d %H:%M:%S")) + 0.5
        self.assertEqual([c["epoch"] - t20 for c in cs], [0, 1, 3, 3])
        # First cycle has its own duration; later ones extend to the previous cycle end (consecutive cycles); a missing
        # second (22) is also consecutive; two cycles in one second (repeated process), the second has its own duration
        self.assertEqual([c["dt"] for c in cs], [client.PMON_S, 1.0, 2.0, client.PMON_S])
        # "-" on idle foreign processes (compositor, plasmashell) means 0; our client and its KWin are not foreign
        self.assertEqual((cs[0]["foreign_sm"], cs[0]["own_sm"]), (4, 16))
        self.assertEqual(cs[0]["who"], ["kwin_wayland:4"])
        # Foreign client at 37 %, our client has no number: cycle unmeasured (parser decides), foreign 37 remains visible
        self.assertEqual((cs[1]["foreign_sm"], cs[1]["own_sm"]), (37, None))
        self.assertEqual((cs[3]["foreign_sm"], cs[3]["own_sm"]), (2, 31))

    def test_own_client_that_exits_before_its_cycle_closes_stays_own(self):
        # Client line arrived alive; by the next cycle line (closing this cycle), JVM exited and /proc is gone:
        # its 30 % is not foreign, and the cycle is measured (quiet over the full window)
        alive = {"1593313", "1593256"}
        h = client.Host.__new__(client.Host)
        h.own_pid = lambda pid: pid in alive
        p = client.PmonCycles(h.classify)
        out = []
        for t in range(20, 41):
            stamp = f" 20261025    09:09:{t:02d}       0"
            out += [p.feed(f"{stamp}       2778   C+G      -      -      -      -      -      -    kwin_wayland")]
            if t < 40:
                out += [p.feed(f"{stamp}    1593256   C+G      -      -      0      0      -      -    kwin_wayland"),
                        p.feed(f"{stamp}    1593313   C+G     30      7      -      -      -      -    java")]
            if t == 39:
                alive.clear()           # Client and its KWin exit immediately after their last line
        cs = [c for c in out if c is not None]
        self.assertEqual(len(cs), 20)
        self.assertEqual({(c["foreign_sm"], c["own_sm"]) for c in cs}, {(0, 30)})
        t0 = cs[0]["epoch"] - 1.0
        h_in = results.host_in([host_sample(t0 + 20, dt=20.0)] + cs, [{"type": "srv", "t_ms": 0.0, "epoch_ms": t0 * 1000}], 0, 20_000)
        self.assertEqual((h_in["gpu_covered"], h_in["gpu_foreign"]), (1.0, 0))
        self.assertEqual(results.foreign(h_in), [])

    def test_only_the_drawing_client_confirms_a_cycle(self):
        # JVM has "-", our KWin has a number (even zero): unmeasured; JVM entirely absent: also unmeasured
        dash = self.PMON.replace("1593313   C+G     16      6", "1593313   C+G      -      -").replace(
            "1593256   C+G      -      -      0      0", "1593256   C+G      2      0      0      0")
        cs = self.cycles(dash)
        self.assertIsNone(cs[0]["own_sm"])
        self.assertEqual(cs[0]["foreign_sm"], 4)          # Our KWin is not foreign
        no_jvm = "\n".join(line for line in dash.splitlines() if "1593313" not in line)
        self.assertTrue(all(c["own_sm"] is None for c in self.cycles(no_jvm)))

    def test_reused_pid_is_classified_again(self):
        # Foreign PID reused by our client after exit: (pid, name) differs, classify again
        seen = []

        def classify(pid, name):
            seen.append((pid, name))
            return client.CLIENT if name == "java" else client.FOREIGN
        text = """ 20261025    09:09:20       0       4242   C+G     50      1      -      -      -      -    blender
 20261025    09:09:21       0       4242   C+G     30      1      -      -      -      -    java
 20261025    09:09:22       0       4242   C+G     30      1      -      -      -      -    java
 20261025    09:09:23       0       4242   C+G     30      1      -      -      -      -    java
"""
        cs = self.cycles(text, classify)
        self.assertEqual([(c["foreign_sm"], c["own_sm"]) for c in cs], [(50, None), (0, 30), (0, 30)])
        self.assertEqual(seen, [("4242", "blender"), ("4242", "java")])

    def test_pmon_garbage_gives_no_cycles(self):
        self.assertEqual(self.cycles("NVIDIA-SMI has failed\n\n" + self.PMON.splitlines()[0]), [])

    def test_gpu_watch_end_to_end(self):
        # Collector with fake nvidia-smi (CI without GPU): cycles → window host_in; foreign job at 40 % in one cycle
        lines = self.PMON.splitlines()
        with tempfile.TemporaryDirectory() as d:
            fake = Path(d) / "nvidia-smi"
            fake.write_text("#!/bin/sh\ncat <<'EOF'\n" + "\n".join(lines[:10]) + "\n" + lines[2].replace("09:09:20", "09:09:22") + "\nEOF\n")
            fake.chmod(0o755)
            old = os.environ["PATH"]
            os.environ["PATH"] = d + os.pathsep + old
            try:
                w = client.GpuWatch(self.mine).start()
                w.thread.join(timeout=10)
                cs = w.stop()
            finally:
                os.environ["PATH"] = old
        self.assertEqual(len(cs), 2)
        t20 = cs[0]["epoch"]
        ev = [{"type": "srv", "t_ms": 0.0, "epoch_ms": (t20 - 1.0) * 1000}]       # Bench 0 ms is the first cycle start
        h = results.host_in([host_sample(t20 + 1.0, dt=2.0)] + cs, ev, 0, 2000)
        self.assertEqual(h["gpu_covered"], 0.5)        # Second cycle lacks our client number
        self.assertEqual(h["gpu_foreign"], 37)
        self.assertIsNone(client.GpuWatch(self.mine).stop() or None)


class Checks(unittest.TestCase):
    def test_power_profile_is_reported_in_every_verdict_window(self):
        # Profile changes only in first strike and the last accumulation minute, not in "100"
        scene, ev = self.acc_events()
        low = dict(QUIET, profiles=["low-power"])
        ok = dict(QUIET, profiles=["performance"])
        res = {"meta": {"done": {"x": 1}, "impacts": {}}, "windows": {"100/edge": {"frames": 500, "gpu": {"p50": 1}, "thread": {"p95": 1}, "host": ok}},
               "first": {"worst_ms": 30.0, "host": low},
               "acc": {"growth": {"ratio": 1.2}, "load": results.acc_load(ev, scene, 0, 240_000), "host": {"first": ok, "last": low}}}
        bad = [b for b in results.load_notes(res, scene, "performance") if "profile" in b]
        self.assertEqual(bad, ["window first: power profile low-power, initially performance",
                               "accumulation acc, last minute: power profile low-power, initially performance"])
        self.assertEqual([b for b in results.load_notes(res, scene) if "profile" in b], [])
        self.assertFalse(any("profile" in b for b in results.checks(ev + [{"type": "gl"}], res, (), scene)))

    def test_load_is_reported_in_the_accumulation_minutes(self):
        scene, ev = self.acc_events()
        quiet = QUIET
        busy = dict(quiet, cpu_foreign_max=7.0, units={"incoming-job-build": 6.8})
        res = {"meta": {"done": {"x": 1}, "impacts": {}}, "windows": {},
               "acc": {"growth": {"ratio": 1.2}, "load": results.acc_load(ev, scene, 0, 240_000), "host": {"first": quiet, "last": busy}}}
        bad = [b for b in results.load_notes(res, scene) if "cores" in b]
        self.assertEqual(len(bad), 1, bad)
        self.assertIn("last minute", bad[0])

    def acc_events(self, late_ms=100, after=0, first=30, last=30, cmds=120, ran_late_ms=0):
        """Accumulation: window 0–240 s, first hits in the first minute, last in the last, after beyond the window; a wave has 10
commands, five launchers with two rounds 1,5 s apart."""
        scene = next(s for s in plan.load()["scenes"] if s.get("waves"))
        ev = [{"type": "window", "t_ms": 0, "name": "acc", "edge": "begin"}, {"type": "window", "t_ms": 240_000, "name": "acc", "edge": "end"},
              {"type": "salvo", "t_ms": -10_000, "id": "acc", "expect": 120, "commands": 120}]

        def due(i):
            return 20_000 * (i // 10) + 1500 * (i % 10 // 5)
        # Server executes after sending; ran_late_ms: middle waves (4–7) executed later because the server stalled
        ev += [{"type": "cmd", "t_ms": due(i), "tag": "acc", "ok": True, "cmd": "c", "sent_ms": due(i) + late_ms,
                "ran_ms": due(i) + late_ms + 20 + (ran_late_ms if 40 <= i < 80 else 0), "due_ms": due(i)} for i in range(cmds)]
        times = [i * 2000 for i in range(first)] + [100_000 + i * 1000 for i in range(120 - first - last - after)] \
            + [180_000 + i * 1900 for i in range(last)] + [241_000 + i for i in range(after)]
        ev += [{"type": "impact", "t_ms": t, "salvo": "acc"} for t in times]
        return scene, ev

    def acc_checks(self, **kw):
        scene, ev = self.acc_events(**kw)
        res = {"meta": {"done": {"x": 1}, "impacts": {}}, "windows": {},
               "acc": {"growth": {"ratio": 1.2}, "load": results.acc_load(ev, scene, 0, 240_000)}}
        return [b for b in results.checks(ev + [{"type": "gl"}], res, (), scene) if "accumulation" in b]

    def test_planned_load_passes(self):
        self.assertEqual(self.acc_checks(), [])

    def test_waves_after_the_window_fail(self):
        bad = self.acc_checks(after=5)
        self.assertTrue(any("after window" in b for b in bad), bad)

    def test_waves_fired_in_a_burst_fail(self):
        bad = self.acc_checks(late_ms=6000)
        self.assertTrue(any("off schedule" in b for b in bad), bad)

    def test_waves_run_late_by_a_stalled_server_fail(self):
        # Client sent on time, stalled server executed middle waves a minute later; first and last minutes remain intact
        bad = self.acc_checks(ran_late_ms=60_000)
        self.assertEqual(len(bad), 1, bad)
        self.assertIn("off schedule", bad[0])

    def test_missing_wave_commands_fail(self):
        bad = self.acc_checks(cmds=100)
        self.assertTrue(any("wave commands 100 out of 120" in b for b in bad), bad)

    def test_thin_last_minute_fails(self):
        bad = self.acc_checks(last=15)
        self.assertTrue(any("last window minute 15" in b for b in bad), bad)

    def test_part_of_a_wave_across_the_minute_edge_passes(self):
        # Window starts on a late Shahed of wave 0: faster Shaheds of later waves hit before the slot boundary (v3.7.0: 35/25)
        self.assertEqual(self.acc_checks(first=35, last=25), [])
        self.assertTrue(self.acc_checks(first=41, last=19))

    def test_expected_windows_come_from_the_plan_the_run_was_shot_with(self):
        with tempfile.TemporaryDirectory() as t:
            d = raw_run(Path(t) / "r") / "none"
            ev = [json.loads(x) for x in (d / "events.jsonl").read_text().splitlines()]
            (d / "events.jsonl").write_text("\n".join(json.dumps(e) for e in ev if e.get("name") != "100-hit") + "\n")
            # Captured before 100-hit was added: required by current scenes, not by its own plan
            self.assertIn("window 100-hit: not captured", results.analyze(d, plan.load(), ["100"])["checks"])
            old = plan.build(plan.load(), ["100"])
            old["steps"] = [x for x in old["steps"] if x["do"] != "impact_window"]
            (d / "stand-plan.json").write_text(json.dumps(old))
            self.assertEqual(results.analyze(d, plan.load(), ["100"])["checks"], [])
            # Nearby launch salvo (without waiting for its end) also follows the run plan
            self.assertEqual(results.shot_plan(d, plan.load())[1], set())
            launch = plan.build(plan.load(), ["grad"])
            (d / "stand-plan.json").write_text(json.dumps(launch))
            self.assertEqual(results.shot_plan(d, plan.load()), (["grad/start", "grad/hang"], {"grad"}))

    def test_a_few_strikes_lost_in_the_air_are_fine(self):
        def bad(got, why="quiet", expect=100):
            res = {"meta": {"done": {"x": 1}, "impacts": {"100": {"got": got, "expect": expect, "why": why, "took_s": 30}}}, "windows": {}}
            return [b for b in results.checks([{"type": "gl"}], res) if "hits" in b]
        self.assertEqual(bad(95), [])
        self.assertEqual(bad(90), [])
        self.assertTrue(bad(89))
        self.assertTrue(bad(99, why="timeout"))
        self.assertTrue(bad(0, expect=1))

    def test_a_late_frame_after_the_salvo_makes_the_run_invalid(self):
        res = {"meta": {"done": {"x": 1}, "impacts": {}}, "windows": {}}
        late = {"type": "late", "salvo": "100", "s": 15, "late_s": 4.2}
        self.assertTrue(any("past deadline" in b for b in results.checks([{"type": "gl"}, late], res)))
        self.assertFalse(any("past deadline" in b for b in results.checks([{"type": "gl"}], res)))

    def test_camera_frame_is_checked_against_every_hit_of_the_run(self):
        res = {"meta": {"done": {"x": 1}, "impacts": {}}, "windows": {}}
        hits = [{"type": "impact", "salvo": "100", "t_ms": t} for t in (1000, 5000)]
        since = {"type": "since", "salvo": "100", "s": 15, "t_ms": 20_000}
        bad = lambda ev: [b for b in results.checks([{"type": "gl"}] + ev, res) if "late" in b]
        self.assertEqual(bad(hits + [since]), [])
        self.assertEqual(bad(hits + [dict(since, t_ms=22_000)]), [])          # +2 s still on time
        self.assertTrue(bad(hits + [dict(since, t_ms=22_500)]))              # Lateness not caught by Director
        # Later impact (off-world projectile after salvo ended by silence): frame closer to a fresh explosion
        self.assertTrue(bad(hits + [since, {"type": "impact", "salvo": "100", "t_ms": 30_000}]))
        self.assertTrue(bad([since]))

    def test_every_plan_window_is_required(self):
        ev = [{"type": "gl"}, {"type": "done"}, {"type": "window", "name": "100/edge", "edge": "begin", "t_ms": 1}]
        res = {"meta": {"done": {"x": 1}, "impacts": {}},
               "windows": {"100/outside": {"frames": 500, "gpu": {"p50": 1}, "thread": {"p95": 1}, "host": QUIET}}}
        bad = results.checks(ev, res, plan.windows(plan.load(), ["first", "100"]))
        self.assertIn("window 100/edge: no frames", bad)
        self.assertIn("window 100/inside: not captured", bad)
        self.assertIn("first strike: no number (no window or no frame overlapped it)", bad)

    def test_stalled_first_strike_is_a_number(self):
        # Frame starts before impact and lasts 6 s: no starts inside the 5 s window, but the worst frame is 6 s
        frames = [{"frame": 0, "t": 990.0, "shot": 0, "interval": 10.0}, {"frame": 1, "t": 1000.0 - 5, "shot": 0, "interval": 6000.0},
                  {"frame": 2, "t": 6995.0, "shot": 0, "interval": None}]
        fr = results.overlapping(frames, 1000, 6000)
        self.assertEqual([f["frame"] for f in fr], [1])


def raw_run(d, name="r", gpu=8.0, renderer="RTX 4060", done=True, label="v3.7.0", mspt=6.5, power="performance", pack="none", file=None,
            once=None):
    """Raw "100" subset data (default pack none): meta.json, <pack>/frames.csv, events.jsonl and host.jsonl
as written by the bench; once contains Iris {method: value} lines."""
    d = Path(d)
    (d / pack).mkdir(parents=True)
    rows = ["frame,t_ms,prev_interval_ms,cpu_ms,cpu_thread_ms,gpu_ms,prev_gpu_period_ms,shot,stages"]
    for i in range(700):
        rows.append(f"{i},{1000 + 10 * i},10.0,4.0,3.0,{gpu},10.0,0,after_level=1.0")
    (d / pack / "frames.csv").write_text("\n".join(rows) + "\n")
    ev = [{"type": "gl", "t_ms": 900, "renderer": renderer, "version": "4.6", "vendor": "n", "width": 2560, "height": 1600},
          {"type": "salvo", "t_ms": 950, "id": "100", "expect": 100, "commands": 100},
          {"type": "await", "t_ms": 990, "salvo": "100", "why": "all", "impacts": 100, "expect": 100, "took_s": 30}]
    ev += [{"type": "window", "t_ms": 1000, "name": "100-hit", "edge": "begin"}, {"type": "window", "t_ms": 3000, "name": "100-hit", "edge": "end"}]
    for k, cam in enumerate(("outside", "edge", "inside")):
        ev += [{"type": "window", "t_ms": 1000 + 2000 * k, "name": f"100/{cam}", "edge": "begin"},
               {"type": "window", "t_ms": 3000 + 2000 * k, "name": f"100/{cam}", "edge": "end"}]
    ev += [{"type": "srv", "t_ms": 1000.0 * t, "mspt": mspt, "game_time": t, "projectiles": 0, "entities": 5, "epoch_ms": 1_000_000.0 * 1000 + 1000.0 * t}
           for t in range(1, 8)]
    ev += [{"type": "once", "t_ms": 900, "name": f"net.irisshaders.iris.Iris#{k}", "value": v} for k, v in (once or {}).items()]
    if done:
        ev.append({"type": "done", "t_ms": 8100, "frames": 700})
    (d / pack / "events.jsonl").write_text("\n".join(json.dumps(e) for e in ev) + "\n")
    host = [host_sample(1_000_000.0 + t, dt=1.0, profile=power) for t in range(1, 9)] + gpu_cycles(1_000_000, 1_000_008)
    (d / pack / "host.jsonl").write_text("\n".join(json.dumps(x) for x in host) + "\n")
    ctx = {"stand": "s", "mods": {}, "packs": {pack: file or "none"}, "scenes": ["100"], "gpu": "g", "driver": "d", "size": "2560x1600", "java": "21",
           "kwin": "6.8", "power": "performance"}
    (d / "meta.json").write_text(json.dumps({"name": name, "label": label, "jar": {"file": "j", "sha256": "x", "spec": label},
                                             "context": ctx, "key": "k", "started": "t",
                                             "packs": {pack: {"exit": 0, "gpu_minutes": 1.0, "file": file}}}))
    return d


class Iris(unittest.TestCase):
    """Check pack activity by the Iris pipeline: its name persists even if shader compilation failed and vanilla renders."""

    def checks(self, once, file="photon-shader.zip", pack="photon"):
        with tempfile.TemporaryDirectory() as root:
            d = raw_run(Path(root) / "r", pack=pack, file=file, once=once)
            return stand.analyze(d, write=False)["packs"][pack]["checks"]

    def test_pack_that_draws_is_fine(self):
        self.assertEqual(self.checks({"getCurrentPackName": "photon-shader.zip", "isPackInUseQuick": "true"}), [])

    def test_fallback_to_vanilla_is_not_a_run(self):
        bad = self.checks({"getCurrentPackName": "photon-shader.zip", "isPackInUseQuick": "false"})
        self.assertIn("shader pack photon-shader.zip is not rendering (Iris pipeline is vanilla)", bad)

    def test_unconfirmed_pack_is_not_a_run(self):
        bad = self.checks({"getCurrentPackName": "photon-shader.zip"})
        self.assertTrue(any("not rendering" in x for x in bad), bad)

    def test_none_needs_no_pipeline(self):
        self.assertEqual(self.checks({"getCurrentPackName": "(off)", "isPackInUseQuick": "false"}, file=None, pack="none"), [])


class PairRuns(unittest.TestCase):
    """Rejudge the pair from raw directory data (stand.judge_pair), as stand.py gate, pr and report.py do."""

    def out(self, root, gpus, packs=("none",)):
        """Pair directory: pair.json and runs by role {directory: GPU p50}."""
        d = Path(root) / "p"
        d.mkdir()
        (d / "pair.json").write_text(json.dumps({"name": "p", "packs": list(packs), "cand": {"label": "PR 1"}, "base": {"label": "v3.7.0"}}))
        for name, gpu in gpus.items():
            raw_run(d / name, name, gpu=gpu)
        return d

    def test_pair_from_raw_data(self):
        with tempfile.TemporaryDirectory() as root:
            v = stand.judge_pair(self.out(root, {"A1": 8.0, "B": 8.3, "A2": 8.1}))
            self.assertEqual(v["state"], gate.PASS, v["fails"])
            self.assertEqual(v["packs"]["none"]["tries"], 1)
            self.assertTrue((Path(root) / "p" / "verdict.json").exists())

    def test_slower_candidate_fails(self):
        with tempfile.TemporaryDirectory() as root:
            v = stand.judge_pair(self.out(root, {"A1": 8.0, "B": 12.0, "A2": 8.1}))
            self.assertEqual(v["state"], gate.FAIL)
            self.assertTrue(any("gpu.p50" in f for f in v["fails"]))

    def test_second_pair_decides(self):
        with tempfile.TemporaryDirectory() as root:
            v = stand.judge_pair(self.out(root, {"A1": 8.0, "B": 12.0, "A2": 8.1, "A1-2": 8.0, "B-2": 8.2, "A2-2": 8.1}))
            self.assertEqual(v["state"], gate.PASS, v["fails"])
            self.assertEqual(v["packs"]["none"]["tries"], 2)
            self.assertEqual(v["packs"]["none"]["earlier"][0]["state"], gate.FAIL)

    def test_a_passing_first_pair_decides_like_play(self):
        # Second pair captured under an old rule (the first would pass the current rule) is excluded
        with tempfile.TemporaryDirectory() as root:
            v = stand.judge_pair(self.out(root, {"A1": 8.0, "B": 8.1, "A2": 8.0, "A1-2": 8.0, "B-2": 12.0, "A2-2": 8.1}))
            self.assertEqual(v["state"], gate.PASS, v["fails"])
            self.assertEqual(v["packs"]["none"]["tries"], 1)

    def test_every_shot_pair_counts(self):
        # --tries 3: first two pairs fail, third passes; the third decides
        with tempfile.TemporaryDirectory() as root:
            v = stand.judge_pair(self.out(root, {"A1": 8.0, "B": 12.0, "A2": 8.1, "A1-2": 8.0, "B-2": 12.0, "A2-2": 8.1,
                                                 "A1-3": 8.0, "B-3": 8.2, "A2-3": 8.1}))
            self.assertEqual(v["state"], gate.PASS, v["fails"])
            self.assertEqual(v["packs"]["none"]["tries"], 3)

    def test_incomplete_pair_fails(self):
        with tempfile.TemporaryDirectory() as root:
            v = stand.judge_pair(self.out(root, {"A1": 8.0, "B": 8.0}))
            self.assertEqual(v["state"], gate.FAIL)
            self.assertIn("not fully captured (A2)", v["fails"][0])

    def test_pack_never_shot_fails(self):
        with tempfile.TemporaryDirectory() as root:
            v = stand.judge_pair(self.out(root, {"A1": 8.0, "B": 8.0, "A2": 8.0}, packs=("none", "photon")))
            self.assertEqual(v["packs"]["photon"]["state"], gate.FAIL)
            self.assertIn("photon: pair not captured", v["fails"][0])

    def test_warmup_is_not_judged(self):
        with tempfile.TemporaryDirectory() as root:
            d = self.out(root, {"A1": 8.0, "B": 8.1, "A2": 8.0, "warmup": 30.0})
            self.assertNotIn("warmup", stand.pair_runs(d))
            self.assertTrue(stand.judge_pair(d)["pass"])

    def test_invalid_run_in_the_pair_fails(self):
        with tempfile.TemporaryDirectory() as root:
            d = self.out(root, {"A1": 8.0, "B": 8.0})
            raw_run(d / "A2", "A2", done=False)
            v = stand.judge_pair(d)
            self.assertEqual(v["state"], gate.FAIL)
            self.assertIn("no done event", v["fails"][0])

    def test_power_profile_changed_mid_run_is_reported(self):
        with tempfile.TemporaryDirectory() as root:
            d = raw_run(Path(root) / "r", power="low-power")
            r = stand.analyze(d, write=False)["packs"]["none"]
            self.assertTrue(any("power profile low-power" in c for c in r["load"]), r["load"])
            self.assertEqual(r["checks"], [])

    def test_report_shot_order_follows_the_plan(self):
        try:
            import report
        except ImportError:
            self.skipTest("Pillow missing (run report.py through uv)")
        # Scenes without cameras (nearby launch) also qualify: their frames are plan "shot" steps
        names = report.shot_order(plan.load(), None)
        self.assertIn("100-hit_0.2s", names)
        self.assertIn("grad_40s", names)
        self.assertIn("100_edge", names)

    def test_report_and_gate_share_one_verdict_path(self):
        # report.py gets its verdict from stand (judge_pair from raw data), not saved results.json
        src = (Path(__file__).parent / "report.py").read_text()
        self.assertIn("stand.judge_pair(", src)
        self.assertNotIn("results.json\").read_text", src)


class Pr(unittest.TestCase):
    def test_renamed_file_counts_by_both_names(self):
        rec = [{"filename": "mod/src/main/java/ua/zentix/incoming/util/Look.java",
                "previous_filename": "mod/src/main/java/ua/zentix/incoming/client/fx/Look.java"},
               {"filename": "docs/x.md", "previous_filename": None}]
        self.assertFalse(facing.player_facing([rec[0]["filename"]]))     # The new name alone would report "not needed"
        paths = stand.pr_paths(rec)
        self.assertEqual(len(paths), 3)
        self.assertTrue(facing.player_facing(paths))

    def test_rejudge_post_checks_the_shot_pair(self):
        # Pair captured as a subset (only none): --rejudge --post with the full command must not post status
        head = "ab" * 20
        with tempfile.TemporaryDirectory() as root:
            out = Path(root) / f"pr1-{head[:8]}"
            out.mkdir()
            ctx = {"scenes": ["100"], "size": stand.DEFAULT_SIZE}
            (out / "pair.json").write_text(json.dumps({"name": out.name, "packs": ["none"], "context": ctx, "cand": {}, "base": {}}))
            files = json.dumps({"filename": "mod/src/main/java/ua/zentix/incoming/client/fx/A.java", "previous_filename": None})
            gh = lambda *args, json_out=False: {"headRefOid": head, "url": "u", "number": 1} if json_out else files
            a = Namespace(number=1, post=True, rejudge=True, force=False, against="v3.7.0", packs=list(stand.PACKS), scenes=None,
                          size=stand.DEFAULT_SIZE)
            with mock.patch.object(stand, "OUT", Path(root)), mock.patch.object(stand, "gh", gh), \
                    mock.patch.object(stand, "post_status") as post, mock.patch.object(stand, "judge_pair") as judge:
                with self.assertRaises(SystemExit) as e:
                    stand.cmd_pr(a)
            self.assertIn("captured pair: none", str(e.exception))
            post.assert_not_called()
            judge.assert_not_called()

    def test_extra_scenes_may_post(self):
        # "100" plus a single strike: same verdict ("100" windows), status allowed; without "100", forbidden
        head = "cd" * 20
        files = json.dumps({"filename": "mod/src/main/java/ua/zentix/incoming/client/fx/A.java", "previous_filename": None})
        gh = lambda *args, json_out=False: {"headRefOid": head, "url": "u", "number": 1} if json_out else files
        with tempfile.TemporaryDirectory() as root:
            for sel, ok in ((["100", "one"], True), (["one"], False)):
                out = Path(root) / f"pr1-{head[:8]}"
                out.mkdir(exist_ok=True)
                (out / "pair.json").write_text(json.dumps({"name": out.name, "packs": list(stand.PACKS), "cand": {}, "base": {},
                                                           "context": {"scenes": sel, "size": stand.DEFAULT_SIZE}}))
                a = Namespace(number=1, post=True, rejudge=True, force=False, against="v3.7.0", packs=list(stand.PACKS), scenes=sel,
                              size=stand.DEFAULT_SIZE)
                with mock.patch.object(stand, "OUT", Path(root)), mock.patch.object(stand, "gh", gh), \
                        mock.patch.object(stand, "post_status"), \
                        mock.patch.object(stand, "judge_pair", side_effect=RuntimeError("judged")):
                    if ok:
                        with self.assertRaisesRegex(RuntimeError, "judged"):
                            stand.cmd_pr(a)
                    else:
                        with self.assertRaises(SystemExit):
                            stand.cmd_pr(a)

    def test_main_base_needs_a_jar(self):
        # main head after docs-only change: build succeeds but mod not built and no jar; retain previous baseline
        def gh(*args, json_out=False):
            if json_out:
                return [{"databaseId": 2, "headSha": "b" * 40}, {"databaseId": 1, "headSha": "a" * 40}]
            return {"repos/zentixua/incoming/actions/runs/2/artifacts": "", "repos/zentixua/incoming/actions/runs/1/artifacts": "incoming-jar\n"}[args[1]]
        with mock.patch.object(stand, "gh", gh), mock.patch.object(stand, "REPO", "zentixua/incoming"):
            self.assertEqual(stand.main_base(), ("ci:" + "a" * 40, "main@aaaaaaaa"))

    def test_player_facing_paths(self):
        self.assertEqual(facing.player_facing(["mod/src/main/java/ua/zentix/incoming/client/fx/A.java", "mod/src/main/resources/assets/incoming/x.png",
                                               "tools/bake_fx/a/b.py", "tools/stand/stand.py", "docs/guide/README.md",
                                               "mod/src/main/java/ua/zentix/incoming/strike/S.java"]),
                         ["mod/src/main/java/ua/zentix/incoming/client/fx/A.java", "mod/src/main/resources/assets/incoming/x.png", "tools/bake_fx/a/b.py"])

    def test_launch_is_in_the_stand_version(self):
        names = {str(f.relative_to(stand.ROOT)) for f in stand.stand_files()}
        for f in ("tools/stand/client.py", "tools/stand/build.gradle", "tools/stand/settings.gradle", "tools/stand/scenes.json",
                  "tools/stand/plan.py", "mod/gradlew", "mod/gradle/wrapper/gradle-wrapper.properties",
                  "tools/stand/src/main/resources/META-INF/accesstransformer.cfg", "mod/gradle/wrapper/gradle-wrapper.jar",
                  "tools/nested_kwin.sh", "tools/nested_kwin_bus.conf"):
            self.assertIn(f, names)
        self.assertNotIn("tools/stand/results.py", names)    # Parsing is not capture: accepted version is parsed again

    def test_java_of_the_launch_script(self):
        with tempfile.TemporaryDirectory() as d:
            jdk = Path(d) / "jdk"
            (jdk / "bin").mkdir(parents=True)
            (jdk / "release").write_text('JAVA_VERSION="21.0.7"\nIMPLEMENTOR="Eclipse Adoptium"\n')
            script = Path(d) / "client.sh"
            script.write_text(f"#!/usr/bin/env bash\ncd /x\nexec env 'A=b' '{jdk}/bin/java' '@args.txt' 'Main'\n")
            self.assertEqual(client.java_of(script), "21.0.7 Eclipse Adoptium")
            self.assertEqual(client.java_of(Path(d) / "none.sh"), "unknown")


def words(cmd):
    w = cmd.split()
    return {"n": int(w[3]), "spread": int(w[4]), "at": (float(w[6]), float(w[7])), "from": (float(w[9]), float(w[10])),
            "via": (float(w[12]), float(w[13]))}


class Plan(unittest.TestCase):
    def setUp(self):
        self.scenes = plan.load()
        self.p = plan.build(self.scenes)

    def salvos(self, p=None, launch=False):
        ids = plan.launch_ids(self.scenes)
        return [s for s in (p or self.p)["steps"] if s["do"] == "salvo" and (s["id"] in ids) == launch]

    def test_strikes_add_up_to_the_scene_totals(self):
        at_c = [s for s in self.salvos() if s["x"] == 1000.0]
        self.assertEqual([s["expect"] for s in at_c], [1, 15, 24, 60])
        self.assertEqual(sum(s["expect"] for s in at_c), 100)

    def test_one_command_per_strike_at_its_own_point_via_it(self):
        for s in self.salvos():
            self.assertEqual(len(s["cmds"]), s["expect"])
            self.assertEqual(len(s["delays"]), len(s["cmds"]))
            for c in s["cmds"]:
                w = words(c)
                self.assertEqual((w["n"], w["spread"]), (1, 0), c)
                self.assertEqual(w["via"], w["at"], c)

    def test_aim_points_fill_the_spread_disc_evenly_and_never_change(self):
        s = next(x for x in self.salvos() if x["id"] == "100")
        pts = [words(c)["at"] for c in s["cmds"]]
        r = [math.dist(p, (1000, 0)) for p in pts]
        self.assertLessEqual(max(r), 120.1)
        self.assertEqual(len(set(pts)), len(pts))
        self.assertAlmostEqual(sum(r) / len(r) / 120, 2 / 3, delta=0.03)    # Uniform by area: mean radius 2/3 R
        self.assertEqual(self.p, plan.build(self.scenes))                  # Identical for every run and version
        sel = next(x for x in self.salvos(plan.build(self.scenes, ["first", "one", "16", "40", "100"])) if x["id"] == "100")
        self.assertEqual(sel["cmds"], s["cmds"])                          # Same scene subset gives the same points

    def test_launch_points_and_cadence(self):
        gap = self.scenes["launch"]["gap_s"]
        for s in self.salvos():
            if s["id"] == "acc":
                continue
            launchers = min(s["expect"], len(self.scenes["launch"]["bearings"]))
            base = s["delays"][0]
            for i, c in enumerate(s["cmds"]):
                self.assertAlmostEqual(math.dist(words(c)["from"], (s["x"], s["z"])), 400, delta=0.2)
                self.assertAlmostEqual(s["delays"][i], base + (i // launchers) * gap)
            # Launches from one point at least gap apart: one launcher
            froms = [words(c)["from"] for c in s["cmds"]]
            for f in set(froms):
                ds = sorted(s["delays"][i] for i, x in enumerate(froms) if x == f)
                self.assertTrue(all(b - a >= gap - 1e-9 for a, b in zip(ds, ds[1:])), (s["id"], f, ds))

    def test_100_alone_still_lands_100(self):
        p = plan.build(self.scenes, ["100"])
        self.assertEqual(sum(s["expect"] for s in self.salvos(p)), 100)
        self.assertEqual(plan.windows(self.scenes, ["100"]), ["100-hit", "100/outside", "100/edge", "100/inside"])

    def test_100_impact_moment_window_from_the_first_hit_outside(self):
        steps = plan.build(self.scenes, ["100"])["steps"]
        i = next(i for i, s in enumerate(steps) if s["do"] == "impact_window")
        w = steps[i]
        self.assertEqual((w["name"], w["salvo"], w["n"], w["s"]), ("100-hit", "100", 10, 10))
        # Camera over ready terrain before salvo, without racing it (#471: server stalled at 50 ms/tick)
        self.assertEqual((steps[i - 2]["do"], steps[i - 1]["do"]), ("tp", "salvo"))
        self.assertEqual(steps[i - 2]["eye"], plan.camera(self.scenes, "outside", (1000.0, 0.0), 120)[0])
        self.assertEqual(steps[i + 1]["do"], "await")                     # While salvo still hits: "100/*" windows follow its end
        self.assertFalse(w["name"].startswith(gate.GATED))                # Excluded from the look gate

    def test_launch_close_ups(self):
        launches = self.salvos(launch=True)
        self.assertEqual([s["id"] for s in launches], ["grad", "missile", "shahed"])
        steps = self.p["steps"]
        for s in launches:
            i = steps.index(s)
            site = plan._site(self.scenes, next(x["site"] for x in self.scenes["scenes"] if x["id"] == s["id"]))
            eye, look = steps[i - 1]["eye"], steps[i - 1]["look"]
            # Camera 30 m beside the launcher, at eye height, looking at it
            self.assertAlmostEqual(math.dist((eye[0], eye[2]), site), 30)
            self.assertAlmostEqual(eye[1] - self.scenes["ground"], 1.6)
            self.assertEqual((look[0], look[2]), site)
            # Target far away and nearly across the view; impacts outside the frame
            target = (s["x"], s["z"])
            self.assertGreaterEqual(math.dist(target, site), 2000)
            view = (look[0] - eye[0], look[2] - eye[2])
            to_t = (target[0] - eye[0], target[1] - eye[2])
            cos = (view[0] * to_t[0] + view[1] * to_t[1]) / math.hypot(*view) / math.hypot(*to_t)
            self.assertLess(cos, math.cos(math.radians(80)))
            for c in s["cmds"]:
                self.assertIn(f"from {site[0]:g} {site[1]:g}", c)
            # Windows from command: 0–15 s and 30–40 s
            self.assertEqual([x["do"] for x in steps[i + 1:i + 8]], ["window", "shot", "wait", "wait", "window", "shot", "wait"])
            self.assertEqual((steps[i + 1]["name"], steps[i + 1]["s"]), (f"{s['id']}/start", 15))
            self.assertEqual(steps[i + 2]["name"], f"{s['id']}_15s")
            self.assertEqual(steps[i + 3]["s"] + steps[i + 4]["s"], 15)    # Second window starts 30 s after command
            self.assertEqual((steps[i + 5]["name"], steps[i + 5]["s"]), (f"{s['id']}/hang", 10))
            self.assertEqual(steps[i + 6]["name"], f"{s['id']}_40s")
            self.assertFalse(any(x["do"] == "await" and x["salvo"] == s["id"] for x in steps))
        grad, missile, shahed = launches
        self.assertEqual(grad["cmds"], ["incoming salvo rocket 12 0 at 2500 3000 from 0 3000"])
        self.assertEqual(missile["cmds"], ["incoming salvo missile 1 0 at 2500 6000 from 0 6000 via 2500 6000"])
        self.assertEqual(shahed["cmds"], ["incoming salvo drone 1 0 at 2500 9000 from 0 9000 via 2500 9000"] * 5)
        self.assertEqual(shahed["delays"], [0, 1.5, 3, 4.5, 6])
        # Last in the plan: their impacts do not enter other scenes windows
        others = [i for i, x in enumerate(steps) if x["do"] == "salvo" and x["id"] not in plan.launch_ids(self.scenes)]
        self.assertLess(max(others), steps.index(grad))
        # No wait for completion; validity does not require it either
        ev = [{"type": "gl"}, {"type": "salvo", "id": "grad"}]
        res = {"meta": {"done": {"x": 1}, "impacts": {}}, "windows": {}}
        self.assertFalse(any("grad" in b for b in results.checks(ev, res, (), None, plan.launch_ids(self.scenes))))
        self.assertTrue(any("grad" in b for b in results.checks(ev, res)))
        self.assertEqual(plan.windows(self.scenes, ["grad"]), ["grad/start", "grad/hang"])

    def test_camera_frames_at_fixed_times_after_the_last_hit(self):
        # Every run captures each camera frame/window the same time after the last salvo explosion (#466)
        sc = self.scenes
        for sid in ("16", "40", "100"):
            steps = plan.build(sc, [sid])["steps"]
            since = [(i, x) for i, x in enumerate(steps) if x["do"] == "since"]
            w = next(x for x in sc["scenes"] if x["id"] == sid)["window_s"]
            self.assertEqual([x["s"] for _, x in since],
                             [sc["since_last_s"] + k * (sc["after_shot_s"] + w + sc["tp_gap_s"]) for k in range(3)])
            for i, x in since:
                self.assertEqual(x["salvo"], sid)
                self.assertEqual([y["do"] for y in steps[i - 1:i + 4]], ["tp", "since", "shot", "wait", "window"])
        # First-camera deadline follows the salvo end by silence and camera move
        self.assertGreater(sc["since_last_s"], sc["quiet_s"] + sc["settle_s"])

    def test_gated_windows_are_20_s(self):
        ws = [s for s in self.p["steps"] if s["do"] == "window" and s["name"].startswith("100/")]
        self.assertEqual([w["s"] for w in ws], [20, 20, 20])

    def test_cameras(self):
        eye, look = plan.camera(self.scenes, "outside", (1000.0, 0.0), 120)
        self.assertEqual(eye, [800.0, 95, 0.0])
        eye, look = plan.camera(self.scenes, "edge", (1000.0, 0.0), 120)
        self.assertEqual(eye, [1000.0, 75, -120.0])
        eye, _ = plan.camera(self.scenes, "inside", (1000.0, 0.0), 120)
        self.assertEqual(eye, [1000.0, 69, 0.0])

    def test_waves(self):
        acc = next(s for s in self.salvos() if s["id"] == "acc")
        self.assertEqual(acc["expect"], 90)
        # Wave: 10 strikes from five launchers in two rounds, every 20 s for 3 minutes; each wave rotates its pattern
        self.assertEqual(acc["delays"], [20 * (i // 10) + 1.5 * (i % 10 // 5) for i in range(90)])
        waves = [tuple(words(c)["at"] for c in acc["cmds"][10 * k:10 * k + 10]) for k in range(9)]
        self.assertEqual(len(set(waves)), 9)

    def test_one_is_fired_with_first_but_later(self):
        steps = self.p["steps"]
        i = next(i for i, s in enumerate(steps) if s.get("id") == "first")
        self.assertEqual(steps[i + 1]["id"], "one")
        self.assertEqual(steps[i + 1]["delays"], [20])
        self.assertEqual(steps[i + 2]["do"], "impact_window")

    def test_client_keeps_drawing_after_the_last_window(self):
        # Tail: GPU cycle containing the last window end closes and reaches the bench while the client still renders
        for sel in (None, ["100"]):
            last = plan.build(self.scenes, sel)["steps"][-1]
            self.assertEqual(last, {"do": "wait", "s": self.scenes["end_tail_s"]})
        self.assertGreaterEqual(self.scenes["end_tail_s"], client.PMON_GAP_S)

    def test_far_teleport_waits_longer(self):
        tps = [s for s in self.p["steps"] if s["do"] == "tp"]
        self.assertEqual(tps[0]["settle_s"], self.scenes["settle_far_s"])
        self.assertEqual(tps[1]["settle_s"], self.scenes["settle_far_s"])    # F → C, 1 km
        self.assertEqual(tps[2]["settle_s"], self.scenes["settle_s"])

    def test_unknown_scene(self):
        with self.assertRaises(ValueError):
            plan.build(self.scenes, ["nope"])


class Nuke(unittest.TestCase):
    """Nuclear scenes: camera inside the dust 2.8 km from the first burst, bursts by host command, windows from the first burst."""

    def setUp(self):
        self.scenes = plan.load()

    def test_camera_inside_the_dust_and_bursts_by_host_command(self):
        steps = plan.build(self.scenes, ["nuke"])["steps"]
        tp = steps[0]
        self.assertEqual(tp["do"], "tp")
        gz = self.scenes["sites"]["N"]
        self.assertAlmostEqual(math.dist([tp["eye"][0], tp["eye"][2]], gz), 2800)
        self.assertEqual(tp["eye"][1], self.scenes["ground"] + 35)
        self.assertEqual([s["cmd"] for s in steps if s["do"] == "cmd"], [f"incoming nuke now at {gz[0]} 65 {gz[1]} 300 ground"])

    def test_windows_are_timed_from_the_first_burst(self):
        for sid in ("nuke", "nuke2"):
            steps = plan.build(self.scenes, [sid])["steps"]
            t, at, bursts = 0.0, {}, []
            for s in steps[1:]:
                if s["do"] == "cmd":
                    bursts.append(t)
                elif s["do"] == "wait":
                    t += s["s"]
                elif s["do"] == "window":
                    at[s["name"]] = (t, t + s["s"])
                    t += s["s"]
            self.assertEqual(bursts[0], 0.0)
            self.assertEqual(at[f"{sid}/show"], (2.0, 60.0))
            self.assertEqual(at[f"{sid}/entry"], (60.5, 119.5))     # the wall reaching the camera; nuke2's second burst
            self.assertEqual(at[f"{sid}/dust"], (120.0, 360.0))      # +2..+6 min inside the dust
        self.assertEqual(bursts, [0.0, 60.5])                         # the second burst after the first window and its frame
        # Every heavy moment is measured: the second burst opens `entry`, and only the frame at each end goes unmeasured
        self.assertEqual(bursts[1], at["nuke2/entry"][0])
        ws = sorted(at.values())
        for (a0, a1), (b0, b1) in zip(ws, ws[1:]):
            self.assertLessEqual(b0 - a1, self.scenes["after_shot_s"] + 1e-9)

    def test_a_burst_inside_a_window_is_refused(self):
        s = json.loads(json.dumps(self.scenes))
        next(x for x in s["scenes"] if x["id"] == "nuke2")["bursts"][1]["t_s"] = 30
        with self.assertRaisesRegex(ValueError, "inside an earlier window"):
            plan.build(s, ["nuke2"])

    def test_nuclear_scenes_come_last_and_are_planned_windows(self):
        ids = [s["id"] for s in self.scenes["scenes"]]
        self.assertEqual(ids[-2:], ["nuke", "nuke2"])
        self.assertEqual(plan.windows(self.scenes, ["nuke", "nuke2"]), ["nuke/show", "nuke/entry", "nuke/dust", "nuke2/show", "nuke2/entry", "nuke2/dust"])
        self.assertGreaterEqual(self.scenes["server_config"]["nuclear"]["max_yield"], 300)

    def test_pall_probe_is_read(self):
        self.assertIn("ua.zentix.incoming.client.fx.layer.PallPass#describe", self.scenes["probes"])


class Hitches(unittest.TestCase):
    """Window hitch and per-effect numbers (results.summarize)."""

    def frames(self, intervals, layer=3.0):
        out, t = [], 0.0
        for i, iv in enumerate(intervals):
            out.append({"frame": i, "t": t, "prev": None, "cpu": 1.0, "thread": 1.0, "gpu": 5.0, "shot": 0,
                        "stages": {"after_level+": layer}, "interval": iv})
            t += iv
        return out, t

    def test_slow_frames_and_1_percent_low(self):
        fr, end = self.frames([20.0] * 297 + [150.0, 101.0, 100.0])
        w = results.summarize(fr, [], 0, end)
        self.assertEqual(w["slow"]["count"], 2)                       # exactly 100 ms is not a hitch
        self.assertEqual(w["slow"]["worst_ms"], 150.0)
        self.assertAlmostEqual(w["low1_fps"], 1000 / results.percentile([f["interval"] for f in fr], 99))
        self.assertEqual(w["incoming_gpu"], 3.0)

    def test_pall_from_its_probe_lines(self):
        fr, end = self.frames([20.0] * 100)
        name = "ua.zentix.incoming.client.fx.layer.PallPass#describe"
        line = lambda ms: f"60 frames, 1280×800, detail 1/2 × 22 steps (step 8 of 8), gpu {ms} ms (longest {ms + 3}, budget 15.0; preparation 0.9)"
        ev = [{"type": "probe", "t_ms": 100.0, "name": name, "value": line(14.0)},
              {"type": "probe", "t_ms": 1100.0, "name": name, "value": line(18.0)},
              {"type": "probe", "t_ms": 1500.0, "name": name, "value": "off"},
              {"type": "probe", "t_ms": end + 10, "name": name, "value": line(90.0)}]
        p = results.summarize(fr, ev, 0, end)["pall"]
        self.assertEqual((p["n"], p["max"], p["off"]), (2, 18.0, 1))   # a second without the volume is counted, not 0 ms
        self.assertAlmostEqual(p["mean"], 16.0)
        self.assertIsNone(results.summarize(fr, ev[:0], 0, end)["pall"])  # an older version without the probe: no number

    def test_hitches_are_noted_in_the_pair_gate_not_judged(self):
        b = run()
        b["packs"]["none"]["windows"]["100/edge"]["slow"] = {"count": 3, "worst_ms": 420.0}
        v = gate.compare(b, pair())
        self.assertTrue(v["pass"], v["fails"])
        self.assertTrue(any("3 frames over 100 ms" in n for n in v["notes"]))


def tw(fps50=30.0, low1=25.0, slow=0, incoming=16.0, pall=14.0, peak=17.0):
    return {"interval": {"p50": 1000 / fps50}, "low1_fps": low1, "slow": {"count": slow, "worst_ms": 120.0 if slow else 40.0},
            "incoming_gpu": incoming, "pall": {"mean": pall, "max": peak, "n": 240}}


def target_run(**kw):
    ws = {n: tw(**kw) for n in ("nuke/show", "nuke/entry", "nuke/dust", "nuke2/show", "nuke2/entry", "nuke2/dust")}
    return {"packs": {p: {"windows": dict(ws), "checks": []} for p in ("photon", "none")}}


class Target(unittest.TestCase):
    """Performance target (target.py, target.json): the candidate's own numbers, no baseline."""

    def setUp(self):
        self.t = {"version": "t", "rows": [
            {"scene": "nuke-dust", "pack": "photon", "windows": ["nuke/dust", "nuke2/dust"], "fps_p50": 28, "fps_low1": 20, "slow": 0,
             "incoming_ms": 18, "pall_ms": 15, "pall_peak_ms": 20},
            {"scene": "nuke-show", "pack": "none", "windows": ["nuke/show"], "slow": 0, "pall_ms": 15}]}

    def test_holding_every_limit_passes(self):
        v = target.judge(self.t, [target_run()])
        self.assertTrue(v["pass"], v["fails"])
        self.assertEqual(len(v["rows"]), 2 * 6 + 2)

    def test_each_limit_fails_alone(self):
        for kw, word in (({"fps50": 27.0}, "fps_p50"), ({"low1": 19.0}, "fps_low1"), ({"slow": 1}, "slow"),
                         ({"incoming": 18.5}, "incoming_ms"), ({"pall": 21.0}, "pall_ms"), ({"peak": 25.0}, "pall_peak_ms")):
            v = target.judge(self.t, [target_run(**kw)])
            self.assertFalse(v["pass"], kw)
            self.assertTrue(any(word in f for f in v["fails"]), (kw, v["fails"]))

    def test_exactly_at_the_limit_passes(self):
        self.assertTrue(target.judge(self.t, [target_run(fps50=28.0, low1=20.0, incoming=18.0, pall=15.0, peak=20.0)])["pass"])

    def test_3_14_0_at_artems_spot_fails(self):
        # 28.11 repro, Photon, +190..+240 s: 23.4 fps, p50 43.6 ms, p99.5 63 ms, Incoming 26.8 ms, pall 24.6 ms
        v = target.judge(self.t, [target_run(fps50=1000 / 43.6, low1=1000 / 61, slow=1, incoming=26.8, pall=24.6, peak=28.9)])
        bad = {r["metric"] for r in v["rows"] if r["fail"]}
        self.assertTrue({"fps_p50", "fps_low1", "slow", "incoming_ms", "pall_ms", "pall_peak_ms"} <= bad)

    def test_missing_window_number_pack_or_invalid_run_fails(self):
        r = target_run()
        del r["packs"]["photon"]["windows"]["nuke2/dust"]
        self.assertTrue(any("nuke2/dust: no window" in f for f in target.judge(self.t, [r])["fails"]))
        r = target_run()
        r["packs"]["photon"]["windows"]["nuke/dust"]["pall"] = None      # a version without the pall probe
        self.assertTrue(any("pall_ms: no number" in f for f in target.judge(self.t, [r])["fails"]))
        r = target_run()
        del r["packs"]["none"]
        self.assertTrue(any("none: not captured" in f for f in target.judge(self.t, [r])["fails"]))
        r = target_run()
        r["packs"]["photon"]["checks"] = ["command failed: incoming nuke now at 0 65 -20000 300 ground"]
        self.assertFalse(target.judge(self.t, [r])["pass"])

    def test_a_second_capture_of_a_failed_pack_decides(self):
        bad = target_run()
        bad["packs"]["photon"] = target_run(pall=22.0)["packs"]["photon"]
        good = {"packs": {"photon": target_run()["packs"]["photon"]}}
        v = target.judge(self.t, [bad, good])
        self.assertTrue(v["pass"], v["fails"])
        self.assertEqual(v["packs"]["photon"]["tries"], 2)
        self.assertEqual(v["packs"]["photon"]["earlier"][0]["state"], target.FAIL)
        self.assertEqual(v["packs"]["none"]["tries"], 1)
        self.assertFalse(target.judge(self.t, [good, bad])["pass"])        # the later capture decides, either way

    def test_the_shipped_target_names_planned_windows_and_reasons(self):
        t, scenes = target.load(), plan.load()
        planned = set(plan.windows(scenes))
        for row in t["rows"]:
            self.assertIn(row["pack"], stand.PACKS)
            self.assertIn(row["pack"], t["tiers"])
            self.assertTrue(set(row["windows"]) <= planned, row["windows"])
            self.assertTrue(row.get("why"), row["scene"])
            self.assertEqual(row.get("slow"), 0, row["scene"])              # no hitch after warm-up, in every scene
        self.assertTrue(set(target.scenes_of(t)) <= {s["id"] for s in scenes["scenes"]})
        self.assertNotIn("first", target.scenes_of(t))                       # the first strike's shader compilation is warm-up

    def test_a_1_percent_floor_is_derived_from_the_median_floor(self):
        # A 1 % low floor is a frame-rate floor's frame times the measured p99 spread of that moment (low1_spread:
        # x1.39 steady, x1.72 at a salvo's landing), never closer to the median; 5 % covers deriving it from the frame
        # behind the median floor (nuclear rows). A floor set from a p95 failed a candidate twice as smooth as 3.14.0.
        for row in target.load()["rows"]:
            if "fps_p50" in row and "fps_low1" in row:
                self.assertIn("low1_spread", row, row["scene"])
                self.assertLessEqual(row["fps_low1"], row["fps_p50"] / row["low1_spread"] * 1.05, row["scene"] + " " + row["pack"])
        old = {"fps_p50": 28, "fps_low1": 20, "low1_spread": 1.72}             # the p95-based 100-hit floor
        self.assertGreater(old["fps_low1"], old["fps_p50"] / old["low1_spread"] * 1.05)


class PallOff(unittest.TestCase):
    """A window whose nuclear volume is not drawn (the GPU watchdog turned it off) fails, never counts as fast."""

    def ev(self, t, v):
        return {"type": "probe", "t_ms": t, "name": "ua.zentix.incoming.client.fx.layer.PallPass#describe", "value": v}

    def test_watchdog_off_is_counted_not_zero(self):
        p = results.pall([self.ev(0, "3 frames, x; gpu 12.00 ms (longest 13.00"), self.ev(1000, "off by the GPU watchdog"),
                          self.ev(2000, "off by the GPU watchdog")], 0, 5000)
        self.assertEqual((p["mean"], p["n"], p["off"]), (12.0, 1, 2))
        p = results.pall([self.ev(0, "off by the GPU watchdog")], 0, 5000)
        self.assertIsNone(p["mean"])

    def test_target_fails_a_window_without_the_volume(self):
        tg = {"version": "t", "rows": [{"scene": "s", "pack": "photon", "windows": ["nuke/dust"], "pall_ms": 15, "slow": 0}]}
        r = target_run()
        r["packs"]["photon"]["windows"]["nuke/dust"]["pall"] = {"mean": None, "max": None, "n": 0, "off": 240,
                                                                "off_why": ["off by the GPU watchdog"]}
        v = target.judge(tg, [r])
        self.assertFalse(v["pass"])
        self.assertTrue(any("not drawn in 240 s" in f for f in v["fails"]))


class Release(unittest.TestCase):
    def test_post_needs_a_commit(self):
        with self.assertRaisesRegex(SystemExit, "ci:<SHA>"):
            stand.cmd_release(Namespace(jar="v3.14.0", post=True, rejudge=False, name=None, label=None))

    def test_failed_pack_is_captured_once_more_and_status_follows_the_last(self):
        posted, calls = [], []
        tg = {"version": "t", "rows": [{"scene": "s", "pack": "photon", "windows": ["nuke/dust"], "pall_ms": 15},
                                       {"scene": "s", "pack": "none", "windows": ["nuke/dust"], "pall_ms": 15}]}
        first = target_run()
        first["packs"]["photon"] = target_run(pall=22.0)["packs"]["photon"]
        second = {"packs": {"photon": target_run()["packs"]["photon"]}}
        with tempfile.TemporaryDirectory() as d:
            out = Path(d)

            def fake_run(args):
                calls.append(args)
                name = args[1]
                (out / name).mkdir(parents=True, exist_ok=True)
                (out / name / "meta.json").write_text("{}")
                return Namespace(returncode=0)

            def fake_analyze(path, write=True):
                r = second if Path(path).name.endswith("-2") else first
                return dict(r, jar={"label": "x"})
            with mock.patch.object(stand, "OUT", out), mock.patch.object(stand.subprocess, "run", fake_run), \
                    mock.patch.object(stand, "analyze", fake_analyze), mock.patch.object(stand, "gh", lambda *a, **k: "f" * 40), \
                    mock.patch.object(stand, "post_status", lambda *a: posted.append(a)), \
                    mock.patch.object(target, "load", lambda: tg):
                code = stand.cmd_release(Namespace(jar="ci:abc", post=True, rejudge=False, name="rel", label=None))
            self.assertEqual(code, 0)
            self.assertEqual(len(calls), 2)
            # Only the packs that missed are captured again
            self.assertEqual(calls[0][calls[0].index("--packs") + 1], "photon,none")
            self.assertEqual(calls[1][calls[1].index("--packs") + 1], "photon")
            self.assertEqual(posted[0][1], "pending")
            self.assertEqual(posted[-1][1], "success")
            self.assertEqual(posted[-1][-1], stand.TARGET_STATUS)
            self.assertTrue((out / "rel" / "target-verdict.json").exists())
            # Warm-up first: the session's first strike compiles shaders outside every judged window
            self.assertEqual(calls[0][calls[0].index("--scenes") + 1].split(",")[0], "first")

    def test_a_stale_second_capture_never_decides(self):
        tg = {"version": "t", "rows": [{"scene": "s", "pack": "photon", "windows": ["nuke/dust"], "pall_ms": 15}]}
        posted = []
        with tempfile.TemporaryDirectory() as d:
            out = Path(d)
            (out / "rel-2").mkdir()
            (out / "rel-2" / "meta.json").write_text("{}")        # left by an earlier run on the same commit
            seen = []

            def fake_run(args):
                seen.append(args[1])
                (out / args[1]).mkdir(parents=True, exist_ok=True)
                (out / args[1] / "meta.json").write_text("{}")
                return Namespace(returncode=0)

            def fake_analyze(path, write=True):
                bad = target_run(pall=22.0)
                return dict(bad if Path(path).name == "rel" or len(seen) > 1 else target_run(), jar={"label": "x"})
            with mock.patch.object(stand, "OUT", out), mock.patch.object(stand.subprocess, "run", fake_run), \
                    mock.patch.object(stand, "analyze", fake_analyze), mock.patch.object(stand, "gh", lambda *a, **k: "f" * 40), \
                    mock.patch.object(stand, "post_status", lambda *a: posted.append(a)), \
                    mock.patch.object(target, "load", lambda: tg):
                code = stand.cmd_release(Namespace(jar="ci:abc", post=True, rejudge=False, name="rel", label=None))
            self.assertEqual(seen, ["rel", "rel-2"])                   # the miss is captured again, not decided by the old one
            self.assertEqual(code, 1)
            self.assertEqual(posted[-1][1], "failure")

    def test_an_aborted_run_does_not_leave_the_status_pending(self):
        tg = {"version": "t", "rows": [{"scene": "s", "pack": "photon", "windows": ["nuke/dust"], "pall_ms": 15}]}
        posted = []
        with tempfile.TemporaryDirectory() as d, mock.patch.object(stand, "OUT", Path(d)), \
                mock.patch.object(stand.subprocess, "run", lambda args: Namespace(returncode=0)), \
                mock.patch.object(stand, "gh", lambda *a, **k: "f" * 40), \
                mock.patch.object(stand, "post_status", lambda *a: posted.append(a)), mock.patch.object(target, "load", lambda: tg):
            with self.assertRaisesRegex(SystemExit, "nothing captured"):
                stand.cmd_release(Namespace(jar="ci:abc", post=True, rejudge=False, name="rel", label=None))
        self.assertEqual([p[1] for p in posted], ["pending", "error"])


if __name__ == "__main__":
    unittest.main()
