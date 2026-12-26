// Light of the matter in front of a point at distance s behind the screen place uv, and the share of the point seen through it.
// 37 slices, each a third deeper than the one before, to 15.6 km: whoever watches a great burst from ten needs all its smoke by depth, for past the last slice everything stands before everything.
uniform sampler3D MatterFront;
// Share of the scene seen through the part of the matter before a thing: v is the volume's share up to it, w up to the world, p the finished picture's (fx's matter_front.glsl
// and the blasts' fireball.fsh hold the same). A ray ends when it sees ENDS of the scene, and past its end says 0. So every share is held from below at that: between a texel of
// .03 and one of 0 the logarithm would leap threefold, a straight edge on the screen in whatever stands among dense matter. Through what hides all but ENDS nothing shines.
const float ENDS = 0.025;
float keptBefore(float v, float w, float p) {
    float share = clamp((1.5e-4 - log2(max(v, ENDS))) / (1.5e-4 - log2(max(w, ENDS))), 0.0, 1.0), k = pow(clamp(p, ENDS, 1.0), share);
    return clamp(max(p, k * smoothstep(ENDS, 0.06, k)), 0.0, 1.0);
}
vec4 matterBefore(vec2 uv, float s) { return textureLod(MatterFront, vec3(uv, (log2(s + 1.) * 31. / 12. + .5) / 37.), 0.); }
