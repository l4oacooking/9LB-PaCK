package dev.season.jobs;

import dev.season.api.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleFunction;
import java.util.random.RandomGenerator;

/**
 * The six jobs one player has from the bank. Everybody has a board of their own, so nobody finishes what somebody else has nearly done. Time only runs while the player is here.
 *
 * @param next    the number of the next job
 * @param lastDay the real day on which the last job was finished; the first one of a day pays double
 * @param done    how many jobs this player has finished
 * @param told    the real day on which the player was last told about the double pay
 * @param rest    ticks until every place is filled again. Each finished job leaves its place empty for {@link #REST}, one after the other
 * @param just    the kind of the last finished job, which does not come again at once
 */
public record Board(List<Job> jobs, int next, long lastDay, int done, long told, long rest, String just) {
	public static final int SIZE = 6;
	/** A job nobody has done goes away after this long, and another one takes its place at once. */
	public static final long TIME = 3 * Clock.DAY;
	/** In place of finished ones there is only one new job in this time. Without it, a room full of goods would be endless money. */
	public static final long REST = 15 * Clock.MINUTE;
	/** At least this much more than the bank's usual price for the goods. */
	static final double BONUS = 1.7;
	public static final Board EMPTY = new Board(List.of(), 1, -1, 0, -1);

	/** One on which no place has to wait. */
	public Board(List<Job> jobs, int next, long lastDay, int done, long told) { this(jobs, next, lastDay, done, told, 0, ""); }

	/** @param progress what the game has counted so far, in its own units ({@link Kind#scale}) @param left ticks */
	public record Job(int id, String kind, int amount, long progress, long pay, long left) {
		public Kind what() { return Kinds.get(kind); }
		public long goal() { return (long) amount * what().scale(); }
		public boolean reached() { return !what().bring() && progress >= goal(); }
		public String text() { return what().text(amount); }
	}

	/** What a job pays: a round sum, never below {@link #BONUS} times the bank's price. Goods may bring little: there are things that workers sell from $20 on, and nobody may earn by carrying them from there to here. */
	public static long pay(Kind kind, int amount, double bankPrice) {
		double exact = amount * Math.max(kind.each(), kind.bring() ? bankPrice * BONUS : 0);
		int step = exact < 200 ? 5 : 10;
		return Math.max(kind.bring() ? 20 : 50, (long) Math.ceil(exact / step - 1e-9) * step);
	}

	public boolean twice(long today) { return today > lastDay; }
	public long payFor(Job job, long today) { return twice(today) ? job.pay * 2 : job.pay; }

	/** The job with this number, or null. */
	public Job job(int id) { return jobs.stream().filter(j -> j.id == id).findFirst().orElse(null); }

	/** Some time has passed: jobs that are too old are gone, and so are those of a kind this version does not know. */
	public Board after(long ticks) {
		return new Board(jobs.stream().filter(j -> j.what() != null && j.left > ticks).map(j -> new Job(j.id, j.kind, j.amount, j.progress, j.pay, j.left - ticks)).toList(), next, lastDay, done, told, Math.max(0, rest - ticks), just);
	}

	/** How many places a finished job has left empty. */
	private int empty() { return (int) ((rest + REST - 1) / REST); }
	/** Ticks until the next new job, 0 = none is missing. */
	public long soon() { return rest == 0 ? 0 : (rest - 1) % REST + 1; }

	public Board counted(int id, long more) {
		return with(jobs.stream().map(j -> j.id == id ? new Job(j.id, j.kind, j.amount, Math.clamp(j.progress + Math.max(0, more), 0, j.goal()), j.pay, j.left) : j).toList());
	}

	public Board finished(int id, long today) { return new Board(jobs.stream().filter(j -> j.id != id).toList(), next, Math.max(today, lastDay), done + 1, told, rest + REST, jobs.stream().filter(j -> j.id == id).map(Job::kind).findFirst().orElse(just)); }
	public Board told(long today) { return new Board(jobs, next, lastDay, done, today, rest, just); }
	private Board with(List<Job> list) { return new Board(list, next, lastDay, done, told, rest, just); }

	/**
	 * Fills the places that do not have to wait. Never the same kind twice, at most two of a group and four of goods or of things to do, and not again what has just been done.
	 *
	 * @param bank the bank's usual price of one piece of the goods, of the dearest one if several will do
	 */
	public Board filled(RandomGenerator random, boolean nether, ToDoubleFunction<Kind> bank) {
		// Of a kind this version does not know: it was saved by another one.
		List<Job> list = new ArrayList<>(jobs.stream().filter(j -> j.what() != null).toList());
		int n = next, size = SIZE - empty();
		if (list.size() >= size) return this;
		while (list.size() < size) {
			List<Kind> fit = Kinds.all().stream().filter(k -> (nether || !k.nether()) && !k.id().equals(just) && list.stream().noneMatch(j -> j.kind.equals(k.id()))
				&& list.stream().filter(j -> j.what().group().equals(k.group())).count() < 2 && list.stream().filter(j -> j.what().bring() == k.bring()).count() < 4).toList();
			Kind kind = fit.get(random.nextInt(fit.size()));
			int amount = kind.amounts().get(random.nextInt(kind.amounts().size()));
			list.add(new Job(n++, kind.id(), amount, 0, pay(kind, amount, bank.applyAsDouble(kind)), TIME));
		}
		return new Board(List.copyOf(list), n, lastDay, done, told, rest, just);
	}
}
