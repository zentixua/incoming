package ua.zentix.laws.run;

import ua.zentix.laws.core.*;
import ua.zentix.laws.run.Mails.*;

import java.util.*;

/** Flight of single blocks by weight alone, what they meet and how they lie down. A stand-in for the rigid bodies, as plain as it can be and still hand over all it has. */
final class Pieces {
    private static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    private final Step s;
    private final Hits hits;
    private final Slides slides;
    private final Run by;
    /** Where something has come to lie in this step. */
    final Set<Long> laid = new HashSet<>();

    Pieces(Step s, Hits hits, Slides slides, Run by) { this.s = s; this.slides = slides; this.hits = hits; this.by = by; }

    /** What a piece of that weight and speed has of a kind, in the account's numbers. */
    static long has(long mg, double vx, double vy, double vz, int kind) {
        double kg = mg / 1e6;
        return kind == Holder.J ? Math.round(.5 * kg * (vx * vx + vy * vy + vz * vz) * 400 * 100) : Math.round(kg * (kind == Holder.NX ? vx : kind == Holder.NY ? vy : vz) * 20 * 1000);
    }

    /** It has changed from one speed to this one: what it got, it got from these. */
    static void gets(Step s, Fly f, double vx, double vy, double vz, Holder heat, Holder push) {
        for (int k = Holder.J; k < Holder.KINDS; k++) s.move(f.deed(), k == Holder.J ? heat : push, Holder.PIECES, k, has(f.mg(), f.vx(), f.vy(), f.vz(), k) - has(f.mg(), vx, vy, vz, k));
    }

    private static void stops(Step s, Fly f) { for (int k = Holder.J; k < Holder.KINDS; k++) s.move(f.deed(), Holder.PIECES, k == Holder.J ? Holder.SKY : Holder.GROUND, k, has(f.mg(), f.vx(), f.vy(), f.vz(), k)); }

    /** The game had kept it: there is no such piece. */
    private static boolean lost(Step s, Fly f) {
        if (!s.lost(f.piece())) return false;
        stops(s, f);
        s.move(f.deed(), Holder.PIECES, Holder.GAME, Holder.KG, f.mg());
        return true;
    }

    /** One tick of its way, block by block. */
    void flies(Fly f) {
        if (lost(s, f)) return;
        int ox = At.x(f.piece().at()), oy = At.y(f.piece().at()), oz = At.z(f.piece().at());
        int x = (int) Math.floor(f.x()), y = (int) Math.floor(f.y()), z = (int) Math.floor(f.z());
        double[] p = {f.x(), f.y(), f.z()}, v = {f.vx(), f.vy(), f.vz()};
        int[] c = {x, y, z};
        if (s.at(ox + x, oy + y, oz + z) != 0) { s.send(1, new Lies(f, f.cell(), At.of(ox + x, oy + y - 1, oz + z), (byte) 2)); return; }
        while (true) {
            // the side by which it leaves this block first
            int way = -1;
            double at = 1;
            for (int k = 0; k < 3; k++) if (v[k] != 0) { double t = ((v[k] > 0 ? c[k] + 1 : c[k]) - p[k]) / v[k]; if (t < at) { at = t; way = k; } }
            if (way < 0) break;
            int[] n = c.clone();
            n[way] += v[way] > 0 ? 1 : -1;
            if (oy + n[1] < by.bottom || s.at(ox + n[0], oy + n[1], oz + n[2]) != 0) {
                s.send(1, new Lies(f, At.of(ox + c[0], oy + c[1], oz + c[2]), At.of(ox + n[0], oy + n[1], oz + n[2]), (byte) (2 * way + (v[way] > 0 ? 1 : 0))));
                return;
            }
            c = n;
        }
        Fly g = new Fly(f.deed(), f.piece(), f.code(), f.mg(), f.x() + f.vx(), f.y() + f.vy(), f.z() + f.vz(), f.vx(), f.vy() - Run.G, f.vz(), f.hard());
        gets(s, g, f.vx(), f.vy(), f.vz(), Holder.WEIGHT, Holder.WEIGHT);
        s.send(1, g);
    }

    /** It hits what it met, if that still stands. */
    void meets(Lies l) {
        if (!l.f().hard() || s.lost(l.f().piece()) || At.y(l.hit()) < by.bottom || s.at(l.hit()) == 0) return;
        int k = l.face();
        double push = l.f().mg() / 1e6 * 20 * Math.abs(k < 2 ? l.f().vx() : k < 4 ? l.f().vy() : l.f().vz());
        // as the rubble of the solid has it: a blow, all at once
        hits.add(l.hit(), new Hits.Hit(l.f().deed(), (byte) k, 1e9, push, l.f().speed()));
    }

    /** All places in which something may come to lie, or from which it may fall on, are asked about together. */
    void asks(List<Lies> lies, List<Landed> landed, List<Rest> rests, Set<Long> gone) {
        Map<Long, Set<Long>> ask = new TreeMap<>(), breaks = new TreeMap<>();
        for (Lies l : lies) for (int up = 0; up < UP; up++) { long at = At.of(At.x(l.place()), At.y(l.place()) + up, At.z(l.place())); if (At.y(at) < by.top && s.at(at) == 0) ask.computeIfAbsent(l.deed(), d -> new TreeSet<>()).add(at); }
        for (Landed l : landed) if (l.how() == Mails.How.LIES) for (int up = 0; up < UP; up++) { long at = At.of(At.x(l.place()), At.y(l.place()) + up, At.z(l.place())); if (At.y(at) < by.top && !by.stuff(s.at(at)).solid()) ask.computeIfAbsent(l.deed(), d -> new TreeSet<>()).add(at); }
        for (Landed l : landed) if (l.how() == Mails.How.LIES && s.at(l.place()) != 0 && !by.stuff(s.at(l.place())).solid()) breaks.computeIfAbsent(l.deed(), d -> new TreeSet<>()).add(l.place());
        for (Rest r : rests) if (s.at(r.at()) != 0 && !gone.contains(r.at())) breaks.computeIfAbsent(r.deed(), d -> new TreeSet<>()).add(r.at());
        s.kept(breaks, ask);
    }
    private static final int UP = 3;

    void lies(Lies l, Set<Long> gone) {
        Fly f = l.f();
        if (lost(s, f)) return;
        stops(s, f);
        if (At.y(l.hit()) >= by.bottom && s.at(l.hit()) == 0 && s.at(l.place()) == 0) { again(f.deed(), f.piece(), f.code(), f.mg(), l.place()); return; }
        down(f.deed(), f.piece(), f.code(), f.code(), f.mg(), l.place());
    }

    /** What was flown outside comes back: its motion has ended there, and what it struck was told by itself. */
    void landed(Landed l, Set<Long> gone, Fires fires) {
        Loose p = l.piece();
        int there = s.at(l.place());
        // grass, a torch, water: it is crushed or gives way first, and the piece lies down a tick later
        if (l.how() == Mails.How.LIES && there != 0 && !by.stuff(there).solid() && by.facts.store(there) == null && s.kept(List.of(p.deed()), List.of(l.place())).isEmpty()) {
            if (!gone.contains(l.place()) && laid.add(l.place())) {
                long mg = by.mg(there) - fires.out(l.place());
                s.bits(p.deed(), l.place(), s.take(p.deed(), l.place(), mg), there, mg);
                s.move(p.deed(), Holder.BLOCKS, Holder.GROUND, Holder.KG, mg);
            }
            s.send(1, l);
            return;
        }
        for (int k = Holder.J; k < Holder.KINDS; k++) s.move(p.deed(), Holder.PIECES, k == Holder.J ? Holder.SKY : Holder.GROUND, k, by.has(p, k));
        if (l.how() == Mails.How.BITS) { s.bits(p.deed(), l.place(), p.piece(), p.code(), p.mg()); s.move(p.deed(), Holder.PIECES, Holder.GROUND, Holder.KG, p.mg()); return; }
        if (l.how() == Mails.How.LIES) down(p.deed(), p.piece(), p.code(), l.as(), p.mg(), l.place()); else drops(p.deed(), p.piece(), p.code(), p.mg(), l.place());
    }

    /** The nearest place over it that is free and allowed, else as an item. */
    private void down(long deed, Write.Piece p, int code, int as, long mg, long place) {
        for (int up = 0; up < UP; up++) {
            long at = At.of(At.x(place), At.y(place) + up, At.z(place));
            if (At.y(at) >= by.top || s.at(at) != 0 || laid.contains(at) || !s.free(deed, at)) continue;
            laid.add(at);
            // what has burnt of it stays away: as a block it is whole again, and what it lacks comes from a name of its own
            s.lay(deed, at, p, as, mg);
            s.move(deed, Holder.PIECES, Holder.BLOCKS, Holder.KG, mg);
            s.move(deed, Holder.WHOLE, Holder.BLOCKS, Holder.KG, by.mg(as) - mg);
            s.send(1, new Rest(deed, at, true));
            // who flies it may bring it back to where it slid off, and again, for ever
            slides.lies(deed, at, code, At.y(at) >= At.y(p.at()) && Math.abs(At.x(at) - At.x(p.at())) <= 1 && Math.abs(At.z(at) - At.z(p.at())) <= 1);
            return;
        }
        drops(deed, p, code, mg, place);
    }
    private void drops(long deed, Write.Piece p, int code, long mg, long place) {
        s.item(deed, place, p, code, mg);
        s.move(deed, Holder.PIECES, Holder.ITEMS, Holder.KG, mg);
        s.move(deed, Holder.WHOLE, Holder.ITEMS, Holder.KG, by.mg(code) - mg);
    }

    /** What lay there is taken away; what was in it is left. What lay on it looks for its hold. */
    void swept(long deed, long at, long mg) {
        int c = s.at(at);
        Buildings.over(s, deed, at);
        s.bits(deed, at, s.take(deed, at, mg), c, mg);
        s.move(deed, Holder.BLOCKS, Holder.GROUND, Holder.KG, mg);
    }

    void rests(Rest r, Set<Long> gone, Fires fires) {
        long at = r.at();
        int c = s.at(at);
        bears(r, c, gone);
        if (c == 0 || !s.falls(r.deed()) || gone.contains(at) || At.y(at) == by.bottom || s.at(At.x(at), At.y(at) - 1, At.z(at)) != 0 || !s.kept(List.of(r.deed()), List.of(at)).isEmpty()) return;
        long mg = by.mg(c) - fires.out(at);
        gone.add(at);
        Buildings.over(s, r.deed(), at);
        slides.opens(r.deed(), at);
        s.move(r.deed(), Holder.BLOCKS, Holder.PIECES, Holder.KG, mg);
        s.note(new Note(at, s.tick, r.deed(), Note.Why.SLID, 0, 0, Run.bears(by.stuff(c)), 0, "", 0));
        Write.Piece p = s.take(r.deed(), at, mg);
        if (by.outside) s.let(new Loose(r.deed(), p, c, mg, 0, 0, 0)); else again(r.deed(), p, c, mg, at);
    }

    /** Whether it is still all that hangs together there: somebody may have built on to it since. */
    private boolean whole(Awake a, long at) { return whole.computeIfAbsent(a, k -> Run.toSet(a.at()).containsAll(by.together(s, List.of(at)))); }
    private final Map<Awake, Boolean> whole = new IdentityHashMap<>();

    /** What has come to lie weighs on what bears it; what came in half a second is one question ({@link Run#EVERY}). */
    private void bears(Rest r, int c, Set<Long> gone) {
        if (c == 0 || !r.fresh() || !s.falls(r.deed()) || gone.contains(r.at()) || !s.loose(r.at())) return;
        long b = Loads.bears(s, by, r.at());
        if (At.y(b) < by.bottom || !by.built(s.at(b))) return;
        Asks a = new Asks(r.deed(), new long[]{b}, new long[]{r.at()});
        // a building with a plan is not asked about the rest of the land
        Awake of = Run.of(s, b);
        if (by.outside && of != null && whole(of, b)) s.foot(a, Run.toSet(of.chunks()));
        s.send(Run.next(s.tick), a);
    }

    /** From rest, from there. */
    private void again(long deed, Write.Piece p, int code, long mg, long from) {
        s.send(1, new Fly(deed, p, code, mg, At.x(from) - At.x(p.at()) + .5, At.y(from) - At.y(p.at()) + .5, At.z(from) - At.z(p.at()) + .5, 0, -Run.G, 0, false));
        s.move(deed, Holder.WEIGHT, Holder.PIECES, Holder.J, has(mg, 0, -Run.G, 0, Holder.J));
        s.move(deed, Holder.WEIGHT, Holder.PIECES, Holder.NY, has(mg, 0, -Run.G, 0, Holder.NY));
    }
}
