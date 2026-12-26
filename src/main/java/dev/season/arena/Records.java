package dev.season.arena;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.api.Clock;
import dev.season.api.Money;
import dev.season.api.Players;
import dev.season.api.Store;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;

/** What stays when a tournament is over: who won, who is the best, and whose money is in the pot. */
final class Records {
	/** Nobody scrolls further back than some evenings. */
	private static final int KEPT = 60;

	record Result(long at, String game, String title, List<UUID> winners, int players, long prize) {
		static final Codec<Result> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("at").forGetter(Result::at), Codec.STRING.fieldOf("game").forGetter(Result::game), Codec.STRING.fieldOf("title").forGetter(Result::title),
			UUIDUtil.STRING_CODEC.listOf().fieldOf("winners").forGetter(Result::winners), Codec.INT.fieldOf("players").forGetter(Result::players), Codec.LONG.fieldOf("prize").forGetter(Result::prize)).apply(i, Result::new));
	}
	record Tally(int won, int played, long money) {
		static final Codec<Tally> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("won").forGetter(Tally::won), Codec.INT.fieldOf("played").forGetter(Tally::played), Codec.LONG.fieldOf("money").forGetter(Tally::money)).apply(i, Tally::new));
	}

	private static final Store<List<Result>> RESULTS = new Store<>("arena_results", Result.CODEC.listOf(), List::of);
	private static final Store<Map<UUID, Tally>> TALLIES = new Store<>("arena_best", Codec.unboundedMap(UUIDUtil.STRING_CODEC, Tally.CODEC), Map::of);
	/** When the bank last added money, for each kind of game; see {@link Prizes#paidAt}. */
	private static final Store<Map<String, Long>> BANK = new Store<>("arena_bank", Codec.unboundedMap(Codec.STRING, Codec.LONG), Map::of);
	/** Who has paid how much into the running tournament. If the server dies in the middle, everybody gets it back at the next start. */
	private static final Store<Map<UUID, Long>> POT = new Store<>("arena_pot", Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG), Map::of);

	private Records() {}

	static long bankPaid(MinecraftServer server, String game) { return BANK.get(server).getOrDefault(game, Prizes.NEVER); }
	/** What the bank adds. @param inside for each player how many ticks they were in the match */
	static long bank(MinecraftServer server, String game, Collection<Integer> inside) { return Prizes.bank(inside, bankPaid(server, game), Clock.now(server)); }
	/** The same if so many players stay long enough. */
	static long bank(MinecraftServer server, String game, int players) { return bank(server, game, Collections.nCopies(players, Prizes.FULL)); }
	/** @param ticks how long the match was */
	static void bankPays(MinecraftServer server, String game, int ticks) {
		Map<String, Long> all = new HashMap<>(BANK.get(server));
		all.put(game, Prizes.paidAt(ticks, Clock.now(server)));
		BANK.set(server, Map.copyOf(all));
	}

	/** False if they do not have it. */
	static boolean pay(MinecraftServer server, UUID who, long fee, String title) {
		if (!Money.spend(server, who, fee, "Fee for " + title)) return false;
		if (fee > 0) { Map<UUID, Long> pot = new HashMap<>(POT.get(server)); pot.merge(who, fee, Long::sum); POT.set(server, Map.copyOf(pot)); }
		return true;
	}
	static long pot(MinecraftServer server) { return POT.get(server).values().stream().mapToLong(Long::longValue).sum(); }
	static void emptyPot(MinecraftServer server) { if (!POT.get(server).isEmpty()) POT.set(server, Map.of()); }
	static void refund(MinecraftServer server, UUID who) {
		Map<UUID, Long> pot = new HashMap<>(POT.get(server));
		Long fee = pot.remove(who);
		if (fee == null) return;
		POT.set(server, Map.copyOf(pot));
		Money.earn(server, who, fee, Money.Source.REFUND, "Tournament fee back");
	}
	static void refundAll(MinecraftServer server) { for (UUID who : List.copyOf(POT.get(server).keySet())) refund(server, who); }

	/** @param won what each winner got @param played everybody who took part */
	static void add(MinecraftServer server, Game game, Map<UUID, Long> won, List<UUID> played) {
		List<Result> all = new ArrayList<>(RESULTS.get(server));
		all.addFirst(new Result(Clock.now(server), game.id(), game.title(), List.copyOf(won.keySet()), played.size(), won.values().stream().mapToLong(Long::longValue).sum()));
		while (all.size() > KEPT) all.removeLast();
		RESULTS.set(server, List.copyOf(all));
		Map<UUID, Tally> tallies = new HashMap<>(TALLIES.get(server));
		for (UUID who : played) {
			Tally t = tallies.getOrDefault(who, new Tally(0, 0, 0));
			tallies.put(who, new Tally(t.won + (won.containsKey(who) ? 1 : 0), t.played + 1, t.money + won.getOrDefault(who, 0L)));
		}
		TALLIES.set(server, Map.copyOf(tallies));
	}

	static List<Result> results(MinecraftServer server) { return RESULTS.get(server); }
	static Tally tally(MinecraftServer server, UUID who) { return TALLIES.get(server).getOrDefault(who, new Tally(0, 0, 0)); }

	static List<Talk.Past> past(MinecraftServer server) {
		long now = Clock.now(server);
		return RESULTS.get(server).stream().map(r -> {
			Game g = Games.get(r.game);
			return new Talk.Past(r.title, g == null ? ItemStack.EMPTY : g.icon(), Math.max(0, now - r.at), r.winners.stream().map(w -> Players.name(server, w)).toList(), r.players, r.prize);
		}).toList();
	}
	/** Most wins first; with the same number of wins whoever needed fewer games. */
	static List<Talk.Best> best(MinecraftServer server) {
		return TALLIES.get(server).entrySet().stream().map(e -> new Talk.Best(e.getKey(), Players.name(server, e.getKey()), e.getValue().won, e.getValue().played, e.getValue().money))
			.sorted(Comparator.comparingInt((Talk.Best b) -> -b.won()).thenComparingInt(Talk.Best::played).thenComparing(Talk.Best::name)).toList();
	}
}
