package ooen.industria

import com.cleanroommc.modularui.api.drawable.IKey
import com.cleanroommc.modularui.drawable.GuiTextures
import com.cleanroommc.modularui.drawable.UITexture
import com.cleanroommc.modularui.screen.ModularPanel
import com.cleanroommc.modularui.value.DoubleValue
import com.cleanroommc.modularui.value.sync.BooleanSyncValue
import com.cleanroommc.modularui.value.sync.DoubleSyncValue
import com.cleanroommc.modularui.value.sync.IntSyncValue
import com.cleanroommc.modularui.value.sync.PanelSyncManager
import com.cleanroommc.modularui.widgets.CycleButtonWidget
import com.cleanroommc.modularui.widgets.ProgressWidget
import com.cleanroommc.modularui.widgets.SlotGroupWidget
import com.cleanroommc.modularui.widgets.slot.ItemSlot
import com.cleanroommc.modularui.widgets.slot.ModularSlot
import net.minecraftforge.common.util.ForgeDirection

@Suppress("MagicNumber") // Widget positions and sprite regions are fixed pixel coordinates.
internal fun autoMachinePanel(
    tile: AutoMachineTile<*>,
    sync: PanelSyncManager,
): ModularPanel {
    val energy = IntSyncValue { tile.getEnergyStored(ForgeDirection.UNKNOWN) }
    val progress = DoubleSyncValue { tile.progress }
    val outputBlocked = BooleanSyncValue { tile.outputBlocked }
    sync.syncValue("energy", energy)
    sync.syncValue("progress", progress)
    sync.syncValue("output_blocked", outputBlocked)
    sync.registerSlotGroup("inputs", 2)

    val slotBackground =
        UITexture.builder()
            .location("ooen_industria", "gui/auto_sieve")
            .imageSize(256, 256)
            .subAreaXYWH(7, 34, 18, 18)
            .build()

    val energyBar =
        machineEnergyBar(energy, tile.getMaxEnergyStored(ForgeDirection.UNKNOWN), tile.usesMana)
    val panel =
        ModularPanel.defaultPanel("ooen_${tile.id}", 176, 176)
            .child(IKey.lang(tile.inventoryName).asWidget().pos(8, 7))
            .child(IKey.lang("container.inventory").asWidget().pos(8, 83))
            .child(energyBar)
            .child(
                ItemSlot()
                    .slot(ModularSlot(tile.slots, INPUT_SLOT).slotGroup("inputs"))
                    .background(slotBackground)
                    .pos(36, if (tile.usesTool) 31 else 43)
            )
    if (tile.usesTool) {
        panel.child(
            ItemSlot()
                .slot(ModularSlot(tile.slots, TOOL_SLOT).slotGroup("inputs"))
                .background(slotBackground)
                .pos(36, 60)
        )
    }
    panel.child(machineProgressBar(outputBlocked))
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
        panel.child(
            ItemSlot()
                .slot(ModularSlot(tile.slots, tile.upgradeSlot(index)))
                .background(slotBackground)
                .pos(63 + index % 2 * 18, if (index < 2) 60 else 24)
                .tooltipDynamic { it.addLine(IKey.lang("item.ooen.${upgrade.id}.name")) }
        )
    }
    return panel
}

@Suppress("MagicNumber") // Widget positions and sizes are fixed pixel coordinates.
private fun redstoneControl(tile: AutoMachineTile<*>, sync: PanelSyncManager): CycleButtonWidget {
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

@Suppress("MagicNumber") // Widget positions and sprite regions are fixed pixel coordinates.
private fun machineEnergyBar(energy: IntSyncValue, capacity: Int, mana: Boolean): ProgressWidget {
    // CoFHCore's 32×64 RF sprite contains the empty and full 16×42 bars side by side.
    val rf = UITexture.fullImage("cofh", "textures/gui/elements/Energy.png")
    val energyBarHeight = 42
    val energyBarTextureHeight = energyBarHeight / 64f
    val empty =
        if (mana) manaBarArea(152, 8) else rf.getSubArea(0f, 0f, 0.5f, energyBarTextureHeight)
    val full =
        if (mana) manaBarArea(191, 0) else rf.getSubArea(0.5f, 0f, 1f, energyBarTextureHeight)
    val tooltipKey = if (mana) "ooen.industria.mana" else "ooen.industria.energy"
    return ProgressWidget()
        .texture(empty, full, energyBarHeight)
        .direction(ProgressWidget.Direction.UP)
        .value(DoubleValue.Dynamic({ energy.intValue.toDouble() / capacity }, null))
        .size(16, energyBarHeight)
        .pos(8, 28)
        .tooltipDynamic { tooltip ->
            tooltip.addLine(IKey.lang(tooltipKey, energy.intValue, capacity))
        }
}

@Suppress("MagicNumber") // Regions from the upstream Mana Sieve GUI.
private fun manaBarArea(x: Int, y: Int): UITexture =
    UITexture.builder()
        .location("ooen_industria", "gui/mana_sieve")
        .imageSize(256, 256)
        .subAreaXYWH(x, y, 16, 70)
        .build()

@Suppress("MagicNumber") // Widget positions and sizes are fixed pixel coordinates.
private fun machineProgressBar(outputBlocked: BooleanSyncValue): ProgressWidget =
    ProgressWidget()
        .texture(GuiTextures.PROGRESS_ARROW, 20)
        .syncHandler("progress")
        .size(24, 16)
        .pos(72, 43)
        .tooltipDynamic { tooltip ->
            if (outputBlocked.boolValue) {
                tooltip.addLine(IKey.lang("ooen.machine.output_blocked"))
            }
        }
