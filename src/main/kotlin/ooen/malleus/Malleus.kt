package ooen.malleus

import cpw.mods.fml.common.FMLCommonHandler
import cpw.mods.fml.common.Mod
import cpw.mods.fml.common.event.FMLLoadCompleteEvent
import cpw.mods.fml.common.event.FMLPostInitializationEvent
import cpw.mods.fml.common.event.FMLPreInitializationEvent
import cpw.mods.fml.common.eventhandler.SubscribeEvent
import cpw.mods.fml.common.gameevent.PlayerEvent
import cpw.mods.fml.common.registry.EntityRegistry
import cpw.mods.fml.common.registry.GameRegistry
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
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
import net.minecraftforge.event.world.BlockEvent.BreakEvent
import net.minecraftforge.event.world.BlockEvent.HarvestDropsEvent
import ooen.Tags
import ooen.core.COMMON_DEPENDENCIES
import ooen.core.OoenAchievement
import ooen.core.OoenAchievements
import ooen.core.OoenConfigRegistry
import ooen.core.netheriteIngots
import ooen.fundamentum.Fundamentum
import ooen.tool.PoweredHarvestTool
import ooen.tool.TinkersHarvestModifier
import ooen.tool.ToolTier
import ooen.tool.applyBookEnchantments

private const val DEEPSLATE_TINT = 0x4A4A4F
private const val BLACKSTONE_TINT = 0x20131C
private const val STONE_HAMMER_DURABILITY = 128
private const val IRON_HAMMER_DURABILITY = 512
private const val HIGH_TIER_HAMMER_DURABILITY = 4096
private val CRUSHING_DIG_SPEED: Float
    get() = MalleusConfig.hammerDigSpeed
private const val NETHERRACK_TINT = 0xB84E55
private const val END_STONE_TINT = 0xFFF5B8
private const val COMPRESSED_HAMMER_TINT = 0xB0B0B0
private const val NO_HAMMER_TINT = 0xFFFFFF

@Mod(
    modid = "ooen_malleus",
    name = "Opera Omnia Ex Nihilo: Malleus",
    version = Tags.VERSION,
    acceptedMinecraftVersions = "[1.7.10]",
    dependencies =
        "required-after:ooen_fundamentum;required-after:ooen_materia;$COMMON_DEPENDENCIES",
    guiFactory = "ooen.malleus.MalleusGuiFactory",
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
            val id = "${tier.idPrefix}_hammer"
            listOf(
                Hammer(id, durability),
                Hammer(
                    id,
                    durability,
                    compressed = true,
                    texture = "compressed_$id",
                    tint = NO_HAMMER_TINT,
                ),
            )
        }
    private val dust =
        (object : Block(Material.sand) {})
            .setBlockName("ooen.dust")
            .setBlockTextureName("ooen_malleus:dust")
            .setHardness(0.5f)
            .setStepSound(Block.soundTypeSand)

    internal val dustItem: Item?
        get() = Item.getItemFromBlock(dust) ?: GameRegistry.findItem("ooen_malleus", "dust")

    @Mod.EventHandler
    fun preInit(event: FMLPreInitializationEvent) {
        OoenConfigRegistry.register("malleus", MalleusConfig::class.java)
        for (variants in hammers.values) {
            for (hammer in variants) {
                hammer.maxDamage =
                    (hammer.maxDamage * MalleusConfig.hammerDurabilityMultiplier)
                        .toInt()
                        .coerceAtLeast(1)
            }
        }
        GameRegistry.registerBlock(dust.setCreativeTab(Fundamentum.creativeTab), "dust")
        registerCrushedRock("crushed_netherrack", NETHERRACK_TINT)
        registerCrushedRock("crushed_end_stone", END_STONE_TINT)
        MinecraftForge.EVENT_BUS.register(this)
        FMLCommonHandler.instance().bus().register(MalleusAchievementEvents)
        GameRegistry.registerItem(ChickenStick, "chicken_stick")
        BatZapper.register()
        Sawdust.register()
        registerIceShard()
        EntityRegistry.registerModEntity(
            AngryChicken::class.java,
            "AngryChicken",
            0,
            this,
            64,
            3,
            true,
        )
        MinecraftForge.EVENT_BUS.register(ChickenStickEvents)
        if (event.side.isClient) AngryChickenRenderer.register()
        for ((tier, variants) in hammers) registerHammers(variants, tier.material)
        val smasher = OreSmasher()
        GameRegistry.registerItem(smasher, "ore_smasher")
    }

    private fun registerHammers(
        variants: List<Hammer>,
        material: String?,
    ) {
        for (variant in variants) GameRegistry.registerItem(variant, variant.registryId)
        if (material == null) return
        for (variant in variants) variant.setCreativeTab(Fundamentum.creativeTab)
    }

    @Suppress("UnusedParameter") // Forge dispatches the handler by its event parameter type.
    @Mod.EventHandler
    fun registerDeorumRecipes(event: FMLPostInitializationEvent) {
        registerBackportedCrushedRock("deepslate", DEEPSLATE_TINT)
        registerBackportedCrushedRock("blackstone", BLACKSTONE_TINT)
    }

    private fun registerBackportedCrushedRock(
        base: String,
        tint: Int,
    ) {
        if (Block.blockRegistry.containsKey("etfuturum:$base")) {
            registerCrushedRock("crushed_$base", tint)
        }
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
        Sawdust.conversionToMekanism()
        if (netheriteIngots().isNotEmpty()) {
            for (hammer in hammers.getValue(ToolTier.NETHERITE)) {
                hammer.setCreativeTab(Fundamentum.creativeTab)
            }
        }
    }

    @SubscribeEvent
    fun enchantHammer(event: AnvilUpdateEvent) {
        val item = event.left?.item ?: return
        if (item is Hammer || item is PoweredHammer || item is OreSmasher) {
            event.applyBookEnchantments(listOf(Enchantment.fortune, Enchantment.efficiency))
        }
    }

    @SubscribeEvent
    fun recordBrokenMetadata(event: BreakEvent) {
        if (!event.world.isRemote && event.player?.currentEquippedItem?.item is Hammer) {
            lastBrokenBlock =
                BrokenBlock(
                    event.world.provider.dimensionId,
                    event.x,
                    event.y,
                    event.z,
                    event.blockMetadata,
                )
        }
    }

    @SubscribeEvent
    fun crushHarvest(event: HarvestDropsEvent) {
        val player = event.harvester ?: return
        if (!event.world.isRemote && !player.capabilities.isCreativeMode) {
            val tool = player.currentEquippedItem ?: return
            if (tool.item == ChickenStick) {
                ChickenStick.harvest(event)
            } else {
                applyCrushing(event, player, tool)
            }
        }
    }
}

internal interface PoweredHammer : PoweredHarvestTool {
    val usableInMachines: Boolean
        get() = true
}

private fun applyCrushing(
    event: HarvestDropsEvent,
    player: EntityPlayer,
    tool: ItemStack,
) {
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
        OoenAchievements.grant(player, OoenAchievement.HAMMER)
        if (recipe.kind == CrushingRecipe.Kind.COMPRESSED) {
            OoenAchievements.grant(player, OoenAchievement.COMPRESSED_HAMMER)
        }
        val dust = Malleus.dustItem
        if (dust != null && event.drops.any { it.item === dust }) {
            OoenAchievements.grant(player, OoenAchievement.DUST)
        }
        if (tool.item is OreSmasher) {
            OoenAchievements.grant(player, OoenAchievement.ORE_SMASHER)
        }
    }
}

private fun harvestCrushingRecipe(
    event: HarvestDropsEvent,
    tool: ItemStack,
): CrushingRecipe? {
    val hammer = tool.item as? Hammer
    val oreOnly = tool.item is OreSmasher
    val supportedTool = hammer != null || tool.item is PoweredHammer || oreOnly
    if (!supportedTool && !TinkersHarvestModifier.SMASHING.isOn(tool)) return null
    return if (!oreOnly || CrushingRecipes.canCrushOre(event.block, event.blockMetadata)) {
        CrushingRecipes.find(event.block, event.blockMetadata, hammer?.compressed == true)
    } else {
        null
    }
}

private fun replaceHarvestDrops(
    event: HarvestDropsEvent,
    recipe: CrushingRecipe,
) {
    if (recipe.kind == CrushingRecipe.Kind.COMPRESSED) {
        event.drops.clear()
    } else if (recipe.hasPrimaryOutput) {
        val original = Item.getItemFromBlock(event.block)
        val normalDrop =
            event.block.getItemDropped(event.blockMetadata, event.world.rand, event.fortuneLevel)
        val slabDrop =
            if (event.block == Blocks.double_stone_slab) {
                Item.getItemFromBlock(Blocks.stone_slab)
            } else {
                null
            }
        event.drops.removeAll { stack ->
            stack.item == original ||
                (normalDrop != null && stack.item == normalDrop) ||
                (slabDrop != null && stack.item == slabDrop) ||
                (event.block == Blocks.gravel && stack.item == Items.flint)
        }
    }
    event.drops.addAll(recipe.roll(event.world.rand, event.fortuneLevel))
}

private data class BrokenBlock(
    val dimension: Int,
    val x: Int,
    val y: Int,
    val z: Int,
    val metadata: Int,
) {
    fun matches(
        dim: Int,
        bx: Int,
        by: Int,
        bz: Int,
    ): Boolean = dimension == dim && x == bx && y == by && z == bz
}

private var lastBrokenBlock: BrokenBlock? = null

private fun consumeBrokenMetadata(
    world: World,
    x: Int,
    y: Int,
    z: Int,
): Int {
    val recorded = lastBrokenBlock
    return if (recorded != null && recorded.matches(world.provider.dimensionId, x, y, z)) {
        lastBrokenBlock = null
        recorded.metadata
    } else {
        world.getBlockMetadata(x, y, z)
    }
}

internal open class Hammer(
    id: String,
    durability: Int,
    val compressed: Boolean = false,
    texture: String = id,
    private val tint: Int = if (compressed) COMPRESSED_HAMMER_TINT else NO_HAMMER_TINT,
) : Item() {
    val registryId = if (compressed) "compressed_$id" else id

    init {
        setUnlocalizedName("ooen.$registryId")
        setTextureName("ooen_malleus:$texture")
        setMaxStackSize(1)
        setMaxDamage(durability)
        setFull3D()
    }

    override fun canHarvestBlock(
        block: Block,
        stack: ItemStack,
    ): Boolean = CrushingRecipes.canCrush(block, compressed)

    override fun getDigSpeed(
        stack: ItemStack,
        block: Block,
        metadata: Int,
    ): Float =
        if (CrushingRecipes.canCrush(block, compressed, metadata)) {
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
        val metadata = consumeBrokenMetadata(world, x, y, z)
        val handledOnHarvest =
            user is EntityPlayer &&
                block.canHarvestBlock(user, metadata) &&
                CrushingRecipes.find(block, metadata, compressed) != null
        if (!world.isRemote && !handledOnHarvest && block.getBlockHardness(world, x, y, z) != 0f) {
            stack.damageItem(1, user)
        }
        return true
    }

    @SideOnly(Side.CLIENT)
    override fun getColorFromItemStack(
        stack: ItemStack,
        pass: Int,
    ): Int = tint

    @SideOnly(Side.CLIENT)
    override fun getSubItems(
        item: Item,
        tab: CreativeTabs?,
        items: MutableList<ItemStack>,
    ) {
        if (creativeTab != null) super.getSubItems(item, tab, items)
    }
}

private object MalleusAchievementEvents {
    @SubscribeEvent
    fun onItemCrafted(event: PlayerEvent.ItemCraftedEvent) {
        val item = event.crafting?.item ?: return
        when {
            item is Hammer && item.compressed -> {
                OoenAchievements.grant(event.player, OoenAchievement.COMPRESSED_HAMMER)
            }

            item is OreSmasher -> {
                OoenAchievements.grant(event.player, OoenAchievement.ORE_SMASHER)
            }
        }
    }

    @SubscribeEvent
    fun onItemPickup(event: PlayerEvent.ItemPickupEvent) {
        val stack = event.pickedUp?.entityItem ?: return
        val dust = Malleus.dustItem
        if (stack.item === ChickenStick) {
            OoenAchievements.grant(event.player, OoenAchievement.CHICKEN_STICK)
        } else if (dust != null && stack.item === dust) {
            OoenAchievements.grant(event.player, OoenAchievement.DUST)
        }
    }
}
