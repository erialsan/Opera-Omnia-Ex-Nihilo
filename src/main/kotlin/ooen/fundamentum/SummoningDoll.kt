package ooen.fundamentum

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.util.StatCollector

internal class SummoningDoll(
    internal var fluids: Set<String>,
    internal var entityName: String,
    private val enabled: () -> Boolean = { true },
) : Item() {
    fun acceptsFluid(name: String): Boolean = enabled() && name in fluids

    @SideOnly(Side.CLIENT)
    override fun addInformation(
        stack: ItemStack,
        player: EntityPlayer,
        tooltip: MutableList<String>,
        advanced: Boolean,
    ) {
        val key = "$unlocalizedName.desc"
        if (StatCollector.canTranslate(key)) tooltip.add(StatCollector.translateToLocal(key))
    }
}

internal val extraSummoningFluids = mutableSetOf<String>()
