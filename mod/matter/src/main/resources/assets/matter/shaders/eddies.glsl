// The eddies of a cloud that rises as one ring. In cells of a fifteenth of its radius the air is too smooth to break up by itself, and what the cloud's law asks of it (roll, force.csh) smooths it further. So they were worked out
// once in fine cells (tools/bake_fx/eddies.py): a ball of hot gas that rises, in its own measure, lengths over its radius, speeds over its rise, time as radii risen. In that measure every such ball is the same one and its eddies stay
// as strong and as large (Turner 1957), so in life they grow with the cloud, get fewer and slower. What is kept is the air's motion less that of the ring, which the law gives.
layout(binding = 5) uniform sampler3D EDDIES;
uniform vec4 SWIRLS, RISEN;                 // how far each cloud's have come, 0 to 1, and by how many of its radii it has risen
const float SIDE = 32., FRAMES = 28., EVERY = .2, REACH = 1.6, MOST = 2.;      // as the tool wrote them: places across a frame, frames, radii risen from one to the next, half the box in radii, the fastest over the rise
// presentation: so many times as strong as in that ball. Cells of a fifteenth of the radius smear smoke into the creases, and it is so thick (some twenty optical depths a cell) that a trace of it hides all behind: by their own
// strength the skin went out and in by half as much as the ball's, and the cap was an egg from 10 to 15 s of 15 kt. Less of it from THINS to THIN radii risen (by eye: the crown of the grown cap stood up less so; the smoke is as thick then).
const float DEEPER = 1.5, THINS = 3., THIN = 4.5;
vec3 eddies(vec3 q, int i) {
    if (SWIRLS[i] <= 0. || max(max(abs(q.x), abs(q.y)), abs(q.z)) >= REACH) return vec3(0); float c = cos(TURNS[i]), s = sin(TURNS[i]);
    vec3 p = vec3(c * q.x - s * q.z, q.y, s * q.x + c * q.z) / (2. * REACH) + .5; float t = RISEN[i] / EVERY, k = floor(t), z = clamp(p.z * SIDE, .5, SIDE - .5);
    vec3 v = mix(textureLod(EDDIES, vec3(p.xy, (z / SIDE + mod(k, FRAMES)) / FRAMES), 0.).xyz, textureLod(EDDIES, vec3(p.xy, (z / SIDE + mod(k + 1., FRAMES)) / FRAMES), 0.).xyz, t - k) * (255. / 127.) - 128. / 127.;
    return mix(DEEPER, 1., smoothstep(THINS, THIN, RISEN[i])) * SWIRLS[i] * MOST * vec3(c * v.x + s * v.z, v.y, c * v.z - s * v.x);
}
