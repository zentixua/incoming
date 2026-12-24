#version 150

// Source share visible in frame (client/fx/layer/SourceProbes): world distance behind pixel (SceneDepth,
// including Distant Horizons LOD) at screen source center and around its upper half-circle, versus
// front-half distance. Outside frame: 1, caller rays decide visibility there. World depth misses volumes: a
// Wilson shell or another fireball in front of the source is taken here inside and outside the frame (nuke.glsl, as for layer quads), the
// matter engine's clouds inside it (matter_front.glsl).
#moj_import <incoming:pall.glsl>
#moj_import <incoming:nuke.glsl>
#moj_import <incoming:see.glsl>
#moj_import <incoming:matter_front.glsl>

uniform sampler2D Sampler0;
// see-through surfaces in front of the world (see.glsl): their own light and transmittance (SceneDepth.bindSee: own texture
// unit), their distance in the world distance texture (g); FxSee 1 — present this frame
uniform sampler2D FxGlass;
uniform float FxSee;
// the matter engine in front of points (MatterPass.bindFront), and its share of the frame (0: none)
uniform sampler3D MatterFront;
uniform float MatterFrontOn;

// eye view and frame projection
uniform mat4 SourceView;
uniform mat4 SourceProj;
// pixel angle, rad
uniform float Pixel;
// fireballs and Wilson clouds of the frame (nuke.glsl)
uniform mat4 NukeAt;
uniform mat4 NukeLook;
uniform mat4 NukeShell;

in vec3 center;
in float radius;

out vec4 fragColor;

// probe-circle radius share (like block rays, FarBlasts.RING); center/sides/top: ground below source itself hides
// disk bottom
const float RING = 0.7;
const int TAPS = 6;
const vec2 TAP[TAPS] = vec2[TAPS](vec2(0.0, 0.0), vec2(1.0, 0.0), vec2(0.7071, 0.7071), vec2(0.0, 1.0), vec2(-0.7071, 0.7071),
        vec2(-1.0, 0.0));
// front half/softness in radii like layer body (FarSprites.BALL_FRONT, BODY_SOFT), at least
// half a block: projectile plume radius 0.2–0.6 gives fractions of a block, finer than distant/DH LOD depth, causing glare flicker
const float FRONT = 0.5, SOFT = 0.25, MIN_BLOCKS = 0.5;

void main() {
    vec4 view = SourceView * vec4(center, 1.0);
    // distance along view axis, as in SceneDepth
    float d = -view.z, seen = 1.0;
    if (d > 0.0) {
        vec4 clip = SourceProj * view;
        vec2 size = vec2(textureSize(Sampler0, 0));
        vec2 at = (clip.xy / clip.w * 0.5 + 0.5) * size;
        float ring = RING * radius / (length(view.xyz) * Pixel);
        float front = d - max(FRONT * radius, MIN_BLOCKS), soft = max(SOFT * radius, MIN_BLOCKS), sum = 0.0;
        int n = 0;
        for (int k = 0; k < TAPS; k++) {
            vec2 p = at + TAP[k] * ring;
            if (any(lessThan(p, vec2(0.0))) || any(greaterThanEqual(p, size))) continue;
            // behind a see-through surface the source shines through by its transmittance
            float through = 1.0;
            if (FxSee > 0.5 && seeBehind(front, texelFetch(Sampler0, ivec2(p), 0).g)) through = texelFetch(FxGlass, ivec2(p), 0).a;
            sum += clamp((texelFetch(Sampler0, ivec2(p), 0).r - front) / soft, 0.0, 1.0) * through;
            // not n++: Veil (bundled by Sable) rebuilds shaders through glsl-processor 0.2.3, which drops the semicolon after n++
            n += 1;
        }
        if (n > 0) seen = sum / float(n);
        // the engine's dust up to the source front, at the source's place on the screen (off it — at the nearest edge)
        if (MatterFrontOn > 0.0) {
            vec2 uv = clamp(at / size, vec2(0.0), vec2(1.0));
            seen *= mix(1.0, matterFront(MatterFront, uv, max(length(center) - radius, 0.0)).a, MatterFrontOn);
        }
    }
    // other balls and shells up to the source; its own ball hides nothing of it
    float len = length(center);
    if (len > radius) seen *= nukeThrough(NukeAt, NukeLook, NukeShell, center / len, len, true);
    fragColor = vec4(seen, 0.0, 0.0, 1.0);
}
