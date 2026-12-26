package dev.season.races;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;

/**
 * Somebody's best run on a track.
 * @param ticks how long it took
 * @param splits the time at every plate, the last one is the finish
 * @param at when it was, as {@code Clock} counts
 */
public record Time(UUID who, int ticks, List<Integer> splits, long at) {
	public static final Codec<Time> CODEC = RecordCodecBuilder.create(i -> i.group(UUIDUtil.STRING_CODEC.fieldOf("who").forGetter(Time::who), Codec.INT.fieldOf("ticks").forGetter(Time::ticks),
		Codec.INT.listOf().optionalFieldOf("splits", List.of()).forGetter(Time::splits), Codec.LONG.optionalFieldOf("at", 0L).forGetter(Time::at)).apply(i, Time::new));

	/** The list with this run in it, fastest first. Everybody is in it once, with their best; of two equal times the older one stays ahead. */
	public static List<Time> with(List<Time> best, Time run) {
		Time old = of(best, run.who);
		if (old != null && old.ticks <= run.ticks) return best;
		List<Time> all = new ArrayList<>(best);
		all.remove(old);
		all.add(run);
		all.sort(Comparator.comparingInt(Time::ticks));
		return List.copyOf(all);
	}

	/** Their best run, or null. */
	public static Time of(List<Time> best, UUID who) { return best.stream().filter(t -> t.who.equals(who)).findFirst().orElse(null); }

	/** Whether a run of this length is the fastest of all so far. */
	public static boolean record(List<Time> best, int ticks) { return best.isEmpty() || ticks < best.getFirst().ticks; }

	/** "0:45.35", "12:03.00", "1:02:03.45". A tick is 5 hundredths of a second. */
	public static String text(int ticks) {
		int cs = Math.max(0, ticks) * 5, s = cs / 100, h = s / 3600;
		return (h > 0 ? h + ":" + two(s / 60 % 60) : "" + s / 60) + ":" + two(s % 60) + "." + two(cs % 100);
	}

	/** "+0.35", "-1.20": the difference to another run, minus is faster. */
	public static String apart(int ticks) {
		int cs = Math.abs(ticks) * 5;
		return (ticks < 0 ? "-" : "+") + (cs >= 6000 ? text(Math.abs(ticks)) : cs / 100 + "." + two(cs % 100));
	}

	private static String two(int n) { return n < 10 ? "0" + n : "" + n; }
}
