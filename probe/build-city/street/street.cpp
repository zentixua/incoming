// Gas equations (Euler) in three dimensions over a town of rigid houses, for the front's share in streets. Second order by halves of space (Strang), limited slopes (van Leer 1979), HLLC fluxes (Toro). g++ -O3 -march=native -fopenmp
// ./street tnt|long <cell m> <houses 0|1> : peak (kPa) and push (Pa s) at the gauges. Houses 12 x 12, 12 high, streets of 6. tnt: 1000 kg on the crossing at 0,0, a quarter of it worked. long: a wave of 34.5 kPa for 0.75 s from the left.
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <cmath>
#include <vector>
#include <algorithm>
typedef float R;
struct S { R r, u, v, w, p; };
static const R G = 1.4f, P0 = 101325, R0 = 1.2f;
static int nx, ny, nz; static R h;
static std::vector<S> q; static std::vector<char> wall;
static inline long at(int x, int y, int z) { return ((long) x * nz + z) * ny + y; }
static bool house(double x, double y, double z, bool lng) {
  if (y > 12) return false;
  if (lng) { x -= 27; z += 9; if (x < 0 || x > 54 - 6) return false; z = fmod(z, 18); x = fmod(x, 18); return x < 12 && z > 3 && z < 15; }
  x = fmod(x + .5, 18); z = fmod(z + .5, 18); return x > 3 && x < 15 && z > 3 && z < 15;
}
static inline R lim(R a, R b) { return a * b <= 0 ? 0 : 2 * a * b / (a + b); }
static inline void flux(const S& a, const S& b, R* f) { // HLLC, u across
  R ca = std::sqrt(G * a.p / a.r), cb = std::sqrt(G * b.p / b.r), pm = std::max((R) 0, (R) .5 * (a.p + b.p) - (R) .125 * (b.u - a.u) * (a.r + b.r) * (ca + cb));
  R qa = pm > a.p ? std::sqrt(1 + (G + 1) / (2 * G) * (pm / a.p - 1)) : 1, qb = pm > b.p ? std::sqrt(1 + (G + 1) / (2 * G) * (pm / b.p - 1)) : 1;
  R sa = a.u - ca * qa, sb = b.u + cb * qb, sm = (b.p - a.p + a.r * a.u * (sa - a.u) - b.r * b.u * (sb - b.u)) / (a.r * (sa - a.u) - b.r * (sb - b.u));
  const S& s = sm >= 0 ? a : b; R k = sm >= 0 ? sa : sb, e = s.p / (G - 1) + (R) .5 * s.r * (s.u * s.u + s.v * s.v + s.w * s.w);
  R U[5] = {s.r, s.r * s.u, s.r * s.v, s.r * s.w, e}; R F[5] = {U[1], U[1] * s.u + s.p, U[1] * s.v, U[1] * s.w, s.u * (e + s.p)};
  if ((sm >= 0 && sa >= 0) || (sm < 0 && sb <= 0)) { memcpy(f, F, sizeof F); return; }
  R c = s.r * (k - s.u) / (k - sm), V[5] = {c, c * sm, c * s.v, c * s.w, c * (e / s.r + (sm - s.u) * (sm + s.p / (s.r * (k - s.u))))};
  for (int i = 0; i < 5; i++) f[i] = F[i] + k * (V[i] - U[i]);
}
static S in; static bool inflow;
static void line(S* a, const char* w, int n, R d, bool lowMirror, bool isX, bool highMirror) { // a[2..n+1], two ghosts each side; u is along
  static thread_local std::vector<S> lo, hi; static thread_local std::vector<R> F; lo.resize(n + 4); hi.resize(n + 4); F.resize(5 * (n + 5));
  for (int g = 0; g < 2; g++) { if (isX && inflow) a[1 - g] = in; else { a[1 - g] = a[lowMirror ? 2 + g : 2]; if (lowMirror) a[1 - g].u = -a[1 - g].u; } a[n + 2 + g] = a[highMirror ? n + 1 - g : n + 1]; if (highMirror) a[n + 2 + g].u = -a[n + 2 + g].u; }
  auto sol = [&](int i) { return i >= 2 && i < n + 2 && w[i - 2]; };
  for (int i = 1; i < n + 3; i++) {
    if (sol(i)) continue;
    S l = a[i - 1], r = a[i + 1]; if (sol(i - 1)) { l = a[i]; l.u = -l.u; } if (sol(i + 1)) { r = a[i]; r.u = -r.u; }
    const S& c = a[i]; S g = {lim(c.r - l.r, r.r - c.r), lim(c.u - l.u, r.u - c.u), lim(c.v - l.v, r.v - c.v), lim(c.w - l.w, r.w - c.w), lim(c.p - l.p, r.p - c.p)};
    S m = {c.r - d / 2 * (c.u * g.r + c.r * g.u), c.u - d / 2 * (c.u * g.u + g.p / c.r), c.v - d / 2 * c.u * g.v, c.w - d / 2 * c.u * g.w, c.p - d / 2 * (c.u * g.p + G * c.p * g.u)};
    if (m.r < .05f * c.r || m.p < .05f * c.p) { m = c; g = {0, 0, 0, 0, 0}; }
    lo[i] = {m.r - g.r / 2, m.u - g.u / 2, m.v - g.v / 2, m.w - g.w / 2, m.p - g.p / 2}; hi[i] = {m.r + g.r / 2, m.u + g.u / 2, m.v + g.v / 2, m.w + g.w / 2, m.p + g.p / 2};
    if (lo[i].r <= 0 || lo[i].p <= 0 || hi[i].r <= 0 || hi[i].p <= 0) lo[i] = hi[i] = m;
  }
  for (int i = 2; i < n + 3; i++) { bool s = sol(i - 1), t = sol(i); if (s && t) continue; S l, r; if (!s) l = hi[i - 1]; if (!t) r = lo[i]; if (s) { l = r; l.u = -l.u; } if (t) { r = l; r.u = -r.u; } flux(l, r, &F[5 * i]); }
  for (int i = 2; i < n + 2; i++) {
    if (sol(i)) continue;
    S& c = a[i]; R U[5] = {c.r, c.r * c.u, c.r * c.v, c.r * c.w, c.p / (G - 1) + (R) .5 * c.r * (c.u * c.u + c.v * c.v + c.w * c.w)};
    for (int k = 0; k < 5; k++) U[k] -= d * (F[5 * (i + 1) + k] - F[5 * i + k]);
    U[0] = std::max(U[0], (R) 1e-3); c.r = U[0]; c.u = U[1] / c.r; c.v = U[2] / c.r; c.w = U[3] / c.r; c.p = std::max((R) 100, (G - 1) * (U[4] - (R) .5 * c.r * (c.u * c.u + c.v * c.v + c.w * c.w)));
  }
}
static void sweep(int ax, R dt, bool lng) {
  int n = ax == 0 ? nx : ax == 1 ? ny : nz, m1 = ax == 0 ? nz : nx, m2 = ax == 1 ? nz : ny; R d = dt / h;
#pragma omp parallel for collapse(2) schedule(static)
  for (int i = 0; i < m1; i++) for (int j = 0; j < m2; j++) {
    static thread_local std::vector<S> a; static thread_local std::vector<char> w; a.resize(n + 4); w.resize(n);
    long o = ax == 0 ? at(0, j, i) : ax == 1 ? at(i, 0, j) : at(i, j, 0), s = ax == 0 ? (long) nz * ny : ax == 1 ? 1 : ny;
    for (int k = 0; k < n; k++) { S c = q[o + k * s]; w[k] = wall[o + k * s]; if (ax == 1) std::swap(c.u, c.v); if (ax == 2) std::swap(c.u, c.w); a[k + 2] = c; }
    line(a.data(), w.data(), n, d, ax != 0 || !lng, ax == 0, ax == 2 && lng);
    for (int k = 0; k < n; k++) { S c = a[k + 2]; if (ax == 1) std::swap(c.u, c.v); if (ax == 2) std::swap(c.u, c.w); q[o + k * s] = c; }
  }
}
int main(int c, char** v) {
  bool lng = !strcmp(v[1], "long"); h = atof(v[2]); bool houses = atoi(v[3]);
  nx = (lng ? 126 : 78) / h; nz = (lng ? 27 : 78) / h; ny = 42 / h;
  q.assign((long) nx * ny * nz, {R0, 0, 0, 0, P0}); wall.assign(q.size(), 0);
  double e = 0, E = 1000 * 4.6e6 / 4, vol = 0, rad = 2.5;
  for (int pass = 0; pass < 2; pass++) for (int x = 0; x < nx; x++) for (int y = 0; y < ny; y++) for (int z = 0; z < nz; z++) {
    double X = (x + .5) * h, Y = (y + .5) * h, Z = (z + .5) * h; bool b = !lng && X * X + Y * Y + Z * Z < rad * rad;
    if (b && pass == 0) vol += h * h * h;
    if (b && pass == 1) { q[at(x, y, z)].p = P0 + (G - 1) * E / vol; q[at(x, y, z)].r = R0 + 250 / vol; }
    if (houses && house(X, Y, Z, lng)) wall[at(x, y, z)] = 1;
  }
  struct Ga { double x, y, z; }; std::vector<Ga> g;
  if (lng) { for (double y : {1.5, 7.5}) for (double x : {42., 44., 60., 62., 78., 84., 90.}) { g.push_back({x, y, .5}); g.push_back({x, y, 8.5}); } }
  else for (double y : {1.5, 7.5}) { for (double x : {9., 18., 27., 36., 45., 54., 63.}) g.push_back({x, y, .5}); for (double x : {15.6, 19.9, 33.6, 37.9, 51.6, 55.9}) g.push_back({x, y, 9}); for (double x : {18., 36., 54.}) g.push_back({x, y, x}); }
  std::vector<double> peak(g.size()), push(g.size()), most(g.size()); double t = 0, end = lng ? .45 : .3; int step = 0;
  while (t < end) {
    double s = 0;
#pragma omp parallel for reduction(max : s)
    for (long i = 0; i < (long) q.size(); i++) if (!wall[i]) { const S& a = q[i]; double k = std::sqrt(G * a.p / a.r) + std::max(std::fabs(a.u), std::max(std::fabs(a.v), std::fabs(a.w))); s = std::max(s, k); }
    R dt = std::min(.4 * h / s, .002);
    inflow = lng; if (lng) { double p = 34500 * std::max(0., 1 - t / .75), y = p / P0; in = {(R) (R0 * (7 + 6 * y) / (7 + y)), (R) (5 * y / 7 * 343 / std::sqrt(1 + 6 * y / 7)), 0, 0, (R) (P0 + p)}; }
    int o = step++ & 1; sweep(o ? 2 : 0, dt, lng); sweep(1, dt, lng); sweep(o ? 0 : 2, dt, lng); t += dt;
    for (size_t k = 0; k < g.size(); k++) { double p = q[at(g[k].x / h, g[k].y / h, g[k].z / h)].p - P0; peak[k] = std::max(peak[k], p); push[k] += p * dt; most[k] = std::max(most[k], push[k]); }
  }
  for (size_t k = 0; k < g.size(); k++) printf("%.1f %.1f %.1f %.3f %.1f\n", g[k].x, g[k].y, g[k].z, peak[k] / 1000, most[k]);
}
