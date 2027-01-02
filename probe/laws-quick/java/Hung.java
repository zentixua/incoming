package ua.zentix.destruction.law;
import java.util.*;
/** A roof on a block of soil and a stack of doors: how its proof goes on. */
final class Hung {
    static Town town() { Town t = new Town(); t.set(6, 2, 2, Stuffs.SOIL); for (int z = 2; z < 10; z++) t.set(6, 3, z, Stuffs.ROOF); for (int y = 0; y < 3; y++) t.set(6, y, 10, Stuffs.DOOR); return t; }
    /** And one where nothing is soil: a tall thin stack of plates, a block that never breaks, plants, and a floor on them. */
    static Town other() { Town t = new Town(); for (int y = 0; y < 4; y++) t.set(2, y, 0, Stuffs.ROOF); t.set(2, 4, 0, Stuffs.FIRM); for (int y = 5; y < 8; y++) t.set(2, y, 0, Stuffs.PLANT); for (int z = 0; z < 6; z++) t.set(2, 8, z, Stuffs.ROOF); return t; }
    public static void main(String[] a) throws Exception {
        Town t = a.length > 0 ? other() : town();
        Thread w = new Thread(() -> { Blown.stand(t, Trial.blocks(t)); System.out.println("ends"); });
        w.setDaemon(true); w.start(); w.join(1500);
        for (int k = 0; k < 6 && w.isAlive(); k++) { System.out.println(Arrays.stream(w.getStackTrace()).limit(3).map(Object::toString).toList()); Thread.sleep(50); }
    }
}
