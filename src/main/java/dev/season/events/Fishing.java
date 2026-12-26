package dev.season.events;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Money;
import dev.season.api.Notify;
import dev.season.api.Players;
import dev.season.api.Prices;
import dev.season.api.Store;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

/** One hour of play in which the first fish everybody catches bring triple at the bank counter, and the biggest one wins a prize. */
public final class Fishing implements Happening {
	/** One hour of play, which is three game days. */
	static final long LASTS = 60 * Clock.MINUTE;
	public static final long PRIZE = 1000;
	private static final long WARNS = 5 * Clock.MINUTE;

	/** @param fresh fish caught in this hour and not sold yet, by kind @param rest what is left below a dollar, in millionths, and waits for the next sale @param best grams of the heaviest one, of the kind {@code kind} @param iced how many were fresh in this hour, also those that are sold */
	public record Catch(Map<String, Integer> fresh, long rest, int best, String kind, int iced) {
		static final Catch NONE = new Catch(Map.of(), 0, 0, "cod", 0);
		static final Codec<Catch> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("fresh", Map.of()).forGetter(Catch::fresh), Codec.LONG.optionalFieldOf("rest", 0L).forGetter(Catch::rest),
			Codec.INT.optionalFieldOf("best", 0).forGetter(Catch::best), Codec.STRING.optionalFieldOf("kind", "cod").forGetter(Catch::kind), Codec.INT.optionalFieldOf("iced", 0).forGetter(Catch::iced)).apply(i, Catch::new));

		int count() { return fresh.values().stream().mapToInt(i -> i).sum(); }
		Catch caught(String k, int count, int grams) {
			Map<String, Integer> more = new HashMap<>(fresh);
			int n = FishScale.iced(iced, count);
			if (n > 0) more.merge(k, n, Integer::sum);
			return new Catch(Map.copyOf(more), rest, Math.max(best, grams), grams > best ? k : kind, iced + n);
		}
		Catch sold(String k, int count, long left) {
			Map<String, Integer> less = new HashMap<>(fresh);
			less.merge(k, -count, Integer::sum);
			less.values().removeIf(n -> n <= 0);
			return new Catch(Map.copyOf(less), left, best, kind, iced);
		}
	}

	public record Run(long ends, Map<UUID, Catch> all) {
		public static final Codec<Run> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("ends").forGetter(Run::ends), Codec.unboundedMap(UUIDUtil.STRING_CODEC, Catch.CODEC).optionalFieldOf("all", Map.of()).forGetter(Run::all)).apply(i, Run::new));
		Run with(UUID who, Catch c) { Map<UUID, Catch> more = new HashMap<>(all); more.put(who, c); return new Run(ends, Map.copyOf(more)); }
		/** Whoever has the heaviest fish first. */
		List<Map.Entry<UUID, Catch>> ranks() { return all.entrySet().stream().filter(e -> e.getValue().best > 0).sorted(Comparator.comparingInt((Map.Entry<UUID, Catch> e) -> e.getValue().best).reversed()).toList(); }
	}

	private static final Store<Optional<Run>> RUN = new Store<>("events_fishing", Run.CODEC.optionalFieldOf("run").codec(), Optional::empty);

	static void init() {
		LootTableEvents.MODIFY_DROPS.register((table, context, drops) -> { if (table.is(BuiltInLootTables.FISHING)) hooked(context, drops); });
	}

	private static void hooked(LootContext context, List<ItemStack> drops) {
		if (!(context.getOptionalParameter(LootContextParams.THIS_ENTITY) instanceof FishingHook hook) || !(hook.getPlayerOwner() instanceof ServerPlayer p) || Away.is(p)) return;
		for (ItemStack s : drops) caught(p, BuiltInRegistries.ITEM.getKey(s.getItem()).getPath(), s.getCount(), FishScale.grams(BuiltInRegistries.ITEM.getKey(s.getItem()).getPath(), Director.RANDOM.nextDouble()));
	}

	/** Weighs what somebody has just pulled out of the water. */
	public static void caught(ServerPlayer p, String kind, int count, int grams) {
		MinecraftServer server = p.level().getServer();
		Run run = RUN.get(server).orElse(null);
		if (run == null || !FishScale.fish(kind)) return;
		int best = run.ranks().isEmpty() ? 0 : run.ranks().getFirst().getValue().best;
		Catch mine = run.all.getOrDefault(p.getUUID(), Catch.NONE);
		RUN.set(server, Optional.of(run.with(p.getUUID(), mine.caught(kind, count, grams))));
		String text = name(kind) + ", " + FishScale.weight(grams);
		p.displayClientMessage(Component.literal(grams > best ? text + ". The biggest so far!" : FishScale.iced(mine.iced, count) < count ? text + ". The ice is full: usual price." : text).withStyle(grams > best ? ChatFormatting.GOLD : ChatFormatting.WHITE), true);
		if (grams > best && best > 0) for (ServerPlayer o : List.copyOf(server.getPlayerList().getPlayers())) if (o != p && run.all.containsKey(o.getUUID())) Notify.send(o, Reporter.APP, p.getGameProfile().name() + " leads the fishing hour", text);
	}

	private static String name(String kind) { return switch (kind) { case "salmon" -> "Salmon"; case "tropical_fish" -> "Tropical fish"; case "pufferfish" -> "Pufferfish"; default -> "Cod"; }; }

	/** At the bank counter with a fish in the hand. False if this is not about fresh fish, then the counter does what it always does. */
	public static boolean sell(ServerPlayer p) {
		MinecraftServer server = p.level().getServer();
		Run run = RUN.get(server).orElse(null);
		ItemStack hand = p.getItemInHand(InteractionHand.MAIN_HAND);
		String kind = BuiltInRegistries.ITEM.getKey(hand.getItem()).getPath();
		if (run == null || !FishScale.fish(kind) || Away.is(p) || !p.isAlive() || p.isSpectator()) return false;
		Catch mine = run.all.getOrDefault(p.getUUID(), Catch.NONE);
		double now = Prices.now(server, hand.getItem());
		int fresh = mine.fresh.getOrDefault(kind, 0);
		if (fresh <= 0 || now <= 0) return false;
		// All of this kind at once, from every pocket.
		int left = fresh, count = 0;
		for (int i = 0; i < p.getInventory().getContainerSize() && left > 0; i++) {
			ItemStack s = p.getInventory().getItem(i);
			if (!s.is(hand.getItem())) continue;
			int n = Math.min(left, s.getCount());
			left -= n;
			count += n;
		}
		long worth = FishScale.pay(now, count) + mine.rest, dollars = worth / FishScale.DOLLAR;
		// Not even a dollar: the counter opens as always, and the fish stay fresh.
		if (dollars <= 0) return false;
		left = count;
		net.minecraft.world.item.Item item = hand.getItem();
		for (int i = 0; i < p.getInventory().getContainerSize() && left > 0; i++) {
			ItemStack s = p.getInventory().getItem(i);
			if (!s.is(item)) continue;
			int n = Math.min(left, s.getCount());
			s.shrink(n);
			left -= n;
		}
		RUN.set(server, Optional.of(run.with(p.getUUID(), mine.sold(kind, count, worth % FishScale.DOLLAR))));
		long got = Money.earn(server, p.getUUID(), dollars, Money.Source.BANK, "Sold " + count + " fresh " + name(kind).toLowerCase(java.util.Locale.ROOT));
		p.displayClientMessage(Component.literal(count + " fresh, triple price: +" + Money.text(got) + (got < dollars ? ", the rest went to your loan" : "")).withStyle(ChatFormatting.GOLD), true);
		p.level().playSound(null, p.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, .6f, 1);
		return true;
	}

	@Override public Boolean begin(MinecraftServer server) { start(server); return true; }

	public static void start(MinecraftServer server) {
		RUN.set(server, Optional.of(new Run(Clock.now(server) + LASTS, Map.of())));
		Notify.all(server, Reporter.APP, "The fishing hour has begun", "Your first " + FishScale.ICE + " bring triple at the bank counter. " + Money.text(PRIZE) + " for the biggest one.");
	}

	@Override public boolean running(MinecraftServer server) { return RUN.get(server).isPresent(); }
	@Override public void tick(MinecraftServer server) {
		Run run = RUN.get(server).orElseThrow();
		long left = run.ends - Clock.now(server);
		if (left <= 0) { finish(server); return; }
		// Afterwards they are fish like all others, so nobody should find that out too late.
		if (left == WARNS) for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) {
			int fresh = run.all.getOrDefault(p.getUUID(), Catch.NONE).count();
			if (fresh > 0) Notify.send(p, Reporter.APP, "The fishing hour ends in " + Clock.text(WARNS), fresh + " fresh fish of yours are not sold yet.");
		}
	}

	public static void finish(MinecraftServer server) {
		Run run = RUN.get(server).orElseThrow();
		RUN.set(server, Optional.empty());
		if (run.ranks().isEmpty()) {
			Notify.all(server, Reporter.APP, "The fishing hour is over", "Nobody has caught anything. The fish are laughing.");
			Reporter.write(server, "fish.none", 36, "fish", null, Map.of(), "fish", null);
			return;
		}
		UUID who = run.ranks().getFirst().getKey();
		Catch best = run.ranks().getFirst().getValue();
		String what = FishScale.weight(best.best);
		// The prize is also for winners who are not here any more.
		Money.earn(server, who, PRIZE, Money.Source.PRIZE, "The biggest fish: " + what);
		for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) if (!p.getUUID().equals(who)) Notify.send(p, Reporter.APP, Players.name(server, who) + " wins the fishing hour", name(best.kind) + ", " + what);
		Notify.send(server, who, Reporter.APP, "You win the fishing hour!", name(best.kind) + ", " + what + ". " + Money.text(PRIZE) + " are yours.");
		Reporter.write(server, "fish.record", 64, "fish", who, Map.of("n", what, "item", name(best.kind).toLowerCase(java.util.Locale.ROOT)), "fish", null);
	}

	@Override public void stop(MinecraftServer server) { RUN.set(server, Optional.empty()); }

	@Override public Events.Now now(MinecraftServer server, ServerPlayer p) {
		Run run = RUN.get(server).orElseThrow();
		List<Events.Rank> ranks = new ArrayList<>();
		for (Map.Entry<UUID, Catch> e : run.ranks()) if (ranks.size() < 6) ranks.add(new Events.Rank(e.getKey(), Players.name(server, e.getKey()), name(e.getValue().kind) + ", " + FishScale.weight(e.getValue().best)));
		Catch mine = run.all.getOrDefault(p.getUUID(), Catch.NONE);
		int fresh = mine.count();
		String line = fresh > 0 ? fresh + " fresh fish of yours are not sold yet" : mine.iced < FishScale.ICE ? "Catch something, then take it to a bank counter" : "Your " + FishScale.ICE + " are sold, but the biggest fish still wins";
		return new Events.Now("fishing", net.minecraft.core.BlockPos.ZERO, false, Math.max(0, run.ends - Clock.now(server)), 0, line, ranks, Reporter.unread(p));
	}

	public static Optional<Run> run(MinecraftServer server) { return RUN.get(server); }
}
