package dev.season.arena.mixin;

import dev.season.arena.Mirror;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Shops, gates and stands of a museum survive every explosion at home. In the copy of the world they are only blocks. */
@Mixin(ExplosionDamageCalculator.class)
abstract class ExplosionMixin {
	@Inject(method = "getBlockExplosionResistance", at = @At("RETURN"), cancellable = true)
	private void season$arenaWeak(Explosion explosion, BlockGetter level, BlockPos pos, BlockState state, FluidState fluid, CallbackInfoReturnable<Optional<Float>> ci) {
		if (explosion.level() instanceof net.minecraft.server.level.ServerLevel l && Mirror.is(l) && Mirror.ours(state) && ci.getReturnValue().isPresent()) ci.setReturnValue(Optional.of(Math.min(3F, ci.getReturnValue().get())));
	}
}
