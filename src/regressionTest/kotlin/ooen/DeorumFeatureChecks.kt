package ooen

import com.mojang.authlib.GameProfile
import cpw.mods.fml.common.registry.GameRegistry
import java.nio.file.Files
import java.util.UUID
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.entity.Entity
import net.minecraft.entity.boss.EntityDragon
import net.minecraft.entity.item.EntityItem
import net.minecraft.entity.passive.EntityCow
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.profiler.Profiler
import net.minecraft.util.ChunkCoordinates
import net.minecraft.util.IChatComponent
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
import net.minecraft.world.storage.MapStorage
import net.minecraft.world.storage.SaveHandler
import net.minecraft.world.storage.SaveHandlerMP
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.event.entity.living.LivingEvent.LivingUpdateEvent
import net.minecraftforge.fluids.FluidContainerRegistry
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import ooen.core.*
import ooen.cribrum.Sieve
import ooen.cribrum.SieveMeshData
import ooen.cribrum.StrainerContents
import ooen.fundamentum.BARREL_INPUT
import ooen.fundamentum.BARREL_OUTPUT
import ooen.fundamentum.BarrelContents
import ooen.fundamentum.BarrelMilking
import ooen.fundamentum.COMPOST_CAPACITY
import ooen.fundamentum.COMPOST_TICKS
import ooen.fundamentum.CompostBarrel
import ooen.fundamentum.MILK_FLUID_NAME
import ooen.fundamentum.VanillaWood
import ooen.genesis.VoidChunkProvider
import ooen.genesis.VoidDimensionSettings
import ooen.tool.*
import ooen.transmutatio.CRUCIBLE_INPUT
import ooen.transmutatio.CRUCIBLE_OUTPUT
import ooen.transmutatio.Crucible
import ooen.transmutatio.CrucibleContents
import ooen.transmutatio.EndCake
import ooen.transmutatio.PorcelainBucket
import ooen.transmutatio.WitchWaterBlock
import ooen.transmutatio.WitchWaterBucket
import ooen.vessel.*
import ooen.vita.WateringCan

internal fun checkDeorumFeatures() {
    val world = FeatureTestWorld()
    checkRainAndContainers(world)
    checkWitchWaterGenerators(world)
    checkDeorumBarrelMixing(FeatureTestWorld())
    checkCompostProgress(FeatureTestWorld())
    checkInterruptedBrewing(FeatureTestWorld())
    checkEndCakeRefill(FeatureTestWorld(WorldProviderEnd()))
    checkBarrelMilking(FeatureTestWorld())
    checkStrainer(FeatureTestWorld())
    checkProcessingActivation(FeatureTestWorld())
    checkWoodenCrucibleRecipes(FeatureTestWorld())
    checkRejectedOutput(FeatureTestWorld())
    checkRejectedRemoval()
    checkBucketPlacement(FeatureTestWorld())
    checkVoidDimensionSettings()
    checkVoidDimensions()
}

private fun checkRejectedRemoval() {
    val barrel = requireNotNull(GameRegistry.findBlock("ooen_transmutatio", "glass_barrel"))
    val crucible = Crucible(VanillaWood.BIRCH)
    GameRegistry.registerBlock(crucible, "regression_recovery_crucible")
    for ((block, slot) in listOf(barrel to BARREL_OUTPUT, crucible to CRUCIBLE_INPUT)) {
        val world = FeatureTestWorld()
        val player = processingTestPlayer(world)
        player.capabilities.isCreativeMode = true
        check(world.setBlock(0, 64, 0, block))
        val contents = world.getTileEntity(0, 64, 0) as ProcessingInventory
        contents.setInventorySlotContents(slot, ItemStack(Items.apple, 2))

        world.rejectDrops = true
        check(!block.removedByPlayer(world, player, 0, 64, 0, false))
        check(world.getBlock(0, 64, 0) === block && world.spawned.isEmpty())
        check(contents.getStackInSlot(slot)?.stackSize == 2)

        world.rejectDrops = false
        check(block.removedByPlayer(world, player, 0, 64, 0, false))
        check(world.getBlock(0, 64, 0) === Blocks.air)
        val recovered = world.spawned.filterIsInstance<EntityItem>().single().entityItem
        check(recovered.item === Items.apple && recovered.stackSize == 2)
    }
}

private fun checkStrainer(world: FeatureTestWorld) {
    val strainer = requireNotNull(GameRegistry.findBlock("ooen_cribrum", "strainer"))
    check(world.setBlock(0, 64, 0, strainer))
    var contents = world.getTileEntity(0, 64, 0) as StrainerContents

    fun tick(seconds: Int) {
        repeat(seconds) {
            world.worldInfo.incrementTotalWorldTime(world.totalWorldTime + 20)
            contents.updateEntity()
        }
    }

    fun catchCount(): Int =
        (0 until contents.sizeInventory).count { contents.getStackInSlot(it) != null }

    tick(300)
    check(catchCount() == 0)
    check(world.setBlock(0, 65, 0, Blocks.flowing_water, 1, 2))
    tick(300)
    check(catchCount() == 0)
    check(world.setBlock(0, 65, 0, Blocks.water))
    tick(299)
    check(catchCount() == 0)

    val saved = NBTTagCompound().also(contents::writeToNBT)
    contents = StrainerContents().apply { readFromNBT(saved) }
    world.setTileEntity(0, 64, 0, contents)
    tick(1)
    check(catchCount() == 1)
    val firstCatch = requireNotNull(contents.getStackInSlot(0))
    val savedCatch =
        StrainerContents().apply { readFromNBT(NBTTagCompound().also(contents::writeToNBT)) }
    check(ItemStack.areItemStacksEqual(firstCatch, savedCatch.getStackInSlot(0)))
    val down = ForgeDirection.DOWN.ordinal
    check(
        0 in contents.getAccessibleSlotsFromSide(down) &&
            contents.canExtractItem(0, firstCatch, down)
    )
    check(!contents.canInsertItem(0, firstCatch, down))

    for (slot in 1 until contents.sizeInventory) {
        contents.setInventorySlotContents(
            slot,
            ItemStack(Items.stick),
        )
    }
    tick(300)
    check(ItemStack.areItemStacksEqual(firstCatch, contents.decrStackSize(0, firstCatch.stackSize)))
    tick(1)
    check(catchCount() == contents.sizeInventory - 1)
    val player = processingTestPlayer(world)
    player.capabilities.isCreativeMode = true
    world.rejectDrops = true
    check(!strainer.removedByPlayer(world, player, 0, 64, 0, false))
    check(catchCount() == contents.sizeInventory - 1 && world.spawned.isEmpty())
    world.rejectDrops = false
    check(strainer.removedByPlayer(world, player, 0, 64, 0, false))
    check(
        world.spawned.filterIsInstance<EntityItem>().sumOf { it.entityItem.stackSize } ==
            contents.sizeInventory - 1
    )
}

private fun checkBarrelMilking(world: World) {
    val barrel = requireNotNull(GameRegistry.findBlock("ooen_transmutatio", "glass_barrel"))
    check(world.setBlock(0, 64, 0, barrel))
    val contents = world.getTileEntity(0, 64, 0) as BarrelContents
    val cow = EntityCow(world)
    val event = LivingUpdateEvent(cow)
    cow.setPosition(0.5, 66.0, 0.5)
    cow.onGround = true
    cow.ticksExisted = 20
    BarrelMilking.collect(event)
    check(contents.liquid == null)

    cow.setPosition(0.5, 65.0, 0.5)
    cow.onGround = false
    BarrelMilking.collect(event)
    check(contents.liquid == null)

    cow.onGround = true
    val water = FluidStack(FluidRegistry.WATER, 500)
    check(contents.fill(ForgeDirection.UP, water, true) == 500)
    BarrelMilking.collect(event)
    check(contents.liquid?.isFluidStackIdentical(water) == true)
    contents.drain(ForgeDirection.UP, 500, true)

    BarrelMilking.collect(event)
    check(contents.liquid?.amount == 10)
    cow.ticksExisted++
    BarrelMilking.collect(event)
    check(contents.liquid?.amount == 10)
    for (tick in 40..2020 step 20) {
        cow.ticksExisted = tick
        BarrelMilking.collect(event)
    }
    val milk = requireNotNull(contents.liquid)
    check(milk.getFluid().name == MILK_FLUID_NAME && milk.amount == 1000)
    val bucket = moveContainerFluid(ItemStack(Items.bucket), contents, ForgeDirection.UP)
    check(bucket?.stack?.item === Items.milk_bucket && contents.liquid == null)
}

private fun checkProcessingActivation(world: World) {
    val barrel = requireNotNull(GameRegistry.findBlock("ooen_transmutatio", "glass_barrel"))
    val crucible = Crucible(VanillaWood.OAK)
    GameRegistry.registerBlock(crucible, "regression_wooden_crucible")
    check(world.setBlock(0, 64, 0, barrel))
    check(world.setBlock(1, 64, 0, crucible))
    val barrelContents = world.getTileEntity(0, 64, 0) as BarrelContents
    val crucibleContents = world.getTileEntity(1, 64, 0) as CrucibleContents
    val player = processingTestPlayer(world)
    val side = ForgeDirection.UP.ordinal

    fun useBarrel() = barrel.onBlockActivated(world, 0, 64, 0, player, side, 0.5f, 0.5f, 0.5f)

    fun useCrucible() = crucible.onBlockActivated(world, 1, 64, 0, player, side, 0.5f, 0.5f, 0.5f)

    val heldSlot = player.inventory.currentItem
    player.inventory.setInventorySlotContents(heldSlot, ItemStack(Items.lava_bucket))
    check(useBarrel())
    check(barrelContents.liquid?.getFluid() === FluidRegistry.LAVA)
    check(player.currentEquippedItem.item === Items.bucket)

    val redstone = ItemStack(Items.redstone, 2)
    player.inventory.setInventorySlotContents(heldSlot, redstone)
    check(useBarrel() && redstone.stackSize == 1)
    check(barrelContents.liquid == null)
    check(barrelContents.product?.item === Item.getItemFromBlock(Blocks.netherrack))

    barrelContents.setInventorySlotContents(BARREL_INPUT, ItemStack(Items.apple))
    player.inventory.setInventorySlotContents(heldSlot, null)
    val outputSlot = heldSlot + 1
    player.inventory.setInventorySlotContents(outputSlot, ItemStack(Blocks.netherrack, 2))
    val container = player.openContainer
    container.detectAndSendChanges()
    val slot = container.getSlotFromInventory(player.inventory, outputSlot).slotNumber
    check(useBarrel())
    check(player.inventory.getStackInSlot(outputSlot)?.stackSize == 3)
    check(container.inventoryItemStacks[slot]?.stackSize == 3) {
        "Barrel pickup must sync the changed slot before the right-click handler suppresses updates"
    }
    check(barrelContents.getStackInSlot(BARREL_OUTPUT) == null)
    check(barrelContents.getStackInSlot(BARREL_INPUT) != null)
    player.inventory.setInventorySlotContents(heldSlot, null)
    player.isSneaking = true
    check(useBarrel() && barrelContents.getStackInSlot(BARREL_INPUT) == null)

    player.inventory.setInventorySlotContents(heldSlot, null)
    crucibleContents.setInventorySlotContents(CRUCIBLE_INPUT, ItemStack(Items.apple))
    player.isSneaking = false
    check(!useCrucible() && crucibleContents.getStackInSlot(CRUCIBLE_INPUT) != null)
    player.isSneaking = true
    check(useCrucible() && crucibleContents.getStackInSlot(CRUCIBLE_INPUT) == null)

    val apple = ItemStack(Items.apple)
    player.capabilities.isCreativeMode = true
    player.inventory.setInventorySlotContents(heldSlot, apple)
    check(useBarrel() && barrelContents.compostFill == 1 && apple.stackSize == 1)
    check(useCrucible() && crucibleContents.pending == 250 && apple.stackSize == 1)
}

private fun checkRejectedOutput(world: FeatureTestWorld) {
    val barrel = requireNotNull(GameRegistry.findBlock("ooen_transmutatio", "glass_barrel"))
    val mesh = requireNotNull(GameRegistry.findItem("ooen_cribrum", "string_mesh"))
    val sieve = Sieve(mesh, VanillaWood.OAK)
    GameRegistry.registerBlock(sieve, "regression_recovery_sieve")
    check(world.setBlock(0, 64, 0, barrel))
    check(world.setBlock(1, 64, 0, sieve))
    val barrelContents = world.getTileEntity(0, 64, 0) as BarrelContents
    val sieveContents = world.getTileEntity(1, 64, 0) as SieveMeshData
    val player = processingTestPlayer(world)
    val side = ForgeDirection.UP.ordinal

    fun useBarrel() = barrel.onBlockActivated(world, 0, 64, 0, player, side, 0.5f, 0.5f, 0.5f)

    fun useSieve() = sieve.onBlockActivated(world, 1, 64, 0, player, side, 0.5f, 0.5f, 0.5f)

    world.rejectDrops = true
    for (slot in player.inventory.mainInventory.indices) {
        player.inventory.setInventorySlotContents(slot, ItemStack(Blocks.stone, 64))
    }
    player.inventory.setInventorySlotContents(1, ItemStack(Items.redstone, 63))
    player.capabilities.isCreativeMode = true
    player.inventory.setInventorySlotContents(0, null)
    barrelContents.setInventorySlotContents(BARREL_OUTPUT, ItemStack(Items.redstone, 3))
    check(useBarrel() && barrelContents.product?.stackSize == 3)
    player.capabilities.isCreativeMode = false
    // With the hotbar filled, just one item fits in the redstone stack.
    player.inventory.setInventorySlotContents(0, ItemStack(Blocks.stone, 64))
    check(barrelContents.collectSlot(BARREL_OUTPUT, player))
    check(player.inventory.getStackInSlot(1)?.stackSize == 64)
    check(barrelContents.product?.stackSize == 2 && world.spawned.isEmpty())

    sieveContents.installMesh(ItemStack(mesh))
    sieveContents.updateInput(ItemStack(Blocks.dirt))
    sieveContents.finishSifting(listOf(ItemStack(Items.apple, 2)))
    check(useSieve() && sieveContents.hasPendingOutput && sieveContents.input == null)
    val saved = NBTTagCompound().also(sieveContents::writeToNBT)
    val reloaded = SieveMeshData().apply { readFromNBT(saved) }
    world.setTileEntity(1, 64, 0, reloaded)
    check(reloaded.hasPendingOutput && reloaded.contents().sumOf { it.stackSize } == 3)
    check(!sieve.removedByPlayer(world, player, 1, 64, 0, true))

    world.rejectDrops = false
    check(useSieve() && !reloaded.hasPendingOutput && reloaded.mesh != null)
    check(world.spawned.filterIsInstance<EntityItem>().single().entityItem.stackSize == 2)
    player.inventory.setInventorySlotContents(0, null)
    player.isSneaking = true
    player.capabilities.isCreativeMode = true
    world.rejectDrops = true
    reloaded.updateInput(ItemStack(Blocks.dirt))
    check(useSieve() && reloaded.hasPendingOutput && reloaded.mesh == null)
    world.rejectDrops = false
    check(useSieve() && reloaded.contents().isEmpty())
    check(world.spawned.filterIsInstance<EntityItem>().size == 3)
}

internal fun processingTestPlayer(world: World): EntityPlayer =
    object : EntityPlayer(world, GameProfile(UUID(0, 1), "ProcessingTest")) {
        override fun addChatMessage(message: IChatComponent) = Unit

        override fun canCommandSenderUseCommand(
            permissionLevel: Int,
            command: String,
        ) = false

        override fun getPlayerCoordinates() = ChunkCoordinates(0, 64, 0)
    }

private fun checkBucketPlacement(world: World) {
    val witch = GameRegistry.findBlock("ooen_transmutatio", "witch_water") as WitchWaterBlock
    val witchBucket = WitchWaterBucket(witch)
    val porcelain = PorcelainBucket(Blocks.flowing_water)
    world.setBlock(0, 63, 0, Blocks.stone)
    world.setBlock(0, 64, 0, Blocks.torch, 5, 3)
    check(world.getBlock(0, 64, 0) === Blocks.torch)
    check(!witchBucket.tryPlaceContainedLiquid(world, 0, 64, 0))
    check(porcelain.tryPlaceContainedLiquid(world, 0, 64, 0))
    check(!porcelain.tryPlaceContainedLiquid(world, 0, 64, 0))
    check(witchBucket.tryPlaceContainedLiquid(world, 0, 64, 0))
    check(!witchBucket.tryPlaceContainedLiquid(world, 0, 64, 0))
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
    check(moveContainerFluid(ItemStack(Items.water_bucket), crucible, side) == null)
    check(crucible.fluidAmount == 20)
    check(moveContainerFluid(ItemStack(Items.lava_bucket), crucible, side) == null)
}

private fun checkWoodenCrucibleRecipes(world: World) {
    val block =
        requireNotNull(GameRegistry.findBlock("ooen_transmutatio", "regression_wooden_crucible"))
    check(world.setBlock(0, 64, 0, block))
    var contents = world.getTileEntity(0, 64, 0) as CrucibleContents
    val up = ForgeDirection.UP
    val down = ForgeDirection.DOWN
    val water = FluidRegistry.WATER
    val dust = ItemStack(requireNotNull(GameRegistry.findBlock("ooen_malleus", "dust")), 2)
    val spores = ItemStack(requireNotNull(GameRegistry.findItem("ooen_cribrum", "mycelium_spores")))
    val clay = Item.getItemFromBlock(Blocks.clay)
    val plant = ItemStack(Items.apple)

    check(contents.getTankInfo(up).single().capacity == 1000)
    check(Crucible(null).capacity == 4000)
    check(!contents.addInput(dust) && !contents.addInput(ItemStack(Items.redstone)))
    repeat(4) { check(contents.addInput(plant)) }
    check(contents.pending == 1000 && !contents.addInput(plant))
    check(contents.fill(up, FluidStack(water, 1000), true) == 0)
    repeat(200) { contents.updateEntity() }
    check(contents.fluidAmount == 1000 && !contents.addInput(ItemStack(Items.redstone)))
    check(contents.canInsertItem(CRUCIBLE_INPUT, dust, up.ordinal))
    contents.setInventorySlotContents(CRUCIBLE_INPUT, dust)
    contents.updateEntity()
    check(contents.fluidAmount == 0 && contents.getStackInSlot(CRUCIBLE_INPUT)?.stackSize == 1)
    check(contents.fill(up, FluidStack(water, 1000), true) == 0)

    fun reload(tag: NBTTagCompound) {
        contents = CrucibleContents().apply { readFromNBT(tag) }
        world.setTileEntity(0, 64, 0, contents)
    }
    reload(NBTTagCompound().also(contents::writeToNBT))
    check(contents.product?.item === clay)
    check(CRUCIBLE_OUTPUT in contents.getAccessibleSlotsFromSide(down.ordinal))
    val product = requireNotNull(contents.product)
    check(contents.canExtractItem(CRUCIBLE_OUTPUT, product, down.ordinal))
    check(contents.decrStackSize(CRUCIBLE_OUTPUT, 1)?.item === clay)
    contents.decrStackSize(CRUCIBLE_INPUT, 1)
    check(contents.fill(up, FluidStack(water, 1250), true) == 1000)
    check(contents.addInput(spores) && contents.fluid?.name == WITCH_WATER_NAME)
    check(!contents.addInput(ItemStack(Blocks.sand)))
    check(contents.drain(up, 1000, true)?.getFluid()?.name == WITCH_WATER_NAME)

    check(contents.fill(up, FluidStack(water, 1000), true) == 1000)
    check(world.setBlock(1, 64, 0, Blocks.mycelium))
    contents.updateEntity()
    check(!contents.canDrain(up, water))
    val brewing = NBTTagCompound().also(contents::writeToNBT)
    brewing.setInteger("WitchWaterTicks", WITCH_WATER_TICKS - 1)
    reload(brewing)
    contents.updateEntity()
    check(contents.drain(up, 1000, true)?.getFluid()?.name == WITCH_WATER_NAME)
    check(world.setBlockToAir(1, 64, 0))

    val legacy =
        NBTTagCompound().apply {
            setString("FluidName", water.name)
            setInteger("FluidAmount", 4000)
        }
    reload(legacy)
    check(contents.drain(up, 3000, true)?.amount == 3000)
    check(contents.fill(up, FluidStack(water, 1), true) == 0)
    check(world.setBlock(0, 65, 0, Blocks.lava))
    contents.updateEntity()
    check(contents.product?.item === Item.getItemFromBlock(Blocks.cobblestone))
}

private fun checkDeorumBarrelMixing(world: World) {
    val barrel = requireNotNull(GameRegistry.findBlock("ooen_transmutatio", "glass_barrel"))
    check(world.setBlock(0, 64, 0, barrel))
    val contents = world.getTileEntity(0, 64, 0) as BarrelContents
    check(contents.fill(ForgeDirection.UP, FluidStack(FluidRegistry.WATER, 1000), true) == 1000)
    check(world.setBlock(0, 65, 0, Blocks.lava))
    contents.updateEntity()
    check(contents.product?.item === Item.getItemFromBlock(Blocks.stone))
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

private fun checkCompostProgress(world: FeatureTestWorld) {
    val barrel = requireNotNull(GameRegistry.findBlock("ooen_transmutatio", "glass_barrel"))
    check(world.setBlock(0, 64, 0, barrel))
    val contents = world.getTileEntity(0, 64, 0) as BarrelContents
    repeat(COMPOST_CAPACITY - 1) { check(contents.process(ItemStack(Blocks.leaves))) }
    contents.updateEntity()
    check(contents.compostProgress == 0)
    check(contents.process(ItemStack(Blocks.leaves)))
    val updatesAtStart = world.blockUpdates
    repeat(COMPOST_TICKS / 2) { contents.updateEntity() }
    check(contents.compostProgress == 50 && contents.product == null)
    check(world.blockUpdates > updatesAtStart)

    val tag = contents.descriptionPacket.func_148857_g()
    val restored = BarrelContents().apply { readFromNBT(tag) }
    world.setTileEntity(0, 64, 0, restored)
    check(restored.compostProgress == 50)
    repeat(COMPOST_TICKS / 2) { restored.updateEntity() }
    check(restored.product?.item === Item.getItemFromBlock(Blocks.dirt))
    check(restored.compostProgress == 0)
}

private fun checkInterruptedBrewing(world: World) {
    val barrel = requireNotNull(GameRegistry.findBlock("ooen_transmutatio", "glass_barrel"))
    check(world.setBlock(0, 64, 0, barrel))
    check(world.setBlock(1, 64, 0, Blocks.mycelium))
    val contents = world.getTileEntity(0, 64, 0) as BarrelContents
    val side = ForgeDirection.UP
    val water = FluidRegistry.WATER
    check(contents.fill(side, FluidStack(water, 1000), true) == 1000)
    contents.updateEntity()
    check(contents.witchWaterProgress != null && !contents.canDrain(side, water))

    val saved = NBTTagCompound().also(contents::writeToNBT)
    val reloaded = BarrelContents().apply { readFromNBT(saved) }
    world.setTileEntity(0, 64, 0, reloaded)
    check(reloaded.witchWaterProgress != null)
    check(world.setBlockToAir(1, 64, 0))
    reloaded.updateEntity()
    check(reloaded.witchWaterProgress == null && reloaded.canDrain(side, water))
    check(reloaded.drain(side, 1000, true)?.amount == 1000 && reloaded.liquid == null)
    reloaded.writeToNBT(saved)
    val stateTag = saved.getCompoundTag("BarrelState")
    check(stateTag.getString("State") == "empty" && !stateTag.hasKey("Liquid"))
}

private fun checkEndCakeRefill(world: FeatureTestWorld) {
    val cake = EndCake(allowEatingWhileFull = true)
    GameRegistry.registerBlock(cake, "regression_end_cake")
    check(!cake.tickRandomly)
    check(world.setBlock(0, 63, 0, Blocks.stone))
    check(world.setBlock(0, 64, 0, cake))
    check(world.scheduledUpdates.none { it.first === cake })
    val player = processingTestPlayer(world)
    player.dimension = 1
    check(cake.onBlockActivated(world, 0, 64, 0, player, 1, 0.5f, 0.5f, 0.5f))
    check(world.getBlockMetadata(0, 64, 0) == 1)
    check(world.scheduledUpdates.last() == (cake to 12_000))

    check(world.setBlockMetadataWithNotify(0, 64, 0, 2, 3))
    world.scheduledUpdates.clear()
    cake.updateTick(world, 0, 64, 0, world.rand)
    check(world.getBlockMetadata(0, 64, 0) == 1)
    check(world.scheduledUpdates.single() == (cake to 12_000))
    world.scheduledUpdates.clear()
    cake.updateTick(world, 0, 64, 0, world.rand)
    check(world.getBlockMetadata(0, 64, 0) == 0 && world.scheduledUpdates.isEmpty())
}

private fun checkVoidDimensionSettings() {
    val directory = Files.createTempDirectory("ooen-genesis-regression").toFile()
    try {
        fun storage(name: String) = MapStorage(SaveHandler(directory, name, false))
        check(VoidDimensionSettings.load(storage("legacy")) == null)
        val newWorld = storage("new")
        VoidDimensionSettings.saveNew(newWorld, voidNether = true, voidEnd = false)
        newWorld.saveAllData()

        val reloaded = requireNotNull(VoidDimensionSettings.load(storage("new")))
        check(reloaded.voidNether && !reloaded.voidEnd)
        check(VoidDimensionSettings.load(storage("legacy")) == null)
    } finally {
        directory.deleteRecursively()
    }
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

internal class FeatureTestWorld(provider: WorldProvider = WorldProviderSurface()) :
    World(
        SaveHandlerMP(),
        "ooen_regression",
        WorldSettings(0, WorldSettings.GameType.SURVIVAL, false, false, WorldType.DEFAULT),
        provider,
        Profiler(),
    ) {
    val spawned = mutableListOf<Entity>()
    val scheduledUpdates = mutableListOf<Pair<Block, Int>>()
    var rejectDrops = false
    var blockUpdates = 0
        private set

    override fun markBlockForUpdate(
        x: Int,
        y: Int,
        z: Int,
    ) {
        blockUpdates++
        super.markBlockForUpdate(x, y, z)
    }

    override fun createChunkProvider(): IChunkProvider =
        object : ChunkProviderFlat(this, seed, false, "2;0x0;1;") {
            private val chunks = mutableMapOf<Pair<Int, Int>, Chunk>()

            override fun provideChunk(
                x: Int,
                z: Int,
            ): Chunk = chunks.getOrPut(x to z) { super.provideChunk(x, z) }
        }

    override fun getEntityByID(id: Int): Entity? = null

    override fun func_152379_p(): Int = 0

    override fun spawnEntityInWorld(entity: Entity): Boolean =
        (!rejectDrops || entity !is EntityItem) && spawned.add(entity)

    override fun scheduleBlockUpdate(
        x: Int,
        y: Int,
        z: Int,
        block: Block,
        delay: Int,
    ) {
        scheduledUpdates.add(block to delay)
    }
}
