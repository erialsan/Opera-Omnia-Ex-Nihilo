package ooen.cribrum

import com.gtnewhorizon.gtnhlib.client.renderer.cel.api.util.ColorARGB
import com.gtnewhorizon.gtnhlib.util.ResourceUtil
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import java.awt.image.BufferedImage
import java.io.IOException
import javax.imageio.ImageIO
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.client.renderer.texture.TextureAtlasSprite
import net.minecraft.client.renderer.texture.TextureMap
import net.minecraft.client.resources.IResourceManager
import net.minecraft.creativetab.CreativeTabs
import net.minecraft.enchantment.Enchantment
import net.minecraft.entity.Entity
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.util.IIcon
import net.minecraft.util.ResourceLocation
import net.minecraft.world.World
import ooen.core.OoenAchievement
import ooen.core.OoenAchievements
import ooen.tool.TableEnchantableItem
import org.apache.logging.log4j.LogManager

private const val SIZE = 16
private const val MESH_BORDER_START = 2
private const val MESH_BORDER_END = SIZE - MESH_BORDER_START - 1
private val logger = LogManager.getLogger("ooen_cribrum")

internal class StringMesh : Item(), TableEnchantableItem {
    private lateinit var icons: List<IIcon>

    override val tableEnchantments: List<Enchantment>
        get() = MESH_ENCHANTMENTS

    override fun canApplyAtEnchantingTable(stack: ItemStack): Boolean =
        CribrumConfig.sieve.enableMeshEnchanting && stack.isItemEnchantable

    init {
        setUnlocalizedName("ooen.string_mesh")
        setTextureName("ooen_cribrum:string_mesh")
        setHasSubtypes(true)
    }

    override fun getUnlocalizedName(stack: ItemStack): String {
        val tier = MeshTier.fromMetadata(stack.itemDamage) ?: MeshTier.STRING
        return "item.ooen.${tier.key}"
    }

    override fun getItemEnchantability(stack: ItemStack): Int {
        if (!CribrumConfig.sieve.enableMeshEnchanting) return 0
        return MeshTier.fromMetadata(stack.itemDamage)
            ?.takeIf(MeshTier::isAvailable)
            ?.enchantability ?: 0
    }

    override fun isItemTool(stack: ItemStack): Boolean =
        stack.stackSize == 1 && getItemEnchantability(stack) > 0

    override fun onUpdate(
        stack: ItemStack,
        world: World,
        entity: Entity,
        slot: Int,
        isSelected: Boolean,
    ) {
        if (world.isRemote || !stack.isItemEnchanted) return
        if (entity is EntityPlayer && entity.ticksExisted % 20 == 0) {
            OoenAchievements.grant(entity, OoenAchievement.ENCHANTED_MESH)
        }
    }

    @SideOnly(Side.CLIENT)
    override fun getSubItems(
        item: Item,
        tab: CreativeTabs?,
        items: MutableList<ItemStack>,
    ) {
        for (tier in MeshTier.progression) {
            if (tier.isAvailable()) items.add(ItemStack(item, 1, tier.metadata))
        }
    }

    @SideOnly(Side.CLIENT)
    override fun registerIcons(register: IIconRegister) {
        icons = MeshTier.entries.map { registerMeshIcon(register, "minecraft:string", it) }
        itemIcon = icons.first()
    }

    @SideOnly(Side.CLIENT)
    override fun getIconFromDamage(metadata: Int): IIcon =
        MeshTier.fromMetadata(metadata)?.let { icons[it.ordinal] } ?: itemIcon
}

@SideOnly(Side.CLIENT)
internal fun registerMeshIcon(
    register: IIconRegister,
    fallback: String,
    tier: MeshTier,
): IIcon {
    if (register !is TextureMap) return register.registerIcon(fallback)
    val name = "ooen_cribrum:${tier.key}"
    return register.getTextureExtry(name)
        ?: MeshSprite(name, tier.color).also { register.setTextureEntry(name, it) }
}

@SideOnly(Side.CLIENT)
private class MeshSprite(
    name: String,
    private val tint: Int,
) : TextureAtlasSprite(name) {
    override fun hasCustomLoader(
        manager: IResourceManager,
        location: ResourceLocation,
    ): Boolean = true

    override fun load(
        manager: IResourceManager,
        location: ResourceLocation,
    ): Boolean {
        val woolTexture =
            ResourceUtil.getCompleteBlockTextureResourceLocation("minecraft:wool_colored_white")
        val wool =
            try {
                manager.getResource(woolTexture).inputStream.use { ImageIO.read(it) }
                    ?: throw IOException("Unsupported image format for $woolTexture")
            } catch (exception: IOException) {
                logger.warn(
                    "Using a solid-color mesh for {} because {} could not be read",
                    location,
                    woolTexture,
                    exception,
                )
                null
            }
        val icon = BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB)
        val tintRed = ColorARGB.unpackRed(tint)
        val tintGreen = ColorARGB.unpackGreen(tint)
        val tintBlue = ColorARGB.unpackBlue(tint)
        for (y in MESH_BORDER_START..MESH_BORDER_END) {
            for (x in MESH_BORDER_START..MESH_BORDER_END) {
                val onThread = (x - MESH_BORDER_START) % 3 == 0 || (y - MESH_BORDER_START) % 3 == 0
                if (x != MESH_BORDER_END && y != MESH_BORDER_END && !onThread) continue
                val color =
                    wool?.getRGB(x * wool.width / SIZE, y * wool.height / SIZE)
                        ?: 0xFFE5E0D5.toInt()
                val red = ColorARGB.unpackRed(color) * tintRed / 255
                val green = ColorARGB.unpackGreen(color) * tintGreen / 255
                val blue = ColorARGB.unpackBlue(color) * tintBlue / 255
                icon.setRGB(x, y, ColorARGB.pack(red, green, blue, ColorARGB.unpackAlpha(color)))
            }
        }
        loadSprite(arrayOf(icon), null, false)
        // Forge adds custom sprites to the atlas when the loader returns false.
        return false
    }
}
