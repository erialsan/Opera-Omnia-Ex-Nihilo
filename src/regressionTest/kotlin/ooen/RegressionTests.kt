package ooen

import codechicken.nei.api.ItemInfo
import com.google.gson.JsonArray
import com.google.gson.JsonParser
import cpw.mods.fml.common.DummyModContainer
import cpw.mods.fml.common.LoadController
import cpw.mods.fml.common.Loader
import cpw.mods.fml.common.ModMetadata
import cpw.mods.fml.common.registry.GameRegistry
import cpw.mods.fml.relauncher.FMLInjectionData
import cpw.mods.fml.relauncher.FMLRelaunchLog
import cpw.mods.fml.relauncher.Side
import java.io.File
import java.nio.file.Files
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.init.Bootstrap
import net.minecraft.init.Items
import net.minecraft.inventory.Container
import net.minecraft.inventory.InventoryCrafting
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.item.crafting.CraftingManager
import net.minecraft.item.crafting.FurnaceRecipes
import net.minecraft.item.crafting.ShapedRecipes
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.nbt.NBTTagList
import net.minecraftforge.common.config.Configuration
import net.minecraftforge.fluids.BlockFluidClassic
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidContainerRegistry
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import net.minecraftforge.oredict.OreDictionary
import net.minecraftforge.oredict.ShapedOreRecipe
import ooen.client.nei.hideInactiveMateriaItems
import ooen.core.*
import ooen.cribrum.MeshTier
import ooen.cribrum.SieveMeshData
import ooen.cribrum.SieveRecipes
import ooen.cribrum.StringMesh
import ooen.cribrum.readSieveDrops
import ooen.cribrum.registerStrainers
import ooen.fundamentum.BarrelContents
import ooen.fundamentum.BarrelMilking
import ooen.fundamentum.CompostBarrel
import ooen.fundamentum.MILK_FLUID_NAME
import ooen.fundamentum.PlantInputs
import ooen.fundamentum.VanillaWood
import ooen.industria.AutoHammerTile
import ooen.industria.AutoSieveTile
import ooen.industria.SieveUpgrade
import ooen.industria.registerElectricalSteelNugget
import ooen.malleus.CrushingRecipes
import ooen.materia.MATERIALS_CATEGORY
import ooen.materia.MateriaOreItems
import ooen.materia.MetalCatalog
import ooen.materia.MetalForm
import ooen.materia.configureMateriaMetals
import ooen.nexus.Nexus
import ooen.nexus.registerMaterialOres
import ooen.tool.*
import ooen.transmutatio.CrucibleContents
import ooen.transmutatio.CrucibleHeat
import ooen.transmutatio.CrucibleInputs
import ooen.transmutatio.HardStoneCuring
import ooen.transmutatio.WitchWaterBlock
import ooen.transmutatio.registerGlassBarrels
import ooen.transmutatio.registerHardStone
import ooen.transmutatio.registerPorcelainBuckets
import ooen.vessel.*

internal object RegressionTests {
    @JvmStatic
    fun run() {
        Loader.injectData("7", "10", "0", "1614", "1.7.10", "9.05", File("."), emptyList<String>())
        FMLInjectionData::class
            .java
            .getDeclaredField("minecraftHome")
            .apply { isAccessible = true }
            .set(null, File("."))
        FMLRelaunchLog::class
            .java
            .getDeclaredField("side")
            .apply { isAccessible = true }
            .set(null, Side.SERVER)
        Bootstrap.func_151354_b()
        FluidRegistry.registerFluid(Fluid(WITCH_WATER_NAME))

        val loader = Loader.instance()
        val controller = LoadController(loader)
        Loader::class
            .java
            .getDeclaredField("modController")
            .apply { isAccessible = true }
            .set(loader, controller)
        Loader::class
            .java
            .getDeclaredField("namedMods")
            .apply { isAccessible = true }
            .set(loader, emptyMap<String, DummyModContainer>())

        setActiveMod(controller, "ooen_cribrum")
        GameRegistry.registerItem(Item(), "mycelium_spores")
        GameRegistry.registerItem(Item(), "stone_pebble")
        checkMeshMetadata()
        checkMeshEnchantingTable()
        checkMeshChances()
        registerStrainers()
        checkBundledRecipes(controller)
        checkMateriaRegistration(controller)
        checkBarrelSave()
        checkGlassBarrels(controller)
        checkMachineSave(controller)
        checkCompressumFeatures()
        checkElectricalSteelNugget(controller)
        checkCrucibleCompatibility(controller)
        checkHardStone(controller)
        setActiveMod(controller, "ooen_fundamentum")
        BarrelMilking.registerFluid()
        BarrelMilking.registerBucket()
        checkPorcelainBuckets(controller)
        checkDeorumFeatures()
        checkTextureSprites()
        checkNewCompression(controller)
        checkFabricaeFeatures()
        checkBarrelStateAndAlchemy()
        setActiveMod(controller, "ooen_fundamentum")
        checkOmniaFeatures()
        setActiveMod(controller, "IC2")
        val plantBall = Item().also { GameRegistry.registerItem(it, "itemFuelPlantBall") }
        val compressedPlantBall = Item().also { GameRegistry.registerItem(it, "itemFuelPlantCmpr") }
        PlantInputs.load()
        check(PlantInputs.compostUnits(ItemStack(plantBall)) == 4)
        check(PlantInputs.compostUnits(ItemStack(compressedPlantBall)) == 8)
        setActiveMod(controller, "ooen_fundamentum")
        checkLegacyFeatures()
        checkMachineCrushing()
        checkCreatioCrooks()
        setActiveMod(controller, "etfuturum")
        registerBlock("concrete")
        registerBlock("concrete_powder")
        registerBlock("magma")
        GameRegistry.registerItem(Item(), "prismarine_shard")
        GameRegistry.registerItem(Item(), "popped_chorus_fruit")
        val crystals = Item().also { GameRegistry.registerItem(it, "prismarine_crystals") }
        val moss = registerBlock("moss_block")
        SieveRecipes.load()
        check(
            SieveRecipes.dropsFor(SieveRecipes.Input(Blocks.sand)).any { drop ->
                drop.outputs.any { it.item === crystals }
            }
        )
        check(SieveRecipes.acceptsInput(ItemStack(moss)))
        setActiveMod(controller, "ooen_fundamentum")
        checkCreatioOptionalRecipes()
        setActiveMod(controller, "ooen_industria")
        checkRotaryMachines()
        println("Passed Forge regression checks.")
    }

    private fun checkNewCompression(controller: LoadController) {
        setActiveMod(controller, "ooen_fundamentum")
        checkCompressedCrook()
        ooen.fundamentum.registerFuelPieces()
        setActiveMod(controller, "ooen_cribrum")
        for (row in BundledJson.readArray("/ooen/cribrum/sieve_drops.json")) {
            val output = row.asJsonObject.get("output")?.asString ?: continue
            if (!output.startsWith("ooen_cribrum:")) continue
            val id = output.substringAfter(':')
            if (GameRegistry.findItem("ooen_cribrum", id) == null) {
                GameRegistry.registerItem(Item(), id)
            }
        }
        setActiveMod(controller, "ooen_compressio")
        ooen.compressio.CompressedBlocks.register()
        val redSand =
            requireNotNull(GameRegistry.findBlock("ooen_compressio", "compressed_red_sand"))
        check(
            ooen.compressio.CompressedBlocks.baseFor(ItemStack(redSand))
                ?.isItemEqual(ItemStack(Blocks.sand, 1, 1)) == true
        )
        check(
            ooen.compressio.CompressedBlocks.variants(Blocks.sand, 0).none {
                it.item === Item.getItemFromBlock(redSand)
            }
        )
        check(GameRegistry.findBlock("ooen_compressio", "compressed_moss_block") == null)
        setActiveMod(controller, "ooen_industria")
        checkExpandedCompressio()
    }

    private fun checkMeshMetadata() {
        val expected =
            listOf(
                MeshTier.STRING,
                MeshTier.FLINT,
                MeshTier.IRON,
                MeshTier.GOLD,
                MeshTier.DIAMOND,
                MeshTier.EMERALD,
                MeshTier.NETHERITE,
            )
        val mesh = StringMesh()
        GameRegistry.registerItem(mesh, "string_mesh")
        GameRegistry.registerTileEntity(SieveMeshData::class.java, "ooen_cribrum:sieve_mesh")
        for ((metadata, tier) in expected.withIndex()) {
            check(MeshTier.fromMetadata(metadata) == tier) { "Mesh metadata $metadata changed" }
            check(tier.previous() == expected.getOrNull(metadata - 1)) {
                "Wrong upgrade order for $tier"
            }
            val sieve = SieveMeshData()
            val enchanted =
                ItemStack(mesh, 1, metadata).apply {
                    addEnchantment(net.minecraft.enchantment.Enchantment.efficiency, 2)
                }
            val leaves = ItemStack(Blocks.leaves, 1, 3)
            sieve.installMesh(enchanted)
            sieve.updateInput(leaves)
            val saved = NBTTagCompound().also(sieve::writeToNBT)
            saved.setInteger("Progress", 40)
            val restored = SieveMeshData().apply { readFromNBT(saved) }
            check(restored.tier == tier && restored.progress == 40)
            val contents = restored.contents()
            check(contents.size == 2 && ItemStack.areItemStacksEqual(contents[0], enchanted))
            check(ItemStack.areItemStacksEqual(contents[1], leaves))
            restored.installMesh(null)
            restored.writeToNBT(saved)
            sieve.readFromNBT(saved)
            check(sieve.contents().isEmpty() && sieve.progress == 0)
        }
    }

    private fun checkMeshChances() {
        val diamond = MeshTier.DIAMOND
        val emerald = MeshTier.EMERALD
        val netherite = MeshTier.NETHERITE
        val outputs = listOf(ItemStack(Items.apple))
        val chances = SieveRecipes.Drop(outputs, diamond, 20.0).chances
        check(chances.keys == setOf(diamond, emerald, netherite))
        check(chances[diamond] == 20.0 && chances[emerald] == 24.0)
        check(kotlin.math.abs(chances.getValue(netherite) - 28.8) < 0.000001)
        check(SieveRecipes.Drop(outputs, diamond, 95.0).chances[netherite] == 100.0)
    }

    private fun checkBundledRecipes(controller: LoadController) {
        checkSieveRecipeParsing()
        setActiveMod(controller, "ooen_fundamentum")
        GameRegistry.registerItem(Item(), "silkworm")
        GameRegistry.registerItem(Item(), "cooked_silkworm")
        setActiveMod(controller, "ooen_malleus")
        ooen.malleus.Sawdust.register()
        registerBlock("dust")
        ooen.malleus.registerIceShard()
        val crushedNetherrack = registerBlock("crushed_netherrack")
        registerBlock("crushed_end_stone")
        setActiveMod(controller, "ooen_transmutatio")
        ooen.transmutatio.registerFabricaeFluids()
        VesselAlchemy.load()
        CrushingRecipes.load()
        check(VesselAlchemy.entries.none { it.ingredient.itemDamage == 45 }) {
            "An AE2 barrel reaction loaded without its ingredients"
        }
        check(
            CrushingRecipes.output(Blocks.netherrack, 0)?.item ==
                Item.getItemFromBlock(crushedNetherrack)
        )
        check(CrushingRecipes.output(Blocks.netherrack, 1) == null)
        check(
            CrushingRecipes.output(crushedNetherrack, 0)
                ?.isItemEqual(ItemStack(Blocks.sand, 1, 1)) == true
        )
        check(
            VesselAlchemy.find(FluidStack(FluidRegistry.WATER, 1000), ItemStack(Items.snowball))
                ?.product
                ?.item === Item.getItemFromBlock(Blocks.ice)
        )
        check(
            VesselAlchemy.entries.none {
                it.product?.item == Items.magma_cream && it.ingredient.item != Items.slime_ball
            }
        )

        setActiveMod(controller, "appliedenergistics2")
        val materials = Item()
        GameRegistry.registerItem(materials, "item.ItemMultiMaterial")
        val skyStone = registerBlock("tile.BlockSkyStone")
        setActiveMod(controller, "ooen_nexus")
        val crushedSkyStone = registerBlock("crushed_sky_stone")
        check(CrushingRecipes.output(skyStone, 0) == null)
        check(VesselAlchemy.entries.none { it.ingredient.item == materials })

        Nexus.registerRecipeResources()
        VesselAlchemy.load()
        CrushingRecipes.load()
        val reaction = VesselAlchemy.entries.single { it.ingredient.item == materials }
        check(reaction.fluid == FluidRegistry.LAVA)
        check(reaction.matches(ItemStack(materials, 1, 45)))
        check(!reaction.matches(ItemStack(materials, 1, 44)))
        check(reaction.ingredientOptions(0).single().itemDamage == 45)
        check(reaction.output(45)?.item == Item.getItemFromBlock(skyStone))
        check(CrushingRecipes.output(skyStone, 0)?.item == Item.getItemFromBlock(crushedSkyStone))
        check(
            CrushingRecipes.output(Blocks.nether_brick, 0)?.item ===
                Item.getItemFromBlock(crushedNetherrack)
        )
        setActiveMod(controller, "Thaumcraft")
        val plants = registerBlock("blockCustomPlant")
        VesselAlchemy.load()
        val greatwood =
            VesselAlchemy.entries.single { it.product?.item == Item.getItemFromBlock(plants) }
        check(greatwood.matches(ItemStack(Blocks.sapling, 1, 3)))
        check(!greatwood.matches(ItemStack(Blocks.sapling, 1, 0)))
        checkArsMagicaAndSaplingRecipes(controller, crushedNetherrack)

        setActiveMod(controller, "ooen_regression_fixture")
        val anotherDust = Item()
        GameRegistry.registerItem(anotherDust, "dust")
        OreDictionary.registerOre("dust", ItemStack(anotherDust, 1, 2))
        val clayReaction =
            VesselAlchemy.entries.single {
                it.product?.item == Item.getItemFromBlock(Blocks.clay)
            }
        val alternative = clayReaction.ingredientOptions(0).single { it.item == anotherDust }
        check(alternative.itemDamage == 2 && clayReaction.matches(alternative))
        val shard = Item()
        GameRegistry.registerItem(shard, "water_shard")
        OreDictionary.registerOre("shardWater", ItemStack(shard, 1, 2))
        CrushingRecipes.load()
        val crushed = CrushingRecipes.output(Blocks.ice, 0)
        check(crushed?.item == shard && crushed.itemDamage == 2)
        val flower = Item()
        GameRegistry.registerItem(flower, "mystical_flower")
        OreDictionary.registerOre("mysticFlowerWhite", ItemStack(flower))
        PlantInputs.load()
        check(PlantInputs.accepts(ItemStack(flower)))
    }

    private fun checkArsMagicaAndSaplingRecipes(
        controller: LoadController,
        crushedNetherrack: Block,
    ) {
        setActiveMod(controller, "arsmagica2")
        val witchwood = Item.getItemFromBlock(registerBlock("saplingWitchwood"))
        val vinteum = registerBlock("vinteumOre")
        val torch = registerBlock("VinteumTorch")
        val ores = Item()
        GameRegistry.registerItem(ores, "itemOre")
        setActiveMod(controller, "integrateddynamics")
        val menril = Item.getItemFromBlock(registerBlock("menril_sapling"))

        registerMaterialOres()
        val dirt = SieveRecipes.Input(Blocks.dirt)
        val nexusRecipes = "/ooen/nexus/sieve_drops.json"
        val drops =
            readSieveDrops(nexusRecipes, BundledJson.readArray(nexusRecipes), emptyMap())
                .filter { it.first == dirt }
                .map { it.second }
        val witchwoodDrop = drops.single { it.outputs.any { stack -> stack.item === witchwood } }
        val menrilDrop = drops.single { it.outputs.any { stack -> stack.item === menril } }
        check(witchwoodDrop.chances[MeshTier.STRING] == 5.0)
        check(menrilDrop.chances.keys == setOf(MeshTier.EMERALD, MeshTier.NETHERITE))
        check(menrilDrop.chances[MeshTier.EMERALD] == 5.0)
        val baseRecipes = "/ooen/cribrum/sieve_drops.json"
        val oreRows =
            JsonArray().apply {
                BundledJson.readArray(baseRecipes)
                    .filter { it.asJsonObject.has("ore") }
                    .forEach(::add)
            }
        val oreDrops =
            readSieveDrops(baseRecipes, oreRows, emptyMap()).groupBy({ it.first }, { it.second })
        val sandDrops = oreDrops[SieveRecipes.Input(Blocks.sand)].orEmpty()
        check(
            sandDrops
                .flatMap { it.outputs }
                .filter { it.item === ores }
                .map { it.itemDamage }
                .toSet() == setOf(0, 4, 5, 6, 7)
        )
        val netherDrops = oreDrops[SieveRecipes.Input(crushedNetherrack)].orEmpty()
        check(
            netherDrops.any {
                it.chances[MeshTier.GOLD] == 5.0 &&
                    it.outputs.any { stack -> stack.item === ores && stack.itemDamage == 6 }
            }
        )

        CrucibleHeat.load()
        check(CrucibleHeat.rate(torch, 0) == 1)
        VesselAlchemy.load()
        check(VesselAlchemy.entries.none { it.ingredient.item == Item.getItemFromBlock(vinteum) })
        val essence = Fluid("liquidEssence")
        check(FluidRegistry.registerFluid(essence))
        VesselAlchemy.load()
        val reaction = VesselAlchemy.entries.single { it.liquid === essence }
        check(reaction.fluid === FluidRegistry.getFluid(WITCH_WATER_NAME))
        check(reaction.matches(ItemStack(vinteum, 1, 6)))
        check(!reaction.matches(ItemStack(vinteum, 1, 0)))
        check(reaction.ingredientOptions(0).single().itemDamage == 6)
    }

    private fun checkSieveRecipeParsing() {
        val path = "/regression/sieve_drops.json"
        val valid =
            """{"input":"minecraft:dirt","minimumMesh":"STRING","percent":5,"output":"minecraft:apple"}"""
        val missingOptional = """{"input":"missing_mod:block","optional":true}"""
        val parser = JsonParser()
        val entries = parser.parse("[$missingOptional, $valid]").asJsonArray
        val (input, drop) = readSieveDrops(path, entries, emptyMap()).single()
        check(input.block === Blocks.dirt && drop.outputs.single().item === Items.apple)
        val preferred = "\"preferredOutput\":{\"item\":\"minecraft:dye\",\"metadata\":3}"
        val preferredRow = "[${valid.dropLast(1)}, $preferred}]"
        val selected = readSieveDrops(path, parser.parse(preferredRow).asJsonArray, emptyMap())
        val cocoa = selected.single().second.outputs.single()
        check(cocoa.item === Items.dye && cocoa.itemDamage == 3)
        val fallbackRow = preferredRow.replace("minecraft:dye", "missing_mod:dye")
        val fallback = readSieveDrops(path, parser.parse(fallbackRow).asJsonArray, emptyMap())
        check(fallback.single().second.outputs.single().item === Items.apple)
        OreDictionary.registerOre("ooenRegressionOre", ItemStack(Blocks.iron_ore))
        val oreRow =
            """[{"input":"minecraft:gravel","minimumMesh":"IRON","percent":5,
            "ore":"ooenRegressionOre"}]"""
        val oreDrop = readSieveDrops(path, parser.parse(oreRow).asJsonArray, emptyMap())
        check(
            oreDrop.single().second.outputs.single().item === Item.getItemFromBlock(Blocks.iron_ore)
        )

        val malformedRows =
            listOf(
                "{}" to IllegalArgumentException::class.java,
                "false" to IllegalStateException::class.java,
                valid.replace("\"minecraft:dirt\"", "null") to
                    UnsupportedOperationException::class.java,
                "${valid.dropLast(1)}, \"inputMetadata\":1.5}" to ArithmeticException::class.java,
            )
        for ((malformed, expectedCause) in malformedRows) {
            val badEntries = parser.parse("[$valid, $malformed]").asJsonArray
            val failure =
                try {
                    readSieveDrops(path, badEntries, emptyMap())
                    error("Accepted malformed sieve recipe: $malformed")
                } catch (exception: IllegalArgumentException) {
                    exception
                }
            check(failure.message?.startsWith("$path, entry 2:") == true)
            check(expectedCause.isInstance(failure.cause))
        }
    }

    private fun checkBarrelSave() {
        GameRegistry.registerTileEntity(BarrelContents::class.java, "ooen_fundamentum:barrel")
        val barrel = BarrelContents()
        barrel.readFromNBT(
            NBTTagCompound().apply {
                setTag(
                    "BarrelState",
                    NBTTagCompound().apply {
                        setString("State", "liquid")
                        setTag(
                            "Liquid",
                            FluidStack(FluidRegistry.WATER, 275).writeToNBT(NBTTagCompound()),
                        )
                    },
                )
            }
        )
        val saved = NBTTagCompound().also(barrel::writeToNBT)
        val reloaded = BarrelContents().apply { readFromNBT(saved) }
        check(reloaded.liquid?.amount == 275) { "Barrel liquid was lost on reload" }
    }

    private fun checkGlassBarrels(controller: LoadController) {
        setActiveMod(controller, "ooen_transmutatio")
        registerGlassBarrels()
        val clear = requireNotNull(GameRegistry.findBlock("ooen_transmutatio", "glass_barrel"))
        val stained =
            requireNotNull(GameRegistry.findBlock("ooen_transmutatio", "stained_glass_barrel"))
        val grid =
            InventoryCrafting(
                object : Container() {
                    override fun canInteractWith(player: EntityPlayer): Boolean = false
                },
                3,
                3,
            )
        val recipes = CraftingManager.getInstance().recipeList.filterIsInstance<ShapedRecipes>()
        val lava = FluidStack(FluidRegistry.LAVA, BUCKET_VOLUME)
        for (barrel in listOf(clear, stained)) {
            val colors = if (barrel === clear) 0..0 else 0..15
            checkSubItemsWithoutTab(barrel, colors)
            check(barrel.material == Material.glass && barrel.renderBlockPass == 1)
            val contents = BarrelContents().apply { blockType = barrel }
            check(contents.fill(null, lava, false) == BUCKET_VOLUME)
            val blockItem = Item.getItemFromBlock(barrel)
            val glass = if (barrel === clear) Blocks.glass else Blocks.stained_glass
            val pane = if (barrel === clear) Blocks.glass_pane else Blocks.stained_glass_pane
            for (color in colors) {
                for (slot in listOf(0, 2, 3, 5, 6, 8)) {
                    grid.setInventorySlotContents(slot, ItemStack(glass, 1, color))
                }
                grid.setInventorySlotContents(7, ItemStack(pane, 1, color))
                val recipe = recipes.single {
                    it.recipeOutput.item === blockItem && it.recipeOutput.itemDamage == color
                }
                check(recipe.matches(grid, null))
                check(barrel.damageDropped(color) == color)
                if (barrel === stained) check(blockItem.getMetadata(color) == color)
            }
        }
        grid.setInventorySlotContents(7, ItemStack(Blocks.stained_glass_pane, 1, 0))
        check(
            recipes.none {
                it.recipeOutput.item === Item.getItemFromBlock(stained) && it.matches(grid, null)
            }
        )
        val wood = BarrelContents().apply { blockType = CompostBarrel(VanillaWood.OAK) }
        check(wood.fill(null, lava, false) == 0)
    }

    private fun checkMateriaRegistration(controller: LoadController) {
        setActiveMod(controller, "ooen_regression_fixture")
        val copper = Item()
        GameRegistry.registerItem(copper, "copper_ingot")
        OreDictionary.registerOre("ingotCopper", copper)
        for (metal in listOf("Mithril", "Zinc")) {
            val ingot = Item()
            GameRegistry.registerItem(ingot, "${metal.lowercase()}_ingot")
            OreDictionary.registerOre("ingot$metal", ingot)
        }
        for (mineral in listOf("Magnesium", "Bitumen", "Potash")) {
            val dust = Item()
            GameRegistry.registerItem(dust, "${mineral.lowercase()}_dust")
            OreDictionary.registerOre("dust$mineral", dust)
        }
        OreDictionary.registerOre("orePrometheum", ItemStack(Blocks.iron_ore))

        setActiveMod(controller, "ooen_materia")
        MateriaOreItems.register(checkMateriaConfig())
        hideInactiveMateriaItems()
        checkGravelOreDrops()

        val ore = requireNotNull(GameRegistry.findBlock("ooen_materia", "copper_ore"))
        checkSubItemsWithoutTab(ore, 0..2)
        // Iron was disabled, Thorium has no ingot, and the custom metal was removed.
        for (name in listOf("Iron", "Thorium", "CustomMetal")) {
            val id = name.lowercase()
            val disabled = requireNotNull(GameRegistry.findBlock("ooen_materia", "${id}_ore"))
            val saved = ItemStack(disabled, 1, 2).writeToNBT(NBTTagCompound())
            check(ItemStack.loadItemStackFromNBT(saved)?.itemDamage == 2)
            for ((metadata, forms) in MateriaOreItems.forms.withIndex()) {
                val fragment =
                    requireNotNull(
                        GameRegistry.findItem("ooen_materia", "small_${id}_${forms.second.texture}")
                    )
                check(ItemInfo.isHidden(ItemStack(disabled, 1, metadata)))
                check(ItemInfo.isHidden(ItemStack(fragment)))
            }
            check(MetalCatalog.candidates(name, MetalForm.POWDER).isEmpty())
            check(OreDictionary.getOres(MetalForm.POWDER.oreKey(name), false).isEmpty())
            val disabledItem = Item.getItemFromBlock(disabled)
            check(OreDictionary.getOres("ore$name", false).none { it.item === disabledItem })
            check(FurnaceRecipes.smelting().getSmeltingResult(ItemStack(disabled, 1, 2)) == null)
        }
        for ((metadata, form) in
            listOf(MetalForm.GRAVEL, MetalForm.SAND, MetalForm.POWDER).withIndex()) {
            val stack = MetalCatalog.candidates("Copper", form).single()
            check(stack.item == Item.getItemFromBlock(ore) && stack.itemDamage == metadata)
            check(OreDictionary.getOres("oreCopper", false).any(stack::isItemEqual))
            val fragment =
                requireNotNull(
                    GameRegistry.findItem("ooen_materia", "small_copper_${form.texture}")
                )
            check(!ItemInfo.isHidden(stack))
            check(!ItemInfo.isHidden(ItemStack(fragment)))
            val grid =
                InventoryCrafting(
                    object : Container() {
                        override fun canInteractWith(player: EntityPlayer): Boolean = false
                    },
                    2,
                    2,
                )
            for (slot in 0 until grid.sizeInventory) {
                grid.setInventorySlotContents(
                    slot,
                    ItemStack(fragment),
                )
            }
            val crafted =
                CraftingManager.getInstance()
                    .recipeList
                    .filterIsInstance<ShapedOreRecipe>()
                    .single {
                        it.recipeOutput.item == stack.item && it.matches(grid, null)
                    }
            check(ItemStack.areItemStacksEqual(crafted.recipeOutput, stack))
            check(
                stack.item.getMetadata(metadata) == metadata &&
                    ore.damageDropped(metadata) == metadata
            )
            check(FurnaceRecipes.smelting().getSmeltingResult(stack)?.item == copper)
            val recipe = CrushingRecipes.find(ore, metadata, false)
            val expected =
                listOf("small_copper_ore_sand", "small_copper_ore_dust").getOrNull(metadata)
            if (expected == null) {
                check(recipe == null)
            } else {
                val drops = requireNotNull(recipe).roll(java.util.Random(1), 0)
                check(drops.single().item == GameRegistry.findItem("ooen_materia", expected))
            }
        }
    }

    private fun checkGravelOreDrops() {
        val path = "/ooen/cribrum/sieve_drops.json"
        val expected = listOf("Mithril", "Zinc", "Magnesium")
        val materials = expected + "Prometheum"
        val dustKeys = setOf("dustMagnesium", "dustBitumen", "dustPotash")
        val rows = JsonArray()
        BundledJson.readArray(path)
            .map { it.asJsonObject }
            .filter {
                it.get("metal")?.asString in materials || it.get("ore")?.asString in dustKeys
            }
            .forEach(rows::add)
        val drops = readSieveDrops(path, rows, emptyMap())
        check(drops.size == expected.size)
        for (metal in expected) {
            val fragment =
                requireNotNull(
                    GameRegistry.findItem("ooen_materia", "small_${metal.lowercase()}_ore_gravel")
                )
            val (input, drop) =
                drops.single {
                    it.second.outputs.single().item === fragment
                }
            check(input == SieveRecipes.Input(Blocks.gravel))
            check(drop.outputs.single().stackSize == 1 && drop.chances[MeshTier.IRON] == 0.8)
        }
        val magnesium = requireNotNull(GameRegistry.findBlock("ooen_materia", "magnesium_ore"))
        check(MetalCatalog.candidates("Magnesium", MetalForm.INGOT).isEmpty())
        for (metadata in MateriaOreItems.forms.indices) {
            val ore = ItemStack(magnesium, 1, metadata)
            check(OreDictionary.getOres("oreMagnesium", false).any(ore::isItemEqual))
            check(FurnaceRecipes.smelting().getSmeltingResult(ore) == null)
        }
    }

    private fun checkMateriaConfig(): List<String> {
        val file = Files.createTempFile("ooen-materia-regression", ".cfg").toFile()
        try {
            val initial = Configuration(file)
            val defaults = arrayOf("Copper", "Thorium", "Mithril", "Zinc", "Magnesium")
            initial
                .get(MATERIALS_CATEGORY, "metalWhitelist", defaults)
                .set(defaults + "CustomMetal")
            check("CustomMetal" in configureMateriaMetals(initial))
            initial.save()

            val reloaded = Configuration(file)
            reloaded.get(MATERIALS_CATEGORY, "metalWhitelist", defaults).set(defaults)
            return configureMateriaMetals(reloaded)
        } finally {
            file.delete()
        }
    }

    private fun checkElectricalSteelNugget(controller: LoadController) {
        setActiveMod(controller, "EnderIO")
        GameRegistry.registerItem(Item(), "itemAlloy")
        setActiveMod(controller, "ooen_regression_fixture")
        val external = Item()
        GameRegistry.registerItem(external, "electrical_steel_nugget")
        OreDictionary.registerOre("nuggetElectricalSteel", external)
        setActiveMod(controller, "ooen_industria")
        val recipeCount = CraftingManager.getInstance().recipeList.size
        registerElectricalSteelNugget()
        val local =
            requireNotNull(GameRegistry.findItem("ooen_industria", "electrical_steel_nugget"))
        val oreItems = concreteOreStacks("nuggetElectricalSteel").map { it.item }.toSet()
        check(oreItems == setOf(external, local))
        check(CraftingManager.getInstance().recipeList.size == recipeCount)
    }

    private fun checkMachineSave(controller: LoadController) {
        setActiveMod(controller, "ooen_industria")
        SieveUpgrade.entries.forEach(SieveUpgrade::register)
        GameRegistry.registerTileEntity(AutoSieveTile::class.java, "ooen_industria:auto_sieve")
        val machine = AutoSieveTile()
        machine.readFromNBT(
            NBTTagCompound().apply {
                setInteger("Work", 170)
                setTag(
                    "ProcessingInput",
                    ItemStack(Blocks.leaves, 1, 1).writeToNBT(NBTTagCompound()),
                )
                setTag("ProcessingTool", ItemStack(Items.string).writeToNBT(NBTTagCompound()))
                setTag(
                    "Pending",
                    NBTTagList().apply {
                        appendTag(ItemStack(Items.redstone, 3).writeToNBT(NBTTagCompound()))
                    },
                )
            }
        )
        check(machine.redstoneMode == ooen.industria.RedstoneMode.IGNORE)
        machine.redstoneMode = ooen.industria.RedstoneMode.HIGH
        val saved = NBTTagCompound().also(machine::writeToNBT)
        check(saved.getInteger("Work") == 170)
        check(saved.getCompoundTag("ProcessingInput").getShort("Damage").toInt() == 1)
        check(
            ItemStack.loadItemStackFromNBT(saved.getCompoundTag("ProcessingTool"))?.item ==
                Items.string
        )
        val restored = AutoSieveTile().apply { readFromNBT(saved) }
        check(restored.redstoneMode == ooen.industria.RedstoneMode.HIGH)
        check(restored.outputBlocked)
        check(restored.removeContents().single().stackSize == 3) { "Pending output was lost" }
        GameRegistry.registerTileEntity(AutoHammerTile::class.java, "ooen_industria:auto_hammer")
        val oldHammerSave =
            NBTTagCompound().apply {
                setTag("Inventory", NBTTagCompound().apply { setInteger("Size", 11) })
            }
        val hammer = AutoHammerTile().apply { readFromNBT(oldHammerSave) }
        val hammerFortune = hammer.upgradeSlot(1)
        check(hammer.sizeInventory == machine.sizeInventory)
        check(hammer.slots.isItemValid(hammerFortune, ItemStack(SieveUpgrade.FORTUNE.item)))
        check(
            hammer.slots.insertItem(
                hammerFortune,
                ItemStack(SieveUpgrade.FORTUNE.item, 2),
                false,
            ) == null
        )
        val upgradedHammer =
            AutoHammerTile().apply {
                readFromNBT(NBTTagCompound().also(hammer::writeToNBT))
            }
        check(upgradedHammer.getStackInSlot(hammerFortune)?.stackSize == 2)
        val speed = machine.upgradeSlot(0)
        val fortune = machine.upgradeSlot(1)
        check(machine.slots.isItemValid(speed, ItemStack(SieveUpgrade.SPEED.item)))
        check(!machine.slots.isItemValid(fortune, ItemStack(SieveUpgrade.SPEED.item)))
        val extra = machine.slots.insertItem(speed, ItemStack(SieveUpgrade.SPEED.item, 4), false)
        check(extra?.stackSize == 1)
        val upgraded =
            AutoSieveTile().apply {
                readFromNBT(NBTTagCompound().also(machine::writeToNBT))
            }
        check(upgraded.getStackInSlot(speed)?.stackSize == 3)
    }

    private fun registerBlock(name: String): Block =
        GameRegistry.registerBlock(object : Block(Material.rock) {}, name)

    private fun checkCrucibleCompatibility(controller: LoadController) {
        val copper = Fluid("copper.molten")
        check(FluidRegistry.registerFluid(copper))
        val ore = requireNotNull(GameRegistry.findBlock("ooen_materia", "copper_ore"))
        CrucibleInputs.load()
        val oreItem = Item.getItemFromBlock(ore)
        val inputs = CrucibleInputs.stacks().filter { it.item === oreItem }.toList()
        check(inputs.map { it.itemDamage } == listOf(0, 1, 2))
        for (input in inputs) {
            val melted = requireNotNull(CrucibleInputs.output(input))
            check(melted.getFluid() == copper && melted.amount == 288)
        }
        check(CrucibleInputs.output(ItemStack(Blocks.iron_ore)) == null)
        check(
            CrucibleInputs.output(ItemStack(Blocks.cobblestone))?.getFluid() == FluidRegistry.LAVA
        )

        setActiveMod(controller, "Thaumcraft")
        val airy = registerBlock("blockAiry")
        CrucibleHeat.load()
        check(CrucibleHeat.rate(airy, 0) == 0)
        check(CrucibleHeat.rate(airy, 1) == 4)
        check(CrucibleHeat.sources().contains(airy to 1))
        val cryotheum = Fluid("cryotheum")
        check(FluidRegistry.registerFluid(cryotheum))
        check(CrucibleHeat.rate(BlockFluidClassic(cryotheum, Material.water), 0) == 0)

        GameRegistry.registerTileEntity(CrucibleContents::class.java, "ooen_transmutatio:crucible")
        val contents =
            CrucibleContents().apply {
                readFromNBT(
                    NBTTagCompound().apply {
                        setString("FluidName", copper.name)
                        setInteger("FluidAmount", 72)
                        setInteger("Pending", 72)
                    }
                )
            }
        val restored =
            CrucibleContents().apply {
                readFromNBT(NBTTagCompound().also(contents::writeToNBT))
            }
        check(restored.drain(null, 144, false)?.getFluid() == copper)
        check(restored.fluidAmount == 72 && restored.pending == 72)
    }

    private fun checkHardStone(controller: LoadController) {
        setActiveMod(controller, "ooen_transmutatio")
        registerHardStone()
        val stone = requireNotNull(GameRegistry.findBlock("ooen_transmutatio", "hard_stone"))
        checkSubItemsWithoutTab(stone, 0..3)
        check((0..2).none(stone::hasTileEntity) && stone.hasTileEntity(3))
        val curing =
            HardStoneCuring().apply {
                readFromNBT(NBTTagCompound().apply { setInteger("CuringTicks", 1400) })
            }
        check(NBTTagCompound().also(curing::writeToNBT).getInteger("CuringTicks") == 1400)
    }

    private fun checkSubItemsWithoutTab(
        block: Block,
        metadata: IntRange,
    ) {
        val item = Item.getItemFromBlock(block)
        val stacks = mutableListOf<ItemStack>()
        // NEI enumerates ItemBlock variants without a creative tab.
        item.getSubItems(item, null, stacks)
        check(
            stacks.all { it.item === item } && stacks.map { it.itemDamage } == metadata.toList()
        ) {
            "Wrong sub-items for ${block.unlocalizedName} without a creative tab: $stacks"
        }
    }

    private fun checkPorcelainBuckets(controller: LoadController) {
        setActiveMod(controller, "ooen_transmutatio")
        val porcelain = Item()
        GameRegistry.registerItem(porcelain, "porcelain_clay")
        val witchWater = FluidRegistry.getFluid(WITCH_WATER_NAME)
        GameRegistry.registerBlock(WitchWaterBlock(witchWater), null, "witch_water")
        registerPorcelainBuckets(porcelain, witchWater)

        val unfired = GameRegistry.findItem("ooen_transmutatio", "unfired_porcelain_bucket")
        val bucket = GameRegistry.findItem("ooen_transmutatio", "porcelain_bucket")
        val grid =
            InventoryCrafting(
                object : Container() {
                    override fun canInteractWith(player: EntityPlayer): Boolean = false
                },
                3,
                3,
            )
        for (slot in listOf(0, 2, 4)) grid.setInventorySlotContents(slot, ItemStack(porcelain))
        val recipe =
            CraftingManager.getInstance().recipeList.filterIsInstance<ShapedRecipes>().single {
                it.recipeOutput.item === unfired
            }
        check(recipe.matches(grid, null))
        val empty = FurnaceRecipes.smelting().getSmeltingResult(ItemStack(unfired))
        check(empty.item === bucket && empty.isEmptyBucket())

        val milk = requireNotNull(FluidRegistry.getFluid(MILK_FLUID_NAME))
        for (fluid in listOf(FluidRegistry.WATER, FluidRegistry.LAVA, witchWater, milk)) {
            val volume = FluidStack(fluid, BUCKET_VOLUME)
            check(
                FluidContainerRegistry.fillFluidContainer(
                    FluidStack(fluid, BUCKET_VOLUME - 1),
                    empty,
                ) == null
            )
            val filled = FluidContainerRegistry.fillFluidContainer(volume, empty)
            check(
                FluidContainerRegistry.getFluidForFilledItem(filled).isFluidStackIdentical(volume)
            )
            val breaks = fluid === FluidRegistry.LAVA
            val remainder = FluidContainerRegistry.drainFluidContainer(filled)
            check(remainder.item === bucket && remainder.stackSize == if (breaks) 0 else 1)
            check(filled.item.getContainerItem(filled)?.item === if (breaks) null else bucket)
            check(GameRegistry.getFuelValue(filled) == if (breaks) 20_000 else 0)
        }
    }

    private fun setActiveMod(
        controller: LoadController,
        id: String,
    ) {
        val metadata = ModMetadata().apply { modId = id }
        LoadController::class
            .java
            .getDeclaredField("activeContainer")
            .apply { isAccessible = true }
            .set(controller, DummyModContainer(metadata))
    }
}
