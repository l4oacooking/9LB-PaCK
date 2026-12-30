package dev.season.arena.mixin;

import dev.season.arena.Mirror;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The only place through which every change of a block, a chest or the light goes. */
@Mixin(LevelChunk.class)
abstract class LevelChunkMixin implements Mirror.Works {
	@Inject(method = "markUnsaved", at = @At("HEAD"), require = 1)
	private void season$arenaChanged(CallbackInfo ci) { Mirror.marked((LevelChunk) (Object) this); }
}
