package ooen.malleus

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.block.Block
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.oredict.OreDictionary
import ooen.fundamentum.Fundamentum

internal object Sawdust : Item() {
    init {
        setUnlocalizedName("ooen.sawdust")
        setTextureName("ooen_malleus:sawdust")
        setCreativeTab(Fundamentum.creativeTab)
    }

    fun register() {
        GameRegistry.registerItem(this, "sawdust")
        OreDictionary.registerOre("dustWood", this)
        OreDictionary.registerOre("pulpWood", this)
    }

    fun conversionToMekanism() {
        val external = GameRegistry.findItem("Mekanism", "Sawdust") ?: return
        GameRegistry.addShapelessRecipe(ItemStack(external), ItemStack(this))
    }

    fun isLog(
        block: Block,
        metadata: Int?,
    ): Boolean {
        val item = Item.getItemFromBlock(block) ?: return false
        val logs = OreDictionary.getOres("logWood", false)
        val species = metadata?.let(block::damageDropped)
        return logs.any { log ->
            val matchesSpecies =
                species == null ||
                    log.itemDamage == OreDictionary.WILDCARD_VALUE ||
                    log.itemDamage == species
            log.item == item && matchesSpecies
        }
    }
}
