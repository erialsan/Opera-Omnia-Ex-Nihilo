package ooen

import cpw.mods.fml.common.registry.GameRegistry
import cpw.mods.fml.relauncher.Side
import java.util.Random
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.item.crafting.FurnaceRecipes
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.BlockFluidClassic
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidRegistry
import ooen.cribrum.MeshTier
import ooen.cribrum.Sieve
import ooen.cribrum.SieveMeshData
import ooen.fundamentum.Crook
import ooen.fundamentum.VanillaWood
import ooen.fundamentum.registerCreatioCrooks
import ooen.fundamentum.registerCreatioOptionalCrooks
import ooen.industria.rotation.CreatioRotaryMesh
import ooen.industria.rotation.RotaryMachine
import ooen.industria.rotation.RotaryMesh
import ooen.industria.rotation.RotationAxis
import ooen.industria.rotation.registerRotaryMachines
import ooen.industria.rotation.rotaryPower
import ooen.malleus.CrushingRecipes
import ooen.transmutatio.CrucibleHeat

internal fun checkCreatioCrooks() {
    registerCreatioCrooks()
    registerCreatioOptionalCrooks()
    check(GameRegistry.findItem("ooen_fundamentum", "purpur_crook") == null)
    check(GameRegistry.findItem("ooen_fundamentum", "prismarine_crook") == null)
    val raw = checkNotNull(GameRegistry.findItem("ooen_fundamentum", "unfired_clay_crook"))
    val baked = FurnaceRecipes.smelting().getSmeltingResult(ItemStack(raw))
    check(raw !is Crook && baked?.item is Crook && baked.maxDamage == 256)
    for ((id, material) in
        listOf(
            "netherrack" to ItemStack(Blocks.netherrack),
            "blaze" to ItemStack(Items.blaze_rod),
        )) {
        val item = checkNotNull(GameRegistry.findItem("ooen_fundamentum", "${id}_crook"))
        check(item is Crook && item.getIsRepairable(ItemStack(item), material))
    }
}

internal fun checkCreatioOptionalRecipes() {
    registerCreatioOptionalCrooks()
    for (id in listOf("purpur_crook", "prismarine_crook")) {
        check(GameRegistry.findItem("ooen_fundamentum", id) is Crook)
    }
    val concrete = checkNotNull(GameRegistry.findBlock("etfuturum", "concrete"))
    val powder = Item.getItemFromBlock(GameRegistry.findBlock("etfuturum", "concrete_powder"))
    CrushingRecipes.load()
    for (meta in 0..15) {
        val returned =
            checkNotNull(CrushingRecipes.find(concrete, meta, false)).roll(Random(0), 0).single()
        check(returned.item === powder && returned.itemDamage == meta)
        val wool = checkNotNull(CrushingRecipes.find(Blocks.wool, meta, false))
        val drops = wool.roll(Random(0), fortune = 2)
        check(drops.filter { it.item === Items.string }.sumOf { it.stackSize } == 4)
        check(drops.single { it.item === Items.dye }.itemDamage == 15 - meta)
    }
    CrucibleHeat.load()
    val magma = checkNotNull(GameRegistry.findBlock("etfuturum", "magma"))
    check(CrucibleHeat.rate(Blocks.glowstone, 0) == 2 && CrucibleHeat.rate(magma, 0) == 2)
    val hot = Fluid("ooen_regression_hot").setTemperature(1400)
    check(FluidRegistry.registerFluid(hot))
    val fluidBlock = BlockFluidClassic(hot, Material.water)
    check(CrucibleHeat.rate(fluidBlock, 0) == 4)
    check(CrucibleHeat.sources().any { it.first === fluidBlock })
    check(CrucibleHeat.rate(Blocks.water, 0) == 0)
}

internal fun checkRotaryMachines() {
    registerRotaryMachines(Side.SERVER)
    val materials = RotaryMesh.entries.associateWith { CreatioRotaryMesh(it).materials }
    check(materials.getValue(RotaryMesh.WHEEL) == setOf("Cobblestone", "Planks"))
    check(materials.getValue(RotaryMesh.AXLE) == setOf("Cobblestone"))
    check(materials.getValue(RotaryMesh.GRINDER_GEAR) == setOf("Cobblestone"))
    check("Log" in materials.getValue(RotaryMesh.SIFTER_ITEM))
    check(materials.values.flatten().all { it in setOf("Cobblestone", "Planks", "Log") })
    checkRotaryGrinder()
    checkRotarySifter()
}

private fun checkRotaryGrinder() {
    val world = FeatureTestWorld()
    val machine = world.setupRotaryMachine("rotary_grinder")
    machine.setInventorySlotContents(0, ItemStack(Blocks.cobblestone))
    world.runMachine(machine, 0, 80)
    check(machine.getStackInSlot(0) != null && machine.getStackInSlot(1) == null)

    world.setBlock(-1, 64, 2, Blocks.flowing_water)
    world.setBlockMetadataWithNotify(0, 64, 1, RotationAxis.X.ordinal, 3)
    check(world.rotaryPower(0, 64, 0, RotationAxis.Z) == 0)
    world.setBlockMetadataWithNotify(0, 64, 1, RotationAxis.Z.ordinal, 3)
    check(world.rotaryPower(0, 64, 0, RotationAxis.Z) == 1)
    world.setBlock(1, 64, 2, Blocks.water)
    check(world.rotaryPower(0, 64, 0, RotationAxis.Z) == 0)
    world.setBlockToAir(1, 64, 2)

    world.runMachine(machine, 81, 160)
    check(machine.getStackInSlot(0) == null)
    val result = checkNotNull(machine.getStackInSlot(1))
    check(result.item === Item.getItemFromBlock(Blocks.gravel))
    check(machine.canExtractItem(1, result, ForgeDirection.DOWN.ordinal))
}

private fun checkRotarySifter() {
    val world = FeatureTestWorld()
    val machine = world.setupRotaryMachine("rotary_sifter")
    val mesh = checkNotNull(GameRegistry.findItem("ooen_cribrum", "string_mesh"))
    val sieve = Sieve(mesh, VanillaWood.OAK)
    GameRegistry.registerBlock(sieve, "regression_rotary_sieve")
    val raw = checkNotNull(GameRegistry.findBlock("ooen_malleus", "crushed_netherrack"))
    for ((x, z) in listOf(0 to 0, 1 to 0, 0 to -2)) {
        check(world.setBlock(x, 65, z, sieve))
        val data = world.getTileEntity(x, 65, z) as SieveMeshData
        data.installMesh(ItemStack(mesh, 1, MeshTier.STRING.metadata))
    }
    world.setBlock(-1, 64, 2, Blocks.water)
    machine.setInventorySlotContents(0, ItemStack(raw, 2))
    for (slot in 1 until machine.sizeInventory) machine.setInventorySlotContents(
        slot,
        ItemStack(Blocks.stone, 64),
    )
    world.runMachine(machine, 0, 440)
    check(machine.getStackInSlot(0) == null)
    val connected = listOf(0, 1).map { world.getTileEntity(it, 65, 0) as SieveMeshData }
    check(connected.all { it.input == null && it.hasPendingOutput })
    val disconnected = world.getTileEntity(0, 65, -2) as SieveMeshData
    check(disconnected.input == null && !disconnected.hasPendingOutput)
    for (slot in 1 until machine.sizeInventory) machine.setInventorySlotContents(slot, null)
    world.runMachine(machine, 441, 500)
    check(connected.all { !it.hasPendingOutput })
    val apples =
        (1 until machine.sizeInventory)
            .mapNotNull(machine::getStackInSlot)
            .filter { it.item === Items.apple }
            .sumOf { it.stackSize }
    check(apples >= 2)
}

private fun FeatureTestWorld.setupRotaryMachine(id: String): RotaryMachine {
    fun block(name: String): Block = checkNotNull(GameRegistry.findBlock("ooen_industria", name))
    check(setBlock(0, 64, 0, block(id)))
    check(setBlock(0, 64, 1, block("stone_axle")))
    check(setBlock(0, 64, 2, block("waterwheel")))
    return getTileEntity(0, 64, 0) as RotaryMachine
}

private fun FeatureTestWorld.runMachine(machine: RotaryMachine, first: Int, last: Int) {
    for (tick in first..last) {
        func_82738_a(tick.toLong())
        machine.updateEntity()
    }
}
