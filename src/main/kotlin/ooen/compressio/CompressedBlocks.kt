package ooen.compressio

import com.google.gson.stream.JsonReader
import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.init.Blocks
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.oredict.OreDictionary
import ooen.core.concreteOreStacks
import ooen.core.data.CompactStack
import ooen.core.data.DataDirectory
import ooen.core.data.EntryHeader
import ooen.core.data.RefResolver
import ooen.core.data.StagedRegistry
import ooen.core.data.StreamingJson
import ooen.core.data.StreamingJson.nextIntExact
import ooen.core.data.StreamingJson.nextStringList
import ooen.fundamentum.Fundamentum

internal const val COMPRESSION_AMOUNT = 9

internal object CompressedBlocks {
    private const val RESOURCE = "/ooen/compressio/compressed_blocks.json"

    internal class Definition(
        val id: String,
        val base: CompactStack,
        val oreKeys: Array<String>,
        val legacyBlocks: Array<Pair<String, Int>>,
    ) {
        val baseBlock: Block? = Block.getBlockFromItem(base.item).takeUnless { it == Blocks.air }

        fun stacks(): Sequence<ItemStack> {
            val baseStack = base.toItemStack()
            return (oreKeys.asSequence().flatMap(::concreteOreStacks) +
                    legacyBlocks.asSequence().mapNotNull { (id, metadata) ->
                        val block = Block.blockRegistry.getObject(id) as? Block
                        val item = block?.let(Item::getItemFromBlock)
                        item?.let { ItemStack(it, 1, metadata) }
                    })
                .filter {
                    val block = Block.getBlockFromItem(it.item)
                    it.stackSize > 0 && block != Blocks.air && !it.isItemEqual(baseStack)
                }
                .distinctBy { it.item to it.itemDamage }
        }
    }

    private var definitions: Array<Definition>? = null

    private fun loadDefinitions(): Array<Definition> {
        definitions?.let {
            return it
        }
        val staged = StagedRegistry<Definition>()
        for (source in
            DataDirectory.directorySources("registries/compressed_blocks", listOf(RESOURCE))) {
            StreamingJson.forEachObjectInArray(source) { _, reader ->
                val row = CompressedBlockRow().also { it.read(reader) }
                if (row.header.disabled) {
                    staged.disable(row.header.id)
                } else if (row.header.shouldLoad()) {
                    row.toDefinition()?.let { staged.put(it.id, it) }
                }
            }
        }
        return staged.activeValues().toTypedArray().also { definitions = it }
    }

    fun register() {
        for (definition in loadDefinitions()) {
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
                    definition.base.toItemStack(),
                )
            }
            GameRegistry.addShapelessRecipe(
                definition.base.toItemStack(COMPRESSION_AMOUNT),
                compressed,
            )
        }
    }

    fun baseFor(stack: ItemStack): ItemStack? =
        loadDefinitions()
            .firstOrNull { definition -> definition.stacks().any { it.isItemEqual(stack) } }
            ?.base
            ?.toItemStack()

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
        loadDefinitions()
            .asSequence()
            .filter { it.baseBlock == base && (metadata == null || it.base.metadata == metadata) }
            .flatMap(Definition::stacks)
            .distinctBy { it.item to it.itemDamage }
}

private class CompressedBlockRow {
    val header = EntryHeader()
    var baseId: String? = null
    var baseOre: String? = null
    var metadata = 0
    var oreKeys: List<String> = emptyList()
    var legacy: List<Pair<String, Int>> = emptyList()

    fun read(reader: JsonReader) {
        while (reader.hasNext()) {
            val name = reader.nextName()
            if (header.tryReadField(name, reader)) continue
            when (name) {
                "base" -> baseId = reader.nextString()
                "baseOre" -> baseOre = reader.nextString()
                "metadata" -> metadata = reader.nextIntExact()
                "ores" -> oreKeys = reader.nextStringList()
                "legacy" -> legacy = readLegacyBlocks(reader)
                else -> reader.skipValue()
            }
        }
    }

    fun toDefinition(): CompressedBlocks.Definition? {
        require((baseId == null) != (baseOre == null)) { "Specify a base item or ore" }
        val base = resolveBase()
        if (base == null) {
            require(header.isOptional) { "Unknown item ${baseId ?: baseOre}" }
            return null
        }
        require(oreKeys.isNotEmpty()) { "Missing OreDictionary key for ${baseId ?: baseOre}" }
        val blockId = requireNotNull(header.id) { "Missing field: id" }
        return CompressedBlocks.Definition(
            blockId,
            base,
            oreKeys.toTypedArray(),
            legacy.toTypedArray(),
        )
    }

    private fun resolveBase(): CompactStack? {
        val id = baseId
        return if (id != null) {
            val ref = if (metadata != 0 && '@' !in id) "$id@$metadata" else id
            RefResolver.resolveItem(ref)
        } else {
            RefResolver.resolveItem("ore:${requireNotNull(baseOre)}")
        }
    }

    private fun readLegacyBlocks(reader: JsonReader): List<Pair<String, Int>> {
        val list = mutableListOf<Pair<String, Int>>()
        reader.beginArray()
        while (reader.hasNext()) {
            reader.beginObject()
            var block: String? = null
            var meta = 0
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "block" -> block = reader.nextString()
                    "metadata" -> meta = reader.nextIntExact()
                    else -> reader.skipValue()
                }
            }
            reader.endObject()
            list.add(requireNotNull(block) { "Missing legacy block id" } to meta)
        }
        reader.endArray()
        return list
    }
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
