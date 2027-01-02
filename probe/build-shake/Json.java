package ua.zentix.destruction.law;
import java.util.*;
import java.util.stream.*;
/** The real cases of wind, shakes and standing pressure as exam/stirs.json: plans, what comes, bands. */
final class Json {
    static char c(Stuff s) { return s == Stuffs.BOARDS ? 'b' : s == Stuffs.LOG ? 'l' : s == Stuffs.BRICK ? 'k' : s == Stuffs.MASONRY ? 's' : s == Stuffs.CONCRETE ? 'c' : s == Stuffs.GLASS ? 'g' : s == Stuffs.LEAVES ? 'v' : s.name().equals("rock") ? 'r' : bad(s); }
    static char bad(Stuff s) { throw new IllegalStateException(s.name()); }
    public static void main(String[] a) {
        List<String> plans = new ArrayList<>(), cases = new ArrayList<>();
        Map<String, String> known = new LinkedHashMap<>();
        for (Real.Case q : java.util.stream.Stream.concat(Real.cases().stream(), Real.again().stream()).toList()) {
            if (q.event() instanceof Real.Take || q.event() instanceof Real.Gift) continue;
            List<int[]> at = Real.blocks(q.town());
            int[] lo = {999, 999, 999}, hi = {-999, -999, -999};
            for (int[] p : at) for (int k = 0; k < 3; k++) { lo[k] = Math.min(lo[k], p[k]); hi[k] = Math.max(hi[k], p[k]); }
            StringBuilder rows = new StringBuilder();
            List<int[]> order = new ArrayList<>();
            char was = 0; int n = 0;
            for (int y = lo[1]; y <= hi[1]; y++) for (int z = lo[2]; z <= hi[2]; z++) for (int x = lo[0]; x <= hi[0]; x++) {
                int fx = x, fy = y, fz = z;
                Stuff s = q.town().at(x, y, z);
                boolean is = s.form() != Stuff.Form.VOID;
                if (is) order.add(new int[]{x, y, z});
                char c = is ? c(s) : '.';
                if (c != was) { if (n > 0) rows.append(n > 1 ? "" + n : "").append(was); was = c; n = 0; }
                n++;
            }
            rows.append(n > 1 ? "" + n : "").append(was);
            String id = "r" + q.id().replace("'", "x").replace(" s", "").replace(" 0.", "-"), plan = Arrays.toString(lo) + Arrays.toString(hi) + rows, name = known.get(plan);
            if (name == null) { known.put(plan, name = id); plans.add(String.format("\"%s\":{\"from\":%s,\"to\":%s,\"rows\":\"%s\"}", id, Arrays.toString(lo), Arrays.toString(hi), rows)); }
            String does = switch (q.event()) {
                case Real.Wind w -> "\"wind\":" + w.speed() + ",\"way\":" + w.way();
                case Real.Shake w -> "\"shake\":" + w.g() + ",\"way\":" + w.way();
                case Real.Air w -> "\"press\":" + Arrays.deepToString(w.boxes()) + ",\"pa\":" + Arrays.toString(w.pa()) + ",\"seconds\":" + w.seconds();
                default -> throw new IllegalStateException();
            };
            StringBuilder bands = new StringBuilder();
            for (Real.Band b : q.bands()) {
                StringBuilder mask = new StringBuilder(); boolean on = false; int m = 0;
                for (int[] p : order) { boolean in = b.where().test(p) && b.what().test(q.town().at(p[0], p[1], p[2])); if (in != on) { mask.append(m).append(' '); on = in; m = 0; } m++; }
                mask.append(m);
                bands.append(bands.length() > 0 ? "," : "").append(String.format(Locale.ROOT, "{\"of\":\"%s\",\"mask\":\"%s\",\"low\":%s,\"high\":%s}", b.of(), mask, b.low(), b.high()));
            }
            cases.add(String.format("{\"id\":\"%s\",\"name\":\"%s\",\"plan\":\"%s\",%s,\"bands\":[%s]}", id, q.name(), name, does, bands));
        }
        System.out.println("{\"plans\":{\n" + String.join(",\n", plans) + "},\n\"cases\":[\n" + String.join(",\n", cases) + "]}");
    }
}
