package ooen.nexus

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.item.ItemStack
import net.minecraft.util.StatCollector
import ooen.tool.TinkersHarvestModifier
import tconstruct.library.crafting.ModifyBuilder
import tconstruct.library.tools.ToolCore
import tconstruct.modifiers.tools.ModBoolean

private val sharedTools =
    setOf(
        "Mattock",
        "Hatchet",
        "Broadsword",
        "Longsword",
        "Rapier",
        "Cutlass",
        "Cleaver",
        "LumberAxe",
        "Scythe",
        "Pickaxe",
    )

internal fun registerTinkersHarvestModifiers() {
    val crook = requireNotNull(GameRegistry.findItem("ooen_fundamentum", "crook"))
    val hammer = requireNotNull(GameRegistry.findItem("ooen_malleus", "diamond_hammer"))
    ModifyBuilder.registerModifier(
        HarvestModifier(
            ItemStack(crook),
            TinkersHarvestModifier.CROOKING,
            "\u00a77",
            StatCollector.translateToLocal("ooen.modifier.crooking"),
            sharedTools,
        )
    )
    ModifyBuilder.registerModifier(
        HarvestModifier(
            ItemStack(hammer),
            TinkersHarvestModifier.SMASHING,
            "\u00a7b",
            StatCollector.translateToLocal("ooen.modifier.smashing"),
            sharedTools + setOf("Hammer", "Excavator", "Shovel"),
        )
    )
}

private class HarvestModifier(
    ingredient: ItemStack,
    modifier: TinkersHarvestModifier,
    color: String,
    label: String,
    private val toolNames: Set<String>,
) : ModBoolean(arrayOf(ingredient), -1, modifier.tag, color, label) {
    override fun canModify(
        tool: ItemStack,
        input: Array<out ItemStack?>,
    ): Boolean {
        val item = tool.item as? ToolCore ?: return false
        if (item.toolName.replace(" ", "") !in toolNames) return false
        val tags = tool.tagCompound?.getCompoundTag("InfiTool") ?: return false
        return TinkersHarvestModifier.entries.none { it.isOn(tool) } &&
            !tags.getBoolean("Lava") &&
            !tags.hasKey("Silk Touch") &&
            super.canModify(tool, input)
    }

    // The tooltip identifies the modifier without occupying a Tinkers render layer.
    override fun addMatchingEffect(input: ItemStack) = Unit
}
