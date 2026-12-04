package ooen.industria

import com.gtnewhorizon.gtnhlib.client.renderer.TessellatorManager
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.client.Minecraft
import net.minecraft.client.model.ModelBase
import net.minecraft.client.model.ModelRenderer
import net.minecraft.client.model.PositionTextureVertex
import net.minecraft.client.model.TexturedQuad
import net.minecraft.util.ResourceLocation
import org.lwjgl.opengl.GL11

@SideOnly(Side.CLIENT)
internal object AutoSieveRenderer : AutoMachineRenderer() {
    private const val MODEL_ORIGIN_Y = 1.5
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
    @Suppress("MagicNumber")
    private val frame = buildList {
        for (x in listOf(-7f, 6f)) {
            for (z in listOf(-7f, 6f)) add(part(0, 0, Pivot(x, 13f, z), Box(1, 11, 1)))
        }
        add(part(6, 0, Pivot(-8f, 8f, -8f), Box(16, 6, 1)))
        add(part(6, 8, Pivot(-8f, 8f, 7f), Box(16, 6, 1)))
        add(part(6, 16, Pivot(7f, 8f, -7f), Box(1, 6, 14)))
        add(part(6, 37, Pivot(-8f, 8f, -7f), Box(1, 6, 14)))
    }

    @Suppress("MagicNumber") // The mesh is a quad in model pixels with normalized UVs.
    private val screenVertices =
        arrayOf(
            PositionTextureVertex(-7f, 13f, -7f, 0f, 0f),
            PositionTextureVertex(7f, 13f, -7f, 1f, 0f),
            PositionTextureVertex(7f, 13f, 7f, 1f, 1f),
            PositionTextureVertex(-7f, 13f, 7f, 0f, 1f),
        )
    private val screen = TexturedQuad(screenVertices)
    private val screenBack = TexturedQuad(screenVertices.reversedArray())

    override fun renderModel() {
        GL11.glTranslated(0.0, MODEL_ORIGIN_Y, 0.0)
        GL11.glScalef(-1f, -1f, 1f)
        val textures = Minecraft.getMinecraft().textureManager
        textures.bindTexture(frameTexture)
        for (part in frame) part.render(1f / 16)
        textures.bindTexture(meshTexture)
        val tessellator = TessellatorManager.get()
        screen.draw(tessellator, 1f / 16)
        screenBack.draw(tessellator, 1f / 16)
    }

    private data class Pivot(
        val x: Float,
        val y: Float,
        val z: Float,
    )

    private data class Box(
        val width: Int,
        val height: Int,
        val depth: Int,
    )

    private fun part(
        u: Int,
        v: Int,
        pivot: Pivot,
        box: Box,
    ): ModelRenderer =
        ModelRenderer(model, u, v).apply {
            addBox(0f, 0f, 0f, box.width, box.height, box.depth)
            setRotationPoint(pivot.x, pivot.y, pivot.z)
        }
}
