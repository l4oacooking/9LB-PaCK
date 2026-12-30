package dev.season.games;

import dev.season.games.BingoThings.Task;
import dev.season.games.RaceThings.Need;
import dev.season.games.RaceThings.Thing;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * A bingo card: 25 things, row by row. Every row, column and diagonal has one of the five quickest things, one of the next five and so on up to one of the five that take longest,
 * and all twelve take about the same time. In the middle, which is on four lines, lies one of the harder ones.
 */
public record BingoCard(List<Task> tasks) {
	public static final int SIDE = 5, SIZE = SIDE * SIDE;
	/** The twelve lines, one bit for each square. */
	public static final int[] LINES = new int[2 * SIDE + 2];
	static {
		for (int i = 0; i < SIDE; i++) {
			for (int j = 0; j < SIDE; j++) { LINES[i] |= 1 << i * SIDE + j; LINES[SIDE + i] |= 1 << j * SIDE + i; }
			LINES[2 * SIDE] |= 1 << i * SIDE + i;
			LINES[2 * SIDE + 1] |= 1 << i * SIDE + SIDE - 1 - i;
		}
	}
	/** What the cards aim at, in minutes for one player: every line between the first two, and the quickest and the slowest of a card not further apart than the last one. */
	static final int LEAST = 26, MOST = 40, APART = 8;
	private static final int TRIES = 24;

	public List<Thing> things() { return tasks.stream().map(Task::thing).toList(); }

	/** How long one player needs for each of the twelve lines, in minutes. */
	public int[] minutes() { return minutes(tasks); }
	private static int[] minutes(List<Task> card) {
		int[] all = new int[LINES.length];
		for (int n = 0; n < all.length; n++) {
			int steps = 0;
			for (int left = LINES[n]; left != 0; left &= left - 1) { Task t = card.get(Integer.numberOfTrailingZeros(left)); steps |= t.bits(); all[n] += t.own(); }
			all[n] += BingoThings.minutes(steps);
		}
		return all;
	}
	/** 0 is a good card. First of all the lines have to be alike, then they should not be too quick or too slow. */
	private static int bad(List<Task> card) {
		int[] all = minutes(card);
		int middle = Math.round(IntStream.of(all).sum() / (float) all.length), uneven = 0;
		for (int m : all) uneven += Math.max(0, Math.abs(m - middle) - APART / 2);
		return 3 * uneven + Math.max(0, LEAST + APART / 2 - middle) + Math.max(0, middle - MOST + APART / 2);
	}

	/** Only what this land has, never two of a family, and as little as possible of what was on the card {@code lastTime}. */
	public static BingoCard draw(EnumSet<Need> land, Set<String> lastTime, Random random) {
		List<Task> best = null;
		// Often one of the first is good. If none is, for example on land that has nearly everything, it is the best of them.
		for (int i = 0; i < TRIES && (best == null || bad(best) > 0); i++) {
			List<Task> card = lay(choose(land, lastTime, random), random);
			if (best == null || bad(card) < bad(best)) best = card;
		}
		return new BingoCard(List.copyOf(best));
	}

	/** Five of each level, from hard to easy. What a level does not have on this land is made up for by the ones below it. */
	private static List<Task> choose(EnumSet<Need> land, Set<String> lastTime, Random random) {
		List<Task> out = new ArrayList<>();
		Set<String> families = new HashSet<>();
		for (int level = RaceThings.LEVELS; level > 0; level--) {
			int now = level, want = (RaceThings.LEVELS + 1 - level) * SIDE;
			List<Task> can = new ArrayList<>(BingoThings.ALL.stream().filter(t -> t.thing().level() == now && land.containsAll(t.thing().needs())).toList());
			Collections.shuffle(can, random);
			// Most of what was there last time has to wait, but not all of it, or every second card would be the same.
			Set<Task> wait = can.stream().filter(t -> lastTime.contains(t.thing().title()) && random.nextInt(5) > 0).collect(Collectors.toSet());
			can.sort(Comparator.comparing(wait::contains));
			for (Task t : can) if (out.size() < want && families.add(t.thing().family())) out.add(t);
		}
		if (out.size() < SIZE) throw new IllegalStateException("There are not enough things for a bingo card on this land: " + land);
		return out;
	}

	/** Going two or three groups on from row to row puts every group once into every row, every column and both diagonals. That only works with five by five. */
	private static List<Task> lay(List<Task> chosen, Random random) {
		chosen.sort(Comparator.comparingInt(Task::alone));
		List<List<Task>> groups = new ArrayList<>();
		for (int i = 0; i < SIDE; i++) { groups.add(new ArrayList<>(chosen.subList(i * SIDE, (i + 1) * SIDE))); Collections.shuffle(groups.get(i), random); }
		Collections.shuffle(groups, random);
		int step = 2 + random.nextInt(2), middle = (step * (SIDE / 2) + SIDE / 2) % SIDE;
		// One of the two hardest groups goes through the middle.
		List<Integer> hard = new ArrayList<>(IntStream.range(0, SIDE).boxed().sorted(Comparator.comparingInt(g -> -groups.get(g).stream().mapToInt(Task::alone).sum())).toList());
		Collections.swap(groups, middle, hard.get(random.nextInt(2)));
		int[] next = new int[SIDE];
		List<Task> card = new ArrayList<>();
		for (int row = 0; row < SIDE; row++) for (int column = 0; column < SIDE; column++) { int g = (step * row + column) % SIDE; card.add(groups.get(g).get(next[g]++)); }
		even(card, chosen);
		return card;
	}

	/** Lines that need the same cave or the same diamonds are quicker than others. So things of the same group change places as long as that makes the lines more alike. */
	private static void even(List<Task> card, List<Task> sorted) {
		int[] group = card.stream().mapToInt(t -> sorted.indexOf(t) / SIDE).toArray();
		int bad = bad(card);
		for (boolean better = true; better && bad > 0; ) {
			better = false;
			for (int i = 0; i < SIZE; i++) for (int j = i + 1; j < SIZE; j++) {
				if (group[i] != group[j]) continue;
				Collections.swap(card, i, j);
				int now = bad(card);
				if (now < bad) { bad = now; better = true; } else Collections.swap(card, i, j);
			}
		}
	}
}
