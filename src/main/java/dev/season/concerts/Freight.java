package dev.season.concerts;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What lies in a truck: blocks with their saved data, exactly as they stood, at places counted from the lowest corner. Contents are copied as the game itself would save them,
 * so blocks of any mod work without knowing them.
 */
public record Freight(int w, int h, int d, List<Piece> pieces, List<Extra> extras) {
	/**
	 * One block.
	 * @param contents its saved data, null if it has none @param tick a button or repeater was about to do something
	 */
	public record Piece(int x, int y, int z, BlockState state, CompoundTag contents, boolean tick) {}

	/** A picture, a frame or an armour stand. {@code block} is the block it is fixed to, null if it stands. */
	public record Extra(UUID id, double x, double y, double z, BlockPos block, CompoundTag data) {}

	/** A saved load that cannot be opened now. The reason is for the player. */
	public static final class Unreadable extends Exception { public Unreadable(String why) { super(why); } }

	public boolean isEmpty() { return pieces.isEmpty() && extras.isEmpty(); }
	public Freight only(Predicate<Piece> piece, Predicate<Extra> extra) { return new Freight(w, h, d, pieces.stream().filter(piece).toList(), extras.stream().filter(extra).toList()); }
	public int contents() { return (int) pieces.stream().filter(p -> p.contents != null).count(); }

	public int[] boxes() {
		boolean[] full = new boolean[w * h * d];
		for (Piece p : pieces) full[(p.y * d + p.z) * w + p.x] = true;
		return Boxes.flat(Boxes.of(full, w, h, d));
	}

	public CompoundTag write() {
		Map<BlockState, Integer> kinds = new LinkedHashMap<>();
		int[] cells = new int[pieces.size()], states = new int[pieces.size()];
		ListTag contents = new ListTag(), palette = new ListTag(), things = new ListTag();
		List<Integer> ticks = new ArrayList<>();
		for (int i = 0; i < pieces.size(); i++) {
			Piece p = pieces.get(i);
			cells[i] = (p.y * d + p.z) * w + p.x;
			states[i] = kinds.computeIfAbsent(p.state, s -> kinds.size());
			if (p.tick) ticks.add(i);
			if (p.contents == null) continue;
			CompoundTag c = new CompoundTag();
			c.putInt("n", i);
			c.put("data", p.contents);
			contents.add(c);
		}
		kinds.keySet().forEach(s -> palette.add(NbtUtils.writeBlockState(s)));
		for (Extra e : extras) {
			CompoundTag t = new CompoundTag();
			t.store("id", UUIDUtil.STRING_CODEC, e.id);
			t.putDouble("x", e.x); t.putDouble("y", e.y); t.putDouble("z", e.z);
			if (e.block != null) t.store("block", BlockPos.CODEC, e.block);
			t.put("data", e.data);
			things.add(t);
		}
		CompoundTag out = new CompoundTag();
		out.putInt("version", SharedConstants.getCurrentVersion().dataVersion().version());
		out.putInt("w", w); out.putInt("h", h); out.putInt("d", d);
		out.put("palette", palette);
		out.putIntArray("cells", cells); out.putIntArray("states", states);
		out.putIntArray("ticks", ticks.stream().mapToInt(Integer::intValue).toArray());
		out.put("contents", contents);
		out.put("extras", things);
		return out;
	}

	/** Never leaves out a block it cannot read: then nothing is read, and it stays safely on disk. */
	public static Freight read(CompoundTag in, HolderGetter<Block> blocks) throws Unreadable {
		int w = in.getIntOr("w", 0), h = in.getIntOr("h", 0), d = in.getIntOr("d", 0);
		int[] cells = in.getIntArray("cells").orElse(new int[0]), states = in.getIntArray("states").orElse(new int[0]);
		if (w < 1 || h < 1 || d < 1 || cells.length != states.length) throw new Unreadable("The load is damaged.");
		List<BlockState> palette = new ArrayList<>();
		ListTag kinds = in.getListOrEmpty("palette");
		for (int i = 0; i < kinds.size(); i++) {
			CompoundTag t = kinds.getCompoundOrEmpty(i);
			BlockState s = NbtUtils.readBlockState(blocks, t);
			String name = t.getStringOr("Name", "");
			// Unknown blocks are read as air, which would lose them.
			if (s.is(Blocks.AIR)) { Identifier id = Identifier.tryParse(name); throw new Unreadable("The mod \"" + (id == null ? name : id.getNamespace()) + "\" is missing, so the load stays packed."); }
			palette.add(s);
		}
		CompoundTag[] data = new CompoundTag[cells.length];
		ListTag contents = in.getListOrEmpty("contents");
		for (int i = 0; i < contents.size(); i++) {
			CompoundTag c = contents.getCompoundOrEmpty(i);
			int n = c.getIntOr("n", -1);
			if (n < 0 || n >= data.length) throw new Unreadable("The load is damaged.");
			data[n] = c.getCompoundOrEmpty("data");
		}
		java.util.Set<Integer> ticks = new java.util.HashSet<>();
		for (int i : in.getIntArray("ticks").orElse(new int[0])) ticks.add(i);
		List<Piece> pieces = new ArrayList<>(cells.length);
		for (int i = 0; i < cells.length; i++) {
			int c = cells[i];
			if (c < 0 || c >= w * h * d || states[i] < 0 || states[i] >= palette.size()) throw new Unreadable("The load is damaged.");
			pieces.add(new Piece(c % w, c / w / d, c / w % d, palette.get(states[i]), data[i], ticks.contains(i)));
		}
		List<Extra> extras = new ArrayList<>();
		ListTag things = in.getListOrEmpty("extras");
		for (int i = 0; i < things.size(); i++) {
			CompoundTag t = things.getCompoundOrEmpty(i);
			extras.add(new Extra(t.read("id", UUIDUtil.STRING_CODEC).orElseThrow(() -> new Unreadable("The load is damaged.")), t.getDoubleOr("x", 0), t.getDoubleOr("y", 0), t.getDoubleOr("z", 0),
				t.read("block", BlockPos.CODEC).orElse(null), t.getCompoundOrEmpty("data")));
		}
		return new Freight(w, h, d, List.copyOf(pieces), List.copyOf(extras));
	}
}
