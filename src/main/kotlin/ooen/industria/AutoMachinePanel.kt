@file:Suppress("MagicNumber") // Widget positions and sprite regions are fixed pixel coordinates.

package ooen.industria

import com.cleanroommc.modularui.api.drawable.IKey
import com.cleanroommc.modularui.drawable.GuiTextures
import com.cleanroommc.modularui.drawable.UITexture
import com.cleanroommc.modularui.screen.ModularPanel
import com.cleanroommc.modularui.value.DoubleValue
import com.cleanroommc.modularui.value.sync.DoubleSyncValue
import com.cleanroommc.modularui.value.sync.IntSyncValue
import com.cleanroommc.modularui.value.sync.PanelSyncManager
import com.cleanroommc.modularui.widgets.CycleButtonWidget
import com.cleanroommc.modularui.widgets.ProgressWidget
import com.cleanroommc.modularui.widgets.SlotGroupWidget
import com.cleanroommc.modularui.widgets.slot.ItemSlot
import com.cleanroommc.modularui.widgets.slot.ModularSlot
import com.gtnewhorizon.gtnhlib.util.numberformatting.NumberFormatUtil
import net.minecraftforge.common.util.ForgeDirection

internal fun autoMachinePanel(
    tile: AutoMachineTile<*>,
    sync: PanelSyncManager,
): ModularPanel {
    val energy = IntSyncValue { tile.getEnergyStored(ForgeDirection.UNKNOWN) }
    val progress = DoubleSyncValue { tile.progress }
    val status = IntSyncValue { tile.status.ordinal }
    sync.syncValue("energy", energy)
    sync.syncValue("progress", progress)
    sync.syncValue("status", status)
    sync.registerSlotGroup("inputs", 2)

    val slotBackground =
        UITexture.builder()
            .location("ooen_industria", "gui/auto_sieve")
            .imageSize(256, 256)
            .subAreaXYWH(7, 34, 18, 18)
            .build()

    val isMana = tile.spec.power.kind == PowerKind.MANA
    val energyBar = machineEnergyBar(energy, tile.spec.power.capacity, tile.spec.power.kind)
    val panel =
        ModularPanel.defaultPanel("ooen_${tile.id}", 176, 176)
            .child(IKey.lang(tile.inventoryName).asWidget().pos(8, 7))
            .child(IKey.lang("container.inventory").asWidget().pos(if (isMana) 32 else 8, 83))
            .child(energyBar)
            .child(
                ItemSlot()
                    .slot(ModularSlot(tile.slots, INPUT_SLOT).slotGroup("inputs"))
                    .background(slotBackground)
                    .pos(36, if (tile.usesTool) 31 else 43)
            )
    if (tile.usesTool) panel.child(toolSlotWidget(tile, slotBackground))
    panel.child(machineProgressBar(tile, status))
    if (tile.hasRedstoneControl) panel.child(redstoneControl(tile, sync))
    panel.child(
        SlotGroupWidget.playerInventory(7, true) { _, slot -> slot.background(slotBackground) }
    )
    for ((index, slot) in OUTPUT_SLOTS.withIndex()) {
        panel.child(
            ItemSlot()
                .slot(ModularSlot(tile.slots, slot).canPut(false))
                .background(slotBackground)
                .pos(108 + index % 3 * 18, 24 + index / 3 * 18)
        )
    }
    for ((index, upgrade) in tile.upgrades.withIndex()) {
        val slotIndex = tile.upgradeSlot(index)
        panel.child(
            ItemSlot()
                .slot(ModularSlot(tile.slots, slotIndex))
                .background(slotBackground)
                .pos(63 + index % 2 * 18, if (index < 2) 60 else 24)
                .tooltipDynamic { tooltip ->
                    if (tile.slots.getStackInSlot(slotIndex) == null) {
                        tooltip.addLine(IKey.lang("item.ooen.${upgrade.id}.name"))
                    }
                }
        )
    }
    return panel
}

private fun toolSlotWidget(
    tile: AutoMachineTile<*>,
    slotBackground: UITexture,
): ItemSlot =
    ItemSlot()
        .slot(ModularSlot(tile.slots, TOOL_SLOT).slotGroup("inputs"))
        .background(slotBackground)
        .pos(36, 60)
        .tooltipDynamic { tooltip ->
            if (tile.slots.getStackInSlot(TOOL_SLOT) == null) {
                tooltip.addLine(IKey.lang(tile.spec.toolSlotKey))
            }
        }

private fun redstoneControl(
    tile: AutoMachineTile<*>,
    sync: PanelSyncManager,
): CycleButtonWidget {
    val modeValue =
        IntSyncValue(
            { tile.redstoneMode.ordinal },
            { index -> RedstoneMode.entries.getOrNull(index)?.let { tile.redstoneMode = it } },
        )
    sync.syncValue("redstone_mode", modeValue.allowC2S())
    val button =
        CycleButtonWidget()
            .stateCount(RedstoneMode.entries.size)
            .syncHandler("redstone_mode")
            .size(18, 16)
            .pos(151, 5)
    for ((mode, symbol) in RedstoneMode.entries.zip(listOf("-", "+", "0"))) {
        button.stateOverlay(mode.ordinal, IKey.str(symbol))
        button.addTooltip(mode.ordinal, IKey.lang("ooen.machine.redstone.${mode.name.lowercase()}"))
    }
    return button
}

private fun machineEnergyBar(
    energy: IntSyncValue,
    capacity: Int,
    power: PowerKind,
): ProgressWidget {
    // CoFHCore's 32×64 RF sprite is 16×42; Mana Sieve's gauge sprite is 16×70.
    val barHeight = if (power == PowerKind.MANA) 70 else 42
    val barY = if (power == PowerKind.MANA) 16 else 28
    val (empty, full) =
        when (power) {
            PowerKind.RF -> {
                val rf = UITexture.fullImage("cofh", "textures/gui/elements/Energy.png")
                val heightRatio = barHeight / 64f
                rf.getSubArea(0f, 0f, 0.5f, heightRatio) to rf.getSubArea(0.5f, 0f, 1f, heightRatio)
            }

            PowerKind.MANA -> {
                manaBarArea(152, 8) to manaBarArea(191, 0)
            }
        }
    return ProgressWidget()
        .texture(empty, full, barHeight)
        .direction(ProgressWidget.Direction.UP)
        .value(DoubleValue.Dynamic({ energy.intValue.toDouble() / capacity }, null))
        .size(16, barHeight)
        .pos(8, barY)
        .tooltipDynamic { tooltip ->
            tooltip.addLine(
                IKey.lang(
                    power.guiTooltipKey,
                    NumberFormatUtil.formatNumber(energy.intValue),
                    NumberFormatUtil.formatNumber(capacity),
                )
            )
        }
}

private fun manaBarArea(
    x: Int,
    y: Int,
): UITexture =
    UITexture.builder()
        .location("ooen_industria", "gui/mana_sieve")
        .imageSize(256, 256)
        .subAreaXYWH(x, y, 16, 70)
        .build()

private fun machineProgressBar(
    tile: AutoMachineTile<*>,
    status: IntSyncValue,
): ProgressWidget =
    ProgressWidget()
        .texture(GuiTextures.PROGRESS_ARROW, 20)
        .syncHandler("progress")
        .size(24, 16)
        .pos(72, 43)
        .tooltipDynamic { tooltip ->
            val current = MachineStatus.entries.getOrNull(status.intValue) ?: MachineStatus.IDLE
            tooltip.addLine(IKey.lang(tile.spec.statusLangKey(current)))
        }
