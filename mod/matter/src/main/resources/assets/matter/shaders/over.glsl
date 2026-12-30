// What finer cells take of a coarser level's speed (birth.csh, apron.csh, adv_u.csh). Needs body.glsl.
// The wind's eddies that cells of h metres can hold and those of H cannot.
vec3 gust(vec3 p, float h, float H) {
    vec3 v = vec3(0);
    for (int i = 0; i < 12; i++) {
        float n = length(GUST[i].xyz), w = clamp(1.5708 / (n * h) - 1., 0., 1.); if (w <= 0.) break; w -= clamp(1.5708 / (n * H) - 1., 0., 1.);
        if (w > 0.) v += SWAY[i].xyz * w * sin(dot(GUST[i].xyz, p) + GUST[i].w);
    }
    return v;
}
// Speed along a at p, a point of brick b in its cells, for finer cells of h metres: what the air there differs by from the wind of its level, over the wind of the asker's own. The coarse
// cell's speed as it is would blow over the ground as fast as many metres up. Of open faces alone: the ground's shut ones hold none, and each level took another quarter off
// the wind; one that a body covers is open and has the body's. A neighbour's faces are its own: this brick's copy of them may be of the last step.
float over(sampler3D t, sampler3D open_, int b, vec3 p, int a, vec3 h) {
    vec3 H = CELL[br[b].org.w], x = pos(b, p), s = p - .5; s[a] += .5; ivec3 i = ivec3(floor(s)); vec3 f = s - vec3(i); float sum = 0., all_ = 0., most = 0.;
    for (int n = 0, last = b < 0 ? -1 : 7; n <= last; n++) {      // the end is not known before it runs, or a compiler writes this out eight times at every call
        ivec3 o = oct(n), c = i + o; int d = b; find(d, c); ivec3 q = tex(d, c); vec3 w = mix(1. - f, f, vec3(o)); float k = w.x * w.y * w.z;
        if (k > 0. && whole(d, q, texelFetch(open_, q, 0))[a] > 0.) { sum += k * texelFetch(t, q, 0)[a]; all_ += k; if (a != 1) most += k * mean(vec3(x.x, (float(br[b].org.y * 16 + i.y + o.y) + .5) * H.y, x.z), H)[a]; }
    }
    if (all_ <= 1e-4) return 0.; sum /= all_; most /= all_;
    return sum + (most == 0. ? 0. : clamp(sum / most, 0., 1.) * (mean(x, h)[a] - most)) + gust(x, h.x, H.x)[a];       // sheltered air has no such profile
}
