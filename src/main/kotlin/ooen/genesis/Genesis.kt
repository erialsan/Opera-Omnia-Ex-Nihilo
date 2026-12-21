package ooen.genesis

import cpw.mods.fml.common.FMLCommonHandler
import cpw.mods.fml.common.Mod
import cpw.mods.fml.common.event.FMLPreInitializationEvent
import cpw.mods.fml.common.eventhandler.SubscribeEvent
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent
import java.util.*
import net.minecraft.block.Block
import net.minecraft.entity.boss.EntityDragon
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.entity.player.EntityPlayerMP
import net.minecraft.init.Blocks
import net.minecraft.item.ItemStack
import net.minecraft.world.World
import net.minecraft.world.WorldServer
import net.minecraft.world.WorldType
import net.minecraft.world.biome.BiomeGenBase
import net.minecraft.world.biome.WorldChunkManager
import net.minecraft.world.biome.WorldChunkManagerHell
import net.minecraft.world.chunk.Chunk
import net.minecraft.world.chunk.IChunkProvider
import net.minecraft.world.gen.ChunkProviderEnd
import net.minecraft.world.gen.ChunkProviderFlat
import net.minecraft.world.gen.ChunkProviderHell
import net.minecraft.world.gen.feature.WorldGenForest
import net.minecraft.world.gen.feature.WorldGenTaiga2
import net.minecraft.world.gen.feature.WorldGenTrees
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.common.config.Configuration
import net.minecraftforge.event.world.WorldEvent
import ooen.Tags
import ooen.core.COMMON_DEPENDENCIES
import ooen.vita.Vita

private const val START_XZ = 8
private const val DIRT_Y = 64
private const val END_ARENA_Y = 63
private const val CHUNK_COORDINATE_SHIFT = 4
private const val STARTER_TORCH_RECEIVED = "ooen_genesis:starter_torch_received"
private const val STARTER_CAN_RECEIVED = "ooen_genesis:starter_can_received"

@Mod(
    modid = "ooen_genesis",
    name = "Opera Omnia Ex Nihilo: Genesis",
    version = Tags.VERSION,
    acceptedMinecraftVersions = "[1.7.10]",
    dependencies = "required-after:ooen_vita;$COMMON_DEPENDENCIES",
)
object Genesis {
    private val skyblock = SkyblockWorldType()
    private var newWorldVoidNether = true
    private var newWorldVoidEnd = true
    private var newWorldNetherFortresses = false
    private var startingTorch = false
    private var startingWateringCan = true
    private var spawnTree = "oak"

    @Suppress("UnusedPrivateMember") // Forge invokes the instance factory reflectively.
    @JvmStatic
    @Mod.InstanceFactory
    private fun modInstance(): Genesis = this

    @Mod.EventHandler
    fun preInit(event: FMLPreInitializationEvent) {
        val config = Configuration(event.suggestedConfigurationFile)
        newWorldVoidNether =
            config.getBoolean(
                "voidNether",
                "world",
                true,
                "Use empty Nether terrain when creating a new Void World.",
            )
        newWorldVoidEnd =
            config.getBoolean(
                "voidEnd",
                "world",
                true,
                "Keep only a central dragon arena in the End of a new Void World.",
            )
        newWorldNetherFortresses =
            config.getBoolean(
                "netherFortresses",
                "world",
                false,
                "Generate Nether fortresses in the empty Nether of a new Void World.",
            )
        startingTorch =
            config.getBoolean(
                "startingTorch",
                "world",
                false,
                "Give a torch when first joining a Void World.",
            )
        startingWateringCan =
            config.getBoolean(
                "startingWateringCan",
                "world",
                true,
                "Give a filled watering can when first joining a Void World.",
            )
        spawnTree =
            config.getString(
                "spawnTree",
                "world",
                "oak",
                "Tree at the Void World spawn: oak, birch or spruce.",
            )
        val forgivingVoid = ForgivingVoid(config)
        if (config.hasChanged()) config.save()
        MinecraftForge.EVENT_BUS.register(this)
        FMLCommonHandler.instance().bus().register(this)
        if (forgivingVoid.enabled) {
            MinecraftForge.EVENT_BUS.register(forgivingVoid)
            FMLCommonHandler.instance().bus().register(forgivingVoid)
        }
    }

    @SubscribeEvent
    fun createVoidDimensions(event: WorldEvent.Load) {
        val world = event.world as? WorldServer ?: return
        if (world.worldInfo.terrainType !== skyblock) return
        val settings = VoidDimensionSettings.load(world.mapStorage) ?: return
        val chunks = world.theChunkProviderServer
        val generatorType = chunks.currentChunkProvider?.javaClass
        when {
            settings.voidNether &&
                world.provider.dimensionId == -1 &&
                generatorType == ChunkProviderHell::class.java -> {
                chunks.currentChunkProvider =
                    if (settings.netherFortresses) {
                        FortressChunkProvider(world)
                    } else {
                        VoidChunkProvider(world, BiomeGenBase.hell)
                    }
            }

            settings.voidEnd &&
                world.provider.dimensionId == 1 &&
                generatorType == ChunkProviderEnd::class.java -> {
                chunks.currentChunkProvider =
                    VoidChunkProvider(world, BiomeGenBase.sky, dragonArena = true)
            }
        }
    }

    @SubscribeEvent
    fun giveStarterItems(event: PlayerLoggedInEvent) {
        val player = event.player as? EntityPlayerMP ?: return
        if (player.serverForPlayer.worldInfo.terrainType !== skyblock) return

        val data = player.entityData
        val persisted = data.getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG)
        if (startingWateringCan && !persisted.getBoolean(STARTER_CAN_RECEIVED)) {
            persisted.setBoolean(
                STARTER_CAN_RECEIVED,
                giveStarterItem(player, Vita.starterWateringCan()),
            )
        }
        if (startingTorch && !persisted.getBoolean(STARTER_TORCH_RECEIVED)) {
            persisted.setBoolean(
                STARTER_TORCH_RECEIVED,
                giveStarterItem(player, ItemStack(Blocks.torch)),
            )
        }
        data.setTag(EntityPlayer.PERSISTED_NBT_TAG, persisted)
    }

    private fun giveStarterItem(
        player: EntityPlayerMP,
        item: ItemStack,
    ): Boolean {
        if (player.inventory.addItemStackToInventory(item)) return true
        val dropped = player.dropPlayerItemWithRandomChoice(item, false) ?: return false
        dropped.delayBeforeCanPickup = 0
        return true
    }

    @SubscribeEvent
    fun createSpawn(event: WorldEvent.CreateSpawnPosition) {
        val world = event.world as? WorldServer ?: return
        if (world.provider.dimensionId != 0 || world.worldInfo.terrainType !== skyblock) return

        val startChunk = START_XZ shr CHUNK_COORDINATE_SHIFT
        world.chunkProvider.loadChunk(startChunk, startChunk)
        world.setBlock(START_XZ, DIRT_Y, START_XZ, Blocks.dirt)
        val tree =
            when (spawnTree) {
                "birch" -> WorldGenForest(false, false)
                "spruce" -> WorldGenTaiga2(false)
                else -> WorldGenTrees(false)
            }
        check(tree.generate(world, Random(world.seed), START_XZ, DIRT_Y + 1, START_XZ)) {
            "Could not generate the Genesis spawn tree"
        }
        val spawnY = world.getPrecipitationHeight(START_XZ, START_XZ)
        world.setSpawnLocation(START_XZ, spawnY, START_XZ)
        VoidDimensionSettings.saveNew(
            world.mapStorage,
            newWorldVoidNether,
            newWorldVoidEnd,
            newWorldNetherFortresses,
        )
        event.isCanceled = true
    }
}

private class SkyblockWorldType : WorldType("ooen_void") {
    override fun getChunkManager(world: World): WorldChunkManager =
        if (world.provider.dimensionId == 0) {
            WorldChunkManagerHell(BiomeGenBase.plains, BiomeGenBase.plains.floatRainfall)
        } else {
            super.getChunkManager(world)
        }

    override fun getChunkGenerator(
        world: World,
        generatorOptions: String,
    ): IChunkProvider =
        if (world.provider.dimensionId == 0) {
            VoidChunkProvider(world, BiomeGenBase.plains)
        } else {
            super.getChunkGenerator(world, generatorOptions)
        }

    // Forge 1.7.10 calls Random.nextInt(fuzz), so 1 is the zero-offset setting.
    override fun getSpawnFuzz(): Int = 1

    override fun getHorizon(world: World): Double =
        if (world.provider.dimensionId == 0) 0.0 else super.getHorizon(world)
}

internal class VoidChunkProvider(
    private val world: World,
    biome: BiomeGenBase,
    dragonArena: Boolean = false,
) : ChunkProviderFlat(world, world.seed, false, "2;0x0;${biome.biomeID};") {
    private val arena =
        if (dragonArena) {
            val floor = Block.getIdFromBlock(Blocks.end_stone)
            ChunkProviderFlat(
                world,
                world.seed,
                false,
                "2;${END_ARENA_Y}x0,$floor;${biome.biomeID};",
            )
        } else {
            null
        }

    override fun provideChunk(
        x: Int,
        z: Int,
    ): Chunk {
        val chunk =
            if (arena != null && x in -1..0 && z in -1..0) {
                arena.provideChunk(x, z)
            } else {
                super.provideChunk(x, z)
            }
        // Only the origin of the End needs a one-time population pass to spawn the dragon.
        chunk.isTerrainPopulated = arena == null || x != 0 || z != 0
        return chunk
    }

    override fun populate(
        provider: IChunkProvider,
        x: Int,
        z: Int,
    ) {
        if (arena == null || x != 0 || z != 0) return
        val dragon = EntityDragon(world)
        dragon.setLocationAndAngles(0.0, 128.0, 0.0, world.rand.nextFloat() * 360.0f, 0f)
        world.spawnEntityInWorld(dragon)
    }
}
