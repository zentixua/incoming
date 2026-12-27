import java.nio.file.*;
import java.util.*;
import jdk.jfr.consumer.*;

/**
 * What the render and the server thread did during a probe of the dev client (tools/dev_client.sh probe … --profile):
 * {@code java tools/FrameProfile.java <recording.jfr> <frames.csv>}. The render thread's samples are split into frames over 50 ms and
 * the others: the long ones say what to cure. By our own innermost methods; what has none of ours is "game".
 */
class FrameProfile {
    public static void main(String[] a) throws Exception {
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
}
