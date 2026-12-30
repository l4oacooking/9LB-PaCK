package dev.season.arena.mixin;

import dev.season.arena.Mirror;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Where the copy of the world gets its land from: instead of a file of its own, the same piece of the real world. */
@Mixin(SimpleRegionStorage.class)
abstract class SimpleRegionStorageMixin implements Mirror.Works {
	private boolean season$arena() { return ((SimpleRegionStorage) (Object) this).storageInfo().dimension() == Mirror.key(); }

	@Inject(method = "read", at = @At("HEAD"), cancellable = true, require = 1)
	private void season$arenaRead(ChunkPos pos, CallbackInfoReturnable<CompletableFuture<Optional<CompoundTag>>> ci) {
		if (!season$arena()) return;
		CompletableFuture<Optional<CompoundTag>> is = Mirror.read((SimpleRegionStorage) (Object) this, pos);
		if (is != null) ci.setReturnValue(is);
	}

	@Inject(method = "write(Lnet/minecraft/world/level/ChunkPos;Ljava/util/function/Supplier;)Ljava/util/concurrent/CompletableFuture;", at = @At("HEAD"), cancellable = true, require = 1)
	private void season$arenaWrite(ChunkPos pos, Supplier<CompoundTag> what, CallbackInfoReturnable<CompletableFuture<Void>> ci) {
		if (season$arena() && !Mirror.writes((SimpleRegionStorage) (Object) this, pos)) ci.setReturnValue(CompletableFuture.completedFuture(null));
	}
}
