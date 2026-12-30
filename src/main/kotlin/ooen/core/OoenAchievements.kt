package ooen.core

import cpw.mods.fml.common.registry.GameRegistry
import java.util.EnumMap
import net.minecraft.enchantment.Enchantment
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.stats.Achievement
import net.minecraftforge.common.AchievementPage
import net.minecraftforge.common.util.FakePlayer

private const val ROW_HIGH = -4
private const val ROW_TOP = -2
private const val ROW_MAIN = 0
private const val ROW_BOTTOM = 2
private const val ROW_DEEP = 4
private const val ROW_LOW = 6
private const val COL_INDEPENDENT = -4
private const val COL_LEFT = -2
private const val COL_START = 0
private const val COL_EARLY = 2
private const val COL_SIEVE = 4
private const val COL_MID = 6
private const val COL_DUST = 8
private const val COL_CRUCIBLE = 10
private const val COL_DOLL = 12
private const val COL_END = 14

private const val MESH_META_STRING = 0
private const val MESH_META_FLINT = 1
private const val MESH_META_IRON = 2
private const val MESH_META_GOLD = 3
private const val MESH_META_DIAMOND = 4
private const val MESH_META_EMERALD = 5
private const val SKULL_META_ZOMBIE = 2
private const val STAINED_GLASS_MAGENTA = 2

internal data class AchievementPos(val column: Int, val row: Int)

internal data class AchievementIcon(
    val modId: String,
    val name: String,
    val meta: Int = 0,
    val enchanted: Boolean = false,
)

internal enum class OoenAchievement(
    val id: String,
    val pos: AchievementPos,
    val parent: OoenAchievement?,
    val icon: AchievementIcon,
    val hidden: Boolean = false,
    val special: Boolean = false,
) {
    EX_NIHILO(
        id = "ex_nihilo",
        pos = AchievementPos(COL_INDEPENDENT, ROW_TOP),
        parent = null,
        icon = AchievementIcon("minecraft", "sapling"),
        hidden = true,
    ),
    FORGIVING_VOID(
        id = "forgiving_void",
        pos = AchievementPos(COL_INDEPENDENT, ROW_MAIN),
        parent = null,
        icon = AchievementIcon("minecraft", "feather"),
        hidden = true,
        special = true,
    ),
    COMPRESSED_MOB(
        id = "compressed_mob",
        pos = AchievementPos(COL_INDEPENDENT, ROW_BOTTOM),
        parent = null,
        icon = AchievementIcon("minecraft", "skull", SKULL_META_ZOMBIE),
    ),
    CHICKEN_STICK(
        id = "chicken_stick",
        pos = AchievementPos(COL_INDEPENDENT, ROW_DEEP),
        parent = null,
        icon = AchievementIcon("ooen_malleus", "chicken_stick"),
    ),
    CROOK(
        id = "crook",
        pos = AchievementPos(COL_START, ROW_MAIN),
        parent = null,
        icon = AchievementIcon("ooen_fundamentum", "crook"),
    ),
    COOKED_SILKWORM(
        id = "cooked_silkworm",
        pos = AchievementPos(COL_LEFT, ROW_MAIN),
        parent = CROOK,
        icon = AchievementIcon("ooen_fundamentum", "cooked_silkworm"),
    ),
    COMPOST_BARREL(
        id = "compost_barrel",
        pos = AchievementPos(COL_START, ROW_TOP),
        parent = CROOK,
        icon = AchievementIcon("ooen_fundamentum", "barrel"),
    ),
    GLASS_BARREL_COMPLETE(
        id = "glass_barrel_complete",
        pos = AchievementPos(COL_LEFT, ROW_TOP),
        parent = COMPOST_BARREL,
        icon = AchievementIcon("ooen_transmutatio", "stained_glass_barrel", STAINED_GLASS_MAGENTA),
        special = true,
    ),
    EMERALD_WATERING_CAN(
        id = "emerald_watering_can",
        pos = AchievementPos(COL_START, ROW_HIGH),
        parent = COMPOST_BARREL,
        icon = AchievementIcon("ooen_vita", "emerald_watering_can"),
        special = true,
    ),
    SLIME_BARREL(
        id = "slime_barrel",
        pos = AchievementPos(COL_EARLY, ROW_TOP),
        parent = COMPOST_BARREL,
        icon = AchievementIcon("minecraft", "slime_ball"),
    ),
    WOODEN_CRUCIBLE(
        id = "wooden_crucible",
        pos = AchievementPos(COL_START, ROW_BOTTOM),
        parent = CROOK,
        icon = AchievementIcon("ooen_transmutatio", "wooden_crucible"),
    ),
    WATERWHEEL(
        id = "waterwheel",
        pos = AchievementPos(COL_START, ROW_DEEP),
        parent = WOODEN_CRUCIBLE,
        icon = AchievementIcon("ooen_industria", "waterwheel"),
    ),
    ROTARY_MACHINE(
        id = "rotary_machine",
        pos = AchievementPos(COL_START, ROW_LOW),
        parent = WATERWHEEL,
        icon = AchievementIcon("ooen_industria", "rotary_grinder"),
    ),
    WITCH_WATER(
        id = "witch_water",
        pos = AchievementPos(COL_EARLY, ROW_BOTTOM),
        parent = WOODEN_CRUCIBLE,
        icon = AchievementIcon("ooen_transmutatio", "witch_water_bucket"),
    ),
    WITCH_WATER_TRANSFORM(
        id = "witch_water_transform",
        pos = AchievementPos(COL_EARLY, ROW_DEEP),
        parent = WITCH_WATER,
        icon = AchievementIcon("minecraft", "soul_sand"),
    ),
    INFESTED_LEAVES(
        id = "infested_leaves",
        pos = AchievementPos(COL_EARLY, ROW_MAIN),
        parent = CROOK,
        icon = AchievementIcon("ooen_fundamentum", "silkworm"),
    ),
    SIEVE(
        id = "sieve",
        pos = AchievementPos(COL_SIEVE, ROW_MAIN),
        parent = INFESTED_LEAVES,
        icon = AchievementIcon("ooen_cribrum", "sieve"),
    ),
    COMPRESSED_SIEVE(
        id = "compressed_sieve",
        pos = AchievementPos(COL_SIEVE, ROW_BOTTOM),
        parent = SIEVE,
        icon = AchievementIcon("ooen_compressio", "compressed_sieve"),
    ),
    MESH_STRING(
        id = "mesh_string",
        pos = AchievementPos(COL_SIEVE, ROW_TOP),
        parent = SIEVE,
        icon = AchievementIcon("ooen_cribrum", "string_mesh", MESH_META_STRING),
    ),
    ENCHANTED_MESH(
        id = "enchanted_mesh",
        pos = AchievementPos(COL_EARLY, ROW_HIGH),
        parent = MESH_STRING,
        icon = AchievementIcon("ooen_cribrum", "string_mesh", MESH_META_STRING, enchanted = true),
    ),
    FULL_SIEVE_ARRAY(
        id = "full_sieve_array",
        pos = AchievementPos(COL_MID, ROW_HIGH),
        parent = MESH_STRING,
        icon = AchievementIcon("ooen_cribrum", "sieve"),
        special = true,
    ),
    MESH_FLINT(
        id = "mesh_flint",
        pos = AchievementPos(COL_MID, ROW_TOP),
        parent = MESH_STRING,
        icon = AchievementIcon("ooen_cribrum", "string_mesh", MESH_META_FLINT),
    ),
    MESH_IRON(
        id = "mesh_iron",
        pos = AchievementPos(COL_DUST, ROW_TOP),
        parent = MESH_FLINT,
        icon = AchievementIcon("ooen_cribrum", "string_mesh", MESH_META_IRON),
    ),
    MESH_GOLD(
        id = "mesh_gold",
        pos = AchievementPos(COL_CRUCIBLE, ROW_TOP),
        parent = MESH_IRON,
        icon = AchievementIcon("ooen_cribrum", "string_mesh", MESH_META_GOLD),
    ),
    MESH_DIAMOND(
        id = "mesh_diamond",
        pos = AchievementPos(COL_DOLL, ROW_TOP),
        parent = MESH_GOLD,
        icon = AchievementIcon("ooen_cribrum", "string_mesh", MESH_META_DIAMOND),
    ),
    MESH_EMERALD(
        id = "mesh_emerald",
        pos = AchievementPos(COL_END, ROW_TOP),
        parent = MESH_DIAMOND,
        icon = AchievementIcon("ooen_cribrum", "string_mesh", MESH_META_EMERALD),
        special = true,
    ),
    HAMMER(
        id = "hammer",
        pos = AchievementPos(COL_MID, ROW_MAIN),
        parent = SIEVE,
        icon = AchievementIcon("ooen_malleus", "stone_hammer"),
    ),
    COMPRESSED_HAMMER(
        id = "compressed_hammer",
        pos = AchievementPos(COL_MID, ROW_DEEP),
        parent = HAMMER,
        icon = AchievementIcon("ooen_malleus", "compressed_stone_hammer"),
    ),
    FIRST_METAL(
        id = "first_metal",
        pos = AchievementPos(COL_DUST, ROW_BOTTOM),
        parent = HAMMER,
        icon = AchievementIcon("minecraft", "iron_ingot"),
    ),
    ORE_SMASHER(
        id = "ore_smasher",
        pos = AchievementPos(COL_DUST, ROW_DEEP),
        parent = FIRST_METAL,
        icon = AchievementIcon("ooen_malleus", "ore_smasher"),
        special = true,
    ),
    DUST(
        id = "dust",
        pos = AchievementPos(COL_DUST, ROW_MAIN),
        parent = HAMMER,
        icon = AchievementIcon("ooen_malleus", "dust"),
    ),
    CRUCIBLE_LAVA(
        id = "crucible_lava",
        pos = AchievementPos(COL_CRUCIBLE, ROW_MAIN),
        parent = DUST,
        icon = AchievementIcon("ooen_transmutatio", "fired_crucible"),
    ),
    HARD_STONE_BEDROCK(
        id = "hard_stone_bedrock",
        pos = AchievementPos(COL_CRUCIBLE, ROW_BOTTOM),
        parent = CRUCIBLE_LAVA,
        icon = AchievementIcon("minecraft", "bedrock"),
        special = true,
    ),
    SUMMONING_DOLL(
        id = "summoning_doll",
        pos = AchievementPos(COL_DOLL, ROW_MAIN),
        parent = CRUCIBLE_LAVA,
        icon = AchievementIcon("ooen_vita", "blazing_doll"),
    ),
    END_CAKE(
        id = "end_cake",
        pos = AchievementPos(COL_END, ROW_MAIN),
        parent = SUMMONING_DOLL,
        icon = AchievementIcon("ooen_transmutatio", "end_cake"),
    ),
}

internal object OoenAchievements {
    const val PAGE_NAME = "Opera Omnia Ex Nihilo"

    private val registered = EnumMap<OoenAchievement, Achievement>(OoenAchievement::class.java)
    private val hiddenAchievements = hashSetOf<Achievement>()
    private var initialized = false

    fun register() {
        if (initialized) return
        val page = AchievementPage(PAGE_NAME)
        for (entry in OoenAchievement.entries) {
            val parent = entry.parent?.let { registered[it] }
            val achievement =
                Achievement(
                    "achievement.ooen.${entry.id}",
                    "ooen.${entry.id}",
                    entry.pos.column,
                    entry.pos.row,
                    resolveIcon(entry.icon),
                    parent,
                )
            if (parent == null) achievement.initIndependentStat()
            if (entry.special) achievement.setSpecial()
            achievement.registerStat()
            registered[entry] = achievement
            if (entry.hidden) hiddenAchievements.add(achievement)
            page.achievements.add(achievement)
        }
        AchievementPage.registerAchievementPage(page)
        initialized = true
    }

    fun grant(
        player: EntityPlayer?,
        key: OoenAchievement,
    ) {
        if (player == null || player is FakePlayer || player.worldObj?.isRemote != false) return
        val achievement = registered[key] ?: return
        player.triggerAchievement(achievement)
    }

    fun achievement(key: OoenAchievement): Achievement? = registered[key]

    fun isHidden(achievement: Achievement): Boolean = achievement in hiddenAchievements

    private fun resolveIcon(icon: AchievementIcon): ItemStack {
        val item =
            GameRegistry.findItem(icon.modId, icon.name)
                ?: GameRegistry.findBlock(icon.modId, icon.name)?.let(Item::getItemFromBlock)
        val stack = item?.let { ItemStack(it, 1, icon.meta) } ?: ItemStack(Blocks.sapling)
        if (icon.enchanted) stack.addEnchantment(Enchantment.fortune, 1)
        return stack
    }
}
