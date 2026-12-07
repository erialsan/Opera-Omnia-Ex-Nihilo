package ooen.industria

import net.minecraft.item.ItemStack
import ooen.tool.processingWork

internal enum class PowerKind(
    val acceptsRf: Boolean,
    val guiTooltipKey: String,
    val wailaTooltipKey: String,
) {
    RF(true, "ooen.industria.energy", "ooen.machine.energy"),
    MANA(false, "ooen.industria.mana", "ooen.industria.mana"),
}

internal data class PowerSpec(
    val kind: PowerKind = PowerKind.RF,
    val capacity: Int = ENERGY_CAPACITY,
    val basePerTick: Int = ENERGY_PER_TICK,
)

internal enum class RedstoneMode {
    IGNORE,
    HIGH,
    LOW,
}

internal sealed interface RedstonePolicy {
    data object Configurable : RedstonePolicy

    data class Fixed(val mode: RedstoneMode) : RedstonePolicy
}

internal sealed interface ToolMode {
    fun workPerTick(tool: ItemStack?): Int

    data object Required : ToolMode {
        override fun workPerTick(tool: ItemStack?): Int = tool?.let(::processingWork) ?: 0
    }

    data class BuiltIn(val workPerTick: Int) : ToolMode {
        override fun workPerTick(tool: ItemStack?): Int = workPerTick
    }
}

internal data class MachineSpec(
    val id: String,
    val upgrades: List<SieveUpgrade> = emptyList(),
    val power: PowerSpec = PowerSpec(),
    val redstone: RedstonePolicy = RedstonePolicy.Configurable,
    val toolMode: ToolMode = ToolMode.Required,
    val retainedInput: Int = 0,
) {
    val usesTool: Boolean
        get() = toolMode is ToolMode.Required

    val hasRedstoneControl: Boolean
        get() = redstone is RedstonePolicy.Configurable
}

internal class MachineCharge(val capacity: Int) {
    var stored: Int = 0
        set(value) {
            field = value.coerceIn(0, capacity)
        }
}
