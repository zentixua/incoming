// Stands between LWJGL and the driver (-Dorg.lwjgl.opengl.libname) and writes down what the game, its mods and we ask of the card's memory, and which call held the thread: see run.sh.
// A line: seconds, call, its numbers, bytes, ms. Every picture and volume made without content of GL_CALLS_KB or more, every program linked; any call here that took GL_CALLS_MS or more.
#define _GNU_SOURCE
#include <dlfcn.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
typedef unsigned E; typedef int I; typedef void (*F)(void);
static F (*next)(const char *); static FILE *out; static double began, slow = 20; static long least = 256 << 10;
static double now(void) { struct timespec t; clock_gettime(CLOCK_MONOTONIC, &t); return t.tv_sec * 1e3 + t.tv_nsec / 1e6; }
static F real(const char *n) {
    if (!next) {
        void *l = dlopen("libGL.so.1", RTLD_NOW | RTLD_GLOBAL); next = (F (*)(const char *)) dlsym(l, "glXGetProcAddressARB"); const char *s;
        if ((s = getenv("GL_CALLS_MS"))) slow = atof(s);
        if ((s = getenv("GL_CALLS_KB"))) least = atol(s) << 10;
        out = (s = getenv("GL_CALLS")) ? fopen(s, "w") : 0; if (!out) out = stderr;
        struct timespec t; clock_gettime(CLOCK_REALTIME, &t); began = now(); fprintf(out, "# began at %ld.%03ld\n", (long) t.tv_sec, t.tv_nsec / 1000000);
    }
    return next(n);
}
static double bits(I f) {
    switch (f) {
        case 0x8814: return 128;                                                               // RGBA32F
        case 0x881A: case 0x805B: case 0x8230: case 0x8CAD: case 0x8815: return 64;             // RGBA16F, RGBA16, RG32F, D32F_S8, RGB32F and more
        case 0x881B: return 48;
        case 0x8229: case 0x1903: return 8; case 0x822B: case 0x8227: case 0x822D: case 0x822A: case 0x8234: case 0x81A5: return 16;
        default: return 32;
    }
}
static void tell(const char *what, double from, const char *numbers, long bytes) { double t = now(); fprintf(out, "%.3f %s %s %ld %.1f\n", (t - began) / 1e3, what, numbers, bytes, t - from); fflush(out); }
#define GET(ret, name, ...) static ret (*p)(__VA_ARGS__); if (!p) p = (ret (*)(__VA_ARGS__)) real(#name); double from = now()
#define LATE(name) do { if (now() - from >= slow) tell(#name, from, "-", 0); } while (0)
static void made(const char *what, double from, I f, I w, I h, I d, I levels, int empty) {
    long b = (long) ((double) w * h * d * bits(f) / 8 * (levels > 1 ? 4 / 3. : 1)); if (!empty) { if (now() - from >= slow) tell("upload", from, what, 0); return; }
    if (b < least && now() - from < slow) return;
    char s[80]; snprintf(s, sizeof s, "0x%x:%dx%dx%d", f, w, h, d); tell(what, from, s, b);
}
static void o_glTexImage2D(E t, I l, I in, I w, I h, I b, E f, E ty, const void *d) { GET(void, glTexImage2D, E, I, I, I, I, I, E, E, const void *); p(t, l, in, w, h, b, f, ty, d); made("image2", from, in, w, h, 1, 1, !d); }
static void o_glTexImage3D(E t, I l, I in, I w, I h, I z, I b, E f, E ty, const void *d) { GET(void, glTexImage3D, E, I, I, I, I, I, I, E, E, const void *); p(t, l, in, w, h, z, b, f, ty, d); made("image3", from, in, w, h, z, 1, !d); }
static void o_glTexStorage2D(E t, I n, E in, I w, I h) { GET(void, glTexStorage2D, E, I, E, I, I); p(t, n, in, w, h); made("storage2", from, in, w, h, 1, n, 1); }
static void o_glTexStorage3D(E t, I n, E in, I w, I h, I d) { GET(void, glTexStorage3D, E, I, E, I, I, I); p(t, n, in, w, h, d); made("storage3", from, in, w, h, d, n, 1); }
static void o_glRenderbufferStorage(E t, E in, I w, I h) { GET(void, glRenderbufferStorage, E, E, I, I); p(t, in, w, h); made("renderbuffer", from, in, w, h, 1, 1, 1); }
static void o_glLinkProgram(E a) { GET(void, glLinkProgram, E); p(a); char s[24]; snprintf(s, sizeof s, "%u", a); tell("link", from, s, 0); }
static E o_glClientWaitSync(void *s, E f, uint64_t ns) { GET(E, glClientWaitSync, void *, E, uint64_t); E r = p(s, f, ns); LATE(glClientWaitSync); return r; }
#define CALL(name, args, ...) static void o_##name(__VA_ARGS__) { GET(void, name, __VA_ARGS__); p args; LATE(name); }
CALL(glFinish, (), void) CALL(glFlush, (), void) CALL(glDeleteTextures, (n, t), I n, const E *t) CALL(glClear, (m), unsigned m) CALL(glUseProgram, (a), E a) CALL(glCompileShader, (a), E a)
CALL(glReadPixels, (x, y, w, h, f, t, d), I x, I y, I w, I h, E f, E t, void *d) CALL(glGetTexImage, (t, l, f, ty, d), E t, I l, E f, E ty, void *d) CALL(glGetBufferSubData, (t, o, n, d), E t, intptr_t o, intptr_t n, void *d)
CALL(glBufferData, (t, n, d, u), E t, intptr_t n, const void *d, E u) CALL(glBufferSubData, (t, o, n, d), E t, intptr_t o, intptr_t n, const void *d) CALL(glBufferStorage, (t, n, d, f), E t, intptr_t n, const void *d, unsigned f)
CALL(glDrawArrays, (m, a, n), E m, I a, I n) CALL(glDrawElements, (m, n, t, i), E m, I n, E t, const void *i) CALL(glDispatchCompute, (x, y, z), unsigned x, unsigned y, unsigned z) CALL(glDispatchComputeIndirect, (o), intptr_t o)
CALL(glDrawArraysInstanced, (m, a, n, k), E m, I a, I n, I k) CALL(glDrawElementsInstanced, (m, n, t, i, k), E m, I n, E t, const void *i, I k) CALL(glMultiDrawElementsBaseVertex, (m, n, t, i, k, b), E m, const I *n, E t, const void *const *i, I k, const I *b)
CALL(glBlitFramebuffer, (a, b, c, d, e, f, g, h, m, q), I a, I b, I c, I d, I e, I f, I g, I h, unsigned m, E q) CALL(glCopyTexSubImage2D, (t, l, a, b, x, y, w, h), E t, I l, I a, I b, I x, I y, I w, I h) CALL(glGenerateMipmap, (t), E t)
CALL(glTexSubImage2D, (t, l, x, y, w, h, f, ty, d), E t, I l, I x, I y, I w, I h, E f, E ty, const void *d) CALL(glTexSubImage3D, (t, l, x, y, z, w, h, k, f, ty, d), E t, I l, I x, I y, I z, I w, I h, I k, E f, E ty, const void *d)
CALL(glGetQueryObjectui64v, (q, n, v), E q, E n, uint64_t *v) CALL(glGetQueryObjectiv, (q, n, v), E q, E n, I *v) CALL(glGetIntegerv, (n, v), E n, I *v) CALL(glGetProgramiv, (a, n, v), E a, E n, I *v) CALL(glGetTexLevelParameteriv, (t, l, n, v), E t, I l, E n, I *v)
static void *o_glMapBufferRange(E t, intptr_t o, intptr_t n, unsigned f) { GET(void *, glMapBufferRange, E, intptr_t, intptr_t, unsigned); void *r = p(t, o, n, f); LATE(glMapBufferRange); return r; }
static E o_glGetError(void) { GET(E, glGetError, void); E r = p(); LATE(glGetError); return r; }
static E o_glCheckFramebufferStatus(E t) { GET(E, glCheckFramebufferStatus, E); E r = p(t); LATE(glCheckFramebufferStatus); return r; }

#define OURS(n) {#n, (F) o_##n}
F glXGetProcAddress(const unsigned char *n) {
    static const struct { const char *name; F f; } ours[] = {OURS(glTexImage2D), OURS(glTexImage3D), OURS(glTexStorage2D), OURS(glTexStorage3D), OURS(glRenderbufferStorage), OURS(glLinkProgram), OURS(glClientWaitSync), OURS(glFinish), OURS(glFlush),
        OURS(glDeleteTextures), OURS(glClear), OURS(glUseProgram), OURS(glCompileShader), OURS(glReadPixels), OURS(glGetTexImage), OURS(glGetBufferSubData), OURS(glBufferData), OURS(glBufferSubData), OURS(glBufferStorage), OURS(glDrawArrays), OURS(glDrawElements),
        OURS(glDispatchCompute), OURS(glDispatchComputeIndirect), OURS(glDrawArraysInstanced), OURS(glDrawElementsInstanced), OURS(glMultiDrawElementsBaseVertex), OURS(glBlitFramebuffer), OURS(glCopyTexSubImage2D), OURS(glGenerateMipmap), OURS(glTexSubImage2D),
        OURS(glTexSubImage3D), OURS(glGetQueryObjectui64v), OURS(glGetQueryObjectiv), OURS(glGetIntegerv), OURS(glGetProgramiv), OURS(glGetTexLevelParameteriv), OURS(glMapBufferRange), OURS(glGetError), OURS(glCheckFramebufferStatus)};
    F r = real((const char *) n); if (r) for (unsigned i = 0; i < sizeof ours / sizeof *ours; i++) if (!strcmp(ours[i].name, (const char *) n)) return ours[i].f;
    return r;
}
F glXGetProcAddressARB(const unsigned char *n) { return glXGetProcAddress(n); }
