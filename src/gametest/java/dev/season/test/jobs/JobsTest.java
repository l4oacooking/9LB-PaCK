package dev.season.test.jobs;

import com.mojang.authlib.GameProfile;
import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Give;
import dev.season.api.Homes;
import dev.season.api.Money;
import dev.season.api.Prices;
import dev.season.jobs.BankJobs;
import dev.season.jobs.Board;
import dev.season.jobs.Bounties;
import dev.season.jobs.Bounty;
import dev.season.jobs.Goals;
import dev.season.jobs.Jobs;
import dev.season.jobs.JobsNet;
import dev.season.jobs.Kind;
import dev.season.jobs.Kinds;
import dev.season.jobs.Order;
import dev.season.jobs.Orders;
import dev.season.jobs.PosterBlockEntity;
import dev.season.jobs.Trophy;
import dev.season.jobs.TrophyBlock;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

/** Jobs, orders and bounties on a real server: above all that no thing and no dollar gets lost or appears twice. */
public class JobsTest {
	private static int number;

	private static MinecraftServer server(GameTestHelper t) { return t.getLevel().getServer(); }

	/** Somebody who really plays survival and can be hurt. The game's own test player is always in creative. */
	private static ServerPlayer friend(GameTestHelper t, String name) { return join(t, new GameProfile(UUID.randomUUID(), name + number++)); }

	private static ServerPlayer join(GameTestHelper t, GameProfile who) {
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(who, false);
		ServerPlayer p = new ServerPlayer(server(t), t.getLevel(), cookie.gameProfile(), cookie.clientInformation());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		server(t).getPlayerList().placeNewPlayer(connection, p, cookie);
		p.setGameMode(GameType.SURVIVAL);
		p.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		p.getInventory().clearContent();
		p.setPos(t.absolutePos(new BlockPos(3, 2, 3)).getCenter());
		return p;
	}

	/** These are in a tournament, as far as everybody else knows. */
	private static final Set<UUID> AWAY = new HashSet<>();
	static { Away.when(p -> AWAY.contains(p.getUUID())); }

	private static void leave(ServerPlayer... all) { for (ServerPlayer p : all) p.level().getServer().getPlayerList().remove(p); }

	/** Runs a test within one tick with two players and sends them home, also if it fails. */
	private static void two(GameTestHelper t, java.util.function.BiConsumer<ServerPlayer, ServerPlayer> what) {
		ServerPlayer a = friend(t, "anna"), b = friend(t, "ben");
		try { what.accept(a, b); } finally { leave(a, b); }
		t.succeed();
	}

	private static long money(ServerPlayer p) { return Money.balance(p.level().getServer(), p.getUUID()); }
	private static void rich(ServerPlayer p) { Money.earn(p.level().getServer(), p.getUUID(), 100_000, Money.Source.GIFT, "Test"); }
	private static int count(ServerPlayer p, Predicate<ItemStack> which) { return Goals.carries(p.getInventory(), which); }
	private static int count(ServerPlayer p, Item item) { return count(p, s -> s.is(item)); }
	private static void good(GameTestHelper t, JobsNet.Say say) { t.assertFalse(say.bad(), "should work, but: " + say.text()); }
	private static void bad(GameTestHelper t, JobsNet.Say say) { t.assertTrue(say.bad(), "should be refused, but: " + say.text()); }

	/** A board with only this job, which pays $145, as if the double pay of today were already used. */
	private static void only(ServerPlayer p, String kind, int amount, boolean usedToday) {
		BankJobs.set(p.level().getServer(), p.getUUID(), new Board(List.of(new Board.Job(1, kind, amount, 0, 145, Board.TIME)), 2, usedToday ? Clock.realDay() : -1, 0, Clock.realDay()));
	}

	// ---- the bank ----

	@GameTest public void handingInTakesExactlyThePlainGoodsAndPaysOnce(GameTestHelper t) {
		two(t, (p, other) -> {
			only(p, "bring_sand", 64, true);
			ItemStack dear = new ItemStack(Items.SAND, 10);
			dear.set(DataComponents.CUSTOM_NAME, Component.literal("From our first beach"));
			p.getInventory().setItem(0, dear);
			p.getInventory().setItem(5, new ItemStack(Items.SAND, 40));
			p.getInventory().setItem(20, new ItemStack(Items.SAND, 54));
			long before = money(p);
			good(t, BankJobs.handIn(p, 1, 145));
			t.assertValueEqual(count(p, Items.SAND), 40, "sand that is left");
			t.assertValueEqual(p.getInventory().getItem(0).getCount(), 10, "sand with a name");
			t.assertValueEqual(money(p) - before, 145L, "pay");
			bad(t, BankJobs.handIn(p, 1, 145));
			t.assertValueEqual(money(p) - before, 145L, "pay after the second try");
			Board b = BankJobs.board(server(t), p.getUUID());
			t.assertTrue(b.jobs().isEmpty() && b.soon() == Board.REST, "the next job takes its time, it is not there at once: " + b);
		});
	}

	@GameTest public void theFirstJobOfADayPaysDoubleAndTheSecondDoesNot(GameTestHelper t) {
		two(t, (p, other) -> {
			only(p, "bring_sand", 64, false);
			p.getInventory().setItem(0, new ItemStack(Items.SAND, 64));
			long before = money(p);
			good(t, BankJobs.handIn(p, 1, 290));
			t.assertValueEqual(money(p) - before, 290L, "pay of the first");
			t.assertFalse(BankJobs.board(server(t), p.getUUID()).twice(Clock.realDay()), "the next one is an ordinary one");
		});
	}

	@GameTest public void withTooFewGoodsNothingIsTaken(GameTestHelper t) {
		two(t, (p, other) -> {
			only(p, "bring_sand", 64, true);
			p.getInventory().setItem(0, new ItemStack(Items.SAND, 63));
			long before = money(p);
			bad(t, BankJobs.handIn(p, 1, 145));
			t.assertValueEqual(count(p, Items.SAND), 63, "sand");
			t.assertValueEqual(money(p), before, "money");
			t.assertTrue(BankJobs.board(server(t), p.getUUID()).job(1) != null, "the job is still there");
		});
	}

	@GameTest(maxTicks = 200) public void theBankCountsByItselfAndPays(GameTestHelper t) {
		ServerPlayer p = friend(t, "cleo");
		only(p, "jump", 5, true);
		long before = money(p);
		// It looks once a second, and the first look only remembers what was there before.
		t.runAfterDelay(30, () -> p.awardStat(Stats.JUMP, 3));
		t.runAfterDelay(60, () -> {
			Board.Job j = BankJobs.board(server(t), p.getUUID()).job(1);
			t.assertTrue(j != null && j.progress() == 3, "three of five jumps are counted, but it is " + j);
			p.awardStat(Stats.JUMP, 4);
		});
		t.runAfterDelay(90, () -> {
			t.assertTrue(BankJobs.board(server(t), p.getUUID()).job(1) == null, "the job is finished");
			t.assertValueEqual(money(p) - before, 145L, "pay");
			leave(p);
			t.succeed();
		});
	}

	private static long progress(ServerPlayer p, int job) { Board.Job j = BankJobs.board(p.level().getServer(), p.getUUID()).job(job); return j == null ? -1 : j.progress(); }

	@GameTest(maxTicks = 200) public void onlyRipeCropsAndOresThatAreGoneCount(GameTestHelper t) {
		ServerPlayer p = friend(t, "finn");
		BankJobs.set(server(t), p.getUUID(), new Board(List.of(new Board.Job(1, "harvest", 64, 0, 145, Board.TIME), new Board.Job(2, "mine_iron", 12, 0, 145, Board.TIME)), 3, Clock.realDay(), 0, Clock.realDay()));
		BlockPos crop = t.absolutePos(new BlockPos(2, 2, 2)), ore = t.absolutePos(new BlockPos(5, 2, 5));
		ItemStack plain = new ItemStack(Items.IRON_PICKAXE), silk = plain.copy();
		silk.enchant(p.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), 1);
		t.runAfterDelay(30, () -> {
			for (int age : new int[] { 0, 7, 3 }) {
				t.getLevel().setBlockAndUpdate(crop.below(), Blocks.FARMLAND.defaultBlockState());
				t.getLevel().setBlockAndUpdate(crop, ((CropBlock) Blocks.WHEAT).getStateForAge(age));
				p.gameMode.destroyBlock(crop);
			}
			for (ItemStack with : List.of(silk, plain, silk)) {
				p.getInventory().setItem(p.getInventory().getSelectedSlot(), with.copy());
				t.getLevel().setBlockAndUpdate(ore, Blocks.IRON_ORE.defaultBlockState());
				t.assertTrue(p.gameMode.destroyBlock(ore), "the ore is mined");
			}
		});
		t.runAfterDelay(60, () -> {
			t.assertValueEqual(progress(p, 1), 1L, "one of three was ripe");
			t.assertValueEqual(progress(p, 2), 1L, "one of three was mined for good");
			leave(p);
			t.succeed();
		});
	}

	/** Whoever plays a note block clicks on it with one button or the other. */
	@GameTest(maxTicks = 200) public void bothWaysToPlayANoteBlockCount(GameTestHelper t) {
		ServerPlayer p = friend(t, "ivan");
		only(p, "notes", 25, true);
		BlockPos at = new BlockPos(2, 2, 2), pos = t.absolutePos(at);
		t.setBlock(at, Blocks.NOTE_BLOCK);
		t.runAfterDelay(30, () -> {
			t.getLevel().getBlockState(pos).attack(t.getLevel(), pos, p);
			for (int i = 0; i < 2; i++) t.getLevel().getBlockState(pos).useWithoutItem(t.getLevel(), p, new BlockHitResult(pos.getCenter(), Direction.NORTH, pos, false));
		});
		t.runAfterDelay(60, () -> {
			t.assertValueEqual(progress(p, 1), 3L, "one hit and two right-clicks");
			leave(p);
			t.succeed();
		});
	}

	/** Otherwise a room full of goods would be endless money: hand in, hand in, hand in. */
	@GameTest(maxTicks = 200) public void finishedJobsAreNotReplacedAtOnce(GameTestHelper t) {
		ServerPlayer p = friend(t, "jana");
		t.runAfterDelay(30, () -> {
			Board b = BankJobs.board(server(t), p.getUUID());
			t.assertValueEqual(b.jobs().size(), Board.SIZE, "jobs of somebody new");
			Board.Job bring = b.jobs().stream().filter(j -> j.what().bring()).findFirst().orElseThrow();
			ItemStack one = new ItemStack(Goals.icon(bring.what()));
			for (int left = bring.amount(), i = 0; left > 0; left -= one.getMaxStackSize()) p.getInventory().setItem(i++, one.copyWithCount(Math.min(left, one.getMaxStackSize())));
			good(t, BankJobs.handIn(p, bring.id(), 0));
		});
		t.runAfterDelay(80, () -> {
			Board b = BankJobs.board(server(t), p.getUUID());
			t.assertTrue(b.jobs().size() == Board.SIZE - 1 && b.soon() > 0 && b.soon() < Board.REST, "one place is empty and its time runs: " + b);
			// As if the quarter of an hour were nearly over.
			BankJobs.set(server(t), p.getUUID(), b.after(b.soon() - 1));
		});
		t.runAfterDelay(110, () -> {
			t.assertValueEqual(BankJobs.board(server(t), p.getUUID()).jobs().size(), Board.SIZE, "jobs after the time is over");
			leave(p);
			t.succeed();
		});
	}

	@GameTest(maxTicks = 200) public void aCalfCountsForWhoFedTheParents(GameTestHelper t) {
		ServerPlayer p = friend(t, "gina"), other = friend(t, "hugo");
		only(p, "breed_cow", 5, true);
		only(other, "breed_cow", 5, true);
		Animal a = t.spawn(EntityType.COW, new BlockPos(2, 2, 2)), b = t.spawn(EntityType.COW, new BlockPos(3, 2, 2)), c = t.spawn(EntityType.PIG, new BlockPos(2, 2, 4)), d = t.spawn(EntityType.PIG, new BlockPos(3, 2, 4));
		t.runAfterDelay(30, () -> {
			for (Animal x : List.of(a, b, c, d)) x.setInLove(p);
			a.spawnChildFromBreeding(t.getLevel(), b);
			c.spawnChildFromBreeding(t.getLevel(), d);
		});
		t.runAfterDelay(60, () -> {
			t.assertValueEqual(progress(p, 1), 1L, "one calf, and the piglet does not count");
			t.assertValueEqual(progress(other, 1), 0L, "nothing for who only stood there");
			leave(p, other);
			t.succeed();
		});
	}

	@GameTest public void everyJobPaysMoreThanSellingTheGoods(GameTestHelper t) {
		t.assertTrue(Prices.base(Items.SAND) > 0, "the bank buys sand");
		for (Kind k : Kinds.all()) if (k.bring()) for (int n : k.amounts()) for (Item i : Goals.named(BuiltInRegistries.ITEM, k.what())) {
			long pay = Board.pay(k, n, Goals.bankPrice(k));
			t.assertTrue(pay >= 1.6 * n * Prices.base(i), k.text(n) + " pays " + pay + ", but the bank " + n * Prices.base(i) + " for " + i);
		}
		t.succeed();
	}

	@GameTest public void aJobNobodyKnowsAnyMoreDoesNotEatTheGoods(GameTestHelper t) {
		two(t, (p, other) -> {
			BankJobs.set(server(t), p.getUUID(), new Board(List.of(new Board.Job(1, "from_another_version", 3, 0, 500, Board.TIME), new Board.Job(2, "bring_sand", 64, 0, 145, Board.TIME)), 3, Clock.realDay(), 0, Clock.realDay()));
			p.getInventory().setItem(0, new ItemStack(Items.SAND, 64));
			long before = money(p);
			bad(t, BankJobs.handIn(p, 1, 0));
			good(t, BankJobs.handIn(p, 2, 145));
			t.assertValueEqual(money(p) - before, 145L, "pay");
			t.assertTrue(BankJobs.board(server(t), p.getUUID()).job(2) == null, "the job is done");
		});
	}

	/** Groups of things are only known on a running server; an empty one would be a job nobody can finish. */
	@GameTest public void everyJobCanBeDone(GameTestHelper t) {
		for (Kind k : Kinds.all()) {
			if (k.bring()) { t.assertTrue(Goals.fits(k, new ItemStack(Goals.icon(k))), k.id() + " does not take its own picture"); continue; }
			String[] what = k.what().split("/", 2);
			var registry = switch (what[0]) { case "killed", "bred" -> BuiltInRegistries.ENTITY_TYPE; case "mined", "ore", "ripe" -> BuiltInRegistries.BLOCK; case "used" -> BuiltInRegistries.ITEM; case "custom" -> BuiltInRegistries.CUSTOM_STAT; default -> null; };
			if (registry != null) t.assertTrue(Goals.named(registry, what[1]).size() >= what[1].split(",").length, k.id() + " names something that does not exist: " + what[1]);
		}
		t.succeed();
	}

	// ---- orders ----

	private static Order mine(ServerPlayer p) { return Orders.all(p.level().getServer()).stream().filter(o -> o.poster().equals(p.getUUID())).findFirst().orElse(null); }

	@GameTest public void anOrderBroughtInPartsPaysExactlyWhatWasPutAside(GameTestHelper t) {
		two(t, (wants, brings) -> {
			rich(wants);
			long had = money(wants), pocket = money(brings);
			good(t, Orders.post(wants, Items.CLAY_BALL, 100, 1001));
			t.assertValueEqual(money(wants), had - 1001, "money after ordering");
			brings.getInventory().setItem(3, new ItemStack(Items.CLAY_BALL, 64));
			brings.getInventory().setItem(4, new ItemStack(Items.CLAY_BALL, 50));
			long id = mine(wants).id();
			good(t, Orders.bring(brings, id, 33, mine(wants).payFor(33)));
			t.assertValueEqual(count(wants, Items.CLAY_BALL), 33, "first part");
			bad(t, Orders.bring(brings, id, 68, 0));
			t.assertValueEqual(count(brings, Items.CLAY_BALL), 81, "too many are not taken");
			good(t, Orders.bring(brings, id, 67, mine(wants).payFor(67)));
			t.assertValueEqual(count(wants, Items.CLAY_BALL), 100, "everything has arrived");
			t.assertValueEqual(count(brings, Items.CLAY_BALL), 14, "the rest stays");
			t.assertValueEqual(money(brings) - pocket, 1001L, "pay of both parts together");
			t.assertTrue(mine(wants) == null, "the order is gone");
			bad(t, Orders.takeBack(wants, id));
			t.assertValueEqual(money(wants), had - 1001, "nothing comes back twice");
		});
	}

	@GameTest public void whoeverIsSecondKeepsTheirGoods(GameTestHelper t) {
		ServerPlayer wants = friend(t, "wants"), first = friend(t, "first"), second = friend(t, "second");
		try {
			rich(wants);
			good(t, Orders.post(wants, Items.SNOWBALL, 5, 70));
			long id = mine(wants).id(), before = money(second);
			first.getInventory().setItem(0, new ItemStack(Items.SNOWBALL, 5));
			second.getInventory().setItem(0, new ItemStack(Items.SNOWBALL, 5));
			good(t, Orders.bring(first, id, 5, 70));
			bad(t, Orders.bring(second, id, 5, 70));
			t.assertValueEqual(count(second, Items.SNOWBALL), 5, "snowballs of the second");
			t.assertValueEqual(money(second), before, "money of the second");
			t.assertValueEqual(count(wants, Items.SNOWBALL), 5, "snowballs that have arrived");
		} finally { leave(wants, first, second); }
		t.succeed();
	}

	@GameTest public void takingAnOrderBackReturnsOnlyWhatIsNotPaidYet(GameTestHelper t) {
		two(t, (wants, brings) -> {
			rich(wants);
			long all = money(wants) + money(brings);
			good(t, Orders.post(wants, Items.GRAVEL, 3, 100));
			long id = mine(wants).id();
			brings.getInventory().setItem(0, new ItemStack(Items.GRAVEL, 1));
			good(t, Orders.bring(brings, id, 1, 0));
			bad(t, Orders.takeBack(brings, id));
			good(t, Orders.takeBack(wants, id));
			t.assertValueEqual(money(wants) + money(brings), all, "money of both together");
			t.assertValueEqual(count(wants, Items.GRAVEL), 1, "what was brought");
		});
	}

	@GameTest public void nobodyOrdersWithoutMoneyOrDeliversToThemselves(GameTestHelper t) {
		two(t, (p, other) -> {
			bad(t, Orders.post(p, Items.SAND, 64, money(p) + 1));
			t.assertTrue(mine(p) == null, "no order without money");
			good(t, Orders.post(p, Items.SAND, 64, 50));
			p.getInventory().setItem(0, new ItemStack(Items.SAND, 64));
			bad(t, Orders.bring(p, mine(p).id(), 64, 0));
			t.assertValueEqual(count(p, Items.SAND), 64, "sand");
		});
	}

	@GameTest(maxTicks = 100) public void goodsWaitForWhoeverIsNotHere(GameTestHelper t) {
		ServerPlayer wants = friend(t, "dora"), brings = friend(t, "emil");
		good(t, Orders.post(wants, Items.FLINT, 5, 50));
		long id = mine(wants).id();
		UUID who = wants.getUUID();
		leave(wants);
		brings.getInventory().setItem(0, new ItemStack(Items.FLINT, 5));
		good(t, Orders.bring(brings, id, 5, 50));
		t.assertValueEqual(count(brings, Items.FLINT), 0, "delivered");
		t.assertTrue(Orders.get(server(t), id) == null && server(t).getPlayerList().getPlayer(who) == null, "done while they were away");
		ServerPlayer back = join(t, wants.getGameProfile());
		t.runAfterDelay(50, () -> {
			t.assertValueEqual(count(back, Items.FLINT), 5, "flint of who has come back");
			leave(brings, back);
			t.succeed();
		});
	}

	@GameTest public void nobodyInATournamentDealsWithAnybody(GameTestHelper t) {
		two(t, (p, other) -> {
			rich(p);
			rich(other);
			only(p, "bring_sand", 64, true);
			good(t, Orders.post(other, Items.SAND, 64, 90));
			good(t, Orders.post(p, Items.CLAY_BALL, 1, 90));
			good(t, Bounties.put(other, p.getUUID(), 400, true));
			p.getInventory().setItem(0, new ItemStack(Items.SAND, 64));
			long before = money(p);
			AWAY.add(p.getUUID());
			try {
				bad(t, BankJobs.handIn(p, 1, 0));
				bad(t, Orders.bring(p, mine(other).id(), 64, 0));
				bad(t, Orders.post(p, Items.SAND, 1, 10));
				bad(t, Orders.takeBack(p, mine(p).id()));
				bad(t, Bounties.put(p, other.getUUID(), 500, true));
				bad(t, Bounties.findOut(p, on(p).getFirst().id(), 100));
				t.assertTrue(count(p, Items.SAND) == 64 && money(p) == before, "nothing has changed");
				strike(other, p, 1000);
				t.assertTrue(p.isDeadOrDying() && on(p).size() == 1, "a death in a tournament does not end the hunt");
			} finally { AWAY.remove(p.getUUID()); }
		});
	}

	// ---- bounties ----

	private static List<Bounty> on(ServerPlayer p) { return Bounty.on(Bounties.all(p.level().getServer()), p.getUUID()); }
	private static void strike(ServerPlayer hunter, ServerPlayer target) { strike(hunter, target, 1000); }
	/** A second blow only hurts at once if it is stronger than the first. */
	private static void strike(ServerPlayer hunter, ServerPlayer target, float how) { target.hurtServer(target.level(), target.level().damageSources().playerAttack(hunter), how); }

	@GameTest(maxTicks = 100) public void whoIsCaughtKeepsEverythingAndTheHunterIsPaid(GameTestHelper t) {
		ServerPlayer payer = friend(t, "payer"), hunter = friend(t, "hunter"), target = friend(t, "target");
		rich(payer);
		good(t, Bounties.put(payer, target.getUUID(), 700, true));
		good(t, Bounties.put(payer, target.getUUID(), 300, false));
		target.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 12));
		target.giveExperienceLevels(7);
		target.setPos(target.position().add(0, 40, 0));
		double high = target.getY();
		long before = money(hunter);
		strike(hunter, target);
		t.assertTrue(target.isAlive() && target.getHealth() == target.getMaxHealth(), "alive and well");
		t.assertValueEqual(money(hunter) - before, 1000L, "both bounties");
		t.assertTrue(on(target).isEmpty(), "the hunt is over");
		ItemStack trophy = hunter.getInventory().getNonEquipmentItems().stream().filter(s -> s.is(Jobs.TROPHY_ITEM)).findFirst().orElse(ItemStack.EMPTY);
		Trophy story = trophy.get(Jobs.TROPHY_STORY);
		t.assertTrue(story != null && story.name().equals(target.getGameProfile().name()) && story.sum() == 1000 && trophy.has(DataComponents.PROFILE), "a trophy with the right head");
		// A second blow in the same tick must not kill either, nor pay anybody.
		long also = money(payer);
		strike(hunter, target, 2000);
		strike(payer, target, 3000);
		t.assertTrue(target.isAlive() && money(payer) == also, "still alive, and caught only once");
		t.runAfterDelay(3, () -> {
			t.assertTrue(target.isAlive() && target.getY() != high, "back home");
			t.assertValueEqual(count(target, Items.DIAMOND), 12, "diamonds");
			t.assertValueEqual(target.experienceLevel, 7, "levels");
			t.assertValueEqual(money(hunter) - before, 1000L, "paid only once");
			leave(payer, hunter, target);
			t.succeed();
		});
	}

	/** They were not really dead, so the part with the town stone has to be told. */
	@GameTest(maxTicks = 100) public void whoIsCaughtWithoutABedWakesUpInTheTown(GameTestHelper t) {
		ServerPlayer payer = friend(t, "payer"), hunter = friend(t, "hunter"), target = friend(t, "target"), sleeper = friend(t, "sleeper");
		Set<UUID> town = new HashSet<>();
		// The answer of the town stone: only for those without a bed.
		Homes.onWakeUp(p -> { if (p.getRespawnConfig() == null) town.add(p.getUUID()); });
		BlockPos gone = t.absolutePos(new BlockPos(6, 3, 6)), bed = t.absolutePos(new BlockPos(1, 2, 1));
		t.getLevel().setBlockAndUpdate(bed, Blocks.RED_BED.defaultBlockState());
		target.setRespawnPosition(new ServerPlayer.RespawnConfig(LevelData.RespawnData.of(t.getLevel().dimension(), gone, 0, 0), false), false);
		sleeper.setRespawnPosition(new ServerPlayer.RespawnConfig(LevelData.RespawnData.of(t.getLevel().dimension(), bed, 0, 0), false), false);
		rich(payer);
		good(t, Bounties.put(payer, target.getUUID(), 300, false));
		good(t, Bounties.put(payer, sleeper.getUUID(), 300, false));
		strike(hunter, target);
		strike(hunter, sleeper);
		t.runAfterDelay(3, () -> {
			t.assertTrue(town.contains(target.getUUID()), "their bed is gone, so they come to the town stone");
			t.assertTrue(!town.contains(sleeper.getUUID()) && sleeper.distanceToSqr(bed.getCenter()) < 25, "who has a bed wakes up there: " + sleeper.position());
			leave(payer, hunter, target, sleeper);
			t.succeed();
		});
	}

	/** Nothing is thrown on the ground, where somebody else could take it: it waits until there is room. */
	@GameTest(maxTicks = 100) public void aTrophyIsNotLostWithFullPockets(GameTestHelper t) {
		ServerPlayer payer = friend(t, "payer"), hunter = friend(t, "hunter"), target = friend(t, "target");
		rich(payer);
		good(t, Bounties.put(payer, target.getUUID(), 300, false));
		for (int i = 0; i < 36; i++) hunter.getInventory().setItem(i, new ItemStack(Items.COBBLESTONE, 64));
		strike(hunter, target);
		t.assertTrue(count(hunter, Jobs.TROPHY_ITEM) == 0 && Give.waiting(server(t), hunter.getUUID()) == 1, "the trophy waits");
		t.assertTrue(t.getLevel().getEntitiesOfClass(ItemEntity.class, hunter.getBoundingBox().inflate(4), e -> e.getItem().is(Jobs.TROPHY_ITEM) && e.getItem().get(Jobs.TROPHY_STORY).hunter().equals(hunter.getGameProfile().name())).isEmpty(), "and does not lie on the ground");
		hunter.getInventory().setItem(7, ItemStack.EMPTY);
		t.runAfterDelay(50, () -> {
			t.assertTrue(count(hunter, Jobs.TROPHY_ITEM) == 1 && Give.waiting(server(t), hunter.getUUID()) == 0, "with room it comes, once: " + count(hunter, Jobs.TROPHY_ITEM));
			leave(payer, hunter, target);
			t.succeed();
		});
	}

	@GameTest public void whoPaidEarnsNothingForTheirOwnBounty(GameTestHelper t) {
		two(t, (payer, target) -> {
			rich(payer);
			good(t, Bounties.put(payer, target.getUUID(), 500, true));
			long before = money(payer);
			strike(payer, target);
			t.assertTrue(target.isDeadOrDying(), "an ordinary death");
			t.assertValueEqual(money(payer), before, "money");
			t.assertValueEqual(on(target).size(), 1, "the bounty stays open");
		});
	}

	@GameTest public void withoutABountyAKillIsAKill(GameTestHelper t) {
		two(t, (killer, target) -> {
			long before = money(killer);
			strike(killer, target);
			t.assertTrue(target.isDeadOrDying(), "dead");
			t.assertValueEqual(money(killer), before, "money");
		});
	}

	@GameTest public void aTotemIsUsedBeforeSomebodyIsCaught(GameTestHelper t) {
		ServerPlayer payer = friend(t, "payer"), hunter = friend(t, "hunter"), target = friend(t, "target");
		try {
			rich(payer);
			good(t, Bounties.put(payer, target.getUUID(), 400, true));
			target.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
			long before = money(hunter);
			strike(hunter, target);
			t.assertTrue(target.isAlive() && target.getOffhandItem().isEmpty(), "saved by the totem");
			t.assertTrue(money(hunter) == before && on(target).size() == 1, "not caught yet");
		} finally { leave(payer, hunter, target); }
		t.succeed();
	}

	@GameTest public void whoSurvivesGetsHalf(GameTestHelper t) {
		two(t, (payer, target) -> {
			rich(payer);
			long paid = money(payer), before = money(target);
			good(t, Bounties.put(payer, target.getUUID(), 501, false));
			t.assertValueEqual(money(payer), paid - 501, "what the payer has left");
			// Everybody else counts as being in a tournament, so that their time stands still.
			var others = Bounties.all(server(t)).stream().map(Bounty::target).collect(Collectors.toSet());
			Bounties.passed(server(t), Bounty.pass(Bounties.all(server(t)), Set.of(target.getUUID()), others, Bounty.TIME - 1));
			t.assertValueEqual(money(target), before, "one tick too early");
			Bounties.passed(server(t), Bounty.pass(Bounties.all(server(t)), Set.of(target.getUUID()), others, 1));
			t.assertValueEqual(money(target) - before, 250L, "half");
			t.assertTrue(on(target).isEmpty(), "it is over");
		});
	}

	@GameTest public void theMoneyComesBackIfTheTargetNeverReturns(GameTestHelper t) {
		ServerPlayer payer = friend(t, "payer"), target = friend(t, "target");
		rich(payer);
		long had = money(payer);
		good(t, Bounties.put(payer, target.getUUID(), 5000, true));
		UUID gone = target.getUUID(), who = payer.getUUID();
		leave(payer, target);
		var others = Bounties.all(server(t)).stream().map(Bounty::target).filter(u -> !u.equals(gone)).collect(Collectors.toSet());
		Bounties.passed(server(t), Bounty.pass(Bounties.all(server(t)), Set.of(), others, Bounty.GIVE_BACK));
		t.assertValueEqual(Money.balance(server(t), who), had, "money of who paid, although they are not here");
		t.assertTrue(Bounty.on(Bounties.all(server(t)), gone).isEmpty(), "the hunt is over");
		t.succeed();
	}

	@GameTest public void findingOutCostsAQuarterAndOnlyOnce(GameTestHelper t) {
		two(t, (payer, target) -> {
			rich(payer);
			rich(target);
			good(t, Bounties.put(payer, target.getUUID(), 1000, true));
			long id = on(target).getFirst().id(), before = money(target);
			bad(t, Bounties.findOut(payer, id, 250));
			bad(t, Bounties.findOut(target, id, 249));
			t.assertValueEqual(money(target), before, "nothing paid yet");
			JobsNet.Say said = Bounties.findOut(target, id, 250);
			good(t, said);
			t.assertTrue(said.text().contains(payer.getGameProfile().name()), "the name: " + said.text());
			bad(t, Bounties.findOut(target, id, 250));
			t.assertValueEqual(before - money(target), 250L, "price");
		});
	}

	@GameTest public void aBountyNeedsMoneyAndSomebodyElse(GameTestHelper t) {
		two(t, (payer, target) -> {
			bad(t, Bounties.put(payer, target.getUUID(), 200 + money(payer), true));
			rich(payer);
			bad(t, Bounties.put(payer, payer.getUUID(), 500, true));
			bad(t, Bounties.put(payer, target.getUUID(), Bounty.LEAST - 1, true));
			bad(t, Bounties.put(payer, target.getUUID(), -5000, true));
			bad(t, Bounties.put(payer, UUID.randomUUID(), 500, true));
			t.assertTrue(on(target).isEmpty() && on(payer).isEmpty(), "no bounty");
		});
	}

	// ---- blocks ----

	@GameTest public void aTrophyComesBackWithItsStory(GameTestHelper t) {
		BlockPos at = new BlockPos(3, 2, 3), pos = t.absolutePos(at);
		for (Consumer<BlockPos> away : List.<Consumer<BlockPos>>of(p -> t.getLevel().destroyBlock(p, true), p -> t.getLevel().setBlockAndUpdate(p.below(), Blocks.AIR.defaultBlockState()))) {
			t.getLevel().setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
			ItemStack stack = Bounties.trophy(new GameProfile(UUID.randomUUID(), "Omar"), new Trophy("Omar", "Lina", 1234, 5));
			BlockState state = Jobs.TROPHY.defaultBlockState().setValue(TrophyBlock.WALL, false);
			t.getLevel().setBlockAndUpdate(pos, state);
			Jobs.TROPHY.setPlacedBy(t.getLevel(), pos, state, null, stack);
			away.accept(pos);
			t.assertTrue(t.getLevel().getBlockState(pos).isAir(), "the block is gone");
			List<ItemEntity> drops = t.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2), e -> e.getItem().is(Jobs.TROPHY_ITEM));
			t.assertValueEqual(drops.size(), 1, "one trophy, not none and not two");
			t.assertTrue(ItemStack.isSameItemSameComponents(drops.getFirst().getItem(), stack), "the same as before");
			drops.forEach(ItemEntity::discard);
		}
		t.succeed();
	}

	@GameTest public void aPosterFallsOffWithItsWall(GameTestHelper t) {
		BlockPos at = new BlockPos(3, 2, 3), pos = t.absolutePos(at);
		t.setBlock(at.south(), Blocks.STONE);
		t.getLevel().setBlockAndUpdate(pos, Jobs.POSTER.defaultBlockState());
		t.assertTrue(t.getLevel().getBlockState(pos).is(Jobs.POSTER), "it hangs");
		t.setBlock(at.south(), Blocks.AIR);
		t.assertTrue(t.getLevel().getBlockState(pos).isAir(), "it has fallen off");
		List<ItemEntity> drops = t.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2), e -> e.getItem().is(Jobs.POSTER.asItem()));
		t.assertValueEqual(drops.stream().mapToInt(e -> e.getItem().getCount()).sum(), 1, "posters on the ground");
		drops.forEach(ItemEntity::discard);
		t.succeed();
	}

	@GameTest(maxTicks = 100) public void aPosterShowsTheMostWanted(GameTestHelper t) {
		ServerPlayer payer = friend(t, "payer"), target = friend(t, "target");
		Money.earn(server(t), payer.getUUID(), 90_000_000, Money.Source.GIFT, "Test");
		BlockPos at = new BlockPos(3, 2, 3);
		t.setBlock(at.south(), Blocks.STONE);
		t.getLevel().setBlockAndUpdate(t.absolutePos(at), Jobs.POSTER.defaultBlockState());
		good(t, Bounties.put(payer, target.getUUID(), 80_000_000, true));
		t.runAfterDelay(30, () -> {
			PosterBlockEntity.Face face = t.getBlockEntity(at, PosterBlockEntity.class).face();
			t.assertTrue(face.who().equals(java.util.Optional.of(target.getUUID())) && face.sum() == 80_000_000 && !face.over(), "the poster shows " + face);
			leave(payer, target);
			t.succeed();
		});
	}
}
