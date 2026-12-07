package ooen.cribrum

import com.gtnewhorizon.gtnhlib.blockstate.registry.BlockPropertyRegistry
import cpw.mods.fml.common.Mod
import cpw.mods.fml.common.event.FMLLoadCompleteEvent
import cpw.mods.fml.common.event.FMLPostInitializationEvent
import cpw.mods.fml.common.event.FMLPreInitializationEvent
import cpw.mods.fml.common.eventhandler.SubscribeEvent
import cpw.mods.fml.common.registry.EntityRegistry
import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.enchantment.Enchantment
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.ItemStack
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.common.config.Configuration
import net.minecraftforge.event.AnvilUpdateEvent
import net.minecraftforge.oredict.OreDictionary
import net.minecraftforge.oredict.RecipeSorter
import net.minecraftforge.oredict.ShapedOreRecipe
import ooen.Tags
import ooen.core.COMMON_DEPENDENCIES
import ooen.core.SIEVE_NEI_HEIGHT
import ooen.core.netheriteIngots
import ooen.core.registerNeiMetadata
import ooen.fundamentum.Fundamentum
import ooen.fundamentum.VanillaWood
import ooen.tool.applyBookEnchantments

private const val DEFAULT_SIEVE_RANGE = 2
private const val MAX_SIEVE_RANGE = 6

private const val PEBBLE_TRACKING_RANGE = 64
private const val PEBBLE_TRACKING_INTERVAL = 10

// The vanilla 1.7.10 fishing enchantment (Luck of the Sea).
internal val LUCK_OF_THE_SEA: Enchantment
    get() = Enchantment.field_151370_z

internal val MESH_ENCHANTMENTS =
    listOf(Enchantment.fortune, Enchantment.efficiency, LUCK_OF_THE_SEA)

@Mod(
    modid = "ooen_cribrum",
    name = "Opera Omnia Ex Nihilo: Cribrum",
    version = Tags.VERSION,
    acceptedMinecraftVersions = "[1.7.10]",
    dependencies =
        "required-after:ooen_fundamentum;required-after:ooen_malleus;required-after:ooen_materia;$COMMON_DEPENDENCIES",
)
object Cribrum {
    @Suppress("UnusedPrivateMember") // Forge invokes the instance factory reflectively.
    @JvmStatic
    @Mod.InstanceFactory
    private fun modInstance(): Cribrum = this

    private val mesh = StringMesh()
    internal var sieveRange = DEFAULT_SIEVE_RANGE
        private set

    internal var simultaneousSieves = true
        private set

    internal var simultaneousCompressedSieves = true
        private set

    internal var automatedHandSieves = false
        private set

    internal var limitAutomatedHandSieves = true
        private set

    internal var netheriteAvailable = false
        private set

    internal var sieveRenderType: Int = 0
        private set

    internal var strainerRenderType: Int = 0
        private set

    @Mod.EventHandler
    fun preInit(event: FMLPreInitializationEvent) {
        loadSieveSettings(Configuration(event.suggestedConfigurationFile))
        BlockPropertyRegistry.registerProperty(Sieve::class.java, SieveStage)
        if (event.side.isClient) {
            sieveRenderType = SieveRenderer.register()
            strainerRenderType = StrainerRenderer.register()
            registerNeiMetadata("ooen_cribrum", "sieve", SIEVE_NEI_HEIGHT)
        }
        mesh.setCreativeTab(Fundamentum.creativeTab)
        GameRegistry.registerItem(mesh, "string_mesh")
        val pebble = StonePebble()
        pebble
            .setUnlocalizedName("ooen.stone_pebble")
            .setTextureName("ooen_cribrum:stone_pebble")
            .setCreativeTab(Fundamentum.creativeTab)
        GameRegistry.registerItem(pebble, "stone_pebble")
        EntityRegistry.registerModEntity(
            ThrownPebble::class.java,
            "thrown_pebble",
            0,
            this,
            PEBBLE_TRACKING_RANGE,
            PEBBLE_TRACKING_INTERVAL,
            true,
        )
        if (event.side.isClient) pebble.registerRenderer()
        GameRegistry.addShapedRecipe(ItemStack(Blocks.cobblestone), "PP", "PP", 'P', pebble)
        registerSeeds()
        MinecraftForge.EVENT_BUS.register(this)
        RecipeSorter.register(
            "ooen_cribrum:mesh_upgrade",
            MeshUpgradeRecipe::class.java,
            RecipeSorter.Category.SHAPED,
            "after:forge:shapedore before:minecraft:shapeless",
        )
        GameRegistry.registerTileEntity(SieveMeshData::class.java, "ooen_cribrum:sieve_mesh")
        GameRegistry.addRecipe(
            ShapedOreRecipe(
                ItemStack(mesh),
                " S ",
                "SWS",
                " S ",
                'S',
                Items.string,
                'W',
                Items.stick,
            )
        )
        registerUpgrade(MeshTier.FLINT, ItemStack(Items.flint))
        registerUpgrade(MeshTier.IRON, ItemStack(Items.iron_ingot))
        registerUpgrade(MeshTier.GOLD, ItemStack(Items.gold_ingot))
        registerUpgrade(MeshTier.DIAMOND, ItemStack(Items.diamond))
        registerUpgrade(MeshTier.EMERALD, ItemStack(Items.emerald))
        registerSieves()
        registerStrainers()
    }

    private fun loadSieveSettings(config: Configuration) {
        sieveRange =
            config.getInt(
                "sieveRange",
                "sieve",
                DEFAULT_SIEVE_RANGE,
                0,
                MAX_SIEVE_RANGE,
                "Horizontal radius for operating neighboring sieves.",
            )
        simultaneousSieves =
            config.getBoolean(
                "simultaneousSieves",
                "sieve",
                true,
                "Operate adjacent standard sieves together.",
            )
        simultaneousCompressedSieves =
            config.getBoolean(
                "simultaneousCompressedSieves",
                "sieve",
                true,
                "Operate adjacent compressed sieves together.",
            )
        automatedHandSieves =
            config.getBoolean(
                "automatedHandSieves",
                "sieve",
                false,
                "Allow fake players to use hand sieves.",
            )
        limitAutomatedHandSieves =
            config.getBoolean(
                "limitAutomatedHandSieves",
                "sieve",
                true,
                "Limit fake players to one hand sieve per click.",
            )
        if (config.hasChanged()) config.save()
    }

    @Suppress("UnusedParameter")
    @Mod.EventHandler
    fun registerBackportRecipes(event: FMLPostInitializationEvent) {
        val seeds = GameRegistry.findItem("ooen_cribrum", "grass_seeds") ?: return
        GameRegistry.findBlock("etfuturum", "moss_block")?.let { moss ->
            GameRegistry.addRecipe(ItemStack(moss), "SS", "SS", 'S', seeds)
        }
        registerNyliumSpores()
        registerStonePebbles()
    }

    private fun registerSeeds() {
        GameRegistry.registerItem(
            DirtConversionItem(Blocks.grass, "grass_seeds", "ooen_cribrum:grass_seeds"),
            "grass_seeds",
        )
        GameRegistry.registerItem(
            DirtConversionItem(
                Blocks.mycelium,
                "mycelium_spores",
                "ooen_cribrum:mycelium_spores",
            ),
            "mycelium_spores",
        )
        for (crop in CropSeed.Crop.entries) {
            val seed = CropSeed(crop)
            GameRegistry.registerItem(seed, crop.id)
            OreDictionary.registerOre("listAllseed", seed)
        }
        for (wood in VanillaWood.entries) {
            val id = "${wood.name.lowercase()}_seeds"
            GameRegistry.registerItem(
                TreeSeed(id, "ooen_cribrum:$id", listOf(Blocks.sapling), wood.metadata),
                id,
            )
        }
    }

    private fun registerSieves() {
        for (wood in VanillaWood.entries) {
            val sieve = Sieve(mesh, wood).setCreativeTab(Fundamentum.creativeTab)
            GameRegistry.registerBlock(sieve, "sieve${wood.suffix}")
            GameRegistry.addRecipe(
                ShapedOreRecipe(
                    ItemStack(sieve),
                    "P P",
                    "PPP",
                    "S S",
                    'P',
                    ItemStack(Blocks.planks, 1, wood.metadata),
                    'S',
                    Items.stick,
                )
            )
        }
    }

    @SubscribeEvent
    fun enchantMesh(event: AnvilUpdateEvent) {
        if (event.left.item == mesh) {
            event.applyBookEnchantments(MESH_ENCHANTMENTS)
        }
    }

    @Suppress("UnusedParameter") // Forge dispatches the handler by its event parameter type.
    @Mod.EventHandler
    fun onLoadComplete(event: FMLLoadCompleteEvent) {
        SieveRecipes.load()
        val ingots = netheriteIngots()
        netheriteAvailable = ingots.isNotEmpty()
        for (ingot in ingots) registerUpgrade(MeshTier.NETHERITE, ingot)
    }

    private fun registerUpgrade(
        tier: MeshTier,
        material: ItemStack,
    ) {
        val previous = requireNotNull(tier.previous())
        GameRegistry.addRecipe(
            MeshUpgradeRecipe(
                ItemStack(mesh, 1, tier.metadata),
                material,
                ItemStack(mesh, 1, previous.metadata),
            )
        )
    }
}
