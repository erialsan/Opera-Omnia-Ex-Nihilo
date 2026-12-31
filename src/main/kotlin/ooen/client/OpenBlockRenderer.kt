package ooen.client

import com.gtnewhorizon.gtnhlib.client.model.loading.ModelRegistry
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
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.ItemStack
import net.minecraft.tileentity.TileEntity
import net.minecraft.util.AxisAlignedBB
import net.minecraft.util.IIcon
import net.minecraft.world.IBlockAccess
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import ooen.vessel.WITCH_WATER_NAME
import org.lwjgl.opengl.EXTBlendColor.GL_CONSTANT_ALPHA_EXT
import org.lwjgl.opengl.EXTBlendColor.GL_ONE_MINUS_CONSTANT_ALPHA_EXT
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL14

private const val INNER_FACE_BRIGHTNESS = 0.6f
private const val CONTENTS_INSET = 0.001

@SideOnly(Side.CLIENT)
internal object OpenBlockRenderer {
    fun registerModels(modid: String) {
        ModelRegistry.registerModid(modid)
    }

    fun <T : TileEntity> registerContents(
        innerBounds: ClosedFloatingPointRange<Double>,
        tileClass: Class<T>,
        visibleContentsBottom: Double? = null,
        surfaceFor: (T) -> Surface?,
    ) {
        ClientRegistry.bindTileEntitySpecialRenderer(
            tileClass,
            ContentsRenderer(
                innerBounds.start,
                innerBounds.endInclusive,
                visibleContentsBottom,
                tileClass,
                surfaceFor,
            ),
        )
    }

    fun registerShellFallback(parts: List<AxisAlignedBB>): Int {
        val id = RenderingRegistry.getNextAvailableRenderId()
        RenderingRegistry.registerBlockHandler(ShellFallbackRenderer(id, parts))
        return id
    }

    fun productSurface(
        product: ItemStack,
        height: Double,
    ): Surface {
        val block =
            if (product.item == Items.quartz) {
                Blocks.quartz_block
            } else {
                Block.getBlockFromItem(product.item)
            }
        return Surface(
            block.getIcon(1, product.itemDamage) ?: Blocks.stone.getIcon(1, 0),
            height,
            block.getRenderColor(product.itemDamage),
        )
    }

    fun fluidSurface(
        fluid: Fluid,
        height: Double,
        brewingProgress: Int? = null,
        amount: Int = 1,
    ): Surface? =
        when (fluid.name) {
            WITCH_WATER_NAME -> {
                Surface(witchWaterIcon(), height)
            }

            "water" -> {
                brewingProgress?.let { brewingSurface(it, height) }
                    ?: Surface(Blocks.water.getIcon(1, 0), height)
            }

            "lava" -> {
                Surface(Blocks.lava.getIcon(1, 0), height)
            }

            else -> {
                val stack = FluidStack(fluid, amount.coerceAtLeast(1))
                val icon = fluid.getIcon(stack) ?: fluid.stillIcon ?: fluid.block?.getIcon(1, 0)
                icon?.let { Surface(it, height, fluid.getColor(stack)) }
            }
        }

    fun brewingSurface(
        progress: Int,
        height: Double,
    ): Surface =
        Surface.transition(
            Surface(Blocks.water.getIcon(1, 0), height),
            Surface(witchWaterIcon(), height),
            progress,
        )

    private fun witchWaterIcon(): IIcon =
        FluidRegistry.getFluid(WITCH_WATER_NAME)?.stillIcon ?: Blocks.water.getIcon(1, 0)

    private class ContentsRenderer<T : TileEntity>(
        private val innerMin: Double,
        private val innerMax: Double,
        private val visibleContentsBottom: Double?,
        private val tileClass: Class<T>,
        private val surfaceFor: (T) -> Surface?,
    ) : TileEntitySpecialRenderer() {
        private val renderer = RenderBlocks()

        override fun renderTileEntityAt(
            tile: TileEntity,
            x: Double,
            y: Double,
            z: Double,
            ticks: Float,
        ) {
            val typed = tile.takeIf(tileClass::isInstance)?.let(tileClass::cast) ?: return
            val surface = surfaceFor(typed) ?: return
            val world = tile.worldObj ?: return
            val block = tile.blockType ?: return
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
            val tessellator = TessellatorManager.get()
            val translucent = block.renderBlockPass != 0
            val useConstantAlpha = !translucent && surface.blend != null

            fun draw(
                layer: Surface,
                opacity: Float,
            ) {
                tessellator.startDrawingQuads()
                tessellator.setBrightness(brightness)
                drawSurface(renderer, block, x, y, z, layer, opacity)
                tessellator.draw()
            }

            GL11.glPushAttrib(
                GL11.GL_ENABLE_BIT or GL11.GL_COLOR_BUFFER_BIT or GL11.GL_DEPTH_BUFFER_BIT
            )
            try {
                GL11.glDisable(GL11.GL_LIGHTING)
                GL11.glEnable(GL11.GL_ALPHA_TEST)
                if (translucent) GL11.glEnable(GL11.GL_BLEND) else GL11.glDisable(GL11.GL_BLEND)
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
                GL11.glPopAttrib()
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
    }

    private class ShellFallbackRenderer(
        private val id: Int,
        private val parts: List<AxisAlignedBB>,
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
                    renderer.setRenderBounds(
                        part.minX,
                        part.minY,
                        part.minZ,
                        part.maxX,
                        part.maxY,
                        part.maxZ,
                    )
                    renderer.renderStandardBlock(block, x, y, z)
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
            val icon = block.getIcon(0, metadata)
            val tessellator = TessellatorManager.get()
            val origin = -0.5
            tessellator.startDrawingQuads()
            for (part in parts) {
                renderer.setRenderBounds(
                    part.minX,
                    part.minY,
                    part.minZ,
                    part.maxX,
                    part.maxY,
                    part.maxZ,
                )
                tessellator.setNormal(0f, -1f, 0f)
                renderer.renderFaceYNeg(block, origin, origin, origin, icon)
                tessellator.setNormal(0f, 1f, 0f)
                renderer.renderFaceYPos(block, origin, origin, origin, icon)
                tessellator.setNormal(0f, 0f, -1f)
                renderer.renderFaceZNeg(block, origin, origin, origin, icon)
                tessellator.setNormal(0f, 0f, 1f)
                renderer.renderFaceZPos(block, origin, origin, origin, icon)
                tessellator.setNormal(-1f, 0f, 0f)
                renderer.renderFaceXNeg(block, origin, origin, origin, icon)
                tessellator.setNormal(1f, 0f, 0f)
                renderer.renderFaceXPos(block, origin, origin, origin, icon)
            }
            tessellator.draw()
            renderer.setRenderBoundsFromBlock(block)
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
            fun transition(
                from: Surface,
                to: Surface,
                progress: Int,
            ): Surface =
                when {
                    progress <= 0 -> {
                        from
                    }

                    progress >= 100 -> {
                        to
                    }

                    else -> {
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
    }

    class Blend(
        val target: Surface,
        val opacity: Float,
    )
}
