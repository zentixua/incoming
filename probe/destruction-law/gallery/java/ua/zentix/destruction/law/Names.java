package ua.zentix.destruction.law;

/** Vanilla names to materials, for the gallery alone; the game does it by tags. */
final class Names {
    private Names() {}

    static Stuff of(String n) {
        if (has(n, "water", "lava", "fire", "void", "air")) return n.equals("stairs") ? Stuff.AIR : has(n, "stairs") ? stone(n) : Stuff.AIR;
        return stone(n);
    }

    private static Stuff stone(String n) {
        if (has(n, "bedrock", "barrier", "obsidian", "reinforced_deepslate")) return Stuffs.FIRM;
        if (has(n, "glass", "ice")) return Stuffs.GLASS;
        if (has(n, "torch", "lantern", "candle", "carpet", "pot", "button", "plate", "lever", "rail", "sign", "banner", "bell", "skull", "head", "wire", "repeater", "vein", "sensor", "cobweb", "chain", "ladder", "scaffold", "lichen"))
            return Stuffs.TRIFLE;
        if (has(n, "leaves")) return Stuffs.LEAVES;
        if (has(n, "grass_block", "dirt", "sand", "gravel", "clay", "mud", "farmland", "podzol", "path", "snow_block", "soul", "sculk", "moss_block") && !has(n, "stone", "brick")) return Stuffs.SOIL;
        if (has(n, "grass", "fern", "flower", "tulip", "poppy", "dandelion", "sapling", "wheat", "carrots", "potatoes", "beetroots", "stem", "bush", "cactus", "cane", "vine", "roots", "snow", "daisy", "orchid", "wart") && !has(n, "block", "stripped", "hyphae"))
            return Stuffs.PLANT;
        if (has(n, "door")) return Stuffs.DOOR;
        if (has(n, "fence", "bars") || n.endsWith("_wall") && has(n, "cobble")) return Stuffs.FENCE;
        if (has(n, "_log", "_wood", "hyphae")) return Stuffs.LOG;
        if (has(n, "planks", "oak", "spruce", "birch", "acacia", "jungle", "crimson", "warped", "bamboo", "mangrove", "cherry")) return Stuffs.BOARDS;
        if (has(n, "wool", "chest", "barrel", "bookshelf", "table", "furnace", "smoker", "loom", "bed", "hay", "lectern", "composter", "cauldron", "stonecutter", "grindstone", "spawner", "box", "target", "anvil", "melon", "pumpkin", "brewing"))
            return Stuffs.GOODS;
        if (has(n, "iron", "gold", "copper", "netherite", "diamond", "emerald", "lapis")) return Stuffs.METAL;
        if (has(n, "concrete")) return Stuffs.CONCRETE;
        if (n.equals("stone") || has(n, "ore", "netherrack", "tuff", "calcite", "basalt") || n.equals("deepslate") || n.equals("blackstone") || n.equals("end_stone")) return Stuffs.ROCK;
        if (has(n, "bricks", "terracotta") && !has(n, "stone", "deepslate")) return Stuffs.BRICK;
        return Stuffs.MASONRY;
    }

    private static boolean has(String n, String... parts) {
        for (String p : parts) if (n.contains(p)) return true;
        return false;
    }
}
