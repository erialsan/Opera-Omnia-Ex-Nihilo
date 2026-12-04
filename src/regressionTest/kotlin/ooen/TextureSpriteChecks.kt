package ooen

import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import javax.imageio.ImageIO
import kotlin.math.abs
import net.minecraft.client.renderer.texture.TextureAtlasSprite
import net.minecraft.client.renderer.texture.TextureMap
import net.minecraft.client.resources.IResource
import net.minecraft.client.resources.IResourceManager
import net.minecraft.client.resources.SimpleResource
import net.minecraft.client.resources.data.AnimationMetadataSection
import net.minecraft.client.resources.data.AnimationMetadataSectionSerializer
import net.minecraft.client.resources.data.IMetadataSerializer
import net.minecraft.item.ItemStack
import net.minecraft.util.IIcon
import net.minecraft.util.ResourceLocation
import ooen.client.OpenBlockRenderer.Surface
import ooen.cribrum.MeshTier
import ooen.cribrum.registerMeshIcon
import ooen.materia.MateriaOreBlockItem
import ooen.materia.MateriaOreItems
import ooen.materia.OreBlock
import ooen.materia.OreFragment
import ooen.transmutatio.registerWitchWaterBucketIcon

internal fun checkTextureSprites() {
    checkSurfaceTransition()
    val atlas = TextureMap(1, "textures/items")
    val name = "ooen_transmutatio:witch_water_bucket"
    val location = ResourceLocation(name)
    val sprite = registerWitchWaterBucketIcon(atlas, name) as TextureAtlasSprite
    val bucket = png(16, 0xff444444.toInt())
    val fill = png(16 * 4, 0xffdd8822.toInt())

    for (metadata in
        listOf("{", """{"animation":{"frames":[4]}}""", """{"animation":{"frames":[-1]}}""")) {
        check(sprite.load(bucketResources(bucket, fill, metadata), location)) {
            "Invalid animation must use the atlas missing texture: $metadata"
        }
        check(sprite.frameCount == 0)
    }
    check(sprite.load(bucketResources(bucket, byteArrayOf(), "{}"), location)) {
        "An undecodable image must use the atlas missing texture"
    }
    val invalidFill = png(17, 0xffdd8822.toInt())
    check(sprite.load(bucketResources(bucket, invalidFill, "{}"), location)) {
        "An invalid image size must use the atlas missing texture"
    }

    val sparseAnimation = """{"animation":{"frames":[3,1]}}"""
    check(!sprite.load(bucketResources(bucket, fill, sparseAnimation), location))
    check(sprite.hasAnimationMetadata() && sprite.frameCount == 4)
    val firstFrame = sprite.getFrameTextureData(3).first()
    check(sprite.getFrameTextureData(0).first().contentEquals(firstFrame))
    check(sprite.getFrameTextureData(2).first().contentEquals(firstFrame))
    check(!sprite.getFrameTextureData(1).first().contentEquals(firstFrame))

    val mesh = registerMeshIcon(atlas, "minecraft:string", MeshTier.STRING) as TextureAtlasSprite
    check(
        !mesh.load(
            textureResources { throw FileNotFoundException(it.toString()) },
            ResourceLocation(mesh.iconName),
        )
    )
    check(mesh.iconWidth == 16 && mesh.iconHeight == 16 && mesh.frameCount == 1)
    checkOreSprites()
}

private fun checkSurfaceTransition() {
    val atlas = TextureMap(1, "textures/items")
    val leaves = Surface(atlas.registerIcon("minecraft:leaves_oak"), 0.5, 0x406080)
    val dirt = Surface(atlas.registerIcon("minecraft:dirt"), 0.5)

    val early = Surface.transition(leaves, dirt, 25)
    val midpoint = Surface.transition(leaves, dirt, 50)
    val late = Surface.transition(leaves, dirt, 75)
    check(early.icon === leaves.icon && early.color == 0x203040)
    check(midpoint.icon === dirt.icon && midpoint.color == 0)
    check(late.icon === dirt.icon && late.color == 0x7f7f7f)
    check(Surface.transition(leaves, dirt, 0).color == leaves.color)
    check(Surface.transition(leaves, dirt, 100).color == dirt.color)
}

private fun checkOreSprites() {
    val tint = 0xCF6832
    // A block atlas constructor needs a running Minecraft client.
    val atlas = TextureMap(1, "textures/items")
    // Use a name the atlas has not already loaded from the item registry.
    val metal = "TextureFixture"
    val ore = OreBlock(metal, tint)
    val itemBlock = MateriaOreBlockItem(ore)
    ore.registerBlockIcons(atlas)

    for ((metadata, forms) in MateriaOreItems.forms.withIndex()) {
        val (small, full) = forms
        val fragment = OreFragment(metal, small, tint)
        fragment.registerIcons(atlas)
        checkOreSprite(fragment.getIconFromDamage(0), "items/${small.texture}", tint)
        val blockIcon = ore.getIcon(0, metadata)
        checkOreSprite(blockIcon, "blocks/${full.texture}", tint)
        check(itemBlock.getIconFromDamage(metadata) === blockIcon)
        check(ore.getRenderColor(metadata) == 0xFFFFFF)
        check(fragment.getColorFromItemStack(ItemStack(fragment), 0) == 0xFFFFFF)
    }
    check(ore.getIcon(0, -1) === ore.getIcon(0, 0))
}

private fun checkOreSprite(
    icon: IIcon,
    path: String,
    tint: Int,
) {
    val sprite = icon as TextureAtlasSprite
    val resources = textureResources { location ->
        val pathInJar = "/assets/${location.resourceDomain}/${location.resourcePath}"
        val stream =
            checkNotNull(OreBlock::class.java.getResourceAsStream(pathInJar)) {
                "Missing ore sprite resource: $location"
            }
        SimpleResource(location, stream, null, IMetadataSerializer())
    }
    check(!sprite.load(resources, ResourceLocation(sprite.iconName)))
    check(sprite.frameCount == 1)
    val pixels = sprite.getFrameTextureData(0).first()

    fun readLayer(suffix: String): IntArray {
        val location = ResourceLocation("ooen_materia", "textures/$path$suffix.png")
        return resources.getResource(location).inputStream.use { stream ->
            val image = ImageIO.read(stream)
            check(image.width == sprite.iconWidth && image.height == sprite.iconHeight)
            image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
        }
    }
    val base = readLayer("")
    val template = readLayer("_template")
    check(pixels.indices.any { template[it] ushr 24 > 0 && pixels[it] != base[it] })
    for (index in pixels.indices) {
        if (base[index] ushr 24 != 255) continue
        val alpha = template[index] ushr 24
        if (alpha == 0) {
            check(pixels[index] == base[index]) { "Base pixel was recolored: $path" }
            continue
        }
        check(pixels[index] ushr 24 == 255)
        for (shift in 0..16 step 8) {
            val background = (base[index] ushr shift) and 255
            val foreground = (tint ushr shift) and 255
            val actual = (pixels[index] ushr shift) and 255
            val expected = (background * (255 - alpha) + foreground * alpha) / 255
            check(abs(actual - expected) <= 1) { "Incorrect overlay tint: $path" }
        }
    }
}

private fun png(
    height: Int,
    color: Int,
): ByteArray {
    val image = BufferedImage(16, height, BufferedImage.TYPE_INT_ARGB)
    image.setRGB(0, height - 1, color)
    return ByteArrayOutputStream().apply { check(ImageIO.write(image, "png", this)) }.toByteArray()
}

private fun bucketResources(
    bucket: ByteArray,
    fill: ByteArray,
    metadata: String,
): IResourceManager {
    val serializer =
        IMetadataSerializer().apply {
            registerMetadataSectionType(
                AnimationMetadataSectionSerializer(),
                AnimationMetadataSection::class.java,
            )
        }
    return textureResources { location ->
        when (location.resourcePath) {
            "textures/items/bucket_empty.png" -> {
                SimpleResource(location, bucket.inputStream(), null, serializer)
            }

            "textures/items/witch_water_bucket_fill.png" -> {
                SimpleResource(location, fill.inputStream(), metadata.byteInputStream(), serializer)
            }

            else -> {
                throw FileNotFoundException(location.toString())
            }
        }
    }
}

private fun textureResources(load: (ResourceLocation) -> IResource): IResourceManager =
    object : IResourceManager {
        override fun getResourceDomains(): Set<String> =
            setOf("minecraft", "ooen_materia", "ooen_transmutatio")

        override fun getResource(location: ResourceLocation): IResource = load(location)

        override fun getAllResources(location: ResourceLocation): List<IResource> =
            listOf(load(location))
    }
