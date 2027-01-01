// Does a plain window freeze too? A fullscreen OpenGL window with no game in it is minimised and brought back again and again as Minecraft's is (GLFW), and every swap is timed.
//   cycle [times=150] [seconds away=3] [seconds there=2] [vsync: 1 on, 0 off, 2 off while away (default: Dynamic FPS can do so)] [windowed]
// Ends with the number of returns and the longest swap; code 1 once a swap took over 2 s, left frozen for 30 s so that it can be looked at (watch, the stack).
#include <GLFW/glfw3.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/prctl.h>
#include <time.h>

static void stamp(void) { struct timespec t; clock_gettime(CLOCK_REALTIME, &t); struct tm m; gmtime_r(&t.tv_sec, &m); printf("%02d:%02d:%02d.%03ld ", m.tm_hour, m.tm_min, m.tm_sec, t.tv_nsec / 1000000); }
static GLFWwindow *w; static double longest; static int slow, sync_;
static void run(double seconds, double fps, int n) {
    double end = glfwGetTime() + seconds; int i = 0;
    while (glfwGetTime() < end) {
        double f = glfwGetTime(); int x, y; glfwGetFramebufferSize(w, &x, &y); glViewport(0, 0, x, y); glClearColor((float) (f - (int) f), .3f, .5f, 1); glClear(GL_COLOR_BUFFER_BIT);
        double s = glfwGetTime(); glfwSwapBuffers(w); double took = glfwGetTime() - s; if (took > longest) longest = took; i++;
        if (took > .5) { stamp(); printf("return %d, frame %d after it: the swap took %.3f s (%dx%d, %s)\n", n, i, took, x, y, glfwGetWindowAttrib(w, GLFW_ICONIFIED) ? "away" : "there"); fflush(stdout); }
        if (took > 2 && !slow) { slow = 1; end = glfwGetTime() + 30; }
        glfwPollEvents(); if (fps > 0) while (glfwGetTime() - f < 1 / fps) glfwWaitEventsTimeout(1 / fps - (glfwGetTime() - f) > .001 ? 1 / fps - (glfwGetTime() - f) : .001);
    }
}
int main(int argc, char **argv) {
    int times = argc > 1 ? atoi(argv[1]) : 150; double away = argc > 2 ? atof(argv[2]) : 3, there = argc > 3 ? atof(argv[3]) : 2; sync_ = argc > 4 ? atoi(argv[4]) : 2; int windowed = argc > 5 && !strcmp(argv[5], "windowed");
#ifdef GLFW_PLATFORM
    if (getenv("CYCLE_X11")) glfwInitHint(GLFW_PLATFORM, GLFW_PLATFORM_X11);
#endif
    prctl(PR_SET_PTRACER, PR_SET_PTRACER_ANY, 0, 0, 0);      // or the watch may not take the stacks
    if (!glfwInit()) { fprintf(stderr, "no display\n"); return 2; }
    GLFWmonitor *m = glfwGetPrimaryMonitor(); const GLFWvidmode *v = glfwGetVideoMode(m);
    w = windowed ? glfwCreateWindow(854, 480, "swap cycle", 0, 0) : glfwCreateWindow(v->width, v->height, "swap cycle", m, 0); if (!w) { fprintf(stderr, "no window\n"); return 2; }
    glfwMakeContextCurrent(w); glfwSwapInterval(sync_ > 0); stamp(); printf("%s, %s, GLFW %s\n", glGetString(GL_RENDERER), glGetString(GL_VERSION), glfwGetVersionString()); fflush(stdout);
    run(there, 0, 0); int back = 0;
    for (int n = 1; n <= times && !slow; n++) {
        glfwIconifyWindow(w); if (sync_ == 2) glfwSwapInterval(0); run(away, 15, n); int was = glfwGetWindowAttrib(w, GLFW_ICONIFIED);
        glfwRestoreWindow(w); glfwFocusWindow(w); if (sync_ == 2) glfwSwapInterval(1); run(there, 0, n); back += was && !glfwGetWindowAttrib(w, GLFW_ICONIFIED);
    }
    stamp(); printf("%d returns of %d asked for, longest swap %.3f s: %s\n", back, times, longest, slow ? "FROZE" : back == 0 ? "NOT TESTED, the window never went away" : "never froze"); return slow ? 1 : back == 0 ? 2 : 0;
}
