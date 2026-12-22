package ooen

import com.gtnewhorizon.gtnhlib.blockpos.BlockPos
import com.gtnewhorizon.gtnhlib.blockstate.properties.BooleanBlockProperty
import com.gtnewhorizon.gtnhlib.blockstate.properties.IntegerBlockProperty
import com.gtnewhorizon.gtnhlib.blockstate.registry.BlockPropertyRegistry
import com.gtnewhorizon.gtnhlib.geometry.Axis
import com.gtnewhorizon.gtnhlib.geometry.DirectionTransform
import com.gtnewhorizon.gtnhlib.util.numberformatting.NumberFormatConfig
import com.gtnewhorizon.gtnhlib.util.numberformatting.NumberFormatUtil
import net.minecraft.block.Block
import net.minecraft.init.Items
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.util.StringTranslate
import net.minecraft.util.Vec3
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import ooen.cribrum.Sieve
import ooen.cribrum.Strainer
import ooen.fundamentum.BarrelContents
import ooen.fundamentum.CompostBarrel
import ooen.fundamentum.InfestedLeaves
import ooen.fundamentum.VanillaWood
import ooen.industria.AutoMachineBlock
import ooen.industria.AutoSieveTile
import ooen.industria.rotation.RotaryAxisProperty
import ooen.industria.rotation.RotaryBlock
import ooen.industria.rotation.RotaryPart
import ooen.industria.rotation.RotationAxis
import ooen.materia.OreBlock
import ooen.transmutatio.Crucible
import ooen.transmutatio.CrucibleContents
import ooen.transmutatio.EndCake
import ooen.vessel.BlockInspectionContext

internal fun checkGtnhLibIntegrations() {
    val world = FeatureTestWorld()
    checkOreBlockCustomSound(world)
    checkOutlineShapes(world)
    checkBlockProperties()
    checkNumberFormatting(world)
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
}

private fun checkBlockProperties() {
    val axle = RotaryBlock(RotaryPart.AXLE)
    val zState = BlockPropertyRegistry.getBlockState(axle, RotationAxis.Z.ordinal)
    val xState = BlockPropertyRegistry.getBlockState(axle, RotationAxis.X.ordinal)
    check(zState.getPropertyValue<Axis>("axis") == Axis.Z)
    check(xState.getPropertyValue<Axis>("axis") == Axis.X)
    val rotateY = DirectionTransform.rotate(ForgeDirection.UP, 1)
    check(RotaryAxisProperty.transform(Axis.Z, rotateY) == Axis.X)
    check(RotaryAxisProperty.transform(Axis.X, rotateY) == Axis.Z)
    check(!RotaryAxisProperty.isValidAxis(Axis.Y))

    BlockPropertyRegistry.registerProperty(
        InfestedLeaves::class.java,
        BooleanBlockProperty.flag("mature", 1),
    )
    val leaves = InfestedLeaves()
    check(
        BlockPropertyRegistry.getBlockState(leaves, 0).getPropertyValue<Boolean>("mature") == false
    )
    check(
        BlockPropertyRegistry.getBlockState(leaves, 1).getPropertyValue<Boolean>("mature") == true
    )

    BlockPropertyRegistry.registerProperty(
        OreBlock::class.java,
        IntegerBlockProperty.meta("form").map(listOf("gravel", "sand", "powder")),
    )
    val ore = OreBlock("Iron", 0xFFFFFF)
    check(BlockPropertyRegistry.getBlockState(ore, 0).getPropertyValue<String>("form") == "gravel")
    check(BlockPropertyRegistry.getBlockState(ore, 1).getPropertyValue<String>("form") == "sand")
    check(BlockPropertyRegistry.getBlockState(ore, 2).getPropertyValue<String>("form") == "powder")

    BlockPropertyRegistry.registerProperty(EndCake::class.java, IntegerBlockProperty.meta("bites"))
    val cake = EndCake(false)
    check(BlockPropertyRegistry.getBlockState(cake, 3).getPropertyValue<Int>("bites") == 3)
}

private fun checkNumberFormatting(world: FeatureTestWorld) {
    for (domain in listOf("ooen_fundamentum", "ooen_transmutatio", "ooen_industria", "ooen_vita")) {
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
    } finally {
        NumberFormatConfig.useForgeFluidMillibuckets = previousUnit
    }
}
