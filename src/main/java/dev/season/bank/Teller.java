package dev.season.bank;

import com.mojang.serialization.Codec;
import dev.season.Season;
import dev.season.api.Away;
import dev.season.api.Money;
import dev.season.api.Net;
import dev.season.api.Store;
import dev.season.bank.BankNet.Counter;
import dev.season.bank.BankNet.Line;
import dev.season.bank.BankNet.Rate;
import dev.season.bank.BankNet.Why;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Buys things at the counter. Everything is worked out and checked here at the moment of the deal; the menu only shows what the teller says. */
public final class Teller {
	private record Kind(Item item, Why why) {}
	/** Everything that can make a price fall or change what is in the menu. Working out all prices takes much longer than comparing this. */
	private record Seen(Map<Kind, Integer> pockets, int version, Wish wish, double crowd, long balance, long owes) {}
	private record Visit(BlockPos pos, Seen seen, Counter last, int tick) {}
	/** Prices also rise by themselves while old sales are forgotten: an open menu shows that after so many ticks. */
	private static final int RENEW = 100;

	/** What is left below a whole dollar, kept for the next sale, so selling one by one brings the same as all at once. In millionths. */
	private static final Store<Map<UUID, Long>> CENTS = new Store<>("bank_cents", Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG), Map::of);
	private static final Map<UUID, Visit> VISITS = new HashMap<>();
	/** Everything else on an item, like a name or enchantments, makes it something of its own that the bank does not take by accident. */
	private static final Set<DataComponentType<?>> USUAL = Set.of(DataComponents.DAMAGE, DataComponents.REPAIR_COST, DataComponents.INSTRUMENT);

	private Teller() {}

	private static boolean plain(ItemStack s) { return s.getComponentsPatch().entrySet().stream().allMatch(e -> USUAL.contains(e.getKey())); }
	static Why why(ItemStack s) { return Rates.form(s.getItem()) == null ? Why.CRAFTED : plain(s) ? Why.BUYS : Why.SPECIAL; }
	public static long cents(MinecraftServer server, UUID player) { return CENTS.get(server).getOrDefault(player, 0L); }

	/** Only for real, living players in the real world. */
	static boolean may(ServerPlayer p) { return p.isAlive() && !p.isSpectator() && !Away.is(p); }

	public static void open(ServerPlayer p, BlockPos pos) {
		if (Away.is(p)) { p.displayClientMessage(Component.literal("The bank buys nothing during a tournament."), true); return; }
		if (!at(p, pos)) return;
		Counter state = look(p, pos, true);
		VISITS.put(p.getUUID(), new Visit(pos, seen(p), state, p.level().getServer().getTickCount()));
		Net.send(p, state);
	}

	static void leave(ServerPlayer p) { VISITS.remove(p.getUUID()); }
	static void closed() { VISITS.clear(); }

	private static boolean at(ServerPlayer p, BlockPos pos) { return may(p) && Net.near(p, pos) && p.level().getBlockState(pos).is(Bank.COUNTER); }

	/** Renews what open menus show when it has changed, and closes them when the counter is gone. */
	static void tick(MinecraftServer server) {
		for (Map.Entry<UUID, Visit> e : List.copyOf(VISITS.entrySet())) {
			ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
			BlockPos pos = e.getValue().pos;
			if (p == null) { VISITS.remove(e.getKey()); continue; }
			if (!at(p, pos)) { VISITS.remove(e.getKey()); Net.send(p, new BankNet.Shut(pos)); continue; }
			renew(p);
		}
	}

	private static void renew(ServerPlayer p) {
		Visit v = VISITS.get(p.getUUID());
		if (v == null) return;
		Seen seen = seen(p);
		int tick = p.level().getServer().getTickCount();
		if (seen.equals(v.seen) && tick - v.tick < RENEW) return;
		Counter state = look(p, v.pos, false);
		VISITS.put(p.getUUID(), new Visit(v.pos, seen, state, tick));
		if (!state.equals(v.last)) Net.send(p, state);
	}

	private static Seen seen(ServerPlayer p) {
		MinecraftServer server = p.level().getServer();
		return new Seen(pockets(p), Rates.version, Rates.wish(server), Rates.crowd(server), Money.balance(server, p.getUUID()), Loans.owes(server, p.getUUID()));
	}

	/** How many of what is in the inventory. Not the phone: everybody has one and nobody wants to sell it. */
	private static Map<Kind, Integer> pockets(ServerPlayer p) {
		Map<Kind, Integer> out = new LinkedHashMap<>();
		for (ItemStack s : p.getInventory().getNonEquipmentItems()) if (!s.isEmpty() && !s.is(Season.PHONE)) out.merge(new Kind(s.getItem(), why(s)), s.getCount(), Integer::sum);
		return out;
	}

	/** What is in the player's pockets and what it would bring. */
	public static Counter look(ServerPlayer p, BlockPos pos, boolean open) {
		MinecraftServer server = p.level().getServer();
		List<Line> lines = new ArrayList<>();
		Map<String, Rate> rates = new LinkedHashMap<>();
		pockets(p).forEach((k, n) -> {
			if (k.why != Why.BUYS) { lines.add(new Line(k.item, n, k.why, 0, 0, 0)); return; }
			Rates.Form f = Rates.form(k.item);
			Thing t = f.thing();
			lines.add(new Line(k.item, n, k.why, Rates.worth(server, t, f.pieces()), Rates.worth(server, t, (long) f.pieces() * Math.min(n, stack(k.item))), Rates.worth(server, t, (long) f.pieces() * n)));
			rates.computeIfAbsent(t.id(), id -> new Rate(id, Rates.sold(server, t), Rates.depth(server, t), Rates.wanted(server, t), 0, Rate.NONE));
		});
		lines.sort(Comparator.comparing(Line::why).thenComparing(Comparator.comparingLong(Line::allWorth).reversed()));
		return new Counter(pos, open, List.copyOf(lines), List.copyOf(rates.values()), worth(server, pieces(everything(p))), cents(server, p.getUUID()), Money.balance(server, p.getUUID()), Loans.owes(server, p.getUUID()));
	}

	static int stack(Item item) { return new ItemStack(item).getMaxStackSize(); }

	/** How many of the item in each place of the inventory go away. The hotbar comes last. */
	private static Map<Integer, Integer> places(ServerPlayer p, Item item, int most) {
		Map<Integer, Integer> out = new LinkedHashMap<>();
		int size = Inventory.INVENTORY_SIZE;
		for (int i = 0; i < size && most > 0; i++) {
			int slot = (i + Inventory.getSelectionSize()) % size;
			ItemStack s = p.getInventory().getItem(slot);
			if (!s.is(item) || why(s) != Why.BUYS) continue;
			int n = Math.min(most, s.getCount());
			out.put(slot, n);
			most -= n;
		}
		return out;
	}

	/** Rare finds are sold one by one, so nobody loses their elytra with a click on "everything". */
	private static Map<Item, Integer> everything(ServerPlayer p) {
		Map<Item, Integer> out = new LinkedHashMap<>();
		for (ItemStack s : p.getInventory().getNonEquipmentItems()) if (!s.isEmpty() && why(s) == Why.BUYS && !Rates.form(s.getItem()).thing().rare()) out.merge(s.getItem(), s.getCount(), Integer::sum);
		return out;
	}

	private static Map<Thing, Long> pieces(Map<Item, Integer> items) {
		Map<Thing, Long> out = new LinkedHashMap<>();
		items.forEach((i, n) -> out.merge(Rates.form(i).thing(), (long) n * Rates.form(i).pieces(), Long::sum));
		return out;
	}

	private static long worth(MinecraftServer server, Map<Thing, Long> pieces) { return pieces.entrySet().stream().mapToLong(e -> Rates.worth(server, e.getKey(), e.getValue())).sum(); }

	public static void sell(ServerPlayer p, BankNet.Sell m) {
		if (!at(p, m.pos())) return;
		String no = trade(p, m);
		if (no != null) Net.send(p, new BankNet.Say(no, true, 0));
		renew(p);
	}

	/** The sale itself, in one step: check all, take the things, then pay. Returns why not, or null if it went through. */
	private static String trade(ServerPlayer p, BankNet.Sell m) {
		MinecraftServer server = p.level().getServer();
		UUID id = p.getUUID();
		Map<Item, Integer> what = new LinkedHashMap<>();
		if (m.item().isEmpty()) what.putAll(everything(p));
		else {
			int n = places(p, m.item().get(), m.all() ? Integer.MAX_VALUE : stack(m.item().get())).values().stream().mapToInt(i -> i).sum();
			if (n > 0) what.put(m.item().get(), n);
		}
		if (what.isEmpty()) return "You have none of that left";
		Map<Thing, Long> pieces = pieces(what);
		long worth = worth(server, pieces);
		if (worth < m.seen()) return "The price just fell. Nothing was sold.";

		what.forEach((item, n) -> places(p, item, n).forEach((slot, k) -> p.getInventory().removeItem(slot, k)));
		p.getInventory().setChanged();
		Rates.sell(server, pieces);
		Curve.Pay pay = Curve.pay(worth, cents(server, id));
		long loan = Math.min(pay.dollars(), Loans.owes(server, id));
		Map<UUID, Long> cents = new HashMap<>(CENTS.get(server));
		cents.put(id, pay.rest());
		CENTS.set(server, Map.copyOf(cents));
		String sold = what.size() == 1 ? what.entrySet().iterator().next().getValue() + " " + Rates.name(what.keySet().iterator().next()) : what.size() + " kinds of things";
		Money.earn(server, id, pay.dollars(), Money.Source.BANK, "Sold " + sold + (loan > 0 ? ", " + Money.text(loan) + " to the loan" : ""));

		p.level().playSound(null, m.pos(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, .5f, 1.5f);
		p.level().playSound(null, m.pos(), SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, .7f, 1.7f);
		Net.send(p, new BankNet.Say((what.size() == 1 ? "Sold for " : what.size() + " kinds sold for ") + text(worth) + "." + (loan > 0 ? " " + Money.text(loan) + " went to your loan." : ""), false, worth));
		return null;
	}

	/** Millionths of a dollar as text: with cents below $100. */
	public static String text(long worth) {
		if (worth > 0 && worth < Curve.DOLLAR / 100) return "under $0.01";
		return worth < 100 * Curve.DOLLAR ? String.format(java.util.Locale.ROOT, "$%.2f", Math.floor(worth / 10_000.0) / 100) : Money.text(worth / Curve.DOLLAR);
	}
}
