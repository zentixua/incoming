// The matter engine in front of a point (the engine's MatterPicture, assets/matter/shaders/front.glsl): its light, display values as
// matter/lay.fsh lays them, and the share of the point seen through it. uv: place on the screen, len: distance from the
// eye along the ray.
// Linear light of matter over its cover, in the frame's display values.
vec3 matterShown(vec3 c) {
    c = pow(max(c + 0.15 * max(dot(c, vec3(0.2126, 0.7152, 0.0722)) - 1.0, 0.0), vec3(0.0)), vec3(0.4545455));
    float k = max(max(c.r, c.g), c.b);
    if (k > 0.6) c *= (0.6 + 0.4 * (1.0 - exp((0.6 - k) / 0.4))) / k;
    return c;
}
vec4 matterAt(sampler3D front, vec2 uv, float len) {
    return textureLod(front, vec3(uv, (log2(len + 1.0) * 31.0 / 12.0 + 0.5) / 37.0), 0.0);
}
vec4 matterFront(sampler3D front, vec2 uv, float len) {
    vec4 v = matterAt(front, uv, len);
    float cover = clamp(1.0 - v.a, 0.0, 1.0);
    return vec4(matterShown(v.rgb / max(cover, 1e-3)) * cover, 1.0 - cover);
}
// As the engine's front.glsl, which says why.
const float ENDS = 0.025;
float keptBefore(float v, float w, float p) {
    float share = clamp((1.5e-4 - log2(max(v, ENDS))) / (1.5e-4 - log2(max(w, ENDS))), 0.0, 1.0), k = pow(clamp(p, ENDS, 1.0), share);
    return clamp(max(p, k * smoothstep(ENDS, 0.06, k)), 0.0, 1.0);
}
// The same with the matter's own picture (composite.csh), seen up to world: the volume is coarse, so it only says what share of the
// matter stands before len; its shape and light are the picture's, and a fire behind smoke leaves no smooth disc in it.
// Where clouds (clouds: their light, and how much of them stands before len), panes or flames stand among the matter, the picture's light is with theirs in others, in display
// values (alpha: how much of the clouds' light): it is taken from there. By the volume's own light a missile's trail behind dust was painted in
// another colour than the dust round it, and stood in it as a pale column cut off where the clouds ended.
vec4 matterFrontSeen(sampler3D front, sampler2D picture, sampler2D others, vec4 clouds, vec2 uv, float len, float world) {
    vec4 v = matterAt(front, uv, len), w = matterAt(front, uv, max(world, len));
    // one pixel of both: which of the two holds the light changes from one to the next at a cloud's edge, and a mean of each summed to more than either
    ivec2 at = ivec2(uv * vec2(textureSize(picture, 0)));
    vec4 p = texelFetch(picture, at, 0), o = texelFetch(others, at, 0);
    float cover = 1.0 - keptBefore(v.a, w.a, p.a);
    vec3 share = clamp((v.rgb + 1e-5) / (w.rgb + 1e-5), 0.0, 1.0);
    return vec4(matterShown(p.rgb * share / max(cover, 1e-3)) * cover
        + max(o.rgb - clouds.rgb * o.a, 0.0) * share + clouds.rgb * clouds.a * o.a * cover / max(1.0 - p.a, 1e-3), 1.0 - cover);
}
// Of the light c that the game gives a thing at len, in display values, the share it has among the matter there. What the matter round it shows is its light times what soot or dust gives back, a sixth to
// a half; paper gives back .8 (est.), so in display values it is up to PALER times as bright. Matter counts as far as it hides what is behind it, over as long a way again as to the eye, or 20 m.
const float PALER = 1.7;
float litAmong(sampler3D front, vec2 uv, float len, vec3 c, float shown) {
    vec4 v = matterAt(front, uv, len), w = matterAt(front, uv, min(2.0 * len + 20.0, 15600.0));
    float among = clamp(1.0 - (w.a + 1e-3) / (v.a + 1e-3), 0.0, 1.0);
    vec3 there = matterShown(max(w.rgb - v.rgb, vec3(0.0)) / max(v.a - w.a, 1e-3));
    float most = PALER * max(there.r, max(there.g, there.b)), has = max(c.r, max(c.g, c.b));
    return mix(1.0, min(most / max(has, 1e-3), 1.0), among * shown);
}
