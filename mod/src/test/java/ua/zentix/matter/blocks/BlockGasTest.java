package ua.zentix.matter.blocks;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Real block states to gas shapes (tags are not bound in unit tests: only their files are checked). */
class BlockGasTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        Bootstrap.bootStrap();
    }

    @Test
    void fullBlocksAirAndGlass() {
        assertSame(GasShape.OPEN, BlockGas.shape(Blocks.AIR.defaultBlockState()));
        assertSame(GasShape.OPEN, BlockGas.shape(Blocks.SHORT_GRASS.defaultBlockState()));
        assertSame(GasShape.CLOSED, BlockGas.shape(Blocks.STONE.defaultBlockState()));
        assertSame(GasShape.CLOSED, BlockGas.shape(Blocks.GLASS.defaultBlockState()));
        assertTrue(BlockGas.solid(Blocks.STONE.defaultBlockState()));
        assertFalse(BlockGas.solid(Blocks.GLASS.defaultBlockState()), "its shape decides, not the shortcut");
    }

    @Test
    void fullCubesOneSinksIntoHold() {
        for (BlockState s : List.of(Blocks.MUD.defaultBlockState(), Blocks.SOUL_SAND.defaultBlockState(),
                Blocks.SNOW.defaultBlockState().setValue(BlockStateProperties.LAYERS, 8)))
            assertSame(GasShape.CLOSED, BlockGas.shape(s), s.toString());
        assertTrue(BlockGas.shape(Blocks.SNOW.defaultBlockState().setValue(BlockStateProperties.LAYERS, 4)).air() > 0);
        assertTrue(Blocks.SHULKER_BOX.hasDynamicShape());
        assertFalse(BlockGas.solid(Blocks.SHULKER_BOX.defaultBlockState()), "dynamic shapes are left to the worker");
    }

    @Test
    void doorsTrapdoorsAndPanes() {
        BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST);
        GasShape shut = BlockGas.shape(door), open = BlockGas.shape(door.setValue(DoorBlock.OPEN, true));
        assertEquals(0, shut.minusX() & shut.plusX(), "a shut door holds along its facing");
        assertTrue((open.minusX() & open.plusX()) != 0, "an open one passes");
        assertEquals(0, open.minusZ() & open.plusZ(), "and its leaf holds to the side");
        BlockState hatch = Blocks.OAK_TRAPDOOR.defaultBlockState();
        GasShape down = BlockGas.shape(hatch), up = BlockGas.shape(hatch.setValue(TrapDoorBlock.OPEN, true));
        assertEquals(0, down.minusY() & down.plusY());
        assertTrue((up.minusY() & up.plusY()) != 0);
        GasShape pane = BlockGas.shape(Blocks.GLASS_PANE.defaultBlockState().setValue(IronBarsBlock.NORTH, true).setValue(IronBarsBlock.SOUTH, true));
        assertEquals(0, pane.minusX(), "a window of panes holds");
        assertEquals(0, pane.plusX());
    }

    @Test
    void slabsFluidsAndFurniture() {
        GasShape slab = BlockGas.shape(Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
        assertEquals(0, slab.minusY());
        assertEquals(GasShape.VOLUME / 2, slab.air());
        assertSame(GasShape.CLOSED, BlockGas.shape(Blocks.WATER.defaultBlockState()));
        assertSame(GasShape.CLOSED, BlockGas.shape(Blocks.LAVA.defaultBlockState()));
        assertSame(GasShape.CLOSED, BlockGas.shape(Blocks.KELP.defaultBlockState()));
        assertSame(GasShape.CLOSED, BlockGas.shape(Blocks.OAK_FENCE.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true)), "water holds");
        GasShape stream = BlockGas.shape(Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 6));
        assertEquals(0, stream.minusY());
        assertTrue(stream.plusX() != 0, "over a shallow stream gas passes");
        assertTrue(BlockGas.shape(Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH)).air() < GasShape.VOLUME / 2);
    }

    /** Every state of every vanilla block has a shape, and mostly few distinct ones. */
    @Tag("manual")
    @Test
    void everyStateHasAShape() {
        ShapeTable table = new ShapeTable();
        int states = 0;
        java.util.Set<Short> ids = new java.util.HashSet<>();
        for (var block : BuiltInRegistries.BLOCK)
            for (BlockState s : block.getStateDefinition().getPossibleStates()) {
                ids.add(table.id(BlockGas.shape(s)));
                states++;
            }
        assertTrue(states > 20_000);
        assertTrue(ids.size() < 4096, "distinct shapes: " + ids.size());
    }

    @Test
    void tagFilesNameRealBlocks() throws Exception {
        for (String name : List.of("gas_passes", "gas_holds")) {
            var values = JsonParser.parseString(Files.readString(Path.of("matter/src/main/resources/data/matter/tags/block/" + name + ".json")))
                    .getAsJsonObject().getAsJsonArray("values");
            assertFalse(values.isEmpty());
            for (JsonElement v : values)
                if (v.isJsonPrimitive() && !v.getAsString().startsWith("#"))
                    assertTrue(BuiltInRegistries.BLOCK.containsKey(ResourceLocation.parse(v.getAsString())), name + ": " + v);
        }
    }
}
