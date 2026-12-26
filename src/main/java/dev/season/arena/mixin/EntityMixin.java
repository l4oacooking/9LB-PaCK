package dev.season.arena.mixin;

import dev.season.arena.Arena;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** No way in or out of the tournament worlds: no portal of any kind, and no ender pearl that was thrown at home before. */
@Mixin(Entity.class)
abstract class EntityMixin {
	@Inject(method = "canUsePortal", at = @At("HEAD"), cancellable = true)
	private void season$arenaNoPortal(boolean passenger, CallbackInfoReturnable<Boolean> ci) { if (Arena.isInside((Entity) (Object) this)) ci.setReturnValue(false); }
}
