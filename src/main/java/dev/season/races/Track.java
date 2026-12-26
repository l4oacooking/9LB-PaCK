package dev.season.races;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.Mth;

/**
 * A race track somebody has built.
 * @param depth how many blocks below the plates somebody has fallen off
 * @param open others may race; while it is not, only the builder can try it
 * @param proven the builder has reached the finish since the route last changed, so it can be done and may cost something
 * @param best everybody's best run, fastest first
 * @param jackpot who has paid what for runs against the clock since the best time was last beaten
 * @param earned what the builder has got out of it
 */
public record Track(UUID id, String name, UUID owner, Route route, long fee, int depth, boolean open, boolean proven, List<Time> best, Map<UUID, Long> jackpot, int runs, long earned) {
	public static final int LONGEST_NAME = 24, DEEPEST = 40;

	public static final Codec<Track> CODEC = RecordCodecBuilder.create(i -> i.group(UUIDUtil.STRING_CODEC.fieldOf("id").forGetter(Track::id), Codec.STRING.fieldOf("name").forGetter(Track::name), UUIDUtil.STRING_CODEC.fieldOf("owner").forGetter(Track::owner),
		Route.CODEC.fieldOf("route").forGetter(Track::route), Codec.LONG.optionalFieldOf("fee", 0L).forGetter(Track::fee), Codec.INT.optionalFieldOf("depth", 6).forGetter(Track::depth), Codec.BOOL.optionalFieldOf("open", false).forGetter(Track::open),
		Codec.BOOL.optionalFieldOf("proven", false).forGetter(Track::proven), Time.CODEC.listOf().optionalFieldOf("best", List.of()).forGetter(Track::best), Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG).optionalFieldOf("jackpot", Map.of()).forGetter(Track::jackpot),
		Codec.INT.optionalFieldOf("runs", 0).forGetter(Track::runs), Codec.LONG.optionalFieldOf("earned", 0L).forGetter(Track::earned)).apply(i, Track::new));

	static Track fresh(UUID id, String name, UUID owner, Route route) { return new Track(id, name, owner, route, 0, 6, false, false, List.of(), Map.of(), 0, 0); }

	/** With best times or somebody's money in the jackpot the route stays as it is, until the builder says that all of that starts over. */
	public boolean locked() { return !best.isEmpty() || !jackpot.isEmpty(); }
	public long pot() { return jackpot.values().stream().mapToLong(Long::longValue).sum(); }

	/** Why others cannot race here if it were opened now, or nothing. */
	public String problem() { return !route.problem().isEmpty() ? route.problem() : fee > 0 && !proven ? "Finish it once yourself before it can cost something." : ""; }

	Track name(String s) { return new Track(id, s, owner, route, fee, depth, open, proven, best, jackpot, runs, earned); }
	Track fee(long f) { Track t = new Track(id, name, owner, route, Math.clamp(f, 0, Fees.MOST), depth, open, proven, best, jackpot, runs, earned); return t.problem().isEmpty() ? t : t.open(false); }
	Track depth(int d) { return new Track(id, name, owner, route, fee, Mth.clamp(d, 2, DEEPEST), open, proven, best, jackpot, runs, earned); }
	Track open(boolean o) { return new Track(id, name, owner, route, fee, depth, o, proven, best, jackpot, runs, earned); }
	/** Another route is another race: nothing that was run before counts. Pay the jackpot back first. */
	Track route(Route r) { return r.equals(route) ? this : new Track(id, name, owner, r, fee, depth, false, false, List.of(), Map.of(), runs, earned); }
	/** Everything that was run is forgotten, the route is free to change. */
	Track unlocked() { return new Track(id, name, owner, route, fee, depth, false, proven, List.of(), Map.of(), runs, earned); }
	Track ran(Time run) { return new Track(id, name, owner, route, fee, depth, open, proven || run.who().equals(owner), Time.with(best, run), jackpot, runs, earned); }
	Track started() { return new Track(id, name, owner, route, fee, depth, open, proven, best, jackpot, runs + 1, earned); }
	Track jackpot(Map<UUID, Long> j) { return new Track(id, name, owner, route, fee, depth, open, proven, best, Map.copyOf(j), runs, earned); }
	Track paidIn(UUID who, long amount) { if (amount <= 0) return this; Map<UUID, Long> j = new HashMap<>(jackpot); j.merge(who, amount, Long::sum); return jackpot(j); }
	Track earned(long more) { return new Track(id, name, owner, route, fee, depth, open, proven, best, jackpot, runs, earned + more); }
}
