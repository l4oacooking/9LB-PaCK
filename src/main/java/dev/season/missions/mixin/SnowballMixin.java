package dev.season.missions.mixin;

import dev.season.missions.Missions;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A snowball hurts nobody, so the game has no event for it. */
@Mixin(Snowball.class)
abstract class SnowballMixin {
	@Inject(method = "onHitEntity", at = @At("TAIL"))
	private void season$hit(EntityHitResult hit, CallbackInfo info) {
		Snowball ball = (Snowball) (Object) this;
		if (hit.getEntity() instanceof ServerPlayer victim) Missions.snowball(victim, ball.getOwner(), ball.getItem());
	}
}
