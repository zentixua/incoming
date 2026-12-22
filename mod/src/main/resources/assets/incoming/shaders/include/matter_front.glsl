// The matter engine in front of a point (client/matter MatterPicture, shaders/matter/front.glsl): its light, display values as
// matter/lay.fsh lays them, and the share of the point seen through it. uv: place on the screen, len: distance from the
// eye along the ray.
vec4 matterFront(sampler3D front, vec2 uv, float len) {
    vec4 v = textureLod(front, vec3(uv, (log2(len + 1.0) * 31.0 / 12.0 + 0.5) / 32.0), 0.0);
    float cover = clamp(1.0 - v.a, 0.0, 1.0);
    vec3 c = v.rgb / max(cover, 1e-3);
    c = pow(max(c + 0.15 * max(dot(c, vec3(0.2126, 0.7152, 0.0722)) - 1.0, 0.0), vec3(0.0)), vec3(0.4545455));
    float k = max(max(c.r, c.g), c.b);
    if (k > 0.6) c *= (0.6 + 0.4 * (1.0 - exp((0.6 - k) / 0.4))) / k;
    return vec4(c * cover, 1.0 - cover);
}
