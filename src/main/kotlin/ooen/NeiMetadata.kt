package ooen

import cpw.mods.fml.common.event.FMLInterModComms
import net.minecraft.nbt.NBTTagCompound

internal const val SIEVE_NEI_HEIGHT = 94

internal fun registerNeiMetadata(
    modId: String,
    machine: String,
    height: Int = 54,
) {
    FMLInterModComms.sendMessage(
        "NotEnoughItems",
        "registerHandlerInfo",
        NBTTagCompound().apply {
            setString("handler", "ooen.$machine")
            setString("modId", modId)
            setString("modName", "Opera Omnia Ex Nihilo")
            setString("itemName", "$modId:$machine")
            setInteger("handlerHeight", height)
            setBoolean("multipleWidgetsAllowed", true)
            setBoolean("showOverlayButton", false)
        },
    )
}
