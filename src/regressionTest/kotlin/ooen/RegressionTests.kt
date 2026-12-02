package ooen

import cpw.mods.fml.common.DummyModContainer
import cpw.mods.fml.common.LoadController
import cpw.mods.fml.common.Loader
import cpw.mods.fml.common.ModMetadata
import cpw.mods.fml.common.registry.GameRegistry
import cpw.mods.fml.relauncher.FMLRelaunchLog
import cpw.mods.fml.relauncher.Side
import java.io.File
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
import net.minecraftforge.fluids.BlockFluidClassic
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidContainerRegistry
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import net.minecraftforge.oredict.OreDictionary
import ooen.cribrum.MeshTier
import ooen.cribrum.SieveMeshData
import ooen.cribrum.SieveRecipes
import ooen.fundamentum.BarrelContents
import ooen.fundamentum.BarrelReactions
import ooen.fundamentum.PlantInputs
import ooen.fundamentum.WITCH_WATER_NAME
import ooen.industria.AutoHammerTile
import ooen.industria.AutoSieveTile
import ooen.industria.SieveUpgrade
import ooen.malleus.CrushingRecipes
import ooen.materia.MateriaOreItems
import ooen.materia.MetalCatalog
import ooen.nexus.Nexus
import ooen.nexus.registerMagicalDirt
import ooen.transmutatio.CrucibleContents
import ooen.transmutatio.CrucibleHeat
import ooen.transmutatio.CrucibleInputs
import ooen.transmutatio.HardStoneCuring
import ooen.transmutatio.WitchWaterBlock
import ooen.transmutatio.registerHardStone
import ooen.transmutatio.registerPorcelainBuckets

internal object RegressionTests {
    @JvmStatic
    fun run() {
        Loader.injectData("7", "10", "0", "1614", "1.7.10", "9.05", File("."), emptyList<String>())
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

        checkMeshMetadata()
        checkEmeraldMeshChances()
        checkBundledRecipes(controller)
        checkMateriaRegistration(controller)
        checkBarrelSave()
        checkMachineSave(controller)
        checkCrucibleCompatibility(controller)
        checkHardStone(controller)
        checkPorcelainBuckets(controller)
        checkTextureSprites()
        println("Passed ten Forge regression checks.")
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
        for ((metadata, tier) in expected.withIndex()) {
            check(MeshTier.fromMetadata(metadata) == tier) { "Mesh metadata $metadata changed" }
            check(tier.previous() == expected.getOrNull(metadata - 1)) {
                "Wrong upgrade order for $tier"
            }
            val sieve = SieveMeshData()
            sieve.readFromNBT(NBTTagCompound().apply { setInteger("MeshTier", metadata) })
            check(sieve.tier == tier && sieve.meshStack(Items.string).itemDamage == metadata) {
                "Saved sieve did not restore $tier"
            }
        }
    }

    private fun checkEmeraldMeshChances() {
        val diamond = MeshTier.DIAMOND
        val emerald = MeshTier.EMERALD
        val netherite = MeshTier.NETHERITE
        val outputs = listOf(ItemStack(Items.apple))
        val standard =
            SieveRecipes.Drop(outputs, mapOf(diamond to 20.0, emerald to 20.0, netherite to 20.0))
        check(standard.chances == mapOf(diamond to 20.0, emerald to 23.0, netherite to 23.0))
        val capped = SieveRecipes.Drop(outputs, mapOf(diamond to 95.0, emerald to 95.0))
        check(capped.chances[emerald] == 100.0)
        val custom = mapOf(diamond to 3.0, emerald to 6.0, netherite to 8.0)
        check(SieveRecipes.Drop(outputs, custom).chances == custom)
    }

    private fun checkBundledRecipes(controller: LoadController) {
        setActiveMod(controller, "ooen_malleus")
        registerBlock("dust")
        val crushedNetherrack = registerBlock("crushed_netherrack")
        registerBlock("crushed_end_stone")
        BarrelReactions.load()
        CrushingRecipes.load()
        check(BarrelReactions.entries.none { it.ingredient.itemDamage == 45 }) {
            "An AE2 barrel reaction loaded without its ingredients"
        }
        check(
            CrushingRecipes.output(Blocks.netherrack, 0)?.item ==
                Item.getItemFromBlock(crushedNetherrack)
        )
        check(CrushingRecipes.output(Blocks.netherrack, 1) == null)

        setActiveMod(controller, "appliedenergistics2")
        val materials = Item()
        GameRegistry.registerItem(materials, "item.ItemMultiMaterial")
        val skyStone = registerBlock("tile.BlockSkyStone")
        setActiveMod(controller, "ooen_nexus")
        val crushedSkyStone = registerBlock("crushed_sky_stone")
        check(CrushingRecipes.output(skyStone, 0) == null)
        check(BarrelReactions.entries.none { it.ingredient.item == materials })

        Nexus.registerRecipeResources()
        registerMagicalDirt()
        check(GameRegistry.findBlock("ooen_nexus", "magical_dirt") == null)
        BarrelReactions.load()
        CrushingRecipes.load()
        val reaction = BarrelReactions.entries.single { it.ingredient.item == materials }
        check(reaction.fluid == FluidRegistry.LAVA)
        check(reaction.matches(ItemStack(materials, 1, 45)))
        check(!reaction.matches(ItemStack(materials, 1, 44)))
        check(reaction.ingredientOptions(0).single().itemDamage == 45)
        check(reaction.output(45)?.item == Item.getItemFromBlock(skyStone))
        check(CrushingRecipes.output(skyStone, 0)?.item == Item.getItemFromBlock(crushedSkyStone))
        check(CrushingRecipes.output(Blocks.nether_brick, 0) == null)
        setActiveMod(controller, "Thaumcraft")
        val plants = registerBlock("blockCustomPlant")
        setActiveMod(controller, "ooen_nexus")
        registerMagicalDirt()
        check(GameRegistry.findBlock("ooen_nexus", "magical_dirt") == null)
        BarrelReactions.load()
        val greatwood =
            BarrelReactions.entries.single { it.product?.item == Item.getItemFromBlock(plants) }
        check(greatwood.matches(ItemStack(Blocks.sapling, 1, 3)))
        check(!greatwood.matches(ItemStack(Blocks.sapling, 1, 0)))
        setActiveMod(controller, "arsmagica2")
        registerBlock("saplingWitchwood")
        setActiveMod(controller, "ooen_nexus")
        registerMagicalDirt()
        check(GameRegistry.findBlock("ooen_nexus", "magical_dirt") != null)

        setActiveMod(controller, "ooen_regression_fixture")
        val anotherDust = Item()
        GameRegistry.registerItem(anotherDust, "dust")
        OreDictionary.registerOre("dust", ItemStack(anotherDust, 1, 2))
        val clayReaction =
            BarrelReactions.entries.single {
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

    private fun checkBarrelSave() {
        GameRegistry.registerTileEntity(BarrelContents::class.java, "ooen_fundamentum:barrel")
        val barrel = BarrelContents()
        barrel.readFromNBT(
            NBTTagCompound().apply {
                setTag("Liquid", FluidStack(FluidRegistry.WATER, 275).writeToNBT(NBTTagCompound()))
            }
        )
        val saved = NBTTagCompound().also(barrel::writeToNBT)
        val reloaded = BarrelContents().apply { readFromNBT(saved) }
        check(reloaded.liquid?.amount == 275) { "Barrel liquid was lost on reload" }
    }

    private fun checkMateriaRegistration(controller: LoadController) {
        setActiveMod(controller, "ooen_regression_fixture")
        val copper = Item()
        GameRegistry.registerItem(copper, "copper_ingot")
        OreDictionary.registerOre("ingotCopper", copper)

        setActiveMod(controller, "ooen_materia")
        MetalCatalog.configure(arrayOf("Copper", "Draconium"))
        MateriaOreItems.register()

        for (form in listOf("ore_gravel", "ore_sand", "ore_dust")) {
            check(GameRegistry.findBlock("ooen_materia", "copper_$form") != null)
            check(GameRegistry.findItem("ooen_materia", "small_copper_$form") != null)
            check(GameRegistry.findBlock("ooen_materia", "draconium_$form") == null) {
                "Draconium block registered without a corresponding ingot: $form"
            }
            check(GameRegistry.findItem("ooen_materia", "small_draconium_$form") == null) {
                "Draconium fragment registered without a corresponding ingot: $form"
            }
        }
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
                setTag("ProcessingMesh", ItemStack(Items.string).writeToNBT(NBTTagCompound()))
                setTag(
                    "Pending",
                    NBTTagList().apply {
                        appendTag(ItemStack(Items.redstone, 3).writeToNBT(NBTTagCompound()))
                    },
                )
            }
        )
        val saved = NBTTagCompound().also(machine::writeToNBT)
        check(saved.getInteger("Work") == 170)
        check(saved.getCompoundTag("ProcessingInput").getShort("Damage").toInt() == 1)
        check(
            ItemStack.loadItemStackFromNBT(saved.getCompoundTag("ProcessingTool"))?.item ==
                Items.string
        )
        val restored = AutoSieveTile().apply { readFromNBT(saved) }
        check(restored.outputBlocked)
        check(restored.removeContents().single().stackSize == 3) { "Pending output was lost" }
        check(AutoHammerTile().sizeInventory == 11)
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
        val powder = requireNotNull(GameRegistry.findBlock("ooen_materia", "copper_ore_dust"))
        CrucibleInputs.load()
        val melted = CrucibleInputs.output(ItemStack(powder))
        check(melted?.getFluid() == copper && melted.amount == 144)
        check(
            CrucibleInputs.output(ItemStack(Blocks.cobblestone))?.getFluid() == FluidRegistry.LAVA
        )

        setActiveMod(controller, "Thaumcraft")
        val airy = registerBlock("blockAiry")
        CrucibleHeat.load()
        check(CrucibleHeat.rate(airy, 0) == 0)
        check(CrucibleHeat.rate(airy, 1) == 4)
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
        check((0..2).none(stone::hasTileEntity) && stone.hasTileEntity(3))
        val curing =
            HardStoneCuring().apply {
                readFromNBT(NBTTagCompound().apply { setInteger("CuringTicks", 1400) })
            }
        check(NBTTagCompound().also(curing::writeToNBT).getInteger("CuringTicks") == 1400)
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

        for (fluid in listOf(FluidRegistry.WATER, FluidRegistry.LAVA, witchWater)) {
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
