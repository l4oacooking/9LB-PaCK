package dev.season.bank;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class LoanTest {
	@Test void theExampleOfThePlan() {
		Loan l = Loan.of(0, 5000);
		assertEquals(6000, l.owes());
		assertEquals(6000, l.takes(10_000), "sold for 10,000: the bank keeps 6,000 and 4,000 arrive");
		assertTrue(l.paid(10_000).done());
	}

	@Test void smallSalesPayItBackBitByBit() {
		Loan l = Loan.of(0, 500);
		long kept = 0, arrived = 0;
		for (int i = 0; i < 9; i++) {
			long k = l.takes(70);
			kept += k;
			arrived += 70 - k;
			l = l.paid(70);
		}
		assertEquals(600, kept);
		assertEquals(30, arrived);
		assertTrue(l.done());
		assertEquals(1, l.progress());
		assertEquals(0, l.takes(100), "never more than owed");
	}

	@Test void aFifthOnTopRoundedUp() {
		assertEquals(120, Loan.back(100));
		assertEquals(2, Loan.back(1));
		assertEquals(14, Loan.back(11));
		assertEquals(18, Loan.back(15));
		assertEquals(1_200_000_000_000L, Loan.back(1_000_000_000_000L));
	}

	@Test void halfOfWhatWasEarnedButAtLeast500() {
		assertEquals(500, Loan.limit(0));
		assertEquals(500, Loan.limit(999));
		assertEquals(501, Loan.limit(1002));
		assertEquals(20_000, Loan.limit(40_000));
	}

	@Test void theBankGetsExactlyWhatIsOwedHoweverItIsPaid() {
		java.util.Random r = new java.util.Random(5);
		for (int run = 0; run < 500; run++) {
			long amount = 1 + r.nextInt(100_000), kept = 0, earned = 0, arrived = 0;
			Loan l = Loan.of(0, amount);
			while (!l.done()) {
				long sale = r.nextInt(20_000), k = l.takes(sale);
				assertTrue(k >= 0 && k <= sale);
				kept += k;
				earned += sale;
				arrived += sale - k;
				l = l.paid(sale);
				assertEquals(Loan.back(amount), kept + l.owes());
			}
			assertEquals(Loan.back(amount), kept);
			assertEquals(earned, kept + arrived);
			assertEquals(Math.ceil(amount * 1.2 - 1e-6), kept, "20% more");
		}
	}

	@Test void aNegativeAmountTakesNothing() { assertEquals(0, Loan.of(0, 100).takes(-5)); }
}
