package dev.season.museum;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.item.ItemStack;

/**
 * One treasure somebody has buried.
 * @param at where the chest is @param by whoever hid it @param title the name on the map @param mark the X, for {@link Sketch} @param depth how deep it lies, in words @param walk how far from the town in words, empty if the map does not tell
 * @param seen everybody who has looked at the map: they are told when it is over
 */
public record Hunt(int id, UUID by, GlobalPos at, String title, String riddle, long since, String depth, String walk, Sketch.Mark mark, State state, Optional<Found> found, List<UUID> seen) {
	public enum State { OPEN, FOUND, TAKEN_BACK }
	/** @param things the best of what was inside */
	public record Found(UUID who, long at, List<ItemStack> things) {
		/** Lenient, so that a thing of a mod that is gone costs only this list and not the whole hunt. */
		static final Codec<Found> CODEC = RecordCodecBuilder.create(i -> i.group(UUIDUtil.STRING_CODEC.fieldOf("who").forGetter(Found::who), Codec.LONG.fieldOf("at").forGetter(Found::at),
			ItemStack.CODEC.listOf().lenientOptionalFieldOf("things", List.of()).forGetter(Found::things)).apply(i, Found::new));
	}

	private static final Codec<Sketch.Mark> MARK = RecordCodecBuilder.create(i -> i.group(Codec.DOUBLE.fieldOf("x").forGetter(Sketch.Mark::x), Codec.DOUBLE.fieldOf("y").forGetter(Sketch.Mark::y), Codec.BOOL.optionalFieldOf("town", false).forGetter(Sketch.Mark::town),
		Codec.DOUBLE.optionalFieldOf("town_x", 0d).forGetter(Sketch.Mark::townX), Codec.DOUBLE.optionalFieldOf("town_y", 0d).forGetter(Sketch.Mark::townY)).apply(i, Sketch.Mark::new));
	static final Codec<Hunt> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("id").forGetter(Hunt::id), UUIDUtil.STRING_CODEC.fieldOf("by").forGetter(Hunt::by), GlobalPos.CODEC.fieldOf("at").forGetter(Hunt::at),
		Codec.STRING.fieldOf("title").forGetter(Hunt::title), Codec.STRING.optionalFieldOf("riddle", "").forGetter(Hunt::riddle), Codec.LONG.fieldOf("since").forGetter(Hunt::since), Codec.STRING.optionalFieldOf("depth", "").forGetter(Hunt::depth),
		Codec.STRING.optionalFieldOf("walk", "").forGetter(Hunt::walk), MARK.fieldOf("mark").forGetter(Hunt::mark), Codec.STRING.xmap(State::valueOf, State::name).optionalFieldOf("state", State.OPEN).forGetter(Hunt::state),
		Found.CODEC.optionalFieldOf("found").forGetter(Hunt::found), UUIDUtil.STRING_CODEC.listOf().optionalFieldOf("seen", List.of()).forGetter(Hunt::seen)).apply(i, Hunt::new));

	public boolean open() { return state == State.OPEN; }
	/** Whether the lock on the chest at this place is really this hunt's. After a crash a chunk and this list can be of different age. */
	public boolean fits(GlobalPos place) { return open() && at.equals(place); }
	/** Without the oldest ones that are over: the last {@code found} that were found and the last {@code back} that were taken back. Open ones always stay. @param all newest first */
	static List<Hunt> trimmed(List<Hunt> all, int found, int back) {
		List<Hunt> out = new ArrayList<>();
		int f = 0, b = 0;
		for (Hunt h : all) if (h.open() || (h.state == State.FOUND ? ++f <= found : ++b <= back)) out.add(h);
		return List.copyOf(out);
	}
	Hunt found(Found f) { return new Hunt(id, by, at, title, riddle, since, depth, walk, mark, State.FOUND, Optional.of(f), seen); }
	Hunt takenBack() { return new Hunt(id, by, at, title, riddle, since, depth, walk, mark, State.TAKEN_BACK, found, seen); }
	Hunt seenBy(UUID who) {
		if (seen.contains(who)) return this;
		List<UUID> more = new ArrayList<>(seen);
		more.add(who);
		return new Hunt(id, by, at, title, riddle, since, depth, walk, mark, state, found, List.copyOf(more));
	}
}
