package ua.zentix.collapseprobe;

/** Material numbers of the probe; game numbers, "not physical". Weights in brick blocks, bond floors in block weights. */
public enum Mat {
    BRICK(1, 4, 2.5f, 30, 1, 1, .35f), CONCRETE(1.2f, 5, 7, 60, 1.7f, 1.3f, .7f), PLANKS(.35f, 2.2f, 2, 12, .55f, .5f, .4f),
    LOG(.5f, 5, 5, 30, .9f, .9f, .5f), GLASS(.1f, .6f, .4f, 2, .12f, .02f, .02f), STONE(1.3f, 5, 3, 60, 1.4f, 1.2f, .5f),
    ROOF(.7f, 3, 2, 20, .8f, .6f, .4f);
    /** weight; shear, tension and compression floors; blast strength (1 = one-brick wall); vertical and side stiffness */
    final float w, sh, tn, cp, br, kv, kh;
    Mat(float w, float sh, float tn, float cp, float br, float kv, float kh) {
        this.w = w; this.sh = sh; this.tn = tn; this.cp = cp; this.br = br; this.kv = kv; this.kh = kh;
    }
}
