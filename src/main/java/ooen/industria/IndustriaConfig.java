package ooen.industria;

import com.gtnewhorizon.gtnhlib.config.Config;

@Config(modid = "ooen_industria", filename = "industria", configSubDirectory = "ooen", category = "")
@Config.LangKeyPattern(pattern = "%mod.config.%cat.%field", fullyQualified = true)
public final class IndustriaConfig {

    @Config.Order(1)
    public static final MachineSettings machines = new MachineSettings();

    @Config.Order(2)
    public static final RotarySettings rotary = new RotarySettings();

    private IndustriaConfig() {}

    @Config.Sync
    public static final class MachineSettings {

        @Config.Order(1)
        @Config.Comment("Base RF energy buffer of auto sieves and auto hammers.")
        @Config.RangeInt(min = 1_000, max = 1_000_000)
        @Config.RequiresMcRestart
        public int energyCapacity = 10_000;

        @Config.Order(2)
        @Config.Comment("Base RF/t consumed by auto sieves and auto hammers.")
        @Config.RangeInt(min = 0, max = 10_000)
        public int baseEnergyPerTick = 20;

        @Config.Order(3)
        @Config.Comment("Additional RF/t per speed upgrade installed.")
        @Config.RangeInt(min = 0, max = 10_000)
        public int speedUpgradeExtraRf = 10;

        @Config.Order(4)
        @Config.Comment("Additional RF/t per fortune upgrade installed.")
        @Config.RangeInt(min = 0, max = 10_000)
        public int fortuneUpgradeExtraRf = 20;

        @Config.Order(5)
        @Config.Comment("Work units required to complete one machine batch.")
        @Config.RangeInt(min = 10, max = 10_000)
        public int workPerBatch = 400;
    }

    @Config.Sync
    public static final class RotarySettings {

        @Config.Order(1)
        @Config.Comment("Ticks between rotary torque samples.")
        @Config.RangeInt(min = 1, max = 200)
        public int sampleTicks = 10;

        @Config.Order(2)
        @Config.Comment("Torque work units required per rotary machine cycle.")
        @Config.RangeInt(min = 1, max = 100)
        public int workPerCycle = 4;
    }
}
