package ooen.transmutatio;

import com.gtnewhorizon.gtnhlib.config.Config;

@Config(modid = "ooen_transmutatio", filename = "transmutatio", configSubDirectory = "ooen", category = "")
@Config.LangKeyPattern(pattern = "%mod.config.%cat.%field", fullyQualified = true)
public final class TransmutatioConfig {

    @Config.Order(1)
    public static final CrucibleSettings crucible = new CrucibleSettings();

    @Config.Order(2)
    public static final EndCakeSettings endCake = new EndCakeSettings();

    @Config.Order(3)
    public static final WitchWaterSettings witchWater = new WitchWaterSettings();

    private TransmutatioConfig() {}

    @Config.Sync
    public static final class CrucibleSettings {

        @Config.Order(1)
        @Config.Comment("Fluid capacity of the fired porcelain crucible in mB.")
        @Config.RangeInt(min = 1000, max = 64_000)
        public int porcelainCapacity = 4_000;

        @Config.Order(2)
        @Config.Comment("Fluid capacity of wooden crucibles in mB.")
        @Config.RangeInt(min = 250, max = 16_000)
        public int woodenCapacity = 1_000;

        @Config.Order(3)
        @Config.Comment("mB of molten metal produced per ore block melted in a crucible.")
        @Config.RangeInt(min = 1, max = 4000)
        @Config.RequiresMcRestart
        public int oreBlockMeltAmount = 288;

        @Config.Order(4)
        @Config.Comment("Fluid temperature per 1 mB/tick of crucible heat.")
        @Config.RangeInt(min = 50, max = 10_000)
        public int fluidTemperaturePerHeat = 350;

        @Config.Order(5)
        @Config.Comment("Melting rate in mB/tick for wooden crucibles.")
        @Config.RangeInt(min = 1, max = 100)
        public int woodenMeltRate = 5;

        @Config.Order(6)
        @Config.Comment("Allow collecting salt bottles by right-clicking sand with a glass bottle.")
        public boolean enableSaltBottle = true;
    }

    @Config.Sync
    public static final class EndCakeSettings {

        @Config.Order(1)
        @Config.Comment("Allow players to use the End Cake even when their hunger bar is full.")
        public boolean allowEatingWhileFull = false;

        @Config.Order(2)
        @Config.Comment("Ticks required for an End Cake placed in the End to regenerate one slice.")
        @Config.RangeInt(min = 20, max = 72_000)
        public int regenTicks = 12_000;
    }

    @Config.Sync
    public static final class WitchWaterSettings {

        @Config.Order(1)
        @Config.Comment("Use the Fabricae Ex Nihilo rock and soil tables when witch water meets lava or water.")
        public boolean fabricaeFluidGenerators = false;
    }
}
