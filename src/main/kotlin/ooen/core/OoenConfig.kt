package ooen.core

import com.gtnewhorizon.gtnhlib.config.Config
import com.gtnewhorizon.gtnhlib.config.ConfigurationManager
import com.gtnewhorizon.gtnhlib.config.SimpleGuiConfig
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import java.lang.reflect.Modifier
import net.minecraft.client.gui.GuiScreen

internal object OoenConfigRegistry {
    private val byName = linkedMapOf<String, Class<*>>()
    private val registered = hashSetOf<Class<*>>()

    fun register(
        name: String,
        configClass: Class<*>,
    ) {
        byName[name.lowercase()] = configClass
        if (registered.add(configClass)) {
            ConfigurationManager.registerConfig(configClass)
        }
    }

    fun get(path: String): Any? {
        val parts = path.split('.')
        if (parts.size < 2) return null
        val rootClass = byName[parts[0].lowercase()] ?: return null
        var currentClass: Class<*> = rootClass
        var currentInstance: Any? = null
        for (i in 1..<parts.size) {
            val segment = parts[i]
            val field =
                currentClass.declaredFields.firstOrNull { field ->
                    !field.isSynthetic &&
                        !field.isAnnotationPresent(Config.Ignore::class.java) &&
                        (currentInstance != null || Modifier.isStatic(field.modifiers)) &&
                        fieldKey(field).equals(segment, ignoreCase = true)
                } ?: return null
            field.isAccessible = true
            val value = field.get(currentInstance)
            if (i == parts.lastIndex) return value
            if (value == null) return null
            currentInstance = value
            currentClass = value.javaClass
        }
        return null
    }

    private fun fieldKey(field: java.lang.reflect.Field): String =
        field.getAnnotation(Config.Name::class.java)?.value?.takeIf { it.isNotBlank() }
            ?: field.name
}

@SideOnly(Side.CLIENT)
internal abstract class OoenConfigScreen(
    parent: GuiScreen,
    modId: String,
    title: String,
) : SimpleGuiConfig(parent, modId, title)
