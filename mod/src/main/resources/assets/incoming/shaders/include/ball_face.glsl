// A face of the world in the balls' light: what Minecraft lights it with, and the air before it (fx_nuke, fx_nuke_half); after pall.glsl, scene.glsl, ball_light.glsl and the program's
// own BallShade.

// air haze and the frame's fog: extinction, fog start and end, shape
uniform vec4 Haze;
// light of the open sky on a white block, on screen, and Minecraft's shade of the faces
uniform vec3 PallOpenSky;
uniform vec4 PallFaceShade;
// Minecraft's light map of this frame: block light across, skylight up
uniform sampler2D Sampler2;

// Minecraft's own light on a white block's face at p, normal n, on screen: its light map at the sky and block light of the air before the face, smoothed over the four
// nearest cells that are air, as the game smooths it. Past the window round the eye the open sky's
vec3 faceLight(vec3 p, vec3 n) {
    vec3 q = p - PallOpenAt.xyz + 0.45 * n, a = abs(n), u = vec3(1.0, 0.0, 0.0), v = vec3(0.0, 0.0, 1.0);
    if (PallOpenAt.w < 0.5 || any(lessThan(q, vec3(1.0))) || any(greaterThan(q, PALL_OPEN_SIZE - 1.0))) return PallOpenSky;
    if (a.x > max(a.y, a.z)) u = vec3(0.0, 1.0, 0.0);
    if (a.z > max(a.x, a.y)) v = vec3(0.0, 1.0, 0.0);
    vec3 low = q - 0.5 * (u + v);
    vec2 part = fract(vec2(dot(low, u), dot(low, v))), sum = vec2(0.0);
    float weight = 0.0;
    for (int i = 0; i < 4; i++) {
        vec2 o = vec2(float(i & 1), float(i >> 1)), side = abs(1.0 - o - part);
        vec4 cell = texelFetch(PallOpen, (ivec3(floor(low + o.x * u + o.y * v)) + ivec3(PallOpenWrap)) % ivec3(PALL_OPEN_SIZE), 0);
        // rubble before a wall still drawn: the wall's light was that of the air there (OpenAir.late, under 255)
        vec2 t = vec2(max(cell.r, cell.a * step(cell.a, 0.998)), cell.g);
        // a cell in a wall holds no light and says nothing of the room
        float w = side.x * side.y * step(0.03, max(t.r, t.g)) + 1e-5;
        sum += w * t;
        weight += w;
    }
    return textureLod(Sampler2, (sum.yx / weight * 15.0 + 0.5) / 16.0, 0.0).rgb;
}

// Light Minecraft gives a white block's face at p, linear. What the pixel's own light was, so that the ball lights the block's colour: planks of a dim room by the open sky's light
// were almost black, and the light through a window lay on them as a dull stain. Without shadows it stays so: there the room's dimness itself holds the ball's light back
vec3 faceOpen(vec3 p, vec3 n) {
    return pallLinear3(mix(PallOpenSky, max(faceLight(p, n), vec3(0.1)), BallShade.x * BallShade.y) * faceShade(PallFaceShade, n));
}

// Share of the balls' light on the world at p that the haze and Minecraft's fog before it let through: they hide it as they hide the surface
float faceSeen(vec3 p) {
    float fd = length(p);
    if (Haze.w > 0.5) fd = max(length(p.xz), abs(p.y));
    return exp(-Haze.x * length(p)) * (1.0 - smoothstep(Haze.y, Haze.z, fd));
}
