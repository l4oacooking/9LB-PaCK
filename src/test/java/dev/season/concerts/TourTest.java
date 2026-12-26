package dev.season.concerts;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.serialization.JsonOps;
import dev.season.concerts.Tour.Book;
import dev.season.concerts.Tour.Place;
import dev.season.concerts.Tour.State;
import dev.season.concerts.Tour.Stop;
import dev.season.concerts.Tour.Trip;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.junit.jupiter.api.Test;

class TourTest {
	private static final UUID HOST = new UUID(0, 1), ANNA = new UUID(0, 2), BEN = new UUID(0, 3);
	private static final Place STAGE = new Place(ResourceKey.create(Registries.DIMENSION, Identifier.withDefaultNamespace("overworld")), 10.5, 64, -3.5, 90, 0);

	private static Stop stop(long at, long price) { return Stop.planned(7, "Harbour", STAGE, at, 1000, price); }

	@Test void moneyIsPutAsideUntilTheShowBegins() {
		Stop s = stop(500, 50).sell(ANNA, 50).sell(BEN, 50).sell(ANNA, 50);
		assertEquals(150, s.income());
		assertEquals(Map.of(ANNA, 100L, BEN, 50L), s.refunds());
		assertTrue(s.begin(500).refunds().isEmpty(), "the host has it now");
		assertTrue(s.cancel(1).refunds().isEmpty(), "never twice");
	}

	@Test void refundsAreExactlyWhatWasPaid() {
		Stop s = stop(500, 50);
		long paid = 0;
		for (int i = 0; i < 40; i++) { long p = i * 7 % 60; paid += p; s = s.sell(new UUID(1, i % 5), p); }
		assertEquals(paid, s.refunds().values().stream().mapToLong(Long::longValue).sum());
		assertEquals(paid, s.income());
	}

	@Test void everyTicketHasItsOwnNumberAndWorksOnce() {
		Stop s = stop(0, 5).sell(ANNA, 5).sell(ANNA, 5);
		assertEquals(List.of(1, 2), s.sold().stream().map(Tour.Sold::number).toList());
		int first = s.ticketOf(ANNA).orElseThrow().number();
		s = s.use(first, ANNA);
		int second = s.ticketOf(ANNA).orElseThrow().number();
		assertNotEquals(first, second);
		s = s.use(second, ANNA);
		assertTrue(s.ticketOf(ANNA).isEmpty());
		assertTrue(s.ticket(first).orElseThrow().used());
	}

	@Test void aTicketThatWasGivenAwayBelongsToTheOther() {
		Stop s = stop(0, 5).sell(ANNA, 5).handOver(1, BEN);
		assertTrue(s.ticketOf(ANNA).isEmpty());
		assertTrue(s.ticketOf(BEN).isPresent());
		assertEquals(Map.of(ANNA, 5L), s.refunds(), "the money goes back to who paid");
	}

	@Test void aConcertHasItsTimes() {
		Stop s = stop(500, 0);
		assertFalse(s.doors(499));
		assertTrue(s.doors(500));
		assertFalse(s.late(500 + Tour.WAIT - 1));
		assertTrue(s.late(500 + Tour.WAIT));
		Stop on = s.begin(700);
		assertFalse(on.late(100000));
		assertFalse(on.finished(1699));
		assertTrue(on.finished(1700));
		assertFalse(on.end(1700).open());
		assertFalse(on.end(1700).doors(1700));
	}

	@Test void aTourGoesOnBetweenTwoConcertsUntilItIsEnded() {
		Tour t = Tour.fresh(1, HOST, "World tour", 0);
		assertTrue(t.active(), "still being planned");
		t = t.with(stop(500, 0));
		assertTrue(t.active());
		t = t.with(stop(500, 0).begin(500).end(1500));
		assertTrue(t.active(), "the second stop can be planned after the first was played");
		assertFalse(t.finish().active());
		for (int i = 0; i < Tour.STOPS - 1; i++) { assertEquals(Tour.STOPS - 1 - i, t.free()); t = t.with(Stop.planned(20 + i, "", STAGE, 9000 + i, 10, 0)); }
		assertEquals(0, t.free());
		assertTrue(t.active(), "there are concerts ahead");
		for (int i = 0; i < Tour.STOPS - 1; i++) t = t.with(Stop.planned(20 + i, "", STAGE, 9000 + i, 10, 0).begin(1).end(2));
		assertFalse(t.active(), "all five are played, so the next tour can begin");
	}

	@Test void cancelledStopsDoNotCount() {
		Tour t = Tour.fresh(1, HOST, "T", 0);
		for (int i = 0; i < 9; i++) t = t.with(Stop.planned(i, "", STAGE, 5, 10, 0).cancel(3));
		assertEquals(Tour.STOPS, t.free());
		assertTrue(t.active());
	}

	@Test void whoCallsOffAgainAndAgainHasToWait() {
		Tour first = Tour.fresh(1, HOST, "A", 0).with(Stop.planned(2, "One", STAGE, 0, 1000, 0).cancel(10_000));
		Book book = Book.EMPTY.with(first).with(Tour.fresh(3, ANNA, "B", 0).with(Stop.planned(4, "Two", STAGE, 0, 1000, 0).cancel(10_000)));
		assertEquals(0, book.pause(HOST, 10_000), "one mistake is fine");
		// Ending this tour and beginning another one does not help, and neither do short free shows.
		book = book.with(first.finish()).with(Tour.fresh(5, HOST, "C", 0).with(Stop.planned(6, "Three", STAGE, 0, 1000, 0).begin(10_050).end(10_100)));
		assertEquals(Tour.PAUSE - 100, book.pause(HOST, 10_100));
		assertEquals(0, book.pause(ANNA, 10_100), "the others may");
		assertEquals(1, book.pause(HOST, 10_000 + Tour.PAUSE - 1));
		assertEquals(0, book.pause(HOST, 10_000 + Tour.PAUSE));
	}

	@Test void oldThingsDisappearByThemselves() {
		Tour empty = Tour.fresh(1, HOST, "T", 0), played = empty.with(stop(500, 5).begin(500).end(1500));
		long later = 1501 + Tour.KEPT;
		assertSame(empty, empty.tidied(Long.MAX_VALUE), "a tour that is being planned stays");
		assertSame(played, played.tidied(later), "it goes on, so it stays complete");
		assertNull(played.tidied(1501 + Tour.FORGOTTEN), "unless its host has forgotten it");
		Tour ended = played.finish();
		assertSame(ended, ended.tidied(1500 + Tour.KEPT), "still in the app for a while");
		assertNull(ended.tidied(later));
		Tour off = empty.with(Stop.planned(9, "far away", STAGE, 40 * Times.DAY, 10, 0).cancel(100));
		assertTrue(off.tidied(101 + Tour.KEPT).stops().isEmpty(), "a cancelled concert does not stay until its day");
		Tour ahead = played.with(Stop.planned(10, "soon", STAGE, 1L << 40, 10, 0));
		assertEquals(2, ahead.tidied(1501 + Tour.FORGOTTEN).stops().size());
	}

	@Test void twoShowsDoNotClash() {
		Stop s = Stop.planned(1, "", STAGE, 100_000, 6000, 0);
		long after = 106_000 + Tour.WAIT, before = 100_000 - Tour.WAIT - 6000;
		assertFalse(s.clashes(after, 6000));
		assertTrue(s.clashes(after - 1, 6000));
		assertFalse(s.clashes(before, 6000), "the same time to travel before it as after it");
		assertTrue(s.clashes(before + 1, 6000));
		assertTrue(s.clashes(90_000, 60_000), "around it");
		assertTrue(s.clashes(101_000, 10), "inside of it");
		assertFalse(s.cancel(1).clashes(100_000, 6000));
	}

	@Test void whoIsPaidPlaysForAWhile() {
		Stop s = Stop.planned(1, "", STAGE, 0, Tour.LONGEST, 5).sell(ANNA, 5).begin(100);
		assertTrue(s.tooShort(100 + Tour.SHORTEST - 1));
		assertFalse(s.tooShort(100 + Tour.SHORTEST));
		assertFalse(Stop.planned(1, "", STAGE, 0, Tour.LONGEST, 0).sell(ANNA, 0).begin(100).tooShort(101), "a free show can end at any time");
	}

	@Test void ticketsAreCountedForWhoBoughtThem() {
		Stop s = stop(0, 5).sell(ANNA, 5).sell(ANNA, 5).sell(BEN, 5).handOver(1, BEN).use(2, BEN);
		assertEquals(2, s.boughtBy(ANNA), "giving them away does not allow more");
		assertEquals(1, s.boughtBy(BEN));
	}

	/** Whatever happens in whatever order: every dollar for a ticket goes either to the host or back to who paid, and only once. */
	@Test void noDollarIsLostOrDoubled() {
		java.util.Random random = new java.util.Random(11);
		UUID[] all = {ANNA, BEN, new UUID(0, 4)};
		for (int round = 0; round < 300; round++) {
			Stop s = stop(500, 0);
			long paid = 0, host = 0, back = 0;
			for (int i = 0; i < 25; i++) {
				UUID who = all[random.nextInt(all.length)];
				switch (random.nextInt(7)) {
					case 0, 1, 2 -> { if (s.open()) { long price = random.nextInt(50); s = s.sell(who, price); paid += price; if (s.state() == State.ON) host += price; } }
					case 3 -> { if (!s.sold().isEmpty()) s = s.handOver(1 + random.nextInt(s.sold().size()), who); }
					case 4 -> { if (s.ticketOf(who).isPresent()) s = s.use(s.ticketOf(who).get().number(), who); }
					case 5 -> { if (s.state() == State.PLANNED && random.nextInt(3) == 0) { s = s.begin(600); host += s.income(); } }
					default -> { if (random.nextInt(6) == 0) { back += s.refunds().values().stream().mapToLong(Long::longValue).sum(); s = s.state() == State.ON ? s.end(1) : s.open() ? s.cancel(1) : s; } }
				}
			}
			long waiting = s.refunds().values().stream().mapToLong(Long::longValue).sum();
			assertEquals(paid, host + back + waiting);
		}
	}

	@Test void theWayHomeWaitsForWhoIsOffline() {
		Trip t = new Trip(7, "Harbour", STAGE, Long.MAX_VALUE);
		assertSame(t, t.pause(50));
		assertSame(t, t.resume(50));
		assertFalse(t.ended(Long.MAX_VALUE - 1));
		Trip here = t.close(1000, true), gone = t.close(1000, false);
		assertFalse(here.ended(1000 + Tour.HOME));
		assertTrue(here.ended(1001 + Tour.HOME));
		assertFalse(gone.ended(1L << 50), "it does not run while they are away");
		assertEquals(9000 + Tour.HOME, gone.resume(9000).until());
		assertEquals(STAGE, gone.resume(9000).home());
	}

	@Test void leavingTheGameGivesNoExtraTime() {
		Trip t = new Trip(7, "Harbour", STAGE, Long.MAX_VALUE).close(1000, true);
		t = t.pause(1000 + Tour.HOME - 300);
		assertSame(t, t.pause(50000));
		t = t.resume(80000);
		assertEquals(80300, t.until());
		assertTrue(t.pause(90000).resume(90000).ended(90002), "and nothing at all if it was over");
	}

	@Test void theNextConcertIsTheEarliestOpenOne() {
		Tour a = Tour.fresh(1, HOST, "A", 0).with(Stop.planned(1, "late", STAGE, 900, 10, 0)).with(Stop.planned(2, "early", STAGE, 300, 10, 0));
		assertEquals(List.of(2, 1), a.stops().stream().map(Stop::id).toList());
		Tour b = Tour.fresh(2, ANNA, "B", 0).with(Stop.planned(3, "first but off", STAGE, 100, 10, 0).cancel(50)).with(Stop.planned(4, "mine", STAGE, 500, 10, 0));
		Book book = Book.EMPTY.with(a).with(b);
		assertEquals(2, book.nextStop(0, 0).orElseThrow().id());
		assertEquals(4, book.nextStop(2, 0).orElseThrow().id());
		assertTrue(book.nextStop(9, 0).isEmpty());
		assertEquals("B", book.tourWith(4).orElseThrow().name());
	}

	@Test void savedAndLoadedAgain() {
		Book book = Book.EMPTY.with(Tour.fresh(3, HOST, "Tour", 2).here(STAGE).with(stop(500, 25).sell(ANNA, 25).use(1, BEN).tell(2).begin(600).end(1600)))
			.with(Tour.fresh(4, ANNA, "Other", 1).with(Stop.planned(8, "x", STAGE, 5, 6, 7)).finish()).trip(BEN, new Trip(7, "Harbour", STAGE, Long.MAX_VALUE));
		var json = Book.CODEC.encodeStart(JsonOps.INSTANCE, book).getOrThrow();
		assertEquals(book, Book.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
		assertEquals(Book.EMPTY, Book.CODEC.parse(JsonOps.INSTANCE, new com.google.gson.JsonObject()).getOrThrow());
	}

	@Test void numbersAreNeverUsedTwice() {
		Book book = Book.EMPTY.used(1).used(2);
		assertEquals(3, book.next());
		assertEquals(3, book.without(1).next());
	}

	@Test void namesAreTidied() {
		assertEquals("Big Show", Tour.tidy("  Big\n  Show "));
		assertEquals("a c4 b", Tour.tidy("a \u00a7c4 b"));
		assertTrue(Tour.tidy("x".repeat(400)).length() <= Tour.NAME);
		assertEquals("", Tour.tidy("  \t "));
	}

	@Test void countdowns() {
		assertEquals("now", Times.until(0));
		assertEquals("now", Times.until(-5));
		assertEquals("0:01", Times.until(1));
		assertEquals("4:09", Times.until(249 * 20));
		assertEquals("18 min", Times.until(18 * Times.MINUTE + 30));
		assertEquals("1 day", Times.until(Times.DAY));
		assertEquals("2 days 5 h", Times.until(2 * Times.DAY + 5 * Times.HOUR));
		assertEquals("50 s", Times.real(Times.HOUR));
		assertEquals("20 min", Times.real(Times.DAY));
		assertEquals("1 h 40 min", Times.real(5 * Times.DAY));
		assertEquals(24000, Times.DAY);
	}

	@Test void stateNames() { assertArrayEquals(new State[] {State.PLANNED, State.ON, State.OVER, State.CANCELLED}, State.values(), "saved by number: new ones go to the end"); }
}
