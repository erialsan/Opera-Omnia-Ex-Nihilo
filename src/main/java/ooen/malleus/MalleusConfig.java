package ooen.malleus;

import com.gtnewhorizon.gtnhlib.config.Config;

@Config(modid = "ooen_malleus", filename = "malleus", configSubDirectory = "ooen", category = "malleus")
@Config.Sync
public final class MalleusConfig {

    @Config.Comment("Multiplier applied to hammer durabilities on startup.")
    @Config.RangeFloat(min = 0.1f, max = 100f)
    @Config.RequiresMcRestart
    public static float hammerDurabilityMultiplier = 1.0f;

    @Config.Comment("Dig speed of hammers on crushable blocks.")
    @Config.RangeFloat(min = 0.5f, max = 64f)
    public static float hammerDigSpeed = 4.0f;

    @Config.Comment("Base ore fragments dropped when crushing an ore block.")
    @Config.RangeInt(min = 1, max = 16)
    public static int baseOreFragments = 4;

    @Config.Comment("Base sawdust dropped when crushing logs.")
    @Config.RangeInt(min = 1, max = 16)
    public static int baseSawdust = 2;

    @Config.Comment("Enable angry chicken creation and chicken stick crushing.")
    public static boolean enableChickenStick = true;

    @Config.Comment("Enable the Bat Zapper right-click effect.")
    public static boolean enableBatZapper = true;

    private MalleusConfig() {}
}
