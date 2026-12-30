package dev.season.games;

import static org.junit.jupiter.api.Assertions.*;

import dev.season.games.RaceThings.Need;
import dev.season.games.RaceThings.Thing;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class BingoCardTest {
	/** Any land there can be, from one that has nothing but caves to one that has everything. */
	private static EnumSet<Need> land(int seed) {
		Random random = new Random(seed * 77L);
		int rich = seed % 6;
		EnumSet<Need> land = EnumSet.noneOf(Need.class);
		for (Need n : Need.values()) if (random.nextInt(5) < rich) land.add(n);
		return land;
	}
	private static List<Integer> alone(BingoCard card) { return card.tasks().stream().map(BingoThings.Task::alone).toList(); }
	private static Set<String> titles(BingoCard card) { return card.things().stream().map(Thing::title).collect(Collectors.toSet()); }

	@Test void twelveLinesOfFive() {
		assertEquals(12, BingoCard.LINES.length);
		assertEquals(12, Arrays.stream(BingoCard.LINES).distinct().count());
		for (int line : BingoCard.LINES) assertEquals(5, Integer.bitCount(line));
		Set<Integer> lines = Arrays.stream(BingoCard.LINES).boxed().collect(Collectors.toSet());
		assertTrue(lines.contains(0b11111), "the highest row");
		assertTrue(lines.contains(1 | 1 << 5 | 1 << 10 | 1 << 15 | 1 << 20), "the left column");
		assertTrue(lines.contains(1 | 1 << 6 | 1 << 12 | 1 << 18 | 1 << 24), "from the left corner at the top");
		assertTrue(lines.contains(1 << 4 | 1 << 8 | 1 << 12 | 1 << 16 | 1 << 20), "from the right corner at the top");
	}

	/** The user's wish: a real task, not five minutes. Counted for one player who does nothing twice. */
	@Test void noLineIsQuickAndAllTakeAboutAsLong() {
		int[] quickest = new int[100];
		for (int seed = 0; seed < 3000; seed++) {
			int[] minutes = BingoCard.draw(land(seed), Set.of(), new Random(seed)).minutes();
			assertEquals(12, minutes.length);
			int least = Arrays.stream(minutes).min().orElseThrow(), most = Arrays.stream(minutes).max().orElseThrow();
			assertTrue(least >= 25, "a line of " + least + " minutes, seed " + seed);
			assertTrue(most <= 50, "a line of " + most + " minutes, seed " + seed);
			assertTrue(most - least <= 10, "lines from " + least + " to " + most + " minutes, seed " + seed);
			quickest[least]++;
		}
		int within = 0;
		for (int m = 25; m <= 40; m++) within += quickest[m];
		assertTrue(within > 2950, "cards that good play decides within 25 to 40 minutes: " + within + " of 3000");
	}

	/** What is shared counts once: the same cave, the same diamonds. */
	@Test void theMinutesOfALine() {
		List<BingoThings.Task> card = new java.util.ArrayList<>();
		for (String title : List.of("A cauldron", "A compass", "A clock", "A jukebox", "Obsidian")) card.add(BingoThings.ALL.stream().filter(t -> t.thing().title().equals(title)).findFirst().orElseThrow());
		assertEquals(List.of(8, 12, 15, 16, 19), card.stream().map(BingoThings.Task::alone).toList());
		for (BingoThings.Task t : BingoThings.ALL) if (card.size() < 25 && !card.contains(t)) card.add(t);
		// Cave 2, iron 4, down 4, redstone 1, gold 3, diamonds 5, pickaxe 2, lava 1, and for the things themselves 2 + 1 + 1 + 1 + 1.
		assertEquals(28, new BingoCard(card).minutes()[0]);
	}

	/** On land that has everything the five groups are the five levels, and every line has one of each. */
	@Test void everyLineHasOneOfEachLevel() {
		for (int seed = 0; seed < 600; seed++) {
			BingoCard card = BingoCard.draw(EnumSet.allOf(Need.class), Set.of(), new Random(seed));
			for (int line : BingoCard.LINES) {
				int levels = 0;
				for (int i = 0; i < 25; i++) if ((line >> i & 1) != 0) levels |= 1 << card.things().get(i).level();
				assertEquals(0b111110, levels, "one thing of every level in every line, seed " + seed);
			}
		}
	}

	@Test void theMiddleIsHard() {
		for (int seed = 0; seed < 600; seed++) {
			List<Integer> alone = alone(BingoCard.draw(land(seed), Set.of(), new Random(seed)));
			assertTrue(alone.get(12) >= alone.stream().sorted().toList().get(15), "one of the ten hardest is in the middle, seed " + seed + ": " + alone);
		}
	}

	/** Nothing of what everybody has by the way. The race keeps those. */
	@Test void nothingIsAPresent() {
		Set<String> easy = Set.of("stone_sword", "stone_hoe", "stripped_oak_log", "oak_stairs", "oak_fence", "wheat_seeds", "poppy", "composter", "flint", "coarse_dirt", "polished_granite", "red_dye", "rotten_flesh", "string", "bone",
			"cobbled_deepslate", "fletching_table", "furnace", "chest", "torch", "ladder", "lever", "bucket", "shears", "shield", "iron_ingot", "bow", "painting", "white_bed", "glass");
		for (BingoThings.Task t : BingoThings.ALL) {
			assertTrue(t.alone() >= 6, t.thing().title() + " takes only " + t.alone() + " minutes");
			for (String a : t.thing().accepts()) assertFalse(easy.contains(a.replace("minecraft:", "")), a);
		}
		for (Thing old : RaceThings.ALL) if (old.level() < 4) assertTrue(BingoThings.ALL.stream().noneMatch(t -> t.thing().accepts().stream().anyMatch(old.accepts()::contains)), old.title() + " is for the race only");
	}

	@Test void nothingTwiceAndNothingThatIsNotThere() {
		for (int seed = 0; seed < 3000; seed++) {
			EnumSet<Need> land = land(seed);
			List<Thing> card = BingoCard.draw(land, Set.of(), new Random(seed * 31L)).things();
			assertEquals(25, card.stream().map(Thing::title).distinct().count());
			assertEquals(25, card.stream().map(Thing::family).distinct().count(), "never two of nearly the same thing, seed " + seed);
			for (Thing t : card) assertTrue(land.containsAll(t.needs()), t.title() + " cannot be found here");
		}
	}

	@Test void theHardThingsAreNotAlwaysInTheSamePlaces() {
		Set<List<Integer>> patterns = new HashSet<>();
		Set<Integer> corner = new HashSet<>();
		for (int seed = 0; seed < 1200; seed++) {
			List<Integer> levels = BingoCard.draw(EnumSet.allOf(Need.class), Set.of(), new Random(seed)).things().stream().map(Thing::level).toList();
			patterns.add(levels);
			corner.add(levels.getFirst());
		}
		assertEquals(Set.of(1, 2, 3, 4, 5), corner);
		// 240 ways to lay five groups, and in two of five of them a hard one is in the middle.
		assertEquals(96, patterns.size());
	}

	@Test void theNextCardIsMostlyNew() {
		Random random = new Random(3);
		for (EnumSet<Need> land : List.of(EnumSet.allOf(Need.class), EnumSet.noneOf(Need.class))) {
			Set<String> last = Set.of();
			int again = 0;
			for (int i = 0; i < 300; i++) {
				Set<String> now = titles(BingoCard.draw(land, last, random));
				for (String s : now) if (last.contains(s)) again++;
				last = now;
			}
			assertTrue(again < 300 * (land.isEmpty() ? 23 : 9), "things that come twice in a row on 300 cards: " + again + " on " + land);
		}
	}

	@Test void everyThingHasAPictureAndAHintAndCanComeUp() {
		Set<String> seen = new HashSet<>(), titles = new HashSet<>();
		Random random = new Random(9);
		for (int i = 0; i < 600; i++) seen.addAll(titles(BingoCard.draw(EnumSet.allOf(Need.class), Set.of(), random)));
		for (Thing t : BingoThings.ALL.stream().map(BingoThings.Task::thing).toList()) {
			assertTrue(titles.add(t.title()), t.title() + " is there twice");
			assertTrue(t.title().length() <= 24, t.title() + " is too long");
			assertTrue(t.picture().startsWith("minecraft:"));
			assertTrue(t.hint().length() > 8 && t.hint().length() < 90, t.hint());
			assertTrue(seen.contains(t.title()), t.title() + " is never asked for");
			// It is always day in a tournament.
			assertFalse(t.hint().contains("night"), t.hint());
		}
	}
}
