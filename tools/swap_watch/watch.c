// Who keeps the window waiting: what the X server tells about the pictures a game hands it, seen from beside the game (its own connection, nothing is put into the game).
// A game's swap sends a picture to the server (PresentPixmap); the server answers twice: "shown" (CompleteNotify) and "the picture is yours again" (IdleNotify). With none back the driver has nowhere to draw and waits.
//   watch <part of the window's name> [seconds, 0: until the window goes]
// A line a second while something changes, and at the end and after every silence of 2 s what it means. Events of a window go to every client that asks for them: Present 1.0, PresentSelectInput.
#include <X11/Xlib.h>
#include <X11/Xlib-xcb.h>
#include <X11/Xutil.h>
#include <xcb/present.h>
#include <xcb/xcb.h>
#include <poll.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>

static double now(void) { struct timespec t; clock_gettime(CLOCK_MONOTONIC, &t); return t.tv_sec + t.tv_nsec / 1e9; }
static void stamp(void) { struct timespec t; clock_gettime(CLOCK_REALTIME, &t); struct tm m; gmtime_r(&t.tv_sec, &m); printf("%02d:%02d:%02d.%03ld ", m.tm_hour, m.tm_min, m.tm_sec, t.tv_nsec / 1000000); }

// The window of that name that is drawn into: the largest, for a manager's frame bears the name of what it holds
static void find(Display *d, Window at, const char *name, Window *best, long *size) {
    char *n = 0; XWindowAttributes a; Window r, p, *k = 0; unsigned c = 0;
    if (XFetchName(d, at, &n) && n && strstr(n, name) && XGetWindowAttributes(d, at, &a) && a.class == InputOutput && (long) a.width * a.height >= *size) { *best = at; *size = (long) a.width * a.height; }
    if (n) XFree(n);
    if (XQueryTree(d, at, &r, &p, &k, &c)) { for (unsigned i = 0; i < c; i++) find(d, k[i], name, best, size); if (k) XFree(k); }
}
static int ignore(Display *d, XErrorEvent *e) { (void) d; (void) e; return 0; }

int main(int argc, char **argv) {
    if (argc < 2) { fprintf(stderr, "watch <part of the window's name> [seconds]\n"); return 64; }
    double until = argc > 2 && atof(argv[2]) > 0 ? now() + atof(argv[2]) : 1e18;
    Display *d = XOpenDisplay(0); if (!d) { fprintf(stderr, "no X server: a game that talks to Wayland itself is not seen here\n"); return 2; }
    XSetErrorHandler(ignore); XSetEventQueueOwner(d, XCBOwnsEventQueue); xcb_connection_t *c = XGetXCBConnection(d);
    Window w = 0; long size = 0; find(d, DefaultRootWindow(d), argv[1], &w, &size);
    if (!w) { fprintf(stderr, "no window called '%s' at this X server: another name, or a game that talks to Wayland itself\n", argv[1]); return 3; }
    const xcb_query_extension_reply_t *e = xcb_get_extension_data(c, &xcb_present_id); if (!e || !e->present) { fprintf(stderr, "the server has no Present\n"); return 2; }
    free(xcb_present_query_version_reply(c, xcb_present_query_version(c, 1, 2), 0));
    uint32_t id = xcb_generate_id(c), mask = XCB_EVENT_MASK_STRUCTURE_NOTIFY | XCB_EVENT_MASK_VISIBILITY_CHANGE;
    xcb_present_select_input(c, id, w, XCB_PRESENT_EVENT_MASK_CONFIGURE_NOTIFY | XCB_PRESENT_EVENT_MASK_COMPLETE_NOTIFY | XCB_PRESENT_EVENT_MASK_IDLE_NOTIFY);
    xcb_change_window_attributes(c, w, XCB_CW_EVENT_MASK, &mask); xcb_flush(c);
    stamp(); printf("window 0x%lx, %ld pixels, server %s %d\n", w, size, ServerVendor(d), VendorRelease(d)); fflush(stdout);
    static const char *MODE[] = {"copy", "flip", "skip", "suboptimal"};
    int shown[4] = {0}, idle = 0, told = 0, ever = 0; double second = now(), heard = now(); int gone = 0;
    while (!gone && now() < until) {
        struct pollfd p = {xcb_get_file_descriptor(c), POLLIN, 0}; poll(&p, 1, 100); if (xcb_connection_has_error(c)) break;
        for (xcb_generic_event_t *v; (v = xcb_poll_for_event(c)); free(v)) switch (v->response_type & 127) {
            case XCB_GE_GENERIC: {
                xcb_ge_generic_event_t *g = (void *) v; if (g->extension != e->major_opcode) break;
                if (g->event_type == XCB_PRESENT_COMPLETE_NOTIFY) { xcb_present_complete_notify_event_t *k = (void *) v; if (k->kind == XCB_PRESENT_COMPLETE_KIND_PIXMAP) { shown[k->mode & 3]++; heard = now(); told = 0; ever++; } }
                else if (g->event_type == XCB_PRESENT_IDLE_NOTIFY) { idle++; heard = now(); told = 0; ever++; }
                else if (g->event_type == XCB_PRESENT_CONFIGURE_NOTIFY) { xcb_present_configure_notify_event_t *k = (void *) v; stamp(); printf("size %dx%d at %d,%d\n", k->width, k->height, k->x, k->y); }
                break; }
            case XCB_MAP_NOTIFY: stamp(); puts("the window is there (mapped)"); break;
            case XCB_UNMAP_NOTIFY: stamp(); puts("the window is away (unmapped)"); break;
            case XCB_VISIBILITY_NOTIFY: stamp(); printf("visibility %d\n", ((xcb_visibility_notify_event_t *) v)->state); break;
            case XCB_DESTROY_NOTIFY: gone = 1; break;
        }
        double t = now();
        if (t - second >= 1) {
            int all = shown[0] + shown[1] + shown[2] + shown[3];
            if (all || idle) { stamp(); printf("shown %d (", all); for (int i = 0; i < 4; i++) if (shown[i]) printf(" %s %d", MODE[i], shown[i]); printf(" ), given back %d%s\n", idle, all && !idle ? "  <- SHOWN BUT NONE GIVEN BACK" : ""); }
            memset(shown, 0, sizeof shown); idle = 0; second = t;
        }
        // asked for only once in a silence: whether the server itself still answers
        if (!told && t - heard > 2) {
            told = 1; double s = now(); free(xcb_get_input_focus_reply(c, xcb_get_input_focus(c), 0)); XWindowAttributes a; int ok = XGetWindowAttributes(d, w, &a);
            stamp(); printf("SILENT for 2 s: %s. The server answers in %.1f ms, the window is %s\n", ever ? "nothing shown, nothing given back" : "no picture of this window has come by Present since the watch began (software drawing, a driver's own way, or frozen already)", (now() - s) * 1000, !ok ? "gone" : a.map_state == IsViewable ? "there" : "away");
            if (!ok) gone = 1;
        }
        fflush(stdout);
    }
    return 0;
}
