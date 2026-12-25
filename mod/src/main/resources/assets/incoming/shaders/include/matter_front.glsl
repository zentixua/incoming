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
    return textureLod(front, vec3(uv, (log2(len + 1.0) * 31.0 / 12.0 + 0.5) / 32.0), 0.0);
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
vec4 matterFrontSeen(sampler3D front, sampler2D picture, vec2 uv, float len, float world) {
    vec4 v = matterAt(front, uv, len), w = matterAt(front, uv, max(world, len)), p = textureLod(picture, uv, 0.0);
    float cover = 1.0 - keptBefore(v.a, w.a, p.a);
    vec3 light = p.rgb * clamp((v.rgb + 1e-5) / (w.rgb + 1e-5), 0.0, 1.0) / max(cover, 1e-3);
    // where panes or a mushroom stand among the matter the picture keeps its light elsewhere
    if (max(p.r, max(p.g, p.b)) < 1e-6) light = v.rgb / max(1.0 - v.a, 1e-3);
    return vec4(matterShown(light) * cover, 1.0 - cover);
}
