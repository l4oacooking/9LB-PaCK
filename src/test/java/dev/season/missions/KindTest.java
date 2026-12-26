package dev.season.missions;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class KindTest {
	private static final String FRIEND = "Sixteen_Letters_", ME = "Me_Me_Me";

	@Test void thereAreEnough() {
		assertTrue(Kind.values().length >= 14, "the plan wants at least 14 missions");
		Set<String> titles = new HashSet<>();
		for (Kind k : Kind.values()) assertTrue(titles.add(k.title), "two missions are called " + k.title);
	}

	@Test void payIsWithinThePlan() {
		for (Kind k : Kind.values()) {
			assertTrue(k.pay >= 300 && k.pay <= 1500, k + " pays " + k.pay);
			assertEquals(0, k.pay % 100, k + " pays an odd sum");
		}
	}

	@Test void textsAreComplete() {
		for (Kind k : Kind.values()) {
			for (String s : new String[] { k.task(FRIEND), k.tip(FRIEND), k.after(FRIEND), k.headline(FRIEND, ME), k.story(FRIEND, ME) }) assertFalse(s.contains("{") || s.contains("}") || s.contains("  "), k + ": " + s);
			assertFalse(k.task(FRIEND).isBlank() || k.tip(FRIEND).isBlank() || k.after(FRIEND).isBlank(), k + " has an empty text");
			assertEquals(k.news(), !k.story(FRIEND, ME).isEmpty(), k + " needs a headline and a story, or none of both");
			// The friend is told what happened, not who it was, and the one with the mission must not appear in their own task.
			assertFalse(k.after(FRIEND).contains(ME));
			if (k.others == 1) assertTrue(k.task(FRIEND).contains(FRIEND), k + " does not say whom it is about");
			assertTrue(k.task(FRIEND).length() <= 110, k + " is too long for the menu");
		}
	}

	@Test void whatHappensAtHomeNamesTheFriend() { for (Kind k : Kind.values()) if (k.stay > 0) assertTrue(k.home, k + " leaves something somewhere, but not at a home"); }

	@Test void idsFindTheirKind() {
		for (Kind k : Kind.values()) assertSame(k, Kind.of(k.id()));
		assertNull(Kind.of("dropped_long_ago"));
	}

	@Test void duckStaysOneGameDay() { assertEquals(Rules.DAY, Kind.DUCK.stay * Rules.SECOND); }
}
