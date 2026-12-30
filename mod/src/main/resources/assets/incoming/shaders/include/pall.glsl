// Laws several passes of the layer share: the air between the eye and a far thing, the frame's light from linear to screen, which distances
// behind a pixel are a world, the map of a fire storm (client/nuclear: Sight.Air, PallLight, NukeExposure hold the copies).
// albedo of water mist, linear, and its forward scattering after delta-Eddington (PallLight)
const vec3 PALL_MIST_W = vec3(0.9948032, 0.9964194, 0.9973450);
const float PALL_MIST_G = 0.4594595;
// Scale of the height of clean air in units of the haze height scale (Sight.HAZE_HEIGHT / AIR_HEIGHT)
const float PALL_AIR_HEIGHTS = 0.15;

// Mean over a segment of the attenuation share at its start, when the segment rises by x height scales: (1 − e^−x) / x
// (Sight.along). Going down more than 80 scales — as 80, so that exp does not overflow float (the limit is e^88): even at
// the smallest effects_scale 0.005 this is a descent of 480 blocks, more than the height of the world
float pallAlong(float x) {
    if (abs(x) < 1e-3) return 1.0 - 0.5 * x;
    float y = max(x, -80.0);
    return (1.0 - exp(-y)) / y;
}

// Thickness of air from the eye over t blocks along a ray with vertical share dy (Sight.Air.transmittance): near the eye —
// haze, clean air and weather — haze, clean, weather (1/block); kh — 1 / haze height scale (1/block). A segment behind the
// eye (t < 0) — empty
float pallAirDepth(float t, float dy, float haze, float clean, float weather, float kh) {
    float d = max(t, 0.0), rise = dy * d * kh;
    return d * (haze * pallAlong(rise) + clean * pallAlong(rise * PALL_AIR_HEIGHTS) + weather);
}

// Share of the light of a point at t blocks from the eye along a ray with vertical share dy, reaching through the air of the
// frame air (uniform PallAir: NukePass, Sight.Air in the model's blocks — effects_scale times smaller than meters): haze,
// clean air and weather at the eye, 1/block; 1 / haze height scale, 1/block. Haze in the distance: the mushroom, the pall and
// the wall fade into the sky behind them — through the air to them, which thins with height (a cap at 5 km is seen through
// the haze of the lower kilometers, not through 5 km of haze at ground level)
float pallAir(vec4 air, float t, float dy) {
    return exp(-pallAirDepth(t, dy, air.x, air.y, air.z, air.w));
}

// Airlight along view direction dir, on screen: the air's own light in front of distant matter. It is the sky vanilla
// draws there without its sun, moon and stars, computed from the frame's sky and fog colours, never sampled from the
// frame (a sampled frame carries the sun and nearby blocks into the cap). Vanilla's sky (LevelRenderer.renderSky,
// FogRenderer FOG_SKY): a disc 16 above the eye, radius 512, in the sky colour, fogged into the fog colour by its
// cylinder distance, smoothstep from 0 to the render distance; the vertex distance runs 16 at the centre to 512 at the
// rim, interpolated (the 45° fan's chords make the rim up to 8 % nearer, ignored); past the rim and below the horizon —
// the clear colour, the fog colour. Copy — NukeExposure.airLight
// (sky: vanilla's sky colour; fog: its fog colour, w the render distance)
vec3 pallAirLightOf(vec3 dir, vec3 sky, vec4 fog) {
    float across = length(dir.xz);
    if (dir.y <= 0.0 || across * 16.0 >= 512.0 * dir.y) return fog.rgb;
    float d = 16.0 + (512.0 - 16.0) * (16.0 * across / dir.y) / 512.0;
    return mix(sky, fog.rgb, d < fog.w ? smoothstep(0.0, fog.w, d) : 1.0);
}

// albedo of land (PallLight.LAND)
const float PALL_LAND = 0.2;

// Window of outside air near the eye (scene/view/OpenAir), blocks
const vec3 PALL_OPEN_SIZE = vec3(160.0, 64.0, 160.0);

// Distance to the world behind the pixel (SceneDepth), fit for the pall: sky, and also NaN, infinity and “behind the eye”
// (foreign LOD depth, far plane) — 1e9, there is no world behind the pixel. Otherwise the ray would go through kilometers
// of dust, or a NaN would get into the accumulated pall — a black frame.
float pallScene(float d) {
    if (d < 0.0) return 1e9;
    if (d < 1e8) return d;
    return 1e9;
}

// Nearer than this, a distance behind the pixel (SceneDepth) is the first-person hand, not the world. Vanilla draws the hand
// after the layer, over it; Iris draws it inside the world pass into world depth with its depth range × 0.125
// (HandRenderer.DEPTH), so at the layer its depth reads as 2n/(1 + n/f − 0.125·(1 − n/f)) ≤ 0.1143 m with the vanilla near
// plane n = 0.05 (any far plane f; PallHandTest). The world comes this close only at the screen edge of a wide view under a
// ceiling or wall a hand's breadth away, where the dust in front is centimetres thick and shows nothing either. The pall
// leaves the hand as vanilla does: no dust, no shadow, no history from it
const float PALL_HAND = 0.12;

bool pallHand(float d) {
    return d < PALL_HAND;
}

// A pall pixel is valid: light is finite (also in half precision of the frame), transmittance 0..1; NaN is not valid.
bool pallValid(vec4 v) {
    return all(lessThan(abs(v.rgb), vec3(6.0e4))) && v.a >= 0.0 && v.a <= 1.0;
}

// Light is computed in linear shares (transfer is linear in radiance); the Minecraft frame — screen values (sRGB
// without conversion): screen v is v^2.2 of linear (PallLight.GAMMA). A pure power: the conversion of a product is the product of conversions
float pallLinear(float v) {
    return pow(max(v, 0.0), 2.2);
}

vec3 pallLinear3(vec3 v) {
    return vec3(pallLinear(v.r), pallLinear(v.g), pallLinear(v.b));
}

float pallDisplay(float v) {
    return pow(max(v, 0.0), 0.4545455);
}

// display (pallShown): above-white light adds this share of its excess as white to all channels (film/eye overexposure);
// Rec. 709 luminance
const float PALL_CROSS = 0.15;
const vec3 PALL_LUMA = vec3(0.2126, 0.7152, 0.0722);

// presentation: a surface lit far above white (the ball's light on the world by day: tens of whites for seconds at 1 Mt a
// few km out) washes toward white as film and the eye do: channel c of a pixel of luminance lum moves toward lum by
// 1 − 1/lum. The added PALL_CROSS share alone keeps the colour's ratios however bright the light, so the hue-kept ceiling
// shows dark green leaves as neon green and shaded red earth as pink stripes
float pallOverWhite(float c, float lum) {
    if (lum <= 1.0) return c;
    return mix(c, lum, 1.0 - 1.0 / lum);
}
// the world lit above white, after the CROSS share: every channel washed by the pixel's own luminance (pallOverWhite)
vec3 pallWashWhite(vec3 lit) {
    float lum = dot(lit, PALL_LUMA);
    return vec3(pallOverWhite(lit.r, lum), pallOverWhite(lit.g, lum), pallOverWhite(lit.b, lum));
}

// The bright end of the lit world, linear: up to PALL_KNEE of white as it is, over it drawn together under white by the strongest channel, one share for all, so hue stays and what is
// brighter is still seen brighter: cut off at white, all blocks of lit land were one flat colour. The curve of the Khronos PBR Neutral tone mapper (2024) with an earlier knee; toward
// white it goes by pallWashWhite
const float PALL_KNEE = 0.6;
float pallUnder(float top) {
    if (top <= PALL_KNEE) return top;
    float room = 1.0 - PALL_KNEE;
    return 1.0 - room * room / (top + room - PALL_KNEE);
}

vec3 pallPeak(vec3 lit) {
    float top = max(max(lit.r, lit.g), lit.b);
    return lit * (pallUnder(top) / max(top, 1e-6));
}

// Film-like shoulder: display values to 0.6 unchanged, brighter smoothly approach 1 (same slope at 0.6). Frame clips
// above 1: at night fire-lit billows would merge into flat orange. Use brightest channel, scale others equally to
// preserve hue (independent channels turned white mist pink in ball light)
vec3 shoulder(vec3 c) {
    float m = max(max(c.r, c.g), c.b);
    if (m <= 0.6) return c;
    return c * ((0.6 + 0.4 * (1.0 - exp(-(m - 0.6) / 0.4))) / m);
}

// Display: pall material color is light light / opacity cover (source function for uniform material), converted to
// display and premultiplied by opacity; blends with world like other translucent frame content. Above white
// (fireball, incandescence, night glow): material light adds over background — displayed material no brighter than
// white; overexposure becomes pixel coverage (cover·L, capped at full pixel), colored by its light, PALL_CROSS toward white.
// Transmittance remains real: same background visible, overlaid light saturates toward white (frame RGBA16F,
// layer quads behind it take light from frame, fx.fsh: before). Otherwise a distant ball left with cover by air haze
// (10 km clear — 0.14) would be a pale sky patch however bright it shines. Copy — NukeExposure.pixel
vec3 pallShown(vec3 light, float cover) {
    float shownCover = cover;
    vec3 medium = light / max(cover, 1e-4);
    float lum = dot(medium, PALL_LUMA);
    if (lum > 1.0 && cover > 1e-4) {
        shownCover = min(cover * lum, 1.0);
        medium *= cover / shownCover;
    }
    medium += vec3(PALL_CROSS * max(dot(medium, PALL_LUMA) - 1.0, 0.0));
    return shoulder(vec3(pallDisplay(medium.r), pallDisplay(medium.g), pallDisplay(medium.b))) * shownCover;
}

// map level for the glow at height h: light from an area about 2h wide (FireStorm.glowLod)
float fireGlowLod(float h, float cell) {
    return log2(max(2.0 * max(h, 6.0) / cell, 1.0));
}

// place on the fire map under point xz, both it and ground zero at from the eye
vec2 fireUv(vec3 at, mat4 F, vec2 xz) {
    return (xz - at.xz) / (2.0 * F[0].x) + 0.5;
}

// FlashLight.opening: vanilla skylight brightness without an ambient floor. (est.) Aperture throughput.
float flashOpening(float sky) {
    float x = clamp(sky, 0.0, 1.0);
    return x / (4.0 - 3.0 * x);
}
