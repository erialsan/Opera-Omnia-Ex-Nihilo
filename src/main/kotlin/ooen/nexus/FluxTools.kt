package ooen.nexus

import cofh.api.energy.ItemEnergyContainer
import cofh.api.item.IEmpowerableItem
import cpw.mods.fml.common.registry.GameRegistry
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.util.IIcon
import net.minecraft.util.StatCollector
import net.minecraftforge.oredict.OreDictionary
import net.minecraftforge.oredict.ShapedOreRecipe
import ooen.PoweredHarvestTool
import ooen.fundamentum.Fundamentum
import ooen.fundamentum.PoweredCrook
import ooen.malleus.Malleus
import ooen.malleus.PoweredHammer

internal const val REDSTONE_ARSENAL = "RedstoneArsenal"

internal object FluxTools {
    private val crook = FluxCrook()
    private val hammer = FluxHammer()

    fun register() {
        GameRegistry.registerItem(crook, "flux_crook")
        GameRegistry.registerItem(hammer, "flux_hammer")
    }

    fun registerRecipes() {
        val material = GameRegistry.findItem(REDSTONE_ARSENAL, "material") ?: return
        val woodCrook = checkNotNull(GameRegistry.findItem("ooen_fundamentum", "crook"))
        val ironHammer = checkNotNull(GameRegistry.findItem("ooen_malleus", "iron_hammer"))
        // Keep the Ex Astris layouts and add the tool being upgraded in a free slot.
        GameRegistry.addRecipe(
            ShapedOreRecipe(
                ItemStack(crook),
                "xxy",
                "cx ",
                "yx ",
                'x',
                ItemStack(material, 1, 192),
                'y',
                "gemCrystalFlux",
                'c',
                ItemStack(woodCrook, 1, OreDictionary.WILDCARD_VALUE),
            )
        )
        GameRegistry.addRecipe(
            ShapedOreRecipe(
                ItemStack(hammer),
                " x ",
                "hyx",
                "y  ",
                'x',
                "ingotElectrumFlux",
                'y',
                ItemStack(material, 1, 193),
                'h',
                ironHammer,
            )
        )
    }
}

private abstract class FluxTool(
    id: String,
    private val cost: Int,
    private val boostedCost: Int,
    private val speed: Float,
) : ItemEnergyContainer(160_000, 1_600), IEmpowerableItem, PoweredHarvestTool {
    private lateinit var activeIcon: IIcon
    private lateinit var drainedIcon: IIcon

    init {
        setUnlocalizedName("ooen.$id")
        setTextureName("ooen_nexus:$id")
        setCreativeTab(Fundamentum.creativeTab)
        setMaxStackSize(1)
        setNoRepair()
        setFull3D()
    }

    override fun isEmpowered(stack: ItemStack): Boolean =
        stack.tagCompound?.getBoolean("Empowered") == true

    override fun setEmpoweredState(
        stack: ItemStack,
        state: Boolean,
    ): Boolean {
        if (state && getEnergyStored(stack) < boostedCost) return false
        val tag = stack.tagCompound ?: NBTTagCompound().also { stack.tagCompound = it }
        tag.setBoolean("Empowered", state)
        return true
    }

    override fun onStateChange(
        player: EntityPlayer,
        stack: ItemStack,
    ) {
        val pitch = if (isEmpowered(stack)) 1.4f else 0.7f
        player.worldObj.playSoundAtEntity(player, "random.orb", 0.3f, pitch)
    }

    override fun consumeHarvestEnergy(stack: ItemStack): Boolean {
        val needed = energyPerUse(stack)
        if (getEnergyStored(stack) < needed) return false
        extractEnergy(stack, needed, false)
        return true
    }

    override fun extractEnergy(
        stack: ItemStack,
        amount: Int,
        simulate: Boolean,
    ): Int {
        val extracted = super.extractEnergy(stack, amount, simulate)
        if (!simulate && isEmpowered(stack) && getEnergyStored(stack) < boostedCost) {
            setEmpoweredState(stack, false)
        }
        return extracted
    }

    private fun energyPerUse(stack: ItemStack) = if (isEmpowered(stack)) boostedCost else cost

    protected fun poweredSpeed(stack: ItemStack): Float =
        when {
            getEnergyStored(stack) < energyPerUse(stack) -> 1f
            isEmpowered(stack) -> speed * 3f
            else -> speed
        }

    override fun showDurabilityBar(stack: ItemStack): Boolean = true

    override fun getDurabilityForDisplay(stack: ItemStack): Double =
        1.0 - getEnergyStored(stack).toDouble() / getMaxEnergyStored(stack)

    @SideOnly(Side.CLIENT)
    override fun registerIcons(register: IIconRegister) {
        super.registerIcons(register)
        activeIcon = register.registerIcon("${iconString}_active")
        drainedIcon = register.registerIcon("${iconString}_drained")
    }

    @SideOnly(Side.CLIENT)
    override fun getIconIndex(stack: ItemStack): IIcon =
        when {
            getEnergyStored(stack) < energyPerUse(stack) -> drainedIcon
            isEmpowered(stack) -> activeIcon
            else -> itemIcon
        }

    @SideOnly(Side.CLIENT)
    override fun getIcon(
        stack: ItemStack,
        pass: Int,
    ): IIcon = getIconIndex(stack)

    @SideOnly(Side.CLIENT)
    override fun addInformation(
        stack: ItemStack,
        player: EntityPlayer,
        tooltip: MutableList<String>,
        advanced: Boolean,
    ) {
        tooltip.add("${getEnergyStored(stack)} / ${getMaxEnergyStored(stack)} RF")
        if (isEmpowered(stack)) {
            tooltip.add(StatCollector.translateToLocal("ooen.flux_tool.empowered"))
        }
    }
}

private class FluxCrook : FluxTool("flux_crook", 400, 1_200, 4f), PoweredCrook {
    override fun getDigSpeed(
        stack: ItemStack,
        block: Block,
        metadata: Int,
    ): Float = if (block.material == Material.leaves) poweredSpeed(stack) else 1f
}

private class FluxHammer : FluxTool("flux_hammer", 200, 1_600, 8f), PoweredHammer {
    override fun canHarvestBlock(
        block: Block,
        stack: ItemStack,
    ): Boolean = Malleus.canCrush(block, compressed = false)

    override fun getDigSpeed(
        stack: ItemStack,
        block: Block,
        metadata: Int,
    ): Float =
        if (Malleus.canCrush(block, compressed = false, metadata)) poweredSpeed(stack) else 1f
}
