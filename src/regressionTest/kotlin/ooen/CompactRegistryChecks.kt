package ooen

import java.io.File
import java.nio.file.Files
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import ooen.core.data.DataDirectory
import ooen.core.data.RefResolver
import ooen.cribrum.MeshTier
import ooen.cribrum.SieveRecipes
import ooen.fundamentum.PlantInputs
import ooen.malleus.CrushingRecipes
import ooen.transmutatio.CrucibleHeat
import ooen.transmutatio.CrucibleInputs
import ooen.transmutatio.WitchWaterContact
import ooen.vessel.VesselAlchemy
import ooen.vessel.VesselKind
import ooen.vita.BaitType

internal fun checkCompactRegistries() {
    val tempRoot = Files.createTempDirectory("ooen-registry-regression").toFile()
    val prevRoot = DataDirectory.rootOverride
    try {
        DataDirectory.rootOverride = tempRoot
        DataDirectory.ensureAllDefaults()
        RefResolver.loadAliases()

        // 1. Sieve: custom file adds a drop, overrides another by id, disables a third, supports
        // custom chances.
        File(tempRoot, "registries/sieve/z_custom.json")
            .writeText(
                """
                [
                  // Custom sieve drop with explicit per-tier chances
                  {
                    "id": "custom:dirt_emerald",
                    "input": "minecraft:dirt@0",
                    "minimumMesh": "STRING",
                    "percent": 10,
                    "chances": { "STRING": 10, "IRON": 45 },
                    "output": "minecraft:emerald",
                  },
                  {
                    "id": "custom:disabled_drop",
                    "input": "minecraft:dirt@0",
                    "minimumMesh": "STRING",
                    "percent": 100,
                    "output": "minecraft:diamond",
                  },
                  { "id": "custom:disabled_drop", "disabled": true },
                ]
                """
                    .trimIndent()
            )
        SieveRecipes.load()
        val dirtDrops = SieveRecipes.dropsFor(SieveRecipes.Input(Blocks.dirt, 0))
        val emeraldDrop = dirtDrops.single { drop ->
            drop.outputs.any { it.item === Items.emerald }
        }
        check(emeraldDrop.chanceFor(MeshTier.STRING) == 10.0)
        check(emeraldDrop.chanceFor(MeshTier.IRON) == 45.0)
        check(emeraldDrop.chanceFor(MeshTier.FLINT) == null)
        check(dirtDrops.none { drop -> drop.outputs.any { it.item === Items.diamond } })

        // 2. Crushing: custom override and disable by id.
        File(tempRoot, "registries/crushing/z_custom.json")
            .writeText(
                """
                [
                  { "id": "custom:stone_apple", "input": "minecraft:stone@0", "output": "minecraft:apple*2" },
                  { "id": "custom:stone_apple", "input": "minecraft:stone@0", "output": "minecraft:carrot*3" },
                ]
                """
                    .trimIndent()
            )
        CrushingRecipes.load()
        val crushedStone = CrushingRecipes.output(Blocks.stone, 0)
        check(crushedStone?.item === Items.carrot && crushedStone.stackSize == 3)

        // 3. VesselAlchemy: fluid_mixing.json customization (disable water+lava->stone, add
        // water+lava->gold_block).
        File(tempRoot, "registries/fluid_mixing/z_custom.json")
            .writeText(
                """
                [
                  { "id": "ooen:fluid_mixing/barrel_water_lava_stone", "disabled": true },
                  {
                    "id": "custom:barrel_water_lava_gold",
                    "vesselFluid": "water",
                    "aboveFluid": "lava",
                    "output": "minecraft:gold_block",
                    "vesselKind": "BARREL",
                  },
                ]
                """
                    .trimIndent()
            )
        VesselAlchemy.load()
        val mixed =
            VesselAlchemy.matchFluidAbove(
                VesselKind.BARREL,
                FluidRegistry.WATER,
                FluidRegistry.LAVA,
            )
        check(mixed?.resolveOutput?.invoke() === Blocks.gold_block)
        check(
            VesselAlchemy.find(FluidStack(FluidRegistry.WATER, 1000), ItemStack(Items.snowball))
                ?.product
                ?.item === Item.getItemFromBlock(Blocks.ice)
        )

        // 4. Crucible melting & heat customization.
        File(tempRoot, "registries/crucible_melting/z_custom.json")
            .writeText(
                """
                [
                  { "id": "custom:melt_apple", "item": "minecraft:apple", "fluid": "water", "millibuckets": 500 },
                ]
                """
                    .trimIndent()
            )
        File(tempRoot, "registries/crucible_heat/z_custom.json")
            .writeText(
                """
                [
                  { "id": "custom:gold_heat", "block": "minecraft:gold_block", "mbPerTick": 12 },
                ]
                """
                    .trimIndent()
            )
        CrucibleInputs.load()
        CrucibleHeat.load()
        val appleFluid = CrucibleInputs.output(ItemStack(Items.apple))
        check(appleFluid?.getFluid() === FluidRegistry.WATER && appleFluid.amount == 500)
        check(CrucibleHeat.rate(Blocks.gold_block, 0) == 12)

        // 5. Plant / compost customization.
        File(tempRoot, "registries/compost/z_custom.json")
            .writeText(
                """
                [
                  { "id": "custom:apple_compost", "item": "minecraft:apple", "units": 4, "output": "minecraft:sand" },
                ]
                """
                    .trimIndent()
            )
        PlantInputs.load()
        check(PlantInputs.compostUnits(ItemStack(Items.apple)) == 4)
        check(
            PlantInputs.compostProduct(ItemStack(Items.apple)).item ===
                Item.getItemFromBlock(Blocks.sand)
        )

        // 6. WitchWaterContact loads cleanly without retaining Gson DOM nodes.
        WitchWaterContact.load()
        for (field in WitchWaterContact::class.java.declaredFields) {
            check(!field.type.name.startsWith("com.google.gson")) {
                "WitchWaterContact retains Gson type: ${field.name}"
            }
        }

        // 7. Bait attribute customization.
        File(tempRoot, "registries/baits/z_custom.json")
            .writeText("""[{ "id": "cow_bait", "habitat": "MYCELIUM" }]""")
        BaitType.loadCustomizations()
        check(BaitType.COW.habitat == BaitType.Habitat.MYCELIUM)
        // Restore default for any subsequent checks.
        File(tempRoot, "registries/baits/z_custom.json")
            .writeText("""[{ "id": "cow_bait", "habitat": "GRASS" }]""")
        BaitType.loadCustomizations()
        check(BaitType.COW.habitat == BaitType.Habitat.GRASS)
    } finally {
        DataDirectory.rootOverride = prevRoot
        RefResolver.clearTransientState()
        tempRoot.deleteRecursively()
        SieveRecipes.load()
        CrushingRecipes.load()
        VesselAlchemy.load()
        CrucibleInputs.load()
        CrucibleHeat.load()
        PlantInputs.load()
        BaitType.loadCustomizations()
    }
}
