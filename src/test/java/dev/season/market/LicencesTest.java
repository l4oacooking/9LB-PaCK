package dev.season.market;

import static dev.season.market.Licences.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LicencesTest {
	private static final UUID ANNA = new UUID(0, 1), BEN = new UUID(0, 2), CLEO = new UUID(0, 3);

	private static Licences ok(Step s) { assertNull(s.problem()); return s.after(); }
	private static void refused(Step s, Licences same) { assertNotNull(s.problem()); assertSame(same, s.after()); assertEquals(0, s.cost()); assertTrue(s.back().isEmpty()); assertTrue(s.events().isEmpty()); }
	/** Anna owns this many licences, from the first group on. */
	private static Licences anna(int n) {
		Licences l = NONE;
		for (int i = 0; i < n; i++) { l = ok(l.take(ANNA, Group.values()[i], Long.MAX_VALUE, 0)); l = l.tick(BIDDING).after(); }
		assertEquals(n, l.count(ANNA));
		return l;
	}

	@Test void theFirstIsFreeAndAtOnce() {
		Step s = NONE.take(ANNA, Group.FOOD, 0, 0);
		assertEquals(0, s.cost());
		assertTrue(ok(s).mayUse(ANNA, Group.FOOD));
		assertFalse(s.after().mayUse(BEN, Group.FOOD));
		assertFalse(s.after().firstIsFree(ANNA));
		assertTrue(s.after().firstIsFree(BEN));
	}

	@Test void onlyOneFirstForEverybody() {
		Licences l = ok(anna(1).giveUp(ANNA, Group.WOOD));
		assertEquals(0, l.count(ANNA));
		assertEquals(2000, l.price(ANNA), "giving it up does not bring a second free one");
	}

	@Test void pricesGoUp() {
		assertEquals(2000, anna(1).price(ANNA));
		assertEquals(5000, anna(2).price(ANNA));
		assertEquals(10_000, anna(3).price(ANNA));
		assertEquals(20_000, anna(4).price(ANNA));
		assertEquals(30_000, anna(5).price(ANNA));
	}

	@Test void startingManyBiddingsAtOnceIsNotCheaper() {
		Licences l = ok(anna(1).take(ANNA, Group.FOOD, 2000, 0));
		assertEquals(5000, l.price(ANNA));
		l = ok(l.take(ANNA, Group.END, 5000, 0));
		assertEquals(10_000, l.price(ANNA));
	}

	/** Anna passes on everything she gets, so she never owns more than one. Before, each further licence cost her $2,000. */
	@Test void givingThemToAFriendDoesNotKeepThePriceLow() {
		Licences l = NONE;
		long paid = 0;
		for (int i = 0; i < 5; i++) {
			Group g = Group.values()[i];
			Step s = l.take(ANNA, g, Long.MAX_VALUE, 0);
			paid += s.cost();
			l = ok(ok(ok(s).tick(BIDDING).after().offer(ANNA, g, BEN, 0)).accept(BEN, g, 0));
		}
		assertEquals(2000 + 5000 + 10_000 + 20_000, paid);
		assertEquals(0, l.count(ANNA));
		assertEquals(30_000, l.price(ANNA));
		assertEquals(0, l.price(BEN), "his free one is still to come");
		assertEquals(40_000, ok(l.take(BEN, Group.END, 0, 0)).price(BEN), "five presents and his free one count while he has them");
		assertEquals(20_000, ok(anna(4).giveUp(ANNA, Group.WOOD)).price(ANNA), "giving one up does not make the next one cheaper");
		assertEquals(20_000, anna(4).play(List.of(ANNA), IDLE).tick(0).after().price(ANNA), "nor does losing it");
	}

	@Test void onlyTheTwoOfThemSeeAnOffer() {
		Licences l = ok(ok(ok(anna(2).take(CLEO, Group.END, 0, 0)).offer(ANNA, Group.WOOD, BEN, 800)).offer(CLEO, Group.END, ANNA, 5));
		assertEquals(l, l.seenBy(ANNA));
		assertEquals(Set.of(Group.WOOD), l.seenBy(BEN).offers().keySet());
		assertEquals(Set.of(Group.END), l.seenBy(CLEO).offers().keySet());
		assertTrue(l.seenBy(new UUID(0, 4)).offers().isEmpty());
		assertEquals(l.owned(), l.seenBy(BEN).owned());
		assertEquals(l.price(ANNA), l.seenBy(BEN).price(ANNA));
	}

	@Test void alreadyTaken() {
		Licences l = anna(1);
		refused(l.take(BEN, Group.WOOD, Long.MAX_VALUE, 0), l);
		Licences b = ok(l.take(ANNA, Group.FOOD, 2000, 0));
		refused(b.take(BEN, Group.FOOD, Long.MAX_VALUE, 0), b);
	}

	@Test void nobodyPaysMoreThanTheySaw() { Licences l = anna(2); refused(l.take(ANNA, Group.FOOD, 2000, 0), l); }

	@Test void aloneItCostsThePrice() {
		Step s = anna(1).take(ANNA, Group.FOOD, 2000, 100);
		assertEquals(2000, s.cost());
		assertNull(s.payTo());
		Licences l = ok(s);
		assertFalse(l.mayUse(ANNA, Group.FOOD), "not before the end");
		assertTrue(l.tick(100 + BIDDING - 1).events().isEmpty());
		Step end = l.tick(100 + BIDDING);
		assertEquals(List.of(new Event(What.WON, Group.FOOD, ANNA, null, 2000)), end.events());
		assertTrue(end.after().mayUse(ANNA, Group.FOOD));
		assertTrue(end.after().auctions().isEmpty());
	}

	@Test void theHighestBidWinsAndTheOtherGetsEverythingBack() {
		Licences l = ok(anna(1).take(ANNA, Group.FOOD, 2000, 0));
		refused(l.bid(ANNA, Group.FOOD, 9000, 10), l);
		refused(l.bid(BEN, Group.FOOD, 2099, 10), l);
		refused(l.bid(BEN, Group.END, 5000, 10), l);
		refused(l.bid(BEN, Group.FOOD, Long.MAX_VALUE, 10), l);
		Step b = l.bid(BEN, Group.FOOD, 2100, 10);
		assertEquals(2100, b.cost());
		assertEquals(List.of(new Money(ANNA, 2000)), b.back());
		Step end = ok(b).tick(BIDDING);
		assertTrue(end.after().mayUse(BEN, Group.FOOD));
		assertEquals(Set.of(new Event(What.WON, Group.FOOD, BEN, null, 2100), new Event(What.LOST, Group.FOOD, ANNA, BEN, 2100)), Set.copyOf(end.events()));
		assertTrue(end.after().firstIsFree(BEN), "a licence somebody paid for does not use up the free one");
	}

	@Test void whoHasManyPaysTheirOwnPriceAlsoWhenBidding() {
		Licences l = ok(anna(4).take(BEN, Group.LIGHTS, 0, 0));
		l = ok(l.take(BEN, Group.END, 2000, 0));
		assertEquals(20_000, l.leastBid(ANNA, Group.END));
		refused(l.bid(ANNA, Group.END, 19_999, 5), l);
		ok(l.bid(ANNA, Group.END, 20_000, 5));
	}

	@Test void aBidAtTheLastSecondLeavesTimeToAnswer() {
		Licences l = ok(anna(1).take(ANNA, Group.FOOD, 2000, 0));
		l = ok(l.bid(BEN, Group.FOOD, 3000, BIDDING - 1));
		assertEquals(BIDDING - 1 + LAST_CALL, l.auctions().get(Group.FOOD).ends());
		assertEquals(BIDDING, ok(ok(anna(1).take(ANNA, Group.FOOD, 2000, 0)).bid(BEN, Group.FOOD, 3000, 5)).auctions().get(Group.FOOD).ends(), "an early bid changes nothing");
		refused(l.bid(ANNA, Group.FOOD, 5000, BIDDING - 1 + LAST_CALL), l);
	}

	@Test void sellingToAFriend() {
		Licences l = ok(ok(anna(1).lend(ANNA, Group.WOOD, CLEO)).offer(ANNA, Group.WOOD, BEN, 700));
		refused(l.offer(BEN, Group.WOOD, CLEO, 5), l);
		refused(l.offer(ANNA, Group.WOOD, ANNA, 5), l);
		refused(l.offer(ANNA, Group.WOOD, BEN, -5), l);
		refused(l.accept(CLEO, Group.WOOD, 700), l);
		refused(l.accept(BEN, Group.WOOD, 699), l);
		Step s = l.accept(BEN, Group.WOOD, 700);
		assertEquals(List.of(new Event(What.SOLD, Group.WOOD, ANNA, BEN, 700), new Event(What.LENDING_OVER, Group.WOOD, ANNA, CLEO, 0)), s.events(), "the borrower hears of it, too");
		assertEquals(700, s.cost());
		assertEquals(ANNA, s.payTo());
		Licences after = ok(s);
		assertTrue(after.mayUse(BEN, Group.WOOD));
		assertFalse(after.mayUse(ANNA, Group.WOOD));
		assertFalse(after.mayUse(CLEO, Group.WOOD), "lending ends with a new owner");
		refused(after.accept(BEN, Group.WOOD, 700), after);
	}

	@Test void offersCanBeTakenBackAndRefused() {
		Licences l = ok(anna(1).offer(ANNA, Group.WOOD, BEN, 0));
		refused(l.dropOffer(CLEO, Group.WOOD), l);
		Step mine = l.dropOffer(ANNA, Group.WOOD), his = l.dropOffer(BEN, Group.WOOD);
		assertEquals(What.WITHDRAWN, mine.events().getFirst().what());
		assertEquals(new Event(What.DECLINED, Group.WOOD, BEN, ANNA, 0), his.events().getFirst());
		Licences after = ok(his);
		assertTrue(after.offers().isEmpty());
		assertTrue(after.mayUse(ANNA, Group.WOOD));
		refused(after.accept(BEN, Group.WOOD, 0), after);
	}

	@Test void everybodyWithAnOfferHearsWhenItIsGone() {
		Licences l = ok(anna(1).offer(ANNA, Group.WOOD, BEN, 100));
		refused(l.offer(ANNA, Group.WOOD, BEN, 100), l);
		assertEquals(List.of(new Event(What.OFFERED, Group.WOOD, ANNA, BEN, 80)), l.offer(ANNA, Group.WOOD, BEN, 80).events(), "a better price is one message");
		assertEquals(List.of(new Event(What.WITHDRAWN, Group.WOOD, ANNA, BEN, 100), new Event(What.OFFERED, Group.WOOD, ANNA, CLEO, 100)), l.offer(ANNA, Group.WOOD, CLEO, 100).events());
		Licences lent = ok(l.lend(ANNA, Group.WOOD, CLEO));
		Step gone = lent.giveUp(ANNA, Group.WOOD);
		assertEquals(Set.of(new Event(What.GIVEN_UP, Group.WOOD, ANNA, null, 0), new Event(What.LENDING_OVER, Group.WOOD, ANNA, CLEO, 0), new Event(What.WITHDRAWN, Group.WOOD, ANNA, BEN, 100)), Set.copyOf(gone.events()));
		refused(ok(gone).accept(BEN, Group.WOOD, 100), gone.after());
		Step expired = lent.play(List.of(ANNA), IDLE).tick(0);
		assertEquals(3, expired.events().size());
		assertFalse(expired.after().mayUse(CLEO, Group.WOOD));
	}

	@Test void whoIsBoughtOutByTheBorrowerIsToldOnce() {
		Licences l = ok(ok(anna(1).lend(ANNA, Group.WOOD, BEN)).offer(ANNA, Group.WOOD, BEN, 50));
		assertEquals(List.of(new Event(What.SOLD, Group.WOOD, ANNA, BEN, 50)), l.accept(BEN, Group.WOOD, 50).events());
	}

	@Test void aBiddingGoesOnWhileThePlayersAreAway() {
		Licences l = ok(anna(1).take(ANNA, Group.FOOD, 2000, 0));
		l = l.play(List.of(BEN), BIDDING);
		assertEquals(What.WON, l.tick(BIDDING).events().getFirst().what(), "the winner need not be there");
	}

	@Test void lending() {
		Licences l = ok(anna(1).lend(ANNA, Group.WOOD, BEN));
		assertTrue(l.mayUse(ANNA, Group.WOOD));
		assertTrue(l.mayUse(BEN, Group.WOOD));
		refused(l.lend(BEN, Group.WOOD, CLEO), l);
		refused(l.lend(ANNA, Group.WOOD, CLEO), l);
		refused(l.lend(ANNA, Group.WOOD, BEN), l);
		refused(l.offer(BEN, Group.WOOD, CLEO, 100), l);
		refused(l.giveUp(BEN, Group.WOOD), l);
		refused(l.endLending(CLEO, Group.WOOD), l);
		assertFalse(ok(l.endLending(ANNA, Group.WOOD)).mayUse(BEN, Group.WOOD));
		Licences back = ok(l.endLending(BEN, Group.WOOD));
		assertFalse(back.mayUse(BEN, Group.WOOD));
		assertTrue(back.mayUse(ANNA, Group.WOOD));
	}

	@Test void unusedLicencesGoBackAfterAWarning() {
		Licences l = ok(anna(1).offer(ANNA, Group.WOOD, BEN, 5)).play(List.of(ANNA), IDLE - WARNING - 1);
		assertTrue(l.tick(0).events().isEmpty());
		Step warn = l.play(List.of(ANNA), 1).tick(0);
		assertEquals(List.of(new Event(What.WARNED, Group.WOOD, ANNA, null, WARNING)), warn.events());
		assertTrue(warn.after().tick(0).events().isEmpty(), "one warning is enough");
		assertEquals(1, warn.after().offers().size());
		Licences last = warn.after().play(List.of(ANNA), WARNING - 1);
		assertTrue(last.tick(0).after().mayUse(ANNA, Group.WOOD));
		Step end = last.play(List.of(ANNA), 1).tick(0);
		assertEquals(What.EXPIRED, end.events().getFirst().what());
		assertTrue(end.after().owned().isEmpty());
		assertTrue(end.after().offers().isEmpty());
	}

	@Test void timeOnlyCountsWhileTheOwnerPlays() {
		Licences l = anna(1).play(List.of(BEN, CLEO), 100 * IDLE);
		assertEquals(0, l.idle(Group.WOOD));
		assertTrue(l.tick(100 * IDLE).after().mayUse(ANNA, Group.WOOD));
	}

	@Test void usingItStartsTheTimeAgain() {
		Licences l = ok(anna(1).lend(ANNA, Group.WOOD, BEN)).play(List.of(ANNA), IDLE - WARNING).tick(0).after();
		assertTrue(l.owned().get(Group.WOOD).warned());
		assertSame(l, l.used(CLEO, Group.WOOD), "strangers do not count");
		Licences used = l.used(BEN, Group.WOOD);
		assertEquals(0, used.idle(Group.WOOD));
		assertFalse(used.owned().get(Group.WOOD).warned());
		assertTrue(used.mayUse(BEN, Group.WOOD));
		assertEquals(What.WARNED, used.play(List.of(ANNA), IDLE - WARNING).tick(0).events().getFirst().what(), "and the next time there is a warning again");
	}

	/** Whatever players do: no money is made, and none is lost except for what winners paid. */
	@Test void moneyIsNeverMadeOrLost() {
		UUID[] all = { ANNA, BEN, CLEO };
		for (int round = 0; round < 60; round++) {
			Random r = new Random(round);
			Map<UUID, Long> purse = new HashMap<>();
			for (UUID u : all) purse.put(u, 60_000L);
			Licences l = NONE;
			long now = 0, paid = 0;
			for (int i = 0; i < 400; i++) {
				UUID who = all[r.nextInt(3)], other = all[r.nextInt(3)];
				Group g = Group.values()[r.nextInt(5)];
				Step s = switch (r.nextInt(10)) {
					case 0 -> l.take(who, g, r.nextBoolean() ? l.price(who) : 2000, now);
					case 1, 2, 3 -> l.bid(who, g, l.leastBid(who, g) + r.nextInt(500) - 50, now);
					case 4 -> l.offer(who, g, other, r.nextInt(3000));
					case 5 -> l.accept(who, g, 3000);
					case 6 -> l.lend(who, g, other);
					case 7 -> r.nextInt(3) == 0 ? l.giveUp(who, g) : l.dropOffer(who, g);
					case 8 -> l.endLending(who, g);
					default -> { now += r.nextInt((int) BIDDING); yield l.tick(now); }
				};
				if (s.ok() && s.cost() <= purse.get(who)) {
					purse.merge(who, -s.cost(), Long::sum);
					if (s.payTo() != null) purse.merge(s.payTo(), s.cost(), Long::sum);
					s.back().forEach(m -> purse.merge(m.who(), m.amount(), Long::sum));
					for (Event e : s.events()) if (e.what() == What.WON) paid += e.amount();
					l = s.after();
				}
				long aside = l.auctions().values().stream().mapToLong(Auction::bid).sum();
				assertEquals(180_000, purse.values().stream().mapToLong(v -> v).sum() + aside + paid);
				purse.values().forEach(v -> assertTrue(v >= 0));
				for (Group x : Group.values()) assertFalse(l.owned().containsKey(x) && l.auctions().containsKey(x));
			}
		}
	}
}
