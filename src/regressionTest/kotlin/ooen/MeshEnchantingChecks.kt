package ooen

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.enchantment.Enchantment
import net.minecraft.enchantment.EnchantmentHelper
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.inventory.ContainerEnchantment
import net.minecraft.item.ItemStack
import ooen.cribrum.LUCK_OF_THE_SEA
import ooen.cribrum.MeshTier

internal fun checkMeshEnchantingTable() {
    val item = checkNotNull(GameRegistry.findItem("ooen_cribrum", "string_mesh"))
    val allowed =
        setOf(Enchantment.fortune, Enchantment.efficiency, LUCK_OF_THE_SEA)
            .map { it.effectId }
            .toSet()
    for (tier in MeshTier.entries.filter(MeshTier::isAvailable)) {
        val mesh = ItemStack(item, 1, tier.metadata)
        check(mesh.isItemEnchantable && item.getItemEnchantability(mesh) == tier.enchantability)
        val candidates =
            (1..50)
                .flatMap { EnchantmentHelper.mapEnchantmentData(it, mesh)?.keys.orEmpty() }
                .toSet()
        check(candidates == allowed) { "$tier enchanting-table candidates were $candidates" }
    }
    check(!ItemStack(item, 2, MeshTier.STRING.metadata).isItemEnchantable)
    check(!ItemStack(item, 1, Short.MAX_VALUE.toInt()).isItemEnchantable)
    check(Enchantment.silkTouch.canApplyAtEnchantingTable(ItemStack(Items.diamond_pickaxe)))

    val mesh = ItemStack(item, 1, MeshTier.FLINT.metadata)
    val world = FeatureTestWorld()
    world.setBlock(0, 64, 0, Blocks.enchanting_table)
    val player = processingTestPlayer(world)
    player.addExperienceLevel(30)
    val table = ContainerEnchantment(player.inventory, world, 0, 64, 0)
    table.tableInventory.setInventorySlotContents(0, mesh)
    check(table.enchantLevels[2] > 0)
    val cost = table.enchantLevels[2]
    check(table.enchantItem(player, 2))
    check(player.experienceLevel == 30 - cost)
    val applied = EnchantmentHelper.getEnchantments(mesh).keys
    check(applied.isNotEmpty() && applied.all(allowed::contains) && !mesh.isItemEnchantable)
}
