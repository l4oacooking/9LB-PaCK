package dev.season.market;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class LedgerTest {
	private static final Ledger<String> TWO = Ledger.<String>empty().with("bread", 16, 100).with("cake", 1, 200);

	@Test void afterANormalStopNothingIsLost() {
		assertEquals(2, TWO.sales());
		assertTrue(TWO.lost(2, 200).isEmpty());
		assertSame(TWO, TWO.upTo(2));
	}

	@Test void whatTheMoneyKnowsNothingAboutComesBackOnce() {
		assertEquals(List.of(new Ledger.Sale<>(2, 200, "cake", 1)), TWO.lost(1, 200));
		assertEquals(2, TWO.lost(0, 200).size());
		Ledger<String> after = TWO.upTo(1);
		assertEquals(1, after.sales());
		assertTrue(after.lost(1, 200).isEmpty(), "a second look brings nothing back again");
		assertEquals(2, after.with("pie", 3, 150).recent().getLast().number(), "and the numbers go on from there");
	}

	@Test void whatIsSavedForSureIsForgotten() {
		Ledger<String> l = TWO.with("pie", 3, 200 + Ledger.KEPT);
		assertEquals(3, l.sales());
		assertEquals(List.of("cake", "pie"), l.recent().stream().map(Ledger.Sale::what).toList());
	}

	@Test void oldSalesNeverComeBack() {
		assertEquals(List.of("cake"), TWO.lost(0, 101 + Ledger.KEPT).stream().map(Ledger.Sale::what).toList());
		assertTrue(TWO.lost(0, 201 + Ledger.KEPT).isEmpty());
		assertEquals(2, TWO.lost(0, 50).size(), "the clock goes back in a crash, too");
	}

	@Test void itStaysSmall() {
		Ledger<String> l = Ledger.empty();
		for (int i = 0; i < 5000; i++) l = l.with("bread", 1, 0);
		assertEquals(5000, l.sales());
		assertEquals(Ledger.MOST, l.recent().size());
		assertEquals(5000, l.recent().getLast().number());
	}
}
