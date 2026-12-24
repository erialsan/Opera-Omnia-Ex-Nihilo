package ooen.tool

import java.util.*
import net.minecraft.enchantment.Enchantment
import net.minecraft.enchantment.EnchantmentHelper
import net.minecraft.init.Items
import net.minecraft.item.ItemStack
import net.minecraftforge.event.AnvilUpdateEvent

private const val BASE_PROCESSING_WORK = 10
private const val WORK_PER_EFFICIENCY_LEVEL = 5
private const val ANVIL_RENAME_LEVEL_COST = 5

internal interface TableEnchantableItem {
    val tableEnchantments: List<Enchantment>

    fun canApplyAtEnchantingTable(stack: ItemStack): Boolean = stack.isItemEnchantable
}

internal fun fortuneMultiplier(
    random: Random,
    fortune: Int,
): Int {
    val level = fortune.coerceIn(0, Enchantment.fortune.maxLevel)
    return if (level == 0) 1 else random.nextInt(level + 2).coerceAtLeast(1)
}

internal fun processingWork(tool: ItemStack): Int {
    val efficiency =
        EnchantmentHelper.getEnchantmentLevel(Enchantment.efficiency.effectId, tool)
            .coerceIn(0, Enchantment.efficiency.maxLevel)
    return BASE_PROCESSING_WORK + WORK_PER_EFFICIENCY_LEVEL * efficiency
}

internal fun AnvilUpdateEvent.applyBookEnchantments(supported: List<Enchantment>) {
    val stack = left ?: return
    val book = right ?: return
    if (output != null || stack.stackSize != 1 || book.item != Items.enchanted_book) return

    val bookEnchantments = EnchantmentHelper.getEnchantments(book)
    val enchantments = EnchantmentHelper.getEnchantments(stack)
    val levelsCost = upgradeEnchantments(bookEnchantments, enchantments, supported)
    if (levelsCost == 0) return

    val result = stack.copy()
    EnchantmentHelper.setEnchantments(enchantments, result)
    val requestedName = name
    val renamed =
        if (requestedName.isNullOrBlank()) {
            result.hasDisplayName().also { if (it) result.func_135074_t() }
        } else if (requestedName != stack.displayName) {
            result.setStackDisplayName(requestedName)
            true
        } else {
            false
        }
    result.repairCost = maxOf(stack.repairCost, book.repairCost) + 2

    output = result
    cost += levelsCost + if (renamed) ANVIL_RENAME_LEVEL_COST else 0
    materialCost = 1
}

private fun upgradeEnchantments(
    book: Map<Int, Int>,
    applied: MutableMap<Int, Int>,
    supported: List<Enchantment>,
): Int {
    var cost = 0
    for (enchantment in supported) {
        val id = enchantment.effectId
        val bookLevel = book[id]?.takeIf { it > 0 } ?: continue
        if (isCompatibleWithApplied(enchantment, applied)) {
            val oldLevel = applied[id] ?: 0
            val combined = if (bookLevel == oldLevel) oldLevel + 1 else maxOf(bookLevel, oldLevel)
            val level = combined.coerceAtMost(enchantment.maxLevel)
            if (level > oldLevel) {
                applied[id] = level
                cost += 2 * level
            }
        }
    }
    return cost
}

private fun isCompatibleWithApplied(
    enchantment: Enchantment,
    applied: Map<Int, Int>,
): Boolean =
    applied.keys.all { existingId ->
        existingId == enchantment.effectId ||
            Enchantment.enchantmentsList.getOrNull(existingId)?.let { existing ->
                enchantment.canApplyTogether(existing) && existing.canApplyTogether(enchantment)
            } != false
    }
