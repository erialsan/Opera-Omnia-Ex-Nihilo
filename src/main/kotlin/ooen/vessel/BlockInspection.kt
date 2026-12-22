package ooen.vessel

import com.gtnewhorizon.gtnhlib.blockpos.BlockPos
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.tileentity.TileEntity
import net.minecraft.util.StatCollector
import net.minecraft.world.World

internal data class BlockInspectionContext(
    val world: World,
    val pos: BlockPos,
    val tile: TileEntity?,
    val nbt: NBTTagCompound? = null,
)

internal interface InspectableBlock {
    fun writeInspectionData(
        context: BlockInspectionContext,
        tag: NBTTagCompound,
    ) {}

    fun appendInspectionTooltip(
        context: BlockInspectionContext,
        tooltip: MutableList<String>,
    )
}

internal fun inspectionText(
    key: String,
    vararg values: Any,
): String = StatCollector.translateToLocalFormatted(key, *values)

internal fun writeBufferedInput(
    tag: NBTTagCompound,
    stack: ItemStack?,
) {
    stack?.let { tag.setTag("OoenInput", it.writeToNBT(NBTTagCompound())) }
}

internal fun appendBufferedInput(
    nbt: NBTTagCompound?,
    tooltip: MutableList<String>,
) {
    val tag = nbt ?: return
    val stack = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("OoenInput")) ?: return
    tooltip.add(inspectionText("ooen.tooltip.buffer", stack.displayName, stack.stackSize))
}
