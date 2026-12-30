package ooen.fundamentum.mixin

import net.minecraft.stats.Achievement
import net.minecraft.stats.StatFileWriter
import ooen.core.OoenAchievements
import org.spongepowered.asm.mixin.Mixin
import org.spongepowered.asm.mixin.injection.At
import org.spongepowered.asm.mixin.injection.Inject
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable

private const val HIDDEN_ACHIEVEMENT_DEPTH = 5

@Mixin(StatFileWriter::class)
abstract class StatFileWriterMixin {
    @Suppress("UnusedPrivateMember") // Mixin invokes this handler in StatFileWriter.
    @Inject(
        method = ["func_150874_c"],
        at = [At("HEAD")],
        cancellable = true,
        remap = false,
    )
    private fun hideLockedAchievement(
        achievement: Achievement?,
        result: CallbackInfoReturnable<Int>,
    ) {
        if (achievement == null || !OoenAchievements.isHidden(achievement)) return
        val stats = StatFileWriter::class.java.cast(this)
        if (!stats.hasAchievementUnlocked(achievement)) {
            result.returnValue = HIDDEN_ACHIEVEMENT_DEPTH
        }
    }
}
