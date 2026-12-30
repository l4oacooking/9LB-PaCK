package dev.season.arena.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The way to the files with the creatures of a world, first step. */
@Mixin(ServerLevel.class)
public interface LevelAccess {
	@Accessor("entityManager") PersistentEntitySectionManager<Entity> season$arena$entities();
}
