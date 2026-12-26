package dev.season.jobs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class BountyTest {
	private static final UUID ANN = new UUID(0, 1), BOB = new UUID(0, 2), CAT = new UUID(0, 3);
	private static Bounty bounty(long id, UUID target, UUID payer, long amount, long left, long gone) { return new Bounty(id, target, payer, amount, true, false, left, gone); }

	@Test void severalAddUpButNobodyEarnsTheirOwn() {
		List<Bounty> all = List.of(bounty(1, BOB, ANN, 200, 9, 0), bounty(2, BOB, CAT, 1000, 9, 0), bounty(3, ANN, CAT, 5000, 9, 0));
		assertEquals(1000, Bounty.sum(Bounty.earnedBy(all, BOB, ANN)));
		assertEquals(200, Bounty.sum(Bounty.earnedBy(all, BOB, CAT)));
		assertEquals(0, Bounty.sum(Bounty.earnedBy(all, BOB, BOB)), "nobody catches themselves");
		assertEquals(1200, Bounty.sum(Bounty.on(all, BOB)));
		assertEquals(List.of(all.get(0), all.get(2)), Bounty.without(all, Bounty.earnedBy(all, BOB, ANN)));
	}

	@Test void timeRunsOnlyWhileTheTargetIsHere() {
		List<Bounty> all = List.of(bounty(1, BOB, ANN, 200, 100, 40));
		Bounty here = Bounty.pass(all, Set.of(BOB), Set.of(BOB), 20).open().getFirst();
		assertEquals(80, here.left());
		assertEquals(0, here.gone());
		Bounty tournament = Bounty.pass(all, Set.of(), Set.of(BOB), 20).open().getFirst();
		assertEquals(100, tournament.left());
		Bounty offline = Bounty.pass(all, Set.of(ANN), Set.of(ANN), 20).open().getFirst();
		assertEquals(100, offline.left());
		assertEquals(60, offline.gone());
	}

	@Test void survivingEndsItOnce() {
		Bounty.Passed p = Bounty.pass(List.of(bounty(1, BOB, ANN, 201, 20, 0), bounty(2, BOB, CAT, 300, 21, 0)), Set.of(BOB), Set.of(BOB), 20);
		assertEquals(1, p.survived().size());
		assertEquals(100, p.survived().getFirst().half());
		assertEquals(1, p.open().size());
		assertEquals(2, p.open().getFirst().id());
		assertTrue(p.back().isEmpty());
	}

	@Test void theMoneyGoesBackIfTheTargetNeverComes() {
		Bounty.Passed p = Bounty.pass(List.of(bounty(1, BOB, ANN, 200, 50, Bounty.GIVE_BACK - 20)), Set.of(), Set.of(), 20);
		assertEquals(1, p.back().size());
		assertTrue(p.open().isEmpty() && p.survived().isEmpty());
	}

	@Test void askingCostsAQuarter() {
		assertEquals(50, bounty(1, BOB, ANN, 200, 1, 0).price());
		assertEquals(51, bounty(1, BOB, ANN, 201, 1, 0).price());
		assertEquals(500, bounty(1, BOB, ANN, 2000, 1, 0).price());
		assertTrue(bounty(1, BOB, ANN, 200, 1, 0).found().known());
	}
}
