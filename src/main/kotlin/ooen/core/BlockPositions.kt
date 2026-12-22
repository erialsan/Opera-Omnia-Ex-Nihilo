package ooen.core

import com.gtnewhorizon.gtnhlib.blockpos.BlockPos
import com.gtnewhorizon.gtnhlib.blockpos.IBlockPos
import net.minecraft.block.Block
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemStack
import net.minecraft.tileentity.TileEntity
import net.minecraft.world.IBlockAccess
import net.minecraft.world.World

internal fun TileEntity.blockPos(): BlockPos = BlockPos(xCoord, yCoord, zCoord)

internal fun IBlockAccess.getBlock(pos: IBlockPos): Block = getBlock(pos.x, pos.y, pos.z)

internal fun IBlockAccess.getBlockMetadata(pos: IBlockPos): Int =
    getBlockMetadata(pos.x, pos.y, pos.z)

internal fun IBlockAccess.getTileEntity(pos: IBlockPos): TileEntity? =
    getTileEntity(pos.x, pos.y, pos.z)

internal fun IBlockAccess.isAirBlock(pos: IBlockPos): Boolean = isAirBlock(pos.x, pos.y, pos.z)

internal fun World.blockExists(pos: IBlockPos): Boolean = blockExists(pos.x, pos.y, pos.z)

internal fun World.setBlock(
    pos: IBlockPos,
    block: Block,
    metadata: Int = 0,
    flags: Int = 3,
): Boolean = setBlock(pos.x, pos.y, pos.z, block, metadata, flags)

internal fun World.setBlockMetadataWithNotify(
    pos: IBlockPos,
    metadata: Int,
    flags: Int = 3,
): Boolean = setBlockMetadataWithNotify(pos.x, pos.y, pos.z, metadata, flags)

internal fun World.setBlockToAir(pos: IBlockPos): Boolean = setBlockToAir(pos.x, pos.y, pos.z)

internal fun World.markBlockForUpdate(pos: IBlockPos) = markBlockForUpdate(pos.x, pos.y, pos.z)

internal fun World.scheduleBlockUpdate(
    pos: IBlockPos,
    block: Block,
    delay: Int,
) = scheduleBlockUpdate(pos.x, pos.y, pos.z, block, delay)

internal fun World.canLightningStrikeAt(pos: IBlockPos): Boolean =
    canLightningStrikeAt(pos.x, pos.y, pos.z)

internal fun World.canMineBlock(
    player: EntityPlayer,
    pos: IBlockPos,
): Boolean = canMineBlock(player, pos.x, pos.y, pos.z)

internal fun EntityPlayer.canPlayerEdit(
    pos: IBlockPos,
    side: Int,
    stack: ItemStack,
): Boolean = canPlayerEdit(pos.x, pos.y, pos.z, side, stack)
