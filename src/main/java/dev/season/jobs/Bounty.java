package dev.season.jobs;

import dev.season.api.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Money on somebody's head.
 *
 * @param secret nobody is told who paid
 * @param known  the target has paid to find out
 * @param left   ticks until the target has survived; runs only while they are here
 * @param gone   ticks since the target was last here
 */
public record Bounty(long id, UUID target, UUID payer, long amount, boolean secret, boolean known, long left, long gone) {
	/** Less is not worth the walk. */
	public static final long LEAST = 200;
	public static final long TIME = 3 * Clock.DAY;
	/** Who does not come back for so long is not hunted any more, and the money goes back. */
	public static final long GIVE_BACK = 10 * Clock.DAY;

	/** What the target pays to learn who it was: a quarter. */
	public long price() { return (amount + 3) / 4; }
	/** What the target gets for staying alive. */
	public long half() { return amount / 2; }

	public Bounty found() { return new Bounty(id, target, payer, amount, secret, true, left, gone); }

	/** What {@code killer} earns by catching {@code target}: everything except what they have paid themselves. */
	public static List<Bounty> earnedBy(List<Bounty> all, UUID target, UUID killer) {
		return killer.equals(target) ? List.of() : all.stream().filter(b -> b.target.equals(target) && !b.payer.equals(killer)).toList();
	}

	public static List<Bounty> on(List<Bounty> all, UUID target) { return all.stream().filter(b -> b.target.equals(target)).toList(); }
	public static List<Bounty> without(List<Bounty> all, List<Bounty> gone) { return all.stream().filter(b -> gone.stream().noneMatch(g -> g.id == b.id)).toList(); }
	public static long sum(List<Bounty> some) { return some.stream().mapToLong(Bounty::amount).sum(); }

	/** What is left after some time, what the targets have survived, and what goes back to who paid it. */
	public record Passed(List<Bounty> open, List<Bounty> survived, List<Bounty> back) {}

	/** @param hunted players who can be caught right now @param online everybody who is connected; in a tournament the time stands still */
	public static Passed pass(List<Bounty> all, Set<UUID> hunted, Set<UUID> online, long ticks) {
		List<Bounty> open = new ArrayList<>(), survived = new ArrayList<>(), back = new ArrayList<>();
		for (Bounty b : all) {
			if (hunted.contains(b.target)) (b.left <= ticks ? survived : open).add(new Bounty(b.id, b.target, b.payer, b.amount, b.secret, b.known, Math.max(0, b.left - ticks), 0));
			else if (online.contains(b.target)) open.add(b);
			else (b.gone + ticks >= GIVE_BACK ? back : open).add(new Bounty(b.id, b.target, b.payer, b.amount, b.secret, b.known, b.left, b.gone + ticks));
		}
		return new Passed(List.copyOf(open), List.copyOf(survived), List.copyOf(back));
	}
}
