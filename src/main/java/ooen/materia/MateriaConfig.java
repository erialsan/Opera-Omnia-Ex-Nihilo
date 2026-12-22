package ooen.materia;

import com.gtnewhorizon.gtnhlib.config.Config;

@Config(modid = "ooen_materia", filename = "materia", configSubDirectory = "ooen", category = "materials")
@Config.RequiresMcRestart
public final class MateriaConfig {

    @Config.Comment("Metal names enabled for drops and processing. Names are case-sensitive.")
    @Config.LangKey("ooen_materia.config.metalWhitelist")
    public static String[] metalWhitelist = new String[0];

    @Config.Comment("Custom metal IDs retained for saved worlds. Keep this list when updating.")
    public static String[] registeredExtraMetals = new String[0];

    @Config.Comment("Sync ore colors and alternative material names with JAOPCA when installed.")
    public static boolean enableJaopcaIntegration = true;

    @Config.Comment("Register dynamic 2x2 fragment combining and ore smelting recipes for metals.")
    public static boolean enableDynamicOreRecipes = true;

    private MateriaConfig() {}
}
