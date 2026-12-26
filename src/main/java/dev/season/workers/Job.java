package dev.season.workers;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Paid work that is not finished. Everything that matters is in here and saved, also what they carry; the person in the world is only a picture of it.
 * @param meet where the deal was made @param pack what they carry for the customer; {@link Dig} or {@link Errand}, one of both is there
 */
public record Job(UUID customer, long paid, Pace pace, ResourceKey<Level> dim, BlockPos meet, Optional<BlockPos> chest, Optional<Dig> dig, Optional<Errand> errand, List<ItemStack> pack) {
	/**
	 * @param cursor the number of the next block in the box @param sweep how often they went through it: sand falls and water runs in, so they look again
	 * @param found blocks dug in this sweep @param total the worth of the work when the deal was made, as in {@link Wages#effort} @param full since when they stand there with nowhere to put things, 0 = all is well
	 */
	public record Dig(Box box, long cursor, int sweep, int found, double total, double done, int blocks, int dug, int ores, long full, boolean finished) {
		private static final Codec<Box> BOX = Codec.INT.listOf(6, 6).xmap(l -> new Box(l.get(0), l.get(1), l.get(2), l.get(3), l.get(4), l.get(5)), b -> List.of(b.x0(), b.y0(), b.z0(), b.x1(), b.y1(), b.z1()));
		public static final Codec<Dig> CODEC = RecordCodecBuilder.create(i -> i.group(BOX.fieldOf("box").forGetter(Dig::box), Codec.LONG.fieldOf("cursor").forGetter(Dig::cursor), Codec.INT.optionalFieldOf("sweep", 0).forGetter(Dig::sweep),
			Codec.INT.optionalFieldOf("found", 0).forGetter(Dig::found), Codec.DOUBLE.fieldOf("total").forGetter(Dig::total), Codec.DOUBLE.fieldOf("done").forGetter(Dig::done), Codec.INT.optionalFieldOf("blocks", 0).forGetter(Dig::blocks),
			Codec.INT.optionalFieldOf("dug", 0).forGetter(Dig::dug), Codec.INT.optionalFieldOf("ores", 0).forGetter(Dig::ores), Codec.LONG.optionalFieldOf("full", 0L).forGetter(Dig::full),
			Codec.BOOL.optionalFieldOf("finished", false).forGetter(Dig::finished)).apply(i, Dig::new));

		public static Dig start(Box box, double total, int blocks) { return new Dig(box, 0, 0, 0, total, 0, blocks, 0, 0, 0, false); }
		public Dig at(long cursor) { return new Dig(box, cursor, sweep, found, total, done, blocks, dug, ores, full, finished); }
		public Dig dug(double effort) { return new Dig(box, cursor + 1, sweep, found + 1, total, done + effort, blocks, dug + 1, ores, full, finished); }
		public Dig nextSweep() { return new Dig(box, 0, sweep + 1, 0, total, done, blocks, dug, ores, full, finished); }
		public Dig ores(int more) { return new Dig(box, cursor, sweep, found, total, done, blocks, dug, ores + more, full, finished); }
		/** Something ran in, so one more look is needed. */
		public Dig again() { return new Dig(box, cursor, sweep, found + 1, total, done, blocks, dug, ores, full, finished); }
		public Dig full(long since) { return new Dig(box, cursor, sweep, found, total, done, blocks, dug, ores, since, finished); }
		public Dig end() { return new Dig(box, cursor, sweep, found, total, done, blocks, dug, ores, full, true); }
		public double share() { return total <= 0 ? 1 : Math.clamp(done / total, 0, 1); }
	}

	/**
	 * Goods they went to get. They are in the pack of the job from the moment they come back.
	 * @param item its name in {@link Goods} @param since,ready in {@code Clock} time @param waiting since when they wait with what did not fit into the chest, 0 = not yet @param home they gave up waiting and went home with it
	 */
	public record Errand(String item, int count, long since, long ready, boolean back, long waiting, boolean home) {
		public static final Codec<Errand> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("item").forGetter(Errand::item), Codec.INT.fieldOf("count").forGetter(Errand::count), Codec.LONG.fieldOf("since").forGetter(Errand::since),
			Codec.LONG.fieldOf("ready").forGetter(Errand::ready), Codec.BOOL.optionalFieldOf("back", false).forGetter(Errand::back), Codec.LONG.optionalFieldOf("waiting", 0L).forGetter(Errand::waiting),
			Codec.BOOL.optionalFieldOf("home", false).forGetter(Errand::home)).apply(i, Errand::new));

		public Errand returned() { return new Errand(item, count, since, ready, true, waiting, home); }
		public Errand waits(long since) { return new Errand(item, count, this.since, ready, back, since, home); }
		public Errand goesHome() { return new Errand(item, count, since, ready, back, waiting, true); }
		/** They take the sack up again and bring it to the chest. */
		public Errand comesAgain() { return new Errand(item, count, since, ready, back, 0, false); }
	}

	private static final Codec<Pace> PACE = Codec.STRING.xmap(s -> { try { return Pace.valueOf(s); } catch (IllegalArgumentException e) { return Pace.NORMAL; } }, Pace::name);
	public static final Codec<Job> CODEC = RecordCodecBuilder.create(i -> i.group(UUIDUtil.STRING_CODEC.fieldOf("customer").forGetter(Job::customer), Codec.LONG.fieldOf("paid").forGetter(Job::paid), PACE.optionalFieldOf("pace", Pace.NORMAL).forGetter(Job::pace),
		Level.RESOURCE_KEY_CODEC.fieldOf("dim").forGetter(Job::dim), BlockPos.CODEC.fieldOf("meet").forGetter(Job::meet), BlockPos.CODEC.optionalFieldOf("chest").forGetter(Job::chest), Dig.CODEC.optionalFieldOf("dig").forGetter(Job::dig),
		Errand.CODEC.optionalFieldOf("errand").forGetter(Job::errand), ItemStack.CODEC.listOf().optionalFieldOf("pack", List.of()).forGetter(Job::pack)).apply(i, Job::new));

	public Job with(Dig dig) { return new Job(customer, paid, pace, dim, meet, chest, Optional.of(dig), errand, pack); }
	public Job with(Errand errand) { return new Job(customer, paid, pace, dim, meet, chest, dig, Optional.of(errand), pack); }
	public Job chest(BlockPos pos) { return new Job(customer, paid, pace, dim, meet, Optional.of(pos), dig, errand, pack); }
	/** Goods can be brought to any chest, also in another world. */
	public Job bringTo(ResourceKey<Level> dim, BlockPos chest) { return new Job(customer, paid, pace, dim, chest, Optional.of(chest), dig, errand.map(e -> e.waiting() > 0 ? e.comesAgain() : e), pack); }
	public Job pack(List<ItemStack> pack) { return new Job(customer, paid, pace, dim, meet, chest, dig, errand, List.copyOf(pack)); }

	/** The pack with more in it. Stacks are filled up first; no stack gets larger than a slot allows. */
	public static List<ItemStack> packed(List<ItemStack> pack, List<ItemStack> more) {
		List<ItemStack> all = new ArrayList<>(pack);
		for (ItemStack s : more) {
			ItemStack rest = s.copy();
			for (int i = 0; i < all.size() && !rest.isEmpty(); i++) {
				ItemStack there = all.get(i);
				int fits = Math.min(rest.getCount(), there.getMaxStackSize() - there.getCount());
				if (fits > 0 && ItemStack.isSameItemSameComponents(there, rest)) { all.set(i, there.copyWithCount(there.getCount() + fits)); rest.shrink(fits); }
			}
			while (!rest.isEmpty()) all.add(rest.split(rest.getMaxStackSize()));
		}
		return List.copyOf(all);
	}
}
