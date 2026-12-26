package dev.season.test.concerts;

import dev.season.concerts.Area;
import dev.season.concerts.Concerts;
import dev.season.concerts.Depot;
import dev.season.concerts.Msg;
import dev.season.concerts.Packing;
import dev.season.concerts.Placers;
import dev.season.concerts.TruckItem;
import dev.season.concerts.Trucks;
import dev.season.Season;
import dev.season.api.MoneyBags;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** The tour truck on a real server: nothing may get lost and nothing may be there twice, whatever happens. */
public class TruckTest {
	private static final int W = 4, H = 3, D = 3, BLOCKS = W * D + 9;
	private static final UUID ME = new UUID(7, 7);

	private static void check(GameTestHelper t, boolean ok, String what) { t.assertTrue(ok, net.minecraft.network.chat.Component.literal(what)); }
	private static MinecraftServer server(GameTestHelper t) { return t.getLevel().getServer(); }
	private static Area area(GameTestHelper t, int x, int y, int z) { BlockPos p = t.absolutePos(new BlockPos(x, y, z)); return Area.placed(p.getX(), p.getY(), p.getZ(), W, H, D, 0); }

	/** A small stage with a bit of everything: a floor, a large chest with things, a door, a jukebox, a sign, stairs, a ladder and a frame. */
	private static void stage(GameTestHelper t, int x, int y, int z) {
		ServerLevel level = t.getLevel();
		for (int i = 0; i < W; i++) for (int j = 0; j < D; j++) t.setBlock(new BlockPos(x + i, y, z + j), Blocks.OAK_PLANKS);
		BlockPos left = new BlockPos(x, y + 1, z), right = new BlockPos(x + 1, y + 1, z);
		t.setBlock(left, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.LEFT));
		t.setBlock(right, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.RIGHT));
		t.getBlockEntity(left, ChestBlockEntity.class).setItem(3, new ItemStack(Items.DIAMOND, 17));
		t.getBlockEntity(right, ChestBlockEntity.class).setItem(26, new ItemStack(Items.CAKE));
		for (BlockPos p : List.of(left, right)) Placers.set(t.getBlockEntity(p, ChestBlockEntity.class), ME);
		t.setBlock(new BlockPos(x + 3, y + 1, z), Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST));
		t.setBlock(new BlockPos(x + 3, y + 2, z), Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST).setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
		t.setBlock(new BlockPos(x, y + 1, z + 1), Blocks.JUKEBOX);
		JukeboxBlockEntity jukebox = t.getBlockEntity(new BlockPos(x, y + 1, z + 1), JukeboxBlockEntity.class);
		jukebox.setTheItem(new ItemStack(Items.MUSIC_DISC_CAT));
		// It holds something, so like a chest it only comes along if one has put it there.
		Placers.set(jukebox, ME);
		t.setBlock(new BlockPos(x + 1, y + 1, z + 2), Blocks.OAK_SIGN);
		SignBlockEntity sign = t.getBlockEntity(new BlockPos(x + 1, y + 1, z + 2), SignBlockEntity.class);
		sign.setText(sign.getFrontText().setMessage(1, net.minecraft.network.chat.Component.literal("Tonight")), true);
		t.setBlock(new BlockPos(x + 2, y + 1, z + 1), Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH));
		t.setBlock(new BlockPos(x + 2, y + 1, z + 2), Blocks.STONE);
		t.setBlock(new BlockPos(x + 3, y + 1, z + 2), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST));
		ItemFrame frame = new ItemFrame(level, t.absolutePos(new BlockPos(x + 2, y + 2, z + 2)), Direction.UP);
		frame.setItem(new ItemStack(Items.CLOCK), false);
		level.addFreshEntity(frame);
	}

	/** Everything in the stage after some quarter turns, by going back to where each block came from. */
	private static void same(GameTestHelper t, BlockPos corner, int turns, String when) {
		ServerLevel level = t.getLevel();
		check(t, count(t, corner, turns) == BLOCKS, when + ": " + count(t, corner, turns) + " blocks");
		check(t, at(t, corner, turns, 0, 1, 0).is(Blocks.CHEST) && at(t, corner, turns, 1, 1, 0).is(Blocks.CHEST), when + ": chests");
		ChestBlockEntity left = (ChestBlockEntity) level.getBlockEntity(pos(corner, turns, 0, 1, 0)), right = (ChestBlockEntity) level.getBlockEntity(pos(corner, turns, 1, 1, 0));
		check(t, left.getItem(3).is(Items.DIAMOND) && left.getItem(3).getCount() == 17 && right.getItem(26).is(Items.CAKE), when + ": what was in the chests");
		check(t, pos(corner, turns, 0, 1, 0).relative(ChestBlock.getConnectedDirection(left.getBlockState())).equals(pos(corner, turns, 1, 1, 0)), when + ": the halves of the chest belong together");
		check(t, ME.equals(Placers.of(left)), when + ": who placed the chest");
		check(t, ((JukeboxBlockEntity) level.getBlockEntity(pos(corner, turns, 0, 1, 1))).getTheItem().is(Items.MUSIC_DISC_CAT), when + ": the record");
		check(t, ((SignBlockEntity) level.getBlockEntity(pos(corner, turns, 1, 1, 2))).getFrontText().getMessage(1, false).getString().equals("Tonight"), when + ": the sign");
		check(t, at(t, corner, turns, 2, 1, 1).getValue(StairBlock.FACING) == Packing.rotation(turns).rotate(Direction.SOUTH), when + ": the stairs are turned");
		check(t, at(t, corner, turns, 3, 2, 0).getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER, when + ": the door");
		// The ladder still leans on its stone.
		check(t, pos(corner, turns, 3, 1, 2).relative(at(t, corner, turns, 3, 1, 2).getValue(LadderBlock.FACING).getOpposite()).equals(pos(corner, turns, 2, 1, 2)), when + ": the ladder");
		List<ItemFrame> frames = level.getEntitiesOfClass(ItemFrame.class, new AABB(pos(corner, turns, 2, 2, 2)));
		check(t, frames.size() == 1 && frames.getFirst().getItem().is(Items.CLOCK), when + ": the frame, there are " + frames.size());
	}
	private static BlockPos pos(BlockPos corner, int turns, int x, int y, int z) { return corner.offset(Area.turnX(x, z, W, D, turns), y, Area.turnZ(x, z, W, D, turns)); }
	private static BlockState at(GameTestHelper t, BlockPos corner, int turns, int x, int y, int z) { return t.getLevel().getBlockState(pos(corner, turns, x, y, z)); }
	private static int count(GameTestHelper t, BlockPos corner, int turns) {
		int n = 0;
		for (int x = 0; x < W; x++) for (int y = 0; y < H; y++) for (int z = 0; z < D; z++) if (!at(t, corner, turns, x, y, z).isAir()) n++;
		return n;
	}
	private static void nothingLiesAround(GameTestHelper t, String when) {
		AABB around = new AABB(t.absolutePos(BlockPos.ZERO)).inflate(9);
		check(t, t.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, around).isEmpty(), when + ": something was dropped");
	}
	private static Depot.Load pack(GameTestHelper t, Area a) {
		Packing.Report r = new Packing.Report();
		Depot.Load load = Packing.pack(t.getLevel(), a, ME, "Test", r);
		check(t, load != null, "packing works: " + r.problems + r.notes);
		return load;
	}
	private static void unfold(GameTestHelper t, Depot.Load load, BlockPos corner, int turns) {
		Packing.Report r = new Packing.Report();
		check(t, Packing.unfold(t.getLevel(), load, corner, turns, ME, r), "unfolding works: " + r.problems);
	}

	@GameTest(maxTicks = 100) public void everythingComesBackInEveryDirection(GameTestHelper t) {
		stage(t, 0, 1, 0);
		BlockPos corner = t.absolutePos(new BlockPos(0, 1, 0)), next = t.absolutePos(new BlockPos(2, 2, 2));
		same(t, corner, 0, "before");
		Area a = area(t, 0, 1, 0);
		for (int turns = 0; turns < 4; turns++) {
			Depot.Load load = pack(t, a);
			check(t, count(t, corner, 0) == 0, "nothing is left after packing");
			check(t, t.getLevel().getEntitiesOfClass(ItemFrame.class, new AABB(t.absolutePos(BlockPos.ZERO)).inflate(9)).isEmpty(), "the frame is packed, too");
			nothingLiesAround(t, "packed");
			Depot.confirm(server(t), load.id());
			unfold(t, Depot.get(load.id()), next, turns);
			same(t, next, turns, "turned " + turns);
			nothingLiesAround(t, "unfolded");
			Depot.confirm(server(t), load.id());
			check(t, Depot.get(load.id()) == null, "an unfolded load cannot be used again");
			// Back the other way for the next round.
			Depot.Load back = pack(t, Area.placed(next.getX(), next.getY(), next.getZ(), W, H, D, turns));
			Depot.confirm(server(t), back.id());
			unfold(t, Depot.get(back.id()), corner, -turns & 3);
			same(t, corner, 0, "and back from " + turns);
			Depot.confirm(server(t), back.id());
		}
		t.succeed();
	}

	/** Pictures and frames are saved in files of their own, so a stage has to be on the disk before it is packed again. */
	@GameTest(maxTicks = 60) public void aStageIsNotPackedAgainBeforeItIsSaved(GameTestHelper t) {
		stage(t, 0, 1, 0);
		Area a = area(t, 0, 1, 0);
		BlockPos corner = t.absolutePos(new BlockPos(0, 1, 0));
		Depot.Load load = pack(t, a);
		Packing.Report r = new Packing.Report();
		check(t, !Packing.unfold(t.getLevel(), load, corner, 0, ME, r) && count(t, corner, 0) == 0, "not out again before it is saved");
		Depot.confirm(server(t), load.id());
		unfold(t, Depot.get(load.id()), corner, 0);
		r = new Packing.Report();
		check(t, Packing.pack(t.getLevel(), a, ME, "Too soon", r) == null && !r.ok(), "not in again before it is saved");
		same(t, corner, 0, "untouched");
		Depot.confirm(server(t), load.id());
		Depot.Load again = pack(t, a);
		check(t, again.blocks() == BLOCKS && count(t, corner, 0) == 0, "a moment later it works");
		t.succeed();
	}

	@GameTest(maxTicks = 60) public void aTakenPlaceIsRefusedAndNothingChanges(GameTestHelper t) {
		stage(t, 0, 1, 0);
		Depot.Load load = pack(t, area(t, 0, 1, 0));
		Depot.confirm(server(t), load.id());
		BlockPos corner = t.absolutePos(new BlockPos(1, 1, 1));
		t.setBlock(new BlockPos(2, 1, 2), Blocks.GOLD_BLOCK);
		Packing.Report r = new Packing.Report();
		check(t, !Packing.unfold(t.getLevel(), Depot.get(load.id()), corner, 0, ME, r), "refused");
		check(t, r.marks.equals(List.of(t.absolutePos(new BlockPos(2, 1, 2)))), "it shows which block is in the way: " + r.marks);
		check(t, count(t, corner, 0) == 1, "only the gold is there");
		check(t, !Depot.busy(Depot.get(load.id())), "the load is still good");
		t.setBlock(new BlockPos(2, 1, 2), Blocks.AIR);
		unfold(t, Depot.get(load.id()), corner, 0);
		same(t, corner, 0, "afterwards");
		t.succeed();
	}

	@GameTest(maxTicks = 60) public void aCreatureInTheWayIsRefused(GameTestHelper t) {
		stage(t, 0, 1, 0);
		Depot.Load load = pack(t, area(t, 0, 1, 0));
		Depot.confirm(server(t), load.id());
		var pig = t.spawn(EntityType.PIG, new BlockPos(1, 1, 1));
		pig.setNoAi(true);
		BlockPos corner = t.absolutePos(new BlockPos(0, 1, 0));
		Packing.Report r = new Packing.Report();
		check(t, !Packing.unfold(t.getLevel(), Depot.get(load.id()), corner, 0, ME, r), "a pig would be stuck in the floor");
		pig.discard();
		unfold(t, Depot.get(load.id()), corner, 0);
		t.succeed();
	}

	@GameTest(maxTicks = 60) public void otherPeoplesChestsAndBedrockStay(GameTestHelper t) {
		stage(t, 0, 1, 0);
		Placers.set(t.getBlockEntity(new BlockPos(1, 2, 0), ChestBlockEntity.class), new UUID(1, 2));
		Placers.set(t.getBlockEntity(new BlockPos(0, 2, 1), JukeboxBlockEntity.class), new UUID(1, 2));
		t.setBlock(new BlockPos(3, 1, 1), Blocks.BEDROCK);
		t.setBlock(new BlockPos(3, 2, 1), Blocks.BARREL);
		BlockPos corner = t.absolutePos(new BlockPos(0, 1, 0));
		int before = count(t, corner, 0);
		Depot.Load load = pack(t, area(t, 0, 1, 0));
		// Both halves of the large chest, the jukebox with its record and the bedrock. An empty barrel belongs to nobody.
		check(t, count(t, corner, 0) == 4 && load.blocks() == before - 4, "four things stay, " + count(t, corner, 0) + " did");
		t.assertBlockPresent(Blocks.BEDROCK, new BlockPos(3, 1, 1));
		check(t, t.getBlockEntity(new BlockPos(0, 2, 0), ChestBlockEntity.class).getItem(3).getCount() == 17 && t.getBlockEntity(new BlockPos(1, 2, 0), ChestBlockEntity.class).getItem(26).is(Items.CAKE), "the chest still has everything");
		check(t, t.getBlockEntity(new BlockPos(0, 2, 1), JukeboxBlockEntity.class).getTheItem().is(Items.MUSIC_DISC_CAT), "and the jukebox its record");
		nothingLiesAround(t, "packed");
		t.succeed();
	}

	/** Whether a text is in every, or in any, chunk of an area as it was saved. */
	private static boolean saved(GameTestHelper t, Area a, String text, boolean every) {
		boolean all = true, any = false;
		for (int x = a.x0() >> 4; x <= a.x1() >> 4; x++) for (int z = a.z0() >> 4; z <= a.z1() >> 4; z++) {
			boolean there = t.getLevel().getChunkSource().chunkMap.read(new net.minecraft.world.level.ChunkPos(x, z)).join().map(c -> c.toString().contains(text)).orElse(false);
			all &= there;
			any |= there;
		}
		return every ? all : any;
	}

	/** The way a player does it, with the truck in the hand and the world really saved. A crash is only harmless because the marks are in the same file as the blocks. */
	@GameTest(maxTicks = 1200) public void packedAndUnfoldedByHand(GameTestHelper t) {
		stage(t, 0, 1, 0);
		ServerPlayer p = player(t, 5.5, 1, 5.5);
		String only = UUID.randomUUID().toString();
		ItemStack cake = new ItemStack(Items.CAKE);
		cake.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal(only));
		for (BlockPos at : List.of(new BlockPos(0, 2, 0), new BlockPos(1, 2, 0))) Placers.set(t.getBlockEntity(at, ChestBlockEntity.class), p.getUUID());
		Placers.set(t.getBlockEntity(new BlockPos(0, 2, 1), JukeboxBlockEntity.class), p.getUUID());
		t.getBlockEntity(new BlockPos(1, 2, 0), ChestBlockEntity.class).setItem(7, cake);
		Area a = area(t, 0, 1, 0);
		BlockPos corner = new BlockPos(a.x0(), a.y0(), a.z0()), far = new BlockPos(a.x1(), a.y1(), a.z1());
		ItemStack truck = new ItemStack(Concerts.TRUCK);
		p.setItemInHand(InteractionHand.MAIN_HAND, truck);
		Trucks.pack(new Msg.Pack(false, corner, far, "Show"), p);
		check(t, count(t, corner, 0) == BLOCKS && TruckItem.load(p.getMainHandItem()) == null, "looking changes nothing");
		Trucks.pack(new Msg.Pack(true, corner, far, "Show"), p);
		Depot.Load load = TruckItem.load(p.getMainHandItem());
		check(t, load != null && load.blocks() == BLOCKS && count(t, corner, 0) == 0, "it is in the truck");
		String in = load.journal().orElseThrow().mark().toString();
		Trucks.unfold(new Msg.Unfold(true, load.id(), corner, 0), p);
		check(t, count(t, corner, 0) == 0, "not out again right away");
		String[] out = {null};
		t.startSequence().thenWaitUntil(() -> check(t, saved(t, a, in, true) && !saved(t, a, only, false), "saved with the mark and without the blocks"))
			.thenWaitUntil(() -> check(t, !Depot.busy(Depot.get(load.id())), "tied down after a while")).thenExecute(() -> {
			Trucks.unfold(new Msg.Unfold(true, UUID.randomUUID(), corner, 0), p);
			check(t, count(t, corner, 0) == 0, "not another load than the one they have seen");
			Trucks.unfold(new Msg.Unfold(true, load.id(), corner, 0), p);
			check(t, count(t, corner, 0) == BLOCKS && !p.getMainHandItem().has(Concerts.CARGO), "it stands again and the truck is empty");
			out[0] = Depot.get(load.id()).journal().orElseThrow().mark().toString();
			Trucks.unfold(new Msg.Unfold(true, load.id(), corner.offset(0, 4, 0), 0), p);
			check(t, count(t, corner.offset(0, 4, 0), 0) == 0, "only once");
		}).thenWaitUntil(() -> check(t, saved(t, a, out[0], true) && saved(t, a, only, false), "saved with the mark and with the blocks")).thenWaitUntil(() -> check(t, Depot.get(load.id()) == null, "done after a while")).thenExecute(() -> {
			check(t, t.getBlockEntity(new BlockPos(1, 2, 0), ChestBlockEntity.class).getItem(7).getHoverName().getString().equals(only), "the cake is where it was");
			t.getLevel().getServer().saveEverything(true, false, false);
			nothingLiesAround(t, "in the end");
			server(t).getPlayerList().remove(p);
		}).thenWaitUntil(() -> check(t, !saved(t, a, out[0], false) && !saved(t, a, in, false), "no mark is left")).thenSucceed();
	}

	private static ServerPlayer player(GameTestHelper t, double x, double y, double z) {
		@SuppressWarnings("removal") ServerPlayer p = t.makeMockServerPlayerInLevel();
		Vec3 at = t.absoluteVec(new Vec3(x, y, z));
		p.snapTo(at.x, at.y, at.z, 0, 0);
		return p;
	}

	/** With real clicks: whoever puts down a chest or a jukebox can pack it, nobody else can. */
	@GameTest(maxTicks = 60) public void whatOnePlacesOneCanPack(GameTestHelper t) {
		ServerPlayer p = player(t, 3.5, 1, 5.5);
		List<BlockPos> ground = List.of(new BlockPos(2, 0, 2), new BlockPos(4, 0, 2));
		List<net.minecraft.world.level.block.Block> blocks = List.of(Blocks.CHEST, Blocks.JUKEBOX);
		for (int i = 0; i < 2; i++) {
			t.setBlock(ground.get(i), Blocks.STONE);
			BlockPos at = t.absolutePos(ground.get(i));
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(blocks.get(i)));
			p.gameMode.useItemOn(p, t.getLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at).add(0, .5, 0), Direction.UP, at, false));
			t.assertBlockPresent(blocks.get(i), ground.get(i).above());
		}
		t.runAfterDelay(2, () -> {
			t.getBlockEntity(new BlockPos(2, 1, 2), ChestBlockEntity.class).setItem(0, new ItemStack(Items.DIAMOND, 5));
			t.getBlockEntity(new BlockPos(4, 1, 2), JukeboxBlockEntity.class).setTheItem(new ItemStack(Items.MUSIC_DISC_CAT));
			BlockPos a = t.absolutePos(new BlockPos(2, 1, 2));
			Area both = new Area(a.getX(), a.getY(), a.getZ(), a.getX() + 2, a.getY(), a.getZ());
			Packing.Report r = new Packing.Report();
			check(t, Packing.pack(t.getLevel(), both, ME, "Not mine", r) == null && !r.ok(), "somebody else gets neither: " + r.notes);
			r = new Packing.Report();
			Depot.Load load = Packing.pack(t.getLevel(), both, p.getUUID(), "Mine", r);
			check(t, load != null && load.blocks() == 2, "both come along: " + r.problems + r.notes);
			server(t).getPlayerList().remove(p);
			t.succeed();
		});
	}

	/** The marks of the menu shine through the ground, so it may only tell what one can see anyway. */
	@GameTest(maxTicks = 60) public void theTruckDoesNotFindHiddenChests(GameTestHelper t) {
		for (int x = 0; x < 5; x++) for (int y = 0; y < 4; y++) for (int z = 0; z < 5; z++) t.setBlock(new BlockPos(x, y, z), Blocks.STONE);
		BlockPos stash = new BlockPos(2, 1, 2), a = t.absolutePos(BlockPos.ZERO);
		t.setBlock(stash, Blocks.CHEST);
		// A room around it, so it is not enough that a side of it is free.
		t.setBlock(stash.above(), Blocks.AIR);
		t.getBlockEntity(stash, ChestBlockEntity.class).setItem(0, new ItemStack(Items.DIAMOND));
		Placers.set(t.getBlockEntity(stash, ChestBlockEntity.class), new UUID(1, 2));
		ServerPlayer p = player(t, 2.5, 4, 2.5);
		Area all = new Area(a.getX(), a.getY(), a.getZ(), a.getX() + 4, a.getY() + 3, a.getZ() + 4);
		Packing.Report r = new Packing.Report(pos -> Packing.sees(p, pos));
		Packing.scan(t.getLevel(), all, p.getUUID(), r);
		check(t, r.ok() && r.marks.isEmpty() && r.notes.stream().noneMatch(n -> n.contains("Stays here: ")) && r.blocks == 99 && r.contents == 0, "nothing tells about the chest: " + r.marks + r.notes + r.blocks + ", " + r.contents);
		BlockPos chest = t.absolutePos(stash);
		r = new Packing.Report(pos -> Packing.sees(p, pos));
		Packing.scan(t.getLevel(), new Area(chest.getX(), chest.getY(), chest.getZ(), chest.getX(), chest.getY(), chest.getZ()), p.getUUID(), r);
		check(t, r.ok() && r.blocks == 1, "looking at every single block tells nothing either: " + r.problems);
		t.setBlock(new BlockPos(2, 3, 2), Blocks.AIR);
		r = new Packing.Report(pos -> Packing.sees(p, pos));
		Packing.scan(t.getLevel(), all, p.getUUID(), r);
		check(t, r.marks.equals(List.of(chest)) && r.notes.stream().anyMatch(n -> n.contains("Stays here: ")), "dug up it is named: " + r.marks + r.notes);
		check(t, Packing.pack(t.getLevel(), all, p.getUUID(), "Ground", r) != null && r.blocks == 97 && t.getBlockEntity(stash, ChestBlockEntity.class).getItem(0).is(Items.DIAMOND), "and it stays: " + r.blocks);
		server(t).getPlayerList().remove(p);
		t.succeed();
	}

	/** The robber has to carry them where everybody can see it. */
	@GameTest(maxTicks = 60) public void moneyBagsDoNotGoIntoATruck(GameTestHelper t) {
		ItemStack bag = new ItemStack(BuiltInRegistries.ITEM.getValue(Season.id("events_money_bag")));
		check(t, MoneyBags.is(bag), "there are money bags");
		stage(t, 0, 1, 0);
		BlockPos corner = t.absolutePos(new BlockPos(0, 1, 0));
		ItemFrame frame = t.getLevel().getEntitiesOfClass(ItemFrame.class, new AABB(t.absolutePos(new BlockPos(2, 3, 2)))).getFirst();
		frame.setItem(bag.copy(), false);
		Packing.Report r = new Packing.Report();
		check(t, Packing.pack(t.getLevel(), area(t, 0, 1, 0), ME, "Loot", r) == null && !r.ok(), "not in a frame");
		frame.setItem(new ItemStack(Items.CLOCK), false);
		t.setBlock(new BlockPos(3, 2, 1), Blocks.BARREL);
		BarrelBlockEntity barrel = t.getBlockEntity(new BlockPos(3, 2, 1), BarrelBlockEntity.class);
		barrel.setItem(4, bag.copy());
		Placers.set(barrel, ME);
		r = new Packing.Report();
		check(t, Packing.pack(t.getLevel(), area(t, 0, 1, 0), ME, "Loot", r) == null && !r.ok() && MoneyBags.is(barrel.getItem(4)), "not in a barrel");
		t.setBlock(new BlockPos(3, 2, 1), Blocks.AIR);
		same(t, corner, 0, "untouched");
		pack(t, area(t, 0, 1, 0));
		t.succeed();
	}

	@GameTest(maxTicks = 60) public void nothingIsCutInHalf(GameTestHelper t) {
		stage(t, 0, 1, 0);
		BlockPos p = t.absolutePos(new BlockPos(0, 1, 0));
		for (Area half : List.of(Area.placed(p.getX(), p.getY(), p.getZ(), 1, 3, 3, 0), Area.placed(p.getX(), p.getY(), p.getZ(), 4, 2, 3, 0))) {
			Packing.Report r = new Packing.Report();
			check(t, Packing.pack(t.getLevel(), half, ME, "Half", r) == null && !r.problems.isEmpty(), "the chest and the door would be cut: " + half.size());
		}
		same(t, p, 0, "untouched");
		Packing.Report r = new Packing.Report();
		Packing.scan(t.getLevel(), new Area(p.getX(), p.getY(), p.getZ(), p.getX() + 24, p.getY(), p.getZ()), ME, r);
		check(t, !r.ok(), "25 blocks are too many");
		t.succeed();
	}

	/** The world on disk can be older than the load. These are all four ways it can come back after a crash. */
	@GameTest(maxTicks = 200) public void aCrashDoublesAndLosesNothing(GameTestHelper t) {
		stage(t, 0, 1, 0);
		MinecraftServer server = server(t);
		ServerLevel level = t.getLevel();
		BlockPos corner = t.absolutePos(new BlockPos(0, 1, 0));
		Depot.Load load = pack(t, area(t, 0, 1, 0));
		UUID first = load.id();
		// 1. Packed, and the world was saved: everything is in the truck.
		Depot.reopen(first);
		check(t, Depot.busy(Depot.get(first)), "not to be used before it is settled");
		List<Depot.Load> second = new ArrayList<>();
		t.startSequence().thenWaitUntil(() -> check(t, Depot.get(first) != null && !Depot.busy(Depot.get(first)), "settled")).thenExecute(() -> {
			check(t, Depot.get(first).blocks() == BLOCKS && count(t, corner, 0) == 0, "all in the truck, " + Depot.get(first).blocks());
			// 2. Unfolded, and the world was saved: everything is in the world.
			unfold(t, Depot.get(first), corner, 0);
			Depot.reopen(first);
		}).thenWaitUntil(() -> check(t, Depot.get(first) == null, "settled")).thenExecute(() -> {
			same(t, corner, 0, "after unfolding");
			// 3. Packed, but the world was not saved: it still stands there.
			Depot.Load l = pack(t, area(t, 0, 1, 0));
			second.add(l);
			Depot.unmark(level, l.area(), l.journal().orElseThrow().mark());
			stage(t, 0, 1, 0);
			Depot.reopen(l.id());
		}).thenWaitUntil(() -> check(t, Depot.get(second.getFirst().id()) == null || !Depot.busy(Depot.get(second.getFirst().id())), "settled")).thenExecute(() -> {
			Depot.Load left = Depot.get(second.getFirst().id());
			// The frame was made anew by this test, so its old one counts as packed. No block does.
			check(t, left == null || left.blocks() == 0, "the truck has no block that is in the world, too: " + (left == null ? 0 : left.blocks()));
			if (left != null) Depot.archive(left.id());
			Depot.Load l = pack(t, area(t, 0, 1, 0));
			Depot.confirm(server, l.id());
			// 4. Unfolded, but the world was not saved: nothing stands there, the truck still has it.
			unfold(t, Depot.get(l.id()), corner, 0);
			Depot.Load going = Depot.get(l.id());
			for (int x = 0; x < W; x++) for (int y = H - 1; y >= 0; y--) for (int z = 0; z < D; z++) level.setBlock(corner.offset(x, y, z), Blocks.AIR.defaultBlockState(), 818);
			level.getEntitiesOfClass(ItemFrame.class, new AABB(corner).inflate(5)).forEach(net.minecraft.world.entity.Entity::discard);
			Depot.unmark(level, going.area(), going.journal().orElseThrow().mark());
			Depot.reopen(l.id());
			second.set(0, l);
		}).thenWaitUntil(() -> check(t, Depot.get(second.getFirst().id()) != null && !Depot.busy(Depot.get(second.getFirst().id())), "settled")).thenExecute(() -> {
			Depot.Load l = Depot.get(second.getFirst().id());
			check(t, l.blocks() == BLOCKS, "everything is in the truck again: " + l.blocks());
			unfold(t, l, corner, 0);
			same(t, corner, 0, "in the end");
		}).thenSucceed();
	}

	/** After a crash, with a mod missing: nobody can say where the blocks are, so the load has to wait for the mod, whatever is saved meanwhile. */
	@GameTest(maxTicks = 400) public void whatCannotBeSortedOutStaysClosed(GameTestHelper t) throws java.io.IOException {
		stage(t, 0, 1, 0);
		MinecraftServer server = server(t);
		BlockPos corner = t.absolutePos(new BlockPos(0, 1, 0));
		Depot.Load load = pack(t, area(t, 0, 1, 0));
		Depot.confirm(server, load.id());
		unfold(t, Depot.get(load.id()), corner, 0);
		java.nio.file.Path file = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("season_concerts").resolve(load.id() + ".nbt");
		byte[] good = java.nio.file.Files.readAllBytes(file);
		var bad = net.minecraft.nbt.NbtIo.readCompressed(file, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
		bad.getCompoundOrEmpty("freight").getListOrEmpty("palette").getCompoundOrEmpty(0).putString("Name", "a_missing_mod:lamp");
		net.minecraft.nbt.NbtIo.writeCompressed(bad, file);
		Depot.reopen(load.id());
		t.startSequence().thenIdle(20).thenExecute(() -> server.saveEverything(true, true, false)).thenIdle(30).thenExecute(() -> {
			check(t, Depot.get(load.id()) != null && Depot.busy(Depot.get(load.id())) && java.nio.file.Files.exists(file), "still closed, and still there");
			try { java.nio.file.Files.write(file, good); } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
			Depot.reopen(load.id());
		}).thenWaitUntil(() -> check(t, Depot.get(load.id()) == null, "sorted out when the mod is back")).thenExecute(() -> same(t, corner, 0, "it stood there all the time")).thenSucceed();
	}

	/** The file of an unfolded stage cannot be put aside right now, for example because a virus scanner reads it. After a restart it would be there twice if its marks were gone. */
	@GameTest(maxTicks = 200) public void aBlockedFileDoublesNothing(GameTestHelper t) throws java.io.IOException {
		stage(t, 0, 1, 0);
		MinecraftServer server = server(t);
		BlockPos corner = t.absolutePos(new BlockPos(0, 1, 0));
		Depot.Load load = pack(t, area(t, 0, 1, 0));
		Depot.confirm(server, load.id());
		unfold(t, Depot.get(load.id()), corner, 0);
		// A folder with something in it stands where the file should go.
		java.nio.file.Path blocked = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("season_concerts").resolve("unfolded").resolve(load.id() + ".nbt");
		java.nio.file.Files.createDirectories(blocked.resolve("in the way"));
		Depot.confirm(server, load.id());
		check(t, Depot.get(load.id()) != null && Depot.get(load.id()).leaving(), "not forgotten");
		java.nio.file.Files.delete(blocked.resolve("in the way"));
		java.nio.file.Files.delete(blocked);
		Depot.reopen(load.id());
		t.startSequence().thenWaitUntil(() -> check(t, Depot.get(load.id()) == null || !Depot.busy(Depot.get(load.id())), "sorted out")).thenExecute(() -> {
			check(t, Depot.get(load.id()) == null, "it stands in the world, so it is not in the truck, too");
			same(t, corner, 0, "it stands there once");
		}).thenSucceed();
	}

	@GameTest(maxTicks = 60) public void aCopiedTruckIsEmpty(GameTestHelper t) {
		stage(t, 0, 1, 0);
		Depot.Load load = pack(t, area(t, 0, 1, 0));
		Depot.confirm(server(t), load.id());
		load = Depot.get(load.id());
		ItemStack truck = new ItemStack(Concerts.TRUCK);
		truck.set(Concerts.CARGO, new TruckItem.Cargo(load.id(), load.issue(), "Test", W, H, D, load.blocks()));
		ItemStack copy = truck.copy();
		check(t, TruckItem.load(truck) != null && TruckItem.load(copy) != null, "both name the load");
		unfold(t, load, t.absolutePos(new BlockPos(0, 1, 0)), 0);
		check(t, TruckItem.load(copy) == null, "the copy is empty as soon as the stage stands");
		t.succeed();
	}
}
