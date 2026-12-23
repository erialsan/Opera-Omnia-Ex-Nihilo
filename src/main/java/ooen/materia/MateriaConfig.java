package ooen.materia;

import com.gtnewhorizon.gtnhlib.config.Config;

@Config(modid = "ooen_materia", filename = "materia", configSubDirectory = "ooen", category = "materials")
@Config.LangKeyPattern(pattern = "%mod.config.%cat.%field", fullyQualified = true)
@Config.RequiresMcRestart
public final class MateriaConfig {

    @Config.Order(1)
    @Config.Comment("Metal names enabled for drops and processing. Names are case-sensitive.")
    @Config.LangKey("ooen_materia.config.metalWhitelist")
    public static String[] metalWhitelist = new String[0];

    @Config.Order(2)
    @Config.Comment("Custom metal IDs retained for saved worlds. Keep this list when updating.")
    public static String[] registeredExtraMetals = new String[0];

    @Config.Order(3)
    @Config.RequiresMod("jaopca")
    @Config.Comment("Sync ore colors and alternative material names with JAOPCA when installed.")
    public static boolean enableJaopcaIntegration = true;

    @Config.Order(4)
    @Config.Comment("Register dynamic 2x2 fragment combining and ore smelting recipes for metals.")
    public static boolean enableDynamicOreRecipes = true;

    private MateriaConfig() {}
}
