// Smoke probe P1 "matter grid": one strike's prescribed flow, the same law as client/fx/grid/StrikeFlow.java (world wind at
// height, the thermal as a Hill's spherical vortex, the ground outflow turned up block faces) plus the local wind among blocks
// (client/fx/grid/ProjectedWind.java, solved on the CPU and stored on a MAC grid: each texel holds its low x, y, z faces'
// velocity and the zone diffusivity, -1 for a solid block).
uniform float WindX[48];      // wind at height table: u_x, u_z (m/s) at heights WIND_TOP * (i / 47)^2 over the floor
uniform float WindZ[48];
uniform vec4 Vortex;          // thermal centre (world) and radius, m
uniform vec4 VortexV;         // drift x, rise w, drift z (m/s), 1 while the thermal rises
uniform vec4 Outflow;         // blast x, z, floor y (world, m), layer depth (m)
uniform vec2 OutflowR;        // wave dust radius r_g (m) and its rate (m/s), 0 without
uniform vec3 Mix;             // K_h, K_v of the air for this level (m^2/s), beta of K_t = beta R w
uniform vec3 LocalMin;        // local wind box min corner (world, m)
uniform vec3 LocalSize;       // its size in 1 m cells (0: none)
uniform sampler3D Local;      // RGBA32F, LocalSize: low-face u_x, u_y, u_z; zone K or -1 solid

const float WIND_TOP = 2000.0;

vec2 windAt(float y) {
    float h = clamp(y - Outflow.z, 0.0, WIND_TOP);
    float f = sqrt(h / WIND_TOP) * 47.0;
    int i = int(min(floor(f), 46.0));
    float r = f - float(i);
    return vec2(mix(WindX[i], WindX[i + 1], r), mix(WindZ[i], WindZ[i + 1], r));
}

bool inLocal(vec3 p) {
    vec3 q = p - LocalMin;
    return LocalSize.x > 0.0 && all(greaterThanEqual(q, vec3(0.0))) && all(lessThan(q, LocalSize));
}

vec4 localAt(ivec3 c) {
    return texelFetch(Local, clamp(c, ivec3(0), ivec3(LocalSize) - 1), 0);
}

bool blockSolid(vec3 p) {
    if (!inLocal(p)) return false;
    return localAt(ivec3(floor(p - LocalMin))).w < 0.0;
}

// the air's velocity component along axis at a face point p (the face's own component, as the CPU grid reads it)
float flowAxis(vec3 p, int axis) {
    vec3 v = vec3(0.0);
    vec2 w = windAt(p.y);
    if (inLocal(p)) {
        // the face p lies on: its axis coordinate rounds to the face, the others floor to the cell
        vec3 q = p - LocalMin;
        ivec3 c = ivec3(floor(q));
        if (axis == 0) c.x = int(floor(q.x + 0.5));
        if (axis == 1) c.y = int(floor(q.y + 0.5));
        if (axis == 2) c.z = int(floor(q.z + 0.5));
        vec4 l = localAt(c);
        v = vec3(l.x, l.y, l.z);
        w = vec2(v.x, v.z);
    } else {
        v = vec3(w.x, 0.0, w.y);
    }
    if (VortexV.w > 0.5) {
        float a = Vortex.w;
        float u = VortexV.y;
        vec3 r = p - Vortex.xyz;
        float r2 = dot(r, r);
        float a2 = a * a;
        float rho = length(r.xz);
        float vr;
        float vz;
        if (r2 < a2) {
            vz = 1.5 * u * (1.0 - r2 / a2 - rho * rho / a2) + u;
            vr = 1.5 * u * rho * r.y / a2;
            v.x = VortexV.x;
            v.z = VortexV.z;
        } else {
            float rr = sqrt(r2);
            float a3r3 = a2 * a / (r2 * rr);
            vz = u * (a3r3 - 1.5 * a3r3 * rho * rho / r2);
            vr = 1.5 * u * a3r3 * rho * r.y / r2;
            v.x += (VortexV.x - w.x) * a3r3;
            v.z += (VortexV.z - w.y) * a3r3;
        }
        v.y += vz;
        if (rho > 1e-6) {
            v.x += vr * r.x / rho;
            v.z += vr * r.z / rho;
        }
    }
    if (OutflowR.y > 0.0) {
        vec2 r = p.xz - Outflow.xy;
        float rl = length(r);
        if (rl > 1e-6) {
            float q = rl / OutflowR.x;
            float ur = OutflowR.y * exp(-max(0.0, p.y - Outflow.z) / Outflow.w);
            if (q < 2.0) ur *= q;
            else ur *= 8.0 / (q * q);
            float ox = ur * r.x / rl;
            float oz = ur * r.y / rl;
            // the outflow turns up a block face it meets (StrikeFlow.deflectAt)
            if (ox != 0.0 && blockSolid(vec3(floor(p.x + sign(ox)) + 0.5, p.y, p.z))) {
                v.y += abs(ox);
                ox = 0.0;
            }
            if (oz != 0.0 && blockSolid(vec3(p.x, p.y, floor(p.z + sign(oz)) + 0.5))) {
                v.y += abs(oz);
                oz = 0.0;
            }
            v.x += ox;
            v.z += oz;
        }
    }
    if (axis == 0) return v.x;
    if (axis == 1) return v.y;
    return v.z;
}

// horizontal or vertical eddy diffusivity at p (StrikeFlow.diffusivity plus the zone's)
float mixAt(vec3 p, int axis) {
    float k = axis == 1 ? Mix.y : Mix.x;
    if (VortexV.w > 0.5) {
        float r = length(p - Vortex.xyz) / Vortex.w;
        float s = 0.0;
        if (r < 1.0) s = 1.0;
        else if (r < 1.5) {
            float u = (r - 1.0) / 0.5;
            s = 1.0 - u * u * (3.0 - 2.0 * u);
        }
        k += Mix.z * Vortex.w * VortexV.y * s;
    }
    if (inLocal(p)) k += max(localAt(ivec3(floor(p - LocalMin))).w, 0.0);
    return k;
}
