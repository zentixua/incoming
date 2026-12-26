// How far two rays may be averaged over the wide window, a and b: light and what is left of the scene, and the distance the matter is seen at. The window is for matter close to
// the eye. One ray that ends in a far wall of dust and one that goes on into the sky do not belong together, whatever thin haze flies past the eye before both:
// the wall was smeared over the sky, and the true sky stood along its edge as a bright line. Near lobes and what is seen between them do.
float together(vec4 a, float ax, vec4 b, float bx) {
    vec2 ends = (1. - vec2(a.a, b.a)) * smoothstep(.03, .08, vec2(ax, bx) * PIX.z);
    return 1. - smoothstep(.1, .4, abs(ends.x - ends.y) * abs(a.a - b.a));
}
