package ooen.vita;

import com.gtnewhorizon.gtnhlib.config.Config;

@Config(modid = "ooen_vita", filename = "vita", configSubDirectory = "ooen", category = "")
@Config.LangKeyPattern(pattern = "%mod.config.%cat.%field", fullyQualified = true)
public final class VitaConfig {

    @Config.Order(1)
    public static final WateringCanSettings wateringCan = new WateringCanSettings();

    @Config.Order(2)
    public static final FeatureSettings features = new FeatureSettings();

    private VitaConfig() {}

    @Config.Sync
    public static final class WateringCanSettings {

        @Config.Order(1)
        @Config.Comment("Minimum ticks between watering can activations.")
        @Config.RangeInt(min = 1, max = 40)
        public int intervalTicks = 4;

        @Config.Order(2)
        @Config.Comment("Water consumed in mB per watering action.")
        @Config.RangeInt(min = 0, max = 1000)
        public int waterPerUse = 1;
    }

    @Config.Sync
    public static final class FeatureSettings {

        @Config.Order(1)
        @Config.Comment("Allow animal baits to spawn mobs.")
        public boolean enableAnimalBaits = true;

        @Config.Order(2)
        @Config.Comment("Allow summoning dolls to be used in barrels.")
        public boolean enableSummoningDolls = true;
    }
}
