package ooen.transmutatio

import cpw.mods.fml.common.registry.GameRegistry
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import java.util.UUID
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.creativetab.CreativeTabs
import net.minecraft.entity.EntityLivingBase
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.item.Item
import net.minecraft.item.ItemBlock
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.tileentity.TileEntity
import net.minecraft.util.AxisAlignedBB
import net.minecraft.world.World
import net.minecraftforge.oredict.OreDictionary
import ooen.core.OoenAchievement
import ooen.core.OoenAchievements
import ooen.fundamentum.Fundamentum

private const val FINAL_TIER = 3
private const val CURING_TICKS = 2100
private const val HARD_STONE_HARDNESS = 50f
private const val HARD_STONE_RESISTANCE = 6000f

internal fun registerHardStone() {
    val stone = HardStone().setCreativeTab(Fundamentum.creativeTab)
    GameRegistry.registerBlock(stone, HardStoneItem::class.java, "hard_stone")
    GameRegistry.registerTileEntity(HardStoneCuring::class.java, "ooen_transmutatio:hard_stone")
    val obsidian = Item.getItemFromBlock(Blocks.obsidian)
    if (OreDictionary.getOres("obsidian", false).none { it.item == obsidian }) {
        OreDictionary.registerOre("obsidian", Blocks.obsidian)
    }
}

internal class HardStone : Block(Material.rock) {
    init {
        setBlockName("ooen.hard_stone")
        setBlockTextureName("obsidian")
        setHardness(HARD_STONE_HARDNESS)
        setResistance(HARD_STONE_RESISTANCE)
        setStepSound(soundTypeStone)
        setHarvestLevel("pickaxe", 3)
    }

    override fun damageDropped(metadata: Int): Int = metadata.coerceIn(0, FINAL_TIER)

    override fun hasTileEntity(metadata: Int): Boolean = metadata == FINAL_TIER

    override fun createTileEntity(
        world: World,
        metadata: Int,
    ): TileEntity? = if (hasTileEntity(metadata)) HardStoneCuring() else null

    override fun onBlockPlacedBy(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        placer: EntityLivingBase?,
        stack: ItemStack,
    ) {
        if (!world.isRemote && placer is EntityPlayer) {
            (world.getTileEntity(x, y, z) as? HardStoneCuring)?.setPlacer(placer.uniqueID)
        }
    }

    @SideOnly(Side.CLIENT)
    override fun getSubBlocks(
        item: Item,
        tab: CreativeTabs?,
        stacks: MutableList<ItemStack>,
    ) {
        for (tier in 0..FINAL_TIER) stacks.add(ItemStack(item, 1, tier))
    }
}

internal class HardStoneItem(block: Block) : ItemBlock(block) {
    init {
        setHasSubtypes(true)
    }

    override fun getMetadata(damage: Int): Int = damage.coerceIn(0, FINAL_TIER)

    override fun getUnlocalizedName(stack: ItemStack): String =
        "${super.getUnlocalizedName(stack)}.${getMetadata(stack.itemDamage)}"
}

internal class HardStoneCuring : TileEntity() {
    private var ticks = 0
    private var placerId: UUID? = null

    fun setPlacer(uuid: UUID) {
        placerId = uuid
        markDirty()
    }

    override fun updateEntity() {
        if (worldObj.isRemote) return
        if (ticks < CURING_TICKS) {
            ticks++
            if (ticks % 20 == 0 || ticks == CURING_TICKS) markDirty()
        }
        if (ticks == CURING_TICKS && worldObj.setBlock(xCoord, yCoord, zCoord, Blocks.bedrock)) {
            grantBedrockAchievement()
        }
    }

    private fun grantBedrockAchievement() {
        placerId?.let { uuid ->
            worldObj.playerEntities
                .firstOrNull { (it as? EntityPlayer)?.uniqueID == uuid }
                ?.let {
                    OoenAchievements.grant(it as? EntityPlayer, OoenAchievement.HARD_STONE_BEDROCK)
                }
        }
        val area =
            AxisAlignedBB.getBoundingBox(
                    xCoord.toDouble(),
                    yCoord.toDouble(),
                    zCoord.toDouble(),
                    xCoord + 1.0,
                    yCoord + 1.0,
                    zCoord + 1.0,
                )
                .expand(16.0, 16.0, 16.0)
        for (player in worldObj.getEntitiesWithinAABB(EntityPlayer::class.java, area)) {
            if (player is EntityPlayer) {
                OoenAchievements.grant(player, OoenAchievement.HARD_STONE_BEDROCK)
            }
        }
    }

    override fun writeToNBT(tag: NBTTagCompound) {
        super.writeToNBT(tag)
        tag.setInteger("CuringTicks", ticks)
        placerId?.let { tag.setString("Placer", it.toString()) }
    }

    override fun readFromNBT(tag: NBTTagCompound) {
        super.readFromNBT(tag)
        ticks = tag.getInteger("CuringTicks").coerceIn(0, CURING_TICKS)
        placerId =
            tag.getString("Placer").takeIf(String::isNotEmpty)?.let {
                runCatching { UUID.fromString(it) }.getOrNull()
            }
    }
}
