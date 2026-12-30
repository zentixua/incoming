package ua.zentix.matter;

import org.junit.jupiter.api.Test;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Shape;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/** A source is asked of in every eighth where a cell of it has some of the source, and not in the hole of a wave's ring or the corners of its box. */
class TouchTest {
    private static Release at(double x, double y, double z, Shape s) { return at(x, y, z, s, 0); }
    private static Release at(double x, double y, double z, Shape s, float uneven) { return new Release((float) x, (float) y, (float) z, s, Amounts.NONE, uneven, 1, Dust.EARTH, false); }

    /** The bounds of form() in source.glsl for a cell's middle, without what the ground takes away; of an uneven ball the farthest lobe there can be. */
    private static boolean gives(Release r, float born, int l, double x, double y, double z) {
        double h = MatterGrid.ACROSS[l], v = MatterGrid.UP[l], w = r.shape().radius(), high = r.shape().height(), dx = x - r.x(), dy = y - r.y(), dz = z - r.z(); Shape.Kind k = r.shape().kind(); boolean ball = k == Shape.Kind.BALL;
        if (k == Shape.Kind.COLUMN) dy -= Math.clamp(dy, Math.min(r.shape().ay(), 0), Math.max(r.shape().ay(), 0));
        if (h > 1.5 * born) {
            double most = ball ? 1.35 : 1;
            if (Math.hypot(Math.max(Math.abs(dx) - .5 * h, 0), Math.max(Math.abs(dz) - .5 * h, 0)) > Math.max(w * most, born)) return false;
            if (Math.abs(dy) - .5 * v > Math.max((k == Shape.Kind.COLUMN || k == Shape.Kind.JET || high <= 0 ? w : high) * most, born)) return false;
        }
        double level = Math.hypot(dx, dz);
        if (k == Shape.Kind.DISC || k == Shape.Kind.RING) return level < Math.max(w, h) + .5 * h && (k == Shape.Kind.DISC || level > Math.min(r.shape().inner(), w - h) - .5 * h);
        return Math.hypot(level, dy * Math.max(w, h) / Math.max(ball && high > 0 ? high : w, v)) < Math.max(w * (ball && r.uneven() > 0 ? Math.min(Math.cbrt(1 + 2 * r.uneven()), 1.35) : 1), h) + .5 * h;
    }

    @Test
    void noEighthWithASourceInItIsLeftOut() {
        Random random = new Random(5); int left = 0, asked = 0;
        for (int i = 0; i < 4000; i++) {
            double w = Math.pow(10, random.nextDouble() * 3), high = random.nextBoolean() ? 0 : w * (.2 + random.nextDouble()); int l = random.nextInt(9);
            Shape s = switch (random.nextInt(5)) {
                case 0 -> new Shape(Shape.Kind.BALL, 0, 0, 0, 0, 0, 0, w, 0, high);
                case 1 -> Shape.disc(0, 0, 0, w, 5);
                case 2 -> Shape.ring(0, w * random.nextDouble(), w, 5);
                case 3 -> Shape.column(0, 0, 0, 0, (random.nextDouble() - .3) * 4 * w, 0, w);
                default -> Shape.jet(0, 0, 0, 0, 1, 0, w);
            };
            Release r = at(random.nextDouble() * 50, random.nextDouble() * 50, random.nextDouble() * 50, s, random.nextBoolean() ? 0 : random.nextFloat()); float h = MatterGrid.ACROSS[l], v = MatterGrid.UP[l], born = MatterGrid.ACROSS[random.nextInt(9)];
            double reach = 1.6 * Math.max(w, h) + 8 * h; int x = place(random, reach, h), y = place(random, reach, v), z = place(random, reach, h); boolean any = false;
            for (int c = 0; c < 512 && !any; c++) any = gives(r, born, l, (8 * x + (c & 7) + .5) * h, (8 * y + (c >> 3 & 7) + .5) * v, (8 * z + (c >> 6) + .5) * h);
            boolean reaches = Touch.reaches(r, born, l, x, y, z) && (s.kind() != Shape.Kind.BALL || Touch.reaches(r, born, l, x, y, z, Touch.lobes(r.uneven()))); if (any) { asked++; assertTrue(reaches, r + " born in " + born + ", level " + l + " at " + x + " " + y + " " + z); } else if (!reaches) left++;
        }
        assertTrue(asked > 500 && left > 500, asked + " asked, " + left + " left out");
    }

    private static int place(Random random, double reach, float cell) { return (int) Math.floor((random.nextDouble() * 2 - 1) * Math.min(reach, 60 * cell) / (8 * cell)); }

    @Test
    void theHoleOfARingIsNotAskedOf() {
        Release ring = at(0, 0, 0, Shape.ring(0, 900, 1000, 20));
        assertFalse(Touch.reaches(ring, 16, 5, 1, 0, 1)); assertFalse(Touch.reaches(ring, 16, 5, 7, 0, 7)); assertTrue(Touch.reaches(ring, 16, 5, 7, 0, 0));
    }

    /** A layer on the ground is asked of wherever aboveGround() of source.glsl finds ground near enough under a cell, in the brick or the one under it, and not in the air over that. */
    @Test
    void aLayerIsAskedOfOnlyOverGround() {
        Random random = new Random(7); int lies = 0, left = 0;
        for (int i = 0; i < 4000; i++) {
            int l = random.nextInt(9); float v = MatterGrid.UP[l]; double high = v * random.nextDouble() * (random.nextBoolean() ? 1 : 5); Release r = at(0, 0, 0, Shape.disc(0, 0, 0, 1000, high));
            // shut low faces of a column of cells from -16 to 15: ground up to some height, and none in it now and then
            int top = random.nextInt(36) - 18; boolean under = random.nextBoolean();
            Brick b = new Brick(0, l, 0, 0, 0, 0), low = new Brick(1, l, 0, -1, 0, 0); b.shut = top >= -1 ? Math.min(top, 16) * v : Float.NEGATIVE_INFINITY; low.shut = Math.min(top, 1) * v; if (under) b.near[10] = low;
            for (int y = 0; y < 2; y++) {
                boolean gives = false;
                for (int c = 8 * y; c < 8 * y + 8; c++) for (int k = 0; k < 4 && (under || c - k >= 0); k++) if (c - k <= top) { gives |= (Math.max(high, v) - (k + .5) * v) / v + .5 > 1e-6; break; }
                boolean asked = Touch.lies(r, l, y, Touch.ground(b, Float.NEGATIVE_INFINITY)); if (gives) { lies++; assertTrue(asked, "level " + l + ", ground at " + top + ", eighth " + y + ", " + high + " high"); } else if (!asked) left++;
            }
        }
        assertTrue(lies > 500 && left > 500, lies + " lie, " + left + " left out");
    }

    /** With no brick under it the low side of a brick is shut where the coarser cells there are. */
    @Test
    void whereALevelEndsTheCoarserGroundCounts() {
        Brick b = new Brick(0, 0, 0, 2, 0, 0), wide = new Brick(1, 1, 0, 1, 0, 0), low = new Brick(2, 1, 0, 0, 0, 0); b.shut = wide.shut = Float.NEGATIVE_INFINITY; low.shut = 32 * MatterGrid.UP[0]; b.parent = wide; wide.near[10] = low;
        assertEquals(32 * MatterGrid.UP[0], Touch.ground(b, Float.NEGATIVE_INFINITY)); assertTrue(Touch.ground(b, 40 * MatterGrid.UP[0]) > 41 * MatterGrid.UP[0], "a body that came in this step, before its brick knows of it"); b.body = true; assertEquals((32 + 17) * MatterGrid.UP[0], Touch.ground(b, Float.NEGATIVE_INFINITY), "a body may be anywhere in it");
    }
}
