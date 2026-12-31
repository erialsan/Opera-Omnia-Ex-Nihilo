package ooen.nexus

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.entity.Entity
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemStack
import net.minecraft.world.World
import net.minecraftforge.oredict.OreDictionary
import net.minecraftforge.oredict.ShapedOreRecipe
import ooen.core.data.DataDirectory
import ooen.core.data.StreamingJson
import ooen.core.data.StreamingJson.nextIntExact
import ooen.fundamentum.Crook
import ooen.fundamentum.Fundamentum
import ooen.malleus.Hammer
import vazkii.botania.api.mana.IManaUsingItem
import vazkii.botania.api.mana.ManaItemHandler

internal fun registerBotaniaTools() {
    StreamingJson.forEachObjectInArray(
        DataDirectory.bundledResource("/ooen/nexus/botania_tools.json"),
        strictOverride = true,
    ) { _, reader ->
        var id: String? = null
        var rod: String? = null
        var durability = 0
        var mana = 0
        var head: String? = null
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "id" -> id = reader.nextString()
                "rod" -> rod = reader.nextString()
                "durability" -> durability = reader.nextIntExact()
                "mana" -> mana = reader.nextIntExact()
                "head" -> head = reader.nextString()
                else -> reader.skipValue()
            }
        }
        val toolId = requireNotNull(id) { "Missing field: id" }
        val rodOre = requireNotNull(rod) { "Missing field: rod" }
        if (OreDictionary.getOres(rodOre, false).isEmpty()) return@forEachObjectInArray
        if (head == null) {
            val crook = BotaniaCrook(toolId, durability, mana)
            GameRegistry.registerItem(crook, toolId)
            GameRegistry.addRecipe(ShapedOreRecipe(ItemStack(crook), "RR", " R", " R", 'R', rodOre))
        } else if (OreDictionary.getOres(head, false).isNotEmpty()) {
            registerBotaniaHammers(toolId, durability, mana, head, rodOre)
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
