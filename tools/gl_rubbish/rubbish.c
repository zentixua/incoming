// Stands between LWJGL and the driver (-Dorg.lwjgl.opengl.libname) and makes the card's memory as bad as OpenGL allows: see run.sh.
// GL_RUBBISH=<number|nan>  what every new texture and buffer holds until something is written into it (colours of 0 to 1 take the fraction .7 of it)
// GL_RUBBISH_SAYS=1        a line for each, with its number; GL_RUBBISH_ONLY=<from>:<to> only those: to halve the way to the one that is read unwritten
// GL_LOSES=zeros           blocks of 8x8 texels, all zero, of an RGBA8 upload are lost, as NVIDIA's 595.84 loses them: they hold a pale grey instead
#define _GNU_SOURCE
#include <dlfcn.h>
#include <math.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
typedef unsigned E; typedef int I; typedef void (*F)(void);
enum { TEX2 = 0x0DE1, TEX3 = 0x806F, TEXA = 0x8C1A, RGBA = 0x1908, UBYTE = 0x1401, FLOAT = 0x1406, UNPACK = 0x88EC };
static F (*next)(const char *);
static int filled, buffers, lost, on, loses, made, from, to = 1 << 30, says; static float value;
static F real(const char *n) {
    if (!next) {
        void *l = dlopen("libGL.so.1", RTLD_NOW | RTLD_GLOBAL); next = (F (*)(const char *)) dlsym(l, "glXGetProcAddressARB");
        const char *v = getenv("GL_RUBBISH"), *z = getenv("GL_LOSES"); on = v && *v; value = on ? strtof(v, 0) : 0; says = getenv("GL_RUBBISH_SAYS") != 0; const char *o = getenv("GL_RUBBISH_ONLY"); if (o) sscanf(o, "%d:%d", &from, &to); loses = z && !strcmp(z, "zeros");
    }
    return next(n);
}
#define GET(ret, name, ...) static ret (*p)(__VA_ARGS__); if (!p) p = (ret (*)(__VA_ARGS__)) real(#name)
static I geti(E w) { GET(void, glGetIntegerv, E, I *); I v = 0; p(w, &v); return v; }
static void tell(void) { fprintf(stderr, "[rubbish] %d textures and %d buffers began as rubbish, %d blocks of zeros were lost\n", filled, buffers, lost); }

// Every new texture and buffer has a number: GL_RUBBISH_ONLY halves its way to the one that is read unwritten.
static int chosen(const char *what, E target, E format, long a, long b, long c) { int n = made++; if (says) fprintf(stderr, "[rubbish] %d: %s 0x%x format 0x%x, %ld x %ld x %ld\n", n, what, target, format, a, b, c); return n >= from && n < to; }

static int bound(E target) { return geti(target == TEX2 ? 0x8069 : target == TEX3 ? 0x806A : target == TEXA ? 0x8C1D : 0); }
static void fill(E target, I level, I format) {
    if (!on || (target != TEX2 && target != TEX3 && target != TEXA)) return;
    GET(void, glClearTexImage, unsigned, I, E, E, const void *); int t = bound(target); if (!t || !p) return;
    float f[4] = {value, value, value, value}, u[4] = {.7f, .7f, .7f, .7f}; unsigned w[4] = {7, 7, 7, 7}; float d = .5f; unsigned ds = 0x7fffff00u;
    switch (format) {
        case 0x1902: case 0x81A5: case 0x81A6: case 0x81A7: case 0x8CAC: p(t, level, 0x1902, FLOAT, &d); break;             // depth
        case 0x84F9: case 0x88F0: p(t, level, 0x84F9, 0x84FA, &ds); break;                                                  // depth and stencil
        case 0x8CAD: return;
        case 0x8232: case 0x8234: case 0x8236: case 0x8231: case 0x8233: case 0x8235: p(t, level, 0x8D94, 0x1405, w); break; // one whole number
        case 0x8D7C: case 0x8D76: case 0x8D70: case 0x8238: case 0x823A: case 0x823C: p(t, level, format == 0x8D7C || format == 0x8D76 || format == 0x8D70 ? 0x8D99 : 0x8228, 0x1405, w); break;
        case 0x8814: case 0x881A: case 0x822D: case 0x822E: case 0x822F: case 0x8230: case 0x8815: case 0x881B: case 0x8C3A: p(t, level, RGBA, FLOAT, f); break;
        default: p(t, level, RGBA, FLOAT, u);
    }
    if (!filled++) atexit(tell);
}

// The zero blocks of an upload are gone.
static void lose(E target, I level, I x, I y, I w, I h, E format, E type, const void *data) {
    if (!loses || target != TEX2 || format != RGBA || type != UBYTE || !data || geti(0x88EF)) return;
    void (*sub)(E, I, I, I, I, I, E, E, const void *) = (void *) real("glTexSubImage2D"); void (*store)(E, I) = (void *) real("glPixelStorei");
    enum { ROW = 0x0CF2, SKIPROWS = 0x0CF3, SKIPPIXELS = 0x0CF4 }; I row = geti(ROW), sr = geti(SKIPROWS), sp = geti(SKIPPIXELS); const uint32_t *px = (const uint32_t *) data + (size_t) sr * (row ? row : w) + sp; I across = row ? row : w;
    uint32_t pale[64]; for (int i = 0; i < 64; i++) pale[i] = 0x40ffffffu; int before = lost;
    for (I by = (y + 7) / 8 * 8; by + 8 <= y + h; by += 8) for (I bx = (x + 7) / 8 * 8; bx + 8 <= x + w; bx += 8) {
        uint32_t any = 0; for (int j = 0; j < 8 && !any; j++) for (int i = 0; i < 8; i++) any |= px[(size_t) (by - y + j) * across + bx - x + i];
        if (any) continue;
        if (before == lost) { store(ROW, 0); store(SKIPROWS, 0); store(SKIPPIXELS, 0); }
        sub(target, level, bx, by, 8, 8, RGBA, UBYTE, pale); lost++;
    }
    if (before != lost) { store(ROW, row); store(SKIPROWS, sr); store(SKIPPIXELS, sp); if (!filled++) atexit(tell); }
}

static void texImage2D(E t, I l, I in, I w, I h, I b, E f, E ty, const void *d) { GET(void, glTexImage2D, E, I, I, I, I, I, E, E, const void *); p(t, l, in, w, h, b, f, ty, d); if (!d && w && h && !geti(0x88EF)) { if (on && chosen("picture", t, in, w, h, 1)) fill(t, l, in); } else lose(t, l, 0, 0, w, h, f, ty, d); }
static void texSubImage2D(E t, I l, I x, I y, I w, I h, E f, E ty, const void *d) { GET(void, glTexSubImage2D, E, I, I, I, I, I, E, E, const void *); p(t, l, x, y, w, h, f, ty, d); lose(t, l, x, y, w, h, f, ty, d); }
static void texImage3D(E t, I l, I in, I w, I h, I z, I b, E f, E ty, const void *d) { GET(void, glTexImage3D, E, I, I, I, I, I, I, E, E, const void *); p(t, l, in, w, h, z, b, f, ty, d); if (!d && w && h && z && !geti(0x88EF) && on && chosen("volume", t, in, w, h, z)) fill(t, l, in); }
static void texStorage2D(E t, I n, E in, I w, I h) { GET(void, glTexStorage2D, E, I, E, I, I); p(t, n, in, w, h); if (on && chosen("picture", t, in, w, h, 1)) for (I l = 0; l < n; l++) fill(t, l, in); }
static void texStorage3D(E t, I n, E in, I w, I h, I d) { GET(void, glTexStorage3D, E, I, E, I, I, I); p(t, n, in, w, h, d); if (on && chosen("volume", t, in, w, h, d)) for (I l = 0; l < n; l++) fill(t, l, in); }
static void dirty(E target, intptr_t size) {
    if (!on || size < 4 || !chosen("buffer", target, 0, size, 1, 1)) return;
    GET(void, glClearBufferData, E, E, E, E, const void *); p(target, 0x822E, 0x1903, FLOAT, &value); if (!buffers++ && !filled) atexit(tell);
}
static void bufferData(E t, intptr_t n, const void *d, E use) { GET(void, glBufferData, E, intptr_t, const void *, E); p(t, n, d, use); if (!d) dirty(t, n); }
static void bufferStorage(E t, intptr_t n, const void *d, unsigned flags) { GET(void, glBufferStorage, E, intptr_t, const void *, unsigned); p(t, n, d, flags); if (!d) dirty(t, n); }

F glXGetProcAddress(const unsigned char *n) {
    static const struct { const char *name; F f; } ours[] = {{"glTexImage2D", (F) texImage2D}, {"glTexSubImage2D", (F) texSubImage2D}, {"glTexImage3D", (F) texImage3D}, {"glTexStorage2D", (F) texStorage2D}, {"glTexStorage3D", (F) texStorage3D},
        {"glBufferData", (F) bufferData}, {"glBufferStorage", (F) bufferStorage}};
    F r = real((const char *) n); if (r) for (unsigned i = 0; i < sizeof ours / sizeof *ours; i++) if (!strcmp(ours[i].name, (const char *) n)) return ours[i].f;
    return r;
}
F glXGetProcAddressARB(const unsigned char *n) { return glXGetProcAddress(n); }
