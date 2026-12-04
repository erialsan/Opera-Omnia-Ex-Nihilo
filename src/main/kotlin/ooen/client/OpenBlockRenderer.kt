package ooen.client

import com.gtnewhorizon.gtnhlib.client.renderer.TessellatorManager
import com.gtnewhorizon.gtnhlib.client.renderer.cel.api.util.ColorARGB
import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler
import cpw.mods.fml.client.registry.RenderingRegistry
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.client.renderer.RenderBlocks
import net.minecraft.util.IIcon
import net.minecraft.world.IBlockAccess

private const val INNER_FACE_BRIGHTNESS = 0.6f
private const val CONTENTS_INSET = 0.001
private const val TRANSITION_MIDPOINT = 50

@SideOnly(Side.CLIENT)
internal class OpenBlockRenderer
private constructor(
    private val id: Int,
    private val parts: List<Part>,
    private val innerMin: Double,
    private val innerMax: Double,
    private val visibleContentsBottom: Double?,
    private val surfaceAt: (Block, IBlockAccess, Int, Int, Int, Int) -> Surface?,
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
            val surface = surfaceAt(block, world, x, y, z, metadata) ?: return true
            val height = surface.height
            val worldX = x.toDouble()
            val worldY = y.toDouble()
            val worldZ = z.toDouble()
            val tessellator = TessellatorManager.get()
            tessellator.setBrightness(block.getMixedBrightnessForBlock(world, x, y, z))
            val red = ColorARGB.unpackRed(surface.color) / 255f
            val green = ColorARGB.unpackGreen(surface.color) / 255f
            val blue = ColorARGB.unpackBlue(surface.color) / 255f
            tessellator.setColorOpaque_F(red, green, blue)
            if (visibleContentsBottom != null && block.renderBlockPass != 0) {
                // Inset the contents so their faces do not overlap the glass walls or floor.
                val min = innerMin + CONTENTS_INSET
                val max = innerMax - CONTENTS_INSET
                val bottom = minOf(visibleContentsBottom + CONTENTS_INSET, height)
                renderer.setRenderBounds(min, bottom, min, max, height, max)
                renderer.renderFaceYNeg(block, worldX, worldY, worldZ, surface.icon)
                renderer.renderFaceXNeg(block, worldX, worldY, worldZ, surface.icon)
                renderer.renderFaceXPos(block, worldX, worldY, worldZ, surface.icon)
                renderer.renderFaceZNeg(block, worldX, worldY, worldZ, surface.icon)
                renderer.renderFaceZPos(block, worldX, worldY, worldZ, surface.icon)
            } else {
                renderer.setRenderBounds(innerMin, height, innerMin, innerMax, height, innerMax)
            }
            renderer.renderFaceYPos(block, worldX, worldY, worldZ, surface.icon)
            if (surface.doubleSided) {
                tessellator.setColorOpaque_F(
                    red * INNER_FACE_BRIGHTNESS,
                    green * INNER_FACE_BRIGHTNESS,
                    blue * INNER_FACE_BRIGHTNESS,
                )
                renderer.renderFaceYNeg(
                    block,
                    worldX,
                    worldY,
                    worldZ,
                    surface.icon,
                )
            }
            return true
        } finally {
            renderer.renderAllFaces = renderAllFaces
            renderer.setRenderBoundsFromBlock(block)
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
    ) {
        companion object {
            fun transition(from: Surface, to: Surface, progress: Int): Surface {
                val percent = progress.coerceIn(0, 100)
                val surface = if (percent < TRANSITION_MIDPOINT) from else to
                val shade = kotlin.math.abs(percent - TRANSITION_MIDPOINT)
                val red = ColorARGB.unpackRed(surface.color) * shade / TRANSITION_MIDPOINT
                val green = ColorARGB.unpackGreen(surface.color) * shade / TRANSITION_MIDPOINT
                val blue = ColorARGB.unpackBlue(surface.color) * shade / TRANSITION_MIDPOINT
                return Surface(
                    surface.icon,
                    surface.height,
                    (red shl 16) or (green shl 8) or blue,
                    surface.doubleSided,
                )
            }
        }
    }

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
