package dev.season.jobs;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.api.Give;
import dev.season.api.Money;
import dev.season.api.Notify;
import dev.season.api.Players;
import dev.season.api.Prices;
import dev.season.api.Store;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;

/** Orders from players to players. The money is put aside when an order is written, so whoever delivers is always paid. */
public final class Orders {
	/** What one person can keep an eye on. */
	public static final int EACH = 30;
	private static final long QUIET = 60 * 20;

	record Book(long next, List<Order> orders) {}
	private static final Codec<Order> ORDER = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("id").forGetter(Order::id), UUIDUtil.STRING_CODEC.fieldOf("poster").forGetter(Order::poster),
		Codec.STRING.fieldOf("item").forGetter(Order::item), Codec.INT.fieldOf("count").forGetter(Order::count), Codec.INT.optionalFieldOf("delivered", 0).forGetter(Order::delivered),
		Codec.LONG.fieldOf("pay").forGetter(Order::pay)).apply(i, Order::new));
	static final Codec<Book> BOOK = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("next").forGetter(Book::next), ORDER.listOf().fieldOf("orders").forGetter(Book::orders)).apply(i, Book::new));
	private static final Store<Book> BOOKS = new Store<>("jobs_orders", BOOK, () -> new Book(1, List.of()));

	/** One name for many different things, or nothing a player can ever have. */
	private static final Set<Item> NEVER = Set.of(Items.AIR, Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION, Items.TIPPED_ARROW, Items.ENCHANTED_BOOK, Items.WRITTEN_BOOK, Items.FILLED_MAP, Items.SUSPICIOUS_STEW,
		Items.PLAYER_HEAD, Items.GOAT_HORN, Items.OMINOUS_BOTTLE, Items.COMMAND_BLOCK, Items.CHAIN_COMMAND_BLOCK, Items.REPEATING_COMMAND_BLOCK, Items.COMMAND_BLOCK_MINECART, Items.BARRIER, Items.LIGHT, Items.STRUCTURE_BLOCK,
		Items.STRUCTURE_VOID, Items.JIGSAW, Items.DEBUG_STICK, Items.KNOWLEDGE_BOOK, Items.BEDROCK, Items.END_PORTAL_FRAME, Items.SPAWNER, Items.TRIAL_SPAWNER, Items.VAULT, Items.REINFORCED_DEEPSLATE, Items.TEST_BLOCK,
		Items.TEST_INSTANCE_BLOCK, Items.FARMLAND, Items.DIRT_PATH, Items.BUDDING_AMETHYST, Items.CHORUS_PLANT, Items.PETRIFIED_OAK_SLAB, Items.FROGSPAWN);

	/** When somebody last told everybody about a new order. Only for being quiet, so it need not be saved. */
	private static final Map<UUID, Integer> TOLD = new HashMap<>();

	private Orders() {}

	static void clear() { TOLD.clear(); }

	/** Whether this can be ordered. Things of this mod can, if they stack: the others have a story of their own. */
	public static boolean allowed(Item item) {
		if (item instanceof SpawnEggItem || NEVER.contains(item)) return false;
		return BuiltInRegistries.ITEM.getKey(item).getNamespace().equals("minecraft") || item.getDefaultMaxStackSize() > 1;
	}

	public static List<Order> all(MinecraftServer server) { return BOOKS.get(server).orders; }
	public static Order get(MinecraftServer server, long id) { return all(server).stream().filter(o -> o.id() == id).findFirst().orElse(null); }
	/** The item, or air if its mod is gone. */
	static Item item(Order o) { return BuiltInRegistries.ITEM.getOptional(Identifier.parse(o.item())).orElse(Items.AIR); }
	/** "5 stacks of Sand", but "32 Ender Pearl": 64 of those are not one stack. */
	public static String text(Item item, int count) { return (item.getDefaultMaxStackSize() == 64 ? Kind.count(count) : String.format(java.util.Locale.ROOT, "%,d ", count)) + name(item); }
	static String name(Item item) { return new ItemStack(item).getHoverName().getString(); }

	private static void replace(MinecraftServer server, Order old, Order now) {
		Book book = BOOKS.get(server);
		List<Order> list = new ArrayList<>(book.orders);
		int at = list.indexOf(old);
		if (now == null) list.remove(at); else list.set(at, now);
		BOOKS.set(server, new Book(book.next, List.copyOf(list)));
	}

	public static JobsNet.Say post(ServerPlayer p, Item item, int count, long pay) {
		MinecraftServer server = p.level().getServer();
		if (!Jobs.free(p)) return Jobs.NOT_NOW;
		if (!allowed(item)) return new JobsNet.Say("This cannot be ordered.", true, false);
		if (count < 1 || count > Order.MOST) return new JobsNet.Say("Order between 1 and " + String.format(java.util.Locale.ROOT, "%,d", Order.MOST) + " pieces.", true, false);
		if (pay < 1) return new JobsNet.Say("Offer at least $1, nobody works for nothing.", true, false);
		if (all(server).stream().filter(o -> o.poster().equals(p.getUUID())).count() >= EACH) return new JobsNet.Say("You have " + EACH + " open orders. Take one back first.", true, false);
		String text = text(item, count);
		if (!Money.spend(server, p.getUUID(), pay, "Order: " + text)) return new JobsNet.Say("You do not have " + Money.text(pay) + ".", true, false);
		Book book = BOOKS.get(server);
		List<Order> list = new ArrayList<>(book.orders);
		list.addFirst(new Order(book.next, p.getUUID(), BuiltInRegistries.ITEM.getKey(item).toString(), count, 0, pay));
		BOOKS.set(server, new Book(book.next + 1, List.copyOf(list)));
		Integer before = TOLD.get(p.getUUID());
		if (before == null || server.getTickCount() - before >= QUIET) {
			TOLD.put(p.getUUID(), server.getTickCount());
			for (ServerPlayer other : List.copyOf(server.getPlayerList().getPlayers())) if (other != p) Notify.send(other, "jobs", p.getGameProfile().name() + " pays " + Money.text(pay), "for " + text);
		}
		return new JobsNet.Say("Your order hangs on the board. The money is put aside.", false, true);
	}

	/** @param expected the pay the menu showed for this many */
	public static JobsNet.Say bring(ServerPlayer p, long id, int count, long expected) {
		MinecraftServer server = p.level().getServer();
		if (!Jobs.free(p)) return Jobs.NOT_NOW;
		Order o = get(server, id);
		if (o == null) return new JobsNet.Say("Somebody was faster, or it was taken back.", true, true);
		if (o.poster().equals(p.getUUID())) return new JobsNet.Say("This is your own order.", true, false);
		Item item = item(o);
		if (count < 1 || item == Items.AIR) return new JobsNet.Say("Nothing to deliver.", true, false);
		if (count > o.left() || o.payFor(count) < expected) return new JobsNet.Say("Somebody has delivered meanwhile. Look again.", true, false);
		if (!Goals.take(p, s -> Goals.plain(s) && s.is(item), count)) return new JobsNet.Say("You do not carry so many.", true, false);
		long pay = o.payFor(count);
		Order now = o.brought(count);
		replace(server, o, now.left() == 0 ? null : now);
		ServerPlayer here = Players.online(server, o.poster());
		boolean full = here != null && Jobs.free(here) && Goals.room(here.getInventory(), item) < count;
		for (int rest = count; rest > 0; ) {
			int n = Math.min(rest, item.getDefaultMaxStackSize());
			Give.to(server, o.poster(), new ItemStack(item, n));
			rest -= n;
		}
		String text = text(item, count), who = p.getGameProfile().name();
		long got = Money.earn(server, p.getUUID(), pay, Money.Source.SHOP, "Delivered to " + Players.name(server, o.poster()) + ": " + text);
		Notify.send(server, o.poster(), "jobs", now.left() == 0 ? "Your order is complete" : who + " has delivered", full ? "Your pockets are full, the rest comes when there is room" : now.left() == 0 ? who + " brought " + text : text + ", " + now.left() + " still missing");
		return new JobsNet.Say("Delivered. " + Money.text(got) + " for you.", false, now.left() == 0);
	}

	public static JobsNet.Say takeBack(ServerPlayer p, long id) {
		MinecraftServer server = p.level().getServer();
		if (!Jobs.free(p)) return Jobs.NOT_NOW;
		Order o = get(server, id);
		if (o == null || !o.poster().equals(p.getUUID())) return new JobsNet.Say("This order is already gone.", true, true);
		replace(server, o, null);
		Money.earn(server, p.getUUID(), o.rest(), Money.Source.REFUND, "Order taken back: " + name(item(o)));
		return new JobsNet.Say("Taken back. " + Money.text(o.rest()) + " returned.", false, true);
	}

	static List<JobsNet.OrderView> views(ServerPlayer reader) {
		MinecraftServer server = reader.level().getServer();
		// To the cent is enough, or the list would be sent again after every small sale.
		return all(server).stream().filter(o -> item(o) != Items.AIR || o.poster().equals(reader.getUUID())).map(o -> new JobsNet.OrderView(o.id(), Players.name(server, o.poster()), o.poster().equals(reader.getUUID()), item(o), o.count(),
			o.delivered(), o.pay(), Math.round(Prices.now(server, item(o)) * 100) / 100.0)).toList();
	}
}
