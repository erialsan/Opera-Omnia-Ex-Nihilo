package ooen

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.block.Block
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import ooen.core.*
import ooen.fundamentum.BARREL_INPUT
import ooen.fundamentum.BarrelContents
import ooen.fundamentum.BarrelState
import ooen.fundamentum.BarrelWorld
import ooen.fundamentum.COMPOST_CAPACITY
import ooen.fundamentum.COMPOST_TICKS
import ooen.fundamentum.CompostBarrel
import ooen.fundamentum.MILK_FLUID_NAME
import ooen.fundamentum.SummoningDoll
import ooen.fundamentum.VanillaWood
import ooen.tool.*
import ooen.transmutatio.CRUCIBLE_INPUT
import ooen.transmutatio.Crucible
import ooen.transmutatio.CrucibleContents
import ooen.transmutatio.SaltBottle
import ooen.vessel.*

private class FakeBarrelWorld : BarrelWorld {
    override var isRemote: Boolean = false
    override var isPeaceful: Boolean = false
    var nearbyMyceliumCount: Int = 0
    var myceliumBelow: Boolean = false
    var fluidAboveOutput: Block? = null
    var seepageDrain: Int = 0
    var dollSpawnResult: Boolean = true
    var barrelPresent: Boolean = true
    var mushroomChecks: Int = 0
    val spawnedMobs = mutableListOf<VesselAlchemy.Mob>()
    val spawnedDolls = mutableListOf<SummoningDoll>()

    override fun collectRain(barrel: BarrelContents) {}

    override fun mixFluidAbove(fluid: Fluid): Block? = fluidAboveOutput

    override fun nearbyMycelium(): Int = nearbyMyceliumCount

    override fun maybeGrowMushroom() {
        mushroomChecks++
    }

    override fun isMyceliumBelow(): Boolean = myceliumBelow

    override fun spawnReactionMobs(mob: VesselAlchemy.Mob) {
        spawnedMobs.add(mob)
    }

    override fun spawnDoll(doll: SummoningDoll): Boolean {
        spawnedDolls.add(doll)
        return dollSpawnResult
    }

    override fun isBarrelPresent(barrel: BarrelContents): Boolean = barrelPresent

    override fun applySeepage(fluid: FluidStack): Int = minOf(seepageDrain, fluid.amount)
}

internal fun checkBarrelStateAndAlchemy() {
    checkFluidAboveRules()
    checkBarrelAcceptsPartialFluidContract()
    checkBarrelInProcessStateMachine()
    checkWoodenCrucibleContainerRemainder()
}

private fun checkFluidAboveRules() {
    val water = FluidRegistry.WATER
    val lava = FluidRegistry.LAVA
    val brine = checkNotNull(FluidRegistry.getFluid(BRINE_FLUID_NAME))
    val witchWater = checkNotNull(FluidRegistry.getFluid(WITCH_WATER_NAME))

    val barrelWaterLava = VesselAlchemy.matchFluidAbove(VesselKind.BARREL, water, lava)
    check(barrelWaterLava?.resolveOutput() === Blocks.stone) {
        "Barrel water + lava must produce stone"
    }
    val crucibleWaterLava = VesselAlchemy.matchFluidAbove(VesselKind.WOODEN_CRUCIBLE, water, lava)
    check(crucibleWaterLava?.resolveOutput() === Blocks.cobblestone) {
        "Wooden crucible water + lava must produce cobblestone"
    }
    check(
        VesselAlchemy.matchFluidAbove(VesselKind.BARREL, water, brine)?.resolveOutput() ===
            Blocks.ice
    )
    check(
        VesselAlchemy.matchFluidAbove(VesselKind.BARREL, witchWater, lava)?.resolveOutput() ===
            Blocks.netherrack
    )
}

private fun checkBarrelAcceptsPartialFluidContract() {
    val world = FakeBarrelWorld()
    val barrel =
        BarrelContents().apply {
            blockType = CompostBarrel(VanillaWood.OAK)
            worldAdapter = world
        }
    val doll = SummoningDoll(setOf("water"), "Squid")
    check(barrel.fill(ForgeDirection.UP, FluidStack(FluidRegistry.WATER, 500), true) == 500)
    check(barrel.state is BarrelState.Liquid)
    check(!barrel.accepts(ItemStack(SaltBottle))) {
        "Partially filled barrel must reject reaction items in accepts()"
    }
    check(!barrel.accepts(ItemStack(doll))) {
        "Partially filled barrel must reject summoning dolls in accepts()"
    }

    check(barrel.fill(ForgeDirection.UP, FluidStack(FluidRegistry.WATER, 500), true) == 500)
    check(barrel.accepts(ItemStack(SaltBottle)))
    check(barrel.accepts(ItemStack(doll)))
}

private fun checkBarrelInProcessStateMachine() {
    val world = FakeBarrelWorld()
    val woodBarrel = CompostBarrel(VanillaWood.OAK)
    val stoneBarrel = CompostBarrel(null)

    // 1. Empty -> Composting -> Solid + NBT round-trip
    val compost =
        BarrelContents().apply {
            blockType = woodBarrel
            worldAdapter = world
        }
    check(compost.state == BarrelState.Empty)
    repeat(COMPOST_CAPACITY) { check(compost.process(ItemStack(Blocks.leaves))) }
    val compostingState = compost.state as? BarrelState.Composting
    check(compostingState != null && compostingState.fill == COMPOST_CAPACITY)
    val compostSaved = NBTTagCompound().also(compost::writeToNBT)
    val compostReloaded =
        BarrelContents().apply {
            blockType = woodBarrel
            worldAdapter = world
            readFromNBT(compostSaved)
        }
    check((compostReloaded.state as? BarrelState.Composting)?.fill == COMPOST_CAPACITY)
    repeat(COMPOST_TICKS) { compostReloaded.updateEntity() }
    check(
        (compostReloaded.state as? BarrelState.Solid)?.product?.item === ItemStack(Blocks.dirt).item
    )

    // 2. Water -> Brewing -> Witch Water + mushroom hook + NBT round-trip
    val brewer =
        BarrelContents().apply {
            blockType = woodBarrel
            worldAdapter = world
        }
    check(
        brewer.fill(ForgeDirection.UP, FluidStack(FluidRegistry.WATER, BUCKET_VOLUME), true) ==
            BUCKET_VOLUME
    )
    world.nearbyMyceliumCount = 10
    brewer.updateEntity()
    check(brewer.state is BarrelState.Brewing && world.mushroomChecks == 1)
    val brewSaved = NBTTagCompound().also(brewer::writeToNBT)
    val brewReloaded =
        BarrelContents().apply {
            blockType = woodBarrel
            worldAdapter = world
            readFromNBT(brewSaved)
        }
    check(brewReloaded.state is BarrelState.Brewing)
    world.nearbyMyceliumCount = WITCH_WATER_TICKS
    brewReloaded.updateEntity()
    val brewed = brewReloaded.state as? BarrelState.Liquid
    check(brewed?.fluid?.getFluid()?.name == WITCH_WATER_NAME)

    // 3. Seepage drains tank via BarrelWorld return value
    world.nearbyMyceliumCount = 0
    world.seepageDrain = BUCKET_VOLUME
    brewReloaded.updateEntity()
    check(brewReloaded.state == BarrelState.Empty)
    world.seepageDrain = 0

    // 4. Milk -> Curdling -> Slime
    val milkFluid = checkNotNull(FluidRegistry.getFluid(MILK_FLUID_NAME))
    val curdler =
        BarrelContents().apply {
            blockType = woodBarrel
            worldAdapter = world
        }
    check(
        curdler.fill(ForgeDirection.UP, FluidStack(milkFluid, BUCKET_VOLUME), true) == BUCKET_VOLUME
    )
    world.myceliumBelow = true
    curdler.updateEntity()
    check(curdler.state is BarrelState.Curdling)
    repeat(600) { curdler.updateEntity() }
    check(curdler.state is BarrelState.Solid)
    world.myceliumBelow = false

    // 5. Summoning + peaceful pause + NBT round-trip
    val summoner =
        BarrelContents().apply {
            blockType = stoneBarrel
            worldAdapter = world
        }
    val blazeDoll =
        SummoningDoll(setOf("lava"), "Blaze").also {
            GameRegistry.registerItem(it, "regression_test_blaze_doll")
        }
    check(
        summoner.fill(ForgeDirection.UP, FluidStack(FluidRegistry.LAVA, BUCKET_VOLUME), true) ==
            BUCKET_VOLUME
    )
    check(summoner.process(ItemStack(blazeDoll)))
    check(summoner.state is BarrelState.Summoning)
    val summonSaved = NBTTagCompound().also(summoner::writeToNBT)
    val summonReloaded =
        BarrelContents().apply {
            blockType = stoneBarrel
            worldAdapter = world
            readFromNBT(summonSaved)
        }
    check(summonReloaded.state is BarrelState.Summoning)
    world.isPeaceful = true
    repeat(20) { summonReloaded.updateEntity() }
    check((summonReloaded.state as BarrelState.Summoning).remainingSeconds == 30)
    world.isPeaceful = false
    repeat(30 * 20) { summonReloaded.updateEntity() }
    check(summonReloaded.state == BarrelState.Empty && world.spawnedDolls.single() === blazeDoll)

    // 6. Buffered SaltBottle leaves empty glass bottle extractable from below
    val salter =
        BarrelContents().apply {
            blockType = woodBarrel
            worldAdapter = world
        }
    check(
        salter.fill(ForgeDirection.UP, FluidStack(FluidRegistry.WATER, BUCKET_VOLUME), true) ==
            BUCKET_VOLUME
    )
    salter.setInventorySlotContents(BARREL_INPUT, ItemStack(SaltBottle))
    salter.updateEntity()
    check(salter.liquid?.getFluid()?.name == BRINE_FLUID_NAME)
    val bottle = salter.getStackInSlot(BARREL_INPUT)
    check(bottle?.item === Items.glass_bottle)
    check(salter.canExtractItem(BARREL_INPUT, bottle, ForgeDirection.DOWN.ordinal))
}

private fun checkWoodenCrucibleContainerRemainder() {
    val world = FeatureTestWorld()
    val wooden = Crucible(VanillaWood.OAK)
    val contents =
        CrucibleContents().apply {
            setWorldObj(world)
            blockType = wooden
        }
    check(contents.fill(ForgeDirection.UP, FluidStack(FluidRegistry.WATER, 500), true) == 500)
    check(!contents.accepts(ItemStack(Items.snowball))) {
        "Partially filled wooden crucible must reject water reactions in accepts()"
    }
    check(contents.fill(ForgeDirection.UP, FluidStack(FluidRegistry.WATER, 500), true) == 500)
    check(contents.accepts(ItemStack(Items.snowball)))
    contents.setInventorySlotContents(CRUCIBLE_INPUT, ItemStack(Items.snowball))
    contents.updateEntity()
    check(contents.product?.item === ItemStack(Blocks.ice).item)
    check(vesselContainerRemainder(ItemStack(SaltBottle))?.item === Items.glass_bottle)
    check(vesselContainerRemainder(ItemStack(Items.mushroom_stew))?.item === Items.bowl)
    check(vesselContainerRemainder(ItemStack(Items.milk_bucket))?.item === Items.bucket)
}
