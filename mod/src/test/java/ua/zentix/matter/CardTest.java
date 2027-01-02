package ua.zentix.matter;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import org.joml.Matrix4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.zentix.matter.blocks.ClientGas;
import ua.zentix.matter.blocks.Land;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The open driver nouveau goes as a card without OpenGL 4.3, and no other driver does. */
class CardTest {
    private static Card card(String vendor, String renderer) { return new Card(true, vendor, renderer, "4.3 (Core Profile) Mesa 25.2.8"); }

    /** A client has one engine and one driver: the test has its own for a while. */
    private Object was; private Land land; private Card driver;
    private static Field only() throws Exception { Field f = Matter.class.getDeclaredField("only"); f.setAccessible(true); return f; }
    @BeforeEach void own() throws Exception { was = only().get(null); land = ClientGas.land(); driver = Card.here; only().set(null, null); }
    @AfterEach void back() throws Exception { only().set(null, was); ClientGas.land(land); Card.here = driver; }

    @ParameterizedTest
    @CsvSource({"Mesa,NVC1", "Mesa,NV50", "Mesa,NVA8", "Mesa,NVE4", "Mesa,NV136", "Mesa,NV168", "nouveau,NVC1"})
    void nouveauCannot(String vendor, String renderer) { assertFalse(card(vendor, renderer).able()); }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "NVIDIA Corporation|NVIDIA GeForce RTX 4060 Laptop GPU/PCIe/SSE2",
            "NVIDIA Corporation|GeForce GTX 560/PCIe/SSE2",
            "NVIDIA Corporation|NVS 5400M/PCIe/SSE2",
            "Mesa|zink Vulkan 1.4(NVIDIA GeForce RTX 3060 (NVK GA106) (MESA_NVK))",
            "Mesa|zink Vulkan 1.3(NVIDIA GeForce GTX 1060 (NVIDIA_PROPRIETARY))",
            "Mesa|llvmpipe (LLVM 20.1.2, 256 bits)",
            "AMD|AMD Radeon RX 6600 XT (radeonsi, navi23, LLVM 20.1.2, DRM 3.61, 6.14.0)",
            "Mesa|AMD Radeon Graphics (radeonsi, renoir, ACO, DRM 3.61, 6.14.0)",
            "X.Org|AMD CEDAR (DRM 2.50.0 / 6.14.0, LLVM 20.1.2)",
            "Intel|Mesa Intel(R) UHD Graphics 620 (KBL GT2)",
            "ATI Technologies Inc.|AMD Radeon RX 6600 XT",
            "Intel|Intel(R) Iris(R) Xe Graphics"})
    void everyOtherDriverCan(String vendor, String renderer) {
        assertTrue(card(vendor, renderer).able());
        assertFalse(new Card(false, vendor, renderer, "4.1").able(), "without OpenGL 4.3 none can");
    }

    /** There is no OpenGL behind this test: whoever asks the driver itself, not {@link Card}, throws. */
    @Test
    void onNouveauNothingIsCompiledAndThePlayerIsToldOnce() {
        Card.here = card("Mesa", "NVC1");
        List<Surroundings.Failure> told = new ArrayList<>();
        assertFalse(Card.here().able(), "without this the first call of OpenGL below would end the whole test run, not this test");
        Matter matter = new Matter(new Surroundings() {
            @Override public double now(float partial) { return 0; }
            @Override public Sky sky(Matter.Frame frame) { throw new AssertionError("nothing is lit"); }
            @Override public void off(Failure why) { told.add(why); }
        });
        matter.load();
        assertTrue(matter.loaded().isDone(), "the game's loading does not wait for programs that never come");
        MatterDraw pass = new MatterDraw(matter);
        pass.prepare(); pass.unseen(null, null);
        assertFalse(pass.ready());
        for (int frame = 0; frame < 3; frame++) pass.draw(pass.own, new Matter.Frame(null, null, 0, new Matrix4f(), 1920, 1080, true, 1, 7, 0, 0, new float[32], null, new float[3], new float[3]));
        assertTrue(pass.failed());
        assertEquals(List.of(Surroundings.Failure.NO_GL), told);
    }
}
