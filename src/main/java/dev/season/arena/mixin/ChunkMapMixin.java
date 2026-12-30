package dev.season.arena.mixin;

import dev.season.arena.Hop;
import dev.season.arena.Mirror;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The copy of the world is thrown away and not saved, and nobody is sent land they can see already. */
@Mixin(ChunkMap.class)
abstract class ChunkMapMixin implements Mirror.Works {
	@Shadow @Final ServerLevel level;

	@Inject(method = "save(Lnet/minecraft/world/level/chunk/ChunkAccess;)Z", at = @At("HEAD"), cancellable = true, require = 1)
	private void season$arenaForget(ChunkAccess chunk, CallbackInfoReturnable<Boolean> ci) { if (Mirror.forgets(level)) ci.setReturnValue(false); }

	@Inject(method = "markChunkPendingToSend(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/level/chunk/LevelChunk;)V", at = @At("HEAD"), cancellable = true)
	private static void season$arenaKnown(ServerPlayer player, LevelChunk chunk, CallbackInfo ci) { if (Hop.knows(player, chunk.getPos())) ci.cancel(); }
}
