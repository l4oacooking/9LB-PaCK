package dev.season.api;

import java.nio.file.Path;
import net.minecraft.server.MinecraftServer;

/** What only the core may do, for its tests. */
public final class Reopened {
	private Reopened() {}

	/** What a server would find that starts now. */
	public static <T> T read(MinecraftServer server, Store<T> store) { return store.reread(server); }
	public static Path folder(MinecraftServer server) { return Backups.folder(server); }
	public static void copy(MinecraftServer server) { Backups.copy(Backups.folder(server)); }
}
