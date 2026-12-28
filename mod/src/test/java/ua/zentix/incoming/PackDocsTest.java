package ua.zentix.incoming;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.entity.BunkerBusterEntity;
import ua.zentix.incoming.gametest.PackExamples;
import ua.zentix.incoming.nuclear.world.BlockResponse;
import ua.zentix.incoming.strike.WeaponSpec;
import ua.zentix.incoming.warhead.Penetration;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The guide's datapack examples for pack makers ({@code docs/guide/packs.md}, {@code docs/guide/ru/packs.md}) are
 * the files {@code PackExampleGameTests} loads into the game ({@link PackExamples}), and the numbers the guide gives for
 * the reinforced-concrete example are the laws' and appear in both pages: the B-2 bomb's path (Young, a full metre per
 * block), and the pressure that strips plants. What a charge blows through is the destruction library's, by a block's material in
 * {@code zentix_effects:facts}, which this example does not name: {@code OpeningTest} and {@code BreachGameTests} hold it.
 */
class PackDocsTest {
    private static final List<Path> PAGES = List.of(Path.of("../docs/guide/packs.md"), Path.of("../docs/guide/ru/packs.md"));

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        Bootstrap.bootStrap();
    }

    @Tag("manual")
    @Test
    void guideShowsTheTestedFiles() throws Exception {
        for (Path page : PAGES) {
            String text = Files.readString(page);
            for (String example : List.of(PackExamples.PENETRATION, PackExamples.MATERIAL, PackExamples.IGNITION, PackExamples.SHIELDING)) {
                assertTrue(text.contains("```json\n" + example + "```"), page + " does not show the tested example:\n" + example);
            }
        }
    }

    /**
     * Impact speed of the B-2's bomb after its fall at game flight speeds, m/s: the figure of the guide's weapon page and
     * {@code BombGameTests} (a drop at 12 blocks/tick from 170 blocks).
     */
    private static final double GAME_IMPACT = 235;

    @Test
    void reinforcedConcreteNumbers() throws Exception {
        Penetration.Body mop = BunkerBusterEntity.body();
        long game = Math.round(Penetration.depth(mop, 0.84, GAME_IMPACT));
        long real = Math.round(Penetration.depth(mop, 0.84, WeaponSpec.BUNKER.payload().article().impact().speed()));
        String en = flat(PAGES.get(0)), ru = flat(PAGES.get(1));
        for (String s : List.of("goes about " + game + " blocks into this concrete", "(about " + real + " with real ones")) {
            assertTrue(en.contains(s), "packs.md lacks \"" + s + "\"");
        }
        for (String s : List.of("примерно на " + game + " блока при игровых", "(примерно на " + real + " при настоящих")) {
            assertTrue(ru.contains(s), "ru/packs.md lacks \"" + s + "\"");
        }
        // against the threshold the game reads
        assertTrue(en.contains("strips it from about " + Math.round(BlockResponse.PLANT_PSI) + " psi"), "plant psi");
        assertTrue(ru.contains("от " + Math.round(BlockResponse.PLANT_PSI) + " psi"), "plant psi (ru)");
    }

    /** The page with every run of whitespace as one space (the guide wraps lines anywhere). */
    private static String flat(Path page) throws Exception {
        return Files.readString(page).replaceAll("\\s+", " ");
    }
}
