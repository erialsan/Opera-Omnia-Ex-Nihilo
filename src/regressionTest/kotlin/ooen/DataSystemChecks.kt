package ooen

import java.io.File
import java.nio.file.Files
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.oredict.OreDictionary
import ooen.core.data.Condition
import ooen.core.data.ConditionEvaluator
import ooen.core.data.DataDirectory
import ooen.core.data.DataSource
import ooen.core.data.META_MASK_ALL
import ooen.core.data.OreIdSet
import ooen.core.data.RefResolver
import ooen.core.data.StagedRegistry
import ooen.core.data.StreamingJson
import ooen.core.data.StreamingJson.nextIntExact
import ooen.core.data.matchesMeta
import ooen.core.data.metaMask
import ooen.fundamentum.FundamentumConfig

internal fun checkDataSystem() {
    val tempRoot = Files.createTempDirectory("ooen-data-regression").toFile()
    val prevRoot = DataDirectory.rootOverride
    val prevStrict = FundamentumConfig.data.strictRecipeErrors
    val prevRegen = FundamentumConfig.data.regenerateDefaults
    try {
        DataDirectory.rootOverride = tempRoot
        // Pure Creatio dump: writes missing default, preserves existing user edits, regenerates
        // only when requested.
        DataDirectory.ensureDefaults(listOf("aliases.json"))
        val aliasesFile = File(tempRoot, "aliases.json")
        check(aliasesFile.isFile) { "aliases.json was not generated" }
        aliasesFile.writeText(
            """
            // User-edited JSONC with comments and trailing commas
            {
              "aliases": {
                "my_stick": "minecraft:stick*4",
                "fallback_item": "missing_mod:nope | minecraft:apple*2",
                "cycle_a": "${'$'}cycle_b",
                "cycle_b": "${'$'}cycle_a",
              },
              "conditions": {
                "has_apple": { "itemExists": "minecraft:apple" },
                "no_missing": { "not": { "itemExists": "missing_mod:nope" } },
              },
            }
            """
                .trimIndent()
        )
        DataDirectory.ensureDefaults(listOf("aliases.json"))
        check("my_stick" in aliasesFile.readText()) { "Existing user file was overwritten!" }

        RefResolver.loadAliases()
        val sticks = requireNotNull(RefResolver.resolveItem("\$my_stick"))
        check(sticks.item === Items.stick && sticks.stackSize == 4)
        val apples = requireNotNull(RefResolver.resolveItem("\$fallback_item"))
        check(apples.item === Items.apple && apples.stackSize == 2)
        val woolAny = requireNotNull(RefResolver.resolveItem("minecraft:wool@*"))
        check(
            woolAny.item === Item.getItemFromBlock(Blocks.wool) &&
                woolAny.metadata == OreDictionary.WILDCARD_VALUE
        )
        val dye = requireNotNull(RefResolver.resolveItem("minecraft:dye@15*3"))
        check(dye.item === Items.dye && dye.metadata == 15 && dye.stackSize == 3)
        val (sand, sandMask) = requireNotNull(RefResolver.resolveBlock("minecraft:sand@1"))
        check(
            sand === Blocks.sand &&
                sandMask == metaMask(1) &&
                sandMask.matchesMeta(1) &&
                !sandMask.matchesMeta(0)
        )
        val (_, allMask) = requireNotNull(RefResolver.resolveBlock("minecraft:stone@*"))
        check(allMask == META_MASK_ALL && allMask.matchesMeta(7))
        check(RefResolver.resolveFluid("missing_fluid | fluid:water") === FluidRegistry.WATER)

        val cycleFailed =
            runCatching { RefResolver.resolveItem("\$cycle_a") }.exceptionOrNull() is
                IllegalArgumentException
        check(cycleFailed) { "Circular alias was not detected" }

        // Conditions + ConfigLookup
        check(
            ConditionEvaluator.evaluateAll(
                listOf(
                    Condition.Preset("has_apple"),
                    Condition.Preset("no_missing"),
                    Condition.ConfigValue("cribrum.sieve.sieveRange", min = 1.0, max = 6.0),
                    Condition.AnyOf(
                        listOf(
                            Condition.ModLoaded("missing_mod"),
                            Condition.BlockExists("minecraft:dirt"),
                        )
                    ),
                )
            )
        )
        check(
            !ConditionEvaluator.evaluate(
                Condition.ConfigValue("cribrum.sieve.sieveRange", expected = "999")
            )
        )

        // OreIdSet zero-allocation matching
        val oreSet = OreIdSet.fromNames(listOf("ingotCopper"))
        check(
            oreSet.matches(
                ItemStack(
                    requireNotNull(
                        Item.itemRegistry.getObject("ooen_regression_fixture:copper_ingot") as? Item
                    )
                )
            )
        )
        check(!oreSet.matches(ItemStack(Items.stick)))

        // JSONC streaming + StagedRegistry override & disabled + strict toggle
        val sampleJsonc =
            """
            [
              // First entry
              { "id": "a", "value": 10 },
              /* Override a */
              { "id": "a", "value": 25 },
              { "id": "b", "value": 30 },
              { "id": "b", "disabled": true },
              { "id": "bad", "value": 1.5 },
            ]
            """
                .trimIndent()
        val staged = StagedRegistry<Int>()
        FundamentumConfig.data.strictRecipeErrors = false
        StreamingJson.forEachObjectInArray(
            DataSource("memory:sample.json") { sampleJsonc.byteInputStream() }
        ) { _, reader ->
            var id: String? = null
            var disabled = false
            var value: Int? = null
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "id" -> id = reader.nextString()
                    "disabled" -> disabled = reader.nextBoolean()
                    "value" -> value = reader.nextIntExact()
                    else -> reader.skipValue()
                }
            }
            if (disabled) staged.disable(id) else staged.put(id, requireNotNull(value))
        }
        check(staged.activeValues() == listOf(25)) {
            "Unexpected staged values: ${staged.activeValues()}"
        }

        FundamentumConfig.data.strictRecipeErrors = true
        val strictThrew =
            runCatching {
                    StreamingJson.forEachObjectInArray(
                        DataSource("memory:sample.json") { sampleJsonc.byteInputStream() }
                    ) { _, reader ->
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "value" -> reader.nextIntExact()
                                else -> reader.skipValue()
                            }
                        }
                    }
                }
                .isFailure
        check(strictThrew) { "strictRecipeErrors=true did not fail on invalid entry" }

        // regenerateDefaults overwrites existing default and resets flag.
        FundamentumConfig.data.regenerateDefaults = true
        DataDirectory.ensureDefaults(listOf("aliases.json"))
        check(!FundamentumConfig.data.regenerateDefaults)
        check("end_crystal" in aliasesFile.readText())

        RefResolver.clearTransientState()
        check(RefResolver.resolveItem("\$my_stick") == null)
    } finally {
        FundamentumConfig.data.strictRecipeErrors = prevStrict
        FundamentumConfig.data.regenerateDefaults = prevRegen
        DataDirectory.rootOverride = prevRoot
        RefResolver.clearTransientState()
        tempRoot.deleteRecursively()
    }
}
