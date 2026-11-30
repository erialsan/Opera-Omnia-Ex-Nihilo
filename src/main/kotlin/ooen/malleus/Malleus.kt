package ooen.malleus

import cpw.mods.fml.common.Mod
import cpw.mods.fml.common.event.FMLLoadCompleteEvent
import cpw.mods.fml.common.event.FMLPreInitializationEvent
import cpw.mods.fml.common.eventhandler.SubscribeEvent
import cpw.mods.fml.common.registry.GameRegistry
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import java.util.Random
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.creativetab.CreativeTabs
import net.minecraft.enchantment.Enchantment
import net.minecraft.entity.EntityLivingBase
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.world.World
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.event.AnvilUpdateEvent
import net.minecraftforge.event.world.BlockEvent.HarvestDropsEvent
import net.minecraftforge.oredict.ShapedOreRecipe
import ooen.COMMON_DEPENDENCIES
import ooen.PoweredHarvestTool
import ooen.ToolTier
import ooen.addStackCopies
import ooen.applyBookEnchantments
import ooen.compressio.COMPRESSION_AMOUNT
import ooen.compressio.CompressedBlocks
import ooen.fortuneMultiplier
import ooen.fundamentum.Fundamentum
import ooen.materia.MetalCatalog
import ooen.materia.MetalForm
import ooen.materia.OreBlock
import ooen.materia.Tags
import ooen.netheriteIngots

@Mod(
    modid = "ooen_malleus",
    name = "Opera Omnia Ex Nihilo: Malleus",
    version = Tags.VERSION,
    acceptedMinecraftVersions = "[1.7.10]",
    dependencies =
        "required-after:ooen_fundamentum;required-after:ooen_materia;$COMMON_DEPENDENCIES",
)
object Malleus {
    @JvmStatic @Mod.InstanceFactory private fun modInstance(): Malleus = this

    private val hammers =
        ToolTier.entries.associateWith { tier ->
            val durability =
                when (tier) {
                    ToolTier.WOOD -> 64
                    ToolTier.STONE -> 128
                    ToolTier.IRON -> 512
                    ToolTier.DIAMOND,
                    ToolTier.EMERALD,
                    ToolTier.NETHERITE -> 4096
                }
            hammerVariants("${tier.idPrefix}_hammer", durability)
        }
    private val dust =
        (object : Block(Material.sand) {})
            .setBlockName("ooen.dust")
            .setBlockTextureName("ooen_malleus:dust")
            .setHardness(0.5f)
            .setStepSound(Block.soundTypeSand)
    private val crushedBlocks =
        mapOf(
            Blocks.cobblestone to Blocks.gravel,
            Blocks.gravel to Blocks.sand,
            Blocks.sand to dust,
        )
    private val rawRockCrushes = mutableMapOf<Block, Block>()

    @Mod.EventHandler
    fun preInit(event: FMLPreInitializationEvent) {
        GameRegistry.registerBlock(dust.setCreativeTab(Fundamentum.creativeTab), "dust")
        registerCrushedRock(Blocks.netherrack, "crushed_netherrack", 0xB84E55)
        registerCrushedRock(Blocks.end_stone, "crushed_end_stone", 0xFFF5B8)
        MinecraftForge.EVENT_BUS.register(this)
        for ((tier, variants) in hammers) registerHammers(variants, tier.material)
        registerHammers(hammerVariants("golden_hammer", 64), "ingotGold")
        val smasher = OreSmasher()
        GameRegistry.registerItem(smasher, "ore_smasher")
        GameRegistry.addShapelessRecipe(
            ItemStack(smasher),
            hammers.getValue(ToolTier.DIAMOND).first(),
            Blocks.crafting_table,
        )
    }

    private fun hammerVariants(id: String, durability: Int) =
        listOf(Hammer(id, durability), Hammer(id, durability, compressed = true))

    private fun registerHammers(variants: List<Hammer>, material: String?) {
        val (hammer, compressed) = variants
        for (variant in variants) GameRegistry.registerItem(variant, variant.registryId)
        GameRegistry.addShapedRecipe(
            ItemStack(compressed),
            "HHH",
            "HHH",
            "HHH",
            'H',
            hammer,
        )
        if (material == null) return
        for (variant in variants) variant.setCreativeTab(Fundamentum.creativeTab)
        GameRegistry.addRecipe(
            ShapedOreRecipe(
                    ItemStack(hammer),
                    " M ",
                    " SM",
                    "S  ",
                    'M',
                    material,
                    'S',
                    "stickWood",
                )
                .setMirrored(false)
        )
    }

    internal fun registerCrushedRock(input: Block, id: String, color: Int) {
        val crushed = CrushedRock(id, color)
        GameRegistry.registerBlock(crushed, id)
        rawRockCrushes[input] = crushed
    }

    @Mod.EventHandler
    fun enableNetherite(event: FMLLoadCompleteEvent) {
        if (netheriteIngots().isNotEmpty()) {
            for (hammer in hammers.getValue(ToolTier.NETHERITE)) {
                hammer.setCreativeTab(Fundamentum.creativeTab)
            }
        }
    }

    @SubscribeEvent
    fun enchantHammer(event: AnvilUpdateEvent) {
        if (
            event.left.item is Hammer ||
                event.left.item is PoweredHammer ||
                event.left.item is OreSmasher
        ) {
            event.applyBookEnchantments(Enchantment.fortune, Enchantment.efficiency)
        }
    }

    @SubscribeEvent
    fun crushHarvest(event: HarvestDropsEvent) {
        val player = event.harvester ?: return
        if (event.world.isRemote || player.capabilities.isCreativeMode) return
        val tool = player.currentEquippedItem ?: return
        val hammer = tool.item as? Hammer
        val powered = tool.item as? PoweredHammer
        val oreOnly = tool.item is OreSmasher
        if (hammer == null && powered == null && !oreOnly) return
        if (oreOnly && !canCrushOre(event.block)) return
        val recipe =
            crushingRecipe(event.block, event.blockMetadata, hammer?.compressed == true) ?: return
        if (
            hammer != null &&
                event.block.getBlockHardness(event.world, event.x, event.y, event.z) != 0f
        ) {
            tool.damageItem(1, player)
            if (tool.stackSize <= 0) player.destroyCurrentEquippedItem()
        }
        if (event.isSilkTouching || (powered != null && !powered.consumeHarvestEnergy(tool))) return
        if (recipe.kind == CrushingRecipe.Kind.COMPRESSED) {
            event.drops.clear()
        } else {
            val original = Item.getItemFromBlock(event.block)
            event.drops.removeAll { stack ->
                stack.item == original ||
                    (event.block == Blocks.gravel && stack.item == Items.flint)
            }
        }
        event.drops.addAll(recipe.roll(event.world.rand, event.fortuneLevel))
    }

    internal fun crushingRecipe(block: Block, metadata: Int, compressed: Boolean): CrushingRecipe? {
        if (compressed) {
            val output = compressedCrushResult(block, metadata)
            if (output != null) {
                return CrushingRecipe(ItemStack(output), CrushingRecipe.Kind.COMPRESSED)
            }
        }
        val ore = block as? OreBlock
        if (ore != null) {
            val oreForm = crushedOreForm(ore.form) ?: return null
            val output = MetalCatalog.candidates(ore.metal, oreForm).firstOrNull()
            return output?.let { CrushingRecipe(it, CrushingRecipe.Kind.ORE) }
        }
        val output = crushResult(block, metadata) ?: return null
        return CrushingRecipe(ItemStack(output), CrushingRecipe.Kind.NORMAL)
    }

    internal fun canCrush(block: Block, compressed: Boolean, metadata: Int? = null): Boolean =
        canCrushOre(block) ||
            crushResult(block, metadata) != null ||
            (compressed && compressedCrushResult(block, metadata) != null)

    private fun crushResult(block: Block, metadata: Int?): Block? =
        crushedBlocks[block]
            ?: if (metadata == null || metadata == 0) rawRockCrushes[block] else null

    private fun compressedCrushResult(block: Block, metadata: Int?): Block? =
        crushedBlocks.entries
            .firstOrNull { (base, _) ->
                CompressedBlocks.hasVariant(base, block, metadata)
            }
            ?.value

    internal fun canCrushOre(block: Block): Boolean =
        block is OreBlock && crushedOreForm(block.form) != null

    private fun crushedOreForm(form: MetalForm): MetalForm? =
        when (form) {
            MetalForm.GRAVEL -> MetalForm.SMALL_SAND
            MetalForm.SAND -> MetalForm.SMALL_POWDER
            else -> null
        }
}

internal interface PoweredHammer : PoweredHarvestTool

internal class CrushingRecipe(private val output: ItemStack, val kind: Kind) {
    enum class Kind {
        NORMAL,
        COMPRESSED,
        ORE,
    }

    fun roll(random: Random, fortune: Int): List<ItemStack> {
        val quantity =
            when (kind) {
                Kind.NORMAL -> 1
                Kind.COMPRESSED -> COMPRESSION_AMOUNT
                Kind.ORE -> (4 + random.nextInt(2)) * fortuneMultiplier(random, fortune)
            }
        return buildList { addStackCopies(output, quantity) }
    }
}

internal class Hammer(id: String, durability: Int, val compressed: Boolean = false) : Item() {
    val registryId = if (compressed) "compressed_$id" else id

    init {
        setUnlocalizedName("ooen.$registryId")
        setTextureName("ooen_malleus:$id")
        setMaxStackSize(1)
        setMaxDamage(durability)
        setFull3D()
    }

    override fun canHarvestBlock(block: Block, stack: ItemStack): Boolean =
        Malleus.canCrush(block, compressed)

    override fun getDigSpeed(stack: ItemStack, block: Block, metadata: Int): Float =
        if (Malleus.canCrush(block, compressed, metadata)) 4f
        else super.getDigSpeed(stack, block, metadata)

    override fun hitEntity(
        stack: ItemStack,
        target: EntityLivingBase,
        attacker: EntityLivingBase,
    ): Boolean {
        stack.damageItem(2, attacker)
        return true
    }

    override fun onBlockDestroyed(
        stack: ItemStack,
        world: World,
        block: Block,
        x: Int,
        y: Int,
        z: Int,
        user: EntityLivingBase,
    ): Boolean {
        // Forge reads the held hammer when collecting drops. Spend the use in the harvest event.
        val metadata = world.getBlockMetadata(x, y, z)
        val handledOnHarvest =
            user is EntityPlayer &&
                block.canHarvestBlock(user, metadata) &&
                Malleus.crushingRecipe(block, metadata, compressed) != null
        if (!world.isRemote && !handledOnHarvest && block.getBlockHardness(world, x, y, z) != 0f) {
            stack.damageItem(1, user)
        }
        return true
    }

    @SideOnly(Side.CLIENT)
    override fun getColorFromItemStack(stack: ItemStack, pass: Int): Int =
        if (compressed) 0xB0B0B0 else super.getColorFromItemStack(stack, pass)

    @SideOnly(Side.CLIENT)
    override fun getSubItems(item: Item, tab: CreativeTabs?, items: MutableList<ItemStack>) {
        if (creativeTab != null) super.getSubItems(item, tab, items)
    }
}
