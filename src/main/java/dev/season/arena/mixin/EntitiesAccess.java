package dev.season.arena.mixin;

import net.minecraft.world.level.entity.EntityPersistentStorage;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The way to the files with the creatures of a world, second step. */
@Mixin(PersistentEntitySectionManager.class)
public interface EntitiesAccess {
	@Accessor("permanentStorage") EntityPersistentStorage<?> season$arena$files();
}
