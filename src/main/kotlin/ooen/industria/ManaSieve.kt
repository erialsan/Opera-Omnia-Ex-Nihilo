package ooen.industria

import cpw.mods.fml.common.registry.GameRegistry
import cpw.mods.fml.relauncher.Side
import net.minecraft.init.Blocks
import net.minecraft.item.ItemStack
import net.minecraftforge.oredict.ShapedOreRecipe
import ooen.fundamentum.Fundamentum
import ooen.fundamentum.VanillaWood
import vazkii.botania.api.mana.IManaReceiver

private const val MANA_SIEVE_ID = "mana_sieve"
private const val MANA_CAPACITY = 1600
private const val MANA_PER_TICK = 1

internal class ManaSieveTile :
    AutoSieveTile(
        MachineSpec(
            id = MANA_SIEVE_ID,
            upgrades = listOf(SieveUpgrade.COMPRESSION),
            power = PowerSpec(PowerKind.MANA, MANA_CAPACITY, MANA_PER_TICK),
            redstone = RedstonePolicy.Fixed(RedstoneMode.IGNORE),
        )
    ),
    IManaReceiver {
    override fun getCurrentMana(): Int = energy.stored

    override fun isFull(): Boolean = currentMana >= energy.capacity

    override fun canRecieveManaFromBursts(): Boolean = !isFull()

    override fun recieveMana(amount: Int) {
        if (amount <= 0 || worldObj?.isRemote == true) return
        val received = minOf(amount, energy.capacity - currentMana)
        if (received == 0) return
        energy.stored += received
        markDirty()
    }
}

internal fun registerManaSieve(side: Side) {
    val sieve =
        AutoMachineBlock(MANA_SIEVE_ID, ::ManaSieveTile).setCreativeTab(Fundamentum.creativeTab)
    GameRegistry.registerBlock(sieve, MANA_SIEVE_ID)
    GameRegistry.registerTileEntity(ManaSieveTile::class.java, "ooen_industria:$MANA_SIEVE_ID")
    if (side.isClient) AutoSieveRenderer.register(sieve, ManaSieveTile::class.java)
    for (wood in VanillaWood.entries) {
        val manual = GameRegistry.findBlock("ooen_cribrum", "sieve${wood.suffix}") ?: continue
        GameRegistry.addRecipe(
            ShapedOreRecipe(
                ItemStack(sieve),
                "BGB",
                "GSG",
                "IGI",
                'B',
                "blockManasteel",
                'G',
                Blocks.glass_pane,
                'S',
                manual,
                'I',
                "ingotManasteel",
            )
        )
    }
}
