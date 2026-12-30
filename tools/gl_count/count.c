// Stands between LWJGL and the driver (-Dorg.lwjgl.opengl.libname) and counts what the game asks of it, whoever asks: the game, Sodium, our raw calls. For tools/client_bench.sh.
// The game reads the numbers at the address it gets for "benchCounts" (devtest DevBench): draws, dispatches, uploads, their bytes, programs linked, calls that wait for the card, bytes of storage made;
// then bytes of the textures and of the buffers alive. What is written into a buffer that stays mapped is not seen, a picture's bytes are its texels by their format.
#define _GNU_SOURCE
#include <dlfcn.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
typedef unsigned E; typedef int I; typedef intptr_t P; typedef const void *D; typedef void (*F)(void);
enum { DRAWS, DISPATCHES, UPLOADS, BYTES, PROGRAMS, WAITS, MADE, TEXTURES, BUFFERS, ALL };
static int64_t count[ALL];
static F (*next)(const char *);
static F real(const char *n) {
    if (!next) next = (F (*)(const char *)) dlsym(dlopen("libGL.so.1", RTLD_NOW | RTLD_GLOBAL), "glXGetProcAddressARB");
    return next(n);
}
#define GET(ret, name, ...) static ret (*p)(__VA_ARGS__); if (!p) p = (ret (*)(__VA_ARGS__)) real(#name)
static I geti(E w) { GET(void, glGetIntegerv, E, I *); I v = 0; p(w, &v); return v; }

// one call, counted: its parameters with and without their types
#define COUNTED(ret, name, what, types, names) static ret my_##name types { static ret (*p) types; if (!p) p = (ret (*) types) real(#name); count[what]++; return p names; }
// the same for what is drawn or computed: with INCOMING_GL_UNDRAWN=1 it is counted and goes no further, so where the processor draws the frames come as fast as on a card and what our own code takes of each is seen
static int undrawn(void) { static int is = -1; if (is < 0) is = getenv("INCOMING_GL_UNDRAWN") != 0; return is; }
#define DRAWN(name, what, types, names) static void my_##name types { static void (*p) types; if (!p) p = (void (*) types) real(#name); count[what]++; if (!undrawn()) p names; }
DRAWN(glDrawArrays, DRAWS, (E m, I f, I n), (m, f, n))
DRAWN(glDrawElements, DRAWS, (E m, I n, E t, D i), (m, n, t, i))
DRAWN(glDrawRangeElements, DRAWS, (E m, E a, E b, I n, E t, D i), (m, a, b, n, t, i))
DRAWN(glDrawElementsBaseVertex, DRAWS, (E m, I n, E t, D i, I b), (m, n, t, i, b))
DRAWN(glDrawArraysInstanced, DRAWS, (E m, I f, I n, I k), (m, f, n, k))
DRAWN(glDrawElementsInstanced, DRAWS, (E m, I n, E t, D i, I k), (m, n, t, i, k))
DRAWN(glDrawElementsInstancedBaseVertex, DRAWS, (E m, I n, E t, D i, I k, I b), (m, n, t, i, k, b))
DRAWN(glDrawArraysIndirect, DRAWS, (E m, D i), (m, i))
DRAWN(glDrawElementsIndirect, DRAWS, (E m, E t, D i), (m, t, i))
DRAWN(glMultiDrawArrays, DRAWS, (E m, const I *f, const I *n, I k), (m, f, n, k))
DRAWN(glMultiDrawElements, DRAWS, (E m, const I *n, E t, const D *i, I k), (m, n, t, i, k))
DRAWN(glMultiDrawElementsBaseVertex, DRAWS, (E m, const I *n, E t, const D *i, I k, const I *b), (m, n, t, i, k, b))
DRAWN(glMultiDrawElementsIndirect, DRAWS, (E m, E t, D i, I k, I s), (m, t, i, k, s))
DRAWN(glMultiDrawElementsIndirectCountARB, DRAWS, (E m, E t, D i, P c, I k, I s), (m, t, i, c, k, s))
DRAWN(glDispatchCompute, DISPATCHES, (E x, E y, E z), (x, y, z))
DRAWN(glDispatchComputeIndirect, DISPATCHES, (P o), (o))
COUNTED(void, glLinkProgram, PROGRAMS, (E q), (q))
COUNTED(void, glFinish, WAITS, (void), ())
COUNTED(void, glGetBufferSubData, WAITS, (E t, P o, P n, void *d), (t, o, n, d))
COUNTED(E, glClientWaitSync, WAITS, (void *s, E f, uint64_t n), (s, f, n))
static void my_glReadPixels(I x, I y, I w, I h, E f, E t, void *d) { GET(void, glReadPixels, I, I, I, I, E, E, void *); if (!geti(0x88ED)) count[WAITS]++; p(x, y, w, h, f, t, d); }   // into a buffer nobody waits

static void up(int64_t bytes) { count[UPLOADS]++; count[BYTES] += bytes; }

// ---- sizes
static int texel(E in) {
    switch (in) {
        case 0x8814: case 0x8D70: case 0x8D82: return 16;                                                                       // four of 32 bits
        case 0x881A: case 0x805B: case 0x8D76: case 0x8D88: case 0x8230: case 0x823C: case 0x823B: return 8;                      // four of 16, two of 32
        case 0x8229: case 0x1903: case 0x8232: case 0x8231: return 1;
        case 0x822B: case 0x8227: case 0x822A: case 0x822D: case 0x8234: case 0x8233: case 0x81A5: case 0x8238: return 2;         // two of 8, one of 16
        default: return 4;
    }
}
static int64_t given(I w, I h, I d, E f, E t) {
    int parts = f == 0x1903 || f == 0x8D94 || f == 0x1902 || f == 0x84F9 ? 1 : f == 0x8227 || f == 0x8228 ? 2 : f == 0x1907 || f == 0x80E0 ? 3 : 4;
    int size = t == 0x1406 || t == 0x1404 || t == 0x1405 ? 4 : t == 0x140B || t == 0x1402 || t == 0x1403 ? 2 : 1;
    if (t == 0x8035 || t == 0x8367 || t == 0x84FA || t == 0x8C3B || t == 0x8368) { parts = 1; size = 4; }                          // packed into 32 bits
    return (int64_t) w * h * d * parts * size;
}
enum { NAMES = 1 << 17, LEVELS = 16 };
static int64_t textures[NAMES][LEVELS], buffers[NAMES];
// each of 4 MB and more is told in the client's output: whose it is, its size and format say
static void holds(int64_t *of, E sum, int64_t bytes) {
    if ((bytes >= 4 << 20 || *of >= 4 << 20) && bytes != *of) fprintf(stderr, "[glcount] %s %ld: %.1f -> %.1f MB, alive %.0f + %.0f MB\n", sum == TEXTURES ? "texture" : "buffer", sum == TEXTURES ? (long) ((of - textures[0]) / LEVELS) : (long) (of - buffers), *of / 1048576., bytes / 1048576., count[TEXTURES] / 1048576., count[BUFFERS] / 1048576.);
    count[sum] += bytes - *of; count[MADE] += bytes; *of = bytes;
}
static int64_t *texture(E t, I level) {
    I name = geti(t == 0x0DE1 ? 0x8069 : t == 0x806F ? 0x806A : t == 0x8C1A ? 0x8C1D : t == 0x0DE0 ? 0x8068 : 0x8514);              // 2D, 3D, array, 1D, else a cube
    return name > 0 && name < NAMES && level < LEVELS ? &textures[name][level] : 0;
}
static E binding(E t) {
    switch (t) {
        case 0x8892: return 0x8894; case 0x8893: return 0x8895; case 0x88EB: return 0x88ED; case 0x88EC: return 0x88EF; case 0x8A11: return 0x8A28; case 0x8C2A: return 0x8C2A;
        case 0x8F36: return 0x8F36; case 0x8F37: return 0x8F37; case 0x8F3F: return 0x8F43; case 0x90EE: return 0x90EF; case 0x90D2: return 0x90D3; default: return 0;
    }
}
static void buffer(E t, P n) { E b = binding(t); I name = b ? geti(b) : 0; if (name > 0 && name < NAMES) holds(&buffers[name], BUFFERS, n); }

static void my_glTexImage2D(E t, I l, I in, I w, I h, I b, E f, E ty, D d) { GET(void, glTexImage2D, E, I, I, I, I, I, E, E, D); p(t, l, in, w, h, b, f, ty, d); int64_t *o = texture(t, l); if (o) holds(o, TEXTURES, (int64_t) w * h * texel(in)); if (d) up(given(w, h, 1, f, ty)); }
static void my_glTexImage3D(E t, I l, I in, I w, I h, I z, I b, E f, E ty, D d) { GET(void, glTexImage3D, E, I, I, I, I, I, I, E, E, D); p(t, l, in, w, h, z, b, f, ty, d); int64_t *o = texture(t, l); if (o) holds(o, TEXTURES, (int64_t) w * h * z * texel(in)); if (d) up(given(w, h, z, f, ty)); }
static void my_glTexStorage2D(E t, I n, E in, I w, I h) { GET(void, glTexStorage2D, E, I, E, I, I); p(t, n, in, w, h); for (I l = 0; l < n; l++) { int64_t *o = texture(t, l); if (o) holds(o, TEXTURES, (int64_t) (w >> l ? w >> l : 1) * (h >> l ? h >> l : 1) * texel(in)); } }
static void my_glTexStorage3D(E t, I n, E in, I w, I h, I z) { GET(void, glTexStorage3D, E, I, E, I, I, I); p(t, n, in, w, h, z); for (I l = 0; l < n; l++) { int64_t *o = texture(t, l); if (o) holds(o, TEXTURES, (int64_t) (w >> l ? w >> l : 1) * (h >> l ? h >> l : 1) * (t == 0x8C1A ? z : z >> l ? z >> l : 1) * texel(in)); } }
static void my_glTexSubImage2D(E t, I l, I x, I y, I w, I h, E f, E ty, D d) { GET(void, glTexSubImage2D, E, I, I, I, I, I, E, E, D); p(t, l, x, y, w, h, f, ty, d); up(given(w, h, 1, f, ty)); }
static void my_glTexSubImage3D(E t, I l, I x, I y, I z, I w, I h, I k, E f, E ty, D d) { GET(void, glTexSubImage3D, E, I, I, I, I, I, I, I, E, E, D); p(t, l, x, y, z, w, h, k, f, ty, d); up(given(w, h, k, f, ty)); }
static void my_glDeleteTextures(I n, const E *t) { GET(void, glDeleteTextures, I, const E *); for (I i = 0; i < n; i++) if (t[i] && t[i] < NAMES) for (I l = 0; l < LEVELS; l++) holds(&textures[t[i]][l], TEXTURES, 0); p(n, t); }
static void my_glBufferData(E t, P n, D d, E use) { GET(void, glBufferData, E, P, D, E); p(t, n, d, use); buffer(t, n); if (d) up(n); }
static void my_glBufferStorage(E t, P n, D d, unsigned g) { GET(void, glBufferStorage, E, P, D, unsigned); p(t, n, d, g); buffer(t, n); if (d) up(n); }
static void my_glBufferSubData(E t, P o, P n, D d) { GET(void, glBufferSubData, E, P, P, D); p(t, o, n, d); up(n); }
static void my_glNamedBufferData(E b, P n, D d, E use) { GET(void, glNamedBufferData, E, P, D, E); p(b, n, d, use); if (b < NAMES) holds(&buffers[b], BUFFERS, n); if (d) up(n); }
static void my_glNamedBufferStorage(E b, P n, D d, unsigned g) { GET(void, glNamedBufferStorage, E, P, D, unsigned); p(b, n, d, g); if (b < NAMES) holds(&buffers[b], BUFFERS, n); if (d) up(n); }
static void my_glNamedBufferSubData(E b, P o, P n, D d) { GET(void, glNamedBufferSubData, E, P, P, D); p(b, o, n, d); up(n); }
static void my_glDeleteBuffers(I n, const E *b) { GET(void, glDeleteBuffers, I, const E *); for (I i = 0; i < n; i++) if (b[i] && b[i] < NAMES) holds(&buffers[b[i]], BUFFERS, 0); p(n, b); }
static void my_glFlushMappedBufferRange(E t, P o, P n) { GET(void, glFlushMappedBufferRange, E, P, P); p(t, o, n); up(n); }

#define O(name) {#name, (F) my_##name}
F glXGetProcAddress(const unsigned char *n) {
    static const struct { const char *name; F f; } ours[] = {O(glDrawArrays), O(glDrawElements), O(glDrawRangeElements), O(glDrawElementsBaseVertex), O(glDrawArraysInstanced), O(glDrawElementsInstanced),
        O(glDrawElementsInstancedBaseVertex), O(glDrawArraysIndirect), O(glDrawElementsIndirect), O(glMultiDrawArrays), O(glMultiDrawElements), O(glMultiDrawElementsBaseVertex), O(glMultiDrawElementsIndirect), O(glMultiDrawElementsIndirectCountARB),
        O(glDispatchCompute), O(glDispatchComputeIndirect), O(glLinkProgram), O(glFinish), O(glGetBufferSubData), O(glClientWaitSync), O(glReadPixels), O(glTexImage2D), O(glTexImage3D), O(glTexStorage2D), O(glTexStorage3D),
        O(glTexSubImage2D), O(glTexSubImage3D), O(glDeleteTextures), O(glBufferData), O(glBufferStorage), O(glBufferSubData), O(glNamedBufferData), O(glNamedBufferStorage), O(glNamedBufferSubData), O(glDeleteBuffers), O(glFlushMappedBufferRange)};
    if (!strcmp((const char *) n, "benchCounts")) return (F) count;
    F r = real((const char *) n); if (r) for (unsigned i = 0; i < sizeof ours / sizeof *ours; i++) if (!strcmp(ours[i].name, (const char *) n)) return ours[i].f;
    return r;
}
F glXGetProcAddressARB(const unsigned char *n) { return glXGetProcAddress(n); }
