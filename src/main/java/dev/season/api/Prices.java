package dev.season.api;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;

/** What things are worth at the bank. The part {@code bank} answers; without it nothing has a price. */
public final class Prices {
	public interface Source {
		/** The usual price of one piece in dollars, with cents as fractions; 0 = the bank does not buy it. */
		double base(Item item);
		/** What the next single piece would bring right now. */
		double now(MinecraftServer server, Item item);
	}

	private static Source source = new Source() {
		@Override public double base(Item item) { return 0; }
		@Override public double now(MinecraftServer server, Item item) { return 0; }
	};

	private Prices() {}

	public static void from(Source s) { source = s; }
	public static double base(Item item) { return source.base(item); }
	public static double now(MinecraftServer server, Item item) { return source.now(server, item); }
}
