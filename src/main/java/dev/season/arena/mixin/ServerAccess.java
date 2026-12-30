package dev.season.arena.mixin;

import java.util.Map;
import java.util.concurrent.Executor;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What a server makes its worlds with. Neither Minecraft nor Fabric can add a world while the server runs. */
@Mixin(MinecraftServer.class)
public interface ServerAccess {
	@Accessor("levels") Map<ResourceKey<Level>, ServerLevel> season$arena$levels();
	@Accessor("executor") Executor season$arena$executor();
	@Accessor("storageSource") LevelStorageSource.LevelStorageAccess season$arena$storage();
}
