package dev.season.client.arena.mixin;

import dev.season.client.arena.ArenaClient;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Holds the player still during the countdown, the same way Minecraft does it for somebody who sleeps. They can still look around. There is no Fabric event for movement. */
@Mixin(Player.class)
abstract class PlayerMixin {
	@Inject(method = "isImmobile", at = @At("HEAD"), cancellable = true)
	private void season$arenaWait(CallbackInfoReturnable<Boolean> ci) { if (ArenaClient.waits((Player) (Object) this)) ci.setReturnValue(true); }
}
