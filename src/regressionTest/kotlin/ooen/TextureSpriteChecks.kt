package ooen

import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import javax.imageio.ImageIO
import net.minecraft.client.renderer.texture.TextureAtlasSprite
import net.minecraft.client.renderer.texture.TextureMap
import net.minecraft.client.resources.IResource
import net.minecraft.client.resources.IResourceManager
import net.minecraft.client.resources.SimpleResource
import net.minecraft.client.resources.data.AnimationMetadataSection
import net.minecraft.client.resources.data.AnimationMetadataSectionSerializer
import net.minecraft.client.resources.data.IMetadataSerializer
import net.minecraft.util.ResourceLocation
import ooen.cribrum.MeshTier
import ooen.cribrum.registerMeshIcon
import ooen.transmutatio.registerWitchWaterBucketIcon

internal fun checkTextureSprites() {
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
}

private fun png(height: Int, color: Int): ByteArray {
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
            "textures/items/bucket_empty.png" ->
                SimpleResource(location, bucket.inputStream(), null, serializer)
            "textures/items/witch_water_bucket_fill.png" ->
                SimpleResource(location, fill.inputStream(), metadata.byteInputStream(), serializer)
            else -> throw FileNotFoundException(location.toString())
        }
    }
}

private fun textureResources(load: (ResourceLocation) -> IResource): IResourceManager =
    object : IResourceManager {
        override fun getResourceDomains(): Set<String> = setOf("minecraft", "ooen_transmutatio")

        override fun getResource(location: ResourceLocation): IResource = load(location)

        override fun getAllResources(location: ResourceLocation): List<IResource> =
            listOf(load(location))
    }
