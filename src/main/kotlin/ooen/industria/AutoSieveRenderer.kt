package ooen.industria

import com.gtnewhorizon.gtnhlib.client.renderer.TessellatorManager
import cpw.mods.fml.client.registry.ClientRegistry
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.client.Minecraft
import net.minecraft.client.model.ModelBase
import net.minecraft.client.model.ModelRenderer
import net.minecraft.client.model.PositionTextureVertex
import net.minecraft.client.model.TexturedQuad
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

@SideOnly(Side.CLIENT)
internal object AutoSieveRenderer : TileEntitySpecialRenderer(), IItemRenderer {
    private val frameTexture = ResourceLocation("ooen_industria", "textures/blocks/auto_sieve.png")
    private val meshTexture =
        ResourceLocation("ooen_industria", "textures/blocks/auto_sieve_screen.png")
    private val model =
        object : ModelBase() {
            init {
                textureWidth = 128
                textureHeight = 128
            }
        }
    // The UV coordinates correspond to the panels and legs in Ex Astris's texture sheet.
    private val frame = buildList {
        for (x in listOf(-7f, 6f)) {
            for (z in listOf(-7f, 6f)) add(part(0, 0, x, 13f, z, 1, 11, 1))
        }
        add(part(6, 0, -8f, 8f, -8f, 16, 6, 1))
        add(part(6, 8, -8f, 8f, 7f, 16, 6, 1))
        add(part(6, 16, 7f, 8f, -7f, 1, 6, 14))
        add(part(6, 37, -8f, 8f, -7f, 1, 6, 14))
    }
    private val screenVertices =
        arrayOf(
            PositionTextureVertex(-7f, 13f, -7f, 0f, 0f),
            PositionTextureVertex(7f, 13f, -7f, 1f, 0f),
            PositionTextureVertex(7f, 13f, 7f, 1f, 1f),
            PositionTextureVertex(-7f, 13f, 7f, 0f, 1f),
        )
    private val screen = TexturedQuad(screenVertices)
    private val screenBack = TexturedQuad(screenVertices.reversedArray())

    fun register(block: Block) {
        ClientRegistry.bindTileEntitySpecialRenderer(AutoSieveTile::class.java, this)
        MinecraftForgeClient.registerItemRenderer(Item.getItemFromBlock(block), this)
    }

    override fun renderTileEntityAt(
        tile: TileEntity,
        x: Double,
        y: Double,
        z: Double,
        ticks: Float,
    ) = render(x + 0.5, y + 1.5, z + 0.5)

    override fun handleRenderType(item: ItemStack, type: ItemRenderType): Boolean =
        type != ItemRenderType.FIRST_PERSON_MAP

    override fun shouldUseRenderHelper(
        type: ItemRenderType,
        item: ItemStack,
        helper: ItemRendererHelper,
    ): Boolean = true

    override fun renderItem(type: ItemRenderType, item: ItemStack, vararg data: Any) {
        when (type) {
            ItemRenderType.EQUIPPED -> render(0.5, 1.5, 0.5)
            ItemRenderType.EQUIPPED_FIRST_PERSON -> render(0.0, 1.6, 0.6)
            else -> render(0.0, 1.0, 0.0)
        }
    }

    private fun render(x: Double, y: Double, z: Double) {
        GL11.glPushMatrix()
        try {
            GL11.glTranslated(x, y, z)
            GL11.glScalef(-1f, -1f, 1f)
            val textures = Minecraft.getMinecraft().textureManager
            textures.bindTexture(frameTexture)
            for (part in frame) part.render(1f / 16)
            textures.bindTexture(meshTexture)
            val tessellator = TessellatorManager.get()
            screen.draw(tessellator, 1f / 16)
            screenBack.draw(tessellator, 1f / 16)
        } finally {
            GL11.glPopMatrix()
        }
    }

    private fun part(
        u: Int,
        v: Int,
        x: Float,
        y: Float,
        z: Float,
        width: Int,
        height: Int,
        depth: Int,
    ): ModelRenderer =
        ModelRenderer(model, u, v).apply {
            addBox(0f, 0f, 0f, width, height, depth)
            setRotationPoint(x, y, z)
        }
}
