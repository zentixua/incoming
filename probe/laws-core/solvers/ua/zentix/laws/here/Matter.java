package ua.zentix.laws.here;

import ua.zentix.base.api.Material;
import ua.zentix.destruction.law.Stuff;

/** What the blocks of the made-up world are made of: today's own materials. The game would fill this from its data. */
public final class Matter {
    public static final short AIR = 0, BOARDS = 1, LOG = 2, BRICK = 3, STONE = 4, GLASS = 5, CONCRETE = 6, SOIL = 7, CHEST = 8, STORE = 9;
    static final Stuff[] STUFF = {Stuff.AIR, of(Material.BOARDS), of(Material.LOG), of(Material.BRICK), of(Material.MASONRY), of(Material.GLASS), of(Material.CONCRETE), of(Material.SOIL), of(Material.GOODS), of(Material.GOODS)};
    static final Stuff GROUND = of(Material.SOIL), FIRM = of(Material.FIRM);
    /** kg of TNT in a block of a store; the push that sets it off, N·s. */
    static final double STORE_KG = 5, STORE_FEELS = 100;
    /** What burns, and what it gives, J/kg. */
    static boolean burns(short c) { return c == BOARDS || c == LOG; }
    static final double BURNS = 15e6, TNT = 4.6e6;
    private static final long[] MG = new long[STUFF.length];
    static { for (int i = 0; i < MG.length; i++) MG[i] = Math.round(STUFF[i].mass() * 1e6); }
    static long mg(short c) { return MG[c]; }

    private Matter() {}
    private static Stuff of(Material m) { return Stuff.of(m, 1); }
}
