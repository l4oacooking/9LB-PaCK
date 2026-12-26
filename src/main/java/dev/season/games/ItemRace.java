package dev.season.games;

import dev.season.api.Net;
import dev.season.arena.Game;
import dev.season.arena.Match;
import dev.season.arena.Round;
import dev.season.games.GamesNet.Goal;
import dev.season.games.GamesNet.Race;
import dev.season.games.GamesNet.Rival;
import dev.season.games.RaceThings.Need;
import dev.season.games.RaceThings.Thing;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;

/** The same five things to find for everybody, in land nobody knows. */
public final class ItemRace implements Game {
	private Set<String> lastTime = Set.of();

	@Override public String id() { return "item_race"; }
	@Override public String title() { return "Item race"; }
	@Override public String rules() { return "Everybody gets the same list of five things, from easy to hard. Find or craft them: having a thing for a moment is enough. The first with all five wins, or whoever has most after 15 minutes."; }
	@Override public ItemStack icon() { return new ItemStack(Games.RACE); }
	@Override public Field field() { return Field.WILD; }
	@Override public Items items() { return Items.EQUAL; }
	@Override public int minutes() { return 15; }
	@Override public int radius(int players) { return 112 + Math.min(players, 10) * 8; }
	@Override public Round start(Match match) { return new Run(match); }

	/** One line of the list: an item id, or a tag with # in front. */
	public static Predicate<ItemStack> accepts(Thing t) {
		Predicate<ItemStack> any = s -> false;
		for (String a : t.accepts()) any = any.or(a.startsWith("#") ? tag(a.substring(1)) : is(a));
		return any.and(s -> !s.isEmpty());
	}
	private static Predicate<ItemStack> tag(String id) { var tag = TagKey.create(Registries.ITEM, Identifier.parse(id)); return s -> s.is(tag); }
	private static Predicate<ItemStack> is(String id) { var item = Kits.item(id); return s -> s.is(item); }

	/** What the land has. Only asks which biomes are there, so nothing has to be generated for it. */
	static EnumSet<Need> survey(Match match) {
		int r = match.radius(), all = 0, trees = 0, sand = 0, snow = 0, animals = 0, water = 0;
		BlockPos c = match.center();
		for (int x = -r; x <= r; x += 16) for (int z = -r; z <= r; z += 16) {
			if (x * x + z * z > r * r) continue;
			all++;
			Holder<Biome> b = match.level().getUncachedNoiseBiome(c.getX() + x >> 2, c.getY() >> 2, c.getZ() + z >> 2);
			boolean wood = b.is(BiomeTags.IS_FOREST) || b.is(BiomeTags.IS_TAIGA) || b.is(BiomeTags.IS_JUNGLE) || b.is(BiomeTags.IS_SAVANNA) || b.is(Biomes.SWAMP) || b.is(Biomes.WINDSWEPT_FOREST) || b.is(Biomes.CHERRY_GROVE) || b.is(Biomes.PALE_GARDEN);
			if (wood) trees++;
			if (b.is(Biomes.DESERT) || b.is(BiomeTags.IS_BEACH) || b.is(BiomeTags.IS_BADLANDS)) sand++;
			if (b.value().getBaseTemperature() < .15F && !b.is(BiomeTags.IS_OCEAN) && !b.is(BiomeTags.IS_RIVER)) snow++;
			if (wood && !b.is(Biomes.PALE_GARDEN) || b.is(Biomes.PLAINS) || b.is(Biomes.SUNFLOWER_PLAINS) || b.is(Biomes.MEADOW)) animals++;
			if (b.is(BiomeTags.IS_RIVER) || b.is(BiomeTags.IS_OCEAN) || b.is(Biomes.SWAMP)) water++;
		}
		EnumSet<Need> out = EnumSet.noneOf(Need.class);
		// Better too careful: a thing that is not there would spoil the race.
		if (trees * 8 > all) out.add(Need.TREES);
		if (sand * 25 > all) out.add(Need.SAND);
		if (snow * 12 > all) out.add(Need.SNOW);
		if (animals * 3 > all) out.add(Need.ANIMALS);
		if (water * 15 > all) out.add(Need.WATER);
		return out;
	}

	public final class Run extends Play {
		private final List<Predicate<ItemStack>> tests = new ArrayList<>();
		private List<Thing> list = List.of();
		private EnumSet<Need> land = EnumSet.noneOf(Need.class);
		private Finds<UUID> finds;

		Run(Match match) { super(match); }

		public List<Thing> list() { return list; }

		@Override public boolean prepare() {
			land = survey(match);
			list = RaceThings.pick(land, lastTime, new Random(match.random().nextLong()));
			lastTime = list.stream().map(Thing::title).collect(Collectors.toSet());
			for (Thing t : list) tests.add(accepts(t));
			return true;
		}

		@Override public void begin() {
			if (tooFew(2)) return;
			opened();
			finds = new Finds<>(ids(), list.size());
			for (ServerPlayer p : List.copyOf(match.alive())) {
				match.clearItems(p);
				Kits.race(match, p, land.contains(Need.TREES));
				match.title(p, "Five things", "Right-click the clipboard to see how to get them.");
			}
			show();
		}

		@Override void step() {
			if (over() || finds == null || match.time() % 5 != 0) return;
			boolean news = false;
			for (ServerPlayer p : List.copyOf(match.alive())) for (int i = 0; i < list.size(); i++) {
				if (finds.has(p.getUUID(), i) || !has(p, tests.get(i)) || !finds.tick(p.getUUID(), i, match.time())) continue;
				news = true;
				int n = finds.count(p.getUUID());
				match.title(p, "", "\u2714 " + list.get(i).title() + " \u2014 " + n + " of " + list.size());
				Cues.sound(p, SoundEvents.EXPERIENCE_ORB_PICKUP, 1, .8f + n * .15f);
				for (ServerPlayer o : match.everyone()) if (o != p) {
					Cues.sound(o, SoundEvents.NOTE_BLOCK_HAT, .5f, 1.4f);
					if (n == list.size() - 1) match.title(o, "", Cues.name(p) + " needs only one more thing!");
				}
			}
			if (news) show();
			List<UUID> done = ids().stream().filter(finds::done).toList();
			// Two in the same moment: both.
			if (!done.isEmpty()) finish(finds.best(), "");
			else if (match.time() % 20 == 0) board();
		}

		/** Also what is held by the mouse counts: they do have it. */
		private static boolean has(ServerPlayer p, Predicate<ItemStack> test) { return p.getInventory().contains(test) || test.test(p.containerMenu.getCarried()); }

		private void board() {
			List<UUID> order = finds.standings();
			// Eight lines fit: the list and the best of the others. Whoever watches has no list of their own.
			match.board(rivals(order, null, 8));
			for (ServerPlayer p : List.copyOf(match.alive())) {
				List<String> lines = new ArrayList<>();
				for (int i = 0; i < list.size(); i++) lines.add((finds.has(p.getUUID(), i) ? "\u2714 " : "\u25a1 ") + list.get(i).title());
				lines.addAll(rivals(order, p.getUUID(), 8 - list.size()));
				match.board(p, lines);
			}
		}

		private List<String> rivals(List<UUID> order, UUID without, int most) {
			return order.stream().filter(id -> !id.equals(without)).map(id -> Cues.find(match, id)).filter(java.util.Objects::nonNull).limit(most).map(o -> Cues.name(o) + ": " + finds.count(o.getUUID()) + " of " + list.size()).toList();
		}

		private void show() {
			board();
			List<UUID> order = finds.standings();
			for (ServerPlayer p : List.copyOf(match.alive())) {
				List<Goal> goals = new ArrayList<>();
				for (int i = 0; i < list.size(); i++) { Thing t = list.get(i); goals.add(new Goal(new ItemStack(Kits.item(t.picture())), t.title(), t.hint(), finds.has(p.getUUID(), i))); }
				List<Rival> rivals = new ArrayList<>();
				for (UUID id : order) { ServerPlayer o = Cues.find(match, id); if (o != null) rivals.add(new Rival(Cues.name(o), finds.count(id), o == p)); }
				Net.send(p, new Race(goals, rivals));
			}
		}

		@Override public void died(ServerPlayer p, DamageSource by) {
			if (over() || finds == null) return;
			match.place(p, match.spot(0, 1, .05), p.getYRot());
			match.title(p, "Back to the start", "You still have your things and your ticks.");
		}

		@Override void gone(ServerPlayer p) {
			if (finds == null) return;
			finds.left(p.getUUID());
			if (match.alive().size() < 2) finish(ids(), "Nobody is left."); else show();
		}

		@Override public void timeUp() { finish(finds == null ? List.of() : finds.best(), "Nobody found a single thing."); }
		@Override public boolean mayHurt(ServerPlayer a, ServerPlayer b) { return false; }
		@Override void clean(ServerPlayer p) { Net.send(p, Race.NONE); }
	}
}
