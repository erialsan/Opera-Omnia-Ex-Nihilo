package ooen

import java.io.File
import java.lang.reflect.InvocationTargetException
import net.minecraft.launchwrapper.Launch
import net.minecraft.launchwrapper.LaunchClassLoader
import org.spongepowered.asm.launch.GlobalProperties
import org.spongepowered.asm.launch.MixinBootstrap
import org.spongepowered.asm.mixin.MixinEnvironment
import org.spongepowered.asm.mixin.Mixins
import org.spongepowered.asm.service.MixinService

internal object RegressionTestLauncher {
    @JvmStatic
    fun main(args: Array<String>) {
        val urls =
            System.getProperty("java.class.path")
                .split(File.pathSeparator)
                .map { File(it).toURI().toURL() }
                .toTypedArray()
        // Forge 1.7.10 expects its own classes to be loaded by LaunchClassLoader.
        LaunchClassLoader(urls).use { loader ->
            val thread = Thread.currentThread()
            val originalLoader = thread.contextClassLoader
            thread.contextClassLoader = loader
            try {
                Launch.classLoader = loader
                Launch.blackboard =
                    mutableMapOf<String, Any>("TweakClasses" to mutableListOf<String>())
                // Run the OOEN mixin without scanning dependency coremods outside FML.
                loader.addClassLoaderExclusion("org.spongepowered.asm.")
                GlobalProperties.put(GlobalProperties.Keys.INIT, MixinBootstrap.VERSION)
                MixinEnvironment.init(MixinEnvironment.Phase.DEFAULT)
                Mixins.addConfiguration("mixins.ooen_fundamentum.json")
                MixinService.getService().beginPhase()
                loader.loadClass("ooen.RegressionTests").getMethod("run").invoke(null)
            } catch (exception: InvocationTargetException) {
                throw exception.targetException
            } finally {
                thread.contextClassLoader = originalLoader
            }
        }
    }
}
