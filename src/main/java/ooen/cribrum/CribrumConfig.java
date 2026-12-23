package ooen.cribrum;

import com.gtnewhorizon.gtnhlib.config.Config;

@Config(modid = "ooen_cribrum", filename = "cribrum", configSubDirectory = "ooen", category = "")
@Config.LangKeyPattern(pattern = "%mod.config.%cat.%field", fullyQualified = true)
public final class CribrumConfig {

    @Config.Order(1)
    public static final SieveSettings sieve = new SieveSettings();

    @Config.Order(2)
    public static final StrainerSettings strainer = new StrainerSettings();

    private CribrumConfig() {}

    @Config.Sync
    public static final class SieveSettings {

        @Config.Order(1)
        @Config.Comment("Horizontal radius for operating neighboring sieves.")
        @Config.RangeInt(min = 0, max = 6)
        public int sieveRange = 2;

        @Config.Order(2)
        @Config.Comment("Operate adjacent standard sieves together.")
        public boolean simultaneousSieves = true;

        @Config.Order(3)
        @Config.Comment("Operate adjacent compressed sieves together.")
        public boolean simultaneousCompressedSieves = true;

        @Config.Order(4)
        @Config.Comment("Allow fake players to use hand sieves.")
        public boolean automatedHandSieves = false;

        @Config.Order(5)
        @Config.Comment("Limit fake players to one hand sieve per click.")
        public boolean limitAutomatedHandSieves = true;

        @Config.Order(6)
        @Config.Comment("Drop chance multiplier applied for each higher mesh tier.")
        @Config.RangeDouble(min = 1.0, max = 5.0)
        public double meshTierMultiplier = 1.20;

        @Config.Order(7)
        @Config.Comment("Number of drop rolls performed by a compressed sieve.")
        @Config.RangeInt(min = 1, max = 27)
        public int compressedSieveRolls = 7;

        @Config.Order(8)
        @Config.Comment("Minimum ticks between hand-sieve clicks.")
        @Config.RangeInt(min = 0, max = 40)
        public int siftIntervalTicks = 4;

        @Config.Order(9)
        @Config.Comment("Progress units required to finish sifting one block.")
        @Config.RangeInt(min = 10, max = 1000)
        public int siftCompleteProgress = 100;

        @Config.Order(10)
        @Config.Comment("Allow enchanting meshes via anvils and enchanting tables.")
        public boolean enableMeshEnchanting = true;
    }

    @Config.Sync
    public static final class StrainerSettings {

        @Config.Order(1)
        @Config.Comment("Minimum seconds between strainer catches.")
        @Config.RangeInt(min = 1, max = 3600)
        public int minCatchSeconds = 60;

        @Config.Order(2)
        @Config.Comment("Maximum seconds between strainer catches.")
        @Config.RangeInt(min = 1, max = 3600)
        public int maxCatchSeconds = 300;
    }
}
