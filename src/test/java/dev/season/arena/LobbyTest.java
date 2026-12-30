package dev.season.arena;

import static org.junit.jupiter.api.Assertions.*;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.Test;

class LobbyTest {
	private static final UUID A = new UUID(0, 1), B = new UUID(0, 2), C = new UUID(0, 3), D = new UUID(0, 4);

	private static Game game(int min) { return game(min, 0); }
	private static Game game(int min, long cost) {
		return new Game() {
			@Override public String id() { return "test"; }
			@Override public String title() { return "Test"; }
			@Override public String rules() { return ""; }
			@Override public ItemStack icon() { return null; }
			@Override public Field field() { return Field.VOID; }
			@Override public Items items() { return Items.EQUAL; }
			@Override public int minPlayers() { return min; }
			@Override public long cost() { return cost; }
			@Override public Round start(Match match) { return null; }
		};
	}
	private static Lobby lobby(int min) { return new Lobby(game(min), A, Game.Field.VOID, false, 50); }
	/** Ticks until something is decided. */
	private static int run(Lobby l, List<UUID> online, Lobby.Now expected) {
		for (int i = 1; i <= Lobby.TICKS + 1; i++) { Lobby.Now n = l.tick(online); if (n != Lobby.Now.WAIT) { assertEquals(expected, n); return i; } }
		return fail("never decided");
	}

	@Test void waitsAMinuteForThoseWhoSayNothing() {
		Lobby l = lobby(2);
		l.answer(B, true);
		assertEquals(Lobby.TICKS, run(l, List.of(A, B, C), Lobby.Now.GO));
		assertEquals(List.of(A, B), l.in());
	}

	@Test void startsEarlyWhenEverybodyAnswered() {
		Lobby l = lobby(2);
		for (int i = 0; i < 100; i++) assertEquals(Lobby.Now.WAIT, l.tick(List.of(A, B, C)));
		l.answer(B, true);
		l.answer(C, false);
		assertEquals(40, run(l, List.of(A, B, C), Lobby.Now.GO));
	}

	@Test void overAtOnceWhenTooFewWant() {
		Lobby l = lobby(2);
		assertEquals(Lobby.Now.WAIT, l.tick(List.of(A, B)));
		l.answer(B, false);
		assertEquals(Lobby.Now.NOBODY, l.tick(List.of(A, B)));
	}

	@Test void overAfterAMinuteWhenNobodyAnswers() { assertEquals(Lobby.TICKS, run(lobby(2), List.of(A, B), Lobby.Now.NOBODY)); }

	@Test void changingTheMindCounts() {
		Lobby l = lobby(2);
		assertTrue(l.answer(B, true));
		assertFalse(l.answer(B, true));
		assertTrue(l.answer(B, false));
		assertFalse(l.in(B));
		assertTrue(l.answered(B));
		assertTrue(l.answer(B, true));
		assertTrue(l.in(B));
	}

	@Test void whoLeavesTheServerIsOut() {
		Lobby l = lobby(2);
		l.answer(B, true);
		l.tick(List.of(A, B, C));
		l.tick(List.of(A, C));
		assertEquals(List.of(A), l.in());
	}

	@Test void aloneWorksForGamesForOne() {
		Lobby l = lobby(1);
		assertEquals(40, run(l, List.of(A), Lobby.Now.GO));
	}

	@Test void withoutTheOneWhoPaysItIsOverAtOnce() {
		for (boolean leaves : new boolean[] { false, true }) {
			Lobby l = new Lobby(game(2, 1000), A, Game.Field.VOID, false, 0);
			assertEquals(1000, l.cost);
			l.answer(B, true);
			l.answer(C, true);
			assertEquals(Lobby.Now.WAIT, l.tick(List.of(A, B, C, D)));
			if (leaves) l.gone(A); else l.answer(A, false);
			assertEquals(Lobby.Now.WITHDRAWN, l.tick(leaves ? List.of(B, C, D) : List.of(A, B, C, D)));
		}
		// Nobody has paid for a free one, so the others can play it.
		Lobby free = lobby(2);
		free.answer(B, true);
		free.answer(C, true);
		free.answer(A, false);
		assertEquals(40, run(free, List.of(A, B, C), Lobby.Now.GO));
	}

	// ---- one that starts by itself

	@Test void byItselfNobodyPays() {
		Lobby l = Lobby.byItself(game(3, 1000));
		assertTrue(l.byItself());
		assertEquals(0, l.cost);
		assertEquals(0, l.fee);
		assertFalse(l.own);
		assertEquals(List.of(), l.in());
		assertEquals(6000, l.left());
	}

	@Test void byItselfItStartsWhenItWasSaidAndNotEarlier() {
		Lobby l = Lobby.byItself(game(3, 1000));
		for (UUID u : List.of(A, B, C)) l.answer(u, true);
		assertEquals(Surprise.AHEAD, runs(l, List.of(A, B, C), Lobby.Now.GO));
	}

	@Test void byItselfItWaitsForMoreToTheEnd() {
		Lobby l = Lobby.byItself(game(3, 1000));
		l.answer(A, true);
		l.answer(B, false);
		// Everybody here has answered, but somebody may still come.
		for (int i = 0; i < 3000; i++) assertEquals(Lobby.Now.WAIT, l.tick(List.of(A, B)));
		assertEquals(3000, runs(l, List.of(A, B), Lobby.Now.NOBODY));
	}

	@Test void byItselfItIsOffWhenNobodyWants() {
		Lobby l = Lobby.byItself(game(3, 1000));
		l.answer(A, false);
		l.answer(B, false);
		assertEquals(Lobby.Now.WAIT, l.tick(List.of(A, B, C)));
		l.answer(C, false);
		assertEquals(Lobby.Now.NOBODY, l.tick(List.of(A, B, C)));
		assertEquals(Lobby.Now.NOBODY, Lobby.byItself(game(3, 1000)).tick(List.of()), "nobody is here any more");
	}

	// ---- one right where everybody is

	/** One that draws somebody: always the first who can. */
	private static Game hunt(int runners) {
		Game g = game(3, 1000);
		return new Game() {
			@Override public String id() { return g.id(); }
			@Override public String title() { return g.title(); }
			@Override public String rules() { return ""; }
			@Override public ItemStack icon() { return null; }
			@Override public Field field() { return Field.HERE; }
			@Override public Items items() { return Items.OWN; }
			@Override public int minPlayers() { return 3; }
			@Override public long cost() { return 1000; }
			@Override public Set<UUID> draw(List<UUID> players, Set<UUID> before) {
				Set<UUID> all = new LinkedHashSet<>(before);
				for (UUID p : players) if (all.size() < runners) all.add(p);
				return all;
			}
			@Override public Round start(Match match) { return null; }
		};
	}
	private static Lobby here(UUID starter, int runners, UUID... online) {
		Lobby l = new Lobby(hunt(runners), starter, Game.Field.HERE, true, 0);
		l.begin(List.of(online));
		return l;
	}

	@Test void hereEverybodyIsInAndItTakesFiveMinutesAlsoIfSomebodyPays() {
		for (UUID starter : new UUID[] { null, A }) {
			Lobby l = here(starter, 1, A, B, C, D);
			assertTrue(l.announced() && l.here() && l.own);
			assertEquals(List.of(A, B, C, D), l.in());
			assertTrue(l.answered(D), "nobody is asked");
			assertEquals(Set.of(A), l.drawn(), "drawn at once");
			assertEquals(Surprise.AHEAD, runs(l, List.of(A, B, C, D), Lobby.Now.GO));
		}
	}

	@Test void hereWhoeverComesLaterIsInToo() {
		Lobby l = here(null, 1, A, B);
		assertEquals(Set.of(), l.drawn(), "too few");
		for (int i = 0; i < 1000; i++) assertEquals(Lobby.Now.WAIT, l.tick(List.of(A, B)));
		assertEquals(Lobby.Now.WAIT, l.tick(List.of(A, B, C)));
		assertEquals(List.of(A, B, C), l.in());
		assertEquals(Set.of(A), l.drawn());
		assertTrue(l.left() > Surprise.AHEAD - 5, "whoever is drawn has the whole five minutes: " + l.left());
	}

	@Test void hereWhoeverSaysNoStaysOutAlsoWhenTheyComeBack() {
		Lobby l = here(null, 1, A, B, C, D);
		assertTrue(l.answer(C, false));
		assertFalse(l.answer(C, false));
		assertEquals(List.of(A, B, D), l.in());
		l.gone(C);
		l.tick(List.of(A, B, D));
		l.tick(List.of(A, B, C, D));
		assertEquals(List.of(A, B, D), l.in());
		assertTrue(l.answer(C, true));
		assertEquals(List.of(A, B, C, D), l.in());
	}

	@Test void hereSomebodyElseIsDrawnAndHasFiveMinutesToo() {
		for (boolean leaves : new boolean[] { false, true }) {
			Lobby l = here(null, 1, A, B, C, D);
			for (int i = 0; i < 4000; i++) l.tick(List.of(A, B, C, D));
			assertEquals(Surprise.AHEAD - 4000, l.left());
			if (!leaves) l.answer(A, false);
			List<UUID> online = leaves ? List.of(B, C, D) : List.of(A, B, C, D);
			assertEquals(Lobby.Now.WAIT, l.tick(online));
			assertEquals(Set.of(B), l.drawn());
			assertEquals(Surprise.AHEAD - 1, l.left());
			assertEquals(Surprise.AHEAD - 1, runs(l, online, Lobby.Now.GO));
		}
	}

	@Test void hereTheClockGoesOnWhenAHunterLeaves() {
		Lobby l = here(null, 1, A, B, C, D);
		for (int i = 0; i < 4000; i++) l.tick(List.of(A, B, C, D));
		l.tick(List.of(A, B, C));
		assertEquals(Surprise.AHEAD - 4001, l.left());
		assertEquals(Set.of(A), l.drawn());
	}

	@Test void hereItIsOffIfTooFewAreLeftOrThePayerCallsItOff() {
		Lobby l = here(null, 1, A, B, C);
		assertEquals(Surprise.AHEAD, runs(l, List.of(A, B), Lobby.Now.NOBODY));
		Lobby no = here(D, 1, A, B, C, D);
		no.answer(D, false);
		assertEquals(Lobby.Now.WITHDRAWN, no.tick(List.of(A, B, C, D)));
		Lobby all = here(null, 1, A, B, C);
		for (UUID u : List.of(A, B, C)) all.answer(u, false);
		assertEquals(Lobby.Now.NOBODY, all.tick(List.of(A, B, C)));
	}

	/** Everybody gets ready for it, so a broken connection does not end it, and nobody gets out of being hunted by starting it again. */
	@Test void hereItGoesOnWhenThePayerLosesTheConnectionOrIsHunted() {
		Lobby gone = here(D, 1, A, B, C, D);
		assertEquals(Lobby.Now.WAIT, gone.tick(List.of(A, B, C)));
		assertEquals(Lobby.Now.WAIT, gone.tick(List.of(A, B, C, D)));
		assertTrue(gone.in(D));
		Lobby hunted = here(A, 1, A, B, C, D);
		assertEquals(Set.of(A), hunted.drawn());
		hunted.answer(A, false);
		for (int i = 0; i < 3; i++) assertEquals(Lobby.Now.WAIT, hunted.tick(List.of(A, B, C, D)));
		assertEquals(Set.of(B), hunted.drawn());
		assertEquals(Surprise.AHEAD - 3, hunted.left());
		// Later they are nobody special any more.
		hunted.answer(A, true);
		hunted.answer(A, false);
		assertEquals(Lobby.Now.WITHDRAWN, hunted.tick(List.of(A, B, C, D)));
	}

	@Test void hereAGameThatDrawsNobodyJustRuns() { assertEquals(Surprise.AHEAD, runs(here(null, 0, A, B, C), List.of(A, B, C), Lobby.Now.GO)); }

	private static int runs(Lobby l, List<UUID> online, Lobby.Now expected) {
		for (int i = 1; i <= Surprise.AHEAD; i++) { Lobby.Now n = l.tick(online); if (n != Lobby.Now.WAIT) { assertEquals(expected, n); return i; } }
		return fail("never decided");
	}
}
