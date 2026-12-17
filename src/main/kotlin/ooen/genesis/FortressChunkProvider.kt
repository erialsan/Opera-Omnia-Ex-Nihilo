package ooen.genesis

import java.util.Random
import net.minecraft.block.Block
import net.minecraft.world.World
import net.minecraft.world.biome.BiomeGenBase
import net.minecraft.world.chunk.IChunkProvider
import net.minecraft.world.gen.ChunkProviderHell
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.event.terraingen.PopulateChunkEvent

internal class FortressChunkProvider(private val world: World) :
    ChunkProviderHell(world, world.seed) {
    // ChunkProviderHell still records vanilla fortress starts and handles fortress-specific spawns.
    override fun func_147419_a(
        x: Int,
        z: Int,
        blocks: Array<Block?>,
    ) {}

    override fun replaceBiomeBlocks(
        x: Int,
        z: Int,
        blocks: Array<Block?>,
        metadata: ByteArray,
        biomes: Array<BiomeGenBase>,
    ) {}

    override fun populate(
        provider: IChunkProvider,
        x: Int,
        z: Int,
    ) {
        val random = Random(world.seed)
        val xSalt = random.nextLong() or 1L
        val zSalt = random.nextLong() or 1L
        random.setSeed((x * xSalt + z * zSalt) xor world.seed)
        MinecraftForge.EVENT_BUS.post(PopulateChunkEvent.Pre(provider, world, random, x, z, false))
        genNetherBridge.generateStructuresInChunk(world, random, x, z)
        MinecraftForge.EVENT_BUS.post(PopulateChunkEvent.Post(provider, world, random, x, z, false))
    }
}
