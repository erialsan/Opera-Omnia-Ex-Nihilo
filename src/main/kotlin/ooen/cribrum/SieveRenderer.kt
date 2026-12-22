package ooen.cribrum

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import ooen.client.OpenBlockRenderer
import ooen.client.OpenBlockRenderer.Surface

@SideOnly(Side.CLIENT)
internal object SieveRenderer {
    fun register(): Int =
        OpenBlockRenderer.register(SIEVE_FRAME, SIEVE_INNER_MIN, SIEVE_INNER_MAX) {
            block,
            world,
            x,
            y,
            z,
            _ ->
            val data = world.getTileEntity(x, y, z) as? SieveMeshData ?: return@register null
            val tier = data.tier ?: return@register null
            val sieve = block as Sieve
            val input = data.input
            if (input == null) {
                Surface(sieve.installedMeshIcon(tier), SIEVE_MESH_HEIGHT, doubleSided = true)
            } else {
                sieve.loadedInputSurface(input, tier, INPUT_HEIGHT)
            }
        }

    private const val INPUT_HEIGHT = 15.0 / 16
}
