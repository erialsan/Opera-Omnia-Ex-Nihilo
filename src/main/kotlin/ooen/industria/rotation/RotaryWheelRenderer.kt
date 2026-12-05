package ooen.industria.rotation

import cpw.mods.fml.client.registry.ClientRegistry
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.client.renderer.Tessellator
import net.minecraft.client.renderer.texture.TextureMap
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer
import net.minecraft.tileentity.TileEntity
import net.minecraft.util.IIcon
import org.lwjgl.opengl.GL11

private const val HALF = 0.5
private const val QUARTER_TURN = 90f
private const val WHEEL_FACE_DEPTH = 0.0625

@SideOnly(Side.CLIENT)
internal object RotaryWheelRenderer : TileEntitySpecialRenderer() {
    fun register() = ClientRegistry.bindTileEntitySpecialRenderer(RotaryWheel::class.java, this)

    override fun renderTileEntityAt(
        tile: TileEntity,
        x: Double,
        y: Double,
        z: Double,
        tick: Float,
    ) {
        val wheel = tile as? RotaryWheel ?: return
        val icon = wheel.getBlockType().getIcon(0, 0)
        val axis = RotationAxis.from(wheel.getBlockMetadata())
        bindTexture(TextureMap.locationBlocksTexture)
        GL11.glPushMatrix()
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT)
        try {
            GL11.glTranslated(x + HALF, y + HALF, z + HALF)
            if (axis == RotationAxis.X) GL11.glRotatef(QUARTER_TURN, 0f, 1f, 0f)
            GL11.glRotatef(wheel.angle(tick), 0f, 0f, 1f)
            GL11.glDisable(GL11.GL_CULL_FACE)
            GL11.glEnable(GL11.GL_ALPHA_TEST)
            drawFace(icon, WHEEL_FACE_DEPTH)
            drawFace(icon, -WHEEL_FACE_DEPTH)
        } finally {
            GL11.glPopAttrib()
            GL11.glPopMatrix()
        }
    }

    private fun drawFace(icon: IIcon, depth: Double) {
        val mesh = Tessellator.instance
        mesh.startDrawingQuads()
        mesh.setNormal(0f, 0f, if (depth < 0.0) -1f else 1f)
        mesh.addVertexWithUV(-HALF, -HALF, depth, icon.minU.toDouble(), icon.maxV.toDouble())
        mesh.addVertexWithUV(HALF, -HALF, depth, icon.maxU.toDouble(), icon.maxV.toDouble())
        mesh.addVertexWithUV(HALF, HALF, depth, icon.maxU.toDouble(), icon.minV.toDouble())
        mesh.addVertexWithUV(-HALF, HALF, depth, icon.minU.toDouble(), icon.minV.toDouble())
        mesh.draw()
    }
}
