package ooen.fundamentum

import net.minecraft.entity.EntityList
import net.minecraft.entity.EntityLiving
import net.minecraft.init.Blocks
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.network.NetworkManager
import net.minecraft.network.play.server.S35PacketUpdateTileEntity
import net.minecraft.tileentity.TileEntity
import net.minecraft.world.EnumDifficulty
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidRegistry

internal const val WITCH_WATER_SECONDS = 30
private const val SUMMON_SECONDS = 30

internal class BarrelContents : TileEntity() {
    private var soakedSeconds = 0
    private var ticksUntilCheck = 20
    private var extraFluidName: String? = null
    private var doll: ItemStack? = null
    private var remainingSeconds = 0
    var product: ItemStack? = null
        private set

    val isWitchWater: Boolean
        get() = soakedSeconds == WITCH_WATER_SECONDS

    val hasExtraFluid: Boolean
        get() = extraFluidName != null

    val extraFluid: Fluid?
        get() = extraFluidName?.let(FluidRegistry::getFluid)

    val summonSeconds: Int?
        get() = remainingSeconds.takeIf { doll != null }

    override fun updateEntity() {
        if (worldObj.isRemote || --ticksUntilCheck > 0) return
        ticksUntilCheck = 20
        val pending = doll?.item as? SummoningDoll
        if (pending != null) {
            tickSummon(pending)
            return
        }
        if (product != null || isWitchWater || hasExtraFluid || getBlockMetadata() != BARREL_WATER)
            return
        val hasMycelium =
            ForgeDirection.VALID_DIRECTIONS.any { side ->
                val x = xCoord + side.offsetX
                val y = yCoord + side.offsetY
                val z = zCoord + side.offsetZ
                worldObj.blockExists(x, y, z) && worldObj.getBlock(x, y, z) == Blocks.mycelium
            }
        val next = if (hasMycelium) soakedSeconds + 1 else 0
        if (next == soakedSeconds) return
        if (next == WITCH_WATER_SECONDS) makeWitchWater()
        else {
            soakedSeconds = next
            markDirty()
        }
    }

    fun makeWitchWater() {
        soakedSeconds = WITCH_WATER_SECONDS
        sync()
    }

    fun fillExtraFluid(fluid: Fluid) {
        extraFluidName = fluid.name
        sync()
    }

    fun storeProduct(stack: ItemStack) {
        product = stack.copy()
        sync()
    }

    fun startSummon(stack: ItemStack) {
        doll = stack.copy().apply { stackSize = 1 }
        remainingSeconds = SUMMON_SECONDS
        ticksUntilCheck = 20
        sync()
    }

    private fun tickSummon(doll: SummoningDoll) {
        val world = worldObj
        if (world.difficultySetting == EnumDifficulty.PEACEFUL) return
        if (remainingSeconds > 0) {
            remainingSeconds--
            sync()
        }
        if (remainingSeconds > 0) return

        val mob = EntityList.createEntityByName(doll.entityName, world) as? EntityLiving ?: return
        mob.setLocationAndAngles(
            xCoord + 0.5,
            yCoord + 1.0,
            zCoord + 0.5,
            world.rand.nextFloat() * 360f,
            0f,
        )
        if (!world.getCollidingBoundingBoxes(mob, mob.boundingBox).isEmpty()) return
        if (!world.checkNoEntityCollision(mob.boundingBox) || world.isAnyLiquid(mob.boundingBox)) {
            return
        }
        if (!world.spawnEntityInWorld(mob)) return
        this.doll = null
        if (world.getTileEntity(xCoord, yCoord, zCoord) !== this) return
        if (world.setBlockMetadataWithNotify(xCoord, yCoord, zCoord, 0, 3)) {
            world.removeTileEntity(xCoord, yCoord, zCoord)
        } else {
            sync()
        }
    }

    private fun sync() {
        markDirty()
        worldObj.markBlockForUpdate(xCoord, yCoord, zCoord)
    }

    override fun writeToNBT(tag: NBTTagCompound) {
        super.writeToNBT(tag)
        tag.setInteger("SoakedSeconds", soakedSeconds)
        extraFluidName?.let { tag.setString("ExtraFluid", it) }
        doll?.let { tag.setTag("SummoningDoll", it.writeToNBT(NBTTagCompound())) }
        product?.let { tag.setTag("Product", it.writeToNBT(NBTTagCompound())) }
        tag.setInteger("SummonSeconds", remainingSeconds)
    }

    override fun readFromNBT(tag: NBTTagCompound) {
        super.readFromNBT(tag)
        soakedSeconds = tag.getInteger("SoakedSeconds").coerceIn(0, WITCH_WATER_SECONDS)
        extraFluidName = tag.getString("ExtraFluid").ifEmpty { null }
        doll =
            ItemStack.loadItemStackFromNBT(tag.getCompoundTag("SummoningDoll"))?.takeIf {
                it.item is SummoningDoll
            }
        remainingSeconds = tag.getInteger("SummonSeconds").coerceIn(0, SUMMON_SECONDS)
        product = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("Product"))
    }

    override fun getDescriptionPacket(): S35PacketUpdateTileEntity {
        val tag = NBTTagCompound()
        writeToNBT(tag)
        return S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 0, tag)
    }

    override fun onDataPacket(net: NetworkManager, packet: S35PacketUpdateTileEntity) {
        readFromNBT(packet.func_148857_g())
        worldObj.markBlockRangeForRenderUpdate(xCoord, yCoord, zCoord, xCoord, yCoord, zCoord)
    }
}
