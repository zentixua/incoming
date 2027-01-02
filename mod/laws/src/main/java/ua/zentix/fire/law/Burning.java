package ua.zentix.fire.law;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.SortedMap;
import java.util.concurrent.ConcurrentHashMap;

import ua.zentix.laws.keys.LongInts;
import ua.zentix.laws.seam.Facts;
import ua.zentix.laws.seam.Heat;

/**
 * {@link Fire} behind the engine's seam: blocks by their codes, whose doing by its deed. It goes by whole steps of a second and keeps what was asked beyond them. Saved it is the same fire to a float and not to a bit: whoever has to come out the
 * same with a stop and without one goes on from what was saved each time it saves.
 */
public final class Burning implements Heat {
    private static final double STEP = 1;
    private static final int VERSION = 1;

    private static long key(int x, int y, int z) {
        return ua.zentix.fire.law.Place.key(x, y, z);
    }

    /** What a fire sees in a block: the same for all blocks of a code. */
    private static Stuff seen(Facts facts, int code) {
        if (code == 0) return Stuff.AIR;
        ua.zentix.destruction.law.Stuff s = facts.stuff(code);
        if (s.name().equals("glass")) return Stuff.GLASS;
        boolean shuts = s.solid();
        if (facts.turned(code, "burnt") == code || facts.holds(code).getOrDefault("wood", 0.) <= 0) return shuts ? Stuff.STONE : s.form() == ua.zentix.destruction.law.Stuff.Form.VOID ? Stuff.AIR : Stuff.HOLDS;
        return switch (s.form()) {
            case CROWN -> Stuff.LEAVES;
            case LOOSE -> s.name().equals("fence") ? Stuff.THIN : Stuff.GRASS;
            default -> s.cover() < 1 || s.name().equals("door") ? Stuff.THIN : s.name().equals("log") ? Stuff.LOG : Stuff.BOARDS;
        };
    }

    @Override
    public Hearth hearth(Heat.Place place, Facts facts, long seed) {
        return new One(place, facts, seed);
    }

    @Override
    public Hearth again(Heat.Place place, Facts facts, long seed, byte[] saved) {
        One o = new One(place, facts, seed);
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(saved))) {
            return o.read(in) ? o : null;
        } catch (IOException | IndexOutOfBoundsException | NegativeArraySizeException e) { // cut short, or not one of ours
            return null;
        }
    }

    private static final class One implements Hearth, Fire.Told {
        private final Heat.Place place;
        private final Facts facts;
        private final Fire fire;
        private final ConcurrentHashMap<Integer, Stuff> stuffs = new ConcurrentHashMap<>();
        /** By the law's number. */
        private final List<Long> deeds = new ArrayList<>();
        private double rest;
        /** Tenths of their strength blocks were said to have left. */
        private final LongInts said = new LongInts();
        private final List<Turned> turned = new ArrayList<>();
        /** Burnt through, and perhaps not written yet by whoever asks. */
        private final LongInts gone = new LongInts();

        One(Heat.Place place, Facts facts, long seed) {
            this.place = place;
            this.facts = facts;
            fire = new Fire(this::at, this, seed);
        }

        private Stuff at(int x, int y, int z) {
            int code = place.code(x, y, z);
            return code < 0 ? null : gone.containsKey(key(x, y, z)) ? Stuff.AIR : stuffs.computeIfAbsent(code, c -> seen(facts, c));
        }

        private int number(long deed) {
            int i = deeds.indexOf(deed);
            if (i < 0) {
                i = deeds.size();
                deeds.add(deed);
            }
            return i;
        }

        @Override
        public void gone(Cell c) {
            int code = place.code(c.x, c.y, c.z);
            gone.put(key(c.x, c.y, c.z), 1);
            said.remove(key(c.x, c.y, c.z));
            turned.add(new Turned(c.x, c.y, c.z, code, c.stuff == Stuff.GLASS ? 0 : facts.turned(code, "burnt"), deeds.get(c.by())));
        }

        @Override
        public void light(int x, int y, int z, long deed) {
            fire.light(x, y, z, number(deed));
        }

        @Override
        public void heat(int x, int y, int z, double joules, long deed) {
            fire.warm(x, y, z, joules / Fire.TOUCH, number(deed));
        }

        @Override
        public void gas(int x, int y, int z, double joules, SortedMap<String, Double> kg, long deed) {
            fire.gas(x, y, z, joules, Math.max(0, -kg.getOrDefault("oxygen", 0.)), kg.getOrDefault("soot", 0.), number(deed));
        }

        @Override
        public void front(int x, int y, int z, double peak) {
            fire.front(x, y, z, peak);
        }

        @Override
        public void water(int x, int y, int z, double kg) {
            fire.douse(x, y, z, kg / Fire.SOAKED);
        }

        @Override
        public void changed(int x, int y, int z) {
            gone.remove(key(x, y, z));
            fire.changed(x, y, z);
        }

        @Override
        public double looks() {
            return fire.idle() ? Double.POSITIVE_INFINITY : STEP - rest;
        }

        @Override
        public Did on(double seconds) {
            double burnt = fire.burnt;
            turned.clear();
            for (rest += seconds; rest >= STEP - 1e-9; rest = Math.max(0, rest - STEP)) {
                fire.windX = place.wind(0);
                fire.windZ = place.wind(2);
                fire.day = place.day();
                if (!fire.idle()) fire.step(STEP);
            }
            List<Weaker> weaker = new ArrayList<>();
            for (Cell c : fire.active()) {
                if (c.gone() || c.stuff == Stuff.POOL) continue;
                int left = (int) Math.ceil(c.strength() * 10), was = said.get(key(c.x, c.y, c.z));
                if (left == (was < 0 ? 10 : was)) continue;
                said.put(key(c.x, c.y, c.z), left);
                weaker.add(new Weaker(c.x, c.y, c.z, left / 10., deeds.get(c.by())));
            }
            return new Did(List.copyOf(turned), weaker, fire.burnt - burnt);
        }

        @Override
        public boolean burns(int x, int y, int z) {
            Cell c = fire.at(x, y, z);
            return c != null && c.stage() == Cell.Stage.BURNS;
        }

        @Override
        public double left(int x, int y, int z) {
            Cell c = fire.at(x, y, z);
            return c == null ? gone.containsKey(key(x, y, z)) ? 0 : 1 : c.strength();
        }

        @Override
        public double warmth(int x, int y, int z) {
            Halls.Hall h = fire.halls().at(key(x, y, z));
            return h == null ? 293 : h.air.warmth(h.piece.get(key(x, y, z)));
        }

        @Override
        public double holds(int x, int y, int z, String substance) {
            int kind = switch (substance) {
                case "oxygen" -> Draft.O2;
                case "soot" -> Draft.SOOT;
                case "steam" -> Draft.STEAM;
                case "woodgas" -> Draft.FUEL;
                default -> -1;
            };
            if (kind < 0) return 0;
            Halls.Hall h = fire.halls().at(key(x, y, z));
            if (h == null) return kind == Draft.O2 ? Draft.OXYGEN * Draft.P0 / (Draft.R * 293) : 0;
            int p = h.piece.get(key(x, y, z));
            return h.air.kg[kind][p] / h.size[p];
        }

        @Override
        public byte[] save() {
            ByteArrayOutputStream to = new ByteArrayOutputStream();
            try (DataOutputStream o = new DataOutputStream(to)) {
                o.writeInt(VERSION);
                o.writeDouble(rest);
                o.writeInt(deeds.size());
                for (long d : deeds) o.writeLong(d);
                o.writeInt(fire.cells().size());
                for (Cell c : fire.cells()) {
                    Cell.Saved s = c.saved();
                    o.writeInt(s.x());
                    o.writeInt(s.y());
                    o.writeInt(s.z());
                    o.writeByte(s.stuff().ordinal());
                    o.writeBoolean(s.alive());
                    o.writeByte(s.stage().ordinal());
                    o.writeInt(s.by());
                    for (float f : new float[]{s.heat(), s.fuel(), s.charred(), s.soot(), s.wet(), s.ember(), s.cover(), s.outer(), s.deep(), s.coals()}) o.writeFloat(f);
                    o.writeByte(said.get(key(s.x(), s.y(), s.z())));
                }
                List<Halls.Air> airs = fire.airs();
                o.writeInt(airs.size());
                for (Halls.Air a : airs) {
                    o.writeLong(a.first());
                    o.writeInt(a.size());
                    o.writeInt(a.holds().length);
                    for (double d : a.holds()) o.writeDouble(d);
                }
            } catch (IOException e) { // memory does not fail
                throw new UncheckedIOException(e);
            }
            return to.toByteArray();
        }

        private boolean read(DataInputStream in) throws IOException {
            if (in.readInt() != VERSION) return false;
            rest = in.readDouble();
            for (int n = in.readInt(); n > 0; n--) deeds.add(in.readLong());
            for (int n = in.readInt(); n > 0; n--) {
                int x = in.readInt(), y = in.readInt(), z = in.readInt();
                Stuff stuff = Stuff.values()[in.readByte()];
                boolean alive = in.readBoolean();
                Cell.Stage stage = Cell.Stage.values()[in.readByte()];
                int by = in.readInt();
                fire.put(new Cell.Saved(x, y, z, stuff, alive, stage, in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(), by, in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat()));
                int was = in.readByte();
                if (was >= 0) said.put(key(x, y, z), was);
            }
            for (int n = in.readInt(); n > 0; n--) {
                long first = in.readLong();
                int size = in.readInt();
                double[] holds = new double[in.readInt()];
                for (int i = 0; i < holds.length; i++) holds[i] = in.readDouble();
                fire.put(new Halls.Air(first, size, holds));
            }
            return true;
        }
    }
}
