package ooen.vita

import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.entity.EntityAgeable
import net.minecraft.entity.EntityLiving
import net.minecraft.entity.passive.EntityAnimal
import net.minecraft.entity.passive.EntityWaterMob
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.tileentity.TileEntity
import net.minecraft.util.AxisAlignedBB
import net.minecraft.util.ChatComponentTranslation
import net.minecraft.world.World
import net.minecraft.world.WorldServer
import ooen.fundamentum.VanillaWood
import ooen.vita.BaitType.Habitat

private const val HABITAT_RADIUS = 5
private const val ANIMAL_RADIUS = 10
private const val VERTICAL_RADIUS = 3
private const val PLAYER_DISTANCE = 6.0
private const val MIN_HABITAT = 10
private const val MAX_BAITS = 2
private const val MAX_ANIMALS = 2

internal class AnimalBait(private val type: BaitType) : Block(Material.ground) {
    init {
        setBlockName("ooen.${type.id}")
        setBlockTextureName("ooen_vita:${type.id}")
        setHardness(0.1f)
        setStepSound(soundTypeGrass)
        setLightOpacity(0)
        setBlockBounds(0.125f, 0f, 0.125f, 0.875f, 0.125f, 0.875f)
    }

    override fun isOpaqueCube(): Boolean = false

    override fun renderAsNormalBlock(): Boolean = false

    override fun getCollisionBoundingBoxFromPool(
        world: World,
        x: Int,
        y: Int,
        z: Int,
    ): AxisAlignedBB? = null

    override fun hasTileEntity(metadata: Int): Boolean = true

    override fun createTileEntity(world: World, metadata: Int): TileEntity = BaitSpawner()

    override fun onBlockActivated(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        player: EntityPlayer,
        side: Int,
        hitX: Float,
        hitY: Float,
        hitZ: Float,
    ): Boolean {
        if (!world.isRemote) {
            val status = habitatProblem(world, x, y, z) ?: "ready"
            player.addChatComponentMessage(ChatComponentTranslation("ooen.bait.$status"))
        }
        return true
    }

    private fun habitatProblem(world: World, x: Int, y: Int, z: Int): String? {
        var nearbyBaits = 0
        var habitatBlocks = 0
        var hasWater = false
        for (scanX in x - HABITAT_RADIUS..x + HABITAT_RADIUS) {
            for (scanZ in z - HABITAT_RADIUS..z + HABITAT_RADIUS) {
                if (!world.blockExists(scanX, y, scanZ)) continue
                for (scanY in y - VERTICAL_RADIUS..y + VERTICAL_RADIUS) {
                    val block = world.getBlock(scanX, scanY, scanZ)
                    val isWater = block.material == Material.water
                    if (block is AnimalBait) nearbyBaits++
                    if (isWater) hasWater = true
                    val matchesHabitat =
                        when (type.habitat) {
                            Habitat.GRASS -> block == Blocks.grass
                            Habitat.JUNGLE ->
                                block == Blocks.log &&
                                    world.getBlockMetadata(scanX, scanY, scanZ) ==
                                        VanillaWood.JUNGLE.metadata
                            Habitat.WATER -> isWater
                        }
                    if (matchesHabitat) habitatBlocks++
                }
            }
        }
        if (!hasWater) return "no_water"
        if (nearbyBaits > MAX_BAITS) return "too_many_baits"
        if (habitatBlocks < MIN_HABITAT) {
            return when (type.habitat) {
                Habitat.GRASS -> "need_grass"
                Habitat.JUNGLE -> "need_jungle"
                Habitat.WATER -> "need_water"
            }
        }
        if (
            type.habitat == Habitat.WATER && world.getBlock(x, y + 1, z).material != Material.water
        ) {
            return "submerge"
        }
        val animalArea =
            AxisAlignedBB.getBoundingBox(
                (x - ANIMAL_RADIUS).toDouble(),
                (y - VERTICAL_RADIUS).toDouble(),
                (z - ANIMAL_RADIUS).toDouble(),
                (x + ANIMAL_RADIUS + 1).toDouble(),
                (y + VERTICAL_RADIUS + 1).toDouble(),
                (z + ANIMAL_RADIUS + 1).toDouble(),
            )
        val animals =
            world.getEntitiesWithinAABB(EntityLiving::class.java, animalArea).count {
                it is EntityAnimal || it is EntityWaterMob
            }
        if (animals > MAX_ANIMALS) {
            return "too_many_animals"
        }
        return null
    }

    fun trySpawn(world: WorldServer, x: Int, y: Int, z: Int) {
        if (world.getClosestPlayer(x + 0.5, y + 0.5, z + 0.5, PLAYER_DISTANCE) != null) return
        if (habitatProblem(world, x, y, z) != null) return

        val animal = type.createAnimal(world)
        if (animal is EntityAgeable && world.rand.nextBoolean()) animal.setGrowingAge(-24000)
        val spawnY = if (type.habitat == Habitat.WATER) y + 1.0 else y.toDouble()
        animal.setLocationAndAngles(x + 0.5, spawnY, z + 0.5, world.rand.nextFloat() * 360f, 0f)
        if (!world.getCollidingBoundingBoxes(animal, animal.boundingBox).isEmpty()) return
        if (!world.checkNoEntityCollision(animal.boundingBox)) return
        if (type.habitat != Habitat.WATER && world.isAnyLiquid(animal.boundingBox)) return
        if (world.spawnEntityInWorld(animal) && world.getBlock(x, y, z) === this) {
            world.setBlockToAir(x, y, z)
            world.func_147487_a("smoke", x + 0.5, y + 0.2, z + 0.5, 8, 0.2, 0.1, 0.2, 0.0)
        }
    }
}

internal class BaitSpawner : TileEntity() {
    override fun updateEntity() {
        val world = worldObj as? WorldServer ?: return
        if (world.totalWorldTime % 20L != 0L || world.rand.nextInt(100) != 0) return
        (world.getBlock(xCoord, yCoord, zCoord) as? AnimalBait)?.trySpawn(
            world,
            xCoord,
            yCoord,
            zCoord,
        )
    }
}
