package ooen.nexus

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.entity.Entity
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemStack
import net.minecraft.world.World
import net.minecraftforge.oredict.OreDictionary
import net.minecraftforge.oredict.ShapedOreRecipe
import ooen.core.BundledJson
import ooen.fundamentum.Crook
import ooen.fundamentum.Fundamentum
import ooen.malleus.Hammer
import vazkii.botania.api.mana.IManaUsingItem
import vazkii.botania.api.mana.ManaItemHandler

internal fun registerBotaniaTools() {
    for (element in BundledJson.readArray("/ooen/nexus/botania_tools.json")) {
        val row = element.asJsonObject
        val id = row.get("id").asString
        val rod = row.get("rod").asString
        if (OreDictionary.getOres(rod, false).isEmpty()) continue
        val durability = row.get("durability").asInt
        val mana = row.get("mana").asInt
        val head = row.get("head")?.asString
        if (head == null) {
            val crook = BotaniaCrook(id, durability, mana)
            GameRegistry.registerItem(crook, id)
            GameRegistry.addRecipe(ShapedOreRecipe(ItemStack(crook), "RR", " R", " R", 'R', rod))
        } else if (OreDictionary.getOres(head, false).isNotEmpty()) {
            registerBotaniaHammers(id, durability, mana, head, rod)
        }
    }
}

private fun registerBotaniaHammers(
    id: String,
    durability: Int,
    mana: Int,
    head: String,
    rod: String,
) {
    val hammer = BotaniaHammer(id, durability, mana, compressed = false)
    val compressed = BotaniaHammer(id, durability, mana + 20, compressed = true)
    GameRegistry.registerItem(hammer, hammer.registryId)
    GameRegistry.registerItem(compressed, compressed.registryId)
    GameRegistry.addRecipe(
        ShapedOreRecipe(ItemStack(hammer), " M ", " RM", "R  ", 'M', head, 'R', rod)
            .setMirrored(false)
    )
    GameRegistry.addShapedRecipe(ItemStack(compressed), "HHH", "HHH", "HHH", 'H', hammer)
}

private class BotaniaHammer(
    id: String,
    durability: Int,
    private val mana: Int,
    compressed: Boolean,
) : Hammer(id, durability, compressed), IManaUsingItem {
    init {
        setTextureName("ooen_malleus:diamond_hammer")
        setCreativeTab(Fundamentum.creativeTab)
    }

    override fun usesMana(stack: ItemStack): Boolean = true

    override fun onUpdate(
        stack: ItemStack,
        world: World,
        entity: Entity,
        slot: Int,
        held: Boolean,
    ) = repairWithMana(stack, world, entity, mana)
}

private class BotaniaCrook(
    id: String,
    durability: Int,
    private val mana: Int,
) : Crook(durability), IManaUsingItem {
    init {
        setUnlocalizedName("ooen.$id")
        setTextureName("ooen_fundamentum:crook_wood")
        setCreativeTab(Fundamentum.creativeTab)
    }

    override fun usesMana(stack: ItemStack): Boolean = true

    override fun onUpdate(
        stack: ItemStack,
        world: World,
        entity: Entity,
        slot: Int,
        held: Boolean,
    ) = repairWithMana(stack, world, entity, mana)
}

private fun repairWithMana(
    stack: ItemStack,
    world: World,
    entity: Entity,
    mana: Int,
) {
    if (world.isRemote || entity !is EntityPlayer || stack.itemDamage == 0) return
    if (ManaItemHandler.requestManaExactForTool(stack, entity, mana, true)) {
        stack.itemDamage--
        entity.inventory.markDirty()
    }
}
