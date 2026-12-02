package ooen.cribrum

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import ooen.client.OpenBlockRenderer
import ooen.client.OpenBlockRenderer.Part
import ooen.client.OpenBlockRenderer.Surface

@SideOnly(Side.CLIENT)
internal object SieveRenderer {
    fun register(): Int =
        OpenBlockRenderer.register(frame, INNER_MIN, INNER_MAX) { block, world, x, y, z, _ ->
            val data = world.getTileEntity(x, y, z) as? SieveMeshData ?: return@register null
            val tier = data.tier ?: return@register null
            val sieve = block as Sieve
            val input = data.input
            if (input == null) {
                Surface(sieve.installedMeshIcon(tier), MESH_HEIGHT, doubleSided = true)
            } else {
                sieve.loadedInputSurface(input, tier, INPUT_HEIGHT)
            }
        }

    private const val INNER_MIN = 1.0 / 16
    private const val INNER_MAX = 15.0 / 16
    private const val NEAR_LEG_END = 2.0 / 16
    private const val FAR_LEG_START = 14.0 / 16
    private const val RIM_BASE = 11.0 / 16
    private const val MESH_HEIGHT = 13.5 / 16
    private const val INPUT_HEIGHT = 15.0 / 16

    private val frame =
        listOf(
            Part(INNER_MIN, 0.0, INNER_MIN, NEAR_LEG_END, 1.0, NEAR_LEG_END),
            Part(FAR_LEG_START, 0.0, INNER_MIN, INNER_MAX, 1.0, NEAR_LEG_END),
            Part(INNER_MIN, 0.0, FAR_LEG_START, NEAR_LEG_END, 1.0, INNER_MAX),
            Part(FAR_LEG_START, 0.0, FAR_LEG_START, INNER_MAX, 1.0, INNER_MAX),
            Part(0.0, RIM_BASE, 0.0, 1.0, 1.0, INNER_MIN),
            Part(0.0, RIM_BASE, INNER_MAX, 1.0, 1.0, 1.0),
            Part(0.0, RIM_BASE, INNER_MIN, INNER_MIN, 1.0, INNER_MAX),
            Part(INNER_MAX, RIM_BASE, INNER_MIN, 1.0, 1.0, INNER_MAX),
        )
}
