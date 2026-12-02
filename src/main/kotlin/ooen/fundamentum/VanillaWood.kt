package ooen.fundamentum

import net.minecraft.block.Block
import net.minecraft.init.Blocks

internal enum class VanillaWood(val suffix: String) {
    OAK(""),
    SPRUCE("_spruce"),
    BIRCH("_birch"),
    JUNGLE("_jungle"),
    ACACIA("_acacia"),
    DARK_OAK("_dark_oak");

    // The vanilla planks and wooden slabs share this metadata order.
    val metadata: Int
        get() = ordinal

    val log: Block
        get() = if (metadata < ACACIA.metadata) Blocks.log else Blocks.log2

    val logMetadata: Int
        get() = metadata and 3
}
