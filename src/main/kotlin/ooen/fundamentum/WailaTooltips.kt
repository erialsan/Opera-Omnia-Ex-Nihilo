package ooen.fundamentum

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
import ooen.cribrum.LOADED
import ooen.cribrum.MESH
import ooen.cribrum.Sieve
import ooen.cribrum.SieveMeshData
import ooen.industria.AutoMachineBlock
import ooen.industria.AutoMachineTile
import ooen.transmutatio.CRUCIBLE_CAPACITY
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
        if (Loader.isModLoaded("CoFHCore")) {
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
        val metadata = accessor.metadata
        when (val block = accessor.block) {
            is InfestedLeaves -> {
                val pos = accessor.position
                tooltip.add(
                    text(
                        "ooen.infested_leaves.progress",
                        block.progressPercent(accessor.world, pos.blockX, pos.blockY, pos.blockZ),
                    )
                )
            }

            is CompostBarrel -> {
                val contents = accessor.tileEntity as? BarrelContents ?: return tooltip
                val liquid = contents.liquid
                val product = contents.product
                val seconds = contents.summonSeconds
                val brewing = contents.witchWaterProgress
                when {
                    seconds != null &&
                        accessor.world.difficultySetting != EnumDifficulty.PEACEFUL -> {
                        tooltip.add(text("ooen.barrel.summoning", seconds))
                    }

                    brewing != null -> {
                        tooltip.add(text("ooen.barrel.brewing", brewing))
                    }

                    product != null -> {
                        tooltip.add(text("ooen.tooltip.output", product.displayName))
                    }

                    liquid != null -> {
                        val fluidName = liquid.getFluid().name
                        val name =
                            if (fluidName == WITCH_WATER_NAME) {
                                text("ooen.witch_water")
                            } else {
                                liquid.localizedName
                            }
                        tooltip.add(text("ooen.barrel.liquid", name, liquid.amount))
                        if (
                            liquid.amount == BUCKET_VOLUME &&
                                accessor.world.difficultySetting == EnumDifficulty.PEACEFUL &&
                                (fluidName in extraSummoningFluids ||
                                    fluidName == WITCH_WATER_NAME ||
                                    fluidName == "lava")
                        ) {
                            tooltip.add(text("ooen.barrel.peaceful"))
                        }
                    }

                    contents.compostFill == COMPOST_CAPACITY -> {
                        tooltip.add(text("ooen.barrel.working"))
                    }

                    else -> {
                        tooltip.add(
                            text("ooen.barrel.fill", contents.compostFill, COMPOST_CAPACITY)
                        )
                    }
                }
                bufferedInput(accessor, tooltip)
            }

            is Crucible -> {
                val contents = accessor.tileEntity as? CrucibleContents ?: return tooltip
                contents.fluid?.let {
                    val name = it.getLocalizedName(FluidStack(it, 1))
                    tooltip.add(
                        text("ooen.crucible.liquid", name, contents.fluidAmount, CRUCIBLE_CAPACITY)
                    )
                }
                if (contents.pending > 0) {
                    val pos = accessor.position
                    val rate = block.rate(accessor.world, pos.blockX, pos.blockY, pos.blockZ)
                    tooltip.add(text("ooen.crucible.pending", contents.pending, rate))
                }
                bufferedInput(accessor, tooltip)
            }

            is Sieve -> {
                val data = accessor.tileEntity as? SieveMeshData
                if (metadata < MESH) {
                    tooltip.add(text("ooen.sieve.no_mesh"))
                } else {
                    tooltip.add(text("ooen.sieve.mesh", block.installedMesh(data).displayName))
                }
                if (metadata >= LOADED) {
                    block.loadedInput(data)?.let {
                        tooltip.add(text("ooen.tooltip.input", it.displayName))
                    }
                    val progress =
                        accessor.nbtData?.getInteger("OoenProgress") ?: data?.progress ?: 0
                    tooltip.add(text("ooen.sieve.progress", progress))
                }
            }

            is AnimalBait -> {
                val status = accessor.nbtData?.getString("OoenHabitat").orEmpty()
                if (status.isNotEmpty()) tooltip.add(text("ooen.bait.$status"))
            }

            is AutoMachineBlock -> {
                val tag = accessor.nbtData ?: return tooltip
                if (tag.hasKey("OoenEnergy")) {
                    tooltip.add(
                        text(
                            "ooen.machine.energy",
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
        }
        return tooltip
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
                tag.setInteger("OoenMaxEnergy", machine.getMaxEnergyStored(ForgeDirection.UNKNOWN))
                tag.setInteger("OoenProgress", (machine.progress * 100).toInt())
                tag.setBoolean("OoenOutputBlocked", machine.outputBlocked)
            }
        }
        return tag
    }
}
