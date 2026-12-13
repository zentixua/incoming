#version 150
// Temporal resolve: history reprojected by the matter's mean depth with the previous view, clamped to this frame's 3 x 3
// neighbourhood; off-screen or first frame takes the current value.
uniform sampler2D Current;
uniform sampler2D Stats;
uniform sampler2D History;
uniform mat4 InvViewProj;
uniform mat4 PrevViewProj;   // previous view-projection of points relative to this frame's eye
uniform float HistoryValid;
uniform float Blend;         // weight of this frame
in vec2 uv;
out vec4 fragColor;

void main() {
    ivec2 px = ivec2(gl_FragCoord.xy);
    vec4 cur = texelFetch(Current, px, 0);
    vec4 lo = cur;
    vec4 hi = cur;
    ivec2 size = textureSize(Current, 0);
    for (int y = -1; y <= 1; y++)
        for (int x = -1; x <= 1; x++) {
            vec4 c = texelFetch(Current, clamp(px + ivec2(x, y), ivec2(0), size - 1), 0);
            lo = min(lo, c);
            hi = max(hi, c);
        }
    vec4 st = texelFetch(Stats, px, 0);
    vec4 far = InvViewProj * vec4(uv * 2.0 - 1.0, 1.0, 1.0);
    vec3 dir = normalize(far.xyz / far.w);
    float depth = st.y > 1e-4 ? st.z : 1000.0;
    vec4 prev = PrevViewProj * vec4(dir * depth, 1.0);
    vec2 puv = prev.xy / prev.w * 0.5 + 0.5;
    bool ok = HistoryValid > 0.5 && prev.w > 0.0 && all(greaterThanEqual(puv, vec2(0.0))) && all(lessThanEqual(puv, vec2(1.0)));
    if (!ok) {
        fragColor = cur;
        return;
    }
    vec4 hist = clamp(texture(History, puv), lo, hi);
    fragColor = mix(hist, cur, Blend);
}
