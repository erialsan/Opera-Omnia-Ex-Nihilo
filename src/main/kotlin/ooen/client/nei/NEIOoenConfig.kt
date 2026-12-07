package ooen.client.nei

import codechicken.nei.ItemStackMap
import codechicken.nei.PositionedStack
import codechicken.nei.api.API
import codechicken.nei.api.IConfigureNEI
import codechicken.nei.item.ItemFluidDisplay
import codechicken.nei.recipe.IUsageHandler
import codechicken.nei.recipe.StackInfo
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
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import net.minecraftforge.oredict.OreDictionary
import ooen.Tags
import ooen.VesselAlchemy
import ooen.VesselKind
import ooen.WITCH_WATER_NAME
import ooen.WITCH_WATER_SECONDS
import ooen.compressio.CompressedBlocks
import ooen.cribrum.COMPRESSED_SIEVE_ROLLS
import ooen.cribrum.MeshTier
import ooen.cribrum.SieveRecipes
import ooen.fundamentum.COMPOST_CAPACITY
import ooen.fundamentum.COMPOST_TICKS
import ooen.fundamentum.CompostBarrel
import ooen.fundamentum.HOT_FLUID_TEMPERATURE
import ooen.fundamentum.PlantInputs
import ooen.fundamentum.VanillaWood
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
internal const val OUTPUTS_PER_PAGE = OUTPUT_COLUMNS * 4
private const val SLOT_EDGE = 17
private const val LABEL_COLOR = 0x404040

private enum class Category(
    val id: String,
    val modId: String,
) {
    BARREL("barrel", "ooen_fundamentum"),
    WOODEN_CRUCIBLE("wooden_crucible", "ooen_transmutatio"),
    FIRED_CRUCIBLE("fired_crucible", "ooen_transmutatio"),
    CRUCIBLE_HEAT("crucible_heat", "ooen_transmutatio"),
    SIEVE("sieve", "ooen_cribrum"),
    COMPRESSED_SIEVE("compressed_sieve", "ooen_compressio");

    val machines: List<Item> by lazy {
        when (this) {
            BARREL ->
                Block.blockRegistry
                    .filterIsInstance<CompostBarrel>()
                    .mapNotNull(Item::getItemFromBlock)
            FIRED_CRUCIBLE,
            CRUCIBLE_HEAT -> listOfNotNull(GameRegistry.findItem(modId, FIRED_CRUCIBLE.id))
            SIEVE ->
                VanillaWood.entries.mapNotNull { GameRegistry.findItem(modId, id + it.suffix) } +
                    listOfNotNull(GameRegistry.findItem("ooen_industria", "auto_sieve"))
            WOODEN_CRUCIBLE,
            COMPRESSED_SIEVE ->
                VanillaWood.entries.mapNotNull { GameRegistry.findItem(modId, id + it.suffix) }
        }
    }
}

private fun isHeatResistantBarrel(item: Item): Boolean =
    (Block.getBlockFromItem(item) as? CompostBarrel)?.acceptsHotFluids == true

private val hasHeatResistantBarrel: Boolean by lazy {
    Category.BARREL.machines.any(::isHeatResistantBarrel)
}

internal enum class Layout {
    COMPACT,
    INPUT_GRID,
    OUTPUT_GRID,
}

internal class Row(
    val inputs: List<List<ItemStack>>,
    val outputs: List<Output>,
    val details: String = "",
    val heatResistantOnly: Boolean = false,
    val layout: Layout = Layout.COMPACT,
) {
    constructor(
        inputs: List<List<ItemStack>>,
        output: ItemStack,
        details: String,
        heatResistantOnly: Boolean = false,
    ) : this(inputs, listOf(Output(output)), details, heatResistantOnly)
}

internal class Output(
    val stack: ItemStack,
    val chance: String? = null,
) {
    fun matches(other: ItemStack): Boolean = stackMatches(stack, other)
}

private fun stackMatches(stack: ItemStack, other: ItemStack): Boolean =
    if (stack.item is ItemFluidDisplay) {
        StackInfo.getFluid(stack)?.getFluid() == StackInfo.getFluid(other)?.getFluid()
    } else {
        OreDictionary.itemMatches(stack, other, false)
    }

private class ProcessHandler(private val category: Category) : TemplateRecipeHandler() {
    override fun getRecipeName(): String = StatCollector.translateToLocal("ooen.nei.${category.id}")

    override fun getOverlayIdentifier(): String = "ooen.${category.id}"

    override fun getHandlerId(): String = overlayIdentifier

    override fun getGuiTexture(): String = "minecraft:textures/gui/container/furnace.png"

    override fun newInstance(): TemplateRecipeHandler = ProcessHandler(category)

    private fun display(recipe: Int): Display? = arecipes.getOrNull(recipe) as? Display

    override fun getRecipeHeight(recipe: Int): Int = display(recipe)?.height ?: 0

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
        if (category == Category.CRUCIBLE_HEAT) return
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
                    slot.any { stackMatches(it, ingredient) }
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
        val display = display(recipe) ?: return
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
        val display = display(recipe) ?: return
        when (display.layout) {
            Layout.INPUT_GRID -> {
                font.drawString("→", 134, 10, LABEL_COLOR)
                font.drawString(display.details, 6, display.gridLabelY, LABEL_COLOR)
            }

            Layout.OUTPUT_GRID -> {
                font.drawString("→", 26, 24, LABEL_COLOR)
                font.drawString(display.details, 6, 82, LABEL_COLOR)
                display.pageLabel?.let {
                    font.drawString(it, 160 - font.getStringWidth(it), 82, LABEL_COLOR)
                }
            }

            Layout.COMPACT -> {
                if (display.ingredients.isNotEmpty()) font.drawString("→", 91, 16, LABEL_COLOR)
                for ((line, text) in
                    font.listFormattedStringToWidth(display.details, 144).withIndex()) {
                    font.drawString(
                        text,
                        (166 - font.getStringWidth(text)) / 2,
                        32 + line * font.FONT_HEIGHT,
                        LABEL_COLOR,
                    )
                }
            }
        }
    }

    private fun rows(): List<Row> =
        when (category) {
            Category.BARREL -> barrelRows()
            Category.WOODEN_CRUCIBLE -> crucibleRows(wooden = true) + barrelRows(waterOnly = true)
            Category.FIRED_CRUCIBLE -> crucibleRows(wooden = false)
            Category.CRUCIBLE_HEAT -> crucibleHeatRows(category.machines.firstOrNull())
            Category.SIEVE -> sieveRows(compressed = false)
            Category.COMPRESSED_SIEVE -> sieveRows(compressed = true)
        }

    @Suppress("MagicNumber") // Recipe grid position in pixels.
    private fun gridPosition(index: Int, left: Int): Pair<Int, Int> =
        (left + (index % OUTPUT_COLUMNS) * 18) to (6 + (index / OUTPUT_COLUMNS) * 18)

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
        val layout = row.layout
        @Suppress("MagicNumber") // Space for the label below the final material row.
        val gridLabelY = 10 + ((row.inputs.size + OUTPUT_COLUMNS - 1) / OUTPUT_COLUMNS) * 18
        @Suppress("MagicNumber") // Bottom padding and compact recipe height in pixels.
        val height =
            when (layout) {
                Layout.INPUT_GRID -> gridLabelY + 12
                Layout.COMPACT -> 54
                Layout.OUTPUT_GRID -> 0
            }

        @Suppress("MagicNumber") // Recipe input slot positions in pixels.
        private val inputSlots =
            row.inputs.mapIndexed { index, stacks ->
                val matching = selected?.let { stack ->
                    stacks
                        .firstOrNull { stackMatches(it, stack) }
                        ?.takeUnless { it.item is ItemFluidDisplay }
                        ?.let { stack.copy().apply { stackSize = it.stackSize } }
                }
                val (x, y) =
                    when (layout) {
                        Layout.COMPACT -> (30 + index * 29) to 12
                        Layout.INPUT_GRID -> gridPosition(index, 6)
                        Layout.OUTPUT_GRID -> 6 to (6 + index * 24)
                    }
                PositionedStack(matching ?: stacks.map(ItemStack::copy), x, y)
            }

        @Suppress("MagicNumber") // Recipe output slot positions in pixels.
        val outputSlots = outputs.mapIndexed { index, output ->
            val (x, y) =
                when (layout) {
                    Layout.COMPACT -> 117 to 12
                    Layout.INPUT_GRID -> 144 to 6
                    Layout.OUTPUT_GRID -> gridPosition(index, 36)
                }
            PositionedStack(output.stack.copy(), x, y).apply {
                output.chance?.let { setTooltip(listOf(it)) }
            }
        }
        val highlighted =
            when (layout) {
                Layout.INPUT_GRID ->
                    if (selected == null) emptySet()
                    else
                        inputSlots
                            .filterIndexed { index, _ ->
                                stackMatches(row.inputs[index].first(), selected)
                            }
                            .toSet()

                Layout.OUTPUT_GRID ->
                    if (result == null) emptySet()
                    else
                        outputSlots
                            .filterIndexed { index, _ -> outputs[index].matches(result) }
                            .toSet()

                Layout.COMPACT -> emptySet()
            }

        override fun getIngredients(): List<PositionedStack> = inputSlots

        override fun getResult(): PositionedStack? =
            if (layout == Layout.OUTPUT_GRID) null else outputSlots.first()

        override fun getOtherStacks(): List<PositionedStack> =
            if (layout == Layout.OUTPUT_GRID) outputSlots else emptyList()
    }
}

private fun barrelRows(waterOnly: Boolean = false): List<Row> = buildList {
    val kind = if (waterOnly) VesselKind.WOODEN_CRUCIBLE else VesselKind.BARREL
    if (!waterOnly) {
        for (group in
            PlantInputs.compostStacks()
                .groupBy { stackKey(PlantInputs.compostProduct(it)) }
                .values) {
            val product = PlantInputs.compostProduct(group.first())
            val compost = group.map { stack ->
                val units = PlantInputs.compostUnits(stack)
                stack.apply { stackSize = (COMPOST_CAPACITY + units - 1) / units }
            }
            add(
                Row(
                    listOf(compost),
                    product,
                    StatCollector.translateToLocalFormatted(
                        "ooen.nei.barrel.compost",
                        COMPOST_TICKS / 20,
                    ),
                )
            )
        }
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

    addAll(
        VesselAlchemy.entries
            .filter { !waterOnly || (!it.barrelOnly && it.fluid === FluidRegistry.WATER) }
            .flatMap(::barrelReactionRows)
    )
    for (rule in VesselAlchemy.fluidAboveRulesFor(kind)) {
        val vesselFluid = FluidRegistry.getFluid(rule.vesselFluidName) ?: continue
        val aboveFluid = FluidRegistry.getFluid(rule.aboveFluidName) ?: continue
        val output = rule.resolveOutput() ?: continue
        val heatResistantOnly = vesselFluid.temperature >= HOT_FLUID_TEMPERATURE
        if (heatResistantOnly && (waterOnly || !hasHeatResistantBarrel)) continue
        val vesselBucket = bucket(vesselFluid) ?: continue
        val aboveBucket = bucket(aboveFluid) ?: continue
        add(
            Row(
                listOf(listOf(vesselBucket), listOf(aboveBucket)),
                ItemStack(output),
                StatCollector.translateToLocal(
                    if (waterOnly) "ooen.nei.crucible.fluid_above"
                    else "ooen.nei.barrel.fluid_above"
                ),
                heatResistantOnly,
            )
        )
    }
}

private fun barrelReactionRows(reaction: VesselAlchemy.Reaction): List<Row> {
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

internal fun bucket(fluid: Fluid): ItemStack? =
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
        val inputs =
            if (compressed) {
                CompressedBlocks.variants(input.block, input.metadata)
            } else {
                listOf(ItemStack(input.block, 1, input.metadata))
            }
        if (inputs.isEmpty()) continue
        val drops = if (compressed) SieveRecipes.dropsFor(input) else recipes
        for ((requiresWater, conditionDrops) in drops.groupBy { it.requiresWater }) {
            val condition =
                if (requiresWater) StatCollector.translateToLocal("ooen.nei.sieve.requires_water")
                else ""
            val description =
                listOf(details, condition).filter(String::isNotEmpty).joinToString(" / ")
            for (tier in tiers) {
                val outputs = sieveOutputs(conditionDrops, tier, percent, chanceKey)
                if (outputs.isNotEmpty()) {
                    add(
                        Row(
                            listOf(inputs, listOf(ItemStack(mesh, 1, tier.metadata))),
                            outputs,
                            description,
                            layout = Layout.OUTPUT_GRID,
                        )
                    )
                }
            }
        }
    }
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

internal fun stackKey(stack: ItemStack) =
    ItemId.createNoCopy(stack.item, stack.itemDamage, stack.tagCompound) to stack.stackSize
