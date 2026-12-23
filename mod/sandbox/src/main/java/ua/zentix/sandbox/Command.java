package ua.zentix.sandbox;

import java.util.List;
import java.util.Locale;

/** A line of the sandbox, {@code /fx …} in chat or a file of {@code fx/inbox}: its word and arguments. Without Minecraft. */
public record Command(String verb, List<String> args) {
    public static Command parse(String line) {
        String s = line.strip();
        if (s.startsWith("/")) s = s.substring(1);
        if (s.startsWith("fx ")) s = s.substring(3).strip();
        if (s.isEmpty()) throw new IllegalArgumentException("empty command");
        List<String> w = List.of(s.split("\\s+"));
        return new Command(w.getFirst().toLowerCase(Locale.ROOT), w.subList(1, w.size()));
    }

    /** Refuses fewer or more arguments. */
    public void need(int min, int max) {
        if (args.size() < min || args.size() > max) throw new IllegalArgumentException(verb + ": arguments " + min + (max > min ? "–" + max : ""));
    }

    /** Refuses an argument that is none of these. */
    public void oneOf(int i, String... words) {
        if (!List.of(words).contains(args.get(i))) throw new IllegalArgumentException(verb + " " + String.join("|", words));
    }

    public double number(int i) {
        try {
            return Double.parseDouble(args.get(i));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("not a number: " + args.get(i));
        }
    }

    public double number(int i, double otherwise) {
        return args.size() > i ? number(i) : otherwise;
    }

    @Override
    public String toString() {
        return (verb + " " + String.join(" ", args)).strip();
    }
}
