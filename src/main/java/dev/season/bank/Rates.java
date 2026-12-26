package dev.season.bank;

import com.mojang.serialization.Codec;
import dev.season.Season;
import dev.season.api.Clock;
import dev.season.api.Prices;
import dev.season.api.Store;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** The bank's prices in a running world: what was sold lately, what the bank needs right now and how many play. */
public final class Rates implements Prices.Source {
	/** An item the bank buys, and how many pieces of its thing it is. */
	public record Form(Thing thing, int pieces) {}

	public static final PriceTable TABLE = PriceTable.load();
	/** The curve of the last 5 game days has this many points. */
	static final int POINTS = 41;
	private static final Map<Item, Form> FORMS = new HashMap<>();
	private static final Store<Map<String, List<Lot>>> SALES = new Store<>("bank_sales", Codec.unboundedMap(Codec.STRING, Lot.CODEC.listOf()), Map::of);
	private static final Store<List<Wish>> WISHES = new Store<>("bank_wishes", Wish.CODEC.listOf(), List::of);
	/** When everybody was last playing. */
	private static final Store<Map<UUID, Long>> SEEN = new Store<>("bank_seen", Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG), Map::of);

	/** Goes up when prices jump, so open menus know. */
	static int version;

	static void init() {
		for (Thing t : TABLE.things()) t.pieces().forEach((id, n) -> BuiltInRegistries.ITEM.getOptional(Identifier.withDefaultNamespace(id))
			.ifPresentOrElse(i -> FORMS.put(i, new Form(t, n)), () -> Season.LOG.warn("prices.json: this Minecraft has no item {}", id)));
		Prices.from(new Rates());
	}

	/** Or null if the bank does not buy it. */
	public static Form form(Item item) { return FORMS.get(item); }
	/** The form a thing is named and drawn after. */
	public static Item main(Thing t) { return BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(t.main())); }
	public static String title(Thing t) { return t.name().isEmpty() ? name(main(t)) : t.name(); }
	public static String name(Item i) { return new ItemStack(i).getHoverName().getString(); }

	@Override public double base(Item item) { Form f = form(item); return f == null ? 0 : f.thing.piecePrice() * f.pieces; }
	@Override public double now(MinecraftServer server, Item item) { Form f = form(item); return f == null ? 0 : (double) worth(server, f.thing, f.pieces) / Curve.DOLLAR; }

	/** How many play: everybody who was here in the last 5 game days. */
	static double crowd(MinecraftServer server) {
		long since = Clock.now(server) - (long) (Curve.GONE_DAYS * Clock.DAY);
		return Curve.crowd((int) SEEN.get(server).values().stream().filter(t -> t >= since).count());
	}

	static List<Lot> lots(MinecraftServer server, Thing t) { return SALES.get(server).getOrDefault(t.id(), List.of()); }
	static double sold(MinecraftServer server, Thing t) { return Lot.sold(lots(server, t), Clock.now(server)); }
	static double depth(MinecraftServer server, Thing t) { return t.pieceDepth() * crowd(server); }
	/** The usual price of one piece, doubled while the bank needs it. */
	static double piecePrice(MinecraftServer server, Thing t) { return t.piecePrice() * (wanted(server, t) ? 2 : 1); }

	/** What so many pieces would bring right now, in millionths of a dollar. */
	public static long worth(MinecraftServer server, Thing t, long pieces) { return Curve.worth(piecePrice(server, t), depth(server, t), sold(server, t), pieces); }

	static void sell(MinecraftServer server, Map<Thing, Long> pieces) {
		Map<String, List<Lot>> all = new HashMap<>(SALES.get(server));
		pieces.forEach((t, n) -> all.put(t.id(), Lot.add(all.getOrDefault(t.id(), List.of()), Clock.now(server), n)));
		SALES.set(server, Map.copyOf(all));
		version++;
	}

	static List<Wish> wishes(MinecraftServer server) { return WISHES.get(server); }
	/** What the bank needs now, or null. */
	static Wish wish(MinecraftServer server) {
		List<Wish> all = WISHES.get(server);
		return all.isEmpty() || !all.getLast().at(Clock.now(server)) || TABLE.thing(all.getLast().thing()) == null ? null : all.getLast();
	}
	static boolean wanted(MinecraftServer server, Thing t) { Wish w = wish(server); return w != null && w.thing().equals(t.id()); }

	/** Starts a new wish if it is time, and returns it. */
	static Wish nextWish(MinecraftServer server) {
		List<Wish> past = WISHES.get(server);
		long now = Clock.now(server);
		if (!Wish.due(past, now)) return null;
		List<Wish> next = Wish.next(past, TABLE, now, server.overworld().getRandom()::nextInt);
		if (next == past) return null;
		WISHES.set(server, next);
		version++;
		return next.getLast();
	}

	static void seen(MinecraftServer server) {
		Map<UUID, Long> all = new HashMap<>(SEEN.get(server));
		for (ServerPlayer p : server.getPlayerList().getPlayers()) all.put(p.getUUID(), Clock.now(server));
		SEEN.set(server, Map.copyOf(all));
	}

	/** The price of the last 5 game days in hundredths of the usual one, oldest first. */
	static byte[] curve(MinecraftServer server, Thing t) {
		List<Lot> lots = lots(server, t);
		long now = Clock.now(server);
		double depth = depth(server, t);
		byte[] out = new byte[POINTS];
		for (int i = 0; i < POINTS; i++) {
			long time = now - (long) (Curve.GONE_DAYS * Clock.DAY) * (POINTS - 1 - i) / (POINTS - 1);
			boolean twice = WISHES.get(server).stream().anyMatch(w -> w.at(time, t.id()));
			out[i] = (byte) Math.round(100 * Curve.part(Lot.sold(lots, time), depth) * (twice ? 2 : 1));
		}
		return out;
	}
}
