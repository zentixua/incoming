#version 150

// World distance behind pixel along view axis (scene/view/SceneDepth): nearer of Minecraft depth and LOD-mod depth,
// Distant Horizons or Voxy (Sampler1, LodDepth); sky is 1e9. With see-through surfaces (SeeThrough): the
// opaque world (Sampler0, its depth before translucent terrain) hides the layer, the nearest translucent surface (Sampler2)
// tints what lies behind it. Without them all depth samplers hold the world's depth: the main path exactly.
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
// depth with translucent terrain (BLEND — the world's now; Fabulous — the translucent target's)
uniform sampler2D Sampler2;
// the see-through surfaces (SeeThrough, scene_see): own light X (rgb), transmittance T (a); T 0 — covered, not see-through
uniform sampler2D Sampler3;
// the world's depth before the frame's flames and right after them (OwnLight); the same texture: none
uniform sampler2D Sampler4;
uniform sampler2D Sampler5;

uniform mat4 InvProj;
uniform mat4 LodInvProj;
// x: 1 if LOD mod rendered this frame; y: 1 if its NDC depth is −1..1 (otherwise 0..1); z: its depth without LOD;
// w: 1 if mod also writes LOD into Minecraft depth, clamped to its far plane (Voxy without shaderpack)
uniform vec4 LodDepth;
// depth the LOD mod uses to mark pixels where Minecraft rendered (Voxy: near plane); −1 means no marker
uniform float LodWorld;
// x: SeeThrough.Mode — 0 none, 1 BLEND, 2 FABULOUS
uniform vec4 See;
// the game's clouds that its fog has made one with the sky (SceneDepth.clouds): up in the view (xyz), and past what distance (w); 0: none
uniform vec4 CloudUp;
// x, y: from where to where they stand, blocks over the eye; z: 1 if the fog is a cylinder; w: past what distance the land is one with the sky too, 0: nowhere
uniform vec4 CloudAt;
// Two 24-bit depth steps below 1: only clamped LOD is this close to Minecraft far plane (Voxy
// blit_texture_depth_cutout: FAR − 2/(2²⁴−1) in NDC); blocks within render distance are an order closer
const float PINNED = 1.0 - 2.0 / 16777215.0;

// r: the distance that hides the layer; g: to the nearest surface, see-through or not (the world's where there is none)
// one array: two outputs with numbers of their own need OpenGL 3.3, the game 3.2
out vec4 fragData[2];
#define fragColor fragData[0]
// the first of them behind a flame
#define bare fragData[1].r

float along(mat4 inverseProjection, vec2 ndc, float z) {
    vec4 view = inverseProjection * vec4(ndc, z, 1.0);
    return -view.z / view.w;
}

// distance behind the pixel in a Minecraft depth texture, merged with LOD depth
float worldAt(vec2 uv, vec2 ndc, float depth) {
    // clamped LOD is not a far-plane wall: LOD depth supplies its distance
    bool pinned = LodDepth.w > 0.5 && depth >= PINNED;
    float dist = depth >= 1.0 || pinned ? 1e9 : along(InvProj, ndc, depth * 2.0 - 1.0);
    // world must be in front of eye and at finite distance; otherwise (NaN, infinity, behind eye) sky: pall/effects
    // layer use world distance directly, so NaN here becomes a black frame pixel
    if (!(dist > 0.0 && dist < 1e8)) dist = 1e9;
    if (LodDepth.x > 0.5) {
        // nearest texel, not neighbor blend: at a hill edge, blending LOD with sky/world marker gives a distance
        // belonging to nothing in frame
        float lod = texelFetch(Sampler1, ivec2(uv * vec2(textureSize(Sampler1, 0))), 0).r;
        if (abs(lod - LodDepth.z) > 1e-7 && abs(lod - LodWorld) > 1e-7) {
            float far = along(LodInvProj, ndc, LodDepth.y > 0.5 ? lod * 2.0 - 1.0 : lod);
            // near LOD far plane or with foreign projection (wrong matrix/depth range), LOD lies behind
            // eye or infinitely far away: no LOD for this pixel
            if (far > 0.0 && far < 1e8) dist = min(dist, far);
        }
    }
    return dist;
}

// a cloud or land that far has the sky's colour and is seen by nobody, but its depth would cut a hole into the smoke behind it
bool unseen(vec2 ndc, float depth) {
    if (CloudUp.w <= 0.0 || depth >= 1.0) return false;
    vec4 view = InvProj * vec4(ndc, depth * 2.0 - 1.0, 1.0);
    vec3 at = view.xyz / view.w;
    float up = dot(at, CloudUp.xyz), far = CloudAt.z > 0.5 ? max(length(at - up * CloudUp.xyz), abs(up)) : length(at);
    if (CloudAt.w > 0.0 && far > CloudAt.w) return true;
    return far > CloudUp.w && up > CloudAt.x && up < CloudAt.y;
}

void main() {
    ivec2 px = ivec2(gl_FragCoord.xy);
    vec2 uv = gl_FragCoord.xy / vec2(textureSize(Sampler0, 0));
    vec2 ndc = uv * 2.0 - 1.0;
    float depth = texelFetch(Sampler0, px, 0).r;
    if (unseen(ndc, depth)) depth = 1.0;
    float dist = worldAt(uv, ndc, depth);
    float surface = dist, hard = depth;
    if (See.x > 0.5) {
        float near = texelFetch(Sampler2, px, 0).r;
        if (unseen(ndc, near)) near = 1.0;
        float seen = worldAt(uv, ndc, near);
        if (seen < dist * 0.9995 - 0.005) {
            surface = seen;
            // not a see-through surface (fully covered, depth only, or drawn after translucent terrain): it hides the
            // layer as the world does
            if (texelFetch(Sampler3, px, 0).a < 0.5 / 255.0) {
                dist = seen;
                hard = near;
            }
        }
    }
    fragColor = vec4(dist, surface, 0.0, 1.0);
    // what hides the layer here is a flame's own depth, to the bit: smoke shines through it, and goes on to the world
    float flame = texelFetch(Sampler5, px, 0).r, was = texelFetch(Sampler4, px, 0).r;
    bare = hard == flame && was != flame ? worldAt(uv, ndc, was) : dist;
    // the layer's hardware depth: the opaque world, and what hides the layer in front of it
    gl_FragDepth = hard;
}
