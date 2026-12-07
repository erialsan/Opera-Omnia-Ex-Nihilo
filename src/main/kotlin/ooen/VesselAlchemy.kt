package ooen

import com.google.gson.JsonObject
import com.gtnewhorizon.gtnhlib.util.data.ItemId
import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.block.Block
import net.minecraft.entity.EntityList
import net.minecraft.entity.EntityLiving
import net.minecraft.entity.monster.EntitySlime
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemBucketMilk
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.util.MathHelper
import net.minecraft.world.EnumDifficulty
import net.minecraft.world.World
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import net.minecraftforge.fluids.IFluidBlock
import net.minecraftforge.oredict.OreDictionary

internal const val WITCH_WATER_NAME = "witch_water"
internal const val BLOOD_FLUID_NAME = "ooen_blood"
internal const val BRINE_FLUID_NAME = "ooen_brine"
internal const val WITCH_WATER_TICKS = 12_000
internal const val WITCH_WATER_SECONDS = WITCH_WATER_TICKS / 20

private const val REACTION_MOB_SPAWN_ATTEMPTS = 4
private const val REACTION_MOB_SPAWN_RADIUS = 4
private const val MOB_SPAWNER_PARTICLES_EVENT = 2004
private const val WITCH_WATER_MUSHROOM_CHANCE = 0.005

internal enum class VesselKind {
    BARREL,
    WOODEN_CRUCIBLE,
}

internal data class FluidAboveRule(
    val vesselFluidName: String,
    val aboveFluidName: String,
    val resolveOutput: () -> Block?,
    val consumesAboveSource: Boolean = false,
    val vesselKind: VesselKind? = null,
) {
    fun appliesTo(kind: VesselKind): Boolean = vesselKind == null || vesselKind == kind
}

internal data class BrewStep(
    val ticks: Int,
    val completed: Boolean,
    val progressChanged: Boolean,
)

internal object VesselAlchemy {
    private const val RESOURCE = "/ooen/transmutatio/barrel_reactions.json"
    private val recipeResources = mutableListOf(RESOURCE)

    val fluidAboveRules: List<FluidAboveRule> =
        listOf(
            FluidAboveRule("water", "lava", { Blocks.stone }, vesselKind = VesselKind.BARREL),
            FluidAboveRule(
                "water",
                "lava",
                { Blocks.cobblestone },
                vesselKind = VesselKind.WOODEN_CRUCIBLE,
            ),
            FluidAboveRule("lava", "water", { Blocks.obsidian }, vesselKind = VesselKind.BARREL),
            FluidAboveRule(
                "water",
                BRINE_FLUID_NAME,
                { Blocks.ice },
                vesselKind = VesselKind.BARREL,
            ),
            FluidAboveRule(
                WITCH_WATER_NAME,
                "lava",
                { Blocks.netherrack },
                consumesAboveSource = true,
                vesselKind = VesselKind.BARREL,
            ),
            FluidAboveRule(
                "lava",
                WITCH_WATER_NAME,
                { GameRegistry.findBlock("etfuturum", "blackstone") },
                consumesAboveSource = true,
                vesselKind = VesselKind.BARREL,
            ),
        )

    sealed interface Result {
        data class Solid(val stack: ItemStack, val copyMetadata: Boolean) : Result

        data class Liquid(val fluid: Fluid) : Result
    }

    data class Mob(val name: String, val singleSpawn: Boolean)

    class Reaction(
        val fluid: Fluid,
        val ingredient: ItemStack,
        private val ore: String?,
        private val result: Result,
        val mob: Mob?,
        val barrelOnly: Boolean,
    ) {
        val copyMetadata: Boolean
            get() = (result as? Result.Solid)?.copyMetadata == true

        val product: ItemStack?
            get() = (result as? Result.Solid)?.stack

        val liquid: Fluid?
            get() = (result as? Result.Liquid)?.fluid

        fun matches(stack: ItemStack): Boolean =
            OreDictionary.itemMatches(ingredient, stack, false) ||
                (ore != null &&
                    OreDictionary.getOreIDs(stack).any { OreDictionary.getOreName(it) == ore })

        fun output(metadata: Int): ItemStack? =
            product?.copy()?.apply { if (copyMetadata) itemDamage = metadata }

        fun ingredientOptions(metadata: Int): List<ItemStack> {
            val primary = ingredient.copy().apply { if (copyMetadata) itemDamage = metadata }
            val alternatives = ore?.let { OreDictionary.getOres(it, false) }.orEmpty()
            return (listOf(primary) + alternatives)
                .mapNotNull { stack ->
                    val damage = stack.itemDamage
                    if (
                        copyMetadata && damage != metadata && damage != OreDictionary.WILDCARD_VALUE
                    ) {
                        return@mapNotNull null
                    }
                    stack.copy().apply {
                        stackSize = 1
                        if (copyMetadata) itemDamage = metadata
                    }
                }
                .distinctBy { ItemId.createNoCopy(it.item, it.itemDamage, it.tagCompound) }
        }
    }

    var entries: List<Reaction> = emptyList()
        private set

    fun find(
        fluid: FluidStack,
        ingredient: ItemStack,
        inCrucible: Boolean = false,
    ): Reaction? = entries.firstOrNull {
        (!inCrucible || !it.barrelOnly) && it.fluid == fluid.getFluid() && it.matches(ingredient)
    }

    fun addRecipeResource(path: String) {
        recipeResources.add(path)
    }

    fun load() {
        entries = recipeResources.flatMap(::readRecipes)
    }

    fun fluidAboveRulesFor(kind: VesselKind): List<FluidAboveRule> = fluidAboveRules.filter {
        it.appliesTo(kind)
    }

    fun matchFluidAbove(
        kind: VesselKind,
        vesselFluid: Fluid,
        aboveFluid: Fluid?,
    ): FluidAboveRule? {
        val additive = aboveFluid ?: return null
        return fluidAboveRules.firstOrNull {
            it.appliesTo(kind) &&
                it.vesselFluidName == vesselFluid.name &&
                it.aboveFluidName == additive.name
        }
    }

    fun mixFluidAbove(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        kind: VesselKind,
        vesselFluid: Fluid,
    ): Block? {
        val above = world.getBlock(x, y, z)
        val rule = matchFluidAbove(kind, vesselFluid, fluidInBlock(above)) ?: return null
        val output = rule.resolveOutput() ?: return null
        if (!rule.consumesAboveSource) return output
        return output.takeIf {
            world.getBlockMetadata(x, y, z) == 0 && world.setBlockToAir(x, y, z)
        }
    }

    fun witchWaterProgress(ticks: Int): Int? =
        if (ticks > 0) ticks * 100 / WITCH_WATER_TICKS else null

    fun stepWitchWaterBrew(
        currentTicks: Int,
        nearbyMycelium: Int,
        efficiencyMultiplier: Int,
    ): BrewStep {
        if (nearbyMycelium <= 0) {
            return BrewStep(
                ticks = 0,
                completed = false,
                progressChanged = currentTicks > 0,
            )
        }
        val previous = witchWaterProgress(currentTicks)
        val next = currentTicks + nearbyMycelium * efficiencyMultiplier
        return if (next >= WITCH_WATER_TICKS) {
            BrewStep(ticks = 0, completed = true, progressChanged = true)
        } else {
            BrewStep(
                ticks = next,
                completed = false,
                progressChanged = previous != witchWaterProgress(next),
            )
        }
    }

    fun countNearbyMycelium(world: World, x: Int, y: Int, z: Int): Int {
        var nearbyMycelium = 0
        for (nearX in x - 2..x + 2) {
            for (nearZ in z - 2..z + 2) {
                if (!world.blockExists(nearX, y, nearZ)) continue
                if (world.getBlock(nearX, y - 1, nearZ) == Blocks.mycelium) nearbyMycelium++
                if (world.getBlock(nearX, y, nearZ) == Blocks.mycelium) nearbyMycelium++
            }
        }
        return nearbyMycelium
    }

    fun maybeGrowMushroom(world: World, x: Int, y: Int, z: Int) {
        if (world.rand.nextDouble() >= WITCH_WATER_MUSHROOM_CHANCE) return
        for (targetX in x - 1..x + 1) {
            for (targetZ in z - 1..z + 1) {
                val canGrow =
                    world.blockExists(targetX, y, targetZ) &&
                        world.getBlock(targetX, y - 1, targetZ) == Blocks.mycelium &&
                        world.isAirBlock(targetX, y, targetZ)
                if (!canGrow) continue
                val mushroom =
                    if (world.rand.nextBoolean()) Blocks.brown_mushroom else Blocks.red_mushroom
                world.setBlock(targetX, y, targetZ, mushroom)
                return
            }
        }
    }

    fun spawnReactionMobs(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        spawn: Mob,
    ) {
        if (world.difficultySetting == EnumDifficulty.PEACEFUL) return
        repeat(REACTION_MOB_SPAWN_ATTEMPTS) {
            val mob = EntityList.createEntityByName(spawn.name, world) as? EntityLiving ?: return
            if (mob is EntitySlime) {
                val tag = NBTTagCompound().also(mob::writeEntityToNBT)
                tag.setInteger("Size", 0)
                mob.readEntityFromNBT(tag)
                mob.health = mob.maxHealth
            }

            fun offset(
                base: Int,
                center: Double,
            ): Int =
                MathHelper.floor_double(
                    base +
                        (world.rand.nextDouble() - world.rand.nextDouble()) *
                            REACTION_MOB_SPAWN_RADIUS +
                        center
                )

            val spawnX = offset(x, 0.5)
            val spawnY = offset(y, 0.0)
            val spawnZ = offset(z, 0.5)
            if (spawnY !in 0..<world.height || !world.blockExists(spawnX, spawnY, spawnZ)) {
                return@repeat
            }
            mob.setPosition(spawnX.toDouble(), spawnY.toDouble(), spawnZ.toDouble())
            if (
                world.getCollidingBoundingBoxes(mob, mob.boundingBox).isEmpty() &&
                    world.spawnEntityInWorld(mob)
            ) {
                world.playAuxSFX(MOB_SPAWNER_PARTICLES_EVENT, x, y, z, 0)
                mob.spawnExplosionParticle()
                if (spawn.singleSpawn) return
            }
        }
    }

    private fun readRecipes(path: String) =
        BundledJson.readArray(path).mapNotNull { element ->
            val row = element.asJsonObject
            val fluidName = row.get("fluid").asString
            val fluid =
                FluidRegistry.getFluid(fluidName)
                    ?: row.get("fallbackFluid")?.asString?.let(FluidRegistry::getFluid)
            val inputId = row.get("ingredient").asString
            val input = Item.itemRegistry.getObject(inputId) as? Item
            val result = readResult(row, path, inputId)
            if (fluid == null || input == null || result == null) {
                require(row.get("optional")?.asBoolean == true) {
                    "$path: unavailable ingredient or result for $fluidName + $inputId"
                }
                return@mapNotNull null
            }
            val copyMetadata = row.get("copyMetadata")?.asBoolean == true
            val anyMetadata = row.get("anyMetadata")?.asBoolean == true
            val inputMetadata = row.get("inputMetadata")?.asBigDecimal?.intValueExact()
            require(
                inputMetadata == null ||
                    (inputMetadata in 0..<OreDictionary.WILDCARD_VALUE &&
                        !copyMetadata &&
                        !anyMetadata)
            ) {
                "$path: invalid or conflicting inputMetadata for $inputId"
            }
            val metadata =
                if (copyMetadata || anyMetadata) {
                    OreDictionary.WILDCARD_VALUE
                } else {
                    inputMetadata ?: 0
                }
            Reaction(
                fluid,
                ItemStack(input, 1, metadata),
                row.get("ore")?.asString,
                result,
                row.get("spawn")?.asString?.let {
                    Mob(it, row.get("singleSpawn")?.asBoolean == true)
                },
                row.get("barrelOnly")?.asBoolean == true,
            )
        }

    private fun readResult(row: JsonObject, path: String, inputId: String): Result? {
        val outputId = row.get("output")?.asString
        val outputFluidName = row.get("outputFluid")?.asString
        require((outputId == null) != (outputFluidName == null)) {
            "$path: specify one item or fluid output for $inputId"
        }
        val outputMetadata = row.get("outputMetadata")?.asBigDecimal?.intValueExact() ?: 0
        require(outputMetadata in 0..<OreDictionary.WILDCARD_VALUE) {
            "$path: invalid outputMetadata for $inputId"
        }
        val copyMetadata = row.get("copyMetadata")?.asBoolean == true
        return resolveResult(outputId, outputFluidName, outputMetadata, copyMetadata)
            ?: row.get("fallbackOutput")?.asString?.let { fallback ->
                val count = row.get("fallbackOutputCount")?.asInt ?: 1
                require(count in 1..64) {
                    "$path: invalid fallback output count for $inputId"
                }
                (Item.itemRegistry.getObject(fallback) as? Item)?.let {
                    Result.Solid(ItemStack(it, count), copyMetadata)
                }
            }
    }

    private fun resolveResult(
        item: String?,
        fluid: String?,
        metadata: Int,
        copyMetadata: Boolean,
    ): Result? =
        if (item != null) {
            (Item.itemRegistry.getObject(item) as? Item)?.let {
                Result.Solid(ItemStack(it, 1, metadata), copyMetadata)
            }
        } else {
            fluid?.let(FluidRegistry::getFluid)?.let { Result.Liquid(it) }
        }
}

internal fun fluidInBlock(block: Block): Fluid? =
    when (block) {
        Blocks.water,
        Blocks.flowing_water -> FluidRegistry.WATER
        Blocks.lava,
        Blocks.flowing_lava -> FluidRegistry.LAVA
        else -> (block as? IFluidBlock)?.fluid
    }

internal fun vesselContainerRemainder(stack: ItemStack): ItemStack? =
    when {
        stack.item === Items.milk_bucket -> ItemStack(Items.bucket)
        stack.item === Items.mushroom_stew -> ItemStack(Items.bowl)
        stack.item is ItemBucketMilk ->
            stack.item.getContainerItem(stack) ?: ItemStack(Items.bucket)
        stack.item.hasContainerItem(stack) -> stack.item.getContainerItem(stack)
        else -> null
    }

internal fun ItemStack.isVesselRemainder(): Boolean =
    isEmptyBucket() || item === Items.bowl || item === Items.glass_bottle
