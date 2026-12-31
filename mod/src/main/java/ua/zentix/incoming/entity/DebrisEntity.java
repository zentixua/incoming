package ua.zentix.incoming.entity;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Craft;
import ua.zentix.fire.Fires;
import ua.zentix.incoming.warhead.StrikeWiring;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.api.ClaimQuery;
import ua.zentix.incoming.claim.Claims;
import ua.zentix.incoming.strike.StrikeOwner;
import ua.zentix.incoming.strike.StrikeRules;
import ua.zentix.incoming.registry.ModDamageTypes;
import ua.zentix.incoming.registry.ModEntities;

import java.util.UUID;

/**
 * Explosion debris the world keeps or that hurts: a ground clod or chip, a piece of a hit craft, or a real-size part of the weapon's
 * own model ({@link WreckPart}). Flies ballistically (like falling_block), injures those it hits; with {@code debris_stay}, clods
 * settle on loose ground as blocks, model parts stay lying as they landed (a wreck), chips scatter. A hot (fuel-soaked) part burns in
 * flight (client flame and smoke) and lights only fuel it lands on or beside.
 */
public class DebrisEntity extends Entity {
    /** {@code Direction.values()} copies its array on every call; loops over neighbours read this one. */
    private static final net.minecraft.core.Direction[] DIRECTIONS = net.minecraft.core.Direction.values();
    private static final EntityDataAccessor<BlockState> DATA_BLOCK = SynchedEntityData.defineId(DebrisEntity.class, EntityDataSerializers.BLOCK_STATE);
    private static final EntityDataAccessor<Boolean> DATA_HOT = SynchedEntityData.defineId(DebrisEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_CHIP = SynchedEntityData.defineId(DebrisEntity.class, EntityDataSerializers.BOOLEAN);
    /** Model part ({@link WreckPart} ordinal), −1 — a block piece. */
    private static final EntityDataAccessor<Integer> DATA_PART = SynchedEntityData.defineId(DebrisEntity.class, EntityDataSerializers.INT);
    private static final int MAX_AGE = 600;

    private int age;
    private boolean hurtsEntities = true;
    /** A model part that landed under {@code debris_stay}: it lies as a wreck the world keeps (saved, no age limit). */
    private boolean lying;
    /** Ticks a burning part's fuel lasts ({@link WreckPart#burnTicks}); then it is cold. Server only. */
    private int burnFor = Integer.MAX_VALUE;
    /** Ground/charred material, as distinct from an actual large piece of the airframe. Server only. */
    private boolean groundMaterial;
    /** World rules of the strike that threw it ({@code world.debris_stay}, {@code world.fire}); the config's when spawned otherwise. */
    private StrikeRules rules = StrikeRules.live();
    /** Owner of the strike that threw it (saved): a hit names them as attacker while online ({@link StrikeOwner}). */
    @Nullable
    private UUID owner;
    /** The strike that threw it: land that refused the strike takes nothing from it either. Unsaved, as is debris in flight. */
    @Nullable
    private Cause thrownBy;
    private final IntSet hit = new IntOpenHashSet();
    /** Sleep of a wreck at rest on the ground (server and client, unsaved): no gravity or move while its support stands. */
    private final Rest rest = new Rest();
    /** Client: random rotation in flight (degrees per tick around two axes). */
    public final float spinX, spinZ;

    public DebrisEntity(EntityType<? extends DebrisEntity> type, Level level) {
        super(type, level);
        this.spinX = (level.random.nextFloat() - 0.5f) * 40f;
        this.spinZ = (level.random.nextFloat() - 0.5f) * 40f;
    }

    public static DebrisEntity create(ServerLevel level, Vec3 pos, BlockState state, boolean hot, boolean hurts, Vec3 velocity) {
        DebrisEntity d = new DebrisEntity(ModEntities.DEBRIS.get(), level);
        d.setPos(pos.x, pos.y, pos.z);
        d.xo = pos.x;
        d.yo = pos.y;
        d.zo = pos.z;
        d.entityData.set(DATA_BLOCK, state);
        d.entityData.set(DATA_HOT, hot);
        d.hurtsEntities = hurts;
        d.setDeltaMovement(velocity);
        return d;
    }

    /**
     * A real-size part of the weapon's model ({@link WreckPart}) carrying {@code fuelKg} kg of fuel: above zero it burns until the fuel
     * is gone ({@link WreckPart#burnTicks}). Its landing sound is metal's.
     */
    public static DebrisEntity wreck(ServerLevel level, Vec3 pos, WreckPart part, double fuelKg, Vec3 velocity) {
        DebrisEntity d = new DebrisEntity(ModEntities.WRECK.get(), level);
        d.setPos(pos.x, pos.y, pos.z);
        d.xo = pos.x;
        d.yo = pos.y;
        d.zo = pos.z;
        d.entityData.set(DATA_BLOCK, Blocks.IRON_BLOCK.defaultBlockState());
        d.entityData.set(DATA_HOT, fuelKg > 0);
        d.setDeltaMovement(velocity);
        d.entityData.set(DATA_PART, part.ordinal());
        if (fuelKg > 0) d.burnFor = part.burnTicks(fuelKg);
        return d;
    }

    /** Model part, or null for a block piece. */
    @Nullable
    public WreckPart part() {
        return WreckPart.byId(entityData.get(DATA_PART));
    }

    /** A wreck at rest on the ground: its last tick skipped gravity and collision ({@link Rest}). */
    public boolean resting() {
        return rest.slept;
    }

    /** Ticks between full gravity and collision passes of a wreck at rest ({@link Rest}); its phase is {@code (tickCount + id) % REST_RECHECK}. */
    public static final int REST_RECHECK = Rest.RECHECK;

    /** Blocks within which craft bounds keep a wreck awake ({@link Rest}). */
    public static final double REST_CRAFT_REACH = Rest.CRAFT_REACH;

    /** A model part lying where it landed (a kept wreck). */
    public boolean lying() {
        return lying;
    }

    /** Small fragments, not a whole block. Large ground clods, airframe pieces and burning debris use create(). */
    public static DebrisEntity chip(ServerLevel level, Vec3 pos, BlockState state, boolean hot, boolean hurts, Vec3 velocity) {
        DebrisEntity debris = create(level, pos, state, hot, hurts, velocity);
        debris.entityData.set(DATA_CHIP, true);
        return debris;
    }

    /** Source geometry chooses the size; the landing surface also decides whether loose material can form a block. */
    public static DebrisEntity ground(ServerLevel level, Vec3 pos, BlockState state, boolean hot, boolean hurts, Vec3 velocity, boolean small) {
        DebrisEntity debris = small ? chip(level, pos, state, hot, hurts, velocity) : create(level, pos, state, hot, hurts, velocity);
        debris.groundMaterial = true;
        return debris;
    }

    /** Lands under {@code rules} and hits for {@code owner}: those of the strike that threw it ({@link StrikeRules}). */
    public DebrisEntity under(StrikeRules rules, @Nullable UUID owner) {
        this.rules = rules;
        this.owner = owner;
        return this;
    }

    /** Thrown by the strike of this event. */
    public DebrisEntity of(@Nullable Cause strike) {
        thrownBy = strike;
        return this;
    }

    /** Owner of the strike that threw it, or null. */
    @Nullable
    public UUID owner() {
        return owner;
    }

    /** The rules it lands under. */
    public StrikeRules rules() {
        return rules;
    }

    public boolean isChip() { return entityData.get(DATA_CHIP); }

    public BlockState blockState() {
        return entityData.get(DATA_BLOCK);
    }

    public boolean isHot() {
        return entityData.get(DATA_HOT);
    }

    public int age() {
        return age;
    }

    /** Real gravity, 9.81 m/s² in blocks per tick² (vanilla falling blocks use 0.04). */
    @Override
    protected double getDefaultGravity() {
        return 9.80665 / 400;
    }

    /**
     * Quadratic air drag coefficient, 1/m (per tick a speed v in blocks/tick loses k·v²): a model part by its size and mass
     * ({@link WreckPart#drag}); a centimetre chip k = ρ·A/(2m) for a 5 cm stone piece (2700 kg/m³) ≈ {@value #CHIP_DRAG}; a block clod
     * (1600 kg) ≈ {@value #CLOD_DRAG}.
     */
    double drag() {
        WreckPart p = part();
        return p != null ? p.drag() : isChip() ? CHIP_DRAG : CLOD_DRAG;
    }

    static final double CHIP_DRAG = 0.0091, CLOD_DRAG = 0.0004;

    /**
     * A model part's culling box spans its model, not the entity's block-sized box: in flight the renderer lifts it by its half-size and
     * tumbles it about that middle, so it reaches twice its half-size from the entity.
     */
    @Override
    public net.minecraft.world.phys.AABB getBoundingBoxForCulling() {
        WreckPart p = part();
        return p == null ? super.getBoundingBoxForCulling() : getBoundingBox().inflate(2 * p.half);
    }

    @Override
    public void tick() {
        if (blockState().isAir()) {
            discard();
            return;
        }
        age++;
        Vec3 before = getDeltaMovement();
        if (!rest.holds(this)) {
            applyGravity();
            move(MoverType.SELF, getDeltaMovement());
            Vec3 v = getDeltaMovement();
            setDeltaMovement(v.scale(Math.max(0, 1 - drag() * v.length())));
            // a wreck lying still on the ground sleeps: a resting move only re-reads its collision and moves nothing
            if (part() != null && (lying || level().isClientSide)) rest.settle(this);
        }

        if (level().isClientSide) return;
        if (isHot() && (age > burnFor || Fires.outSince(level(), level().getGameTime() - age))) entityData.set(DATA_HOT, false);
        // below the world (a kept wreck whose floor was dug to the void included): gone, as vanilla's below-world check
        if (getY() < level().getMinBuildHeight() - 16) {
            discard();
            return;
        }
        if (lying) return;
        ServerLevel level = (ServerLevel) level();
        // Left ticking chunks (beyond the target-area edge): it no longer ticks there and would hang in air until the chunk
        // unloads; scatter immediately, without placing a block where the world does not tick.
        if (!level.isPositionEntityTicking(blockPosition())) {
            discard();
            return;
        }
        if (hurtsEntities && before.lengthSqr() > 0.09) hurtWhoIsHit(level, before);
        if (onGround() || horizontalCollision && before.y < 0 && getDeltaMovement().horizontalDistanceSqr() < 1.0e-4) {
            land(level, before);
        } else if (age > MAX_AGE || getY() < level.getMinBuildHeight() - 16) {
            discard();
        }
    }

    /**
     * What a landing piece sounds as in the strike clatter ({@link S2C.Clatter}): a weapon part as metal, a hit craft's chip
     * as a single piece; none (−1) for the crater's own clods and chips, whose fall the client already sounds with the whole
     * crater's ejecta ({@code BlastSounds.debris}): one model for one fall.
     */
    static int landingKind(boolean ground, boolean part) {
        return part ? S2C.Clatter.METAL : ground ? -1 : S2C.Clatter.LANDING;
    }

    /** A chip's mass, kg: the 5 cm stone piece its drag stands for ({@link #CHIP_DRAG}), 2700 kg/m³ × π/6 × (0.05 m)³. */
    static final double CHIP_KG = 0.18;

    /** Mass, kg: a weapon part's own ({@link WreckPart#kg}), a chip's ({@link #CHIP_KG}), a clod's block (block = meter). */
    double mass(ServerLevel level, BlockPos pos) {
        WreckPart p = part();
        return p != null ? p.kg : isChip() ? CHIP_KG : ua.zentix.incoming.nuclear.radiation.Shielding.density(level, pos, blockState());
    }

    /**
     * A piece of {@code kg} kg landed at {@code at} at {@code speed} m/s: its sound source for nearby clients' strike clatter
     * ({@link S2C.Clatter}, {@code client.sound.StrikeClatter}), heard by the same law as a strike's glass and collapses.
     */
    public static void landed(ServerLevel level, Vec3 at, int kind, double kg, double speed) {
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayersNear(level, null, at.x, at.y, at.z,
                ua.zentix.incoming.IncomingConfig.SERVER.farRange.get(), new S2C.Clatter(at, kind, (float) kg, (float) speed, 0));
    }

    /** Like falling_block: 2 damage per block fallen, capped at 16; once per victim. */
    private void hurtWhoIsHit(ServerLevel level, Vec3 v) {
        for (Entity e : level.getEntities(this, getBoundingBox().expandTowards(v).inflate(0.2), e -> e instanceof LivingEntity && e.isAlive())) {
            if (!hit.add(e.getId())) continue;
            float dmg = (float) Math.min(16, Math.max(2, fallDistance * 2 + v.length() * 3));
            StrikeOwner.hurt(e, ModDamageTypes.source(level, ModDamageTypes.DEBRIS, this, StrikeOwner.online(level, owner)), dmg);
        }
    }

    private void land(ServerLevel level, Vec3 impactVelocity) {
        BlockPos pos = blockPosition();
        if (impactVelocity.y <= -0.05) {
            int kind = landingKind(groundMaterial, part() != null);
            if (kind >= 0) landed(level, position(), kind, mass(level, pos), 20 * impactVelocity.length());
            level.sendParticles(ParticleTypes.POOF, getX(), getY(), getZ(), 5, 0.3, 0.1, 0.3, 0.03);
            if (isHot()) level.sendParticles(ParticleTypes.LAVA, getX(), getY(), getZ(), 3, 0.2, 0.1, 0.2, 0);
        }
        if (part() != null) {
            // a model part lies where it landed under debris_stay (a wreck), otherwise it is gone; burning, it lights only fuel
            if (isHot()) ignite(level, pos);
            if (rules.debrisStay()) {
                lying = true;
                setDeltaMovement(Vec3.ZERO);
                return;
            }
            discard();
            return;
        }
        if (rules.debrisStay()) {
            // Loose fallout can accumulate on earth, not turn an intact cohesive face into metre-sized cubes.
            boolean looseFloor = !ua.zentix.incoming.warhead.SurfaceBlocks.cohesive(level.getBlockState(pos.below()));
            if (!isChip() && (!groundMaterial || looseFloor)) place(level, pos);
        }
        discard();
    }

    private void place(ServerLevel level, BlockPos pos) {
        BlockState here = level.getBlockState(pos);
        BlockState state = blockState();
        boolean replaceable = here.canBeReplaced(new DirectionalPlaceContext(level, pos, Direction.DOWN, ItemStack.EMPTY, Direction.UP));
        boolean supported = state.canSurvive(level, pos) && !FallingBlock.isFree(level.getBlockState(pos.below()));
        if (!replaceable || !supported) return;
        if (!may(level, pos)) return;
        if (state.hasProperty(BlockStateProperties.WATERLOGGED) && level.getFluidState(pos).getType() == Fluids.WATER) {
            state = state.setValue(BlockStateProperties.WATERLOGGED, true);
        }
        BlockState lies = state;
        BlockWriter.logged(level, pos, () -> StrikeWiring.cause(rules, owner, getType()), () -> level.setBlock(pos, lies, 3));
    }

    /** Claim protection where it lands, attributed to the debris itself (it outlives its strike). */
    private boolean may(ServerLevel level, BlockPos pos) {
        return (thrownBy == null || !BlockWriter.of(level, thrownBy).closed(pos))
                && Claims.allows(level, new ClaimQuery(level, this, ModDamageTypes.source(level, ModDamageTypes.DEBRIS, this, null), position()), pos);
    }

    /**
     * Burning part landed: the fuel it touches catches, with fire allowed by the strike's rules, the world (doFireTick) and the
     * claim there; on stone and ground it burns out by itself.
     */
    private void ignite(ServerLevel level, BlockPos pos) {
        if (!rules.fire() || !StrikeRules.fireBurnsOut(level)) return;
        for (Direction d : DIRECTIONS) {
            BlockPos n = pos.relative(d);
            if (!level.getBlockState(n).isFlammable(level, n, d.getOpposite())) continue;
            if (!may(level, n)) continue;
            Fires.light(level, n, StrikeWiring.cause(rules, owner, getType()));
            return;
        }
    }

    /** A kept wreck is written to its chunk; flying debris and block pieces never are ({@link ModEntities#DEBRIS}). */
    @Override
    public boolean shouldBeSaved() {
        return part() != null && lying && super.shouldBeSaved();
    }

    /** A model part can be struck: a player breaks a kept wreck away (it drops nothing); block debris cannot be. */
    @Override
    public boolean isAttackable() {
        return part() != null;
    }

    @Override
    public boolean isPickable() {
        return part() != null && !isRemoved();
    }

    @Override
    public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
        if (part() == null || !lying || level().isClientSide || isRemoved()) return false;
        // one law for everyone: only a player's own hand clears a kept part; blasts, fire and projectiles never do, whoever launched them
        if (!(source.getDirectEntity() instanceof net.minecraft.world.entity.player.Player player) || source.getEntity() != player) return false;
        if (source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) return false; // another mod's blast set off by the player themselves
        // no claim question: a hit is no explosion, and a claim that forbids explosions refuses one to its own players too (FTB
        // Chunks). Claim mods have already cancelled the hit of whoever they keep out (AttackEntityEvent, before this)
        discard();
        return true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_BLOCK, Blocks.GRAVEL.defaultBlockState());
        builder.define(DATA_HOT, false);
        builder.define(DATA_CHIP, false);
        builder.define(DATA_PART, -1);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(DATA_BLOCK, NbtUtils.readBlockState(level().holderLookup(Registries.BLOCK), tag.getCompound("block")));
        entityData.set(DATA_HOT, tag.getBoolean("hot"));
        hurtsEntities = tag.getBoolean("hurts");
        age = tag.getInt("age");
        entityData.set(DATA_CHIP, tag.getBoolean("chip"));
        groundMaterial = tag.getBoolean("ground_material");
        entityData.set(DATA_PART, tag.contains("part", Tag.TAG_INT) ? tag.getInt("part") : -1);
        lying = tag.getBoolean("lying");
        burnFor = tag.contains("burn_for", Tag.TAG_INT) ? tag.getInt("burn_for") : Integer.MAX_VALUE;
        // saved before world rules were captured: the config's at load
        rules = tag.contains("rules", Tag.TAG_INT) ? StrikeRules.of(tag.getInt("rules")) : StrikeRules.live();
        owner = tag.hasUUID("owner") ? tag.getUUID("owner") : null;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.put("block", NbtUtils.writeBlockState(blockState()));
        tag.putBoolean("hot", isHot());
        tag.putBoolean("hurts", hurtsEntities);
        tag.putInt("age", age);
        tag.putBoolean("chip", isChip());
        tag.putBoolean("ground_material", groundMaterial);
        tag.putInt("part", entityData.get(DATA_PART));
        tag.putBoolean("lying", lying);
        if (burnFor != Integer.MAX_VALUE) tag.putInt("burn_for", burnFor);
        tag.putInt("rules", rules.bits());
        if (owner != null) tag.putUUID("owner", owner);
    }

    /**
     * A wreck lying still on the ground sleeps, as vanilla {@code ItemEntity} skips its move on the ground: each tick only
     * compares the blocks it can rest on (two layers under its box: a fence or wall reaches 1.5 blocks up) with those it fell
     * asleep on, and wakes for a full gravity and collision pass the same tick one changes, it moves or is pushed, a craft
     * comes near, or every {@link #RECHECK} ticks. Sable resolves a craft's contact with an entity inside that entity's own
     * {@code move} (from the craft's last pose to its current one), so a wreck never sleeps while a craft's bounds are within
     * {@link #CRAFT_REACH}: checked every tick, as the move it replaces asked Sable every tick.
     */
    static final class Rest {
        /**
         * Ticks between full passes of a sleeping wreck, spread over wrecks by entity id. The support watch catches every block
         * change at once; the periodic pass only covers support that goes without a block-state change (an entity or boat
         * under the wreck, a moving piston's shape, a Create contraption): a wreck hangs at most one second over such a
         * gap. Vanilla items pass every 4 ticks; 20 keeps the hang under a second while the move costs 20 times less.
         */
        static final int RECHECK = 20;
        /**
         * Blocks from the wreck's position within which craft bounds keep it awake: the wreck's half-width (0.49) and a craft's
         * travel in one tick (up to 3.5 blocks/tick, 70 m/s: a fast airship, est.), so the contact sweep
         * of the tick a craft arrives already runs in the wreck's move.
         */
        static final double CRAFT_REACH = 4;
        /**
         * Squared speed (blocks/tick) a wreck counts as still: 1e-4 blocks/tick, a step vanilla {@code move} does not apply
         * (it skips steps under 1e-7 squared).
         */
        private static final double STILL = 1.0e-8;
        /** Shrinks a box face lying exactly on a block boundary off the next block (that block touches it, not under it). */
        private static final double EDGE = 1.0e-7;
        /** Asleep since the last full pass. */
        private boolean on;
        /** The last tick skipped the full pass. */
        private boolean slept;
        private double x, y, z;
        private int x0, x1, y0, z0, z1;
        /** The wreck's 0.98-block box covers at most 2 × 2 columns, two layers each. */
        private final BlockState[] support = new BlockState[8];
        private final BlockPos.MutableBlockPos cell = new BlockPos.MutableBlockPos();

        /** After a full pass: sleep if the wreck rests on the ground, still, with its support readable and no craft near. */
        void settle(DebrisEntity e) {
            on = slept = false;
            if (!e.onGround() || e.getDeltaMovement().lengthSqr() > STILL) return;
            var box = e.getBoundingBox();
            x0 = Mth.floor(box.minX);
            x1 = Mth.floor(box.maxX - EDGE);
            z0 = Mth.floor(box.minZ);
            z1 = Mth.floor(box.maxZ - EDGE);
            y0 = Mth.floor(box.minY - EDGE) - 1;
            if (!scan(e.level(), true) || Craft.mayHaveCraftNear(e.level(), e.position(), CRAFT_REACH)) return;
            x = e.getX();
            y = e.getY();
            z = e.getZ();
            on = true;
        }

        /** Still asleep this tick: nothing moved it, every watched block is the one it fell asleep on, and no craft is near. */
        boolean holds(DebrisEntity e) {
            if (!on) return slept = false;
            slept = on = (e.tickCount + e.getId()) % RECHECK != 0 && e.getDeltaMovement().lengthSqr() <= STILL
                    && e.getX() == x && e.getY() == y && e.getZ() == z && scan(e.level(), false)
                    && !Craft.mayHaveCraftNear(e.level(), e.position(), CRAFT_REACH);
            return on;
        }

        /**
         * Stores ({@code store}) or compares the watched blocks; never loads a chunk: a column in a chunk not in memory keeps the
         * wreck awake (its move does not load it either).
         */
        private boolean scan(Level level, boolean store) {
            int i = 0;
            for (int bx = x0; bx <= x1; bx++) {
                for (int bz = z0; bz <= z1; bz++) {
                    var chunk = level.getChunkSource().getChunkNow(bx >> 4, bz >> 4);
                    if (chunk == null) return false;
                    for (int by = y0; by <= y0 + 1; by++) {
                        BlockState state = chunk.getBlockState(cell.set(bx, by, bz));
                        if (store) support[i++] = state;
                        else if (state != support[i++]) return false;
                    }
                }
            }
            return true;
        }
    }

    @Nullable
    @Override
    public ItemStack getPickResult() {
        return ItemStack.EMPTY;
    }
}
