package ooen.compressio

import cpw.mods.fml.common.registry.GameRegistry
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.init.Blocks
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.util.IIcon
import net.minecraft.world.IBlockAccess
import net.minecraftforge.oredict.OreDictionary
import ooen.BundledJson
import ooen.concreteOreStacks
import ooen.fundamentum.Fundamentum

internal const val COMPRESSION_AMOUNT = 9

internal object CompressedBlocks {
    private const val RESOURCE = "/ooen/compressio/compressed_blocks.json"

    private class Definition(
        val id: String,
        val base: Item,
        val oreKeys: List<String>,
        val legacyBlocks: List<Pair<String, Int>>,
    ) {
        val baseBlock: Block? = Block.getBlockFromItem(base).takeUnless { it == Blocks.air }

        fun stacks(): Sequence<ItemStack> =
            (oreKeys.asSequence().flatMap(::concreteOreStacks) +
                    legacyBlocks.asSequence().mapNotNull { (id, metadata) ->
                        val block = Block.blockRegistry.getObject(id) as? Block
                        val item = block?.let(Item::getItemFromBlock)
                        item?.let { ItemStack(it, 1, metadata) }
                    })
                .filter {
                    val block = Block.getBlockFromItem(it.item)
                    it.stackSize > 0 &&
                        block != Blocks.air &&
                        (it.item != base || it.itemDamage != 0)
                }
                .distinctBy { it.item to it.itemDamage }
    }

    private val definitions by lazy {
        BundledJson.readArray(RESOURCE).map { element ->
            val row = element.asJsonObject
            val baseId = row.get("base").asString
            val base =
                requireNotNull(Item.itemRegistry.getObject(baseId) as? Item) {
                    "$RESOURCE: unknown item $baseId"
                }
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
                    ItemStack(definition.base),
                )
            }
            GameRegistry.addShapelessRecipe(
                ItemStack(definition.base, COMPRESSION_AMOUNT),
                compressed,
            )
        }
    }

    fun baseFor(stack: ItemStack): Block? =
        definitions
            .firstOrNull { definition -> definition.stacks().any { it.isItemEqual(stack) } }
            ?.baseBlock

    fun hasVariant(
        base: Block,
        block: Block,
        metadata: Int?,
    ): Boolean =
        variantStacks(base).any { stack ->
            Block.getBlockFromItem(stack.item) == block &&
                (metadata == null || stack.item.getMetadata(stack.itemDamage) == metadata)
        }

    fun variants(base: Block): List<ItemStack> =
        variantStacks(base).map { stack -> stack.copy().apply { stackSize = 1 } }.toList()

    private fun variantStacks(base: Block): Sequence<ItemStack> =
        definitions.firstOrNull { it.baseBlock == base }?.stacks().orEmpty()
}

private class CompressedBlock(
    id: String,
    private val base: Block,
) : Block(base.material) {
    init {
        setBlockName("ooen.$id")
        setHardness(2f)
        setStepSound(base.stepSound)
        setHarvestLevel(if (base.material == Material.rock) "pickaxe" else "shovel", 0)
        setCreativeTab(Fundamentum.creativeTab)
    }

    @SideOnly(Side.CLIENT)
    override fun getIcon(
        side: Int,
        metadata: Int,
    ): IIcon = base.getIcon(side, 0)

    @SideOnly(Side.CLIENT) override fun getRenderColor(metadata: Int): Int = 0xB0B0B0

    @SideOnly(Side.CLIENT)
    override fun colorMultiplier(
        world: IBlockAccess,
        x: Int,
        y: Int,
        z: Int,
    ): Int = getRenderColor(0)
}
