#version 150

#moj_import <incoming:pall.glsl>
#moj_import <incoming:nuke.glsl>
#moj_import <incoming:scene.glsl>
#moj_import <incoming:see.glsl>
#moj_import <incoming:ball_air.glsl>
#moj_import <incoming:ball_light.glsl>

// The balls' light on the world at half resolution (client/fx/layer/BallHalf): texel t is frame pixel 2t, and has what fx_nuke would work out there: the light itself, what Minecraft lights a white
// block's face there with, and the surface it holds for. Light, shade and haze run evenly over a face, so the pixels between take it from their neighbours (fx_nuke_even); the
// colours of the blocks stay the frame's own.

uniform vec4 BallShade;
#moj_import <incoming:ball_face.glsl>

// world distance behind the pixel, of the nearest see-through surface in green (SceneDepth); how much of each ball a point sees (fx_nuke_soft)
uniform sampler2D Sampler1;
uniform sampler2D Sampler5;
uniform mat4 InvViewProj;
uniform vec3 PallForward;
uniform float FxSee;
// the frame's exposure (NukeLight) in x
uniform vec4 PallFlash;

// light, linear; light of the game on a white face, linear; the surface: distance (shadeNear, 1: none), its normal, 1: the nine pixels from this one on lie on it
out vec4 fragData[3];

// A light this much weaker than the frame's own moves no pixel by a tenth of a step of 255: display is the power 1/2.2 of it
const float LEAST = 5e-4;

void main() {
    ivec2 size = textureSize(Sampler1, 0), cell = ivec2(gl_FragCoord.xy), px = min(cell * 2, size - 1);
    fragData[0] = vec4(0.0);
    fragData[1] = vec4(1.0);
    fragData[2] = vec4(1.0, 0.5, 0.5, 0.0);
    float depth = pallScene(texelFetch(Sampler1, px, 0).r);
    // sky takes none, the hand under Iris is lit as the eye sees the ball
    if (depth >= 1e8 || pallHand(depth)) return;
    vec3 p = sceneAt(Sampler1, InvViewProj, PallForward, px, size), n = sceneNormal(Sampler1, InvViewProj, PallForward, px, size, p);
    vec4 shades = vec4(1.0);
    if (BallShade.x > 0.5) {
        shades = shadeSeen(texelFetch(Sampler5, min(cell, textureSize(Sampler5, 0) - 1), 0));
        // one ball: the alpha says something else
        if (BallShade.z > 0.5) shades = shades.rrrr;
    }
    vec3 open = faceOpen(p, n), added = ballLight(p, n, shades, flashOpening(nukeOpen(p - 0.5 * normalize(p))), BallShade.x * BallShade.y) * faceSeen(p);
    if (all(lessThan(added, open * (LEAST * PallFlash.x)))) added = vec3(0.0);
    float even = 1.0, slack = sceneSlack(InvViewProj, PallForward, size, depth), here = dot(p, n);
    for (int i = 0; i < 9 && even > 0.5; i++) {
        ivec2 at = min(px + ivec2(i % 3, i / 3), size - 1);
        vec2 there = texelFetch(Sampler1, at, 0).rg;
        if (abs(dot(sceneWay(InvViewProj, PallForward, at, size) * pallScene(there.r), n) - here) > slack) even = 0.0;
        // a pane or water before it
        if (FxSee > 0.5 && seeBehind(pallScene(there.r), pallScene(there.g))) even = 0.0;
    }
    fragData[0] = vec4(added, 1.0);
    fragData[1] = vec4(open, 1.0);
    fragData[2] = vec4(shadeNear(depth), sceneFolded(n), even);
}
