package ua.zentix.air.map;

import ua.zentix.air.AirAt;
import ua.zentix.air.Land;
import ua.zentix.air.Moment;
import ua.zentix.air.WorldAir;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleFunction;
import java.util.function.ToDoubleFunction;

/** Pictures of the air (docs/design/air.md): {@code ./gradlew :air:map [-Pseed=7]}. A made-up land of 20 x 20 km: hills in the west, sea in the east. */
public final class AirMap {
    private static final double WIDE = 20_000;
    private static final Color INK = new Color(0x191919), SOFT = new Color(0x666666), GRID = new Color(0xDDDDDD),
            COLD = new Color(0x257DE0), WARM = new Color(0xEC4647), MIDDLE = new Color(0xEFEFEF);
    /** The most the colours tell, K from the usual. */
    private static final double SPAN = 9;
    private static final int GAP = 16, HEAD = 74;

    private static final Land LAND = (x, z) -> {
        double sea = 1 / (1 + Math.exp((coast(z) - x) / 250));
        double hills = 500 * Math.exp(-Math.pow((x - 5_000 - .15 * z) / 1_600, 2)) * (.7 + .3 * Math.sin(z / 2_300));
        return new Land.Place(15, hills, sea);
    };

    private AirMap() {}

    private static double coast(double z) {
        return 15_000 + 1_300 * Math.sin(z / 3_100) + 500 * Math.sin(z / 900);
    }

    public static void main(String[] args) throws IOException {
        File out = new File(args[0]);
        long seed = Long.parseLong(args[1]);
        if (!out.isDirectory() && !out.mkdirs()) throw new IOException("no folder " + out);
        WorldAir air = new WorldAir(seed, LAND, List.of());
        ImageIO.write(days(air), "png", new File(out, "three-days.png"));
        ImageIO.write(heights(air), "png", new File(out, "heights.png"));
        ImageIO.write(section(air), "png", new File(out, "section.png"));
        ImageIO.write(place(air), "png", new File(out, "place.png"));
        cost(air);
        System.out.println(out);
    }

    /** Hours of the game since the first sunrise. */
    private static Moment hours(double h) {
        long tick = Math.round(h * 1_000);
        return Moment.of(tick, tick, 0);
    }

    private static String name(double h) {
        return String.format(Locale.ROOT, "Day %d, %02d:00", (int) (h / 24) + 1, (int) (h + 6) % 24);
    }

    private static BufferedImage days(WorldAir air) {
        int side = 300;
        BufferedImage image = new BufferedImage(4 * side + 5 * GAP, HEAD + 3 * (side + 38), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = pen(image);
        title(g, "Three days of the game (an hour of play) over 20 x 20 km", "Colour: temperature 1 km up against the usual. Arrows: wind 10 m above the ground, 1 km of arrow = 4 m/s. Dots: rain of the masses. North is up.");
        legend(g, image.getWidth() - 460, 20);
        for (int k = 0; k < 12; k++) {
            int x = GAP + k % 4 * (side + GAP), y = HEAD + k / 4 * (side + 38);
            map(g, air, hours(6 * k), x, y + 18, side, 1_000, 10, name(6 * k), true);
        }
        g.dispose();
        return image;
    }

    private static BufferedImage heights(WorldAir air) {
        int side = 300;
        BufferedImage image = new BufferedImage(4 * side + 5 * GAP, HEAD + side + 38, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = pen(image);
        double[] up = {10, 1_000, 3_000, 6_000};
        title(g, "One moment at four heights: " + name(18), "Colour: temperature against the usual at that height. Arrows: wind there, 1 km of arrow = 4 m/s (at 6 km up 8 m/s).");
        legend(g, image.getWidth() - 460, 20);
        for (int k = 0; k < 4; k++) map(g, air, hours(18), GAP + k * (side + GAP), HEAD + 18, side, up[k], up[k],
                up[k] < 1_000 ? "10 m above the ground" : String.format(Locale.ROOT, "%.0f km", up[k] / 1_000), k == 0);
        g.dispose();
        return image;
    }

    /** Difference from the usual temperature of the height, K. */
    private static double against(AirAt a, double altitude) {
        return a.kelvin() - 288.15 + .0065 * altitude;
    }

    private static void map(Graphics2D g, WorldAir air, Moment moment, int left, int top, int side, double colourAt, double windAt, String name, boolean ground) {
        WorldAir.Now now = air.at(moment);
        double block = WIDE / side;
        for (int i = 0; i < side; i++) for (int j = 0; j < side; j++) {
            double x = (i + .5) * block, z = (j + .5) * block, floor = LAND.at(x, z).height(), altitude = colourAt < 1_000 ? floor + colourAt : colourAt;
            AirAt a = now.at(x, altitude, z);
            Color c = colour(against(a, altitude));
            if (ground && a.rain() > .15 && (i + j) % 6 == 0 && j % 3 == 0) c = INK;
            g.setColor(c);
            g.fillRect(left + i, top + j, 1, 1);
        }
        g.setColor(SOFT);
        g.setStroke(new BasicStroke(1.2f));
        Path2D shore = new Path2D.Double();
        for (double z = 0; z <= WIDE; z += 200) {
            double sx = left + coast(z) / block, sy = top + z / block;
            if (z == 0) shore.moveTo(sx, sy);
            else shore.lineTo(sx, sy);
        }
        g.draw(shore);
        g.setColor(INK);
        g.setStroke(new BasicStroke(1.4f));
        double scale = windAt > 5_000 ? 125 : 250;
        for (double x = 1_250; x < WIDE; x += 2_500) for (double z = 1_250; z < WIDE; z += 2_500) {
            AirAt a = now.at(x, windAt < 1_000 ? LAND.at(x, z).height() + windAt : windAt, z);
            double dx = a.windX() * scale, dz = a.windZ() * scale;
            arrow(g, left + (x - dx / 2) / block, top + (z - dz / 2) / block, left + (x + dx / 2) / block, top + (z + dz / 2) / block);
        }
        g.setColor(INK);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        g.drawString(name, left, top - 5);
    }

    private static void arrow(Graphics2D g, double x0, double y0, double x1, double y1) {
        g.draw(new Line2D.Double(x0, y0, x1, y1));
        double a = Math.atan2(y1 - y0, x1 - x0), head = Math.min(6, .5 * Math.hypot(x1 - x0, y1 - y0));
        for (int s = -1; s <= 1; s += 2) g.draw(new Line2D.Double(x1, y1, x1 - head * Math.cos(a + s * .5), y1 - head * Math.sin(a + s * .5)));
    }

    /** The air cut from west to east through the sharpest front of three days. */
    private static BufferedImage section(WorldAir air) {
        double best = 0, when = 0, z = 0;
        for (double h = 0; h < 72; h += 1) for (double at = 1_000; at < WIDE; at += 2_000) {
            AirAt a = air.at(WIDE / 2, 10, at, hours(h));
            if (a.front() > best) {
                best = a.front();
                when = h;
                z = at;
            }
        }
        int w = 1_000, tall = 360, left = 64;
        BufferedImage image = new BufferedImage(left + w + GAP, HEAD + tall + 60, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = pen(image);
        boolean cold = air.at(WIDE / 2, 10, z, hours(when)).warming() < 0;
        title(g, String.format(Locale.ROOT, "A %s front from the side: %s, %.0f K between the masses", cold ? "cold" : "warm", name(when), best),
                "Colour: temperature against the usual at that height. Cold air lies under the warm as a wedge.");
        legend(g, image.getWidth() - 460, 20);
        WorldAir.Now now = air.at(hours(when));
        for (int i = 0; i < w; i++) for (int j = 0; j < tall; j++) {
            double x = i * WIDE / w, altitude = (tall - j) * 6_000.0 / tall;
            g.setColor(altitude < LAND.at(x, z).height() ? SOFT : colour(against(now.at(x, altitude, z), altitude)));
            g.fillRect(left + i, HEAD + j, 1, 1);
        }
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        g.setColor(SOFT);
        for (int km = 0; km <= 6; km += 2) g.drawString(km + " km", 20, HEAD + tall - km * tall / 6 + 4 + (km == 6 ? 8 : 0));
        for (int km = 0; km <= 20; km += 5) g.drawString(km + " km", left + km * w / 20 - (km == 20 ? 34 : km == 0 ? 0 : 14), HEAD + tall + 18);
        g.dispose();
        return image;
    }

    /** What a player who stands in the middle meets in three days. */
    private static BufferedImage place(WorldAir air) {
        int w = 1_000, tall = 120, left = 64, step = tall + 44;
        BufferedImage image = new BufferedImage(left + w + GAP, HEAD + 4 * step, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = pen(image);
        title(g, "Three days at one place, in the middle of the map, 10 m above the ground", "Light bands: night.");
        DoubleFunction<AirAt> here = h -> air.at(WIDE / 2, LAND.at(WIDE / 2, WIDE / 2).height() + 10, WIDE / 2, hours(h));
        line(g, here, a -> a.kelvin() - 273.15, "Temperature, °C", 0, 30, left, HEAD, w, tall, false);
        line(g, here, AirAt::speed, "Wind, m/s", 0, 20, left, HEAD + step, w, tall, false);
        line(g, here, a -> (Math.toDegrees(Math.atan2(-a.windX(), a.windZ())) + 360) % 360, "Wind blows from, degrees (0 north, 90 east, 180 south, 270 west)", 0, 360, left, HEAD + 2 * step, w, tall, true);
        line(g, here, AirAt::rain, "Rain of the masses, 0 to 1", 0, 1, left, HEAD + 3 * step, w, tall, false);
        g.dispose();
        return image;
    }

    private static void line(Graphics2D g, DoubleFunction<AirAt> here, ToDoubleFunction<AirAt> of, String name, double from, double to, int left, int top, int w, int tall, boolean dots) {
        g.setColor(new Color(0xF2F2F2));
        for (int day = 0; day < 3; day++) g.fillRect(left + (day * 24 + 12) * w / 72, top, 12 * w / 72, tall);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        g.setStroke(new BasicStroke(1));
        for (int k = 0; k <= 2; k++) {
            int y = top + tall - k * tall / 2;
            g.setColor(GRID);
            g.drawLine(left, y, left + w, y);
            g.setColor(SOFT);
            g.drawString(String.format(Locale.ROOT, to <= 1 ? "%.1f" : "%.0f", from + k * (to - from) / 2), left - 34, y + 4);
        }
        for (int h = 0; h < 72; h += 12) g.drawString(name(h), left + h * w / 72, top + tall + 15);
        g.setColor(INK);
        g.drawString(name, left, top - 5);
        g.setColor(COLD);
        g.setStroke(new BasicStroke(2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        Path2D path = new Path2D.Double();
        for (int i = 0; i <= w; i++) {
            double y = top + tall - (of.applyAsDouble(here.apply(72.0 * i / w)) - from) / (to - from) * tall;
            if (dots) g.fillRect(left + i, (int) y - 1, 2, 2);
            else if (i == 0) path.moveTo(left, y);
            else path.lineTo(left + i, y);
        }
        g.draw(path);
    }

    private static void cost(WorldAir air) {
        double sum = 0;
        for (int turn = 0; turn < 4; turn++) {
            long start = System.nanoTime();
            int n = 300_000;
            WorldAir.Now now = air.at(hours(turn));
            for (int i = 0; i < n; i++) sum += now.at(i % 20_000, 100, i * 7 % 20_000).windX();
            System.out.printf(Locale.ROOT, "one point: %.2f microseconds%n", (System.nanoTime() - start) / 1e3 / n);
        }
        if (sum == .5) System.out.println();
    }

    private static Graphics2D pen(BufferedImage image) {
        Graphics2D g = image.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, image.getWidth(), image.getHeight());
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        return g;
    }

    private static void title(Graphics2D g, String title, String under) {
        g.setColor(INK);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 17));
        g.drawString(title, GAP, 26);
        g.setColor(SOFT);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        g.drawString(under, GAP, 48);
    }

    private static void legend(Graphics2D g, int x, int y) {
        int w = 260;
        for (int i = 0; i < w; i++) {
            g.setColor(colour(SPAN * (2.0 * i / w - 1)));
            g.fillRect(x + 80 + i, y - 8, 1, 12);
        }
        g.setColor(SOFT);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        g.drawString("9 K colder", x + 12, y + 2);
        g.drawString("9 K warmer", x + 80 + w + 6, y + 2);
    }

    private static Color colour(double kelvin) {
        double t = Math.clamp(kelvin / SPAN, -1, 1);
        Color to = t < 0 ? COLD : WARM;
        t = Math.abs(t);
        return new Color((int) (MIDDLE.getRed() + t * (to.getRed() - MIDDLE.getRed())), (int) (MIDDLE.getGreen() + t * (to.getGreen() - MIDDLE.getGreen())),
                (int) (MIDDLE.getBlue() + t * (to.getBlue() - MIDDLE.getBlue())));
    }
}
