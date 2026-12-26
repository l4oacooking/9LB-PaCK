package dev.season.market;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Who owns which licence, the biddings that run and the offers between friends. Never changes: every step returns the state after it, together with the money that has to move,
 * so that money and licence change hands in one go. Knows nothing about the game, times are ticks of play.
 *
 * @param freeUsed who already took their free first licence
 * @param played ticks each player has been playing; unused licences are counted in the time their owner was there
 * @param taken how many licences each player ever got from the bank, the free one too. It never goes down, or friends could take one after the other at the lowest price and pass them on
 */
public record Licences(Map<Group, Licence> owned, Map<Group, Auction> auctions, Map<Group, Offer> offers, Set<UUID> freeUsed, Map<UUID, Long> played, Map<UUID, Integer> taken) {
	public static final long SECOND = 20, MINUTE = 60 * SECOND, DAY = 20 * MINUTE;
	public static final long BIDDING = 5 * MINUTE, LAST_CALL = 30 * SECOND, IDLE = 15 * DAY, WARNING = 3 * DAY;
	/** The smallest step above another bid, so that nobody wins by a dollar. */
	public static final long STEP = 100;
	public static final long MOST = 1_000_000_000_000L;
	public static final Licences NONE = new Licences(Map.of(), Map.of(), Map.of(), Set.of(), Map.of(), Map.of());

	/** @param usedAt how long the owner had been playing when it was last used @param lent the friend who may use it too */
	public record Licence(UUID owner, long usedAt, boolean warned, Optional<UUID> lent) {}
	/** @param bid already taken from the leader's account @param bidders everybody who has bid */
	public record Auction(UUID leader, long bid, long ends, Set<UUID> bidders) {}
	public record Offer(UUID to, long price) {}

	public enum What { TAKEN, BIDDING, OUTBID, WON, LOST, OFFERED, WITHDRAWN, DECLINED, SOLD, LENT, TAKEN_BACK, LENDING_OVER, GIVEN_UP, WARNED, EXPIRED }
	/** Something to tell. {@code who} did it or is concerned, {@code other} is the second player if there is one. */
	public record Event(What what, Group group, UUID who, UUID other, long amount) {}
	public record Money(UUID who, long amount) {}

	/**
	 * What a step leads to. With a {@code problem} nothing happens, and it says why.
	 * @param cost what the acting player has to pay; the step may only be kept if they can
	 * @param payTo who gets the cost, or null if it is put aside or gone
	 * @param back money that returns to somebody who was outbid
	 */
	public record Step(Licences after, String problem, long cost, UUID payTo, List<Money> back, List<Event> events) {
		public boolean ok() { return problem == null; }
	}

	private Step no(String why) { return new Step(this, why, 0, null, List.of(), List.of()); }
	private static Step yes(Licences after, Event... events) { return new Step(after, null, 0, null, List.of(), List.of(events)); }

	public Licences {
		owned = Map.copyOf(owned);
		auctions = Map.copyOf(auctions);
		offers = Map.copyOf(offers);
		freeUsed = Set.copyOf(freeUsed);
		played = Map.copyOf(played);
		taken = Map.copyOf(taken);
	}

	private Licences with(Group g, Licence l, Auction a, Offer o) { return new Licences(put(owned, g, l), put(auctions, g, a), put(offers, g, o), freeUsed, played, taken); }
	private static <V> Map<Group, V> put(Map<Group, V> map, Group g, V v) {
		Map<Group, V> all = new EnumMap<>(Group.class);
		all.putAll(map);
		if (v == null) all.remove(g); else all.put(g, v);
		return all;
	}

	/** One more that this player got from the bank. */
	private Licences took(UUID player) {
		Map<UUID, Integer> all = new HashMap<>(taken);
		all.merge(player, 1, Integer::sum);
		return new Licences(owned, auctions, offers, freeUsed, played, all);
	}

	// ---- looking ----

	public long played(UUID player) { return played.getOrDefault(player, 0L); }
	public boolean firstIsFree(UUID player) { return !freeUsed.contains(player); }
	public int count(UUID player) { return (int) owned.values().stream().filter(l -> l.owner.equals(player)).count(); }
	/** What the price goes by: all they ever took, or what they own if friends gave them more than that. */
	private int had(UUID player) { return Math.max(taken.getOrDefault(player, 0), count(player)); }
	public boolean mayUse(UUID player, Group g) { Licence l = owned.get(g); return l != null && (l.owner.equals(player) || l.lent.filter(player::equals).isPresent()); }
	/** Ticks the owner has played without it being used. */
	public long idle(Group g) { Licence l = owned.get(g); return l == null ? 0 : Math.max(0, played(l.owner) - l.usedAt); }

	/** What the {@code n}th further licence costs: 2,000, 5,000, 10,000, 20,000, 30,000 and so on. */
	public static long tier(int n) { return n <= 1 ? 2000 : n == 2 ? 5000 : 10_000L * (n - 2); }

	/** What the next licence costs this player. Biddings they lead count as if they had won, or starting many at once would be cheap. */
	public long price(UUID player) {
		if (firstIsFree(player)) return 0;
		return tier(had(player) + (int) auctions.values().stream().filter(a -> a.leader.equals(player)).count());
	}

	/** The smallest bid this player may make: their own price, and more than the others. */
	public long leastBid(UUID player, Group g) { Auction a = auctions.get(g); return a == null ? price(player) : Math.max(price(player), a.bid + STEP); }

	/** The same without the offers between other players: whom they ask and for how much is their business. */
	public Licences seenBy(UUID player) {
		Map<Group, Offer> mine = new HashMap<>(offers);
		mine.entrySet().removeIf(e -> !e.getValue().to.equals(player) && !owns(player, e.getKey()));
		return new Licences(owned, auctions, mine, freeUsed, played, taken);
	}

	// ---- getting one ----

	/** @param seen the price the player was shown, so nobody pays more than they agreed to */
	public Step take(UUID player, Group g, long seen, long now) {
		if (owned.containsKey(g)) return no("Somebody was faster.");
		if (auctions.containsKey(g)) return no("The bidding has already begun.");
		long price = price(player);
		if (price > seen) return no("It costs you $" + String.format(java.util.Locale.ROOT, "%,d", price) + " now.");
		if (firstIsFree(player)) {
			Set<UUID> used = new HashSet<>(freeUsed);
			used.add(player);
			Licences after = new Licences(put(owned, g, new Licence(player, played(player), false, Optional.empty())), auctions, offers, used, played, taken).took(player);
			return yes(after, new Event(What.TAKEN, g, player, null, 0));
		}
		return new Step(with(g, null, new Auction(player, price, now + BIDDING, Set.of(player)), null), null, price, null, List.of(), List.of(new Event(What.BIDDING, g, player, null, price)));
	}

	public Step bid(UUID player, Group g, long amount, long now) {
		Auction a = auctions.get(g);
		if (a == null || now >= a.ends) return no("The bidding is over.");
		if (a.leader.equals(player)) return no("You already have the highest bid.");
		long least = leastBid(player, g);
		if (amount < least) return no("Bid at least $" + String.format(java.util.Locale.ROOT, "%,d", least) + ".");
		if (amount > MOST) return no("Nobody has that much money.");
		Set<UUID> bidders = new HashSet<>(a.bidders);
		bidders.add(player);
		// Somebody who is outbid in the last seconds still gets a chance to answer.
		Auction next = new Auction(player, amount, Math.max(a.ends, now + LAST_CALL), Set.copyOf(bidders));
		return new Step(with(g, null, next, null), null, amount, null, List.of(new Money(a.leader, a.bid)), List.of(new Event(What.OUTBID, g, a.leader, player, amount)));
	}

	// ---- among friends ----

	private boolean owns(UUID player, Group g) { return owned.containsKey(g) && owned.get(g).owner.equals(player); }

	/** @param price 0 = a present */
	public Step offer(UUID player, Group g, UUID to, long price) {
		if (!owns(player, g)) return no("This is not your licence.");
		if (to.equals(player)) return no("Pick a friend.");
		if (price < 0 || price > MOST) return no("Nobody has that much money.");
		Offer next = new Offer(to, price), old = offers.get(g);
		if (next.equals(old)) return no("They already have this offer.");
		// Whoever had the last offer hears that it is gone.
		return yes(with(g, owned.get(g), null, next), old == null || old.to.equals(to) ? new Event[] { new Event(What.OFFERED, g, player, to, price) }
			: new Event[] { new Event(What.WITHDRAWN, g, player, old.to, old.price), new Event(What.OFFERED, g, player, to, price) });
	}

	/** Taken back by the owner, or refused by the friend. */
	public Step dropOffer(UUID player, Group g) {
		Offer o = offers.get(g);
		boolean mine = owns(player, g);
		if (o == null || !mine && !o.to.equals(player)) return no("This offer is gone.");
		return yes(with(g, owned.get(g), null, null), new Event(mine ? What.WITHDRAWN : What.DECLINED, g, player, mine ? o.to : owned.get(g).owner, o.price));
	}

	public Step accept(UUID player, Group g, long seen) {
		Offer o = offers.get(g);
		Licence l = owned.get(g);
		if (o == null || l == null || !o.to.equals(player)) return no("This offer is gone.");
		if (o.price > seen) return no("The price has changed.");
		List<Event> events = new ArrayList<>(List.of(new Event(What.SOLD, g, l.owner, player, o.price)));
		l.lent.filter(f -> !f.equals(player)).ifPresent(f -> events.add(new Event(What.LENDING_OVER, g, l.owner, f, 0)));
		return new Step(with(g, new Licence(player, played(player), false, Optional.empty()), null, null), null, o.price, l.owner, List.of(), List.copyOf(events));
	}

	public Step lend(UUID player, Group g, UUID to) {
		if (!owns(player, g)) return no("This is not your licence.");
		if (to.equals(player)) return no("Pick a friend.");
		Licence l = owned.get(g);
		if (l.lent.isPresent()) return no(l.lent.get().equals(to) ? "They already have it." : "Take it back first.");
		return yes(with(g, new Licence(player, l.usedAt, l.warned, Optional.of(to)), null, offers.get(g)), new Event(What.LENT, g, player, to, 0));
	}

	/** The owner takes it back, or the friend returns it. */
	public Step endLending(UUID player, Group g) {
		Licence l = owned.get(g);
		if (l == null || l.lent.isEmpty() || !l.owner.equals(player) && !l.lent.get().equals(player)) return no("It is not lent.");
		return yes(with(g, new Licence(l.owner, l.usedAt, l.warned, Optional.empty()), null, offers.get(g)), new Event(What.TAKEN_BACK, g, player, l.owner.equals(player) ? l.lent.get() : l.owner, 0));
	}

	public Step giveUp(UUID player, Group g) {
		if (!owns(player, g)) return no("This is not your licence.");
		return new Step(with(g, null, null, null), null, 0, null, List.of(), gone(What.GIVEN_UP, g));
	}

	/** The licence goes back: what to tell, also to the friend who borrowed it and to the one who still had an offer. */
	private List<Event> gone(What why, Group g) {
		Licence l = owned.get(g);
		List<Event> events = new ArrayList<>(List.of(new Event(why, g, l.owner, null, 0)));
		l.lent.ifPresent(f -> events.add(new Event(What.LENDING_OVER, g, l.owner, f, 0)));
		if (offers.containsKey(g)) events.add(new Event(What.WITHDRAWN, g, l.owner, offers.get(g).to, offers.get(g).price));
		return List.copyOf(events);
	}

	/** Somebody sold something with it or filled a stall. Nothing happens if they may not. */
	public Licences used(UUID player, Group g) {
		Licence l = owned.get(g);
		if (l == null || !mayUse(player, g) || l.usedAt == played(l.owner) && !l.warned) return this;
		return with(g, new Licence(l.owner, played(l.owner), false, l.lent), null, offers.get(g));
	}

	// ---- time ----

	/** The players in {@code here} have played for this long. */
	public Licences play(Iterable<UUID> here, long ticks) {
		Map<UUID, Long> more = new HashMap<>(played);
		here.forEach(p -> more.merge(p, ticks, Long::sum));
		return new Licences(owned, auctions, offers, freeUsed, more, taken);
	}

	/** Ends biddings, warns about unused licences and takes back those that were unused for too long. Money of the biddings is already paid. */
	public Step tick(long now) {
		Licences s = this;
		List<Event> events = new ArrayList<>();
		for (Group g : Group.values()) {
			Auction a = s.auctions.get(g);
			if (a != null && now >= a.ends) {
				s = s.with(g, new Licence(a.leader, s.played(a.leader), false, Optional.empty()), null, null).took(a.leader);
				events.add(new Event(What.WON, g, a.leader, null, a.bid));
				for (UUID b : a.bidders) if (!b.equals(a.leader)) events.add(new Event(What.LOST, g, b, a.leader, a.bid));
			}
			Licence l = s.owned.get(g);
			if (l == null) continue;
			if (s.idle(g) >= IDLE) {
				events.addAll(s.gone(What.EXPIRED, g));
				s = s.with(g, null, null, null);
			} else if (!l.warned && s.idle(g) >= IDLE - WARNING) {
				s = s.with(g, new Licence(l.owner, l.usedAt, true, l.lent), null, s.offers.get(g));
				events.add(new Event(What.WARNED, g, l.owner, null, IDLE - s.idle(g)));
			}
		}
		return new Step(s, null, 0, null, List.of(), List.copyOf(events));
	}
}
