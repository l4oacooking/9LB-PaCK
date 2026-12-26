package dev.season.api;

import com.mojang.serialization.Codec;
import dev.season.Season;
import java.util.function.Supplier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.DimensionDataStorage;

/**
 * One value that is saved with the world. Server thread only.
 * <pre>static final Store&lt;Map&lt;UUID, Long&gt;&gt; DEBTS = new Store&lt;&gt;("bank_debts", Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG), Map::of);</pre>
 * Keep unchangeable values in it and replace them with {@link #set}. Fields added later need a default ({@code optionalFieldOf}), so old worlds still load.
 */
public final class Store<T> {
	private static final class Box<T> extends SavedData {
		T value;
		Box(T value) { this.value = value; }
	}

	private final SavedDataType<Box<T>> type;

	public Store(String name, Codec<T> codec, Supplier<T> fresh) {
		type = new SavedDataType<>(Season.ID + "_" + name, () -> new Box<>(fresh.get()), codec.xmap(Box::new, b -> b.value), DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
	}

	private Box<T> box(MinecraftServer server) { return box(server, server.overworld().getDataStorage()); }

	private Box<T> box(MinecraftServer server, DimensionDataStorage storage) {
		Box<T> box = storage.get(type);
		if (box != null) return box;
		// Minecraft would quietly start with nothing, also when there is a file that cannot be read.
		box = Backups.rescue(server, storage, type);
		if (box == null) box = type.constructor().get();
		storage.set(type, box);
		return box;
	}

	/** What a server would find that starts now. For tests. */
	T reread(MinecraftServer server) { return box(server, new DimensionDataStorage(Backups.folder(server), server.getFixerUpper(), server.registryAccess())).value; }

	public T get(MinecraftServer server) { return box(server).value; }

	public void set(MinecraftServer server, T value) {
		Box<T> box = box(server);
		box.value = value;
		box.setDirty();
	}
}
