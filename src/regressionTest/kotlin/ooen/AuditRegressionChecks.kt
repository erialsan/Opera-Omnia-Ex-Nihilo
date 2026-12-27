package ooen

import cpw.mods.fml.common.registry.GameRegistry
import java.io.File
import java.nio.file.Files
import java.util.Random
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraftforge.common.config.Configuration
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.oredict.OreDictionary
import ooen.core.VanillaWood
import ooen.core.data.Condition
import ooen.core.data.ConditionEvaluator
import ooen.core.data.DataDirectory
import ooen.core.data.DataSource
import ooen.core.data.RefResolver
import ooen.core.data.StreamingJson
import ooen.cribrum.CribrumConfig
import ooen.cribrum.MeshTier
import ooen.cribrum.StringMesh
import ooen.fundamentum.FundamentumConfig
import ooen.fundamentum.PlantInputs
import ooen.industria.AutoSieveTile
import ooen.industria.MachineStatus
import ooen.malleus.CrushingRecipes
import ooen.materia.MateriaConfig
import ooen.materia.MetalCatalog
import ooen.materia.configureMateriaMetals
import ooen.transmutatio.Crucible
import ooen.transmutatio.CrucibleContents
import ooen.transmutatio.TransmutatioConfig
import ooen.vessel.VesselAlchemy

internal fun checkAuditFixes() {
    checkDataLoaderHardening()
    checkCrucibleAndMachineHardening()
    checkConfigAndCatalogHardening()
}

private fun checkDataLoaderHardening() {
    val prevStrict = FundamentumConfig.data.strictRecipeErrors
    try {
        FundamentumConfig.data.strictRecipeErrors = false
        val brokenNbt =
            try {
                RefResolver.resolveItem("minecraft:stick", "{broken")
                false
            } catch (_: IllegalArgumentException) {
                true
            }
        check(brokenNbt) { "Invalid SNBT should throw IllegalArgumentException, not NBTException" }

        val nestedSource =
            DataSource("memory:nested-recover.json") {
                """
                [
                  { "id": "bad", "conditions": [{ "modLoaded": "a", "itemExists": "b" }] },
                  { "id": "good" }
                ]
                """
                    .trimIndent()
                    .byteInputStream()
            }
        val seenIds = mutableListOf<String>()
        StreamingJson.forEachObjectInArray(nestedSource, strictOverride = false) { _, reader ->
            var id: String? = null
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "id" -> id = reader.nextString()
                    "conditions" -> ConditionEvaluator.readConditionList(reader)
                    else -> reader.skipValue()
                }
            }
            id?.let(seenIds::add)
        }
        check(seenIds == listOf("good")) { "Nested recovery failed, saw=$seenIds" }
        check(ConditionEvaluator.evaluate(Condition.EntityExists("Pig")))
        check(!ConditionEvaluator.evaluate(Condition.EntityExists("nonexistent_test_mob")))
    } finally {
        FundamentumConfig.data.strictRecipeErrors = prevStrict
    }
}

private fun checkCrucibleAndMachineHardening() {
    val prevWoodCap = TransmutatioConfig.crucible.woodenCapacity
    try {
        TransmutatioConfig.crucible.woodenCapacity = 8_000
        val crucible = CrucibleContents()
        val tag =
            NBTTagCompound().apply {
                setInteger("FluidAmount", 6_000)
                setInteger("Pending", 1_000)
                setString("FluidName", "water")
            }
        crucible.readFromNBT(tag)
        check(crucible.fluidAmount == 6_000 && crucible.pending == 1_000) {
            "Crucible reload truncated wooden capacity: fluid=${crucible.fluidAmount} pending=${crucible.pending}"
        }

        val brewing = CrucibleContents()
        brewing.blockType = Crucible(VanillaWood.OAK)
        val brewTag =
            NBTTagCompound().apply {
                setInteger("FluidAmount", BUCKET_VOLUME)
                setInteger("Pending", 0)
                setInteger("WitchWaterTicks", 100)
                setString("FluidName", "water")
            }
        brewing.readFromNBT(brewTag)
        check(!brewing.canFill(ForgeDirection.UP, FluidRegistry.WATER)) {
            "Wooden crucible should reject water fills while brewing Witch Water"
        }
    } finally {
        TransmutatioConfig.crucible.woodenCapacity = prevWoodCap
    }

    val tile = AutoSieveTile()
    check(tile.getStackInSlot(-1) == null)
    check(tile.getStackInSlot(999) == null)
    tile.setInventorySlotContents(999, ItemStack(Blocks.dirt))
    tile.setInventorySlotContents(1, ItemStack(Items.string, 5))
    check(tile.getStackInSlot(1)?.stackSize == 1)
    tile.setInventorySlotContents(1, null)
    check(tile.status == MachineStatus.NO_TOOL)
}

private fun checkConfigAndCatalogHardening() {
    val prevMeshEnch = CribrumConfig.sieve.enableMeshEnchanting
    try {
        val mesh = StringMesh()
        CribrumConfig.sieve.enableMeshEnchanting = false
        check(mesh.getItemEnchantability(ItemStack(mesh, 1, MeshTier.IRON.metadata)) == 0)
    } finally {
        CribrumConfig.sieve.enableMeshEnchanting = prevMeshEnch
    }

    val tempDir = Files.createTempDirectory("ooen-audit-checks").toFile()
    val prevRoot = DataDirectory.rootOverride
    val prevLoadCore = FundamentumConfig.data.loadCoreData
    val prevEnableExternal = FundamentumConfig.data.enableExternalData
    val prevCap = FundamentumConfig.barrel.compostCapacity
    val prevExtras = MateriaConfig.registeredExtraMetals
    try {
        val cfg = Configuration(File(tempDir, "materia.cfg"))
        cfg.get("materials", "metalWhitelist", arrayOf("Iron", "CustomTestMetal"))
        configureMateriaMetals(cfg)
        check("CustomTestMetal" in MateriaConfig.registeredExtraMetals) {
            "MateriaConfig.registeredExtraMetals was not synced with Configuration"
        }

        // Aluminum and Aluminium must stay distinct (GregTech treats them as separate materials).
        val dummyAlu = Item().also { GameRegistry.registerItem(it, "audit_test_aluminium_ingot") }
        OreDictionary.registerOre("ingotAluminium", ItemStack(dummyAlu))
        MetalCatalog.configure(setOf("Aluminum", "Aluminium"))
        check("Aluminum" !in MetalCatalog.names() && "Aluminium" in MetalCatalog.names()) {
            "Aluminum must not alias ingotAluminium; keep Aluminum and Aluminium separate"
        }

        FundamentumConfig.barrel.compostCapacity = 4
        PlantInputs.load()
        check(PlantInputs.compostUnits(ItemStack(Items.apple)) > 0)

        FundamentumConfig.data.enableExternalData = false
        FundamentumConfig.data.loadCoreData = false
        VesselAlchemy.load()
        check(VesselAlchemy.fluidAboveRules.isEmpty()) {
            "loadCoreData=false should clear fluidAboveRules"
        }

        // Additional-only crushing entry must remain probabilistic instead of 100% primary.
        FundamentumConfig.data.enableExternalData = true
        FundamentumConfig.data.loadCoreData = true
        DataDirectory.rootOverride = tempDir
        File(tempDir, "registries/crushing").mkdirs()
        File(tempDir, "registries/crushing/only_extra.json")
            .writeText(
                """[{ "input": "minecraft:bedrock", "output": "minecraft:diamond", "additional": true, "chance": 0.25 }]"""
            )
        CrushingRecipes.load()
        val recipe = checkNotNull(CrushingRecipes.find(Blocks.bedrock, 0, false))
        val rng = Random(42L)
        val hits = (0..<100).count { recipe.roll(rng, 0).isNotEmpty() }
        check(hits in 5..50) { "Additional-only crushing drop was not probabilistic: hits=$hits" }
    } finally {
        DataDirectory.rootOverride = prevRoot
        FundamentumConfig.data.loadCoreData = prevLoadCore
        FundamentumConfig.data.enableExternalData = prevEnableExternal
        FundamentumConfig.barrel.compostCapacity = prevCap
        MateriaConfig.registeredExtraMetals = prevExtras
        tempDir.deleteRecursively()
        PlantInputs.load()
        VesselAlchemy.load()
        CrushingRecipes.load()
    }
}
