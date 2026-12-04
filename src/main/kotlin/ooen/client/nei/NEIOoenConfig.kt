package ooen.client.nei

import codechicken.nei.ItemStackMap
import codechicken.nei.PositionedStack
import codechicken.nei.api.API
import codechicken.nei.api.IConfigureNEI
import codechicken.nei.recipe.IUsageHandler
import codechicken.nei.recipe.TemplateRecipeHandler
import com.gtnewhorizon.gtnhlib.util.data.ItemId
import cpw.mods.fml.common.registry.GameRegistry
import java.text.NumberFormat
import net.minecraft.block.Block
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Gui
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.util.StatCollector
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidContainerRegistry
import net.minecraftforge.fluids.FluidStack
import net.minecraftforge.oredict.OreDictionary
import ooen.Tags
import ooen.compressio.CompressedBlocks
import ooen.cribrum.COMPRESSED_SIEVE_ROLLS
import ooen.cribrum.MeshTier
import ooen.cribrum.SieveRecipes
import ooen.fundamentum.BarrelReactions
import ooen.fundamentum.COMPOST_CAPACITY
import ooen.fundamentum.COMPOST_TICKS
import ooen.fundamentum.CompostBarrel
import ooen.fundamentum.HOT_FLUID_TEMPERATURE
import ooen.fundamentum.PlantInputs
import ooen.fundamentum.VanillaWood
import ooen.fundamentum.WITCH_WATER_NAME
import ooen.fundamentum.WITCH_WATER_SECONDS
import ooen.materia.MateriaOreBlockItem
import ooen.materia.OreFragment

class NEIOoenConfig : IConfigureNEI {
    override fun getName(): String = "Opera Omnia Ex Nihilo"

    override fun getVersion(): String = Tags.VERSION

    override fun loadConfig() {
        hideInactiveMateriaItems()
        for (category in Category.entries) {
            val handler = ProcessHandler(category)
            API.registerRecipeHandler(handler)
            API.registerUsageHandler(handler)
            for (machine in category.machines) API.addRecipeCatalyst(ItemStack(machine), handler)
        }
    }
}

internal fun hideInactiveMateriaItems() {
    // NEI enumerates registered items even when they have no creative tab.
    for (item in Item.itemRegistry.filterIsInstance<Item>()) {
        if ((item is OreFragment || item is MateriaOreBlockItem) && item.creativeTab == null) {
            API.hideItem(ItemStackMap.wildcard(item))
        }
    }
}

private const val OUTPUT_COLUMNS = 7
private const val OUTPUTS_PER_PAGE = OUTPUT_COLUMNS * 4
private const val SLOT_EDGE = 17
private const val LABEL_COLOR = 0x404040

private enum class Category(
    val id: String,
    val modId: String,
) {
    BARREL("barrel", "ooen_fundamentum"),
    SIEVE("sieve", "ooen_cribrum"),
    COMPRESSED_SIEVE("compressed_sieve", "ooen_compressio");

    val machines: List<Item> by lazy {
        if (this == BARREL) {
            Block.blockRegistry.filterIsInstance<CompostBarrel>().mapNotNull(Item::getItemFromBlock)
        } else {
            val wooden =
                VanillaWood.entries.mapNotNull { GameRegistry.findItem(modId, id + it.suffix) }
            if (this == SIEVE) {
                wooden + listOfNotNull(GameRegistry.findItem("ooen_industria", "auto_sieve"))
            } else {
                wooden
            }
        }
    }
}

private fun isHeatResistantBarrel(item: Item): Boolean =
    (Block.getBlockFromItem(item) as? CompostBarrel)?.acceptsHotFluids == true

private val hasHeatResistantBarrel: Boolean by lazy {
    Category.BARREL.machines.any(::isHeatResistantBarrel)
}

private class Row(
    val inputs: List<List<ItemStack>>,
    val outputs: List<Output>,
    val details: String = "",
    val heatResistantOnly: Boolean = false,
) {
    constructor(
        inputs: List<List<ItemStack>>,
        output: ItemStack,
        details: String,
        heatResistantOnly: Boolean = false,
    ) : this(inputs, listOf(Output(output)), details, heatResistantOnly)
}

private class Output(
    val stack: ItemStack,
    val chance: String? = null,
) {
    fun matches(other: ItemStack): Boolean = OreDictionary.itemMatches(stack, other, false)
}

private class ProcessHandler(private val category: Category) : TemplateRecipeHandler() {
    override fun getRecipeName(): String = StatCollector.translateToLocal("ooen.nei.${category.id}")

    override fun getOverlayIdentifier(): String = "ooen.${category.id}"

    override fun getHandlerId(): String = overlayIdentifier

    override fun getGuiTexture(): String = "minecraft:textures/gui/container/furnace.png"

    override fun newInstance(): TemplateRecipeHandler = ProcessHandler(category)

    override fun loadCraftingRecipes(
        outputId: String,
        vararg results: Any,
    ) {
        if (outputId == overlayIdentifier || outputId == "all") {
            for (row in rows()) addPages(row)
        } else {
            super.loadCraftingRecipes(outputId, *results)
        }
    }

    override fun loadCraftingRecipes(result: ItemStack) {
        for (row in rows()) {
            if (row.outputs.any { it.matches(result) }) addPages(row, result = result)
        }
    }

    override fun loadUsageRecipes(ingredient: ItemStack) {
        val machine = ingredient.item in category.machines
        for (row in rows()) {
            if (machine && (!row.heatResistantOnly || isHeatResistantBarrel(ingredient.item))) {
                addPages(row)
            } else if (
                row.inputs.any { slot ->
                    slot.any { OreDictionary.itemMatches(it, ingredient, false) }
                }
            ) {
                addPages(row, ingredient = ingredient)
            }
        }
    }

    override fun getUsageAndCatalystHandler(
        inputId: String,
        vararg ingredients: Any,
    ): IUsageHandler = getUsageHandler(inputId, *ingredients)

    override fun drawBackground(recipe: Int) {
        val display = arecipes[recipe] as Display
        for (slot in display.ingredients + display.outputSlots) {
            Gui.drawRect(
                slot.relx - 1,
                slot.rely - 1,
                slot.relx + SLOT_EDGE,
                slot.rely + SLOT_EDGE,
                if (slot in display.highlighted) 0xffcc8918.toInt() else 0xff555555.toInt(),
            )
            Gui.drawRect(
                slot.relx,
                slot.rely,
                slot.relx + SLOT_EDGE,
                slot.rely + SLOT_EDGE,
                0xff8b8b8b.toInt(),
            )
        }
    }

    @Suppress("MagicNumber") // Recipe label positions in pixels.
    override fun drawExtras(recipe: Int) {
        val font = Minecraft.getMinecraft().fontRenderer
        val display = arecipes[recipe] as Display
        if (category != Category.BARREL) {
            font.drawString("→", 26, 24, LABEL_COLOR)
            font.drawString(display.details, 6, 82, LABEL_COLOR)
            display.pageLabel?.let {
                font.drawString(it, 160 - font.getStringWidth(it), 82, LABEL_COLOR)
            }
            return
        }

        font.drawString("→", 91, 16, LABEL_COLOR)
        for ((line, text) in font.listFormattedStringToWidth(display.details, 144).withIndex()) {
            font.drawString(
                text,
                (166 - font.getStringWidth(text)) / 2,
                32 + line * font.FONT_HEIGHT,
                LABEL_COLOR,
            )
        }
    }

    private fun rows(): List<Row> =
        when (category) {
            Category.BARREL -> barrelRows()
            Category.SIEVE -> sieveRows(compressed = false)
            Category.COMPRESSED_SIEVE -> sieveRows(compressed = true)
        }

    private fun addPages(
        row: Row,
        ingredient: ItemStack? = null,
        result: ItemStack? = null,
    ) {
        val pages = row.outputs.chunked(OUTPUTS_PER_PAGE).withIndex().toList()
        val ordered =
            if (result == null) {
                pages
            } else {
                pages.sortedByDescending { page -> page.value.any { it.matches(result) } }
            }
        for ((index, outputs) in ordered) {
            val pageLabel = if (pages.size > 1) "${index + 1}/${pages.size}" else null
            arecipes.add(Display(row, outputs, ingredient, result, pageLabel))
        }
    }

    private inner class Display(
        row: Row,
        outputs: List<Output>,
        selected: ItemStack?,
        result: ItemStack?,
        val pageLabel: String?,
    ) : CachedRecipe() {
        val details = row.details

        @Suppress("MagicNumber") // Recipe input slot positions in pixels.
        private val inputSlots =
            row.inputs.mapIndexed { index, stacks ->
                val matching = selected?.let { stack ->
                    stacks
                        .firstOrNull { OreDictionary.itemMatches(it, stack, false) }
                        ?.let { stack.copy().apply { stackSize = it.stackSize } }
                }
                val (x, y) =
                    if (category == Category.BARREL) {
                        (30 + index * 29) to 12
                    } else {
                        6 to (6 + index * 24)
                    }
                PositionedStack(matching ?: stacks.map(ItemStack::copy), x, y)
            }

        @Suppress("MagicNumber") // Recipe output slot positions in pixels.
        val outputSlots = outputs.mapIndexed { index, output ->
            val (x, y) =
                if (category == Category.BARREL) {
                    117 to 12
                } else {
                    (36 + (index % OUTPUT_COLUMNS) * 18) to (6 + (index / OUTPUT_COLUMNS) * 18)
                }
            PositionedStack(output.stack.copy(), x, y).apply {
                output.chance?.let { setTooltip(listOf(it)) }
            }
        }
        val highlighted =
            if (category == Category.BARREL || result == null) {
                emptySet()
            } else {
                outputSlots.filterIndexed { index, _ -> outputs[index].matches(result) }.toSet()
            }

        override fun getIngredients(): List<PositionedStack> = inputSlots

        override fun getResult(): PositionedStack? =
            if (category == Category.BARREL) outputSlots.first() else null

        override fun getOtherStacks(): List<PositionedStack> =
            if (category == Category.BARREL) emptyList() else outputSlots
    }
}

private fun barrelRows(): List<Row> = buildList {
    val compost = PlantInputs.stacks().map { it.apply { stackSize = COMPOST_CAPACITY } }
    if (compost.isNotEmpty()) {
        add(
            Row(
                listOf(compost),
                ItemStack(Blocks.dirt),
                StatCollector.translateToLocalFormatted(
                    "ooen.nei.barrel.compost",
                    COMPOST_CAPACITY,
                    COMPOST_TICKS / 20,
                ),
            )
        )
    }
    GameRegistry.findItem("ooen_transmutatio", "witch_water_bucket")?.let { bucket ->
        add(
            Row(
                listOf(listOf(ItemStack(Items.water_bucket)), listOf(ItemStack(Blocks.mycelium))),
                ItemStack(bucket),
                StatCollector.translateToLocalFormatted(
                    "ooen.nei.barrel.witch_water",
                    WITCH_WATER_SECONDS,
                ),
            )
        )
    }

    addAll(BarrelReactions.entries.flatMap(::barrelReactionRows))
    if (hasHeatResistantBarrel) {
        for ((first, above, output) in
            listOf(
                Triple(Items.water_bucket, Items.lava_bucket, Blocks.cobblestone),
                Triple(Items.lava_bucket, Items.water_bucket, Blocks.obsidian),
            )) {
            add(
                Row(
                    listOf(listOf(ItemStack(first)), listOf(ItemStack(above))),
                    ItemStack(output),
                    StatCollector.translateToLocal("ooen.nei.barrel.fluid_above"),
                    first == Items.lava_bucket,
                )
            )
        }
    }
}

private fun barrelReactionRows(reaction: BarrelReactions.Reaction): List<Row> {
    val inputBucket = bucket(reaction.fluid) ?: return emptyList()
    val heatResistantOnly = reaction.fluid.temperature >= HOT_FLUID_TEMPERATURE
    if (heatResistantOnly && !hasHeatResistantBarrel) return emptyList()
    val details =
        if (heatResistantOnly) {
            StatCollector.translateToLocal("ooen.nei.barrel.heat_resistant")
        } else {
            ""
        }
    val variants = if (reaction.copyMetadata) 0..15 else 0..0
    return variants.mapNotNull { meta ->
        val output =
            reaction.output(meta) ?: reaction.liquid?.let(::bucket) ?: return@mapNotNull null
        Row(
            listOf(listOf(inputBucket), reaction.ingredientOptions(meta)),
            output,
            details,
            heatResistantOnly,
        )
    }
}

private fun bucket(fluid: Fluid): ItemStack? =
    when (fluid.name) {
        "water" -> Items.water_bucket
        "lava" -> Items.lava_bucket
        WITCH_WATER_NAME -> GameRegistry.findItem("ooen_transmutatio", "witch_water_bucket")
        else -> null
    }?.let(::ItemStack)
        ?: FluidContainerRegistry.fillFluidContainer(
            FluidStack(fluid, FluidContainerRegistry.BUCKET_VOLUME),
            ItemStack(Items.bucket),
        )

private fun sieveRows(compressed: Boolean): List<Row> = buildList {
    val mesh = requireNotNull(GameRegistry.findItem("ooen_cribrum", "string_mesh"))
    val tiers = MeshTier.progression.filter(MeshTier::isAvailable)
    val percent = NumberFormat.getPercentInstance().apply { maximumFractionDigits = 2 }
    val entries = SieveRecipes.entries()
    val chanceKey = if (compressed) "ooen.nei.compressed_sieve.chance" else "ooen.nei.sieve.chance"
    val details =
        if (compressed) {
            StatCollector.translateToLocalFormatted(
                "ooen.nei.compressed_sieve.rolls",
                COMPRESSED_SIEVE_ROLLS,
            )
        } else {
            ""
        }
    for ((input, recipes) in entries) {
        val base = SieveRecipes.Input(input.block)
        val inputs =
            if (compressed) {
                compressedSieveInputs(input, base, base in entries)
            } else {
                listOf(ItemStack(input.block, 1, input.metadata))
            }
        if (inputs.isEmpty()) continue
        val drops = if (compressed) SieveRecipes.dropsFor(base) else recipes
        for (tier in tiers) {
            val outputs = sieveOutputs(drops, tier, percent, chanceKey)
            if (outputs.isNotEmpty()) {
                add(
                    Row(listOf(inputs, listOf(ItemStack(mesh, 1, tier.metadata))), outputs, details)
                )
            }
        }
    }
}

private fun compressedSieveInputs(
    input: SieveRecipes.Input,
    base: SieveRecipes.Input,
    hasBaseEntry: Boolean,
): List<ItemStack> =
    if (input != base && (input.metadata != OreDictionary.WILDCARD_VALUE || hasBaseEntry)) {
        emptyList()
    } else {
        CompressedBlocks.variants(input.block)
    }

private fun sieveOutputs(
    drops: List<SieveRecipes.Drop>,
    tier: MeshTier,
    percent: NumberFormat,
    chanceKey: String,
): List<Output> {
    val rolls = drops.flatMap { drop ->
        val chance = drop.chances[tier] ?: return@flatMap emptyList()
        // A successful roll picks one entry, including repeated entries of the same item.
        drop.outputs.groupBy(::stackKey).values.map { copies ->
            copies.first() to (chance / 100.0 * copies.size / drop.outputs.size)
        }
    }
    return rolls
        .groupBy { stackKey(it.first) }
        .values
        .map { itemRolls ->
            val chances =
                itemRolls
                    .groupingBy { it.second }
                    .eachCount()
                    .entries
                    .joinToString(" + ") { (chance, count) ->
                        val formatted = percent.format(chance)
                        if (count == 1) formatted else "$formatted × $count"
                    }
            Output(
                itemRolls.first().first,
                StatCollector.translateToLocalFormatted(chanceKey, chances),
            )
        }
}

private fun stackKey(stack: ItemStack) =
    ItemId.createNoCopy(stack.item, stack.itemDamage, stack.tagCompound) to stack.stackSize
