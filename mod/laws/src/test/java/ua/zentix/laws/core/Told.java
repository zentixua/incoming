package ua.zentix.laws.core;

import ua.zentix.laws.run.Run;
import ua.zentix.laws.plain.*;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Tells a log as a server left it, for a world that did not go on as it should: {@code ./gradlew :laws:trial --args="Told <folder> [chunk x] [chunk z]"}; with a chunk only what concerns it. */
final class Told {
    public static void main(String[] a) throws IOException {
        Path folder = Path.of(a[0]);
        long chunk = a.length > 2 ? At.chunk(Integer.parseInt(a[1]), Integer.parseInt(a[2])) : 0;
        Laws laws = new Run(Plain.with(new PlainFacts()), -64, 320);
        long from = 0;
        if (Files.exists(folder.resolve("record"))) from = Bytes.from(Bytes.unpacked(Files.readAllBytes(folder.resolve("record"))), i -> { i.readInt(); long l = i.readLong(); System.out.println("record up to line " + l + ", " + i.readInt() + " said since its last tick"); return l; });
        byte[] log = Files.exists(folder.resolve("log")) ? Files.readAllBytes(folder.resolve("log")) : new byte[0];
        long tick = 0;
        int at = 0;
        Map<String, Integer> run = new TreeMap<>();
        while (at + 16 <= log.length) {
            DataInputStream i = new DataInputStream(new ByteArrayInputStream(log, at, log.length - at));
            int n = i.readInt();
            i.readInt();
            long number = i.readLong();
            if (n < 0 || at + 16 + n > log.length) { System.out.println("torn: " + (log.length - at) + " bytes"); break; }
            Line l = Line.read(laws, i);
            at += 16 + n;
            if (l instanceof Line.Tick) { if (!run.isEmpty()) System.out.println("  tick +" + tick + " " + run); run.clear(); tick++; continue; }
            run.merge(l.getClass().getSimpleName(), 1, Integer::sum);
            if (chunk == 0 || !of(l, chunk)) continue;
            System.out.println("  " + number + (number <= from ? " (in the record)" : "") + " tick +" + tick + " " + say(l));
        }
        System.out.println("to tick +" + tick + " " + run);
    }

    private static boolean of(Line l, long c) {
        return switch (l) {
            case Line.Give g -> true;
            case Line.Set s -> At.chunk(s.at()) == c;
            case Line.Present p -> p.chunk() == c;
            case Line.Land d -> d.chunk() == c;
            case Line.Answer w -> At.chunk(w.at()) == c;
            case Line.Wrote w -> At.chunk(w.key().at()) == c;
            case Line.Wrotes w -> w.chunk() == c;
            case Line.Saving s -> s.chunk() == c;
            case Line.LetGo g -> true;
            case Line.Off o -> true;
            case Line.Holds h -> true;
            case Line.Rule r -> true;
            case Line.Rests r -> true;
            case Line.Found d -> d.chunk() == c;
            case Line.Tick t -> false;
        };
    }

    private static String where(long at) { return At.x(at) + " " + At.y(at) + " " + At.z(at); }
    private static String say(Line l) {
        return switch (l) {
            case Line.Give(long in, Laws.Mail m) -> "given in " + in + ": " + m;
            case Line.Set s -> "set " + where(s.at()) + " " + s.was() + " to " + s.now().code() + " over save " + s.saved();
            case Line.Land d -> "land, save " + d.saved() + (d.whole() == null ? "" : ", whole " + d.whole().bytes().length) + (d.blocks() == null ? ", never made" : "");
            case Line.Answer w -> "answer " + where(w.at()) + (w.keeps() ? " keeps" : " may");
            case Line.Wrote w -> "wrote " + w.key().what() + " " + w.how() + " " + where(w.key().at()) + " of tick " + w.key().tick() + ", " + w.value().code();
            default -> l.toString();
        };
    }
}
