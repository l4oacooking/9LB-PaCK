package dev.season.test.missions;

import dev.season.api.Away;
import dev.season.api.Homes;
import dev.season.api.Money;
import dev.season.missions.Agency;
import dev.season.missions.Kind;
import dev.season.missions.Missions;
import dev.season.missions.Places;
import dev.season.missions.PlateBlockEntity;
import dev.season.missions.Rules;
import dev.season.missions.TownStoneBlock;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Homes, the town and the secret missions on a real server. Everything a mission pays must come exactly once. */
public class MissionsTest {
	/** The floor under the home sign, and under what is left beside it. */
	private static final BlockPos SIGN = new BlockPos(3, 1, 3), THING = new BlockPos(5, 1, 3);

	/** Who is in a tournament, for these tests. */
	private static final Set<UUID> AWAY = new HashSet<>();
	static { Away.when(p -> AWAY.contains(p.getUUID())); }

	private static MinecraftServer server(GameTestHelper t) { return t.getLevel().getServer(); }
	private static long money(ServerPlayer p) { return Money.balance(p.level().getServer(), p.getUUID()); }
	private static Kind kind(ServerPlayer p) { return Agency.kind(p.level().getServer(), p.getUUID()); }
	private static boolean planted(ServerPlayer p) { return Agency.planted(p.level().getServer(), p.getUUID()); }

	private static ServerPlayer player(GameTestHelper t, double x, double z) {
		ServerPlayer p = t.makeMockServerPlayerInLevel();
		p.getInventory().clearContent();
		p.setPos(t.absoluteVec(new Vec3(x, 2, z)));
		return p;
	}

	/** Puts something on the floor the way a player does, and says where it is. */
	private static BlockPos put(GameTestHelper t, ServerPlayer p, Block what, BlockPos floor) {
		t.setBlock(floor, Blocks.STONE);
		t.placeAt(p, new ItemStack(what), floor, Direction.UP);
		t.assertBlockPresent(what, floor.above());
		return t.absolutePos(floor.above());
	}

	/** A home sign. Other tests run beside this one at the same time and their land reaches up to here, so their homes are put aside for this moment. */
	private static BlockPos sign(GameTestHelper t, ServerPlayer p, BlockPos floor) {
		Map<UUID, GlobalPos> all = Homes.all(server(t));
		for (UUID o : all.keySet()) if (!o.equals(p.getUUID())) Homes.set(server(t), o, null);
		try { return put(t, p, Missions.HOME_SIGN, floor); }
		finally { all.forEach((o, at) -> { if (!o.equals(p.getUUID())) Homes.set(server(t), o, at); }); }
	}

	private static PlateBlockEntity plate(GameTestHelper t, BlockPos at) { return (PlateBlockEntity) t.getLevel().getBlockEntity(at); }

	private static void end(GameTestHelper t, ServerPlayer... players) {
		for (ServerPlayer p : players) {
			Homes.set(server(t), p.getUUID(), null);
			server(t).getPlayerList().remove(p);
		}
		t.succeed();
	}

	// ---- homes and the town ----

	@GameTest public void theNewestHomeSignCountsAndOnlyItsOwnerTakesItDown(GameTestHelper t) {
		ServerPlayer owner = player(t, 1.5, 6.5), other = player(t, 6.5, 6.5);
		BlockPos first = sign(t, owner, SIGN);
		t.assertValueEqual(Homes.of(server(t), owner.getUUID()), Optional.of(GlobalPos.of(t.getLevel().dimension(), first)), "the home");
		t.assertTrue(plate(t, first).current() && owner.getUUID().equals(plate(t, first).owner()), "the sign knows whose it is");
		t.assertTrue(t.getLevel().getBlockState(first).getDestroyProgress(owner, t.getLevel(), first) > 0, "the owner can take it down");
		t.assertTrue(t.getLevel().getBlockState(first).getDestroyProgress(other, t.getLevel(), first) == 0, "nobody else can");
		BlockPos second = sign(t, owner, THING);
		t.assertValueEqual(Homes.of(server(t), owner.getUUID()).orElseThrow().pos(), second, "the home after moving");
		t.assertTrue(!plate(t, first).current() && plate(t, second).current(), "only the newest one counts");
		t.assertTrue(t.getLevel().getBlockState(first).getDestroyProgress(other, t.getLevel(), first) > 0, "an old sign is anybody's");
		t.getLevel().destroyBlock(first, false);
		t.assertTrue(Homes.of(server(t), owner.getUUID()).isPresent(), "the old sign takes nothing with it");
		t.getLevel().destroyBlock(second, false);
		t.assertTrue(Homes.of(server(t), owner.getUUID()).isEmpty(), "without the sign there is no home");
		end(t, owner, other);
	}

	/** Without this rule anybody could take half of somebody's land with a sign that only they can take down again. */
	@GameTest public void nobodyLivesOnSomebodysLandWithoutBeingAllowed(GameTestHelper t) {
		ServerPlayer owner = player(t, 1.5, 6.5), other = player(t, 6.5, 6.5);
		BlockPos first = sign(t, owner, SIGN);
		t.setBlock(THING, Blocks.STONE);
		t.placeAt(other, new ItemStack(Missions.HOME_SIGN), THING, Direction.UP);
		t.assertBlockNotPresent(Missions.HOME_SIGN, THING.above());
		t.assertTrue(Homes.of(server(t), other.getUUID()).isEmpty(), "they have no home there");
		Places.open(other, first, true);
		t.assertFalse(plate(t, first).open(), "only the owner can allow it");
		Places.open(owner, first, true);
		t.assertTrue(plate(t, first).open(), "the sign says that it is allowed");
		BlockPos second = put(t, other, Missions.HOME_SIGN, THING);
		t.assertValueEqual(Homes.of(server(t), other.getUUID()).orElseThrow().pos(), second, "the home of the one who was allowed");
		t.assertValueEqual(Homes.of(server(t), owner.getUUID()).orElseThrow().pos(), first, "the home of the owner stays");
		Places.open(owner, first, false);
		t.assertTrue(plate(t, second).current(), "nobody is thrown out");
		end(t, owner, other);
	}

	@GameTest(maxTicks = 80) public void waterDoesNotWashAHomeAway(GameTestHelper t) {
		ServerPlayer owner = player(t, 5.5, 6.5);
		BlockPos wall = new BlockPos(3, 2, 2), at = new BlockPos(3, 2, 3), over = at.above();
		t.setBlock(wall, Blocks.STONE);
		for (BlockPos b : List.of(over.north(), over.south(), over.east(), over.west())) t.setBlock(b, Blocks.STONE);
		Map<UUID, GlobalPos> all = Homes.all(server(t));
		for (UUID o : all.keySet()) Homes.set(server(t), o, null);
		t.placeAt(owner, new ItemStack(Missions.HOME_SIGN), wall, Direction.SOUTH);
		all.forEach((o, h) -> Homes.set(server(t), o, h));
		t.assertBlockPresent(Missions.HOME_SIGN, at);
		t.assertFalse(t.getBlockState(at).canBeReplaced(Fluids.WATER), "a bucket cannot replace it");
		t.setBlock(over, Blocks.WATER);
		t.runAfterDelay(40, () -> {
			t.assertBlockPresent(Missions.HOME_SIGN, at);
			t.assertTrue(Homes.of(server(t), owner.getUUID()).isPresent(), "they still live there");
			t.setBlock(over, Blocks.AIR);
			end(t, owner);
		});
	}

	/** While a chunk is being loaded its blocks must not be changed, or the server waits for itself for ever. */
	@GameTest(maxTicks = 40) public void anOldSignIsLookedAtAfterItsChunkWasLoaded(GameTestHelper t) {
		ServerPlayer owner = player(t, 1.5, 6.5);
		PlateBlockEntity plate = plate(t, sign(t, owner, SIGN));
		Homes.set(server(t), owner.getUUID(), GlobalPos.of(t.getLevel().dimension(), plate.getBlockPos().offset(3000, 0, 0)));
		ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.invoker().onLoad(plate, t.getLevel());
		t.assertTrue(plate.current(), "nothing changes during the loading itself");
		t.runAfterDelay(5, () -> {
			t.assertFalse(plate.current(), "a moment later it knows that its owner has moved");
			end(t, owner);
		});
	}

	@GameTest public void withoutABedSomebodyWakesUpRightAtTheTownStone(GameTestHelper t) {
		LevelData.RespawnData before = t.getLevel().getRespawnData();
		ServerPlayer p = player(t, 3.5, 5.5);
		for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) t.setBlock(x, 1, z, Blocks.STONE);
		try {
			BlockPos stone = put(t, p, Missions.TOWN_STONE, SIGN);
			Places.name(p, stone, "Ducktown");
			// Where the game may have put them: on a roof.
			Vec3 roof = Vec3.atBottomCenterOf(stone.offset(0, 12, 4));
			p.setPos(roof);
			ServerPlayer.RespawnConfig bed = new ServerPlayer.RespawnConfig(LevelData.RespawnData.of(t.getLevel().dimension(), stone.above(12), 0, 0), true);
			p.setRespawnPosition(bed, false);
			Places.wakeUp(p);
			t.assertTrue(p.position().equals(roof), "whoever has a bed is left alone");
			p.setRespawnPosition(null, false);
			Places.wakeUp(p);
			t.assertTrue(p.position().distanceTo(Vec3.atCenterOf(stone)) < 3, "everybody else stands beside the stone");
			t.getLevel().destroyBlock(stone, false);
		} finally { t.getLevel().setRespawnData(before); }
		end(t, p);
	}

	@GameTest public void onlyTheOwnerNamesTheHouse(GameTestHelper t) {
		ServerPlayer owner = player(t, 3.5, 5.5), other = player(t, 4.5, 5.5);
		BlockPos sign = sign(t, owner, SIGN);
		Places.name(owner, sign, "Duck House");
		t.assertValueEqual(plate(t, sign).line(), "Duck House", "the name on the sign");
		Places.name(other, sign, "Loser House");
		t.assertValueEqual(plate(t, sign).line(), "Duck House", "the name after somebody else tried");
		end(t, owner, other);
	}

	@GameTest public void theTownStoneMovesThePlaceWhereEverybodyWakesUp(GameTestHelper t) {
		LevelData.RespawnData before = t.getLevel().getRespawnData();
		ServerPlayer p = player(t, 3.5, 5.5);
		try {
			BlockPos stone = put(t, p, Missions.TOWN_STONE, SIGN), second = put(t, p, Missions.TOWN_STONE, THING);
			t.assertValueEqual(t.getLevel().getRespawnData(), before, "putting a stone down alone changes nothing: the respawn point");
			Places.name(p, stone, "Ducktown");
			BlockPos front = stone.relative(t.getLevel().getBlockState(stone).getValue(TownStoneBlock.FACING));
			t.assertValueEqual(t.getLevel().getRespawnData().pos(), front, "the respawn point");
			t.assertTrue(plate(t, stone).current() && plate(t, stone).title().equals("Ducktown"), "the stone carries the name");
			Places.name(p, second, "Too fast");
			t.assertValueEqual(t.getLevel().getRespawnData().pos(), front, "a second move within a minute is refused: the respawn point");
			Places.name(p, stone, "Quacktown");
			t.assertValueEqual(plate(t, stone).title(), "Quacktown", "a new name is always possible");
			t.getLevel().destroyBlock(stone, false);
			t.assertValueEqual(t.getLevel().getRespawnData().pos(), front, "people still wake up there without the stone: the respawn point");
			t.getLevel().destroyBlock(second, false);
		} finally { t.getLevel().setRespawnData(before); }
		end(t, p);
	}

	// ---- money, exactly once ----

	@GameTest(maxTicks = 200) public void aFinishedMissionPaysOnce(GameTestHelper t) {
		ServerPlayer me = player(t, 2.5, 2.5), friend = player(t, 5.5, 5.5);
		long before = money(me), friends = money(friend);
		Agency.start(me, Kind.HAT, friend.getUUID());
		t.runAfterDelay(40, () -> t.assertTrue(money(me) == before && kind(me) == Kind.HAT, "without a pumpkin nothing happens"));
		t.runAfterDelay(41, () -> friend.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CARVED_PUMPKIN)));
		t.runAfterDelay(100, () -> t.assertTrue(money(me) == before, "three seconds are not enough"));
		t.runAfterDelay(190, () -> {
			t.assertValueEqual(money(me) - before, Kind.HAT.pay, "the pay");
			t.assertValueEqual(money(friend) - friends, 0L, "what the friend gets");
			t.assertTrue(kind(me) == null, "the mission is over");
			end(t, me, friend);
		});
	}

	@GameTest(maxTicks = 40) public void aRefusedMissionPaysNothing(GameTestHelper t) {
		ServerPlayer me = player(t, 2.5, 2.5), friend = player(t, 5.5, 5.5);
		long before = money(me);
		friend.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CARVED_PUMPKIN));
		Agency.start(me, Kind.HAT, friend.getUUID());
		Agency.refuse(me);
		Agency.refuse(me);
		t.runAfterDelay(20, () -> {
			t.assertTrue(money(me) == before && kind(me) == null, "nothing is paid and nothing goes on");
			end(t, me, friend);
		});
	}

	/** Needs the mixin of this part: if it is missing in fabric.mod.json, this test fails. */
	@GameTest(maxTicks = 60) public void onlyASnowballOfTheRightFriendCounts(GameTestHelper t) {
		ServerPlayer me = player(t, 4, 4), friend = player(t, 4, 7), other = player(t, 7, 4);
		long before = money(me);
		Agency.start(me, Kind.SNOWBALL, friend.getUUID());
		snowball(t, other, me);
		t.runAfterDelay(20, () -> {
			t.assertTrue(money(me) == before && kind(me) == Kind.SNOWBALL, "somebody else's snowball does not count");
			snowball(t, friend, me);
		});
		t.runAfterDelay(45, () -> {
			t.assertValueEqual(money(me) - before, Kind.SNOWBALL.pay, "the pay");
			end(t, me, friend, other);
		});
	}

	private static void snowball(GameTestHelper t, ServerPlayer from, ServerPlayer to) {
		Snowball ball = new Snowball(t.getLevel(), from, new ItemStack(Items.SNOWBALL));
		Vec3 aim = to.getBoundingBox().getCenter(), way = aim.subtract(from.getEyePosition());
		ball.setPos(aim.subtract(way.normalize().scale(1.5)));
		ball.shoot(way.x, way.y, way.z, 1, 0);
		t.getLevel().addFreshEntity(ball);
	}

	@GameTest(maxTicks = 120) public void anotherBedDoesNotChangeWhereSomebodyWakesUp(GameTestHelper t) {
		ServerPlayer me = player(t, 1.5, 6.5), friend = player(t, 6.5, 6.5);
		sign(t, friend, SIGN);
		// Far away from the sign, as their own bed would be.
		ServerPlayer.RespawnConfig own = new ServerPlayer.RespawnConfig(LevelData.RespawnData.of(t.getLevel().dimension(), t.absolutePos(new BlockPos(3, 2, 200)), 0, 0), true);
		me.setRespawnPosition(own, false);
		BlockPos foot = t.absolutePos(THING.above()), head = foot.north();
		int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
		t.getLevel().setBlock(foot, Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH).setValue(BedBlock.PART, BedPart.FOOT), quiet);
		t.getLevel().setBlock(head, Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH).setValue(BedBlock.PART, BedPart.HEAD), quiet);
		long before = money(me);
		Agency.start(me, Kind.BED, friend.getUUID());
		t.runAfterDelay(15, () -> {
			me.startSleeping(head);
			me.setRespawnPosition(new ServerPlayer.RespawnConfig(LevelData.RespawnData.of(t.getLevel().dimension(), head, 0, 0), false), false);
		});
		t.runAfterDelay(100, () -> {
			t.assertValueEqual(money(me) - before, Kind.BED.pay, "the pay");
			t.assertValueEqual(me.getRespawnConfig(), own, "where they wake up");
			me.stopSleeping();
			end(t, me, friend);
		});
	}

	@GameTest(maxTicks = 140) public void aClickOnABedChangesNothingAndTheOwnBedDoesNotCount(GameTestHelper t) {
		ServerPlayer me = player(t, 1.5, 6.5), friend = player(t, 6.5, 6.5), lodger = player(t, 6.5, 1.5);
		sign(t, friend, SIGN);
		BlockPos head = t.absolutePos(THING.above()).north();
		int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
		t.getLevel().setBlock(head.south(), Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH).setValue(BedBlock.PART, BedPart.FOOT), quiet);
		t.getLevel().setBlock(head, Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH).setValue(BedBlock.PART, BedPart.HEAD), quiet);
		ServerPlayer.RespawnConfig there = new ServerPlayer.RespawnConfig(LevelData.RespawnData.of(t.getLevel().dimension(), head, 0, 0), false);
		// This one has slept in that bed since before the mission: it is theirs.
		lodger.setRespawnPosition(there, false);
		me.setRespawnPosition(null, false);
		long mine = money(me), before = money(lodger);
		Agency.start(me, Kind.BED, friend.getUUID());
		Agency.start(lodger, Kind.BED, friend.getUUID());
		t.runAfterDelay(15, () -> { me.setRespawnPosition(there, false); lodger.startSleeping(head); });
		t.runAfterDelay(30, () -> t.assertTrue(me.getRespawnConfig() == null, "the click by day is taken back"));
		t.runAfterDelay(120, () -> {
			t.assertTrue(money(me) == mine && kind(me) == Kind.BED, "a click is not a night");
			t.assertTrue(money(lodger) == before && kind(lodger) == Kind.BED, "the own bed does not count");
			lodger.stopSleeping();
			Agency.refuse(me);
			Agency.refuse(lodger);
			t.assertValueEqual(lodger.getRespawnConfig(), there, "the bed of the lodger");
			end(t, me, friend, lodger);
		});
	}

	/** Five minutes. The one with the mission is in a tournament for a while and then goes offline; what they left keeps its time, and pays once. */
	@GameTest(maxTicks = 6600) public void whatStaysLongEnoughPaysOnceEvenIfItsOwnerHasLeft(GameTestHelper t) {
		ServerPlayer me = player(t, 3.5, 5.5), friend = player(t, 5.5, 5.5);
		sign(t, friend, SIGN);
		BlockPos chest = put(t, friend, Blocks.CHEST, THING);
		ChestBlockEntity inside = (ChestBlockEntity) t.getLevel().getBlockEntity(chest);
		Agency.start(me, Kind.COOKIES, friend.getUUID());
		me.gameMode.useItemOn(me, t.getLevel(), ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(chest), Direction.UP, chest, false));
		me.closeContainer();
		inside.setItem(0, new ItemStack(Items.COOKIE, 8));
		long before = money(me), stay = Kind.COOKIES.stay * Rules.SECOND;
		t.runAfterDelay(20, () -> { t.assertTrue(planted(me), "the cookies are in place"); AWAY.add(me.getUUID()); });
		t.runAfterDelay(320, () -> { AWAY.remove(me.getUUID()); server(t).getPlayerList().remove(me); });
		t.runAfterDelay(stay + 200, () -> t.assertTrue(money(me) == before && planted(me), "the time in the tournament does not count"));
		t.runAfterDelay(stay + 400, () -> t.assertValueEqual(money(me) - before, Kind.COOKIES.pay, "the pay"));
		t.runAfterDelay(stay + 500, () -> {
			long friends = money(friend);
			Agency.press(friend, -1, Optional.of(chest));
			t.assertTrue(money(friend) <= friends, "nothing is left to be caught");
			t.assertValueEqual(money(me) - before, Kind.COOKIES.pay, "the pay came once");
			end(t, friend);
		});
	}

	// ---- being caught ----

	@GameTest(maxTicks = 80) public void ofTwoWhoPressTogetherOneIsPaidAndNobodyIsFined(GameTestHelper t) {
		ServerPlayer me = player(t, 4.5, 2.5), first = player(t, 2.5, 5.5), second = player(t, 6.5, 5.5);
		Agency.start(me, Kind.HAT, first.getUUID());
		for (ServerPlayer p : List.of(first, second)) p.lookAt(Anchor.EYES, me.getEyePosition());
		long one = money(first), two = money(second);
		Agency.press(first, me.getId(), Optional.empty());
		Agency.press(second, me.getId(), Optional.empty());
		Agency.press(first, me.getId(), Optional.empty());
		t.assertValueEqual(money(first) - one, Rules.caughtPay(Kind.HAT.pay), "half of the pay for the first");
		t.assertValueEqual(money(second), two, "the money of the second");
		t.runAfterDelay(Rules.TWICE + 5, () -> {
			Agency.press(second, me.getId(), Optional.empty());
			t.assertValueEqual(two - money(second), Rules.FINE, "later it is a wrong suspicion again: the fine");
			end(t, me, first, second);
		});
	}

	@GameTest(maxTicks = 100) public void whoeverFindsTheDuckGetsHalfAndOnlyOnce(GameTestHelper t) {
		ServerPlayer me = player(t, 1.5, 6.5), friend = player(t, 5.5, 5.5);
		sign(t, friend, SIGN);
		Agency.start(me, Kind.DUCK, friend.getUUID());
		t.assertValueEqual(me.getInventory().countItem(Missions.DUCK.asItem()), 1, "ducks that came with the mission");
		BlockPos duck = put(t, me, Missions.DUCK, THING);
		t.assertTrue(planted(me), "the duck counts beside the sign");
		long mine = money(me), before = money(friend);
		t.runAfterDelay(20, () -> {
			Agency.press(friend, -1, Optional.of(duck));
			t.assertValueEqual(money(friend) - before, Rules.caughtPay(Kind.DUCK.pay), "half of the pay for the one who caught them");
			t.assertTrue(kind(me) == null, "the mission is over");
			Agency.press(friend, -1, Optional.of(duck));
			t.assertValueEqual(money(friend) - before, Rules.caughtPay(Kind.DUCK.pay), "the key pressed twice brings nothing more and costs nothing: the money");
		});
		t.runAfterDelay(80, () -> {
			Agency.press(friend, -1, Optional.of(duck));
			t.assertValueEqual(money(friend) - before, Rules.caughtPay(Kind.DUCK.pay) - Rules.FINE, "later the duck is only a duck: the money");
			t.assertValueEqual(money(me) - mine, 0L, "what the one with the mission gets");
			end(t, me, friend);
		});
	}

	@GameTest(maxTicks = 60) public void aDuckThatIsTakenAwayPaysNobody(GameTestHelper t) {
		ServerPlayer me = player(t, 1.5, 6.5), friend = player(t, 6.5, 6.5);
		sign(t, friend, SIGN);
		Agency.start(me, Kind.DUCK, friend.getUUID());
		BlockPos duck = put(t, me, Missions.DUCK, THING);
		long mine = money(me), before = money(friend);
		// With its owner beside it they may put it down again.
		t.getLevel().destroyBlock(duck, false);
		t.runAfterDelay(10, () -> {
			t.assertTrue(kind(me) == Kind.DUCK && !planted(me), "they may try again");
			put(t, me, Missions.DUCK, THING);
			t.assertTrue(planted(me), "it counts again");
			me.setPos(me.position().add(0, 20, 0));
			t.getLevel().destroyBlock(duck, false);
		});
		t.runAfterDelay(25, () -> {
			t.assertTrue(kind(me) == null, "somebody else has taken it: the mission is over");
			t.assertTrue(money(me) == mine && money(friend) == before, "nobody is paid");
			end(t, me, friend);
		});
	}

	@GameTest(maxTicks = 60) public void cookiesInAChestCanBeFound(GameTestHelper t) {
		ServerPlayer me = player(t, 3.5, 5.5), friend = player(t, 5.5, 5.5);
		sign(t, friend, SIGN);
		BlockPos chest = put(t, friend, Blocks.CHEST, THING);
		ChestBlockEntity inside = (ChestBlockEntity) t.getLevel().getBlockEntity(chest);
		inside.setItem(0, new ItemStack(Items.COOKIE, 5));
		Agency.start(me, Kind.COOKIES, friend.getUUID());
		me.gameMode.useItemOn(me, t.getLevel(), ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(chest), Direction.UP, chest, false));
		me.closeContainer();
		inside.setItem(1, new ItemStack(Items.COOKIE, 7));
		long before = money(friend);
		t.runAfterDelay(10, () -> {
			t.assertFalse(planted(me), "seven cookies are not eight, and those from before do not count");
			inside.setItem(2, new ItemStack(Items.COOKIE));
		});
		t.runAfterDelay(20, () -> {
			t.assertTrue(planted(me), "eight are");
			Agency.press(friend, -1, Optional.of(chest));
			t.assertValueEqual(money(friend) - before, Rules.caughtPay(Kind.COOKIES.pay), "half of the pay");
			end(t, me, friend);
		});
	}

	@GameTest public void aWrongPressCostsOnceAndNeverMoreThanSomebodyHas(GameTestHelper t) {
		ServerPlayer p = player(t, 2.5, 4.5), poor = player(t, 5.5, 4.5);
		Money.spend(server(t), poor.getUUID(), money(poor) - 20, "test");
		long before = money(p);
		p.lookAt(Anchor.EYES, poor.getEyePosition());
		poor.lookAt(Anchor.EYES, p.getEyePosition());
		Agency.press(p, poor.getId(), Optional.empty());
		t.assertValueEqual(before - money(p), Rules.FINE, "the fine");
		Agency.press(p, poor.getId(), Optional.empty());
		t.assertValueEqual(before - money(p), Rules.FINE, "while the key rests it costs nothing more: the fine");
		Agency.press(poor, p.getId(), Optional.empty());
		t.assertValueEqual(money(poor), 0L, "what is left of $20");
		end(t, p, poor);
	}

	/** Whether somebody points at somebody is decided by the server, not by what a changed game says. */
	@GameTest public void nobodyIsCaughtThroughAWallOrBehindTheBack(GameTestHelper t) {
		ServerPlayer me = player(t, 2.5, 4.5), hunter = player(t, 5.5, 4.5);
		Agency.start(me, Kind.HAT, hunter.getUUID());
		long before = money(hunter);
		hunter.lookAt(Anchor.EYES, hunter.getEyePosition().add(5, 0, 0));
		Agency.press(hunter, me.getId(), Optional.empty());
		t.assertTrue(kind(me) == Kind.HAT && money(hunter) == before, "looking away");
		hunter.lookAt(Anchor.EYES, me.getEyePosition());
		for (int y = 2; y < 6; y++) for (int z = 2; z < 7; z++) t.setBlock(4, y, z, Blocks.STONE);
		Agency.press(hunter, me.getId(), Optional.empty());
		t.assertTrue(kind(me) == Kind.HAT && money(hunter) == before, "through a wall");
		for (int y = 2; y < 6; y++) for (int z = 2; z < 7; z++) t.setBlock(4, y, z, Blocks.AIR);
		Agency.press(hunter, me.getId(), Optional.empty());
		t.assertTrue(kind(me) == null, "in plain sight they are caught");
		t.assertValueEqual(money(hunter) - before, Rules.caughtPay(Kind.HAT.pay), "half of the pay");
		end(t, me, hunter);
	}
}
