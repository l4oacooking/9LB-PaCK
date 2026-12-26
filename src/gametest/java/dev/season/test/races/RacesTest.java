package dev.season.test.races;

import com.mojang.authlib.GameProfile;
import dev.season.Season;
import dev.season.api.Money;
import dev.season.races.BoardBlock;
import dev.season.races.BoardEntity;
import dev.season.races.CheckpointBlock;
import dev.season.races.Heats;
import dev.season.races.Races;
import dev.season.races.RacesNet.Change;
import dev.season.races.RacesNet.Edit;
import dev.season.races.Track;
import dev.season.races.Tracks;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Tracks and races on a real server. All money that goes in must come out again, once. */
public class RacesTest {
	/** The floor below the plates. */
	private static final BlockPos START = new BlockPos(1, 1, 1), FIRST = new BlockPos(4, 1, 1), SECOND = new BlockPos(4, 1, 5), FINISH = new BlockPos(1, 1, 6);
	/** Until a race that has just begun is really running. */
	private static final int COUNTDOWN = 78;

	private static MinecraftServer server(GameTestHelper t) { return t.getLevel().getServer(); }
	private static long money(GameTestHelper t, ServerPlayer p) { return Money.balance(server(t), p.getUUID()); }

	private static ServerPlayer player(GameTestHelper t, double x, double z) { return ready(t, t.makeMockServerPlayerInLevel(), x, z); }
	/** Without anything in the pockets, and without the money everybody begins with. */
	private static ServerPlayer ready(GameTestHelper t, ServerPlayer p, double x, double z) {
		p.getInventory().clearContent();
		Money.spend(server(t), p.getUUID(), money(t, p), "Test");
		stand(t, p, x, 2, z);
		return p;
	}
	/** Somebody who really plays survival and can be hurt. The game's own test player is always in creative. */
	private static ServerPlayer mortal(GameTestHelper t, double x, double z) {
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "mortal"), false);
		ServerPlayer p = new ServerPlayer(server(t), t.getLevel(), cookie.gameProfile(), cookie.clientInformation());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		server(t).getPlayerList().placeNewPlayer(connection, p, cookie);
		p.setGameMode(GameType.SURVIVAL);
		p.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		return ready(t, p, x, z);
	}
	private static boolean hits(ServerPlayer by, ServerPlayer who) { who.invulnerableTime = 0; return who.hurtServer(who.level(), who.level().damageSources().playerAttack(by), 1); }
	private static boolean at(GameTestHelper t, ServerPlayer p, BlockPos floor) { return p.position().distanceTo(t.absoluteVec(new Vec3(floor.getX() + .5, 2, floor.getZ() + .5))) < 1; }
	private static ServerPlayer rich(GameTestHelper t, double x, double z) {
		ServerPlayer p = player(t, x, z);
		Money.earn(server(t), p.getUUID(), 1000, Money.Source.GIFT, "Test");
		return p;
	}
	private static void stand(GameTestHelper t, ServerPlayer p, double x, double y, double z) { p.setPos(t.absoluteVec(new Vec3(x, y, z))); }
	private static void over(GameTestHelper t, ServerPlayer p, BlockPos floor) { stand(t, p, floor.getX() + .5, 2.1, floor.getZ() + .5); }

	private static BlockPos put(GameTestHelper t, ServerPlayer p, Block what, BlockPos floor) {
		t.setBlock(floor, Blocks.STONE);
		t.placeAt(p, new ItemStack(what), floor, Direction.UP);
		t.assertBlockPresent(what, floor.above());
		return t.absolutePos(floor.above());
	}

	private static Track track(GameTestHelper t, ServerPlayer owner) { return Tracks.all(server(t)).values().stream().filter(x -> x.owner().equals(owner.getUUID())).findFirst().orElse(null); }
	private static int number(GameTestHelper t, BlockPos floor) { return t.getBlockState(floor.above()).getValue(CheckpointBlock.NUMBER); }

	/** Start, book, two checkpoints and a finish, the way a player does it. */
	private static Track build(GameTestHelper t, ServerPlayer owner) {
		BlockPos start = put(t, owner, Races.START, START);
		ItemStack book = new ItemStack(Races.BOOK);
		owner.setItemInHand(InteractionHand.MAIN_HAND, book);
		book.useOn(new UseOnContext(owner, InteractionHand.MAIN_HAND, new BlockHitResult(start.getBottomCenter(), Direction.UP, start, false)));
		t.assertTrue(book.has(Races.LINK), "the book knows the track");
		// From now on the plates join by themselves.
		owner.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		owner.setItemInHand(InteractionHand.OFF_HAND, book);
		put(t, owner, Races.CHECKPOINT, FIRST);
		put(t, owner, Races.CHECKPOINT, SECOND);
		put(t, owner, Races.FINISH, FINISH);
		return track(t, owner);
	}

	private static void end(GameTestHelper t, ServerPlayer owner, ServerPlayer... others) {
		Track left = track(t, owner);
		if (left != null) { over(t, owner, START); Tracks.edit(owner, new Edit(left.id(), Change.GIVE_UP, 0, 0, "")); }
		server(t).getPlayerList().remove(owner);
		for (ServerPlayer p : others) server(t).getPlayerList().remove(p);
		t.succeed();
	}

	/** Runs the whole way, a few ticks per plate, and then goes on with the test. */
	private static void run(GameTestHelper t, ServerPlayer p, Runnable then) {
		over(t, p, FIRST);
		t.runAfterDelay(3, () -> over(t, p, SECOND));
		t.runAfterDelay(6, () -> over(t, p, FINISH));
		t.runAfterDelay(9, then);
	}

	@GameTest public void platesAndTheBookMakeATrack(GameTestHelper t) {
		ServerPlayer owner = player(t, 3, 3);
		Track track = build(t, owner);
		t.assertValueEqual(track.route().checkpoints().size(), 2, "the number of checkpoints");
		t.assertTrue(track.route().finish().isPresent() && track.problem().isEmpty(), "the track is complete");
		t.assertTrue(number(t, FIRST) == 1 && number(t, SECOND) == 2, "the numbers are on the plates");
		t.getLevel().destroyBlock(t.absolutePos(FIRST.above()), false);
		t.assertValueEqual(track(t, owner).route().checkpoints().size(), 1, "the number of checkpoints after one is gone");
		t.assertValueEqual(number(t, SECOND), 1, "the number that moved up");
		Tracks.edit(owner, new Edit(track.id(), Change.NAME, 0, 0, "  Duck Dash\u00a7c "));
		t.assertValueEqual(track(t, owner).name(), "Duck Dashc", "the name, without anything that changes colours");
		end(t, owner);
	}

	@GameTest public void onlyTheBuilderTakesPlatesAway(GameTestHelper t) {
		ServerPlayer owner = player(t, 3, 3), other = player(t, 3, 4);
		Track track = build(t, owner);
		other.gameMode.destroyBlock(t.absolutePos(FIRST.above()));
		t.assertBlockPresent(Races.CHECKPOINT, FIRST.above());
		owner.gameMode.destroyBlock(t.absolutePos(START.above()));
		t.assertBlockPresent(Races.START, START.above());
		owner.gameMode.destroyBlock(t.absolutePos(FIRST.above()));
		t.assertTrue(t.getBlockState(FIRST.above()).isAir(), "the builder can");
		Tracks.edit(other, new Edit(track.id(), Change.NAME, 0, 0, "Mine now"));
		Tracks.edit(other, new Edit(track.id(), Change.GIVE_UP, 0, 0, ""));
		t.assertTrue(track(t, owner) != null && !track(t, owner).name().equals("Mine now"), "nobody else changes the track");
		Tracks.edit(owner, new Edit(track.id(), Change.GIVE_UP, 0, 0, ""));
		t.assertTrue(track(t, owner) == null && number(t, SECOND) == 0, "after giving it up the plates are free again");
		end(t, owner, other);
	}

	@GameTest(maxTicks = 200) public void aRunCountsOnlyOverEveryPlateInOrder(GameTestHelper t) {
		ServerPlayer owner = player(t, 1.5, 2.5);
		Track track = build(t, owner);
		Heats.act(owner, "ALONE", track.id(), 0);
		t.assertValueEqual(Heats.passed(owner.getUUID()), 0, "the plates passed at the beginning");
		// Too early: during the countdown nobody gets away.
		t.runAfterDelay(20, () -> over(t, owner, FINISH));
		t.runAfterDelay(23, () -> t.assertTrue(owner.position().distanceTo(t.absoluteVec(new Vec3(1.5, 2, 1.5))) < 1, "back at the start before it begins"));
		t.runAfterDelay(COUNTDOWN, () -> over(t, owner, FINISH));
		t.runAfterDelay(COUNTDOWN + 3, () -> { t.assertValueEqual(Heats.passed(owner.getUUID()), 0, "the plates passed after a shortcut"); over(t, owner, FIRST); });
		t.runAfterDelay(COUNTDOWN + 6, () -> { t.assertValueEqual(Heats.passed(owner.getUUID()), 1, "the plates passed at the first one"); stand(t, owner, 5.5, -6, 5.5); });
		t.runAfterDelay(COUNTDOWN + 9, () -> { t.assertTrue(owner.position().distanceTo(t.absoluteVec(new Vec3(4.5, 2, 1.5))) < 1, "back at the checkpoint after a fall"); run(t, owner, () -> {
			Track now = track(t, owner);
			t.assertTrue(now.best().size() == 1 && now.best().getFirst().who().equals(owner.getUUID()) && now.best().getFirst().splits().size() == 3, "the time is on the list");
			t.assertTrue(now.proven() && now.locked() && Heats.passed(owner.getUUID()) < 0, "the race is over and the way is fixed");
			owner.gameMode.destroyBlock(t.absolutePos(FIRST.above()));
			t.assertBlockPresent(Races.CHECKPOINT, FIRST.above());
			end(t, owner);
		}); });
	}

	/** Lets the builder run once, sets an entry and opens the track. */
	private static void openFor(GameTestHelper t, ServerPlayer owner, UUID track, long fee, Runnable then) {
		Heats.act(owner, "ALONE", track, 0);
		t.runAfterDelay(COUNTDOWN, () -> run(t, owner, () -> {
			Tracks.edit(owner, new Edit(track, Change.FEE, 0, fee, ""));
			Tracks.edit(owner, new Edit(track, Change.OPEN, 0, 1, ""));
			t.assertTrue(track(t, owner).open() && track(t, owner).fee() == fee, "the track is open for " + fee);
			stand(t, owner, 6.5, 2, 6.5);
			then.run();
		}));
	}

	@GameTest(maxTicks = 300) public void theWinnerGetsTheEntriesAndTheBuilderTheirShare(GameTestHelper t) {
		ServerPlayer owner = player(t, 1.5, 2.5), a = rich(t, 2, 2.5), b = rich(t, 1, 2.5);
		Track track = build(t, owner);
		openFor(t, owner, track.id(), 100, () -> {
			Heats.act(a, "RACE", track.id(), 50);
			t.assertTrue(Heats.passed(a.getUUID()) < 0, "nobody pays more than they have seen");
			Heats.act(a, "RACE", track.id(), 100);
			Heats.act(b, "JOIN", track.id(), 100);
			t.assertValueEqual(money(t, a), 1000L, "money before it begins");
			Heats.act(a, "NOW", track.id(), 0);
			t.runAfterDelay(COUNTDOWN + 4, () -> {
				t.assertTrue(money(t, a) == 900 && money(t, b) == 900, "both have paid");
				run(t, a, () -> {
					t.assertValueEqual(money(t, a), 1060L, "what the winner has");
					t.assertValueEqual(money(t, owner), 40L, "what the builder gets");
					run(t, b, () -> {
						t.assertValueEqual(money(t, b), 900L, "what the second one has");
						t.assertTrue(money(t, a) == 1060 && money(t, owner) == 40, "nobody is paid twice");
						t.assertTrue(Heats.passed(a.getUUID()) < 0 && Heats.passed(b.getUUID()) < 0 && track(t, owner).best().size() == 3, "all of them have a time");
						end(t, owner, a, b);
					});
				});
			});
		});
	}

	@GameTest(maxTicks = 300) public void whoeverClosesTheGameHasPaidForTheRun(GameTestHelper t) {
		ServerPlayer owner = player(t, 1.5, 2.5), a = rich(t, 2, 2.5), b = rich(t, 1, 2.5);
		Track track = build(t, owner);
		openFor(t, owner, track.id(), 100, () -> {
			Heats.act(a, "ALONE", track.id(), 100);
			Heats.act(b, "ALONE", track.id(), 100);
			t.assertTrue(money(t, a) == 900 && money(t, b) == 900, "both have paid");
			t.runAfterDelay(20, () -> server(t).getPlayerList().remove(a));
			t.runAfterDelay(24, () -> t.assertValueEqual(money(t, a), 1000L, "after a lost connection during the countdown"));
			t.runAfterDelay(COUNTDOWN, () -> server(t).getPlayerList().remove(b));
			t.runAfterDelay(COUNTDOWN + 4, () -> {
				t.assertTrue(money(t, b) == 900 && money(t, owner) == 20 && track(t, owner).pot() == 80, "once it runs the entry is in the jackpot, like after giving up");
				over(t, owner, START);
				Tracks.edit(owner, new Edit(track.id(), Change.START_OVER, 0, 0, ""));
				Tracks.edit(owner, new Edit(track.id(), Change.START_OVER, 0, 0, ""));
				t.assertTrue(money(t, b) == 980 && track(t, owner).pot() == 0 && track(t, owner).best().isEmpty(), "starting over pays the jackpot back once");
				end(t, owner);
			});
		});
	}

	/** Whoever sees that they lose cannot take their entry out of the race shortly before the winner arrives. */
	@GameTest(maxTicks = 300) public void theWinnerAlsoGetsTheEntryOfWhoeverHasLeft(GameTestHelper t) {
		ServerPlayer owner = player(t, 1.5, 2.5), a = rich(t, 2, 2.5), b = rich(t, 1, 2.5);
		Track track = build(t, owner);
		openFor(t, owner, track.id(), 100, () -> {
			Heats.act(a, "RACE", track.id(), 100);
			Heats.act(b, "JOIN", track.id(), 100);
			Heats.act(a, "NOW", track.id(), 0);
			t.runAfterDelay(COUNTDOWN + 4, () -> { server(t).getPlayerList().remove(b); run(t, a, () -> {
				t.assertTrue(money(t, a) == 1060 && money(t, b) == 900 && money(t, owner) == 40, "the winner gets both entries without the builder's part");
				end(t, owner, a);
			}); });
		});
	}

	/** On the way to a concert or home again nobody comes over the finish. */
	@GameTest(maxTicks = 200) public void nobodyIsCarriedOverTheFinish(GameTestHelper t) {
		ServerPlayer owner = player(t, 1.5, 2.5);
		Track track = build(t, owner);
		Heats.act(owner, "ALONE", track.id(), 0);
		t.runAfterDelay(COUNTDOWN, () -> over(t, owner, FIRST));
		t.runAfterDelay(COUNTDOWN + 2, () -> over(t, owner, SECOND));
		// Some steps away from the finish, and then in one go over it to the other side.
		t.runAfterDelay(COUNTDOWN + 4, () -> stand(t, owner, 1.5, 2, 14));
		t.runAfterDelay(COUNTDOWN + 6, () -> { t.assertValueEqual(Heats.passed(owner.getUUID()), 2, "the plates passed on foot"); Vec3 to = t.absoluteVec(new Vec3(1.5, 2, 1.5)); owner.teleportTo(t.getLevel(), to.x, to.y, to.z, Set.of(), 0, 0, true); });
		t.runAfterDelay(COUNTDOWN + 8, () -> {
			t.assertTrue(Heats.passed(owner.getUUID()) == 2 && track(t, owner).best().isEmpty(), "the finish does not count");
			t.assertTrue(at(t, owner, SECOND), "and they are back at the last checkpoint");
			over(t, owner, FINISH);
		});
		t.runAfterDelay(COUNTDOWN + 22, () -> { over(t, owner, SECOND); });
		t.runAfterDelay(COUNTDOWN + 24, () -> { over(t, owner, FINISH); });
		t.runAfterDelay(COUNTDOWN + 26, () -> { t.assertValueEqual(track(t, owner).best().size(), 1, "the times on the list after the last steps on foot"); end(t, owner); });
	}

	@GameTest(maxTicks = 200) public void theCountdownProtectsNobodyFromOthers(GameTestHelper t) {
		ServerPlayer owner = mortal(t, 1.5, 2.5), hunter = mortal(t, 6.5, 6.5);
		Track track = build(t, owner);
		Heats.act(owner, "ALONE", track.id(), 0);
		t.runAfterDelay(20, () -> {
			t.assertValueEqual(Heats.passed(owner.getUUID()), 0, "the plates passed during the countdown");
			t.assertFalse(owner.hurtServer(owner.level(), owner.level().damageSources().cactus(), 1), "the way itself does not hurt");
			t.assertTrue(hits(hunter, owner), "others do");
		});
		t.runAfterDelay(24, () -> {
			t.assertTrue(Heats.passed(owner.getUUID()) < 0, "whoever is attacked is not held any longer");
			Heats.act(owner, "ALONE", track.id(), 0);
			t.assertTrue(Heats.passed(owner.getUUID()) < 0, "and no race begins in a fight");
			end(t, owner, hunter);
		});
	}

	@GameTest(maxTicks = 200) public void nobodyIsCarriedOutOfAFight(GameTestHelper t) {
		ServerPlayer owner = mortal(t, 1.5, 2.5), hunter = mortal(t, 6.5, 6.5);
		Track track = build(t, owner);
		Vec3 there = t.absoluteVec(new Vec3(6.5, 2, 3.5));
		Heats.act(owner, "ALONE", track.id(), 0);
		t.runAfterDelay(COUNTDOWN, () -> over(t, owner, FIRST));
		t.runAfterDelay(COUNTDOWN + 3, () -> { owner.setPos(there); t.assertTrue(hits(hunter, owner), "others may hurt a racer"); Heats.act(owner, "BACK", track.id(), 0); });
		t.runAfterDelay(COUNTDOWN + 6, () -> {
			t.assertTrue(owner.position().distanceTo(there) < .1 && Heats.passed(owner.getUUID()) == 1, "not back to the checkpoint");
			t.assertTrue(owner.hurtServer(owner.level(), owner.level().damageSources().lava(), 5), "and the way hurts them like everybody else");
			over(t, owner, SECOND);
		});
		t.runAfterDelay(COUNTDOWN + 9, () -> {
			t.assertValueEqual(Heats.passed(owner.getUUID()), 1, "the plates passed while they have to go back");
			owner.setPos(there);
			Heats.act(owner, "GIVE_UP", track.id(), 0);
			t.assertTrue(owner.position().distanceTo(there) < .1, "giving up does not carry them to the start either");
		});
		t.runAfterDelay(COUNTDOWN + 11, () -> { t.assertTrue(Heats.passed(owner.getUUID()) < 0, "the run is over"); end(t, owner, hunter); });
	}

	@GameTest(maxTicks = 200) public void aRaceCarriesNoMoneyBag(GameTestHelper t) {
		ServerPlayer owner = player(t, 1.5, 2.5);
		Track track = build(t, owner);
		ItemStack bag = new ItemStack(BuiltInRegistries.ITEM.getValue(Season.id("events_money_bag")));
		t.assertFalse(bag.isEmpty(), "there are money bags");
		owner.getInventory().setItem(5, bag.copy());
		Heats.act(owner, "ALONE", track.id(), 0);
		t.assertTrue(Heats.passed(owner.getUUID()) < 0, "no race with a bag");
		owner.getInventory().setItem(5, ItemStack.EMPTY);
		Heats.act(owner, "ALONE", track.id(), 0);
		t.runAfterDelay(COUNTDOWN, () -> over(t, owner, FIRST));
		t.runAfterDelay(COUNTDOWN + 3, () -> { stand(t, owner, 6.5, 2, 6.5); owner.getInventory().setItem(5, bag.copy()); Heats.act(owner, "BACK", track.id(), 0); });
		t.runAfterDelay(COUNTDOWN + 6, () -> { t.assertFalse(at(t, owner, FIRST), "stays where they are"); owner.getInventory().setItem(5, ItemStack.EMPTY); });
		t.runAfterDelay(COUNTDOWN + 9, () -> { t.assertTrue(at(t, owner, FIRST), "without the bag they go back"); end(t, owner); });
	}

	/** Out to somebody else's village on foot and home with one button would be a free way to travel. */
	@GameTest(maxTicks = 200) public void nobodyIsCarriedHomeFromFarAway(GameTestHelper t) {
		ServerPlayer owner = player(t, 1.5, 2.5);
		Track track = build(t, owner);
		BlockPos far = t.absolutePos(FIRST.above()).offset(300, 0, 0);
		t.getLevel().getChunk(far);
		t.getLevel().setBlockAndUpdate(far, Races.CHECKPOINT.defaultBlockState());
		Races.CHECKPOINT.setPlacedBy(t.getLevel(), far, t.getLevel().getBlockState(far), owner, ItemStack.EMPTY);
		Tracks.edit(owner, new Edit(track.id(), Change.TAKE_OUT, 1, 0, ""));
		Tracks.edit(owner, new Edit(track.id(), Change.TAKE_OUT, 0, 0, ""));
		t.assertTrue(track(t, owner).route().checkpoints().size() == 1 && track(t, owner).route().checkpoints().getFirst().pos().equals(far), "the only checkpoint is far away");
		Heats.act(owner, "ALONE", track.id(), 0);
		for (int i = 1; i <= 35; i++) { int n = i; t.runAfterDelay(COUNTDOWN + i, () -> stand(t, owner, 1.5 + n * 8, 2, 1.5)); }
		t.runAfterDelay(COUNTDOWN + 37, () -> { t.assertValueEqual(Heats.passed(owner.getUUID()), 0, "the plates passed on the way"); Heats.act(owner, "BACK", track.id(), 0); });
		t.runAfterDelay(COUNTDOWN + 40, () -> {
			t.assertTrue(owner.position().distanceTo(t.absoluteVec(new Vec3(281.5, 2, 1.5))) < 1 && Heats.passed(owner.getUUID()) < 0, "the run is over, and they are still out there");
			t.getLevel().removeBlock(far, false);
			end(t, owner);
		});
	}

	@GameTest(maxTicks = 300) public void aRaceNobodyFinishesFeedsTheJackpotToTheLastDollar(GameTestHelper t) {
		ServerPlayer owner = player(t, 1.5, 2.5), a = rich(t, 2, 2.5), b = rich(t, 1, 2.5);
		Track track = build(t, owner);
		openFor(t, owner, track.id(), 100, () -> {
			Heats.act(a, "RACE", track.id(), 100);
			Heats.act(b, "JOIN", track.id(), 100);
			Heats.act(a, "NOW", track.id(), 0);
			t.runAfterDelay(COUNTDOWN + 4, () -> { Heats.act(a, "GIVE_UP", track.id(), 0); Heats.act(b, "GIVE_UP", track.id(), 0); Heats.act(b, "GIVE_UP", track.id(), 0); });
			t.runAfterDelay(COUNTDOWN + 8, () -> {
				t.assertTrue(money(t, a) == 900 && money(t, b) == 900, "both have paid");
				t.assertTrue(money(t, owner) == 40 && track(t, owner).pot() == 160, "the rest waits in the jackpot");
				end(t, owner, a, b);
			});
		});
	}

	@GameTest(maxTicks = 300) public void aServerThatStopsPaysEverybodyBackOnce(GameTestHelper t) {
		ServerPlayer owner = player(t, 1.5, 2.5), a = rich(t, 2, 2.5), b = rich(t, 1, 2.5);
		Track track = build(t, owner);
		openFor(t, owner, track.id(), 100, () -> {
			Heats.act(a, "RACE", track.id(), 100);
			Heats.act(b, "JOIN", track.id(), 100);
			Heats.act(a, "NOW", track.id(), 0);
			t.runAfterDelay(COUNTDOWN + 4, () -> {
				t.assertTrue(money(t, a) == 900 && money(t, b) == 900, "both have paid");
				Heats.stop(track.id());
				Heats.stop(track.id());
				t.assertTrue(money(t, a) == 1000 && money(t, b) == 1000, "both have their money back");
				t.assertTrue(money(t, owner) == 0 && track(t, owner).pot() == 0, "and nobody else has it, too");
				end(t, owner, a, b);
			});
		});
	}

	/** A builder who sees somebody on the way to a new best time cannot save the jackpot by closing the track. */
	@GameTest(maxTicks = 300) public void closingTheTrackDoesNotHoldBackTheJackpot(GameTestHelper t) {
		ServerPlayer owner = player(t, 1.5, 2.5), a = rich(t, 2, 2.5);
		Track track = build(t, owner);
		openFor(t, owner, track.id(), 100, () -> {
			Heats.act(a, "ALONE", track.id(), 100);
			t.runAfterDelay(COUNTDOWN, () -> { Tracks.edit(owner, new Edit(track.id(), Change.OPEN, 0, 0, "")); over(t, a, FIRST); });
			t.runAfterDelay(COUNTDOWN + 1, () -> over(t, a, SECOND));
			t.runAfterDelay(COUNTDOWN + 2, () -> over(t, a, FINISH));
			t.runAfterDelay(COUNTDOWN + 6, () -> {
				t.assertTrue(!track(t, owner).open() && track(t, owner).best().getFirst().who().equals(a.getUUID()), "the track is closed, and there is a new best time");
				t.assertValueEqual(money(t, a), 980L, "what the fastest one has");
				t.assertTrue(money(t, owner) == 20 && track(t, owner).pot() == 0, "nothing is left in the jackpot");
				end(t, owner, a);
			});
		});
	}

	@GameTest(maxTicks = 300) public void nobodyIsCarriedToTheStartWithoutARun(GameTestHelper t) {
		ServerPlayer owner = player(t, 1.5, 2.5), a = player(t, 6.5, 6.5);
		Track track = build(t, owner);
		openFor(t, owner, track.id(), 0, () -> {
			Vec3 before = a.position();
			Heats.act(a, "AGAIN", track.id(), 0);
			t.assertTrue(a.position().equals(before) && Heats.passed(a.getUUID()) < 0, "stays where they are");
			stand(t, a, 1.5, 2, 2.5);
			Heats.act(a, "ALONE", track.id(), 0);
			t.runAfterDelay(COUNTDOWN, () -> run(t, a, () -> {
				t.assertTrue(Heats.passed(a.getUUID()) < 0, "the run is over");
				Heats.act(a, "AGAIN", track.id(), 0);
				t.assertTrue(Heats.passed(a.getUUID()) == 0 && a.position().distanceTo(t.absoluteVec(new Vec3(1.5, 2, 1.5))) < 1, "after a run the next one begins at the start");
				Heats.stop(track.id());
				Vec3 now = a.position();
				stand(t, a, 6.5, 2, 6.5);
				Heats.act(a, "AGAIN", track.id(), 0);
				t.assertTrue(a.position().distanceTo(now) > 3, "but only once");
				end(t, owner, a);
			}));
		});
	}

	@GameTest(maxTicks = 300) public void whoeverIsDoneDoesNotHaveToWait(GameTestHelper t) {
		ServerPlayer owner = player(t, 1.5, 2.5), a = rich(t, 2, 2.5), b = rich(t, 1, 2.5);
		Track track = build(t, owner);
		openFor(t, owner, track.id(), 100, () -> {
			Heats.act(a, "RACE", track.id(), 100);
			Heats.act(b, "JOIN", track.id(), 100);
			Heats.act(a, "NOW", track.id(), 0);
			t.runAfterDelay(COUNTDOWN + 4, () -> run(t, a, () -> {
				t.assertValueEqual(money(t, a), 1060L, "what the winner has");
				over(t, a, START);
				Heats.act(b, "ALONE", track.id(), 100);
				Heats.act(a, "ALONE", track.id(), 100);
				t.assertTrue(Heats.passed(a.getUUID()) == 0 && money(t, a) == 960, "the winner is on the next run");
				t.assertValueEqual(money(t, b), 900L, "what whoever is still racing has");
				t.assertValueEqual(Heats.passed(b.getUUID()), 0, "the plates they have passed in that race");
				Heats.stop(track.id());
				t.assertTrue(money(t, a) == 1060 && money(t, b) == 900 && money(t, owner) == 40, "only the run that has not ended is paid back");
				end(t, owner, a, b);
			}));
		});
	}

	@GameTest public void wrongNumbersFromAClientChangeNothing(GameTestHelper t) {
		ServerPlayer owner = player(t, 3, 3);
		Track track = build(t, owner);
		for (int i : new int[] { Integer.MIN_VALUE, -5, 3, 99, Integer.MAX_VALUE }) for (Change what : new Change[] { Change.UP, Change.DOWN, Change.TAKE_OUT, Change.REACH }) Tracks.edit(owner, new Edit(track.id(), what, i, 5, ""));
		t.assertValueEqual(track(t, owner).route(), track.route(), "the way");
		Tracks.edit(owner, new Edit(track.id(), Change.LAPS, 0, Long.MIN_VALUE, ""));
		t.assertValueEqual(track(t, owner).route().laps(), 1, "laps");
		Tracks.edit(owner, new Edit(track.id(), Change.DEPTH, 0, Long.MAX_VALUE, ""));
		t.assertValueEqual(track(t, owner).depth(), Track.DEEPEST, "how deep one can fall");
		Tracks.edit(owner, new Edit(track.id(), Change.FEE, 0, Long.MIN_VALUE, ""));
		t.assertValueEqual(track(t, owner).fee(), 0L, "the entry");
		Tracks.edit(owner, new Edit(track.id(), Change.FEE, 0, Long.MAX_VALUE, ""));
		Tracks.edit(owner, new Edit(track.id(), Change.OPEN, 0, 1, ""));
		t.assertTrue(track(t, owner).fee() < 1_000_000_000L && !track(t, owner).open(), "a track that nobody has finished cannot take money");
		end(t, owner);
	}

	@GameTest(maxTicks = 200) public void boatsAreLentAndVanish(GameTestHelper t) {
		ServerPlayer owner = player(t, 1.5, 2.5);
		Track track = build(t, owner);
		Tracks.edit(owner, new Edit(track.id(), Change.BOATS, 0, 1, ""));
		Heats.act(owner, "ALONE", track.id(), 0);
		AABB here = new AABB(t.absolutePos(new BlockPos(3, 3, 3))).inflate(6);
		t.runAfterDelay(10, () -> {
			t.assertTrue(owner.getVehicle() instanceof AbstractBoat b && b.isInvulnerable(), "sits in a boat");
			owner.stopRiding();
		});
		t.runAfterDelay(COUNTDOWN + 40, () -> {
			t.assertTrue(owner.getVehicle() instanceof AbstractBoat, "and is back in one after getting out");
			t.assertValueEqual(t.getLevel().getEntitiesOfClass(AbstractBoat.class, here).size(), 1, "the number of boats");
			Heats.act(owner, "GIVE_UP", track.id(), 0);
		});
		t.runAfterDelay(COUNTDOWN + 45, () -> {
			t.assertTrue(owner.getVehicle() == null && t.getLevel().getEntitiesOfClass(AbstractBoat.class, here).isEmpty(), "no boat is left");
			t.assertItemEntityNotPresent(Items.CHERRY_BOAT);
			end(t, owner);
		});
	}

	@GameTest public void theBoardStandsAndFallsAsOne(GameTestHelper t) {
		ServerPlayer owner = player(t, 3, 3), other = mortal(t, 3, 4);
		Track track = build(t, owner);
		BlockPos at = put(t, owner, Races.BOARD, new BlockPos(5, 1, 3));
		Direction side = BoardBlock.side(t.getLevel().getBlockState(at));
		BlockPos left = t.getLevel().getBlockState(at).getValue(BoardBlock.RIGHT) ? at.relative(side.getOpposite()) : at, far = left.relative(side).above();
		t.assertTrue(t.getLevel().getBlockState(far).is(Races.BOARD), "the board is two wide and two high");
		t.assertTrue(t.getLevel().getBlockEntity(left) instanceof BoardEntity b && b.text().name().equals(track.name()), "it shows the track nearby");
		t.assertTrue(t.getLevel().getBlockState(far).getDestroyProgress(other, t.getLevel(), far) > 0, "nobody can be walled in with boards");
		t.getLevel().destroyBlock(far, true, other);
		t.runAfterDelay(2, () -> {
			for (BlockPos p : new BlockPos[] { left, left.above(), left.relative(side), far }) t.assertTrue(t.getLevel().getBlockState(p).isAir(), "all of it is gone");
			t.assertItemEntityCountIs(Races.BOARD.asItem(), new BlockPos(5, 2, 3), 4, 1);
			end(t, owner, other);
		});
	}
}
