package dev.season.test.workers;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Give;
import dev.season.api.Homes;
import dev.season.api.Money;
import dev.season.workers.Box;
import dev.season.workers.Crew;
import dev.season.workers.Glows;
import dev.season.workers.Goods;
import dev.season.workers.Guest;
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
import java.util.WeakHashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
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
import net.minecraft.nbt.TagParser;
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
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Workers on a real server: living in the village, digging, getting goods, paying. The body walks on its own, so the tests wait for the end of the work and not for a number of ticks. */
public class WorkersTest {
	private static MinecraftServer server(GameTestHelper t) { return t.getLevel().getServer(); }

	/** What a test looks at every tick. Minecraft's own list breaks when something is added to it while it runs, so it gets one entry, made at the start of the test. */
	private static final Map<GameTestHelper, List<Runnable>> EACH = new WeakHashMap<>();
	private static List<Runnable> ticker(GameTestHelper t) {
		return EACH.computeIfAbsent(t, k -> { List<Runnable> all = new ArrayList<>(); t.onEachTick(() -> List.copyOf(all).forEach(Runnable::run)); return all; });
	}
	private static void each(GameTestHelper t, Runnable what) { ticker(t).add(what); }
	private static void later(GameTestHelper t, int ticks, Runnable what) { int[] n = { ticks }; each(t, () -> { if (--n[0] == 0) what.run(); }); }

	/** A block of ground four high with room above it. */
	private static void ground(GameTestHelper t, Block of) { ticker(t); for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) for (int y = 0; y < 8; y++) t.setBlock(new BlockPos(x, y, z), y < 4 ? of : Blocks.AIR); }

	private static Box box(GameTestHelper t, BlockPos a, BlockPos b) { BlockPos p = t.absolutePos(a), q = t.absolutePos(b); return Box.of(p.getX(), p.getY(), p.getZ(), q.getX(), q.getY(), q.getZ()); }

	/** A player who stands on the ground, and without whom the workers have nothing to do. */
	private static ServerPlayer player(GameTestHelper t, BlockPos at) {
		ticker(t);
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
		each(t, () -> { Worker b = Crew.body(w.id()); if (!done[0] && b != null && b.tickCount > 4) { done[0] = true; then.accept(b); } });
	}

	/** Runs {@code then} once the job is over, and fails if that never happens. */
	private static void whenDone(GameTestHelper t, Person w, Runnable then) {
		boolean[] done = { false };
		each(t, () -> { if (!done[0] && now(t, w).job().isEmpty()) { done[0] = true; then.run(); } });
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
		each(t, () -> {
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
		each(t, () -> { Job j = now(t, w) == null ? null : now(t, w).job().orElse(null); Worker b = Crew.body(w.id()); if (j != null && b != null && gone[0] < 2 && j.dig().get().dug() >= 3 + gone[0] * 4) { gone[0]++; b.discard(); } });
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
		each(t, () -> {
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
			t.assertTrue(now(t, w).job().equals(Optional.of(job)), "and has no say in it");
			Talk.on(new Talk.Do(w.id(), Talk.What.STOP), p);
			t.assertTrue(now(t, w).job().equals(Optional.of(job)), "only holes can be stopped");
			t.assertTrue(p.getInventory().countItem(Items.OAK_LOG) == 0 && Give.waiting(server(t), p.getUUID()) == 0, "nothing comes before its time");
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

	/** The customer marks a chest with the stick while the digging goes on, and everything goes there. */
	@GameTest(maxTicks = 3000) public void aNewChestIsUsedForARunningHole(GameTestHelper t) {
		ground(t, Blocks.STONE);
		BlockPos chest = new BlockPos(1, 4, 6);
		t.setBlock(chest, Blocks.CHEST);
		ServerPlayer p = player(t, new BlockPos(6, 4, 1));
		Person w = worker(t, Trade.SHEPHERD);
		Crew.save(server(t), w.with(digging(t, p, box(t, new BlockPos(3, 2, 3), new BlockPos(4, 3, 4)), (BlockPos) null, 100)));
		p.setItemInHand(InteractionHand.MAIN_HAND, MarkingStick.of(w));
		BlockPos at = t.absolutePos(chest);
		UseBlockCallback.EVENT.invoker().interact(p, t.getLevel(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
		t.assertTrue(now(t, w).job().flatMap(Job::chest).equals(Optional.of(at)) && MarkingStick.plan(p.getMainHandItem()).chest().equals(Optional.of(at)), "the chest is marked, for this job too");
		whenDone(t, w, () -> {
			t.assertTrue(count(chest(t, chest), Items.COBBLESTONE) == 8 && lying(t, Items.COBBLESTONE) == 0, "all of it, once: " + count(chest(t, chest), Items.COBBLESTONE));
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
		each(t, () -> {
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

	/** Goods that are ready after so many ticks. */
	private static Job goods(GameTestHelper t, UUID customer, String item, int count, long ticks) {
		long time = Clock.now(server(t));
		return new Job(customer, 300, Pace.NORMAL, t.getLevel().dimension(), t.absolutePos(new BlockPos(1, 4, 1)), Optional.empty(), Optional.empty(), Optional.of(new Job.Errand(item, count, time, time + ticks, false)), List.of());
	}

	private static double fromHome(GameTestHelper t, Worker b) { return b.position().distanceTo(Vec3.atBottomCenterOf(t.absolutePos(new BlockPos(1, 4, 1)))); }

	/** Runs {@code then} once, as soon as the worker is there and has walked home. */
	private static void whenHome(GameTestHelper t, Person w, java.util.function.Consumer<Worker> then) {
		boolean[] done = { false };
		each(t, () -> { Worker b = Crew.body(w.id()); if (!done[0] && b != null && b.tickCount > 4 && fromHome(t, b) < 3) { done[0] = true; then.accept(b); } });
	}

	/** Looks every tick for so long whether it is still the same body, never far from home, and then goes on. */
	private static void stays(GameTestHelper t, Person w, Worker body, int ticks, Runnable then) {
		int[] n = { 0 };
		each(t, () -> {
			if (n[0] < 0) return;
			t.assertTrue(Crew.body(w.id()) == body && !body.isRemoved(), "they are still there after " + n[0] + " ticks");
			t.assertTrue(fromHome(t, body) < 14, "and near their place: " + fromHome(t, body));
			if (++n[0] > ticks) { n[0] = -1; then.run(); }
		});
	}

	/** A talk, a goodbye, a blow, a refusal: nobody walks off and vanishes any more. */
	@GameTest(maxTicks = 2400) public void afterATalkTheyAreStillThere(GameTestHelper t) {
		ground(t, Blocks.STONE);
		ServerPlayer p = player(t, new BlockPos(3, 4, 3));
		Person w = worker(t, Trade.GARDENER);
		Wish wish = new Wish(Kind.GOODS, 0, 10, Pace.NORMAL, -1, -1);
		whenHome(t, w, body -> {
			p.setPos(body.position().add(1, 0, 0));
			Talk.open(p, body);
			Talk.on(new Talk.Do(w.id(), Talk.What.BYE), p);
			stays(t, w, body, 300, () -> {
				p.setPos(body.position().add(1, 0, 0));
				Talk.open(p, body);
				Talk.on(new Talk.Ask(w.id(), wish), p);
				for (int i = 0; i < 20 && !now(t, w).refuses(p.getUUID(), Clock.now(server(t))); i++) Talk.on(new Talk.Push(w.id(), Haggle.Move.LESS, wish), p);
				t.assertTrue(now(t, w).refuses(p.getUUID(), Clock.now(server(t))), "they have had enough");
				body.hurtServer(t.getLevel(), t.getLevel().damageSources().playerAttack(p), 1);
				stays(t, w, body, 500, () -> { home(t, p, w); t.succeed(); });
			});
		});
	}

	/** A deal over the menu: they stay in the village the whole time, and the goods come into the pockets once. */
	@GameTest(maxTicks = 2400) public void afterADealTheyStayAndTheGoodsComeOnce(GameTestHelper t) {
		ground(t, Blocks.STONE);
		ServerPlayer p = player(t, new BlockPos(3, 4, 3));
		Person w = worker(t, Trade.LUMBERJACK);
		Money.earn(server(t), p.getUUID(), 50_000, Money.Source.GIFT, "test");
		long before = Money.balance(server(t), p.getUUID());
		Wish wish = new Wish(Kind.GOODS, 0, 3, Pace.NORMAL, -1, -1);
		Item log = Rules.item(Goods.ALL.getFirst());
		whenHome(t, w, body -> {
			p.setPos(body.position().add(1, 0, 0));
			Talk.open(p, body);
			Talk.on(new Talk.Ask(w.id(), wish), p);
			Talk.on(new Talk.Deal(w.id(), wish, 50_000), p);
			Job job = now(t, w).job().orElseThrow();
			Job.Errand e = job.errand().orElseThrow();
			t.assertTrue(job.paid() > 0 && Money.balance(server(t), p.getUUID()) == before - job.paid(), "paid once");
			t.assertTrue(e.count() == 192 && e.ready() > Clock.now(server(t)) + 500 && !e.back(), "it takes its time: " + (e.ready() - Clock.now(server(t))));
			// The player goes about their business.
			p.setPos(p.position().add(0, 30, 0));
			p.setNoGravity(true);
			stays(t, w, body, 400, () -> {
				t.assertTrue(now(t, w).job().equals(Optional.of(job)) && p.getInventory().countItem(log) == 0, "not ready yet");
				t.assertTrue(!body.loaded() && !body.getMainHandItem().isEmpty(), "no sack, but the tool in the hand");
				long time = Clock.now(server(t));
				Crew.save(server(t), now(t, w).with(new Job(p.getUUID(), job.paid(), job.pace(), job.dim(), job.meet(), job.chest(), Optional.empty(), Optional.of(new Job.Errand(e.item(), e.count(), e.since(), time + 5, false)), List.of())));
				stays(t, w, body, 200, () -> {
					t.assertTrue(p.getInventory().countItem(log) == 192 && Give.waiting(server(t), p.getUUID()) == 0, "three stacks, once: " + p.getInventory().countItem(log));
					t.assertTrue(now(t, w).job().isEmpty() && now(t, w).customer(p.getUUID()).deals() == 1, "the order is finished");
					home(t, p, w);
					t.succeed();
				});
			});
		});
	}

	/** Nothing is lost and nothing falls down: the rest waits until there is room. */
	@GameTest(maxTicks = 600) public void withFullPocketsTheGoodsWait(GameTestHelper t) {
		ground(t, Blocks.STONE);
		ServerPlayer p = player(t, new BlockPos(6, 4, 4));
		// In creative mode full pockets swallow everything.
		p.setGameMode(GameType.SURVIVAL);
		for (int i = 0; i < 36; i++) p.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
		Person w = worker(t, Trade.LUMBERJACK);
		Crew.save(server(t), w.with(goods(t, p.getUUID(), "oak_log", 192, 5)));
		whenDone(t, w, () -> {
			t.assertTrue(p.getInventory().countItem(Items.OAK_LOG) == 0 && Give.waiting(server(t), p.getUUID()) == 192, "all of it waits: " + Give.waiting(server(t), p.getUUID()));
			p.getInventory().setItem(4, ItemStack.EMPTY);
			later(t, 45, () -> {
				t.assertTrue(p.getInventory().countItem(Items.OAK_LOG) == 64 && Give.waiting(server(t), p.getUUID()) == 128, "room for one stack: " + p.getInventory().countItem(Items.OAK_LOG) + " and " + Give.waiting(server(t), p.getUUID()));
				p.getInventory().clearContent();
				later(t, 45, () -> {
					t.assertTrue(p.getInventory().countItem(Items.OAK_LOG) == 128 && Give.waiting(server(t), p.getUUID()) == 0, "and now the rest, once: " + p.getInventory().countItem(Items.OAK_LOG));
					t.assertTrue(lying(t, Items.OAK_LOG) == 0, "nothing lies around");
					home(t, p, w);
					t.succeed();
				});
			});
		});
	}

	/** Far away from here and with nobody in the village: only the time counts. */
	@GameTest(maxTicks = 600) public void theVillageNeedNotBeLoaded(GameTestHelper t) {
		ground(t, Blocks.STONE);
		ServerPlayer p = player(t, new BlockPos(3, 4, 3));
		BlockPos there = t.absolutePos(BlockPos.ZERO).offset(0, 0, -9000);
		Person w = Crew.join(server(t), GlobalPos.of(t.getLevel().dimension(), there), Trade.MASON, t.getLevel().random);
		Crew.save(server(t), w.with(goods(t, p.getUUID(), "stone", 64, 40)));
		later(t, 20, () -> t.assertTrue(now(t, w).job().isPresent() && p.getInventory().countItem(Items.STONE) == 0, "not before the time"));
		whenDone(t, w, () -> later(t, 30, () -> {
			t.assertTrue(!t.getLevel().isLoaded(there) && Crew.body(w.id()) == null, "nobody is there");
			t.assertTrue(p.getInventory().countItem(Items.STONE) == 64, "the stone is in the pockets: " + p.getInventory().countItem(Items.STONE));
			home(t, p, w);
			t.succeed();
		}));
	}

	/** An errand exactly as worlds from before 2026-12-27 have it. */
	private static Job old(GameTestHelper t, ServerPlayer p, String chest, String errand, String pack) {
		String text = "{customer:\"" + p.getUUID() + "\",paid:300L,pace:\"NORMAL\",dim:\"minecraft:overworld\",meet:[I;0,64,0]," + chest + "errand:{" + errand + "}" + pack + "}";
		try { return Job.CODEC.parse(t.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE), TagParser.parseCompoundFully(text)).getOrThrow(); } catch (CommandSyntaxException e) { throw new IllegalStateException(text, e); }
	}

	/** Saved in the middle of the old way of bringing things: on the way, back with a sack, waiting beside a full chest, waiting at home. Everybody gets exactly what was still owed, and the chest stays as it is. */
	@GameTest(maxTicks = 900) public void oldErrandsOfEveryKindAreFinished(GameTestHelper t) {
		ground(t, Blocks.STONE);
		BlockPos chest = new BlockPos(5, 4, 5), at = t.absolutePos(chest);
		t.setBlock(chest, Blocks.CHEST);
		ServerPlayer p = player(t, new BlockPos(6, 4, 1));
		long time = Clock.now(server(t));
		String into = "chest:[I;" + at.getX() + "," + at.getY() + "," + at.getZ() + "],";
		record Kind(String what, Item item, int count, Job job) {}
		List<Kind> all = List.of(
			new Kind("on the way, with a chest", Items.OAK_LOG, 192, old(t, p, into, "item:\"oak_log\",count:192,since:0L,ready:" + (time + 40) + "L", "")),
			new Kind("on the way, to the player", Items.SAND, 70, old(t, p, "", "item:\"sand\",count:70,since:0L,ready:" + (time + 60) + "L,back:0b,waiting:0L,home:0b", "")),
			new Kind("back with a sack", Items.WHITE_WOOL, 70, old(t, p, into, "item:\"white_wool\",count:70,since:0L,ready:1L,back:1b", ",pack:[{id:\"minecraft:white_wool\",count:64},{id:\"minecraft:white_wool\",count:6}]")),
			new Kind("waiting beside a full chest with the rest", Items.WHEAT, 64, old(t, p, into, "item:\"wheat\",count:192,since:0L,ready:1L,back:1b,waiting:5L", ",pack:[{id:\"minecraft:wheat\",count:64}]")),
			new Kind("waiting at home", Items.COBBLESTONE, 128, old(t, p, "", "item:\"cobblestone\",count:128,since:0L,ready:1L,back:1b,waiting:5L,home:1b", ",pack:[{id:\"minecraft:cobblestone\",count:64},{id:\"minecraft:cobblestone\",count:64}]")));
		List<Person> people = all.stream().map(k -> { Person w = worker(t, Trade.SHEPHERD); Crew.save(server(t), w.with(k.job)); return w; }).toList();
		int[] n = { 0 };
		each(t, () -> {
			if (n[0] < 0 || people.stream().anyMatch(w -> now(t, w).job().isPresent())) return;
			// Long enough for a second time, if there was one.
			if (++n[0] < 60) return;
			n[0] = -1;
			for (Kind k : all) t.assertTrue(p.getInventory().countItem(k.item) == k.count, k.what + ": " + p.getInventory().countItem(k.item) + " of " + k.count);
			t.assertTrue(chest(t, chest).isEmpty() && Give.waiting(server(t), p.getUUID()) == 0, "nothing is anywhere else");
			t.assertTrue(people.stream().allMatch(w -> now(t, w).customer(p.getUUID()).deals() == 1), "each deal counts once");
			people.forEach(w -> Crew.remove(server(t), w.id()));
			server(t).getPlayerList().remove(p);
			t.succeed();
		});
	}

	/** After a hole nearby they walk home, and after one far away they are there again too. */
	@GameTest(maxTicks = 4000) public void afterAHoleTheyAreBackAtTheirPlace(GameTestHelper t) {
		ground(t, Blocks.STONE);
		ServerPlayer p = player(t, new BlockPos(6, 4, 6));
		Person w = worker(t, Trade.MINER);
		BlockPos at = far(t, 2);
		int[] step = { 0 };
		Worker[] last = { null };
		whenHome(t, w, body -> { step[0] = 1; Crew.save(server(t), now(t, w).with(digging(t, p, box(t, new BlockPos(4, 3, 3), new BlockPos(5, 3, 4)), (BlockPos) null, 100))); });
		each(t, () -> {
			Worker b = Crew.body(w.id());
			if (step[0] == 1 || step[0] == 3) { last[0] = b == null ? last[0] : b; if (now(t, w).job().isEmpty()) step[0]++; return; }
			if (b == null || b.loaded() || fromHome(t, b) > 3) return;
			if (step[0] == 2) {
				t.assertTrue(b == last[0], "the hole was near, so it is still the same body");
				step[0] = 3;
				Crew.save(server(t), now(t, w).with(digging(t, p, box(at.offset(4, 3, 4), at.offset(5, 3, 5)), Optional.empty(), 100)));
			} else if (step[0] == 4) {
				step[0] = 5;
				t.assertTrue(t.getLevel().getBlockState(at.offset(4, 3, 4)).isAir(), "the far hole is dug");
				home(t, p, w);
				t.succeed();
			}
		});
	}

	/** Whoever is put somewhere they cannot walk home from is at home again soon. */
	@GameTest(maxTicks = 1500) public void nobodyGetsLost(GameTestHelper t) {
		ground(t, Blocks.STONE);
		for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) t.setBlock(new BlockPos(3 + x, 18, 3 + z), Blocks.STONE);
		ServerPlayer p = player(t, new BlockPos(6, 4, 6));
		Person w = worker(t, Trade.SHEPHERD);
		whenHome(t, w, body -> {
			Vec3 up = Vec3.atBottomCenterOf(t.absolutePos(new BlockPos(4, 19, 4)));
			body.teleportTo(up.x, up.y, up.z);
			boolean[] done = { false };
			each(t, () -> {
				if (done[0] || fromHome(t, body) > 3) return;
				done[0] = true;
				t.assertTrue(Crew.body(w.id()) == body, "still the same body");
				for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) t.setBlock(new BlockPos(3 + x, 18, 3 + z), Blocks.AIR);
				home(t, p, w);
				t.succeed();
			});
		});
	}

	/** Pointing the stick into the sky is a talk from anywhere. They stay where they are, and without the stick it is over. */
	@GameTest(maxTicks = 1200) public void theStickIsATalkFromAfar(GameTestHelper t) {
		ground(t, Blocks.STONE);
		ServerPlayer p = player(t, new BlockPos(3, 4, 3));
		Person w = worker(t, Trade.LUMBERJACK);
		Money.earn(server(t), p.getUUID(), 50_000, Money.Source.GIFT, "test");
		Wish wish = new Wish(Kind.GOODS, 0, 1, Pace.NORMAL, -1, -1);
		whenHome(t, w, body -> {
			p.setPos(body.position().add(0, 40, 0));
			p.setNoGravity(true);
			p.setXRot(-90);
			Talk.on(new Talk.Ask(w.id(), wish), p);
			Talk.on(new Talk.Deal(w.id(), wish, 50_000), p);
			t.assertTrue(now(t, w).job().isEmpty(), "too far to talk without the stick");
			p.setItemInHand(InteractionHand.MAIN_HAND, MarkingStick.of(w));
			p.getMainHandItem().use(t.getLevel(), p, InteractionHand.MAIN_HAND);
			ItemStack stick = p.getMainHandItem().copy();
			p.getInventory().clearContent();
			Talk.on(new Talk.Deal(w.id(), wish, 50_000), p);
			t.assertTrue(now(t, w).job().isEmpty(), "the stick is gone, so is the talk");
			p.setItemInHand(InteractionHand.MAIN_HAND, stick);
			p.getMainHandItem().use(t.getLevel(), p, InteractionHand.MAIN_HAND);
			Talk.on(new Talk.Ask(w.id(), wish), p);
			Talk.on(new Talk.Deal(w.id(), wish, 50_000), p);
			t.assertTrue(now(t, w).job().filter(j -> j.errand().isPresent() && j.customer().equals(p.getUUID())).isPresent(), "a deal from afar");
			stays(t, w, body, 200, () -> { home(t, p, w); t.succeed(); });
		});
	}

	/** Somebody as they would be after a crash at this moment: as they are on the disk, or null if they are not there or are just being written. */
	private static Person onDisk(GameTestHelper t, Person w) {
		try {
			Tag saved = NbtIo.readCompressed(server(t).getWorldPath(LevelResource.ROOT).resolve("data/season_workers_people.dat"), NbtAccounter.unlimitedHeap()).getCompoundOrEmpty("data").get(w.id().toString());
			return saved == null ? null : Person.CODEC.parse(t.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE), saved).getOrThrow();
		} catch (IOException e) { return null; }
	}

	/** What waits for somebody, as it is on the disk. */
	private static int waitingOnDisk(GameTestHelper t, UUID player) {
		try { return NbtIo.readCompressed(server(t).getWorldPath(LevelResource.ROOT).resolve("data/season_waiting_items.dat"), NbtAccounter.unlimitedHeap()).getCompoundOrEmpty("data").getListOrEmpty(player.toString()).stream().mapToInt(x -> x.asCompound().orElseThrow().getIntOr("count", 1)).sum(); }
		catch (IOException e) { return 0; }
	}

	/** The customer is not even online. The goods wait for them, and both files are written together: otherwise the goods would come twice after a crash, or not at all. */
	@GameTest(maxTicks = 600) public void aDeliveryIsWrittenAtOnce(GameTestHelper t) {
		ground(t, Blocks.STONE);
		ServerPlayer p = player(t, new BlockPos(6, 4, 4));
		UUID away = UUID.randomUUID();
		Person w = worker(t, Trade.LUMBERJACK);
		Crew.save(server(t), w.with(goods(t, away, "oak_log", 192, 5)));
		int[] waited = { 0 };
		each(t, () -> {
			if (waited[0] < 0 || now(t, w).job().isPresent()) return;
			t.assertTrue(Give.waiting(server(t), away) == 192, "it waits, once: " + Give.waiting(server(t), away));
			Person saved = onDisk(t, w);
			if (saved == null || saved.job().isPresent() || waitingOnDisk(t, away) != 192) { t.assertTrue(++waited[0] < 100, "after a crash something would be wrong: " + waitingOnDisk(t, away) + " wait on the disk"); return; }
			waited[0] = -1;
			t.assertTrue(p.getInventory().countItem(Items.OAK_LOG) == 0, "nobody else gets it");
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
		each(t, () -> {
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
		each(t, () -> {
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

	// ---- several in a village ----

	/** Open land far from all other tests, 40 x 40, which stays awake until {@link #sleep}. Returns its lowest corner; one stands four blocks above it. */
	private static BlockPos land(ServerLevel level, BlockPos corner, Block of) {
		for (int x = corner.getX() >> 4; x <= corner.getX() + 39 >> 4; x++) for (int z = corner.getZ() >> 4; z <= corner.getZ() + 39 >> 4; z++) { level.setChunkForced(x, z, true); level.getChunk(x, z); }
		for (int x = 0; x < 40; x++) for (int z = 0; z < 40; z++) for (int y = 3; y < 8; y++) level.setBlock(corner.offset(x, y, z), (y > 3 ? Blocks.AIR : of).defaultBlockState(), Block.UPDATE_CLIENTS);
		return corner;
	}
	private static void sleep(ServerLevel level, BlockPos corner) { for (int x = corner.getX() >> 4; x <= corner.getX() + 39 >> 4; x++) for (int z = corner.getZ() >> 4; z <= corner.getZ() + 39 >> 4; z++) level.setChunkForced(x, z, false); }

	/** Who counts as somebody of the village around a place, also if they are away with a player. */
	private static List<Person> around(GameTestHelper t, BlockPos middle) { return Crew.all(server(t)).values().stream().filter(p -> p.village().dimension() == Level.OVERWORLD && p.village().pos().closerThan(middle, 60)).toList(); }

	/** The person of an old world stays as they are, with their job. The others come once, each with a place and a trade of their own; later only somebody for a place that has become free. */
	@GameTest(maxTicks = 6000) public void anOldVillageIsFilledUpOnce(GameTestHelper t) {
		ServerLevel level = t.getLevel();
		BlockPos corner = land(level, t.absolutePos(BlockPos.ZERO).offset(0, 0, 3000 + 5 * 400), Blocks.GRASS_BLOCK), middle = corner.offset(20, 4, 20);
		for (int i = 0; i < 40; i++) { level.setBlock(corner.offset(i, 3, 20), Blocks.DIRT_PATH.defaultBlockState(), Block.UPDATE_CLIENTS); level.setBlock(corner.offset(20, 3, i), Blocks.DIRT_PATH.defaultBlockState(), Block.UPDATE_CLIENTS); }
		// What an earlier run may have left behind.
		around(t, middle).forEach(x -> Crew.remove(server(t), x.id()));
		ServerPlayer p = player(t, new BlockPos(4, 4, 4));
		p.setPos(Vec3.atBottomCenterOf(middle));
		Person joined = Crew.join(server(t), GlobalPos.of(level.dimension(), middle.offset(-9, 0, -9)), Trade.SHEPHERD, level.random), old = joined.with(goods(t, p.getUUID(), "stone", 64, 100_000));
		Crew.save(server(t), old);
		Crew.found("test " + UUID.randomUUID(), middle, 12, 24);
		int[] n = { 0 };
		each(t, () -> {
			List<Person> all = around(t, middle);
			if (n[0] < 0 || all.size() < (n[0] < 500 ? 4 : 5)) return;
			n[0]++;
			t.assertTrue(now(t, old).equals(old), "who was there is as before, and so is the job");
			if (n[0] < 500) {
				t.assertTrue(all.size() == 4, "a village with twelve houses has four people, not " + all.size());
				if (n[0] > 1) return;
				t.assertTrue(all.stream().map(Person::trade).distinct().count() == 4, "each does something else");
				for (Person a : all) {
					t.assertTrue(!level.getBlockState(a.home().pos().below()).isAir() && level.getBlockState(a.home().pos()).isAir(), "on firm ground: " + a.home().pos().toShortString());
					for (Person b : all) t.assertTrue(a.id().equals(b.id()) || !a.home().pos().closerThan(b.home().pos(), 5), "not in one bunch");
				}
			} else if (n[0] == 500) {
				// One of the new ones has been living with a player for some days.
				Person moved = all.stream().filter(x -> !x.id().equals(old.id())).findFirst().orElseThrow();
				Crew.save(server(t), with(moved, new Guest(p.getUUID(), moved.home(), true, moved.home(), Clock.now(server(t)) - 5 * Clock.DAY, 0)));
			} else if (n[0] > 900) {
				n[0] = -1;
				t.assertTrue(all.size() == 5, "one new person for the free place, not " + (all.size() - 4));
				all.forEach(x -> Crew.remove(server(t), x.id()));
				sleep(level, corner);
				server(t).getPlayerList().remove(p);
				t.succeed();
			}
		});
	}

	// ---- with a player ----

	/** Players who are in a tournament, as far as these tests are concerned. */
	private static final Set<UUID> AWAY = new HashSet<>();
	static { Away.when(p -> AWAY.contains(p.getUUID())); }

	private static Person with(Person p, Guest g) { return new Person(p.id(), p.name(), p.trade(), p.patience(), p.lowest(), p.home(), p.customers(), p.job(), p.lostUntil(), Optional.ofNullable(g)); }
	private static void tell(ServerPlayer p, Person w, Talk.What what) { Talk.on(new Talk.Do(w.id(), what), p); }
	/** Nobody walks with the window open, and as long as it is open they stand still and listen. */
	private static void takesAlong(ServerPlayer p, Person w) { tell(p, w, Talk.What.COME); tell(p, w, Talk.What.BYE); }
	private static boolean follows(GameTestHelper t, Person w, ServerPlayer p) { return now(t, w).guest().filter(g -> g.host().equals(p.getUUID()) && !g.lives()).isPresent(); }

	/** Come with me, stay here, go back. The new home is saved, and they are there again when the body was gone. */
	@GameTest(maxTicks = 4000) public void theyFollowAndStayAndGoBack(GameTestHelper t) {
		ground(t, Blocks.STONE);
		ServerPlayer p = player(t, new BlockPos(3, 4, 3));
		Person w = worker(t, Trade.MASON);
		int[] step = { 0 };
		whenHome(t, w, body -> {
			p.setPos(body.position().add(1, 0, 0));
			Talk.open(p, body);
			tell(p, w, Talk.What.STAY);
			t.assertTrue(now(t, w).equals(w), "nobody stays who did not come along");
			takesAlong(p, w);
			t.assertTrue(follows(t, w, p) && now(t, w).home().equals(w.home()), "on the way");
			p.setPos(Vec3.atBottomCenterOf(t.absolutePos(new BlockPos(6, 4, 6))));
			step[0] = 1;
		});
		GlobalPos[] house = { null };
		each(t, () -> {
			Worker b = Crew.body(w.id());
			if (step[0] == 1 && b != null && b.distanceTo(p) < 4.5) {
				Talk.open(p, b);
				tell(p, w, Talk.What.STAY);
				tell(p, w, Talk.What.BYE);
				Person q = now(t, w);
				house[0] = q.home();
				t.assertTrue(q.guest().filter(Guest::lives).isPresent() && !house[0].equals(w.home()) && house[0].pos().closerToCenterThan(b.position(), 3), "lives here now: " + house[0].pos().toShortString());
				t.assertTrue(q.village().equals(w.home()), "and knows the way back");
				b.discard();
				step[0] = 2;
			} else if (step[0] == 2 && b != null && house[0].pos().closerToCenterThan(b.position(), 3)) {
				t.assertTrue(now(t, w).home().equals(house[0]), "still at home here");
				p.setPos(b.position().add(1, 0, 0));
				Talk.open(p, b);
				tell(p, w, Talk.What.BACK);
				tell(p, w, Talk.What.BYE);
				t.assertTrue(now(t, w).equals(w), "as before");
				step[0] = 3;
			} else if (step[0] == 3 && b != null && fromHome(t, b) < 2) {
				step[0] = 4;
				home(t, p, w);
				t.succeed();
			}
		});
	}

	/** Others may hire them, but not send them around. */
	@GameTest(maxTicks = 2400) public void onlyTheirPlayerMaySendThem(GameTestHelper t) {
		ground(t, Blocks.STONE);
		ServerPlayer p = player(t, new BlockPos(3, 4, 3)), other = player(t, new BlockPos(4, 4, 3));
		Person w = worker(t, Trade.LUMBERJACK);
		Money.earn(server(t), other.getUUID(), 50_000, Money.Source.GIFT, "test");
		Wish wish = new Wish(Kind.GOODS, 0, 1, Pace.NORMAL, -1, -1);
		whenHome(t, w, body -> {
			Talk.open(p, body);
			tell(p, w, Talk.What.COME);
			Talk.open(other, body);
			for (Talk.What what : List.of(Talk.What.COME, Talk.What.STAY, Talk.What.BACK)) { tell(other, w, what); t.assertTrue(follows(t, w, p), what + " from somebody else changes nothing"); }
			Talk.on(new Talk.Deal(w.id(), wish, 50_000), other);
			t.assertTrue(now(t, w).job().isEmpty(), "on the way they are not for hire");
			tell(p, w, Talk.What.STAY);
			Person lives = now(t, w);
			t.assertTrue(lives.guest().filter(Guest::lives).isPresent(), "stays");
			for (Talk.What what : List.of(Talk.What.COME, Talk.What.STAY, Talk.What.BACK)) { tell(other, w, what); t.assertTrue(now(t, w).equals(lives), what + " still changes nothing"); }
			Talk.on(new Talk.Ask(w.id(), wish), other);
			Talk.on(new Talk.Deal(w.id(), wish, 50_000), other);
			t.assertTrue(now(t, w).job().filter(j -> j.customer().equals(other.getUUID())).isPresent(), "but they work for everybody");
			tell(p, w, Talk.What.BACK);
			t.assertTrue(now(t, w).guest().isPresent(), "and what is paid is done first");
			home(t, p, w);
			server(t).getPlayerList().remove(other);
			t.succeed();
		});
	}

	@GameTest(maxTicks = 2400) public void threeHelpersAreEnough(GameTestHelper t) {
		ground(t, Blocks.STONE);
		ServerPlayer p = player(t, new BlockPos(3, 4, 3));
		Person w = worker(t, Trade.GARDENER);
		List<Person> three = java.util.stream.Stream.of(Trade.MINER, Trade.MASON, Trade.NAVVY).map(k -> worker(t, k)).toList();
		for (Person q : three) Crew.save(server(t), with(q, new Guest(p.getUUID(), q.home(), true, q.home(), 0, 0)));
		whenHome(t, w, body -> {
			Talk.open(p, body);
			tell(p, w, Talk.What.COME);
			t.assertTrue(now(t, w).guest().isEmpty() && Crew.guests(server(t), p.getUUID(), w.id()) == Guest.MOST, "a fourth stays where they are");
			Crew.save(server(t), three.getFirst());
			tell(p, w, Talk.What.COME);
			t.assertTrue(follows(t, w, p), "one was sent back, so there is room");
			three.forEach(q -> Crew.remove(server(t), q.id()));
			home(t, p, w);
			t.succeed();
		});
	}

	/** The player is gone on the way: they wait at a safe place, go on when the player is back, and after some days they go home. */
	@GameTest(maxTicks = 5000) public void nobodyIsLostOnTheWay(GameTestHelper t) {
		ground(t, Blocks.STONE);
		ServerPlayer p = player(t, new BlockPos(6, 4, 6)), other = player(t, new BlockPos(6, 4, 2));
		Person w = worker(t, Trade.NAVVY);
		int[] step = { -1, 0 };
		whenHome(t, w, body -> { Talk.open(p, body); takesAlong(p, w); step[0] = 0; });
		each(t, () -> {
			Worker b = Crew.body(w.id());
			Guest g = now(t, w).guest().orElse(null);
			if (step[0] < 0) return;
			if (step[0] < 4) t.assertTrue(g != null, "still with the player in step " + step[0]);
			if (step[0] == 0 && b != null && b.distanceTo(p) < 5) { AWAY.add(p.getUUID()); step[0] = 1; }
			else if (step[0] == 1 && g.alone() > 0 && ++step[1] > 200) {
				t.assertTrue(b != null && g.last().pos().closerToCenterThan(b.position(), 14), "waits where the player left them");
				b.discard();
				step[0] = 2;
			} else if (step[0] == 2 && b != null && b.onGround() && g.last().pos().closerToCenterThan(b.position(), 1.5)) { AWAY.remove(p.getUUID()); step[0] = 3; }
			else if (step[0] == 3 && g.alone() == 0 && b != null && b.distanceTo(p) < 5) {
				// Now the player leaves for good, and days go by.
				server(t).getPlayerList().remove(p);
				Crew.save(server(t), with(now(t, w), new Guest(g.host(), g.village(), false, g.last(), g.left(), Clock.now(server(t)) - 6 * Clock.DAY)));
				step[0] = 4;
			} else if (step[0] == 4 && g == null && b != null && fromHome(t, b) < 3) {
				t.assertTrue(now(t, w).equals(w), "back in the village, as before");
				step[0] = 5;
				home(t, other, w);
				t.succeed();
			}
		});
	}

	/** Into the Nether and out again far away: they come up from behind, always only one of them. */
	@GameTest(maxTicks = 9000) public void throughAPortalAndFarAwayTheyCatchUp(GameTestHelper t) {
		ground(t, Blocks.STONE);
		ServerLevel level = t.getLevel(), nether = server(t).getLevel(Level.NETHER);
		ServerPlayer p = player(t, new BlockPos(3, 4, 3));
		Person w = worker(t, Trade.SHEPHERD);
		// On top of the Nether, where nothing is in the way.
		BlockPos there = new BlockPos(3200, 180, 3200), back = t.absolutePos(BlockPos.ZERO).offset(0, 0, 3000 + 6 * 400);
		int[] step = { 0 };
		whenHome(t, w, body -> {
			Talk.open(p, body);
			takesAlong(p, w);
			land(nether, there, Blocks.STONE);
			p.teleport(new TeleportTransition(nether, Vec3.atBottomCenterOf(there.offset(20, 4, 30)), Vec3.ZERO, 0, 0, TeleportTransition.DO_NOTHING));
			step[0] = 1;
		});
		each(t, () -> {
			Worker b = Crew.body(w.id());
			if (step[0] == 0 || step[0] == 3) return;
			t.assertTrue(follows(t, w, p), "still with the player");
			if (b == null || b.level() != p.level() || b.distanceTo(p) > 30) return;
			List<Worker> all = ((ServerLevel) p.level()).getEntitiesOfClass(Worker.class, new AABB(p.blockPosition()).inflate(40), x -> x.getName().equals(b.getName()));
			t.assertTrue(all.size() == 1, "there is one of them: " + all + " and " + b + " age " + b.tickCount + " removed " + b.isRemoved());
			if (step[0] == 1) {
				land(level, back, Blocks.STONE);
				p.teleport(new TeleportTransition(level, Vec3.atBottomCenterOf(back.offset(20, 4, 30)), Vec3.ZERO, 0, 0, TeleportTransition.DO_NOTHING));
				step[0] = 2;
				return;
			}
			step[0] = 3;
			t.assertTrue(b.level() == level, "out of the Nether again");
			sleep(nether, there);
			sleep(level, back);
			home(t, p, w);
			t.succeed();
		});
	}

	@GameTest public void aVillageGetsDifferentPeople(GameTestHelper t) {
		// Out of reach of the people of the other tests, who would count as neighbours.
		BlockPos at = far(t, 3);
		for (int x = 0; x < 12; x++) for (int z = 0; z < 12; z++) t.getLevel().setBlockAndUpdate(at.offset(x, 3, z), Blocks.DIRT_PATH.defaultBlockState());
		List<Person> all = Crew.people(t.getLevel(), at.offset(6, 4, 6), 3);
		t.assertTrue(!all.isEmpty() && all.size() <= 3, "people: " + all.size());
		t.assertTrue(all.stream().map(Person::trade).distinct().count() == all.size() && all.stream().map(Person::name).distinct().count() == all.size(), "nobody twice");
		all.forEach(p -> Crew.remove(server(t), p.id()));
		t.succeed();
	}
}
