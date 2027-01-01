package ua.zentix.laws.trial;

/** Whether the attack's scenes live: what happens in each. Args: kind, from, to. */
final class Lived {
    public static void main(String[] a) {
        for (int k = Integer.parseInt(a[1]); k < Integer.parseInt(a[2]); k++) { Scene s = Attack.scene(a[0], k, 0, 0); System.out.println(s.name + ": " + Runs.plain(s).lived()); }
    }
}
