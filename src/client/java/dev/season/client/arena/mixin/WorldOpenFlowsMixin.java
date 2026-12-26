package dev.season.client.arena.mixin;

import com.mojang.serialization.Lifecycle;
import dev.season.arena.Arena;
import net.minecraft.client.gui.screens.worldselection.WorldOpenFlows;
import net.minecraft.server.WorldStem;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.WorldData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** A world with a dimension that is not Minecraft's own asks "experimental settings, make a backup?" every single time somebody opens it. Ours are no reason for that; anything of another mod still is. Servers never ask. */
@Mixin(WorldOpenFlows.class)
abstract class WorldOpenFlowsMixin {
	@Redirect(method = "openWorldCheckWorldStemCompatibility", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/storage/WorldData;worldGenSettingsLifecycle()Lcom/mojang/serialization/Lifecycle;"))
	private Lifecycle season$arenaNoWarning(WorldData data, LevelStorageSource.LevelStorageAccess access, WorldStem stem, PackRepository packs, Runnable cancel) {
		Lifecycle is = data.worldGenSettingsLifecycle();
		return is != Lifecycle.stable() && Arena.onlyOurs(stem.registries().compositeAccess()) ? Lifecycle.stable() : is;
	}
}
