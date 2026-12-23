package ooen.compressio;

import com.gtnewhorizon.gtnhlib.config.Config;

@Config(modid = "ooen_compressio", filename = "compressio", configSubDirectory = "ooen", category = "compressedmobs")
@Config.LangKeyPattern(pattern = "%mod.config.%cat.%field", fullyQualified = true)
@Config.Sync
public final class CompressioConfig {

    @Config.Order(1)
    @Config.Comment("Chance per eligible mob. Set to 0 to disable new compressed mobs.")
    @Config.RangeFloat(min = 0f, max = 1f)
    public static float chance = 0.01f;

    @Config.Order(2)
    @Config.Comment("Number of mobs released on a player kill.")
    @Config.RangeInt(min = 1, max = 9)
    public static int size = 9;

    @Config.Order(3)
    @Config.Comment("Entity IDs from the Minecraft 1.7.10 registry, including capitalization.")
    public static String[] allowedMobs = new String[0];

    private CompressioConfig() {}
}
