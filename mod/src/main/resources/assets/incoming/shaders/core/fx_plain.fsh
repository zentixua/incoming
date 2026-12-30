#version 150

#moj_import <incoming:pall.glsl>
#moj_import <incoming:bloom.glsl>
#moj_import <incoming:see.glsl>
#moj_import <incoming:matter_front.glsl>
#moj_import <incoming:fx_pixel.glsl>

// The layer's squares where no smoke tube is among them (fx.fsh)
void main() {
    vec2 dx = dFdx(texCoord0), dy = dFdy(texCoord0);
    if (otherPass()) discard;
    layerPixel(dx, dy, false, vec4(0.0), eyeAt, viewDistance);
}
