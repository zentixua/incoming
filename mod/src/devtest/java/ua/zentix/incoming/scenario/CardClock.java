package ua.zentix.incoming.scenario;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;

/** The card's clock and power while a try counts, as its driver tells them five times a second; none where there is no {@code nvidia-smi}. */
final class CardClock {
    private final Process smi;
    private boolean counts;
    private double clock, power;
    private int said;

    CardClock() {
        Process p = null;
        try {
            p = new ProcessBuilder("nvidia-smi", "--query-gpu=clocks.gr,power.draw", "--format=csv,noheader,nounits", "-lms", "200").redirectErrorStream(true).start();
        } catch (IOException none) {
            // another card
        }
        smi = p;
        if (p == null) return;
        Thread t = new Thread(this::read, "dev-smi");
        t.setDaemon(true); t.start();
    }

    private void read() {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(smi.getInputStream()))) {
            for (String line; (line = r.readLine()) != null; ) {
                String[] a = line.split(",");
                try {
                    double mhz = Double.parseDouble(a[0].trim()), w = Double.parseDouble(a[1].trim());
                    synchronized (this) { if (counts) { clock += mhz; power += w; said++; } }
                } catch (NumberFormatException | ArrayIndexOutOfBoundsException other) {
                    // a card that does not tell
                }
            }
        } catch (IOException over) {
            // stopped
        }
    }

    synchronized void count() { clock = power = 0; said = 0; counts = true; }

    /** Counting ends: sum of the clock, MHz, sum of the power, W, how many of each. */
    synchronized double[] stop() { counts = false; return new double[]{clock, power, said}; }

    void close() { if (smi != null) smi.destroy(); }
}
