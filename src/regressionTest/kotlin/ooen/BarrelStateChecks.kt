package ooen

import com.gtnewhorizon.gtnhlib.util.data.BlockMeta
import com.gtnewhorizon.gtnhlib.util.data.ImmutableBlockMeta
import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.block.Block
import net.minecraft.enchantment.Enchantment
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.tileentity.TileEntity
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import net.minecraftforge.fluids.IFluidHandler
import ooen.core.VanillaWood
import ooen.fundamentum.*
import ooen.transmutatio.CRUCIBLE_INPUT
import ooen.transmutatio.Crucible
import ooen.transmutatio.CrucibleContents
import ooen.transmutatio.PORCELAIN_CRUCIBLE_CAPACITY
import ooen.transmutatio.SaltBottle
import ooen.vessel.*

internal class FakeVesselWorld : VesselWorld {
    override var isRemote: Boolean = false
    override var isPeaceful: Boolean = false
    override var totalWorldTime: Long = 0L
    override var blockBelow: ImmutableBlockMeta = BlockMeta(Blocks.air, 0)
    var rainAmount: Int = 0
    var nearbyMyceliumCount: Int = 0
    var fluidAboveOutput: Block? = null
    var lastFluidAboveKind: VesselKind? = null
    var seepageDrain: Int = 0
    var mobSpawnResult: Boolean = true
    var tilePresent: Boolean = true
    var mushroomChecks: Int = 0
    val spawnedMobs = mutableListOf<VesselAlchemy.Mob>()
    val spawnedEntityNames = mutableListOf<String>()

    override fun collectRain(tank: IFluidHandler) {
        if (rainAmount > 0) {
            tank.fill(ForgeDirection.UP, FluidStack(FluidRegistry.WATER, rainAmount), true)
        }
    }

    override fun mixFluidAbove(
        kind: VesselKind,
        fluid: Fluid,
    ): Block? {
        lastFluidAboveKind = kind
        return fluidAboveOutput
    }

    override fun nearbyMycelium(): Int = nearbyMyceliumCount

    override fun maybeGrowMushroom() {
        mushroomChecks++
    }

    override fun spawnReactionMobs(mob: VesselAlchemy.Mob) {
        spawnedMobs.add(mob)
    }

    override fun spawnMob(entityName: String): Boolean {
        spawnedEntityNames.add(entityName)
        return mobSpawnResult
    }

    override fun isTilePresent(tile: TileEntity): Boolean = tilePresent

    override fun applySeepage(fluid: FluidStack): Int = minOf(seepageDrain, fluid.amount)
}

internal fun checkBarrelStateAndAlchemy() {
    checkFluidAboveRules()
    checkBarrelAcceptsPartialFluidContract()
    checkBarrelInProcessStateMachine()
    checkWoodenCrucibleInProcessStateMachine()
    checkPorcelainCrucibleInProcessStateMachine()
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
    val world = FakeVesselWorld()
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
    val world = FakeVesselWorld()
    val woodBarrel = CompostBarrel(VanillaWood.OAK)
    val stoneBarrel = CompostBarrel(null)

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

    world.nearbyMyceliumCount = 0
    world.seepageDrain = BUCKET_VOLUME
    brewReloaded.updateEntity()
    check(brewReloaded.state == BarrelState.Empty)
    world.seepageDrain = 0

    val milkFluid = checkNotNull(FluidRegistry.getFluid(MILK_FLUID_NAME))
    val curdler =
        BarrelContents().apply {
            blockType = woodBarrel
            worldAdapter = world
        }
    check(
        curdler.fill(ForgeDirection.UP, FluidStack(milkFluid, BUCKET_VOLUME), true) == BUCKET_VOLUME
    )
    world.blockBelow = BlockMeta(Blocks.mycelium, 0)
    curdler.updateEntity()
    check(curdler.state is BarrelState.Curdling)
    repeat(600) { curdler.updateEntity() }
    check(curdler.state is BarrelState.Solid)
    world.blockBelow = BlockMeta(Blocks.air, 0)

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
    check(summonReloaded.state == BarrelState.Empty && world.spawnedEntityNames.single() == "Blaze")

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

private fun checkWoodenCrucibleInProcessStateMachine() {
    val world = FakeVesselWorld()
    val wooden = Crucible(VanillaWood.OAK)

    // Partial water rejects water reactions; full water reacts via buffered input.
    val reactive =
        CrucibleContents().apply {
            blockType = wooden
            worldAdapter = world
        }
    check(reactive.fill(ForgeDirection.UP, FluidStack(FluidRegistry.WATER, 500), true) == 500)
    check(!reactive.accepts(ItemStack(Items.snowball))) {
        "Partially filled wooden crucible must reject water reactions in accepts()"
    }
    check(reactive.fill(ForgeDirection.UP, FluidStack(FluidRegistry.WATER, 500), true) == 500)
    check(reactive.accepts(ItemStack(Items.snowball)))
    reactive.setInventorySlotContents(CRUCIBLE_INPUT, ItemStack(Items.snowball))
    reactive.updateEntity()
    check(reactive.product?.item === ItemStack(Blocks.ice).item)

    // Rain collection + Witch Water brewing + NBT round-trip without a Forge World.
    val brewer =
        CrucibleContents().apply {
            blockType = wooden
            worldAdapter = world
        }
    world.rainAmount = 20
    brewer.updateEntity()
    check(brewer.fluidAmount == 20 && brewer.fluid === FluidRegistry.WATER)
    world.rainAmount = 0
    check(
        brewer.fill(
            ForgeDirection.UP,
            FluidStack(FluidRegistry.WATER, BUCKET_VOLUME - 20),
            true,
        ) == BUCKET_VOLUME - 20
    )
    world.nearbyMyceliumCount = 10
    brewer.updateEntity()
    check(brewer.witchWaterProgress != null && world.mushroomChecks == 1)
    check(!brewer.canDrain(ForgeDirection.DOWN, FluidRegistry.WATER)) {
        "Brewing wooden crucible must block draining until complete"
    }
    val savedBrew = NBTTagCompound().also(brewer::writeToNBT)
    val reloadedBrew =
        CrucibleContents().apply {
            blockType = wooden
            worldAdapter = world
            readFromNBT(savedBrew)
        }
    check(reloadedBrew.witchWaterProgress != null)
    world.nearbyMyceliumCount = WITCH_WATER_TICKS
    reloadedBrew.updateEntity()
    check(reloadedBrew.fluid?.name == WITCH_WATER_NAME && reloadedBrew.witchWaterProgress == null)
    check(reloadedBrew.canDrain(ForgeDirection.DOWN, reloadedBrew.fluid))

    // Fluid-above mixing in wooden crucible through VesselWorld.
    world.nearbyMyceliumCount = 0
    world.fluidAboveOutput = Blocks.cobblestone
    val mixer =
        CrucibleContents().apply {
            blockType = wooden
            worldAdapter = world
        }
    check(
        mixer.fill(ForgeDirection.UP, FluidStack(FluidRegistry.WATER, BUCKET_VOLUME), true) ==
            BUCKET_VOLUME
    )
    mixer.updateEntity()
    check(world.lastFluidAboveKind == VesselKind.WOODEN_CRUCIBLE)
    check(mixer.product?.item === ItemStack(Blocks.cobblestone).item && mixer.fluidAmount == 0)
    world.fluidAboveOutput = null

    check(vesselContainerRemainder(ItemStack(SaltBottle))?.item === Items.glass_bottle)
    check(vesselContainerRemainder(ItemStack(Items.mushroom_stew))?.item === Items.bowl)
    check(vesselContainerRemainder(ItemStack(Items.milk_bucket))?.item === Items.bucket)
}

private fun checkPorcelainCrucibleInProcessStateMachine() {
    val world = FakeVesselWorld()
    val porcelain = Crucible(null)
    val contents =
        CrucibleContents().apply {
            blockType = porcelain
            worldAdapter = world
        }
    check(contents.addInput(ItemStack(Blocks.cobblestone)))
    check(
        contents.pending == 250 &&
            contents.fluidAmount == 0 &&
            contents.fluid === FluidRegistry.LAVA
    )

    // Cold block below: no melting.
    world.blockBelow = BlockMeta(Blocks.air, 0)
    contents.updateEntity()
    check(contents.pending == 250 && contents.fluidAmount == 0)

    // Lava below + Efficiency + Fire Aspect enchantments accelerate melting.
    world.blockBelow = BlockMeta(Blocks.lava, 0)
    val enchanted =
        ItemStack(porcelain).apply {
            addEnchantment(Enchantment.efficiency, 1)
            addEnchantment(Enchantment.fireAspect, 1)
        }
    contents.applyEnchantments(enchanted, porcelain.vesselEnchantments)
    val expectedRate = (porcelain.rate(world.blockBelow) + 1) * 2
    check(expectedRate > 0)
    contents.updateEntity()
    check(contents.fluidAmount == expectedRate && contents.pending == 250 - expectedRate)

    // NBT preserves molten/pending amounts and enchantments; drain updates tank cleanly.
    val saved = NBTTagCompound().also(contents::writeToNBT)
    val reloaded =
        CrucibleContents().apply {
            blockType = porcelain
            worldAdapter = world
            readFromNBT(saved)
        }
    check(reloaded.fluidAmount == expectedRate && reloaded.pending == 250 - expectedRate)
    check(
        reloaded.level(Enchantment.efficiency) == 1 && reloaded.level(Enchantment.fireAspect) == 1
    )
    check(reloaded.getTankInfo(ForgeDirection.UP).single().capacity == PORCELAIN_CRUCIBLE_CAPACITY)
    val drained = reloaded.drain(ForgeDirection.DOWN, expectedRate, true)
    check(drained?.getFluid() === FluidRegistry.LAVA && drained.amount == expectedRate)
    check(reloaded.fluidAmount == 0)
}
