package dev.season.test.market;

import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Give;
import dev.season.api.Money;
import dev.season.market.Deal;
import dev.season.market.DisplayBlock;
import dev.season.market.Goods;
import dev.season.market.Group;
import dev.season.market.LicenceDesk;
import dev.season.market.Licences;
import dev.season.market.Market;
import dev.season.market.MarketNet.Act;
import dev.season.market.MarketNet.Paper;
import dev.season.market.StallBlock;
import dev.season.market.StallEntity;
import dev.season.market.StallMenu;
import dev.season.market.Stalls;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The market on a real server. Licences belong to the whole world, so every test sells goods of a group of its own; all but one run within a tick. */
public class MarketTest {
	private static final BlockPos AT = new BlockPos(3, 1, 3);

	private static MinecraftServer server(GameTestHelper t) { return t.getLevel().getServer(); }
	private static long money(GameTestHelper t, ServerPlayer p) { return Money.balance(server(t), p.getUUID()); }

	/** A player with this much money and empty pockets, in front of the stall. */
	private static ServerPlayer player(GameTestHelper t, long money) {
		ServerPlayer p = t.makeMockServerPlayerInLevel();
		p.setGameMode(GameType.SURVIVAL);
		p.setPos(Vec3.atBottomCenterOf(t.absolutePos(AT).north()));
		p.getInventory().clearContent();
		long has = money(t, p);
		if (money > has) Money.earn(server(t), p.getUUID(), money - has, Money.Source.REFUND, "Test");
		if (money < has) Money.spend(server(t), p.getUUID(), has - money, "Test");
		return p;
	}
	private static void leave(GameTestHelper t, ServerPlayer... players) {
		for (ServerPlayer p : players) {
			for (Group g : Group.values()) LicenceDesk.act(p, new Paper(Act.GIVE_UP, g, 0, Optional.empty()));
			if (server(t).getPlayerList().getPlayer(p.getUUID()) != null) server(t).getPlayerList().remove(p);
		}
	}

	private static String act(ServerPlayer p, Act act, Group g, long amount, ServerPlayer friend) { return LicenceDesk.act(p, new Paper(act, g, amount, Optional.ofNullable(friend).map(ServerPlayer::getUUID))); }
	private static void works(GameTestHelper t, String problem) { t.assertTrue(problem == null, "should work, but: " + problem); }
	private static void fails(GameTestHelper t, String problem, String with) { t.assertTrue(problem != null && problem.contains(with), "should fail with \"" + with + "\", but: " + problem); }

	private static StallEntity stall(GameTestHelper t, ServerPlayer owner) {
		BlockPos pos = t.absolutePos(AT);
		BlockState s = Market.STALL.defaultBlockState();
		t.getLevel().setBlock(pos, s, 3);
		Market.STALL.setPlacedBy(t.getLevel(), pos, s, owner, new ItemStack(Market.STALL));
		return (StallEntity) t.getLevel().getBlockEntity(pos);
	}

	/** The owner right-clicks, shift-clicks these stacks in, types the price and closes it. */
	private static StallEntity filled(GameTestHelper t, ServerPlayer owner, int amount, long price, ItemStack... goods) {
		StallEntity be = stall(t, owner);
		for (int i = 0; i < goods.length; i++) owner.getInventory().setItem(9 + i, goods[i]);
		t.useBlock(AT, owner);
		t.assertTrue(owner.containerMenu instanceof StallMenu, "the owner sees the stock");
		for (int i = 0; i < goods.length; i++) owner.containerMenu.quickMoveStack(owner, StallEntity.SLOTS + i);
		works(t, Stalls.price(owner, amount, price));
		owner.closeContainer();
		return be;
	}

	private static int has(Inventory bag, Item item) { return bag.countItem(item); }
	private static List<ItemEntity> lying(GameTestHelper t) { return t.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(t.absolutePos(AT)).inflate(4)); }
	private static int lying(GameTestHelper t, Item item) { return lying(t).stream().filter(e -> e.getItem().is(item)).mapToInt(e -> e.getItem().getCount()).sum(); }
	private static Optional<Stalls.Entry> listed(GameTestHelper t) { return Stalls.all(server(t)).stream().filter(e -> e.at().equals(GlobalPos.of(t.getLevel().dimension(), t.absolutePos(AT)))).findFirst(); }

	@GameTest public void buyingMovesGoodsAndMoneyWhileTheOwnerIsAway(GameTestHelper t) {
		ServerPlayer owner = player(t, 0), buyer = player(t, 1000);
		try {
			works(t, act(owner, Act.TAKE, Group.FOOD, 0, null));
			StallEntity be = filled(t, owner, 16, 50, new ItemStack(Items.BREAD, 64), new ItemStack(Items.BREAD, 36));
			t.assertValueEqual(be.count(), 100, "bread in the stall");
			t.assertValueEqual(has(owner.getInventory(), Items.BREAD), 0, "bread left with the owner");
			t.assertValueEqual(listed(t).orElseThrow().count(), 100, "bread in the app");
			server(t).getPlayerList().remove(owner);
			works(t, Stalls.buy(buyer, be.getBlockPos(), be.revision(), 5));
			t.assertValueEqual(has(buyer.getInventory(), Items.BREAD), 80, "bread bought");
			t.assertValueEqual(be.count(), 20, "bread left");
			t.assertValueEqual(money(t, buyer), 750L, "the buyer's money");
			t.assertValueEqual(money(t, owner), 250L, "the owner's money");
			fails(t, Stalls.buy(buyer, be.getBlockPos(), be.revision(), 2), "only 1 pack");
			works(t, Stalls.buy(buyer, be.getBlockPos(), be.revision(), 1));
			fails(t, Stalls.buy(buyer, be.getBlockPos(), be.revision(), 1), "Sold out");
			t.assertValueEqual(be.count() + has(buyer.getInventory(), Items.BREAD), 100, "all bread");
			t.assertValueEqual(money(t, buyer) + money(t, owner), 1000L, "all money");
			t.assertValueEqual(listed(t).orElseThrow().count(), 4, "bread in the app after the sale");
		} finally { leave(t, owner, buyer); }
		t.succeed();
	}

	/** The game saves blocks within seconds but money every few minutes. After a crash both have to be from the same moment. */
	@GameTest public void aCrashBetweenGoodsAndMoneyLosesNothing(GameTestHelper t) {
		ServerPlayer owner = player(t, 0), buyer = player(t, 1000);
		try {
			StallEntity be = filled(t, owner, 10, 5, new ItemStack(Items.FLINT, 64), new ItemStack(Items.FLINT, 36));
			works(t, Stalls.buy(buyer, be.getBlockPos(), be.revision(), 1));
			works(t, Stalls.buy(buyer, be.getBlockPos(), be.revision(), 7));
			t.assertValueEqual(be.count(), 20, "flint after two sales");
			t.assertValueEqual(listed(t).orElseThrow().sales(), 2L, "sales written down beside the money");
			// The block comes back from the disk as it was after both sales.
			var tag = be.saveWithFullMetadata(t.getLevel().registryAccess());
			StallEntity again = (StallEntity) BlockEntity.loadStatic(be.getBlockPos(), be.getBlockState(), tag, t.getLevel().registryAccess());
			t.getLevel().setBlockEntity(again);
			again.settle(2, 20, Clock.now(server(t)));
			t.assertValueEqual(again.count(), 20, "flint when nothing is wrong");
			again.settle(1, 90, Clock.now(server(t)));
			t.assertValueEqual(again.count(), 90, "flint when the money only knows the first sale");
			again.settle(1, 90, Clock.now(server(t)));
			t.assertValueEqual(again.count(), 90, "flint, and only once");
			t.assertValueEqual(again.deal(), new Deal(10, 5), "the price");
			// The other way round: the block is older than the money.
			again.settle(4, 30, Clock.now(server(t)));
			t.assertValueEqual(again.count(), 30, "flint when more was paid for than the block knows");
			t.assertValueEqual(again.sales(), 4L, "sales after that");
		} finally { leave(t, owner, buyer); }
		t.succeed();
	}

	@GameTest public void goodsOfALostSaleGoToTheOwnerIfTheStallSellsSomethingElse(GameTestHelper t) {
		ServerPlayer owner = player(t, 0), buyer = player(t, 1000);
		try {
			StallEntity be = filled(t, owner, 1, 5, new ItemStack(Items.CLAY_BALL, 20));
			works(t, Stalls.buy(buyer, be.getBlockPos(), be.revision(), 20));
			owner.getInventory().setItem(9, new ItemStack(Items.GUNPOWDER, 3));
			t.useBlock(AT, owner);
			owner.containerMenu.quickMoveStack(owner, StallEntity.SLOTS);
			owner.closeContainer();
			be.settle(0, Integer.MAX_VALUE, Clock.now(server(t)));
			t.assertTrue(be.kind().is(Items.GUNPOWDER) && be.count() == 3, "it still sells gunpowder");
			t.assertValueEqual(has(owner.getInventory(), Items.CLAY_BALL), 20, "clay back with the owner");
		} finally { leave(t, owner, buyer); }
		t.succeed();
	}

	@GameTest public void twoWantTheLastOne(GameTestHelper t) {
		ServerPlayer owner = player(t, 0), one = player(t, 100), two = player(t, 100);
		try {
			StallEntity be = filled(t, owner, 1, 60, new ItemStack(Items.AMETHYST_SHARD));
			int revision = be.revision();
			works(t, Stalls.buy(one, be.getBlockPos(), revision, 1));
			fails(t, Stalls.buy(two, be.getBlockPos(), revision, 1), "Sold out");
			fails(t, Stalls.buy(one, be.getBlockPos(), revision, 1), "Sold out");
			t.assertValueEqual(has(one.getInventory(), Items.AMETHYST_SHARD) + has(two.getInventory(), Items.AMETHYST_SHARD) + be.count(), 1, "shards");
			t.assertValueEqual(money(t, one) + money(t, two) + money(t, owner), 200L, "all money");
			t.assertValueEqual(money(t, two), 100L, "the money of the one who came too late");
		} finally { leave(t, owner, one, two); }
		t.succeed();
	}

	/** The owner sorts the stock while somebody buys, and the stall breaks while its menu is open. */
	@GameTest public void nothingDoublesWhileTheStockIsOpen(GameTestHelper t) {
		ServerPlayer owner = player(t, 0), buyer = player(t, 1000);
		try {
			StallEntity be = filled(t, owner, 1, 1, new ItemStack(Items.STRING, 64), new ItemStack(Items.STRING, 64));
			t.useBlock(AT, owner);
			// 64 of them hang at the mouse of the owner.
			owner.containerMenu.clicked(0, 0, ClickType.PICKUP, owner);
			t.assertValueEqual(be.count(), 64, "string while the owner holds the rest");
			fails(t, Stalls.buy(buyer, be.getBlockPos(), be.revision(), 65), "only 64");
			works(t, Stalls.buy(buyer, be.getBlockPos(), be.revision(), 60));
			AbstractContainerMenu open = owner.containerMenu;
			owner.gameMode.destroyBlock(be.getBlockPos());
			t.assertFalse(open.stillValid(owner), "the menu of a stall that is gone");
			fails(t, Stalls.buy(buyer, be.getBlockPos(), be.revision(), 1), "gone");
			fails(t, Stalls.price(owner, 1, 5), "gone");
			t.assertTrue(be.stock().isEmpty(), "nothing is left in the broken stall");
			owner.closeContainer();
			t.assertValueEqual(has(owner.getInventory(), Items.STRING) + has(buyer.getInventory(), Items.STRING) + lying(t, Items.STRING), 128, "all string");
			lying(t).forEach(ItemEntity::discard);
		} finally { leave(t, owner, buyer); }
		t.succeed();
	}

	private static final Set<UUID> PLAYING = new HashSet<>();
	private static boolean asked;

	@GameTest public void nobodyInATournamentSellsOrBuys(GameTestHelper t) {
		if (!asked) { asked = true; Away.when(p -> PLAYING.contains(p.getUUID())); }
		ServerPlayer owner = player(t, 0), buyer = player(t, 1000);
		try {
			StallEntity be = filled(t, owner, 1, 10, new ItemStack(Items.BONE, 8));
			PLAYING.addAll(List.of(owner.getUUID(), buyer.getUUID()));
			fails(t, Stalls.buy(buyer, be.getBlockPos(), be.revision(), 1), "tournament");
			fails(t, act(owner, Act.TAKE, Group.STONE, 0, null), "tournament");
			t.useBlock(AT, owner);
			t.assertFalse(owner.containerMenu instanceof StallMenu, "the stock opens during a tournament");
			fails(t, Stalls.price(owner, 1, 5), "tournament");
			PLAYING.clear();
			t.useBlock(AT, owner);
			t.assertTrue(owner.containerMenu instanceof StallMenu, "the stock opens after it");
			PLAYING.add(owner.getUUID());
			t.assertFalse(owner.containerMenu.stillValid(owner), "a stock that was open when it began");
			t.assertTrue(be.count() == 8 && money(t, buyer) == 1000, "nothing has changed");
		} finally { PLAYING.clear(); leave(t, owner, buyer); }
		t.succeed();
	}

	/** Opening the stall and looking at it does not keep a licence, filling it does. */
	@GameTest(maxTicks = 200) public void onlyFillingCountsAsUsingALicence(GameTestHelper t) {
		ServerPlayer owner = player(t, 0);
		try {
			works(t, act(owner, Act.TAKE, Group.ANIMALS, 0, null));
			filled(t, owner, 1, 5, new ItemStack(Items.FEATHER, 10));
		} catch (RuntimeException | Error e) { leave(t, owner); throw e; }
		t.runAfterDelay(60, () -> {
			try {
				long idle = LicenceDesk.state(server(t)).idle(Group.ANIMALS);
				t.assertTrue(idle > 0, "the time runs while the owner plays");
				t.useBlock(AT, owner);
				owner.closeContainer();
				t.assertValueEqual(LicenceDesk.state(server(t)).idle(Group.ANIMALS), idle, "unused time after looking");
				owner.getInventory().setItem(9, new ItemStack(Items.FEATHER, 5));
				t.useBlock(AT, owner);
				owner.containerMenu.quickMoveStack(owner, StallEntity.SLOTS);
				owner.closeContainer();
				t.assertValueEqual(LicenceDesk.state(server(t)).idle(Group.ANIMALS), 0L, "unused time after filling");
			} finally { leave(t, owner); }
			t.succeed();
		});
	}

	@GameTest public void licencesComeBackFromTheDiskAsTheyWere(GameTestHelper t) {
		UUID a = new UUID(1, 2), b = new UUID(3, 4), c = new UUID(5, 6);
		Licences l = Licences.NONE.take(a, Group.FOOD, 0, 0).after().play(List.of(a, b), 777).take(b, Group.END, 0, 5).after().take(a, Group.STONE, 2000, 9).after();
		l = l.bid(b, Group.STONE, 2600, 20).after().lend(a, Group.FOOD, c).after().offer(a, Group.FOOD, b, 40).after();
		t.assertTrue(l.auctions().size() == 1 && l.offers().size() == 1 && l.owned().size() == 2, "the test has everything in it");
		var saved = LicenceDesk.CODEC.encodeStart(NbtOps.INSTANCE, l).getOrThrow();
		t.assertValueEqual(LicenceDesk.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow(), l, "licences");
		t.assertValueEqual(l.taken().get(a), 1, "taken from the bank, a bidding that still runs is not one yet");
		t.assertValueEqual(LicenceDesk.CODEC.parse(NbtOps.INSTANCE, new CompoundTag()).getOrThrow(), Licences.NONE, "a new world");
		t.succeed();
	}

	@GameTest public void whatCannotBeBoughtChangesNothing(GameTestHelper t) {
		ServerPlayer owner = player(t, 0), poor = player(t, 49), full = player(t, 5000);
		try {
			// Raw things need no licence.
			StallEntity be = filled(t, owner, 4, 50, new ItemStack(Items.DIAMOND, 40));
			BlockPos pos = be.getBlockPos();
			int revision = be.revision();
			fails(t, Stalls.buy(poor, pos, revision, 1), "You need $50");
			fails(t, Stalls.buy(owner, pos, revision, 1), "own stall");
			fails(t, Stalls.buy(full, pos, revision, 0), "how many");
			fails(t, Stalls.buy(full, pos, revision, -3), "how many");
			fails(t, Stalls.buy(full, pos, revision, Integer.MAX_VALUE), "only 10 packs");
			for (int i = 0; i < 36; i++) full.getInventory().setItem(i, new ItemStack(Items.STICK, 64));
			fails(t, Stalls.buy(full, pos, revision, 1), "no room");
			full.getInventory().setItem(7, new ItemStack(Items.DIAMOND, 59));
			fails(t, Stalls.buy(full, pos, revision, 2), "room for 1 pack");
			full.setPos(full.position().add(0, 0, -40));
			fails(t, Stalls.buy(full, pos, revision, 1), "too far");
			fails(t, Stalls.buy(poor, pos.above(), revision, 1), "gone");
			fails(t, Stalls.buy(poor, pos.above(400), revision, 1), "too far");
			full.setPos(poor.position());
			// The owner raises the price while somebody looks at the old one.
			t.useBlock(AT, owner);
			works(t, Stalls.price(owner, 4, 900));
			owner.closeContainer();
			fails(t, Stalls.buy(full, pos, revision, 1), "changed");
			t.assertValueEqual(be.count(), 40, "diamonds in the stall");
			t.assertValueEqual(money(t, full), 5000L, "the money of the one with full pockets");
			t.assertValueEqual(money(t, poor), 49L, "the money of the poor one");
			t.assertValueEqual(money(t, owner), 0L, "the owner's money");
			works(t, Stalls.buy(full, pos, be.revision(), 1));
			t.assertValueEqual(has(full.getInventory(), Items.DIAMOND), 63, "diamonds after buying at the new price");
			t.assertValueEqual(money(t, full), 4100L, "money after buying at the new price");
		} finally { leave(t, owner, poor, full); }
		t.succeed();
	}

	@GameTest public void aStallIsClosedWithoutItsLicence(GameTestHelper t) {
		ServerPlayer owner = player(t, 0), buyer = player(t, 1000);
		try {
			StallEntity be = filled(t, owner, 1, 10, new ItemStack(Items.OAK_PLANKS, 64));
			t.assertValueEqual(be.missing(), Optional.of(Group.WOOD), "the missing licence");
			fails(t, Stalls.buy(buyer, be.getBlockPos(), be.revision(), 1), "licence");
			works(t, act(owner, Act.TAKE, Group.WOOD, 0, null));
			works(t, Stalls.buy(buyer, be.getBlockPos(), be.revision(), 1));
			works(t, act(owner, Act.GIVE_UP, Group.WOOD, 0, null));
			fails(t, Stalls.buy(buyer, be.getBlockPos(), be.revision(), 1), "licence");
			t.assertValueEqual(has(buyer.getInventory(), Items.OAK_PLANKS), 1, "planks bought");
			ItemStack box = new ItemStack(Items.SHULKER_BOX);
			box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.OAK_LOG, 64), new ItemStack(Items.DIAMOND))));
			t.assertValueEqual(Goods.groups(box), List.of(Group.END, Group.WOOD), "licences for a box with logs");
		} finally { leave(t, owner, buyer); }
		t.succeed();
	}

	@GameTest public void onlyTheOwnerOpensAndBreaksItAndNothingIsLost(GameTestHelper t) {
		ServerPlayer owner = player(t, 0), thief = player(t, 0);
		try {
			for (boolean upper : new boolean[] { false, true }) {
				StallEntity be = filled(t, owner, 1, 10, new ItemStack(Items.EMERALD, 64), new ItemStack(Items.EMERALD, 7));
				BlockPos pos = be.getBlockPos(), hit = upper ? pos.above() : pos;
				t.useBlock(AT, thief);
				t.assertFalse(thief.containerMenu instanceof StallMenu, "somebody else sees the stock");
				BlockState s = t.getLevel().getBlockState(hit);
				t.assertTrue(s.is(Market.STALL) && s.getValue(StallBlock.HALF) == (upper ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER), "both halves stand");
				t.assertValueEqual(s.getDestroyProgress(thief, t.getLevel(), hit), 0f, "how fast somebody else breaks it");
				t.assertTrue(s.getDestroyProgress(owner, t.getLevel(), hit) > 0, "the owner can break it");
				thief.gameMode.destroyBlock(hit);
				t.assertTrue(t.getLevel().getBlockState(hit).is(Market.STALL) && be.count() == 71, "a thief changes nothing");
				owner.gameMode.destroyBlock(hit);
				t.assertTrue(t.getLevel().getBlockState(pos).isAir() && t.getLevel().getBlockState(pos.above()).isAir(), "both halves are gone");
				t.assertValueEqual(lying(t, Items.EMERALD), 71, "emeralds dropped");
				t.assertValueEqual(lying(t, Market.STALL.asItem()), 1, "stalls dropped");
				t.assertTrue(listed(t).isEmpty(), "gone from the app");
				lying(t).forEach(ItemEntity::discard);
			}
		} finally { leave(t, owner, thief); }
		t.succeed();
	}

	@GameTest public void anExplosionLeavesItStanding(GameTestHelper t) {
		ServerPlayer owner = player(t, 0);
		try {
			StallEntity be = filled(t, owner, 1, 10, new ItemStack(Items.COAL, 64));
			BlockPos pos = be.getBlockPos();
			t.getLevel().setBlock(pos.north(), Blocks.OAK_PLANKS.defaultBlockState(), 3);
			server(t).getPlayerList().remove(owner);
			t.getLevel().explode(null, pos.getX() + .5, pos.getY() + 1.2, pos.getZ() - .4, 2, Level.ExplosionInteraction.TNT);
			t.assertTrue(t.getLevel().getBlockState(pos.north()).isAir(), "the explosion was a real one");
			t.assertTrue(t.getLevel().getBlockState(pos).is(Market.STALL) && t.getLevel().getBlockState(pos.above()).is(Market.STALL), "the stall stands");
			t.assertValueEqual(be.count(), 64, "coal in the stall");
		} finally { leave(t, owner); }
		t.succeed();
	}

	@GameTest public void aStallTakesOneKindAndForgetsThePriceWithIt(GameTestHelper t) {
		ServerPlayer owner = player(t, 0);
		try {
			StallEntity be = filled(t, owner, 2, 30, new ItemStack(Items.RAW_IRON, 10), new ItemStack(Items.RAW_GOLD, 5));
			t.assertValueEqual(has(owner.getInventory(), Items.RAW_GOLD), 5, "gold stays outside");
			t.assertValueEqual(be.deal(), new Deal(2, 30), "the price");
			t.useBlock(AT, owner);
			owner.containerMenu.quickMoveStack(owner, 0);
			t.assertValueEqual(be.count(), 0, "iron after taking it out");
			t.assertValueEqual(be.deal(), new Deal(2, 30), "an empty stall remembers the price");
			for (int i = StallEntity.SLOTS; i < owner.containerMenu.slots.size(); i++) if (owner.containerMenu.getSlot(i).getItem().is(Items.RAW_GOLD)) owner.containerMenu.quickMoveStack(owner, i);
			t.assertTrue(be.kind().is(Items.RAW_GOLD) && be.count() == 5, "now it sells gold");
			t.assertFalse(be.deal().set(), "and not for the price of iron");
			fails(t, Stalls.price(owner, 0, 10), "at least 1 piece");
			fails(t, Stalls.price(owner, 1, 0), "at least $1");
			owner.closeContainer();
			fails(t, Stalls.price(owner, 1, 10), "gone");
		} finally { leave(t, owner); }
		t.succeed();
	}

	@GameTest public void aDyeColoursBothHalves(GameTestHelper t) {
		ServerPlayer owner = player(t, 0), other = player(t, 0);
		try {
			StallEntity be = stall(t, owner);
			owner.getInventory().setItem(owner.getInventory().getSelectedSlot(), new ItemStack(Items.BLUE_DYE, 2));
			other.getInventory().setItem(other.getInventory().getSelectedSlot(), new ItemStack(Items.LIME_DYE, 2));
			t.useBlock(AT, owner);
			t.useBlock(AT, other);
			for (BlockPos p : List.of(be.getBlockPos(), be.getBlockPos().above())) t.assertValueEqual(t.getLevel().getBlockState(p).getValue(StallBlock.COLOR), DyeColor.BLUE, "the awning");
			t.assertValueEqual(has(owner.getInventory(), Items.BLUE_DYE), 1, "dye left");
			t.assertValueEqual(has(other.getInventory(), Items.LIME_DYE), 2, "dye of somebody else");
			t.assertTrue(t.getLevel().getBlockEntity(be.getBlockPos()) == be && be.mine(owner), "it is still the same stall");
		} finally { leave(t, owner, other); }
		t.succeed();
	}

	@GameTest public void aStallComesBackFromTheDiskAsItWas(GameTestHelper t) {
		ServerPlayer owner = player(t, 0);
		try {
			StallEntity be = filled(t, owner, 8, 120, new ItemStack(Items.LAPIS_LAZULI, 64), new ItemStack(Items.LAPIS_LAZULI, 3));
			var tag = be.saveWithFullMetadata(t.getLevel().registryAccess());
			StallEntity again = (StallEntity) BlockEntity.loadStatic(be.getBlockPos(), be.getBlockState(), tag, t.getLevel().registryAccess());
			t.assertValueEqual(again.count(), 67, "lapis");
			t.assertValueEqual(again.deal(), new Deal(8, 120), "the price");
			t.assertTrue(again.mine(owner) && again.kind().is(Items.LAPIS_LAZULI), "owner and kind");
		} finally { leave(t, owner); }
		t.succeed();
	}

	@GameTest public void sellingAndLendingALicence(GameTestHelper t) {
		ServerPlayer a = player(t, 0), b = player(t, 700), c = player(t, 0);
		UUID B = b.getUUID();
		try {
			works(t, act(a, Act.TAKE, Group.GLASS, 0, null));
			fails(t, act(b, Act.TAKE, Group.GLASS, 0, null), "faster");
			fails(t, act(b, Act.OFFER, Group.GLASS, 1, c), "not your licence");
			works(t, act(a, Act.LEND, Group.GLASS, 0, c));
			t.assertTrue(LicenceDesk.state(server(t)).mayUse(c.getUUID(), Group.GLASS), "the borrower may sell");
			works(t, act(a, Act.OFFER, Group.GLASS, 701, b));
			fails(t, act(b, Act.ACCEPT, Group.GLASS, 701, null), "You need");
			works(t, act(a, Act.OFFER, Group.GLASS, 600, b));
			fails(t, act(c, Act.ACCEPT, Group.GLASS, 600, null), "gone");
			works(t, act(b, Act.ACCEPT, Group.GLASS, 600, null));
			t.assertValueEqual(money(t, a), 600L, "the seller's money");
			t.assertValueEqual(money(t, b), 100L, "the buyer's money");
			t.assertValueEqual(LicenceDesk.state(server(t)).owned().get(Group.GLASS).owner(), B, "the new owner");
			fails(t, act(b, Act.ACCEPT, Group.GLASS, 600, null), "gone");
			t.assertValueEqual(money(t, b), 100L, "nobody pays twice");
		} finally { leave(t, a, b, c); }
		t.succeed();
	}

	/** Waits for the end of a real bidding, five minutes of ticks. */
	@GameTest(maxTicks = 7200) public void theHighestBidWinsAndTheOthersGetTheirMoneyBack(GameTestHelper t) {
		ServerPlayer a = player(t, 3000), b = player(t, 9000);
		MinecraftServer server = server(t);
		try {
			works(t, act(a, Act.TAKE, Group.PLANTS, 0, null));
			works(t, act(b, Act.TAKE, Group.LIGHTS, 0, null));
			fails(t, act(a, Act.TAKE, Group.ROCKETS, 100, null), "It costs you $2,000");
			works(t, act(a, Act.TAKE, Group.ROCKETS, 2000, null));
			t.assertValueEqual(money(t, a), 1000L, "the first bid is put aside");
			fails(t, act(b, Act.BID, Group.ROCKETS, 2000, null), "at least $2,100");
			works(t, act(b, Act.BID, Group.ROCKETS, 2500, null));
			t.assertValueEqual(money(t, a), 3000L, "the money of the outbid one is back");
			t.assertValueEqual(money(t, b), 6500L, "the higher bid is put aside");
			fails(t, act(a, Act.BID, Group.ROCKETS, 4000, null), "You need");
			t.assertValueEqual(money(t, b), 6500L, "a bid without money changes nothing");
		} catch (RuntimeException | Error e) { leave(t, a, b); throw e; }
		// The test world lies so deep that the bank's job "stay 5 min below height -30" would be done by waiting here.
		for (ServerPlayer p : List.of(a, b)) p.setPos(p.getX(), 100, p.getZ());
		long ends = LicenceDesk.state(server).auctions().get(Group.ROCKETS).ends();
		t.runAfterDelay(Licences.BIDDING + 100, () -> {
			try {
				t.assertTrue(Clock.now(server) >= ends, "the time is up");
				Licences l = LicenceDesk.state(server);
				t.assertFalse(l.auctions().containsKey(Group.ROCKETS), "the bidding is over");
				t.assertValueEqual(l.owned().get(Group.ROCKETS).owner(), b.getUUID(), "the winner");
				t.assertValueEqual(money(t, a), 3000L, "the loser's money");
				t.assertValueEqual(money(t, b), 6500L, "the winner's money");
			} finally { leave(t, a, b); }
			t.succeed();
		});
	}

	@GameTest public void itNeedsTwoBlocksAndFacesTheCustomer(GameTestHelper t) {
		ServerPlayer p = player(t, 0);
		try {
			BlockPos ground = AT.south(2);
			t.setBlock(ground.below(), Blocks.STONE);
			t.setBlock(ground.above(), Blocks.STONE);
			p.setYRot(0);
			p.getInventory().setItem(p.getInventory().getSelectedSlot(), new ItemStack(Market.STALL));
			place(t, p, ground);
			t.assertTrue(t.getBlockState(ground).isAir(), "no room for the awning");
			t.setBlock(ground.above(), Blocks.AIR);
			place(t, p, ground);
			t.assertTrue(t.getBlockState(ground).is(Market.STALL) && t.getBlockState(ground.above()).is(Market.STALL), "both halves");
			t.assertValueEqual(t.getBlockState(ground).getValue(StallBlock.FACING), Direction.NORTH, "its front");
			t.assertTrue(t.getLevel().getBlockEntity(t.absolutePos(ground)) instanceof StallEntity be && be.mine(p), "it belongs to who placed it");
			t.assertTrue(p.getMainHandItem().isEmpty(), "the item is used up");
			p.gameMode.destroyBlock(t.absolutePos(ground));
		} finally { leave(t, p); }
		t.succeed();
	}
	private static void place(GameTestHelper t, ServerPlayer p, BlockPos at) {
		BlockPos below = t.absolutePos(at.below());
		p.getMainHandItem().useOn(new net.minecraft.world.item.context.UseOnContext(p, net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(below).add(0, .5, 0), Direction.UP, below, false)));
	}

	// ---- shop items ----

	private static void put(GameTestHelper t, ServerPlayer p, BlockPos on, Direction side) {
		BlockPos at = t.absolutePos(on);
		p.getMainHandItem().useOn(new net.minecraft.world.item.context.UseOnContext(p, net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(at).relative(side, .5), side, at, false)));
	}

	/** The owner puts a shop item on a stone, fills it by hand and sets a price, as {@link #filled} does with a stall. */
	private static StallEntity display(GameTestHelper t, ServerPlayer owner, int amount, long price, ItemStack... goods) {
		t.setBlock(AT.below(), Blocks.STONE);
		owner.getInventory().setItem(owner.getInventory().getSelectedSlot(), new ItemStack(Market.DISPLAY));
		put(t, owner, AT.below(), Direction.UP);
		t.assertTrue(t.getBlockState(AT).is(Market.DISPLAY), "the shop item stands there");
		StallEntity be = (StallEntity) t.getLevel().getBlockEntity(t.absolutePos(AT));
		t.assertTrue(be.display() && be.mine(owner), "it belongs to who placed it");
		for (int i = 0; i < goods.length; i++) owner.getInventory().setItem(9 + i, goods[i]);
		t.useBlock(AT, owner);
		t.assertTrue(owner.containerMenu instanceof StallMenu, "the owner sees the stock");
		for (int i = 0; i < goods.length; i++) owner.containerMenu.quickMoveStack(owner, StallEntity.SLOTS + i);
		works(t, Stalls.price(owner, amount, price));
		owner.closeContainer();
		return be;
	}

	@GameTest public void aShopItemStandsOnTheFloorAndHangsAtWallAndCeiling(GameTestHelper t) {
		ServerPlayer p = player(t, 0);
		try {
			p.getInventory().setItem(p.getInventory().getSelectedSlot(), new ItemStack(Market.DISPLAY, 5));
			BlockPos stone = AT.above(2), floor = stone.above(), wall = stone.north(), ceiling = stone.below();
			t.setBlock(stone, Blocks.STONE);
			// Looks south and a bit west, so the thing looks back to the north and a bit east.
			p.setYRot(45);
			put(t, p, stone, Direction.UP);
			put(t, p, stone, Direction.NORTH);
			put(t, p, stone, Direction.DOWN);
			t.assertValueEqual(t.getBlockState(floor), Market.DISPLAY.defaultBlockState().setValue(DisplayBlock.FACE, AttachFace.FLOOR).setValue(DisplayBlock.TURN, 10), "on the floor");
			t.assertValueEqual(t.getBlockState(wall), Market.DISPLAY.defaultBlockState().setValue(DisplayBlock.FACE, AttachFace.WALL).setValue(DisplayBlock.TURN, 8), "at the wall");
			t.assertValueEqual(t.getBlockState(ceiling), Market.DISPLAY.defaultBlockState().setValue(DisplayBlock.FACE, AttachFace.CEILING).setValue(DisplayBlock.TURN, 10), "under the ceiling");
			for (BlockPos at : List.of(floor, wall, ceiling)) {
				t.assertTrue(t.getLevel().getBlockEntity(t.absolutePos(at)) instanceof StallEntity be && be.mine(p), "it belongs to who placed it");
				t.assertTrue(t.getBlockState(at).getCollisionShape(t.getLevel(), t.absolutePos(at)).isEmpty(), "one can walk through it");
				p.gameMode.destroyBlock(t.absolutePos(at));
				t.assertTrue(t.getBlockState(at).isAir(), "it is gone");
			}
			t.assertValueEqual(has(p.getInventory(), Market.DISPLAY.asItem()), 5, "shop items back in the pockets");
			t.assertTrue(lying(t).isEmpty(), "nothing lies around");
		} finally { leave(t, p); }
		t.succeed();
	}

	@GameTest public void buyingAShopItemNeedsTheLicenceOfItsOwner(GameTestHelper t) {
		ServerPlayer owner = player(t, 0), buyer = player(t, 1000);
		try {
			StallEntity be = display(t, owner, 1, 300, new ItemStack(Items.IRON_SWORD), new ItemStack(Items.IRON_SWORD));
			BlockPos pos = be.getBlockPos();
			t.assertValueEqual(be.missing(), Optional.of(Group.TOOLS), "the missing licence");
			fails(t, Stalls.buy(buyer, pos, be.revision(), 1), "licence");
			works(t, act(owner, Act.TAKE, Group.TOOLS, 0, null));
			t.assertValueEqual(listed(t).orElseThrow().count(), 2, "swords in the app");
			fails(t, Stalls.buy(owner, pos, be.revision(), 1), "own shop item");
			t.useBlock(AT, buyer);
			t.assertFalse(buyer.containerMenu instanceof StallMenu, "a customer sees the stock");
			server(t).getPlayerList().remove(owner);
			works(t, Stalls.buy(buyer, pos, be.revision(), 2));
			fails(t, Stalls.buy(buyer, pos, be.revision(), 1), "Sold out");
			t.assertValueEqual(has(buyer.getInventory(), Items.IRON_SWORD), 2, "swords bought");
			t.assertValueEqual(money(t, buyer), 400L, "the buyer's money");
			t.assertValueEqual(money(t, owner), 600L, "the owner's money");
			t.assertTrue(be.kind().is(Items.IRON_SWORD) && be.count() == 0 && be.deal().set(), "it still shows what was there");
			var tag = be.saveWithFullMetadata(t.getLevel().registryAccess());
			StallEntity again = (StallEntity) BlockEntity.loadStatic(pos, be.getBlockState(), tag, t.getLevel().registryAccess());
			t.assertTrue(again.display() && again.mine(owner) && again.deal().equals(new Deal(1, 300)) && again.kind().is(Items.IRON_SWORD), "it comes back from the disk as it was");
		} finally { leave(t, owner, buyer); }
		t.succeed();
	}

	@GameTest public void onlyTheOwnerTakesAShopItemAwayAndGetsEverythingOnce(GameTestHelper t) {
		ServerPlayer owner = player(t, 0), thief = player(t, 0);
		try {
			StallEntity be = display(t, owner, 1, 10, new ItemStack(Items.EMERALD, 64), new ItemStack(Items.EMERALD, 7));
			BlockPos pos = be.getBlockPos();
			BlockState s = t.getLevel().getBlockState(pos);
			t.assertValueEqual(s.getDestroyProgress(thief, t.getLevel(), pos), 0f, "how fast somebody else breaks it");
			t.assertTrue(s.getDestroyProgress(owner, t.getLevel(), pos) > 0, "the owner can break it");
			thief.gameMode.destroyBlock(pos);
			t.assertTrue(t.getLevel().getBlockState(pos).is(Market.DISPLAY) && be.count() == 71, "a thief changes nothing");
			t.useBlock(AT, owner);
			AbstractContainerMenu open = owner.containerMenu;
			owner.gameMode.destroyBlock(pos);
			t.assertTrue(t.getLevel().getBlockState(pos).isAir() && be.stock().isEmpty(), "it is gone and empty");
			t.assertFalse(open.stillValid(owner), "the menu of a shop item that is gone");
			owner.closeContainer();
			t.assertValueEqual(has(owner.getInventory(), Items.EMERALD), 71, "emeralds back");
			t.assertValueEqual(has(owner.getInventory(), Market.DISPLAY.asItem()), 1, "the shop item itself");
			t.assertTrue(lying(t).isEmpty(), "nothing lies around");
			t.assertTrue(listed(t).isEmpty(), "gone from the app");

			// With full pockets it waits for the owner, and so it does when something else removes the block while they are away.
			owner.getInventory().clearContent();
			be = display(t, owner, 1, 10, new ItemStack(Items.EMERALD, 64), new ItemStack(Items.EMERALD, 7));
			for (int i = 0; i < 36; i++) owner.getInventory().setItem(i, new ItemStack(Items.STICK, 64));
			owner.gameMode.destroyBlock(pos);
			t.assertValueEqual(Give.waiting(server(t), owner.getUUID()), 72, "things that wait");
			t.assertTrue(lying(t).isEmpty(), "nothing lies around when the pockets are full");
			display(t, thief, 1, 10, new ItemStack(Items.EMERALD, 9));
			server(t).getPlayerList().remove(thief);
			t.getLevel().setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
			t.assertValueEqual(Give.waiting(server(t), thief.getUUID()), 9, "emeralds that wait for somebody who is away");
			t.assertTrue(lying(t).isEmpty(), "nothing lies around when the owner is away");
		} finally { leave(t, owner, thief); }
		t.succeed();
	}

	@GameTest(maxTicks = 200) public void nothingButItsOwnerHarmsAShopItem(GameTestHelper t) {
		ServerPlayer owner = player(t, 0);
		StallEntity be;
		BlockPos pos = t.absolutePos(AT);
		List<BlockPos> inside = BlockPos.betweenClosedStream(AT.offset(-1, 0, -1), AT.offset(1, 0, 1)).map(BlockPos::immutable).filter(p -> !p.equals(AT)).toList();
		try {
			be = display(t, owner, 1, 10, new ItemStack(Items.COAL, 64));
			// Out of the way of all that follows.
			owner.setPos(owner.position().add(0, 30, 0));
			t.setBlock(AT.north(), Blocks.OAK_PLANKS);
			t.getLevel().explode(null, pos.getX() + .5, pos.getY() + 1.2, pos.getZ() - .4, 2, Level.ExplosionInteraction.TNT);
			t.assertTrue(t.getBlockState(AT.north()).isAir(), "the explosion was a real one");
			t.assertTrue(t.getBlockState(AT).is(Market.DISPLAY), "it stands after the explosion");
			// A basin around it, a piston that pushes against it and one beside it that has nothing in its way.
			for (BlockPos p : BlockPos.betweenClosed(AT.offset(-2, -1, -2), AT.offset(2, 0, 2))) if (!p.equals(AT) && !inside.contains(p)) t.setBlock(p, Blocks.STONE);
			t.setBlock(AT.below(), Blocks.AIR);
			t.assertTrue(t.getBlockState(AT).is(Market.DISPLAY), "it stays when the block below it is gone");
			for (BlockPos p : List.of(AT.west(), AT.west().above(2))) {
				t.setBlock(p, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
				t.setBlock(p.west(), Blocks.REDSTONE_BLOCK);
			}
			t.setBlock(AT.east(), Blocks.WATER);
		} catch (RuntimeException | Error e) { leave(t, owner); throw e; }
		t.runAfterDelay(60, () -> {
			try {
				t.assertTrue(t.getBlockState(AT.west().above(2)).getValue(PistonBaseBlock.EXTENDED), "a piston with nothing in its way moves");
				t.assertFalse(t.getBlockState(AT.west()).getValue(PistonBaseBlock.EXTENDED), "the piston beside the shop item cannot");
				t.assertFalse(t.getBlockState(AT.north()).getFluidState().isEmpty(), "the water has come round it");
				t.assertTrue(t.getBlockState(AT).is(Market.DISPLAY) && !t.getBlockState(AT).getValue(DisplayBlock.WET), "the water flows round it");
				t.assertTrue(t.getLevel().getBlockEntity(pos) == be && be.count() == 64, "with everything in it");
				Market.DISPLAY.placeLiquid(t.getLevel(), pos, t.getBlockState(AT), Fluids.WATER.getSource(false));
				t.assertTrue(t.getBlockState(AT).getValue(DisplayBlock.WET) && t.getLevel().getBlockEntity(pos) == be && be.count() == 64, "a bucket of water does no harm either");
				t.assertTrue(lying(t, Items.COAL) == 0 && lying(t, Market.DISPLAY.asItem()) == 0, "nothing fell out");
				owner.gameMode.destroyBlock(pos);
				t.assertValueEqual(has(owner.getInventory(), Items.COAL), 64, "coal back with the owner");
			} finally {
				for (BlockPos p : inside) t.setBlock(p, Blocks.AIR);
				t.setBlock(AT, Blocks.AIR);
				leave(t, owner);
			}
			t.succeed();
		});
	}

	/** Two shop items out of an item frame and a gold nugget. The old stall has no recipe any more, but its item still builds one, see {@link #itNeedsTwoBlocksAndFacesTheCustomer}. */
	@GameTest public void shopItemsAreCraftedAndStallsAreNot(GameTestHelper t) {
		ItemStack made = craft(t, 2, 1, Items.ITEM_FRAME, Items.GOLD_NUGGET);
		t.assertTrue(made.is(Market.DISPLAY.asItem()) && made.getCount() == 2, "two shop items, but: " + made);
		Item w = Items.RED_WOOL, s = Items.STICK, p = Items.OAK_PLANKS;
		t.assertTrue(craft(t, 3, 3, w, w, w, s, Items.TORCH, s, p, Items.CHEST, p).isEmpty(), "a stall can be crafted");
		t.assertTrue(new ItemStack(Market.STALL).is(Market.STALL_ITEM), "the item of the old stall is still there");
		t.succeed();
	}
	private static ItemStack craft(GameTestHelper t, int w, int h, Item... from) {
		CraftingInput in = CraftingInput.of(w, h, java.util.Arrays.stream(from).map(ItemStack::new).toList());
		return server(t).getRecipeManager().getRecipeFor(RecipeType.CRAFTING, in, t.getLevel()).map(r -> r.value().assemble(in, t.getLevel().registryAccess())).orElse(ItemStack.EMPTY);
	}
}
