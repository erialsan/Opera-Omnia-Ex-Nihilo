package ooen

import cpw.mods.fml.common.DummyModContainer
import cpw.mods.fml.common.LoadController
import cpw.mods.fml.common.ModMetadata
import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.block.Block
import net.minecraft.init.Blocks
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraftforge.common.AchievementPage
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import ooen.core.OoenAchievement
import ooen.core.OoenAchievements
import ooen.core.VanillaWood
import ooen.cribrum.MeshTier
import ooen.fundamentum.BARREL_OUTPUT
import ooen.fundamentum.BarrelContents
import ooen.fundamentum.BarrelWorld
import ooen.fundamentum.COMPOST_CAPACITY
import ooen.fundamentum.COMPOST_TICKS
import ooen.fundamentum.CompostBarrel
import ooen.fundamentum.SummoningDoll
import ooen.transmutatio.ALL_GLASS_BARRELS_MASK
import ooen.transmutatio.glassBarrelBit
import ooen.vessel.VesselAlchemy

internal fun checkAchievements(controller: LoadController) {
    OoenAchievements.grant(null, OoenAchievement.CROOK)
    ensureAchievementIcons(controller)
    OoenAchievements.register()
    OoenAchievements.register()

    val page =
        checkNotNull(AchievementPage.getAchievementPage(OoenAchievements.PAGE_NAME)) {
            "OOEN achievement page was not registered"
        }
    val entries = OoenAchievement.entries
    check(page.achievements.size == entries.size) {
        "Expected ${entries.size} achievements, got ${page.achievements.size}"
    }

    val seenStatIds = hashSetOf<String>()
    val seenCoords = hashSetOf<Pair<Int, Int>>()
    for (entry in entries) {
        val achievement =
            checkNotNull(OoenAchievements.achievement(entry)) {
                "Missing registered achievement for $entry"
            }
        check(achievement in page.achievements) { "$entry missing from page" }
        check(seenStatIds.add(achievement.statId)) { "Duplicate statId: ${achievement.statId}" }
        check(seenCoords.add(achievement.displayColumn to achievement.displayRow)) {
            "Duplicate coordinates for $entry: (${achievement.displayColumn}, ${achievement.displayRow})"
        }
        val expectedParent = entry.parent?.let(OoenAchievements::achievement)
        check(achievement.parentAchievement === expectedParent) {
            "Unexpected parent for $entry"
        }
        check(achievement.isIndependent == (entry.parent == null)) {
            "Unexpected independence flag for $entry"
        }
        check(OoenAchievements.isHidden(achievement) == entry.hidden) {
            "Unexpected hidden flag for $entry"
        }
        check(achievement.special == entry.special) {
            "Unexpected special flag for $entry"
        }
        check(achievement.theItemStack != null && achievement.theItemStack.item != null) {
            "Missing icon stack for $entry"
        }
    }

    check(
        OoenAchievements.isHidden(
            checkNotNull(OoenAchievements.achievement(OoenAchievement.EX_NIHILO))
        )
    )
    val forgivingVoid = checkNotNull(OoenAchievements.achievement(OoenAchievement.FORGIVING_VOID))
    check(OoenAchievements.isHidden(forgivingVoid) && forgivingVoid.special)
    check(
        !OoenAchievements.isHidden(
            checkNotNull(OoenAchievements.achievement(OoenAchievement.CROOK))
        )
    )
    for (tier in MeshTier.progression) {
        val mapped = tier.achievement()
        if (tier == MeshTier.NETHERITE) {
            check(mapped == null)
        } else {
            val entry = checkNotNull(mapped) { "Missing mesh achievement for $tier" }
            check(entry.icon.meta == tier.metadata) { "Mesh icon meta mismatch for $tier" }
            check(entry.special == (tier == MeshTier.EMERALD)) {
                "Only emerald mesh should be special: $tier"
            }
        }
    }
    checkNoAchievementOnConnectingLines()
    checkGlassBarrelBitmask()
    checkAchievementLangFiles()
    checkBarrelCompostAchievementFlag()
}

private fun checkGlassBarrelBitmask() {
    val clear = checkNotNull(GameRegistry.findBlock("ooen_transmutatio", "glass_barrel"))
    val stained = checkNotNull(GameRegistry.findBlock("ooen_transmutatio", "stained_glass_barrel"))
    var mask = glassBarrelBit(ItemStack(clear))
    for (color in 0..15) {
        mask = mask or glassBarrelBit(ItemStack(stained, 1, color))
    }
    check(mask == ALL_GLASS_BARRELS_MASK) {
        "Glass barrel bitmask mismatch: got $mask, expected $ALL_GLASS_BARRELS_MASK"
    }
    check(glassBarrelBit(ItemStack(Blocks.glass)) == 0)
}

private fun checkNoAchievementOnConnectingLines() {
    // GuiAchievements draws an L-shaped line: (parent.col, parent.row) -> (parent.col, child.row)
    // -> (child.col, child.row).
    for (child in OoenAchievement.entries) {
        val parent = child.parent ?: continue
        val minCol = minOf(parent.pos.column, child.pos.column)
        val maxCol = maxOf(parent.pos.column, child.pos.column)
        val minRow = minOf(parent.pos.row, child.pos.row)
        val maxRow = maxOf(parent.pos.row, child.pos.row)
        for (other in OoenAchievement.entries) {
            if (other == child || other == parent) continue
            val onHorizontal = other.pos.row == child.pos.row && other.pos.column in minCol..maxCol
            val onVertical =
                other.pos.column == parent.pos.column && other.pos.row in minRow..maxRow
            check(!onHorizontal && !onVertical) {
                "$other at ${other.pos} lies on connecting line from $parent to $child"
            }
        }
    }
}

private fun ensureAchievementIcons(controller: LoadController) {
    for (entry in OoenAchievement.entries) {
        if (entry.icon.modId == "minecraft") continue
        val exists =
            GameRegistry.findItem(entry.icon.modId, entry.icon.name) != null ||
                GameRegistry.findBlock(entry.icon.modId, entry.icon.name) != null
        if (!exists) {
            activateAchievementMod(controller, entry.icon.modId)
            GameRegistry.registerItem(Item(), entry.icon.name)
        }
    }
}

private fun activateAchievementMod(
    controller: LoadController,
    id: String,
) {
    val metadata = ModMetadata().apply { modId = id }
    LoadController::class
        .java
        .getDeclaredField("activeContainer")
        .apply { isAccessible = true }
        .set(controller, DummyModContainer(metadata))
}

private fun checkAchievementLangFiles() {
    for (lang in listOf("ja_JP", "en_US")) {
        val resource = "/assets/ooen_fundamentum/lang/$lang.lang"
        val stream =
            checkNotNull(OoenAchievements::class.java.getResourceAsStream(resource)) {
                "Missing lang resource: $resource"
            }
        val entries =
            stream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines
                    .map(String::trim)
                    .filter { it.isNotEmpty() && !it.startsWith("#") && '=' in it }
                    .associate { line ->
                        line.substringBefore('=') to line.substringAfter('=')
                    }
            }
        for (achievement in OoenAchievement.entries) {
            val titleKey = "achievement.ooen.${achievement.id}"
            val descKey = "$titleKey.desc"
            check(!entries[titleKey].isNullOrBlank()) { "Missing $titleKey in $resource" }
            check(!entries[descKey].isNullOrBlank()) { "Missing $descKey in $resource" }
        }
    }
}

private fun checkBarrelCompostAchievementFlag() {
    val stubWorld =
        object : BarrelWorld {
            override val isRemote = false
            override val isPeaceful = false

            override fun collectRain(barrel: BarrelContents) {}

            override fun mixFluidAbove(fluid: Fluid): Block? = null

            override fun nearbyMycelium() = 0

            override fun maybeGrowMushroom() {}

            override fun isMyceliumBelow() = false

            override fun spawnReactionMobs(mob: VesselAlchemy.Mob) {}

            override fun spawnDoll(doll: SummoningDoll) = false

            override fun isBarrelPresent(barrel: BarrelContents) = true

            override fun applySeepage(fluid: FluidStack) = 0
        }

    val barrel = BarrelContents().apply { worldAdapter = stubWorld }
    repeat(COMPOST_CAPACITY) { check(barrel.process(ItemStack(Blocks.sapling))) }
    repeat(COMPOST_TICKS) { barrel.updateEntity() }
    check(barrel.product?.item === Item.getItemFromBlock(Blocks.dirt))
    check(barrel.isCompostOutput) { "Compost output should set OutputFromCompost" }

    val saved = NBTTagCompound().also(barrel::writeToNBT)
    val reloaded = BarrelContents().apply { readFromNBT(saved) }
    check(reloaded.isCompostOutput) { "OutputFromCompost should survive NBT reload" }
    reloaded.setInventorySlotContents(BARREL_OUTPUT, null)
    check(!reloaded.isCompostOutput) { "Clearing output should clear OutputFromCompost" }

    val reactionBarrel =
        BarrelContents().apply {
            blockType = CompostBarrel(VanillaWood.OAK)
            worldAdapter = stubWorld
        }
    val dust = checkNotNull(GameRegistry.findBlock("ooen_malleus", "dust"))
    check(
        reactionBarrel.fill(null, FluidStack(FluidRegistry.WATER, BUCKET_VOLUME), true) ==
            BUCKET_VOLUME
    )
    check(reactionBarrel.process(ItemStack(dust)))
    check(reactionBarrel.product?.item === Item.getItemFromBlock(Blocks.clay))
    check(!reactionBarrel.isCompostOutput) {
        "Fluid reaction output must not set OutputFromCompost"
    }
}
