package solidb;

/** How the solver gets to the least place, step by step; what the blow does. */
final class Trace {
    public static void main(String[] a) {
        Solid.trace = true;
        Site s = a[0].equals("village") ? Homes.village() : a[0].equals("cottage") ? Homes.cottage() : Homes.tree();
        Solid.most = 300;
        s.found();
        System.out.println("proved " + s.proved);
    }
}
