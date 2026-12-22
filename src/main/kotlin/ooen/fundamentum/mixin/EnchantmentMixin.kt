package ooen.fundamentum.mixin

import net.minecraft.enchantment.Enchantment
import net.minecraft.item.ItemStack
import ooen.cribrum.CribrumConfig
import ooen.cribrum.MESH_ENCHANTMENTS
import ooen.cribrum.StringMesh
import ooen.vessel.VesselItem
import org.spongepowered.asm.mixin.Mixin
import org.spongepowered.asm.mixin.injection.At
import org.spongepowered.asm.mixin.injection.Inject
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable

@Mixin(Enchantment::class)
abstract class EnchantmentMixin {
    @Suppress("UnusedPrivateMember") // Mixin invokes this handler in Enchantment.
    @Inject(
        method = ["canApplyAtEnchantingTable"],
        at = [At("HEAD")],
        cancellable = true,
        remap = false,
    )
    private fun allowMeshEnchantments(stack: ItemStack, result: CallbackInfoReturnable<Boolean>) {
        val supported =
            when (val item = stack.item) {
                is StringMesh -> {
                    if (!CribrumConfig.sieve.enableMeshEnchanting) {
                        result.returnValue = false
                        return
                    }
                    MESH_ENCHANTMENTS
                }

                is VesselItem -> item.enchantments

                else -> return
            }
        val enchantment = Enchantment::class.java.cast(this)
        result.returnValue = stack.isItemEnchantable && enchantment in supported
    }
}
