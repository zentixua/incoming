package ua.zentix.lab;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.Base;

/** The libraries start on a dedicated server with no mod that uses them ({@code gradlew runPartsTest}). */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class AloneGameTests {
    @GameTest(template = "pad")
    public static void startsAlone(GameTestHelper test) {
        ModList mods = ModList.get();
        test.assertTrue(mods.isLoaded(Base.ID) && mods.isLoaded("zentix_matter"), "a library is missing");
        test.assertTrue(!mods.isLoaded("incoming"), "Incoming is here: this run is of the libraries alone");
        test.succeed();
    }
}
