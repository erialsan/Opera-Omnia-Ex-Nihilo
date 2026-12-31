package ooen.industria

import java.util.*
import net.minecraft.item.ItemStack
import ooen.compressio.CompressedBlocks
import ooen.cribrum.COMPRESSED_SIEVE_ROLLS
import ooen.cribrum.MeshTier
import ooen.cribrum.SieveRecipes
import ooen.cribrum.StringMesh

private const val FORTUNE_EXTRA_BATCH_ODDS = 4

internal val MESH_TOOL_MODE =
    ToolMode.Required(
        slotKey = "ooen.machine.mesh_slot",
        missingKey = "ooen.machine.status.no_mesh",
    )

internal open class AutoSieveTile(
    spec: MachineSpec =
        MachineSpec(
            id = "auto_sieve",
            upgrades = SieveUpgrade.entries,
            toolMode = MESH_TOOL_MODE,
        )
) : AutoMachineTile<AutoSieveTile.Recipe>(spec) {
    class Recipe(
        val input: SieveRecipes.Input,
        val tier: MeshTier,
        val batches: Int,
    )

    override fun acceptsInput(stack: ItemStack): Boolean =
        SieveRecipes.acceptsInput(baseInput(stack))

    override fun acceptsTool(stack: ItemStack): Boolean = meshTier(stack) != null

    override fun findRecipe(
        input: ItemStack,
        tool: ItemStack?,
    ): Recipe? {
        val tier = tool?.let(::meshTier) ?: return null
        val base = baseInput(input)
        val sample = SieveRecipes.Input.fromStack(base) ?: return null
        val batches = if (base === input) 1 else COMPRESSED_SIEVE_ROLLS
        return SieveRecipes.inputFor(sample, tier)?.let { Recipe(it, tier, batches) }
    }

    override fun roll(
        recipe: Recipe,
        random: Random,
        tool: ItemStack?,
    ): List<ItemStack> {
        var batches = 1
        repeat(upgradeLevel(SieveUpgrade.FORTUNE)) {
            if (random.nextInt(FORTUNE_EXTRA_BATCH_ODDS) == 0) batches++
        }
        return SieveRecipes.roll(
            recipe.input,
            recipe.tier,
            random,
            requireNotNull(tool),
            batches * recipe.batches,
        )
    }

    private fun baseInput(stack: ItemStack): ItemStack {
        if (upgradeLevel(SieveUpgrade.COMPRESSION) == 0) return stack
        return CompressedBlocks.baseFor(stack) ?: stack
    }

    private fun meshTier(stack: ItemStack): MeshTier? =
        MeshTier.fromMetadata(stack.itemDamage)?.takeIf {
            stack.item is StringMesh && it.isAvailable()
        }
}
