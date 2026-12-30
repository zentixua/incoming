#version 150

#moj_import <incoming:pall.glsl>
#moj_import <incoming:nuke.glsl>
#moj_import <incoming:fx_balls.glsl>
#moj_import <incoming:bloom.glsl>
#moj_import <incoming:fx_corner.glsl>

void main() {
    layerCorner(false, Position / layerUnfold());
}
