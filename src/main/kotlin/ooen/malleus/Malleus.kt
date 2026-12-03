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
import ooen.Tags
import ooen.TinkersHarvestModifier
import ooen.ToolTier
import ooen.addStackCopies
import ooen.applyBookEnchantments
import ooen.compressio.COMPRESSION_AMOUNT
import ooen.fortuneMultiplier
import ooen.fundamentum.Fundamentum
import ooen.materia.MetalCatalog
import ooen.materia.MetalForm
import ooen.materia.OreBlock
import ooen.netheriteIngots

private const val STONE_HAMMER_DURABILITY = 128
private const val IRON_HAMMER_DURABILITY = 512
private const val HIGH_TIER_HAMMER_DURABILITY = 4096
private const val CRUSHING_DIG_SPEED = 4f
private const val BASE_ORE_FRAGMENTS = 4
private const val NETHERRACK_TINT = 0xB84E55
private const val END_STONE_TINT = 0xFFF5B8
private const val COMPRESSED_HAMMER_TINT = 0xB0B0B0

@Mod(
    modid = "ooen_malleus",
    name = "Opera Omnia Ex Nihilo: Malleus",
    version = Tags.VERSION,
    acceptedMinecraftVersions = "[1.7.10]",
    dependencies =
        "required-after:ooen_fundamentum;required-after:ooen_materia;$COMMON_DEPENDENCIES",
)
object Malleus {
    @Suppress("UnusedPrivateMember") // Forge invokes the instance factory reflectively.
    @JvmStatic
    @Mod.InstanceFactory
    private fun modInstance(): Malleus = this

    private val hammers =
        ToolTier.entries.associateWith { tier ->
            val durability =
                when (tier) {
                    ToolTier.WOOD,
                    ToolTier.GOLD -> 64

                    ToolTier.STONE -> STONE_HAMMER_DURABILITY

                    ToolTier.IRON -> IRON_HAMMER_DURABILITY

                    ToolTier.DIAMOND,
                    ToolTier.EMERALD,
                    ToolTier.NETHERITE -> HIGH_TIER_HAMMER_DURABILITY
                }
            hammerVariants("${tier.idPrefix}_hammer", durability)
        }
    private val dust =
        (object : Block(Material.sand) {})
            .setBlockName("ooen.dust")
            .setBlockTextureName("ooen_malleus:dust")
            .setHardness(0.5f)
            .setStepSound(Block.soundTypeSand)

    @Suppress("UnusedParameter") // Forge dispatches the handler by its event parameter type.
    @Mod.EventHandler
    fun preInit(event: FMLPreInitializationEvent) {
        GameRegistry.registerBlock(dust.setCreativeTab(Fundamentum.creativeTab), "dust")
        registerCrushedRock("crushed_netherrack", NETHERRACK_TINT)
        registerCrushedRock("crushed_end_stone", END_STONE_TINT)
        MinecraftForge.EVENT_BUS.register(this)
        for ((tier, variants) in hammers) registerHammers(variants, tier.material)
        val smasher = OreSmasher()
        GameRegistry.registerItem(smasher, "ore_smasher")
        GameRegistry.addShapelessRecipe(
            ItemStack(smasher),
            hammers.getValue(ToolTier.DIAMOND).first(),
            Blocks.crafting_table,
        )
    }

    private fun hammerVariants(
        id: String,
        durability: Int,
    ) = listOf(Hammer(id, durability), Hammer(id, durability, compressed = true))

    private fun registerHammers(
        variants: List<Hammer>,
        material: String?,
    ) {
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

    internal fun registerCrushedRock(
        id: String,
        color: Int,
    ) {
        val crushed = CrushedRock(id, color)
        GameRegistry.registerBlock(crushed, id)
    }

    @Suppress("UnusedParameter") // Forge dispatches the handler by its event parameter type.
    @Mod.EventHandler
    fun loadRecipes(event: FMLLoadCompleteEvent) {
        CrushingRecipes.load()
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
        if (!event.world.isRemote && !player.capabilities.isCreativeMode) {
            player.currentEquippedItem?.let { applyCrushing(event, player, it) }
        }
    }

    internal fun crushingRecipe(
        block: Block,
        metadata: Int,
        compressed: Boolean,
    ): CrushingRecipe? {
        if (compressed) {
            val output = CrushingRecipes.compressedOutput(block, metadata)
            if (output != null) {
                return CrushingRecipe(output, CrushingRecipe.Kind.COMPRESSED)
            }
        }
        val ore = block as? OreBlock
        if (ore != null) {
            val oreForm = crushedOreForm(ore.form(metadata)) ?: return null
            val output = MetalCatalog.candidates(ore.metal, oreForm).firstOrNull()
            return output?.let { CrushingRecipe(it, CrushingRecipe.Kind.ORE) }
        }
        val output = CrushingRecipes.output(block, metadata) ?: return null
        return CrushingRecipe(output, CrushingRecipe.Kind.NORMAL)
    }

    internal fun canCrush(
        block: Block,
        compressed: Boolean,
        metadata: Int? = null,
    ): Boolean =
        canCrushOre(block, metadata) ||
            CrushingRecipes.output(block, metadata) != null ||
            (compressed && CrushingRecipes.compressedOutput(block, metadata) != null)

    internal fun canCrushOre(block: Block, metadata: Int? = null): Boolean =
        block is OreBlock && (metadata == null || crushedOreForm(block.form(metadata)) != null)

    private fun crushedOreForm(form: MetalForm?): MetalForm? =
        when (form) {
            MetalForm.GRAVEL -> MetalForm.SMALL_SAND
            MetalForm.SAND -> MetalForm.SMALL_POWDER
            else -> null
        }
}

internal interface PoweredHammer : PoweredHarvestTool {
    val usableInMachines: Boolean
        get() = true
}

internal class CrushingRecipe(
    private val output: ItemStack,
    val kind: Kind,
) {
    enum class Kind {
        NORMAL,
        COMPRESSED,
        ORE,
    }

    fun roll(
        random: Random,
        fortune: Int,
    ): List<ItemStack> {
        val quantity =
            when (kind) {
                Kind.NORMAL -> 1
                Kind.COMPRESSED -> COMPRESSION_AMOUNT
                Kind.ORE ->
                    (BASE_ORE_FRAGMENTS + random.nextInt(2)) * fortuneMultiplier(random, fortune)
            }
        return buildList { addStackCopies(output, quantity) }
    }
}

private fun applyCrushing(event: HarvestDropsEvent, player: EntityPlayer, tool: ItemStack) {
    val recipe = harvestCrushingRecipe(event, tool) ?: return
    val powered = tool.item as? PoweredHammer
    if (
        tool.item is Hammer &&
            event.block.getBlockHardness(event.world, event.x, event.y, event.z) != 0f
    ) {
        tool.damageItem(1, player)
        if (tool.stackSize <= 0) player.destroyCurrentEquippedItem()
    }
    if (!event.isSilkTouching && (powered == null || powered.consumeHarvestEnergy(tool))) {
        replaceHarvestDrops(event, recipe)
    }
}

private fun harvestCrushingRecipe(event: HarvestDropsEvent, tool: ItemStack): CrushingRecipe? {
    val hammer = tool.item as? Hammer
    val oreOnly = tool.item is OreSmasher
    if (
        hammer == null &&
            tool.item !is PoweredHammer &&
            !oreOnly &&
            !TinkersHarvestModifier.SMASHING.isOn(tool)
    )
        return null
    return if (!oreOnly || Malleus.canCrushOre(event.block, event.blockMetadata)) {
        Malleus.crushingRecipe(event.block, event.blockMetadata, hammer?.compressed == true)
    } else null
}

private fun replaceHarvestDrops(event: HarvestDropsEvent, recipe: CrushingRecipe) {
    if (recipe.kind == CrushingRecipe.Kind.COMPRESSED) {
        event.drops.clear()
    } else {
        val original = Item.getItemFromBlock(event.block)
        event.drops.removeAll { stack ->
            stack.item == original || (event.block == Blocks.gravel && stack.item == Items.flint)
        }
    }
    event.drops.addAll(recipe.roll(event.world.rand, event.fortuneLevel))
}

internal open class Hammer(
    id: String,
    durability: Int,
    val compressed: Boolean = false,
) : Item() {
    val registryId = if (compressed) "compressed_$id" else id

    init {
        setUnlocalizedName("ooen.$registryId")
        setTextureName("ooen_malleus:$id")
        setMaxStackSize(1)
        setMaxDamage(durability)
        setFull3D()
    }

    override fun canHarvestBlock(
        block: Block,
        stack: ItemStack,
    ): Boolean = Malleus.canCrush(block, compressed)

    override fun getDigSpeed(
        stack: ItemStack,
        block: Block,
        metadata: Int,
    ): Float =
        if (Malleus.canCrush(block, compressed, metadata)) {
            CRUSHING_DIG_SPEED
        } else {
            super.getDigSpeed(stack, block, metadata)
        }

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
    override fun getColorFromItemStack(
        stack: ItemStack,
        pass: Int,
    ): Int = if (compressed) COMPRESSED_HAMMER_TINT else super.getColorFromItemStack(stack, pass)

    @SideOnly(Side.CLIENT)
    override fun getSubItems(
        item: Item,
        tab: CreativeTabs?,
        items: MutableList<ItemStack>,
    ) {
        if (creativeTab != null) super.getSubItems(item, tab, items)
    }
}
