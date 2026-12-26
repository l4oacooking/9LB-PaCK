package dev.season.bank;

import static org.junit.jupiter.api.Assertions.*;

import dev.season.api.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class CurveTest {
	private static final long DAY = Clock.DAY, D = Curve.DOLLAR;

	@Test void theFirstPieceBringsTheUsualPriceAndAfterDepthPiecesHalf() {
		assertEquals(1000 * D, Curve.worth(1000, 5, 0, 1));
		assertEquals(500 * D, Curve.worth(1000, 5, 5, 1));
		assertEquals(200 * D, Curve.worth(1000, 5, 10, 1));
	}

	@Test void splittingASaleChangesNothing() {
		Random r = new Random(4);
		for (int run = 0; run < 300; run++) {
			double price = r.nextDouble() * 30, depth = 1 + r.nextInt(3000) * (r.nextInt(7) + 2) / 4.0;
			long now = 20 * DAY + r.nextInt(5000);
			List<Lot> lots = new ArrayList<>();
			for (int i = r.nextInt(6); i > 0; i--) lots.add(new Lot(now - r.nextInt((int) (6 * DAY)), r.nextInt(900)));
			lots.sort((a, b) -> Long.compare(a.at(), b.at()));
			int n = 1 + r.nextInt(4000);
			long whole = Curve.worth(price, depth, Lot.sold(lots, now), n), parts = 0;
			List<Lot> after = List.copyOf(lots);
			for (int left = n; left > 0; ) {
				int some = 1 + r.nextInt(left);
				parts += Curve.worth(price, depth, Lot.sold(after, now), some);
				after = Lot.add(after, now, some);
				left -= some;
			}
			assertEquals(whole, parts, "run " + run);
			assertEquals(Lot.sold(Lot.add(lots, now, n), now), Lot.sold(after, now));
		}
	}

	@Test void notAMillionthOfADollarIsLostOrMadeOnTheWayToTheAccount() {
		Random r = new Random(11);
		long worth = 0, dollars = 0, rest = 0;
		for (int i = 0; i < 5000; i++) {
			long sale = r.nextInt(4) == 0 ? r.nextInt(900) : r.nextLong(90 * D);
			Curve.Pay pay = Curve.pay(sale, rest);
			worth += sale;
			dollars += pay.dollars();
			rest = pay.rest();
			assertTrue(rest >= 0 && rest < D, "the rest is always below a dollar");
			assertEquals(worth, dollars * D + rest);
		}
		assertEquals(new Curve.Pay(1, 0), Curve.pay(1, D - 1));
	}

	@Test void waitingNeverMakesAPriceWorse() {
		// The menu relies on it: it is only renewed at once when somebody has sold something.
		Random r = new Random(2);
		for (int run = 0; run < 50; run++) {
			List<Lot> lots = List.of();
			for (long t = 0; t < 4 * DAY; t += 1 + r.nextInt((int) DAY)) lots = Lot.add(lots, t, 1 + r.nextInt(3000));
			double before = Double.MAX_VALUE;
			for (long t = 4 * DAY; t < 10 * DAY; t += 137) {
				double sold = Lot.sold(lots, t);
				assertTrue(sold <= before);
				before = sold;
			}
			assertEquals(0, before);
		}
	}

	@Test void salesCountFullyForTwoDaysAndAreForgottenAfterFive() {
		List<Lot> lots = Lot.add(List.of(), 1000, 600);
		assertEquals(600, Lot.sold(lots, 1000));
		assertEquals(600, Lot.sold(lots, 1000 + 2 * DAY));
		assertEquals(400, Lot.sold(lots, 1000 + 3 * DAY));
		assertEquals(200, Lot.sold(lots, 1000 + 4 * DAY));
		assertEquals(0, Lot.sold(lots, 1000 + 5 * DAY));
		assertEquals(0, Lot.sold(lots, 999), "not sold yet");
		assertEquals(5 * DAY, Lot.gone(lots, 1000));
		assertEquals(0, Lot.gone(lots, 1000 + 7 * DAY));
		assertEquals(0, Lot.gone(List.of(), 77));
	}

	@Test void theNextDayThePriceIsStillDown() {
		List<Lot> lots = Lot.add(List.of(), 0, 100);
		double day0 = Curve.part(Lot.sold(lots, 0), 100), day1 = Curve.part(Lot.sold(lots, DAY), 100), day3 = Curve.part(Lot.sold(lots, 3 * DAY), 100), day5 = Curve.part(Lot.sold(lots, 5 * DAY), 100);
		assertEquals(.5, day0);
		assertEquals(day0, day1);
		assertTrue(day3 > day1 && day3 < 1);
		assertEquals(1, day5);
	}

	@Test void manySmallSalesStayFewLots() {
		List<Lot> lots = List.of();
		for (long t = 0; t < 12 * DAY; t += 7) lots = Lot.add(lots, t, 1);
		assertTrue(lots.size() <= 2 * 5 * 20 + 2, "kept " + lots.size());
		assertTrue(lots.stream().mapToLong(Lot::pieces).sum() >= 10 * DAY / 7);
	}

	@Test void aFarmAHundredTimesBiggerDoesNotEarnAHundredTimesMore() {
		long small = Curve.worth(3, 224, 0, 200), big = Curve.worth(3, 224, 0, 20_000);
		assertTrue(big < small * 3, small + " and " + big);
		// Not even with endless iron: the curve has a ceiling at price * depth * pi / 2.
		assertTrue(Curve.worth(3, 224, 0, 1_000_000) < 3 * 224 * Math.PI / 2 * D * 1.01);
	}

	@Test void aBiggerFarmThatSellsAllTheTimeGetsNowhereEither() {
		long[] got = new long[2];
		for (int farm = 0; farm < 2; farm++) {
			List<Lot> lots = List.of();
			for (long t = 0; t < 10 * DAY; t += DAY / 4) {
				int n = farm == 0 ? 16 : 1600;
				got[farm] += Curve.worth(3, 224, Lot.sold(lots, t), n);
				lots = Lot.add(lots, t, n);
			}
		}
		assertTrue(got[1] < got[0] * 5, got[0] / D + " and " + got[1] / D);
	}

	@Test void morePlayersMakeTheBankDeeper() {
		assertEquals(.5, Curve.crowd(0));
		assertEquals(.5, Curve.crowd(2));
		assertEquals(1, Curve.crowd(4));
		assertEquals(2, Curve.crowd(8));
		assertEquals(2, Curve.crowd(30));
		// 8 players with twice the goods earn as much each as 4.
		double four = Curve.worth(3, 224, 0, 200) / 4.0, eight = Curve.worth(3, 224 * 2, 0, 400) / 8.0;
		assertEquals(four, eight, four * .01);
	}
}
