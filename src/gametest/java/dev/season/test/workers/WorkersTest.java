package dev.season.test.workers;

import dev.season.api.Clock;
import dev.season.api.Homes;
import dev.season.api.Money;
import dev.season.workers.Box;
import dev.season.workers.Crew;
import dev.season.workers.Glows;
import dev.season.workers.Goods;
import dev.season.workers.Haggle;
import dev.season.workers.Job;
import dev.season.workers.MarkingStick;
import dev.season.workers.Pace;
import dev.season.workers.Person;
import dev.season.workers.Plan;
import dev.season.workers.Rules;
import dev.season.workers.Survey;
import dev.season.workers.Talk;
import dev.season.workers.Talk.Kind;
import dev.season.workers.Talk.Wish;
import dev.season.workers.Trade;
import dev.season.workers.Worker;
import dev.season.workers.Workers;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Workers on a real server: digging, fetching, paying. The body walks on its own, so the tests wait for the end of the work and not for a number of ticks. */
public class WorkersTest {
	private static MinecraftServer server(GameTestHelper t) { return t.getLevel().getServer(); }

	/** A block of ground four high with room above it. */
	private static void ground(GameTestHelper t, Block of) { for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) for (int y = 0; y < 8; y++) t.setBlock(new BlockPos(x, y, z), y < 4 ? of : Blocks.AIR); }

	private static Box box(GameTestHelper t, BlockPos a, BlockPos b) { BlockPos p = t.absolutePos(a), q = t.absolutePos(b); return Box.of(p.getX(), p.getY(), p.getZ(), q.getX(), q.getY(), q.getZ()); }

	/** A player who stands on the ground, and without whom the workers have nothing to do. */
	private static ServerPlayer player(GameTestHelper t, BlockPos at) {
		ServerPlayer p = t.makeMockServerPlayerInLevel();
		p.setPos(Vec3.atBottomCenterOf(t.absolutePos(at)));
		p.getInventory().clearContent();
		return p;
	}

	private static Person worker(GameTestHelper t, Trade trade) { return Crew.join(server(t), GlobalPos.of(t.getLevel().dimension(), t.absolutePos(new BlockPos(1, 4, 1))), trade, t.getLevel().random); }
	private static Person now(GameTestHelper t, Person p) { return Crew.person(server(t), p.id()); }
	private static Container chest(GameTestHelper t, BlockPos at) { return (Container) t.getLevel().getBlockEntity(t.absolutePos(at)); }
	private static int count(Container c, Item item) { int n = 0; for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(item)) n += c.getItem(i).getCount(); return n; }
	private static int lying(GameTestHelper t, Item item) { return t.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(t.absolutePos(new BlockPos(4, 4, 4))).inflate(9), e -> e.getItem().is(item)).stream().mapToInt(e -> e.getItem().getCount()).sum(); }

	private static Job digging(GameTestHelper t, ServerPlayer p, Box box, BlockPos chest, long paid) {
		Survey s = Survey.count(t.getLevel(), box, p.getUUID());
		return new Job(p.getUUID(), paid, Pace.FAST, t.getLevel().dimension(), p.blockPosition(), Optional.ofNullable(chest).map(t::absolutePos), Optional.of(Job.Dig.start(box, s.effort(), s.blocks())), Optional.empty(), List.of());
	}

	private static void home(GameTestHelper t, ServerPlayer p, Person w) { Crew.remove(server(t), w.id()); server(t).getPlayerList().remove(p); }

	/** A place far outside, where no other test is in the way: stone, 12 x 12 and four high. Returns its lowest corner. It also shows that they work where no player is. */
	private static BlockPos far(GameTestHelper t, int n) {
		BlockPos at = t.absolutePos(BlockPos.ZERO).offset(0, 0, 3000 + n * 400);
		for (int x = 0; x < 12; x++) for (int z = 0; z < 12; z++) for (int y = 0; y < 8; y++) t.getLevel().setBlock(at.offset(x, y, z), (y < 4 ? Blocks.STONE : Blocks.AIR).defaultBlockState(), Block.UPDATE_ALL);
		return at;
	}
	private static Box box(BlockPos p, BlockPos q) { return Box.of(p.getX(), p.getY(), p.getZ(), q.getX(), q.getY(), q.getZ()); }
	private static int lying(GameTestHelper t, BlockPos middle, Item item) { return t.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(middle).inflate(16), e -> e.getItem().is(item)).stream().mapToInt(e -> e.getItem().getCount()).sum(); }
	private static Job digging(GameTestHelper t, ServerPlayer p, Box box, Optional<BlockPos> chest, long paid) {
		Survey s = Survey.count(t.getLevel(), box, p.getUUID());
		return new Job(p.getUUID(), paid, Pace.FAST, t.getLevel().dimension(), p.blockPosition(), chest, Optional.of(Job.Dig.start(box, s.effort(), s.blocks())), Optional.empty(), List.of());
	}

	/** Runs {@code then} once, as soon as the worker is there and has settled for a moment. */
	private static void whenThere(GameTestHelper t, Person w, java.util.function.Consumer<Worker> then) {
		boolean[] done = { false };
		t.onEachTick(() -> { Worker b = Crew.body(w.id()); if (!done[0] && b != null && b.tickCount > 4) { done[0] = true; then.accept(b); } });
	}

	/** Runs {@code then} once the job is over, and fails if that never happens. */
	private static void whenDone(GameTestHelper t, Person w, Runnable then) {
		boolean[] done = { false };
		t.onEachTick(() -> { if (!done[0] && now(t, w).job().isEmpty()) { done[0] = true; then.run(); } });
	}

	@GameTest(maxTicks = 3000) public void digsTheBoxIntoTheChestAndLeavesWhatItMust(GameTestHelper t) {
		ground(t, Blocks.STONE);
		BlockPos bedrock = new BlockPos(3, 1, 3), ore = new BlockPos(4, 2, 3), barrel = new BlockPos(5, 1, 5), chest = new BlockPos(1, 4, 6), spring = new BlockPos(2, 2, 4), inside = new BlockPos(4, 1, 4);
		t.setBlock(bedrock, Blocks.BEDROCK);
		t.setBlock(ore, Blocks.DIAMOND_ORE);
		t.setBlock(barrel, Blocks.BARREL);
		chest(t, barrel).setItem(0, new ItemStack(Items.DIAMOND, 3));
		t.setBlock(chest, Blocks.CHEST);
		// Water beside the box and water in it.
		t.setBlock(spring, Blocks.WATER);
		t.setBlock(inside, Blocks.WATER);
		ServerPlayer p = player(t, new BlockPos(6, 4, 1));
		Person w = worker(t, Trade.MINER);
		Box box = box(t, new BlockPos(3, 1, 3), new BlockPos(5, 3, 5));
		Crew.save(server(t), w.with(digging(t, p, box, chest, 500)));
		whenDone(t, w, () -> {
			for (BlockPos b : BlockPos.betweenClosed(new BlockPos(3, 1, 3), new BlockPos(5, 3, 5))) {
				if (b.equals(bedrock)) t.assertBlockPresent(Blocks.BEDROCK, b);
				else if (b.equals(ore)) t.assertBlockPresent(Blocks.DIAMOND_ORE, b);
				else if (b.equals(barrel)) t.assertBlockPresent(Blocks.BARREL, b);
				else t.assertTrue(t.getLevel().getBlockState(t.absolutePos(b)).isAir(), "dug and dry: " + b.toShortString());
			}
			t.assertTrue(count(chest(t, barrel), Items.DIAMOND) == 3, "the barrel keeps what is in it");
			t.assertBlockPresent(Blocks.COBBLESTONE, spring);
			// 27 places without bedrock, ore, barrel and water.
			t.assertTrue(count(chest(t, chest), Items.COBBLESTONE) == 23, "cobblestone in the chest: " + count(chest(t, chest), Items.COBBLESTONE));
			t.assertTrue(lying(t, Items.COBBLESTONE) == 0, "nothing lies around");
			t.assertTrue(Glows.of(server(t), p.getUUID()).stream().anyMatch(g -> g.pos().equals(t.absolutePos(ore))), "the ore glows for the customer");
			t.assertTrue(Money.balance(server(t), p.getUUID()) == Money.START, "all of it was done, so nothing is paid back");
			t.assertTrue(now(t, w).customer(p.getUUID()).deals() == 1, "a good customer");
			home(t, p, w);
			t.succeed();
		});
	}

	@GameTest(maxTicks = 3000) public void aFullChestLosesNothing(GameTestHelper t) {
		ground(t, Blocks.STONE);
		BlockPos chest = new BlockPos(1, 4, 6);
		t.setBlock(chest, Blocks.CHEST);
		Container c = chest(t, chest);
		for (int i = 0; i < c.getContainerSize(); i++) c.setItem(i, new ItemStack(Items.DIRT, 64));
		ServerPlayer p = player(t, new BlockPos(6, 4, 1));
		// Out of the way, or the player picks up what is dropped.
		p.setPos(p.position().add(0, 12, 0));
		p.setNoGravity(true);
		Person w = worker(t, Trade.NAVVY);
		Crew.save(server(t), w.with(digging(t, p, box(t, new BlockPos(3, 2, 3), new BlockPos(4, 3, 4)), chest, 100)));
		whenDone(t, w, () -> {
			t.assertTrue(count(c, Items.DIRT) == 27 * 64, "the chest is as it was");
			t.assertTrue(lying(t, Items.COBBLESTONE) == 8, "all eight blocks lie at the edge: " + lying(t, Items.COBBLESTONE));
			home(t, p, w);
			t.succeed();
		});
	}

	@GameTest public void nobodyDigsOnSomebodyElsesLand(GameTestHelper t) {
		ground(t, Blocks.STONE);
		UUID owner = UUID.randomUUID(), customer = UUID.randomUUID();
		Box box = box(t, new BlockPos(2, 1, 2), new BlockPos(5, 2, 2));
		// The land of the owner begins in the middle of the box.
		Homes.set(server(t), owner, GlobalPos.of(t.getLevel().dimension(), t.absolutePos(new BlockPos(4 + Homes.RADIUS, 4, 2))));
		try {
			Survey theirs = Survey.count(t.getLevel(), box, customer), own = Survey.count(t.getLevel(), box, owner);
			t.assertTrue(theirs.blocks() == 4 && theirs.foreign() == 4, "half of it is not touched: " + theirs.blocks() + " and " + theirs.foreign());
			t.assertTrue(own.blocks() == 8 && own.foreign() == 0, "the owner may dig everywhere at home");
			t.assertTrue(Rules.foreign(t.getLevel(), t.absolutePos(new BlockPos(4, 1, 2)), customer) && !Rules.foreign(t.getLevel(), t.absolutePos(new BlockPos(3, 1, 2)), customer), "the border");
		} finally { Homes.set(server(t), owner, null); }
		t.succeed();
	}

	/** Nobody has marked a chest, no player is near, and the land of somebody else begins in the middle of the box. */
	@GameTest(maxTicks = 3000) public void theDiggingEndsAtTheBorder(GameTestHelper t) {
		BlockPos at = far(t, 0);
		UUID owner = UUID.randomUUID();
		ServerPlayer p = player(t, new BlockPos(6, 4, 1));
		Homes.set(server(t), owner, GlobalPos.of(t.getLevel().dimension(), at.offset(6 + Homes.RADIUS, 4, 5)));
		Person w = worker(t, Trade.MASON);
		Crew.save(server(t), w.with(digging(t, p, box(at.offset(4, 2, 4), at.offset(7, 3, 5)), Optional.empty(), 200)));
		whenDone(t, w, () -> {
			for (BlockPos b : BlockPos.betweenClosed(at.offset(4, 2, 4), at.offset(7, 3, 5)))
				t.assertTrue(t.getLevel().getBlockState(b).is(b.getX() < at.getX() + 6 ? Blocks.AIR : Blocks.STONE), "the border: " + b.subtract(at).toShortString());
			t.assertTrue(lying(t, at.offset(6, 4, 6), Items.COBBLESTONE) == 8, "eight blocks lie at the edge: " + lying(t, at.offset(6, 4, 6), Items.COBBLESTONE));
			t.assertTrue(Money.balance(server(t), p.getUUID()) == Money.START, "the other half was never paid, so nothing comes back");
			Homes.set(server(t), owner, null);
			home(t, p, w);
			t.succeed();
		});
	}

	/** The chest is full and so is the ground: they wait and say it once, and go on when there is room. */
	@GameTest(maxTicks = 5000) public void nowhereToPutThingsMeansWaiting(GameTestHelper t) {
		BlockPos at = far(t, 1), chest = at.offset(1, 4, 6), middle = at.offset(5, 4, 5);
		t.getLevel().setBlock(chest, Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
		Container c = (Container) t.getLevel().getBlockEntity(chest);
		for (int i = 0; i < c.getContainerSize(); i++) c.setItem(i, new ItemStack(Items.DIRT, 64));
		ServerPlayer p = player(t, new BlockPos(6, 4, 1));
		Person w = worker(t, Trade.NAVVY);
		Crew.save(server(t), w.with(digging(t, p, box(at.offset(4, 2, 4), at.offset(5, 3, 5)), Optional.of(chest), 100)));
		long[] since = { 0 };
		int[] step = { 0, 0 };
		t.onEachTick(() -> {
			Job job = now(t, w).job().orElse(null);
			if (step[0] == 0 && job != null && job.dig().get().dug() > 0) {
				step[0] = 1;
				for (int i = 0; i < 260; i++) { ItemEntity e = new ItemEntity(t.getLevel(), middle.getX() - 2.5 + i % 6, middle.getY() + 0.1, middle.getZ() - 2.5 + i / 6 % 6, new ItemStack(Items.SAND, 64), 0, 0, 0); e.setUnlimitedLifetime(); t.getLevel().addFreshEntity(e); }
			} else if (step[0] == 1 && job != null && job.dig().get().full() > 0) { step[0] = 2; since[0] = job.dig().get().full(); }
			else if (step[0] == 2) {
				t.assertTrue(job != null && job.dig().get().full() == since[0], "they wait since the same moment, or they would tell it again and again");
				t.assertTrue(job.pack().stream().mapToInt(ItemStack::getCount).sum() == 8, "they hold on to all of it");
				if (++step[1] > 900) { step[0] = 3; c.clearContent(); }
			} else if (step[0] == 3 && job == null) {
				step[0] = 4;
				t.assertTrue(count(c, Items.COBBLESTONE) == 8 && lying(t, middle, Items.COBBLESTONE) == 0, "now it is in the chest, once: " + count(c, Items.COBBLESTONE));
				t.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(middle).inflate(20)).forEach(ItemEntity::discard);
				home(t, p, w);
				t.succeed();
			}
		});
	}

	/** Doors are two blocks and torches fall off the wall: one of each comes out, not none and not two. */
	@GameTest(maxTicks = 3000) public void whatBreaksOffIsPickedUp(GameTestHelper t) {
		ground(t, Blocks.STONE);
		BlockPos chest = new BlockPos(1, 4, 6);
		t.setBlock(chest, Blocks.CHEST);
		t.setBlock(new BlockPos(3, 4, 3), Blocks.OAK_DOOR.defaultBlockState());
		t.setBlock(new BlockPos(3, 5, 3), Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
		t.setBlock(new BlockPos(4, 4, 4), Blocks.TORCH);
		// Outside the box, on the side of a block that goes.
		t.setBlock(new BlockPos(3, 3, 5), Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.SOUTH));
		ServerPlayer p = player(t, new BlockPos(6, 4, 1));
		Person w = worker(t, Trade.MASON);
		Crew.save(server(t), w.with(digging(t, p, box(t, new BlockPos(3, 3, 3), new BlockPos(4, 5, 4)), chest, 100)));
		whenDone(t, w, () -> {
			Container c = chest(t, chest);
			t.assertTrue(count(c, Items.OAK_DOOR) == 1 && count(c, Items.TORCH) == 2 && count(c, Items.COBBLESTONE) == 4, count(c, Items.OAK_DOOR) + " doors, " + count(c, Items.TORCH) + " torches, " + count(c, Items.COBBLESTONE) + " cobblestone");
			t.assertTrue(lying(t, Items.OAK_DOOR) + lying(t, Items.TORCH) == 0, "nothing is left in the hole");
			home(t, p, w);
			t.succeed();
		});
	}

	/** The chunk goes away in the middle of the work, or the server restarts: the body is only a picture, the job goes on where it was. */
	@GameTest(maxTicks = 3000) public void withoutABodyTheWorkGoesOnAndNothingIsDugTwice(GameTestHelper t) {
		ground(t, Blocks.STONE);
		BlockPos chest = new BlockPos(1, 4, 6);
		t.setBlock(chest, Blocks.CHEST);
		ServerPlayer p = player(t, new BlockPos(6, 4, 1));
		Person w = worker(t, Trade.MINER);
		Crew.save(server(t), w.with(digging(t, p, box(t, new BlockPos(3, 1, 3), new BlockPos(4, 3, 4)), chest, 100)));
		int[] gone = { 0 };
		t.onEachTick(() -> { Job j = now(t, w) == null ? null : now(t, w).job().orElse(null); Worker b = Crew.body(w.id()); if (j != null && b != null && gone[0] < 2 && j.dig().get().dug() >= 3 + gone[0] * 4) { gone[0]++; b.discard(); } });
		whenDone(t, w, () -> {
			t.assertTrue(gone[0] == 2, "the test took the body away twice");
			t.assertTrue(count(chest(t, chest), Items.COBBLESTONE) == 12, "twelve blocks, twelve pieces: " + count(chest(t, chest), Items.COBBLESTONE));
			home(t, p, w);
			t.succeed();
		});
	}

	@GameTest(maxTicks = 3000) public void anAccidentPaysBackTheRestOnce(GameTestHelper t) {
		ground(t, Blocks.STONE);
		ServerPlayer p = player(t, new BlockPos(6, 4, 1));
		Person w = worker(t, Trade.MINER);
		Crew.save(server(t), w.with(digging(t, p, box(t, new BlockPos(3, 1, 3), new BlockPos(4, 3, 4)), (BlockPos) null, 120)));
		boolean[] done = { false };
		t.onEachTick(() -> {
			Job job = done[0] ? null : now(t, w).job().orElse(null);
			Worker body = Crew.body(w.id());
			if (job == null || body == null || job.dig().get().dug() < 4) return;
			done[0] = true;
			int dug = job.dig().get().dug();
			body.hurtServer(t.getLevel(), t.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
			body.hurtServer(t.getLevel(), t.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
			t.assertTrue(now(t, w).job().isEmpty() && now(t, w).lostUntil() > Clock.now(server(t)), "they are gone for some days and the job is over");
			long back = Money.balance(server(t), p.getUUID()) - Money.START;
			t.assertTrue(back == 120 * (12 - dug) / 12, "the money for the blocks that are left, once: " + back + " after " + dug);
			t.assertTrue(p.getInventory().countItem(Items.COBBLESTONE) == dug, "and what was on their back: " + p.getInventory().countItem(Items.COBBLESTONE) + " of " + dug);
			home(t, p, w);
			t.succeed();
		});
	}

	@GameTest(maxTicks = 600) public void onlyOneOfTwoCustomersGetsThem(GameTestHelper t) {
		ground(t, Blocks.STONE);
		ServerPlayer p = player(t, new BlockPos(3, 4, 1)), q = player(t, new BlockPos(1, 4, 3));
		Person w = worker(t, Trade.LUMBERJACK);
		Money.earn(server(t), p.getUUID(), 50_000, Money.Source.GIFT, "test");
		Money.earn(server(t), q.getUUID(), 50_000, Money.Source.GIFT, "test");
		long before = Money.balance(server(t), p.getUUID());
		Wish wish = new Wish(Kind.GOODS, 0, 10, Pace.NORMAL, -1, -1);
		whenThere(t, w, body -> {
			for (ServerPlayer x : List.of(p, q)) { x.setPos(body.position().add(1, 0, 0)); Talk.open(x, body); Talk.on(new Talk.Ask(w.id(), wish), x); }
			for (ServerPlayer x : List.of(p, q)) Talk.on(new Talk.Deal(w.id(), wish, 50_000), x);
			Job job = now(t, w).job().orElse(null);
			t.assertTrue(job != null && job.customer().equals(p.getUUID()) && Money.balance(server(t), p.getUUID()) == before - job.paid(), "the first one pays");
			t.assertTrue(Money.balance(server(t), q.getUUID()) == before, "the second one does not");
			Talk.on(new Talk.Do(w.id(), Talk.What.STOP), q);
			Talk.on(new Talk.Do(w.id(), Talk.What.TAKE), q);
			t.assertTrue(now(t, w).job().equals(Optional.of(job)), "and has no say in it");
			Talk.on(new Talk.Do(w.id(), Talk.What.TAKE), p);
			t.assertTrue(p.getInventory().countItem(Items.OAK_LOG) == 0, "nothing to take before they were away");
			server(t).getPlayerList().remove(q);
			home(t, p, w);
			t.succeed();
		});
	}

	/** Even somebody who has haggled down to nothing pays 1.8 times what the bank pays, and without money, from far away or with nonsense there is no deal. */
	@GameTest(maxTicks = 600) public void noDealBelowTheBankWithoutMoneyOrFromFarAway(GameTestHelper t) {
		ground(t, Blocks.STONE);
		ServerPlayer p = player(t, new BlockPos(3, 4, 1));
		Person w = worker(t, Trade.LUMBERJACK);
		UUID id = p.getUUID();
		Wish wish = new Wish(Kind.GOODS, 0, 10, Pace.SLOW, -1, -1);
		whenThere(t, w, body -> {
			Item log = Rules.item(Goods.ALL.getFirst());
			Crew.save(server(t), now(t, w).with(id, new Person.Customer(50, Optional.of(new Haggle(1, 1, 5, false, dev.season.workers.Mood.CALM, Clock.now(server(t)))), 0)));
			p.setPos(body.position().add(1, 0, 0));
			Talk.open(p, body);
			Talk.on(new Talk.Deal(w.id(), wish, Long.MAX_VALUE), p);
			t.assertTrue(now(t, w).job().isEmpty() && Money.balance(server(t), id) == Money.START, "too poor for it");
			Money.earn(server(t), id, 1_000_000, Money.Source.GIFT, "test");
			long rich = Money.balance(server(t), id);
			Vec3 here = p.position();
			p.setPos(here.add(0, 40, 0));
			Talk.on(new Talk.Deal(w.id(), wish, Long.MAX_VALUE), p);
			p.setPos(here);
			Talk.on(new Talk.Deal(w.id(), wish, Long.MAX_VALUE), p);
			t.assertTrue(now(t, w).job().isEmpty() && Money.balance(server(t), id) == rich, "the talk was over when they were far away");
			Talk.open(p, body);
			Talk.on(new Talk.Deal(UUID.randomUUID(), wish, Long.MAX_VALUE), p);
			t.assertTrue(Money.balance(server(t), id) == rich, "nobody by that name");
			Talk.on(new Talk.Deal(w.id(), new Wish(Kind.GOODS, -7, 999_999, Pace.SLOW, Integer.MIN_VALUE, Integer.MAX_VALUE), Long.MAX_VALUE), p);
			Job job = now(t, w).job().orElseThrow();
			double bank = Math.max(dev.season.api.Prices.base(log), dev.season.api.Prices.now(server(t), log));
			t.assertTrue(job.errand().get().count() == 640, "ten stacks are the most: " + job.errand().get().count());
			t.assertTrue(job.paid() >= 640 * bank * 1.8 - 1e-6 && job.paid() == rich - Money.balance(server(t), id), "paid " + job.paid() + ", the bank pays " + bank + " for one");
			home(t, p, w);
			t.succeed();
		});
	}

	/** Through the messages of the menu: pushing goes well for a while, then they are done with this player and with nobody else. */
	@GameTest(maxTicks = 600) public void pushingTooFarEndsTheTalk(GameTestHelper t) {
		ground(t, Blocks.STONE);
		ServerPlayer p = player(t, new BlockPos(3, 4, 1));
		Person w = worker(t, Trade.GARDENER);
		Money.earn(server(t), p.getUUID(), 100_000, Money.Source.GIFT, "test");
		long before = Money.balance(server(t), p.getUUID());
		Wish wish = new Wish(Kind.GOODS, 0, 10, Pace.NORMAL, -1, -1);
		whenThere(t, w, body -> {
			p.setPos(body.position().add(1, 0, 0));
			Talk.open(p, body);
			Talk.on(new Talk.Ask(w.id(), wish), p);
			int pushes = 0;
			while (!now(t, w).refuses(p.getUUID(), Clock.now(server(t))) && pushes < 20) { Talk.on(new Talk.Push(w.id(), Haggle.Move.LESS, wish), p); pushes++; }
			t.assertTrue(pushes >= 5 && pushes <= 8, "three to six times they listen, then it gets dearer, then it is over: " + pushes);
			Talk.on(new Talk.Deal(w.id(), wish, Long.MAX_VALUE), p);
			t.assertTrue(now(t, w).job().isEmpty() && Money.balance(server(t), p.getUUID()) == before, "no work for this player");
			t.assertTrue(now(t, w).refuses(p.getUUID(), Clock.now(server(t)) + 2 * Clock.DAY - 1) && !now(t, w).refuses(p.getUUID(), Clock.now(server(t)) + 2 * Clock.DAY), "for two game days");
			t.assertTrue(!now(t, w).refuses(UUID.randomUUID(), Clock.now(server(t))), "others are welcome");
			home(t, p, w);
			t.succeed();
		});
	}

	/** They wait with a full sack; the customer marks a chest with the stick, and they bring it there. */
	@GameTest(maxTicks = 2000) public void whoWaitsBringsItToANewChest(GameTestHelper t) {
		ground(t, Blocks.STONE);
		BlockPos chest = new BlockPos(5, 4, 5);
		t.setBlock(chest, Blocks.CHEST);
		ServerPlayer p = player(t, new BlockPos(6, 4, 1));
		Person w = worker(t, Trade.SHEPHERD);
		Crew.save(server(t), w.with(new Job(p.getUUID(), 300, Pace.NORMAL, t.getLevel().dimension(), t.absolutePos(new BlockPos(2, 4, 2)), Optional.empty(), Optional.empty(),
			Optional.of(new Job.Errand("white_wool", 70, 0, 1, true, Clock.now(server(t)) + 1, true)), List.of(new ItemStack(Items.WHITE_WOOL, 64), new ItemStack(Items.WHITE_WOOL, 6)))));
		p.setItemInHand(InteractionHand.MAIN_HAND, MarkingStick.of(w));
		BlockPos at = t.absolutePos(chest);
		UseBlockCallback.EVENT.invoker().interact(p, t.getLevel(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
		t.assertTrue(now(t, w).job().flatMap(Job::chest).equals(Optional.of(at)) && MarkingStick.plan(p.getMainHandItem()).chest().equals(Optional.of(at)), "the chest is marked, for this job too");
		whenDone(t, w, () -> {
			t.assertTrue(count(chest(t, chest), Items.WHITE_WOOL) == 70, "all of it, once: " + count(chest(t, chest), Items.WHITE_WOOL));
			t.assertTrue(p.getInventory().countItem(Items.WHITE_WOOL) == 0 && lying(t, Items.WHITE_WOOL) == 0, "and nowhere else");
			home(t, p, w);
			t.succeed();
		});
	}

	@GameTest public void packingLosesAndDoublesNothing(GameTestHelper t) {
		List<ItemStack> pack = List.of();
		int[] in = { 0, 0 };
		for (int i = 1; i < 60; i++) { int n = i * 7 % 65; pack = Job.packed(pack, List.of(new ItemStack(i % 2 == 0 ? Items.COBBLESTONE : Items.SNOWBALL, Math.max(1, n)), ItemStack.EMPTY)); in[i % 2] += Math.max(1, n); }
		t.assertTrue(pack.stream().filter(s -> s.is(Items.COBBLESTONE)).mapToInt(ItemStack::getCount).sum() == in[0] && pack.stream().filter(s -> s.is(Items.SNOWBALL)).mapToInt(ItemStack::getCount).sum() == in[1], "as much as was put in");
		t.assertTrue(pack.stream().allMatch(s -> !s.isEmpty() && s.getCount() <= s.getMaxStackSize()), "no stack is larger than a slot, or it could not be saved");
		t.succeed();
	}

	/** Leaves and gravel drop different things by luck. The price of the same hole must not. */
	@GameTest public void theSameHoleHasTheSamePrice(GameTestHelper t) {
		ground(t, Blocks.GRAVEL);
		Box box = box(t, new BlockPos(1, 0, 1), new BlockPos(6, 3, 6));
		Survey first = Survey.count(t.getLevel(), box, UUID.randomUUID());
		for (int i = 0; i < 10; i++) t.assertTrue(Survey.count(t.getLevel(), box, UUID.randomUUID()).equals(first), "counted again and it is the same");
		t.assertTrue(first.blocks() == 144 && first.left() == 0 && first.foreign() == 0, "blocks: " + first.blocks());
		t.succeed();
	}

	@GameTest(maxTicks = 1200) public void aDealTakesTheMoneyAndStoppingGivesItBack(GameTestHelper t) {
		ground(t, Blocks.STONE);
		ServerPlayer p = player(t, new BlockPos(3, 4, 1));
		Person w = worker(t, Trade.MASON);
		Money.earn(server(t), p.getUUID(), 5000, Money.Source.GIFT, "test");
		long before = Money.balance(server(t), p.getUUID());
		ItemStack stick = MarkingStick.of(w);
		stick.set(Workers.PLAN, MarkingStick.plan(stick).corner(t.getLevel().dimension(), t.absolutePos(new BlockPos(3, 1, 3))).corner(t.getLevel().dimension(), t.absolutePos(new BlockPos(5, 3, 5))));
		p.setItemInHand(InteractionHand.MAIN_HAND, stick);
		Wish wish = new Wish(Kind.DIG, 0, 1, Pace.NORMAL, -1, -1);
		int[] step = { 0, 0 };
		t.onEachTick(() -> {
			Worker body = Crew.body(w.id());
			if (body == null || ++step[1] < 5) return;
			if (step[0] == 0) { p.setPos(body.position().add(1, 0, 0)); Talk.open(p, body); Talk.on(new Talk.Ask(w.id(), wish), p); step[0] = 1; step[1] = 0; }
			else if (step[0] == 1) {
				Talk.on(new Talk.Deal(w.id(), wish, 1), p);
				t.assertTrue(now(t, w).job().isEmpty() && Money.balance(server(t), p.getUUID()) == before, "dearer than what the player saw: no deal, no money");
				Talk.on(new Talk.Deal(w.id(), wish, 5000), p);
				Job job = now(t, w).job().orElse(null);
				t.assertTrue(job != null && job.dig().isPresent(), "the deal is made");
				t.assertTrue(job.paid() > 0 && Money.balance(server(t), p.getUUID()) == before - job.paid(), "paid once");
				Talk.on(new Talk.Deal(w.id(), wish, 5000), p);
				t.assertTrue(Money.balance(server(t), p.getUUID()) == before - job.paid(), "a second click does not pay again");
				Talk.on(new Talk.Do(w.id(), Talk.What.STOP), p);
				t.assertTrue(now(t, w).job().isEmpty() && Money.balance(server(t), p.getUUID()) == before, "nothing was dug, so everything comes back");
				Talk.on(new Talk.Do(w.id(), Talk.What.STOP), p);
				t.assertTrue(Money.balance(server(t), p.getUUID()) == before, "and only once");
				step[0] = 2;
				home(t, p, w);
				t.succeed();
			}
		});
	}

	@GameTest(maxTicks = 3000) public void anOrderArrivesOnceAndTheRestWaits(GameTestHelper t) {
		ground(t, Blocks.STONE);
		BlockPos chest = new BlockPos(4, 4, 4);
		t.setBlock(chest, Blocks.CHEST);
		Container c = chest(t, chest);
		// Room for one stack of three.
		for (int i = 1; i < c.getContainerSize(); i++) c.setItem(i, new ItemStack(Items.DIRT, 64));
		ServerPlayer p = player(t, new BlockPos(6, 4, 4));
		Person w = worker(t, Trade.LUMBERJACK);
		long time = Clock.now(server(t));
		Crew.save(server(t), w.with(new Job(p.getUUID(), 300, Pace.NORMAL, t.getLevel().dimension(), t.absolutePos(new BlockPos(4, 4, 5)), Optional.of(t.absolutePos(chest)), Optional.empty(),
			Optional.of(new Job.Errand("oak_log", 192, time, time + 5, false, 0, false)), List.of())));
		boolean[] done = { false };
		t.onEachTick(() -> {
			if (done[0]) return;
			Job job = now(t, w).job().orElse(null);
			if (job != null && job.errand().get().waiting() == 0) return;
			done[0] = true;
			t.assertTrue(job != null, "the rest is not forgotten");
			int packed = job.pack().stream().mapToInt(ItemStack::getCount).sum();
			t.assertTrue(count(c, Items.OAK_LOG) == 64 && packed == 128, "one stack in the chest, two on the back: " + count(c, Items.OAK_LOG) + " and " + packed);
			Worker body = Crew.body(w.id());
			p.setPos(body.position().add(1, 0, 0));
			Talk.open(p, body);
			Talk.on(new Talk.Do(w.id(), Talk.What.TAKE), p);
			Talk.on(new Talk.Do(w.id(), Talk.What.TAKE), p);
			t.assertTrue(p.getInventory().countItem(Items.OAK_LOG) == 128, "the player has the rest, once: " + p.getInventory().countItem(Items.OAK_LOG));
			t.assertTrue(now(t, w).job().isEmpty(), "the order is finished");
			home(t, p, w);
			t.succeed();
		});
	}

	/** Somebody as they would be after a crash at this moment: as they are on the disk, or null if they are not there or are just being written. */
	private static Person onDisk(GameTestHelper t, Person w) {
		try {
			Tag saved = NbtIo.readCompressed(server(t).getWorldPath(LevelResource.ROOT).resolve("data/season_workers_people.dat"), NbtAccounter.unlimitedHeap()).getCompoundOrEmpty("data").get(w.id().toString());
			return saved == null ? null : Person.CODEC.parse(t.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE), saved).getOrThrow();
		} catch (IOException e) { return null; }
	}

	/** The chest is on the disk a few seconds after it was filled. If the empty hands of the worker were not, they would bring everything again after a crash. */
	@GameTest(maxTicks = 3000) public void aDeliveryIsWrittenAtOnce(GameTestHelper t) {
		ground(t, Blocks.STONE);
		BlockPos chest = new BlockPos(4, 4, 4);
		t.setBlock(chest, Blocks.CHEST);
		ServerPlayer p = player(t, new BlockPos(6, 4, 4));
		Person w = worker(t, Trade.LUMBERJACK);
		Crew.save(server(t), w.with(new Job(p.getUUID(), 300, Pace.NORMAL, t.getLevel().dimension(), t.absolutePos(new BlockPos(4, 4, 5)), Optional.of(t.absolutePos(chest)), Optional.empty(),
			Optional.of(new Job.Errand("oak_log", 192, 0, 1, true, 0, false)), List.of(new ItemStack(Items.OAK_LOG, 64), new ItemStack(Items.OAK_LOG, 64), new ItemStack(Items.OAK_LOG, 64)))));
		int[] waited = { 0 };
		t.onEachTick(() -> {
			if (waited[0] < 0 || now(t, w).job().isPresent()) return;
			Person saved = onDisk(t, w);
			if (saved == null || saved.job().isPresent()) { t.assertTrue(++waited[0] < 100, "after a crash they would still have the goods that are in the chest"); return; }
			waited[0] = -1;
			t.assertTrue(count(chest(t, chest), Items.OAK_LOG) == 192, "in the chest: " + count(chest(t, chest), Items.OAK_LOG));
			home(t, p, w);
			t.succeed();
		});
	}

	/** The hole is on the disk soon, too. So must be what came out of it. */
	@GameTest(maxTicks = 3000) public void whatIsDugIsWrittenSoon(GameTestHelper t) {
		ground(t, Blocks.STONE);
		ServerPlayer p = player(t, new BlockPos(0, 4, 0));
		Person w = worker(t, Trade.MINER);
		Box box = box(t, new BlockPos(2, 1, 2), new BlockPos(6, 3, 6));
		Survey s = Survey.count(t.getLevel(), box, p.getUUID());
		Crew.save(server(t), w.with(new Job(p.getUUID(), 100, Pace.SLOW, t.getLevel().dimension(), p.blockPosition(), Optional.empty(), Optional.of(Job.Dig.start(box, s.effort(), s.blocks())), Optional.empty(), List.of())));
		int[] waited = { 0 };
		t.onEachTick(() -> {
			if (waited[0] < 0) return;
			Job job = now(t, w).job().orElse(null);
			t.assertTrue(job != null, "the hole is too small for this test");
			if (job.dig().get().dug() == 0) return;
			Person saved = onDisk(t, w);
			Job then = saved == null ? null : saved.job().orElse(null);
			if (then == null || then.dig().get().dug() == 0) { t.assertTrue(++waited[0] < 660, "after a crash everything would be lost: " + job.dig().get().dug() + " blocks"); return; }
			waited[0] = -1;
			t.assertTrue(then.pack().stream().mapToInt(ItemStack::getCount).sum() == then.dig().get().dug(), "the pack is from the same moment: " + then.pack());
			home(t, p, w);
			t.succeed();
		});
	}

	@GameTest(maxTicks = 600) public void hittingOffendsAndBringsNothing(GameTestHelper t) {
		ground(t, Blocks.STONE);
		ServerPlayer p = player(t, new BlockPos(3, 4, 3));
		Person w = worker(t, Trade.SHEPHERD);
		boolean[] done = { false };
		t.onEachTick(() -> {
			Worker body = Crew.body(w.id());
			if (done[0] || body == null || body.tickCount < 2) return;
			done[0] = true;
			float health = body.getHealth();
			body.hurtServer(t.getLevel(), t.getLevel().damageSources().playerAttack(p), 1000);
			t.assertTrue(body.isAlive() && body.getHealth() == health, "nothing hurts them");
			t.assertTrue(now(t, w).refuses(p.getUUID(), Clock.now(server(t))), "but they do not talk to this player for a while");
			t.assertTrue(!now(t, w).refuses(UUID.randomUUID(), Clock.now(server(t))), "to others they do");
			t.assertTrue(lying(t, Items.SHEARS) == 0, "and they drop nothing");
			home(t, p, w);
			t.succeed();
		});
	}

	@GameTest public void everythingOnTheListIsRealAndNoTreasure(GameTestHelper t) {
		for (Goods g : Goods.ALL) {
			Item item = Rules.item(g);
			t.assertTrue(item != Items.AIR, "no such thing: " + g.id());
			t.assertTrue(!Rules.treasure(Block.byItem(item).defaultBlockState()), "treasure: " + g.id());
		}
		t.succeed();
	}

	/** A restart must not lose a job, what they carry, or a stick with its marks. */
	@GameTest public void everythingIsSaved(GameTestHelper t) {
		ServerLevel level = t.getLevel();
		RegistryOps<Tag> ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		Person w = worker(t, Trade.MINER);
		UUID player = UUID.randomUUID();
		Job job = new Job(player, 321, Pace.FAST, level.dimension(), BlockPos.ZERO, Optional.of(new BlockPos(1, 2, 3)), Optional.of(Job.Dig.start(Box.of(0, 0, 0, 4, 4, 4), 77.5, 125).dug(3).ores(2)), Optional.empty(), List.of(new ItemStack(Items.COBBLESTONE, 40)));
		Person full = w.with(player, new Person.Customer(3, Optional.of(Haggle.fresh(4, 800, 3, 9)), 0)).with(job);
		Tag saved = Person.CODEC.encodeStart(ops, full).getOrThrow();
		Person back = Person.CODEC.parse(ops, saved).getOrThrow();
		t.assertTrue(Person.CODEC.encodeStart(ops, back).getOrThrow().equals(saved), "the same after saving twice");
		t.assertTrue(back.job().get().paid() == 321 && back.job().get().dig().equals(job.dig()) && back.job().get().pack().getFirst().getCount() == 40 && back.customer(player).equals(full.customer(player)), "nothing is missing");
		Plan plan = Plan.EMPTY.of(w.id(), w.name()).chest(level.dimension(), new BlockPos(5, 6, 7)).corner(level.dimension(), BlockPos.ZERO).corner(level.dimension(), new BlockPos(3, 3, 3)).tall(1, 9);
		t.assertTrue(Plan.CODEC.parse(ops, Plan.CODEC.encodeStart(ops, plan).getOrThrow()).getOrThrow().equals(plan), "the marks on the stick");
		Crew.remove(server(t), w.id());
		t.succeed();
	}

	@GameTest public void aVillageGetsDifferentPeople(GameTestHelper t) {
		ground(t, Blocks.DIRT_PATH);
		List<Person> all = Crew.people(t.getLevel(), t.absolutePos(new BlockPos(4, 4, 4)), 3);
		t.assertTrue(!all.isEmpty() && all.size() <= 3, "people: " + all.size());
		t.assertTrue(all.stream().map(Person::trade).distinct().count() == all.size() && all.stream().map(Person::name).distinct().count() == all.size(), "nobody twice");
		all.forEach(p -> Crew.remove(server(t), p.id()));
		t.succeed();
	}
}
