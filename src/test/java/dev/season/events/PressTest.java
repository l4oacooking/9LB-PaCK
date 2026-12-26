package dev.season.events;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

class PressTest {
	private record S(String what, int weight, long at, String group, String who) {}

	private static Press.Choice<S> choose(List<S> all, long now) { return Press.choose(all, now, S::weight, S::at, S::group, S::who); }

	@Test void onlySalesToTheBankAreNews() {
		assertTrue(Press.soldToBank("Sold 64 Diamond"));
		assertTrue(Press.soldToBank("Sold 64 Diamond, $1,200 to the loan"), "a part of it going to the loan changes nothing");
		assertFalse(Press.soldToBank("Sold 3 Elytra to Ben"), "the market writes about that itself");
		assertFalse(Press.soldToBank("Sold 3 Elytra to Ben, $1,200 to the loan"));
		assertFalse(Press.soldToBank("Ticket sold"));
		assertFalse(Press.soldToBank("Bounty"));
	}

	@Test void oneNightOneStory() {
		assertTrue(Press.sameNight("Ann slept in Ben's bed", "bed ann", "Ann"));
		assertTrue(Press.sameNight("Secret mission done: Ann was sleeping at Ben's", "bed ann", "Ann"));
		assertFalse(Press.sameNight("Ann slept in Ben's bed", "bed cleo", "Cleo"), "somebody else");
		assertFalse(Press.sameNight("Ann slept in Ben's bed", "fall", "Ann"), "another story about the same person stays");
		assertFalse(Press.sameNight("Ann has dug up the bedrock", "bed ann", "Ann"), "bedrock is no bed");
	}

	@Test void theBiggestComesFirst() {
		Press.Choice<S> c = choose(List.of(new S("small", 10, 0, "a", null), new S("dragon", 100, 0, "b", "Ann"), new S("bed", 55, 0, "c", "Ben")), 100);
		assertEquals(List.of("dragon", "bed", "small"), c.issue().stream().map(S::what).toList());
		assertTrue(c.rest().isEmpty());
	}

	@Test void notFiveTimesTheSame() {
		List<S> all = new ArrayList<>();
		for (int i = 0; i < 5; i++) all.add(new S("fall " + i, 50, i, "fall", "p" + i));
		for (int i = 0; i < 6; i++) all.add(new S("ann " + i, 40, i, "g" + i, "Ann"));
		Press.Choice<S> c = choose(all, 100);
		assertEquals(2, c.issue().stream().filter(s -> s.group.equals("fall")).count());
		assertEquals(3, c.issue().stream().filter(s -> "Ann".equals(s.who)).count());
		assertEquals("fall 4", c.issue().getFirst().what, "of two equal ones the newer one");
	}

	@Test void everyStoryOnceAndNoneIsLost() {
		List<S> all = new ArrayList<>();
		for (int i = 0; i < 30; i++) all.add(new S("s" + i, i % 9, i * 10, "g" + i % 12, "p" + i % 7));
		List<S> draft = all, printed = new ArrayList<>();
		for (int n = 0; n < 12 && !draft.isEmpty(); n++) {
			Press.Choice<S> c = choose(draft, 300);
			assertTrue(!c.issue().isEmpty() && c.issue().size() <= Press.STORIES);
			assertEquals(draft.size(), c.issue().size() + c.rest().size());
			printed.addAll(c.issue());
			draft = c.rest();
		}
		assertEquals(30, printed.size());
		assertEquals(30, new HashSet<>(printed).size());
	}

	@Test void nobodyWantsOldNews() {
		List<S> all = new ArrayList<>();
		for (int i = 0; i < 9; i++) all.add(new S("old " + i, 9, 0, "g" + i, null));
		assertTrue(choose(all, 5 * Schedule.DAY).rest().isEmpty());
		assertEquals(1, choose(all, Schedule.DAY).rest().size());
	}
}
