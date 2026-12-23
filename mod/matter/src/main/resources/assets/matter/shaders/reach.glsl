uniform float REACH;                        // as far as matter is drawn, m
// DIST holds depth along the view's axis (SceneDepth); the matter is measured along the ray. d: the ray, length 1.
float reach(float depth, vec3 d) { vec4 a = RAYS * vec4(0., 0., 1., 1.); return depth / max(dot(d, normalize(a.xyz / a.w)), .05); }
