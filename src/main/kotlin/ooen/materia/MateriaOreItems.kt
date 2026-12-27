package ooen.materia

import com.gtnewhorizon.gtnhlib.api.IBlockWithCustomSound
import com.gtnewhorizon.gtnhlib.api.blockstate.IBlockWithProperties
import com.gtnewhorizon.gtnhlib.api.blockstate.MetaProperty
import com.gtnewhorizon.gtnhlib.api.blockstate.PropertyDefinition
import cpw.mods.fml.common.registry.GameRegistry
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.creativetab.CreativeTabs
import net.minecraft.item.Item
import net.minecraft.item.ItemBlock
import net.minecraft.item.ItemStack
import net.minecraft.util.IIcon
import net.minecraft.util.StatCollector
import net.minecraft.world.World
import net.minecraftforge.oredict.OreDictionary
import net.minecraftforge.oredict.ShapedOreRecipe
import ooen.core.data.DataDirectory
import ooen.core.data.StreamingJson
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

    fun register(registeredMetals: List<String>) {
        val colors = hashMapOf<String, Int>()
        DataDirectory.singleSource(
                "registries/metal_colors.json",
                "/ooen/materia/metal_colors.json",
            )
            ?.let { source ->
                StreamingJson.forEachObjectInArray(source) { _, reader ->
                    var metal: String? = null
                    var rgb: Int? = null
                    while (reader.hasNext()) {
                        when (reader.nextName()) {
                            "metal" -> metal = reader.nextString()
                            "rgb" -> rgb = reader.nextString().toInt(16)
                            else -> reader.skipValue()
                        }
                    }
                    if (metal != null && rgb != null) colors[metal] = rgb
                }
            }
        val active = MetalCatalog.names().toSet()
        for (metal in registeredMetals) {
            val enabled = metal in active
            val ingot = MetalCatalog.candidates(metal, MetalForm.INGOT).firstOrNull()
            val color = colors[metal] ?: DEFAULT_ORE_TINT
            val name = metal.lowercase()
            val block = OreBlock(metal, color)
            GameRegistry.registerBlock(block, MateriaOreBlockItem::class.java, "${name}_ore")
            if (enabled) block.setCreativeTab(Fundamentum.creativeTab)
            for ((metadata, pair) in forms.withIndex()) {
                val small = pair.first
                val fragment = OreFragment(metal, small, color)
                val fragmentId = "small_${name}_${small.texture.removePrefix("small_")}"
                GameRegistry.registerItem(fragment, fragmentId)
                if (enabled) {
                    fragment.setCreativeTab(Fundamentum.creativeTab)
                    registerRecipes(metal, pair, ItemStack(block, 1, metadata), fragment, ingot)
                }
            }
        }
    }

    private fun registerRecipes(
        metal: String,
        forms: Pair<MetalForm, MetalForm>,
        output: ItemStack,
        fragment: OreFragment,
        ingot: ItemStack?,
    ) {
        val (small, full) = forms
        val oreKey = small.oreKey(metal)
        OreDictionary.registerOre(full.oreKey(metal), output)
        OreDictionary.registerOre("ore$metal", output)
        OreDictionary.registerOre(oreKey, ItemStack(fragment))
        val canonical = OreDictionary.getOres(oreKey, false)
        for (candidate in MetalCatalog.candidates(metal, small)) {
            if (canonical.none { OreDictionary.itemMatches(it, candidate, false) }) {
                OreDictionary.registerOre(oreKey, candidate)
            }
        }
        if (MateriaConfig.enableDynamicOreRecipes) {
            GameRegistry.addRecipe(ShapedOreRecipe(output, "SS", "SS", 'S', oreKey))
            if (ingot != null) GameRegistry.addSmelting(output, ingot.copy(), 0f)
        }
    }
}

internal class OreFragment(
    private val metal: String,
    private val form: MetalForm,
    private val color: Int,
) : Item() {
    init {
        setUnlocalizedName("ooen.${form.texture}")
        setTextureName("ooen_materia:${form.texture}")
    }

    override fun getItemStackDisplayName(stack: ItemStack): String = oreName(unlocalizedName, metal)

    @SideOnly(Side.CLIENT)
    override fun registerIcons(register: IIconRegister) {
        itemIcon = registerOreIcon(register, metal, form, color, "items")
    }
}

internal enum class OreForm {
    GRAVEL,
    SAND,
    POWDER,
}

internal val ORE_FORM: MetaProperty<OreForm> =
    MetaProperty.ofEnum(
        "form",
        MetaProperty.bits(0, 1),
        OreForm.GRAVEL,
        OreForm.SAND,
        OreForm.POWDER,
    )

internal class OreBlock(
    val metal: String,
    private val color: Int,
) : Block(Material.sand), IBlockWithCustomSound, IBlockWithProperties {
    override fun defineProperties(builder: PropertyDefinition.Builder) {
        builder.add(ORE_FORM)
    }

    private var oreIcons: List<IIcon> = emptyList()

    init {
        setBlockName("ooen.ore_gravel")
        setBlockTextureName("ooen_materia:ore_gravel")
        setHardness(0.5f)
        setStepSound(soundTypeSand)
        setHarvestLevel("shovel", 0)
    }

    fun form(metadata: Int): MetalForm? = MateriaOreItems.forms.getOrNull(metadata)?.second

    override fun getBlockHardness(
        world: World,
        x: Int,
        y: Int,
        z: Int,
    ): Float =
        if (form(world.getBlockMetadata(x, y, z)) == MetalForm.GRAVEL) {
            GRAVEL_HARDNESS
        } else {
            blockHardness
        }

    override fun getSound(
        world: World,
        x: Int,
        y: Int,
        z: Int,
    ): SoundType =
        if (form(world.getBlockMetadata(x, y, z)) == MetalForm.GRAVEL) {
            soundTypeGravel
        } else {
            soundTypeSand
        }

    override fun damageDropped(metadata: Int): Int = metadata

    @SideOnly(Side.CLIENT)
    override fun registerBlockIcons(register: IIconRegister) {
        oreIcons =
            MateriaOreItems.forms.map { (_, form) ->
                registerOreIcon(register, metal, form, color, "blocks")
            }
        blockIcon = oreIcons.first()
    }

    @SideOnly(Side.CLIENT)
    override fun getIcon(
        side: Int,
        metadata: Int,
    ): IIcon = oreIcons.getOrNull(metadata) ?: blockIcon

    @SideOnly(Side.CLIENT)
    override fun getSubBlocks(
        item: Item,
        tab: CreativeTabs?,
        stacks: MutableList<ItemStack>,
    ) {
        for (metadata in MateriaOreItems.forms.indices) stacks.add(ItemStack(item, 1, metadata))
    }

    override fun getLocalizedName(): String = oreName(unlocalizedName, metal)
}

internal class MateriaOreBlockItem(block: Block) : ItemBlock(block) {
    private val ore = block as OreBlock

    init {
        setHasSubtypes(true)
    }

    override fun getMetadata(damage: Int): Int = damage

    @SideOnly(Side.CLIENT)
    override fun getIconFromDamage(damage: Int): IIcon = ore.getIcon(0, damage)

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
