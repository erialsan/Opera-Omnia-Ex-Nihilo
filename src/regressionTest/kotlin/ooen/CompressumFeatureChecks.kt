package ooen

import cpw.mods.fml.common.registry.GameRegistry
import java.io.File
import net.minecraft.entity.item.EntityItem
import net.minecraft.entity.passive.EntityChicken
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.util.DamageSource
import net.minecraft.world.EnumDifficulty
import net.minecraftforge.common.config.Configuration
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.event.entity.EntityJoinWorldEvent
import net.minecraftforge.event.entity.living.LivingDeathEvent
import net.minecraftforge.event.entity.player.AttackEntityEvent
import net.minecraftforge.event.world.BlockEvent.HarvestDropsEvent
import ooen.compressio.CompressedMobs
import ooen.industria.AutoCompactorTile
import ooen.industria.INPUT_SLOT
import ooen.industria.OUTPUT_SLOTS
import ooen.industria.TOOL_SLOT
import ooen.malleus.AngryChicken
import ooen.malleus.ChickenStick
import ooen.malleus.ChickenStickEvents
import ooen.malleus.Malleus

internal fun checkCompressumFeatures() {
    checkChickenStick()
    checkCompressedMobs()
    checkCompactor()
}

private fun checkChickenStick() {
    val world = FeatureTestWorld()
    val player = processingTestPlayer(world)
    player.inventory.setInventorySlotContents(0, ItemStack(Items.stick, 2))
    val chicken = EntityChicken(world)
    world.difficultySetting = EnumDifficulty.PEACEFUL
    check(!AttackEntityEvent(player, chicken).also(ChickenStickEvents::angerChicken).isCanceled)
    world.difficultySetting = EnumDifficulty.NORMAL
    // The headless launcher omits Forge's event transformer, which adds this method in game.
    val attack =
        object : AttackEntityEvent(player, chicken) {
                override fun isCancelable(): Boolean = true
            }
            .also(ChickenStickEvents::angerChicken)
    check(attack.isCanceled && chicken.isDead && player.currentEquippedItem.stackSize == 1)

    val angry = world.spawned.filterIsInstance<AngryChicken>().single()
    check(angry.attackTarget === player && angry.health == 25f)
    angry.onDeath(DamageSource.causePlayerDamage(player))
    val stick =
        world.spawned
            .filterIsInstance<EntityItem>()
            .single { it.entityItem.item == ChickenStick }
            .entityItem
    check(stick.tagCompound.getBoolean("IsAngry"))
    player.inventory.setInventorySlotContents(0, stick)
    val harvest =
        HarvestDropsEvent(
            0,
            64,
            0,
            world,
            Blocks.cobblestone,
            0,
            0,
            0.5f,
            arrayListOf(ItemStack(Blocks.cobblestone)),
            player,
            false,
        )
    Malleus.crushHarvest(harvest)
    check(
        harvest.dropChance == 1f &&
            harvest.drops.single().item === Item.getItemFromBlock(Blocks.gravel)
    )
    check(!stick.isItemStackDamageable && stick.stackSize == 1)
}

private fun checkCompressedMobs() {
    val world = FeatureTestWorld()
    val config = Configuration(File("compressum-regression.cfg"))
    config.get("compressedMobs", "chance", 1.0).set(1.0)
    val mobs = CompressedMobs(config)
    val original = EntityChicken(world).apply { growingAge = -100 }
    mobs.onJoin(EntityJoinWorldEvent(original, world))
    check(original.hasCustomNameTag() && original.alwaysRenderNameTag)

    val saved = NBTTagCompound().also(original::writeToNBT)
    val restored = EntityChicken(world).apply { readFromNBT(saved) }
    mobs.onJoin(EntityJoinWorldEvent(restored, world))
    check(restored.customNameTag == original.customNameTag)
    val death =
        LivingDeathEvent(restored, DamageSource.causePlayerDamage(processingTestPlayer(world)))
    mobs.onDeath(death)
    mobs.onDeath(death)
    val offspring = world.spawned.filterIsInstance<EntityChicken>()
    check(offspring.size == 9)
    for (chicken in offspring) {
        mobs.onJoin(EntityJoinWorldEvent(chicken, world))
        check(chicken.isChild && !chicken.hasCustomNameTag())
    }
}

private fun checkCompactor() {
    GameRegistry.registerTileEntity(AutoCompactorTile::class.java, "ooen_industria:auto_compactor")
    val world = FeatureTestWorld()
    val machine = AutoCompactorTile().apply { setWorldObj(world) }
    val side = ForgeDirection.UP
    val output = OUTPUT_SLOTS.first
    val iron = ItemStack(Items.iron_ingot, 9)
    val sky = ItemStack(Items.apple, 9)
    check(machine.getMaxEnergyStored(side) == 32_000)
    check(machine.canInsertItem(INPUT_SLOT, iron, side.ordinal))
    check(
        !machine.canInsertItem(TOOL_SLOT, iron, side.ordinal) &&
            !machine.canInsertItem(INPUT_SLOT, sky, side.ordinal)
    )
    check(machine.canExtractItem(output, ItemStack(Blocks.iron_block), ForgeDirection.DOWN.ordinal))
    machine.setInventorySlotContents(INPUT_SLOT, iron)
    check(machine.receiveEnergy(side, 100, false) == 100)
    repeat(5) { machine.updateEntity() }
    check(machine.progress == 0.5 && machine.getStackInSlot(INPUT_SLOT)?.stackSize == 9)

    val restored =
        AutoCompactorTile().apply {
            readFromNBT(NBTTagCompound().also(machine::writeToNBT))
            setWorldObj(world)
        }
    world.setBlock(1, 0, 0, Blocks.redstone_block)
    repeat(5) { restored.updateEntity() }
    check(restored.progress == 0.5 && restored.getEnergyStored(side) == 75)
    world.setBlockToAir(1, 0, 0)
    for (slot in OUTPUT_SLOTS) restored.setInventorySlotContents(slot, ItemStack(Items.apple, 64))
    repeat(5) { restored.updateEntity() }
    check(restored.outputBlocked && restored.getStackInSlot(INPUT_SLOT) == null)

    val blocked =
        AutoCompactorTile().apply {
            readFromNBT(NBTTagCompound().also(restored::writeToNBT))
            setWorldObj(world)
        }
    blocked.setInventorySlotContents(output, null)
    blocked.updateEntity()
    check(
        !blocked.outputBlocked &&
            blocked.getStackInSlot(output)?.item === Item.getItemFromBlock(Blocks.iron_block)
    )
    blocked.setInventorySlotContents(output, null)
    blocked.setInventorySlotContents(INPUT_SLOT, ItemStack(Items.clay_ball, 4))
    repeat(10) { blocked.updateEntity() }
    check(blocked.getStackInSlot(output)?.item === Item.getItemFromBlock(Blocks.clay))
    check(blocked.getEnergyStored(side) == 0)
}
