import java.nio.file.*;
import java.util.*;
import jdk.jfr.consumer.*;

/**
 * What the render and the server thread did during a probe of the dev client (tools/dev_client.sh probe … --profile):
 * {@code java tools/FrameProfile.java <recording.jfr> <frames.csv>}. The render thread's samples are split into frames over 50 ms and
 * the others: the long ones say what to cure. By our own innermost methods; what has none of ours is "game".
 * <p>
 * {@code java tools/FrameProfile.java <a.jfr> <a.csv> [<b.jfr> <b.csv> …] --until 900} (probe's {@code --until}): the render thread from the zero to that many ms, by every method of ours that
 * was on the stack, inclusive, ms a burst: its part of the samples times the window, the mean of all recordings given. With some hundred samples a burst one sample is several ms.
 */
class FrameProfile {
    public static void main(String[] a) throws Exception {
        int until = List.of(a).indexOf("--until");
        if (until > 0) {
            window(List.of(a).subList(0, until), Double.parseDouble(a[until + 1]));
            return;
        }
        List<String> lines = Files.readAllLines(Path.of(a[1]));
        long zero = Long.parseLong(lines.get(0).split(" ")[1]);
        TreeMap<Double, Double> frames = new TreeMap<>(); // start ms after zero, length
        double last = 0;
        for (String l : lines.subList(1, lines.size())) {
            String[] p = l.split(" ");
            double end = Double.parseDouble(p[0]) * 1000, ms = Double.parseDouble(p[1]);
            if (end > 0) frames.put(end - ms, ms);
            last = end;
        }
        Map<String, Map<String, Integer>> found = new TreeMap<>();
        try (RecordingFile f = new RecordingFile(Path.of(a[0]))) {
            while (f.hasMoreEvents()) {
                RecordedEvent e = f.readEvent();
                String type = e.getEventType().getName();
                if (!type.equals("jdk.ExecutionSample") && !type.equals("jdk.NativeMethodSample") || e.getStackTrace() == null) continue;
                RecordedThread t = e.getThread("sampledThread");
                double at = e.getStartTime().toEpochMilli() - zero;
                if (t == null || t.getJavaName() == null || at < 0 || at > last) continue;
                String who;
                if (t.getJavaName().equals("Server thread")) who = "server thread";
                else if (t.getJavaThreadId() == 1) { // renamed after the start: the recording may still say "main"
                    var frame = frames.floorEntry(at);
                    who = "render thread, frames " + (frame != null && frame.getValue() > 50 ? "over 50 ms" : "to 50 ms");
                } else continue;
                List<String> ours = new ArrayList<>();
                String top = null;
                for (RecordedFrame x : e.getStackTrace().getFrames()) {
                    String type0 = x.getMethod().getType().getName(), name = type0.substring(type0.lastIndexOf('.') + 1) + "." + x.getMethod().getName();
                    if (top == null) top = name;
                    if (type0.startsWith("ua.zentix") && !name.contains("lambda$") && ours.size() < 3) ours.add(name);
                }
                String what = ours.isEmpty() ? "game: " + top : String.join(" < ", ours) + (type.contains("Native") ? " [in " + top + "]" : "");
                found.computeIfAbsent(who, k -> new HashMap<>()).merge(what, 1, Integer::sum);
            }
        }
        if (found.isEmpty()) System.out.println("no samples between the zero and " + last / 1000 + " s");
        found.forEach((who, m) -> {
            int all = m.values().stream().mapToInt(Integer::intValue).sum();
            System.out.println(who + ": " + all + " samples");
            m.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(12)
                    .forEach(x -> System.out.printf(Locale.ROOT, "  %4.1f %%  %s%n", 100.0 * x.getValue() / all, x.getKey()));
        });
    }

    /** Inclusive, by our methods; {@code pairs}: recording, frames, and so on. */
    private static void window(List<String> pairs, double until) throws Exception {
        Map<String, Double> weight = new HashMap<>();
        double all = 0;
        int samples = 0, bursts = pairs.size() / 2;
        for (int k = 0; k < pairs.size(); k += 2) {
            long zero = Long.parseLong(Files.readAllLines(Path.of(pairs.get(k + 1))).get(0).split(" ")[1]);
            try (RecordingFile f = new RecordingFile(Path.of(pairs.get(k)))) {
                while (f.hasMoreEvents()) {
                    RecordedEvent e = f.readEvent();
                    boolean isNative = e.getEventType().getName().equals("jdk.NativeMethodSample");
                    if (!isNative && !e.getEventType().getName().equals("jdk.ExecutionSample") || e.getStackTrace() == null) continue;
                    RecordedThread t = e.getThread("sampledThread");
                    double at = e.getStartTime().toEpochMilli() - zero;
                    if (t == null || t.getJavaThreadId() != 1 || at < 0 || at > until) continue;
                    // native code is asked half as often (tools/dev_client.sh probe)
                    double w = isNative ? 2 : 1;
                    all += w;
                    samples++;
                    Set<String> on = new LinkedHashSet<>();
                    for (RecordedFrame x : e.getStackTrace().getFrames()) {
                        String type = x.getMethod().getType().getName(), name = x.getMethod().getName();
                        if (type.startsWith("ua.zentix") && !name.contains("lambda$")) on.add(type.substring(type.lastIndexOf('.') + 1) + "." + name);
                    }
                    if (on.isEmpty()) on.add("the game alone");
                    for (String m : on) weight.merge(m, w, Double::sum);
                }
            }
        }
        if (samples == 0) {
            System.out.println("no samples of the render thread between the zero and " + until + " ms");
            return;
        }
        System.out.printf(Locale.ROOT, "render thread, 0-%.0f ms, %d bursts, %d samples; inclusive, ms a burst (one sample is about %.1f)%n", until, bursts, samples, until / all);
        double total = all;
        weight.entrySet().stream().sorted((x, y) -> Double.compare(y.getValue(), x.getValue())).limit(40)
                .forEach(x -> System.out.printf(Locale.ROOT, "  %6.1f  %s%n", until * x.getValue() / total, x.getKey()));
    }
}
