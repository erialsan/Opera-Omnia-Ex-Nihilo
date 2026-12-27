package ooen.industria.rotation

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.client.renderer.Tessellator
import net.minecraft.init.Blocks
import net.minecraft.util.IIcon
import net.minecraftforge.client.model.obj.WavefrontObject

private const val MODEL_DIRECTORY = "/assets/ooen_industria/models/creatio/"

internal enum class RotaryMesh(val file: String) {
    WHEEL("waterwheel_centered"),
    AXLE("stone_axle"),
    GRINDER_HOUSING("block_grinder_box"),
    GRINDER_GEAR("block_grinder_gear"),
    GRINDER_SHAFT("block_grinder_shaft"),
    GRINDER_ITEM("grinder_total"),
    SIFTER_HOUSING("auto_sifter_box"),
    SIFTER_PISTON("auto_sifter_piston"),
    SIFTER_SHAFT("auto_sifter_shaft"),
    SIFTER_ITEM("auto_sifter_total"),
}

@SideOnly(Side.CLIENT)
internal class CreatioRotaryMesh(mesh: RotaryMesh) {
    private val model = load(mesh)
    val materials: Set<String> = model.groupObjects.map { it.name }.toSet()

    // The original axle is slightly asymmetric. Fit its two ends to the block faces.
    private val minZ = model.vertices.minOf { it.z }
    private val spanZ = model.vertices.maxOf { it.z } - minZ

    fun draw(tessellator: Tessellator) {
        for (group in model.groupObjects) {
            val icon = materialIcon(group.name)
            for (face in group.faces) {
                val normal = face.faceNormal
                tessellator.setNormal(normal.x, normal.y, normal.z)
                for ((index, vertex) in face.vertices.withIndex()) {
                    val uv = face.textureCoordinates[index]
                    tessellator.addVertexWithUV(
                        vertex.x.toDouble(),
                        vertex.y.toDouble(),
                        vertex.z.toDouble(),
                        icon.getInterpolatedU(uv.u * 16.0).toDouble(),
                        icon.getInterpolatedV(uv.v * 16.0).toDouble(),
                    )
                }
            }
        }
    }

    fun drawStatic(
        tessellator: Tessellator,
        x: Int,
        y: Int,
        z: Int,
    ) {
        for (group in model.groupObjects) {
            val icon = materialIcon(group.name)
            for (face in group.faces) {
                val normal = face.faceNormal
                tessellator.setNormal(normal.x, normal.y, normal.z)
                for ((index, vertex) in face.vertices.withIndex()) {
                    val uv = face.textureCoordinates[index]
                    tessellator.addVertexWithUV(
                        x + 0.5 + vertex.x * 0.5,
                        y + 0.5 + vertex.y * 0.5,
                        z + 0.5 + vertex.z * 0.5,
                        icon.getInterpolatedU(uv.u * 16.0).toDouble(),
                        icon.getInterpolatedV(uv.v * 16.0).toDouble(),
                    )
                }
            }
        }
    }

    fun drawAxle(
        tessellator: Tessellator,
        x: Int,
        y: Int,
        z: Int,
        facing: RotaryFacing,
    ) {
        for (group in model.groupObjects) {
            val icon = materialIcon(group.name)
            for (face in group.faces) {
                val normal = face.faceNormal
                val (nx, nz) = rotateY(normal.x, normal.z, facing)
                tessellator.setNormal(nx, normal.y, nz)
                for ((index, vertex) in face.vertices.withIndex()) {
                    // Creatio renders stone_axle.obj at scale 1.0 (width 0.375).
                    val along = (vertex.z - minZ) / spanZ - 0.5f
                    val (rx, rz) = rotateY(vertex.x, along, facing)
                    val uv = face.textureCoordinates[index]
                    tessellator.addVertexWithUV(
                        x + 0.5 + rx.toDouble(),
                        y + 0.5 + vertex.y.toDouble(),
                        z + 0.5 + rz.toDouble(),
                        icon.getInterpolatedU(uv.u * 16.0).toDouble(),
                        icon.getInterpolatedV(uv.v * 16.0).toDouble(),
                    )
                }
            }
        }
    }

    private fun rotateY(
        x: Float,
        z: Float,
        facing: RotaryFacing,
    ): Pair<Float, Float> =
        when (facing) {
            RotaryFacing.SOUTH -> x to z
            RotaryFacing.EAST -> z to -x
            RotaryFacing.NORTH -> -x to -z
            RotaryFacing.WEST -> -z to x
        }

    private fun materialIcon(material: String): IIcon =
        // Material names and textures are from Creatio's basic_materials.mtl.
        when (material) {
            "Cobblestone" -> Blocks.cobblestone.getIcon(2, 0)
            "Planks" -> Blocks.planks.getIcon(2, 0)
            "Log" -> Blocks.log.getIcon(2, 0)
            else -> error("Unknown Creatio rotary mesh material: $material")
        }

    private fun load(mesh: RotaryMesh): WavefrontObject {
        val file = "$MODEL_DIRECTORY${mesh.file}.obj"
        val source = requireNotNull(javaClass.getResourceAsStream(file)) { "Missing model $file" }
        val grouped =
            source.bufferedReader().useLines { lines ->
                lines
                    .mapNotNull { line ->
                        when {
                            line.startsWith("o ") || line.startsWith("g ") -> null
                            line.startsWith("usemtl ") -> "g " + line.substringAfter(' ').trim()
                            else -> line
                        }
                    }
                    .joinToString("\n")
            }
        // Forge 1.7.10 reads OBJ groups and UVs, with no MTL support.
        return WavefrontObject(file, grouped.byteInputStream())
    }
}
