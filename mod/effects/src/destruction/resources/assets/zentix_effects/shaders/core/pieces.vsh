#version 150

#moj_import <light.glsl>
#moj_import <fog.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler2;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 ChunkOffset;
uniform int FogShape;

out float away;
out vec4 tint;
out vec2 at;
flat out float finer;

void main() {
    vec3 pos = Position + ChunkOffset;
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);
    away = fog_distance(pos, FogShape);
    // over the light: this block's texture is read without its smaller ones (face.csh)
    finer = (UV2.x & 256) != 0 ? -16.0 : 0.0;
    tint = Color * minecraft_sample_lightmap(Sampler2, ivec2(UV2.x & 255, UV2.y));
    at = UV0;
}
