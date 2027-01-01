package ua.zentix.destruction.law;
/** What fails in a brick wall 9 high with log struts that meet it at y 7, in 480 Pa and in 700. OPT=-Dlimits=true ./run.sh Strut */
final class Strut {
    public static void main(String[] a) {
        for (int pa : new int[]{480, 700}) { Site s = new Site().box(0, 0, 0, 14, 8, 0, Site.K);
            for (int x : new int[]{1, 7, 13}) for (int k = 1; k <= 7; k++) s.set(x, 7 - k, k, Site.L);
            System.out.println("wind " + pa); Stand q = s.stand(); q.wind(pa, 4); System.out.println("lost " + q.lost() + " of " + q.n + ", bare wall " + bare(pa)); }
    }
    static int bare(int pa) { Stand q = new Site().box(0, 0, 0, 14, 8, 0, Site.K).stand(); System.setOut(System.out); q.wind(pa, 4); return q.lost(); }
}
