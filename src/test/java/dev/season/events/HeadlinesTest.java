package dev.season.events;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class HeadlinesTest {
	private static final Pattern BRACE = Pattern.compile("\\{(\\w+)}");
	/** What the reporter fills in, by the kind of story. Everything has {name}, except for stories about nobody. */
	private static final Set<String> NOBODY = Set.of("crash.lost", "cart.safe", "fish.none", "moon.quiet");

	private static Set<String> braces(String s) { Set<String> out = new HashSet<>(); Matcher m = BRACE.matcher(s); while (m.find()) out.add(m.group(1)); return out; }

	private static Set<String> given(String key) {
		if (NOBODY.contains(key)) return Set.of();
		if (key.endsWith("rich")) return Set.of("name", "loot", "n", "other");
		for (Cause c : Cause.values()) if (c.key().equals(key)) return Set.of("name", "n", "other");
		return switch (key) {
			case "bed.wrong" -> Set.of("name", "other");
			case "pet" -> Set.of("name", "item");
			case "survived", "survived.water", "sale", "deaths", "cart.robbed", "cart.paid", "moon" -> Set.of("name", "n");
			case "fish.record" -> Set.of("name", "n", "item");
			default -> Set.of("name");
		};
	}

	@Test void manyAndAllDifferent() {
		assertTrue(Headlines.count() >= 60, "the plan wants at least 60, there are " + Headlines.count());
		Set<String> headlines = new HashSet<>(), ids = new HashSet<>();
		for (String key : Headlines.keys()) for (Headlines.Text t : Headlines.of(key)) {
			assertTrue(headlines.add(t.headline()), "twice: " + t.headline());
			assertTrue(ids.add(t.id()), t.id());
			assertFalse(t.headline().isBlank() || t.body().isBlank(), key);
			assertTrue(t.headline().length() <= 78, "too long for a headline: " + t.headline());
			assertTrue(t.body().length() <= 240, "too long for a column: " + t.body());
			assertFalse(t.headline().endsWith("."), t.headline());
		}
	}

	@Test void everythingThatCanHappenHasWords() {
		for (Cause c : Cause.values()) assertTrue(Headlines.has(c.key()), "nobody can write about " + c);
		for (String key : List.of("rich", "deaths", "survived", "survived.water", "bed.wrong", "sale", "pet", "crash.open", "crash.lost", "cart.robbed", "cart.safe", "cart.paid", "fish.record", "fish.none", "moon", "moon.quiet", "wither.killed", "dragon.killed", "photo"))
			assertTrue(Headlines.has(key), key);
		assertTrue(Headlines.firsts().size() >= 10);
		for (String id : Headlines.firsts()) assertTrue(Headlines.has(id) && id.contains("/"), id);
	}

	@Test void noBraceStaysOpen() {
		for (String key : Headlines.keys()) for (Headlines.Text t : Headlines.of(key)) {
			Set<String> used = braces(t.headline() + t.body());
			used.removeAll(given(key));
			assertTrue(used.isEmpty(), key + " asks for " + used + ": " + t.headline());
		}
	}

	@Test void filledIn() {
		assertEquals("Ann falls 30 blocks", Headlines.fill("{name} falls {n} blocks", Map.of("name", "Ann", "n", "30")));
		assertEquals("$5 {n}", Headlines.fill("{n}", Map.of("n", "$5 {n}")), "a name with a brace or a dollar in it does no harm");
	}

	@Test void aCapitalLetterButNobodysNameIsChanged() {
		Map<String, String> words = Map.of("name", "anna_3", "other", "xXbenXx", "loot", "a diamond", "n", "30");
		assertEquals("anna_3 feeds a diamond to lake", Headlines.headline(new Headlines.Text("", "{name} feeds {loot} to lake", ""), words));
		assertEquals("xXbenXx finds a diamond", Headlines.headline(new Headlines.Text("", "{other} finds {loot}", ""), words));
		assertEquals("A diamond looking for new owner", Headlines.headline(new Headlines.Text("", "{loot} looking for new owner", ""), words));
		for (String key : Headlines.keys()) if (!NOBODY.contains(key)) for (Headlines.Text t : Headlines.of(key))
			assertTrue((Headlines.headline(t, words) + Headlines.fill(t.body(), words)).contains("anna_3"), key + " does not say who it was: " + t.headline());
	}

	@Test void notTheSameOneAgainSoon() {
		Random r = new Random(7);
		for (String key : Headlines.keys()) {
			List<Headlines.Text> all = Headlines.of(key);
			List<String> used = new ArrayList<>();
			Set<String> seen = new HashSet<>();
			for (int i = 0; i < all.size(); i++) { Headlines.Text t = Headlines.pick(key, used, r); seen.add(t.id()); used.add(t.id()); }
			assertEquals(all.size(), seen.size(), key + ": one came twice before all had their turn");
			assertNotNull(Headlines.pick(key, used, r), "when all are used it starts again");
		}
	}

	@Test void smallThings() {
		Random r = new Random(8);
		List<String> ads = Headlines.lines("ad", 9, List.of(), r);
		assertEquals(9, new HashSet<>(ads).size());
		List<String> again = Headlines.lines("ad", 5, ads, r);
		assertTrue(again.stream().noneMatch(ads::contains), "used ads come back too early");
		for (String kind : List.of("quote", "weather", "motto")) assertEquals(1, Headlines.lines(kind, 1, List.of(), r).size());
	}
}
