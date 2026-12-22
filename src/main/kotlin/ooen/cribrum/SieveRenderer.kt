package ooen.cribrum

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import ooen.client.OpenBlockRenderer
import ooen.client.OpenBlockRenderer.Surface

@SideOnly(Side.CLIENT)
internal object SieveRenderer {
    fun register(): Int {
        OpenBlockRenderer.registerModels("ooen_cribrum")
        return OpenBlockRenderer.registerContents(
            SIEVE_FRAME,
            SIEVE_INNER_MIN..SIEVE_INNER_MAX,
            SieveMeshData::class.java,
        ) { data ->
            val tier = data.tier ?: return@registerContents null
            val sieve = data.blockType as? Sieve ?: return@registerContents null
            val input = data.input
            if (input == null) {
                Surface(sieve.installedMeshIcon(tier), SIEVE_MESH_HEIGHT, doubleSided = true)
            } else {
                sieve.loadedInputSurface(input, tier, INPUT_HEIGHT)
            }
        }
    }

    private const val INPUT_HEIGHT = 15.0 / 16
}
