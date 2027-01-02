package ua.zentix.incoming.exam;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.fml.ModList;
import ua.zentix.base.api.Craft;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.warhead.ContactPath;
import ua.zentix.incoming.warhead.Warheads;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** What is played. New scenes are added at the end: a scene's place in the world, and so its luck, goes by its number. Coordinates are from the first block of air over the grass: -1 grass, -2 to -4 dirt, stone below. */
final class Scenes {
    private static final List<Scene> ALL = new ArrayList<>();

    private Scenes() {}

    static List<Scene> all() {
        return ALL;
    }

    static int number(Scene s) {
        return ALL.indexOf(s);
    }

    /** Played before the first that is told: the laws' classes are read, and compiled in part. */
    static List<Scene> warm() {
        return ALL.stream().filter(s -> List.of("tnt-brick-in", "creeper-wood-at", "weapon-drone", "t10a", "fire-room").contains(s.id())).toList();
    }

    private static Scene add(String id, String parts, int half, int up, int down, Scene.Play build, Scene.Play act) {
        Scene s = new Scene(id, parts, false, half, up, down, 40, 1200, build, act);
        ALL.add(s);
        return s;
    }

    /** The one added last, changed. */
    private static void as(Scene s) {
        ALL.set(ALL.size() - 1, s);
    }

    private static final int TWO_STOREYS = 30;

    static {
        // --- a charge in and at a house of each stuff, 13 x 9, two storeys: the room is x 1..5, z 1..7
        String[][] houses = {{"wood", "r7d"}, {"brick", "t2a"}, {"stone", "t3a"}};
        for (String[] h : houses) {
            as(add("tnt-" + h[0] + "-in", "burst solid", TWO_STOREYS, 24, 8, s -> house(s, h[1]), s -> s.tnt(-2.5, 0, .5)).often());
            as(add("tnt-" + h[0] + "-at", "burst solid", TWO_STOREYS, 24, 8, s -> house(s, h[1]), s -> s.tnt(0, 0, -6.5)).often());
            add("creeper-" + h[0] + "-in", "burst solid", TWO_STOREYS, 24, 8, s -> house(s, h[1]), s -> s.creeper(-2.5, 0, .5));
            add("creeper-" + h[0] + "-at", "burst solid", TWO_STOREYS, 24, 8, s -> house(s, h[1]), s -> s.creeper(0, 0, -6.5));
        }
        add("tnt-glass-at", "burst solid", 30, 20, 8, s -> s.plan("t12a", -6, 0, -3), s -> s.tnt(0, 0, -11.5));
        as(add("tnt-flats-in", "burst solid", 36, 44, 8, s -> flats(s), s -> s.tnt(-9.5, 8, -3)).often());
        add("tnt-flats-at", "burst solid", 36, 44, 8, s -> flats(s), s -> s.tnt(0, 0, -7.5));
        as(add("tnt-tower-foot", "burst solid", 36, 60, 8, s -> s.plan("t18a", -3, 0, -3).zone("its upper half", -3, 19, -3, 3, 37, 3), s -> s.tnt(.5, 0, .5)).often());
        as(add("tnt-bridge-pier", "burst solid", 44, 24, 8, s -> s.plan("t11a", -20, 0, -2).zone("far spans", 6, 0, -2, 20, 7, 2), s -> s.tnt(-3.5, 0, -3)).often());

        // --- under ground
        as(add("creeper-mine", "burst", 32, 12, 40, s -> {
            tunnel(s, -20, 10, 0, 0);
            tunnel(s, 10, 10, 0, 16);
            for (int x = -18; x < 10; x += 6) s.set(x, -28, 0, Blocks.TORCH);
            s.body("in sight, 4 off", EntityType.VILLAGER, .5, -28, .5);
            s.body("in sight, 8 off", EntityType.VILLAGER, -3.5, -28, .5);
            s.body("round the corner, 11 off", EntityType.VILLAGER, 10.5, -28, 6.5);
            s.body("behind rock, 4 off", EntityType.VILLAGER, 4.5, -28, 5.5);
            s.box(4, -28, 5, 4, -27, 5, Blocks.AIR);
            s.zone("rock", -30, -38, -30, 30, -20, 30);
        }, s -> s.creeper(4.5, -28, .5)).often());
        add("tnt-mine", "burst", 32, 12, 40, s -> {
            tunnel(s, -20, 10, 0, 0);
            tunnel(s, 10, 10, 0, 16);
            s.body("round the corner, 11 off", EntityType.VILLAGER, 10.5, -28, 6.5);
            s.zone("rock", -30, -38, -30, 30, -20, 30);
        }, s -> s.tnt(4.5, -28, .5));
        as(add("tnt-cave-mouth", "burst solid", 36, 40, 10, s -> {
            hill(s, 26);
            // a hall with a mouth on either side and a pocket off it
            s.box(-7, 0, -7, 7, 7, 7, Blocks.AIR).box(-34, 0, -1, -8, 2, 1, Blocks.AIR).box(8, 0, -1, 34, 2, 1, Blocks.AIR).box(0, 0, 8, 0, 1, 16, Blocks.AIR);
            s.body("in the hall", EntityType.VILLAGER, -5.5, 0, 5.5);
            s.body("back to the wall, 7 off", EntityType.VILLAGER, .5, 0, -6.65);
            s.body("in the mouth, 20 off", EntityType.VILLAGER, 20.5, 0, .5);
            s.body("in the pocket, 15 off", EntityType.VILLAGER, .5, 0, 15.5);
            s.body("on the hill over it", EntityType.VILLAGER, .5, height(26, 0, 0), .5);
            s.zone("the hill", -30, 0, -30, 30, 26, 30);
        }, s -> s.tnt(.5, 0, .5)).often());
        add("tnt-hill", "burst solid", 36, 40, 10, s -> {
            hill(s, 18);
            // a stone house cut into the slope
            s.box(-22, 6, -6, -9, 15, 6, Blocks.AIR);
            s.box(-21, 5, -4, -9, 5, 4, Blocks.STONE_BRICKS).box(-21, 0, -4, -21, 4, 4, Blocks.STONE_BRICKS);
            s.zone("house", Plans.build(s, "t3a", -21, 6, -4));
            s.zone("the hill", -30, 0, -30, 30, 18, 30);
        }, s -> s.tnt(-23.5, 3, .5));
        add("tnt-pond", "burst solid", 28, 20, 14, s -> {
            s.box(-8, -7, -8, 3, -1, 8, Blocks.WATER);
            s.shell(5, -6, -4, 13, -1, 4, Blocks.STONE_BRICKS);
            s.zone("cellar", 4, -6, -4, 13, -1, 4);
            s.body("in the cellar", EntityType.VILLAGER, 11.5, -5, .5);
        }, s -> s.tnt(1.5, -6, .5));
        as(add("tnt-shut-room", "burst solid", 26, 20, 8, s -> {
            s.shell(-5, 0, -4, 5, 4, 4, Blocks.STONE_BRICKS).box(0, 1, -3, 0, 3, 3, Blocks.STONE_BRICKS);
            s.zone("the room", -5, 0, -4, 5, 4, 4).zone("the other half", 1, 0, -4, 5, 4, 4);
            s.body("next room", EntityType.VILLAGER, 3.5, 1, .5);
            s.body("outside", EntityType.VILLAGER, -9.5, 0, .5);
        }, s -> s.tnt(-2.5, 1, .5)).often());
        add("tnt-vault", "burst", 26, 20, 8, s -> {
            s.shell(-4, 0, -4, 4, 6, 4, Blocks.OBSIDIAN);
            s.zone("the vault", -4, 0, -4, 4, 6, 4);
            s.body("outside", EntityType.VILLAGER, -6.5, 0, .5);
            s.body("within", EntityType.VILLAGER, 2.5, 1, 2.5);
        }, s -> s.tnt(.5, 1, .5));

        // --- rules, claims, belongings
        as(add("creeper-no-griefing", "burst world", TWO_STOREYS, 24, 8, s -> {
            house(s, "r7d");
            s.body("in the room", EntityType.VILLAGER, -4.5, 0, 2.5);
            s.l.getGameRules().getRule(GameRules.RULE_MOBGRIEFING).set(false, s.l.getServer());
            s.after.add(() -> s.l.getGameRules().getRule(GameRules.RULE_MOBGRIEFING).set(true, s.l.getServer()));
        }, s -> s.creeper(-2.5, 0, .5)).often());
        as(add("claim", "world burst solid", 40, 60, 8, s -> {
            // theirs from x 6 on; a tower outside leans over it when it falls
            s.zone("the tower", Plans.build(s, "t18a", -4, 0, -3));
            s.zone("theirs", Plans.build(s, "t2a", 8, 0, -4));
            s.zone("their ground", 6, -6, -20, 30, -1, 20);
            s.claims.add(p -> p.getX() >= s.o.getX() + 6);
            s.body("theirs, in his house", EntityType.COW, 12.5, 0, .5);
        }, s -> {
            s.tnt(3.5, 0, .5);
            s.tnt(3.5, 0, -1.5);
            s.tnt(-.5, 0, .5);
        }).often());
        as(add("chest", "world burst", TWO_STOREYS, 24, 8, s -> {
            house(s, "r7d");
            BlockPos near = s.at(-5, 0, 2), far = s.at(4, 0, 2), up = s.at(3, 4, 2);
            for (BlockPos p : List.of(near, far, up)) s.set(p, Blocks.CHEST.defaultBlockState());
            s.fill(near, Items.DIAMOND, 640);
            s.fill(far, Items.EMERALD, 640);
            s.fill(up, Items.NETHERITE_INGOT, 640);
            s.count("diamonds of 640", Items.DIAMOND);
            s.count("emeralds of 640", Items.EMERALD);
            s.count("netherite of 640", Items.NETHERITE_INGOT);
        }, s -> s.tnt(-2.5, 0, .5)).often());
        add("other-mods", "world burst", 30, 24, 8, s -> {
            need("create");
            s.command("fill ~-6 ~ ~-3 ~-4 ~3 ~-1 create:fluid_tank");
            s.command("fill ~3 ~ ~-4 ~5 ~2 ~4 create:item_vault[axis=z]");
            s.command("fill ~-6 ~ ~3 ~-2 ~3 ~3 create:framed_glass");
            s.command("fill ~-6 ~4 ~3 ~-2 ~4 ~3 create:brass_casing");
            s.command("fill ~-1 ~ ~5 ~1 ~2 ~7 create:andesite_casing");
            s.zone("tank", -6, 0, -3, -4, 3, -1).zone("vault", 3, 0, -4, 5, 2, 4).zone("glass", -6, 0, 3, -2, 3, 3);
        }, s -> s.tnt(-.5, 0, .5));
        add("sand-map", "solid world", 34, 24, 10, s -> {
            // streets and roofs of powder over nothing, as map makers leave them
            s.box(-24, -3, -24, 24, -3, 24, Blocks.AIR).box(-24, -2, -24, 24, -2, 24, Blocks.BLACK_CONCRETE_POWDER).box(-24, -1, -24, 24, -1, 24, Blocks.AIR).box(-24, -1, -24, 24, -1, 24, Blocks.GRAY_CARPET);
            s.zone("streets away from it", -24, -2, -24, -8, -2, 24);
        }, s -> s.tnt(14.5, 0, .5));
        add("island", "solid burst", 30, 50, 8, s -> {
            for (int x = -12; x <= 12; x++) for (int z = -12; z <= 12; z++) for (int y = 0; y < 8; y++) if (Math.hypot(x, z) < 5 + y) s.set(x, 24 + y, z, y > 6 ? Blocks.GRASS_BLOCK : Blocks.STONE);
            s.zone("the island", -12, 24, -12, 12, 31, 12);
        }, s -> s.tnt(6.5, 32, .5));

        // --- what somebody else built, with no word of ours in it: the game's own structures
        for (String[] p : new String[][]{{"village", "village_plains", "64", "40"}, {"mansion", "mansion", "64", "50"}, {"outpost", "pillager_outpost", "48", "50"}, {"hut", "swamp_hut", "24", "24"}}) {
            int half = Integer.parseInt(p[2]), up = Integer.parseInt(p[3]);
            as(add("tnt-" + p[0], "burst solid", half, up, 16, s -> structure(s, p[1], half), s -> {
                BlockPos at = indoors(s, half);
                s.tnt(at.getX() + .5, at.getY(), at.getZ() + .5);
            }).lasts(60, 1800));
            add("idle-" + p[0], "world", half, up, 16, s -> structure(s, p[1], half), s -> {});
            as(ALL.getLast().lasts(200, 200));
        }
        as(add("idle-strange", "world", 40, 60, 10, Scenes::strange, s -> {}).lasts(200, 200).often());
        // one torch's worth of a touch far from all of it
        add("touch-strange", "world solid", 40, 60, 10, Scenes::strange, s -> s.tnt(36.5, 0, 36.5));

        // --- craft
        as(craft("craft-hangar", 1).lasts(120, 1200).often());

        // --- our weapons, each into the same flats, as it comes
        for (WeaponType w : WeaponType.values()) {
            if (w == WeaponType.NUKE) continue;
            String id = "weapon-" + w.getSerializedName();
            add(id, "weapon burst solid", 64, 48, 24, s -> flats(s), s -> strike(s, w));
            as(w == WeaponType.DRONE ? ALL.getLast().lasts(60, 2400).often() : ALL.getLast().lasts(60, 2400));
        }
        as(add("salvo", "weapon burst solid", 96, 48, 20, Scenes::town, s -> {
            for (int i = 0; i < 20; i++) {
                int n = i;
                s.later.put(1 + 2 * i, () -> hit(s, n % 5 == 4 ? WeaponType.MISSILE : WeaponType.ROCKET, Vec3.atCenterOf(s.at(-50 + n * 37 % 100, 40, -70)), Vec3.atCenterOf(s.at(-50 + n * 37 % 100, 2, -40 + n * 53 % 90))));
            }
        }).lasts(100, 3600));

        // --- many
        add("tnt-heap-37", "burst solid", 48, 130, 10, s -> tall(s), s -> heap(s, 37));
        as(ALL.getLast().lasts(60, 2400));
        as(add("tnt-500", "burst solid", 96, 130, 24, s -> tall(s), s -> heap(s, 500)).lasts(60, 3600));
        as(add("tnt-5000", "burst solid city", 120, 130, 40, s -> {
            tall(s);
            town(s);
        }, s -> heap(s, 5000)).lasts(60, 6000));

        // --- fire
        as(add("fire-room", "fire solid", 24, 20, 8, s -> {
            s.shell(-4, 0, -4, 4, 4, 4, Blocks.STONE_BRICKS).box(-3, 1, -3, 3, 1, 3, Blocks.OAK_PLANKS);
            s.zone("the boards", -3, 1, -3, 3, 1, 3);
            s.body("within", EntityType.VILLAGER, 3.3, 2, 3.3);
        }, s -> {
            s.set(0, 2, 0, Blocks.OAK_PLANKS);
            flame(s, 1, 2, 0);
        }).lasts(600, 2400));
        add("fire-house", "fire solid", 30, 24, 8, s -> house(s, "r7d"), s -> flame(s, -5, 0, 1));
        as(ALL.getLast().lasts(1200, 6000));
        add("fire-stone-house", "fire solid", 30, 24, 8, s -> house(s, "t3a"), s -> {
            // a heap of boards in the corner, up to the floor of boards
            s.box(-5, 0, 1, -5, 2, 1, Blocks.OAK_PLANKS);
            flame(s, -4, 0, 1);
        });
        as(ALL.getLast().lasts(1200, 6000));
        add("fire-rain", "fire solid", 30, 24, 8, s -> {
            house(s, "r7d");
            s.l.setWeatherParameters(0, 1 << 20, true, false);
            s.after.add(() -> s.l.setWeatherParameters(1 << 20, 0, false, false));
        }, s -> flame(s, -5, 0, 1));
        as(ALL.getLast().lasts(1200, 6000));
        add("fire-row", "fire solid", 34, 24, 8, s -> s.plan("t4a", -14, 0, -4).zone("fourth house", 8, 0, -4, 14, 7, 4), s -> flame(s, -3, 4, 0));
        as(ALL.getLast().lasts(1200, 6000));
        add("tnt-wood-burning", "fire burst solid", 30, 24, 8, s -> house(s, "r7d"), s -> {
            flame(s, -5, 0, 1);
            s.later.put(400, () -> s.tnt(3.5, 0, .5));
        });
        as(ALL.getLast().lasts(500, 3600));

        ALL.addAll(Plans.cases());
        for (String quick : List.of("t8a", "t9a", "t10a", "r1", "r14a")) for (int i = 0; i < ALL.size(); i++) if (ALL.get(i).id().equals(quick)) ALL.set(i, ALL.get(i).often());

        // new ones from here on
        // the far side is out of memory when it happens, and comes back later: as if it had been there (the second is the same with all of it there)
        for (boolean there : new boolean[]{false, true}) {
            as(add(there ? "edge-there" : "edge-away", "world burst solid", 88, 44, 8, s -> {
                s.zone("flats", Plans.build(s, "t10a", 40, 0, -5));
                s.zone("near end", 40, 0, -5, 51, 27, 5);
            }, s -> {
                if (!there) s.away(-88, 8);
                s.later.put(299, s::tellAway);
                s.later.put(300, () -> s.way.charge(s.l, Vec3.atCenterOf(s.at(36, 0, 0)), 200));
                s.later.put(420, s::back);
                s.later.put(560, () -> {});
            }).lasts(560, 2400));
        }
        as(add("machine", "world burst", 24, 20, 8, s -> {
            // two observers that look at each other: a clock that stops for good if anything of it is touched
            s.set(s.at(9, 0, 0), Blocks.OBSERVER.defaultBlockState().setValue(net.minecraft.world.level.block.ObserverBlock.FACING, net.minecraft.core.Direction.EAST));
            s.set(s.at(10, 0, 0), Blocks.OBSERVER.defaultBlockState().setValue(net.minecraft.world.level.block.ObserverBlock.FACING, net.minecraft.core.Direction.WEST));
            s.box(7, 0, -2, 7, 3, 2, Blocks.OBSIDIAN);
            int[] beats = {0};
            s.asked.put("beats", () -> beats[0]);
            for (int t = 60; t < 120; t++) s.later.put(t, () -> beats[0] += s.l.getBlockState(s.at(9, 0, 0)).is(Blocks.OBSERVER) && s.l.getBlockState(s.at(9, 0, 0)).getValue(net.minecraft.world.level.block.ObserverBlock.POWERED) ? 1 : 0);
        }, s -> {
            s.l.setBlockAndUpdate(s.at(9, 0, 0), s.l.getBlockState(s.at(9, 0, 0)).setValue(net.minecraft.world.level.block.ObserverBlock.POWERED, true));
            s.l.scheduleTick(s.at(9, 0, 0), Blocks.OBSERVER, 2);
            s.tnt(-.5, 0, .5);
        }).lasts(130, 200));
        as(add("end-island", "solid burst end", 32, 40, 12, s -> {
            for (int x = -14; x <= 14; x++) for (int z = -14; z <= 14; z++) for (int y = -6; y < 0; y++) if (Math.hypot(x, z) < 20 + y) s.set(x, y, z, Blocks.END_STONE);
            s.zone("the island", -14, -6, -14, 14, -1, 14);
            house(s, "t2a");
        }, s -> s.tnt(-2.5, 0, .5)));
        as(add("nuke-1kt", "weapon city nuke", 96, 48, 20, Scenes::town, s -> ua.zentix.incoming.nuclear.NuclearWarhead.detonate(s.l, Vec3.atBottomCenterOf(s.at(-230, 0, 0)), 1, false, null, 1f)).lasts(200, 3600));
        // the same tower: one charge in its foot (tnt-tower-foot), that one and two outside the wall, those two alone; and the three of `claim` with nobody's land beside them
        add("tower-three", "burst solid", 36, 60, 8, s -> s.zone("the tower", Plans.build(s, "t18a", -3, 0, -3)), s -> {
            s.tnt(.5, 0, .5);
            s.tnt(4.5, 0, .5);
            s.tnt(4.5, 0, -1.5);
        });
        add("tower-two-outside", "burst solid", 36, 60, 8, s -> s.zone("the tower", Plans.build(s, "t18a", -3, 0, -3)), s -> {
            s.tnt(4.5, 0, .5);
            s.tnt(4.5, 0, -1.5);
        });
        add("claim-of-nobody", "burst solid", 40, 60, 8, s -> {
            s.zone("the tower", Plans.build(s, "t18a", -4, 0, -3));
            s.zone("theirs", Plans.build(s, "t2a", 8, 0, -4));
        }, s -> {
            s.tnt(3.5, 0, .5);
            s.tnt(3.5, 0, -1.5);
            s.tnt(-.5, 0, .5);
        });
        // with the fuse a player's own TNT has: four seconds in which anybody may know of it
        as(craft("craft-hangar-lit", 80).lasts(200, 1200).often());
        as(add("tnt-flats-lit", "burst solid", 36, 44, 8, s -> flats(s), s -> s.tnt(-9.5, 8, -3, 80)).lasts(120, 1200).often());
        as(add("tnt-mansion-lit", "burst solid", 64, 50, 16, s -> structure(s, "mansion", 64), s -> {
            BlockPos at = indoors(s, 64);
            s.tnt(at.getX() + .5, at.getY(), at.getZ() + .5, 80);
        }).lasts(120, 1800));
    }

    /** A charge in a hull of boards that stands in a stone hall with one side open. */
    private static Scene craft(String id, int fuse) {
        return add(id, "craft burst", 36, 30, 8, s -> {
            need("sable");
            s.shell(-14, 0, -10, 14, 12, 10, Blocks.STONE_BRICKS).box(-14, 1, -6, -14, 9, 6, Blocks.AIR);
            hull(s);
            s.zone("hangar", -14, 0, -10, 14, 12, 10);
        }, s -> s.later.put(20, () -> {
            var c = Craft.near(s.l, s.o.getCenter().add(0, 4, 0), 12).getFirst();
            int whole = cells(s);
            s.asked.put("hull lost", () -> 100. * (whole - cells(s)) / whole);
            Vec3 in = Craft.center(c);
            s.tnt(in.x - s.o.getX(), in.y - s.o.getY(), in.z - s.o.getZ(), fuse);
        }));
    }

    private static void need(String mod) {
        if (!ModList.get().isLoaded(mod)) throw new IllegalStateException("needs " + mod);
    }

    private static void house(Stage s, String plan) {
        s.zone("house", Plans.build(s, plan, -6, 0, -4));
        s.zone("other half", 1, 0, -4, 6, 7, 4).zone("upper floor", -6, 4, -4, 6, 7, 4);
        s.body("in the other room", EntityType.VILLAGER, 4.5, 0, 2.5);
        s.body("in the street, 12 off", EntityType.VILLAGER, 0.5, 0, -12.5);
    }

    private static void flats(Stage s) {
        s.zone("flats", Plans.build(s, "t10a", -12, 0, -5));
        s.zone("other end", 1, 0, -5, 12, 27, 5);
    }

    private static void tunnel(Stage s, int x0, int x1, int z0, int z1) {
        s.box(x0, -28, z0, x1, -27, z1, Blocks.AIR);
    }

    private static int height(int top, int x, int z) {
        return (int) Math.max(0, top - Math.pow(Math.hypot(x, z) / 32, 2) * top);
    }

    private static void hill(Stage s, int top) {
        for (int x = -32; x <= 32; x++) for (int z = -32; z <= 32; z++) for (int y = 0, h = height(top, x, z); y < h; y++) s.set(x, y, z, y == h - 1 ? Blocks.GRASS_BLOCK : y > h - 4 ? Blocks.DIRT : Blocks.STONE);
    }

    /** As the game itself puts it there. */
    private static void structure(Stage s, String name, int half) {
        s.command("place structure minecraft:" + name + " ~ ~ ~");
        s.l.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new net.minecraft.world.phys.AABB(s.o).inflate(half), e -> !(e instanceof net.minecraft.world.entity.player.Player)).forEach(net.minecraft.world.entity.Entity::discard);
        List<BlockPos> in = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(s.at(-half, 1, -half), s.at(half, 38, half))) if (Land.matter(Block.getId(s.l.getBlockState(p)))) in.add(p.immutable());
        if (in.size() < 20) throw new IllegalStateException("nothing was built");
        s.zone("all of it", in);
    }

    /** The place nearest the middle that has a floor, a roof and a wall, from the scene's middle. */
    private static BlockPos indoors(Stage s, int half) {
        BlockPos best = null;
        for (BlockPos p : BlockPos.betweenClosed(s.at(-half + 10, 0, -half + 10), s.at(half - 10, 6, half - 10))) {
            if (!s.l.getBlockState(p).isAir() || !s.l.getBlockState(p.above()).isAir() || !Land.matter(Block.getId(s.l.getBlockState(p.below())))) continue;
            boolean roof = false;
            for (int y = 2; y < 7 && !roof; y++) roof = Land.matter(Block.getId(s.l.getBlockState(p.above(y))));
            if (roof && (best == null || p.distSqr(s.o) < best.distSqr(s.o))) best = p.immutable();
        }
        if (best == null) throw new IllegalStateException("no room in it");
        return best.subtract(s.o);
    }

    /** What players build against all reason: it stood, so it stands. */
    private static void strange(Stage s) {
        // an arm of stone without a counterweight, a slab on one post, a floating lamp, sand on a torch's place, a house in the air, a long glass bridge
        s.box(-30, 0, -30, -30, 20, -30, Blocks.STONE_BRICKS).box(-29, 20, -30, -6, 20, -30, Blocks.STONE_BRICKS);
        s.box(-20, 0, -10, -20, 9, -10, Blocks.OAK_FENCE).box(-28, 10, -18, -12, 10, -2, Blocks.SMOOTH_STONE);
        s.set(0, 30, 0, Blocks.GLOWSTONE);
        s.box(4, 12, -20, 16, 12, -8, Blocks.SAND);
        s.zone("house in the air", Plans.build(s, "t2a", 4, 24, 8));
        s.box(-30, 14, 20, 0, 14, 20, Blocks.GLASS);
        s.box(20, 0, -28, 24, 40, -24, Blocks.BRICKS).box(21, 0, -27, 23, 40, -25, Blocks.AIR).box(20, 0, -28, 24, 1, -26, Blocks.AIR);
        s.box(-10, 0, 30, 10, 0, 30, Blocks.GRAVEL).box(-10, 1, 30, 10, 6, 30, Blocks.BOOKSHELF);
        s.zone("all of it", -34, 0, -34, 34, 50, 34);
    }

    /** A hull of boards on the hangar's floor, 11 x 5 x 7, and the game's word to Sable to make a craft of it. */
    private static void hull(Stage s) {
        s.shell(-5, 2, -3, 5, 6, 3, Blocks.SPRUCE_PLANKS).box(-3, 4, -3, 3, 4, -3, Blocks.GLASS).box(0, 3, -2, 0, 5, 2, Blocks.SPRUCE_PLANKS).box(0, 3, 0, 0, 4, 0, Blocks.AIR);
        BlockPos a = s.at(-5, 2, -3), b = s.at(5, 6, 3);
        s.command(String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d", a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ()));
    }

    private static int cells(Stage s) {
        int n = 0;
        for (var c : Craft.near(s.l, s.o.getCenter().add(0, 4, 0), 30)) for (BlockPos p : Craft.plotCells(c)) if (!s.l.getBlockState(p).isAir()) n++;
        return n;
    }

    private static void strike(Stage s, WeaponType w) {
        if (w == WeaponType.BUNKER) {
            Vec3 in = Vec3.atBottomCenterOf(s.at(-8, 28, 1)), at = Vec3.atCenterOf(s.at(-8, -7, 1));
            Warheads.bunker(s.l, at, in, null, null);
            return;
        }
        double down = w == WeaponType.MISSILE || w == WeaponType.KH_101 ? .05 : w == WeaponType.ROCKET ? 1 : .7;
        Vec3 to = Vec3.atCenterOf(s.at(-7, 9, -5));
        hit(s, w, to.add(0, 40 * down, -40), to);
    }

    /** Along a line till it meets something, as a body in flight does. */
    private static void hit(Stage s, WeaponType w, Vec3 from, Vec3 to) {
        Vec3 dir = to.subtract(from).normalize();
        BlockHitResult h = s.l.clip(new ClipContext(from, from.add(dir.scale(160)), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty()));
        if (h.getType() == HitResult.Type.MISS) throw new IllegalStateException(w + " met nothing");
        ContactPath.Burst b = ContactPath.burst(s.l, w, h.getLocation(), dir);
        Warheads.detonateHeading(s.l, w, b.at(), b.holed(), dir);
    }

    private static void flame(Stage s, int x, int y, int z) {
        BlockPos p = s.at(x, y, z);
        s.l.setBlockAndUpdate(p, net.minecraft.world.level.block.BaseFireBlock.getState(s.l, p));
    }

    /** Thirty storeys of concrete and glass, 19 by 19. */
    private static void tall(Stage s) {
        int r = 9;
        List<BlockPos> in = new ArrayList<>();
        for (int k = 0; k < 30; k++) for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            boolean out = Math.abs(x) == r || Math.abs(z) == r, post = (x + r) % 6 == 0 && (z + r) % 6 == 0, across = (x + r) % 6 == 0 && z != 0;
            for (int y = 0; y < 3; y++) if (out || post || across) s.set(x, 4 * k + y, z, out && !post && y == 1 ? Blocks.GLASS : Blocks.GRAY_CONCRETE);
            s.set(x, 4 * k + 3, z, Blocks.SMOOTH_STONE);
        }
        s.zone("the tower", -r, 0, -r, r, 119, r);
    }

    private static void heap(Stage s, int count) {
        int n = 0;
        for (int y = 0; n < count && y < 100; y++) for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8 && n < count; z++) {
            if (!s.l.getBlockState(s.at(x, y, z)).isAir()) continue;
            s.set(x, y, z, Blocks.TNT);
            n++;
        }
        s.tnt(.5, 3, -11.5, 1);
        // the lowest corner is lit by hand, whoever stands near it
        for (int x = -8; x <= 8; x++) if (s.l.getBlockState(s.at(x, 0, -8)).is(Blocks.TNT)) {
            s.l.removeBlock(s.at(x, 0, -8), false);
            s.tnt(x + .5, 0, -7.5, 2);
            break;
        }
    }

    /** Small houses by turns of wood, brick and stone, eighteen blocks from middle to middle, none in the middle itself. */
    private static void town(Stage s) {
        List<BlockPos> in = new ArrayList<>();
        String[] of = {"r7d", "t2a", "t3a", "t10a"};
        for (int i = -2; i <= 2; i++) for (int k = -3; k <= 3; k++) if (Math.abs(i) > 0 || Math.abs(k) > 1) in.addAll(Plans.build(s, of[Math.floorMod(i * 3 + k * 5, 4)], 32 * i - 7, 0, 18 * k - 4));
        s.zone("the town", in);
    }

}
