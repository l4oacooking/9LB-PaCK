package dev.season.arena.mixin;

import dev.season.arena.Hop;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Whoever walks away from a piece of land forgets it, also if it was never sent in this world. */
@Mixin(PlayerChunkSender.class)
abstract class PlayerChunkSenderMixin {
	@Inject(method = "dropChunk", at = @At("HEAD"))
	private void season$arenaDrop(ServerPlayer player, ChunkPos pos, CallbackInfo ci) { Hop.forgets(player, pos); }
}
