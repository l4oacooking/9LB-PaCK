package dev.season.arena.mixin;

import net.minecraft.world.level.chunk.storage.EntityStorage;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The way to the files with the creatures of a world, last step. */
@Mixin(EntityStorage.class)
public interface EntityStorageAccess {
	@Accessor("simpleRegionStorage") SimpleRegionStorage season$arena$region();
}
