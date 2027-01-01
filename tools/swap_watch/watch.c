// Who keeps the window waiting: what the X server tells about the pictures a game hands it, seen from beside the game (its own connection, nothing is put into the game).
// A game's swap sends a picture to the server (PresentPixmap); the server answers twice: "shown" (CompleteNotify) and "the picture is yours again" (IdleNotify). With none back the driver has nowhere to draw and waits.
//   watch <part of the window's name> [seconds, 0: until the window goes]
// A line a second while something changes; after a silence of 2 s with the window there, a line that starts with SILENT: how many pictures the server still holds, as far as it tells. What the game sent and was not
// answered for is not seen from here. Events of a window go to every client that asks for them (PresentSelectInput), but a picture sent with explicit sync (Present 1.4) is given back by a signal and no event.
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

// The name as the desktop reads it: in UTF-8, for an old-style name holds no Russian
static char *title(Display *d, Window w) {
    Atom t, utf = XInternAtom(d, "UTF8_STRING", 0); int f; unsigned long n, left; unsigned char *v = 0;
    if (XGetWindowProperty(d, w, XInternAtom(d, "_NET_WM_NAME", 0), 0, 256, 0, utf, &t, &f, &n, &left, &v) == Success && v && n) return (char *) v;
    if (v) XFree(v);
    char *old = 0; XFetchName(d, w, &old); return old;
}
// The window of that name that is drawn into: the largest, for a manager's frame may bear the name of what it holds
static void find(Display *d, Window at, const char *name, Window *best, long *size) {
    char *n = title(d, at); XWindowAttributes a; Window r, p, *k = 0; unsigned c = 0;
    if (n && strstr(n, name) && XGetWindowAttributes(d, at, &a) && a.class == InputOutput && (long) a.width * a.height >= *size) { *best = at; *size = (long) a.width * a.height; }
    if (n) XFree(n);
    if (XQueryTree(d, at, &r, &p, &k, &c)) { for (unsigned i = 0; i < c; i++) find(d, k[i], name, best, size); if (k) XFree(k); }
}
static int ignore(Display *d, XErrorEvent *e) { (void) d; (void) e; return 0; }

// Each picture by its serial, for "yours again" may come before "shown" (a copy) or long after it (on the screen, kept). One kept for longer than so many frames is forgotten.
#define KEPT 65536
static struct { uint32_t serial; unsigned char shown, back; } pictures[KEPT]; static int held, twice;
static void answered(uint32_t serial, int back) {
    typeof(pictures[0]) *p = &pictures[serial % KEPT]; if ((p->shown || p->back) && p->serial == serial && (back ? p->back : p->shown)) twice++;      // a driver that gives no serials of its own
    if (p->serial != serial || (back ? p->back : p->shown)) { held -= p->shown && !p->back; p->serial = serial; p->shown = p->back = 0; }
    held -= p->shown && !p->back; if (back) p->back = 1; else p->shown = 1; held += p->shown && !p->back;
}

int main(int argc, char **argv) {
    if (argc < 2) { fprintf(stderr, "watch <part of the window's name> [seconds]\n"); return 64; }
    double until = argc > 2 && atof(argv[2]) > 0 ? now() + atof(argv[2]) : 1e18;
    Display *d = XOpenDisplay(0); if (!d) { fprintf(stderr, "no X server: a game that talks to Wayland itself is not seen here\n"); return 2; }
    XSetErrorHandler(ignore); XSetEventQueueOwner(d, XCBOwnsEventQueue); xcb_connection_t *c = XGetXCBConnection(d);
    Window w = 0; long size = 0;
    for (double end = now() + 20; !w && now() < end; ) { find(d, DefaultRootWindow(d), argv[1], &w, &size); if (!w) poll(0, 0, 500); }
    if (!w) { fprintf(stderr, "no window called '%s' at this X server: another name, or a game that talks to Wayland itself\n", argv[1]); return 3; }
    const xcb_query_extension_reply_t *e = xcb_get_extension_data(c, &xcb_present_id); if (!e || !e->present) { fprintf(stderr, "the server has no Present\n"); return 2; }
    free(xcb_present_query_version_reply(c, xcb_present_query_version(c, 1, 4), 0));
    xcb_present_query_capabilities_reply_t *q = xcb_present_query_capabilities_reply(c, xcb_present_query_capabilities(c, w), 0); int sync_ = q && q->capabilities & 16; free(q);
    uint32_t id = xcb_generate_id(c), mask = XCB_EVENT_MASK_STRUCTURE_NOTIFY | XCB_EVENT_MASK_VISIBILITY_CHANGE;
    xcb_present_select_input(c, id, w, XCB_PRESENT_EVENT_MASK_CONFIGURE_NOTIFY | XCB_PRESENT_EVENT_MASK_COMPLETE_NOTIFY | XCB_PRESENT_EVENT_MASK_IDLE_NOTIFY);
    xcb_change_window_attributes(c, w, XCB_CW_EVENT_MASK, &mask); xcb_flush(c);
    XWindowAttributes a; int there = XGetWindowAttributes(d, w, &a) && a.map_state == IsViewable; char *called = title(d, w);
    stamp(); printf("window 0x%lx \"%s\", %ld pixels, %s; server %s %d, explicit sync %s\n", w, called ? called : "", size, there ? "there" : "away", ServerVendor(d), VendorRelease(d), sync_ ? "offered" : "not offered"); fflush(stdout);
    static const char *MODE[] = {"copy", "flip", "skip", "suboptimal"};
    // all: since the watch began; gives: whether this game's pictures are given back by an event at all
    int shown[4] = {0}, idle = 0, told = 0, gives = 0, gone = 0; long all = 0, back = 0; double second = now(), heard = now();
    while (!gone && now() < until) {
        struct pollfd p = {xcb_get_file_descriptor(c), POLLIN, 0}; poll(&p, 1, 100); if (xcb_connection_has_error(c)) break;
        for (xcb_generic_event_t *v; (v = xcb_poll_for_event(c)); free(v)) switch (v->response_type & 127) {
            case XCB_GE_GENERIC: {
                xcb_ge_generic_event_t *g = (void *) v; if (g->extension != e->major_opcode) break;
                if (g->event_type == XCB_PRESENT_COMPLETE_NOTIFY) { xcb_present_complete_notify_event_t *k = (void *) v; if (k->kind == XCB_PRESENT_COMPLETE_KIND_PIXMAP) { shown[k->mode & 3]++; all++; answered(k->serial, 0); heard = now(); told = 0; } }
                else if (g->event_type == XCB_PRESENT_IDLE_NOTIFY) { idle++; back++; gives = 1; answered(((xcb_present_idle_notify_event_t *) v)->serial, 1); heard = now(); told = 0; }
                else if (g->event_type == XCB_PRESENT_CONFIGURE_NOTIFY) { xcb_present_configure_notify_event_t *k = (void *) v; stamp(); printf("size %dx%d at %d,%d\n", k->width, k->height, k->x, k->y); }
                break; }
            case XCB_MAP_NOTIFY: stamp(); puts("the window is there (mapped)"); there = 1; told = 0; heard = now(); break;
            case XCB_UNMAP_NOTIFY: stamp(); puts("the window is away (unmapped)"); there = 0; break;
            case XCB_VISIBILITY_NOTIFY: stamp(); printf("visibility %d\n", ((xcb_visibility_notify_event_t *) v)->state); break;
            case XCB_DESTROY_NOTIFY: gone = 1; break;
        }
        double t = now();
        if (t - second >= 1) {
            int n = shown[0] + shown[1] + shown[2] + shown[3];
            if (n || idle) { stamp(); printf("shown %d (", n); for (int i = 0; i < 4; i++) if (shown[i]) printf(" %s %d", MODE[i], shown[i]); printf(" ), given back %d\n", idle); }
            memset(shown, 0, sizeof shown); idle = 0; second = t;
        }
        // a window that is away may rest as long as it likes
        if (there && !gone && !told && t - heard > 2) {
            told = 1; long kept = twice ? all > back ? all - back : 0 : held; const char *rough = twice ? " (roughly: the serials repeat)" : ""; stamp();
            if (!all && !back) puts("SILENT for 2 s: no answer about a picture since the watch began. None was sent, or the first is not answered, or the game draws past Present");
            else if (!gives && sync_) printf("SILENT for 2 s: %ld shown, and no word of any given back: probably they come back by a signal (explicit sync), so whether they are held is NOT KNOWN from here\n", all);
            else if (kept < 2) printf("SILENT for 2 s: %ld shown, %ld still held%s (one is usual, it is on the screen). The game sent nothing new, or the server has not shown it\n", all, kept, rough);
            else printf("SILENT for 2 s: %ld shown, %ld STILL HELD by the server or the desktop%s\n", all, kept, rough);
            fflush(stdout); double ask = now(); free(xcb_get_input_focus_reply(c, xcb_get_input_focus(c), 0)); stamp(); printf("the server itself answers in %.1f ms\n", (now() - ask) * 1000);
        }
        fflush(stdout);
    }
    return 0;
}
