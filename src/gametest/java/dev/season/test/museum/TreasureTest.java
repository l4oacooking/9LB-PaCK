package dev.season.test.museum;

import dev.season.Season;
import dev.season.api.Away;
import dev.season.api.Give;
import dev.season.api.MoneyBags;
import dev.season.museum.Hunt;
import dev.season.museum.Hunts;
import dev.season.museum.Land;
import dev.season.museum.Museum;
import dev.season.museum.TreasureBlock;
import dev.season.museum.TreasureEntity;
import dev.season.museum.TreasureMapItem;
import dev.season.museum.TreasureMenu;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Treasure hunts on a real server. Each test runs within a tick. */
public class TreasureTest {
	private static final BlockPos AT = new BlockPos(3, 2, 3);
	/** Players who count as being in a tournament. */
	private static final Set<UUID> GONE = new HashSet<>();
	static { Away.when(p -> GONE.contains(p.getUUID())); }

	private static MinecraftServer server(GameTestHelper t) { return t.getLevel().getServer(); }
	private static ServerPlayer player(GameTestHelper t) {
		ServerPlayer p = t.makeMockServerPlayerInLevel();
		p.setGameMode(GameType.SURVIVAL);
		p.setPos(Vec3.atBottomCenterOf(t.absolutePos(AT).north()));
		p.getInventory().clearContent();
		return p;
	}
	private static void with(GameTestHelper t, BiConsumer<ServerPlayer, ServerPlayer> what) {
		ServerPlayer anna = player(t), ben = player(t);
		try { what.accept(anna, ben); } finally {
			GONE.removeAll(Set.of(anna.getUUID(), ben.getUUID()));
			for (ServerPlayer p : List.of(anna, ben)) { p.closeContainer(); if (server(t).getPlayerList().getPlayer(p.getUUID()) != null) server(t).getPlayerList().remove(p); }
			for (BlockPos at : List.of(AT, AT.east(2))) t.getLevel().removeBlock(t.absolutePos(at), false);
			lying(t).forEach(ItemEntity::discard);
		}
		t.succeed();
	}

	private static int has(ServerPlayer p, Item item) { return p.getInventory().countItem(item); }
	private static List<ItemEntity> lying(GameTestHelper t) { return t.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(t.absolutePos(AT)).inflate(5)); }
	private static void works(GameTestHelper t, String problem) { t.assertTrue(problem == null, "should work, but: " + problem); }
	private static void fails(GameTestHelper t, String problem, String with) { t.assertTrue(problem != null && problem.contains(with), "should fail with \"" + with + "\", but: " + problem); }

	private static TreasureEntity chest(GameTestHelper t, ServerPlayer owner) {
		BlockPos pos = t.absolutePos(AT);
		BlockState s = Museum.CHEST.defaultBlockState();
		t.getLevel().setBlock(pos, s, 3);
		Museum.CHEST.setPlacedBy(t.getLevel(), pos, s, owner, new ItemStack(Museum.CHEST));
		return (TreasureEntity) t.getLevel().getBlockEntity(pos);
	}
	/** Opens it with an empty hand, shift-clicks 5 diamonds in and draws the map. */
	private static TreasureEntity buried(GameTestHelper t, ServerPlayer owner, String title) {
		TreasureEntity be = chest(t, owner);
		owner.getInventory().setItem(9, new ItemStack(Items.DIAMOND, 5));
		t.useBlock(AT, owner);
		t.assertTrue(owner.containerMenu instanceof TreasureMenu, "the owner sees the inside");
		owner.containerMenu.quickMoveStack(owner, TreasureEntity.SLOTS);
		t.assertValueEqual(be.stock().countItem(Items.DIAMOND), 5, "diamonds in the chest");
		works(t, Hunts.bury(owner, title, "Look where the sun sets.", true));
		return be;
	}
	private static ItemStack map(GameTestHelper t, ServerPlayer p) {
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(Museum.TREASURE_MAP)) return p.getInventory().removeItemNoUpdate(i);
		throw t.assertionException("no map in the bag");
	}
	private static boolean locked(GameTestHelper t) { return t.getLevel().getBlockState(t.absolutePos(AT)).getValue(TreasureBlock.LOCKED); }

	@GameTest public void whoHasTheMapFindsTheTreasure(GameTestHelper t) {
		with(t, (anna, ben) -> {
			TreasureEntity be = buried(t, anna, "  Old   Tom's gold ");
			int id = be.hunt();
			Hunt h = Hunts.get(server(t), id);
			t.assertTrue(locked(t) && h.open() && h.title().equals("Old Tom's gold"), "locked, with a tidy name");
			t.assertTrue(!(anna.containerMenu instanceof TreasureMenu), "the menu is closed");
			t.assertValueEqual(h.mark().x() > 25 && h.mark().x() < 55 && h.mark().y() > 25 && h.mark().y() < 55, true, "the X is on the map");
			Land land = Hunts.land(server(t), id);
			t.assertTrue(land.known() > 0 && land.ground((int) h.mark().x(), (int) h.mark().y()) != Land.Ground.UNKNOWN, "and the land around it is drawn");
			t.assertValueEqual(has(anna, Items.DIAMOND), 0, "diamonds left with the owner");

			t.useBlock(AT, ben);
			t.assertTrue(!(ben.containerMenu instanceof TreasureMenu) && h.open(), "nothing without the map");
			BlockPos pos = be.getBlockPos();
			t.assertTrue(t.getLevel().getBlockState(pos).getDestroyProgress(ben, t.getLevel(), pos) == 0, "nor with a pickaxe");
			fails(t, Hunts.takeBack(ben, pos), "whoever hid it");

			ItemStack map = map(t, anna);
			t.assertValueEqual(map.get(Museum.MAP).hunt(), id, "number on the map");
			ItemStack other = new ItemStack(Museum.TREASURE_MAP);
			other.set(Museum.MAP, new TreasureMapItem.Paper(id + 1000, "Another", "Nobody"));
			ben.getInventory().setItem(20, other);
			t.useBlock(AT, ben);
			t.assertTrue(locked(t), "nor with the map of another treasure");
			ben.getInventory().setItem(21, map);
			GONE.add(ben.getUUID());
			t.useBlock(AT, ben);
			t.assertTrue(locked(t), "nor during a tournament");
			GONE.remove(ben.getUUID());
			t.useBlock(AT, ben);
			t.assertTrue(!locked(t) && ben.containerMenu instanceof TreasureMenu, "with the map it opens");
			ben.containerMenu.quickMoveStack(ben, 0);
			t.assertValueEqual(has(ben, Items.DIAMOND), 5, "diamonds of the finder");
			Hunt done = Hunts.get(server(t), id);
			t.assertTrue(done.state() == Hunt.State.FOUND && done.found().orElseThrow().who().equals(ben.getUUID()), "the app knows who");
			t.assertTrue(done.found().get().things().size() == 1 && done.found().get().things().getFirst().getCount() == 5, "and what: " + done.found().get().things());
			ben.closeContainer();
			t.useBlock(AT, anna);
			t.assertTrue(!(anna.containerMenu instanceof TreasureMenu), "the chest is the finder's now");
			fails(t, Hunts.takeBack(anna, pos), "no treasure");
		});
	}

	@GameTest public void takingItBackMakesTheMapWorthless(GameTestHelper t) {
		with(t, (anna, ben) -> {
			TreasureEntity be = buried(t, anna, "");
			int id = be.hunt();
			t.assertTrue(!Hunts.get(server(t), id).title().isEmpty(), "a hunt without a name gets one");
			ben.getInventory().setItem(5, map(t, anna));
			anna.setPos(anna.position().add(0, 30, 0));
			fails(t, Hunts.takeBack(anna, be.getBlockPos()), "too far");
			anna.setPos(anna.position().add(0, -30, 0));
			works(t, Hunts.takeBack(anna, be.getBlockPos()));
			t.assertTrue(!locked(t) && anna.containerMenu instanceof TreasureMenu && Hunts.get(server(t), id).state() == Hunt.State.TAKEN_BACK, "open again");
			t.assertValueEqual(be.stock().countItem(Items.DIAMOND), 5, "diamonds still inside");
			t.useBlock(AT, ben);
			t.assertTrue(!(ben.containerMenu instanceof TreasureMenu), "the map opens nothing any more");
			// The same chest can be buried again, and the old map does not fit.
			works(t, Hunts.bury(anna, "Again", "", false));
			t.assertTrue(be.hunt() != id && Hunts.get(server(t), be.hunt()).walk().isEmpty(), "a new hunt, without the way");
			t.useBlock(AT, ben);
			t.assertTrue(locked(t), "locked for the old map");
		});
	}

	@GameTest public void nothingIsLostWhenItIsDugUpOrBlownUp(GameTestHelper t) {
		with(t, (anna, ben) -> {
			for (boolean open : new boolean[] { false, true }) {
				anna.getInventory().clearContent();
				TreasureEntity be = buried(t, anna, "Here");
				int id = be.hunt();
				if (open) works(t, Hunts.takeBack(anna, be.getBlockPos()));
				t.getLevel().destroyBlock(t.absolutePos(AT), true);
				t.assertValueEqual(has(anna, Items.DIAMOND), 5, "diamonds back with the owner" + (open ? " while the menu was open" : ""));
				t.assertTrue(lying(t).stream().noneMatch(e -> e.getItem().is(Items.DIAMOND)), "none on the floor");
				t.assertValueEqual((int) lying(t).stream().filter(e -> e.getItem().is(Museum.CHEST.asItem())).count(), 1, "chests dropped");
				t.assertTrue(Hunts.get(server(t), id).state() == Hunt.State.TAKEN_BACK, "the hunt is over");
				t.assertTrue(anna.containerMenu.slots.isEmpty() || !(anna.containerMenu instanceof TreasureMenu) || !anna.containerMenu.stillValid(anna), "the menu is not valid any more");
				anna.closeContainer();
				lying(t).forEach(ItemEntity::discard);
			}
			t.assertTrue(Museum.CHEST.getExplosionResistance() > 1_000_000 && Museum.PEDESTAL.getExplosionResistance() > 1_000_000, "no explosion opens it");
		});
	}

	@GameTest(maxTicks = 200) public void theTreasureWaitsForAnOwnerWhoIsNotThere(GameTestHelper t) {
		ServerPlayer anna = player(t);
		int id = buried(t, anna, "Far away").hunt();
		GONE.add(anna.getUUID());
		t.getLevel().destroyBlock(t.absolutePos(AT), false);
		t.assertTrue(lying(t).isEmpty() && has(anna, Items.DIAMOND) == 0, "not on the floor and not in the bag of somebody in a tournament");
		t.assertTrue(Hunts.get(server(t), id).state() == Hunt.State.TAKEN_BACK, "the hunt is over");
		t.runAfterDelay(45, () -> {
			t.assertValueEqual(has(anna, Items.DIAMOND), 0, "diamonds during the tournament");
			GONE.remove(anna.getUUID());
			// Long enough for them to come twice.
			t.runAfterDelay(65, () -> {
				t.assertValueEqual(has(anna, Items.DIAMOND), 5, "diamonds afterwards");
				server(t).getPlayerList().remove(anna);
				t.succeed();
			});
		});
	}

	/** After a crash, or when somebody copies a piece of the world: a second chest with the same number in its lock. */
	@GameTest public void aMapOpensOnlyTheRealChest(GameTestHelper t) {
		with(t, (anna, ben) -> {
			TreasureEntity be = buried(t, anna, "The real one");
			int id = be.hunt();
			BlockPos wrong = AT.east(2), pos = t.absolutePos(wrong);
			t.getLevel().setBlock(pos, be.getBlockState(), 3);
			t.getLevel().setBlockEntity(BlockEntity.loadStatic(pos, be.getBlockState(), be.saveWithFullMetadata(t.getLevel().registryAccess()), t.getLevel().registryAccess()));
			TreasureEntity copy = (TreasureEntity) t.getLevel().getBlockEntity(pos);
			t.assertTrue(copy.hunt() == id && copy != be, "it looks the same");
			ben.getInventory().setItem(5, map(t, anna));
			t.useBlock(wrong, ben);
			t.assertTrue(copy.hunt() == id && !(ben.containerMenu instanceof TreasureMenu), "the map does not open the copy");
			works(t, Hunts.takeBack(anna, pos));
			anna.closeContainer();
			t.assertTrue(Hunts.get(server(t), id).open(), "whatever happens to the copy, the hunt goes on");
			t.getLevel().destroyBlock(pos, false);
			t.assertTrue(Hunts.get(server(t), id).open(), "also when it is broken");
			t.useBlock(AT, ben);
			t.assertTrue(ben.containerMenu instanceof TreasureMenu && Hunts.get(server(t), id).state() == Hunt.State.FOUND, "and the real one opens");
			t.assertValueEqual(be.stock().countItem(Items.DIAMOND), 5, "diamonds in it");
		});
	}

	@GameTest public void aFullBagAndADeadPlayer(GameTestHelper t) {
		with(t, (anna, ben) -> {
			TreasureEntity be = chest(t, anna);
			be.stock().setItem(0, new ItemStack(Items.DIAMOND, 5));
			for (int i = 0; i < 36; i++) anna.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
			t.useBlock(AT, anna);
			works(t, Hunts.bury(anna, "Full", "", true));
			t.assertTrue(has(anna, Museum.TREASURE_MAP) == 0, "no room for the map");
			t.assertTrue(lying(t).stream().noneMatch(e -> e.getItem().is(Museum.TREASURE_MAP)), "none on the floor, where anybody could take it");
			t.assertValueEqual(Give.waiting(server(t), anna.getUUID()), 1, "maps that wait for room");
			works(t, Hunts.takeBack(anna, be.getBlockPos()));
			anna.containerMenu.quickMoveStack(anna, 0);
			t.assertValueEqual(be.stock().countItem(Items.DIAMOND), 5, "diamonds stay inside if there is no room for them");
			anna.setHealth(0);
			t.assertTrue(!anna.containerMenu.stillValid(anna), "a dead player takes nothing out");
			fails(t, Hunts.bury(anna, "x", "", true), "chest first");
			t.assertValueEqual(be.hunt(), 0, "and buries nothing");
		});
	}

	/** In and locked within one tick, before anybody notices: nobody could get at the bag any more. */
	@GameTest public void aMoneyBagCannotBeBuried(GameTestHelper t) {
		with(t, (anna, ben) -> {
			TreasureEntity be = chest(t, anna);
			ItemStack bag = new ItemStack(BuiltInRegistries.ITEM.getValue(Season.id("events_money_bag")));
			t.assertTrue(MoneyBags.is(bag), "a bag of the money cart: " + bag);
			anna.getInventory().setItem(9, bag);
			t.useBlock(AT, anna);
			anna.containerMenu.quickMoveStack(anna, TreasureEntity.SLOTS);
			t.assertTrue(be.stock().isEmpty() && !anna.containerMenu.getSlot(0).mayPlace(bag), "it does not go in");
			t.assertTrue(MoneyBags.carries(anna), "and is still in the pockets");
			fails(t, Hunts.bury(anna, "x", "", true), "treasure into it");
		});
	}

	@GameTest public void whatCannotBeBuried(GameTestHelper t) {
		with(t, (anna, ben) -> {
			fails(t, Hunts.bury(anna, "x", "", true), "chest first");
			TreasureEntity be = chest(t, anna);
			t.useBlock(AT, ben);
			t.assertTrue(!(ben.containerMenu instanceof TreasureMenu), "a stranger does not look into an open chest");
			t.useBlock(AT, anna);
			fails(t, Hunts.bury(anna, "x", "", true), "treasure into it");
			be.stock().setItem(0, new ItemStack(Items.APPLE));
			GONE.add(anna.getUUID());
			fails(t, Hunts.bury(anna, "x", "", true), "tournament");
			GONE.remove(anna.getUUID());
			anna.setPos(anna.position().add(0, 30, 0));
			fails(t, Hunts.bury(anna, "x", "", true), "chest first");
			anna.setPos(anna.position().add(0, -30, 0));
			t.assertTrue(be.hunt() == 0 && has(anna, Museum.TREASURE_MAP) == 0, "no map so far");
			works(t, Hunts.bury(anna, "x".repeat(90), "y".repeat(500), true));
			Hunt h = Hunts.get(server(t), be.hunt());
			t.assertTrue(h.title().length() == Hunts.TITLE && h.riddle().length() == Hunts.RIDDLE, "long texts are cut");
			fails(t, Hunts.bury(anna, "x", "", true), "chest first");
			t.assertValueEqual(has(anna, Museum.TREASURE_MAP), 1, "maps");
		});
	}

	@GameTest public void aHopperCannotEmptyIt(GameTestHelper t) {
		with(t, (anna, ben) -> {
			TreasureEntity be = chest(t, anna);
			be.stock().setItem(0, new ItemStack(Items.APPLE));
			t.getLevel().setBlock(t.absolutePos(AT).below(), Blocks.HOPPER.defaultBlockState(), 3);
			t.assertTrue(HopperBlockEntity.getContainerAt(t.getLevel(), be.getBlockPos()) == null, "a hopper finds nothing to take from");
			t.getLevel().removeBlock(t.absolutePos(AT).below(), false);
		});
	}

	@GameTest public void lookingAtTheMapIsRemembered(GameTestHelper t) {
		with(t, (anna, ben) -> {
			int id = buried(t, anna, "Seen").hunt();
			ItemStack map = map(t, anna);
			ben.setItemInHand(InteractionHand.MAIN_HAND, map);
			map.use(t.getLevel(), ben, InteractionHand.MAIN_HAND);
			map.use(t.getLevel(), ben, InteractionHand.MAIN_HAND);
			t.assertValueEqual(Hunts.get(server(t), id).seen().size(), 2, "people who know the map");
			t.assertTrue(Hunts.holds(ben, id) && !Hunts.holds(anna, id), "who holds it");
		});
	}
}
