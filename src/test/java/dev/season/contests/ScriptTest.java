package dev.season.contests;

import static dev.season.contests.Script.Beat.*;
import static org.junit.jupiter.api.Assertions.*;

import dev.season.contests.Script.Beat;
import dev.season.contests.Script.Round;
import dev.season.contests.Script.Step;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ScriptTest {
	private static List<Beat> play(boolean karaoke, Round... rounds) {
		List<Beat> beats = new ArrayList<>();
		for (Step s = Step.PREPARE; s.beat() != END && beats.size() < 200; beats.add(s.beat())) s = Script.next(karaoke, List.of(rounds), s);
		return beats;
	}

	@Test void awards() {
		assertEquals(List.of(OPENING, CATEGORY, CANDIDATE, CANDIDATE, VOTE, DRUM, OPEN, WINNER, CATEGORY, CANDIDATE, DRUM, OPEN, WINNER, END), play(false, new Round(2, true), new Round(1, false)));
	}

	@Test void karaoke() {
		assertEquals(List.of(OPENING, SING, VOTE, SCORE, TABLE, SING, VOTE, SCORE, DRUM, OPEN, WINNER, END), play(true, new Round(1, true), new Round(1, true)));
	}

	@Test void nothingToShow() { assertEquals(List.of(OPENING, END), play(false)); }

	@Test void theEndStays() { assertEquals(new Step(END, 1, 0), Script.next(false, List.of(new Round(1, true)), new Step(END, 1, 0))); }

	@Test void everyCandidateIsShownOnce() {
		List<Round> rounds = List.of(new Round(3, true), new Round(4, true));
		List<Step> shown = new ArrayList<>();
		for (Step s = Step.PREPARE; s.beat() != END; s = Script.next(false, rounds, s)) if (s.beat() == CANDIDATE) shown.add(s);
		assertEquals(List.of(new Step(CANDIDATE, 0, 0), new Step(CANDIDATE, 0, 1), new Step(CANDIDATE, 0, 2), new Step(CANDIDATE, 1, 0), new Step(CANDIDATE, 1, 1), new Step(CANDIDATE, 1, 2), new Step(CANDIDATE, 1, 3)), shown);
	}

	/** Whoever waits for the host must not wait for ever: only pictures wait, everything with a drum or a clock goes on alone. */
	@Test void whatHasAClockGoesOnAlone() { for (Beat b : Beat.values()) assertEquals(b == VOTE || b == DRUM || b == OPEN, b.timed(), "" + b); }

	/** A vote of 500 ticks that began at 1000. */
	private static long ends(long now, long until, List<String> here, String... voted) { return Script.voteEnds(now, 1000, until, 500, here, Set.of(voted)); }

	@Test void aVoteEndsSoonerWhenEverybodyHasVoted() {
		assertEquals(1500, ends(1300, 1500, List.of("Alex", "Ben"), "Alex"), "Ben has not voted");
		assertEquals(1300 + Script.LAST, ends(1300, 1500, List.of("Alex", "Ben"), "Alex", "Ben", "Cleo, who has left"));
		assertEquals(1320, ends(1310, 1320, List.of("Alex"), "Alex"), "never later than it would have ended");
		assertEquals(1500, ends(1000 + Script.SETTLE - 1, 1500, List.of("Alex"), "Alex"), "right after a restart the others are still on their way");
		assertEquals(1500, ends(1499, 1500, List.of("Alex")), "whoever does not want to vote does not stop the show");
	}

	@Test void aVoteWaitsWhileNobodyIsThere() {
		long until = 1500;
		for (long now = 1000; now < 9000; now += 5) {
			until = ends(now, until, List.of(), now < 5000 ? new String[0] : new String[] {"Alex"});
			assertTrue(until - now >= 400 && until - now <= 500, "whoever comes back has time to vote: " + (until - now));
		}
		assertEquals(until, ends(9000, until, List.of("Ben"), "Alex"), "then it goes on as usual");
	}

	@Test void backOnlyAmongPictures() {
		assertEquals(new Step(CANDIDATE, 1, 1), Script.back(new Step(CANDIDATE, 1, 2)));
		assertEquals(new Step(CATEGORY, 1, 0), Script.back(new Step(CANDIDATE, 1, 0)));
		for (Beat b : Beat.values()) if (b != CANDIDATE) assertEquals(new Step(b, 1, 0), Script.back(new Step(b, 1, 0)), "no way back from " + b);
	}
}
