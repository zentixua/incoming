// Where smoke is the cap of a great cloud whose fire is out, or later its stem, 0 to 1: there it is lit by its own lobes (light.csh) and its cells show a little of their parents (look.csh), and the march takes the light of the drawn knobs away (GRAIN). By the
// march's own rule (`great` and `lobed` of march.csh, for smoke), or one of them would go without the other: by the cloud's body, which goes as its event ends, the cap would have lost both lights at once (15 kt: at 381 s).
uniform vec3 EASE[3];                       // where the great lobes of the two youngest clouds are, and how far their fire is out; then the same of the stems' own light (MatterPicture.ease)
uniform vec4 YOUNGEST;                      // the youngest cloud: middle, radius of its skin (SKIN[0] of the march)
float eased(int k, float y) { return EASE[k].x * clamp((y - EASE[k].y) * EASE[k].z, 0., 1.); }
float under(int k, float y) { return 1. - clamp((y - EASE[k].y) * EASE[k].z, 0., 1.); }      // how far a height is under a cloud's cap, its fire out or not
float grown(vec3 p, float cell) { return max(max(eased(0, p.y), eased(1, p.y)), eased(2, p.y)) * smoothstep(10., 30., cell * (2. - smoothstep(.9, 1.1, distance(p.xz, YOUNGEST.xz) / max(YOUNGEST.w, 1e-3)))); }
