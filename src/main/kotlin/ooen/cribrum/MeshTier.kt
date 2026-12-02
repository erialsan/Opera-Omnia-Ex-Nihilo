package ooen.cribrum

// Metadata is shared by mesh items and saved sieves.
internal enum class MeshTier(
    val metadata: Int,
    val key: String,
    val color: Int,
    val oreTier: Int,
) {
    STRING(metadata = 0, key = "string_mesh", color = 0xFFFFFF, oreTier = 0),
    FLINT(metadata = 1, key = "flint_mesh", color = 0x777C84, oreTier = 1),
    IRON(metadata = 2, key = "iron_mesh", color = 0xCDD3DA, oreTier = 2),
    GOLD(metadata = 3, key = "gold_mesh", color = 0xFFCB50, oreTier = 3),
    DIAMOND(metadata = 4, key = "diamond_mesh", color = 0x62E7EE, oreTier = 4),
    EMERALD(metadata = 5, key = "emerald_mesh", color = 0x5DE47F, oreTier = 4),
    NETHERITE(metadata = 6, key = "netherite_mesh", color = 0x665565, oreTier = 4);

    fun isAvailable(): Boolean = this != NETHERITE || Cribrum.netheriteAvailable

    fun previous(): MeshTier? = progression.getOrNull(progression.indexOf(this) - 1)

    companion object {
        val progression = listOf(STRING, FLINT, IRON, GOLD, DIAMOND, EMERALD, NETHERITE)
        private val byMetadata = entries.associateBy(MeshTier::metadata)

        fun fromMetadata(metadata: Int): MeshTier? = byMetadata[metadata]
    }
}
