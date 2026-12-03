package ooen.fundamentum

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.util.StatCollector

internal const val WITCH_WATER_NAME = "witch_water"

internal class SummoningDoll(
    private val fluids: Set<String>,
    val entityName: String,
) : Item() {
    fun acceptsFluid(name: String): Boolean = name in fluids

    @SideOnly(Side.CLIENT)
    override fun addInformation(
        stack: ItemStack,
        player: EntityPlayer,
        tooltip: MutableList<String>,
        advanced: Boolean,
    ) {
        tooltip.add(StatCollector.translateToLocal("$unlocalizedName.desc"))
    }
}

internal val extraSummoningFluids = mutableSetOf<String>()
