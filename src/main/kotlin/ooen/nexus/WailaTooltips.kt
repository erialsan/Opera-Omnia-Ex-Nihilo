package ooen.nexus

import com.gtnewhorizon.gtnhlib.blockpos.BlockPos
import cpw.mods.fml.common.Loader
import mcp.mobius.waila.api.IWailaConfigHandler
import mcp.mobius.waila.api.IWailaDataAccessor
import mcp.mobius.waila.api.IWailaDataProvider
import mcp.mobius.waila.api.IWailaRegistrar
import net.minecraft.entity.player.EntityPlayerMP
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.tileentity.TileEntity
import net.minecraft.world.World
import ooen.cribrum.Sieve
import ooen.cribrum.Strainer
import ooen.fundamentum.CompostBarrel
import ooen.fundamentum.InfestedLeaves
import ooen.industria.AutoMachineBlock
import ooen.industria.rotation.RotaryBlock
import ooen.transmutatio.Crucible
import ooen.vessel.BlockInspectionContext
import ooen.vessel.InspectableBlock
import ooen.vita.AnimalBait

// Waila loads this callback through IMC when it is installed.
internal object WailaTooltips : IWailaDataProvider {
    @JvmStatic
    fun register(registrar: IWailaRegistrar) {
        registrar.registerBodyProvider(this, InfestedLeaves::class.java)
        for (blockClass in
            listOf(
                CompostBarrel::class.java,
                Crucible::class.java,
                Sieve::class.java,
                Strainer::class.java,
                RotaryBlock::class.java,
                AnimalBait::class.java,
            )) {
            registrar.registerBodyProvider(this, blockClass)
            registrar.registerNBTProvider(this, blockClass)
        }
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
        val inspectable = accessor.block as? InspectableBlock ?: return tooltip
        val pos = accessor.position
        val context =
            BlockInspectionContext(
                accessor.world,
                BlockPos(pos.blockX, pos.blockY, pos.blockZ),
                accessor.tileEntity,
                accessor.nbtData,
            )
        inspectable.appendInspectionTooltip(context, tooltip)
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
        val inspectable = world.getBlock(x, y, z) as? InspectableBlock ?: return tag
        inspectable.writeInspectionData(
            BlockInspectionContext(world, BlockPos(x, y, z), tile),
            tag,
        )
        return tag
    }
}
