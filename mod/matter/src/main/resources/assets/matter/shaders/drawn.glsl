// presentation: a cloud that rises draws out the gas it drags after itself, and lumps that lay in it are long strands: on film of Fizeau at 13 to 23 s the stem is smooth and stranded, the collar under its cap and the cap are
// round clubs. A share of the height is taken out of a place in the noise, from the ground up to a good way under the cloud. By the cloud's way, not by the flow at each place: a sum of that jumps from cell to cell and laid
// folds across the stem. It ends far from the axis, the farther the higher: more is taken out up there, and where it ended close by the lumps of the cap were combed. A parcel takes the slope of it at its middle (coords.csh).
// Of each solution four clouds (MatterPicture.drawn): the axis, how high over the ground it ends and in how many metres; the ground, the cloud's radius, the share.
#ifndef SOLUTIONS
#define SOLUTIONS 1
#endif
uniform vec4 DRAWN[8 * SOLUTIONS];
// What is added to the height at a place, by solution k.
float drawn(vec3 was, int k) {
    float most = 0.;
    for (int n = 0; n < 4; n++) {
        vec4 a = DRAWN[8 * k + 2 * n], b = DRAWN[8 * k + 2 * n + 1]; if (b.z <= 0.) continue;
        float y = was.y - b.x, far = mix(.4, 2., clamp(y / a.z, 0., 1.)) * b.y, s = (a.z - y) / a.w;
        most = min(most, b.z * (1. - smoothstep(far, 2. * far, length(was.xz - a.xy))) * (a.w * (s > 20. ? s : log(1. + exp(max(s, -20.)))) - a.z));
    }
    return most;
}
