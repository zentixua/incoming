// Light of the matter in front of a point at distance s behind the screen place uv, and the share of the point seen through it.
uniform sampler3D MatterFront;
vec4 matterBefore(vec2 uv, float s) { return textureLod(MatterFront, vec3(uv, (log2(s + 1.) * 31. / 12. + .5) / 32.), 0.); }
