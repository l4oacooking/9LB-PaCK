package dev.season.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.ToLongBiFunction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;

/** Everybody's money, in whole dollars. Server thread only. Money is only ever made by {@link #earn} and only destroyed by {@link #spend}. */
public final class Money {
	public static final long START = 100, MOST = 1_000_000_000_000L;
	private static final int HISTORY = 40;

	/** Where new or moved money comes from. */
	public enum Source { BANK, SHOP, JOB, BOUNTY, MISSION, PRIZE, FOUND, GIFT, REFUND }

	/** One line in a player's account. */
	public record Entry(long at, long amount, String why) {
		public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("at").forGetter(Entry::at), Codec.LONG.fieldOf("amount").forGetter(Entry::amount),
			Codec.STRING.fieldOf("why").forGetter(Entry::why)).apply(i, Entry::new));
	}

	/**
	 * @param earned everything ever earned, without gifts and refunds
	 * @param made the part of it that did not come from other players, so friends cannot raise it by paying each other in circles
	 */
	public record Account(long balance, long earned, long made, List<Entry> history) {
		public static final Codec<Account> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("balance").forGetter(Account::balance), Codec.LONG.optionalFieldOf("earned", 0L).forGetter(Account::earned),
			Codec.LONG.optionalFieldOf("made", 0L).forGetter(Account::made), Entry.CODEC.listOf().optionalFieldOf("history", List.of()).forGetter(Account::history)).apply(i, Account::new));
	}

	/** Keeps back a part of what somebody earns, like the bank does for a loan. Returns how much it kept (and has dealt with itself). */
	@FunctionalInterface public interface Keeper { long keep(MinecraftServer server, UUID player, long amount, Source source); }

	private static final Store<Map<UUID, Account>> ACCOUNTS = new Store<>("money", Codec.unboundedMap(UUIDUtil.STRING_CODEC, Account.CODEC), Map::of);
	private static final List<Keeper> KEEPERS = new ArrayList<>();
	private static final List<BiConsumer<MinecraftServer, UUID>> CHANGED = new ArrayList<>();
	private static final List<ToLongBiFunction<MinecraftServer, UUID>> DEBTS = new ArrayList<>();

	private Money() {}

	public static void init() {}

	public static void addKeeper(Keeper keeper) { KEEPERS.add(keeper); }
	/** Told whenever somebody's balance has changed. */
	public static void onChange(BiConsumer<MinecraftServer, UUID> what) { CHANGED.add(what); }

	/** Something that players can owe. It counts against {@link #wealth}. */
	public static void addDebt(ToLongBiFunction<MinecraftServer, UUID> owes) { DEBTS.add(owes); }
	/** How rich somebody really is: what they have without what they owe, never below 0. */
	public static long wealth(MinecraftServer server, UUID player) {
		long left = balance(server, player);
		for (ToLongBiFunction<MinecraftServer, UUID> d : DEBTS) left -= d.applyAsLong(server, player);
		return Math.max(0, left);
	}

	public static Account account(MinecraftServer server, UUID player) { return ACCOUNTS.get(server).getOrDefault(player, new Account(START, 0, 0, List.of())); }
	public static long balance(MinecraftServer server, UUID player) { return account(server, player).balance; }
	public static boolean has(MinecraftServer server, UUID player, long amount) { return amount >= 0 && balance(server, player) >= amount; }

	/** New money for a player: sold to the bank, a prize, a job. Returns what they really got, which is less while they owe the bank. */
	public static long earn(MinecraftServer server, UUID player, long amount, Source source, String why) {
		if (amount <= 0) return 0;
		long got = amount - kept(server, player, amount, source);
		change(server, player, got, source != Source.GIFT && source != Source.REFUND ? amount : 0, source == Source.BANK || source == Source.JOB || source == Source.MISSION || source == Source.FOUND ? amount : 0, why);
		return got;
	}

	/** Takes money out of the world. False, and nothing happens, if they do not have it. */
	public static boolean spend(MinecraftServer server, UUID player, long amount, String why) {
		if (amount < 0 || !has(server, player, amount)) return false;
		if (amount > 0) change(server, player, -amount, 0, 0, why);
		return true;
	}

	/** From one player to another. False, and nothing happens, if they do not have it. */
	public static boolean pay(MinecraftServer server, UUID from, UUID to, long amount, Source source, String whyFrom, String whyTo) { return payOut(server, from, to, amount, source, whyFrom, whyTo) >= 0; }

	/** Like {@link #pay}, but says how much arrived on the other side, which is less while they owe the bank. -1 = they do not have it, and nothing happened. */
	public static long payOut(MinecraftServer server, UUID from, UUID to, long amount, Source source, String whyFrom, String whyTo) {
		if (amount <= 0 || from.equals(to) || !has(server, from, amount)) return -1;
		change(server, from, -amount, 0, 0, whyFrom);
		return earn(server, to, amount, source, whyTo);
	}

	private static long kept(MinecraftServer server, UUID player, long amount, Source source) {
		long kept = 0;
		if (source != Source.GIFT && source != Source.REFUND) for (Keeper k : KEEPERS) kept += Math.clamp(k.keep(server, player, amount - kept, source), 0, amount - kept);
		return kept;
	}

	private static void change(MinecraftServer server, UUID player, long by, long earned, long made, String why) {
		Account a = account(server, player);
		List<Entry> history = new ArrayList<>(a.history);
		history.addFirst(new Entry(Clock.now(server), by, why));
		while (history.size() > HISTORY) history.removeLast();
		Map<UUID, Account> all = new HashMap<>(ACCOUNTS.get(server));
		all.put(player, new Account(Math.clamp(a.balance + by, 0, MOST), Math.min(a.earned + earned, MOST), Math.min(a.made + made, MOST), List.copyOf(history)));
		ACCOUNTS.set(server, all);
		CHANGED.forEach(c -> c.accept(server, player));
	}

	/** 1250 becomes "$1,250". */
	public static String text(long amount) { return (amount < 0 ? "-$" : "$") + String.format(java.util.Locale.ROOT, "%,d", Math.abs(amount)); }
}
