package dev.season.arena.mixin;

import dev.season.arena.Arena;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** No advancements in a tournament. Fabric has no event that can prevent one. */
@Mixin(PlayerAdvancements.class)
abstract class PlayerAdvancementsMixin {
	@Shadow private ServerPlayer player;

	@Inject(method = "award", at = @At("HEAD"), cancellable = true)
	private void season$arenaNoAward(AdvancementHolder advancement, String criterion, CallbackInfoReturnable<Boolean> ci) { if (player != null && Arena.holds(player)) ci.setReturnValue(false); }
}
