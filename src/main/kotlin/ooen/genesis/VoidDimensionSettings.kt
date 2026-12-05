package ooen.genesis

import net.minecraft.nbt.NBTTagCompound
import net.minecraft.world.WorldSavedData
import net.minecraft.world.storage.MapStorage

internal class VoidDimensionSettings(name: String) : WorldSavedData(name) {
    var voidNether = false
        private set

    var voidEnd = false
        private set

    var netherFortresses = false
        private set

    override fun readFromNBT(tag: NBTTagCompound) {
        voidNether = tag.getBoolean("VoidNether")
        voidEnd = tag.getBoolean("VoidEnd")
        netherFortresses = tag.getBoolean("NetherFortresses")
    }

    override fun writeToNBT(tag: NBTTagCompound) {
        tag.setBoolean("VoidNether", voidNether)
        tag.setBoolean("VoidEnd", voidEnd)
        tag.setBoolean("NetherFortresses", netherFortresses)
    }

    companion object {
        private const val NAME = "ooen_genesis_dimensions"

        // Saves created before this profile used the original dimension generators.
        fun load(storage: MapStorage): VoidDimensionSettings? =
            storage.loadData(VoidDimensionSettings::class.java, NAME) as? VoidDimensionSettings

        fun saveNew(
            storage: MapStorage,
            voidNether: Boolean,
            voidEnd: Boolean,
            netherFortresses: Boolean = false,
        ) {
            val settings = VoidDimensionSettings(NAME)
            settings.voidNether = voidNether
            settings.voidEnd = voidEnd
            settings.netherFortresses = netherFortresses
            storage.setData(NAME, settings)
            settings.markDirty()
        }
    }
}
