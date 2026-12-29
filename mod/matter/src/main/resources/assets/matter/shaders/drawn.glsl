// presentation: a cloud that rises draws out the gas it drags after itself, and lumps that lay in it are long strands: on film of Fizeau at 13 to 23 s the stem is smooth and stranded, the collar under its cap and the cap are
// round clubs. The flow of a phase's own life draws it out by half only, so a phase begins as drawn as the gas is: where its gas was then, a share of the height is taken out of its place in the noise, from the ground up to a good
// way under the cloud. By the cloud's way, not by the flow at each place: a sum of that jumps from cell to cell and laid folds across the stem. It ends far from the axis, the farther the higher: more is taken out up there, and
// where it ended close by the lumps of the cap were combed.
// Never into what the gas carries (coords.csh): hundreds of metres in half floats leave steps of half a metre and more, and the lumps no longer went with slow gas.
// Of each of a solution's four phases, as they began, four clouds (MatterPicture.drawn): the axis, how high over the ground it ends and in how many metres; the ground, the cloud's radius, the share.
#ifndef SOLUTIONS
#define SOLUTIONS 1
#endif
uniform vec4 DRAWN[32 * SOLUTIONS];
// What is added to the height for a lump of phase i of solution k, by where its gas was when the phase began.
float drawn(vec3 was, int k, int i) {
    float most = 0.;
    for (int n = 0; n < 4; n++) {
        vec4 a = DRAWN[32 * k + 8 * i + 2 * n], b = DRAWN[32 * k + 8 * i + 2 * n + 1]; if (b.z <= 0.) continue;
        float y = was.y - b.x, far = mix(.4, 2., clamp(y / a.z, 0., 1.)) * b.y, s = (a.z - y) / a.w;
        most = min(most, b.z * (1. - smoothstep(far, 2. * far, length(was.xz - a.xy))) * (a.w * (s > 20. ? s : log(1. + exp(max(s, -20.)))) - a.z));
    }
    return most;
}
