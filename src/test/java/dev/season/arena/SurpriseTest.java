package dev.season.arena;

import static org.junit.jupiter.api.Assertions.*;

import dev.season.arena.Surprise.Plan;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SurpriseTest {
	private static final List<String> ALL = List.of("a", "b", "c");

	@Test void theNextOneIsOneToTwoHoursAway() {
		Random random = new Random(1);
		int least = Integer.MAX_VALUE, most = 0;
		for (int i = 0; i < 20_000; i++) { int n = Surprise.draw(random); least = Math.min(least, n); most = Math.max(most, n); }
		assertTrue(least >= 72_000 && least < 73_000, "at least " + least);
		assertTrue(most <= 144_000 && most > 143_000, "at most " + most);
	}

	@Test void theWaitingIsDrawnOnceAndThenOnlyGetsShorter() {
		Random random = new Random(2);
		assertFalse(Plan.NEW.due());
		Plan p = Plan.NEW.after(Surprise.STEP, random);
		int first = p.left();
		assertTrue(first >= Surprise.LEAST - Surprise.STEP);
		int seconds = 0;
		while (!p.due()) { Plan n = p.after(Surprise.STEP, random); assertEquals(Math.max(0, p.left() - Surprise.STEP), n.left()); p = n; seconds++; }
		assertEquals((first + 19) / 20, seconds);
		// Somebody is in a match, or too few are here: it stays due and is not drawn again.
		assertTrue(p.after(Surprise.STEP, random).due());
	}

	@Test void neverTheSameTwiceInARow() {
		Random random = new Random(3);
		Plan p = new Plan(0, "", "");
		Set<String> seen = new HashSet<>();
		for (int i = 0; i < 300; i++) {
			String g = p.pick(ALL, random);
			assertNotEquals(p.last(), g);
			seen.add(g);
			p = p.announced(g, random);
			assertFalse(p.due());
		}
		assertEquals(Set.copyOf(ALL), seen);
	}

	@Test void theSameAgainIfThereIsNoOther() {
		assertEquals("a", new Plan(0, "a", "").pick(List.of("a"), new Random(4)));
		assertNull(new Plan(0, "a", "").pick(List.of(), new Random(4)));
	}

	@Test void whatWasPutOffComesNext() {
		Random random = new Random(5);
		Plan p = new Plan(0, "", "").announced("b", random).putOff("b");
		assertEquals(10 * 60 * 20, p.left());
		for (int i = 0; i < 20; i++) assertEquals("b", p.pick(ALL, random));
		// Too few people for that one now: another one, and not nothing.
		assertEquals("c", p.pick(List.of("c"), random));
		assertEquals("", p.announced("b", random).next());
	}

	@Test void aSmallGameMayComeFirstUntilTheLastMinute() {
		assertTrue(Surprise.givesWay(Surprise.AHEAD, 0, 3));
		assertTrue(Surprise.givesWay(Surprise.LAST_CALL + 1, 2, 3));
		assertFalse(Surprise.givesWay(Surprise.LAST_CALL, 0, 3), "in the last minute");
		assertFalse(Surprise.givesWay(Surprise.AHEAD, 3, 3), "enough people wait for it");
		assertEquals("", Surprise.whyNot("Manhunt", 5000, 1, 3, false));
		assertEquals("Manhunt starts in 0:45. Start yours when it is over.", Surprise.whyNot("Manhunt", 45 * 20, 1, 3, false));
		assertEquals("Manhunt starts by itself in 4:10 and costs nobody anything. Say yes to that one.", Surprise.whyNot("Manhunt", 250 * 20, 0, 3, true));
	}

	@Test void theBarAndTheClockGoTogether() {
		assertEquals("Last one alive in 5:00", Surprise.bar("Last one alive", Surprise.AHEAD));
		assertEquals("Last one alive in 4:32", Surprise.bar("Last one alive", 272 * 20));
		assertEquals("0:01", Surprise.clock(1));
		assertEquals("0:00", Surprise.clock(0));
		assertEquals(1, Surprise.full(Surprise.AHEAD));
		assertEquals(0.5F, Surprise.full(Surprise.AHEAD / 2));
		assertEquals(0, Surprise.full(0));
		float was = 2;
		for (int left = Surprise.AHEAD; left >= 0; left--) { float full = Surprise.full(left); assertTrue(full <= was && full >= 0 && full <= 1); was = full; }
	}

	@Test void theChatSaysWhatIsMissing() {
		assertEquals("Last one alive in 5 minutes, be ready!", Surprise.first("Last one alive"));
		assertEquals("Manhunt in 1 minute! It needs 2 more players, say yes on your phone.", Surprise.lastCall("Manhunt", 1, 3));
		assertEquals("Manhunt in 1 minute! It needs 1 more player, say yes on your phone.", Surprise.lastCall("Manhunt", 2, 3));
		assertEquals("Manhunt in 1 minute! 4 of you play.", Surprise.lastCall("Manhunt", 4, 3));
		// Whoever joins later is told what is left.
		assertEquals(List.of("in 5 minutes", "in 5 minutes", "in 3 minutes", "in 2 minutes", "in 1 minute", "in 1 minute"), java.util.stream.IntStream.of(6000, 5998, 3500, 1801, 1100, 5).mapToObj(Surprise::in).toList());
	}
}
