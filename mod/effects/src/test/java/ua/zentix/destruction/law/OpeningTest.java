package ua.zentix.destruction.law;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

class OpeningTest {
    static Removals hit(Town t, double x, double y, double z, double ax, double ay, double az, double deep, double kg) {
        return Opening.contact(t, x, y, z, ax, ay, az, deep, kg, 1, new Removals());
    }

    static String show(Removals r) {
        double sx = 0, m = 0;
        for (int i = 0; i < r.size; i++) {
            double v = Math.sqrt(r.vx[i] * r.vx[i] + r.vy[i] * r.vy[i] + r.vz[i] * r.vz[i]);
            sx += v;
            m = Math.max(m, v);
        }
        return "%d blocks, through %.2f, crater r %.1f, speed mean %.1f max %.1f".formatted(r.size, r.through, r.radius, sx / Math.max(1, r.size), m);
    }

    @Test
    void wallsOpenAndGroundCraters() {
        for (double kg : new double[]{3, 20, 50, 150, 450}) {
            for (Stuff s : new Stuff[]{Stuffs.BOARDS, Stuffs.BRICK, Stuffs.CONCRETE}) {
                Town t = new Town().house(0, 0, 21, 9, 14, s, s);
                System.out.printf("%4.0f kg on %-8s wall: %s%n", kg, s.name(), show(hit(t, 10.5, 7.5, 0, 0, 0, 1, 0, kg)));
            }
            System.out.printf("%4.0f kg on soil: %s; 2 m deep: %s%n", kg, show(hit(new Town(), .5, 0, .5, 0, -1, 0, 0, kg)), show(hit(new Town(), .5, 0, .5, 0, -1, 0, 2, kg)));
        }
        Removals r = hit(new Town().house(0, 0, 21, 9, 14, Stuffs.BRICK, Stuffs.CONCRETE), 10.5, 7.5, 0, 0, 0, 1, 0, 50);
        assertTrue(r.size >= 9 && r.through > .5);
        for (int i = 0; i < r.size; i++) assertTrue(r.vz[i] > 0 && r.z[i] == 0);
        assertEquals(0, hit(new Town(), .5, 0, .5, 0, -1, 0, 0, 50).through);
    }

    @Test
    void aThickMassKeepsTheBlastOut() {
        Town t = new Town().box(-10, 0, 0, 10, 20, 11, Stuffs.CONCRETE);
        Removals r = hit(t, .5, 10.5, 0, 0, 0, 1, 0, 50);
        assertEquals(0, r.through);
        assertTrue(r.size > 0);
        for (int i = 0; i < r.size; i++) assertTrue(r.vz[i] < 0, "crater of a wall flies back out");
    }

    /** Three blocks of brick are 0.75 m of it, and 50 kg cut 1.76 m: the way out is open, though it lies three blocks away. */
    @Test
    void aThickWallThatIsCutThroughOpensToItsLastBlock() {
        Removals r = hit(new Town().box(-10, 0, 0, 10, 20, 2, Stuffs.BRICK), .5, 10.5, 0, 0, 0, 1, 0, 50);
        assertTrue(r.through > 0);
        for (int z = 0; z < 3; z++) {
            boolean open = false;
            for (int i = 0; i < r.size; i++) open |= r.x[i] == 0 && r.y[i] == 10 && r.z[i] == z;
            assertTrue(open, "layer " + z);
        }
    }

    /**
     * How thick a wall a charge opens is counted in metres of its material, not in blocks: as many blocks of concrete, 0.2 m each, as make
     * up what the breaching rule gives for the charge, and not one more.
     */
    @Test
    void aWallOfThinBlocksIsCountedByItsMaterial() {
        for (double kg : new double[]{3, 20, 50, 150, 340, 450}) for (Stuff s : new Stuff[]{Stuffs.BRICK, Stuffs.CONCRETE}) {
            int law = (int) (s.cut().depth(kg, Cut.ON_FACE) / s.thickness()), opens = 0;
            for (int thick = 1; thick <= 20; thick++) {
                Removals r = hit(new Town().box(-20, 0, 0, 20, 30, thick - 1, s), .5, 15.5, 0, 0, 0, 1, 0, kg);
                boolean last = false;
                for (int i = 0; i < r.size; i++) last |= !r.crater[i] && r.x[i] == 0 && r.y[i] == 15 && r.z[i] == thick - 1;
                assertEquals(last, r.through > 0, "the hole goes through and its last block stands");
                if (last) opens = thick;
            }
            System.out.printf("%.0f kg opens %d blocks of %s, by the material %d%n", kg, opens, s.name(), law);
            assertEquals(Math.min(law, 16), opens, kg + " kg on " + s.name());
        }
    }

    /** Boards piled solid are no wall: the hole in them ends somewhere, or a small charge would open a way through a whole ship. */
    @Test
    void aHoleInSheetsPiledSolidEnds() {
        assertTrue(hit(new Town().box(-9, 0, 0, 9, 20, 9, Stuffs.BOARDS), .5, 10.5, 0, 0, 0, 1, 0, 450).through > 0);
        assertEquals(0, hit(new Town().box(-9, 0, 0, 9, 20, 24, Stuffs.BOARDS), .5, 10.5, 0, 0, 0, 1, 0, 450).through);
    }

    @Test
    void theSoilThrownMatchesTheBowl() {
        Removals r = hit(new Town(), .5, 0, .5, 0, -1, 0, 0, 1000);
        assertEquals(r.volume, r.size, r.volume * .25);
    }

    @Test
    void aTouchFromInsideTheBlockOrJustBeforeItIsTheSame() {
        Town t = new Town().house(0, 0, 21, 9, 14, Stuffs.BRICK, Stuffs.CONCRETE);
        assertEquals(hit(t, 10.5, 7.5, 0, 0, 0, 1, 0, 50).size, hit(t, 10.5, 7.5, .5, 0, 0, 1, 0, 50).size);
        assertEquals(hit(t, 10.5, 7.5, 0, 0, 0, 1, 0, 50).size, hit(t, 10.5, 7.5, -.1, 0, 0, 1, 0, 50).size);
        assertEquals(0, hit(t, 10.5, 7.5, -3, 0, 0, 1, 0, 50).size);
    }

    @Test
    void aBuriedChargeOpensTheCaveBelow() {
        Town t = new Town();
        t.ground = Stuffs.ROCK;
        t.box(-5, -9, -5, 5, -5, 5, Stuff.AIR);
        assertTrue(hit(t, .5, 0, .5, 0, -1, 0, 3, 100).through > 0);
        assertEquals(0, hit(t, .5, 0, .5, 0, -1, 0, 0, 20).through);
    }

    /** A charge on a roof takes the roof: the walls below and the ground under the floor are across a room from it. */
    @Test
    void acrossARoomNothingIsCut() {
        for (Stuff s : new Stuff[]{Stuffs.BRICK, Stuffs.CONCRETE}) for (double kg : new double[]{3, 50, 150, 450}) {
            Removals r = hit(new Town().house(0, 0, 9, 9, 4, s, s), 4.5, 5, 4.5, 0, -1, 0, 0, kg);
            int roof = 0, below = 0;
            // the course the roof lies on is reached through the roof itself
            for (int i = 0; i < r.size; i++) if (r.y[i] == 4) roof++;
            else if (r.y[i] < 3) below++;
            System.out.printf("%4.0f kg on a roof of %s: %d of the roof, %d below%n", kg, s.name(), roof, below);
            assertTrue(roof > 0 && below == 0, "cut across the room");
        }
    }

    /** A thin paving is broken as wide as the crater is, not as many times wider as it is thinner than a metre. */
    @Test
    void aCraterInPavingIsNoWider() {
        Town t = new Town().box(-10, -1, -10, 10, -1, 10, Stuffs.CONCRETE);
        Removals r = hit(t, .5, 0, .5, 0, -1, 0, 0, 150);
        double wide = 0;
        for (int i = 0; i < r.size; i++) if (r.y[i] == -1) wide = Math.max(wide, Math.hypot(r.x[i], r.z[i]));
        System.out.printf("150 kg on paving: %d blocks, %.1f from the middle at most, crater r %.1f%n", r.size, wide, r.radius);
        assertTrue(wide <= r.radius + .7);
    }

    /** What stands in one column over a deep charge does not decide for the others: a floor, a shaft, a cave of a few blocks, a cellar. */
    @Test
    void aPocketOverADeepChargeChangesLittle() {
        for (double deep : new double[]{16, 45}) {
            Town plain = new Town(), shaft = new Town(), brick = new Town(), cave = new Town(), cellar = new Town();
            for (int y = -13; y < -1; y++) shaft.set(0, y, 0, Stuff.AIR);
            brick.set(0, -9, 0, Stuffs.BRICK);
            for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
                for (int y = -10; y < -7; y++) cave.set(x, y, z, Stuff.AIR);
                for (int y = -5; y < -1; y++) cellar.set(x, y, z, y == -5 || Math.max(Math.abs(x), Math.abs(z)) == 4 ? Stuffs.BRICK : Stuff.AIR);
            }
            Removals r = hit(plain, .5, 0, .5, 0, -1, 0, deep, 2400);
            for (Town t : new Town[]{shaft, brick, cave, cellar}) {
                Removals o = hit(t, .5, 0, .5, 0, -1, 0, deep, 2400);
                System.out.printf("%.0f m deep: %d hollow, %d loosened; with a pocket %d, %d%n", deep, r.size, r.torn, o.size, o.torn);
                if (deep > 30) assertTrue(o.torn == 0, "a deep charge is felt above");
                // into a large hollow close by the charge breaks through, and less ground is left to sink
                else assertTrue(o.torn > .4 * r.torn && o.size < 2.5 * r.size, "the pocket changed all");
            }
        }
    }

    /** What the picture and the guide are told of how deep a charge lets the ground sink is what the blocks do. */
    @Tag("manual")
    @Test
    void theGroundSinksDownToTheDepthTold() {
        for (Stuff s : new Stuff[]{Stuffs.ROCK, new Town().ground}) {
            double last = 0;
            for (double deep = 8; deep < 40; deep++) {
                Town t = new Town();
                t.ground = s;
                if (hit(t, .5, 0, .5, 0, -1, 0, deep, 2423).torn > 0) last = deep;
            }
            System.out.printf("2423 kg in %s: sinks down to %.0f m, told %.1f%n", s.name(), last, Opening.sinks(2423, s.cut()));
            assertEquals(last, Opening.sinks(2423, s.cut()), 1.5);
        }
    }

    /** Rock round a buried charge is ground to rubble, and the roofs of tunnels come down, nearly whole close by, here and there further off, nowhere far away. */
    @Test
    void aBuriedChargeGrindsRockAndBringsRoofsDown() {
        Town t = new Town();
        t.ground = Stuffs.ROCK;
        for (int x = -40; x <= 40; x++) for (int z = 5; z <= 7; z++) for (int y = -21; y <= -19; y++) t.set(x, y, z, Stuff.AIR);
        Removals r = hit(t, .5, 0, .5, 0, -1, 0, 32, 2423);
        int[] near = new int[2], far = new int[2];
        double most = 0;
        for (int x = -40; x <= 40; x++) for (int z = 5; z <= 7; z++) {
            boolean fell = false;
            for (int i = 0; i < r.size; i++) fell |= r.x[i] == x && r.y[i] == -18 && r.z[i] == z && r.vy[i] < 0;
            int[] of = Math.abs(x) <= 6 ? near : far;
            of[1]++;
            if (fell) of[0]++;
            if (fell) most = Math.max(most, Math.hypot(x, 14));
        }
        double ground = 0;
        for (int i = 0; i < r.grinds; i++) ground = Math.max(ground, Math.sqrt(Math.pow(r.ground[3 * i], 2) + Math.pow(r.ground[3 * i + 1] + 31.5, 2) + Math.pow(r.ground[3 * i + 2], 2)));
        System.out.printf("roof of a tunnel 14 m over 2423 kg: %d of %d near, %d of %d far, last at %.0f m; %d blocks ground, last at %.1f m%n", near[0], near[1], far[0], far[1], most, r.grinds, ground);
        assertTrue(near[0] > .3 * near[1] && (double) far[0] / far[1] < (double) near[0] / near[1] && most > 14 && most <= Opening.shaken(2423) + 1);
        assertTrue(r.grinds > 2500 && ground > 8 && ground < 11);
        // a mortar round leaves no hollow and shakes nothing down
        assertEquals(0, hit(t, .5, -18 + 1, .5, 0, -1, 0, .5, 5).grinds);
        // soil is pressed together, not ground
        assertEquals(0, hit(new Town(), .5, 0, .5, 0, -1, 0, 20, 2423).grinds);
    }

    /** A floor of plain stone gets a hole as wide as FM 5-250 gives (50 kg: 1.4 m round), and the ground beside a slope is not blown out sideways. */
    @Test
    void aStoneFloorIsHoledAsWideAsAnyOther() {
        Town t = new Town().box(-6, 5, -6, 6, 5, 6, Stuffs.ROCK).box(-6, 0, -6, -6, 4, 6, Stuffs.ROCK).box(6, 0, -6, 6, 4, 6, Stuffs.ROCK);
        Removals r = hit(t, .5, 6, .5, 0, -1, 0, 0, 50);
        int hole = 0;
        for (int i = 0; i < r.size; i++) if (r.y[i] == 5) hole++;
        System.out.println("50 kg on a stone floor: " + hole + " blocks of it");
        assertTrue(hole >= 5 && hole <= 13, "hole of " + hole);
        Town cliff = new Town();
        cliff.ground = Stuffs.ROCK;
        cliff.box(2, -9, -9, 9, -1, 9, Stuff.AIR);
        int plain = 0, side = 0;
        Town flat = new Town();
        flat.ground = Stuffs.ROCK;
        plain = hit(flat, .5, 0, .5, 0, -1, 0, 0, 50).size;
        side = hit(cliff, .5, 0, .5, 0, -1, 0, 0, 50).size;
        assertTrue(side <= plain + 2, "a cliff is blown out sideways: " + plain + ", " + side);
    }

    /** A bomb in the ground opens the cellar beside it, not only the one under it. */
    @Test
    void aBuriedChargeOpensTheCellarBeside() {
        for (int gap : new int[]{1, 2}) {
            Town t = new Town();
            t.box(gap + 1, -6, -3, gap + 6, -3, 3, Stuff.AIR);
            Removals r = hit(t, .5, 0, .5, 0, -1, 0, 4.5, 250);
            int wall = 0;
            for (int i = 0; i < r.size; i++) if (!r.crater[i] && r.x[i] >= 1 && r.x[i] <= gap && r.y[i] >= -6 && r.y[i] <= -3) wall++;
            System.out.println("cellar " + gap + " m beside a bomb: " + wall + " blocks between them open");
            assertTrue(wall > 0, "the cellar beside stays shut");
        }
    }

    /** What a charge opens lying on a floor it opens gone into it as well; one that has gone on into the room below has left that floor. */
    @Test
    void aChargeInAFloorOpensNoLessThanOnIt() {
        for (Stuff s : new Stuff[]{Stuffs.BRICK, Stuffs.CONCRETE, Stuffs.ROCK}) for (double kg : new double[]{30, 1000}) for (int thick : new int[]{1, 3}) {
            Town t = new Town();
            t.ground = Stuff.AIR;
            t.box(-12, -thick, -12, 12, -1, 12, s);
            int on = cut(hit(t, .5, 0, .5, 0, -1, 0, 0, kg));
            if (thick == 1) assertTrue(on >= 5, "no hole");
            for (double deep : new double[]{.1, .5, .9}) {
                int in = cut(hit(t, .5, 0, .5, 0, -1, 0, deep, kg));
                System.out.printf("%.0f kg %.1f m in %d m of %s: %d blocks, on it %d%n", kg, deep, thick, s.name(), in, on);
                assertTrue(in >= on, "a narrower hole");
            }
        }
        // from every side, wherever in the struck block the point has come to lie
        for (int axis = 0; axis < 3; axis++) for (int way = -1; way <= 1; way += 2) for (double off : new double[]{-.05, 0, .25, .5}) for (double deep : new double[]{0, .1, .5}) {
            int a = axis;
            Cells wall = (x, y, z) -> new int[]{x, y, z}[a] == 0 ? Stuffs.BRICK : Stuff.AIR;
            double[] p = {.5, .5, .5}, into = new double[3];
            into[a] = way;
            p[a] = (way > 0 ? 0 : 1) + way * off;
            assertEquals(69, cut(Opening.contact(wall, p[0], p[1], p[2], into[0], into[1], into[2], deep, 1000, 1, new Removals())), "axis " + a + " " + way + ", " + off + " in the block, " + deep + " m in");
        }
        // the cellar's own floor, the ceiling four metres over it
        Town cellar = new Town().box(-9, -1, -9, 9, -1, 9, Stuffs.BRICK).box(-9, -5, -9, 9, -2, 9, Stuff.AIR);
        Removals r = hit(cellar, .5, 0, .5, 0, -1, 0, 5.5, 100);
        for (int i = 0; i < r.size; i++) assertTrue(r.y[i] != -1 || Math.hypot(r.x[i], r.z[i]) < 2, "the ceiling is opened from its upper face");
    }

    private static int cut(Removals r) {
        int n = 0;
        for (int i = 0; i < r.size; i++) if (!r.crater[i]) n++;
        return n;
    }
}
