package ooen.cribrum

// Metadata is shared by mesh items and saved sieves.
internal enum class MeshTier(
    val metadata: Int,
    val key: String,
    val color: Int,
    val oreTier: Int,
) {
    STRING(0, "string_mesh", 0xFFFFFF, 0),
    FLINT(1, "flint_mesh", 0x777C84, 1),
    IRON(2, "iron_mesh", 0xCDD3DA, 2),
    GOLD(3, "gold_mesh", 0xFFCB50, 3),
    DIAMOND(4, "diamond_mesh", 0x62E7EE, 4),
    EMERALD(5, "emerald_mesh", 0x5DE47F, 4),
    NETHERITE(6, "netherite_mesh", 0x665565, 4);

    fun isAvailable(): Boolean = this != NETHERITE || Cribrum.netheriteAvailable

    fun previous(): MeshTier? = progression.getOrNull(progression.indexOf(this) - 1)

    companion object {
        val progression = listOf(STRING, FLINT, IRON, GOLD, DIAMOND, EMERALD, NETHERITE)
        private val byMetadata = entries.associateBy(MeshTier::metadata)

        fun fromMetadata(metadata: Int): MeshTier? = byMetadata[metadata]
    }
}
