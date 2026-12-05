package ooen

import cpw.mods.fml.common.registry.GameRegistry
import java.util.Random
import net.minecraft.entity.monster.EntitySlime
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.world.EnumDifficulty
import net.minecraft.world.WorldProviderHell
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import net.minecraftforge.oredict.OreDictionary
import ooen.cribrum.StonePebble
import ooen.cribrum.ThrownPebble
import ooen.fundamentum.BARREL_INPUT
import ooen.fundamentum.BARREL_OUTPUT
import ooen.fundamentum.BarrelContents
import ooen.fundamentum.BarrelReactions
import ooen.fundamentum.CompostBarrel
import ooen.fundamentum.PlantInputs
import ooen.fundamentum.VanillaWood
import ooen.fundamentum.WITCH_WATER_NAME
import ooen.fundamentum.registerMaterialCrooks
import ooen.genesis.FortressChunkProvider
import ooen.genesis.VoidDimensionSettings
import ooen.malleus.CrushingRecipes

internal fun checkLegacyFeatures() {
    checkLegacyTools()
    checkLegacyBarrelRecipes()
    checkFortressMode()
}

private fun checkLegacyTools() {
    registerMaterialCrooks()
    for ((material, durability) in
        mapOf("stone" to 128, "iron" to 256, "gold" to 32, "diamond" to 2048)) {
        check(
            GameRegistry.findItem("ooen_fundamentum", "${material}_crook")?.maxDamage == durability
        )
    }

    val iceShard = GameRegistry.findItem("ooen_malleus", "ice_shard")
    val iceRecipe = checkNotNull(CrushingRecipes.find(Blocks.ice, 0, compressed = false))
    val drops = iceRecipe.roll(Random(0), 0)
    check(drops.single { it.item === iceShard }.stackSize == 3)
    check(drops.any { "shardWater" in OreDictionary.getOreIDs(it).map(OreDictionary::getOreName) })

    val world = FeatureTestWorld()
    val player = processingTestPlayer(world)
    val pebble = StonePebble()
    val stack = ItemStack(pebble, 2)
    pebble.onItemRightClick(stack, world, player)
    check(stack.stackSize == 1 && world.spawned.single() is ThrownPebble)
    player.capabilities.isCreativeMode = true
    pebble.onItemRightClick(stack, world, player)
    check(stack.stackSize == 1 && world.spawned.size == 2)
}

private fun checkLegacyBarrelRecipes() {
    val witchWater = FluidRegistry.getFluid(WITCH_WATER_NAME)
    val inputs =
        listOf(
            ItemStack(Blocks.yellow_flower),
            ItemStack(Blocks.red_flower, 1, 2),
            ItemStack(Blocks.tallgrass, 1, 1),
            ItemStack(Blocks.tallgrass, 1, 2),
            ItemStack(Blocks.red_flower),
            ItemStack(Blocks.red_flower, 1, 3),
        )
    for ((meta, input) in inputs.withIndex()) {
        val recipe = BarrelReactions.find(FluidStack(witchWater, 1000), input)
        val product = recipe?.output(input.itemDamage)
        check(
            product?.item === Item.getItemFromBlock(Blocks.double_plant) &&
                product.itemDamage == meta
        )
    }

    val world = FeatureTestWorld()
    val barrel = CompostBarrel(VanillaWood.OAK)
    GameRegistry.registerBlock(barrel, "regression_legacy_barrel")
    check(world.setBlock(0, 64, 0, barrel))
    val contents = world.getTileEntity(0, 64, 0) as BarrelContents
    val player = processingTestPlayer(world)
    world.difficultySetting = EnumDifficulty.PEACEFUL
    val water = FluidStack(FluidRegistry.WATER, 1000)
    val milk = ItemStack(Items.milk_bucket)
    check(BarrelReactions.find(water, milk, inCrucible = true) == null)
    check(contents.fill(ForgeDirection.UP, water, true) == 1000)
    player.inventory.setInventorySlotContents(0, milk)
    check(barrel.onBlockActivated(world, 0, 64, 0, player, 1, 0.5f, 0.5f, 0.5f))
    check(player.currentEquippedItem?.item === Items.bucket)
    check(contents.liquid == null && contents.product?.item === Items.slime_ball)
    check(world.spawned.none { it is EntitySlime })

    contents.setInventorySlotContents(BARREL_OUTPUT, null)
    check(contents.fill(ForgeDirection.UP, water, true) == 1000)
    world.difficultySetting = EnumDifficulty.NORMAL
    world.rand.setSeed(0)
    contents.setInventorySlotContents(BARREL_INPUT, ItemStack(Items.milk_bucket))
    contents.updateEntity()
    val empty = checkNotNull(contents.getStackInSlot(BARREL_INPUT))
    check(empty.item === Items.bucket)
    check(contents.canExtractItem(BARREL_INPUT, empty, ForgeDirection.DOWN.ordinal))
    check(world.spawned.filterIsInstance<EntitySlime>().size == 1)

    contents.setInventorySlotContents(BARREL_OUTPUT, null)
    val meat = ItemStack(Items.beef)
    check(!PlantInputs.accepts(meat))
    check(contents.process(meat) && contents.compostFill == 2)
}

private fun checkFortressMode() {
    val options = VoidDimensionSettings("regression")
    options.readFromNBT(NBTTagCompound().apply { setBoolean("VoidNether", true) })
    check(options.voidNether && !options.netherFortresses)
    options.readFromNBT(NBTTagCompound().apply { setBoolean("NetherFortresses", true) })
    val tag = NBTTagCompound()
    options.writeToNBT(tag)
    check(tag.getBoolean("NetherFortresses"))

    val world = FeatureTestWorld(WorldProviderHell())
    val provider = FortressChunkProvider(world)
    val empty = provider.provideChunk(0, 0)
    check(empty.getTopFilledSegment() == 0 && empty.getBlock(0, 63, 0) === Blocks.air)
    // Vanilla generates a fortress start at chunk (-22, 9) for this world's seed (0).
    provider.provideChunk(-22, 9)
    provider.populate(provider, -22, 9)
    check(
        (-344..-329).any { x ->
            (152..167).any { z ->
                (48..70).any { y -> world.getBlock(x, y, z) === Blocks.nether_brick }
            }
        }
    )
}
