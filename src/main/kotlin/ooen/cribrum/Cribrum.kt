package ooen.cribrum

import cpw.mods.fml.common.FMLCommonHandler
import cpw.mods.fml.common.Mod
import cpw.mods.fml.common.event.FMLLoadCompleteEvent
import cpw.mods.fml.common.event.FMLPostInitializationEvent
import cpw.mods.fml.common.event.FMLPreInitializationEvent
import cpw.mods.fml.common.eventhandler.SubscribeEvent
import cpw.mods.fml.common.gameevent.PlayerEvent
import cpw.mods.fml.common.registry.EntityRegistry
import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.block.Block
import net.minecraft.enchantment.Enchantment
import net.minecraft.init.Blocks
import net.minecraft.item.ItemStack
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.event.AnvilUpdateEvent
import net.minecraftforge.event.entity.player.AnvilRepairEvent
import net.minecraftforge.oredict.OreDictionary
import net.minecraftforge.oredict.RecipeSorter
import ooen.Tags
import ooen.core.COMMON_DEPENDENCIES
import ooen.core.OoenAchievement
import ooen.core.OoenAchievements
import ooen.core.OoenConfigRegistry
import ooen.core.SIEVE_NEI_HEIGHT
import ooen.core.VanillaWood
import ooen.core.data.RecipeSystem
import ooen.core.data.RefResolver
import ooen.core.data.StreamingJson
import ooen.core.netheriteIngots
import ooen.core.registerNeiMetadata
import ooen.fundamentum.Fundamentum
import ooen.tool.applyBookEnchantments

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
    guiFactory = "ooen.cribrum.CribrumGuiFactory",
)
object Cribrum {
    @Suppress("UnusedPrivateMember") // Forge invokes the instance factory reflectively.
    @JvmStatic
    @Mod.InstanceFactory
    private fun modInstance(): Cribrum = this

    internal val mesh = StringMesh()
    internal val sieveRange: Int
        get() = CribrumConfig.sieve.sieveRange

    internal val simultaneousSieves: Boolean
        get() = CribrumConfig.sieve.simultaneousSieves

    internal val simultaneousCompressedSieves: Boolean
        get() = CribrumConfig.sieve.simultaneousCompressedSieves

    internal val automatedHandSieves: Boolean
        get() = CribrumConfig.sieve.automatedHandSieves

    internal val limitAutomatedHandSieves: Boolean
        get() = CribrumConfig.sieve.limitAutomatedHandSieves

    internal var netheriteAvailable = false
        private set

    @Mod.EventHandler
    fun preInit(event: FMLPreInitializationEvent) {
        OoenConfigRegistry.register("cribrum", CribrumConfig::class.java)
        if (event.side.isClient) {
            SieveRenderer.register()
            StrainerRenderer.register()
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
        registerSeeds()
        MinecraftForge.EVENT_BUS.register(this)
        MinecraftForge.EVENT_BUS.register(CribrumAchievementEvents)
        FMLCommonHandler.instance().bus().register(CribrumAchievementEvents)
        RecipeSorter.register(
            "ooen_cribrum:mesh_upgrade",
            MeshUpgradeRecipe::class.java,
            RecipeSorter.Category.SHAPED,
            "after:forge:shapedore before:minecraft:shapeless",
        )
        registerMeshUpgradeRecipeType()
        GameRegistry.registerTileEntity(SieveMeshData::class.java, "ooen_cribrum:sieve_mesh")
        registerSieves()
        registerStrainers()
    }

    internal fun registerMeshUpgradeRecipeType() {
        RecipeSystem.registerCustomType("mesh_upgrade") { entry, location ->
            applyMeshUpgradeEntry(
                entry.extra["tier"],
                entry.extra["material"],
                entry.required,
                location,
            )
        }
    }

    private fun applyMeshUpgradeEntry(
        tierName: String?,
        materialRef: String?,
        required: Boolean,
        location: String,
    ): Boolean {
        val tier = tierName?.let { name -> MeshTier.entries.firstOrNull { it.name == name } }
        val resolved =
            if (tier?.previous() != null && materialRef != null) {
                RefResolver.resolveIngredient(materialRef)
            } else {
                null
            }
        return if (tier != null && tier.previous() != null && resolved != null) {
            registerUpgrade(tier, resolved)
            true
        } else {
            val message =
                when {
                    tierName == null || materialRef == null ->
                        "mesh_upgrade requires tier and material"
                    tier?.previous() == null -> "Invalid mesh_upgrade tier: $tierName"
                    else -> "Unresolved mesh_upgrade material: $materialRef"
                }
            if (required || tier?.previous() == null) StreamingJson.reportError(location, message)
            false
        }
    }

    @Suppress("UnusedParameter") // Forge dispatches the handler by its event parameter type.
    @Mod.EventHandler
    fun registerBackportRecipes(event: FMLPostInitializationEvent) {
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
        }
    }

    @SubscribeEvent
    fun enchantMesh(event: AnvilUpdateEvent) {
        if (CribrumConfig.sieve.enableMeshEnchanting && event.left?.item == mesh) {
            event.applyBookEnchantments(MESH_ENCHANTMENTS)
        }
    }

    @Suppress("UnusedParameter") // Forge dispatches the handler by its event parameter type.
    @Mod.EventHandler
    fun onLoadComplete(event: FMLLoadCompleteEvent) {
        SieveRecipes.load()
        netheriteAvailable = netheriteIngots().isNotEmpty()
    }

    private fun registerUpgrade(
        tier: MeshTier,
        material: Any,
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

private object CribrumAchievementEvents {
    @SubscribeEvent
    fun onAnvilEnchantMesh(event: AnvilRepairEvent) {
        val output = event.output ?: return
        if (output.item === Cribrum.mesh && output.isItemEnchanted) {
            OoenAchievements.grant(event.entityPlayer, OoenAchievement.ENCHANTED_MESH)
        }
    }

    @SubscribeEvent
    fun onItemCrafted(event: PlayerEvent.ItemCraftedEvent) {
        val crafted = event.crafting ?: return
        val item = crafted.item ?: return
        val block = Block.getBlockFromItem(item)
        when {
            block is Sieve -> {
                OoenAchievements.grant(event.player, OoenAchievement.SIEVE)
                if (block.compressed) {
                    OoenAchievements.grant(event.player, OoenAchievement.COMPRESSED_SIEVE)
                }
            }

            item is StringMesh -> {
                MeshTier.fromMetadata(crafted.itemDamage)?.achievement()?.let {
                    OoenAchievements.grant(event.player, it)
                }
                if (crafted.isItemEnchanted) {
                    OoenAchievements.grant(event.player, OoenAchievement.ENCHANTED_MESH)
                }
            }
        }
    }
}
