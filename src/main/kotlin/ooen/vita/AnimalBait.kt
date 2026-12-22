package ooen.vita

import com.gtnewhorizon.gtnhlib.blockpos.BlockPos
import com.gtnewhorizon.gtnhlib.blockpos.IBlockPos
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.entity.EntityAgeable
import net.minecraft.entity.EntityLiving
import net.minecraft.entity.passive.EntityAnimal
import net.minecraft.entity.passive.EntityWaterMob
import net.minecraft.init.Blocks
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.tileentity.TileEntity
import net.minecraft.util.AxisAlignedBB
import net.minecraft.world.World
import net.minecraft.world.WorldServer
import ooen.core.blockExists
import ooen.core.blockPos
import ooen.core.getBlock
import ooen.core.getBlockMetadata
import ooen.core.setBlockToAir
import ooen.fundamentum.VanillaWood
import ooen.vessel.BlockInspectionContext
import ooen.vessel.InspectableBlock
import ooen.vessel.inspectionText
import ooen.vita.BaitType.Habitat

private const val HABITAT_RADIUS = 5
private const val ANIMAL_RADIUS = 10
private const val VERTICAL_RADIUS = 3
private const val PLAYER_DISTANCE = 6.0
private const val MIN_HABITAT = 10
private const val MAX_BAITS = 2
private const val MAX_ANIMALS = 2
private const val BAIT_HARDNESS = 0.1f
private const val BABY_GROWTH_TICKS = 24_000
private const val SPAWN_ATTEMPT_ODDS = 100
private const val SPAWN_SMOKE_HORIZONTAL_SPREAD = 0.2
private const val SPAWN_SMOKE_VERTICAL_SPREAD = 0.1
private const val SPAWN_SMOKE_HEIGHT = 0.2

internal fun groupAnimalBaits(items: MutableList<ItemStack>) {
    // Existing worlds can assign nonconsecutive item IDs to baits added in different releases.
    val baits = items.filter { Block.getBlockFromItem(it.item) is AnimalBait }
    if (baits.size < 2) return
    val first = items.indexOf(baits.first())
    items.removeAll(baits)
    items.addAll(first, baits)
}

internal class AnimalBait(private val type: BaitType) : Block(Material.ground), InspectableBlock {
    override fun writeInspectionData(
        context: BlockInspectionContext,
        tag: NBTTagCompound,
    ) {
        tag.setString("OoenHabitat", habitatStatus(context.world, context.pos))
    }

    override fun appendInspectionTooltip(
        context: BlockInspectionContext,
        tooltip: MutableList<String>,
    ) {
        val status = context.nbt?.getString("OoenHabitat").orEmpty()
        if (status.isNotEmpty()) tooltip.add(inspectionText("ooen.bait.$status"))
    }

    init {
        setBlockName("ooen.${type.id}")
        setBlockTextureName("ooen_vita:${type.texture}")
        setHardness(BAIT_HARDNESS)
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

    override fun createTileEntity(
        world: World,
        metadata: Int,
    ): TileEntity = BaitSpawner()

    fun habitatStatus(
        world: World,
        pos: IBlockPos,
    ): String = habitatProblem(world, pos) ?: "ready"

    private fun habitatProblem(
        world: World,
        pos: IBlockPos,
    ): String? {
        if (!type.isAvailable()) return "missing_animal"
        val habitat = measureHabitat(world, pos)
        return when {
            !habitat.hasWater -> {
                "no_water"
            }

            habitat.baits > MAX_BAITS -> {
                "too_many_baits"
            }

            habitat.matchingBlocks < MIN_HABITAT -> {
                when (type.habitat) {
                    Habitat.GRASS -> "need_grass"
                    Habitat.JUNGLE -> "need_jungle"
                    Habitat.WATER -> "need_water"
                    Habitat.COLD -> "need_snow"
                    Habitat.MYCELIUM -> "need_mycelium"
                }
            }

            type.habitat == Habitat.WATER &&
                world.getBlock(pos.up()).material != Material.water -> {
                "submerge"
            }

            tooManyAnimals(world, pos) -> {
                "too_many_animals"
            }

            else -> {
                null
            }
        }
    }

    private fun measureHabitat(
        world: World,
        pos: IBlockPos,
    ): HabitatSurvey {
        val survey = HabitatSurvey(type.habitat)
        for (scan in
            BlockPos.getAllInBox(
                pos.x - HABITAT_RADIUS,
                pos.y,
                pos.z - HABITAT_RADIUS,
                pos.x + HABITAT_RADIUS,
                pos.y,
                pos.z + HABITAT_RADIUS,
            )) {
            survey.measureColumn(world, scan)
        }
        return survey
    }

    fun trySpawn(
        world: WorldServer,
        pos: IBlockPos,
    ) {
        if (!VitaConfig.features.enableAnimalBaits) return
        if (world.getClosestPlayer(pos.x + 0.5, pos.y + 0.5, pos.z + 0.5, PLAYER_DISTANCE) != null)
            return
        if (habitatProblem(world, pos) != null) return

        val animal = type.createAnimal(world) ?: return
        if (animal is EntityAgeable && world.rand.nextBoolean()) {
            animal.setGrowingAge(-BABY_GROWTH_TICKS)
        }
        val spawnY = if (type.habitat == Habitat.WATER) pos.y + 1.0 else pos.y.toDouble()
        animal.setLocationAndAngles(
            pos.x + 0.5,
            spawnY,
            pos.z + 0.5,
            world.rand.nextFloat() * 360f,
            0f,
        )
        if (
            canSpawnAnimal(world, animal) &&
                world.spawnEntityInWorld(animal) &&
                world.getBlock(pos) === this
        ) {
            world.setBlockToAir(pos)
            world.func_147487_a(
                "smoke",
                pos.x + 0.5,
                pos.y + SPAWN_SMOKE_HEIGHT,
                pos.z + 0.5,
                8,
                SPAWN_SMOKE_HORIZONTAL_SPREAD,
                SPAWN_SMOKE_VERTICAL_SPREAD,
                SPAWN_SMOKE_HORIZONTAL_SPREAD,
                0.0,
            )
        }
    }

    private fun canSpawnAnimal(
        world: World,
        animal: EntityLiving,
    ): Boolean {
        if (
            world.getCollidingBoundingBoxes(animal, animal.boundingBox).isNotEmpty() ||
                !world.checkNoEntityCollision(animal.boundingBox)
        ) {
            return false
        }
        return type.habitat == Habitat.WATER || !world.isAnyLiquid(animal.boundingBox)
    }
}

private fun tooManyAnimals(
    world: World,
    pos: IBlockPos,
): Boolean {
    val animalArea =
        AxisAlignedBB.getBoundingBox(
            (pos.x - ANIMAL_RADIUS).toDouble(),
            (pos.y - VERTICAL_RADIUS).toDouble(),
            (pos.z - ANIMAL_RADIUS).toDouble(),
            (pos.x + ANIMAL_RADIUS + 1).toDouble(),
            (pos.y + VERTICAL_RADIUS + 1).toDouble(),
            (pos.z + ANIMAL_RADIUS + 1).toDouble(),
        )
    val animals =
        world.getEntitiesWithinAABB(EntityLiving::class.java, animalArea).count {
            it is EntityAnimal || it is EntityWaterMob
        }
    return animals > MAX_ANIMALS
}

private class HabitatSurvey(private val habitat: Habitat) {
    var baits = 0
        private set

    var matchingBlocks = 0
        private set

    var hasWater = false
        private set

    fun measureColumn(
        world: World,
        pos: IBlockPos,
    ) {
        if (!world.blockExists(pos)) return
        for (scan in
            BlockPos.getAllInBox(
                pos.x,
                pos.y - VERTICAL_RADIUS,
                pos.z,
                pos.x,
                pos.y + VERTICAL_RADIUS,
                pos.z,
            )) {
            val block = world.getBlock(scan)
            val isWater = block.material == Material.water
            if (block is AnimalBait) baits++
            if (isWater) hasWater = true
            val matchesHabitat =
                when (habitat) {
                    Habitat.GRASS -> {
                        block == Blocks.grass
                    }

                    Habitat.JUNGLE -> {
                        block == Blocks.log &&
                            world.getBlockMetadata(scan) == VanillaWood.JUNGLE.metadata
                    }

                    Habitat.WATER -> {
                        isWater
                    }

                    Habitat.COLD -> {
                        block == Blocks.snow || block == Blocks.snow_layer
                    }

                    Habitat.MYCELIUM -> {
                        block == Blocks.mycelium
                    }
                }
            if (matchesHabitat) matchingBlocks++
        }
    }
}

internal class BaitSpawner : TileEntity() {
    override fun updateEntity() {
        val world = worldObj as? WorldServer ?: return
        if (world.totalWorldTime % 20L != 0L || world.rand.nextInt(SPAWN_ATTEMPT_ODDS) != 0) return
        val pos = blockPos()
        (world.getBlock(pos) as? AnimalBait)?.trySpawn(world, pos)
    }
}
