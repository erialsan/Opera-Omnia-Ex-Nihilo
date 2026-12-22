package ooen.industria;

import com.gtnewhorizon.gtnhlib.config.Config;

@Config(modid = "ooen_industria", filename = "industria", configSubDirectory = "ooen", category = "")
public final class IndustriaConfig {

    public static final MachineSettings machines = new MachineSettings();
    public static final RotarySettings rotary = new RotarySettings();

    private IndustriaConfig() {}

    @Config.Sync
    public static final class MachineSettings {

        @Config.Comment("Base RF energy buffer of auto sieves and auto hammers.")
        @Config.RangeInt(min = 1_000, max = 1_000_000)
        @Config.RequiresMcRestart
        public int energyCapacity = 10_000;

        @Config.Comment("Base RF/t consumed by auto sieves and auto hammers.")
        @Config.RangeInt(min = 0, max = 10_000)
        public int baseEnergyPerTick = 20;

        @Config.Comment("Additional RF/t per speed upgrade installed.")
        @Config.RangeInt(min = 0, max = 10_000)
        public int speedUpgradeExtraRf = 10;

        @Config.Comment("Additional RF/t per fortune upgrade installed.")
        @Config.RangeInt(min = 0, max = 10_000)
        public int fortuneUpgradeExtraRf = 20;

        @Config.Comment("Work units required to complete one machine batch.")
        @Config.RangeInt(min = 10, max = 10_000)
        public int workPerBatch = 400;
    }

    @Config.Sync
    public static final class RotarySettings {

        @Config.Comment("Ticks between rotary torque samples.")
        @Config.RangeInt(min = 1, max = 200)
        public int sampleTicks = 10;

        @Config.Comment("Torque work units required per rotary machine cycle.")
        @Config.RangeInt(min = 1, max = 100)
        public int workPerCycle = 4;
    }
}
