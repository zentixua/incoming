package ua.zentix.matter;

import ua.zentix.scene.light.Daylight;

import java.io.File;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Stream;

/** The engine's lab ({@link MatterLab}) with our strikes, detonations and the game's light: {@code tools/matter_lab/run.sh}. */
public final class StrikeLab {
    private StrikeLab() {}

    /** The game's own light and display at noon, evening (10 degrees) and by the moon ({@link Daylight}). */
    private static void light(String name, float x, float y, float z, float beam) {
        float[] to = MatterLab.norm(x, y, z), sun = new float[3], sky = new float[3]; float open = name.equals("dusk") || name.equals("side") ? .18f : beam > 0 ? 1 : .02f;
        // a clear midnight: the light map under open sky with the tint of clouds (WorldLight.open), linear
        float[] light = beam > 0 ? new float[]{open, open, open} : new float[]{.078f, .078f, .19f};
        Daylight.part(to[1], beam, light, sun, sky); for (int c = 0; c < 3; c++) sun[c] *= 1.6f;
        MatterLab.Light.make(name, x, y, z, sun, sky, new float[]{.53f * open, .70f * open, open}, 0);
    }

    public static void main(String[] args) throws Exception {
        if (args[0].equals("examples") || args[0].equals("bodies") || args[0].equals("rooms") || args[0].equals("hour") || args[0].equals("battle") || args[0].equals("account") || args[0].equals("puff") || args[0].equals("curl")) { MatterLab.main(args); return; }
        MatterLab.window(); com.mojang.blaze3d.systems.RenderSystem.initRenderThread(); File out = new File(args[1]); out.mkdirs(); Map<String, String> set = MatterLab.settings(args);
        light("noon", .02f, 1, .02f, 1); light("evening", .98f, .1736f, .02f, 1); light("dark", .98f, -.17f, .02f, 0); light("behind", -.49f, .208f, -.85f, 1); light("setting", -.49f, .08f, -.85f, 1); light("dusk", -.49f, .0247f, -.85f, 1); light("side", -1, .0247f, .02f, 1);      // dusk: the sun of 12700 ticks, behind the burst; side: the same beside it, as in the films from the north and the south
        if (set.containsKey("count")) MatterPicture.defines = new String[]{"COUNT"};
        // switches of the march and the light to compare: define=PLAIN,...
        if (set.containsKey("define")) MatterPicture.defines = Stream.concat(Arrays.stream(MatterPicture.defines), Arrays.stream(set.get("define").split(","))).toArray(String[]::new);
        switch (args[0]) {
            case "bench" -> LabBench.run(out, set);
            case "weak" -> LabWeak.run(out, set);
            case "sums" -> LabBench.sums(out, set);
            case "fall" -> LabScenes.fall(out, set);
            case "tunnel" -> LabScenes.tunnel();
            case "walls" -> LabWalls.run(out, set);
            case "pieces" -> LabScenes.pieces();
            case "vast" -> LabScenes.vast();
            case "corner" -> LabScenes.corner();
            case "draught" -> LabScenes.draught(set);
            case "leap" -> LabScenes.leap(set);
            case "foretold" -> LabScenes.foretold(set);
            case "sides" -> LabScenes.sides(set);
            case "even" -> LabScenes.even(set);
            case "surge" -> LabScenes.surge(out, set);
            case "column" -> LabScenes.column(out, set);
            case "calm" -> LabScenes.calm(set);
            case "eaves" -> LabScenes.eaves(set);
            case "sunny" -> LabScenes.sunny(out, set);
            case "within" -> LabScenes.within(out, set);
            case "brink" -> LabScenes.brink(out, set);
            case "rim" -> LabScenes.rim(out, set);
            case "mirror" -> LabScenes.mirror(set);
            case "unheard" -> LabScenes.unheard(set);
            case "hills" -> LabScenes.hills();
            case "gap" -> LabScenes.gap(out, set);
            case "spoilt" -> LabSpoilt.run(out);
            case "slow" -> LabSlow.run(out, set);
            case "late" -> LabScenes.late(out, set);
            case "view" -> LabScenes.view(out, set);
            case "check" -> LabScenes.check(set);
            case "seam" -> LabScenes.seam(out, set);
            case "raid" -> LabRaid.run(out, set);
            case "mushroom" -> LabMushroom.run(out, set);
            case "launch" -> LabLaunch.run(out, set);
            case "swept" -> LabSwept.run(out, set);
            case "joined" -> LabMushroom.joined(set);
            case "clocks" -> LabMushroom.clocks(out, set);
            case "grounds" -> LabMushroom.grounds(set);
            case "same" -> LabSame.run(set);
            case "storm" -> LabMushroom.storm(out, set);
            case "film" -> LabScenes.film(out, set);
            case "town" -> LabScenes.town(out, set);
            case "fire" -> LabScenes.fire(out, set);
            default -> LabScenes.run(args[0], out, set);
        }
    }
}
