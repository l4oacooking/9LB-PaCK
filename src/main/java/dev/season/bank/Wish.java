package dev.season.bank;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.api.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

/** Something the bank needs right now and pays double for. */
public record Wish(String thing, long from, long until) {
	public static final Codec<Wish> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("thing").forGetter(Wish::thing), Codec.LONG.fieldOf("from").forGetter(Wish::from),
		Codec.LONG.fieldOf("until").forGetter(Wish::until)).apply(i, Wish::new));
	/** The first one comes after a game day, then one every three; each lasts one. */
	public static final long FIRST = Clock.DAY, EVERY = 3 * Clock.DAY, LASTS = Clock.DAY;
	private static final int REMEMBERED = 12;

	public boolean at(long time) { return time >= from && time < until; }
	public boolean at(long time, String thing) { return at(time) && this.thing.equals(thing); }

	/** Whether it is time for a new one, after these. */
	public static boolean due(List<Wish> past, long now) { return past.isEmpty() ? now >= FIRST : now >= past.getLast().from + EVERY; }

	/** With a new one that was not wanted lately and that players can get. */
	public static List<Wish> next(List<Wish> past, PriceTable table, long now, IntUnaryOperator random) {
		List<Thing> can = table.things().stream().filter(t -> !t.rare() && !t.far() && past.stream().noneMatch(w -> w.thing.equals(t.id()))).toList();
		if (can.isEmpty()) return past;
		List<Wish> out = new ArrayList<>(past);
		out.add(new Wish(can.get(random.applyAsInt(can.size())).id(), now, now + LASTS));
		while (out.size() > REMEMBERED) out.removeFirst();
		return List.copyOf(out);
	}
}
