package dev.season.arena.mixin;

import dev.season.arena.Arena;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Pets wait at home while their owner is in a tournament. Minecraft finds the owner in every world, but only compares the numbers of the place,
 * so a pet would jump to them in its own world, a million blocks away from home. It only sits down by itself on dry ground, not while it swims, flies or panics.
 * There is no Fabric event for it.
 */
@Mixin(TamableAnimal.class)
abstract class TamableAnimalMixin {
	@Inject(method = "unableToMoveToOwner", at = @At("HEAD"), cancellable = true)
	private void season$arenaWaits(CallbackInfoReturnable<Boolean> ci) {
		TamableAnimal pet = (TamableAnimal) (Object) this;
		LivingEntity owner = pet.getOwner();
		if (owner != null && owner.level() != pet.level() && Arena.isInside(owner)) ci.setReturnValue(true);
	}
}
