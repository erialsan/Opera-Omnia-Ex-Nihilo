package ooen.vessel

import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.enchantment.Enchantment
import net.minecraft.enchantment.EnchantmentHelper
import net.minecraft.entity.EntityLivingBase
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemCloth
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.world.World
import ooen.tool.TableEnchantableItem

internal abstract class ProcessingVessel(
    name: String,
    slots: Int,
) : ProcessingInventory(name, slots) {
    private val levels = mutableMapOf<Int, Int>()

    fun level(enchantment: Enchantment): Int = levels[enchantment.effectId] ?: 0

    val efficiencyMultiplier: Int
        get() = 1 + level(Enchantment.efficiency)

    fun applyEnchantments(
        stack: ItemStack,
        supported: List<Enchantment>,
    ) {
        levels.clear()
        for (enchantment in supported) {
            val id = enchantment.effectId
            val level = EnchantmentHelper.getEnchantmentLevel(id, stack)
            if (level > 0) levels[id] = level.coerceAtMost(enchantment.maxLevel)
        }
        markDirty()
    }

    fun enchantDrop(stack: ItemStack) {
        if (levels.isNotEmpty()) EnchantmentHelper.setEnchantments(levels, stack)
    }

    override fun writeToNBT(tag: NBTTagCompound) {
        super.writeToNBT(tag)
        val saved = NBTTagCompound()
        for ((id, level) in levels) saved.setInteger(id.toString(), level)
        tag.setTag("VesselEnchantments", saved)
    }

    override fun readFromNBT(tag: NBTTagCompound) {
        super.readFromNBT(tag)
        val saved = tag.getCompoundTag("VesselEnchantments")
        levels.clear()
        for (enchantment in VESSEL_ENCHANTMENTS) {
            val id = enchantment.effectId
            val level = saved.getInteger(id.toString()).coerceIn(0, enchantment.maxLevel)
            if (level > 0) levels[id] = level
        }
    }
}

private val VESSEL_ENCHANTMENTS =
    listOf(Enchantment.efficiency, Enchantment.thorns, Enchantment.fireAspect)

internal abstract class EnchantableVesselBlock(material: Material) : Block(material) {
    abstract val vesselEnchantments: List<Enchantment>
    open val coloredItem = false

    override fun onBlockPlacedBy(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        placer: EntityLivingBase?,
        stack: ItemStack,
    ) {
        (world.getTileEntity(x, y, z) as? ProcessingVessel)?.applyEnchantments(
            stack,
            vesselEnchantments,
        )
    }

    override fun getDrops(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        metadata: Int,
        fortune: Int,
    ): ArrayList<ItemStack> =
        super.getDrops(world, x, y, z, metadata, fortune).also { drops ->
            val vessel = world.getTileEntity(x, y, z) as? ProcessingVessel ?: return@also
            drops.forEach(vessel::enchantDrop)
        }

    override fun removedByPlayer(
        world: World,
        player: EntityPlayer,
        x: Int,
        y: Int,
        z: Int,
        willHarvest: Boolean,
    ): Boolean {
        val contents =
            if (world.isRemote) null else world.getTileEntity(x, y, z) as? ProcessingInventory
        if (contents?.collectContents(player) == false) return false
        return willHarvest || super.removedByPlayer(world, player, x, y, z, false)
    }

    override fun breakBlock(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        block: Block,
        metadata: Int,
    ) {
        val contents =
            if (world.isRemote) null else world.getTileEntity(x, y, z) as? ProcessingInventory
        if (contents != null) {
            for (slot in 0..<contents.sizeInventory) {
                contents.getStackInSlot(slot)?.let { dropBlockAsItem(world, x, y, z, it) }
            }
        }
        super.breakBlock(world, x, y, z, block, metadata)
    }

    override fun harvestBlock(
        world: World,
        player: EntityPlayer,
        x: Int,
        y: Int,
        z: Int,
        metadata: Int,
    ) {
        super.harvestBlock(world, player, x, y, z, metadata)
        if (world.getBlock(x, y, z) === this) world.setBlockToAir(x, y, z)
    }
}

internal class VesselItem(block: Block) : ItemCloth(block), TableEnchantableItem {
    private val vessel =
        requireNotNull(block as? EnchantableVesselBlock) {
            "VesselItem requires EnchantableVesselBlock, got ${block.javaClass.name}"
        }
    val enchantments: List<Enchantment>
        get() = vessel.vesselEnchantments

    override val tableEnchantments: List<Enchantment>
        get() = enchantments

    init {
        setHasSubtypes(vessel.coloredItem)
    }

    override fun getMetadata(metadata: Int): Int = if (vessel.coloredItem) metadata else 0

    override fun getUnlocalizedName(stack: ItemStack): String =
        if (vessel.coloredItem) super.getUnlocalizedName(stack) else unlocalizedName

    override fun getItemEnchantability(): Int = VESSEL_ENCHANTABILITY

    override fun isItemTool(stack: ItemStack): Boolean = stack.stackSize == 1
}

private const val VESSEL_ENCHANTABILITY = 10
