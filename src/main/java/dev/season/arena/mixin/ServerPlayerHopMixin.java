package dev.season.arena.mixin;

import dev.season.arena.Hop;
import dev.season.arena.Mirror;
import net.minecraft.network.protocol.Packet;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.TeleportTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Whoever goes from the real world into its copy or back sees the same land, so their game is not told to throw everything away and show a loading screen. */
@Mixin(ServerPlayer.class)
abstract class ServerPlayerHopMixin implements Mirror.Works {
	private static final String TELEPORT = "teleport(Lnet/minecraft/world/level/portal/TeleportTransition;)Lnet/minecraft/server/level/ServerPlayer;";

	@Inject(method = TELEPORT, at = @At("HEAD"))
	private void season$arenaGoes(TeleportTransition to, CallbackInfoReturnable<ServerPlayer> ci) { Hop.begins((ServerPlayer) (Object) this, to); }

	/** The second one that is sent says "you are in another world now". */
	@Redirect(method = TELEPORT, at = @At(value = "INVOKE", target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;send(Lnet/minecraft/network/protocol/Packet;)V", ordinal = 1))
	private void season$arenaSameWorld(ServerGamePacketListenerImpl connection, Packet<?> respawn) { if (!Hop.quiet((ServerPlayer) (Object) this)) connection.send(respawn); }

	@Inject(method = TELEPORT, at = @At("RETURN"))
	private void season$arenaThere(TeleportTransition to, CallbackInfoReturnable<ServerPlayer> ci) { Hop.ends((ServerPlayer) (Object) this); }

	@Redirect(method = "createCommonSpawnInfo", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;dimension()Lnet/minecraft/resources/ResourceKey;"))
	private ResourceKey<Level> season$arenaName(ServerLevel level) { return Mirror.seen(level.dimension()); }
}
