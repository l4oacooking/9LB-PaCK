package dev.season.events;

import com.mojang.serialization.Codec;
import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Homes;
import dev.season.api.Money;
import dev.season.api.News;
import dev.season.api.Notify;
import dev.season.api.Players;
import dev.season.api.Store;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.function.ToIntFunction;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;

/** Hears about everything that happens in the real world, writes it down and prints the newspaper. */
public final class Reporter {
	public static final String APP = "news";
	/** So many old papers can be read again. */
	private static final int KEPT = 12, DRAFTS = 60, USED = 90;
	private static final int BIG_FALL = 40, BIG_SALE = 2000;

	private static final Store<List<Piece>> DRAFT = new Store<>("events_draft", Piece.CODEC.listOf(), List::of);
	/** Newest first. */
	private static final Store<List<Issue>> ISSUES = new Store<>("events_issues", Issue.CODEC.listOf(), List::of);
	private static final Store<Long> PRINTED = new Store<>("events_printed", Codec.LONG, () -> 0L);
	/** Templates and small ads that were in the paper lately, oldest first. */
	private static final Store<List<String>> LATELY = new Store<>("events_lately", Codec.STRING.listOf(), List::of);
	/** Advancements that somebody has already been in the paper for. */
	private static final Store<List<String>> FIRSTS = new Store<>("events_firsts", Codec.STRING.listOf(), List::of);
	private static final Store<List<UUID>> KNOWN = new Store<>("events_known", UUIDUtil.STRING_CODEC.listOf(), List::of);
	private static final Store<Map<UUID, Integer>> DEATHS = new Store<>("events_deaths", Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.INT), Map::of);
	/** What everybody's statistics said when the last paper was printed. */
	private static final Store<Map<UUID, Map<String, Integer>>> BEFORE = new Store<>("events_before", Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.unboundedMap(Codec.STRING, Codec.INT)), Map::of);
	private static final Store<Map<UUID, Integer>> READ = new Store<>("events_read", Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.INT), Map::of);

	private static final Map<String, Integer> WEIGHT = Map.ofEntries(Map.entry("end/kill_dragon", 100), Map.entry("nether/summon_wither", 92), Map.entry("story/enter_the_end", 85), Map.entry("end/elytra", 86), Map.entry("story/mine_diamond", 80),
		Map.entry("story/enter_the_nether", 72), Map.entry("nether/create_beacon", 76), Map.entry("nether/obtain_ancient_debris", 70), Map.entry("nether/netherite_armor", 74), Map.entry("adventure/totem_of_undying", 72), Map.entry("adventure/hero_of_the_village", 66));

	/** What somebody had with them and how far they had fallen, noted just before they die. */
	private record Last(Pockets.Best pockets, double fell) {}
	private static final Map<UUID, Last> LAST = new HashMap<>();
	private static final Map<UUID, Double> FALLING = new HashMap<>();
	private static final Random RANDOM = new Random();

	private Reporter() {}

	static void init() {
		// Before the money bags fall down, they belong into the story.
		ServerLivingEntityEvents.ALLOW_DEATH.register(Events.FIRST, (entity, source, amount) -> {
			if (entity instanceof ServerPlayer p && !Away.is(p)) LAST.put(p.getUUID(), new Last(pockets(p), p.fallDistance));
			return true;
		});
		ServerLivingEntityEvents.AFTER_DEATH.register(Reporter::died);
		EntitySleepEvents.START_SLEEPING.register(Reporter::slept);
		Money.onChange(Reporter::money);
		News.onStory((server, s) -> {
			DRAFT.set(server, DRAFT.get(server).stream().filter(p -> p.who().isEmpty() || !Press.sameNight(s.headline() + " " + s.text(), p.group(), Players.name(server, p.who().get()))).toList());
			add(server, new Piece(s.at(), s.picture().isPresent() ? 66 : 60, "other " + s.headline(), s.headline(), s.text(), Engravings.guess(s.headline(), s.text()), Optional.empty(), s.picture()));
		});
		ServerTickEvents.END_SERVER_TICK.register(Reporter::tick);
		Players.onLeave((server, id) -> { LAST.remove(id); FALLING.remove(id); });
	}

	static void forget() { LAST.clear(); FALLING.clear(); }

	private static void tick(MinecraftServer server) {
		for (ServerPlayer p : server.getPlayerList().getPlayers()) falls(server, p);
		if (server.getTickCount() % 40 == 7) {
			List<ServerPlayer> all = server.getPlayerList().getPlayers();
			// One player after the other, that is quick enough.
			if (!all.isEmpty()) firsts(server, all.get(server.getTickCount() / 40 % all.size()));
			if (!all.isEmpty() && Clock.now(server) - PRINTED.get(server) >= Press.EVERY && !DRAFT.get(server).isEmpty()) print(server);
		}
	}

	// ---- what happens ----

	private static void died(LivingEntity entity, DamageSource source) {
		if (!(entity.level() instanceof net.minecraft.server.level.ServerLevel level)) return;
		MinecraftServer server = level.getServer();
		ServerPlayer killer = source.getEntity() instanceof ServerPlayer k ? k : null;
		if (entity instanceof ServerPlayer p) { if (!Away.is(p)) death(server, p, source, killer, level); return; }
		if (killer != null && Away.is(killer)) return;
		if (entity instanceof WitherBoss && killer != null) write(server, "wither.killed", 88, "boss", killer.getUUID(), Map.of(), "wither", null);
		if (entity instanceof EnderDragon && killer != null && FIRSTS.get(server).contains("end/kill_dragon")) write(server, "dragon.killed", 84, "boss", killer.getUUID(), Map.of(), "dragon", null);
		if (entity instanceof TamableAnimal pet && pet.hasCustomName() && pet.getOwnerReference() != null)
			write(server, "pet", 47, "pet", pet.getOwnerReference().getUUID(), Map.of("item", pet.getCustomName().getString(40)), "grave", null);
	}

	private static void death(MinecraftServer server, ServerPlayer p, DamageSource source, ServerPlayer killer, net.minecraft.server.level.ServerLevel level) {
		Map<UUID, Integer> deaths = new HashMap<>(DEATHS.get(server));
		deaths.merge(p.getUUID(), 1, Integer::sum);
		DEATHS.set(server, deaths);
		Last last = LAST.remove(p.getUUID());
		boolean kept = level.getGameRules().get(GameRules.KEEP_INVENTORY);
		Pockets.Best loot = last == null || kept ? new Pockets.Best("", 0) : last.pockets;
		Cause cause = killer != null && killer != p ? Cause.of(source.getMsgId(), "player") : Cause.of(source.getMsgId(), source.getEntity() == null || source.getEntity() == p ? "" : BuiltInRegistries.ENTITY_TYPE.getKey(source.getEntity().getType()).getPath());
		// Without somebody who did it, a story about a fight makes no sense.
		if (cause == Cause.PLAYER && (killer == null || killer == p)) cause = Cause.OTHER;
		boolean rich = loot.worth() >= Pockets.RICH;
		String key = !rich ? cause.key() : Headlines.has(cause.key() + ".rich") ? cause.key() + ".rich" : RANDOM.nextInt(3) > 0 ? "rich" : cause.key();
		int weight = (cause == Cause.PLAYER ? 46 : 32) + (int) Math.min(42, loot.worth() / 14) + (cause == Cause.WARDEN || cause == Cause.WITHER || cause == Cause.DRAGON || cause == Cause.BED || cause == Cause.LLAMA ? 10 : 0);
		int fell = last == null ? 0 : (int) Math.round(last.fell);
		String after = loot.phrase().isEmpty() || key.endsWith("rich") ? "" : " Lost on the spot: " + loot.phrase() + ".";
		write(server, key, weight, "death " + cause.key(), p.getUUID(), Map.of("other", killer == null ? "somebody" : name(killer), "n", "" + Math.max(4, fell), "loot", loot.phrase()), cause.art, null, after);
	}

	private static Pockets.Best pockets(ServerPlayer p) {
		List<Pockets.Thing> things = new ArrayList<>();
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
			ItemStack s = p.getInventory().getItem(i);
			// The plain name: names given on an anvil are nobody's business.
			if (!s.isEmpty()) things.add(new Pockets.Thing(BuiltInRegistries.ITEM.getKey(s.getItem()).getPath(), s.getItem().getName().getString(), s.getCount()));
		}
		return Pockets.best(things);
	}

	private static void slept(LivingEntity entity, BlockPos bed) {
		if (!(entity instanceof ServerPlayer p) || Away.is(p) || !(p.level() instanceof net.minecraft.server.level.ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
		Optional<UUID> owner = Homes.ownerAt(level, bed);
		if (owner.isEmpty() || owner.get().equals(p.getUUID())) return;
		String group = "bed " + p.getUUID() + owner.get(), name = name(p);
		// Another part may have written about this night first, like for a secret mission.
		long now = Clock.now(level.getServer());
		if (DRAFT.get(level.getServer()).stream().noneMatch(s -> s.group().equals(group) || s.group().startsWith("other ") && now - s.at() < Clock.DAY && Press.sameNight(s.headline() + " " + s.body(), group, name))) write(level.getServer(), "bed.wrong", 58, group, p.getUUID(), Map.of("other", Players.name(level.getServer(), owner.get())), "bed", null);
	}

	/** Whoever falls far and stands up again. */
	private static void falls(MinecraftServer server, ServerPlayer p) {
		double now = p.fallDistance, before = FALLING.getOrDefault(p.getUUID(), 0.0);
		if (now > 0) { FALLING.put(p.getUUID(), Math.max(now, before)); return; }
		if (before == 0) return;
		FALLING.remove(p.getUUID());
		if (before < BIG_FALL || !p.isAlive() || p.isSpectator() || p.isCreative() || Away.is(p) || !p.onGround() && !p.isInWater()) return;
		write(server, p.isInWater() ? "survived.water" : "survived", (int) Math.min(72, 38 + before / 4), "survived", p.getUUID(), Map.of("n", "" + Math.round(before)), "fall", null);
	}

	private static void money(MinecraftServer server, UUID who) {
		List<Money.Entry> history = Money.account(server, who).history();
		if (history.isEmpty() || history.getFirst().amount() < BIG_SALE || !Press.soldToBank(history.getFirst().why())) return;
		write(server, "sale", (int) Math.min(78, 50 + history.getFirst().amount() / 800), "sale", who, Map.of("n", Money.text(history.getFirst().amount())), "money", null);
	}

	public static void firsts(MinecraftServer server, ServerPlayer p) {
		if (Away.is(p)) return;
		List<String> done = FIRSTS.get(server), add = new ArrayList<>();
		// What somebody had already done before this mod was there is no news.
		boolean known = KNOWN.get(server).contains(p.getUUID());
		for (String id : Headlines.firsts()) {
			if (done.contains(id)) continue;
			AdvancementHolder a = server.getAdvancements().get(Identifier.withDefaultNamespace(id));
			if (a == null || !p.getAdvancements().getOrStartProgress(a).isDone()) continue;
			add.add(id);
			if (known) write(server, id, WEIGHT.getOrDefault(id, 56), "first", p.getUUID(), Map.of(), Engravings.first(id), null);
		}
		if (!add.isEmpty()) { add.addAll(done); FIRSTS.set(server, List.copyOf(add)); }
		if (!known) { List<UUID> all = new ArrayList<>(KNOWN.get(server)); all.add(p.getUUID()); KNOWN.set(server, List.copyOf(all)); }
	}

	/** A reader hands in a photo. They keep theirs; the paper keeps a copy until it is printed. Returns what to tell them. */
	public static String sendPhoto(ServerPlayer p, ItemStack photo) {
		MinecraftServer server = p.level().getServer();
		if (Away.is(p) || p.isSpectator() || photo.isEmpty()) return "Not now.";
		if (photoWaits(p)) return "Your last photo is not printed yet. One per reader and paper.";
		if (java.util.stream.Stream.concat(DRAFT.get(server).stream(), ISSUES.get(server).stream().flatMap(i -> i.pieces().stream())).anyMatch(s -> s.picture().filter(o -> ItemStack.isSameItemSameComponents(o, photo)).isPresent())) return "That one was in the paper already.";
		String caption = photo.getHoverName().getString(60), plain = photo.getItem().getName().getString();
		write(server, "photo", 57, "photo " + p.getUUID(), p.getUUID(), Map.of(), "press", photo.copyWithCount(1), caption.isBlank() || caption.equals(plain) ? "" : " On the back it says: \"" + caption + "\"");
		return "Thank you! It will be in the next paper.";
	}

	static boolean photoWaits(ServerPlayer p) { String group = "photo " + p.getUUID(); return DRAFT.get(p.level().getServer()).stream().anyMatch(s -> s.group().equals(group)); }

	// ---- writing and printing ----

	private static String name(ServerPlayer p) { return p.getGameProfile().name(); }

	/** @param who whom it is about, fills {name} @param words what goes into the other braces */
	public static void write(MinecraftServer server, String key, int weight, String group, UUID who, Map<String, String> words, String art, ItemStack picture) { write(server, key, weight, group, who, words, art, picture, ""); }

	private static void write(MinecraftServer server, String key, int weight, String group, UUID who, Map<String, String> words, String art, ItemStack picture, String after) {
		Map<String, String> all = new HashMap<>(words);
		if (who != null) { ServerPlayer p = Players.online(server, who); all.put("name", p != null ? name(p) : Players.name(server, who)); }
		Headlines.Text t = Headlines.pick(key, LATELY.get(server), RANDOM);
		lately(server, List.of(t.id()));
		add(server, new Piece(Clock.now(server), weight, group, Headlines.headline(t, all), Headlines.fill(t.body(), all) + after, art, Optional.ofNullable(who), Optional.ofNullable(picture)));
	}

	private static void lately(MinecraftServer server, List<String> used) {
		List<String> all = new ArrayList<>(LATELY.get(server));
		all.addAll(used);
		LATELY.set(server, List.copyOf(all.subList(Math.max(0, all.size() - USED), all.size())));
	}

	private static void add(MinecraftServer server, Piece piece) {
		List<Piece> all = new ArrayList<>(DRAFT.get(server));
		all.add(piece);
		if (all.size() > DRAFTS) all.remove(all.stream().min(Comparator.comparingInt(Piece::weight)).orElseThrow());
		DRAFT.set(server, List.copyOf(all));
	}

	/** Prints what is there. False if nothing has happened. */
	public static boolean print(MinecraftServer server) {
		DEATHS.get(server).entrySet().stream().max(Map.Entry.comparingByValue()).filter(e -> e.getValue() >= 4)
			.ifPresent(e -> write(server, "deaths", Math.min(70, 44 + e.getValue()), "deaths", e.getKey(), Map.of("n", "" + e.getValue()), "grave", null));
		if (DRAFT.get(server).isEmpty()) return false;
		long now = Clock.now(server);
		Press.Choice<Piece> choice = Press.choose(DRAFT.get(server), now, Piece::weight, Piece::at, Piece::group, p -> p.who().orElse(null));
		DRAFT.set(server, choice.rest());
		List<String> used = LATELY.get(server), ads = Headlines.lines("ad", 9, used, RANDOM);
		String weather = Headlines.lines("weather", 1, used, RANDOM).getFirst(), motto = Headlines.lines("motto", 1, used, RANDOM).getFirst(), quote = Headlines.lines("quote", 1, used, RANDOM).getFirst();
		// Not all ads will find room, so only the first few count as used.
		List<String> shown = new ArrayList<>(ads.subList(0, 4));
		shown.addAll(List.of(weather, motto, quote));
		lately(server, shown);
		List<Issue> issues = new ArrayList<>(ISSUES.get(server));
		Issue issue = new Issue(issues.isEmpty() ? 1 : issues.getFirst().number() + 1, now / Clock.DAY + 1, weather, motto, quote, choice.issue(), figures(server), ads);
		issues.addFirst(issue);
		while (issues.size() > KEPT) issues.removeLast();
		ISSUES.set(server, List.copyOf(issues));
		PRINTED.set(server, now);
		DEATHS.set(server, Map.of());
		Notify.all(server, APP, "The Cobble Courier, No. " + issue.number(), issue.pieces().getFirst().headline());
		for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) Events.sendNow(p);
		for (ServerPlayer p : dev.season.api.Apps.viewers(server, APP)) Events.sendPaper(p, issue.number());
		return true;
	}

	private record Count(String id, String what, ToIntFunction<ServerPlayer> of, java.util.function.IntFunction<String> text) {}
	private static final List<Count> COUNTS = List.of(new Count("jump", "Most jumps", p -> stat(p, Stats.JUMP), n -> String.format(Locale.ROOT, "%,d", n)),
		new Count("walk", "Longest walk", p -> stat(p, Stats.WALK_ONE_CM) + stat(p, Stats.SPRINT_ONE_CM), Reporter::far), new Count("mobs", "Most monsters", p -> stat(p, Stats.MOB_KILLS), n -> "" + n),
		new Count("boat", "Longest boat trip", p -> stat(p, Stats.BOAT_ONE_CM), Reporter::far), new Count("fish", "Most fish", p -> stat(p, Stats.FISH_CAUGHT), n -> "" + n), new Count("sneak", "Sneakiest", p -> stat(p, Stats.CROUCH_ONE_CM), Reporter::far),
		new Count("trade", "Most trades", p -> stat(p, Stats.TRADED_WITH_VILLAGER), n -> "" + n));

	private static int stat(ServerPlayer p, Identifier which) { return p.getStats().getValue(Stats.CUSTOM.get(which)); }
	static String far(int cm) { return cm < 100_000 ? cm / 100 + " m" : cm / 100_000 + "." + cm / 10_000 % 10 + " km"; }

	/** Who jumped, walked and killed the most since the last paper. */
	private static List<Issue.Figure> figures(MinecraftServer server) {
		Map<UUID, Map<String, Integer>> before = new HashMap<>(BEFORE.get(server));
		Map<String, Issue.Figure> best = new HashMap<>();
		Map<String, Integer> most = new HashMap<>();
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			Map<String, Integer> now = new HashMap<>(), old = before.getOrDefault(p.getUUID(), Map.of());
			for (Count c : COUNTS) {
				int all = c.of.applyAsInt(p), since = all - old.getOrDefault(c.id, 0);
				now.put(c.id, all);
				if (since > most.getOrDefault(c.id, 0)) { most.put(c.id, since); best.put(c.id, new Issue.Figure(c.what, name(p), c.text.apply(since))); }
			}
			before.put(p.getUUID(), now);
		}
		BEFORE.set(server, before);
		List<Issue.Figure> out = new ArrayList<>();
		for (Count c : COUNTS) if (best.containsKey(c.id) && out.size() < 4) out.add(best.get(c.id));
		DEATHS.get(server).entrySet().stream().max(Map.Entry.comparingByValue()).ifPresent(e -> out.add(new Issue.Figure("Most deaths", Players.name(server, e.getKey()), "" + e.getValue())));
		return List.copyOf(out);
	}

	public static List<Issue> issues(MinecraftServer server) { return ISSUES.get(server); }
	public static List<Piece> draft(MinecraftServer server) { return DRAFT.get(server); }
	static int newest(MinecraftServer server) { return ISSUES.get(server).isEmpty() ? 0 : ISSUES.get(server).getFirst().number(); }
	public static boolean unread(ServerPlayer p) { return READ.get(p.level().getServer()).getOrDefault(p.getUUID(), 0) < newest(p.level().getServer()); }
	static void read(ServerPlayer p) {
		MinecraftServer server = p.level().getServer();
		if (!unread(p)) return;
		Map<UUID, Integer> all = new HashMap<>(READ.get(server));
		all.put(p.getUUID(), newest(server));
		READ.set(server, all);
	}
}
