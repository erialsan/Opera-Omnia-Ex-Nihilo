package ooen.nexus

import cpw.mods.fml.common.registry.GameRegistry
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import forestry.api.apiculture.BeeManager
import forestry.api.apiculture.EnumBeeType
import java.util.Random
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
import ooen.BundledJson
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

private fun registerBeeDrops() {
    val root = BeeManager.beeRoot ?: return
    for (element in BundledJson.readArray("/ooen/nexus/forestry_sieve.json")) {
        val row = element.asJsonObject
        val template = root.getTemplate(row.get("species").asString) ?: continue
        val inputs =
            row.get("inputOre")?.asString?.let { name ->
                OreDictionary.getOres(name, false)
                    .flatMap { stack ->
                        val block = Block.getBlockFromItem(stack.item)
                        if (block === Blocks.air) return@flatMap emptyList()
                        val metadata =
                            when {
                                stack.itemDamage != OreDictionary.WILDCARD_VALUE ->
                                    listOf(stack.itemDamage)
                                block === Blocks.leaves -> (0..3).toList()
                                block === Blocks.leaves2 -> (0..1).toList()
                                else -> listOf(OreDictionary.WILDCARD_VALUE)
                            }
                        metadata.map { SieveRecipes.Input(block, it) }
                    }
                    .distinct()
            }
                ?: run {
                    val block = Block.getBlockFromName(row.get("input").asString) ?: continue
                    listOf(SieveRecipes.Input(block, row.get("inputMetadata")?.asInt ?: 0))
                }
        val drops =
            listOf(
                    Triple(EnumBeeType.DRONE, false, "drone"),
                    Triple(EnumBeeType.PRINCESS, false, "ignoble"),
                    Triple(EnumBeeType.PRINCESS, true, "pristine"),
                )
                .mapNotNull { (type, natural, key) ->
                    val bee = root.templateAsIndividual(template).apply { setIsNatural(natural) }
                    val stack = root.getMemberStack(bee, type.ordinal) ?: return@mapNotNull null
                    val chance = row.getAsJsonObject(key)
                    val minimum = MeshTier.valueOf(chance.get("minimumMesh").asString)
                    val chances =
                        MeshTier.progression
                            .dropWhile { it != minimum }
                            .associateWith { chance.get("percent").asDouble }
                    SieveRecipes.Drop(listOf(stack), chances)
                }
        for (input in inputs) SieveRecipes.addDrops(input, drops)
    }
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
    override fun getIcon(side: Int, metadata: Int): IIcon = if (side < 2) endIcon else blockIcon
}

private class ScentedHive(private val naturalHive: Block) : Hive("scented_hive") {
    private class Neighbor(val blocks: Set<Block>, val metadata: Int?, val oreId: Int?) {
        fun matches(block: Block, meta: Int): Boolean {
            if (block in blocks && (metadata == null || meta == metadata)) return true
            if (oreId == null || Item.getItemFromBlock(block) == null) return false
            return oreId in OreDictionary.getOreIDs(ItemStack(block, 1, meta))
        }
    }

    private class Outcome(val metadata: Int, val dimension: Int, val neighbors: List<Neighbor>)

    private val outcomes =
        BundledJson.readArray("/ooen/nexus/forestry_hives.json").map { element ->
            val row = element.asJsonObject
            val neighbors =
                row.getAsJsonArray("adjacent").map { entry ->
                    val match = entry.asJsonObject
                    Neighbor(
                        match
                            .getAsJsonArray("blocks")
                            ?.map { requireNotNull(Block.getBlockFromName(it.asString)) }
                            .orEmpty()
                            .toSet(),
                        match.get("metadata")?.asInt,
                        match.get("ore")?.asString?.let(OreDictionary::getOreID),
                    )
                }
            Outcome(row.get("hiveMetadata").asInt, row.get("dimension").asInt, neighbors)
        }

    init {
        setTickRandomly(true)
    }

    override fun updateTick(world: World, x: Int, y: Int, z: Int, random: Random) {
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
