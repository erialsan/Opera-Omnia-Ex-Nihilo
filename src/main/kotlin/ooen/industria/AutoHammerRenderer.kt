package ooen.industria

import com.gtnewhorizon.gtnhlib.client.model.wavefront.WavefrontVBOBuilder
import com.gtnewhorizon.gtnhlib.client.renderer.vao.IVertexArrayObject
import cpw.mods.fml.client.registry.ClientRegistry
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.tileentity.TileEntity
import net.minecraft.util.ResourceLocation
import net.minecraftforge.client.IItemRenderer
import net.minecraftforge.client.IItemRenderer.ItemRenderType
import net.minecraftforge.client.IItemRenderer.ItemRendererHelper
import net.minecraftforge.client.MinecraftForgeClient
import org.lwjgl.opengl.GL11

private const val FIRST_PERSON_OFFSET_Y = 0.1
private const val FIRST_PERSON_OFFSET_Z = 0.6

@SideOnly(Side.CLIENT)
internal object AutoHammerRenderer : TileEntitySpecialRenderer(), IItemRenderer {
    private val baseTexture =
        ResourceLocation("ooen_industria", "textures/blocks/auto_hammer_base.png")
    private val armTexture =
        ResourceLocation("ooen_industria", "textures/blocks/auto_hammer_arm.png")
    private val base: IVertexArrayObject by lazy {
        WavefrontVBOBuilder.compileToVBO(
            ResourceLocation("ooen_industria", "models/hammer_base.obj")
        )
    }
    private val arm: IVertexArrayObject by lazy {
        WavefrontVBOBuilder.compileToVBO(
            ResourceLocation("ooen_industria", "models/hammer_arm.obj")
        )
    }

    fun register(
        block: Block,
        tile: Class<out TileEntity>,
    ) {
        ClientRegistry.bindTileEntitySpecialRenderer(tile, this)
        MinecraftForgeClient.registerItemRenderer(Item.getItemFromBlock(block), this)
    }

    override fun renderTileEntityAt(
        tile: TileEntity,
        x: Double,
        y: Double,
        z: Double,
        ticks: Float,
    ) = render(x + 0.5, y, z + 0.5)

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
        when (type) {
            ItemRenderType.EQUIPPED -> {
                render(0.5, 0.0, 0.5)
            }

            ItemRenderType.EQUIPPED_FIRST_PERSON -> {
                render(0.0, FIRST_PERSON_OFFSET_Y, FIRST_PERSON_OFFSET_Z)
            }

            else -> {
                render(0.0, -0.5, 0.0)
            }
        }
    }

    private fun render(
        x: Double,
        y: Double,
        z: Double,
    ) {
        GL11.glPushAttrib(GL11.GL_CURRENT_BIT)
        GL11.glPushMatrix()
        try {
            GL11.glColor4f(1f, 1f, 1f, 1f)
            GL11.glTranslated(x, y, z)
            val textures = Minecraft.getMinecraft().textureManager
            textures.bindTexture(baseTexture)
            base.render()
            textures.bindTexture(armTexture)
            arm.render()
        } finally {
            GL11.glPopMatrix()
            GL11.glPopAttrib()
        }
    }
}
