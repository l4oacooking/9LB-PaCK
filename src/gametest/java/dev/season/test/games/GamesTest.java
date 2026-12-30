package dev.season.test.games;

import dev.season.Season;
import dev.season.api.Money;
import dev.season.arena.Game;
import dev.season.games.Bingo;
import dev.season.games.BingoCard;
import dev.season.games.BingoThings;
import dev.season.games.FallingFloor;
import dev.season.games.Floors;
import dev.season.games.Floors.Tile;
import dev.season.games.Games;
import dev.season.games.HideAndSeek;
import dev.season.games.Hunt;
import dev.season.games.ItemRace;
import dev.season.games.Kits;
import dev.season.games.Land;
import dev.season.games.Manhunt;
import dev.season.games.MonsterWaves;
import dev.season.games.RaceThings;
import dev.season.games.RaceThings.Need;
import dev.season.games.RaceThings.Thing;
import dev.season.games.Seek;
import dev.season.games.Siege;
import dev.season.games.Waves;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The six games on a real server, from the first tick to the winner. The arena itself is played by {@link StandInMatch}. */
public class GamesTest {
	/** The land of the arena is missing on a server for tests, and the arena's tests know how to make it. By its name, because every part is also compiled alone. */
	public GamesTest() throws ReflectiveOperationException { Class.forName("dev.season.test.arena.Worlds").getMethod("init").invoke(null); }

	/** Starts a match as soon as its chunks are really there, and cleans up whatever happens. The test server does not rest between two ticks, so a number of ticks alone says nothing on a busy PC. */
	private static void play(GameTestHelper t, StandInMatch m, int players, Consumer<StandInMatch> what) {
		t.startSequence().thenWaitUntil(() -> { if (m.ready()) return; LockSupport.parkNanos(20_000_000); throw t.assertionException("The land is not there"); })
			.thenExecute(() -> { try { m.start(players); what.accept(m); } finally { m.end(); } }).thenSucceed();
	}

	private static int count(Container c, Item item) { int n = 0; for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(item)) n += c.getItem(i).getCount(); return n; }
	private static double onTheBar(ServerPlayer p) { return p.getAttributeValue(Attributes.WAYPOINT_TRANSMIT_RANGE); }

	/** A list that asks for a thing that does not exist would spoil a whole match. */
	@GameTest public void everyThingOfTheRaceAndTheChestExists(GameTestHelper t) {
		for (Thing thing : Stream.concat(RaceThings.ALL.stream(), BingoThings.ALL.stream().map(BingoThings.Task::thing)).toList()) {
			for (String a : thing.accepts()) {
				Identifier id = Identifier.parse(a.replace("#", ""));
				if (!a.startsWith("#")) t.assertTrue(BuiltInRegistries.ITEM.containsKey(id), "no such item: " + a);
				else t.assertTrue(BuiltInRegistries.ITEM.get(TagKey.create(Registries.ITEM, id)).map(s -> s.size() > 0).orElse(false), "no such tag: " + a);
			}
			t.assertTrue(ItemRace.accepts(thing).test(new ItemStack(Kits.item(thing.picture()))), thing.title() + " does not accept its own picture");
			t.assertFalse(ItemRace.accepts(thing).test(new ItemStack(Items.BEDROCK)) || ItemRace.accepts(thing).test(ItemStack.EMPTY), thing.title() + " accepts anything");
		}
		for (int w = 0; w < Waves.last(); w++) for (Waves.Loot l : Waves.loot(w)) {
			List<ItemStack> got = Kits.loot(l, 4);
			t.assertTrue(got.stream().mapToInt(ItemStack::getCount).sum() == l.count(4) && got.stream().noneMatch(s -> s.isEmpty() || s.getCount() > s.getMaxStackSize()), "after wave " + w + ": " + l.item());
		}
		t.succeed();
	}

	/** What somebody can pick up on this land at the start, with stone tools. Nothing here takes luck. */
	private static Set<Item> found(Set<Need> land) {
		Set<Item> all = new HashSet<>(List.of(Items.COBBLESTONE, Items.GRANITE, Items.DIORITE, Items.ANDESITE, Items.DIRT, Items.GRAVEL, Items.FLINT, Items.COAL, Items.RAW_IRON, Items.RAW_COPPER, Items.COBBLED_DEEPSLATE, Items.OAK_LOG, Items.STRIPPED_OAK_LOG));
		Map<Need, List<Item>> there = Map.ofEntries(Map.entry(Need.TREES, List.of(Items.OAK_SAPLING)), Map.entry(Need.SAND, List.of(Items.SAND)), Map.entry(Need.SNOW, List.of(Items.SNOWBALL)), Map.entry(Need.WATER, List.of(Items.CLAY_BALL)),
			Map.entry(Need.ANIMALS, List.of(Items.WHITE_WOOL, Items.LEATHER, Items.BEEF, Items.POPPY, Items.WHEAT_SEEDS)), Map.entry(Need.MONSTERS, List.of(Items.BONE, Items.STRING, Items.SPIDER_EYE, Items.GUNPOWDER, Items.ROTTEN_FLESH)),
			Map.entry(Need.COWS, List.of(Items.LEATHER)), Map.entry(Need.SHEEP, List.of(Items.WHITE_WOOL)), Map.entry(Need.CHICKENS, List.of(Items.FEATHER, Items.EGG)), Map.entry(Need.FISH, List.of(Items.INK_SAC)), Map.entry(Need.CANE, List.of(Items.SUGAR_CANE)),
			Map.entry(Need.PUMPKINS, List.of(Items.PUMPKIN)), Map.entry(Need.MUSHROOMS, List.of(Items.RED_MUSHROOM, Items.BROWN_MUSHROOM, Items.POPPY)), Map.entry(Need.KELP, List.of(Items.KELP)), Map.entry(Need.CLAY, List.of(Items.CLAY_BALL)),
			Map.entry(Need.APPLES, List.of(Items.APPLE)), Map.entry(Need.WHEAT, List.of(Items.WHEAT_SEEDS, Items.WHEAT)), Map.entry(Need.EMERALDS, List.of()));
		for (Need n : land) all.addAll(there.get(n));
		return all;
	}
	/** What they can get once they have made something: ores with better pickaxes, things in buckets, a face in a pumpkin. */
	private static void then(Set<Item> all, Set<Need> land) {
		if (all.contains(Items.IRON_PICKAXE)) { all.addAll(List.of(Items.RAW_GOLD, Items.REDSTONE, Items.LAPIS_LAZULI, Items.DIAMOND)); if (land.contains(Need.EMERALDS)) all.add(Items.EMERALD); }
		if (all.contains(Items.DIAMOND_PICKAXE) && all.contains(Items.LAVA_BUCKET)) all.add(Items.OBSIDIAN);
		if (all.contains(Items.BUCKET)) { all.addAll(List.of(Items.WATER_BUCKET, Items.LAVA_BUCKET)); if (land.contains(Need.COWS)) all.add(Items.MILK_BUCKET); if (land.contains(Need.FISH)) all.add(Items.SALMON_BUCKET); }
		if (all.contains(Items.SHEARS) && all.contains(Items.PUMPKIN)) all.add(Items.CARVED_PUMPKIN);
		if (all.contains(Items.ENCHANTING_TABLE) && all.contains(Items.LAPIS_LAZULI) && all.contains(Items.BOOK)) all.add(Items.ENCHANTED_BOOK);
	}

	/** Goes through Minecraft's own recipes: everything on a list or a card can be made from what this land has, without the Nether, the End or a chest somebody finds. */
	@GameTest public void everyThingCanBeHadWhereItIsAskedFor(GameTestHelper t) {
		MinecraftServer server = t.getLevel().getServer();
		var context = SlotDisplayContext.fromLevel(t.getLevel());
		Map<Set<Need>, Set<Item>> lands = new HashMap<>();
		for (Thing thing : Stream.concat(RaceThings.ALL.stream(), BingoThings.ALL.stream().map(BingoThings.Task::thing)).toList()) {
			Set<Item> has = lands.computeIfAbsent(thing.needs(), land -> {
				Set<Item> all = found(land);
				for (int before = 0; before != all.size(); ) {
					before = all.size();
					for (RecipeHolder<?> r : server.getRecipeManager().getRecipes()) {
						if (!r.id().identifier().getNamespace().equals("minecraft") || r.value().placementInfo().isImpossibleToPlace() || r.value().display().isEmpty()) continue;
						if (r.value().placementInfo().ingredients().stream().allMatch(i -> i.items().anyMatch(h -> all.contains(h.value())))) all.add(r.value().display().getFirst().result().resolveForFirstStack(context).getItem());
					}
					then(all, land);
				}
				return all;
			});
			t.assertTrue(has.stream().anyMatch(i -> ItemRace.accepts(thing).test(new ItemStack(i))), thing.title() + " cannot be had on land with " + thing.needs());
			// So that this test cannot say yes to everything.
			t.assertFalse(has.contains(Items.NETHERITE_INGOT) || has.contains(Items.QUARTZ) || has.contains(Items.BLAZE_ROD) || has.contains(Items.ENDER_PEARL) || has.contains(Items.NAME_TAG), "things from elsewhere");
		}
		t.succeed();
	}

	/** Two squares of one card never go with the same thing, and nobody starts with one. */
	@GameTest public void noThingFillsTwoSquares(GameTestHelper t) {
		List<Item> all = BuiltInRegistries.ITEM.stream().toList();
		Map<Item, Thing> by = new HashMap<>();
		for (Thing thing : BingoThings.ALL.stream().map(BingoThings.Task::thing).toList()) {
			var test = ItemRace.accepts(thing);
			for (Item i : all) if (test.test(new ItemStack(i))) { Thing other = by.putIfAbsent(i, thing); t.assertTrue(other == null || other.family().equals(thing.family()), i + " goes with " + thing.title() + " and " + other); }
			for (Item i : List.of(Items.STONE_PICKAXE, Items.STONE_AXE, Items.STONE_SHOVEL, Items.BREAD, Items.OAK_LOG)) t.assertFalse(test.test(new ItemStack(i)), "everybody starts with " + i + ": " + thing.title());
		}
		t.succeed();
	}

	/** Real land of the arena: the ores no card asks the land about are really there, and what grows on it is found when it is there. */
	@GameTest(maxTicks = 12_000) public void theLandIsSearchedForWhatACardAsks(GameTestHelper t) {
		ServerLevel wild = t.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION, Season.id("arena_wild")));
		int r = 64, x0 = 3_000_000, z0 = 3_000_000;
		BlockPos c = new BlockPos(x0, 80, z0);
		List<ChunkPos> chunks = ChunkPos.rangeClosed(new ChunkPos(c), r / 16).toList();
		for (ChunkPos p : chunks) wild.setChunkForced(p.x, p.z, true);
		t.startSequence().thenWaitUntil(() -> { for (ChunkPos p : chunks) if (wild.getChunkSource().getChunkNow(p.x, p.z) == null) { LockSupport.parkNanos(20_000_000); throw t.assertionException("The land is not there"); } }).thenExecute(() -> {
			Map<Block, Integer> ores = new HashMap<>();
			for (BlockPos p : BlockPos.betweenClosed(x0 - r, -64, z0 - r, x0 + r - 1, 40, z0 + r - 1)) { var s = wild.getBlockState(p); if (!s.isAir()) ores.merge(s.getBlock(), 1, Integer::sum); }
			for (Block ore : List.of(Blocks.DEEPSLATE_DIAMOND_ORE, Blocks.DEEPSLATE_REDSTONE_ORE, Blocks.DEEPSLATE_GOLD_ORE, Blocks.LAPIS_ORE, Blocks.IRON_ORE, Blocks.COPPER_ORE, Blocks.LAVA)) t.assertTrue(ores.getOrDefault(ore, 0) >= 12, "too little " + ore + ": " + ores.get(ore));
			// The same land without and with a field high up in the air.
			List<BlockPos> field = BlockPos.betweenClosedStream(x0 - 20, 250, z0 - 20, x0 + 20, 250, z0 + 20).map(BlockPos::immutable).toList();
			int flags = Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
			Map<Need, Block> grows = Map.of(Need.CANE, Blocks.SUGAR_CANE, Need.PUMPKINS, Blocks.PUMPKIN, Need.KELP, Blocks.KELP_PLANT, Need.CLAY, Blocks.CLAY, Need.WHEAT, Blocks.SHORT_GRASS, Need.EMERALDS, Blocks.EMERALD_ORE);
			Set<Need> before = Land.survey(wild, c, r);
			grows.forEach((need, block) -> {
				for (BlockPos p : field) wild.setBlock(p, block.defaultBlockState(), flags);
				Set<Need> now = Land.survey(wild, c, r);
				t.assertTrue(now.contains(need), "a field of " + block + " is not seen");
				Set<Need> others = new HashSet<>(now);
				others.removeAll(before);
				others.remove(need);
				t.assertTrue(others.isEmpty(), block + " is taken for " + others);
			});
			for (BlockPos p : field) wild.setBlock(p, Blocks.AIR.defaultBlockState(), flags);
			t.assertTrue(Land.survey(wild, c, r).equals(before), "the same as at first");
			for (ChunkPos p : chunks) wild.setChunkForced(p.x, p.z, false);
		}).thenSucceed();
	}

	@GameTest public void bingoCanBePlayedInFourWays(GameTestHelper t) {
		Game bingo = dev.season.arena.Games.get("bingo");
		t.assertTrue(bingo.choices().size() == 2 && bingo.minPlayers() == 2, "two choices, from two players");
		Set<String> rules = new HashSet<>();
		for (int way = 0; way < 4; way++) {
			Game g = bingo.with(way);
			t.assertTrue(g.id().equals("bingo") && g.cost() == 0, "always the same game, and free");
			t.assertTrue(g.minPlayers() == ((way & Bingo.TEAMS) != 0 ? 4 : 2), "players for way " + way);
			t.assertTrue(g.title().contains("Lockout") == ((way & Bingo.LOCKOUT) != 0), "title of way " + way + ": " + g.title());
			t.assertTrue(rules.add(g.rules()) && g.rules().length() < 180, "rules of their own, short enough for the phone: " + g.rules().length());
		}
		t.succeed();
	}

	private static void gets(ServerPlayer p, BingoCard card, int square) { p.getInventory().add(new ItemStack(Kits.item(card.things().get(square).picture()))); }
	/** They have it for a moment and put it away again. Their tools and the card stay. */
	private static void had(StandInMatch m, ServerPlayer p, BingoCard card, int square) {
		ItemStack s = new ItemStack(Kits.item(card.things().get(square).picture()));
		int slot = p.getInventory().getFreeSlot();
		p.getInventory().setItem(slot, s);
		m.ticks(5);
		p.getInventory().setItem(slot, ItemStack.EMPTY);
	}

	@GameTest(maxTicks = 3000) public void theFirstFullLineWinsBingo(GameTestHelper t) {
		play(t, new StandInMatch(t, new Bingo(), 2, 0, false), 2, m -> {
			Bingo.Run run = (Bingo.Run) m.round;
			ServerPlayer a = m.all.get(0), b = m.all.get(1);
			t.assertTrue(a.getInventory().contains(s -> s.is(Games.CARD)) && a.getInventory().contains(s -> s.is(Items.STONE_PICKAXE)), "the card and tools");
			m.ticks(20);
			t.assertTrue(run.squares().free() == 25, "nothing on the card is handed out at the start");
			t.assertTrue(m.boards.get(a.getUUID()).equals(List.of("Best lines", "You: 0 of 5", b.getGameProfile().name() + ": 0 of 5")), "the board: " + m.boards.get(a.getUUID()));
			// Many squares without a line.
			for (int i : new int[] { 0, 1, 3, 4, 5, 7, 8 }) had(m, b, run.card(), i);
			// The middle column, from top to bottom. The highest one is still open, although the other has squares beside it.
			for (int i = 2; i < 22; i += 5) { t.assertFalse(m.over(), "not before the fifth"); had(m, a, run.card(), i); }
			t.assertTrue(run.squares().longest(run.side(a)) == 4, "four of five");
			t.assertTrue(m.title(a).endsWith("one more for a line!") && m.title(b).equals(a.getGameProfile().name() + " needs only one more for a line!"), "both know: " + m.title(a) + " / " + m.title(b));
			m.round.died(a, m.level().damageSources().generic());
			t.assertTrue(run.squares().count(run.side(a)) == 4 && m.alive.contains(a), "whoever dies keeps the squares");
			a.getInventory().clearContent();
			m.until((m.time / 100 + 1) * 100);
			t.assertTrue(a.getInventory().contains(s -> s.is(Games.CARD)), "a new card for whoever has lost it");
			t.assertFalse(m.over(), "still four");
			had(m, a, run.card(), 22);
			t.assertTrue(Set.of(a.getUUID()).equals(m.winners), "the line wins: " + m.winners + ", " + m.nobody);
		});
	}

	@GameTest(maxTicks = 3000) public void inLockoutASquareIsClosedForTheOthers(GameTestHelper t) {
		play(t, new StandInMatch(t, new Bingo().with(Bingo.LOCKOUT), 2, 0, false), 2, m -> {
			Bingo.Run run = (Bingo.Run) m.round;
			ServerPlayer a = m.all.get(0), b = m.all.get(1);
			gets(a, run.card(), 0);
			gets(b, run.card(), 0);
			m.ticks(5);
			t.assertTrue(run.squares().count(run.side(a)) + run.squares().count(run.side(b)) == 1, "only one of them gets it");
			ServerPlayer first = run.squares().has(run.side(a), 0) ? a : b, second = m.other(first);
			first.getInventory().clearContent();
			m.ticks(20);
			t.assertFalse(run.squares().has(run.side(second), 0), "and it stays with them");
			for (int i = 1; i < 5; i++) had(m, first, run.card(), i);
			t.assertFalse(m.over(), "a full line is nothing here");
			for (int i = 5; i < 12; i++) had(m, second, run.card(), i);
			for (int i = 12; i < 19; i++) had(m, first, run.card(), i);
			t.assertTrue(run.squares().count(run.side(first)) == 12 && !m.over(), "twelve of 25 are not enough");
			t.assertTrue(m.title(second).endsWith("needs only one more square!"), "the other is warned: " + m.title(second));
			m.ticks(20);
			t.assertTrue(m.boards.get(second.getUUID()).equals(List.of("Squares", "You: 7", first.getGameProfile().name() + ": 12", "Still open: 6")), "the board: " + m.boards.get(second.getUUID()));
			had(m, first, run.card(), 19);
			t.assertTrue(Set.of(first.getUUID()).equals(m.winners), "thirteen are: " + m.winners);
		});
	}

	@GameTest(maxTicks = 3000) public void aTeamFillsALineTogether(GameTestHelper t) {
		play(t, new StandInMatch(t, new Bingo().with(Bingo.TEAMS), 5, 0, false), 5, m -> {
			Bingo.Run run = (Bingo.Run) m.round;
			List<ServerPlayer> red = m.all.stream().filter(p -> run.side(p) == 0).toList(), blue = m.all.stream().filter(p -> run.side(p) == 1).toList();
			t.assertTrue(red.size() == 3 && blue.size() == 2, "three against two: " + red.size() + ", " + blue.size());
			ServerPlayer guest = m.guest();
			gets(guest, run.card(), 24);
			for (int i = 0; i < 4; i++) had(m, blue.get(i % 2), run.card(), i * 6);
			t.assertTrue(m.title(blue.get(0)).startsWith("\u2714 " + blue.get(1).getGameProfile().name() + ": "), "they hear what the other one has: " + m.title(blue.get(0)));
			t.assertFalse(m.over() || run.squares().has(0, 24), "whoever only watches gets no square for anybody");
			// One of them goes home, and what they had stays with the team.
			m.leave(blue.get(1));
			t.assertTrue(!m.over() && run.squares().count(1) == 4, "one plays on for the team");
			had(m, blue.get(0), run.card(), 24);
			t.assertTrue(Set.of(blue.get(0).getUUID()).equals(m.winners), "the line from corner to corner, for whoever is still here: " + m.winners);
		});
	}

	@GameTest(maxTicks = 3000) public void whoeverLeavesBingoOpensTheirSquares(GameTestHelper t) {
		play(t, new StandInMatch(t, new Bingo().with(Bingo.LOCKOUT), 3, 0, false), 3, m -> {
			Bingo.Run run = (Bingo.Run) m.round;
			ServerPlayer a = m.all.get(0), b = m.all.get(1), c = m.all.get(2);
			had(m, a, run.card(), 7);
			had(m, b, run.card(), 8);
			m.leave(a);
			t.assertTrue(!m.over() && run.squares().free() == 24, "two are left, and the square is open again");
			had(m, c, run.card(), 7);
			t.assertTrue(run.squares().has(run.side(c), 7), "somebody else can have it now");
			m.leave(c);
			t.assertTrue(Set.of(b.getUUID()).equals(m.winners), "the last one wins: " + m.winners);
		});
	}

	@GameTest(maxTicks = 3000) public void whenTimeIsUpMostSquaresWinBingo(GameTestHelper t) {
		play(t, new StandInMatch(t, new Bingo(), 3, 0, false), 3, m -> {
			Bingo.Run run = (Bingo.Run) m.round;
			ServerPlayer a = m.all.get(0), b = m.all.get(1);
			had(m, a, run.card(), 0);
			had(m, b, run.card(), 6);
			had(m, b, run.card(), 13);
			had(m, a, run.card(), 9);
			m.round.timeUp();
			t.assertTrue(Set.of(b.getUUID()).equals(m.winners), "both have two, but one was earlier");
		});
	}

	@GameTest public void allOfThemAreInTheListOfTheArena(GameTestHelper t) {
		for (String id : List.of("manhunt", "bingo", "item_race", "hide_and_seek", "monster_waves", "falling_floor")) {
			t.assertTrue(dev.season.arena.Games.get(id) != null, id + " is missing");
			t.assertTrue(dev.season.arena.Games.get(id).rules().length() < 260, "the rules of " + id + " have to fit on the phone");
			t.assertFalse(dev.season.arena.Games.get(id).icon().isEmpty(), id + " has no picture");
			boolean big = id.equals("manhunt");
			t.assertTrue(dev.season.arena.Games.get(id).cost() == (big ? 1000 : 0), "only the big ones cost something: " + id);
			t.assertTrue(!big || dev.season.arena.Games.get(id).minPlayers() == 3, "a hunt needs three");
		}
		t.succeed();
	}

	@GameTest(maxTicks = 200) public void tilesFallAndTheLastOneWins(GameTestHelper t) {
		play(t, new StandInMatch(t, new FallingFloor(), 3, 70, false), 3, m -> {
			FallingFloor.Run run = (FallingFloor.Run) m.round;
			for (Tile tile : List.of(new Tile(0, 0, 0), new Tile(1, 3, -4), new Tile(2, -9, 2))) t.assertTrue(m.level().getBlockState(run.at(tile)).is(Games.FLOOR), "a tile at " + tile);
			ServerPlayer a = m.all.get(0), b = m.all.get(1), c = m.all.get(2);
			BlockPos under = BlockPos.containing(a.position()).below();
			t.assertTrue(m.level().getBlockState(under).is(Games.FLOOR), "everybody stands on the highest floor");
			m.until(Floors.GRACE - 1);
			t.assertTrue(m.level().getBlockState(under).is(Games.FLOOR), "nothing falls at first");
			m.ticks(Floors.DELAY + 3);
			t.assertTrue(m.level().getBlockState(under).isAir(), "the tile under somebody who waits is gone");
			List<FallingBlockEntity> flying = m.level().getEntitiesOfClass(FallingBlockEntity.class, new AABB(under).inflate(4));
			t.assertTrue(!flying.isEmpty() && flying.stream().noneMatch(f -> f.dropItem), "it falls, and leaves nothing behind");
			t.assertFalse(m.over(), "nobody is out yet");
			Vec3 pit = Vec3.atBottomCenterOf(m.center().below(8));
			m.place(a, pit, 0);
			m.ticks(1);
			t.assertTrue(!m.alive.contains(a) && !m.over(), "whoever falls below the last floor is out");
			m.place(b, pit, 0);
			m.ticks(1);
			t.assertTrue(Set.of(c.getUUID()).equals(m.winners), "the last one wins: " + m.winners + ", " + m.nobody);
			for (ServerPlayer p : List.of(a, b, c)) t.assertTrue(m.boards.get(p.getUUID()).contains("Standing: 1"), "everybody's board counts to the end: " + m.boards.get(p.getUUID()));
		});
	}

	@GameTest(maxTicks = 200) public void seekersAreBlindThenOneHitFinds(GameTestHelper t) {
		play(t, new StandInMatch(t, new HideAndSeek(), 3, 0, false), 3, m -> {
			HideAndSeek.Run run = (HideAndSeek.Run) m.round;
			ServerPlayer seeker = m.all.stream().filter(p -> run.seek().seekers().contains(p.getUUID())).findFirst().orElseThrow(), hider = m.other(seeker);
			t.assertTrue(run.seek().seekers().size() == 1 && run.seek().hiders().size() == 2, "one seeks, two hide");
			t.assertTrue(seeker.hasEffect(MobEffects.BLINDNESS) && !hider.hasEffect(MobEffects.BLINDNESS), "only the seeker sees nothing");
			t.assertTrue(seeker.getItemBySlot(EquipmentSlot.CHEST).is(Items.LEATHER_CHESTPLATE) && hider.getItemBySlot(EquipmentSlot.CHEST).isEmpty(), "only the seeker wears the vest");
			t.assertTrue(m.all.stream().allMatch(p -> onTheBar(p) == 0), "the bar above the hotbar gives nobody away");
			m.place(seeker, seeker.position().add(20, 0, 0), 0);
			m.ticks(1);
			t.assertTrue(seeker.position().distanceTo(m.spot(0, 1, 0)) < 5, "the seeker cannot run off while counting");
			t.assertFalse(m.round.mayHurt(seeker, hider), "hits never hurt");
			m.ticks(1);
			t.assertTrue(run.seek().hiders().size() == 2, "a hit while counting does not count");
			// The arena heals whoever dies and takes all effects away.
			seeker.removeAllEffects();
			m.round.died(seeker, m.level().damageSources().generic());
			t.assertTrue(seeker.hasEffect(MobEffects.BLINDNESS) && run.seek().seekers().contains(seeker.getUUID()), "dying does not take the blindfold off");

			m.until(Seek.COUNT);
			t.assertFalse(seeker.hasEffect(MobEffects.BLINDNESS), "the seeker sees again");
			m.round.mayHurt(hider, seeker);
			m.ticks(1);
			t.assertTrue(run.seek().hiders().size() == 2, "a hider finds nobody");
			m.round.mayHurt(seeker, hider);
			m.round.mayHurt(seeker, hider);
			m.ticks(1);
			t.assertTrue(run.seek().seekers().contains(hider.getUUID()) && hider.getItemBySlot(EquipmentSlot.CHEST).is(Items.LEATHER_CHESTPLATE), "found, and now seeks too");
			ServerPlayer last = m.all.stream().filter(p -> run.seek().hiders().contains(p.getUUID())).findFirst().orElseThrow();

			int glow = Seek.nextGlow(m.time);
			m.ticks(glow);
			t.assertTrue(last.hasEffect(MobEffects.GLOWING) && !seeker.hasEffect(MobEffects.GLOWING), "only the hidden one glows");
			m.round.mayHurt(hider, last);
			m.ticks(1);
			t.assertTrue(Set.of(seeker.getUUID()).equals(m.winners), "everybody is found: the first seeker wins alone");
			t.assertTrue(m.all.stream().allMatch(p -> onTheBar(p) > 0 && !p.hasEffect(MobEffects.GLOWING) && !p.hasEffect(MobEffects.BLINDNESS)), "nothing of the game stays on anybody");
		});
	}

	/** Plays the first part, waits half a second for the server to notice, and then looks. */
	private static void playAndWait(GameTestHelper t, StandInMatch m, int players, Runnable first, Runnable then) {
		t.runAfterDelay(10, () -> { try { m.start(players); first.run(); } catch (RuntimeException | Error e) { m.end(); throw e; } });
		t.runAfterDelay(25, () -> { try { then.run(); } finally { m.end(); } t.succeed(); });
	}

	/** The arena may break a match off without a word. Then the marks of the game must not follow anybody home. */
	@GameTest(maxTicks = 300) public void nothingStaysWhenAMatchIsBrokenOff(GameTestHelper t) {
		StandInMatch m = new StandInMatch(t, new HideAndSeek(), 2, 0, false);
		List<ServerPlayer> both = new ArrayList<>();
		playAndWait(t, m, 2, () -> {
			both.addAll(m.all);
			m.ticks(5);
			t.assertTrue(both.stream().allMatch(p -> onTheBar(p) == 0) && both.stream().anyMatch(p -> p.hasEffect(MobEffects.BLINDNESS)), "hidden while it runs");
			m.breakOff();
		}, () -> t.assertTrue(!m.over() && both.stream().allMatch(p -> onTheBar(p) > 0 && !p.hasEffect(MobEffects.BLINDNESS)), "everybody can be seen again"));
	}

	/** Whoever is out may go home while the others play on, and the arena tells the round nothing about it. */
	@GameTest(maxTicks = 300) public void whoeverIsOutGoesHomeWithNothingOfTheGame(GameTestHelper t) {
		StandInMatch m = new StandInMatch(t, new Manhunt(), 6, 0, false);
		ServerPlayer[] caught = new ServerPlayer[1];
		playAndWait(t, m, 6, () -> {
			Hunt<UUID> hunt = ((Manhunt.Run) m.round).hunt();
			t.assertTrue(hunt.runners().size() == 2, "two run when six play");
			m.until(1);
			caught[0] = m.all.stream().filter(p -> hunt.runs(p.getUUID())).findFirst().orElseThrow();
			m.round.died(caught[0], m.level().damageSources().generic());
			t.assertTrue(!m.over() && !m.alive.contains(caught[0]) && onTheBar(caught[0]) == 0, "one is caught, the other still runs");
			m.leave(caught[0]);
		}, () -> t.assertTrue(!m.over() && onTheBar(caught[0]) > 0 && m.all.stream().allMatch(p -> onTheBar(p) == 0), "only the one who went home is on the bar again"));
	}

	/** The arena brings people home first and tells the round afterwards. By then they have their own effects back. */
	@GameTest(maxTicks = 300) public void whatSomebodyHasAtHomeIsNotTakenAway(GameTestHelper t) {
		play(t, new StandInMatch(t, new HideAndSeek(), 3, 0, false), 3, m -> {
			HideAndSeek.Run run = (HideAndSeek.Run) m.round;
			ServerPlayer hider = m.all.stream().filter(p -> run.seek().hiders().contains(p.getUUID())).findFirst().orElseThrow();
			hider.teleport(new TeleportTransition(m.server().getLevel(Level.NETHER), new Vec3(8.5, 200, 8.5), Vec3.ZERO, 0, 0, TeleportTransition.DO_NOTHING));
			hider.addEffect(new MobEffectInstance(MobEffects.GLOWING, 1000));
			m.leave(hider);
			t.assertTrue(hider.hasEffect(MobEffects.GLOWING) && onTheBar(hider) > 0, "their own glow stays, the mark of the game goes");
			t.assertFalse(m.over(), "one still hides");
		});
	}

	@GameTest(maxTicks = 200) public void whoeverOnlyWatchesIsNeverAskedToSeek(GameTestHelper t) {
		play(t, new StandInMatch(t, new HideAndSeek(), 3, 0, false), 3, m -> {
			HideAndSeek.Run run = (HideAndSeek.Run) m.round;
			ServerPlayer guest = m.guest();
			m.until(Seek.COUNT + 20);
			t.assertTrue(m.boards.get(guest.getUUID()).contains("You watch"), "the board of a guest: " + m.boards.get(guest.getUUID()));
			m.round.mayHurt(guest, m.alive.get(0));
			m.round.mayHurt(guest, m.alive.get(1));
			m.ticks(1);
			t.assertTrue(run.seek().hiders().size() == 2 && !run.seek().seekers().contains(guest.getUUID()), "a guest finds nobody");
			m.leave(guest);
			m.round.timeUp();
			t.assertTrue(m.winners.size() == 2 && !m.winners.contains(guest.getUUID()), "and wins nothing");
		});
	}

	@GameTest(maxTicks = 200) public void theGameGoesOnWithoutTheSeekerWhoLeft(GameTestHelper t) {
		play(t, new StandInMatch(t, new HideAndSeek(), 3, 0, false), 3, m -> {
			HideAndSeek.Run run = (HideAndSeek.Run) m.round;
			ServerPlayer seeker = m.all.stream().filter(p -> run.seek().seekers().contains(p.getUUID())).findFirst().orElseThrow();
			m.ticks(200);
			m.leave(seeker);
			t.assertFalse(m.over(), "two are left, so it goes on");
			ServerPlayer next = m.all.stream().filter(p -> run.seek().seekers().contains(p.getUUID())).findFirst().orElseThrow();
			t.assertTrue(next.hasEffect(MobEffects.BLINDNESS), "the new seeker counts the rest");
			ServerPlayer hider = m.other(next);
			m.round.timeUp();
			t.assertTrue(Set.of(hider.getUUID()).equals(m.winners), "still hidden when time is up");
		});
	}

	@GameTest(maxTicks = 300) public void aWaveComesAndIsBeatenAndTheChestFills(GameTestHelper t) {
		play(t, new StandInMatch(t, new MonsterWaves(), 2, 130, false), 2, m -> {
			MonsterWaves.Run run = (MonsterWaves.Run) m.round;
			BlockPos gate = m.center().offset(m.radius() - 14 + 1, 2, 0), hole = m.center().offset(6, 0, 1);
			ServerPlayer a = m.all.get(0), b = m.all.get(1);
			t.assertTrue(m.level().getBlockState(hole).is(Blocks.SAND) || m.level().getBlockState(hole).is(Blocks.PACKED_MUD), "sand to stand on");
			t.assertTrue(m.level().getBlockState(gate).is(Blocks.IRON_BARS), "the gates are closed at first");
			t.assertTrue(a.getInventory().contains(s -> s.is(Items.IRON_SWORD)), "everybody gets a sword");
			Container chest = (Container) m.level().getBlockEntity(run.chest());
			t.assertTrue(count(chest, Items.ARROW) == 32 && count(chest, Items.GOLDEN_APPLE) == 0, "arrows for two: " + count(chest, Items.ARROW));

			m.until(Siege.FIRST + 1);
			t.assertTrue(run.siege().wave() == 1 && m.level().getBlockState(gate).isAir(), "the first wave opens the gates");
			m.ticks(60);
			t.assertTrue(run.monsters().size() == Waves.monsters(1, 2, false).size(), "all of them are here: " + run.monsters().size());
			t.assertTrue(run.monsters().stream().allMatch(z -> z.isPersistenceRequired() && !z.getItemBySlot(EquipmentSlot.HEAD).isEmpty()), "the sun does not help");

			// One falls and watches from the seats, the other goes on.
			m.round.died(a, m.level().damageSources().generic());
			t.assertTrue(run.sits(a) && m.alive.contains(a) && a.getY() > m.center().getY() + 6 && !m.over(), "a fallen one sits on the seats");
			m.level().setBlock(hole, Blocks.AIR.defaultBlockState(), 2);
			run.monsters().forEach(z -> z.discard());
			m.ticks(1);
			t.assertTrue(run.siege().resting() && run.siege().survived() == 1, "the wave is beaten");
			t.assertTrue(!run.sits(a) && a.getY() < m.center().getY() + 3, "back on the sand");
			t.assertTrue(m.level().getBlockState(gate).is(Blocks.IRON_BARS), "the gates are closed again");
			t.assertTrue(count(chest, Items.GOLDEN_APPLE) == 1 && count(chest, Items.ARROW) == 32 + 24, "the chest was filled again, on top of what was left");
			m.ticks(40);
			t.assertFalse(m.level().getBlockState(hole).isAir(), "the hole is mended");

			// Then both fall.
			m.ticks(Siege.REST);
			t.assertTrue(run.siege().wave() == 2, "the second wave");
			long before = Money.balance(m.server(), a.getUUID());
			m.round.died(a, m.level().damageSources().generic());
			m.round.died(b, m.level().damageSources().generic());
			t.assertTrue(m.nobody != null && m.winners == null, "nobody stands any more");
			t.assertTrue(Money.balance(m.server(), a.getUUID()) == before + Waves.bonus(1), "the bank pays for one wave");
			t.assertTrue(m.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, new AABB(m.center()).inflate(40), e -> e instanceof Enemy).isEmpty(), "no monster is left");
		});
	}

	/** The bonus is new money. The same waves again do not make more of it. */
	@GameTest(maxTicks = 300) public void theWaveBonusIsPaidOnce(GameTestHelper t) {
		play(t, new StandInMatch(t, new MonsterWaves(), 1, 190, false), 1, m -> {
			ServerPlayer p = m.all.getFirst();
			long before = Money.balance(m.server(), p.getUUID());
			for (int turn = 0; turn < 2; turn++) {
				if (turn > 0) { m.nobody = null; m.time = 0; m.round = new MonsterWaves().start(m); while (!m.round.prepare()) {} m.round.begin(); }
				MonsterWaves.Run run = (MonsterWaves.Run) m.round;
				m.ticks(Siege.FIRST + 40);
				run.monsters().forEach(z -> z.discard());
				m.ticks(1);
				t.assertTrue(run.siege().survived() == 1, "one wave beaten");
				m.ticks(Siege.REST + 5);
				m.round.died(p, m.level().damageSources().generic());
				t.assertTrue(m.nobody != null, "alone, so it is over");
				t.assertTrue(Money.balance(m.server(), p.getUUID()) == before + Waves.bonus(1), "paid once, turn " + turn);
			}
		});
	}

	/** Only whoever stays until the end is paid, also from a seat, and switching the monsters off beats no wave. */
	@GameTest(maxTicks = 300) public void nobodyIsPaidForWavesNobodyFought(GameTestHelper t) {
		play(t, new StandInMatch(t, new MonsterWaves(), 3, 250, false), 3, m -> {
			MonsterWaves.Run run = (MonsterWaves.Run) m.round;
			MinecraftServer server = m.server();
			ServerPlayer a = m.all.get(0), b = m.all.get(1), c = m.all.get(2);
			long before = Money.balance(server, a.getUUID());
			m.ticks(Siege.FIRST + 80);
			run.monsters().forEach(z -> z.discard());
			m.ticks(1);
			t.assertTrue(run.siege().survived() == 1, "one wave beaten");
			m.leave(b);
			t.assertFalse(m.over(), "the others go on");
			m.ticks(Siege.REST + 40);
			t.assertTrue(run.siege().wave() == 2 && !run.monsters().isEmpty(), "the second wave");
			m.round.died(a, m.level().damageSources().generic());
			t.assertTrue(run.sits(a) && !m.over(), "one sits, one stands");
			Difficulty was = m.level().getDifficulty();
			try { server.setDifficulty(Difficulty.PEACEFUL, true); run.monsters().forEach(z -> z.discard()); m.ticks(1); } finally { server.setDifficulty(was, true); }
			t.assertTrue(m.nobody != null && m.winners == null && run.siege().survived() == 1, "that ends it, and the wave is not beaten");
			for (ServerPlayer p : List.of(a, c)) t.assertTrue(Money.balance(server, p.getUUID()) == before + Waves.bonus(1), "paid for the one wave");
			t.assertTrue(Money.balance(server, b.getUUID()) == before, "whoever went home before the end gets nothing");
		});
	}

	@GameTest(maxTicks = 200) public void theRunnerIsHuntedAndHuntersComeBack(GameTestHelper t) {
		play(t, new StandInMatch(t, new Manhunt(), 3, 0, false), 3, m -> {
			Hunt<UUID> hunt = ((Manhunt.Run) m.round).hunt();
			ServerPlayer runner = m.all.stream().filter(p -> hunt.runs(p.getUUID())).findFirst().orElseThrow(), hunter = m.other(runner);
			t.assertTrue(hunt.runners().size() == 1 && hunt.hunters().size() == 2, "one runs, two hunt");
			t.assertTrue(m.all.stream().allMatch(p -> onTheBar(p) == 0), "the bar above the hotbar does not show the runner");
			t.assertTrue(m.fences.keySet().equals(java.util.Set.of(runner.getUUID())), "only the runner has a wall around them");
			t.assertTrue(m.timeLeft() == Hunt.HUNT, "nobody has to walk far, so it takes 12 minutes: " + m.timeLeft());
			m.place(runner, runner.position().add(60, 0, 0), 0);
			m.until(20);
			t.assertTrue(hunter.distanceTo(runner) > 40, "nobody is held back any more");
			t.assertTrue(m.round.mayHurt(hunter, runner), "now they may");
			Vec3 needle = m.needles.get(hunter.getUUID());
			t.assertTrue(needle != null && needle.distanceTo(runner.position()) < 1 && !m.needles.containsKey(runner.getUUID()), "the needle points at the runner, and only hunters have one");
			m.round.died(hunter, m.level().damageSources().playerAttack(runner));
			t.assertTrue(m.alive.contains(hunter) && !m.over(), "a hunter who falls comes back");
			t.assertFalse(m.round.mayHurt(runner, hunter), "but is left alone for a moment");
			t.assertFalse(m.round.mayHurt(hunter, runner), "and hurts nobody meanwhile");
			m.round.died(runner, m.level().damageSources().playerAttack(hunter));
			t.assertTrue(m.winners != null && m.winners.size() == 2 && !m.winners.contains(runner.getUUID()), "the hunters win together");
			t.assertTrue(m.all.stream().allMatch(p -> onTheBar(p) > 0), "everybody is on the bar again");
		});
	}

	@GameTest(maxTicks = 200) public void theFirstWithAllFiveWins(GameTestHelper t) {
		play(t, new StandInMatch(t, new ItemRace(), 2, 0, false), 2, m -> {
			List<Thing> list = ((ItemRace.Run) m.round).list();
			t.assertTrue(list.size() == RaceThings.LEVELS && list.stream().map(Thing::level).collect(Collectors.toSet()).size() == 5, "one of every level");
			ServerPlayer a = m.all.get(0), b = m.all.get(1);
			t.assertTrue(a.getInventory().contains(s -> s.is(Games.LIST)) && a.getInventory().contains(s -> s.is(Items.STONE_PICKAXE)), "the list and tools");
			m.ticks(20);
			t.assertFalse(m.over() || m.boards.get(a.getUUID()).stream().anyMatch(s -> s.startsWith("\u2714")), "nothing of the list is handed out at the start: " + m.boards.get(a.getUUID()));
			for (int i = 0; i < 5; i++) {
				t.assertFalse(m.over(), "not before the last thing");
				a.getInventory().add(new ItemStack(Kits.item(list.get(i).picture())));
				m.ticks(5);
				// It counts once somebody had it, so it may go again.
				a.getInventory().clearContent();
				m.ticks(5);
			}
			t.assertTrue(Set.of(a.getUUID()).equals(m.winners) && !m.winners.contains(b.getUUID()), "all five: " + m.winners);
		});
	}
}
