package ooen.cribrum

import ooen.core.OoenAchievement

// Metadata is shared by mesh items and saved sieves.
internal enum class MeshTier(
    val metadata: Int,
    val key: String,
    val color: Int,
    val enchantability: Int,
) {
    STRING(metadata = 0, key = "string_mesh", color = 0xFFFFFF, enchantability = 15),
    FLINT(metadata = 1, key = "flint_mesh", color = 0x777C84, enchantability = 7),
    IRON(metadata = 2, key = "iron_mesh", color = 0xCDD3DA, enchantability = 14),
    GOLD(metadata = 3, key = "gold_mesh", color = 0xFFCB50, enchantability = 22),
    DIAMOND(metadata = 4, key = "diamond_mesh", color = 0x62E7EE, enchantability = 10),
    EMERALD(metadata = 5, key = "emerald_mesh", color = 0x5DE47F, enchantability = 10),
    NETHERITE(metadata = 6, key = "netherite_mesh", color = 0x665565, enchantability = 15);

    fun isAvailable(): Boolean = this != NETHERITE || Cribrum.netheriteAvailable

    fun previous(): MeshTier? = progression.getOrNull(progression.indexOf(this) - 1)

    fun achievement(): OoenAchievement? =
        when (this) {
            STRING -> OoenAchievement.MESH_STRING
            FLINT -> OoenAchievement.MESH_FLINT
            IRON -> OoenAchievement.MESH_IRON
            GOLD -> OoenAchievement.MESH_GOLD
            DIAMOND -> OoenAchievement.MESH_DIAMOND
            EMERALD -> OoenAchievement.MESH_EMERALD
            NETHERITE -> null
        }

    companion object {
        val progression = listOf(STRING, FLINT, IRON, GOLD, DIAMOND, EMERALD, NETHERITE)
        private val byMetadata = entries.associateBy(MeshTier::metadata)

        fun fromMetadata(metadata: Int): MeshTier? = byMetadata[metadata]
    }
}
