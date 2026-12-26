package dev.season.workers;

import dev.season.api.Prices;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Counts what is in a box. The chunks of the box may be far away from the player who asks, so they are loaded first, a few ticks long.
 * @param blocks how many blocks they would dig @param effort their worth as work @param worth what the bank would pay for all of it @param ticks at normal pace @param kinds what most of it is, most first
 * @param left blocks they leave alone because of what is in them @param foreign blocks on somebody else's land
 */
public record Survey(int blocks, double effort, double worth, long ticks, List<Kind> kinds, int left, int foreign) {
	public record Kind(Item item, int count) {}

	private enum What { NOTHING, DIG, LEAVE }
	/** One kind of block in the box and a place where it is. */
	private static final class Seen { final What what; final BlockPos at; int count; Seen(What what, BlockPos at) { this.what = what; this.at = at; } }

	/** What falls out of a block is partly luck. It is tried so often and then kept, or the price would jump up and down each time somebody looks. */
	private static final int TRIES = 24;
	private static final Map<BlockState, Map<Item, Double>> DROPS = new HashMap<>();

	static void forget() { DROPS.clear(); }

	/** Asks for the chunks of the box. True once all of them are there. */
	public static boolean ready(ServerLevel level, Box box) {
		boolean all = true;
		for (int x = box.x0() >> 4; x <= box.x1() >> 4; x++) for (int z = box.z0() >> 4; z <= box.z1() >> 4; z++) if (level.getChunkSource().getChunkNow(x, z) == null) {
			level.getChunkSource().addTicketWithRadius(Workers.LOOKING, new ChunkPos(x, z), 0);
			all = false;
		}
		return all;
	}

	/** Only when {@link #ready}. A box can have a quarter of a million blocks, so every kind of block is asked only once what it is. */
	public static Survey count(ServerLevel level, Box box, UUID customer) {
		Map<BlockState, Seen> seen = new HashMap<>();
		int foreign = 0;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		BlockState last = null;
		Seen same = null;
		for (int x = box.x0(); x <= box.x1(); x++) for (int z = box.z0(); z <= box.z1(); z++) {
			boolean notMine = Rules.foreign(level, pos.set(x, box.y0(), z), customer);
			for (int y = box.y0(); y <= box.y1(); y++) {
				BlockState s = level.getBlockState(pos.set(x, y, z));
				if (s != last) {
					last = s;
					same = seen.get(s);
					if (same == null) seen.put(s, same = new Seen(s.isAir() || Rules.liquid(s) ? What.NOTHING : Rules.digs(level, pos, s) ? What.DIG : What.LEAVE, pos.immutable()));
				}
				if (!notMine) same.count++; else if (same.what != What.NOTHING) foreign++;
			}
		}
		int blocks = 0, left = 0;
		long ticks = 0;
		double effort = 0, worth = 0;
		Map<Item, Integer> kinds = new HashMap<>();
		for (Map.Entry<BlockState, Seen> e : seen.entrySet()) {
			BlockState s = e.getKey();
			int n = e.getValue().count;
			if (e.getValue().what == What.LEAVE) left += n;
			if (e.getValue().what != What.DIG || n == 0) continue;
			float hard = s.getDestroySpeed(level, e.getValue().at);
			blocks += n;
			effort += Wages.effort(hard) * n;
			ticks += (long) (Wages.digTicks(hard, Pace.NORMAL) + 1) * n;
			worth += value(level, e.getValue().at, s) * n;
			Item item = s.getBlock().asItem();
			if (item != Items.AIR) kinds.merge(item, n, Integer::sum);
		}
		List<Kind> most = new ArrayList<>();
		kinds.entrySet().stream().sorted(Map.Entry.<Item, Integer>comparingByValue(Comparator.reverseOrder()).thenComparing(e -> BuiltInRegistries.ITEM.getId(e.getKey()))).limit(5).forEach(e -> most.add(new Kind(e.getKey(), e.getValue())));
		return new Survey(blocks, effort, worth, ticks, List.copyOf(most), left, foreign);
	}

	/** What one of these brings at the bank, going by what usually falls out of it: the usual price or the one of the moment, whichever is higher. */
	private static double value(ServerLevel level, BlockPos pos, BlockState s) {
		double sum = 0;
		for (Map.Entry<Item, Double> e : DROPS.computeIfAbsent(s, k -> {
			Map<Item, Double> all = new HashMap<>();
			for (int i = 0; i < TRIES; i++) for (ItemStack d : Block.getDrops(s, level, pos, null, null, Rules.tool(s))) all.merge(d.getItem(), (double) d.getCount() / TRIES, Double::sum);
			return all;
		}).entrySet()) sum += Talk.worth(level.getServer(), e.getKey()) * e.getValue();
		return sum;
	}
}
