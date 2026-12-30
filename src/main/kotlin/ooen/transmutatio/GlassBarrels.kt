package ooen.transmutatio

import com.gtnewhorizon.gtnhlib.api.blockstate.IBlockWithProperties
import com.gtnewhorizon.gtnhlib.api.blockstate.MetaProperty
import com.gtnewhorizon.gtnhlib.api.blockstate.PropertyDefinition
import com.gtnewhorizon.gtnhlib.blockstate.properties.IntegerBlockProperty
import com.gtnewhorizon.gtnhlib.blockstate.registry.BlockPropertyRegistry
import com.gtnewhorizon.gtnhlib.util.data.BlockMeta
import cpw.mods.fml.common.eventhandler.SubscribeEvent
import cpw.mods.fml.common.gameevent.PlayerEvent
import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.block.Block
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import ooen.core.OoenAchievement
import ooen.core.OoenAchievements
import ooen.fundamentum.BarrelMaterial
import ooen.fundamentum.CompostBarrel
import ooen.fundamentum.Fundamentum
import ooen.vessel.VesselItem

internal enum class StainedGlassColor {
    WHITE,
    ORANGE,
    MAGENTA,
    LIGHT_BLUE,
    YELLOW,
    LIME,
    PINK,
    GRAY,
    SILVER,
    CYAN,
    PURPLE,
    BLUE,
    BROWN,
    GREEN,
    RED,
    BLACK,
}

internal val STAINED_GLASS_COLORS = StainedGlassColor.entries.map { it.name.lowercase() }

@Suppress(
    "SpreadOperator"
) // One-time startup registration; GTNHLib MetaProperty.ofEnum takes varargs.
internal val STAINED_GLASS_COLOR: MetaProperty<StainedGlassColor> =
    MetaProperty.ofEnum(
        "color",
        MetaProperty.bits(0, 3),
        *StainedGlassColor.entries.toTypedArray(),
    )

internal fun registerGlassBarrels() {
    val glass = glassBarrel("glass_barrel", Blocks.glass)
    GameRegistry.registerBlock(glass, VesselItem::class.java, "glass_barrel")

    val stained = StainedGlassBarrel().setCreativeTab(Fundamentum.creativeTab)
    GameRegistry.registerBlock(stained, VesselItem::class.java, "stained_glass_barrel")
    // GTNHLib 0.12.26 ModelRegistry/StateModelMap still reads legacy BlockPropertyRegistry
    // states for JSON blockstate variant selection (color=...).
    registerLegacyStainedGlassColor(stained)
}

@Suppress("DEPRECATION")
private fun registerLegacyStainedGlassColor(stained: Block) {
    BlockPropertyRegistry.registerBlockItemProperty(
        stained,
        IntegerBlockProperty.meta("color").map(STAINED_GLASS_COLORS),
    )
}

internal class StainedGlassBarrel :
    CompostBarrel(
        null,
        "stained_glass_barrel",
        BlockMeta(Blocks.stained_glass, 0),
        kind = BarrelMaterial.GLASS,
    ),
    IBlockWithProperties {
    override fun defineProperties(builder: PropertyDefinition.Builder) {
        builder.add(STAINED_GLASS_COLOR)
        builder.addItemReader { stack, state ->
            val color =
                StainedGlassColor.entries.getOrNull(stack.itemDamage) ?: return@addItemReader state
            state.with(STAINED_GLASS_COLOR, color)
        }
    }
}

private fun glassBarrel(
    id: String,
    glass: Block,
): Block =
    CompostBarrel(null, id, BlockMeta(glass, 0), kind = BarrelMaterial.GLASS)
        .setCreativeTab(Fundamentum.creativeTab)

private const val GLASS_BARREL_PROGRESS_TAG = "ooen:glass_barrels_collected"
private const val CLEAR_GLASS_BARREL_BIT = 1 shl 16
internal const val ALL_GLASS_BARRELS_MASK = (1 shl 17) - 1

internal fun glassBarrelBit(stack: ItemStack?): Int {
    val item = stack?.item ?: return 0
    val clear =
        GameRegistry.findBlock("ooen_transmutatio", "glass_barrel")?.let(Item::getItemFromBlock)
    val stained =
        GameRegistry.findBlock("ooen_transmutatio", "stained_glass_barrel")
            ?.let(Item::getItemFromBlock)
    return when (item) {
        clear -> CLEAR_GLASS_BARREL_BIT
        stained -> if (stack.itemDamage in 0..15) 1 shl stack.itemDamage else 0
        else -> 0
    }
}

internal object GlassBarrelAchievementEvents {
    @SubscribeEvent
    fun onItemCrafted(event: PlayerEvent.ItemCraftedEvent) {
        recordIfGlassBarrel(event.player, event.crafting)
    }

    @SubscribeEvent
    fun onItemPickup(event: PlayerEvent.ItemPickupEvent) {
        recordIfGlassBarrel(event.player, event.pickedUp?.entityItem)
    }

    private fun recordIfGlassBarrel(
        player: EntityPlayer?,
        stack: ItemStack?,
    ) {
        if (player == null || player.worldObj?.isRemote != false) return
        val extraBit = glassBarrelBit(stack)
        if (extraBit == 0) return
        var mask = extraBit
        for (carried in player.inventory.mainInventory) {
            mask = mask or glassBarrelBit(carried)
        }
        val persisted = player.entityData.getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG)
        val combined = persisted.getInteger(GLASS_BARREL_PROGRESS_TAG) or mask
        persisted.setInteger(GLASS_BARREL_PROGRESS_TAG, combined)
        player.entityData.setTag(EntityPlayer.PERSISTED_NBT_TAG, persisted)
        if ((combined and ALL_GLASS_BARRELS_MASK) == ALL_GLASS_BARRELS_MASK) {
            OoenAchievements.grant(player, OoenAchievement.GLASS_BARREL_COMPLETE)
        }
    }
}
