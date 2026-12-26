package dev.season.test.show;

import dev.season.api.Money;
import dev.season.workers.Box;
import dev.season.workers.Crew;
import dev.season.workers.Glows;
import dev.season.workers.Job;
import dev.season.workers.MarkingStick;
import dev.season.workers.Pace;
import dev.season.workers.Person;
import dev.season.workers.Plan;
import dev.season.workers.Rules;
import dev.season.workers.Survey;
import dev.season.workers.Trade;
import dev.season.workers.Worker;
import dev.season.workers.Workers;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Everything about the workers that needs no camera: who they are, the marked box, and a hole that is half done. */
final class FolkWork {
	private FolkWork() {}

	static UUID id(String name) { return UUID.nameUUIDFromBytes(name.getBytes()); }
	static Worker body(String name) { return Crew.body(id(name)); }

	/** @param deals how often the player has hired them before */
	static Person person(MinecraftServer s, String name, Trade trade, int patience, BlockPos home, UUID player, int deals) {
		Person p = new Person(id(name), name, trade, patience, 700, GlobalPos.of(Level.OVERWORLD, home), player == null ? Map.of() : Map.of(player, new Person.Customer(deals, Optional.empty(), 0)), Optional.empty(), 0);
		Crew.save(s, p);
		return p;
	}

	static ItemStack stick(String name, BlockPos a, BlockPos b, BlockPos chest) {
		Plan plan = Plan.EMPTY.of(id(name), name).corner(Level.OVERWORLD, a).corner(Level.OVERWORLD, b);
		if (chest != null) plan = plan.chest(Level.OVERWORLD, chest);
		ItemStack s = new ItemStack(Workers.STICK);
		s.set(Workers.PLAN, plan);
		return s;
	}

	/** Takes the box out as far as this many layers and a part of the next one, the way a worker does, and hands the rest to one. Ores beside the hole glow for the customer, as they would. */
	static void halfDone(ServerLevel l, String name, Box b, int layers, double part, UUID customer, BlockPos chest) {
		Survey all = Survey.count(l, b, customer);
		long layer = (long) b.w() * b.d(), until = layer * layers + (long) (layer * part);
		int dug = 0;
		for (long n = 0; n < until; n++) {
			int[] c = b.cell(n);
			BlockPos p = new BlockPos(c[0], c[1], c[2]);
			if (!l.getBlockState(p).isAir()) dug++;
			l.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
		}
		for (BlockPos p : BlockPos.betweenClosed(new BlockPos(b.x0() - 1, b.y0(), b.z0() - 1), new BlockPos(b.x1() + 1, b.y1(), b.z1() + 1))) {
			if (!Rules.treasure(l.getBlockState(p))) continue;
			for (var side : net.minecraft.core.Direction.values()) { BlockPos q = p.relative(side); if (b.has(q.getX(), q.getY(), q.getZ()) && l.getBlockState(q).isAir()) { FolkBase.call(Glows.class, null, "add", l, customer, p.immutable()); break; } }
		}
		Job.Dig d = new Job.Dig(b, until, 0, dug, all.effort(), all.effort() * dug / Math.max(1, all.blocks()), all.blocks(), dug, 0, 0, false);
		Person p = Crew.person(l.getServer(), id(name));
		Crew.save(l.getServer(), p.with(new Job(customer, 300, Pace.NORMAL, Level.OVERWORLD, chest, Optional.of(chest), Optional.of(d), Optional.empty(), List.of())));
	}

	/** Their back is full, so they walk to the chest. */
	static void full(MinecraftServer s, String name) {
		Person p = Crew.person(s, id(name));
		Job j = p.job().orElseThrow();
		List<ItemStack> pack = new ArrayList<>();
		for (Item i : List.of(Items.COBBLESTONE, Items.COBBLESTONE, Items.COBBLESTONE, Items.COBBLESTONE, Items.COBBLESTONE, Items.COBBLESTONE, Items.COBBLESTONE, Items.DIRT, Items.DIRT, Items.DIRT, Items.DIRT, Items.ANDESITE, Items.ANDESITE, Items.DIORITE, Items.GRANITE, Items.GRANITE, Items.OAK_LOG, Items.GRAVEL, Items.FLINT)) pack.add(new ItemStack(i, 64));
		Crew.save(s, p.with(j.pack(pack)));
	}

	/** Ores in the walls of a hole that is not dug yet: where there is stone or earth right beside the box. Nothing is put where one would see it before. */
	static void ores(ServerLevel l, Box b, java.util.Random r, int lumps) {
		Block[] kinds = { Blocks.COAL_ORE, Blocks.IRON_ORE, Blocks.COPPER_ORE, Blocks.IRON_ORE, Blocks.GOLD_ORE, Blocks.COAL_ORE, Blocks.DIAMOND_ORE };
		List<BlockPos> wall = new ArrayList<>();
		for (BlockPos p : BlockPos.betweenClosed(new BlockPos(b.x0() - 1, b.y0() + 1, b.z0() - 1), new BlockPos(b.x1() + 1, b.y1() - 2, b.z1() + 1))) {
			boolean x = p.getX() < b.x0() || p.getX() > b.x1(), z = p.getZ() < b.z0() || p.getZ() > b.z1();
			if (x != z && l.getBlockState(p).isSolidRender() && l.getBlockState(p.above(3)).isSolidRender()) wall.add(p.immutable());
		}
		for (int i = 0; i < lumps && !wall.isEmpty(); i++) {
			BlockPos p = wall.get(r.nextInt(wall.size()));
			for (int k = 0, n = 2 + r.nextInt(3); k < n; k++) { if (wall.contains(p)) l.setBlock(p, kinds[i % kinds.length].defaultBlockState(), Block.UPDATE_CLIENTS); p = p.offset(b.x1() - b.x0() > 0 && (p.getZ() < b.z0() || p.getZ() > b.z1()) ? r.nextInt(3) - 1 : 0, r.nextInt(2), p.getX() < b.x0() || p.getX() > b.x1() ? r.nextInt(3) - 1 : 0); }
		}
		// What is right behind the earth of a hill is stone, not more earth.
		for (BlockPos p : wall) { BlockState s = l.getBlockState(p); if (s.is(Blocks.DIRT) && l.getBlockState(p.above(4)).isSolidRender()) l.setBlock(p, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS); }
	}

	static void rich(MinecraftServer s, UUID who, long money) { long now = Money.balance(s, who); if (now < money) Money.earn(s, who, money - now, Money.Source.BANK, "Sold 3 x 64 Iron Ingot"); }
}
