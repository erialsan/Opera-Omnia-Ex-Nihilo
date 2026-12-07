package ooen

import cpw.mods.fml.common.registry.GameRegistry
import java.util.Random
import net.minecraft.entity.passive.EntityChicken
import net.minecraft.entity.passive.EntityMooshroom
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.inventory.Container
import net.minecraft.inventory.InventoryCrafting
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.item.crafting.CraftingManager
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.tileentity.TileEntityFurnace
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.oredict.OreDictionary
import ooen.compressio.CompressedBlocks
import ooen.cribrum.MeshTier
import ooen.cribrum.SieveRecipes
import ooen.cribrum.StringMesh
import ooen.fundamentum.CompressedCrook
import ooen.fundamentum.Crook
import ooen.fundamentum.Fundamentum
import ooen.industria.AutoHammerTile
import ooen.industria.AutoSieveTile
import ooen.industria.INPUT_SLOT
import ooen.industria.ManaSieveTile
import ooen.industria.OUTPUT_SLOTS
import ooen.industria.RationingAutoCompactorTile
import ooen.industria.SieveUpgrade
import ooen.industria.TOOL_SLOT
import ooen.malleus.CrushingRecipes
import ooen.malleus.Hammer
import ooen.malleus.Sawdust
import ooen.vita.AnimalBait
import ooen.vita.BaitType
import ooen.vita.groupAnimalBaits

internal fun checkExpandedCompressio() {
    checkFuelPieces()
    checkWoodAndBaits()
    checkCompressedMachines()
    checkRationing()
}

internal fun checkCompressedCrook() {
    val world = FeatureTestWorld()
    val wooden = Crook()
    GameRegistry.registerItem(wooden, "crook")
    CompressedCrook.register(wooden)
    val grid =
        InventoryCrafting(
            object : Container() {
                override fun canInteractWith(player: EntityPlayer): Boolean = false
            },
            3,
            3,
        )
    for (slot in listOf(0, 1, 4, 7)) grid.setInventorySlotContents(slot, ItemStack(wooden, 1, slot))
    val compressed = checkNotNull(CraftingManager.getInstance().findMatchingRecipe(grid, world))
    check(compressed.item == CompressedCrook && compressed.maxDamage == 256)
    check(CompressedCrook.getDigSpeed(compressed, Blocks.leaves, 0) == 16f)
    check(CompressedCrook.getDigSpeed(compressed, Blocks.stone, 0) == 1f)

    val player = processingTestPlayer(world)
    player.setPosition(0.0, 64.0, 0.0)
    player.inventory.setInventorySlotContents(0, compressed)
    check(Fundamentum.useCrook(player) && compressed.itemDamage == 1)
    val chicken = EntityChicken(world).apply { setPosition(1.0, 65.0, 0.0) }
    check(CompressedCrook.onLeftClickEntity(compressed, player, chicken))
    check(chicken.motionX == 2.0 && chicken.motionY == 0.5 && compressed.itemDamage == 2)
    check(CompressedCrook.itemInteractionForEntity(compressed, player, chicken))
    check(chicken.motionX == 4.0 && compressed.itemDamage == 3)
}

private fun checkFuelPieces() {
    val world = FeatureTestWorld()
    val grid =
        InventoryCrafting(
            object : Container() {
                override fun canInteractWith(player: EntityPlayer): Boolean = false
            },
            3,
            3,
        )
    for ((metadata, id) in listOf("coal_piece", "charcoal_piece").withIndex()) {
        val piece = checkNotNull(GameRegistry.findItem("ooen_fundamentum", id))
        grid.setInventorySlotContents(0, ItemStack(Items.coal, 1, metadata))
        val split = CraftingManager.getInstance().findMatchingRecipe(grid, world)
        check(split?.item == piece && split.stackSize == 8)
        check(TileEntityFurnace.getItemBurnTime(split) == 200)
        repeat(8) { grid.setInventorySlotContents(it, ItemStack(piece)) }
        val fuel = CraftingManager.getInstance().findMatchingRecipe(grid, world)
        check(fuel?.item == Items.coal && fuel.itemDamage == metadata)
        repeat(8) { grid.setInventorySlotContents(it, null) }
    }
}

private fun checkWoodAndBaits() {
    val log = checkNotNull(CrushingRecipes.find(Blocks.log, 5, false))
    val powder = log.roll(Random(0), 0).single()
    check(powder.item == Sawdust && powder.stackSize in 2..4)
    val oreNames = OreDictionary.getOreIDs(powder).map(OreDictionary::getOreName)
    check("pulpWood" in oreNames && "dustWood" in oreNames)
    check(BaitType.MOOSHROOM.createAnimal(FeatureTestWorld()) is EntityMooshroom)
    check(!BaitType.RABBIT.isAvailable())

    fun baitStack(type: BaitType): ItemStack {
        val bait = AnimalBait(type)
        GameRegistry.registerBlock(bait, "regression_${type.id}")
        return ItemStack(bait)
    }
    val cow = baitStack(BaitType.COW)
    val mooshroom = baitStack(BaitType.MOOSHROOM)
    val stick = ItemStack(Items.stick)
    val stone = ItemStack(Blocks.stone)
    val entries = mutableListOf(stick, cow, stone, mooshroom)
    groupAnimalBaits(entries)
    check(entries == listOf(stick, cow, mooshroom, stone))
}

private fun checkCompressedMachines() {
    val world = FeatureTestWorld()
    val nether = checkNotNull(GameRegistry.findBlock("ooen_compressio", "compressed_nether_gravel"))
    val end = checkNotNull(GameRegistry.findBlock("ooen_compressio", "compressed_ender_gravel"))
    val crushedNether = checkNotNull(GameRegistry.findBlock("ooen_malleus", "crushed_netherrack"))
    val crushedEnd = checkNotNull(GameRegistry.findBlock("ooen_malleus", "crushed_end_stone"))
    check(
        CompressedBlocks.baseFor(ItemStack(nether))?.isItemEqual(ItemStack(crushedNether)) == true
    )
    check(CompressedBlocks.baseFor(ItemStack(end))?.isItemEqual(ItemStack(crushedEnd)) == true)

    val hammer = AutoHammerTile().apply { setWorldObj(world) }
    val compressedRock =
        checkNotNull(GameRegistry.findBlock("ooen_compressio", "compressed_netherrack"))
    val rockStack = ItemStack(compressedRock)
    check(!hammer.isItemValidForSlot(INPUT_SLOT, rockStack))
    hammer.setInventorySlotContents(INPUT_SLOT, rockStack)
    hammer.setInventorySlotContents(TOOL_SLOT, ItemStack(Hammer("regression_hammer", 64)))
    repeat(4) { hammer.receiveEnergy(ForgeDirection.UP, 200, false) }
    hammer.updateEntity()
    check(hammer.progress == 0.0)
    hammer.setInventorySlotContents(
        hammer.upgradeSlot(SieveUpgrade.COMPRESSION.ordinal),
        ItemStack(SieveUpgrade.COMPRESSION.item),
    )
    check(hammer.isItemValidForSlot(INPUT_SLOT, rockStack))
    repeat(40) { hammer.updateEntity() }
    val output = hammer.getStackInSlot(OUTPUT_SLOTS.first)
    check(output?.item == Item.getItemFromBlock(crushedNether) && output.stackSize == 9)

    val sample = SieveRecipes.Input(crushedNether)
    SieveRecipes.addDrops(
        sample,
        listOf(SieveRecipes.Drop(listOf(ItemStack(Items.apple)), MeshTier.STRING, 100.0)),
    )
    SieveRecipes.load()
    val sieve = AutoSieveTile().apply { setWorldObj(world) }
    check(!sieve.isItemValidForSlot(INPUT_SLOT, ItemStack(nether)))
    sieve.setInventorySlotContents(
        sieve.upgradeSlot(SieveUpgrade.COMPRESSION.ordinal),
        ItemStack(SieveUpgrade.COMPRESSION.item),
    )
    check(sieve.isItemValidForSlot(INPUT_SLOT, ItemStack(nether)))

    val mana = ManaSieveTile().apply { setWorldObj(world) }
    check(mana.receiveEnergy(ForgeDirection.UP, 200, false) == 0)
    mana.recieveMana(40)
    mana.setInventorySlotContents(mana.upgradeSlot(0), ItemStack(SieveUpgrade.COMPRESSION.item))
    mana.setInventorySlotContents(INPUT_SLOT, ItemStack(nether))
    mana.setInventorySlotContents(TOOL_SLOT, ItemStack(StringMesh(), 1, MeshTier.STRING.metadata))
    repeat(40) { mana.updateEntity() }
    check(mana.currentMana == 0 && mana.getStackInSlot(INPUT_SLOT) == null)
    val apples = OUTPUT_SLOTS.mapNotNull(mana::getStackInSlot).single { it.item == Items.apple }
    check(apples.stackSize == 7)
}

private fun checkRationing() {
    val world = FeatureTestWorld()
    GameRegistry.registerTileEntity(
        RationingAutoCompactorTile::class.java,
        "ooen_industria:rationing_auto_compactor",
    )
    val tile = RationingAutoCompactorTile().apply { setWorldObj(world) }
    tile.receiveEnergy(ForgeDirection.UP, 200, false)
    tile.setInventorySlotContents(INPUT_SLOT, ItemStack(Items.iron_ingot, 9))
    repeat(10) { tile.updateEntity() }
    check(tile.getStackInSlot(INPUT_SLOT)?.stackSize == 9 && tile.progress == 0.0)
    tile.setInventorySlotContents(INPUT_SLOT, ItemStack(Items.iron_ingot, 10))
    repeat(10) { tile.updateEntity() }
    val reloaded =
        RationingAutoCompactorTile().apply { readFromNBT(NBTTagCompound().also(tile::writeToNBT)) }
    check(reloaded.getStackInSlot(INPUT_SLOT)?.stackSize == 1)
    check(
        reloaded.getStackInSlot(OUTPUT_SLOTS.first)?.item ===
            Item.getItemFromBlock(Blocks.iron_block)
    )
}
