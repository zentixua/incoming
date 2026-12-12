package ua.zentix.incoming.registry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.warhead.BreachModel;
import ua.zentix.incoming.warhead.Penetration;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Block and item data maps ({@code data/<mod>/data_maps/block/…}, {@code …/item/…}): law parameters mods and datapacks add
 * to their blocks and items without code.
 */
public final class ModDataMaps {
    /**
     * Block material for body/charge destruction laws ({@code data/incoming/data_maps/block/penetration.json}): medium kind
     * and Young penetrability S (liquids — density, kg/m³), for bomb penetration; FM 5-250 material group for charge breaching
     * ({@link BreachModel}). Keys are blocks and tags; later file entries override earlier ones.
     */
    public static final DataMapType<Block, Penetrability> PENETRATION = DataMapType.builder(Incoming.id("penetration"), Registries.BLOCK,
            Penetrability.CODEC).build();

    /**
     * Radiation shielding of an item while worn ({@code data/incoming/data_maps/item/radiation_shielding.json}): the share of new
     * radiation exposure it stops, in [0, 1] ({@code WornShielding}); a value outside fails to decode, and the loader
     * rejects that file with an error. Incoming lists no items: suits come from armor mods and datapacks.
     */
    public static final DataMapType<Item, Float> RADIATION_SHIELDING = DataMapType.builder(Incoming.id("radiation_shielding"), Registries.ITEM,
            Codec.floatRange(0, 1)).build();

    private ModDataMaps() {}

    public static void register(RegisterDataMapTypesEvent event) {
        event.register(PENETRATION);
        event.register(RADIATION_SHIELDING);
    }

    /**
     * Block penetration medium ({@link Penetration}).
     *
     * @param kind   medium kind
     * @param s      Young penetrability S (liquid — density, kg/m³; impenetrable — 0)
     * @param breach charge-breaching material group (FM 5-250 table B-3); absent — from medium kind ({@link #breaching})
     * @param thickness metres of material represented by one full block; multiply the path inside its shape by this
     */
    public record Penetrability(Penetration.Kind kind, double s, Optional<BreachModel.Material> breach, double thickness) {
        private static final Codec<Double> THICKNESS = Codec.DOUBLE.validate(v -> Double.isFinite(v) && v > 0
                ? DataResult.success(v) : DataResult.error(() -> "thickness must be finite and positive"));
        private static final Codec<Penetration.Kind> KIND = Codec.STRING.xmap(n -> Penetration.Kind.valueOf(n.toUpperCase(Locale.ROOT)),
                k -> k.name().toLowerCase(Locale.ROOT));
        private static final Codec<BreachModel.Material> BREACH = Codec.STRING.xmap(n -> BreachModel.Material.valueOf(n.toUpperCase(Locale.ROOT)),
                m -> m.name().toLowerCase(Locale.ROOT));
        public static final Codec<Penetrability> CODEC = RecordCodecBuilder.create(i -> i.group(
                KIND.fieldOf("kind").forGetter(Penetrability::kind),
                Codec.DOUBLE.optionalFieldOf("s", 0.0).forGetter(Penetrability::s),
                BREACH.optionalFieldOf("breach").forGetter(Penetrability::breach),
                THICKNESS.optionalFieldOf("thickness", 1.0).forGetter(Penetrability::thickness)).apply(i, Penetrability::new));
        /**
         * Solid block without entry — brick-like, S = 1 (estimate: Young does not describe other solids — metal, glass, modded
         * blocks); kind is rock: soil behind it is no stronger, unlike behind a concrete slab. For a block without entry,
         * breaching chooses its own material group ({@code SlabBreach.material}).
         */
        public static final Penetrability OTHER = new Penetrability(Penetration.Kind.ROCK, 1.0, Optional.empty(), 1.0);

        /** Liquid without an entry (modded): water density, kg/m³. */
        public static final Penetrability WATER = new Penetrability(Penetration.Kind.FLUID, 1000, Optional.empty(), 1.0);

        /**
         * Charge-breaching material group: explicit or from medium kind — soil “earth”, rock “rock”, concrete and masonry “rock”
         * (ordinary masonry, unreinforced concrete: “good masonry, concrete block”); liquid and impenetrable — null
         * (liquid is void behind a slab; charge cannot displace impenetrable material).
         */
        @org.jetbrains.annotations.Nullable
        public BreachModel.Material breaching() {
            return switch (kind) {
                case FLUID, STOP -> null;
                default -> breach.orElse(kind == Penetration.Kind.SOIL ? BreachModel.Material.EARTH : BreachModel.Material.ROCK);
            };
        }

        /**
         * Block entry; without one, other mods' blocks by their mining tool: wood without a block entity (no container or
         * machine inside) is a board only where its shape is not a full block (panels, beams, ladders, furniture: the
         * shipped {@code #minecraft:planks} entry); a full wooden block (a log, a mushroom block, solid goods) is a solid
         * metre of poor timber as the shipped bookshelf entry ({@code solid_wood_goods}), else {@link #OTHER} (a solid
         * metre). Other mods' glass joins the shipped glazing entries through the common {@code c:glass_blocks} and
         * {@code c:glass_panes} tags.
         */
        public static Penetrability of(BlockState state) {
            Penetrability p = find(state);
            if (p != null) return p;
            boolean wood = state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_AXE) && !state.hasBlockEntity();
            if (!wood) return OTHER;
            boolean full = state.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO);
            return unlistedWood(full, find(net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState()),
                    find(net.minecraft.world.level.block.Blocks.BOOKSHELF.defaultBlockState()));
        }

        /**
         * Unlisted axe-mined block without a block entity: boards when its shape is not full, solid wood when it is;
         * a missing shipped entry (a pack removed it) falls back to {@link #OTHER}.
         */
        static Penetrability unlistedWood(boolean fullBlock, @org.jetbrains.annotations.Nullable Penetrability boards,
                                          @org.jetbrains.annotations.Nullable Penetrability solidWood) {
            Penetrability p = fullBlock ? solidWood : boards;
            return p != null ? p : OTHER;
        }

        /** Block entry; null — absent. */
        @org.jetbrains.annotations.Nullable
        public static Penetrability find(BlockState state) {
            return state.getBlockHolder().getData(PENETRATION);
        }
    }
}
