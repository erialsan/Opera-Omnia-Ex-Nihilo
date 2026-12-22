package ooen.vessel

import com.gtnewhorizon.gtnhlib.util.data.ItemId
import cpw.mods.fml.common.registry.GameRegistry
import java.util.IdentityHashMap
import net.minecraft.block.Block
import net.minecraft.entity.EntityList
import net.minecraft.entity.EntityLiving
import net.minecraft.entity.monster.EntitySlime
import net.minecraft.init.Blocks
import net.minecraft.init.Items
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
import ooen.core.data.CompactStack
import ooen.core.data.Condition
import ooen.core.data.ConditionEvaluator
import ooen.core.data.DataDirectory
import ooen.core.data.DataSource
import ooen.core.data.RefResolver
import ooen.core.data.StagedRegistry
import ooen.core.data.StreamingJson
import ooen.core.data.StreamingJson.nextIntExact
import ooen.fundamentum.FundamentumConfig

internal const val WITCH_WATER_NAME = "witch_water"
internal const val BLOOD_FLUID_NAME = "ooen_blood"
internal const val BRINE_FLUID_NAME = "ooen_brine"
internal val WITCH_WATER_TICKS: Int
    get() = FundamentumConfig.barrel.witchWaterBrewTicks
internal val WITCH_WATER_SECONDS: Int
    get() = WITCH_WATER_TICKS / 20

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
    private const val FLUID_MIXING_RESOURCE = "/ooen/defaults/registries/fluid_mixing.json"
    private val recipeResources = mutableListOf(RESOURCE)

    private val defaultFluidAboveRules: List<FluidAboveRule> =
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

    var fluidAboveRules: List<FluidAboveRule> = defaultFluidAboveRules
        private set

    private var fluidAboveByVessel: Map<String, Array<FluidAboveRule>> =
        defaultFluidAboveRules.groupBy { it.vesselFluidName }.mapValues { it.value.toTypedArray() }

    sealed interface Result {
        data class Solid(
            val compact: CompactStack,
            val copyMetadata: Boolean,
        ) : Result

        data class Liquid(val fluid: Fluid) : Result
    }

    data class Mob(
        val name: String,
        val singleSpawn: Boolean,
    )

    class Reaction(
        val fluid: Fluid,
        private val compactIngredient: CompactStack,
        private val ore: String?,
        private val result: Result,
        val mob: Mob?,
        val barrelOnly: Boolean,
    ) {
        private val oreId: Int = if (ore != null) OreDictionary.getOreID(ore) else -1

        val ingredient: ItemStack
            get() = compactIngredient.toItemStack()

        val copyMetadata: Boolean
            get() = (result as? Result.Solid)?.copyMetadata == true

        val product: ItemStack?
            get() = (result as? Result.Solid)?.compact?.toItemStack()

        val liquid: Fluid?
            get() = (result as? Result.Liquid)?.fluid

        fun matches(stack: ItemStack): Boolean {
            if (compactIngredient.matches(stack)) return true
            if (oreId < 0) return false
            val ids = OreDictionary.getOreIDs(stack)
            for (id in ids) if (id == oreId) return true
            return false
        }

        fun output(metadata: Int): ItemStack? = product?.apply {
            if (copyMetadata) itemDamage = metadata
        }

        fun ingredientOptions(metadata: Int): List<ItemStack> {
            val primary = ingredient.apply { if (copyMetadata) itemDamage = metadata }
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

    private var byFluid = IdentityHashMap<Fluid, Array<Reaction>>()

    fun find(
        fluid: FluidStack,
        ingredient: ItemStack,
        inCrucible: Boolean = false,
    ): Reaction? {
        val candidates = byFluid[fluid.getFluid()] ?: return null
        for (reaction in candidates) {
            if ((!inCrucible || !reaction.barrelOnly) && reaction.matches(ingredient)) {
                return reaction
            }
        }
        return null
    }

    fun addRecipeResource(path: String) {
        if (path !in recipeResources) recipeResources.add(path)
    }

    fun load() {
        val staged = StagedRegistry<Reaction>()
        for (source in
            DataDirectory.directorySources("registries/barrel_reactions", recipeResources)) {
            readReactionSource(source, staged)
        }
        val active = staged.activeValues()
        entries = active
        val grouped = IdentityHashMap<Fluid, MutableList<Reaction>>()
        for (reaction in active) grouped.getOrPut(reaction.fluid, ::mutableListOf).add(reaction)
        val compiled = IdentityHashMap<Fluid, Array<Reaction>>(grouped.size)
        for ((fluid, list) in grouped) compiled[fluid] = list.toTypedArray()
        byFluid = compiled

        loadFluidMixing()
        RefResolver.logMemoryStats(
            "vessel_alchemy",
            mapOf("reactions" to entries.size, "fluidMixing" to fluidAboveRules.size),
        )
    }

    private fun loadFluidMixing() {
        val sources =
            DataDirectory.directorySources(
                "registries/fluid_mixing",
                listOf(FLUID_MIXING_RESOURCE),
            )
        if (sources.isEmpty()) return
        val staged = StagedRegistry<FluidAboveRule>()
        for (source in sources) {
            StreamingJson.forEachObjectInArray(source) { _, reader ->
                var id: String? = null
                var disabled = false
                var required: Boolean? = null
                var optional = false
                var conditions: List<Condition> = emptyList()
                var vesselFluid: String? = null
                var aboveFluid: String? = null
                var outputRef: String? = null
                var consumesAboveSource = false
                var vesselKind: VesselKind? = null
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "id" -> id = reader.nextString()
                        "disabled" -> disabled = reader.nextBoolean()
                        "required" -> required = reader.nextBoolean()
                        "optional" -> optional = reader.nextBoolean()
                        "conditions" -> conditions = ConditionEvaluator.readConditionList(reader)
                        "vesselFluid" -> vesselFluid = reader.nextString().removePrefix("fluid:")
                        "aboveFluid" -> aboveFluid = reader.nextString().removePrefix("fluid:")
                        "output" -> outputRef = reader.nextString()
                        "consumesAboveSource" -> consumesAboveSource = reader.nextBoolean()
                        "vesselKind" -> vesselKind = VesselKind.valueOf(reader.nextString())
                        else -> reader.skipValue()
                    }
                }
                if (disabled) {
                    staged.disable(id)
                    return@forEachObjectInArray
                }
                if (conditions.isNotEmpty() && !ConditionEvaluator.evaluateAll(conditions)) {
                    return@forEachObjectInArray
                }
                val isOptional = optional || required == false
                val vFluid = requireNotNull(vesselFluid) { "Missing field: vesselFluid" }
                val aFluid = requireNotNull(aboveFluid) { "Missing field: aboveFluid" }
                val outRef = requireNotNull(outputRef) { "Missing field: output" }
                val resolved = RefResolver.resolveBlock(outRef)
                if (resolved == null && !isOptional) {
                    throw IllegalArgumentException("Unknown fluid mixing output block: $outRef")
                }
                val block = resolved?.first
                staged.put(
                    id,
                    FluidAboveRule(
                        vesselFluidName = vFluid,
                        aboveFluidName = aFluid,
                        resolveOutput = { block },
                        consumesAboveSource = consumesAboveSource,
                        vesselKind = vesselKind,
                    ),
                )
            }
        }
        val active = staged.activeValues()
        fluidAboveRules = active
        fluidAboveByVessel =
            active.groupBy { it.vesselFluidName }.mapValues { it.value.toTypedArray() }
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
        val rules = fluidAboveByVessel[vesselFluid.name] ?: return null
        for (rule in rules) {
            if (rule.appliesTo(kind) && rule.aboveFluidName == additive.name) return rule
        }
        return null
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

    private fun readReactionSource(
        source: DataSource,
        staged: StagedRegistry<Reaction>,
    ) {
        StreamingJson.forEachObjectInArray(source) { _, reader ->
            var id: String? = null
            var disabled = false
            var optional = false
            var required: Boolean? = null
            var conditions: List<Condition> = emptyList()
            var fluidName: String? = null
            var fallbackFluid: String? = null
            var inputRef: String? = null
            var ore: String? = null
            var outputRef: String? = null
            var outputFluidName: String? = null
            var outputMeta = 0
            var fallbackOutput: String? = null
            var fallbackOutputCount = 1
            var copyMetadata = false
            var anyMetadata = false
            var inputMeta: Int? = null
            var spawn: String? = null
            var singleSpawn = false
            var barrelOnly = false

            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "id" -> id = reader.nextString()
                    "disabled" -> disabled = reader.nextBoolean()
                    "optional" -> optional = reader.nextBoolean()
                    "required" -> required = reader.nextBoolean()
                    "conditions" -> conditions = ConditionEvaluator.readConditionList(reader)
                    "fluid" -> fluidName = reader.nextString()
                    "fallbackFluid" -> fallbackFluid = reader.nextString()
                    "ingredient" -> inputRef = reader.nextString()
                    "ore" -> ore = reader.nextString()
                    "output" -> outputRef = reader.nextString()
                    "outputFluid" -> outputFluidName = reader.nextString()
                    "outputMetadata" -> outputMeta = reader.nextIntExact()
                    "fallbackOutput" -> fallbackOutput = reader.nextString()
                    "fallbackOutputCount" -> fallbackOutputCount = reader.nextIntExact()
                    "copyMetadata" -> copyMetadata = reader.nextBoolean()
                    "anyMetadata" -> anyMetadata = reader.nextBoolean()
                    "inputMetadata" -> inputMeta = reader.nextIntExact()
                    "spawn" -> spawn = reader.nextString()
                    "singleSpawn" -> singleSpawn = reader.nextBoolean()
                    "barrelOnly" -> barrelOnly = reader.nextBoolean()
                    else -> reader.skipValue()
                }
            }

            if (disabled) {
                staged.disable(id)
                return@forEachObjectInArray
            }
            if (conditions.isNotEmpty() && !ConditionEvaluator.evaluateAll(conditions)) {
                return@forEachObjectInArray
            }

            val isOptional = optional || required == false
            val fName = requireNotNull(fluidName) { "Missing field: fluid" }
            val fluid =
                RefResolver.resolveFluid(
                    if (fallbackFluid != null) "$fName | $fallbackFluid" else fName
                )
            val rawInput = requireNotNull(inputRef) { "Missing field: ingredient" }
            val input = RefResolver.resolveItem(rawInput)
            require((outputRef == null) != (outputFluidName == null)) {
                "Specify one item or fluid output for $rawInput"
            }
            require(outputMeta in 0..<OreDictionary.WILDCARD_VALUE) {
                "Invalid outputMetadata for $rawInput"
            }
            require(fallbackOutputCount in 1..64) { "Invalid fallback output count for $rawInput" }
            val result =
                resolveResult(
                    outputRef,
                    outputFluidName,
                    outputMeta,
                    copyMetadata,
                    fallbackOutput,
                    fallbackOutputCount,
                )
            if (fluid == null || input == null || result == null) {
                if (isOptional) return@forEachObjectInArray
                throw IllegalArgumentException(
                    "Unavailable ingredient or result for $fName + $rawInput"
                )
            }
            require(
                inputMeta == null ||
                    (inputMeta in 0..<OreDictionary.WILDCARD_VALUE && !copyMetadata && !anyMetadata)
            ) {
                "Invalid or conflicting inputMetadata for $rawInput"
            }
            val finalMeta =
                when {
                    copyMetadata || anyMetadata -> OreDictionary.WILDCARD_VALUE
                    inputMeta != null -> inputMeta
                    else -> input.metadata
                }
            staged.put(
                id,
                Reaction(
                    fluid = fluid,
                    compactIngredient = CompactStack(input.item, finalMeta.toShort(), 1),
                    ore = ore,
                    result = result,
                    mob = spawn?.let { Mob(it, singleSpawn) },
                    barrelOnly = barrelOnly,
                ),
            )
        }
    }

    private fun resolveResult(
        outputRef: String?,
        outputFluidName: String?,
        outputMeta: Int,
        copyMetadata: Boolean,
        fallbackOutput: String?,
        fallbackCount: Int,
    ): Result? {
        if (outputRef != null) {
            val ref =
                if (outputMeta != 0 && '@' !in outputRef) "$outputRef@$outputMeta" else outputRef
            val primary = RefResolver.resolveItem(ref)
            if (primary != null) return Result.Solid(primary, copyMetadata)
            if (fallbackOutput != null) {
                val fbRef =
                    if (fallbackCount > 1 && '*' !in fallbackOutput) {
                        "$fallbackOutput*$fallbackCount"
                    } else {
                        fallbackOutput
                    }
                return RefResolver.resolveItem(fbRef)?.let { Result.Solid(it, copyMetadata) }
            }
            return null
        }
        return outputFluidName?.let(RefResolver::resolveFluid)?.let(Result::Liquid)
    }
}

internal fun World.mixFluidAbove(
    x: Int,
    y: Int,
    z: Int,
    kind: VesselKind,
    vesselFluid: Fluid,
): Block? {
    val rule =
        VesselAlchemy.matchFluidAbove(kind, vesselFluid, fluidInBlock(getBlock(x, y, z)))
            ?: return null
    val output = rule.resolveOutput()
    return when {
        output == null -> null
        !rule.consumesAboveSource -> output
        getBlockMetadata(x, y, z) == 0 && setBlockToAir(x, y, z) -> output
        else -> null
    }
}

internal fun World.countNearbyMycelium(
    x: Int,
    y: Int,
    z: Int,
): Int {
    var nearbyMycelium = 0
    for (nearX in x - 2..x + 2) {
        for (nearZ in z - 2..z + 2) {
            if (!blockExists(nearX, y, nearZ)) continue
            if (getBlock(nearX, y - 1, nearZ) == Blocks.mycelium) nearbyMycelium++
            if (getBlock(nearX, y, nearZ) == Blocks.mycelium) nearbyMycelium++
        }
    }
    return nearbyMycelium
}

internal fun World.maybeGrowMushroom(
    x: Int,
    y: Int,
    z: Int,
) {
    if (rand.nextDouble() >= WITCH_WATER_MUSHROOM_CHANCE) return
    for (targetX in x - 1..x + 1) {
        for (targetZ in z - 1..z + 1) {
            val canGrow =
                blockExists(targetX, y, targetZ) &&
                    getBlock(targetX, y - 1, targetZ) == Blocks.mycelium &&
                    isAirBlock(targetX, y, targetZ)
            if (!canGrow) continue
            val mushroom = if (rand.nextBoolean()) Blocks.brown_mushroom else Blocks.red_mushroom
            setBlock(targetX, y, targetZ, mushroom)
            return
        }
    }
}

internal fun World.spawnReactionMobs(
    x: Int,
    y: Int,
    z: Int,
    spawn: VesselAlchemy.Mob,
) {
    if (difficultySetting == EnumDifficulty.PEACEFUL) return
    repeat(REACTION_MOB_SPAWN_ATTEMPTS) {
        val mob = EntityList.createEntityByName(spawn.name, this) as? EntityLiving ?: return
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
                base + (rand.nextDouble() - rand.nextDouble()) * REACTION_MOB_SPAWN_RADIUS + center
            )

        val spawnX = offset(x, 0.5)
        val spawnY = offset(y, 0.0)
        val spawnZ = offset(z, 0.5)
        if (spawnY !in 0..<height || !blockExists(spawnX, spawnY, spawnZ)) {
            return@repeat
        }
        mob.setPosition(spawnX.toDouble(), spawnY.toDouble(), spawnZ.toDouble())
        if (getCollidingBoundingBoxes(mob, mob.boundingBox).isEmpty() && spawnEntityInWorld(mob)) {
            playAuxSFX(MOB_SPAWNER_PARTICLES_EVENT, x, y, z, 0)
            mob.spawnExplosionParticle()
            if (spawn.singleSpawn) return
        }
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
        stack.item === Items.milk_bucket -> {
            ItemStack(Items.bucket)
        }

        stack.item === Items.mushroom_stew -> {
            ItemStack(Items.bowl)
        }

        stack.item is ItemBucketMilk -> {
            stack.item.getContainerItem(stack) ?: ItemStack(Items.bucket)
        }

        stack.item.hasContainerItem(stack) -> {
            stack.item.getContainerItem(stack)
        }

        else -> {
            null
        }
    }

internal fun ItemStack.isVesselRemainder(): Boolean =
    isEmptyBucket() || item === Items.bowl || item === Items.glass_bottle
