package ooen.materia

import cpw.mods.fml.common.registry.GameRegistry
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.creativetab.CreativeTabs
import net.minecraft.init.Blocks
import net.minecraft.item.Item
import net.minecraft.item.ItemBlock
import net.minecraft.item.ItemStack
import net.minecraft.util.IIcon
import net.minecraft.util.StatCollector
import net.minecraft.world.IBlockAccess
import net.minecraft.world.World
import net.minecraftforge.oredict.OreDictionary
import net.minecraftforge.oredict.ShapedOreRecipe
import ooen.BundledJson
import ooen.fundamentum.Fundamentum

// The 2×2 ore recipe combines four fragments into one block.
internal const val FRAGMENTS_PER_ORE_BLOCK = 4
private const val DEFAULT_ORE_TINT = 0xA8A5A0
private const val GRAVEL_HARDNESS = 0.6f

internal object MateriaOreItems {
    // The list index is the saved block metadata: gravel 0, sand 1, powder 2.
    val forms =
        listOf(
            MetalForm.SMALL_GRAVEL to MetalForm.GRAVEL,
            MetalForm.SMALL_SAND to MetalForm.SAND,
            MetalForm.SMALL_POWDER to MetalForm.POWDER,
        )

    fun register() {
        val colors =
            BundledJson.readArray("/ooen/materia/metal_colors.json").associate { entry ->
                val row = entry.asJsonObject
                row.get("metal").asString to row.get("rgb").asString.toInt(16)
            }
        for (metal in MetalCatalog.names()) {
            val ingot = MetalCatalog.candidates(metal, MetalForm.INGOT).firstOrNull() ?: continue
            val color = MetalCatalog.color(metal) ?: colors[metal] ?: DEFAULT_ORE_TINT
            val name = metal.lowercase()
            val block = OreBlock(metal, color)
            GameRegistry.registerBlock(block, MateriaOreBlockItem::class.java, "${name}_ore")
            for ((metadata, pair) in forms.withIndex()) {
                val (small, full) = pair
                val fragment = OreFragment(metal, small, color)
                val fragmentId = "small_${name}_${small.texture.removePrefix("small_")}"
                GameRegistry.registerItem(fragment, fragmentId)
                fragment.setCreativeTab(Fundamentum.creativeTab)
                val output = ItemStack(block, 1, metadata)
                val oreKey = small.oreKey(metal)
                OreDictionary.registerOre(full.oreKey(metal), output)
                OreDictionary.registerOre(oreKey, ItemStack(fragment))
                val canonical = OreDictionary.getOres(oreKey, false)
                for (candidate in MetalCatalog.candidates(metal, small)) {
                    if (canonical.none { OreDictionary.itemMatches(it, candidate, false) }) {
                        OreDictionary.registerOre(oreKey, candidate)
                    }
                }
                GameRegistry.addRecipe(ShapedOreRecipe(output, "SS", "SS", 'S', oreKey))
                GameRegistry.addSmelting(output, ingot.copy(), 0f)
            }
        }
    }
}

internal class OreFragment(
    private val metal: String,
    form: MetalForm,
    private val color: Int,
) : Item() {
    init {
        setUnlocalizedName("ooen.${form.texture}")
        setTextureName("ooen_materia:${form.texture}")
    }

    override fun getItemStackDisplayName(stack: ItemStack): String = oreName(unlocalizedName, metal)

    @SideOnly(Side.CLIENT)
    override fun getColorFromItemStack(
        stack: ItemStack,
        pass: Int,
    ): Int = color
}

internal class OreBlock(
    val metal: String,
    private val color: Int,
) : Block(Material.sand) {
    init {
        setBlockName("ooen.ore_gravel")
        setBlockTextureName("ooen_malleus:dust")
        setCreativeTab(Fundamentum.creativeTab)
        setHardness(0.5f)
        setStepSound(soundTypeSand)
        setHarvestLevel("shovel", 0)
    }

    fun form(metadata: Int): MetalForm? = MateriaOreItems.forms.getOrNull(metadata)?.second

    override fun getBlockHardness(world: World, x: Int, y: Int, z: Int): Float =
        if (form(world.getBlockMetadata(x, y, z)) == MetalForm.GRAVEL) GRAVEL_HARDNESS
        else blockHardness

    override fun damageDropped(metadata: Int): Int = metadata

    @SideOnly(Side.CLIENT)
    override fun getIcon(side: Int, metadata: Int): IIcon =
        when (form(metadata)) {
            MetalForm.SAND -> Blocks.sand.getIcon(side, 0)
            MetalForm.POWDER -> blockIcon
            else -> Blocks.gravel.getIcon(side, 0)
        }

    @SideOnly(Side.CLIENT)
    override fun getSubBlocks(item: Item, tab: CreativeTabs, stacks: MutableList<ItemStack>) {
        for (metadata in MateriaOreItems.forms.indices) stacks.add(ItemStack(item, 1, metadata))
    }

    override fun getLocalizedName(): String = oreName(unlocalizedName, metal)

    @SideOnly(Side.CLIENT) override fun getRenderColor(metadata: Int): Int = color

    @SideOnly(Side.CLIENT)
    override fun colorMultiplier(
        world: IBlockAccess,
        x: Int,
        y: Int,
        z: Int,
    ): Int = color
}

internal class MateriaOreBlockItem(block: Block) : ItemBlock(block) {
    private val ore = block as OreBlock

    init {
        setHasSubtypes(true)
    }

    override fun getMetadata(damage: Int): Int = damage

    @SideOnly(Side.CLIENT)
    override fun getIconFromDamage(damage: Int): IIcon = ore.getIcon(0, damage)

    @SideOnly(Side.CLIENT)
    override fun getColorFromItemStack(stack: ItemStack, pass: Int): Int =
        ore.getRenderColor(stack.itemDamage)

    override fun getUnlocalizedName(stack: ItemStack): String =
        "tile.ooen.${(ore.form(stack.itemDamage) ?: MetalForm.GRAVEL).texture}"

    override fun getItemStackDisplayName(stack: ItemStack): String =
        oreName(getUnlocalizedName(stack), ore.metal)
}

private fun oreName(
    unlocalizedName: String,
    metal: String,
): String {
    val metalKey = "metal.ooen.${metal.lowercase()}"
    val metalName =
        if (StatCollector.canTranslate(metalKey)) {
            StatCollector.translateToLocal(metalKey)
        } else {
            metal
        }
    return StatCollector.translateToLocalFormatted("$unlocalizedName.name", metalName)
}
