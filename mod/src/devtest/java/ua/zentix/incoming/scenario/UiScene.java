package ua.zentix.incoming.scenario;

import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;
import ua.zentix.incoming.client.map.MapTarget;
import ua.zentix.incoming.client.screen.MapScreen;
import ua.zentix.incoming.registry.ModDataComponents;
import ua.zentix.incoming.registry.ModItems;
import ua.zentix.incoming.strike.Loadout;
import ua.zentix.incoming.strike.TargetMode;
import ua.zentix.incoming.strike.WeaponType;

import java.util.List;

/**
 * The sandbox's word {@code ui}: the map with an order on it, set by words, and the mouse and keys on it.
 * {@code ui <weapon> [count:6] [spread:40] [kt:100] [air] [carrier] [at:dx,dz] [via:dx,dz]… [from:dx,dz] [view:dx,dz] [scale:0.05] [player:Name]}
 * opens it (offsets from the scene's point, scale in screen units per block); {@code ui on …} goes on with the open one:
 * {@code click:x,y}, {@code menu:x,y}, {@code hover:x,y} in interface units, {@code hold} and {@code release} the launch
 * key, {@code enter}, {@code close}, {@code asked} (a second key is needed), {@code lang:ru_ru}, {@code gui:4}, {@code settings} and {@code drama} (the settings pages).
 */
public final class UiScene {
    private static final String WORDS = "ui on|<weapon> [count: spread: kt: air carrier at: via: from: view: scale: player: click: menu: hover: hold release enter lang: gui: window: settings drama]";
    /** The scripted launch key. */
    private static boolean pressed;

    private UiScene() {}

    static void check(List<String> args) {
        if (!args.getFirst().equals("on") && WeaponType.parse(args.getFirst()) == null) throw new IllegalArgumentException(WORDS);
        for (String a : args.subList(1, args.size())) {
            if (!a.matches("air|carrier|hold|release|enter|close|asked|settings|drama|scope:(up|down)|trigger:(up|down)|(count|spread|kt|gui):\\d+|scale:[0-9.]+|(at|via|from|view|click|menu|hover|window):-?[0-9.]+,-?[0-9.]+|player:\\w+|lang:\\w+"))
                throw new IllegalArgumentException(a + ": " + WORDS);
        }
    }

    public static void show(Minecraft mc, Vec3 site, List<String> args) {
        check(args);
        if (args.getFirst().equals("on")) {
            for (String a : args.subList(1, args.size())) act(mc, a);
            return;
        }
        int count = 1, spread = 0, kt = 15;
        double scale = 1;
        double[] at = {120, -60}, view = {0, 0};
        String player = "";
        MapTarget.reset();
        for (String a : args.subList(1, args.size())) {
            String v = a.substring(a.indexOf(':') + 1);
            switch (a.contains(":") ? a.substring(0, a.indexOf(':')) : a) {
                case "count" -> count = Integer.parseInt(v);
                case "spread" -> spread = Integer.parseInt(v);
                case "kt" -> kt = Integer.parseInt(v);
                case "scale" -> scale = Double.parseDouble(v);
                case "at" -> at = pair(v);
                case "view" -> view = pair(v);
                case "via" -> MapTarget.add(mc.level, place(site, pair(v)));
                case "from" -> MapTarget.setLaunch(mc.level, place(site, pair(v)));
                case "player" -> player = v;
                default -> {}
            }
        }
        MapTarget.set(mc.level, place(site, at));
        ItemStack remote = new ItemStack(ModItems.DESIGNATOR.get());
        remote.set(ModDataComponents.LOADOUT.get(), new Loadout(WeaponType.parse(args.getFirst()), count, spread, player.isEmpty() ? TargetMode.MAP : TargetMode.PLAYER, player,
                new Loadout.Nuke(kt, args.contains("air"), args.contains("carrier"))));
        // the server's copy too: a stock and a launch need the remote in hand there
        mc.player.setItemInHand(InteractionHand.MAIN_HAND, remote);
        var server = mc.getSingleplayerServer();
        if (server != null) server.execute(() -> server.getPlayerList().getPlayers().getFirst().setItemInHand(InteractionHand.MAIN_HAND, remote.copy()));
        MapScreen map = new MapScreen() {
            @Override
            protected boolean down(int key) {
                return pressed;
            }
        };
        pressed = false;
        if (args.contains("scope:up")) {
            mc.setScreen(null);
            mc.options.keyUse.setDown(true);
            return;
        }
        mc.setScreen(map);
        field("viewX", site.x + view[0]);
        field("viewZ", site.z + view[1]);
        field("scale", scale);
        hover(mc, 200, 4);
        for (String a : args.subList(1, args.size())) if (a.matches("(click|menu|hover|lang|gui|window):.*|hold|release|enter")) act(mc, a);
    }

    private static void act(Minecraft mc, String a) {
        String v = a.substring(a.indexOf(':') + 1);
        switch (a.contains(":") ? a.substring(0, a.indexOf(':')) : a) {
            case "click", "menu" -> {
                double[] p = pair(v);
                int button = a.startsWith("menu") ? 1 : 0;
                hover(mc, p[0], p[1]);
                mc.screen.mouseClicked(p[0], p[1], button);
                if (mc.screen != null) mc.screen.mouseReleased(p[0], p[1], button);
            }
            // binoculars: up with this weapon at once, down, the launch key pressed and let go, the wheel's order
            case "scope" -> mc.options.keyUse.setDown(v.equals("up"));
            case "trigger" -> {
                ua.zentix.incoming.client.Keys.FIRE.setDown(v.equals("down"));
                if (v.equals("down")) ua.zentix.incoming.client.aim.Designator.fire();
            }
            case "hover" -> hover(mc, pair(v)[0], pair(v)[1]);
            case "hold" -> {
                pressed = true;
                mc.screen.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
            }
            case "release" -> pressed = false;
            case "close" -> mc.setScreen(null);
            // what a player beside the one who launches is shown; there is no second one here
            case "asked" -> ua.zentix.incoming.client.hud.BossBars.secondKey(new ua.zentix.incoming.net.S2C.SecondKey(net.minecraft.network.chat.Component.literal("ENOTzRPG"),
                    net.minecraft.network.chat.Component.translatable("incoming.nuke.key.what", ModItems.ICBM.get().getDescription(), 100), 420, 600, 16, false));
            case "enter" -> mc.screen.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
            // the mod's settings, and the nuke's dramatic mode behind them
            case "settings", "drama" -> {
                var settings = new ua.zentix.incoming.client.screen.SettingsScreen(net.neoforged.fml.ModList.get().getModContainerById(ua.zentix.incoming.Incoming.MOD_ID).orElseThrow(), null);
                mc.setScreen(a.equals("settings") ? settings : new ua.zentix.incoming.client.screen.DramaScreen(settings));
            }
            case "gui" -> {
                mc.options.guiScale().set(Integer.parseInt(v));
                mc.resizeDisplay();
            }
            case "window" -> mc.getWindow().setWindowed((int) pair(v)[0], (int) pair(v)[1]);
            case "lang" -> {
                if (mc.getLanguageManager().getSelected().equals(v)) return;
                mc.getLanguageManager().setSelected(v);
                mc.options.languageCode = v;
                mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager());
                mc.options.save();
            }
            default -> throw new IllegalArgumentException(a);
        }
    }

    /** The pointer the next frames see: there is no hand on the mouse. */
    private static void hover(Minecraft mc, double x, double y) {
        double k = mc.getWindow().getGuiScale();
        try {
            for (var e : new Object[][]{{"xpos", x * k}, {"ypos", y * k}}) {
                var f = net.minecraft.client.MouseHandler.class.getDeclaredField((String) e[0]);
                f.setAccessible(true);
                f.setDouble(mc.mouseHandler, (double) e[1]);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static double[] pair(String v) {
        String[] s = v.split(",");
        return new double[]{Double.parseDouble(s[0]), Double.parseDouble(s[1])};
    }

    private static MapTarget.Place place(Vec3 site, double[] d) {
        return new MapTarget.Place(site.x + d[0], site.z + d[1]);
    }

    private static void field(String name, double v) {
        try {
            var f = MapScreen.class.getDeclaredField(name);
            f.setAccessible(true);
            f.setDouble(null, v);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
