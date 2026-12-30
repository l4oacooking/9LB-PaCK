package dev.season.arena.mixin;

import dev.season.arena.Mirror;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.config.PrepareSpawnTask;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Nobody joins the copy of the world, also when the server crashed during a match and their file says that they stand in it. They join the real one, at the same place, and get their things back there.
 * The copy may be closed while they are still joining. Minecraft would then wait for the creatures around them until the end of time, and the whole server with it.
 */
@Mixin(PrepareSpawnTask.class)
abstract class PrepareSpawnTaskMixin {
	@ModifyVariable(method = "start", at = @At("STORE"))
	private ServerLevel season$arenaNotTheCopy(ServerLevel to) { return Mirror.is(to) ? to.getServer().overworld() : to; }
}
