package dev.season.arena;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.UUID;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.Test;

class LobbyTest {
	private static final UUID A = new UUID(0, 1), B = new UUID(0, 2), C = new UUID(0, 3);

	private static Game game(int min) {
		return new Game() {
			@Override public String id() { return "test"; }
			@Override public String title() { return "Test"; }
			@Override public String rules() { return ""; }
			@Override public ItemStack icon() { return null; }
			@Override public Field field() { return Field.VOID; }
			@Override public Items items() { return Items.EQUAL; }
			@Override public int minPlayers() { return min; }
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
}
