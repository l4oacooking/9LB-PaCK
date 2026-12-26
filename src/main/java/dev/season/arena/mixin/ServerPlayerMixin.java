package dev.season.arena.mixin;

import dev.season.arena.Arena;
import java.util.Collection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Nothing done in a tournament counts in the statistics and no recipe is learned there. There is no Fabric event for either. */
@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {
	private boolean season$arena() { return Arena.holds((ServerPlayer) (Object) this); }

	@Inject(method = "awardStat(Lnet/minecraft/stats/Stat;I)V", at = @At("HEAD"), cancellable = true)
	private void season$arenaNoStat(Stat<?> stat, int by, CallbackInfo ci) { if (season$arena()) ci.cancel(); }

	@Inject(method = "resetStat", at = @At("HEAD"), cancellable = true)
	private void season$arenaNoReset(Stat<?> stat, CallbackInfo ci) { if (season$arena()) ci.cancel(); }

	@Inject(method = "awardRecipes", at = @At("HEAD"), cancellable = true)
	private void season$arenaNoRecipe(Collection<RecipeHolder<?>> recipes, CallbackInfoReturnable<Integer> ci) { if (season$arena()) ci.setReturnValue(0); }
}
