package ooen

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.block.material.Material
import net.minecraft.entity.Entity
import net.minecraft.entity.boss.EntityDragon
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.profiler.Profiler
import net.minecraft.world.World
import net.minecraft.world.WorldProvider
import net.minecraft.world.WorldProviderEnd
import net.minecraft.world.WorldProviderSurface
import net.minecraft.world.WorldSettings
import net.minecraft.world.WorldType
import net.minecraft.world.biome.BiomeGenBase
import net.minecraft.world.chunk.Chunk
import net.minecraft.world.chunk.IChunkProvider
import net.minecraft.world.gen.ChunkProviderFlat
import net.minecraft.world.storage.SaveHandlerMP
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.FluidContainerRegistry
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import ooen.fundamentum.BarrelContents
import ooen.fundamentum.CompostBarrel
import ooen.fundamentum.VanillaWood
import ooen.genesis.VoidChunkProvider
import ooen.transmutatio.Crucible
import ooen.transmutatio.CrucibleContents
import ooen.vita.WateringCan

internal fun checkDeorumFeatures() {
    val world = FeatureTestWorld()
    checkRainAndContainers(world)
    checkWitchWaterGenerators(world)
    checkVoidDimensions()
}

private fun checkRainAndContainers(world: World) {
    val barrel =
        BarrelContents().apply {
            setWorldObj(world)
            blockType = CompostBarrel(VanillaWood.OAK)
            yCoord = 64
        }
    val crucible =
        CrucibleContents().apply {
            setWorldObj(world)
            blockType = Crucible(VanillaWood.OAK)
            xCoord = 3
            yCoord = 64
        }
    world.setRainStrength(1f)
    barrel.updateEntity()
    crucible.updateEntity()
    check(barrel.liquid?.amount == 20 && crucible.fluidAmount == 20)
    world.setBlock(0, 66, 0, Blocks.stone)
    barrel.updateEntity()
    check(barrel.liquid?.amount == 20)

    val side = ForgeDirection.UP
    val water = FluidRegistry.WATER
    val bottles = ItemStack(Items.potionitem, 2)
    val empties = moveContainerFluid(bottles, barrel, side)
    check(empties?.stack?.item === Items.glass_bottle && empties.intoTank && bottles.stackSize == 2)
    check(barrel.liquid?.amount == 270)
    check(moveContainerFluid(ItemStack(Items.bucket), barrel, side) == null)
    val filledBottle = moveContainerFluid(ItemStack(Items.glass_bottle), barrel, side)
    check(filledBottle?.stack?.item === Items.potionitem && !filledBottle.intoTank)
    check(barrel.liquid?.amount == 20)

    val cell = Item().setUnlocalizedName("fixture.cell")
    val empty = ItemStack(cell, 1, 0)
    val full = ItemStack(cell, 1, 1)
    check(FluidContainerRegistry.registerFluidContainer(FluidStack(water, 500), full, empty))
    check(moveContainerFluid(full, barrel, side)?.stack?.isItemEqual(empty) == true)
    check(barrel.liquid?.amount == 520)
    check(moveContainerFluid(empty, barrel, side)?.stack?.isItemEqual(full) == true)
    check(barrel.liquid?.amount == 20)

    val capacities = listOf(1000, 2000, 4000, 8000, 16000, 32000, 64000)
    check(ToolTier.entries.map { WateringCan(it).getCapacity(null) } == capacities)
    val can = WateringCan(ToolTier.GOLD)
    val canStack = ItemStack(can)
    check(can.fill(canStack, FluidStack(water, 1500), true) == 1500)
    val remainder = requireNotNull(moveContainerFluid(canStack, barrel, side)).stack
    check(can.getFluid(canStack)?.amount == 1500 && can.getFluid(remainder)?.amount == 520)
    check(barrel.liquid?.amount == 1000)
    val filledCan = requireNotNull(moveContainerFluid(ItemStack(can), barrel, side)).stack
    check(can.getFluid(filledCan)?.amount == 1000 && barrel.liquid == null)
    check(
        moveContainerFluid(ItemStack(Items.water_bucket), crucible, side)?.stack?.item ===
            Items.bucket
    )
    check(crucible.fluidAmount == 1020)
    check(moveContainerFluid(ItemStack(Items.lava_bucket), crucible, side) == null)
}

private fun checkWitchWaterGenerators(world: World) {
    val witch = requireNotNull(GameRegistry.findBlock("ooen_transmutatio", "witch_water"))
    world.setBlock(8, 64, 0, witch, 0, 3)
    world.setBlock(9, 64, 0, Blocks.flowing_lava, 2, 3)
    check(world.getBlock(9, 64, 0) === Blocks.netherrack)
    world.setBlock(8, 65, 0, Blocks.lava, 0, 3)
    check(world.getBlock(8, 65, 0) === Blocks.obsidian)
    world.setBlock(8, 64, 1, Blocks.water)
    check(world.getBlock(8, 64, 0) === witch)
    world.setBlock(9, 64, 1, witch, 1, 3)
    check(world.getBlock(9, 64, 1) === Blocks.dirt)
    check(
        world.getBlock(8, 64, 1).material === Material.water &&
            world.getBlockMetadata(8, 64, 1) == 0
    )
}

private fun checkVoidDimensions() {
    val overworld = FeatureTestWorld()
    val nether = VoidChunkProvider(overworld, BiomeGenBase.hell)
    val empty = nether.provideChunk(0, 0)
    check(empty.isTerrainPopulated && empty.getBlock(0, 63, 0) === Blocks.air)

    val world = FeatureTestWorld(WorldProviderEnd())
    val end = VoidChunkProvider(world, BiomeGenBase.sky, dragonArena = true)
    val arena = end.provideChunk(0, 0)
    check(!arena.isTerrainPopulated && arena.getBlock(0, 63, 0) === Blocks.end_stone)
    check(end.provideChunk(1, 0).getBlock(0, 63, 0) === Blocks.air)
    end.populate(end, 1, 0)
    end.populate(end, 0, 0)
    check(world.spawned.single() is EntityDragon)
}

private class FeatureTestWorld(provider: WorldProvider = WorldProviderSurface()) :
    World(
        SaveHandlerMP(),
        "ooen_regression",
        WorldSettings(0, WorldSettings.GameType.SURVIVAL, false, false, WorldType.DEFAULT),
        provider,
        Profiler(),
    ) {
    val spawned = mutableListOf<Entity>()

    override fun createChunkProvider(): IChunkProvider =
        object : ChunkProviderFlat(this, seed, false, "2;0x0;1;") {
            private val chunks = mutableMapOf<Pair<Int, Int>, Chunk>()

            override fun provideChunk(x: Int, z: Int): Chunk =
                chunks.getOrPut(x to z) { super.provideChunk(x, z) }
        }

    override fun getEntityByID(id: Int): Entity? = null

    override fun func_152379_p(): Int = 0

    override fun spawnEntityInWorld(entity: Entity): Boolean = spawned.add(entity)
}
