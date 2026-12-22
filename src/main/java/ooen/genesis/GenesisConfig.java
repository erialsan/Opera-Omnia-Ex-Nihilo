package ooen.genesis;

import com.gtnewhorizon.gtnhlib.config.Config;

@Config(modid = "ooen_genesis", filename = "genesis", configSubDirectory = "ooen", category = "")
public final class GenesisConfig {

    public static final WorldSettings world = new WorldSettings();
    public static final ForgivingVoidSettings forgivingVoid = new ForgivingVoidSettings();

    private GenesisConfig() {}

    public static final class WorldSettings {

        @Config.Comment("Use empty Nether terrain when creating a new Void World.")
        public boolean voidNether = true;

        @Config.Comment("Keep only a central dragon arena in the End of a new Void World.")
        public boolean voidEnd = true;

        @Config.Comment("Generate Nether fortresses in the empty Nether of a new Void World.")
        public boolean netherFortresses = false;

        @Config.Comment("Give a torch when first joining a Void World.")
        public boolean startingTorch = false;

        @Config.Comment("Give a filled watering can when first joining a Void World.")
        public boolean startingWateringCan = true;

        @Config.Comment("Tree at the Void World spawn: oak, birch or spruce.")
        public String spawnTree = "oak";
    }

    @Config.Sync
    public static final class ForgivingVoidSettings {

        @Config.Comment("Teleport players falling into the void back into the sky.")
        public boolean enabled = true;

        @Config.Comment("The Y level at which Forgiving Void sends the player back into the sky.")
        @Config.RangeInt(min = -64, max = 0)
        public int triggerAtY = -32;

        @Config.Comment("The Y level from which the player falls after being rescued from the void.")
        @Config.RangeInt(min = 256, max = 4096)
        public int fallingHeight = 300;

        @Config.Comment("The amount of fall damage applied when landing after a void rescue.")
        @Config.RangeInt(min = 0, max = Integer.MAX_VALUE)
        public int damageOnFall = 19;

        @Config.Comment("Limit landing damage after a void rescue to leave at least half a heart.")
        public boolean preventDeath = false;

        @Config.Comment("Enable Forgiving Void in the Overworld (dimension 0).")
        public boolean triggerInOverworld = true;

        @Config.Comment("Enable Forgiving Void in the Nether (dimension -1).")
        public boolean triggerInNether = true;

        @Config.Comment("Enable Forgiving Void in the End (dimension 1).")
        public boolean triggerInEnd = true;

        @Config.Comment("Additional dimension IDs excluded from Forgiving Void; vanilla dimension flags take priority.")
        public int[] dimensionBlacklist = new int[0];

        @Config.Comment("Treat dimensionBlacklist as a whitelist; vanilla dimension flags still take priority.")
        public boolean dimensionBlacklistIsWhitelist = false;
    }
}
