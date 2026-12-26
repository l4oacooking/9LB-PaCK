package dev.season.concerts;

import dev.season.Season;
import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import net.minecraft.SharedConstants;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;

/** Minecraft's own classes for unit tests, without a running game. Parts share no test code, so this is the same as in the other parts. */
final class Mc {
	private Mc() {}

	static synchronized void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		try {
			// Loading the class Season registers the phone, but by now the list of items is closed. In the game Fabric keeps it open for mods.
			Field frozen = MappedRegistry.class.getDeclaredField("frozen"), loose = MappedRegistry.class.getDeclaredField("unregisteredIntrusiveHolders");
			frozen.setAccessible(true);
			loose.setAccessible(true);
			boolean was = frozen.getBoolean(BuiltInRegistries.ITEM);
			if (was) { frozen.setBoolean(BuiltInRegistries.ITEM, false); loose.set(BuiltInRegistries.ITEM, new IdentityHashMap<>()); }
			Season.id("x");
			if (was) { loose.set(BuiltInRegistries.ITEM, null); frozen.setBoolean(BuiltInRegistries.ITEM, true); }
		} catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
	}
}
