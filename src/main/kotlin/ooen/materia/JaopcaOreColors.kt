package ooen.materia

import cpw.mods.fml.common.FMLCommonHandler
import cpw.mods.fml.common.eventhandler.SubscribeEvent
import cpw.mods.fml.common.gameevent.TickEvent
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import net.minecraft.client.Minecraft
import net.minecraftforge.common.MinecraftForge
import thelm.jaopca.api.JAOPCAApi
import thelm.jaopca.api.materials.MaterialColorEvent

@SideOnly(Side.CLIENT)
internal object JaopcaOreColors {
    private lateinit var metals: Set<String>
    private var requested = false
    private val colors = ConcurrentHashMap<String, Int>()
    private val refreshPending = AtomicBoolean()

    fun register(registeredMetals: List<String>) {
        metals = registeredMetals.toSet()
        MinecraftForge.EVENT_BUS.register(this)
        FMLCommonHandler.instance().bus().register(this)
    }

    fun color(metal: String): Int? = colors[metal]

    @SubscribeEvent
    fun onMaterialColor(event: MaterialColorEvent) {
        val name = event.material.name
        if (name in metals && colors.put(name, event.color) != event.color) {
            refreshPending.set(true)
        }
    }

    @SubscribeEvent
    fun onClientTick(event: TickEvent.ClientTickEvent) {
        if (event.phase != TickEvent.Phase.END) return
        if (!requested && JAOPCAApi.initialized()) {
            requested = true
            val api = JAOPCAApi.instance()
            // JAOPCA needs the stitched source icons to calculate colors.
            for (metal in metals) api.getMaterial(metal)?.getColor()
        }
        if (refreshPending.getAndSet(false)) Minecraft.getMinecraft().scheduleResourcesRefresh()
    }
}
