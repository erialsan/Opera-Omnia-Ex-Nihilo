package ooen.industria.rotation

import com.gtnewhorizon.gtnhlib.client.renderer.DirectTessellator
import com.gtnewhorizon.gtnhlib.client.renderer.TessellatorManager
import com.gtnewhorizon.gtnhlib.client.renderer.vao.IVertexArrayObject
import com.gtnewhorizon.gtnhlib.client.renderer.vao.VertexBufferType
import com.gtnewhorizon.gtnhlib.client.renderer.vertex.DefaultVertexFormat
import cpw.mods.fml.client.registry.ClientRegistry
import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler
import cpw.mods.fml.client.registry.RenderingRegistry
import cpw.mods.fml.common.eventhandler.SubscribeEvent
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import java.util.EnumMap
import kotlin.math.cos
import kotlin.math.sin
import net.minecraft.block.Block
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.RenderBlocks
import net.minecraft.client.renderer.texture.TextureMap
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.tileentity.TileEntity
import net.minecraft.world.IBlockAccess
import net.minecraftforge.client.IItemRenderer
import net.minecraftforge.client.IItemRenderer.ItemRenderType
import net.minecraftforge.client.IItemRenderer.ItemRendererHelper
import net.minecraftforge.client.MinecraftForgeClient
import net.minecraftforge.client.event.TextureStitchEvent
import net.minecraftforge.common.MinecraftForge
import ooen.cribrum.Sieve
import org.lwjgl.opengl.GL11

private const val FULL_SCALE = 1.0
private const val HALF_BLOCK = 0.5
private const val QUARTER_TURN = 90f
private const val SIFTER_PISTON_HEIGHT = 0.8
private const val SIFTER_PISTON_TRAVEL = 0.03125
private const val GUI_PITCH = 20f
private const val GUI_YAW = 30f

/** Rendering order and moving parts adapted from Ex Nihilo: Creatio 1.12 under the MIT license. */
@SideOnly(Side.CLIENT)
internal object CreatioRotaryRenderer : TileEntitySpecialRenderer(), IItemRenderer {
    private val meshes = EnumMap<RotaryMesh, CreatioRotaryMesh>(RotaryMesh::class.java)
    private val buffers = EnumMap<RotaryMesh, IVertexArrayObject>(RotaryMesh::class.java)
    private var stitchRegistered = false

    fun register(parts: Collection<RotaryBlock>): Int {
        if (!stitchRegistered) {
            MinecraftForge.EVENT_BUS.register(this)
            stitchRegistered = true
        }
        val staticId = RenderingRegistry.getNextAvailableRenderId()
        RenderingRegistry.registerBlockHandler(
            CreatioStaticRotaryRenderer(
                staticId,
                mesh(RotaryMesh.AXLE),
                mesh(RotaryMesh.GRINDER_HOUSING),
                mesh(RotaryMesh.SIFTER_HOUSING),
            )
        )
        ClientRegistry.bindTileEntitySpecialRenderer(RotaryWheel::class.java, this)
        ClientRegistry.bindTileEntitySpecialRenderer(RotaryGrinder::class.java, this)
        ClientRegistry.bindTileEntitySpecialRenderer(RotarySifter::class.java, this)
        parts.forEach { MinecraftForgeClient.registerItemRenderer(Item.getItemFromBlock(it), this) }
        return staticId
    }

    @SubscribeEvent
    fun onTextureStitch(event: TextureStitchEvent.Post) {
        // Cached VBOs embed stitched block-atlas UVs and must be rebuilt after atlas reloads.
        if (event.map.textureType == 0) clearBuffers()
    }

    private fun clearBuffers() {
        buffers.values.forEach(IVertexArrayObject::delete)
        buffers.clear()
    }

    private fun mesh(id: RotaryMesh): CreatioRotaryMesh =
        meshes.getOrPut(id) { CreatioRotaryMesh(id) }

    override fun renderTileEntityAt(
        tile: TileEntity,
        x: Double,
        y: Double,
        z: Double,
        tick: Float,
    ) {
        val part = (tile.blockType as? RotaryBlock)?.part ?: return
        val angle =
            when (tile) {
                is RotaryWheel -> tile.animation.angle(tick)
                is RotaryMachine -> tile.animation.angle(tick)
                else -> return
            }
        // Read live world metadata because TileEntity.blockMetadata can stay stale after placement.
        val meta =
            tile.worldObj?.getBlockMetadata(tile.xCoord, tile.yCoord, tile.zCoord)
                ?: tile.blockMetadata
        val axis = RotationAxis.from(meta)
        val scale = if (part == RotaryPart.WHEEL) FULL_SCALE else HALF_BLOCK
        renderAt(x + HALF_BLOCK, y + HALF_BLOCK, z + HALF_BLOCK, scale) {
            when (part) {
                RotaryPart.WHEEL -> {
                    drawShaft(RotaryMesh.WHEEL, axis, angle)
                }

                RotaryPart.GRINDER -> {
                    drawShaft(RotaryMesh.GRINDER_SHAFT, axis, angle)
                    withMatrix {
                        GL11.glRotatef(-angle, 0f, 1f, 0f)
                        draw(RotaryMesh.GRINDER_GEAR)
                    }
                }

                RotaryPart.SIFTER -> {
                    drawShaft(RotaryMesh.SIFTER_SHAFT, axis, angle)
                    if (
                        (tile.worldObj?.getBlock(tile.xCoord, tile.yCoord + 1, tile.zCoord)
                                as? Sieve)
                            ?.compressed == false
                    ) {
                        withMatrix {
                            val radians = Math.toRadians(angle.toDouble())
                            GL11.glTranslated(
                                sin(radians) * SIFTER_PISTON_TRAVEL,
                                SIFTER_PISTON_HEIGHT,
                                (cos(radians) - 1.0) * SIFTER_PISTON_TRAVEL,
                            )
                            draw(RotaryMesh.SIFTER_PISTON)
                        }
                    }
                }

                RotaryPart.AXLE -> Unit
            }
        }
    }

    private fun drawShaft(
        id: RotaryMesh,
        axis: RotationAxis,
        angle: Float,
    ) = withMatrix {
        if (axis == RotationAxis.X) GL11.glRotatef(QUARTER_TURN, 0f, 1f, 0f)
        GL11.glRotatef(angle, 0f, 0f, 1f)
        draw(id)
    }

    override fun handleRenderType(
        item: ItemStack,
        type: ItemRenderType,
    ): Boolean = type != ItemRenderType.FIRST_PERSON_MAP

    override fun shouldUseRenderHelper(
        type: ItemRenderType,
        item: ItemStack,
        helper: ItemRendererHelper,
    ): Boolean = true

    override fun renderItem(
        type: ItemRenderType,
        item: ItemStack,
        vararg data: Any,
    ) {
        val part = (Block.getBlockFromItem(item.item) as? RotaryBlock)?.part ?: return
        val id =
            when (part) {
                RotaryPart.WHEEL -> RotaryMesh.WHEEL
                RotaryPart.AXLE -> RotaryMesh.AXLE
                RotaryPart.GRINDER -> RotaryMesh.GRINDER_ITEM
                RotaryPart.SIFTER -> RotaryMesh.SIFTER_ITEM
            }
        val offset =
            when (type) {
                ItemRenderType.EQUIPPED,
                ItemRenderType.EQUIPPED_FIRST_PERSON -> HALF_BLOCK

                else -> 0.0
            }
        val scale = if (part == RotaryPart.AXLE) FULL_SCALE else HALF_BLOCK
        renderAt(offset, offset, offset, scale) {
            if (type == ItemRenderType.INVENTORY) {
                GL11.glRotatef(GUI_PITCH, 1f, 0f, 0f)
                GL11.glRotatef(GUI_YAW, 0f, 1f, 0f)
            }
            draw(id)
        }
    }

    private fun draw(id: RotaryMesh) {
        buffers.getOrPut(id) { compileBuffer(id) }.render()
    }

    private fun compileBuffer(id: RotaryMesh): IVertexArrayObject {
        val tessellator =
            DirectTessellator.startCapturing(DefaultVertexFormat.POSITION_TEXTURE_NORMAL)
        return try {
            tessellator.startDrawing(GL11.GL_QUADS)
            mesh(id).draw(tessellator)
            tessellator.uploadToVBO(VertexBufferType.IMMUTABLE)
        } finally {
            DirectTessellator.stopCapturing()
        }
    }

    private inline fun renderAt(
        x: Double,
        y: Double,
        z: Double,
        scale: Double,
        action: () -> Unit,
    ) = withMatrix {
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT or GL11.GL_CURRENT_BIT)
        try {
            Minecraft.getMinecraft().textureManager.bindTexture(TextureMap.locationBlocksTexture)
            GL11.glTranslated(x, y, z)
            GL11.glScaled(scale, scale, scale)
            GL11.glDisable(GL11.GL_CULL_FACE)
            GL11.glEnable(GL11.GL_NORMALIZE)
            GL11.glColor4f(1f, 1f, 1f, 1f)
            action()
        } finally {
            GL11.glPopAttrib()
        }
    }

    private inline fun withMatrix(action: () -> Unit) {
        GL11.glPushMatrix()
        try {
            action()
        } finally {
            GL11.glPopMatrix()
        }
    }
}

@SideOnly(Side.CLIENT)
private class CreatioStaticRotaryRenderer(
    private val id: Int,
    private val axle: CreatioRotaryMesh,
    private val grinderHousing: CreatioRotaryMesh,
    private val sifterHousing: CreatioRotaryMesh,
) : ISimpleBlockRenderingHandler {
    override fun getRenderId(): Int = id

    override fun shouldRender3DInInventory(modelId: Int): Boolean = true

    // The item renderer supplies the inventory model.
    override fun renderInventoryBlock(
        block: Block,
        metadata: Int,
        modelId: Int,
        renderer: RenderBlocks,
    ) {}

    override fun renderWorldBlock(
        world: IBlockAccess,
        x: Int,
        y: Int,
        z: Int,
        block: Block,
        modelId: Int,
        renderer: RenderBlocks,
    ): Boolean {
        val part = (block as? RotaryBlock)?.part ?: return false
        val tessellator = TessellatorManager.get()
        tessellator.setBrightness(block.getMixedBrightnessForBlock(world, x, y, z))
        tessellator.setColorOpaque_F(1f, 1f, 1f)
        when (part) {
            RotaryPart.AXLE -> {
                axle.drawAxle(
                    tessellator,
                    x,
                    y,
                    z,
                    RotationAxis.from(world.getBlockMetadata(x, y, z)),
                )
            }

            RotaryPart.GRINDER -> {
                grinderHousing.drawStatic(tessellator, x, y, z)
            }

            RotaryPart.SIFTER -> {
                sifterHousing.drawStatic(tessellator, x, y, z)
            }

            RotaryPart.WHEEL -> {
                return false
            }
        }
        return true
    }
}
