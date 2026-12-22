package ooen.nexus;

import com.gtnewhorizon.gtnhlib.config.Config;

@Config(modid = "ooen_nexus", filename = "nexus", configSubDirectory = "ooen", category = "compatibility")
@Config.RequiresMcRestart
public final class NexusConfig {

    @Config.Comment("Replace conflicting machine recipes with the OOEN crushing chain.")
    public static boolean replaceMachineCrushingRecipes = true;

    @Config.Comment("Enable Applied Energistics 2 integration.")
    public static boolean enableAe2 = true;

    @Config.Comment("Enable Botania integration.")
    public static boolean enableBotania = true;

    @Config.Comment("Enable Forestry integration.")
    public static boolean enableForestry = true;

    @Config.Comment("Enable Thermal Expansion / Thermal Foundation integration.")
    public static boolean enableThermal = true;

    @Config.Comment("Enable Tinkers' Construct / Steelworks integration.")
    public static boolean enableTinkers = true;

    @Config.Comment("Enable Thaumcraft integration.")
    public static boolean enableThaumcraft = true;

    @Config.Comment("Enable Blood Magic integration.")
    public static boolean enableBloodMagic = true;

    @Config.Comment("Enable Chisel integration.")
    public static boolean enableChisel = true;

    @Config.Comment("Enable Redstone Arsenal integration.")
    public static boolean enableRedstoneArsenal = true;

    @Config.Comment("Enable machine crushing integration (IC2, TE, EnderIO, Mekanism, IE).")
    public static boolean enableMachineCrushing = true;

    private NexusConfig() {}
}
