package dev.season.api.mixin;

import dev.season.api.Backups;
import java.io.IOException;
import java.nio.file.Path;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Minecraft writes straight over the old file, so a power cut in that moment loses it. Files of other mods and of the game are left alone. */
@Mixin(DimensionDataStorage.class)
abstract class DimensionDataStorageMixin {
	@Redirect(method = "tryWrite", at = @At(value = "INVOKE", target = "Lnet/minecraft/nbt/NbtIo;writeCompressed(Lnet/minecraft/nbt/CompoundTag;Ljava/nio/file/Path;)V"))
	private void season$inOneStep(CompoundTag tag, Path file) throws IOException {
		if (Backups.ours(file)) Backups.write(tag, file); else NbtIo.writeCompressed(tag, file);
	}
}
