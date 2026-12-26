package dev.season.workers;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Random;
import org.junit.jupiter.api.Test;

class WagesTest {
	/** The rule of the plan: goods from workers always cost more than the bank would pay, however well somebody haggles. */
	@Test void goodsAreNeverCheaperThanTheBankPays() {
		for (double worth : new double[] { 0.01, 0.3, 0.8, 1.6, 3, 40 }) for (int count : new int[] { 1, 64, 640 }) for (Pace pace : Pace.values()) for (boolean loved : new boolean[] { false, true }) {
			Wages.Quote q = Wages.goods(worth, count, pace, loved);
			for (int share = 0; share <= 1300; share += 50) assertTrue(q.at(share) >= worth * count * 1.8 - 1e-6, worth + " x" + count + " " + pace + " " + share);
			Random r = new Random(count);
			Haggle h = Haggle.fresh(6, 700, 50, 0);
			while (!h.over() && h.patience() > 0) h = h.push(Haggle.Move.LESS, q.floor(), r, 0).next();
			assertTrue(q.at(h.share()) >= worth * count * 1.8 - 1e-6);
		}
	}

	@Test void paceChangesPriceAndTime() {
		assertEquals(800, Wages.dig(1000, 0, Pace.SLOW, false).ask());
		assertEquals(1000, Wages.dig(1000, 0, Pace.NORMAL, false).ask());
		assertEquals(1800, Wages.dig(1000, 0, Pace.FAST, false).ask());
		assertEquals(900, Wages.dig(1000, 0, Pace.NORMAL, true).ask());
		assertTrue(Wages.goodsTicks(1.6, 640, Pace.FAST) < Wages.goodsTicks(1.6, 640, Pace.NORMAL));
		assertTrue(Wages.goodsTicks(1.6, 640, Pace.NORMAL) < Wages.goodsTicks(1.6, 640, Pace.SLOW));
		assertTrue(Wages.digTicks(1.5f, Pace.FAST) < Wages.digTicks(1.5f, Pace.NORMAL));
	}

	@Test void diggingCostsMoreThanWhatComesOut() {
		Wages.Quote q = Wages.dig(100, 1000, Pace.SLOW, true);
		assertEquals(1200, q.ask());
		assertEquals(1200, q.at(0));
	}

	@Test void harderBlocksCostMoreButNotEndlessly() {
		assertTrue(Wages.effort(0) < Wages.effort(0.5f));
		assertTrue(Wages.effort(0.5f) < Wages.effort(1.5f));
		assertTrue(Wages.effort(1.5f) < Wages.effort(3));
		assertEquals(Wages.effort(10), Wages.effort(50));
		assertTrue(Wages.digTicks(0, Pace.FAST) >= 2);
	}

	@Test void theFloorShareMeetsTheLeastPrice() {
		Wages.Quote q = new Wages.Quote(1000, 720);
		assertEquals(720, q.floor());
		assertEquals(720, q.at(q.floor()));
		assertEquals(720, q.at(500));
		assertEquals(1200, q.at(1200));
		assertEquals(1000, new Wages.Quote(50, 50).floor());
	}

	/** Stopping and hiring again must never pay: what stays with the worker always covers what was dug, to the dollar. */
	@Test void stoppingNeverPays() {
		Random r = new Random(7);
		for (int i = 0; i < 20_000; i++) {
			long paid = 20 + r.nextInt(60_000);
			double total = 0.02 + r.nextDouble() * 30_000, done = r.nextDouble() * total * 1.2;
			long back = Wages.refund(paid, done, total);
			assertTrue(back >= 0 && back <= paid);
			assertTrue(paid - back >= paid * Math.min(1, done / total) - 1e-3, paid + " " + done + " of " + total + ": " + back);
			assertTrue(back >= Wages.refund(paid, done + total / 10, total), "more work, less money back");
			// A whole dollar is never kept back.
			assertTrue(paid - back < paid * Math.min(1, done / total) + 1 + 1e-6);
		}
	}

	@Test void theRestIsPaidBack() {
		assertEquals(1000, Wages.refund(1000, 0, 500));
		assertEquals(500, Wages.refund(1000, 250, 500));
		assertEquals(0, Wages.refund(1000, 500, 500));
		assertEquals(0, Wages.refund(1000, 700, 500), "more work than expected is not charged");
		assertEquals(2, Wages.refund(1000, 499, 500), "also a small rest is theirs");
		assertEquals(200, Wages.refund(40_000, 47_760, 48_000), "half a percent of a big hole is a lot of money");
		assertEquals(0, Wages.refund(0, 0, 500));
		assertEquals(0, Wages.refund(1000, 0, 0));
		assertEquals(1000, Wages.refund(1000, -5, 500));
	}
}
