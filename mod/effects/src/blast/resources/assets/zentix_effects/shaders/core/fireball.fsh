#version 150

// A fireball (FireDraw): pictures 256 wide, 4 a row, premultiplied; from line 3072 on the motion from each to the next, 128 wide, 8 a row, up to
// 16 points of a picture either way.
uniform sampler2D Sampler0;
uniform sampler3D MatterFront;    // the smoke before each distance, coarse
uniform sampler2D MatterSeen;     // all of it as the frame shows it
uniform vec2 Screen;
uniform float Picture;
uniform float Fire;     // share of it that is still fire, the rest has gone into the smoke
uniform float Bright;   // of the glare
uniform float Glare;    // it reaches this many halves of a picture
uniform float Far;      // m from the eye
uniform vec4 Up;        // the sky's way over half the square, m, and the height of its middle over the ground
uniform float Fades;    // it thins into the ground over this height, m
uniform float Smoke;    // how far the smoke before it is shown

in vec2 uv;
out vec4 fragColor;

const vec2 SHEET = vec2(1024.0, 3840.0);

vec4 picture(float i, vec2 at) {
    vec2 p = clamp(at, 1.0 / 256.0, 255.0 / 256.0);
    return texture(Sampler0, (vec2(mod(i, 4.0), floor(i / 4.0)) + p) * 256.0 / SHEET);
}

// light of matter over its cover as the screen shows it (assets/matter/shaders/lay.fsh)
vec3 shown(vec3 c) {
    c = pow(max(c + 0.15 * max(dot(c, vec3(0.2126, 0.7152, 0.0722)) - 1.0, 0.0), vec3(0.0)), vec3(0.4545455));
    float k = max(max(c.r, c.g), c.b);
    return k > 0.6 ? c * (0.6 + 0.4 * (1.0 - exp((0.6 - k) / 0.4))) / k : c;
}

vec4 front(vec2 on, float s) {
    return textureLod(MatterFront, vec3(on, (log2(s + 1.0) * 31.0 / 12.0 + 0.5) / 37.0), 0.0);
}

// as the engine's assets/matter/shaders/front.glsl, which says why
const float ENDS = 0.025;
float keptBefore(float v, float w, float p) {
    float share = clamp((1.5e-4 - log2(max(v, ENDS))) / (1.5e-4 - log2(max(w, ENDS))), 0.0, 1.0), k = pow(clamp(p, ENDS, 1.0), share);
    return clamp(max(p, k * smoothstep(ENDS, 0.06, k)), 0.0, 1.0);
}

void main() {
    vec2 at = (uv * Glare + 1.0) * 0.5;
    float i = floor(Picture), next = min(i + 1.0, 47.0), m = Picture - i;
    vec4 fire = vec4(0.0);
    if (at.x > 0.0 && at.x < 1.0 && at.y > 0.0 && at.y < 1.0) {
        vec4 v = texture(Sampler0, (vec2(mod(i, 8.0), floor(i / 8.0)) * 128.0 + clamp(at, 1.0 / 128.0, 127.0 / 128.0) * 128.0 + vec2(0.0, 3072.0)) / SHEET);
        vec2 flow = (v.rg / max(v.a, 1e-3) - 0.5) * 2.0 * 16.0 / 256.0;
        fire = mix(picture(i, at - flow * m), picture(next, at + flow * (1.0 - m)), m);
    }
    // its own soot goes before its light: the volume holds that soot by now
    float light = max(fire.r, max(fire.g, fire.b)), cover = mix(min(light, fire.a), fire.a, Fire * Fire * Fire) * Fire;
    vec4 c = vec4(fire.rgb * Fire, cover);
    // glare of the eye and the lens (presentation)
    float d = length(uv), edge = 1.0 - smoothstep(0.55, 1.0, d);
    c.rgb += vec3(1.0, 0.62, 0.3) * Bright * edge * exp(-6.0 * d * d);
    c *= smoothstep(0.0, Fades, Up.w + dot(vec2(uv.x, -uv.y), Up.xy));
    if (Smoke > 0.0) {
        vec2 on = gl_FragCoord.xy / Screen;
        // the volume only says what share of the smoke stands before the fire: its shape and light are the picture's
        vec4 v = front(on, Far), w = front(on, 15600.0), p = textureLod(MatterSeen, on, 0.0);
        float hides = 1.0 - keptBefore(v.a, w.a, p.a);
        vec3 lit = p.rgb * clamp((v.rgb + 1e-5) / (w.rgb + 1e-5), 0.0, 1.0) / max(hides, 1e-3);
        c.rgb = c.rgb * (1.0 - hides * Smoke) + c.a * shown(lit) * hides * Smoke;
    }
    if (c.a < 0.002 && max(c.r, max(c.g, c.b)) < 0.002) discard;
    fragColor = c;
}
