// Clouds that are not the engine's, drawn before the matter (composite.csh, AMONG).
uniform vec4 PLACES[8];                                      // where they stand, two each: axis xz from the eye, radii of the cap and below | the cap's bottom
// Distance of the face of such a cloud along the ray: a ball up to its middle, an upright drum over that; past its side, the middle's own. With a drum down to its bottom too, dust before the
// ball ended there in a line as straight as a ruler.
float face(vec3 d) {
    float near = 1e9, w = max(dot(d.xz, d.xz), 1e-6);
    for (int i = 0; i < 8 && PLACES[i].z > 0.; i += 2) {
        float t = dot(PLACES[i].xy, d.xz) / w; if (t < 0. && length(PLACES[i].xy) > PLACES[i].z) continue;
        float r = PLACES[i].z; vec2 o = d.xz * t - PLACES[i].xy; vec3 c = vec3(PLACES[i].x, PLACES[i + 1].x + r, PLACES[i].y); float g = t - sqrt(max(r * r - dot(o, o), 0.) / w), m = dot(c, d);
        if (m <= 0. && dot(c, c) > r * r && d.y * g < c.y) continue;      // the whole ball is behind
        if (d.y * g < c.y) g = m - sqrt(max(m * m - dot(c, c) + r * r, 0.));
        near = min(near, max(g, 0.));
    }
    return near;
}
// Share of the rays that end at the face of such a cloud, by what it lets through: behind one that hides all, a white ball, nothing is asked. Its own fire stands there, and
// the coarse front volume cannot say what of a ray's light and smoke came before it: smoke before the ball stopped at that fire's edge, and the ball was a disc within a disc.
float ends(float through) { return 1. - smoothstep(0., .15, through); }
