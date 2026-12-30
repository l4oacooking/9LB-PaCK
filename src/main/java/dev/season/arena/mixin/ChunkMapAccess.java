package dev.season.arena.mixin;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.util.thread.BlockableEventLoop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Land that is in memory, also what is just being written to the disk, and the list of tasks a world works on while the server waits for its land. */
@Mixin(ChunkMap.class)
public interface ChunkMapAccess {
	@Accessor("mainThreadExecutor") BlockableEventLoop<Runnable> season$arena$tasks();
	@Accessor("pendingUnloads") Long2ObjectLinkedOpenHashMap<ChunkHolder> season$arena$leaving();
	@Accessor("visibleChunkMap") Long2ObjectLinkedOpenHashMap<ChunkHolder> season$arena$all();
}
