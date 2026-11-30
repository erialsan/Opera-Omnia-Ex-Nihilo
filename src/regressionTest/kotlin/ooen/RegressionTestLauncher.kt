package ooen

import java.io.File
import java.lang.reflect.InvocationTargetException
import net.minecraft.launchwrapper.LaunchClassLoader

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
                loader.loadClass("ooen.RegressionTests").getMethod("run").invoke(null)
            } catch (exception: InvocationTargetException) {
                throw exception.targetException
            } finally {
                thread.contextClassLoader = originalLoader
            }
        }
    }
}
