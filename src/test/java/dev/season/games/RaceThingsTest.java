package dev.season.games;

import static org.junit.jupiter.api.Assertions.*;

import dev.season.games.RaceThings.Need;
import dev.season.games.RaceThings.Thing;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class RaceThingsTest {
	@Test void fromEasyToHardAndNoFamilyTwice() {
		for (int seed = 0; seed < 2000; seed++) {
			EnumSet<Need> land = EnumSet.noneOf(Need.class);
			for (Need n : Need.values()) if ((seed >> n.ordinal() & 1) != 0) land.add(n);
			List<Thing> list = RaceThings.pick(land, Set.of(), new Random(seed));
			assertEquals(5, list.size());
			for (int i = 0; i < 5; i++) assertEquals(i + 1, list.get(i).level());
			assertEquals(5, list.stream().map(Thing::family).distinct().count());
			for (Thing t : list) assertTrue(land.containsAll(t.needs()), t.title() + " cannot be found here");
		}
	}

	@Test void notTheSameListAgain() {
		Set<String> last = new HashSet<>();
		Random random = new Random(5);
		for (int i = 0; i < 300; i++) {
			Set<String> now = RaceThings.pick(EnumSet.noneOf(Need.class), last, random).stream().map(Thing::title).collect(Collectors.toSet());
			for (String s : now) assertFalse(last.contains(s), s + " twice in a row");
			last = now;
		}
	}

	@Test void everyThingHasAPictureAndAHintAndCanComeUp() {
		Set<String> seen = new HashSet<>(), titles = new HashSet<>();
		Random random = new Random(9);
		for (int i = 0; i < 4000; i++) RaceThings.pick(EnumSet.allOf(Need.class), Set.of(), random).forEach(t -> seen.add(t.title()));
		for (Thing t : RaceThings.ALL) {
			assertTrue(titles.add(t.title()), t.title() + " is there twice");
			assertTrue(t.title().length() <= 24, t.title() + " does not fit on the board at the side");
			assertTrue(t.picture().startsWith("minecraft:"));
			assertTrue(t.hint().length() > 8 && t.hint().length() < 90);
			assertTrue(seen.contains(t.title()), t.title() + " is never asked for");
		}
	}
}
