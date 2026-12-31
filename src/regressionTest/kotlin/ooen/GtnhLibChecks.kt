package ooen

import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import com.gtnewhorizon.gtnhlib.api.blockstate.IBlockWithProperties
import com.gtnewhorizon.gtnhlib.api.blockstate.PropertyDefinition
import com.gtnewhorizon.gtnhlib.api.thaumcraft.EnhancedInfusionRecipe
import com.gtnewhorizon.gtnhlib.blockpos.BlockPos
import com.gtnewhorizon.gtnhlib.blockstate.registry.BlockPropertyRegistry
import com.gtnewhorizon.gtnhlib.client.model.loading.ModelDeserializer
import com.gtnewhorizon.gtnhlib.client.model.loading.ResourceLoc
import com.gtnewhorizon.gtnhlib.client.model.state.StateDeserializer
import com.gtnewhorizon.gtnhlib.client.model.state.StateModelMap
import com.gtnewhorizon.gtnhlib.client.model.unbaked.JSONModel
import com.gtnewhorizon.gtnhlib.client.renderer.cel.api.util.ColorMixer
import com.gtnewhorizon.gtnhlib.util.DirectionUtil
import com.gtnewhorizon.gtnhlib.util.ItemUtil
import com.gtnewhorizon.gtnhlib.util.data.BlockMeta
import com.gtnewhorizon.gtnhlib.util.numberformatting.NumberFormatConfig
import com.gtnewhorizon.gtnhlib.util.numberformatting.NumberFormatUtil
import cpw.mods.fml.common.registry.GameRegistry
import java.io.InputStreamReader
import net.minecraft.block.Block
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.util.StatCollector
import net.minecraft.util.StringTranslate
import net.minecraft.util.Vec3
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import ooen.core.VanillaWood
import ooen.cribrum.SIEVE_STAGE
import ooen.cribrum.Sieve
import ooen.cribrum.SieveStage
import ooen.cribrum.Strainer
import ooen.fundamentum.BarrelContents
import ooen.fundamentum.CompostBarrel
import ooen.fundamentum.Fundamentum
import ooen.fundamentum.INFESTED_MATURE
import ooen.fundamentum.InfestedLeaves
import ooen.industria.AUTO_SIEVE_OUTLINE
import ooen.industria.AutoMachineBlock
import ooen.industria.AutoSieveTile
import ooen.industria.MachineStatus
import ooen.industria.rotation.ROTARY_FACING
import ooen.industria.rotation.RotaryBlock
import ooen.industria.rotation.RotaryFacing
import ooen.industria.rotation.RotaryPart
import ooen.industria.rotation.RotationAxis
import ooen.materia.ORE_FORM
import ooen.materia.OreBlock
import ooen.materia.OreForm
import ooen.transmutatio.Crucible
import ooen.transmutatio.CrucibleContents
import ooen.transmutatio.END_CAKE_BITES
import ooen.transmutatio.EndCake
import ooen.transmutatio.STAINED_GLASS_COLOR
import ooen.transmutatio.STAINED_GLASS_COLORS
import ooen.transmutatio.StainedGlassColor
import ooen.vessel.BlockInspectionContext

internal fun checkGtnhLibIntegrations() {
    val world = FeatureTestWorld()
    checkOreBlockCustomSound(world)
    checkOutlineShapes(world)
    checkBlockProperties()
    checkJsonBlockModels()
    checkNumberFormatting(world)
    checkUtilityHelpers()
}

private fun checkOreBlockCustomSound(world: FeatureTestWorld) {
    val ore = OreBlock("Iron", 0xFFFFFF)
    world.setBlock(0, 10, 0, ore, 0, 2)
    check(ore.getSound(world, 0, 10, 0) === Block.soundTypeGravel)
    world.setBlockMetadataWithNotify(0, 10, 0, 1, 2)
    check(ore.getSound(world, 0, 10, 0) === Block.soundTypeSand)
    world.setBlockMetadataWithNotify(0, 10, 0, 2, 2)
    check(ore.getSound(world, 0, 10, 0) === Block.soundTypeSand)
}

private fun checkOutlineShapes(world: FeatureTestWorld) {
    val barrel = CompostBarrel(VanillaWood.OAK)
    check(barrel.renderType == 0)
    val dynamicBarrel = CompostBarrel(null, "barrel_bop_test", hasJsonModel = false)
    check(dynamicBarrel.renderType == Fundamentum.barrelRenderType)
    val barrelShape = barrel.getOutlineShape(world, 0, 10, 0)
    check(!barrelShape.isEmpty && barrelShape.lines.isNotEmpty())
    // Outer margin outside the 2/16..14/16 barrel shell should miss; the center bottom should hit.
    check(
        barrelShape.rayTrace(
            0,
            10,
            0,
            Vec3.createVectorHelper(0.05, 11.5, 0.05),
            Vec3.createVectorHelper(0.05, 9.5, 0.05),
        ) == null
    )
    check(
        barrelShape.rayTrace(
            0,
            10,
            0,
            Vec3.createVectorHelper(0.5, 11.5, 0.5),
            Vec3.createVectorHelper(0.5, 9.5, 0.5),
        ) != null
    )

    val crucible = Crucible(null)
    check(crucible.renderType == 0)
    val crucibleShape = crucible.getOutlineShape(world, 0, 10, 0)
    check(!crucibleShape.isEmpty && crucibleShape.lines.isNotEmpty())
    // Gap between crucible feet near y = 0.05 should miss; center floor should hit.
    check(
        crucibleShape.rayTrace(
            0,
            10,
            0,
            Vec3.createVectorHelper(-0.5, 10.05, 0.5),
            Vec3.createVectorHelper(1.5, 10.05, 0.5),
        ) == null
    )
    check(
        crucibleShape.rayTrace(
            0,
            10,
            0,
            Vec3.createVectorHelper(0.5, 11.5, 0.5),
            Vec3.createVectorHelper(0.5, 9.5, 0.5),
        ) != null
    )

    val sieve = Sieve(Items.string, VanillaWood.OAK)
    check(sieve.renderType == 0)
    val sieveShape = sieve.getOutlineShape(world, 0, 10, 0)
    check(!sieveShape.isEmpty && sieveShape.lines.isNotEmpty())
    // Center ray downward should hit the clickable mesh plane; low center horizontal ray misses.
    check(
        sieveShape.rayTrace(
            0,
            10,
            0,
            Vec3.createVectorHelper(0.5, 11.5, 0.5),
            Vec3.createVectorHelper(0.5, 9.5, 0.5),
        ) != null
    )
    check(
        sieveShape.rayTrace(
            0,
            10,
            0,
            Vec3.createVectorHelper(-0.5, 10.3, 0.5),
            Vec3.createVectorHelper(1.5, 10.3, 0.5),
        ) == null
    )

    val strainer = Strainer(VanillaWood.OAK)
    check(strainer.renderType == 0)
    val strainerShape = strainer.getOutlineShape(world, 0, 10, 0)
    check(!strainerShape.isEmpty && strainerShape.lines.isNotEmpty())
    check(
        strainerShape.rayTrace(
            0,
            10,
            0,
            Vec3.createVectorHelper(0.5, 11.5, 0.5),
            Vec3.createVectorHelper(0.5, 9.5, 0.5),
        ) != null
    )

    val autoSieve = AutoMachineBlock("auto_sieve", ::AutoSieveTile, outline = AUTO_SIEVE_OUTLINE)
    check(autoSieve.renderType == 0)
    val autoSieveShape = autoSieve.getOutlineShape(world, 0, 10, 0)
    check(!autoSieveShape.isEmpty && autoSieveShape.lines.isNotEmpty())
    check(
        autoSieveShape.rayTrace(
            0,
            10,
            0,
            Vec3.createVectorHelper(0.5, 11.5, 0.5),
            Vec3.createVectorHelper(0.5, 9.5, 0.5),
        ) != null
    )
    check(
        autoSieveShape.rayTrace(
            0,
            10,
            0,
            Vec3.createVectorHelper(-0.5, 10.3, 0.5),
            Vec3.createVectorHelper(1.5, 10.3, 0.5),
        ) == null
    )
}

private fun checkBlockProperties() {
    val axle = RotaryBlock(RotaryPart.AXLE)
    val grinder = RotaryBlock(RotaryPart.GRINDER)
    val sifter = RotaryBlock(RotaryPart.SIFTER)
    val wheel = RotaryBlock(RotaryPart.WHEEL)
    check(wheel.renderType == -1)
    check(axle.renderType == grinder.renderType && axle.renderType == sifter.renderType)
    val leaves = InfestedLeaves()
    val ore = OreBlock("Iron", 0xFFFFFF)
    val cake = EndCake(false)
    val stained = checkNotNull(GameRegistry.findBlock("ooen_transmutatio", "stained_glass_barrel"))

    // BlockStates.<clinit> casts BlockAir to GTNHLib's mixin interface, which is absent in
    // headless regression tests. Verify each IBlockWithProperties definition directly.
    fun definitionOf(block: Block): PropertyDefinition {
        check(block is IBlockWithProperties) { "${block.javaClass.name} must declare properties" }
        val ctor = PropertyDefinition.Builder::class.java.getDeclaredConstructor(String::class.java)
        ctor.isAccessible = true
        val builder = ctor.newInstance(block.unlocalizedName)
        block.defineProperties(builder)
        val build = PropertyDefinition.Builder::class.java.getDeclaredMethod("build")
        build.isAccessible = true
        return build.invoke(builder) as PropertyDefinition
    }

    check(definitionOf(axle).hasProperty(ROTARY_FACING))
    check(
        ROTARY_FACING.values ==
            listOf(RotaryFacing.SOUTH, RotaryFacing.EAST, RotaryFacing.NORTH, RotaryFacing.WEST)
    )
    check(ROTARY_FACING.getValueName(RotaryFacing.NORTH) == "north")
    check(ROTARY_FACING.getValueName(RotaryFacing.SOUTH) == "south")
    check(RotationAxis.from(RotaryFacing.SOUTH.ordinal) == RotationAxis.Z)
    check(RotationAxis.from(RotaryFacing.NORTH.ordinal) == RotationAxis.Z)
    check(RotationAxis.from(RotaryFacing.EAST.ordinal) == RotationAxis.X)
    check(RotationAxis.from(RotaryFacing.WEST.ordinal) == RotationAxis.X)

    check(definitionOf(leaves).hasProperty(INFESTED_MATURE))
    check(INFESTED_MATURE.values == listOf(false, true))

    check(definitionOf(ore).hasProperty(ORE_FORM))
    check(ORE_FORM.values == listOf(OreForm.GRAVEL, OreForm.SAND, OreForm.POWDER))
    check(ORE_FORM.getValueName(OreForm.GRAVEL) == "gravel")
    check(ORE_FORM.getValueName(OreForm.SAND) == "sand")
    check(ORE_FORM.getValueName(OreForm.POWDER) == "powder")

    check(definitionOf(cake).hasProperty(END_CAKE_BITES))
    check(END_CAKE_BITES.values.containsAll(listOf(0, 3, 6, 15)))

    check(definitionOf(stained).hasProperty(STAINED_GLASS_COLOR))
    check(STAINED_GLASS_COLOR.getValueName(StainedGlassColor.WHITE) == "white")
    check(STAINED_GLASS_COLOR.getValueName(StainedGlassColor.SILVER) == "silver")
    check(STAINED_GLASS_COLOR.getValueName(StainedGlassColor.RED) == "red")
    check(STAINED_GLASS_COLOR.getValueName(StainedGlassColor.BLACK) == "black")
    check(
        STAINED_GLASS_COLOR.values.map { STAINED_GLASS_COLOR.getValueName(it) } ==
            STAINED_GLASS_COLORS
    )
    checkLegacyStainedGlassColor(stained)

    val sieve = Sieve(Items.string, VanillaWood.OAK)
    check(definitionOf(sieve).hasProperty(SIEVE_STAGE))
    check(SIEVE_STAGE.values == listOf(SieveStage.FRAME, SieveStage.MESH, SieveStage.LOADED))
}

@Suppress("DEPRECATION")
private fun checkLegacyStainedGlassColor(stained: Block) {
    check(
        BlockPropertyRegistry.getBlockState(stained, 0).getPropertyValue<String>("color") == "white"
    )
    check(
        BlockPropertyRegistry.getBlockState(stained, 15).getPropertyValue<String>("color") ==
            "black"
    )
    val stainedItem = checkNotNull(Item.getItemFromBlock(stained))
    check(
        BlockPropertyRegistry.getBlockState(ItemStack(stainedItem, 1, 14))
            .getPropertyValue<String>("color") == "red"
    )
}

private fun checkJsonBlockModels() {
    // GTNHLib's FileResourcePack mixin rejects blockstate JSONs unless pack_format >= 4.
    val packMeta =
        requireNotNull(RegressionTests::class.java.getResourceAsStream("/pack.mcmeta")) {
                "Missing pack.mcmeta required by GTNHLib JSON blockstate loader"
            }
            .bufferedReader()
            .use { JsonParser().parse(it).asJsonObject }
    check(packMeta.getAsJsonObject("pack").get("pack_format").asInt >= 4) {
        "pack.mcmeta pack_format must be >= 4 for GTNHLib JSON models"
    }

    val gson =
        GsonBuilder()
            .registerTypeAdapter(StateModelMap::class.java, StateDeserializer())
            .registerTypeAdapter(JSONModel::class.java, ModelDeserializer())
            .create()
    val modelCache = mutableMapOf<ResourceLoc.ModelLoc, JSONModel>()

    fun loadModel(loc: ResourceLoc.ModelLoc): JSONModel =
        modelCache.getOrPut(loc) {
            val resource = "/assets/${loc.owner()}/models/${loc.path()}.json"
            val stream =
                requireNotNull(RegressionTests::class.java.getResourceAsStream(resource)) {
                    "Missing JSON model resource: $resource"
                }
            stream.use { gson.fromJson(InputStreamReader(it), JSONModel::class.java) }
        }

    val woodSuffixes = listOf("", "_spruce", "_birch", "_jungle", "_acacia", "_dark_oak")
    val blockstates = buildList {
        woodSuffixes.forEach { add("ooen_fundamentum" to "barrel$it") }
        add("ooen_transmutatio" to "stone_barrel")
        add("ooen_transmutatio" to "glass_barrel")
        add("ooen_transmutatio" to "stained_glass_barrel")
        add("ooen_transmutatio" to "fired_crucible")
        woodSuffixes.forEach { add("ooen_transmutatio" to "wooden_crucible$it") }
        woodSuffixes.forEach { add("ooen_cribrum" to "sieve$it") }
        woodSuffixes.forEach { add("ooen_compressio" to "compressed_sieve$it") }
        woodSuffixes.forEach { add("ooen_cribrum" to "strainer$it") }
        add("ooen_industria" to "auto_sieve")
        add("ooen_industria" to "mana_sieve")
        add("ooen_nexus" to "barrel_thaumium")
    }

    for ((domain, id) in blockstates) {
        val statePath = "/assets/$domain/blockstates/$id.json"
        val raw =
            requireNotNull(RegressionTests::class.java.getResourceAsStream(statePath)) {
                    "Missing blockstate resource: $statePath"
                }
                .bufferedReader()
                .use { it.readText() }
        checkNotNull(gson.fromJson(raw, StateModelMap::class.java)) {
            "Failed to deserialize blockstate: $statePath"
        }
        val variants = JsonParser().parse(raw).asJsonObject.getAsJsonObject("variants")
        check(variants.entrySet().isNotEmpty()) { "Empty variants in $statePath" }
        if (id == "stained_glass_barrel") {
            check(variants.entrySet().size == STAINED_GLASS_COLORS.size)
        }
        for ((_, entry) in variants.entrySet()) {
            val modelId = entry.asJsonObject.get("model").asString
            val resolved =
                loadModel(ResourceLoc.ModelLoc.fromStr(modelId)).resolveParents(::loadModel)
            check(resolved is JSONModel) { "Failed to resolve parents for $modelId" }
            val modelRaw =
                requireNotNull(
                        RegressionTests::class
                            .java
                            .getResourceAsStream(
                                "/assets/${modelId.substringBefore(':')}/models/${modelId.substringAfter(':')}.json"
                            )
                    )
                    .bufferedReader()
                    .use { it.readText() }
            val textures = JsonParser().parse(modelRaw).asJsonObject.getAsJsonObject("textures")
            for ((_, texValue) in textures.entrySet()) {
                val tex = texValue.asString
                // GTNHLib's JSONModel.getParticle() strips "^minecraft:" while TextureMap keys do
                // not.
                check(!tex.startsWith("minecraft:")) {
                    "Omit 'minecraft:' prefix in $modelId texture '$tex' so GTNHLib particle lookup matches"
                }
                val texDomain = if (':' in tex) tex.substringBefore(':') else "minecraft"
                val texPath = if (':' in tex) tex.substringAfter(':') else tex
                if (texDomain.startsWith("ooen_")) {
                    checkNotNull(
                        RegressionTests::class
                            .java
                            .getResourceAsStream("/assets/$texDomain/textures/$texPath.png")
                    ) {
                        "Missing texture referenced by $modelId: $tex"
                    }
                }
            }
        }
    }
}

private fun checkNumberFormatting(world: FeatureTestWorld) {
    for (domain in
        listOf(
            "ooen_fundamentum",
            "ooen_cribrum",
            "ooen_transmutatio",
            "ooen_industria",
            "ooen_vita",
            "ooen_nexus",
        )) {
        val stream =
            requireNotNull(
                RegressionTests::class.java.getResourceAsStream("/assets/$domain/lang/en_US.lang")
            ) {
                "Missing lang resource for $domain"
            }
        stream.use(StringTranslate::inject)
    }
    val previousUnit = NumberFormatConfig.useForgeFluidMillibuckets
    try {
        val barrel = CompostBarrel(VanillaWood.OAK)
        val contents = BarrelContents().apply { worldObj = world }
        contents.fill(ForgeDirection.UP, FluidStack(FluidRegistry.WATER, 1_000), true)

        val pos = BlockPos(0, 10, 0)
        NumberFormatConfig.useForgeFluidMillibuckets = true
        val mbFormatted = NumberFormatUtil.formatFluid(1_000)
        check(mbFormatted.endsWith(" mB"))
        val mbLines = mutableListOf<String>()
        barrel.appendInspectionTooltip(BlockInspectionContext(world, pos, contents), mbLines)
        check(mbLines.any { it.contains(mbFormatted) }) { "Unexpected barrel lines: $mbLines" }

        NumberFormatConfig.useForgeFluidMillibuckets = false
        val literFormatted = NumberFormatUtil.formatFluid(1_000)
        check(literFormatted.endsWith(" L"))
        val literLines = mutableListOf<String>()
        barrel.appendInspectionTooltip(BlockInspectionContext(world, pos, contents), literLines)
        check(literLines.any { it.contains(literFormatted) }) {
            "Unexpected barrel lines: $literLines"
        }

        val crucible = Crucible(null)
        val crucibleTile =
            CrucibleContents().apply {
                worldObj = world
                blockType = crucible
                fill(ForgeDirection.UP, FluidStack(FluidRegistry.LAVA, 1_000), true)
            }
        val crucibleLines = mutableListOf<String>()
        crucible.appendInspectionTooltip(
            BlockInspectionContext(world, pos, crucibleTile),
            crucibleLines,
        )
        check(
            crucibleLines.any {
                it.contains(
                    "${NumberFormatUtil.formatNumber(1_000)}/${NumberFormatUtil.formatFluid(crucible.capacity)}"
                )
            }
        ) {
            "Unexpected crucible lines: $crucibleLines"
        }

        val machine = AutoMachineBlock("auto_sieve", ::AutoSieveTile)
        val tag =
            NBTTagCompound().apply {
                setInteger("OoenEnergy", 12_500)
                setInteger("OoenMaxEnergy", 40_000)
                setString("OoenPowerKey", "ooen.machine.energy")
            }
        val machineLines = mutableListOf<String>()
        machine.appendInspectionTooltip(
            BlockInspectionContext(world, pos, null, tag),
            machineLines,
        )
        check(
            machineLines.any {
                it.contains(NumberFormatUtil.formatNumber(12_500)) &&
                    it.contains(NumberFormatUtil.formatNumber(40_000))
            }
        ) {
            "Unexpected machine lines: $machineLines"
        }

        val noToolTag =
            NBTTagCompound().apply {
                setInteger("OoenEnergy", 0)
                setInteger("OoenMaxEnergy", 10_000)
                setString("OoenPowerKey", "ooen.machine.energy")
                setInteger("OoenStatus", MachineStatus.NO_TOOL.ordinal)
                setString("OoenStatusKey", "ooen.machine.status.no_mesh")
            }
        val noToolLines = mutableListOf<String>()
        machine.appendInspectionTooltip(
            BlockInspectionContext(world, pos, null, noToolTag),
            noToolLines,
        )
        check(noToolLines.any { it == "Insert a mesh" }) {
            "Expected missing-mesh Waila status: $noToolLines"
        }

        val strainer = Strainer(VanillaWood.OAK)
        val dryStrainerLines = mutableListOf<String>()
        strainer.appendInspectionTooltip(
            BlockInspectionContext(
                world,
                pos,
                null,
                NBTTagCompound().apply {
                    setBoolean("OoenHasWater", false)
                    setInteger("OoenCatchSlots", 0)
                    setInteger("OoenMaxSlots", 8)
                },
            ),
            dryStrainerLines,
        )
        check(dryStrainerLines.any { it == "Needs a water source above" }) {
            "Unexpected strainer lines: $dryStrainerLines"
        }

        val sifter = RotaryBlock(RotaryPart.SIFTER)
        val sifterLines = mutableListOf<String>()
        sifter.appendInspectionTooltip(
            BlockInspectionContext(
                world,
                pos,
                null,
                NBTTagCompound().apply {
                    setBoolean("OoenNeedsSieve", true)
                    setInteger("OoenTorque", 0)
                },
            ),
            sifterLines,
        )
        check(
            sifterLines.contains("Place a regular sieve above") &&
                sifterLines.contains("No rotary power")
        ) {
            "Unexpected rotary sifter lines: $sifterLines"
        }

        for (doll in listOf("pech_doll", "crimson_doll", "coven_doll")) {
            val key = "item.ooen.$doll.desc"
            check(StatCollector.canTranslate(key)) { "Missing doll tooltip key: $key" }
        }
    } finally {
        NumberFormatConfig.useForgeFluidMillibuckets = previousUnit
    }
}

private fun checkUtilityHelpers() {
    check(DirectionUtil.yawToDirection(0f) == ForgeDirection.NORTH)
    check(DirectionUtil.yawToDirection(90f) == ForgeDirection.EAST)
    check(DirectionUtil.yawToDirection(180f) == ForgeDirection.SOUTH)
    check(DirectionUtil.yawToDirection(270f) == ForgeDirection.WEST)
    check(DirectionUtil.yawToDirection(-90f) == ForgeDirection.WEST)

    val foliage = 0x48B518
    check((ColorMixer.mix(0xFFFFFF, foliage, 0f) and 0xFFFFFF) == foliage)
    check((ColorMixer.mix(0xFFFFFF, foliage, 1f) and 0xFFFFFF) == 0xFFFFFF)

    val one = ItemStack(Blocks.cobblestone, 1)
    val stack = ItemStack(Blocks.cobblestone, 64)
    val tagged =
        ItemStack(Blocks.cobblestone, 1).apply {
            tagCompound = NBTTagCompound().apply { setBoolean("Tag", true) }
        }
    check(ItemUtil.areStacksEqual(one, stack))
    check(!ItemUtil.areStacksEqual(one, tagged))
    check(!ItemUtil.areStacksEqual(null, null))

    check(BlockMeta(Blocks.stone, 1) == BlockMeta(Blocks.stone, 1))
    check(BlockMeta(Blocks.stone, 1) != BlockMeta(Blocks.stone, 2))

    val replacement =
        EnhancedInfusionRecipe.Replacement(
            ItemStack(Items.water_bucket),
            ItemStack(Items.bucket),
            false,
        )
    val infusion =
        EnhancedInfusionRecipe(
            "OOEN_TEST",
            ItemStack(Blocks.sapling),
            0,
            null,
            ItemStack(Blocks.sapling),
            arrayOf(ItemStack(Items.water_bucket)),
            listOf(replacement),
        )
    check(infusion.replacements.single() == replacement)
    check(infusion.replacements.single().output().item === Items.bucket)
}
