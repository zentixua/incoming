#version 150

#moj_import <incoming:pall.glsl>
#moj_import <incoming:nuke.glsl>
#moj_import <incoming:fx_balls.glsl>
#moj_import <incoming:bloom.glsl>
#moj_import <incoming:fx_corner.glsl>

// smoke tube (FxQuads.tube, fx.fsh): UV0.x its number, its numbers in TubeData, TUBE_TEXELS a tube
uniform sampler2D TubeData;
flat out vec4 tubeA;
flat out vec4 tubeB;
flat out vec4 tubeAt;
flat out vec4 tubeOn;
flat out vec4 tubeLook;
flat out vec3 tubeAlbedo;
flat out vec3 tubeGlow;
flat out vec4 tubeVeil;
flat out float tubeSky;
// the air before the matter, as the engine has it (matter/march.csh AIR, AIRC, NEARC, FOG)
uniform vec4 TubeAir;
uniform vec4 TubeHaze;
uniform vec4 TubeNear;
uniform vec4 TubeFog;
const float TUBE_MODE = 52.0 / 127.0;
const int TUBE_TEXELS = 5;

vec4 tubeTexel(int i) {
    return texelFetch(TubeData, ivec2(i % 1024, i / 1024), 0);
}

float tubeAlong(float x) {
    if (abs(x) < 1e-4) return 1.0 - 0.5 * x;
    return (1.0 - exp(-x)) / x;
}

void main() {
    tubeA = vec4(0.0);
    tubeB = vec4(0.0);
    tubeAt = vec4(0.0);
    tubeOn = vec4(0.0);
    tubeLook = vec4(0.0);
    tubeAlbedo = vec3(0.0);
    tubeGlow = vec3(0.0);
    tubeVeil = vec4(0.0);
    tubeSky = 0.0;
    vec3 place = Position / layerUnfold();
    bool tube = abs(Normal.y - TUBE_MODE) < 0.004;
    if (tube) {
        int first = int(UV0.x + 0.5) * TUBE_TEXELS;
        tubeA = tubeTexel(first);
        tubeB = tubeTexel(first + 1);
        tubeAt = tubeTexel(first + 2);
        tubeOn = tubeTexel(first + 3);
        vec4 rest = tubeTexel(first + 4);
        int tint = int(rest.w);
        tubeLook = vec4(rest.x, fract(rest.y), rest.z, floor(rest.y) / 255.0);
        tubeAlbedo = vec3(float(tint & 255), float((tint >> 8) & 255), float((tint >> 16) & 255)) / 255.0;
        place = 0.5 * (tubeA.xyz + tubeB.xyz);
        // what the light map gives here is parted: the open sky's share goes to the sun and the sky, the rest is lamps' and burning cities'
        vec3 full = texelFetch(Sampler2, ivec2(0, 15), 0).rgb, under = texelFetch(Sampler2, ivec2(0, UV2.y / 16), 0).rgb;
        vec3 here = texelFetch(Sampler2, UV2 / 16, 0).rgb;
        tubeSky = pow(clamp(dot(under, LUMA) / max(dot(full, LUMA), 1e-3), 0.0, 1.0), 2.2);
        vec3 add = firelight(Sampler7, PallFireAt0, PallFire0, place) + firelight(Sampler8, PallFireAt1, PallFire1, place);
        here += add / max(1.0, dot(add, LUMA));
        tubeGlow = max(pow(here, vec3(2.2)) - pow(under, vec3(2.2)), vec3(0.0));
        float away = length(place);
        float air = exp(-away * (TubeAir.x * tubeAlong(place.y * TubeAir.w) + TubeAir.y + TubeAir.z));
        vec3 veil = mix(TubeHaze.rgb, TubeNear.rgb, air);
        if (TubeFog.y > 0.0) air *= 1.0 - smoothstep(TubeFog.x, TubeFog.y, mix(away, max(length(place.xz), abs(place.y)), step(0.5, TubeFog.z)));
        tubeVeil = vec4(veil * (1.0 - air), air);
    }
    layerCorner(tube, place);
}
