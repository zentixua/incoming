// Linear light of matter with this share of the frame lost, in the frame's display values as the pall gives them (pall.glsl pallShown).
vec3 shownLight(vec3 light, float lost) {
    vec3 c = light / max(lost, 1e-4); c += .15 * max(dot(c, vec3(.2126, .7152, .0722)) - 1., 0.); c = pow(max(c, 0.), vec3(.4545455)); float k = max(max(c.r, c.g), c.b);
    if (k > .6) c *= (.6 + .4 * (1. - exp(-(k - .6) / .4))) / k;
    return c * lost;
}
