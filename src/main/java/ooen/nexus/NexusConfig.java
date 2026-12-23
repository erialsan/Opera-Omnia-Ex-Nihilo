package ooen.nexus;

import com.gtnewhorizon.gtnhlib.config.Config;

@Config(modid = "ooen_nexus", filename = "nexus", configSubDirectory = "ooen", category = "compatibility")
@Config.LangKeyPattern(pattern = "%mod.config.%cat.%field", fullyQualified = true)
@Config.RequiresMcRestart
public final class NexusConfig {

    @Config.Order(1)
    @Config.RequiresMod(
        value = { "IC2", "ThermalExpansion", "EnderIO", "Mekanism", "ImmersiveEngineering" },
        mode = Config.RequiresMod.Mode.OR)
    @Config.Comment("Replace conflicting machine recipes with the OOEN crushing chain.")
    public static boolean replaceMachineCrushingRecipes = true;

    @Config.Order(2)
    @Config.RequiresMod("appliedenergistics2")
    @Config.Comment("Enable Applied Energistics 2 integration.")
    public static boolean enableAe2 = true;

    @Config.Order(3)
    @Config.RequiresMod("Botania")
    @Config.Comment("Enable Botania integration.")
    public static boolean enableBotania = true;

    @Config.Order(4)
    @Config.RequiresMod("Forestry")
    @Config.Comment("Enable Forestry integration.")
    public static boolean enableForestry = true;

    @Config.Order(5)
    @Config.RequiresMod(value = { "ThermalFoundation", "ThermalExpansion" }, mode = Config.RequiresMod.Mode.OR)
    @Config.Comment("Enable Thermal Expansion / Thermal Foundation integration.")
    public static boolean enableThermal = true;

    @Config.Order(6)
    @Config.RequiresMod(value = { "TConstruct", "TSteelworks" }, mode = Config.RequiresMod.Mode.OR)
    @Config.Comment("Enable Tinkers' Construct / Steelworks integration.")
    public static boolean enableTinkers = true;

    @Config.Order(7)
    @Config.RequiresMod("Thaumcraft")
    @Config.Comment("Enable Thaumcraft integration.")
    public static boolean enableThaumcraft = true;

    @Config.Order(8)
    @Config.RequiresMod("AWWayofTime")
    @Config.Comment("Enable Blood Magic integration.")
    public static boolean enableBloodMagic = true;

    @Config.Order(9)
    @Config.RequiresMod("chisel")
    @Config.Comment("Enable Chisel integration.")
    public static boolean enableChisel = true;

    @Config.Order(10)
    @Config.RequiresMod("RedstoneArsenal")
    @Config.Comment("Enable Redstone Arsenal integration.")
    public static boolean enableRedstoneArsenal = true;

    @Config.Order(11)
    @Config.RequiresMod(
        value = { "IC2", "ThermalExpansion", "EnderIO", "Mekanism", "ImmersiveEngineering" },
        mode = Config.RequiresMod.Mode.OR)
    @Config.Comment("Enable machine crushing integration (IC2, TE, EnderIO, Mekanism, IE).")
    public static boolean enableMachineCrushing = true;

    private NexusConfig() {}
}
