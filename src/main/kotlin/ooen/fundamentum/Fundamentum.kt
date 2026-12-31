package ooen.fundamentum

import com.gtnewhorizon.gtnhlib.blockpos.BlockPos
import cpw.mods.fml.common.FMLCommonHandler
import cpw.mods.fml.common.Mod
import cpw.mods.fml.common.event.FMLLoadCompleteEvent
import cpw.mods.fml.common.event.FMLPostInitializationEvent
import cpw.mods.fml.common.event.FMLPreInitializationEvent
import cpw.mods.fml.common.eventhandler.SubscribeEvent
import cpw.mods.fml.common.gameevent.PlayerEvent
import cpw.mods.fml.common.registry.GameRegistry
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.creativetab.CreativeTabs
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemFood
import net.minecraft.item.ItemStack
import net.minecraft.world.World
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.event.AnvilUpdateEvent
import net.minecraftforge.event.world.BlockEvent.HarvestDropsEvent
import net.minecraftforge.oredict.OreDictionary
import ooen.Tags
import ooen.core.COMMON_DEPENDENCIES
import ooen.core.OoenAchievement
import ooen.core.OoenAchievements
import ooen.core.OoenConfigRegistry
import ooen.core.VanillaWood
import ooen.core.data.DataDirectory
import ooen.core.data.RefResolver
import ooen.core.registerNeiMetadata
import ooen.tool.PoweredHarvestTool
import ooen.tool.TinkersHarvestModifier
import ooen.tool.applyBookEnchantments
import ooen.vessel.VesselItem

@Mod(
    modid = "ooen_fundamentum",
    name = "Opera Omnia Ex Nihilo: Fundamentum",
    version = Tags.VERSION,
    acceptedMinecraftVersions = "[1.7.10]",
    dependencies = COMMON_DEPENDENCIES,
    guiFactory = "ooen.fundamentum.FundamentumGuiFactory",
)
object Fundamentum {
    // Forge resolves required mods before calling the instance factory.
    @Suppress("UnusedPrivateMember") // Forge invokes the instance factory reflectively.
    @JvmStatic
    @Mod.InstanceFactory
    private fun modInstance(): Fundamentum = this

    internal var barrelRenderType: Int = 0
        private set

    private val creativeTabPostProcessors = mutableListOf<(MutableList<ItemStack>) -> Unit>()

    internal fun addCreativeTabPostProcessor(processor: (MutableList<ItemStack>) -> Unit) {
        if (processor !in creativeTabPostProcessors) creativeTabPostProcessors.add(processor)
    }

    internal val creativeTab: CreativeTabs =
        object : CreativeTabs("ooen") {
            @SideOnly(Side.CLIENT) override fun getTabIconItem(): Item = crook

            @SideOnly(Side.CLIENT)
            override fun displayAllReleventItems(items: MutableList<ItemStack>) {
                val start = items.size
                super.displayAllReleventItems(items)
                val slice = items.subList(start, items.size)
                creativeTabPostProcessors.forEach { it(slice) }
            }
        }

    private val infestedLeaves = InfestedLeaves()
    private val crook =
        Crook()
            .setUnlocalizedName("ooen.crook")
            .setTextureName("ooen_fundamentum:crook_wood")
            .setCreativeTab(creativeTab)
    private val larva =
        Silkworm(infestedLeaves)
            .setUnlocalizedName("ooen.silkworm")
            .setTextureName("ooen_fundamentum:silkworm")
            .setCreativeTab(creativeTab)

    @Mod.EventHandler
    fun preInit(event: FMLPreInitializationEvent) {
        OoenConfigRegistry.register("fundamentum", FundamentumConfig::class.java)
        crook.maxDamage =
            (WOODEN_CROOK_DURABILITY * FundamentumConfig.crook.durabilityMultiplier)
                .toInt()
                .coerceAtLeast(1)
        if (event.side.isClient) barrelRenderType = BarrelRenderer.register()
        BarrelMilking.registerFluid()
        registerFuelPieces()
        GameRegistry.registerItem(larva, "silkworm")
        val cookedSilkworm =
            CookedSilkworm()
                .setUnlocalizedName("ooen.cooked_silkworm")
                .setTextureName("ooen_fundamentum:cooked_silkworm")
                .setCreativeTab(creativeTab)
        GameRegistry.registerItem(cookedSilkworm, "cooked_silkworm")
        GameRegistry.registerTileEntity(BarrelContents::class.java, "ooen_fundamentum:barrel")
        GameRegistry.registerBlock(infestedLeaves.setCreativeTab(creativeTab), "infested_leaves")
        GameRegistry.registerTileEntity(
            InfestedLeafData::class.java,
            "ooen_fundamentum:infested_leaf",
        )
        Crooks.registerBase(crook)
        Ash.register()
        for (wood in VanillaWood.entries) {
            val barrel = CompostBarrel(wood).setCreativeTab(creativeTab)
            GameRegistry.registerBlock(barrel, VesselItem::class.java, "barrel${wood.suffix}")
        }
        if (event.side.isClient) registerNeiMetadata("ooen_fundamentum", "barrel")
        MinecraftForge.EVENT_BUS.register(this)
        MinecraftForge.EVENT_BUS.register(BarrelMilking)
    }

    @Suppress("UnusedParameter") // Forge dispatches the handler by its event parameter type.
    @Mod.EventHandler
    fun registerOptionalCrooks(event: FMLPostInitializationEvent) {
        Crooks.registerOptional()
        OoenAchievements.register()
        FMLCommonHandler.instance().bus().register(OoenAchievementEvents)
    }

    @Suppress("UnusedParameter") // Forge dispatches the handler by its event parameter type.
    @Mod.EventHandler
    fun loadData(event: FMLLoadCompleteEvent) {
        DataDirectory.ensureAllDefaults()
        RefResolver.loadAliases()
        PlantInputs.load()
        BarrelMilking.registerBucket()
    }

    @SubscribeEvent
    fun enchantVessel(event: AnvilUpdateEvent) {
        val vessel = event.left?.item as? VesselItem ?: return
        event.applyBookEnchantments(vessel.enchantments)
    }

    @SubscribeEvent
    fun harvestLeaves(event: HarvestDropsEvent) {
        val player = event.harvester ?: return
        if (event.world.isRemote || player.capabilities.isCreativeMode || event.isSilkTouching) {
            return
        }
        if (event.block == infestedLeaves) return

        val item = Item.getItemFromBlock(event.block) ?: return
        if (!event.block.isLeaves(event.world, event.x, event.y, event.z)) {
            val leaf = ItemStack(item, 1, event.block.damageDropped(event.blockMetadata))
            if (!matchesOre(leaf, "treeLeaves")) return
        }
        if (!useCrook(player)) return

        event.drops.removeAll { it.item == item }
        // The original harvest is the first of Creatio's default rolls.
        repeat(FundamentumConfig.crook.extraRolls) {
            event.block
                .getDrops(
                    event.world,
                    event.x,
                    event.y,
                    event.z,
                    event.blockMetadata,
                    event.fortuneLevel,
                )
                .filterTo(event.drops) {
                    it.item == Items.apple || matchesOre(it, "treeSapling")
                }
        }
        val silkwormOdds = FundamentumConfig.crook.silkwormDropOdds
        if (silkwormOdds > 0 && event.world.rand.nextInt(silkwormOdds) == 0) {
            event.drops.add(ItemStack(larva))
        }
    }

    internal fun useCrook(player: EntityPlayer): Boolean {
        val tool = player.currentEquippedItem ?: return false
        val powered = tool.item as? PoweredCrook
        return when {
            powered != null -> {
                powered.consumeHarvestEnergy(tool)
            }

            TinkersHarvestModifier.CROOKING.isOn(tool) -> {
                true
            }

            tool.item is Crook -> {
                tool.damageItem(1, player)
                if (tool.stackSize <= 0) player.destroyCurrentEquippedItem()
                true
            }

            else -> {
                false
            }
        }
    }
}

internal interface PoweredCrook : PoweredHarvestTool

private class Silkworm(private val leaves: InfestedLeaves) : Item() {
    override fun onItemUse(
        stack: ItemStack,
        player: EntityPlayer,
        world: World,
        x: Int,
        y: Int,
        z: Int,
        side: Int,
        hitX: Float,
        hitY: Float,
        hitZ: Float,
    ): Boolean {
        val pos = BlockPos(x, y, z)
        return when {
            !player.canPlayerEdit(x, y, z, side, stack) || !leaves.canInfest(world, pos) -> {
                false
            }

            world.isRemote -> {
                true
            }

            !leaves.infest(world, pos) -> {
                false
            }

            else -> {
                if (!player.capabilities.isCreativeMode) stack.stackSize--
                OoenAchievements.grant(player, OoenAchievement.INFESTED_LEAVES)
                true
            }
        }
    }
}

private const val COOKED_SILKWORM_SATURATION = 0.6f
internal const val WOODEN_CROOK_DURABILITY = 64
internal const val CROOK_LEAF_DIG_SPEED = 4f

private class CookedSilkworm : ItemFood(2, COOKED_SILKWORM_SATURATION, false) {
    @SideOnly(Side.CLIENT)
    override fun getCreativeTabs(): Array<CreativeTabs> =
        arrayOf(Fundamentum.creativeTab, CreativeTabs.tabFood)

    override fun onFoodEaten(
        stack: ItemStack,
        world: World,
        player: EntityPlayer,
    ) {
        super.onFoodEaten(stack, world, player)
        OoenAchievements.grant(player, OoenAchievement.COOKED_SILKWORM)
    }
}

internal open class Crook(
    durability: Int = WOODEN_CROOK_DURABILITY,
    private val leafDigSpeed: Float = CROOK_LEAF_DIG_SPEED,
) : Item() {
    init {
        maxStackSize = 1
        setMaxDamage(
            (durability * FundamentumConfig.crook.durabilityMultiplier).toInt().coerceAtLeast(1)
        )
    }

    override fun getDigSpeed(
        stack: ItemStack,
        block: Block,
        meta: Int,
    ): Float = if (block.material == Material.leaves) leafDigSpeed else 1.0f
}

private fun matchesOre(
    stack: ItemStack,
    oreName: String,
): Boolean =
    OreDictionary.getOres(oreName, false).any { OreDictionary.itemMatches(it, stack, false) }

private object OoenAchievementEvents {
    private val witchWaterBuckets: Set<Item> by lazy {
        setOfNotNull(
            GameRegistry.findItem("ooen_transmutatio", "witch_water_bucket"),
            GameRegistry.findItem("ooen_transmutatio", "porcelain_witch_water_bucket"),
        )
    }

    @SubscribeEvent
    fun onItemCrafted(event: PlayerEvent.ItemCraftedEvent) {
        if (event.crafting?.item is Crook) {
            OoenAchievements.grant(event.player, OoenAchievement.CROOK)
        }
    }

    @SubscribeEvent
    fun onItemSmelted(event: PlayerEvent.ItemSmeltedEvent) {
        if (event.smelting?.item is Crook) {
            OoenAchievements.grant(event.player, OoenAchievement.CROOK)
        }
    }

    @SubscribeEvent
    fun onItemPickup(event: PlayerEvent.ItemPickupEvent) {
        val item = event.pickedUp?.entityItem?.item ?: return
        if (item in witchWaterBuckets) {
            OoenAchievements.grant(event.player, OoenAchievement.WITCH_WATER)
        }
    }
}
