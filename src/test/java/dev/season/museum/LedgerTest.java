package dev.season.museum;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LedgerTest {
	private static final UUID ANNA = new UUID(0, 1), BEN = new UUID(0, 2);

	private static Exhibit e(String id) { return Exhibit.of("minecraft:" + id); }
	private static Ledger full(int n) {
		Ledger l = Ledger.EMPTY;
		for (Exhibit e : Exhibit.all().subList(0, n)) l = l.with(e, ANNA, 5);
		return l;
	}

	@Test void theFirstOneStaysTheFirstOne() {
		Ledger one = Ledger.EMPTY.with(e("diamond"), ANNA, 100), two = one.with(e("diamond"), BEN, 200);
		assertSame(one, two);
		assertEquals(new Ledger.Find(ANNA, 100, 150), two.find("minecraft:diamond"));
		assertEquals(0, Ledger.EMPTY.count(), "the old book does not change");
	}

	@Test void milestonesArePaidOnce() {
		assertEquals(List.of(), full(24).due());
		Ledger l = full(25);
		assertEquals(List.of(25), l.due().stream().map(Ledger.Milestone::count).toList());
		l = l.paid(l.due().getFirst());
		assertEquals(List.of(), l.due());
		assertEquals(List.of(), l.with(Exhibit.all().get(30), BEN, 9).due());
	}

	/** When a desk is moved to a full hall, many things count at once. */
	@Test void severalMilestonesAtOnce() {
		Ledger l = full(110);
		assertEquals(List.of(25, 50, 100), l.due().stream().map(Ledger.Milestone::count).toList());
		for (Ledger.Milestone m : l.due()) l = l.paid(m);
		assertEquals(100, l.reached());
		assertEquals(List.of(), l.due());
	}

	@Test void theNextMilestone() {
		assertEquals(25, Ledger.next(0).count());
		assertEquals(50, Ledger.next(25).count());
		assertEquals(200, Ledger.next(199).count());
		assertNull(Ledger.next(200));
	}

	@Test void whoFoundMost() {
		Ledger l = Ledger.EMPTY.with(e("coal"), ANNA, 1).with(e("nether_star"), BEN, 2).with(e("diamond"), ANNA, 3).with(e("flint"), ANNA, 4).with(e("poppy"), BEN, 5);
		List<Ledger.Finder> f = l.finders();
		assertEquals(new Ledger.Finder(ANNA, 3, 190, "minecraft:diamond"), f.get(0));
		assertEquals(new Ledger.Finder(BEN, 2, 2020, "minecraft:nether_star"), f.get(1));
		assertEquals(BEN, l.with(e("cake"), BEN, 6).finders().getFirst().who(), "as many kinds, but more valuable");
	}

	@Test void oldestFirst() {
		Ledger l = Ledger.EMPTY.with(e("poppy"), ANNA, 1).with(e("coal"), ANNA, 2).with(e("apple"), ANNA, 3);
		assertEquals(List.of("minecraft:poppy", "minecraft:coal", "minecraft:apple"), List.copyOf(l.finds().keySet()));
		assertThrows(UnsupportedOperationException.class, () -> l.finds().clear());
	}
}
