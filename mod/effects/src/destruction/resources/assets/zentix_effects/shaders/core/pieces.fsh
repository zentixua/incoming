#version 150

#moj_import <fog.glsl>

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in float away;
in vec4 tint;
in vec2 at;
flat in float finer;

out vec4 fragColor;

void main() {
    vec4 color = texture(Sampler0, at, finer) * tint * ColorModulator;
    // as Sodium draws the world: the game's own program leaves out what is less than half there, and thin glass was gone from its smaller textures
    if (color.a < 0.1) discard;
    fragColor = linear_fog(color, away, FogStart, FogEnd, FogColor);
}
