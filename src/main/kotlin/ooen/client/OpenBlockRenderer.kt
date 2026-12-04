package ooen.client

import com.gtnewhorizon.gtnhlib.client.renderer.TessellatorManager
import com.gtnewhorizon.gtnhlib.client.renderer.cel.api.util.ColorARGB
import cpw.mods.fml.client.registry.ClientRegistry
import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler
import cpw.mods.fml.client.registry.RenderingRegistry
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.client.renderer.OpenGlHelper
import net.minecraft.client.renderer.RenderBlocks
import net.minecraft.client.renderer.texture.TextureMap
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer
import net.minecraft.tileentity.TileEntity
import net.minecraft.util.IIcon
import net.minecraft.world.IBlockAccess
import org.lwjgl.BufferUtils
import org.lwjgl.opengl.EXTBlendColor.GL_CONSTANT_ALPHA_EXT
import org.lwjgl.opengl.EXTBlendColor.GL_ONE_MINUS_CONSTANT_ALPHA_EXT
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL14

private const val INNER_FACE_BRIGHTNESS = 0.6f
private const val CONTENTS_INSET = 0.001

@SideOnly(Side.CLIENT)
internal class OpenBlockRenderer
private constructor(
    private val id: Int,
    private val parts: List<Part>,
    private val innerMin: Double,
    private val innerMax: Double,
    private val visibleContentsBottom: Double?,
    private val surfaceAt: ((Block, IBlockAccess, Int, Int, Int, Int) -> Surface?)? = null,
) : ISimpleBlockRenderingHandler {
    override fun getRenderId(): Int = id

    override fun shouldRender3DInInventory(modelId: Int): Boolean = true

    override fun renderWorldBlock(
        world: IBlockAccess,
        x: Int,
        y: Int,
        z: Int,
        block: Block,
        modelId: Int,
        renderer: RenderBlocks,
    ): Boolean {
        val renderAllFaces = renderer.renderAllFaces
        renderer.renderAllFaces = true
        try {
            for (part in parts) {
                part.applyTo(renderer)
                renderer.renderStandardBlock(block, x, y, z)
            }
            val metadata = world.getBlockMetadata(x, y, z)
            val surface = surfaceAt?.invoke(block, world, x, y, z, metadata) ?: return true
            TessellatorManager.get().setBrightness(block.getMixedBrightnessForBlock(world, x, y, z))
            drawSurface(renderer, block, x.toDouble(), y.toDouble(), z.toDouble(), surface)
            return true
        } finally {
            renderer.renderAllFaces = renderAllFaces
            renderer.setRenderBoundsFromBlock(block)
        }
    }

    @Suppress("LongParameterList") // RenderBlocks takes a block and three origin coordinates.
    private fun drawSurface(
        renderer: RenderBlocks,
        block: Block,
        x: Double,
        y: Double,
        z: Double,
        surface: Surface,
        opacity: Float = 1f,
    ) {
        val height = surface.height
        val tessellator = TessellatorManager.get()
        val red = ColorARGB.unpackRed(surface.color) / 255f
        val green = ColorARGB.unpackGreen(surface.color) / 255f
        val blue = ColorARGB.unpackBlue(surface.color) / 255f
        tessellator.setColorRGBA_F(red, green, blue, opacity)
        if (visibleContentsBottom != null && block.renderBlockPass != 0) {
            // Inset the contents so their faces do not overlap the glass walls or floor.
            val min = innerMin + CONTENTS_INSET
            val max = innerMax - CONTENTS_INSET
            val bottom = minOf(visibleContentsBottom + CONTENTS_INSET, height)
            renderer.setRenderBounds(min, bottom, min, max, height, max)
            renderer.renderFaceYNeg(block, x, y, z, surface.icon)
            renderer.renderFaceXNeg(block, x, y, z, surface.icon)
            renderer.renderFaceXPos(block, x, y, z, surface.icon)
            renderer.renderFaceZNeg(block, x, y, z, surface.icon)
            renderer.renderFaceZPos(block, x, y, z, surface.icon)
        } else {
            renderer.setRenderBounds(innerMin, height, innerMin, innerMax, height, innerMax)
        }
        renderer.renderFaceYPos(block, x, y, z, surface.icon)
        if (surface.doubleSided) {
            tessellator.setColorRGBA_F(
                red * INNER_FACE_BRIGHTNESS,
                green * INNER_FACE_BRIGHTNESS,
                blue * INNER_FACE_BRIGHTNESS,
                opacity,
            )
            renderer.renderFaceYNeg(block, x, y, z, surface.icon)
        }
    }

    private inner class ContentsRenderer<T : TileEntity>(
        private val tileClass: Class<T>,
        private val surfaceFor: (T) -> Surface?,
    ) : TileEntitySpecialRenderer() {
        private val renderer = RenderBlocks()
        // LWJGL 2 requires space for a 4×4 matrix even when reading the four blend channels.
        private val blendColor = BufferUtils.createFloatBuffer(16)

        override fun renderTileEntityAt(
            tile: TileEntity,
            x: Double,
            y: Double,
            z: Double,
            ticks: Float,
        ) {
            val surface = surfaceFor(tileClass.cast(tile)) ?: return
            val world = tile.worldObj
            val block = tile.blockType
            val brightness =
                block.getMixedBrightnessForBlock(world, tile.xCoord, tile.yCoord, tile.zCoord)
            bindTexture(TextureMap.locationBlocksTexture)
            drawContents(block, x, y, z, surface, brightness)
        }

        @Suppress("LongParameterList") // The shell and contents share block-relative geometry.
        private fun drawContents(
            block: Block,
            x: Double,
            y: Double,
            z: Double,
            surface: Surface,
            brightness: Int,
        ) {
            val lighting = GL11.glIsEnabled(GL11.GL_LIGHTING)
            val alphaTest = GL11.glIsEnabled(GL11.GL_ALPHA_TEST)
            val blending = GL11.glIsEnabled(GL11.GL_BLEND)
            val depthFunction = GL11.glGetInteger(GL11.GL_DEPTH_FUNC)
            val srcRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB)
            val dstRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB)
            val srcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA)
            val dstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA)
            val tessellator = TessellatorManager.get()
            val translucent = block.renderBlockPass != 0
            val useConstantAlpha = !translucent && surface.blend != null
            if (useConstantAlpha) GL11.glGetFloat(GL14.GL_BLEND_COLOR, blendColor)

            fun draw(layer: Surface, opacity: Float) {
                tessellator.startDrawingQuads()
                tessellator.setBrightness(brightness)
                drawSurface(renderer, block, x, y, z, layer, opacity)
                tessellator.draw()
            }

            try {
                GL11.glDisable(GL11.GL_LIGHTING)
                GL11.glEnable(GL11.GL_ALPHA_TEST)
                setEnabled(GL11.GL_BLEND, translucent)
                OpenGlHelper.glBlendFunc(
                    GL11.GL_SRC_ALPHA,
                    GL11.GL_ONE_MINUS_SRC_ALPHA,
                    GL11.GL_ONE,
                    GL11.GL_ZERO,
                )
                draw(surface, 1f)
                surface.blend?.let {
                    // Source-over gives the base a (1 - opacity) share of the displayed color.
                    GL11.glEnable(GL11.GL_BLEND)
                    GL11.glDepthFunc(GL11.GL_LEQUAL)
                    if (useConstantAlpha) {
                        // Opaque containers use the sprite alpha only for texture cutouts.
                        GL14.glBlendColor(0f, 0f, 0f, it.opacity)
                        OpenGlHelper.glBlendFunc(
                            GL_CONSTANT_ALPHA_EXT,
                            GL_ONE_MINUS_CONSTANT_ALPHA_EXT,
                            GL11.GL_ONE,
                            GL11.GL_ZERO,
                        )
                        draw(it.target, 1f)
                    } else {
                        GL11.glDisable(GL11.GL_ALPHA_TEST)
                        draw(it.target, it.opacity)
                    }
                }
            } finally {
                if (useConstantAlpha) {
                    GL14.glBlendColor(blendColor[0], blendColor[1], blendColor[2], blendColor[3])
                }
                GL11.glDepthFunc(depthFunction)
                OpenGlHelper.glBlendFunc(srcRgb, dstRgb, srcAlpha, dstAlpha)
                setEnabled(GL11.GL_BLEND, blending)
                setEnabled(GL11.GL_ALPHA_TEST, alphaTest)
                setEnabled(GL11.GL_LIGHTING, lighting)
            }
        }

        private fun setEnabled(capability: Int, enabled: Boolean) {
            if (enabled) GL11.glEnable(capability) else GL11.glDisable(capability)
        }
    }

    override fun renderInventoryBlock(
        block: Block,
        metadata: Int,
        modelId: Int,
        renderer: RenderBlocks,
    ) {
        val wood = block.getIcon(0, metadata)
        val tessellator = TessellatorManager.get()
        val origin = -0.5
        tessellator.startDrawingQuads()
        for (part in parts) {
            part.applyTo(renderer)
            tessellator.setNormal(0f, -1f, 0f)
            renderer.renderFaceYNeg(block, origin, origin, origin, wood)
            tessellator.setNormal(0f, 1f, 0f)
            renderer.renderFaceYPos(block, origin, origin, origin, wood)
            tessellator.setNormal(0f, 0f, -1f)
            renderer.renderFaceZNeg(block, origin, origin, origin, wood)
            tessellator.setNormal(0f, 0f, 1f)
            renderer.renderFaceZPos(block, origin, origin, origin, wood)
            tessellator.setNormal(-1f, 0f, 0f)
            renderer.renderFaceXNeg(block, origin, origin, origin, wood)
            tessellator.setNormal(1f, 0f, 0f)
            renderer.renderFaceXPos(block, origin, origin, origin, wood)
        }
        tessellator.draw()
        renderer.setRenderBoundsFromBlock(block)
    }

    companion object {
        fun <T : TileEntity> registerContents(
            parts: List<Part>,
            innerBounds: ClosedFloatingPointRange<Double>,
            tileClass: Class<T>,
            visibleContentsBottom: Double? = null,
            surfaceFor: (T) -> Surface?,
        ): Int {
            val id = RenderingRegistry.getNextAvailableRenderId()
            val renderer =
                OpenBlockRenderer(
                    id,
                    parts,
                    innerBounds.start,
                    innerBounds.endInclusive,
                    visibleContentsBottom,
                )
            RenderingRegistry.registerBlockHandler(renderer)
            ClientRegistry.bindTileEntitySpecialRenderer(
                tileClass,
                renderer.ContentsRenderer(tileClass, surfaceFor),
            )
            return id
        }

        fun register(
            parts: List<Part>,
            innerMin: Double,
            innerMax: Double,
            visibleContentsBottom: Double? = null,
            surfaceAt: (Block, IBlockAccess, Int, Int, Int, Int) -> Surface?,
        ): Int {
            val id = RenderingRegistry.getNextAvailableRenderId()
            RenderingRegistry.registerBlockHandler(
                OpenBlockRenderer(id, parts, innerMin, innerMax, visibleContentsBottom, surfaceAt)
            )
            return id
        }
    }

    class Surface(
        val icon: IIcon,
        val height: Double,
        val color: Int = 0xFFFFFF,
        val doubleSided: Boolean = false,
        val blend: Blend? = null,
    ) {
        companion object {
            fun transition(from: Surface, to: Surface, progress: Int): Surface =
                when {
                    progress <= 0 -> from
                    progress >= 100 -> to
                    else ->
                        Surface(
                            from.icon,
                            from.height,
                            from.color,
                            from.doubleSided,
                            Blend(to, progress / 100f),
                        )
                }
        }
    }

    class Blend(val target: Surface, val opacity: Float)

    class Part(
        private val minX: Double,
        private val minY: Double,
        private val minZ: Double,
        private val maxX: Double,
        private val maxY: Double,
        private val maxZ: Double,
    ) {
        fun applyTo(renderer: RenderBlocks) {
            renderer.setRenderBounds(minX, minY, minZ, maxX, maxY, maxZ)
        }
    }
}
