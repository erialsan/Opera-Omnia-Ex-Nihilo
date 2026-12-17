package ooen.compressio

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.init.Blocks
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.oredict.OreDictionary
import ooen.core.BundledJson
import ooen.core.concreteOreStacks
import ooen.fundamentum.Fundamentum

internal const val COMPRESSION_AMOUNT = 9

internal object CompressedBlocks {
    private const val RESOURCE = "/ooen/compressio/compressed_blocks.json"

    private class Definition(
        val id: String,
        val base: ItemStack,
        val oreKeys: List<String>,
        val legacyBlocks: List<Pair<String, Int>>,
    ) {
        val baseBlock: Block? = Block.getBlockFromItem(base.item).takeUnless { it == Blocks.air }

        fun stacks(): Sequence<ItemStack> =
            (oreKeys.asSequence().flatMap(::concreteOreStacks) +
                    legacyBlocks.asSequence().mapNotNull { (id, metadata) ->
                        val block = Block.blockRegistry.getObject(id) as? Block
                        val item = block?.let(Item::getItemFromBlock)
                        item?.let { ItemStack(it, 1, metadata) }
                    })
                .filter {
                    val block = Block.getBlockFromItem(it.item)
                    it.stackSize > 0 && block != Blocks.air && !it.isItemEqual(base)
                }
                .distinctBy { it.item to it.itemDamage }
    }

    private val definitions by lazy {
        BundledJson.readArray(RESOURCE).mapNotNull { element ->
            val row = element.asJsonObject
            val baseId = row.get("base")?.asString
            val baseOre = row.get("baseOre")?.asString
            require((baseId == null) != (baseOre == null)) {
                "$RESOURCE: specify a base item or ore"
            }
            val metadata = row.get("metadata")?.asInt ?: 0
            val base =
                if (baseId != null) {
                    (Item.itemRegistry.getObject(baseId) as? Item)?.let {
                        ItemStack(it, 1, metadata)
                    }
                } else {
                    concreteOreStacks(requireNotNull(baseOre)).firstOrNull()?.copy()?.apply {
                        stackSize = 1
                    }
                }
            if (base == null && row.get("optional")?.asBoolean == true) return@mapNotNull null
            requireNotNull(base) { "$RESOURCE: unknown item ${baseId ?: baseOre}" }
            val oreKeys = row.getAsJsonArray("ores").map { it.asString }
            require(oreKeys.isNotEmpty()) { "$RESOURCE: missing OreDictionary key for $baseId" }
            val legacyBlocks =
                row.getAsJsonArray("legacy")
                    ?.map {
                        val block = it.asJsonObject
                        block.get("block").asString to block.get("metadata").asInt
                    }
                    .orEmpty()
            Definition(row.get("id").asString, base, oreKeys, legacyBlocks)
        }
    }

    fun register() {
        for (definition in definitions) {
            val externalVariantExists = definition.stacks().any()
            val block = CompressedBlock(definition.id, definition.baseBlock ?: Blocks.gravel)
            GameRegistry.registerBlock(block, definition.id)
            val compressed = ItemStack(block)
            OreDictionary.registerOre(definition.oreKeys.first(), compressed)
            if (!externalVariantExists) {
                GameRegistry.addShapedRecipe(
                    compressed,
                    "XXX",
                    "XXX",
                    "XXX",
                    'X',
                    definition.base.copy(),
                )
            }
            GameRegistry.addShapelessRecipe(
                definition.base.copy().apply { stackSize = COMPRESSION_AMOUNT },
                compressed,
            )
        }
    }

    fun baseFor(stack: ItemStack): ItemStack? =
        definitions
            .firstOrNull { definition -> definition.stacks().any { it.isItemEqual(stack) } }
            ?.base
            ?.copy()

    fun hasVariant(
        base: Block,
        baseMetadata: Int?,
        block: Block,
        metadata: Int?,
    ): Boolean =
        variantStacks(base, baseMetadata).any { stack ->
            Block.getBlockFromItem(stack.item) == block &&
                (metadata == null || stack.item.getMetadata(stack.itemDamage) == metadata)
        }

    fun variants(
        base: Block,
        metadata: Int,
    ): List<ItemStack> =
        variantStacks(base, metadata).map { stack -> stack.copy().apply { stackSize = 1 } }.toList()

    private fun variantStacks(
        base: Block,
        metadata: Int?,
    ): Sequence<ItemStack> =
        definitions
            .asSequence()
            .filter { it.baseBlock == base && (metadata == null || it.base.itemDamage == metadata) }
            .flatMap(Definition::stacks)
            .distinctBy { it.item to it.itemDamage }
}

private class CompressedBlock(
    id: String,
    base: Block,
) : Block(base.material) {
    init {
        setBlockName("ooen.$id")
        setBlockTextureName("ooen_compressio:$id")
        setHardness(2f)
        setStepSound(base.stepSound)
        setHarvestLevel(if (base.material == Material.rock) "pickaxe" else "shovel", 0)
        setCreativeTab(Fundamentum.creativeTab)
    }
}
