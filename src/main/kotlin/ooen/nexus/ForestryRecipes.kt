package ooen.nexus

import com.google.gson.stream.JsonReader
import cpw.mods.fml.common.registry.GameRegistry
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import forestry.api.apiculture.BeeManager
import forestry.api.apiculture.EnumBeeType
import java.util.*
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.util.IIcon
import net.minecraft.world.World
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.oredict.OreDictionary
import ooen.core.data.DataDirectory
import ooen.core.data.StreamingJson
import ooen.core.data.StreamingJson.nextDoubleFinite
import ooen.core.data.StreamingJson.nextIntExact
import ooen.core.data.StreamingJson.nextStringList
import ooen.cribrum.MeshTier
import ooen.cribrum.SieveRecipes
import ooen.fundamentum.Fundamentum

private const val FORESTRY = "Forestry"

internal fun registerForestryRecipes() {
    val naturalHive = GameRegistry.findBlock(FORESTRY, "beehives") ?: return
    val artificial = Hive("artificial_hive")
    val scented = ScentedHive(naturalHive)
    GameRegistry.registerBlock(artificial, "artificial_hive")
    GameRegistry.registerBlock(scented, "scented_hive")
    GameRegistry.addShapedRecipe(
        ItemStack(artificial),
        "SSS",
        "SHS",
        "SSS",
        'S',
        Items.string,
        'H',
        Blocks.hay_block,
    )
    registerBeeDrops()
}

private data class BeeChance(
    val minimum: MeshTier,
    val percent: Double,
)

private class BeeSieveRow {
    var species: String? = null
    var input: String? = null
    var inputOre: String? = null
    var inputMetadata = 0
    val chances = hashMapOf<String, BeeChance>()

    fun read(reader: JsonReader) {
        while (reader.hasNext()) {
            when (val name = reader.nextName()) {
                "species" -> species = reader.nextString()
                "input" -> input = reader.nextString()
                "inputOre" -> inputOre = reader.nextString()
                "inputMetadata" -> inputMetadata = reader.nextIntExact()
                "drone",
                "ignoble",
                "pristine" -> chances[name] = readBeeChance(reader)
                else -> reader.skipValue()
            }
        }
    }
}

private fun readBeeChance(reader: JsonReader): BeeChance {
    var minimum: MeshTier? = null
    var percent = 0.0
    reader.beginObject()
    while (reader.hasNext()) {
        when (reader.nextName()) {
            "minimumMesh" -> minimum = MeshTier.valueOf(reader.nextString())
            "percent" -> percent = reader.nextDoubleFinite()
            else -> reader.skipValue()
        }
    }
    reader.endObject()
    return BeeChance(requireNotNull(minimum), percent)
}

private fun registerBeeDrops() {
    val root = BeeManager.beeRoot ?: return
    StreamingJson.forEachObjectInArray(
        DataDirectory.bundledResource("/ooen/nexus/forestry_sieve.json"),
        strictOverride = true,
    ) { _, reader ->
        val row = BeeSieveRow().also { it.read(reader) }
        val template = root.getTemplate(requireNotNull(row.species)) ?: return@forEachObjectInArray
        val inputs = beeSieveInputs(row) ?: return@forEachObjectInArray
        val drops =
            listOf(
                    Triple(EnumBeeType.DRONE, false, "drone"),
                    Triple(EnumBeeType.PRINCESS, false, "ignoble"),
                    Triple(EnumBeeType.PRINCESS, true, "pristine"),
                )
                .mapNotNull { (type, natural, key) ->
                    val bee = root.templateAsIndividual(template).apply { setIsNatural(natural) }
                    val stack = root.getMemberStack(bee, type.ordinal) ?: return@mapNotNull null
                    val chance = requireNotNull(row.chances[key])
                    SieveRecipes.Drop(listOf(stack), chance.minimum, chance.percent)
                }
        for (input in inputs) SieveRecipes.addDrops(input, drops)
    }
}

private fun beeSieveInputs(row: BeeSieveRow): List<SieveRecipes.Input>? {
    val ore = row.inputOre
    return if (ore != null) {
        OreDictionary.getOres(ore, false).flatMap(::beeSieveOreInputs).distinct()
    } else {
        val block = Block.getBlockFromName(requireNotNull(row.input)) ?: return null
        listOf(SieveRecipes.Input(block, row.inputMetadata))
    }
}

private fun beeSieveOreInputs(stack: ItemStack): List<SieveRecipes.Input> {
    val block = Block.getBlockFromItem(stack.item)
    if (block === Blocks.air) return emptyList()
    val variants =
        when {
            stack.itemDamage != OreDictionary.WILDCARD_VALUE -> listOf(stack.itemDamage)
            block === Blocks.leaves -> (0..3).toList()
            block === Blocks.leaves2 -> (0..1).toList()
            else -> listOf(OreDictionary.WILDCARD_VALUE)
        }
    return variants.map { SieveRecipes.Input(block, it) }
}

private open class Hive(private val id: String) : Block(Material.grass) {
    private lateinit var endIcon: IIcon

    init {
        setBlockName("ooen.$id")
        setBlockTextureName("ooen_nexus:$id")
        setCreativeTab(Fundamentum.creativeTab)
        setHardness(0.5f)
        setStepSound(soundTypeGrass)
    }

    @SideOnly(Side.CLIENT)
    override fun registerBlockIcons(register: IIconRegister) {
        super.registerBlockIcons(register)
        endIcon = register.registerIcon("ooen_nexus:${id}_end")
    }

    @SideOnly(Side.CLIENT)
    override fun getIcon(
        side: Int,
        metadata: Int,
    ): IIcon = if (side < 2) endIcon else blockIcon
}

private class ScentedHive(private val naturalHive: Block) : Hive("scented_hive") {
    private class Neighbor(
        val blocks: Set<Block>,
        val metadata: Int?,
        val oreId: Int?,
    ) {
        fun matches(
            block: Block,
            meta: Int,
        ): Boolean {
            if (block in blocks && (metadata == null || meta == metadata)) return true
            if (oreId == null || Item.getItemFromBlock(block) == null) return false
            return oreId in OreDictionary.getOreIDs(ItemStack(block, 1, meta))
        }
    }

    private class Outcome(
        val metadata: Int,
        val dimension: Int,
        val neighbors: List<Neighbor>,
    )

    private val outcomes: List<Outcome> = buildList {
        StreamingJson.forEachObjectInArray(
            DataDirectory.bundledResource("/ooen/nexus/forestry_hives.json"),
            strictOverride = true,
        ) { _, reader ->
            var hiveMetadata = 0
            var dimension = 0
            val neighbors = mutableListOf<Neighbor>()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "hiveMetadata" -> hiveMetadata = reader.nextIntExact()
                    "dimension" -> dimension = reader.nextIntExact()
                    "adjacent" -> readHiveNeighbors(reader, neighbors)
                    else -> reader.skipValue()
                }
            }
            add(Outcome(hiveMetadata, dimension, neighbors))
        }
    }

    private fun readHiveNeighbors(
        reader: JsonReader,
        target: MutableList<Neighbor>,
    ) {
        reader.beginArray()
        while (reader.hasNext()) {
            var blockNames = emptyList<String>()
            var metadata: Int? = null
            var ore: String? = null
            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "blocks" -> blockNames = reader.nextStringList()
                    "metadata" -> metadata = reader.nextIntExact()
                    "ore" -> ore = reader.nextString()
                    else -> reader.skipValue()
                }
            }
            reader.endObject()
            target.add(
                Neighbor(
                    blockNames.map { requireNotNull(Block.getBlockFromName(it)) }.toSet(),
                    metadata,
                    ore?.let(OreDictionary::getOreID),
                )
            )
        }
        reader.endArray()
    }

    init {
        setTickRandomly(true)
    }

    override fun updateTick(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        random: Random,
    ) {
        if (world.isRemote) return
        val adjacent =
            ForgeDirection.VALID_DIRECTIONS.mapNotNull { side ->
                val nx = x + side.offsetX
                val ny = y + side.offsetY
                val nz = z + side.offsetZ
                if (!world.blockExists(nx, ny, nz)) return@mapNotNull null
                val block = world.getBlock(nx, ny, nz)
                val meta = world.getBlockMetadata(nx, ny, nz)
                block to if (block === Blocks.log) meta and 3 else meta
            }
        val matches = outcomes.filter { outcome ->
            outcome.dimension == world.provider.dimensionId &&
                outcome.neighbors.all { requirement ->
                    adjacent.any { (block, meta) -> requirement.matches(block, meta) }
                }
        }
        if (matches.isEmpty()) return
        world.setBlock(x, y, z, naturalHive, matches[random.nextInt(matches.size)].metadata, 3)
    }
}
