package ooen.industria

import net.minecraft.item.ItemStack
import ooen.tool.processingWork

internal enum class PowerKind(
    val acceptsRf: Boolean,
    val guiTooltipKey: String,
    val wailaTooltipKey: String,
    val noPowerKey: String,
) {
    RF(true, "ooen.industria.energy", "ooen.machine.energy", "ooen.machine.status.no_rf"),
    MANA(false, "ooen.industria.mana", "ooen.industria.mana", "ooen.machine.status.no_mana"),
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

    data class Required(
        val slotKey: String = "ooen.machine.tool_slot",
        val missingKey: String = "ooen.machine.status.no_tool",
    ) : ToolMode {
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
    val toolMode: ToolMode = ToolMode.Required(),
    val retainedInput: Int = 0,
) {
    val usesTool: Boolean
        get() = toolMode is ToolMode.Required

    val toolSlotKey: String
        get() = (toolMode as? ToolMode.Required)?.slotKey ?: "ooen.machine.tool_slot"

    val missingToolKey: String
        get() = (toolMode as? ToolMode.Required)?.missingKey ?: "ooen.machine.status.no_tool"

    val hasRedstoneControl: Boolean
        get() = redstone is RedstonePolicy.Configurable

    fun statusLangKey(current: MachineStatus): String =
        when (current) {
            MachineStatus.NO_POWER -> power.kind.noPowerKey
            MachineStatus.NO_TOOL -> missingToolKey
            else -> current.langKey
        }
}

internal class MachineCharge(val capacity: Int) {
    var stored: Int = 0
        set(value) {
            field = value.coerceIn(0, capacity)
        }
}
