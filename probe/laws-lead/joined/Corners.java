package ua.zentix.destruction.law;
import java.util.*;
/** The whole ground floor mined but for its four corner posts, and the walls are asked: three houses, and a tree house with half a kilogram on its floor. */
final class Corners {
    public static void main(String[] a) {
        Object[][] h = {{"wood", Twenty.village(Stuffs.BOARDS, Stuffs.BOARDS)}, {"brick, board floors", Twenty.village(Stuffs.BRICK, Stuffs.BOARDS)}, {"brick, concrete floors", Twenty.village(Stuffs.BRICK, Stuffs.CONCRETE)}, {"stone, board floors", Twenty.village(Stuffs.MASONRY, Stuffs.BOARDS)}};
        for (Object[] q : h) {
            Town t = (Town) q[1];
            Stand s = Blown.stand(t, Trial.blocks(t));
            int taken = 0;
            for (int i = 0; i < s.n; i++) if (s.y[i] < 3 && !((s.x[i] == 0 || s.x[i] == 12) && (s.z[i] == 0 || s.z[i] == 8))) { s.lose(s.x[i], s.y[i], s.z[i]); taken++; }
            s.settle();
            System.out.println(q[0] + ": " + taken + " taken, " + (s.lost() - taken) + " more of " + (s.n - taken) + " fall");
        }
        Town t = new Town().box(3, 0, 3, 4, 7, 4, Stuffs.LOG).box(0, 8, 0, 7, 8, 7, Stuffs.BOARDS).house(0, 0, 0, 0, 0, Stuff.AIR, Stuff.AIR);
        t.box(0, 9, 0, 7, 11, 7, Stuffs.BOARDS).box(1, 9, 1, 6, 11, 6, Stuff.AIR).box(0, 12, 0, 7, 12, 7, Stuffs.BOARDS);
        int n = Trial.blocks(t).size();
        System.out.println("tree house of " + n + ", .5 kg on its floor: " + Blown.burst(t, Trial.blocks(t), 5, 9, 5, .5).size() + " gone");
    }
}
