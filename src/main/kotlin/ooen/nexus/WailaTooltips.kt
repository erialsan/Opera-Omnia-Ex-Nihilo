package ooen.nexus

import cpw.mods.fml.common.Loader
import mcp.mobius.waila.api.IWailaConfigHandler
import mcp.mobius.waila.api.IWailaDataAccessor
import mcp.mobius.waila.api.IWailaDataProvider
import mcp.mobius.waila.api.IWailaRegistrar
import net.minecraft.entity.player.EntityPlayerMP
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.tileentity.TileEntity
import net.minecraft.util.StatCollector
import net.minecraft.world.EnumDifficulty
import net.minecraft.world.World
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import net.minecraftforge.fluids.FluidStack
import ooen.WITCH_WATER_NAME
import ooen.cribrum.Sieve
import ooen.cribrum.SieveMeshData
import ooen.fundamentum.BARREL_INPUT
import ooen.fundamentum.BarrelContents
import ooen.fundamentum.BarrelState
import ooen.fundamentum.COMPOST_CAPACITY
import ooen.fundamentum.CompostBarrel
import ooen.fundamentum.InfestedLeaves
import ooen.fundamentum.extraSummoningFluids
import ooen.industria.AutoMachineBlock
import ooen.industria.AutoMachineTile
import ooen.transmutatio.CRUCIBLE_INPUT
import ooen.transmutatio.Crucible
import ooen.transmutatio.CrucibleContents
import ooen.vita.AnimalBait

// Waila loads this callback through IMC when it is installed.
internal object WailaTooltips : IWailaDataProvider {
    @JvmStatic
    fun register(registrar: IWailaRegistrar) {
        registrar.registerBodyProvider(this, InfestedLeaves::class.java)
        registrar.registerBodyProvider(this, CompostBarrel::class.java)
        registrar.registerBodyProvider(this, Crucible::class.java)
        registrar.registerBodyProvider(this, Sieve::class.java)
        registrar.registerBodyProvider(this, AnimalBait::class.java)
        registrar.registerNBTProvider(this, CompostBarrel::class.java)
        registrar.registerNBTProvider(this, Crucible::class.java)
        registrar.registerNBTProvider(this, Sieve::class.java)
        registrar.registerNBTProvider(this, AnimalBait::class.java)
        if (Loader.isModLoaded("CoFHCore") || Loader.isModLoaded("Botania")) {
            registrar.registerBodyProvider(this, AutoMachineBlock::class.java)
            registrar.registerNBTProvider(this, AutoMachineBlock::class.java)
        }
    }

    override fun getWailaBody(
        stack: ItemStack,
        tooltip: MutableList<String>,
        accessor: IWailaDataAccessor,
        config: IWailaConfigHandler,
    ): MutableList<String> {
        when (val block = accessor.block) {
            is InfestedLeaves -> appendLeavesTooltip(block, accessor, tooltip)
            is CompostBarrel -> appendBarrelTooltip(accessor, tooltip)
            is Crucible -> appendCrucibleTooltip(block, accessor, tooltip)
            is Sieve -> appendSieveTooltip(accessor, tooltip)
            is AnimalBait -> appendBaitTooltip(accessor, tooltip)
            is AutoMachineBlock -> appendMachineTooltip(accessor, tooltip)
        }
        return tooltip
    }

    override fun getWailaStack(
        accessor: IWailaDataAccessor,
        config: IWailaConfigHandler,
    ): ItemStack? = null

    override fun getWailaHead(
        stack: ItemStack,
        tooltip: MutableList<String>,
        accessor: IWailaDataAccessor,
        config: IWailaConfigHandler,
    ): MutableList<String> = tooltip

    override fun getWailaTail(
        stack: ItemStack,
        tooltip: MutableList<String>,
        accessor: IWailaDataAccessor,
        config: IWailaConfigHandler,
    ): MutableList<String> = tooltip

    override fun getNBTData(
        player: EntityPlayerMP,
        tile: TileEntity?,
        tag: NBTTagCompound,
        world: World,
        x: Int,
        y: Int,
        z: Int,
    ): NBTTagCompound {
        val input =
            when (tile) {
                is BarrelContents -> tile.getStackInSlot(BARREL_INPUT)
                is CrucibleContents -> tile.getStackInSlot(CRUCIBLE_INPUT)
                else -> null
            }
        input?.let { tag.setTag("OoenInput", it.writeToNBT(NBTTagCompound())) }
        when (val block = world.getBlock(x, y, z)) {
            is Sieve -> {
                tag.setInteger("OoenProgress", (tile as? SieveMeshData)?.progress ?: 0)
            }

            is AnimalBait -> {
                tag.setString("OoenHabitat", block.habitatStatus(world, x, y, z))
            }

            is AutoMachineBlock -> {
                val machine = tile as? AutoMachineTile<*> ?: return tag
                tag.setInteger("OoenEnergy", machine.getEnergyStored(ForgeDirection.UNKNOWN))
                tag.setString("OoenPowerKey", machine.spec.power.kind.wailaTooltipKey)
                tag.setInteger("OoenMaxEnergy", machine.getMaxEnergyStored(ForgeDirection.UNKNOWN))
                tag.setInteger("OoenProgress", (machine.progress * 100).toInt())
                tag.setBoolean("OoenOutputBlocked", machine.outputBlocked)
            }
        }
        return tag
    }
}

private fun appendLeavesTooltip(
    block: InfestedLeaves,
    accessor: IWailaDataAccessor,
    tooltip: MutableList<String>,
) {
    val pos = accessor.position
    tooltip.add(
        text(
            "ooen.infested_leaves.progress",
            block.progressPercent(accessor.world, pos.blockX, pos.blockY, pos.blockZ),
        )
    )
}

private fun appendBarrelTooltip(
    accessor: IWailaDataAccessor,
    tooltip: MutableList<String>,
) {
    val contents = accessor.tileEntity as? BarrelContents ?: return
    when (val state = contents.state) {
        is BarrelState.Summoning -> {
            if (accessor.world.difficultySetting != EnumDifficulty.PEACEFUL) {
                tooltip.add(text("ooen.barrel.summoning", state.remainingSeconds))
            } else {
                appendBarrelLiquid(accessor, tooltip, state.fluid)
            }
        }

        is BarrelState.Brewing -> tooltip.add(text("ooen.barrel.brewing", state.progress))
        is BarrelState.Solid -> tooltip.add(text("ooen.tooltip.output", state.product.displayName))
        is BarrelState.Liquid -> appendBarrelLiquid(accessor, tooltip, state.fluid)
        is BarrelState.Curdling -> appendBarrelLiquid(accessor, tooltip, state.fluid)
        is BarrelState.Composting -> {
            if (state.fill == COMPOST_CAPACITY) {
                tooltip.add(text("ooen.barrel.working"))
            } else {
                tooltip.add(text("ooen.barrel.fill", state.fill, COMPOST_CAPACITY))
            }
        }

        BarrelState.Empty -> tooltip.add(text("ooen.barrel.fill", 0, COMPOST_CAPACITY))
    }
    bufferedInput(accessor, tooltip)
}

private fun appendBarrelLiquid(
    accessor: IWailaDataAccessor,
    tooltip: MutableList<String>,
    liquid: FluidStack,
) {
    val fluidName = liquid.getFluid().name
    val name =
        if (fluidName == WITCH_WATER_NAME) {
            text("ooen.witch_water")
        } else {
            liquid.localizedName
        }
    tooltip.add(text("ooen.barrel.liquid", name, liquid.amount))
    val summonsMob = fluidName in extraSummoningFluids
    if (
        liquid.amount == BUCKET_VOLUME &&
            accessor.world.difficultySetting == EnumDifficulty.PEACEFUL &&
            summonsMob
    ) {
        tooltip.add(text("ooen.barrel.peaceful"))
    }
}

private fun appendCrucibleTooltip(
    block: Crucible,
    accessor: IWailaDataAccessor,
    tooltip: MutableList<String>,
) {
    val contents = accessor.tileEntity as? CrucibleContents ?: return
    val product = contents.product
    if (product != null) {
        tooltip.add(text("ooen.tooltip.output", product.displayName))
    } else {
        contents.fluid?.let {
            val name = it.getLocalizedName(FluidStack(it, 1))
            tooltip.add(text("ooen.crucible.liquid", name, contents.fluidAmount, block.capacity))
        }
    }
    contents.witchWaterProgress?.let { tooltip.add(text("ooen.barrel.brewing", it)) }
    if (contents.pending > 0) {
        val pos = accessor.position
        val rate = block.rate(accessor.world, pos.blockX, pos.blockY, pos.blockZ)
        tooltip.add(text("ooen.crucible.pending", contents.pending, rate))
    }
    bufferedInput(accessor, tooltip)
}

private fun appendSieveTooltip(
    accessor: IWailaDataAccessor,
    tooltip: MutableList<String>,
) {
    val data = accessor.tileEntity as? SieveMeshData
    val mesh = data?.mesh
    if (mesh == null) {
        tooltip.add(text("ooen.sieve.no_mesh"))
    } else {
        tooltip.add(text("ooen.sieve.mesh", mesh.displayName))
    }
    data?.input?.let {
        tooltip.add(text("ooen.tooltip.input", it.displayName))
        val progress = accessor.nbtData?.getInteger("OoenProgress") ?: data.progress
        tooltip.add(text("ooen.sieve.progress", progress))
    }
}

private fun appendBaitTooltip(
    accessor: IWailaDataAccessor,
    tooltip: MutableList<String>,
) {
    val status = accessor.nbtData?.getString("OoenHabitat").orEmpty()
    if (status.isNotEmpty()) tooltip.add(text("ooen.bait.$status"))
}

private fun appendMachineTooltip(
    accessor: IWailaDataAccessor,
    tooltip: MutableList<String>,
) {
    val tag = accessor.nbtData ?: return
    if (tag.hasKey("OoenEnergy")) {
        val powerKey = tag.getString("OoenPowerKey").ifEmpty { "ooen.machine.energy" }
        tooltip.add(
            text(
                powerKey,
                tag.getInteger("OoenEnergy"),
                tag.getInteger("OoenMaxEnergy"),
            )
        )
        if (tag.getBoolean("OoenOutputBlocked")) {
            tooltip.add(text("ooen.machine.output_blocked"))
        } else {
            tooltip.add(text("ooen.machine.progress", tag.getInteger("OoenProgress")))
        }
    }
}

private fun bufferedInput(
    accessor: IWailaDataAccessor,
    tooltip: MutableList<String>,
) {
    val tag = accessor.nbtData ?: return
    val stack = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("OoenInput")) ?: return
    tooltip.add(text("ooen.tooltip.buffer", stack.displayName, stack.stackSize))
}

private fun text(
    key: String,
    vararg values: Any,
): String = StatCollector.translateToLocalFormatted(key, *values)
